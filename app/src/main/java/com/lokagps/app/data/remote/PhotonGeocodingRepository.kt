package com.lokagps.app.data.remote

import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.Place
import com.lokagps.app.core.model.PlaceSuggestion
import com.lokagps.app.data.repository.GeocodingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException

/** Geocoding repository backed by the public Photon (Komoot) API. */
class PhotonGeocodingRepository(
    private val client: OkHttpClient = defaultHttpClient(),
    private val baseUrl: String = "https://photon.komoot.io",
) : GeocodingRepository {

    override suspend fun search(query: String): Result<List<PlaceSuggestion>> = withContext(Dispatchers.IO) {
        try {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                return@withContext Result.success(emptyList())
            }
            val url = endpointUrl("api/")
                .newBuilder()
                .addQueryParameter("q", trimmed)
                .addQueryParameter("limit", "6")
                .addQueryParameter("lang", "en")
                .build()
            val bodyText = executeGet(url, "Pencarian lokasi gagal")
            val features = parseFeatures(bodyText)
            val suggestions = ArrayList<PlaceSuggestion>(features.size)
            for ((index, element) in features.withIndex()) {
                val featureObject = element as? JsonObject ?: continue
                val parsed = parseFeature(featureObject) ?: continue
                val properties = featureObject["properties"] as? JsonObject
                val osmType = properties?.string("osm_type")
                val osmId = properties?.string("osm_id")
                val id = "${osmType ?: "p"}_${osmId ?: index}_$index"
                suggestions.add(
                    PlaceSuggestion(
                        id = id,
                        name = parsed.name,
                        address = parsed.address,
                        lat = parsed.lat,
                        lng = parsed.lng,
                        needsDetails = false,
                    ),
                )
            }
            Result.success(suggestions)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(mapFailure(e, "Pencarian lokasi gagal. Silakan coba lagi."))
        }
    }

    override suspend fun reverse(lat: Double, lng: Double): Result<Place> = withContext(Dispatchers.IO) {
        try {
            val url = endpointUrl("reverse")
                .newBuilder()
                .addQueryParameter("lon", lng.toString())
                .addQueryParameter("lat", lat.toString())
                .addQueryParameter("limit", "1")
                .addQueryParameter("lang", "en")
                .build()
            val bodyText = executeGet(url, "Gagal mengambil alamat")
            val features = parseFeatures(bodyText)
            val parsed = features.firstNotNullOfOrNull { element ->
                (element as? JsonObject)?.let { parseFeature(it) }
            } ?: throw IllegalStateException("Alamat tidak ditemukan.")
            Result.success(
                Place(
                    name = parsed.name,
                    address = parsed.address,
                    lat = lat,
                    lng = lng,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(mapFailure(e, "Gagal mengambil alamat. Silakan coba lagi."))
        }
    }

    private fun endpointUrl(path: String): HttpUrl {
        val full = "${baseUrl.trimEnd('/')}/$path"
        return full.toHttpUrl()
    }

    private fun executeGet(url: HttpUrl, errorPrefix: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", LOKA_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("$errorPrefix (HTTP ${response.code}). Silakan coba lagi.")
            }
            return response.body?.string()
                ?: throw IllegalStateException("$errorPrefix. Respons server kosong.")
        }
    }

    private fun parseFeatures(bodyText: String): List<JsonElement> {
        val root = try {
            AppJson.parseToJsonElement(bodyText) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: throw IllegalStateException("Respons layanan lokasi tidak valid. Silakan coba lagi.")
        return (root["features"] as? JsonArray)?.toList() ?: emptyList()
    }

    private fun parseFeature(feature: JsonObject): ParsedFeature? {
        val geometry = feature["geometry"] as? JsonObject ?: return null
        val coordinates = geometry["coordinates"] as? JsonArray ?: return null
        val lng = (coordinates.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: return null
        val lat = (coordinates.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: return null
        if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0) return null

        val properties = feature["properties"] as? JsonObject
        val rawName = properties?.string("name")
        val street = properties?.string("street")
        val city = properties?.string("city")
        val state = properties?.string("state")
        val country = properties?.string("country")

        val name = rawName ?: street ?: city ?: "Lokasi"
        val addressParts = ArrayList<String>()
        if (!street.isNullOrBlank() && !street.equals(name, ignoreCase = true)) {
            addressParts.add(street)
        }
        for (part in listOf(city, state, country)) {
            if (!part.isNullOrBlank() && addressParts.none { it.equals(part, ignoreCase = true) }) {
                addressParts.add(part)
            }
        }
        val address = addressParts.joinToString(", ")
        return ParsedFeature(name = name, address = address, lat = lat, lng = lng)
    }

    private fun mapFailure(error: Exception, fallbackMessage: String): IllegalStateException = when {
        error is IllegalStateException && !error.message.isNullOrBlank() -> error
        error is SocketTimeoutException -> IllegalStateException(
            "Layanan lokasi tidak merespons. Silakan coba lagi.",
            error,
        )
        error is IOException -> IllegalStateException(
            "Tidak dapat terhubung ke layanan lokasi. Periksa koneksi internet Anda.",
            error,
        )
        else -> IllegalStateException(fallbackMessage, error)
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private data class ParsedFeature(
        val name: String,
        val address: String,
        val lat: Double,
        val lng: Double,
    )
}
