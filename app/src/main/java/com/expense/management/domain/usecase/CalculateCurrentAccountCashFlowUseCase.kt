package com.expense.management.domain.usecase

import com.expense.management.data.InstallmentScheduledPaymentEntity
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.domain.model.CurrentAccountCashFlow
import java.time.LocalDate
import java.time.YearMonth

/**
 * Entrate e uscite del conto corrente nel mese. Le rate PagoFlex non sono uscite a parte: escono dal conto
 * dentro l'addebito unico del ciclo Amex, che e' una transazione come le altre.
 */
class CalculateCurrentAccountCashFlowUseCase {

    fun execute(
        transactions: List<TransactionEntity>,
        genericScheduledPayments: List<InstallmentScheduledPaymentEntity>,
        targetMonth: YearMonth,
    ): CurrentAccountCashFlow {
        val income = transactions
            .filter { it.type == TransactionType.INCOME && !it.isCreditCard }
            .filter { it.effectiveDate.inMonth(targetMonth) }
            .sumOf { it.amount }
        val transactionOutflow = transactions
            .filter { it.type == TransactionType.EXPENSE && !it.isCreditCard }
            .filter { it.effectiveDate.inMonth(targetMonth) }
            .sumOf { it.amount }
        val pendingGenericOutflow = genericScheduledPayments
            .filter { it.status == "PENDING" && it.expenseTransactionId == null && it.dueDate.inMonth(targetMonth) }
            .sumOf { it.amount }
        return CurrentAccountCashFlow(
            income = income,
            outflows = transactionOutflow + pendingGenericOutflow,
        )
    }

    private fun String.inMonth(month: YearMonth): Boolean = try {
        YearMonth.from(LocalDate.parse(this)) == month
    } catch (_: Exception) {
        false
    }
}
