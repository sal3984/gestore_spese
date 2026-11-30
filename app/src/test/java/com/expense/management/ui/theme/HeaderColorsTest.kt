package com.expense.management.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import kotlin.math.max
import kotlin.math.min

/** Intestazione di Dashboard e Report leggibile, e scura nel tema scuro, per ogni stile. */
class HeaderColorsTest {

    private fun contrast(a: Color, b: Color): Float {
        val hi = max(a.luminance(), b.luminance())
        val lo = min(a.luminance(), b.luminance())
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @ParameterizedTest
    @EnumSource(AppStyle::class)
    fun `dark headers are dark surfaces with readable text`(style: AppStyle) {
        val scheme = staticColorScheme(style, dark = true)
        listOf(scheme.dashboardHeaderColors(), scheme.reportHeaderColors()).forEach { header ->
            assertTrue(header.top.luminance() < 0.1f, "$style: intestazione troppo chiara ${header.top}")
            assertTrue(contrast(header.content, header.top) >= 4.5f, "$style: testo poco leggibile")
            assertTrue(contrast(header.accent, header.top) >= 3f, "$style: importo poco leggibile")
        }
    }

    @ParameterizedTest
    @EnumSource(AppStyle::class)
    fun `light headers keep the colored block of the style`(style: AppStyle) {
        val scheme = staticColorScheme(style, dark = false)
        assertEquals(scheme.primary, scheme.dashboardHeaderColors().top)
        assertEquals(scheme.primaryContainer, scheme.reportHeaderColors().top)
        assertTrue(contrast(scheme.dashboardHeaderColors().content, scheme.primary) >= 4.5f, "$style: dashboard")
        assertTrue(contrast(scheme.reportHeaderColors().content, scheme.primaryContainer) >= 4.5f, "$style: report")
    }
}
