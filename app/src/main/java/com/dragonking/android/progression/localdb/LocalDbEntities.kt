package com.dragonking.android.progression.localdb

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.progression.AuthProvider
import com.dragonking.android.progression.CharacterProgressionEntry
import com.dragonking.android.progression.LocalPlayerAccount
import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.progression.PlayerProgressionState
import com.dragonking.android.progression.PlayerWallet
import com.dragonking.android.ui.PlayerProfileStats
import com.dragonking.android.world.LevelRegistry
import java.util.Locale

@Entity(tableName = "player_account")
data class PlayerAccountEntity(
    @PrimaryKey val slotId: Int = SINGLE_ACCOUNT_SLOT_ID,
    val playerId: String,
    val username: String,
    val age: Int,
    val accountCreated: Boolean,
    val authProvider: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long
) {
    companion object {
        const val SINGLE_ACCOUNT_SLOT_ID = 1
    }
}

@Entity(tableName = "player_progression")
data class PlayerProgressionEntity(
    @PrimaryKey val slotId: Int = SINGLE_ACCOUNT_SLOT_ID,
    val coins: Int,
    val gems: Int,
    val equippedCharacterId: String,
    val redDragonLevel: Int,
    val ownedItemIdsSerialized: String,
    val equippedCosmeticId: String?,
    val dailyDateKey: String,
    val dailyLoginStreak: Int,
    val dailyLoginLastClaimedDate: String?,
    val dailyMissionProgressSerialized: String,
    val dailyMissionClaimedSerialized: String,
    val activityCoinsCollected: Int,
    val activityEnemiesDefeated: Int,
    val activityLevelClears: Int,
    val readMailIdsSerialized: String,
    val claimedMailIdsSerialized: String,
    val deletedMailIdsSerialized: String,
    val seenEventsTabToday: Boolean,
    val royalePityCount: Int = 0,
    val dragonPassXp: Int = 0,
    val dragonPassCurrentTier: Int = 1,
    val dragonPassHasPremium: Boolean = false,
    val passClaimedKeysSerialized: String = "",
    val claimedAchievementIdsSerialized: String = ""
) {
    companion object {
        const val SINGLE_ACCOUNT_SLOT_ID = 1
    }
}

@Entity(tableName = "player_profile_stats")
data class PlayerProfileStatsEntity(
    @PrimaryKey val slotId: Int = SINGLE_ACCOUNT_SLOT_ID,
    val playerId: String,
    val accountLevel: Int,
    val currentXp: Int,
    val nextLevelXp: Int,
    val totalPlayTimeSeconds: Float,
    val totalCoinsCollected: Int,
    val totalEnemiesDefeated: Int,
    val totalCratesBurned: Int,
    val totalBraziersLit: Int,
    val totalLevelClears: Int
) {
    companion object {
        const val SINGLE_ACCOUNT_SLOT_ID = 1
    }
}

@Entity(tableName = "level_progress")
data class LevelProgressEntity(
    @PrimaryKey val levelId: String,
    val unlocked: Boolean,
    val bestStars: Int
)

@Entity(tableName = "known_local_usernames")
data class KnownUsernameEntity(
    @PrimaryKey val normalizedUsername: String
)

internal object LocalDbMapper {
    private const val SET_SEP = "\n"

    private fun encodeStringSet(items: Set<String>): String =
        items.asSequence().filter { it.isNotBlank() }.sorted().joinToString(SET_SEP)

    private fun decodeStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(SET_SEP).map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    private fun encodeIntMap(map: Map<String, Int>): String =
        map.entries.asSequence()
            .filter { it.key.isNotBlank() }
            .sortedBy { it.key }
            .joinToString(SET_SEP) { "${it.key}=${it.value}" }

    private fun decodeIntMap(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(SET_SEP).mapNotNull { entry ->
            val idx = entry.indexOf('=')
            if (idx <= 0) null
            else {
                val k = entry.substring(0, idx).trim()
                val v = entry.substring(idx + 1).trim().toIntOrNull()
                if (k.isNotEmpty() && v != null) k to v.coerceAtLeast(0) else null
            }
        }.toMap()
    }

