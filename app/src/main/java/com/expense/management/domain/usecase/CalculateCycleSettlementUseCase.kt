package com.expense.management.domain.usecase

import com.expense.management.data.AmexPagoFlexScheduledPaymentEntity
import com.expense.management.data.BillingCycleEntity
import com.expense.management.data.ExpenseRepository
import com.expense.management.domain.model.CycleDueBreakdown
import com.expense.management.domain.model.CyclePaymentMode
import com.expense.management.domain.model.InstallmentStatus
import com.expense.management.domain.model.PaymentProvider
import java.time.LocalDate

/**
 * Quanto addebitare sul conto per un ciclo, con l'addebito unico alla scadenza o con "Allinea".
 * Carta a saldo: spese meno accrediti. Amex: [CalculateAmexCycleDueUseCase], con le rate PagoFlex del mese
 * che l'addebito paga; [Settlement.installments] sono quelle da segnare pagate con lo stesso addebito.
 */
class CalculateCycleSettlementUseCase(private val repository: ExpenseRepository) {

    data class Settlement(val amount: Double, val installments: List<AmexPagoFlexScheduledPaymentEntity>)

    private val amexDue = CalculateAmexCycleDueUseCase()

    /** [settlementId]: addebito gia' esistente del ciclo, le cui rate restano incluse anche se gia' segnate pagate. */
    suspend operator fun invoke(cycle: BillingCycleEntity, settlementId: String? = null): Settlement {
        val totals = repository.getBillingCycleTotals(cycle.id)
        val isAmex = repository.getPaymentMethodById(cycle.paymentMethodId)?.provider == PaymentProvider.CREDIT_CARD_AMEX
        val dueDate = runCatching { LocalDate.parse(cycle.dueDate) }.getOrNull()
        if (!isAmex || dueDate == null) {
            return Settlement(
                amount = CycleDueBreakdown(
                    purchases = totals.purchases.coerceAtLeast(0.0),
                    credits = totals.credits.coerceAtLeast(0.0),
                ).totalDue,
                installments = emptyList(),
            )
        }
        // Rate non ancora pagate, o pagate proprio da questo addebito (riallineamento)
        val payable = repository.getAmexPagoFlexPlansForPaymentMethod(cycle.paymentMethodId)
            .flatMap { repository.getAmexScheduledPaymentsForPlan(it.id) }
            .filter { it.status == InstallmentStatus.PENDING || (settlementId != null && it.expenseTransactionId == settlementId) }
        val due = amexDue.execute(
            purchases = totals.purchases,
            credits = totals.credits,
            dueDate = dueDate,
            movedPlans = repository.getAmexPagoFlexPlansForStatement(cycle.id),
            scheduledPayments = payable,
            carriedForward = cycle.carriedForward ?: 0.0,
            interest = repository.getAmexRevolvingStateForStatement(cycle.id)?.interestCharged ?: 0.0,
            mode = CyclePaymentMode.safeValueOf(cycle.paymentMode) ?: CyclePaymentMode.SALDO,
            chosenAmount = cycle.chosenAmount,
        )
        return Settlement(due.charge, amexDue.installmentsDueWith(dueDate, payable))
    }
}

/**
 * Segna pagate con [settlementId] le rate PagoFlex incluse in un addebito e riallinea paidCount dei loro piani.
 * Usata dall'addebito alla scadenza e da "Allinea".
 */
internal suspend fun ExpenseRepository.markInstallmentsPaidBy(
    settlementId: String,
    installments: List<AmexPagoFlexScheduledPaymentEntity>,
) {
    installments.forEach { markAmexScheduledPaymentAsPaid(it.id, settlementId) }
    installments.map { it.planId }.distinct().forEach { planId ->
        updateAmexPagoFlexPaidCount(planId, getAmexScheduledPaymentsForPlan(planId).count { it.status == InstallmentStatus.PAID })
    }
}
