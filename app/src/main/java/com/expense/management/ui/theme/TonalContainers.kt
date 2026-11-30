package com.expense.management.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Superfici "container" di uno stile fisso, ricavate dai suoi colori. Senza, Material usa i grigio-viola di base
 * e card, liste e dialoghi escono dal colore dello stile.
 *
 * Ogni livello e' la superficie spostata verso un inchiostro tinto col primario (piu' scuro in chiaro, piu' chiaro
 * in scuro), con passi simili a quelli dei toni di Material 3: Lowest e' il piu' vicino allo sfondo, Highest il piu'
 * marcato.
 */
internal fun ColorScheme.withTonalContainers(dark: Boolean): ColorScheme {
    val ink = lerp(onSurface, primary, PRIMARY_TINT)
    fun step(fraction: Float) = lerp(surface, ink, fraction)
    return if (dark) {
        copy(
            surfaceContainerLowest = lerp(surface, Color.Black, 0.35f),
            surfaceContainerLow = step(0.04f),
            surfaceContainer = step(0.07f),
            surfaceContainerHigh = step(0.11f),
            surfaceContainerHighest = step(0.16f),
            surfaceDim = surface,
            surfaceBright = step(0.20f),
        )
    } else {
        copy(
            surfaceContainerLowest = lerp(surface, Color.White, 1f),
            surfaceContainerLow = step(0.03f),
            surfaceContainer = step(0.05f),
            surfaceContainerHigh = step(0.08f),
            surfaceContainerHighest = step(0.11f),
            surfaceDim = step(0.14f),
            surfaceBright = surface,
        )
    }
}

/** Quanto del primario entra nell'inchiostro: abbastanza per dare la tinta dello stile, non per colorare le card. */
private const val PRIMARY_TINT = 0.3f
