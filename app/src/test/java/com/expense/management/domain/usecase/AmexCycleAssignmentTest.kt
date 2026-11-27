package com.expense.management.domain.usecase

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.data.AppDatabase
import com.expense.management.data.CreditCardDetailEntity
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.PaymentMethodEntity
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.domain.model.PaymentProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Acquisti Amex nei cicli di fatturazione e PagoFlex che marca l'acquisto, su Room in memoria. */
@RunWith(AndroidJUnit4::class)
class AmexCycleAssignmentTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private lateinit var save: SaveTransactionUseCase
    private lateinit var pagoFlex: CreatePagoFlexPurchaseUseCase
    private val today = LocalDate.of(2025, 6, 20)

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ExpenseRepository(db.transactionDao(), db.categoryDao(), db.currencyDao(), db.paymentMethodDao(), db.amexDao(), db)
        save = SaveTransactionUseCase(repository, AssignBillingCycleUseCase(repository) { today })
        pagoFlex = CreatePagoFlexPurchaseUseCase(repository, save) { today }
        amexCard("amex1", closingDay = 25, paymentDay = 10)
        amexCard("amexNoDays", closingDay = 0, paymentDay = 0)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun anAmexPurchaseGoesInItsCycleAndIsChargedOnItsDueDate() = runBlocking {
        save(purchase("a", "2025-06-05", 120.0))

        val saved = requireNotNull(repository.getTransactionById("a"))
        assertEquals(listOf("amex1:2025-06", "2025-07-10"), listOf(saved.billingCycleId, saved.effectiveDate))
    }

    @Test
    fun anAmexRefundLowersTheSameCycle() = runBlocking {
        save(purchase("refund", "2025-06-07", 30.0).copy(type = TransactionType.INCOME, categoryId = "refund"))

        assertEquals("amex1:2025-06", repository.getTransactionById("refund")?.billingCycleId)
    }

    @Test
    fun pagoFlexMarksThePurchaseInsteadOfCountingItTwice() = runBlocking {
        // Acquisto dopo la chiusura del 25: il suo ciclo e' luglio, non il mese di calendario
        val plan = pagoFlex(purchase("tv", "2025-06-28", 600.0), installmentCount = 6)

        assertEquals("amex1:2025-07", plan.cycleId)
        assertEquals("amex1:2025-07", repository.getTransactionById("tv")?.billingCycleId)
        val statement = requireNotNull(repository.getAmexStatementById("amex1:2025-07"))
        // Prima del 3.2 l'importo finiva sia nelle spese sia nel PagoFlex dei contatori: qui una volta per parte
        assertEquals(listOf(600.0, 600.0), listOf(statement.totalExpenses, statement.totalPagoflex))
        assertEquals(6, repository.getAllAmexScheduledPaymentsList().count { it.planId == plan.id })
        // Prima rata con l'addebito del ciclo di luglio, non con il primo giorno di addebito dopo l'acquisto (10/07)
        assertEquals("2025-08-10", plan.startDate)
        assertEquals("2025-08-10", repository.getAllAmexScheduledPaymentsList().filter { it.planId == plan.id }.minOf { it.dueDate })
    }

    @Test
    fun withoutCardDaysThePlanGoesOnTheStatementOfThePurchaseMonth() = runBlocking {
        val plan = pagoFlex(purchase("sofa", "2025-06-05", 300.0, card = "amexNoDays"), installmentCount = 3)

        assertEquals("amexNoDays:2025-06", plan.cycleId)
        assertNull(repository.getTransactionById("sofa")?.billingCycleId)
        assertEquals(300.0, requireNotNull(repository.getAmexStatementById("amexNoDays:2025-06")).totalPagoflex, 0.001)
    }

    private suspend fun amexCard(id: String, closingDay: Int, paymentDay: Int) {
        repository.insertPaymentMethod(PaymentMethodEntity(id = id, name = id, provider = PaymentProvider.CREDIT_CARD_AMEX))
        repository.insertCreditCardDetail(
            CreditCardDetailEntity(paymentMethodId = id, cardType = "AMEX_HYBRID", limit = 5000.0, closingDay = closingDay, paymentDay = paymentDay),
        )
    }

    private fun purchase(id: String, date: String, amount: Double, card: String = "amex1") = TransactionEntity(
        id = id,
        date = date,
        description = id,
        amount = amount,
        categoryId = "shopping",
        type = TransactionType.EXPENSE,
        isCreditCard = true,
        effectiveDate = date,
        originalAmount = amount,
        originalCurrency = "EUR",
        paymentMethodId = card,
    )
}
