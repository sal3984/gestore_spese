package com.expense.management.ui.screens

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Sposta il contenuto in alto di [amount] (per sovrapporlo all'intestazione) e toglie lo stesso spazio dal fondo.
 * Diverso da `offset`, che sposta solo il disegno e lascia un vuoto sotto.
 */
internal fun Modifier.overlapUp(amount: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = amount.roundToPx().coerceAtMost(placeable.height)
    layout(placeable.width, placeable.height - shift) { placeable.place(0, -shift) }
}

/**
 * Altezze misurate delle pagine di un pager con pagine di altezza diversa. Il pager segue l'altezza della pagina
 * visibile (interpolata durante lo swipe) invece di restare alto quanto la pagina piu' alta.
 */
internal class PagerPageHeights(private val heights: SnapshotStateMap<Int, Int>) {
    fun update(page: Int, height: Int) {
        heights[page] = height
    }

    /** Altezza in pixel per lo stato del pager, null finche' la pagina corrente non e' stata misurata. */
    fun heightFor(state: PagerState): Int? = heightFor(state.currentPage, state.currentPageOffsetFraction)

    /** [fraction] come `PagerState.currentPageOffsetFraction`: verso la pagina successiva se positiva. */
    fun heightFor(currentPage: Int, fraction: Float): Int? {
        val current = heights[currentPage] ?: return null
        if (fraction == 0f) return current
        val neighbour = heights[currentPage + if (fraction > 0f) 1 else -1] ?: return current
        return lerp(current.toFloat(), neighbour.toFloat(), abs(fraction)).roundToInt()
    }
}

@Composable
internal fun rememberPagerPageHeights(): PagerPageHeights = remember { PagerPageHeights(mutableStateMapOf()) }

/** Altezza del pager che segue la pagina visibile; nessun vincolo finche' non ci sono misure. */
@Composable
internal fun Modifier.followPageHeight(state: PagerState, heights: PagerPageHeights): Modifier {
    val px by remember(state, heights) { derivedStateOf { heights.heightFor(state) } }
    val density = LocalDensity.current
    return px?.let { this.height(with(density) { it.toDp() }) } ?: this
}
