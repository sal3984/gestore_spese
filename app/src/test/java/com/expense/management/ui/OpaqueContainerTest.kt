package com.expense.management.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Una card con sfondo semitrasparente lascia vedere la propria ombra: dentro compare un rettangolo piu' scuro.
 * Lo sfondo delle card (containerColor) usa sempre un token pieno del tema, mai `.copy(alpha = ...)`.
 */
@DisplayName("Sfondi delle card opachi")
class OpaqueContainerTest {

    private val uiRoot = File("src/main/java/com/expense/management/ui")
    private val translucentContainer = Regex("""(?<![A-Za-z])containerColor\s*=\s*[^,\n]*\.copy\(alpha""")

    @Test
    fun `card containers never use a translucent color`() {
        val files = uiRoot.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue(files.size > 30, "sorgenti della UI non trovati in ${uiRoot.absolutePath}")

        val offenders = files.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line ->
                if (translucentContainer.containsMatchIn(line)) "${file.relativeTo(uiRoot)}:${i + 1}" else null
            }
        }

        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun `the check spots a translucent container but not text field colors`() {
        assertTrue(translucentContainer.containsMatchIn("containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),"))
        assertTrue(translucentContainer.containsMatchIn("colors = CardDefaults.cardColors(containerColor = cs.surfaceVariant.copy(alpha = 0.5f)),"))
        assertTrue(!translucentContainer.containsMatchIn("unfocusedContainerColor = cs.surfaceVariant.copy(alpha = 0.3f),"))
        assertTrue(!translucentContainer.containsMatchIn("containerColor = MaterialTheme.colorScheme.surfaceContainerLow,"))
    }
}
