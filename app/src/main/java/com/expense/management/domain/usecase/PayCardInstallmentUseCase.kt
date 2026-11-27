package com.expense.management.domain.usecase

import com.expense.management.data.ExpenseRepository
import com.expense.management.domain.model.ActiveCreditCard
import java.time.LocalDate

/**
 * Pagamenti manuali delle carte a rate: le righe generate e lo stato della rata si scrivono in una sola
 * transazione, cosi' un errore a meta' non lascia uscite sul conto senza la rata segnata pagata.
 */
class PayCardInstallmentUseCase(
    private val repository: ExpenseRepository,
    private val generatePayment: GenerateCreditCardPaymentUseCase = GenerateCreditCardPaymentUseCase(),
) {
    /** Versamento libero sulla carta. */
    suspend fun payAmount(card: ActiveCreditCard, amount: Double, date: LocalDate) = repository.withTransaction {
        generatePayment.execute(card, amount, date, repository.getAllCategories())
            .forEach { repository.insertTransaction(it) }
    }

    /** Prossima rata in attesa del piano: pagata, collegata alla sua uscita, paidCount ricalcolato. */
    suspend fun payNext(planId: String, card: ActiveCreditCard, date: LocalDate) = repository.withTransaction {
        val nextPayment = repository.getNextPendingScheduledPayment(planId) ?: return@withTransaction
        val transactions = generatePayment.execute(card, nextPayment.amount, date, repository.getAllCategories())
        transactions.forEach { repository.insertTransaction(it) }
        repository.updateScheduledPaymentStatus(nextPayment.id, "PAID", transactions.firstOrNull()?.id)
        val paidCount = repository.getScheduledPaymentsByPlan(planId).count { it.status == "PAID" }
        repository.updateInstallmentPlanPaidCount(planId, paidCount)
    }
}
