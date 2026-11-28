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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

/**
 * Conto corrente e carta a saldo: l'addebito di un ciclo ancora aperto compare nel mese della scadenza, prima che
 * venga scritto; dopo l'addebito conta la transazione vera, una volta sola.
 */
@RunWith(AndroidJUnit4::class)
class AccountCardChargeProjectionTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private var today = LocalDate.of(2026, 11, 28)
    private val cashFlow = CalculateCurrentAccountCashFlowUseCase()
    private val december = YearMonth.of(2026, 12)
    private val january = YearMonth.of(2027, 1)

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ExpenseRepository(db.transactionDao(), db.categoryDao(), db.currencyDao(), db.paymentMethodDao(), db.amexDao(), db)
        repository.insertPaymentMethod(PaymentMethodEntity(id = "bank1", name = "Conto", provider = PaymentProvider.CASH))
        repository.insertPaymentMethod(PaymentMethodEntity(id = "card", name = "Carta", provider = PaymentProvider.CREDIT_CARD_SALDO))
        // Chiude il 1, addebita il 15: un acquisto del 28/11 esce dal conto il 15/12
        repository.insertCreditCardDetail(
            CreditCardDetailEntity(paymentMethodId = "card", cardType = "SALDO", limit = 3000.0, closingDay = 1, paymentDay = 15, linkedPaymentMethodId = "bank1"),
        )
        val save = SaveTransactionUseCase(repository, AssignBillingCycleUseCase(repository) { today })
        save(purchase("revolut", "2026-11-28", 100.0))
        // Ricorrenza gia' generata per dicembre: esce a gennaio
        save(purchase("sky", "2026-12-05", 47.9))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun theOpenCycleChargeLeavesTheAccountInItsDueMonth() = runBlocking {
        assertEquals(100.0, outflows(december), 0.001)
        assertEquals(47.9, outflows(january), 0.001)
        assertEquals(0.0, outflows(YearMonth.of(2026, 11)), 0.001)
        assertEquals(0.0, outflows(YearMonth.of(2026, 10)), 0.001)
    }

    @Test
    fun afterTheChargeIsWrittenItCountsOnce() = runBlocking {
        today = LocalDate.of(2026, 12, 15)
        CloseBillingCycleUseCase(repository) { today }()
        SettleBillingCycleUseCase(repository) { today }()

        assertEquals(100.0, outflows(december), 0.001)
        assertEquals(47.9, outflows(january), 0.001)
    }

    @Test
    fun cyclesPaidBeforeTheUpdateStillLeaveTheAccountOnTheirDueDate() = runBlocking {
        // Ripristino di un backup vecchio il 28/11: Sky del 5/10 e' in un ciclo gia' scaduto il 15/11, PAID senza addebito
        val save = SaveTransactionUseCase(repository, AssignBillingCycleUseCase(repository) { today })
        save(purchase("sky-ottobre", "2026-10-05", 82.8))
        // Amex: nel modello vecchio i suoi pagamenti sono gia' righe sul conto, il ciclo non va aggiunto
        repository.insertPaymentMethod(PaymentMethodEntity(id = "amex", name = "Amex", provider = PaymentProvider.CREDIT_CARD_AMEX))
        repository.insertCreditCardDetail(
            CreditCardDetailEntity(paymentMethodId = "amex", cardType = "AMEX_HYBRID", limit = 3000.0, closingDay = 1, paymentDay = 15, linkedPaymentMethodId = "bank1"),
        )
        save(purchase("amex-ottobre", "2026-10-06", 500.0).copy(paymentMethodId = "amex"))

        assertEquals("PAID", repository.getBillingCycleById("card:2026-11")?.status)
        assertEquals(82.8, outflows(YearMonth.of(2026, 11)), 0.001)
    }

    private suspend fun outflows(month: YearMonth): Double = cashFlow.execute(
        repository.getAllTransactionsList(),
        emptyList(),
        month,
        repository.unsettledCycleCharges(flowOf(LocalDate.of(9999, 12, 31))).first() + repository.preUpdateCycleCharges().first(),
    ).outflows

    private fun purchase(id: String, date: String, amount: Double) = TransactionEntity(
        id = id,
        date = date,
        description = id,
        amount = amount,
        categoryId = "other",
        type = TransactionType.EXPENSE,
        isCreditCard = true,
        effectiveDate = date,
        originalAmount = amount,
        originalCurrency = "EUR",
        paymentMethodId = "card",
    )
}
