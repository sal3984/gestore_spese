package com.expense.management.domain.usecase

import com.expense.management.data.ExpenseRepository
import com.expense.management.data.InstallmentScheduledPaymentEntity
import com.expense.management.data.toActiveCreditCard
import com.expense.management.domain.model.InstallmentStatus
import java.time.LocalDate

/**
 * Paga le rate scadute dei piani delle carte a rate, anche dei mesi in cui l'app era chiusa: uscita sul conto,
 * rata PAID collegata all'uscita, paidCount ricalcolato. Idempotente: ogni rata ha un'uscita con sourceRef
 * `installment:<id rata>`; se c'e' gia' (es. app chiusa a meta' o due esecuzioni sovrapposte) viene solo ricollegata.
 */
class SyncInstallmentOutflowsUseCase(
    private val repository: ExpenseRepository,
    private val generatePayment: GenerateCreditCardPaymentUseCase = GenerateCreditCardPaymentUseCase(),
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    /** Numero di rate segnate pagate. */
    suspend operator fun invoke(): Int {
        var paid = 0
        for (plan in repository.getAllInstallmentPlans()) {
            // Stessa regola della UI: una carta che l'app non mostra non genera uscite
            val card = repository.getPaymentMethodById(plan.paymentMethodId)
                ?.toActiveCreditCard(repository.getCreditCardDetail(plan.paymentMethodId))
                ?: continue
            val dueIds = repository.getScheduledPaymentsByPlan(plan.id)
                .filter { it.isUnpaid() && it.dueDateOrNull()?.isAfter(today()) == false }
                .map { it.id }
            if (dueIds.isEmpty()) continue
            repository.withTransaction {
                // Riletta dentro la transazione: un'altra esecuzione puo' averla appena pagata
                val payments = repository.getScheduledPaymentsByPlan(plan.id).filter { it.id in dueIds && it.isUnpaid() }
                if (payments.isEmpty()) return@withTransaction
                val categories = repository.getAllCategories()
                for (payment in payments) {
                    val sourceRef = outflowRef(payment.id)
                    val outflowId = repository.getTransactionBySourceRef(sourceRef)?.id
                        ?: generatePayment.execute(card, payment.amount, requireNotNull(payment.dueDateOrNull()), categories, sourceRef)
                            .onEach { repository.insertTransaction(it) }
                            .first().id
                    repository.updateScheduledPaymentStatus(payment.id, InstallmentStatus.PAID, outflowId)
                    paid++
                }
                val paidCount = repository.getScheduledPaymentsByPlan(plan.id).count { it.status == InstallmentStatus.PAID }
                repository.updateInstallmentPlanPaidCount(plan.id, paidCount)
            }
        }
        return paid
    }

    private fun InstallmentScheduledPaymentEntity.isUnpaid() =
        status == InstallmentStatus.PENDING && expenseTransactionId == null

    private fun InstallmentScheduledPaymentEntity.dueDateOrNull(): LocalDate? =
        runCatching { LocalDate.parse(dueDate) }.getOrNull()

    companion object {
        /** sourceRef dell'uscita dal conto che paga una rata. */
        fun outflowRef(scheduledPaymentId: String): String = "installment:$scheduledPaymentId"
    }
}
