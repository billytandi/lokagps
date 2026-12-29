package com.lokagps.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [FavoriteLocationEntity::class, FavoriteRouteEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class LokaGpsDatabase : RoomDatabase() {
    abstract fun favoritesDao(): FavoritesDao

    companion object {
        private const val DB_NAME = "lokagps.db"

        @Volatile
        private var instance: LokaGpsDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE favorites_routes ADD COLUMN routingMode TEXT NOT NULL DEFAULT 'ROAD'")
                db.execSQL("ALTER TABLE favorites_routes ADD COLUMN realismPercent INTEGER NOT NULL DEFAULT 30")
            }
        }

        fun getInstance(context: Context): LokaGpsDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LokaGpsDatabase::class.java,
                    DB_NAME,
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
        }
    }
}
