package com.dragonking.android.progression.localdb

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayerLocalDao {

    @Query("SELECT * FROM player_account WHERE slotId = 1 LIMIT 1")
    fun observeAccount(): Flow<PlayerAccountEntity?>

    @Query("SELECT * FROM player_progression WHERE slotId = 1 LIMIT 1")
    fun observeProgression(): Flow<PlayerProgressionEntity?>

    @Query("SELECT * FROM player_profile_stats WHERE slotId = 1 LIMIT 1")
    fun observeProfileStats(): Flow<PlayerProfileStatsEntity?>

    @Query("SELECT * FROM level_progress")
    fun observeLevelProgress(): Flow<List<LevelProgressEntity>>

    @Query("SELECT * FROM known_local_usernames")
    fun observeKnownUsernames(): Flow<List<KnownUsernameEntity>>

    @Query("SELECT * FROM player_account WHERE slotId = 1 LIMIT 1")
    suspend fun getAccount(): PlayerAccountEntity?

    @Query("SELECT * FROM player_progression WHERE slotId = 1 LIMIT 1")
    suspend fun getProgression(): PlayerProgressionEntity?

    @Query("SELECT * FROM player_profile_stats WHERE slotId = 1 LIMIT 1")
    suspend fun getProfileStats(): PlayerProfileStatsEntity?

    @Query("SELECT * FROM level_progress")
    suspend fun getLevelProgress(): List<LevelProgressEntity>

    @Query("SELECT * FROM known_local_usernames")
    suspend fun getKnownUsernames(): List<KnownUsernameEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: PlayerAccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgression(progression: PlayerProgressionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfileStats(stats: PlayerProfileStatsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLevelProgress(levels: List<LevelProgressEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKnownUsernames(usernames: List<KnownUsernameEntity>)

    @Transaction
    suspend fun saveFullBundle(
        account: PlayerAccountEntity,
        progression: PlayerProgressionEntity,
        stats: PlayerProfileStatsEntity,
        levels: List<LevelProgressEntity>,
        usernames: List<KnownUsernameEntity>
    ) {
        upsertAccount(account)
        upsertProgression(progression)
        upsertProfileStats(stats)
        if (levels.isNotEmpty()) {
            upsertLevelProgress(levels)
        }
        if (usernames.isNotEmpty()) {
            upsertKnownUsernames(usernames)
        }
    }

    @Query("SELECT * FROM pending_sync_ops ORDER BY createdAtEpochMillis ASC")
    suspend fun getPendingSyncOps(): List<PendingSyncOpEntity>

    @Query("SELECT * FROM pending_sync_ops ORDER BY createdAtEpochMillis ASC")
    fun observePendingSyncOps(): Flow<List<PendingSyncOpEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncOp(op: PendingSyncOpEntity)

    @Query("DELETE FROM pending_sync_ops WHERE id = :opId")
    suspend fun deleteSyncOp(opId: String)

    @Query("DELETE FROM pending_sync_ops")
    suspend fun clearSyncOps()

    @Query("SELECT * FROM backend_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getCacheEntry(cacheKey: String): BackendCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCacheEntry(entry: BackendCacheEntity)

    @Query("DELETE FROM backend_cache")
    suspend fun clearBackendCache()

    @Query("DELETE FROM player_account")
    suspend fun clearAccountTable()

    @Query("DELETE FROM player_progression")
    suspend fun clearProgressionTable()

    @Query("DELETE FROM player_profile_stats")
    suspend fun clearStatsTable()

    @Query("DELETE FROM level_progress")
    suspend fun clearLevelProgressTable()

    @Transaction
    suspend fun clearPlayerSessionData() {
        clearAccountTable()
        clearProgressionTable()
        clearStatsTable()
        clearLevelProgressTable()
        clearSyncOps()
        clearBackendCache()
    }
}
