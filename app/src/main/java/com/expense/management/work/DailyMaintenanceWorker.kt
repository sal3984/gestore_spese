package com.expense.management.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.expense.management.data.AndroidTransactionLabels
import com.expense.management.data.AppDatabase
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.SharedPreferencesReminderPreferences
import com.expense.management.data.appPreferences
import com.expense.management.domain.usecase.AssignBillingCycleUseCase
import com.expense.management.domain.usecase.CloseBillingCycleUseCase
import com.expense.management.domain.usecase.FindUpcomingChargesUseCase
import com.expense.management.domain.usecase.GenerateCreditCardPaymentUseCase
import com.expense.management.domain.usecase.RunDailyMaintenanceUseCase
import com.expense.management.domain.usecase.SettleBillingCycleUseCase
import com.expense.management.domain.usecase.SyncInstallmentOutflowsUseCase
import java.util.concurrent.TimeUnit

/**
 * Una volta al giorno, anche ad app chiusa: rate scadute, chiusura e addebito dei cicli ([RunDailyMaintenanceUseCase]),
 * poi i promemoria degli addebiti in arrivo ([ChargeReminderJob]).
 * Se fallisce WorkManager lo riprova piu' tardi; il lavoro e' idempotente.
 */
class DailyMaintenanceWorker @JvmOverloads constructor(
    context: Context,
    params: WorkerParameters,
    private val maintenance: suspend () -> Unit = {
        maintenanceFor(context)()
        // Dopo la manutenzione: i cicli appena saldati non vanno piu' ricordati
        remindersFor(context)()
    },
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = runCatching { maintenance() }
        .fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })

    companion object {
        const val UNIQUE_NAME = "daily_maintenance"

        /** Registra il lavoro periodico; chiamato a ogni avvio, KEEP lascia il calendario gia' in corso. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DailyMaintenanceWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun remindersFor(context: Context): ChargeReminderJob {
            val preferences = SharedPreferencesReminderPreferences(context.appPreferences())
            return ChargeReminderJob(preferences, FindUpcomingChargesUseCase(repositoryFor(context)), ChargeReminderNotifier(context, preferences))
        }

        private fun repositoryFor(context: Context): ExpenseRepository {
            val db = AppDatabase.getDatabase(context)
            return ExpenseRepository(db.transactionDao(), db.categoryDao(), db.currencyDao(), db.paymentMethodDao(), db.amexDao(), db)
        }

        /** Stessa costruzione manuale di ExpenseViewModelFactory: stesso DB singleton, stesse etichette. */
        fun maintenanceFor(context: Context): RunDailyMaintenanceUseCase {
            val repository = repositoryFor(context)
            val labels = AndroidTransactionLabels(context)
            return RunDailyMaintenanceUseCase(
                SyncInstallmentOutflowsUseCase(repository, GenerateCreditCardPaymentUseCase(labels)),
                CloseBillingCycleUseCase(repository),
                SettleBillingCycleUseCase(repository, labels = labels),
                AssignBillingCycleUseCase(repository),
            )
        }
    }
}
