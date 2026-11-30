package com.expense.management.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

/** Icone coerenti: niente "$" in un'app multi-valuta, tab con icone che dicono cosa aprono, voci Impostazioni uniformi. */
@DisplayName("Icone coerenti")
class IconConsistencyTest {

    private val root = File("src/main/java/com/expense/management")

    private fun sources() = root.walkTopDown().filter { it.extension == "kt" }.toList()

    @Test
    fun `no dollar icon anywhere`() {
        val files = sources()
        assertTrue(files.size > 30, "sorgenti non trovati in ${root.absolutePath}")
        assertEquals(emptyList<String>(), files.filter { "Icons.Default.AttachMoney" in it.readText() }.map { it.name })
    }

    @Test
    fun `bottom bar tabs use home and chart icons`() {
        val bar = File(root, "ui/navigation/AppBottomBar.kt").readText()
        assertTrue("Icons.Default.Home" in bar)
        assertTrue("Icons.Default.BarChart" in bar)
        assertFalse("Icons.Default.Download" in bar, "il Report non e' un download")
        assertFalse("Icons.Default.DateRange" in bar, "la Dashboard non e' un calendario")
    }

    @Test
    fun `settings entries all use the single settings item`() {
        val settings = File(root, "ui/screens/SettingsScreen.kt").readText()
        assertEquals(1, Regex("""\bListItem\(""").findAll(settings).count(), "voci costruite a mano fuori da SettingsNavItem")
    }
}
