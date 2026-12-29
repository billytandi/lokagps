package com.lokagps.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [FavoriteLocationEntity::class, FavoriteRouteEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class LokaGpsDatabase : RoomDatabase() {
    abstract fun favoritesDao(): FavoritesDao

    companion object {
        private const val DB_NAME = "lokagps.db"

        @Volatile
        private var instance: LokaGpsDatabase? = null

        fun getInstance(context: Context): LokaGpsDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LokaGpsDatabase::class.java,
                    DB_NAME,
                ).build().also { instance = it }
            }
        }
    }
}
