package com.expense.management.ui.format

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Cifre mostrate al posto dell'importo quando l'utente li nasconde. */
const val HIDDEN_AMOUNT = "•••••"

/** Segno meno tipografico: stessa larghezza del "+", non si confonde con un trattino. */
private const val MINUS = "−"

/**
 * Unico formato degli importi nell'app: simbolo prima, spazio, separatore delle migliaia e due decimali secondo la
 * lingua ("€ 1.950,00" in italiano, "€ 1,950.00" in inglese). Il segno sta davanti al simbolo ("−€ 39,99"); con
 * [signed] anche i positivi lo mostrano ("+€ 1.950,00"). Un importo che arrotondato vale zero non ha segno.
 * Con [hidden] le cifre sono sostituite da [HIDDEN_AMOUNT], senza segno.
 */
fun formatMoney(
    amount: Double,
    symbol: String,
    locale: Locale,
    hidden: Boolean = false,
    signed: Boolean = false,
): String {
    val prefix = if (symbol.isBlank()) "" else "$symbol "
    if (hidden) return "$prefix$HIDDEN_AMOUNT"
    val rounded = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP)
    val sign = when {
        rounded.signum() < 0 -> MINUS
        signed && rounded.signum() > 0 -> "+"
        else -> ""
    }
    val digits = DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(locale)).format(rounded.abs())
    return "$sign$prefix$digits"
}
