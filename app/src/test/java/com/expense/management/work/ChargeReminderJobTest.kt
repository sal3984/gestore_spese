package com.expense.management.work

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.data.AppDatabase
import com.expense.management.data.AppPreferenceKeys
import com.expense.management.data.BillingCycleEntity
import com.expense.management.data.CreditCardDetailEntity
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.PaymentMethodEntity
import com.expense.management.data.SharedPreferencesReminderPreferences
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.data.appPreferences
import com.expense.management.domain.model.PaymentProvider
import com.expense.management.domain.usecase.FindUpcomingChargesUseCase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Promemoria addebiti con notifiche vere (Robolectric) e repository su Room in memoria. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "it")
class ChargeReminderJobTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val prefs = context.appPreferences()
    private val preferences = SharedPreferencesReminderPreferences(prefs)
    private val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
    private lateinit var db: AppDatabase
    private lateinit var job: ChargeReminderJob
    private lateinit var upcomingCharges: FindUpcomingChargesUseCase

    @Before
    fun setUp() = runBlocking {
        prefs.edit { clear() }
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val repository = ExpenseRepository(db.transactionDao(), db.categoryDao(), db.currencyDao(), db.paymentMethodDao(), db.amexDao(), db)
        upcomingCharges = FindUpcomingChargesUseCase(repository) { LocalDate.of(2025, 6, 13) }
        job = ChargeReminderJob(preferences, upcomingCharges, ChargeReminderNotifier(context, preferences))
        repository.insertPaymentMethod(PaymentMethodEntity(id = "bank1", name = "Conto", provider = PaymentProvider.CASH))
        repository.insertPaymentMethod(PaymentMethodEntity(id = "visa", name = "Visa", provider = PaymentProvider.CREDIT_CARD_SALDO))
        repository.insertCreditCardDetail(
            CreditCardDetailEntity(paymentMethodId = "visa", cardType = "SALDO", limit = 3000.0, closingDay = 20, paymentDay = 15, linkedPaymentMethodId = "bank1"),
        )
        repository.insertBillingCycle(
            BillingCycleEntity(
                id = "visa:2025-05",
                paymentMethodId = "visa",
                cycleMonth = "2025-05",
                closingDate = "2025-05-20",
                dueDate = "2025-06-15",
                status = "CLOSED",
                paymentMode = "SALDO",
            ),
        )
        repository.insertTransaction(
            TransactionEntity(
                id = "buy",
                date = "2025-05-10",
                description = "spesa",
                amount = 130.5,
                categoryId = "shopping",
                type = TransactionType.EXPENSE,
                isCreditCard = true,
                effectiveDate = "2025-06-15",
                originalAmount = 130.5,
                originalCurrency = "EUR",
                paymentMethodId = "visa",
                billingCycleId = "visa:2025-05",
            ),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun remindersAreOffByDefault() = runBlocking {
        assertEquals(0, job())

        assertEquals(0, notifications.allNotifications.size)
    }

    @Test
    fun remindsTheChargeOnceWithCardAmountDateAndAStatementShortcut() = runBlocking {
        preferences.chargeRemindersEnabled = true

        assertEquals(1, job())
        assertEquals(0, job())

        val notification = notifications.allNotifications.single()
        assertEquals("Addebito Visa in arrivo", notification.extras.getString(NotificationCompat.EXTRA_TITLE))
        assertEquals("€ 130,50 il 15/06 dal conto collegato", notification.extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString())
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals("Un addebito carta è in arrivo", notification.publicVersion.extras.getString(NotificationCompat.EXTRA_TITLE))
        val tap = shadowOf(notification.contentIntent).savedIntent
        assertEquals("visa", tap.getStringExtra(com.expense.management.MainActivity.EXTRA_CARD_STATEMENT_ID))
        assertEquals(setOf("visa:2025-05"), prefs.getStringSet(AppPreferenceKeys.CHARGE_REMINDERS_NOTIFIED, null))
    }

    @Test
    fun hiddenAmountsStayHiddenInTheNotification() = runBlocking {
        preferences.chargeRemindersEnabled = true
        prefs.edit { putBoolean(AppPreferenceKeys.HIDE_AMOUNT, true) }

        job()

        assertEquals(
            "€ ••••• il 15/06 dal conto collegato",
            notifications.allNotifications.single().extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString(),
        )
    }

    @Test
    fun withoutPermissionNothingIsSentOrMarkedAsReminded() = runBlocking {
        preferences.chargeRemindersEnabled = true
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        assertEquals(0, job())

        assertEquals(0, notifications.allNotifications.size)
        assertEquals(null, prefs.getStringSet(AppPreferenceKeys.CHARGE_REMINDERS_NOTIFIED, null))
    }

    @Test
    fun aReminderThatFailsToPostIsRetriedNextTime() = runBlocking {
        preferences.chargeRemindersEnabled = true
        var delivers = false
        val flaky = object : ChargeNotifier {
            override fun canNotify() = true
            override fun notify(charge: FindUpcomingChargesUseCase.UpcomingCharge) = delivers
        }
        val flakyJob = ChargeReminderJob(preferences, upcomingCharges, flaky)

        assertEquals(0, flakyJob())
        assertEquals(emptySet<String>(), prefs.getStringSet(AppPreferenceKeys.CHARGE_REMINDERS_NOTIFIED, null))

        delivers = true
        assertEquals(1, flakyJob())
        assertEquals(setOf("visa:2025-05"), prefs.getStringSet(AppPreferenceKeys.CHARGE_REMINDERS_NOTIFIED, null))
    }
}
