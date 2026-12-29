package com.lokagps.app.data.local

import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.RouteEndpoint
import com.lokagps.app.core.model.RoutingMode
import com.lokagps.app.core.model.RouteWaypoint
import com.lokagps.app.core.model.SavedLocation
import com.lokagps.app.core.model.SavedRoute
import com.lokagps.app.core.model.TravelProfile
import com.lokagps.app.core.model.TripMode
import kotlinx.serialization.builtins.ListSerializer

fun FavoriteLocationEntity.toModel(): SavedLocation = SavedLocation(
    id = id,
    name = name,
    address = address,
    lat = lat,
    lng = lng,
    createdAt = createdAt,
    lastUsedAt = lastUsedAt,
)

fun SavedLocation.toEntity(): FavoriteLocationEntity = FavoriteLocationEntity(
    id = id,
    name = name,
    address = address,
    lat = lat,
    lng = lng,
    createdAt = createdAt,
    lastUsedAt = lastUsedAt,
)

fun FavoriteRouteEntity.toModel(): SavedRoute = SavedRoute(
    id = id,
    name = name,
    origin = decodeEndpoint(originJson),
    destination = decodeEndpoint(destinationJson),
    waypoints = decodeWaypoints(waypointsJson),
    travelProfile = parseEnum(travelProfile, TravelProfile.VEHICLE),
    encodedPolyline = encodedPolyline,
    polylinePrecision = polylinePrecision,
    distanceMeters = distanceMeters,
    durationSeconds = durationSeconds,
    tripMode = parseEnum(tripMode, TripMode.ONE_TRIP),
    roundCount = roundCount,
    targetSpeedKmh = targetSpeedKmh,
    enhanceRealism = enhanceRealism,
    holdAtEnd = holdAtEnd,
    realismPercent = realismPercent.coerceIn(1, 50),
    routingMode = parseEnum(routingMode, RoutingMode.ROAD),
    createdAt = createdAt,
    lastUsedAt = lastUsedAt,
)

fun SavedRoute.toEntity(): FavoriteRouteEntity = FavoriteRouteEntity(
    id = id,
    name = name,
    originJson = AppJson.encodeToString(RouteEndpoint.serializer(), origin),
    destinationJson = AppJson.encodeToString(RouteEndpoint.serializer(), destination),
    waypointsJson = AppJson.encodeToString(ListSerializer(RouteWaypoint.serializer()), waypoints),
    travelProfile = travelProfile.name,
    encodedPolyline = encodedPolyline,
    polylinePrecision = polylinePrecision,
    distanceMeters = distanceMeters,
    durationSeconds = durationSeconds,
    tripMode = tripMode.name,
    roundCount = roundCount,
    targetSpeedKmh = targetSpeedKmh,
    enhanceRealism = enhanceRealism,
    holdAtEnd = holdAtEnd,
    realismPercent = realismPercent.coerceIn(1, 50),
    routingMode = routingMode.name,
    createdAt = createdAt,
    lastUsedAt = lastUsedAt,
)

private fun decodeEndpoint(json: String): RouteEndpoint =
    runCatching { AppJson.decodeFromString(RouteEndpoint.serializer(), json) }
        .getOrElse { RouteEndpoint(name = "", address = "", lat = 0.0, lng = 0.0) }

private fun decodeWaypoints(json: String): List<RouteWaypoint> =
    runCatching {
        AppJson.decodeFromString(ListSerializer(RouteWaypoint.serializer()), json)
    }.getOrElse { emptyList() }

private inline fun <reified T : Enum<T>> parseEnum(name: String, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: fallback
