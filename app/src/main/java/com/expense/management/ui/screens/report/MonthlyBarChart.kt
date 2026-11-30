package com.expense.management.ui.screens.report

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expense.management.ui.format.formatMoney
import com.expense.management.ui.theme.flowColors
import java.time.YearMonth
import java.time.format.TextStyle
import androidx.compose.ui.text.intl.Locale as ComposeLocale

@Composable
fun MonthlyBarChart(
    modifier: Modifier = Modifier,
    data: List<Pair<YearMonth, Double>>,
    currencySymbol: String,
    isAmountHidden: Boolean,
    selectedMonth: YearMonth?,
    onMonthSelected: (YearMonth) -> Unit,
) {
    val locale = ComposeLocale.current.platformLocale
    if (data.isEmpty()) return

    val scale = remember(data) { BalanceScale.of(data.map { it.second }) }
    val flow = flowColors()
    val selectedIndex = data.indexOfFirst { it.first == selectedMonth }

    Column(modifier = modifier.fillMaxWidth()) {
        // Fascia riservata al valore del mese scelto: sopra le barre, mai sopra il titolo della card
        Box(modifier = Modifier.fillMaxWidth().height(TOOLTIP_HEIGHT)) {
            if (selectedIndex >= 0) {
                val balance = data[selectedIndex].second
                val bias = if (data.size == 1) 0f else -1f + 2f * selectedIndex / (data.size - 1)
                MonthValue(
                    label = data[selectedIndex].first.month.getDisplayName(TextStyle.SHORT, locale).uppercase(locale),
                    value = formatMoney(balance, currencySymbol, locale, isAmountHidden),
                    color = flow.forAmount(balance, neutral = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.align(BiasAlignment(bias, 0f)),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(CHART_HEIGHT),
            verticalAlignment = Alignment.Bottom,
        ) {
            data.forEachIndexed { index, (month, balance) ->
                val isSelected = index == selectedIndex
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onMonthSelected(month) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        // Meta' sopra lo zero: c'e' solo se qualche mese e' positivo
                        if (scale.positiveShare > 0f) {
                            BarHalf(
                                share = scale.positiveShare,
                                fraction = if (balance > 0) scale.barFraction(balance) else 0f,
                                color = flow.income.copy(alpha = if (isSelected) 1f else UNSELECTED_ALPHA),
                                up = true,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                        if (scale.negativeShare > 0f) {
                            BarHalf(
                                share = scale.negativeShare,
                                fraction = if (balance < 0) scale.barFraction(balance) else 0f,
                                color = flow.expense.copy(alpha = if (isSelected) 1f else UNSELECTED_ALPHA),
                                up = false,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = month.month.getDisplayName(TextStyle.NARROW, locale).uppercase(locale),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Meta' del grafico (sopra o sotto lo zero) con la barra di un mese, alta [fraction] della meta'. */
@Composable
private fun ColumnScope.BarHalf(share: Float, fraction: Float, color: Color, up: Boolean) {
    Box(
        modifier = Modifier.weight(share).fillMaxWidth().padding(horizontal = 4.dp),
        contentAlignment = if (up) Alignment.BottomCenter else Alignment.TopCenter,
    ) {
        if (fraction > 0f) {
            val corner = RoundedCornerShape(
                topStart = if (up) 6.dp else 0.dp,
                topEnd = if (up) 6.dp else 0.dp,
                bottomStart = if (up) 0.dp else 6.dp,
                bottomEnd = if (up) 0.dp else 6.dp,
            )
            Box(Modifier.fillMaxHeight(fraction).fillMaxWidth().clip(corner).background(color))
        }
    }
}

/** Mese scelto e il suo saldo, sopra la sua barra. */
@Composable
private fun MonthValue(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

private val TOOLTIP_HEIGHT = 40.dp
private val CHART_HEIGHT = 180.dp
private const val UNSELECTED_ALPHA = 0.4f
