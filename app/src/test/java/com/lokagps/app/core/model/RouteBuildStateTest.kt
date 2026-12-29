package com.lokagps.app.core.model

import com.lokagps.app.core.util.Geo
import com.lokagps.app.core.util.PolylineCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteBuildStateTest {

    private val a = LatLng(-6.200000, 106.800000)
    private val w = LatLng(-6.195000, 106.810000)
    private val b = LatLng(-6.190000, 106.820000)

    private fun customDraft(
        targetSpeedKmh: Double? = 36.0,
        travelProfile: TravelProfile = TravelProfile.VEHICLE,
        realismPercent: Int = 30,
    ) = RouteDraft(
        origin = RouteEndpoint(name = "A", lat = a.lat, lng = a.lng),
        destination = RouteEndpoint(name = "B", lat = b.lat, lng = b.lng),
        waypoints = listOf(
            RouteWaypoint(id = "w1", name = "W1", lat = w.lat, lng = w.lng),
        ),
        travelProfile = travelProfile,
        targetSpeedKmh = targetSpeedKmh,
        realismPercent = realismPercent,
        routingMode = RoutingMode.CUSTOM,
    )

    @Test
    fun customAlternativeBuildsStraightPolylineWithPrecisionFive() {
        val draft = customDraft()
        val alt = draft.buildCustomAlternative()
        assertNotNull(alt)
        alt!!
        assertEquals("custom", alt.id)
        assertEquals("Rute Kustom", alt.label)
        assertEquals(5, alt.polylinePrecision)

        val decoded = PolylineCodec.decode(alt.encodedPolyline, 5)
        assertEquals(3, decoded.size)
        assertEquals(a.lat, decoded[0].lat, 1e-5)
        assertEquals(a.lng, decoded[0].lng, 1e-5)
        assertEquals(w.lat, decoded[1].lat, 1e-5)
        assertEquals(w.lng, decoded[1].lng, 1e-5)
        assertEquals(b.lat, decoded[2].lat, 1e-5)
        assertEquals(b.lng, decoded[2].lng, 1e-5)

        val expectedDistance = Geo.pathLengthMeters(decoded)
        assertEquals(expectedDistance, alt.distanceMeters, 1e-6)
        val expectedDuration = expectedDistance / (36.0 / 3.6)
        assertEquals(expectedDuration, alt.durationSeconds, 1e-6)
    }

    @Test
    fun customAlternativeUsesProfileDefaultSpeedWhenTargetIsNull() {
        val walking = customDraft(targetSpeedKmh = null, travelProfile = TravelProfile.WALKING)
            .buildCustomAlternative()!!
        val walkingDistance = walking.distanceMeters
        assertEquals(walkingDistance / (5.0 / 3.6), walking.durationSeconds, 1e-6)

        val vehicle = customDraft(targetSpeedKmh = null, travelProfile = TravelProfile.VEHICLE)
            .buildCustomAlternative()!!
        assertEquals(vehicle.distanceMeters / (40.0 / 3.6), vehicle.durationSeconds, 1e-6)
    }

    @Test
    fun customAlternativeRequiresAtLeastTwoDistinctStops() {
        assertNull(RouteDraft().buildCustomAlternative())
        assertNull(
            RouteDraft(
                origin = RouteEndpoint(name = "A", lat = a.lat, lng = a.lng),
                routingMode = RoutingMode.CUSTOM,
            ).buildCustomAlternative(),
        )
        // Identical A and B produce zero distance and must not be considered a route.
        assertNull(
            RouteDraft(
                origin = RouteEndpoint(name = "A", lat = a.lat, lng = a.lng),
                destination = RouteEndpoint(name = "B", lat = a.lat, lng = a.lng),
                routingMode = RoutingMode.CUSTOM,
            ).buildCustomAlternative(),
        )
    }

    @Test
    fun toSessionConfigCarriesRoutingModeRealismAndGeometry() {
        val alt = customDraft(realismPercent = 42).buildCustomAlternative()!!
        val draft = customDraft(realismPercent = 99).copy(
            alternatives = listOf(alt),
            selectedAlternativeId = alt.id,
        )
        val config = draft.toSessionConfig("session-x", accuracyMeters = 7.0, createdAtMillis = 123L)
        assertNotNull(config)
        config!!
        assertEquals(RoutingMode.CUSTOM, config.routingMode)
        assertEquals(50, config.realismPercent)
        assertEquals(alt.encodedPolyline, config.encodedOutboundPath)
        assertEquals(5, config.polylinePrecision)
        assertEquals(alt.distanceMeters, config.routeDistanceMeters, 0.0)
        assertEquals(alt.durationSeconds, config.routeDurationSeconds, 0.0)
        assertEquals(36.0, config.targetSpeedKmh, 0.0)
        assertEquals(7.0, config.accuracyMeters, 0.0)
        assertEquals(123L, config.createdAtMillis)
    }

    @Test
    fun fromSavedRoutePreservesStoredRealismAndRoutingMode() {
        val saved = SavedRoute(
            id = 9L,
            name = "Simpanan",
            origin = RouteEndpoint(name = "A", lat = a.lat, lng = a.lng),
            destination = RouteEndpoint(name = "B", lat = b.lat, lng = b.lng),
            encodedPolyline = "abc",
            distanceMeters = 500.0,
            durationSeconds = 50.0,
            realismPercent = 44,
            routingMode = RoutingMode.CUSTOM,
        )
        val draft = RouteDraft.fromSavedRoute(saved)
        assertEquals(44, draft.realismPercent)
        assertEquals(RoutingMode.CUSTOM, draft.routingMode)
        assertEquals(500.0, draft.selectedAlternative?.distanceMeters ?: 0.0, 0.0)
        assertTrue(draft.selectedAlternative?.encodedPolyline == "abc")
    }
}
