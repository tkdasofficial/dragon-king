package com.dragonking.android.progression

import com.dragonking.android.entities.dragons.DragonRegistry

enum class CharacterSkillSlotStatus {
    UNLOCKED,
    LOCKED
}

data class CharacterSkill(
    val id: String,
    val name: String,
    val description: String,
    val unlockLevel: Int
) {
    fun isUnlockedAt(characterLevel: Int): Boolean = characterLevel >= unlockLevel
}

data class CharacterStats(
    val maxHearts: Int,
    val powerPercent: Int,
    val moveSpeed: Int,
    val jumpCharges: Int
)

data class CharacterDefinition(
    val id: String,
    val name: String,
    val title: String,
    val maxLevel: Int = 3,
    val baseStats: CharacterStats,
    val level2BonusSummary: String,
    val level3BonusSummary: String,
    val skills: List<CharacterSkill>
) {
    fun statsForLevel(level: Int): CharacterStats {
        val clamped = level.coerceIn(1, maxLevel)
        return when (clamped) {
            1 -> baseStats
            2 -> baseStats.copy(
                powerPercent = baseStats.powerPercent + 15,
                moveSpeed = baseStats.moveSpeed + 10
            )
            else -> baseStats.copy(
                powerPercent = baseStats.powerPercent + 30,
                moveSpeed = baseStats.moveSpeed + 20
            )
        }
    }
}

data class CharacterProgressionEntry(
    val characterId: String,
    val level: Int = 1,
    val owned: Boolean = true
)

enum class InventoryCategory(val title: String) {
    ALL("All Items"),
    CHARACTERS("Characters"),
    SKINS_COSMETICS("Skins / Cosmetics"),
    EQUIPMENT("Equipment"),
    CONSUMABLES("Consumables"),
    OTHER("Other")
}

enum class InventoryItemType {
    CHARACTER,
    COSMETIC_SKIN,
    EQUIPMENT,
    CONSUMABLE,
    CURRENCY
}

enum class EquipmentSlot {
    CHARACTER,
    SKIN_AURA,
    RELIC,
    NONE
}

data class InventoryItemDefinition(
    val id: String,
    val name: String,
    val description: String,
    val category: InventoryCategory,
    val type: InventoryItemType,
    val slot: EquipmentSlot,
    val equipable: Boolean,
    val stackable: Boolean,
    val compatibleCharacterIds: Set<String> = setOf(DragonRegistry.RED_DRAGON.id),
    val cosmeticAppearanceId: String? = null,
    val rarityLabel: String = "COMMON"
) {
    fun isCompatibleWith(characterId: String): Boolean {
        if (!equipable) return false
        return compatibleCharacterIds.isEmpty() || characterId in compatibleCharacterIds
    }
}

data class InventoryItemView(
    val definition: InventoryItemDefinition,
    val quantity: Int,
    val isEquipped: Boolean,
    val isCompatibleWithActiveCharacter: Boolean
)

enum class EventsSectionTab(val title: String) {
    ACTIVITIES("Activities"),
    DAILY_EVENTS("Daily Events"),
    NEWS("News")
}

enum class EventDurationPreset(val label: String, val days: Int) {
    SHORT("3 DAYS", 3),
    WEEKLY("7 DAYS", 7),
    BIWEEKLY("14 DAYS", 14),
    CUSTOM("CONFIGURABLE", 5)
}

data class GameReward(
    val coins: Int = 0,
    val gems: Int = 0,
    val itemId: String? = null,
    val itemLabel: String? = null
) {
    val hasAnyReward: Boolean
        get() = coins > 0 || gems > 0 || itemId != null
}

enum class ActivityMetricType {
    LEVEL_CLEARS,
    COINS_COLLECTED,
    ENEMIES_DEFEATED
}

data class EventActivity(
    val id: String,
    val title: String,
    val shortDescription: String,
    val fullDetails: String,
    val durationPreset: EventDurationPreset,
    val scheduleWindowLabel: String,
    val countdownLabel: String,
    val isDemoPreview: Boolean = true,
    val metricType: ActivityMetricType,
    val targetValue: Int,
    val rewards: GameReward
)

