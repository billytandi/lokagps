package com.lokagps.app.data.local

import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.RouteEndpoint
import com.lokagps.app.core.model.RouteWaypoint
import com.lokagps.app.core.model.RoutingMode
import com.lokagps.app.core.model.SavedLocation
import com.lokagps.app.core.model.SavedRoute
import com.lokagps.app.core.model.TravelProfile
import com.lokagps.app.core.model.TripMode
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteMappersTest {

    @Test
    fun locationEntityRoundTrip() {
        val model = SavedLocation(
            id = 7L,
            name = "Monas",
            address = "Gambir, Jakarta",
            lat = -6.1754,
            lng = 106.8272,
            createdAt = 1000L,
            lastUsedAt = 2000L,
        )
        val entity = model.toEntity()
        assertEquals(7L, entity.id)
        assertEquals("Monas", entity.name)
        assertEquals("Gambir, Jakarta", entity.address)
        assertEquals(-6.1754, entity.lat, 0.0)
        assertEquals(106.8272, entity.lng, 0.0)
        assertEquals(1000L, entity.createdAt)
        assertEquals(2000L, entity.lastUsedAt)
        assertEquals(model, entity.toModel())
    }

    @Test
    fun routeEntityRoundTripStoresComplexFieldsAsJson() {
        val model = SavedRoute(
            id = 12L,
            name = "Rumah ke Kantor",
            origin = RouteEndpoint(name = "Rumah", address = "Jl. A No. 1", lat = -6.2, lng = 106.8),
            destination = RouteEndpoint(name = "Kantor", address = "Jl. B No. 2", lat = -6.21, lng = 106.82),
            waypoints = listOf(
                RouteWaypoint(id = "w1", name = "Belok Kiri", address = "Jl. C", lat = -6.205, lng = 106.81),
                RouteWaypoint(id = "w2", name = "Belok Kanan", address = "", lat = -6.207, lng = 106.815),
            ),
            travelProfile = TravelProfile.WALKING,
            encodedPolyline = "abcXYZ",
            polylinePrecision = 6,
            distanceMeters = 12345.6,
            durationSeconds = 789.0,
            tripMode = TripMode.ROUNDTRIP,
            roundCount = 4,
            targetSpeedKmh = 25.5,
            enhanceRealism = true,
            holdAtEnd = true,
            createdAt = 111L,
            lastUsedAt = 222L,
        )
        val entity = model.toEntity()
        assertEquals(12L, entity.id)
        assertEquals("Rumah ke Kantor", entity.name)
        assertEquals("WALKING", entity.travelProfile)
        assertEquals("ROUNDTRIP", entity.tripMode)
        assertEquals("abcXYZ", entity.encodedPolyline)
        assertEquals(6, entity.polylinePrecision)
        assertEquals(12345.6, entity.distanceMeters, 0.0)
        assertEquals(789.0, entity.durationSeconds, 0.0)
        assertEquals(4, entity.roundCount)
        assertEquals(25.5, entity.targetSpeedKmh, 0.0)
        assertTrue(entity.enhanceRealism)
        assertTrue(entity.holdAtEnd)
        assertEquals(111L, entity.createdAt)
        assertEquals(222L, entity.lastUsedAt)

        // Complex fields are stored as valid JSON strings.
        assertTrue(AppJson.parseToJsonElement(entity.originJson).jsonObject.containsKey("name"))
        assertTrue(AppJson.parseToJsonElement(entity.destinationJson).jsonObject.containsKey("address"))
        val waypointsArray = AppJson.parseToJsonElement(entity.waypointsJson)
        assertTrue(waypointsArray.toString().contains("Belok Kiri"))

        assertEquals(model, entity.toModel())
    }

    @Test
    fun defaultValuesRoundTripWithEmptyWaypoints() {
        val model = SavedRoute(
            id = 0L,
            name = "Simple",
            origin = RouteEndpoint(name = "A", lat = 1.0, lng = 2.0),
            destination = RouteEndpoint(name = "B", lat = 3.0, lng = 4.0),
            encodedPolyline = "xyz",
            distanceMeters = 100.0,
            durationSeconds = 10.0,
        )
        val restored = model.toEntity().toModel()
        assertEquals(model, restored)
        assertEquals(TravelProfile.VEHICLE, restored.travelProfile)
        assertEquals(TripMode.ONE_TRIP, restored.tripMode)
        assertEquals(emptyList<RouteWaypoint>(), restored.waypoints)
    }

    @Test
    fun corruptJsonAndUnknownEnumsFallBackGracefully() {
        val entity = FavoriteRouteEntity(
            id = 5L,
            name = "Rusak",
            originJson = "{not json",
            destinationJson = "[]",
            waypointsJson = "{\"bukan\":\"array\"}",
            travelProfile = "UNKNOWN_PROFILE",
            encodedPolyline = "abc",
            polylinePrecision = 5,
            distanceMeters = 0.0,
            durationSeconds = 0.0,
            tripMode = "UNKNOWN_MODE",
            roundCount = 1,
            targetSpeedKmh = 40.0,
            enhanceRealism = false,
            holdAtEnd = false,
            createdAt = 1L,
            lastUsedAt = 2L,
        )
        val model = entity.toModel()
        assertEquals(5L, model.id)
        assertEquals("", model.origin.name)
        assertEquals(0.0, model.origin.lat, 0.0)
        assertEquals("", model.destination.name)
        assertEquals(emptyList<RouteWaypoint>(), model.waypoints)
        assertEquals(TravelProfile.VEHICLE, model.travelProfile)
        assertEquals(TripMode.ONE_TRIP, model.tripMode)
    }

    @Test
    fun routeEntityRoundTripPreservesRoutingModeAndRealismPercent() {
        val model = SavedRoute(
            id = 21L,
            name = "Kustom",
            origin = RouteEndpoint(name = "A", lat = -6.2, lng = 106.8),
            destination = RouteEndpoint(name = "B", lat = -6.21, lng = 106.82),
            encodedPolyline = "abc",
            distanceMeters = 1000.0,
            durationSeconds = 100.0,
            realismPercent = 45,
            routingMode = RoutingMode.CUSTOM,
        )
        val entity = model.toEntity()
        assertEquals("CUSTOM", entity.routingMode)
        assertEquals(45, entity.realismPercent)
        val restored = entity.toModel()
        assertEquals(model, restored)
        assertEquals(RoutingMode.CUSTOM, restored.routingMode)
        assertEquals(45, restored.realismPercent)
    }

    @Test
    fun invalidRoutingModeAndOutOfRangeRealismFallBackSafely() {
        val base = FavoriteRouteEntity(
            id = 22L,
            name = "Legacy",
            originJson = "{}",
            destinationJson = "{}",
            waypointsJson = "[]",
            travelProfile = "VEHICLE",
            encodedPolyline = "abc",
            polylinePrecision = 5,
            distanceMeters = 1.0,
            durationSeconds = 1.0,
            tripMode = "ONE_TRIP",
            roundCount = 1,
            targetSpeedKmh = 40.0,
            enhanceRealism = false,
            holdAtEnd = false,
            createdAt = 1L,
            lastUsedAt = 2L,
        )
        val invalid = base.copy(routingMode = "UNKNOWN", realismPercent = 999).toModel()
        assertEquals(RoutingMode.ROAD, invalid.routingMode)
        assertEquals(50, invalid.realismPercent)

        val low = base.copy(routingMode = "CUSTOM", realismPercent = -5).toModel()
        assertEquals(RoutingMode.CUSTOM, low.routingMode)
        assertEquals(1, low.realismPercent)
    }

    @Test
    fun savedRouteIsNotSerializedWithAlternativesField() {
        val model = SavedRoute(
            id = 1L,
            name = "No alternatives",
            origin = RouteEndpoint(name = "A", lat = 0.0, lng = 0.0),
            destination = RouteEndpoint(name = "B", lat = 1.0, lng = 1.0),
            encodedPolyline = "abc",
            distanceMeters = 1.0,
            durationSeconds = 1.0,
        )
        val json = AppJson.encodeToString(SavedRoute.serializer(), model)
        assertNull(
            AppJson.parseToJsonElement(json).jsonObject["alternatives"],
        )
    }
}
