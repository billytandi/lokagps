package com.lokagps.app.mock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Runs in :watchdog. Every alarm tick: if an injection snapshot is active and the injector
 * heartbeat is stale/missing, ask the system to (re)start MockService in recovery mode.
 * Always reschedules the next one-shot alarm while the snapshot stays active.
 */
class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != MockActions.ACTION_WATCHDOG_TICK) return
        val app = context.applicationContext
        try {
            val snapshot = InjectionFiles.snapshotStore(app).read()
            if (snapshot?.active != true) {
                WatchdogScheduler.cancel(app)
                return
            }
            val heartbeat = InjectionFiles.heartbeatStore(app).read()
            val now = System.currentTimeMillis()
            if (WatchdogPolicy.shouldRecover(now, snapshot, heartbeat)) {
                runCatching {
                    val recover = Intent(app, MockService::class.java).setAction(MockActions.ACTION_RECOVER)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        app.startForegroundService(recover)
                    } else {
                        app.startService(recover)
                    }
                }
            }
            WatchdogScheduler.schedule(app)
        } catch (_: Throwable) {
            // Never crash the watchdog process; try to keep the alarm chain alive.
            runCatching { WatchdogScheduler.schedule(app) }
        }
    }
}
