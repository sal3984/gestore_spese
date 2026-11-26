package com.expense.management.domain.model

import kotlin.math.roundToLong

/**
 * Quanto addebitare per un ciclo di una carta Amex e cosa resta sulla carta.
 * Le rate PagoFlex in scadenza e gli interessi si pagano sempre; la modalita' decide quanto della parte
 * rimanente (spese del ciclo non spostate su PagoFlex + residuo revolving precedente) si paga ora.
 */
data class AmexCycleDue(
    val breakdown: CycleDueBreakdown,
    val mode: CyclePaymentMode,
    /** Parte della quota rimanente pagata con questo addebito. */
    val revolvingPaid: Double,
) {
    /** Spese non spostate su PagoFlex piu' il residuo revolving portato dai cicli precedenti. */
    val revolvingEligible: Double
        get() = cents(
            (breakdown.purchases - breakdown.credits - breakdown.movedToInstallments + breakdown.revolvingDue)
                .coerceAtLeast(0.0),
        )

    /** L'addebito sul conto: rate in scadenza, interessi e la quota scelta della parte rimanente. */
    val charge: Double
        get() = cents(breakdown.installmentsDue + breakdown.interest + revolvingPaid)

    /** Quanto resta da pagare nei cicli successivi. */
    val carriedForward: Double
        get() = cents((revolvingEligible - revolvingPaid).coerceAtLeast(0.0))

    private fun cents(value: Double): Double = (value * 100).roundToLong() / 100.0
}
