package com.expense.management.domain.usecase

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.data.AppDatabase
import com.expense.management.data.BillingCycleEntity
import com.expense.management.data.CreditCardDetailEntity
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.PaymentMethodEntity
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.domain.model.ActiveCreditCard
import com.expense.management.domain.model.CreditCardType
import com.expense.management.domain.model.CycleCharge
import com.expense.management.domain.model.PaymentProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Addebito unico di un ciclo Amex, su Room in memoria. Carta che chiude il 25 e addebita il 10 del mese dopo:
 * acquisti di giugno (fino al 25/06) addebitati il 10/07, insieme alla rata PagoFlex di luglio.
 */
@RunWith(AndroidJUnit4::class)
class AmexSettlementTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private var today = LocalDate.of(2025, 6, 12)

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ExpenseRepository(db.transactionDao(), db.categoryDao(), db.currencyDao(), db.paymentMethodDao(), db.amexDao(), db)
        repository.insertPaymentMethod(PaymentMethodEntity(id = "bank1", name = "Conto", provider = PaymentProvider.DEBIT_CARD))
        repository.insertPaymentMethod(PaymentMethodEntity(id = "amex1", name = "Amex", provider = PaymentProvider.CREDIT_CARD_AMEX))
        repository.insertCreditCardDetail(
            CreditCardDetailEntity(
                paymentMethodId = "amex1",
                cardType = "AMEX_HYBRID",
                limit = 5000.0,
                closingDay = 25,
                paymentDay = 10,
                linkedPaymentMethodId = "bank1",
            ),
        )
        // Giugno: 300 di spese normali e un televisore da 600 su PagoFlex in 6 rate da 100 da luglio
        save(purchase("groceries", "2025-06-05", 300.0))
        pagoFlex(purchase("tv", "2025-06-12", 600.0), installmentCount = 6)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun theReminderTwoDaysBeforeAnnouncesSpendingPlusTheInstallmentOfTheMonth() = runBlocking {
        today = LocalDate.of(2025, 7, 8)

        val charges = FindUpcomingChargesUseCase(repository) { today }()

        // 300 di spese + 100 di rata PagoFlex di luglio: il televisore non si annuncia intero
        assertEquals(
            listOf(FindUpcomingChargesUseCase.UpcomingCharge("amex1:2025-06", "amex1", "Amex", 400.0, LocalDate.of(2025, 7, 10))),
            charges,
        )
    }

    @Test
    fun theCycleIsChargedOnceWithItsSpendingAndTheInstallmentOfTheMonth() = runBlocking {
        settleOn("2025-07-10")

        val cycle = requireNotNull(repository.getBillingCycleById("amex1:2025-06"))
        val charge = requireNotNull(repository.getTransactionById(requireNotNull(cycle.settlementTransactionId)))
        // 300 di spese + 100 di rata: il televisore non si paga intero, e' su PagoFlex
        assertEquals(listOf<Any?>("PAID", 400.0, "bank1", false), listOf(cycle.status, charge.amount, charge.paymentMethodId, charge.isCreditCard))
        val july = installment("2025-07-10")
        assertEquals(listOf<Any?>("PAID", charge.id), listOf(july.status, july.expenseTransactionId))
        assertEquals(1, repository.getAmexPagoFlexPlanById(july.planId)?.paidCount)
    }

    @Test
    fun anInstallmentInAMonthWithoutPurchasesIsChargedToo() = runBlocking {
        settleOn("2025-07-10")
        settleOn("2025-08-10")

        val cycle = requireNotNull(repository.getBillingCycleById("amex1:2025-07"))
        val charge = requireNotNull(repository.getTransactionById(requireNotNull(cycle.settlementTransactionId)))
        assertEquals(listOf<Any?>("2025-08-10", 100.0), listOf(cycle.dueDate, charge.amount))
        assertEquals(charge.id, installment("2025-08-10").expenseTransactionId)
        // Le rate successive restano da pagare
        assertEquals("PENDING", installment("2025-09-10").status)
    }

    @Test
    fun aligningAfterAForgottenPurchaseAddsOnlyThePurchase() = runBlocking {
        settleOn("2025-07-10")
        save(purchase("forgotten", "2025-06-20", 50.0))

        val result = AlignSettlementUseCase(repository)("amex1:2025-06")

        assertEquals(AlignSettlementUseCase.Result.Aligned(previousAmount = 400.0, newAmount = 450.0), result)
    }

    @Test
    fun settlingTwiceDoesNotChargeTwice() = runBlocking {
        settleOn("2025-07-10")
        settleOn("2025-07-10")

        assertEquals(1, repository.getAllTransactionsList().count { BillingCycleEntity.isSettlementRef(it.sourceRef) })
    }

    @Test
    fun beforeTheChargeThePagoFlexPurchaseOccupiesTheLimitOnlyThroughItsInstallments() = runBlocking {
        // 300 di spese + 600 di rate ancora da pagare; il televisore non conta due volte
        assertEquals(900.0, repository.getUnsettledCardExposure("amex1", "2025-06-12"), 0.001)
        assertEquals(
            listOf(CycleCharge("amex1", LocalDate.of(2025, 7, 10), 400.0)),
            repository.unsettledCycleCharges(flowOf(LocalDate.of(2025, 6, 12))).first(),
        )
    }

    @Test
    fun afterTheChargeOnlyTheRemainingInstallmentsOccupyTheLimit() = runBlocking {
        settleOn("2025-07-10")

        assertEquals(500.0, repository.getUnsettledCardExposure("amex1", "2025-07-10"), 0.001)
    }

    @Test
    fun theStatementShowsTheChargeWithItsInstallmentAndNoFalseMismatch() = runBlocking {
        settleOn("2025-07-10")
        val transactions = repository.getAllTransactionsList()
        val card = ActiveCreditCard(
            id = "amex1",
            name = "Amex",
            provider = PaymentProvider.CREDIT_CARD_AMEX,
            cardType = CreditCardType.AMEX_HYBRID,
            limit = 5000.0,
            closingDay = 25,
            paymentDay = 10,
            linkedPaymentMethodId = "bank1",
        )

        val statement = GetCardStatementUseCase().execute(
            card = card,
            cycles = repository.getAllBillingCycles(),
            cycleTransactions = transactions.filter { it.billingCycleId != null },
            settlements = transactions.filter { BillingCycleEntity.isSettlementRef(it.sourceRef) },
            unsettledExposure = repository.getUnsettledCardExposure("amex1", "2025-07-10"),
            linkedAccountName = "Conto",
            today = today,
            pagoFlexPlans = repository.getAllAmexPagoFlexPlans(),
            scheduledPayments = repository.getAllAmexScheduledPaymentsList(),
        )

        val june = statement.history.single { it.cycleId == "amex1:2025-06" }
        // Il totale e' il dovuto (300 + rata), quindi coincide con l'addebito: nessun avviso
        assertEquals(listOf<Any?>(400.0, 400.0, false), listOf(june.total, june.settledAmount, june.settlementMismatch))
        assertEquals(listOf("tv" to 1), june.installments.map { it.description to it.sequenceNumber })
        assertEquals(true, june.entries.single { it.transactionId == "tv" }.pagoFlex)
        val plan = statement.pagoFlexPlans.single()
        assertEquals(listOf<Any?>(500.0, 1, LocalDate.of(2025, 8, 10)), listOf(plan.remaining, plan.paidCount, plan.nextDueDate))
    }

    private suspend fun settleOn(date: String) {
        today = LocalDate.parse(date)
        CloseBillingCycleUseCase(repository) { today }()
        SettleBillingCycleUseCase(repository, today = { today })()
    }

    private suspend fun save(transaction: TransactionEntity) {
        SaveTransactionUseCase(repository, AssignBillingCycleUseCase(repository) { today })(transaction)
    }

    private suspend fun pagoFlex(purchase: TransactionEntity, installmentCount: Int) {
        val save = SaveTransactionUseCase(repository, AssignBillingCycleUseCase(repository) { today })
        CreatePagoFlexPurchaseUseCase(repository, save) { today }(purchase, installmentCount)
    }

    private suspend fun installment(dueDate: String) =
        repository.getAllAmexScheduledPaymentsList().single { it.dueDate == dueDate }

    private fun purchase(id: String, date: String, amount: Double) = TransactionEntity(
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
        paymentMethodId = "amex1",
    )
}
