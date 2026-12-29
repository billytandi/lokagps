package com.lokagps.app.core.model

import com.lokagps.app.core.util.Geo
import com.lokagps.app.core.util.PolylineCodec
import kotlinx.serialization.Serializable

/**
 * UI-facing state of the Routes editor. Kept in core.model so the UI can be restored from a
 * favorite route or from a running session without depending on any screen implementation.
 */
@Serializable
data class RouteDraft(
    val origin: RouteEndpoint? = null,
    val destination: RouteEndpoint? = null,
    val waypoints: List<RouteWaypoint> = emptyList(),
    val travelProfile: TravelProfile = TravelProfile.VEHICLE,
    val alternatives: List<RouteAlternative> = emptyList(),
    val selectedAlternativeId: String? = null,
    val tripMode: TripMode = TripMode.ONE_TRIP,
    val roundCount: Int = 1,
    val targetSpeedKmh: Double? = null,
    val enhanceRealism: Boolean = false,
    val holdAtEnd: Boolean = false,
    val realismPercent: Int = 30,
    val routingMode: RoutingMode = RoutingMode.ROAD,
) {
    val selectedAlternative: RouteAlternative?
        get() = alternatives.firstOrNull { it.id == selectedAlternativeId } ?: alternatives.firstOrNull()

    /** Endpoints plus ordered intermediate waypoints for routing requests. */
    fun routeStops(): List<LatLng> {
        val stops = ArrayList<LatLng>()
        origin?.let { stops.add(it.toLatLng()) }
        waypoints.forEach { stops.add(LatLng(it.lat, it.lng)) }
        destination?.let { stops.add(it.toLatLng()) }
        return stops
    }

    /**
     * Builds the single straight-line polyline A -> W1..Wn -> B used by Kustom mode.
     * Geometry uses precision 5, distance is the Haversine path length, and duration is derived
     * from the effective target speed / travel profile. Returns null when fewer than 2 stops exist.
     */
    fun buildCustomAlternative(): RouteAlternative? {
        val points = routeStops()
        if (points.size < 2) return null
        val encoded = PolylineCodec.encode(points, 5)
        val decoded = PolylineCodec.decode(encoded, 5)
        val distance = Geo.pathLengthMeters(decoded)
        if (!distance.isFinite() || distance <= 0.0) return null
        val speedKmh = targetSpeedKmh ?: defaultSpeedFor(travelProfile)
        val duration = if (speedKmh > 0.0) distance / (speedKmh / 3.6) else 0.0
        return RouteAlternative(
            id = "custom",
            distanceMeters = distance,
            durationSeconds = duration,
            encodedPolyline = encoded,
            polylinePrecision = 5,
            label = "Rute Kustom",
        )
    }

    fun toSessionConfig(
        sessionId: String,
        accuracyMeters: Double = 5.0,
        createdAtMillis: Long = System.currentTimeMillis(),
    ): SessionConfig? {
        val o = origin ?: return null
        val d = destination ?: return null
        val alt = selectedAlternative ?: return null
        return SessionConfig(
            sessionId = sessionId,
            mode = SessionMode.ROUTE,
            origin = o.toLatLng(),
            originName = o.name,
            originAddress = o.address,
            destination = d.toLatLng(),
            destinationName = d.name,
            destinationAddress = d.address,
            waypoints = waypoints,
            travelProfile = travelProfile,
            routingMode = routingMode,
            encodedOutboundPath = alt.encodedPolyline,
            polylinePrecision = alt.polylinePrecision,
            routeDistanceMeters = alt.distanceMeters,
            routeDurationSeconds = alt.durationSeconds,
            tripMode = tripMode,
            roundCount = if (tripMode == TripMode.ROUNDTRIP) roundCount.coerceIn(1, 99) else 1,
            targetSpeedKmh = (targetSpeedKmh ?: defaultSpeedFor(travelProfile)).coerceIn(0.0, 150.0),
            enhanceRealism = enhanceRealism,
            holdAtEnd = holdAtEnd,
            realismPercent = realismPercent.coerceIn(1, 50),
            accuracyMeters = accuracyMeters,
            createdAtMillis = createdAtMillis,
        )
    }

    companion object {
        fun defaultSpeedFor(profile: TravelProfile): Double = when (profile) {
            TravelProfile.WALKING -> 5.0
            TravelProfile.VEHICLE -> 40.0
        }

        fun fromSession(config: SessionConfig): RouteDraft {
            val origin = RouteEndpoint(
                name = config.originName ?: "Titik A",
                address = config.originAddress.orEmpty(),
                lat = config.origin?.lat ?: 0.0,
                lng = config.origin?.lng ?: 0.0,
            )
            val destination = RouteEndpoint(
                name = config.destinationName ?: "Titik B",
                address = config.destinationAddress.orEmpty(),
                lat = config.destination?.lat ?: 0.0,
                lng = config.destination?.lng ?: 0.0,
            )
            val alternative = RouteAlternative(
                id = "active",
                distanceMeters = config.routeDistanceMeters,
                durationSeconds = config.routeDurationSeconds,
                encodedPolyline = config.encodedOutboundPath,
                polylinePrecision = config.polylinePrecision,
                label = "Rute aktif",
            )
            return RouteDraft(
                origin = origin,
                destination = destination,
                waypoints = config.waypoints,
                travelProfile = config.travelProfile,
                alternatives = listOf(alternative),
                selectedAlternativeId = alternative.id,
                tripMode = config.tripMode,
                roundCount = config.roundCount,
                targetSpeedKmh = config.targetSpeedKmh,
                enhanceRealism = config.enhanceRealism,
                holdAtEnd = config.holdAtEnd,
                realismPercent = config.realismPercent,
                routingMode = config.routingMode,
            )
        }

        fun fromSavedRoute(route: SavedRoute): RouteDraft = RouteDraft(
            origin = route.origin,
            destination = route.destination,
            waypoints = route.waypoints,
            travelProfile = route.travelProfile,
            alternatives = listOf(
                RouteAlternative(
                    id = "saved-${route.id}",
                    distanceMeters = route.distanceMeters,
                    durationSeconds = route.durationSeconds,
                    encodedPolyline = route.encodedPolyline,
                    polylinePrecision = route.polylinePrecision,
                    label = "Rute tersimpan",
                ),
            ),
            selectedAlternativeId = "saved-${route.id}",
            tripMode = route.tripMode,
            roundCount = route.roundCount,
            targetSpeedKmh = route.targetSpeedKmh,
            enhanceRealism = route.enhanceRealism,
            holdAtEnd = route.holdAtEnd,
            realismPercent = route.realismPercent,
            routingMode = route.routingMode,
        )
    }
}
