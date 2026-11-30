package com.expense.management.ui.screens

import androidx.compose.runtime.mutableStateMapOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PagerPageHeightsTest {
    private val heights = PagerPageHeights(mutableStateMapOf()).apply {
        update(0, 1000)
        update(1, 400)
    }

    @Test
    fun `at rest the pager is as tall as the visible page`() {
        assertEquals(1000, heights.heightFor(0, 0f))
        assertEquals(400, heights.heightFor(1, 0f))
    }

    @Test
    fun `while swiping it moves between the two page heights`() {
        assertEquals(700, heights.heightFor(0, 0.5f))
        assertEquals(550, heights.heightFor(1, -0.25f))
    }

    @Test
    fun `an unmeasured page leaves the pager free`() {
        assertNull(heights.heightFor(2, 0f))
        assertEquals(400, heights.heightFor(1, 0.3f))
    }
}
