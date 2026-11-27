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
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.data.isCycleSettlement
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

/** Il giro giornaliero recupera i mesi in cui l'app non e' stata aperta, una volta sola anche se lanciato piu' volte. */
@RunWith(AndroidJUnit4::class)
class RunDailyMaintenanceUseCaseTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private var today = LocalDate.of(2025, 3, 1)
    private lateinit var maintenance: RunDailyMaintenanceUseCase

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        repository = ExpenseRepository(db.transactionDao(), db.categoryDao(), db.currencyDao(), db.paymentMethodDao(), db.amexDao(), db)
        maintenance = RunDailyMaintenanceUseCase(
            SyncInstallmentOutflowsUseCase(repository) { today },
            CloseBillingCycleUseCase(repository) { today },
            SettleBillingCycleUseCase(repository) { today },
        )
        repository.insertPaymentMethod(PaymentMethodEntity(id = "bank1", name = "Conto", provider = PaymentProvider.CASH))
        repository.insertPaymentMethod(PaymentMethodEntity(id = "saldo1", name = "Visa", provider = PaymentProvider.CREDIT_CARD_SALDO))
        repository.insertCreditCardDetail(
            CreditCardDetailEntity(paymentMethodId = "saldo1", cardType = "SALDO", limit = 3000.0, closingDay = 20, paymentDay = 15, linkedPaymentMethodId = "bank1"),
        )
        repository.insertPaymentMethod(PaymentMethodEntity(id = "inst1", name = "Rate", provider = PaymentProvider.CREDIT_CARD_INSTALLMENT))
        repository.insertCreditCardDetail(
            CreditCardDetailEntity(paymentMethodId = "inst1", cardType = "INSTALLMENT", limit = 2000.0, closingDay = 0, paymentDay = 0, linkedPaymentMethodId = "bank1"),
        )
        repository.insertInstallmentPlan(
            CreditCardInstallmentPlanEntity(id = "plan1", paymentMethodId = "inst1", totalAmount = 300.0, installmentCount = 3, installmentAmount = 100.0, startDate = "2025-04-10"),
        )
        repository.insertScheduledPayments(
            List(3) {
                InstallmentScheduledPaymentEntity(
                    id = "p$it",
                    planId = "plan1",
                    dueDate = LocalDate.of(2025, 4, 10).plusMonths(it.toLong()).toString(),
                    amount = 100.0,
                    status = "PENDING",
                )
            },
        )
        val save = SaveTransactionUseCase(repository, AssignBillingCycleUseCase(repository) { today })
        listOf("2025-03-05" to 100.0, "2025-04-05" to 200.0, "2025-05-05" to 300.0).forEach { (date, amount) ->
            save(purchase(date, amount))
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun catchesUpOnEveryMonthTheAppWasClosed() = runBlocking {
        today = LocalDate.of(2025, 7, 1)

        val result = maintenance()

        assertEquals(RunDailyMaintenanceUseCase.Result(installmentsPaid = 3, cyclesClosed = 3, cyclesSettled = 3), result)
        val settlements = repository.getAllTransactionsList().filter { it.isCycleSettlement }
        assertEquals(listOf("2025-04-15" to 100.0, "2025-05-15" to 200.0, "2025-06-15" to 300.0), settlements.map { it.date to it.amount }.sortedBy { it.first })
        assertEquals(listOf("PAID", "PAID", "PAID"), repository.getAllBillingCycles().map { it.status })
    }

    @Test
    fun overlappingRunsDoTheWorkOnce() = runBlocking {
        today = LocalDate.of(2025, 7, 1)

        val results = List(4) { async(Dispatchers.IO) { maintenance() } }.awaitAll()

        assertEquals(3, results.sumOf { it.cyclesSettled })
        assertEquals(3, results.sumOf { it.installmentsPaid })
        assertEquals(3, repository.getAllTransactionsList().count { it.isCycleSettlement })
        assertEquals(3, repository.getAllTransactionsList().count { it.sourceRef?.startsWith("installment:") == true })
    }

    @Test
    fun aRunTheNextDayFindsNothingLeft() = runBlocking {
        today = LocalDate.of(2025, 7, 1)
        maintenance()
        today = LocalDate.of(2025, 7, 2)

        assertEquals(RunDailyMaintenanceUseCase.Result(0, 0, 0), maintenance())
    }

    private fun purchase(date: String, amount: Double) = TransactionEntity(
        id = "buy-$date",
        date = date,
        description = "spesa",
        amount = amount,
        categoryId = "shopping",
        type = TransactionType.EXPENSE,
        isCreditCard = true,
        effectiveDate = date,
        originalAmount = amount,
        originalCurrency = "EUR",
        paymentMethodId = "saldo1",
    )
}
