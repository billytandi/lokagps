package com.lokagps.app.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Shared JSON configuration for every payload that crosses a process or disk boundary. */
val AppJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
    isLenient = true
    coerceInputValues = true
}

@Serializable
data class LatLng(val lat: Double, val lng: Double)

@Serializable
data class RouteEndpoint(
    val name: String,
    val address: String = "",
    val lat: Double,
    val lng: Double,
) {
    fun toLatLng(): LatLng = LatLng(lat, lng)
}

@Serializable
enum class TravelProfile(val label: String) {
    WALKING("Jalan"),
    VEHICLE("Kendaraan"),
}

@Serializable
enum class TripMode(val label: String) {
    ONE_TRIP("One Trip"),
    ROUNDTRIP("Roundtrip"),
}

@Serializable
enum class SessionMode {
    NORMAL,
    ROUTE,
}

@Serializable
enum class RoutingMode(val label: String) {
    ROAD("Ikuti Jalan"),
    CUSTOM("Kustom"),
}

@Serializable
enum class RouteLeg {
    NONE,
    OUTBOUND,
    RETURN,
}

@Serializable
enum class SimulationStatus {
    IDLE,
    RUNNING,
    PAUSED,
    RECOVERING,
    HOLDING,
    COMPLETED,
    ERROR,
}

@Serializable
data class Place(
    val name: String,
    val address: String = "",
    val lat: Double,
    val lng: Double,
)

@Serializable
data class PlaceSuggestion(
    val id: String,
    val name: String,
    val address: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val needsDetails: Boolean = false,
)

@Serializable
data class RouteWaypoint(
    val id: String,
    val name: String,
    val address: String = "",
    val lat: Double,
    val lng: Double,
)

@Serializable
data class RouteAlternative(
    val id: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    /** Encoded outbound geometry (origin -> waypoints -> destination) using [polylinePrecision]. */
    val encodedPolyline: String,
    val polylinePrecision: Int = 5,
    val label: String = "",
)

@Serializable
data class SessionConfig(
    val sessionId: String,
    val mode: SessionMode,
    val normalPoint: LatLng? = null,
    val normalLabel: String? = null,
    val origin: LatLng? = null,
    val originName: String? = null,
    val originAddress: String? = null,
    val destination: LatLng? = null,
    val destinationName: String? = null,
    val destinationAddress: String? = null,
    val waypoints: List<RouteWaypoint> = emptyList(),
    val travelProfile: TravelProfile = TravelProfile.VEHICLE,
    val routingMode: RoutingMode = RoutingMode.ROAD,
    /** Outbound path: A -> W1 -> ... -> B. Roundtrip return legs use the reversed coordinates. */
    val encodedOutboundPath: String = "",
    val polylinePrecision: Int = 5,
    val routeDistanceMeters: Double = 0.0,
    val routeDurationSeconds: Double = 0.0,
    val tripMode: TripMode = TripMode.ONE_TRIP,
    val roundCount: Int = 1,
    val targetSpeedKmh: Double = 40.0,
    val enhanceRealism: Boolean = false,
    val holdAtEnd: Boolean = false,
    val realismPercent: Int = 30,
    val accuracyMeters: Double = 5.0,
    val createdAtMillis: Long = 0L,
)

@Serializable
data class GeoFix(
    val lat: Double,
    val lng: Double,
    val speedMps: Double = 0.0,
    val bearingDegrees: Double = 0.0,
    val accuracyMeters: Double = 5.0,
    val altitudeMeters: Double = 0.0,
)

@Serializable
data class EngineState(
    val status: SimulationStatus = SimulationStatus.IDLE,
    val fix: GeoFix? = null,
    val targetSpeedKmh: Double = 0.0,
    val actualSpeedKmh: Double = 0.0,
    val totalDistanceMeters: Double = 0.0,
    val completedDistanceMeters: Double = 0.0,
    /** Current 1-based round. For One Trip this is always 1 while active. */
    val currentRound: Int = 0,
    val roundCount: Int = 1,
    val leg: RouteLeg = RouteLeg.NONE,
    val tripMode: TripMode = TripMode.ONE_TRIP,
    val enhanceRealism: Boolean = false,
    val holdAtEnd: Boolean = false,
    val realismPercent: Int = 30,
    val message: String? = null,
    val updatedAtMillis: Long = 0L,
) {
    val remainingMeters: Double
        get() = (totalDistanceMeters - completedDistanceMeters).coerceAtLeast(0.0)
}

