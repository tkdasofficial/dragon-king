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

    @Query("DELETE FROM player_account")
    suspend fun clearAccountTable()

    @Query("DELETE FROM player_progression")
    suspend fun clearProgressionTable()

    @Query("DELETE FROM player_profile_stats")
    suspend fun clearStatsTable()

    @Query("DELETE FROM level_progress")
    suspend fun clearLevelProgressTable()

    @Query("DELETE FROM known_local_usernames")
    suspend fun clearKnownUsernamesTable()

    @Transaction
    suspend fun replaceAllDataFromRestore(
        account: PlayerAccountEntity,
        progression: PlayerProgressionEntity,
        stats: PlayerProfileStatsEntity,
        levels: List<LevelProgressEntity>,
        usernames: List<KnownUsernameEntity>
    ) {
        clearAccountTable()
        clearProgressionTable()
        clearStatsTable()
        clearLevelProgressTable()
        clearKnownUsernamesTable()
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

    @Transaction
    suspend fun clearPlayerSessionData() {
        clearAccountTable()
        clearProgressionTable()
        clearStatsTable()
        clearLevelProgressTable()
    }
}
