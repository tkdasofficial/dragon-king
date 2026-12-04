package com.dragonking.android.progression

import com.dragonking.android.ui.PlayerProfileStats

data class StoreOfferModel(
    val id: String,
    val itemId: String,
    val title: String,
    val description: String,
    val currencyId: String, // "coins" or "gems"
    val price: Int,
    val grantQty: Int = 1,
    val isFeatured: Boolean = false
)

data class RoyalePrizeModel(
    val id: String,
    val rewardType: String, // "ITEM", "COINS", "GEMS", "XP"
    val itemId: String? = null,
    val rewardAmount: Int = 1,
    val rarity: String,
    val weight: Int = 10,
    val isGrandPrize: Boolean = false,
    val duplicateRefundCoins: Int = 150
)

data class RoyaleConfigModel(
    val id: String = "royale_crimson_wheel",
    val name: String = "CRIMSON LUCK ROYAL",
    val description: String = "Spin with Gold Coins for rare Red Dragon cosmetics. Grand prize guaranteed on pity!",
    val currencyId: String = "coins",
    val singleSpinCost: Int = 120,
    val multiSpinCount: Int = 5,
    val multiSpinCost: Int = 540,
    val pityThreshold: Int = 10
)

data class RoyaleSpinOutcome(
    val results: List<RoyalePrizeModel>,
    val pityAfter: Int,
    val pityThreshold: Int,
    val newCoins: Int,
    val newGems: Int
)

data class PassSeasonModel(
    val id: String = "season_1_cinderheart",
    val title: String = "DRAGON PASS • SEASON 1",
    val subtitle: String = "CINDERHEART CHRONICLES",
    val maxTier: Int = 5,
    val premiumPriceGems: Int = 180,
    val xpPerTier: Int = 100
)

data class PassTrackRewardModel(
    val tierNumber: Int,
    val track: String, // "FREE" or "PREMIUM"
    val rewardLabel: String,
    val rewardType: String, // "COINS", "GEMS", "XP", "ITEM"
    val rewardAmount: Int = 0,
    val itemId: String? = null
)

data class LocalDragonPassViewState(
    val season: PassSeasonModel? = LocalLiveOpsCatalog.defaultPassSeason,
    val tiers: List<PassTrackRewardModel> = LocalLiveOpsCatalog.defaultPassTiers,
    val currentTier: Int = 1,
    val passXp: Int = 0,
    val hasPremium: Boolean = false,
    val claimedKeys: Set<String> = emptySet()
)

data class AchievementViewModel(
    val id: String,
    val title: String,
    val description: String,
    val metricKey: String,
    val targetValue: Int,
    val progressValue: Int,
    val rewardCoins: Int,
    val rewardGems: Int,
    val rewardXp: Int,
    val unlocked: Boolean,
    val rewardClaimed: Boolean
)

data class LocalLiveOpsCatalogSnapshot(
    val storeOffers: List<StoreOfferModel> = LocalLiveOpsCatalog.defaultStoreOffers,
    val royaleConfig: RoyaleConfigModel = LocalLiveOpsCatalog.defaultRoyaleConfig,
    val royalePool: List<RoyalePrizeModel> = LocalLiveOpsCatalog.defaultRoyalePool,
    val dragonPass: LocalDragonPassViewState = LocalDragonPassViewState(),
    val achievements: List<AchievementViewModel> = emptyList()
)

object LocalLiveOpsCatalog {
    val defaultStoreOffers: List<StoreOfferModel> = listOf(
        StoreOfferModel(
            id = "offer_ember_aura",
            itemId = PlayerCatalog.COSMETIC_EMBER_AURA,
            title = "Ember Flare Aura",
            description = "Warm volcanic ember trail surrounding your Red Dragon.",
            currencyId = "coins",
            price = 220,
            isFeatured = true
        ),
        StoreOfferModel(
            id = "offer_crimson_crown",
            itemId = PlayerCatalog.COSMETIC_CRIMSON_CROWN,
            title = "Cinderheart Crest",
            description = "Regal golden flame crest worn atop your dragon's horns.",
            currencyId = "coins",
            price = 300,
            isFeatured = false
        ),
        StoreOfferModel(
            id = "offer_void_halo",
            itemId = PlayerCatalog.COSMETIC_VOID_HALO,
            title = "Abyssal Storm Halo",
            description = "Crackling purple-gold ring forged in VORAK's abyss.",
            currencyId = "gems",
            price = 45,
            isFeatured = true
        ),
        StoreOfferModel(
            id = "offer_cinder_lord",
            itemId = PlayerCatalog.SKIN_CINDER_LORD,
            title = "Cinder Lord Scales",
            description = "Charred obsidian plates lit with molten magma veins.",
            currencyId = "gems",
            price = 65,
            isFeatured = false
        ),
        StoreOfferModel(
            id = "offer_abyssal_wyrm",
            itemId = PlayerCatalog.SKIN_ABYSSAL_WYRM,
            title = "Abyssal Wyrm Aspect",
            description = "Mythic sovereign scale armor infused with void starlight.",
            currencyId = "gems",
            price = 95,
            isFeatured = true
        )
    )

    val defaultRoyaleConfig: RoyaleConfigModel = RoyaleConfigModel()

