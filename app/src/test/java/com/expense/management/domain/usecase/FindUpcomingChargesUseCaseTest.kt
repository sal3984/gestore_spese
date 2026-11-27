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
import com.expense.management.domain.model.PaymentProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class FindUpcomingChargesUseCaseTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private var today = LocalDate.of(2025, 6, 13)
    private lateinit var find: FindUpcomingChargesUseCase

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ExpenseRepository(db.transactionDao(), db.categoryDao(), db.currencyDao(), db.paymentMethodDao(), db.amexDao(), db)
        find = FindUpcomingChargesUseCase(repository) { today }
        repository.insertPaymentMethod(PaymentMethodEntity(id = "bank1", name = "Conto", provider = PaymentProvider.CASH))
        listOf("visa" to "Visa", "master" to "Master").forEach { (id, name) ->
            repository.insertPaymentMethod(PaymentMethodEntity(id = id, name = name, provider = PaymentProvider.CREDIT_CARD_SALDO))
            repository.insertCreditCardDetail(
                CreditCardDetailEntity(paymentMethodId = id, cardType = "SALDO", limit = 3000.0, closingDay = 20, paymentDay = 15, linkedPaymentMethodId = "bank1"),
            )
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun findsTheChargeDueInTwoDaysWithItsAmount() = runBlocking {
        cycle("visa", due = "2025-06-15", purchases = listOf(100.0, 50.5), refund = 20.0)

        assertEquals(
            listOf(FindUpcomingChargesUseCase.UpcomingCharge("visa:2025-05", "visa", "Visa", 130.5, LocalDate.of(2025, 6, 15))),
            find(),
        )
    }

    @Test
    fun skipsChargesOutsideTheTwoDayWindowPaidOrAtZero() = runBlocking {
        cycle("visa", due = "2025-06-16", purchases = listOf(100.0))
        cycle("master", due = "2025-06-13", purchases = listOf(100.0))
        cycle("master", month = "2025-06", due = "2025-06-15", purchases = listOf(100.0), status = "PAID")
        cycle("visa", month = "2025-06", due = "2025-06-14", purchases = listOf(40.0), refund = 40.0)

        assertEquals(emptyList<FindUpcomingChargesUseCase.UpcomingCharge>(), find())
    }

    @Test
    fun aLateWorkerStillFindsTheChargeDueTomorrow() = runBlocking {
        cycle("visa", due = "2025-06-14", purchases = listOf(80.0))

        assertEquals(listOf("visa:2025-05"), find().map { it.cycleId })
    }

    @Test
    fun remindsEachCycleOnceAndForgetsItAfterTheDueDate() = runBlocking {
        cycle("visa", due = "2025-06-15", purchases = listOf(100.0))

        val first = find.reminders(emptySet())
        assertEquals(listOf("visa:2025-05"), first.toNotify.map { it.cycleId })

        today = LocalDate.of(2025, 6, 14)
        val second = find.reminders(first.notifiedIds)
        assertEquals(emptyList<String>(), second.toNotify.map { it.cycleId })
        assertEquals(setOf("visa:2025-05"), second.notifiedIds)

        today = LocalDate.of(2025, 6, 15)
        assertEquals(emptySet<String>(), find.reminders(second.notifiedIds).notifiedIds)
    }

    private suspend fun cycle(
        card: String,
        due: String,
        purchases: List<Double>,
        refund: Double = 0.0,
        month: String = "2025-05",
        status: String = "CLOSED",
    ) {
        val cycleId = BillingCycleEntity.idFor(card, month)
        repository.insertBillingCycle(
            BillingCycleEntity(
                id = cycleId,
                paymentMethodId = card,
                cycleMonth = month,
                closingDate = "$month-20",
                dueDate = due,
                status = status,
                paymentMode = "SALDO",
            ),
        )
        purchases.forEachIndexed { i, amount -> repository.insertTransaction(tx("$cycleId-$i", card, cycleId, amount, TransactionType.EXPENSE)) }
        if (refund > 0.0) repository.insertTransaction(tx("$cycleId-refund", card, cycleId, refund, TransactionType.INCOME))
    }

    private fun tx(id: String, card: String, cycleId: String, amount: Double, type: TransactionType) = TransactionEntity(
        id = id,
        date = "2025-05-10",
        description = id,
        amount = amount,
        categoryId = "shopping",
        type = type,
        isCreditCard = true,
        effectiveDate = "2025-06-15",
        originalAmount = amount,
        originalCurrency = "EUR",
        paymentMethodId = card,
        billingCycleId = cycleId,
    )
}
