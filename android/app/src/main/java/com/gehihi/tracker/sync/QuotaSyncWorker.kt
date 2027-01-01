package com.gehihi.tracker.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gehihi.tracker.data.QuotaRepository
import com.gehihi.tracker.data.TrackerPrefs
import com.gehihi.tracker.widget.GehihiWidgetProvider
import java.util.concurrent.TimeUnit

class QuotaSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val force = inputData.getBoolean(KEY_FORCE, false)
        val prefs = TrackerPrefs(applicationContext)
        val repo = QuotaRepository(prefs)
        repo.syncNow(forceOpenRouterRefresh = force)
        GehihiWidgetProvider.updateAllWidgets(applicationContext)
        return Result.success()
    }

    companion object {
        private const val UNIQUE_PERIODIC = "gehihi_periodic_fallback_sync"
        private const val UNIQUE_IMMEDIATE = "gehihi_immediate_sync"
        private const val KEY_FORCE = "force_openrouter"

        fun enqueueImmediate(context: Context, forceOpenRouter: Boolean = false) {
            val req = OneTimeWorkRequestBuilder<QuotaSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setInputData(workDataOf(KEY_FORCE to forceOpenRouter))
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_IMMEDIATE, ExistingWorkPolicy.REPLACE, req)
        }

        /**
         * Keeps a 15-minute WorkManager safety net running alongside the 5-minute AlarmManager scheduler.
         */
        fun ensurePeriodicSafetyNet(context: Context) {
            val req = PeriodicWorkRequestBuilder<QuotaSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    UNIQUE_PERIODIC,
                    ExistingPeriodicWorkPolicy.KEEP,
                    req
                )
        }
    }
}