enum class DailyMissionEventType {
    COMPLETE_LEVEL,
    COLLECT_COINS,
    PLAY_LEVELS,
    COMPLETE_LEVEL_NO_DEATH
}

data class DailyMissionDefinition(
    val id: String,
    val title: String,
    val objectiveDescription: String,
    val eventType: DailyMissionEventType,
    val targetProgress: Int,
    val reward: GameReward
)

data class DailyMissionState(
    val definition: DailyMissionDefinition,
    val progress: Int,
    val claimed: Boolean
) {
    val isCompleted: Boolean
        get() = progress >= definition.targetProgress

    val canClaim: Boolean
        get() = isCompleted && !claimed
}

data class DailyLoginState(
    val streakDay: Int = 1,
    val todayClaimed: Boolean = false,
    val todayReward: GameReward = GameReward(coins = 50, gems = 5)
)

enum class NewsCategory(val label: String) {
    GAME_UPDATES("Game Updates"),
    NEW_FEATURES("New Features"),
    UPCOMING_EVENTS("Upcoming Events"),
    IMPORTANT_ANNOUNCEMENTS("Important Announcements")
}

data class NewsArticle(
    val id: String,
    val category: NewsCategory,
    val title: String,
    val publishedLabel: String,
    val shortDescription: String,
    val fullContent: String,
    val hasBanner: Boolean = true
)

enum class MailCategory(val label: String) {
    WELCOME("WELCOME"),
    SYSTEM("SYSTEM"),
    WARNING("WARNING"),
    ANNOUNCEMENT("ANNOUNCEMENT"),
    REWARD("REWARD"),
    UPDATE("UPDATE")
}

data class MailMessage(
    val id: String,
    val title: String,
    val senderLabel: String,
    val receivedDateLabel: String,
    val receivedEpochMillis: Long,
    val category: MailCategory,
    val body: String,
    val attachment: GameReward? = null
)

data class MailEntryState(
    val message: MailMessage,
    val isRead: Boolean,
    val rewardsClaimed: Boolean
) {
    val hasUnclaimedRewards: Boolean
        get() = message.attachment?.hasAnyReward == true && !rewardsClaimed
}

data class PlayerWallet(
    val coins: Int = 0,
    val gems: Int = 0
)

data class PlayerProgressionState(
    val wallet: PlayerWallet = PlayerWallet(),
    val equippedCharacterId: String = DragonRegistry.RED_DRAGON.id,
    val characters: Map<String, CharacterProgressionEntry> = mapOf(
        DragonRegistry.RED_DRAGON.id to CharacterProgressionEntry(
            characterId = DragonRegistry.RED_DRAGON.id,
            level = 1,
            owned = true
        )
    ),
    val ownedItemIds: Set<String> = setOf("char_red_dragon", "cosmetic_classic_scales"),
    val equippedCosmeticId: String? = "cosmetic_classic_scales",
    val dailyDateKey: String = "",
    val dailyLoginStreak: Int = 1,
    val dailyLoginLastClaimedDate: String? = null,
    val dailyMissionProgress: Map<String, Int> = emptyMap(),
    val dailyMissionClaimed: Set<String> = emptySet(),
    val activityCoinsCollected: Int = 0,
    val activityEnemiesDefeated: Int = 0,
    val activityLevelClears: Int = 0,
    val readMailIds: Set<String> = emptySet(),
    val claimedMailIds: Set<String> = emptySet(),
    val deletedMailIds: Set<String> = emptySet(),
    val seenEventsTabToday: Boolean = false,
    val royalePityCount: Int = 0,
    val dragonPassXp: Int = 0,
    val dragonPassCurrentTier: Int = 1,
    val dragonPassHasPremium: Boolean = false,
    val dragonPassClaimedKeys: Set<String> = emptySet(),
    val claimedAchievementIds: Set<String> = emptySet()
) {
    fun characterLevel(characterId: String): Int =
        (characters[characterId]?.level ?: 1).coerceIn(1, 3)

    val activeCosmeticAppearanceId: String?
        get() = equippedCosmeticId
}
