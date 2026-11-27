package com.expense.management.domain.usecase

import com.expense.management.data.ExpenseRepository
import com.expense.management.domain.model.CycleStatus
import java.time.LocalDate

/**
 * Addebiti carta in arrivo per il promemoria: cicli non ancora liquidati che scadono entro [LEAD_DAYS] giorni
 * (oggi escluso: oggi l'addebito avviene), con l'importo che l'addebito unico preleverà. Un ciclo a zero non avvisa.
 * La finestra, invece del giorno esatto, copre un worker partito in ritardo.
 */
class FindUpcomingChargesUseCase(
    private val repository: ExpenseRepository,
    private val calculateSettlement: CalculateCycleSettlementUseCase = CalculateCycleSettlementUseCase(repository),
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    data class UpcomingCharge(
        val cycleId: String,
        val cardId: String,
        val cardName: String,
        val amount: Double,
        val dueDate: LocalDate,
    )

    /** Promemoria da inviare ora e id da ricordare come gia' avvisati (solo quelli ancora nella finestra). */
    data class Reminders(val toNotify: List<UpcomingCharge>, val notifiedIds: Set<String>)

    suspend operator fun invoke(): List<UpcomingCharge> {
        val from = today()
        val until = from.plusDays(LEAD_DAYS)
        return repository.getAllBillingCycles()
            .filter { it.status != CycleStatus.PAID.name && it.settlementTransactionId == null }
            .mapNotNull { cycle ->
                val dueDate = runCatching { LocalDate.parse(cycle.dueDate) }.getOrNull() ?: return@mapNotNull null
                if (dueDate <= from || dueDate > until) return@mapNotNull null
                val amount = calculateSettlement(cycle).amount
                if (amount <= 0.0) return@mapNotNull null
                val cardName = repository.getPaymentMethodById(cycle.paymentMethodId)?.name.orEmpty()
                UpcomingCharge(cycle.id, cycle.paymentMethodId, cardName, amount, dueDate)
            }
            .sortedBy { it.dueDate }
    }

    /** Un promemoria per ciclo: si salta chi e' gia' stato avvisato, si dimentica chi e' uscito dalla finestra. */
    suspend fun reminders(alreadyNotified: Set<String>): Reminders {
        val upcoming = invoke()
        val toNotify = upcoming.filter { it.cycleId !in alreadyNotified }
        val stillInWindow = alreadyNotified.intersect(upcoming.map { it.cycleId }.toSet())
        return Reminders(toNotify, stillInWindow + toNotify.map { it.cycleId })
    }

    companion object {
        const val LEAD_DAYS = 2L
    }
}
