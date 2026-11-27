package com.expense.management.ui.screens

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "it")
class SecurityScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun theChargeReminderSwitchTurnsOnAndOff() {
        val requests = mutableListOf<Boolean>()
        var enabled by mutableStateOf(false)
        compose.setContent {
            securityScreen(
                isBiometricEnabled = false,
                onBiometricEnabledChange = {},
                chargeRemindersEnabled = enabled,
                onChargeRemindersChange = {
                    requests += it
                    enabled = it
                },
            )
        }
        val title = context.getString(R.string.charge_reminders)
        compose.onNodeWithText(context.getString(R.string.charge_reminders_desc)).assertExists()

        compose.onNodeWithText(title).performClick()
        compose.onNodeWithText(title).performClick()

        assertEquals(listOf(true, false), requests)
    }
}
