package com.expense.management.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.expense.management.MainActivity
import com.expense.management.R
import com.expense.management.domain.usecase.FindUpcomingChargesUseCase
import com.expense.management.domain.usecase.FindUpcomingChargesUseCase.UpcomingCharge
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Preferenze del promemoria addebiti, condivise tra Impostazioni e worker. */
object ChargeReminderSettings {
    const val PREFS_NAME = "prefs"
    const val KEY_ENABLED = "charge_reminders_enabled"
    const val KEY_NOTIFIED = "charge_reminders_notified"
    const val KEY_CURRENCY = "currency"
    const val KEY_HIDE_AMOUNT = "hide_amount"
}

/** Chi mostra il promemoria: separato dal job per poterlo provare senza il sistema delle notifiche. */
interface ChargeNotifier {
    fun canNotify(): Boolean

    /** true se la notifica e' stata consegnata ad Android. */
    fun notify(charge: UpcomingCharge): Boolean
}

/**
 * Invia i promemoria degli addebiti carta in arrivo, una volta per ciclo, se l'utente li ha accesi e Android
 * permette le notifiche. Ricorda come avvisati solo i cicli la cui notifica e' partita davvero: senza permesso, o se
 * l'invio fallisce, il promemoria resta da fare e si riprova al giro successivo.
 */
class ChargeReminderJob(
    private val prefs: SharedPreferences,
    private val findUpcomingCharges: FindUpcomingChargesUseCase,
    private val notifier: ChargeNotifier,
) {
    /** Numero di promemoria inviati. */
    suspend operator fun invoke(): Int {
        if (!prefs.getBoolean(ChargeReminderSettings.KEY_ENABLED, false) || !notifier.canNotify()) return 0
        val notified = prefs.getStringSet(ChargeReminderSettings.KEY_NOTIFIED, emptySet()).orEmpty()
        val reminders = findUpcomingCharges.reminders(notified)
        val failedIds = reminders.toNotify.filterNot { notifier.notify(it) }.map { it.cycleId }.toSet()
        prefs.edit { putStringSet(ChargeReminderSettings.KEY_NOTIFIED, reminders.notifiedIds - failedIds) }
        return reminders.toNotify.size - failedIds.size
    }
}

class ChargeReminderNotifier(private val context: Context, private val prefs: SharedPreferences) : ChargeNotifier {

    override fun canNotify(): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    override fun notify(charge: UpcomingCharge): Boolean {
        if (!canNotify()) return false
        ensureChannel()
        val date = charge.dueDate.format(DateTimeFormatter.ofPattern("dd/MM"))
        val amount = if (prefs.getBoolean(ChargeReminderSettings.KEY_HIDE_AMOUNT, false)) {
            "*****"
        } else {
            val symbol = prefs.getString(ChargeReminderSettings.KEY_CURRENCY, "€") ?: "€"
            "$symbol ${String.format(Locale.getDefault(), "%.2f", charge.amount)}"
        }
        val title = context.getString(R.string.charge_reminder_title, charge.cardName)
        // Sulla schermata di blocco solo che c'e' un addebito, senza carta ne' importo
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_card)
            .setContentTitle(context.getString(R.string.charge_reminder_public_text))
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_card)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.charge_reminder_text, amount, date))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setContentIntent(openStatement(charge))
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(charge.cycleId.hashCode(), notification)
            true
        } catch (_: SecurityException) {
            // Permesso revocato tra il controllo e l'invio: il job non lo segna come avvisato e riprova
            false
        }
    }

    private fun openStatement(charge: UpcomingCharge): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_CARD_STATEMENT_ID, charge.cardId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            charge.cycleId.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.charge_reminders_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.charge_reminders_channel_desc) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "card_charges"
    }
}
