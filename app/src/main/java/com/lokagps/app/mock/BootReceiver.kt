package com.lokagps.app.mock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.lokagps.app.core.storage.ReliabilityPrefsStore

/**
 * Runs in :watchdog. On BOOT_COMPLETED or MY_PACKAGE_REPLACED, resumes an active mock session
 * when the user allowed auto-resume after reboot. Every platform call is guarded.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext
        try {
            val prefs = ReliabilityPrefsStore.read(app)
            if (!prefs.autoResumeAfterReboot) return
            val snapshot = InjectionFiles.snapshotStore(app).read()
            if (snapshot?.active != true) return
            runCatching {
                val recover = Intent(app, MockService::class.java).setAction(MockActions.ACTION_RECOVER)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    app.startForegroundService(recover)
                } else {
                    app.startService(recover)
                }
            }
            WatchdogScheduler.schedule(app)
        } catch (_: Throwable) {
            // Boot/update must never crash; if the OS blocks the FGS launch the watchdog alarm
            // (if it got scheduled) will retry on the next tick.
            runCatching { WatchdogScheduler.schedule(app) }
        }
    }
}
