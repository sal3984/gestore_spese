package com.expense.management.ui.screens.report

import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Intervallo del report come si legge: "Novembre 2026" per un mese, "Set – Nov 2026" nello stesso anno,
 * "Nov 2025 – Feb 2026" a cavallo di due anni.
 */
fun reportRangeLabel(start: YearMonth, end: YearMonth, locale: Locale): String {
    fun YearMonth.fmt(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, locale)).replaceFirstChar { it.titlecase(locale) }
    return when {
        start == end -> start.fmt("LLLL yyyy")
        start.year == end.year -> "${start.fmt("LLL")} – ${end.fmt("LLL yyyy")}"
        else -> "${start.fmt("LLL yyyy")} – ${end.fmt("LLL yyyy")}"
    }.replace(".", "")
}

/**
 * Scala del grafico dei saldi mensili. Lo spazio sopra e sotto lo zero e' proporzionale al saldo piu' alto e piu'
 * basso: senza mesi negativi l'asse sta in fondo e le barre usano tutta l'altezza.
 */
data class BalanceScale(val maxPositive: Double, val maxNegative: Double) {
    private val span = maxPositive + maxNegative

    /** Quota dell'altezza sopra lo zero (0..1). */
    val positiveShare: Float = if (span > 0) (maxPositive / span).toFloat() else 1f

    /** Quota dell'altezza sotto lo zero (0..1). */
    val negativeShare: Float = 1f - positiveShare

    /** Altezza della barra rispetto alla sua meta' del grafico (sopra o sotto lo zero). */
    fun barFraction(balance: Double): Float = when {
        balance > 0 && maxPositive > 0 -> (balance / maxPositive).toFloat()
        balance < 0 && maxNegative > 0 -> (abs(balance) / maxNegative).toFloat()
        else -> 0f
    }.coerceIn(0f, 1f)

    companion object {
        fun of(balances: List<Double>) = BalanceScale(
            maxPositive = balances.maxOfOrNull { it.coerceAtLeast(0.0) } ?: 0.0,
            maxNegative = balances.maxOfOrNull { (-it).coerceAtLeast(0.0) } ?: 0.0,
        )
    }
}
