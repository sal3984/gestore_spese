package com.expense.management.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * Colori dell'intestazione di Dashboard e Report. In chiaro il blocco colorato del tema; in scuro una superficie
 * tonale con l'importo in accento, perche' il "primary" scuro e' un colore chiaro e l'intestazione abbaglierebbe.
 */
@Immutable
data class HeaderColors(
    /** Inizio del gradiente (in alto). */
    val top: Color,
    /** Fine del gradiente (in basso, sotto la card che si sovrappone). */
    val bottom: Color,
    /** Testi e icone. */
    val content: Color,
    /** Importo principale. */
    val accent: Color,
)

/** true se lo schema e' scuro: deciso dallo sfondo, vale anche per i colori dinamici di Material You. */
fun ColorScheme.isDark(): Boolean = background.luminance() < 0.5f

/**
 * Superficie del tema tinta col suo primario: gli stili fissi non definiscono i surfaceContainer, che ricadrebbero
 * sul grigio di base di Material invece che sui colori dello stile.
 */
private fun ColorScheme.headerSurface(): Color = surfaceColorAtElevation(HEADER_TONAL_ELEVATION)

private val HEADER_TONAL_ELEVATION = 6.dp

fun ColorScheme.dashboardHeaderColors(): HeaderColors = if (isDark()) {
    HeaderColors(top = headerSurface(), bottom = background, content = onSurface, accent = primary)
} else {
    HeaderColors(top = primary, bottom = primaryContainer, content = onPrimary, accent = onPrimary)
}

fun ColorScheme.reportHeaderColors(): HeaderColors = if (isDark()) {
    HeaderColors(top = headerSurface(), bottom = headerSurface(), content = onSurface, accent = primary)
} else {
    HeaderColors(top = primaryContainer, bottom = primaryContainer, content = onPrimaryContainer, accent = onPrimaryContainer)
}

@Composable
@ReadOnlyComposable
fun dashboardHeaderColors(): HeaderColors = MaterialTheme.colorScheme.dashboardHeaderColors()

@Composable
@ReadOnlyComposable
fun reportHeaderColors(): HeaderColors = MaterialTheme.colorScheme.reportHeaderColors()
