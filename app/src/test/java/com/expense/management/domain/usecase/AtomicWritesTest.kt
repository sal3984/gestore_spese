package com.expense.management.domain.usecase

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.data.AppDatabase
import com.expense.management.data.BillingCycleEntity
import com.expense.management.data.CreditCardDetailEntity
import com.expense.management.data.CreditCardInstallmentPlanEntity
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.InstallmentScheduledPaymentEntity
import com.expense.management.data.PaymentMethodEntity
import com.expense.management.data.PaymentMethodRepositoryAdapter
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.domain.model.ActiveCreditCard
import com.expense.management.domain.model.CreditCardType
import com.expense.management.domain.model.DeleteType
import com.expense.management.domain.model.PaymentMethod
import com.expense.management.domain.model.PaymentMethodDetails
import com.expense.management.domain.model.PaymentProvider
import io.mockk.coEvery
import io.mockk.spyk
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Operazioni multi-scrittura su Room in memoria: una scrittura che fallisce a meta' (repository spia che lancia)
 * deve lasciare il DB come prima.
 */
@RunWith(AndroidJUnit4::class)
class AtomicWritesTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private val today = LocalDate.of(2025, 6, 15)
    private val card = ActiveCreditCard(
        id = "inst1",
        name = "Rate",
        provider = PaymentProvider.CREDIT_CARD_INSTALLMENT,
        cardType = CreditCardType.INSTALLMENT,
        limit = 2000.0,
        closingDay = 0,
        paymentDay = 0,
        linkedPaymentMethodId = "bank1",
    )

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ExpenseRepository(db.transactionDao(), db.categoryDao(), db.currencyDao(), db.paymentMethodDao(), db.amexDao(), db)
        repository.insertPaymentMethod(PaymentMethodEntity(id = "bank1", name = "Conto", provider = PaymentProvider.CASH))
        repository.insertPaymentMethod(PaymentMethodEntity(id = "saldo1", name = "Visa", provider = PaymentProvider.CREDIT_CARD_SALDO))
        repository.insertCreditCardDetail(
            CreditCardDetailEntity(paymentMethodId = "saldo1", cardType = "SALDO", limit = 3000.0, closingDay = 20, paymentDay = 15, linkedPaymentMethodId = "bank1"),
        )
        repository.insertPaymentMethod(PaymentMethodEntity(id = "inst1", name = "Rate", provider = PaymentProvider.CREDIT_CARD_INSTALLMENT))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun aPurchaseThatFailsToSaveLeavesNoCycleBehind() = runBlocking {
        val failing = spyk(repository)
        coEvery { failing.insertTransaction(any()) } throws IllegalStateException("disco pieno")
        val save = SaveTransactionUseCase(failing, AssignBillingCycleUseCase(failing) { today })

        assertTrue(runCatching { save(purchase("a", "2025-06-02")) }.isFailure)

        assertTrue(repository.getAllBillingCycles().isEmpty())
        assertNull(repository.getTransactionById("a"))
    }

    @Test
    fun aDeletionThatFailsKeepsTheTransactionAndItsPaidInstallment() = runBlocking {
        plan(paid = listOf("pay1"), pending = 2)
        repository.insertTransaction(purchase("pay1", "2025-05-15", isCreditCard = false))
        val failing = spyk(repository)
        coEvery { failing.updateInstallmentPlanPaidCount(any(), any()) } throws IllegalStateException("disco pieno")

        assertTrue(runCatching { DeleteTransactionUseCase(failing)("pay1", DeleteType.SINGLE) }.isFailure)

        assertNotNull(repository.getTransactionById("pay1"))
        assertEquals("PAID", repository.getScheduledPaymentsByPlan("plan1").single { it.expenseTransactionId == "pay1" }.status)
    }

    @Test
    fun closingStopsHalfwayWithoutClosingAnyCycle() = runBlocking {
        cycle("2025-04")
        cycle("2025-05")
        val failing = spyk(repository)
        var calls = 0
        coEvery { failing.updateBillingCycleStatus(any(), any()) } answers {
            calls++
            if (calls == 2) throw IllegalStateException("disco pieno")
            callOriginal()
        }

        assertTrue(runCatching { CloseBillingCycleUseCase(failing) { today }() }.isFailure)

        assertEquals(2, calls)
        assertEquals(listOf("OPEN", "OPEN"), repository.getAllBillingCycles().map { it.status })
    }

    @Test
    fun payingTheNextInstallmentMarksItPaidAndRecountsThePlan() = runBlocking {
        plan(paid = listOf("old"), pending = 2)

        PayCardInstallmentUseCase(repository).payNext("plan1", card, today)

        val payments = repository.getScheduledPaymentsByPlan("plan1").sortedBy { it.dueDate }
        assertEquals(listOf("PAID", "PAID", "PENDING"), payments.map { it.status })
        val outflow = requireNotNull(repository.getTransactionById(requireNotNull(payments[1].expenseTransactionId)))
        assertEquals(100.0, outflow.amount, 0.001)
        assertEquals(2, repository.getInstallmentPlanByCard("inst1")?.paidCount)
    }

    @Test
    fun anInstallmentThatFailsToBeMarkedPaidLeavesNoOutflow() = runBlocking {
        plan(paid = emptyList(), pending = 2)
        val failing = spyk(repository)
        coEvery { failing.updateScheduledPaymentStatus(any(), any(), any()) } throws IllegalStateException("disco pieno")

        assertTrue(runCatching { PayCardInstallmentUseCase(failing).payNext("plan1", card, today) }.isFailure)

        assertTrue(repository.getAllTransactionsList().isEmpty())
        assertTrue(repository.getScheduledPaymentsByPlan("plan1").all { it.status == "PENDING" })
    }

    @Test
    fun addingToAPlanSpreadsTheResidualOverTheNewInstallments() = runBlocking {
        plan(paid = listOf("old"), pending = 2)

        SaveInstallmentPlanUseCase(repository)("inst1", 300.0, 4, 0.0, "2025-07-10")

        val updated = requireNotNull(repository.getInstallmentPlanByCard("inst1"))
        assertEquals(600.0, updated.totalAmount, 0.001)
        assertEquals(5, updated.installmentCount)
        val pending = repository.getScheduledPaymentsByPlan("plan1").filter { it.status == "PENDING" }.sortedBy { it.dueDate }
        assertEquals(listOf(125.0, 125.0, 125.0, 125.0), pending.map { it.amount })
        assertEquals("2025-07-10", pending.first().dueDate)
    }

    @Test
    fun aPlanUpdateThatFailsKeepsTheOldPlanAndInstallments() = runBlocking {
        plan(paid = listOf("old"), pending = 2)
        val failing = spyk(repository)
        coEvery { failing.insertScheduledPayments(any()) } throws IllegalStateException("disco pieno")

        assertTrue(runCatching { SaveInstallmentPlanUseCase(failing)("inst1", 300.0, 4, 0.0, "2025-07-10") }.isFailure)

        assertEquals(300.0, repository.getInstallmentPlanByCard("inst1")?.totalAmount ?: 0.0, 0.001)
        assertEquals(listOf("PAID", "PENDING", "PENDING"), repository.getScheduledPaymentsByPlan("plan1").sortedBy { it.dueDate }.map { it.status })
    }

    @Test
    fun aCardWhoseDetailsFailToSaveIsNotCreated() = runBlocking {
        val failing = spyk(repository)
        coEvery { failing.insertCreditCardDetail(any()) } throws IllegalStateException("disco pieno")
        val method = PaymentMethod.CreditCard(id = "new1", name = "Nuova", cardType = CreditCardType.SALDO, limit = 1000.0)
        val details = PaymentMethodDetails.CreditCard(name = "Nuova", cardType = CreditCardType.SALDO, limit = 1000.0, closingDay = 20, paymentDay = 15)

        assertTrue(runCatching { PaymentMethodRepositoryAdapter(failing).savePaymentMethod(method, details) }.isFailure)

        assertNull(repository.getPaymentMethodById("new1"))
    }

    @Test
    fun aFreeCardPaymentLeavesTheAccountAndRestoresTheLimitTogether() = runBlocking {
        PayCardInstallmentUseCase(repository).payAmount(card, 150.0, today)

        val rows = repository.getAllTransactionsList()
        val outflow = rows.single { !it.isCreditCard }
        val restore = rows.single { it.isCreditCard }
        assertEquals(listOf<Any?>(TransactionType.EXPENSE, 150.0, "bank1", "2025-06-15"), listOf(outflow.type, outflow.amount, outflow.paymentMethodId, outflow.effectiveDate))
        assertEquals(listOf<Any?>(TransactionType.INCOME, 150.0, "inst1", "${outflow.id}_restore"), listOf(restore.type, restore.amount, restore.paymentMethodId, restore.id))
        assertEquals(outflow.groupId, restore.groupId)
    }

    @Test
    fun aFreeCardPaymentThatFailsHalfwayWritesNothing() = runBlocking {
        val failing = spyk(repository)
        var inserts = 0
        coEvery { failing.insertTransaction(any()) } answers {
            inserts++
            if (inserts == 2) throw IllegalStateException("disco pieno")
            callOriginal()
        }

        assertTrue(runCatching { PayCardInstallmentUseCase(failing).payAmount(card, 150.0, today) }.isFailure)

        assertEquals(2, inserts)
        assertTrue(repository.getAllTransactionsList().isEmpty())
    }

    /** Piano di 300 in 3 rate da 100 dal 15/05, le prime pagate dalle transazioni indicate. */
    private suspend fun plan(paid: List<String>, pending: Int) {
        repository.insertInstallmentPlan(
            CreditCardInstallmentPlanEntity(
                id = "plan1",
                paymentMethodId = "inst1",
                totalAmount = 300.0,
                installmentCount = paid.size + pending,
                installmentAmount = 100.0,
                paidCount = paid.size,
                startDate = "2025-05-15",
            ),
        )
        val payments = paid.mapIndexed { i, txId -> payment(i, "PAID", txId) } +
            List(pending) { payment(paid.size + it, "PENDING", null) }
        repository.insertScheduledPayments(payments)
    }

    private fun payment(index: Int, status: String, txId: String?) = InstallmentScheduledPaymentEntity(
        id = "p$index",
        planId = "plan1",
        dueDate = LocalDate.of(2025, 5, 15).plusMonths(index.toLong()).toString(),
        amount = 100.0,
        status = status,
        expenseTransactionId = txId,
    )

    private suspend fun cycle(month: String) {
        val cycleMonth = java.time.YearMonth.parse(month)
        repository.insertBillingCycle(
            BillingCycleEntity(
                id = BillingCycleEntity.idFor("saldo1", month),
                paymentMethodId = "saldo1",
                cycleMonth = month,
                closingDate = cycleMonth.atDay(20).toString(),
                dueDate = cycleMonth.plusMonths(1).atDay(15).toString(),
                status = "OPEN",
                paymentMode = "SALDO",
            ),
        )
    }

    private fun purchase(id: String, date: String, isCreditCard: Boolean = true) = TransactionEntity(
        id = id,
        date = date,
        description = id,
        amount = 100.0,
        categoryId = "shopping",
        type = TransactionType.EXPENSE,
        isCreditCard = isCreditCard,
        effectiveDate = date,
        originalAmount = 100.0,
        originalCurrency = "EUR",
        paymentMethodId = if (isCreditCard) "saldo1" else "bank1",
    )
}
