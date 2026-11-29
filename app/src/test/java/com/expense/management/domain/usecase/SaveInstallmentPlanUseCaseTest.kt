package com.expense.management.domain.usecase

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.data.AppDatabase
import com.expense.management.data.CreditCardInstallmentPlanEntity
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.InstallmentScheduledPaymentEntity
import com.expense.management.data.PaymentMethodEntity
import com.expense.management.domain.model.PaymentProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Piano di una carta a rate: con zero (o meno) rate non si scrive nulla. */
@RunWith(AndroidJUnit4::class)
class SaveInstallmentPlanUseCaseTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private lateinit var save: SaveInstallmentPlanUseCase

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ExpenseRepository(db.transactionDao(), db.categoryDao(), db.currencyDao(), db.paymentMethodDao(), db.amexDao(), db)
        save = SaveInstallmentPlanUseCase(repository)
        repository.insertPaymentMethod(PaymentMethodEntity(id = "inst1", name = "Rate", provider = PaymentProvider.CREDIT_CARD_INSTALLMENT))
        repository.insertPaymentMethod(PaymentMethodEntity(id = "inst2", name = "Rate 2", provider = PaymentProvider.CREDIT_CARD_INSTALLMENT))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun aNewPlanWithoutInstallmentsIsNotCreated() = runBlocking {
        listOf(0, -2).forEach { count ->
            assertEquals(SaveInstallmentPlanUseCase.Result.InvalidInstallmentCount, save("inst2", 300.0, count, 0.0, "2026-12-10"))
        }

        assertNull(repository.getInstallmentPlanByCard("inst2"))
    }

    @Test
    fun anExistingPlanKeepsItsInstallmentsWhenTheNewCountIsZero() = runBlocking {
        repository.insertInstallmentPlan(
            CreditCardInstallmentPlanEntity("plan1", "inst1", 300.0, 3, 100.0, paidCount = 1, startDate = "2026-10-10"),
        )
        repository.insertScheduledPayments(
            listOf("2026-10-10" to "PAID", "2026-11-10" to "PENDING", "2026-12-10" to "PENDING").mapIndexed { i, (due, status) ->
                InstallmentScheduledPaymentEntity("p$i", "plan1", due, 100.0, status)
            },
        )

        assertEquals(SaveInstallmentPlanUseCase.Result.InvalidInstallmentCount, save("inst1", 200.0, 0, 0.0, "2026-12-10"))

        val plan = requireNotNull(repository.getInstallmentPlanByCard("inst1"))
        assertEquals(300.0, plan.totalAmount, 0.001)
        assertEquals(100.0, plan.installmentAmount, 0.001)
        assertEquals(listOf("PAID", "PENDING", "PENDING"), repository.getScheduledPaymentsByPlan("plan1").sortedBy { it.dueDate }.map { it.status })
    }

    @Test
    fun oneInstallmentIsEnough() = runBlocking {
        assertEquals(SaveInstallmentPlanUseCase.Result.Saved, save("inst2", 300.0, 1, 300.0, "2026-12-10"))

        val plan = requireNotNull(repository.getInstallmentPlanByCard("inst2"))
        assertEquals(listOf(300.0), repository.getScheduledPaymentsByPlan(plan.id).map { it.amount })
    }
}