    val defaultRoyalePool: List<RoyalePrizeModel> = listOf(
        RoyalePrizeModel(
            id = "p1",
            rewardType = "ITEM",
            itemId = PlayerCatalog.SKIN_ABYSSAL_WYRM,
            rewardAmount = 1,
            rarity = "MYTHIC",
            weight = 5,
            isGrandPrize = true,
            duplicateRefundCoins = 260
        ),
        RoyalePrizeModel(
            id = "p2",
            rewardType = "ITEM",
            itemId = PlayerCatalog.SKIN_CINDER_LORD,
            rewardAmount = 1,
            rarity = "EPIC",
            weight = 10,
            isGrandPrize = false,
            duplicateRefundCoins = 200
        ),
        RoyalePrizeModel(
            id = "p3",
            rewardType = "ITEM",
            itemId = PlayerCatalog.COSMETIC_VOID_HALO,
            rewardAmount = 1,
            rarity = "EPIC",
            weight = 14,
            isGrandPrize = false,
            duplicateRefundCoins = 180
        ),
        RoyalePrizeModel(
            id = "p4",
            rewardType = "ITEM",
            itemId = PlayerCatalog.COSMETIC_CRIMSON_CROWN,
            rewardAmount = 1,
            rarity = "RARE",
            weight = 20,
            isGrandPrize = false,
            duplicateRefundCoins = 150
        ),
        RoyalePrizeModel(
            id = "p5",
            rewardType = "GEMS",
            itemId = null,
            rewardAmount = 40,
            rarity = "RARE",
            weight = 21,
            isGrandPrize = false
        ),
        RoyalePrizeModel(
            id = "p6",
            rewardType = "COINS",
            itemId = null,
            rewardAmount = 180,
            rarity = "COMMON",
            weight = 30,
            isGrandPrize = false
        )
    )

    val defaultPassSeason: PassSeasonModel = PassSeasonModel()

    val defaultPassTiers: List<PassTrackRewardModel> = listOf(
        PassTrackRewardModel(1, "FREE", "100 Coins", "COINS", rewardAmount = 100),
        PassTrackRewardModel(1, "PREMIUM", "25 Gems", "GEMS", rewardAmount = 25),
        PassTrackRewardModel(2, "FREE", "Ember Flare Aura", "ITEM", rewardAmount = 1, itemId = PlayerCatalog.COSMETIC_EMBER_AURA),
        PassTrackRewardModel(2, "PREMIUM", "150 Coins", "COINS", rewardAmount = 150),
        PassTrackRewardModel(3, "FREE", "25 Red Gems", "GEMS", rewardAmount = 25),
        PassTrackRewardModel(3, "PREMIUM", "Abyssal Storm Halo", "ITEM", rewardAmount = 1, itemId = PlayerCatalog.COSMETIC_VOID_HALO),
        PassTrackRewardModel(4, "FREE", "200 Coins", "COINS", rewardAmount = 200),
        PassTrackRewardModel(4, "PREMIUM", "Cinder Lord Scales", "ITEM", rewardAmount = 1, itemId = PlayerCatalog.SKIN_CINDER_LORD),
        PassTrackRewardModel(5, "FREE", "Cinderheart Crest", "ITEM", rewardAmount = 1, itemId = PlayerCatalog.COSMETIC_CRIMSON_CROWN),
        PassTrackRewardModel(5, "PREMIUM", "Abyssal Wyrm Aspect", "ITEM", rewardAmount = 1, itemId = PlayerCatalog.SKIN_ABYSSAL_WYRM)
    )

    fun buildAchievements(
        progression: PlayerProgressionState,
        bestStarsByLevel: Map<String, Int>,
        stats: PlayerProfileStats
    ): List<AchievementViewModel> {
        val clearedStages = bestStarsByLevel.count { it.value > 0 }
        val totalStars = bestStarsByLevel.values.sum()
        val vorakClears = if ((bestStarsByLevel["level-4"] ?: 0) > 0) 1 else 0
        val crucibleClears = if ((bestStarsByLevel["level-5"] ?: 0) > 0) 1 else 0

        data class AchDef(
            val id: String,
            val title: String,
            val description: String,
            val metricKey: String,
            val targetValue: Int,
            val currentValue: Int,
            val rewardCoins: Int,
            val rewardGems: Int,
            val rewardXp: Int
        )

        val defs = listOf(
            AchDef("ach_first_flight", "First Flight", "Clear any campaign stage.", "stages_cleared", 1, clearedStages, 120, 10, 60),
            AchDef("ach_vorak_slayer", "Abyssal Conqueror", "Defeat VORAK in Level 4.", "vorak_clears", 1, vorakClears, 300, 35, 160),
            AchDef("ach_crucible_victor", "Crucible Sovereign", "Complete The Searing Crucible.", "crucible_clears", 1, crucibleClears, 400, 50, 220),
            AchDef("ach_star_collector", "Golden Constellation", "Collect 12 total stage stars.", "total_stars", 12, totalStars, 250, 25, 120),
            AchDef("ach_slime_hunter", "Realm Guardian", "Defeat 30 enemies across runs.", "enemies_defeated", 30, stats.totalEnemiesDefeated, 200, 20, 100)
        )

        return defs.map { d ->
            val unlocked = d.currentValue >= d.targetValue
            AchievementViewModel(
                id = d.id,
                title = d.title,
                description = d.description,
                metricKey = d.metricKey,
                targetValue = d.targetValue,
                progressValue = d.currentValue.coerceAtMost(d.targetValue),
                rewardCoins = d.rewardCoins,
                rewardGems = d.rewardGems,
                rewardXp = d.rewardXp,
                unlocked = unlocked,
                rewardClaimed = d.id in progression.claimedAchievementIds
            )
        }
    }
}
