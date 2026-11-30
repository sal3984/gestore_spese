package com.expense.management.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

/** Lista Impostazioni uniforme: ogni voce dice cosa contiene, nelle due lingue. */
@DisplayName("Voci delle Impostazioni")
class SettingsListTest {

    private val settings = File("src/main/java/com/expense/management/ui/screens/SettingsScreen.kt").readText()

    /** Corpo di ogni chiamata a SettingsNavItem(...) nella lista. */
    private val items = Regex("""SettingsNavItem\(\n(.*?)\n\s*\)""", RegexOption.DOT_MATCHES_ALL)
        .findAll(settings.substringAfter("private fun SettingsList(").substringBefore("private fun SettingsGroup("))
        .map { it.groupValues[1] }
        .toList()

    @Test
    fun `every entry has a subtitle`() {
        assertEquals(7, items.size, "voci trovate: ${items.size}")
        assertEquals(emptyList<String>(), items.filterNot { "subtitle = stringResource(" in it })
    }

    @Test
    fun `subtitles exist in english and italian`() {
        val ids = items.mapNotNull { Regex("""subtitle = stringResource\(R\.string\.(\w+)\)""").find(it)?.groupValues?.get(1) }
        listOf("values", "values-it").forEach { dir ->
            val xml = File("src/main/res/$dir/strings.xml").readText()
            val missing = ids.filterNot { """name="$it"""" in xml }
            assertTrue(missing.isEmpty(), "$dir: mancano $missing")
        }
    }
}
