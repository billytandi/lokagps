package com.lokagps.app.data.remote

import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.LatLng
import com.lokagps.app.core.model.RouteEndpoint
import com.lokagps.app.core.model.RouteWaypoint
import com.lokagps.app.core.model.TravelProfile
import com.lokagps.app.core.util.PolylineCodec
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

class ValhallaRoutingRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: ValhallaRoutingRepository

    private val origin = RouteEndpoint(name = "A", address = "Alamat A", lat = -6.20000, lng = 106.80000)
    private val destination = RouteEndpoint(name = "B", address = "", lat = -6.18000, lng = 106.82000)
    private val waypoint = RouteWaypoint(id = "w1", name = "W", address = "", lat = -6.19000, lng = 106.81000)

    private val p0 = LatLng(-6.20000, 106.80000)
    private val p1 = LatLng(-6.19500, 106.80500)
    private val p2 = LatLng(-6.19000, 106.81000)
    private val p3 = LatLng(-6.18500, 106.81500)
    private val p4 = LatLng(-6.18000, 106.82000)

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        repository = ValhallaRoutingRepository(
            client = OkHttpClient(),
            baseUrl = server.url("/").toString().trimEnd('/'),
        )
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    private fun shapeJson(points: List<LatLng>): String =
        JsonPrimitive(PolylineCodec.encode(points, 6)).toString()

    private fun tripJson(
        legs: List<List<LatLng>>,
        lengthKm: Double,
        timeSeconds: Double,
        status: Int = 0,
        statusMessage: String? = null,
    ): String {
        val legsArray = if (legs.isEmpty()) {
            "[]"
        } else {
            "[" + legs.joinToString(",") { "{\"shape\":${shapeJson(it)}}" } + "]"
        }
        val statusMessageJson = if (statusMessage != null) ",\"status_message\":\"$statusMessage\"" else ""
        return "{\"status\":$status$statusMessageJson," +
            "\"summary\":{\"length\":$lengthKm,\"time\":$timeSeconds}," +
            "\"legs\":$legsArray}"
    }

    private fun responseBody(
        primary: String,
        alternates: List<String> = emptyList(),
    ): String {
        val alternatesJson = alternates.joinToString(",") { "{\"trip\":$it}" }
        return "{\"trip\":$primary" +
            (if (alternates.isNotEmpty()) ",\"alternates\":[$alternatesJson]" else "") +
            "}"
    }

    @Test
    fun vehicleRequestSendsExpectedBodyAndParsesPrimaryAndAlternates() = runBlocking {
        val primaryTrip = tripJson(
            legs = listOf(listOf(p0, p1, p2), listOf(p2, p3)),
            lengthKm = 12.34,
            timeSeconds = 567.8,
        )
        val alt1Trip = tripJson(legs = listOf(listOf(p0, p4)), lengthKm = 13.5, timeSeconds = 600.0)
        val alt2Trip = tripJson(legs = listOf(listOf(p0, p1, p4)), lengthKm = 14.0, timeSeconds = 650.0)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(responseBody(primaryTrip, listOf(alt1Trip, alt2Trip))),
        )

        val result = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        assertTrue(result.isSuccess)
        val alternatives = result.getOrThrow()
        assertEquals(3, alternatives.size)

        val primary = alternatives[0]
        assertEquals("primary", primary.id)
        assertEquals("Rute Tercepat", primary.label)
        assertEquals(12_340.0, primary.distanceMeters, 1e-6)
        assertEquals(567.8, primary.durationSeconds, 1e-6)
        assertEquals(5, primary.polylinePrecision)
        assertEquals(listOf(p0, p1, p2, p3), PolylineCodec.decode(primary.encodedPolyline, 5))

        val alt1 = alternatives[1]
        assertEquals("alt-1", alt1.id)
        assertEquals("Alternatif 1", alt1.label)
        assertEquals(13_500.0, alt1.distanceMeters, 1e-6)
        assertEquals(600.0, alt1.durationSeconds, 1e-6)
        assertEquals(listOf(p0, p4), PolylineCodec.decode(alt1.encodedPolyline, 5))

        val alt2 = alternatives[2]
        assertEquals("alt-2", alt2.id)
        assertEquals("Alternatif 2", alt2.label)
        assertEquals(14_000.0, alt2.distanceMeters, 1e-6)
        assertEquals(650.0, alt2.durationSeconds, 1e-6)
        assertEquals(listOf(p0, p1, p4), PolylineCodec.decode(alt2.encodedPolyline, 5))

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/route", request.path)
        assertEquals("LokaGPS/1.0 (Android; com.lokagps.app)", request.getHeader("User-Agent"))
        assertEquals("application/json", request.getHeader("Accept"))
        assertTrue(request.getHeader("Content-Type")!!.startsWith("application/json"))

        val body = AppJson.parseToJsonElement(request.body.readUtf8()).jsonObject
        val locations = body["locations"]!!.jsonArray
        assertEquals(2, locations.size)
        assertEquals(-6.2, locations[0].jsonObject["lat"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(106.8, locations[0].jsonObject["lon"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals("break", locations[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(-6.18, locations[1].jsonObject["lat"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(106.82, locations[1].jsonObject["lon"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals("auto", body["costing"]!!.jsonPrimitive.content)
        assertEquals("kilometers", body["directions_options"]!!.jsonObject["units"]!!.jsonPrimitive.content)
        assertEquals(2, body["alternates"]!!.jsonPrimitive.int)
    }

    @Test
    fun walkingRequestWithWaypointUsesPedestrianCostingAndOmitsAlternatesParam() = runBlocking {
        val primaryTrip = tripJson(
            legs = listOf(listOf(p0, p2), listOf(p2, p3), listOf(p3, p4)),
            lengthKm = 5.5,
            timeSeconds = 3200.0,
        )
        val altTrip = tripJson(legs = listOf(listOf(p0, p1, p4)), lengthKm = 6.0, timeSeconds = 3500.0)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(responseBody(primaryTrip, listOf(altTrip))),
        )

        val result = repository.getRoutes(origin, listOf(waypoint), destination, TravelProfile.WALKING)
        assertTrue(result.isSuccess)
        val alternatives = result.getOrThrow()
        assertEquals(2, alternatives.size)
        assertEquals(5_500.0, alternatives[0].distanceMeters, 1e-6)
        assertEquals(3200.0, alternatives[0].durationSeconds, 1e-6)
        // Junction points p2 and p3 must not be duplicated.
        assertEquals(listOf(p0, p2, p3, p4), PolylineCodec.decode(alternatives[0].encodedPolyline, 5))
        assertEquals("alt-1", alternatives[1].id)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/route", request.path)
        val body = AppJson.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals("pedestrian", body["costing"]!!.jsonPrimitive.content)
        val locations = body["locations"]!!.jsonArray
        assertEquals(3, locations.size)
        assertEquals(-6.2, locations[0].jsonObject["lat"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(-6.19, locations[1].jsonObject["lat"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(106.81, locations[1].jsonObject["lon"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(-6.18, locations[2].jsonObject["lat"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertNull("alternates must not be requested when waypoints exist", body["alternates"])
        assertEquals("kilometers", body["directions_options"]!!.jsonObject["units"]!!.jsonPrimitive.content)
    }

    @Test
    fun duplicateJunctionPointsAreDroppedButNonJunctionPointsRemain() = runBlocking {
        // Leg 2 starts with the same point leg 1 ended on; leg 2 also repeats a point internally.
        val primaryTrip = tripJson(
            legs = listOf(
                listOf(p0, p1, p2),
                listOf(p2, p2, p3),
            ),
            lengthKm = 1.0,
            timeSeconds = 100.0,
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody(responseBody(primaryTrip)))

        val result = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        val alternatives = result.getOrThrow()
        assertEquals(1, alternatives.size)
        assertEquals(
            listOf(p0, p1, p2, p2, p3),
            PolylineCodec.decode(alternatives[0].encodedPolyline, 5),
        )
    }

    @Test
    fun tripsWithoutPointsAreSkipped() = runBlocking {
        val primaryTrip = tripJson(legs = listOf(listOf(p0, p4)), lengthKm = 3.0, timeSeconds = 200.0)
        val emptyAlt = tripJson(legs = emptyList(), lengthKm = 4.0, timeSeconds = 300.0)
        val blankShapeAlt = "{\"status\":0,\"summary\":{\"length\":4.5,\"time\":310.0}," +
            "\"legs\":[{\"shape\":\"\"}]}"
        val validAlt = tripJson(legs = listOf(listOf(p0, p1)), lengthKm = 5.0, timeSeconds = 400.0)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(responseBody(primaryTrip, listOf(emptyAlt, blankShapeAlt, validAlt))),
        )

        val result = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        assertTrue(result.isSuccess)
        val alternatives = result.getOrThrow()
        assertEquals(2, alternatives.size)
        assertEquals("primary", alternatives[0].id)
        assertEquals("alt-1", alternatives[1].id)
        assertEquals("Alternatif 1", alternatives[1].label)
        assertEquals(5_000.0, alternatives[1].distanceMeters, 1e-6)
        assertEquals(listOf(p0, p1), PolylineCodec.decode(alternatives[1].encodedPolyline, 5))
    }

    @Test
    fun alternateWithNonZeroStatusIsSkipped() = runBlocking {
        val primaryTrip = tripJson(legs = listOf(listOf(p0, p4)), lengthKm = 3.0, timeSeconds = 200.0)
        val badAlt = tripJson(
            legs = listOf(listOf(p0, p1)),
            lengthKm = 4.0,
            timeSeconds = 300.0,
            status = 2,
        )
        val goodAlt = tripJson(legs = listOf(listOf(p0, p2)), lengthKm = 5.0, timeSeconds = 400.0)
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(responseBody(primaryTrip, listOf(badAlt, goodAlt))),
        )

        val alternatives = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
            .getOrThrow()
        assertEquals(2, alternatives.size)
        assertEquals("alt-1", alternatives[1].id)
        assertEquals(5_000.0, alternatives[1].distanceMeters, 1e-6)
    }

    @Test
    fun httpErrorReturnsFailureWithFriendlyMessage() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500).setBody("Internal Server Error"))
        val result = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertNotNull(error!!.message)
        assertTrue(error.message!!.isNotBlank())
        assertTrue(error.message!!.contains("500"))

        server.enqueue(MockResponse().setResponseCode(400).setBody("{\"error\":\"bad request\"}"))
        val badRequest = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        assertTrue(badRequest.isFailure)
        assertTrue(badRequest.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun nonZeroTripStatusReturnsFailure() = runBlocking {
        val failedTrip = tripJson(
            legs = emptyList(),
            lengthKm = 0.0,
            timeSeconds = 0.0,
            status = 4,
            statusMessage = "No path could be found",
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody(responseBody(failedTrip)))
        val result = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertNotNull(error!!.message)
        assertFalse(error.message.isNullOrBlank())
    }

    @Test
    fun malformedJsonReturnsFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{not valid json"))
        val result = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertFalse(result.exceptionOrNull()!!.message.isNullOrBlank())
    }

    @Test
    fun missingTripOrEmptyPrimaryTripReturnsFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"status\":0}"))
        val missingTrip = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        assertTrue(missingTrip.isFailure)
        assertTrue(missingTrip.exceptionOrNull() is IllegalStateException)

        // Non-standard JSON shape (root array) also fails cleanly.
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
        val arrayRoot = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        assertTrue(arrayRoot.isFailure)

        val emptyPrimary = tripJson(legs = emptyList(), lengthKm = 0.0, timeSeconds = 0.0)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(responseBody(emptyPrimary, listOf(tripJson(listOf(listOf(p0, p1)), 1.0, 10.0)))),
        )
        val noPrimary = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        assertTrue(noPrimary.isFailure)
        assertTrue(noPrimary.exceptionOrNull() is IllegalStateException)

        // Missing summary still yields a route when shape exists.
        val noSummary = "{\"status\":0,\"legs\":[{\"shape\":${shapeJson(listOf(p0, p1))}}]}"
        server.enqueue(MockResponse().setResponseCode(200).setBody(responseBody(noSummary)))
        val withoutSummary = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        assertTrue(withoutSummary.isSuccess)
        assertEquals(0.0, withoutSummary.getOrThrow()[0].distanceMeters, 0.0)
        assertEquals(0.0, withoutSummary.getOrThrow()[0].durationSeconds, 0.0)
        assertEquals(listOf(p0, p1), PolylineCodec.decode(withoutSummary.getOrThrow()[0].encodedPolyline, 5))
    }

    @Test
    fun networkFailureReturnsFailureInsteadOfThrowing() = runBlocking {
        server.shutdown()
        val result = repository.getRoutes(origin, emptyList(), destination, TravelProfile.VEHICLE)
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertFalse(error!!.message.isNullOrBlank())
    }

    @Test
    fun defaultConstructorIsZeroArgCallable() {
        val repo = ValhallaRoutingRepository()
        assertNotNull(repo)
    }
}
