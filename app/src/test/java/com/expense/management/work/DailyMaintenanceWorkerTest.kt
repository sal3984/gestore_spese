package com.expense.management.work

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DailyMaintenanceWorkerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun runsTheMaintenanceAndSucceeds() = runBlocking {
        var runs = 0

        val result = worker { runs++ }.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(1, runs)
    }

    @Test
    fun aFailedRunIsRetriedLater() = runBlocking {
        val result = worker { throw IllegalStateException("database bloccato") }.doWork()

        assertEquals(ListenableWorker.Result.retry(), result)
    }

    @Test
    fun schedulingAtEveryLaunchKeepsASingleDailyJob() {
        // Il worker di test non tocca il DB: il test WorkManager avvia subito il lavoro periodico
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).setWorkerFactory(factory {}).build(),
        )
        val workManager = WorkManager.getInstance(context)

        DailyMaintenanceWorker.schedule(context)
        val first = workManager.getWorkInfosForUniqueWork(DailyMaintenanceWorker.UNIQUE_NAME).get().single()
        DailyMaintenanceWorker.schedule(context)

        val infos = workManager.getWorkInfosForUniqueWork(DailyMaintenanceWorker.UNIQUE_NAME).get()
        assertEquals(listOf(first.id), infos.map { it.id })
        assertEquals(24 * 60 * 60 * 1000L, infos.single().periodicityInfo?.repeatIntervalMillis)
    }

    private fun worker(maintenance: suspend () -> Unit): DailyMaintenanceWorker =
        TestListenableWorkerBuilder<DailyMaintenanceWorker>(context)
            .setWorkerFactory(factory(maintenance))
            .build()

    private fun factory(maintenance: suspend () -> Unit) = object : WorkerFactory() {
        override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters) =
            DailyMaintenanceWorker(appContext, workerParameters, maintenance)
    }
}
