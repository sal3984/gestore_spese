package com.expense.management.domain.usecase

import com.expense.management.data.InstallmentScheduledPaymentEntity
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.domain.model.CurrentAccountCashFlow
import com.expense.management.domain.model.CycleCharge
import com.expense.management.domain.model.InstallmentStatus
import java.time.LocalDate
import java.time.YearMonth

/**
 * Entrate e uscite del conto corrente nel mese. Le rate PagoFlex non sono uscite a parte: escono dal conto
 * dentro l'addebito unico del ciclo Amex, che e' una transazione come le altre.
 * Un ciclo carta non ancora saldato non ha ancora il suo addebito sul conto: esce come [cardCharges] nel mese della
 * scadenza. Quando l'addebito viene scritto il ciclo e' saldato e non e' piu' tra i [cardCharges]: mai contato due volte.
 * Tra i [cardCharges] ci sono anche i cicli a saldo pagati prima dell'aggiornamento, che un addebito scritto non ce l'hanno.
 */
class CalculateCurrentAccountCashFlowUseCase {

    fun execute(
        transactions: List<TransactionEntity>,
        genericScheduledPayments: List<InstallmentScheduledPaymentEntity>,
        targetMonth: YearMonth,
        cardCharges: List<CycleCharge> = emptyList(),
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
            .filter { it.status == InstallmentStatus.PENDING && it.expenseTransactionId == null && it.dueDate.inMonth(targetMonth) }
            .sumOf { it.amount }
        val upcomingCardCharges = cardCharges
            .filter { it.amount > 0.0 && YearMonth.from(it.dueDate) == targetMonth }
            .sumOf { it.amount }
        return CurrentAccountCashFlow(
            income = income,
            outflows = transactionOutflow + pendingGenericOutflow + upcomingCardCharges,
        )
    }

    private fun String.inMonth(month: YearMonth): Boolean = try {
        YearMonth.from(LocalDate.parse(this)) == month
    } catch (_: Exception) {
        false
    }
}
