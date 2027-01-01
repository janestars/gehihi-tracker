package com.gehihi.tracker.sync

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import com.gehihi.tracker.data.TrackerPrefs

object RefreshAlarmScheduler {
    const val ACTION_ALARM_SYNC = "com.gehihi.tracker.ACTION_ALARM_SYNC"
    private const val REQUEST_CODE = 5009

    fun scheduleNext(context: Context) {
        val appContext = context.applicationContext
        val prefs = TrackerPrefs(appContext)
        val intervalMin = prefs.loadConfig().syncIntervalMinutes.coerceIn(5, 60)
        val triggerAtElapsed = SystemClock.elapsedRealtime() + intervalMin * 60_000L

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = pendingIntent(appContext)

        val canUseExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canUseExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAtElapsed,
                pending
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAtElapsed,
                pending
            )
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntent(appContext))
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, RefreshAlarmReceiver::class.java).apply {
            action = ACTION_ALARM_SYNC
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class RefreshAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                QuotaSyncWorker.ensurePeriodicSafetyNet(context)
                RefreshAlarmScheduler.scheduleNext(context)
                QuotaSyncWorker.enqueueImmediate(context)
            }

            RefreshAlarmScheduler.ACTION_ALARM_SYNC -> {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                val isScreenOn = powerManager.isInteractive
                val prefs = TrackerPrefs(context)
                val intervalMs = prefs.loadConfig().syncIntervalMinutes * 60_000L
                val ageMs = System.currentTimeMillis() - prefs.lastFetchEpochMs()

                // Sync every 5 min while actively using the Fold 5; when screen is off, throttle to 15 min to save battery.
                if (isScreenOn || ageMs >= maxOf(intervalMs, 15 * 60_000L)) {
                    QuotaSyncWorker.enqueueImmediate(context)
                }
                RefreshAlarmScheduler.scheduleNext(context)
            }
        }
    }
}
