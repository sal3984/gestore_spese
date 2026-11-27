package com.expense.management.domain.usecase

import com.expense.management.data.AmexPagoFlexPlanEntity
import com.expense.management.data.AmexPagoFlexScheduledPaymentEntity
import com.expense.management.domain.model.AmexCycleDue
import com.expense.management.domain.model.CycleDueBreakdown
import com.expense.management.domain.model.CyclePaymentMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * Dovuto di un ciclo Amex ricavato dalle transazioni, al posto dei contatori di amex_statements:
 * spese - accrediti - acquisti spostati su PagoFlex + rate PagoFlex in scadenza + revolving e interessi.
 *
 * Le rate contano nel ciclo il cui addebito cade nello stesso mese della loro scadenza: le date delle rate
 * non coincidono sempre con il giorno di addebito della carta.
 */
class CalculateAmexCycleDueUseCase {

    fun execute(
        purchases: Double,
        credits: Double,
        dueDate: LocalDate,
        // Piani PagoFlex nati da acquisti di questo ciclo: il loro importo non si paga ora ma a rate
        movedPlans: List<AmexPagoFlexPlanEntity>,
        // Rate di tutti i piani della carta: si prendono quelle in scadenza nel mese dell'addebito
        scheduledPayments: List<AmexPagoFlexScheduledPaymentEntity>,
        carriedForward: Double = 0.0,
        interest: Double = 0.0,
        mode: CyclePaymentMode = CyclePaymentMode.SALDO,
        chosenAmount: Double? = null,
    ): AmexCycleDue {
        val installmentsDue = installmentsDueWith(dueDate, scheduledPayments).sumOf { it.amount }
        val positivePurchases = purchases.coerceAtLeast(0.0)
        val breakdown = CycleDueBreakdown(
            purchases = positivePurchases,
            credits = credits.coerceAtLeast(0.0),
            // Un piano non puo' spostare piu' di quanto il ciclo abbia speso
            movedToInstallments = movedPlans.sumOf { it.totalAmount }.coerceIn(0.0, positivePurchases),
            installmentsDue = installmentsDue.coerceAtLeast(0.0),
            revolvingDue = carriedForward.coerceAtLeast(0.0),
            interest = interest.coerceAtLeast(0.0),
        )
        val eligible = AmexCycleDue(breakdown, mode, revolvingPaid = 0.0).revolvingEligible
        val revolvingPaid = when (mode) {
            CyclePaymentMode.SALDO -> eligible
            CyclePaymentMode.FIXED -> (chosenAmount ?: eligible).coerceIn(0.0, eligible)
            CyclePaymentMode.MINIMUM -> eligible * MINIMUM_RATE
            CyclePaymentMode.PAGOFLEX_ONLY -> 0.0
        }
        return AmexCycleDue(breakdown, mode, revolvingPaid)
    }

    /** Le rate pagate con l'addebito che cade in [dueDate]: quelle in scadenza nello stesso mese. */
    fun installmentsDueWith(
        dueDate: LocalDate,
        scheduledPayments: List<AmexPagoFlexScheduledPaymentEntity>,
    ): List<AmexPagoFlexScheduledPaymentEntity> {
        val dueMonth = YearMonth.from(dueDate)
        return scheduledPayments.filter { runCatching { YearMonth.from(LocalDate.parse(it.dueDate)) }.getOrNull() == dueMonth }
    }

    companion object {
        /** Quota minima della parte rimanente, come nelle proiezioni Amex esistenti. */
        const val MINIMUM_RATE = 0.05
    }
}