    private fun mapAuthProvider(raw: String?, accountCreated: Boolean): AuthProvider {
        val parsed = raw?.trim()?.uppercase(Locale.US)
        return when (parsed) {
            "LOCAL", "GUEST", "GOOGLE", "EMAIL" -> AuthProvider.LOCAL
            "NONE" -> AuthProvider.NONE
            else -> if (accountCreated) AuthProvider.LOCAL else AuthProvider.NONE
        }
    }

    fun toEntities(
        bundle: PersistedPlayerBundle,
        nowMillis: Long = System.currentTimeMillis()
    ): LocalDbBundleSnapshot {
        val acc = bundle.account
        val prog = bundle.progression
        val stats = bundle.profileStats

        val accountEntity = PlayerAccountEntity(
            slotId = PlayerAccountEntity.SINGLE_ACCOUNT_SLOT_ID,
            playerId = acc.playerId,
            username = acc.username,
            age = acc.age.coerceAtLeast(0),
            accountCreated = acc.accountCreated,
            authProvider = acc.authProvider.name,
            createdAtEpochMillis = acc.createdAtEpochMillis.coerceAtLeast(0L),
            updatedAtEpochMillis = nowMillis
        )

        val progressionEntity = PlayerProgressionEntity(
            slotId = PlayerProgressionEntity.SINGLE_ACCOUNT_SLOT_ID,
            coins = prog.wallet.coins.coerceAtLeast(0),
            gems = prog.wallet.gems.coerceAtLeast(0),
            equippedCharacterId = prog.equippedCharacterId,
            redDragonLevel = prog.characterLevel(DragonRegistry.RED_DRAGON.id),
            ownedItemIdsSerialized = encodeStringSet(prog.ownedItemIds),
            equippedCosmeticId = prog.equippedCosmeticId,
            dailyDateKey = prog.dailyDateKey,
            dailyLoginStreak = prog.dailyLoginStreak.coerceAtLeast(1),
            dailyLoginLastClaimedDate = prog.dailyLoginLastClaimedDate,
            dailyMissionProgressSerialized = encodeIntMap(prog.dailyMissionProgress),
            dailyMissionClaimedSerialized = encodeStringSet(prog.dailyMissionClaimed),
            activityCoinsCollected = prog.activityCoinsCollected.coerceAtLeast(0),
            activityEnemiesDefeated = prog.activityEnemiesDefeated.coerceAtLeast(0),
            activityLevelClears = prog.activityLevelClears.coerceAtLeast(0),
            readMailIdsSerialized = encodeStringSet(prog.readMailIds),
            claimedMailIdsSerialized = encodeStringSet(prog.claimedMailIds),
            deletedMailIdsSerialized = encodeStringSet(prog.deletedMailIds),
            seenEventsTabToday = prog.seenEventsTabToday,
            royalePityCount = prog.royalePityCount.coerceAtLeast(0),
            dragonPassXp = prog.dragonPassXp.coerceAtLeast(0),
            dragonPassCurrentTier = prog.dragonPassCurrentTier.coerceAtLeast(1),
            dragonPassHasPremium = prog.dragonPassHasPremium,
            passClaimedKeysSerialized = encodeStringSet(prog.dragonPassClaimedKeys),
            claimedAchievementIdsSerialized = encodeStringSet(prog.claimedAchievementIds)
        )

        val statsEntity = PlayerProfileStatsEntity(
            slotId = PlayerProfileStatsEntity.SINGLE_ACCOUNT_SLOT_ID,
            playerId = if (acc.hasValidAccount) acc.playerId else stats.playerId,
            accountLevel = stats.accountLevel.coerceAtLeast(1),
            currentXp = stats.currentXp.coerceAtLeast(0),
            nextLevelXp = stats.nextLevelXp.coerceAtLeast(1),
            totalPlayTimeSeconds = stats.totalPlayTimeSeconds.coerceAtLeast(0f),
            totalCoinsCollected = stats.totalCoinsCollected.coerceAtLeast(0),
            totalEnemiesDefeated = stats.totalEnemiesDefeated.coerceAtLeast(0),
            totalCratesBurned = stats.totalCratesBurned.coerceAtLeast(0),
            totalBraziersLit = stats.totalBraziersLit.coerceAtLeast(0),
            totalLevelClears = stats.totalLevelClears.coerceAtLeast(0)
        )

        val allLevelIds = (bundle.unlockedLevelIds +
            bundle.bestStarsByLevel.keys +
            LevelRegistry.defaultLevel.config.id).filter { it.isNotBlank() }.toSet()

        val levelEntities = allLevelIds.map { levelId ->
            LevelProgressEntity(
                levelId = levelId,
                unlocked = levelId in bundle.unlockedLevelIds || levelId == LevelRegistry.defaultLevel.config.id,
                bestStars = (bundle.bestStarsByLevel[levelId] ?: 0).coerceIn(0, 3)
            )
        }

        val knownSet = bundle.knownLocalUsernames
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toMutableSet()
        if (acc.username.isNotBlank()) {
            knownSet += acc.username.trim().lowercase(Locale.US)
        }
        val usernameEntities = knownSet.map { KnownUsernameEntity(normalizedUsername = it) }

        return LocalDbBundleSnapshot(
            account = accountEntity,
            progression = progressionEntity,
            stats = statsEntity,
            levels = levelEntities,
            usernames = usernameEntities
        )
    }

