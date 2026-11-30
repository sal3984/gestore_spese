package com.expense.management.ui.screens.report

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.YearMonth
import java.util.Locale

class ReportFormatTest {
    private val it = Locale.ITALY

    @Test
    fun `range label for one month, one year and across years`() {
        assertEquals("Novembre 2026", reportRangeLabel(YearMonth.of(2026, 11), YearMonth.of(2026, 11), it))
        assertEquals("Set – Nov 2026", reportRangeLabel(YearMonth.of(2026, 9), YearMonth.of(2026, 11), it))
        assertEquals("Nov 2025 – Feb 2026", reportRangeLabel(YearMonth.of(2025, 11), YearMonth.of(2026, 2), it))
        assertEquals("Sep – Nov 2026", reportRangeLabel(YearMonth.of(2026, 9), YearMonth.of(2026, 11), Locale.US))
    }

    @Test
    fun `without negative months the axis sits at the bottom`() {
        val scale = BalanceScale.of(listOf(100.0, 400.0, 200.0))
        assertEquals(1f, scale.positiveShare)
        assertEquals(0f, scale.negativeShare)
        assertEquals(0.5f, scale.barFraction(200.0))
    }

    @Test
    fun `negative months take space proportional to their size`() {
        val scale = BalanceScale.of(listOf(300.0, -100.0))
        assertEquals(0.75f, scale.positiveShare)
        assertEquals(0.25f, scale.negativeShare)
        assertEquals(1f, scale.barFraction(-100.0))
        assertEquals(1f, scale.barFraction(300.0))
    }

    @Test
    fun `all negative or all zero`() {
        assertEquals(0f, BalanceScale.of(listOf(-50.0, -10.0)).positiveShare)
        val zero = BalanceScale.of(listOf(0.0))
        assertEquals(1f, zero.positiveShare)
        assertEquals(0f, zero.barFraction(0.0))
    }
}
