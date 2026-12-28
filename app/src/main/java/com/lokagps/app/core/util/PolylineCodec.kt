package com.lokagps.app.core.util

import com.lokagps.app.core.model.LatLng
import kotlin.math.roundToLong

/** Google-style encoded polyline codec, used by Valhalla (precision 6) and internally (precision 5). */
object PolylineCodec {
    fun decode(encoded: String, precision: Int = 5): List<LatLng> {
        if (encoded.isEmpty()) return emptyList()
        val factor = powerOfTen(precision)
        val result = ArrayList<LatLng>()
        var index = 0
        var lat = 0L
        var lng = 0L
        while (index < encoded.length) {
            val dLat = decodeValue(encoded, index)
            index = dLat.second
            lat += dLat.first
            if (index >= encoded.length) break
            val dLng = decodeValue(encoded, index)
            index = dLng.second
            lng += dLng.first
            result.add(LatLng(lat / factor, lng / factor))
        }
        return result
    }

    fun encode(points: List<LatLng>, precision: Int = 5): String {
        if (points.isEmpty()) return ""
        val factor = powerOfTen(precision)
        val sb = StringBuilder()
        var prevLat = 0L
        var prevLng = 0L
        for (p in points) {
            val lat = (p.lat * factor).roundToLong()
            val lng = (p.lng * factor).roundToLong()
            encodeValue(lat - prevLat, sb)
            encodeValue(lng - prevLng, sb)
            prevLat = lat
            prevLng = lng
        }
        return sb.toString()
    }

    private fun powerOfTen(precision: Int): Double {
        var value = 1.0
        repeat(precision.coerceIn(0, 7)) { value *= 10.0 }
        return value
    }

    private fun decodeValue(encoded: String, start: Int): Pair<Long, Int> {
        var index = start
        var result = 0L
        var shift = 0
        var byte: Int
        do {
            byte = encoded[index++].code - 63
            result = result or ((byte and 0x1f).toLong() shl shift)
            shift += 5
        } while (byte >= 0x20 && index < encoded.length)
        val value = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
        return value to index
    }

    private fun encodeValue(value: Long, sb: StringBuilder) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= 0x20) {
            sb.append(((0x20 or (v and 0x1f).toInt()) + 63).toChar())
            v = v shr 5
        }
        sb.append((v.toInt() + 63).toChar())
    }
}
