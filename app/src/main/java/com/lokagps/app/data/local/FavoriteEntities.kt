package com.lokagps.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorites_locations")
data class FavoriteLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val createdAt: Long,
    val lastUsedAt: Long,
)

@Entity(tableName = "favorites_routes")
data class FavoriteRouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val originJson: String,
    val destinationJson: String,
    val waypointsJson: String,
    val travelProfile: String,
    val encodedPolyline: String,
    val polylinePrecision: Int,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val tripMode: String,
    val roundCount: Int,
    val targetSpeedKmh: Double,
    val enhanceRealism: Boolean,
    val holdAtEnd: Boolean,
    val realismPercent: Int = 30,
    val routingMode: String = "ROAD",
    val createdAt: Long,
    val lastUsedAt: Long,
)
