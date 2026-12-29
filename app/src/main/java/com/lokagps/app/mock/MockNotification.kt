package com.lokagps.app.mock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import com.lokagps.app.MainActivity
import com.lokagps.app.R
import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.model.SessionMode
import com.lokagps.app.core.model.SimulationStatus
import java.util.Locale

/** Foreground notification + channel for the mock injector. */
object MockNotification {
    const val CHANNEL_ID = "lokagps_mock_channel"
    const val NOTIFICATION_ID = 4101
    const val REQ_CONTENT = 4100
    const val REQ_PAUSE = 4102
    const val REQ_RESUME = 4103
    const val REQ_STOP = 4104

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Sesi Mock Location",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Notifikasi persisten saat LokaGPS menyuntikkan lokasi"
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
        }
        runCatching { manager.createNotificationChannel(channel) }
    }

    /** Stable key used to skip redundant notification updates. */
    fun keyFor(state: MockState): String {
        val title = titleFor(state)
        val text = textFor(state)
        return "$title|$text|${actionsFor(state)}"
    }

    fun titleFor(state: MockState): String {
        val label = when (state.session?.mode) {
            SessionMode.NORMAL -> "Normal"
            SessionMode.ROUTE -> "Routes"
            null -> if (state.session == null) "Mock" else "Routes"
        }
        return "LokaGPS • $label"
    }

    fun textFor(state: MockState): String = when (state.status) {
        SimulationStatus.RUNNING -> {
            val speed = state.engine.targetSpeedKmh.takeIf { it.isFinite() && it > 0.0 }
                ?: state.session?.targetSpeedKmh
                ?: 0.0
            val suffix = if (state.holdingFallback) " (posisi ditahan)" else " (target)"
            "Mock aktif • ${String.format(Locale.US, "%.0f", speed)} km/jam$suffix"
        }
        SimulationStatus.PAUSED -> "Dijeda — posisi ditahan"
        SimulationStatus.RECOVERING -> "Memulihkan engine — posisi ditahan"
        SimulationStatus.HOLDING -> "Selesai — menahan posisi di titik akhir"
        SimulationStatus.COMPLETED -> "Selesai"
        SimulationStatus.ERROR -> state.message?.takeIf { it.isNotBlank() } ?: "Galat mock location"
        SimulationStatus.IDLE -> "Tidak aktif"
    }

    private fun actionsFor(state: MockState): String = when (state.status) {
        SimulationStatus.RUNNING -> "pause+stop"
        SimulationStatus.PAUSED -> "resume+stop"
        SimulationStatus.RECOVERING, SimulationStatus.HOLDING -> "stop"
        else -> "stop"
    }

    fun build(context: Context, state: MockState): Notification {
        ensureChannel(context)
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_lokagps)
            .setContentTitle(titleFor(state))
            .setContentText(textFor(state))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .setContentIntent(contentIntent(context))

        when (state.status) {
            SimulationStatus.RUNNING -> {
                builder.addAction(action(context, R.drawable.ic_stat_lokagps, "Jeda", MockActions.ACTION_PAUSE, REQ_PAUSE))
                builder.addAction(action(context, R.drawable.ic_stat_lokagps, "Hentikan", MockActions.ACTION_STOP, REQ_STOP))
            }
            SimulationStatus.PAUSED -> {
                builder.addAction(action(context, R.drawable.ic_stat_lokagps, "Lanjut", MockActions.ACTION_RESUME, REQ_RESUME))
                builder.addAction(action(context, R.drawable.ic_stat_lokagps, "Hentikan", MockActions.ACTION_STOP, REQ_STOP))
            }
            else -> {
                builder.addAction(action(context, R.drawable.ic_stat_lokagps, "Hentikan", MockActions.ACTION_STOP, REQ_STOP))
            }
        }
        return builder.build()
    }

    @Suppress("DEPRECATION")
    private fun action(
        context: Context,
        icon: Int,
        title: String,
        action: String,
        requestCode: Int,
    ): Notification.Action {
        val intent = Intent(context, MockService::class.java).setAction(action)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pending = PendingIntent.getService(context, requestCode, intent, flags)
        return Notification.Action.Builder(icon, title, pending).build()
    }

    private fun contentIntent(context: Context): PendingIntent {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent().setClassName(context.packageName, MainActivity::class.java.name)
        launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(context, REQ_CONTENT, launch, flags)
    }

    /** API 34+ requires the explicit specialUse foreground service type. */
    fun startForegroundCompat(service: Service, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            service.startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            service.startForeground(NOTIFICATION_ID, notification)
        }
    }
}
