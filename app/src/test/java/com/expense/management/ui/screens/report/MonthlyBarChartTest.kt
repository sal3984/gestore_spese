package com.expense.management.ui.screens.report

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.YearMonth

/** Il valore del mese scelto sta nella sua fascia sopra le barre: non copre il titolo e non esce dalla card. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "it")
class MonthlyBarChartTest {

    @get:Rule
    val compose = createComposeRule()

    private val months = listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 10), YearMonth.of(2026, 11))

    @Test
    fun selectedValueStaysBelowTheTitleAndInsideTheChart() {
        compose.setContent {
            Column(Modifier.width(320.dp)) {
                Text("Bilancio Report")
                MonthlyBarChart(
                    data = months.zip(listOf(250.0, 1100.0, 930.84)),
                    currencySymbol = "€",
                    isAmountHidden = false,
                    selectedMonth = months.last(),
                    onMonthSelected = {},
                )
            }
        }

        val title = compose.onNodeWithText("Bilancio Report").getUnclippedBoundsInRoot()
        val value = compose.onNodeWithText("€ 930,84").getUnclippedBoundsInRoot()
        assertTrue("valore sopra il titolo: $value / $title", value.top >= title.bottom)
        assertTrue("valore fuori dal grafico: $value", value.right <= 320.dp)
    }
}
