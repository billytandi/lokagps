package com.lokagps.app.data.repository

import android.content.Context
import com.lokagps.app.core.model.SavedLocation
import com.lokagps.app.core.model.SavedRoute
import com.lokagps.app.data.local.LokaGpsDatabase
import com.lokagps.app.data.local.toEntity
import com.lokagps.app.data.local.toModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomFavoritesRepository(context: Context) : FavoritesRepository {
    private val dao = LokaGpsDatabase.getInstance(context).favoritesDao()

    override val locations: Flow<List<SavedLocation>> =
        dao.observeLocations().map { entities -> entities.map { it.toModel() } }

    override val routes: Flow<List<SavedRoute>> =
        dao.observeRoutes().map { entities -> entities.map { it.toModel() } }

    override suspend fun saveLocation(location: SavedLocation): Long =
        dao.upsertLocation(location.toEntity())

    override suspend fun deleteLocation(id: Long) {
        dao.deleteLocation(id)
    }

    override suspend fun touchLocation(id: Long, usedAt: Long) {
        dao.touchLocation(id, usedAt)
    }

    override suspend fun saveRoute(route: SavedRoute): Long =
        dao.upsertRoute(route.toEntity())

    override suspend fun deleteRoute(id: Long) {
        dao.deleteRoute(id)
    }

    override suspend fun touchRoute(id: Long, usedAt: Long) {
        dao.touchRoute(id, usedAt)
    }

    override suspend fun getLocation(id: Long): SavedLocation? =
        dao.getLocation(id)?.toModel()

    override suspend fun getRoute(id: Long): SavedRoute? =
        dao.getRoute(id)?.toModel()
}
