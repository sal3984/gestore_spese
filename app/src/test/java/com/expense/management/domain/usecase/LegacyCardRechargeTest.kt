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
import com.expense.management.data.isCycleSettlement
import com.expense.management.domain.model.PaymentProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

/**
 * Dati della versione vecchia (backup senza cicli): Sky pagata con la carta a saldo e ricariche fatte con la carta,
 * salvate come entrata sulla carta + riga `_mirror` "Future Payment" in uscita dal conto alla data di addebito.
 * Il conto deve tornare come nella versione vecchia e l'addebito del ciclo deve contenere Sky.
 */
@RunWith(AndroidJUnit4::class)
class LegacyCardRechargeTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private var today = LocalDate.of(2026, 11, 28)
    private val assign get() = AssignBillingCycleUseCase(repository) { today }

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ExpenseRepository(db.transactionDao(), db.categoryDao(), db.currencyDao(), db.paymentMethodDao(), db.amexDao(), db)
        repository.insertPaymentMethod(PaymentMethodEntity(id = "card", name = "Carta Che Banca", provider = PaymentProvider.CREDIT_CARD_SALDO))
        repository.insertCreditCardDetail(
            CreditCardDetailEntity(paymentMethodId = "card", cardType = "SALDO", limit = 1500.0, closingDay = 1, paymentDay = 15),
        )
        repository.insertAllTransactions(
            listOf(
                sky("sky-ott", "2026-10-05", "2026-11-15"),
                sky("sky-nov", "2026-11-05", "2026-12-15"),
            ) + recharge("ric-ott", "2026-10-04", "2026-11-15", 250.0) + recharge("ric-nov", "2026-11-09", "2026-12-15", 150.0),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun afterARestoreTheAccountMatchesTheOldVersion() = runBlocking {
        assign.assignMissing()

        assertNull(repository.getTransactionById("ric-ott")?.billingCycleId)
        assertNull(repository.getTransactionById("ric-nov")?.billingCycleId)
        // Novembre: Sky di ottobre (ciclo gia' scaduto) + ricarica di ottobre dalla sua riga _mirror
        assertEquals(82.8 + 250.0, outflows(YearMonth.of(2026, 11)), 0.001)
        assertEquals(82.8 + 150.0, outflows(YearMonth.of(2026, 12)), 0.001)
    }

    @Test
    fun theDecemberChargeContainsSky() = runBlocking {
        assign.assignMissing()
        today = LocalDate.of(2026, 12, 15)
        CloseBillingCycleUseCase(repository) { today }()
        SettleBillingCycleUseCase(repository) { today }()

        val charge = repository.getAllTransactionsList().single { it.isCycleSettlement }
        assertEquals(82.8, charge.amount, 0.001)
        assertEquals(82.8 + 150.0, outflows(YearMonth.of(2026, 12)), 0.001)
    }

    @Test
    fun rechargesAlreadyInACycleAreReleasedOnce() = runBlocking {
        // Ripristino fatto con la versione precedente a questa regola: la ricarica e' finita nel ciclo come rimborso
        assign.assignMissing()
        repository.setTransactionBillingCycle("ric-nov", "card:2026-12", "2026-12-15")
        assertEquals(0.0, openChargeFor("2026-12-15"), 0.001)

        assertEquals(1, assign.releaseLegacyCardRecharges())
        assertEquals(0, assign.releaseLegacyCardRecharges())

        assertEquals("2026-11-09", repository.getTransactionById("ric-nov")?.effectiveDate)
        assertEquals(82.8, openChargeFor("2026-12-15"), 0.001)
    }

    @Test
    fun theDailyRunReleasesOldRechargesBeforeCharging() = runBlocking {
        assign.assignMissing()
        repository.setTransactionBillingCycle("ric-nov", "card:2026-12", "2026-12-15")
        today = LocalDate.of(2026, 12, 15)
        val maintenance = RunDailyMaintenanceUseCase(
            SyncInstallmentOutflowsUseCase(repository) { today },
            CloseBillingCycleUseCase(repository) { today },
            SettleBillingCycleUseCase(repository) { today },
            AssignBillingCycleUseCase(repository) { today },
        )

        maintenance()

        // Senza lo sgancio la ricarica abbatterebbe il ciclo (82,80 - 150 < 0) e Sky non verrebbe addebitata
        assertEquals(82.8, repository.getAllTransactionsList().single { it.isCycleSettlement }.amount, 0.001)
        assertNull(repository.getTransactionById("ric-nov")?.billingCycleId)
    }

    private suspend fun openChargeFor(dueDate: String): Double =
        repository.unsettledCycleCharges(flowOf(LocalDate.of(9999, 12, 31))).first()
            .filter { it.dueDate.toString() == dueDate }.sumOf { it.amount }.coerceAtLeast(0.0)

    private suspend fun outflows(month: YearMonth): Double = CalculateCurrentAccountCashFlowUseCase().execute(
        repository.getAllTransactionsList(),
        emptyList(),
        month,
        repository.unsettledCycleCharges(flowOf(LocalDate.of(9999, 12, 31))).first() + repository.preUpdateCycleCharges().first(),
    ).outflows

    /** Come nel backup vecchio: Sky e Sky telefono insieme, sulla carta solo tramite creditCardId. */
    private fun sky(id: String, date: String, due: String) = TransactionEntity(
        id = id,
        date = date,
        description = "Sky + Sky telefono",
        amount = 82.8,
        categoryId = "bills",
        type = TransactionType.EXPENSE,
        isCreditCard = true,
        effectiveDate = due,
        originalAmount = 82.8,
        originalCurrency = "EUR",
        creditCardId = "card",
    )

    private fun recharge(id: String, date: String, due: String, amount: Double) = listOf(
        TransactionEntity(
            id = id,
            date = date,
            description = "Ricarica Revolut",
            amount = amount,
            categoryId = "ricarica",
            type = TransactionType.INCOME,
            isCreditCard = true,
            effectiveDate = date,
            originalAmount = amount,
            originalCurrency = "EUR",
            paymentMethodId = "card",
            creditCardId = "card",
            groupId = "g-$id",
        ),
        TransactionEntity(
            id = "${id}_mirror",
            date = date,
            description = "[Carta Che Banca] Ricarica Revolut (Future Payment)",
            amount = amount,
            categoryId = "credit_card_payment",
            type = TransactionType.EXPENSE,
            isCreditCard = false,
            effectiveDate = due,
            originalAmount = amount,
            originalCurrency = "EUR",
            groupId = "g-$id",
        ),
    )
}
