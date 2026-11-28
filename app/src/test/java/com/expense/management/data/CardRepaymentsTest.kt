package com.expense.management.data

import com.expense.management.domain.model.ActiveCreditCard
import com.expense.management.domain.model.CreditCardType
import com.expense.management.domain.model.PaymentProvider
import com.expense.management.domain.usecase.CalculateReportUseCase
import com.expense.management.domain.usecase.GenerateCreditCardPaymentUseCase
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

@DisplayName("Pagamenti carta esclusi da report ed export")
class CardRepaymentsTest {

    private val card = ActiveCreditCard(
        id = "rate",
        name = "Carta Rate",
        provider = PaymentProvider.CREDIT_CARD_INSTALLMENT,
        cardType = CreditCardType.INSTALLMENT,
        limit = 2000.0,
        closingDay = 0,
        paymentDay = 0,
        linkedPaymentMethodId = "bank1",
    )
    private val generate = GenerateCreditCardPaymentUseCase()

    private val purchase = tx("tv", 600.0, TransactionType.EXPENSE, isCreditCard = true, date = "2026-09-05")
    private val salary = tx("stipendio", 1500.0, TransactionType.INCOME, isCreditCard = false, date = "2026-10-27")
    private val groceries = tx("spesa", 80.0, TransactionType.EXPENSE, isCreditCard = false, date = "2026-10-12")
    private val installments = listOf("2026-10-10", "2026-11-10").flatMap {
        generate.execute(card, 200.0, LocalDate.parse(it), emptyList())
    }

    @Test
    fun `installment payments leave the report while purchases and real movements stay`() {
        val all = listOf(purchase, salary, groceries) + installments

        assertEquals(listOf("tv", "stipendio", "spesa"), all.withoutCardRepayments().map { it.id })
    }

    @Test
    fun `the report counts the purchase once and no fake income`() {
        val report = CalculateReportUseCase().execute(
            (listOf(purchase, salary, groceries) + installments).withoutCardRepayments(),
            emptyList(),
            YearMonth.of(2026, 9),
            YearMonth.of(2026, 11),
        )

        assertEquals(1500.0, report.totalIncome, 0.001)
        assertEquals(680.0, report.totalExpense, 0.001)
    }

    @Test
    fun `an outflow without its limit restore stays an ordinary expense`() {
        val outflowOnly = installments.filterNot { it.isCardLimitRestore }

        assertEquals(outflowOnly, outflowOnly.withoutCardRepayments())
    }

    @Test
    fun `an old version card top-up is not income, its Future Payment row stays an expense`() {
        val topUp = tx("ric", 250.0, TransactionType.INCOME, isCreditCard = true, date = "2026-11-09")
        val futurePayment = tx("ric_mirror", 250.0, TransactionType.EXPENSE, isCreditCard = false, date = "2026-12-15")
        val refund = tx("reso", 30.0, TransactionType.INCOME, isCreditCard = true, date = "2026-11-12")

        assertEquals(listOf("stipendio", "ric_mirror", "reso"), listOf(salary, topUp, futurePayment, refund).withoutCardRepayments().map { it.id })
    }

    private fun tx(id: String, amount: Double, type: TransactionType, isCreditCard: Boolean, date: String) = TransactionEntity(
        id = id,
        date = date,
        description = id,
        amount = amount,
        categoryId = "other",
        type = type,
        isCreditCard = isCreditCard,
        effectiveDate = date,
        originalAmount = amount,
        originalCurrency = "EUR",
        paymentMethodId = if (isCreditCard) "rate" else "bank1",
    )
}
