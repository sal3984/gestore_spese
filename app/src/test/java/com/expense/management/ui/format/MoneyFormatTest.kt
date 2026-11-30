package com.expense.management.ui.format

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.Locale

class MoneyFormatTest {
    private val it = Locale.ITALY
    private val en = Locale.US

    @Test
    fun `thousands separator and decimals follow the language`() {
        assertEquals("€ 1.950,00", formatMoney(1950.0, "€", it))
        assertEquals("€ 1,950.00", formatMoney(1950.0, "€", en))
        assertEquals("€ 1.234.567,89", formatMoney(1_234_567.89, "€", it))
        assertEquals("€ 0,50", formatMoney(0.5, "€", it))
    }

    @Test
    fun `negative amounts put a real minus before the symbol`() {
        assertEquals("−€ 39,99", formatMoney(-39.99, "€", it))
        assertEquals("−€ 1,000.00", formatMoney(-1000.0, "€", en))
    }

    @Test
    fun `signed shows plus on positives only`() {
        assertEquals("+€ 1.950,00", formatMoney(1950.0, "€", it, signed = true))
        assertEquals("−€ 39,99", formatMoney(-39.99, "€", it, signed = true))
        assertEquals("€ 0,00", formatMoney(0.0, "€", it, signed = true))
    }

    @Test
    fun `an amount that rounds to zero has no sign`() {
        assertEquals("€ 0,00", formatMoney(-0.004, "€", it))
        assertEquals("€ 0,00", formatMoney(-0.0, "€", it, signed = true))
    }

    @Test
    fun `rounds half up like the old format`() {
        assertEquals("€ 2,68", formatMoney(2.675, "€", it))
        assertEquals("€ 0,13", formatMoney(0.125, "€", it))
    }

    @Test
    fun `hidden replaces the digits and the sign`() {
        assertEquals("€ •••••", formatMoney(-39.99, "€", it, hidden = true, signed = true))
    }

    @Test
    fun `blank symbol leaves no leading space`() {
        assertEquals("1.950,00", formatMoney(1950.0, "", it))
        assertEquals("−5,00", formatMoney(-5.0, " ", it))
    }
}