    fun fromEntities(
        accountEntity: PlayerAccountEntity?,
        progressionEntity: PlayerProgressionEntity?,
        statsEntity: PlayerProfileStatsEntity?,
        levelEntities: List<LevelProgressEntity>,
        usernameEntities: List<KnownUsernameEntity>,
        todayDateKey: String,
        normalizeForDate: (PlayerProgressionState, String) -> PlayerProgressionState
    ): PersistedPlayerBundle {
        val defaultProg = PlayerProgressionState(dailyDateKey = todayDateKey)
        val rawProg = if (progressionEntity == null) {
            defaultProg
        } else {
            val equippedChar = progressionEntity.equippedCharacterId
                .takeIf { PlayerCatalog.findCharacter(it) != null }
                ?: defaultProg.equippedCharacterId
            val owned = decodeStringSet(progressionEntity.ownedItemIdsSerialized) +
                setOf(PlayerCatalog.CHAR_RED_DRAGON_ITEM_ID, PlayerCatalog.COSMETIC_CLASSIC_SCALES)
            val rawCosmetic = progressionEntity.equippedCosmeticId
            val equippedCosmetic = when {
                rawCosmetic == null -> null
                rawCosmetic.isEmpty() -> null
                rawCosmetic in owned -> rawCosmetic
                else -> defaultProg.equippedCosmeticId
            }
            PlayerProgressionState(
                wallet = PlayerWallet(
                    coins = progressionEntity.coins.coerceAtLeast(0),
                    gems = progressionEntity.gems.coerceAtLeast(0)
                ),
                equippedCharacterId = equippedChar,
                characters = mapOf(
                    DragonRegistry.RED_DRAGON.id to CharacterProgressionEntry(
                        characterId = DragonRegistry.RED_DRAGON.id,
                        level = progressionEntity.redDragonLevel.coerceIn(1, 3),
                        owned = true
                    )
                ),
                ownedItemIds = owned,
                equippedCosmeticId = equippedCosmetic,
                dailyDateKey = progressionEntity.dailyDateKey.ifBlank { todayDateKey },
                dailyLoginStreak = progressionEntity.dailyLoginStreak.coerceAtLeast(1),
                dailyLoginLastClaimedDate = progressionEntity.dailyLoginLastClaimedDate?.takeIf { it.isNotBlank() },
                dailyMissionProgress = decodeIntMap(progressionEntity.dailyMissionProgressSerialized),
                dailyMissionClaimed = decodeStringSet(progressionEntity.dailyMissionClaimedSerialized),
                activityCoinsCollected = progressionEntity.activityCoinsCollected.coerceAtLeast(0),
                activityEnemiesDefeated = progressionEntity.activityEnemiesDefeated.coerceAtLeast(0),
                activityLevelClears = progressionEntity.activityLevelClears.coerceAtLeast(0),
                readMailIds = decodeStringSet(progressionEntity.readMailIdsSerialized),
                claimedMailIds = decodeStringSet(progressionEntity.claimedMailIdsSerialized),
                deletedMailIds = decodeStringSet(progressionEntity.deletedMailIdsSerialized),
                seenEventsTabToday = progressionEntity.seenEventsTabToday,
                royalePityCount = progressionEntity.royalePityCount.coerceAtLeast(0),
                dragonPassXp = progressionEntity.dragonPassXp.coerceAtLeast(0),
                dragonPassCurrentTier = progressionEntity.dragonPassCurrentTier.coerceAtLeast(1),
                dragonPassHasPremium = progressionEntity.dragonPassHasPremium,
                dragonPassClaimedKeys = decodeStringSet(progressionEntity.passClaimedKeysSerialized),
                claimedAchievementIds = decodeStringSet(progressionEntity.claimedAchievementIdsSerialized)
            )
        }
        val normalizedProg = normalizeForDate(rawProg, todayDateKey)

        val defaultStats = PlayerProfileStats()
        val rawStats = if (statsEntity == null) {
            defaultStats
        } else {
            PlayerProfileStats(
                playerId = statsEntity.playerId.ifBlank { defaultStats.playerId },
                accountLevel = statsEntity.accountLevel.coerceAtLeast(1),
                currentXp = statsEntity.currentXp.coerceAtLeast(0),
                nextLevelXp = statsEntity.nextLevelXp.coerceAtLeast(1),
                totalPlayTimeSeconds = statsEntity.totalPlayTimeSeconds.coerceAtLeast(0f),
                totalCoinsCollected = statsEntity.totalCoinsCollected.coerceAtLeast(0),
                totalEnemiesDefeated = statsEntity.totalEnemiesDefeated.coerceAtLeast(0),
                totalCratesBurned = statsEntity.totalCratesBurned.coerceAtLeast(0),
                totalBraziersLit = statsEntity.totalBraziersLit.coerceAtLeast(0),
                totalLevelClears = statsEntity.totalLevelClears.coerceAtLeast(0)
            )
        }

        val account = if (accountEntity == null) {
            LocalPlayerAccount()
        } else {
            LocalPlayerAccount(
                playerId = if (accountEntity.accountCreated) accountEntity.playerId else "",
                username = accountEntity.username,
                age = accountEntity.age.coerceAtLeast(0),
                accountCreated = accountEntity.accountCreated,
                authProvider = mapAuthProvider(accountEntity.authProvider, accountEntity.accountCreated),
                createdAtEpochMillis = accountEntity.createdAtEpochMillis.coerceAtLeast(0L)
            )
        }

        val syncedStats = if (account.hasValidAccount) {
            rawStats.copy(playerId = account.playerId)
        } else {
            rawStats
        }

        val unlockedIds = (levelEntities.filter { it.unlocked }.map { it.levelId } +
            LevelRegistry.defaultLevel.config.id).toSet()
        val bestStars = levelEntities
            .filter { it.bestStars > 0 }
            .associate { it.levelId to it.bestStars.coerceIn(0, 3) }

        val knownUsernames = usernameEntities
            .map { it.normalizedUsername.lowercase(Locale.US) }
            .toMutableSet()
        if (account.hasValidAccount) {
            knownUsernames += account.username.lowercase(Locale.US)
        }

        return PersistedPlayerBundle(
            progression = normalizedProg,
            profileStats = syncedStats,
            bestStarsByLevel = bestStars,
            unlockedLevelIds = unlockedIds,
            account = account,
            knownLocalUsernames = knownUsernames
        )
    }
}

internal data class LocalDbBundleSnapshot(
    val account: PlayerAccountEntity,
    val progression: PlayerProgressionEntity,
    val stats: PlayerProfileStatsEntity,
    val levels: List<LevelProgressEntity>,
    val usernames: List<KnownUsernameEntity>
)
