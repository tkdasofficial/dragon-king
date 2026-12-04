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
        KnownUsernameEntity::class
    ],
    version = 3,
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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS pending_sync_ops")
                db.execSQL("DROP TABLE IF EXISTS backend_cache")
                db.execSQL("ALTER TABLE player_progression ADD COLUMN royalePityCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE player_progression ADD COLUMN dragonPassXp INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE player_progression ADD COLUMN dragonPassCurrentTier INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE player_progression ADD COLUMN dragonPassHasPremium INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE player_progression ADD COLUMN passClaimedKeysSerialized TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE player_progression ADD COLUMN claimedAchievementIdsSerialized TEXT NOT NULL DEFAULT ''")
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
