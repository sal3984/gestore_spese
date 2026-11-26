package com.expense.management.domain.usecase

import com.expense.management.data.AmexPagoFlexPlanEntity
import com.expense.management.data.AmexPagoFlexScheduledPaymentEntity
import com.expense.management.domain.model.CyclePaymentMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDate

@DisplayName("Dovuto di un ciclo Amex")
class CalculateAmexCycleDueUseCaseTest {

    private val calculate = CalculateAmexCycleDueUseCase()
    private val due = LocalDate.of(2026, 12, 10)

    @Test
    fun `without PagoFlex the whole cycle is charged`() {
        val result = calculate.execute(purchases = 300.0, credits = 0.0, dueDate = due, movedPlans = emptyList(), scheduledPayments = emptyList())

        assertEquals(listOf(300.0, 0.0), listOf(result.charge, result.carriedForward))
    }

    @Test
    fun `a refund lowers the charge`() {
        val result = calculate.execute(purchases = 300.0, credits = 50.0, dueDate = due, movedPlans = emptyList(), scheduledPayments = emptyList())

        assertEquals(250.0, result.charge, 0.001)
    }

    @Test
    fun `a purchase moved to PagoFlex leaves the cycle and comes back as installments`() {
        // 300 di spese, 120 spostati su PagoFlex in 6 rate da 20: ora si pagano 180 + la rata di dicembre
        val result = calculate.execute(
            purchases = 300.0,
            credits = 0.0,
            dueDate = due,
            movedPlans = listOf(plan("tv", 120.0)),
            scheduledPayments = listOf(installment("2026-12-10", 20.0), installment("2027-01-10", 20.0)),
        )

        assertEquals(listOf(200.0, 0.0), listOf(result.charge, result.carriedForward))
    }

    @Test
    fun `an installment counts in the month of its due date even on a different day`() {
        val result = calculate.execute(
            purchases = 0.0,
            credits = 0.0,
            dueDate = due,
            movedPlans = emptyList(),
            scheduledPayments = listOf(installment("2026-12-28", 35.0), installment("2026-11-28", 35.0)),
        )

        assertEquals(35.0, result.charge, 0.001)
    }

    @Test
    fun `a converted revolving balance and its interest are charged with the cycle`() {
        val result = calculate.execute(
            purchases = 300.0,
            credits = 0.0,
            dueDate = due,
            movedPlans = emptyList(),
            scheduledPayments = emptyList(),
            carriedForward = 100.0,
            interest = 2.5,
        )

        assertEquals(402.5, result.charge, 0.001)
    }

    @ParameterizedTest(name = "{0}, importo scelto {1} -> addebito {2}, resta {3}")
    @CsvSource(
        "SALDO, , 320.0, 0.0",
        "FIXED, 50.0, 70.0, 250.0",
        "FIXED, 900.0, 320.0, 0.0",
        "MINIMUM, , 35.0, 285.0",
        "PAGOFLEX_ONLY, , 20.0, 300.0",
    )
    fun `the payment mode decides how much of the remaining part is paid`(mode: CyclePaymentMode, chosen: Double?, charge: Double, carried: Double) {
        // Parte rimanente 300 (spese non spostate), rata PagoFlex di 20 sempre dovuta
        val result = calculate.execute(
            purchases = 420.0,
            credits = 0.0,
            dueDate = due,
            movedPlans = listOf(plan("tv", 120.0)),
            scheduledPayments = listOf(installment("2026-12-10", 20.0)),
            mode = mode,
            chosenAmount = chosen,
        )

        assertEquals(listOf(charge, carried), listOf(result.charge, result.carriedForward))
    }

    @Test
    fun `a plan larger than the cycle spending cannot make the due negative`() {
        val result = calculate.execute(purchases = 50.0, credits = 0.0, dueDate = due, movedPlans = listOf(plan("tv", 120.0)), scheduledPayments = emptyList())

        assertEquals(0.0, result.charge, 0.001)
    }

    private fun plan(transactionId: String, total: Double) = AmexPagoFlexPlanEntity(
        id = "plan-$transactionId",
        statementId = "cycle",
        transactionId = transactionId,
        totalAmount = total,
        installmentCount = 6,
        installmentAmount = total / 6,
        startDate = "2026-12-10",
    )

    private fun installment(dueDate: String, amount: Double) = AmexPagoFlexScheduledPaymentEntity(
        id = "rata-$dueDate",
        planId = "plan-tv",
        sequenceNumber = 1,
        dueDate = dueDate,
        amount = amount,
        status = "PENDING",
    )
}
