package com.expense.management.domain.usecase

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.data.AppDatabase
import com.expense.management.data.CreditCardDetailEntity
import com.expense.management.data.CreditCardInstallmentPlanEntity
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.InstallmentScheduledPaymentEntity
import com.expense.management.data.PaymentMethodEntity
import com.expense.management.data.TransactionType
import com.expense.management.domain.model.PaymentProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Rate delle carte a rate pagate in automatico, con repository vero su Room in memoria. */
@RunWith(AndroidJUnit4::class)
class SyncInstallmentOutflowsUseCaseTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private var today = LocalDate.of(2025, 7, 20)
    private lateinit var sync: SyncInstallmentOutflowsUseCase

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .build()
        repository = ExpenseRepository(db.transactionDao(), db.categoryDao(), db.currencyDao(), db.paymentMethodDao(), db.amexDao(), db)
        sync = SyncInstallmentOutflowsUseCase(repository) { today }
        repository.insertPaymentMethod(PaymentMethodEntity(id = "bank1", name = "Conto", provider = PaymentProvider.CASH))
        repository.insertPaymentMethod(PaymentMethodEntity(id = "inst1", name = "Rate", provider = PaymentProvider.CREDIT_CARD_INSTALLMENT))
        repository.insertCreditCardDetail(
            CreditCardDetailEntity(paymentMethodId = "inst1", cardType = "INSTALLMENT", limit = 2000.0, closingDay = 0, paymentDay = 0, linkedPaymentMethodId = "bank1"),
        )
        repository.insertInstallmentPlan(
            CreditCardInstallmentPlanEntity(
                id = "plan1",
                paymentMethodId = "inst1",
                totalAmount = 400.0,
                installmentCount = 4,
                installmentAmount = 100.0,
                startDate = "2025-05-15",
            ),
        )
        repository.insertScheduledPayments(
            List(4) {
                InstallmentScheduledPaymentEntity(
                    id = "p$it",
                    planId = "plan1",
                    dueDate = LocalDate.of(2025, 5, 15).plusMonths(it.toLong()).toString(),
                    amount = 100.0,
                    status = "PENDING",
                )
            },
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun paysEveryOverdueInstallmentOnceWithItsOwnOutflow() = runBlocking {
        assertEquals(3, sync())

        val payments = repository.getScheduledPaymentsByPlan("plan1").sortedBy { it.dueDate }
        assertEquals(listOf("PAID", "PAID", "PAID", "PENDING"), payments.map { it.status })
        val outflows = bankOutflows()
        assertEquals(listOf("installment:p0", "installment:p1", "installment:p2"), outflows.mapNotNull { it.sourceRef }.sorted())
        assertEquals(listOf("2025-05-15", "2025-06-15", "2025-07-15"), outflows.map { it.date }.sorted())
        assertEquals(payments.take(3).map { it.expenseTransactionId }.toSet(), outflows.map { it.id }.toSet())
        assertEquals(3, repository.getInstallmentPlanByCard("inst1")?.paidCount)
    }

    @Test
    fun aSecondRunAddsNothing() = runBlocking {
        sync()
        val before = repository.getAllTransactionsList().size

        assertEquals(0, sync())

        assertEquals(before, repository.getAllTransactionsList().size)
    }

    @Test
    fun anOutflowWrittenBeforeACrashIsRelinkedNotDuplicated() = runBlocking {
        // Uscita gia' scritta, rata rimasta PENDING: come un'app chiusa tra le due scritture prima della 4.1
        val orphan = GenerateCreditCardPaymentUseCase().execute(
            card = com.expense.management.domain.model.ActiveCreditCard(
                id = "inst1",
                name = "Rate",
                provider = PaymentProvider.CREDIT_CARD_INSTALLMENT,
                cardType = com.expense.management.domain.model.CreditCardType.INSTALLMENT,
                limit = 2000.0,
                closingDay = 0,
                paymentDay = 0,
                linkedPaymentMethodId = "bank1",
            ),
            paymentAmount = 100.0,
            paymentDate = LocalDate.of(2025, 5, 15),
            categories = emptyList(),
            sourceRef = "installment:p0",
        )
        orphan.forEach { repository.insertTransaction(it) }

        sync()

        assertEquals(3, bankOutflows().size)
        assertEquals(orphan.first().id, repository.getScheduledPaymentsByPlan("plan1").single { it.id == "p0" }.expenseTransactionId)
    }

    @Test
    fun overlappingRunsPayEachInstallmentOnce() = runBlocking {
        val results = List(4) { async(Dispatchers.IO) { runCatching { sync() } } }.awaitAll()

        assertEquals(List(4) { true }, results.map { it.isSuccess })
        assertEquals(3, results.sumOf { it.getOrThrow() })
        assertEquals(3, bankOutflows().size)
        assertEquals(3, repository.getInstallmentPlanByCard("inst1")?.paidCount)
    }

    @Test
    fun theNextMonthPaysOnlyTheNewInstallment() = runBlocking {
        sync()
        today = LocalDate.of(2025, 8, 15)

        assertEquals(1, sync())

        assertEquals(4, bankOutflows().size)
    }

    @Test
    fun aPlanOnACardTheAppDoesNotShowPaysNothing() = runBlocking {
        // Senza dettagli la carta non compare tra le carte dell'app: le sue rate non escono in automatico
        db.openHelper.writableDatabase.execSQL("DELETE FROM credit_card_details WHERE paymentMethodId = 'inst1'")

        assertEquals(0, sync())
        assertEquals(0, bankOutflows().size)
    }

    private suspend fun bankOutflows() = repository.getAllTransactionsList()
        .filter { it.type == TransactionType.EXPENSE && it.paymentMethodId == "bank1" }
}
