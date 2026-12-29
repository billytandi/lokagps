package com.lokagps.app.data.remote

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PhotonGeocodingRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: PhotonGeocodingRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        repository = PhotonGeocodingRepository(
            client = OkHttpClient(),
            baseUrl = server.url("/").toString().trimEnd('/'),
        )
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    private val searchResponse = """
        {
          "type": "FeatureCollection",
          "features": [
            {
              "type": "Feature",
              "geometry": { "type": "Point", "coordinates": [106.82715, -6.17539] },
              "properties": {
                "name": "Monas",
                "street": "Gambir",
                "city": "Jakarta",
                "state": "Daerah Khusus Ibukota Jakarta",
                "country": "Indonesia",
                "postcode": "10110",
                "osm_id": 123456,
                "osm_type": "W"
              }
            },
            {
              "type": "Feature",
              "geometry": { "type": "Point", "coordinates": [106.8, -6.2] },
              "properties": {
                "name": "",
                "street": "Jalan Jenderal Sudirman",
                "city": "Jakarta",
                "state": "",
                "country": "Indonesia",
                "osm_id": 456789,
                "osm_type": "N"
              }
            },
            {
              "type": "Feature",
              "geometry": { "type": "Point", "coordinates": [106.9, -6.3] },
              "properties": {
                "street": "Jalan Thamrin",
                "city": "Jakarta",
                "country": "Indonesia"
              }
            },
            {
              "type": "Feature",
              "geometry": { "type": "Point", "coordinates": [106.8, -6.6] },
              "properties": {
                "name": "Kota Bogor",
                "city": "Bogor",
                "state": "Jawa Barat",
                "country": "Indonesia",
                "osm_type": "R"
              }
            },
            {
              "type": "Feature",
              "geometry": { "type": "Point", "coordinates": [106.7, -6.9] },
              "properties": {
                "name": "",
                "street": "",
                "city": "",
                "state": "Banten",
                "country": "Indonesia"
              }
            }
          ]
        }
    """.trimIndent()

    @Test
    fun searchParsesFeaturesIntoPlaceSuggestions() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody(searchResponse))

        val result = repository.search("Monas Jakarta")
        assertTrue(result.isSuccess)
        val suggestions = result.getOrThrow()
        assertEquals(5, suggestions.size)

        val first = suggestions[0]
        assertEquals("W_123456_0", first.id)
        assertEquals("Monas", first.name)
        assertEquals(
            "Gambir, Jakarta, Daerah Khusus Ibukota Jakarta, Indonesia",
            first.address,
        )
        assertEquals(-6.17539, first.lat!!, 0.0)
        assertEquals(106.82715, first.lng!!, 0.0)
        assertFalse(first.needsDetails)

        val second = suggestions[1]
        assertEquals("N_456789_1", second.id)
        // Blank name falls back to the street.
        assertEquals("Jalan Jenderal Sudirman", second.name)
        // Street is omitted from the address when it equals the chosen name, and blanks are skipped.
        assertEquals("Jakarta, Indonesia", second.address)
        assertEquals(-6.2, second.lat!!, 0.0)
        assertEquals(106.8, second.lng!!, 0.0)

        val third = suggestions[2]
        assertEquals("p_2_2", third.id)
        assertEquals("Jalan Thamrin", third.name)
        assertEquals("Jakarta, Indonesia", third.address)

        val fourth = suggestions[3]
        assertEquals("R_3_3", fourth.id)
        assertEquals("Kota Bogor", fourth.name)
        assertEquals("Bogor, Jawa Barat, Indonesia", fourth.address)

        val fifth = suggestions[4]
        assertEquals("Lokasi", fifth.name)
        assertEquals("Banten, Indonesia", fifth.address)

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/", request.requestUrl!!.encodedPath)
        assertEquals("Monas Jakarta", request.requestUrl!!.queryParameter("q"))
        assertEquals("6", request.requestUrl!!.queryParameter("limit"))
        assertEquals("en", request.requestUrl!!.queryParameter("lang"))
        assertTrue(request.requestUrl!!.encodedQuery!!.contains("Monas%20Jakarta"))
        assertEquals("LokaGPS/1.0 (Android; com.lokagps.app)", request.getHeader("User-Agent"))
        assertNull(request.requestUrl!!.queryParameter("langId"))
        assertFalse(request.path!!.contains("lang=id"))
    }

    @Test
    fun searchEncodesSpecialCharactersInQuery() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"features\":[]}"))
        val result = repository.search("Jl. Braga & Cihampelas?")
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
        val request = server.takeRequest()
        assertEquals("Jl. Braga & Cihampelas?", request.requestUrl!!.queryParameter("q"))
        assertFalse(request.path!!.contains(" "))
        val encodedQuery = request.requestUrl!!.encodedQuery!!
        assertTrue(encodedQuery.contains("Jl.%20Braga%20%26%20Cihampelas%3F"))
        assertEquals("/api/", request.requestUrl!!.encodedPath)
    }

    @Test
    fun searchWithNoFeaturesReturnsEmptySuccess() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"features\":[]}"))
        val result = repository.search("tempat yang tidak ada")
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun searchBlankQueryReturnsEmptyWithoutRequest() = runBlocking {
        val result = repository.search("   ")
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun searchSkipsFeaturesWithoutValidCoordinates() = runBlocking {
        val body = """
            {"features":[
              {"geometry":{"coordinates":[106.8]},"properties":{"name":"Tanpa Lat"}},
              {"geometry":{"coordinates":["x",-6.2]},"properties":{"name":"Rusak"}},
              {"geometry":{"coordinates":[106.8,-6.2]},"properties":{"name":"Valid"}}
            ]}
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))
        val result = repository.search("valid")
        assertTrue(result.isSuccess)
        val list = result.getOrThrow()
        assertEquals(1, list.size)
        assertEquals("Valid", list[0].name)
        assertEquals("p_2_2", list[0].id)
    }

    @Test
    fun searchHttpErrorMalformedJsonAndNetworkErrorReturnFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500).setBody("Internal Server Error"))
        val httpError = repository.search("Monas")
        assertTrue(httpError.isFailure)
        assertTrue(httpError.exceptionOrNull() is IllegalStateException)
        assertNotNull(httpError.exceptionOrNull()!!.message)

        server.enqueue(MockResponse().setResponseCode(200).setBody("not json at all"))
        val malformed = repository.search("Monas")
        assertTrue(malformed.isFailure)
        assertTrue(malformed.exceptionOrNull() is IllegalStateException)

        server.enqueue(MockResponse().setResponseCode(200).setBody("[1,2,3]"))
        val wrongRoot = repository.search("Monas")
        assertTrue(wrongRoot.isFailure)

        server.shutdown()
        val network = repository.search("Monas")
        assertTrue(network.isFailure)
        assertTrue(network.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun reverseParsesFirstFeatureAndUsesRequestedCoordinates() = runBlocking {
        val body = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "geometry": { "type": "Point", "coordinates": [106.82715, -6.17539] },
                  "properties": {
                    "name": "Monumen Nasional",
                    "street": "Gambir",
                    "city": "Jakarta",
                    "state": "Daerah Khusus Ibukota Jakarta",
                    "country": "Indonesia",
                    "postcode": "10110",
                    "osm_id": 777,
                    "osm_type": "W"
                  }
                },
                {
                  "type": "Feature",
                  "geometry": { "type": "Point", "coordinates": [106.9, -6.3] },
                  "properties": { "name": "Feature Kedua" }
                }
              ]
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))

        val result = repository.reverse(lat = -6.2, lng = 106.8)
        assertTrue(result.isSuccess)
        val place = result.getOrThrow()
        assertEquals("Monumen Nasional", place.name)
        assertEquals("Gambir, Jakarta, Daerah Khusus Ibukota Jakarta, Indonesia", place.address)
        // Requested coordinates win over the feature's slightly different coordinates.
        assertEquals(-6.2, place.lat, 0.0)
        assertEquals(106.8, place.lng, 0.0)

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/reverse", request.requestUrl!!.encodedPath)
        assertEquals("106.8", request.requestUrl!!.queryParameter("lon"))
        assertEquals("-6.2", request.requestUrl!!.queryParameter("lat"))
        assertEquals("1", request.requestUrl!!.queryParameter("limit"))
        assertEquals("en", request.requestUrl!!.queryParameter("lang"))
        assertEquals("LokaGPS/1.0 (Android; com.lokagps.app)", request.getHeader("User-Agent"))
    }

    @Test
    fun reverseEmptyResultReturnsFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"features\":[]}"))
        val result = repository.reverse(-6.2, 106.8)
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertTrue(error!!.message!!.contains("Alamat tidak ditemukan"))
    }

    @Test
    fun reverseErrorsReturnFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503).setBody("Service Unavailable"))
        val httpError = repository.reverse(-6.2, 106.8)
        assertTrue(httpError.isFailure)
        assertTrue(httpError.exceptionOrNull() is IllegalStateException)

        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>not json</html>"))
        val malformed = repository.reverse(-6.2, 106.8)
        assertTrue(malformed.isFailure)
        assertTrue(malformed.exceptionOrNull() is IllegalStateException)

        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"features\":[{\"properties\":{\"name\":\"No Geometry\"}}]}"))
        val noGeometry = repository.reverse(-6.2, 106.8)
        assertTrue(noGeometry.isFailure)
        assertTrue(noGeometry.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun defaultConstructorIsZeroArgCallable() {
        val repo = PhotonGeocodingRepository()
        assertNotNull(repo)
    }
}
