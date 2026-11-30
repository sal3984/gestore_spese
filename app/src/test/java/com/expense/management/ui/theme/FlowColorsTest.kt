package com.expense.management.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Entrate e uscite con un solo colore ciascuna, leggibile in ogni stile, chiaro e scuro. */
class FlowColorsTest {

    private fun contrast(a: Color, b: Color): Float {
        val hi = max(a.luminance(), b.luminance())
        val lo = min(a.luminance(), b.luminance())
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @ParameterizedTest(name = "{0} scuro={1}")
    @MethodSource("schemes")
    fun `income and expense are readable and distinct`(style: AppStyle, dark: Boolean) {
        val scheme = staticColorScheme(style, dark)
        val flow = scheme.flowColors()
        assertNotEquals(flow.income, flow.expense)
        assertTrue(contrast(flow.income, scheme.surface) >= 3f, "$style/$dark: entrate sulla superficie")
        assertTrue(contrast(flow.expense, scheme.surface) >= 3f, "$style/$dark: uscite sulla superficie")
        assertTrue(contrast(flow.onIncomeContainer, flow.incomeContainer) >= 4.5f, "$style/$dark: casella entrate")
        assertTrue(contrast(flow.onExpenseContainer, flow.expenseContainer) >= 4.5f, "$style/$dark: casella uscite")
    }

    @Test
    fun `a signed amount takes the color of its direction`() {
        val flow = staticColorScheme(AppStyle.NORDIC, dark = false).flowColors()
        assertEquals(flow.income, flow.forAmount(10.0, Color.Gray))
        assertEquals(flow.expense, flow.forAmount(-0.01, Color.Gray))
        assertEquals(Color.Gray, flow.forAmount(0.0, Color.Gray))
    }

    @Test
    fun `income and expense choices in the UI go through flowColors`() {
        val roots = listOf("ui", "utils").map { File("src/main/java/com/expense/management/$it") }
        val files = roots.flatMap { root -> root.walkTopDown().filter { it.extension == "kt" }.toList() }
        assertTrue(files.size > 30, "sorgenti non trovati")
        // Una riga che decide tra entrata e uscita e prende un colore diretto dal tema
        val direct = Regex("""(INCOME|isIncome|isPositive|dailyTotal|totalIncome|totalExpense).*colorScheme\.(primary|secondary|error)""")
        val offenders = files.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line -> if (direct.containsMatchIn(line)) "${file.name}:${i + 1}" else null }
        }
        assertEquals(emptyList<String>(), offenders)
    }

    companion object {
        @JvmStatic
        fun schemes() = AppStyle.entries.flatMap { listOf(Arguments.of(it, false), Arguments.of(it, true)) }
    }
}
