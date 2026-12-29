package com.lokagps.app.data.remote

import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.LatLng
import com.lokagps.app.core.model.RouteAlternative
import com.lokagps.app.core.model.RouteEndpoint
import com.lokagps.app.core.model.RouteWaypoint
import com.lokagps.app.core.model.TravelProfile
import com.lokagps.app.core.util.PolylineCodec
import com.lokagps.app.data.repository.RoutingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.math.abs

/** Routing repository backed by the public FOSSGIS Valhalla endpoint. */
class ValhallaRoutingRepository(
    private val client: OkHttpClient = defaultHttpClient(),
    private val baseUrl: String = "https://valhalla1.openstreetmap.de",
) : RoutingRepository {

    override suspend fun getRoutes(
        origin: RouteEndpoint,
        waypoints: List<RouteWaypoint>,
        destination: RouteEndpoint,
        profile: TravelProfile,
    ): Result<List<RouteAlternative>> = withContext(Dispatchers.IO) {
        try {
            Result.success(requestRoutes(origin, waypoints, destination, profile))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val failure = when {
                e is IllegalStateException && !e.message.isNullOrBlank() -> e
                e is SocketTimeoutException -> IllegalStateException(
                    "Server rute tidak merespons. Silakan coba lagi.",
                    e,
                )
                e is IOException -> IllegalStateException(
                    "Tidak dapat terhubung ke server rute. Periksa koneksi internet Anda.",
                    e,
                )
                else -> IllegalStateException(
                    "Gagal menghitung rute. Silakan coba lagi.",
                    e,
                )
            }
            Result.failure(failure)
        }
    }

    private fun requestRoutes(
        origin: RouteEndpoint,
        waypoints: List<RouteWaypoint>,
        destination: RouteEndpoint,
        profile: TravelProfile,
    ): List<RouteAlternative> {
        val locations = ArrayList<LatLng>(waypoints.size + 2)
        locations.add(LatLng(origin.lat, origin.lng))
        waypoints.forEach { locations.add(LatLng(it.lat, it.lng)) }
        locations.add(LatLng(destination.lat, destination.lng))

        val requestJson = buildJsonObject {
            putJsonArray("locations") {
                for (point in locations) {
                    add(
                        buildJsonObject {
                            put("lat", point.lat)
                            put("lon", point.lng)
                            put("type", "break")
                        },
                    )
                }
            }
            put("costing", if (profile == TravelProfile.WALKING) "pedestrian" else "auto")
            putJsonObject("directions_options") {
                put("units", "kilometers")
            }
            if (waypoints.isEmpty()) {
                put("alternates", 2)
            }
        }.toString()

        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/route")
            .header("User-Agent", LOKA_USER_AGENT)
            .header("Accept", "application/json")
            .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val bodyText = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException(
                    "Server rute sedang bermasalah (HTTP ${response.code}). Silakan coba lagi.",
                )
            }
            response.body?.string()
                ?: throw IllegalStateException("Respons server rute kosong. Silakan coba lagi.")
        }

        val root = try {
            AppJson.parseToJsonElement(bodyText) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: throw IllegalStateException("Respons server rute tidak valid. Silakan coba lagi.")

        val trip = root["trip"] as? JsonObject
            ?: throw IllegalStateException("Rute tidak ditemukan pada respons server.")
        val tripStatus = (trip["status"] as? JsonPrimitive)?.intOrNull ?: 0
        if (tripStatus != 0) {
            val statusMessage = trip.string("status_message")
            throw IllegalStateException(
                "Rute tidak dapat dihitung: ${statusMessage ?: "kode status $tripStatus"}.",
            )
        }

        val primary = parseTrip(trip, id = "primary", label = "Rute Tercepat")
            ?: throw IllegalStateException("Rute tidak ditemukan. Coba ubah titik atau mode perjalanan.")

        val result = ArrayList<RouteAlternative>()
        result.add(primary)

        val alternates = root["alternates"] as? JsonArray
        if (alternates != null) {
            var alternateNumber = 1
            for (element in alternates) {
                val alternateTrip = (element as? JsonObject)?.get("trip") as? JsonObject ?: continue
                val alternateStatus = (alternateTrip["status"] as? JsonPrimitive)?.intOrNull ?: 0
                if (alternateStatus != 0) continue
                val parsed = parseTrip(
                    alternateTrip,
                    id = "alt-$alternateNumber",
                    label = "Alternatif $alternateNumber",
                ) ?: continue
                result.add(parsed)
                alternateNumber += 1
            }
        }
        return result
    }

    private fun parseTrip(trip: JsonObject, id: String, label: String): RouteAlternative? {
        val summary = trip["summary"] as? JsonObject
        val lengthKm = (summary?.get("length") as? JsonPrimitive)?.doubleOrNull ?: 0.0
        val timeSeconds = (summary?.get("time") as? JsonPrimitive)?.doubleOrNull ?: 0.0
        val legs = trip["legs"] as? JsonArray ?: return null

        val points = ArrayList<LatLng>()
        for (legElement in legs) {
            val leg = legElement as? JsonObject ?: continue
            val shape = leg.string("shape") ?: continue
            val decoded = try {
                PolylineCodec.decode(shape, VALHALLA_POLYLINE_PRECISION)
            } catch (e: Exception) {
                emptyList()
            }
            for ((pointIndex, point) in decoded.withIndex()) {
                if (points.isEmpty()) {
                    points.add(point)
                    continue
                }
                // Drop only the duplicated junction point at the start of a following leg.
                val last = points.last()
                val junctionDuplicate = pointIndex == 0 &&
                    abs(last.lat - point.lat) < JUNCTION_EPSILON &&
                    abs(last.lng - point.lng) < JUNCTION_EPSILON
                if (!junctionDuplicate) points.add(point)
            }
        }
        if (points.isEmpty()) return null

        val encoded = PolylineCodec.encode(points, INTERNAL_POLYLINE_PRECISION)
        if (encoded.isEmpty()) return null

        return RouteAlternative(
            id = id,
            distanceMeters = if (lengthKm.isFinite()) (lengthKm * 1000.0).coerceAtLeast(0.0) else 0.0,
            durationSeconds = if (timeSeconds.isFinite()) timeSeconds.coerceAtLeast(0.0) else 0.0,
            encodedPolyline = encoded,
            polylinePrecision = INTERNAL_POLYLINE_PRECISION,
            label = label,
        )
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private companion object {
        const val VALHALLA_POLYLINE_PRECISION = 6
        const val INTERNAL_POLYLINE_PRECISION = 5
        const val JUNCTION_EPSILON = 1e-7
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
