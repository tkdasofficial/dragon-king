package com.dragonking.android.progression.localdb

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlayerAccountEntity::class,
        PlayerProgressionEntity::class,
        PlayerProfileStatsEntity::class,
        LevelProgressEntity::class,
        KnownUsernameEntity::class,
        PendingSyncOpEntity::class,
        BackendCacheEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class DragonKingDatabase : RoomDatabase() {
    abstract fun playerLocalDao(): PlayerLocalDao

    companion object {
        private const val DATABASE_NAME = "dragon_king_local.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_sync_ops (
                        id TEXT NOT NULL PRIMARY KEY,
                        endpoint TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        idempotencyKey TEXT NOT NULL,
                        createdAtEpochMillis INTEGER NOT NULL,
                        attemptCount INTEGER NOT NULL DEFAULT 0,
                        lastAttemptEpochMillis INTEGER NOT NULL DEFAULT 0,
                        lastError TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS backend_cache (
                        cacheKey TEXT NOT NULL PRIMARY KEY,
                        jsonPayload TEXT NOT NULL,
                        updatedAtEpochMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: DragonKingDatabase? = null

        fun getInstance(context: Context): DragonKingDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DragonKingDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
