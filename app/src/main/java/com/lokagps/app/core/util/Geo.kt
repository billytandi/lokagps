package com.lokagps.app.core.util

import com.lokagps.app.core.model.LatLng
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object Geo {
    private const val EARTH_RADIUS_METERS = 6_371_008.8

    /** Great-circle distance in meters. */
    fun haversineMeters(a: LatLng, b: LatLng): Double {
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val dLat = lat2 - lat1
        val dLng = Math.toRadians(b.lng - a.lng)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLng / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Initial bearing from [a] to [b] in degrees, normalized to 0..<360. */
    fun bearingDegrees(a: LatLng, b: LatLng): Double {
        if (a.lat == b.lat && a.lng == b.lng) return 0.0
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        return normalizeBearing(Math.toDegrees(atan2(y, x)))
    }

    fun normalizeBearing(degrees: Double): Double = ((degrees % 360.0) + 360.0) % 360.0

    /** Linear interpolation between two nearby points; accurate at street-segment scale. */
    fun interpolate(a: LatLng, b: LatLng, fraction: Double): LatLng {
        val f = fraction.coerceIn(0.0, 1.0)
        return LatLng(
            lat = a.lat + (b.lat - a.lat) * f,
            lng = a.lng + (b.lng - a.lng) * f,
        )
    }

    /** Total length in meters of an ordered point list. */
    fun pathLengthMeters(points: List<LatLng>): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        for (i in 1 until points.size) total += haversineMeters(points[i - 1], points[i])
        return total
    }
}
