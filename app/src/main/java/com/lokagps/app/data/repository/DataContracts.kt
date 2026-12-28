package com.lokagps.app.data.repository

import com.lokagps.app.core.model.Place
import com.lokagps.app.core.model.PlaceSuggestion
import com.lokagps.app.core.model.RouteAlternative
import com.lokagps.app.core.model.RouteEndpoint
import com.lokagps.app.core.model.RouteWaypoint
import com.lokagps.app.core.model.SavedLocation
import com.lokagps.app.core.model.SavedRoute
import com.lokagps.app.core.model.TravelProfile
import kotlinx.coroutines.flow.Flow

/**
 * Route calculation contract. Implementations must return a non-empty list of alternatives or a
 * failure; they never throw for expected network errors.
 */
interface RoutingRepository {
    suspend fun getRoutes(
        origin: RouteEndpoint,
        waypoints: List<RouteWaypoint>,
        destination: RouteEndpoint,
        profile: TravelProfile,
    ): Result<List<RouteAlternative>>
}

/** Place search / reverse geocoding contract. */
interface GeocodingRepository {
    suspend fun search(query: String): Result<List<PlaceSuggestion>>
    suspend fun reverse(lat: Double, lng: Double): Result<Place>
}

/**
 * Local favorites contract backed by Room. [locations] and [routes] are ordered by most recently
 * used/created first. Implementations live in the data layer and are safe to call from IO.
 */
interface FavoritesRepository {
    val locations: Flow<List<SavedLocation>>
    val routes: Flow<List<SavedRoute>>

    /** Inserts when id == 0, otherwise replaces the row with the same id. Returns the row id. */
    suspend fun saveLocation(location: SavedLocation): Long
    suspend fun deleteLocation(id: Long)
    suspend fun touchLocation(id: Long, usedAt: Long = System.currentTimeMillis())

    suspend fun saveRoute(route: SavedRoute): Long
    suspend fun deleteRoute(id: Long)
    suspend fun touchRoute(id: Long, usedAt: Long = System.currentTimeMillis())

    suspend fun getLocation(id: Long): SavedLocation?
    suspend fun getRoute(id: Long): SavedRoute?
}
