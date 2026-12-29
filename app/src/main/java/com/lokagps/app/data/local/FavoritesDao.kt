package com.lokagps.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoritesDao {
    @Query("SELECT * FROM favorites_locations ORDER BY lastUsedAt DESC, createdAt DESC")
    fun observeLocations(): Flow<List<FavoriteLocationEntity>>

    @Query("SELECT * FROM favorites_routes ORDER BY lastUsedAt DESC, createdAt DESC")
    fun observeRoutes(): Flow<List<FavoriteRouteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocation(entity: FavoriteLocationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoute(entity: FavoriteRouteEntity): Long

    @Query("DELETE FROM favorites_locations WHERE id = :id")
    suspend fun deleteLocation(id: Long)

    @Query("DELETE FROM favorites_routes WHERE id = :id")
    suspend fun deleteRoute(id: Long)

    @Query("UPDATE favorites_locations SET lastUsedAt = :usedAt WHERE id = :id")
    suspend fun touchLocation(id: Long, usedAt: Long)

    @Query("UPDATE favorites_routes SET lastUsedAt = :usedAt WHERE id = :id")
    suspend fun touchRoute(id: Long, usedAt: Long)

    @Query("SELECT * FROM favorites_locations WHERE id = :id LIMIT 1")
    suspend fun getLocation(id: Long): FavoriteLocationEntity?

    @Query("SELECT * FROM favorites_routes WHERE id = :id LIMIT 1")
    suspend fun getRoute(id: Long): FavoriteRouteEntity?
}
