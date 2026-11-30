package com.expense.management.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * Colori semantici di entrate e uscite, uguali in tutta l'app (riepilogo, lista, intestazioni dei giorni, report,
 * grafico): entrate nel colore principale del tema, uscite nel colore di errore.
 */
@Immutable
data class FlowColors(
    val income: Color,
    val incomeContainer: Color,
    val onIncomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val onExpenseContainer: Color,
) {
    /** Colore del testo di un importo con segno: positivo entrata, negativo uscita, zero neutro. */
    fun forAmount(amount: Double, neutral: Color): Color = when {
        amount > 0 -> income
        amount < 0 -> expense
        else -> neutral
    }
}

fun ColorScheme.flowColors(): FlowColors = FlowColors(
    income = primary,
    incomeContainer = primaryContainer,
    onIncomeContainer = onPrimaryContainer,
    expense = error,
    expenseContainer = errorContainer,
    onExpenseContainer = onErrorContainer,
)

@Composable
@ReadOnlyComposable
fun flowColors(): FlowColors = MaterialTheme.colorScheme.flowColors()
