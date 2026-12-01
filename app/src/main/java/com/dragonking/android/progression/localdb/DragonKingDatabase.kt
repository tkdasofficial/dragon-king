package com.dragonking.android.progression.localdb

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PlayerAccountEntity::class,
        PlayerProgressionEntity::class,
        PlayerProfileStatsEntity::class,
        LevelProgressEntity::class,
        KnownUsernameEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class DragonKingDatabase : RoomDatabase() {
    abstract fun playerLocalDao(): PlayerLocalDao

    companion object {
        private const val DATABASE_NAME = "dragon_king_local.db"

        @Volatile
        private var instance: DragonKingDatabase? = null

        fun getInstance(context: Context): DragonKingDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DragonKingDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
        }
    }
}
