package com.lokagps.app.mock

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** Schedules the one-shot watchdog heartbeat alarm (15 s, RTC_WAKEUP, exact when permitted). */
object WatchdogScheduler {
    const val REQUEST_CODE = 4202

    private fun intent(context: Context): Intent =
        Intent(context.applicationContext, WatchdogReceiver::class.java)
            .setAction(MockActions.ACTION_WATCHDOG_TICK)

    private fun pendingIntent(context: Context): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context.applicationContext, REQUEST_CODE, intent(context), flags)
    }

    fun schedule(context: Context) {
        runCatching {
            val app = context.applicationContext
            val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val operation = pendingIntent(app)
            val triggerAtMillis = System.currentTimeMillis() + WatchdogPolicy.WATCHDOG_INTERVAL_MS
            val exactAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (exactAllowed) {
                try {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
                    return@runCatching
                } catch (_: SecurityException) {
                    // Exact alarm permission revoked between check and call: fall through to inexact.
                }
            }
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        }
    }

    fun cancel(context: Context) {
        runCatching {
            val app = context.applicationContext
            val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            alarmManager.cancel(pendingIntent(app))
        }
    }
}
