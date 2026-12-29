package com.lokagps.app.ui.util

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Formatting helpers shared by builder, HUD, favorites and dialogs. */
object Fmt {
    fun coord(value: Double): String = String.format(Locale.US, "%.5f", value)

    fun coords(lat: Double, lng: Double): String = "${coord(lat)}, ${coord(lng)}"

    fun distance(meters: Double): String {
        val m = meters.coerceAtLeast(0.0)
        return if (m < 1000.0) {
            "${m.roundToInt()} m"
        } else {
            String.format(Locale.US, "%.1f km", m / 1000.0)
        }
    }

    fun distanceKmOneDecimal(meters: Double): String =
        String.format(Locale.US, "%.1f km", meters.coerceAtLeast(0.0) / 1000.0)

    fun duration(seconds: Double): String {
        val s = seconds.coerceAtLeast(0.0)
        if (s <= 0.0) return "0 mnt"
        val mins = (s / 60.0).roundToInt()
        if (mins <= 0) return "< 1 mnt"
        return if (mins >= 60) {
            val h = mins / 60
            val m = mins % 60
            if (m == 0) "$h j" else "$h j $m mnt"
        } else {
            "$mins mnt"
        }
    }

    /** ETA from remaining distance and target speed. Returns "—" when target speed is zero. */
    fun eta(remainingMeters: Double, targetSpeedKmh: Double): String {
        if (targetSpeedKmh <= 0.0) return "—"
        if (remainingMeters <= 0.0) return "0 mnt"
        val minutes = remainingMeters / (targetSpeedKmh * 1000.0 / 60.0)
        if (minutes < 1.0) return "< 1 mnt"
        val rounded = ceil(minutes).toInt()
        return if (rounded >= 60) {
            val h = rounded / 60
            val m = rounded % 60
            if (m == 0) "$h j" else "$h j $m mnt"
        } else {
            "$rounded mnt"
        }
    }

    fun speed(kmh: Double): String = "${kmh.coerceAtLeast(0.0).roundToInt()}"

    fun speedWithUnit(kmh: Double): String = "${speed(kmh)} km/jam"

    fun lastUsed(millis: Long, now: Long = System.currentTimeMillis()): String {
        if (millis <= 0L) return "Belum pernah dipakai"
        val diff = (now - millis).coerceAtLeast(0L)
        val minutes = diff / 60_000L
        val hours = diff / 3_600_000L
        val days = diff / 86_400_000L
        return when {
            minutes < 1 -> "Baru saja"
            minutes < 60 -> "$minutes mnt lalu"
            hours < 24 -> "$hours j lalu"
            days < 30 -> "$days hari lalu"
            else -> {
                val sdf = java.text.SimpleDateFormat("d MMM yyyy", Locale("id", "ID"))
                sdf.format(java.util.Date(millis))
            }
        }
    }
}
