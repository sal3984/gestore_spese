package com.expense.management.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.expense.management.domain.repository.ReminderPreferences

/** File e chiavi delle preferenze condivise tra Impostazioni, ViewModel e lavoro in background. */
object AppPreferenceKeys {
    const val FILE_NAME = "prefs"
    const val CURRENCY = "currency"
    const val DEFAULT_CURRENCY = "€"
    const val HIDE_AMOUNT = "hide_amount"
    const val CHARGE_REMINDERS_ENABLED = "charge_reminders_enabled"
    const val CHARGE_REMINDERS_NOTIFIED = "charge_reminders_notified"
}

fun Context.appPreferences(): SharedPreferences = getSharedPreferences(AppPreferenceKeys.FILE_NAME, Context.MODE_PRIVATE)

class SharedPreferencesReminderPreferences(private val prefs: SharedPreferences) : ReminderPreferences {

    override var chargeRemindersEnabled: Boolean
        get() = prefs.getBoolean(AppPreferenceKeys.CHARGE_REMINDERS_ENABLED, false)
        set(value) = prefs.edit { putBoolean(AppPreferenceKeys.CHARGE_REMINDERS_ENABLED, value) }

    override var remindedCycleIds: Set<String>
        // Copia: il set restituito da SharedPreferences non va modificato
        get() = prefs.getStringSet(AppPreferenceKeys.CHARGE_REMINDERS_NOTIFIED, emptySet()).orEmpty().toSet()
        set(value) = prefs.edit { putStringSet(AppPreferenceKeys.CHARGE_REMINDERS_NOTIFIED, value) }

    override val currencySymbol: String
        get() = prefs.getString(AppPreferenceKeys.CURRENCY, AppPreferenceKeys.DEFAULT_CURRENCY) ?: AppPreferenceKeys.DEFAULT_CURRENCY

    override val isAmountHidden: Boolean
        get() = prefs.getBoolean(AppPreferenceKeys.HIDE_AMOUNT, false)
}
