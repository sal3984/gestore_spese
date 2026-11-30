package com.expense.management.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Voce delle Impostazioni: TalkBack legge titolo e sottotitolo una volta sola, il tocco apre la sezione. */
@RunWith(AndroidJUnit4::class)
class SettingsNavItemTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun iconsAreDecorativeAndTheItemOpensItsSection() {
        var opened = 0
        compose.setContent {
            SettingsNavItem(title = "Generali", subtitle = "Valuta e data", icon = Icons.Default.Tune, onClick = { opened++ })
        }

        assertEquals(0, compose.onAllNodesWithContentDescription("Generali", useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithText("Valuta e data").assertExists()
        compose.onNodeWithText("Generali").performClick()
        assertEquals(1, opened)
    }
}
