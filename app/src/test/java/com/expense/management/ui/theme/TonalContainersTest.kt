package com.expense.management.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import kotlin.math.max
import kotlin.math.min

/** Card, liste e dialoghi degli stili fissi nei colori dello stile, non nel grigio-viola di base di Material. */
class TonalContainersTest {

    private fun contrast(a: Color, b: Color): Float {
        val hi = max(a.luminance(), b.luminance())
        val lo = min(a.luminance(), b.luminance())
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @ParameterizedTest(name = "{0} scuro={1}")
    @MethodSource("schemes")
    fun `containers come from the style, step away from the surface and keep text readable`(style: AppStyle, dark: Boolean) {
        val scheme = staticColorScheme(style, dark)
        val baseline = if (dark) darkColorScheme() else lightColorScheme()
        val levels = listOf(
            scheme.surfaceContainerLow,
            scheme.surfaceContainer,
            scheme.surfaceContainerHigh,
            scheme.surfaceContainerHighest,
        )

        val fromBaseline = levels.filter { it in listOf(baseline.surfaceContainerLow, baseline.surfaceContainer, baseline.surfaceContainerHigh, baseline.surfaceContainerHighest) }
        assertEquals(emptyList<Color>(), fromBaseline, "$style/$dark: container di base di Material")

        // Ogni livello piu' lontano dalla superficie del precedente
        val distance = levels.map { contrast(it, scheme.surface) }
        assertEquals(distance.sorted(), distance, "$style/$dark: livelli fuori ordine $distance")
        assertTrue(distance.zipWithNext().all { (a, b) -> b > a }, "$style/$dark: livelli uguali")

        levels.forEach { assertTrue(contrast(scheme.onSurface, it) >= 4.5f, "$style/$dark: testo poco leggibile su $it") }
        assertTrue(contrast(scheme.onSurfaceVariant, scheme.surfaceContainerHighest) >= 3f, "$style/$dark: testo secondario")
    }

    companion object {
        @JvmStatic
        fun schemes() = AppStyle.entries.flatMap { listOf(Arguments.of(it, false), Arguments.of(it, true)) }
    }
}