@Serializable
data class MockState(
    val status: SimulationStatus = SimulationStatus.IDLE,
    val engine: EngineState = EngineState(),
    val session: SessionConfig? = null,
    /** True when the injector is injecting the cached last fix because the engine is unavailable. */
    val holdingFallback: Boolean = false,
    val engineAlive: Boolean = true,
    val recoveryCount: Int = 0,
    val message: String? = null,
    val updatedAtMillis: Long = 0L,
) {
    val isActive: Boolean
        get() = status == SimulationStatus.RUNNING ||
            status == SimulationStatus.PAUSED ||
            status == SimulationStatus.RECOVERING ||
            status == SimulationStatus.HOLDING
}

@Serializable
data class SavedLocation(
    val id: Long = 0L,
    val name: String,
    val address: String = "",
    val lat: Double,
    val lng: Double,
    val createdAt: Long = 0L,
    val lastUsedAt: Long = 0L,
)

@Serializable
data class SavedRoute(
    val id: Long = 0L,
    val name: String,
    val origin: RouteEndpoint,
    val destination: RouteEndpoint,
    val waypoints: List<RouteWaypoint> = emptyList(),
    val travelProfile: TravelProfile = TravelProfile.VEHICLE,
    val encodedPolyline: String,
    val polylinePrecision: Int = 5,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val tripMode: TripMode = TripMode.ONE_TRIP,
    val roundCount: Int = 1,
    val targetSpeedKmh: Double = 40.0,
    val enhanceRealism: Boolean = false,
    val holdAtEnd: Boolean = false,
    val realismPercent: Int = 30,
    val routingMode: RoutingMode = RoutingMode.ROAD,
    val createdAt: Long = 0L,
    val lastUsedAt: Long = 0L,
)

/** A fully prepared route used by UI previews and when starting a session. */
@Serializable
data class PreparedRoute(
    val origin: RouteEndpoint,
    val destination: RouteEndpoint,
    val waypoints: List<RouteWaypoint> = emptyList(),
    val travelProfile: TravelProfile = TravelProfile.VEHICLE,
    val routingMode: RoutingMode = RoutingMode.ROAD,
    val alternatives: List<RouteAlternative> = emptyList(),
    val selectedAlternativeId: String? = null,
) {
    val selected: RouteAlternative?
        get() = alternatives.firstOrNull { it.id == selectedAlternativeId } ?: alternatives.firstOrNull()
}

@Serializable
data class ReliabilityPrefs(
    val autoResumeAfterReboot: Boolean = true,
)

@Serializable
enum class SheetHeight { FULL, HALF, CLOSED }

/** User preferences from the v2 Settings screen. Defaults apply to new trips. */
@Serializable
data class AppSettings(
    val realismPercent: Int = 30,
    val defaultSpeedKmh: Double = 40.0,
    val defaultTripMode: TripMode = TripMode.ONE_TRIP,
    val defaultRoundCount: Int = 1,
    val defaultProfile: TravelProfile = TravelProfile.VEHICLE,
    val defaultEnhanceRealism: Boolean = false,
    val defaultHoldAtEnd: Boolean = false,
    val autoResumeAfterReboot: Boolean = true,
    val sheetHeight: SheetHeight = SheetHeight.FULL,
) {
    fun normalized(): AppSettings = copy(
        realismPercent = realismPercent.coerceIn(1, 50),
        defaultSpeedKmh = defaultSpeedKmh.coerceIn(0.0, 150.0),
        defaultRoundCount = defaultRoundCount.coerceIn(1, 99),
    )
}
