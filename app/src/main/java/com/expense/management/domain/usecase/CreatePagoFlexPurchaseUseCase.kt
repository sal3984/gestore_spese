package com.expense.management.domain.usecase

import com.expense.management.data.AmexPagoFlexPlanEntity
import com.expense.management.data.AmexStatementEntity
import com.expense.management.data.BillingCycleEntity
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.TransactionEntity
import com.expense.management.domain.model.AmexInstallmentStrategy
import com.expense.management.domain.model.CyclePaymentMode
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * Acquisto Amex messo subito su PagoFlex: l'acquisto si salva nel suo ciclo e il piano lo **marca**, puntando
 * a quel ciclo. L'importo resta una volta sola tra le spese del ciclo; il dovuto lo toglie e aggiunge le rate
 * ([CalculateAmexCycleDueUseCase]). Acquisto e piano in un'unica transazione: il piano non nasce mai senza
 * l'acquisto a cui punta. La prima rata scade con l'addebito del ciclo dell'acquisto, come sull'estratto Amex:
 * mai prima che quel ciclo chiuda.
 *
 * Una carta senza giorni di chiusura e addebito non assegna cicli: il piano va sull'estratto del mese
 * dell'acquisto, creato se manca, come prima della v25.
 */
class CreatePagoFlexPurchaseUseCase(
    private val repository: ExpenseRepository,
    private val saveTransaction: SaveTransactionUseCase = SaveTransactionUseCase(repository),
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    suspend operator fun invoke(purchase: TransactionEntity, installmentCount: Int): AmexPagoFlexPlanEntity =
        repository.withTransaction {
            saveTransaction(purchase)
            val cycleId = repository.getTransactionById(purchase.id)?.billingCycleId ?: monthStatementFor(purchase)
            val cycle = requireNotNull(repository.getBillingCycleById(cycleId)) { "ciclo $cycleId mancante" }
            val (plan, payments) = CreateAmexInstallmentPlanUseCase().execute(
                planId = UUID.randomUUID().toString(),
                cycleId = cycleId,
                transactionId = purchase.id,
                totalAmount = purchase.amount,
                startDate = cycle.dueDate,
                strategy = AmexInstallmentStrategy.FixedDuration(installmentCount),
            )
            repository.insertAmexPagoFlexPlan(plan)
            repository.insertAmexScheduledPayments(payments)
            plan
        }

    private suspend fun monthStatementFor(purchase: TransactionEntity): String {
        val cardId = requireNotNull(purchase.paymentMethodId ?: purchase.creditCardId) { "acquisto PagoFlex senza carta" }
        val purchaseDate = runCatching { LocalDate.parse(purchase.date) }.getOrNull() ?: today()
        val month = YearMonth.from(purchaseDate).toString()
        repository.getAmexStatementByMonth(cardId, month)?.let { return it.id }
        val statement = AmexStatementEntity(
            id = BillingCycleEntity.idFor(cardId, month),
            paymentMethodId = cardId,
            statementMonth = month,
            closingDate = YearMonth.from(purchaseDate).atEndOfMonth().toString(),
            paymentDueDate = purchaseDate.plusDays(DEFAULT_DUE_DAYS).toString(),
            paymentMode = CyclePaymentMode.SALDO.name,
        )
        repository.insertAmexStatement(statement, today())
        return statement.id
    }

    private companion object {
        const val DEFAULT_DUE_DAYS = 15L
    }
}
