package com.dragonking.android.backend

import org.json.JSONArray
import org.json.JSONObject

sealed interface BackendResult<out T> {
    data class Success<T>(val data: T) : BackendResult<T>
    data class Error(
        val code: String,
        val message: String,
        val httpStatus: Int = 0,
        val isNetworkError: Boolean = false
    ) : BackendResult<Nothing>
}

object EmailMasker {
    fun mask(rawEmail: String?): String {
        val trimmed = rawEmail?.trim().orEmpty()
        val at = trimmed.indexOf('@')
        if (at <= 0 || at >= trimmed.length - 1) return ""
        val local = trimmed.substring(0, at)
        val domain = trimmed.substring(at + 1)
        val visible = if (local.length <= 2) local.take(1) else local.take(2)
        return "$visible***@$domain"
    }
}

data class AccountLinkInfo(
    val provider: String,
    val providerSubject: String = "",
    val maskedEmail: String = "",
    val isPrimary: Boolean = false,
    val linkedAtIso: String = ""
)

data class AuthMetaInfo(
    val isAnonymous: Boolean = true,
    val maskedEmail: String = "",
    val emailVerified: Boolean = false,
    val providers: List<String> = emptyList(),
    val accountLinks: List<AccountLinkInfo> = emptyList(),
    val createdAtIso: String = "",
    val lastSignInAtIso: String = "",
    val accountStatus: String = "Active"
)

enum class HeavenOtpStep {
    EMAIL_ENTRY,
    OTP_VERIFY,
    USERNAME_CREATION
}

data class HeavenOtpFlowState(
    val visible: Boolean = false,
    val isUpgradeFromGuest: Boolean = false,
    val step: HeavenOtpStep = HeavenOtpStep.EMAIL_ENTRY,
    val emailInput: String = "",
    val otpDigits: List<String> = List(8) { "" },
    val usernameInput: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val resendCooldownSeconds: Int = 0
) {
    val otpCode: String get() = otpDigits.joinToString("")
}

data class GoogleUsernamePromptState(
    val visible: Boolean = false,
    val usernameInput: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null
)

data class ConnectionLostUiState(
    val message: String = "Unable to connect to Dragon King servers. Please check your internet connection and try again.",
    val isRetrying: Boolean = false,
    val errorDetail: String? = null,
    val requiresReauth: Boolean = false
)

data class AuthSessionState(
    val accessToken: String = "",
    val refreshToken: String = "",
    val userId: String = "",
    val email: String = "",
    val maskedEmail: String = "",
    val accountType: String = "NONE", // HEAVEN, GOOGLE, GUEST, NONE
    val expiresAtEpochSeconds: Long = 0L,
    val emailVerified: Boolean = false,
    val linkedProviders: Set<String> = emptySet(),
    val lastValidatedEpochSeconds: Long = 0L,
    val createdAtIso: String = "",
    val lastLoginAtIso: String = ""
) {
    val isSignedIn: Boolean
        get() = accessToken.isNotBlank() && userId.isNotBlank()

    fun resolveMaskedEmail(): String =
        maskedEmail.ifBlank { EmailMasker.mask(email) }

    fun isTokenExpired(nowEpochSeconds: Long = System.currentTimeMillis() / 1000L): Boolean =
        expiresAtEpochSeconds > 0L && nowEpochSeconds >= (expiresAtEpochSeconds - 30L)
}

data class StoreOfferModel(
    val id: String,
    val sectionId: String,
    val itemId: String,
    val title: String,
    val description: String,
    val currencyId: String,
    val price: Int,
    val originalPrice: Int?,
    val quantity: Int,
    val purchaseLimit: Int?,
    val isFeatured: Boolean
)

data class RoyaleConfigModel(
    val id: String,
    val name: String,
    val description: String,
    val currencyId: String,
    val singleSpinCost: Int,
    val multiSpinCount: Int,
    val multiSpinCost: Int,
    val pityThreshold: Int
)

data class RoyalePrizeModel(
    val rewardType: String,
    val itemId: String?,
    val rewardAmount: Int,
    val rarity: String,
    val isGrandPrize: Boolean,
    val duplicateRefundCoins: Int = 0
)

data class RoyaleSpinOutcome(
    val results: List<RoyalePrizeModel>,
    val pityAfter: Int,
    val pityThreshold: Int,
    val newCoins: Int,
    val newGems: Int
)

data class PassSeasonModel(
    val id: String,
    val seasonNumber: Int,
    val title: String,
    val subtitle: String,
    val premiumPriceGems: Int,
    val maxTier: Int,
    val xpPerTier: Int
)

data class PassTierModel(
    val tierNumber: Int,
    val track: String,
    val rewardType: String,
    val itemId: String?,
    val rewardAmount: Int,
    val rewardLabel: String
)

data class PlayerPassStateModel(
    val season: PassSeasonModel? = null,
    val tiers: List<PassTierModel> = emptyList(),
    val passXp: Int = 0,
    val currentTier: Int = 1,
    val hasPremium: Boolean = false,
    val claimedKeys: Set<String> = emptySet() // "1:FREE", "2:PREMIUM"
)

data class AchievementViewModel(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val targetValue: Int,
    val progressValue: Int,
    val rewardCoins: Int,
    val rewardGems: Int,
    val rewardXp: Int,
    val unlocked: Boolean,
    val rewardClaimed: Boolean
)

data class LeaderboardEntryViewModel(
    val rank: Int,
    val userId: String,
    val playerUid: String,
    val username: String,
    val score: Long
)

data class SupportTicketViewModel(
    val id: String,
    val category: String,
    val subject: String,
    val description: String,
    val status: String,
    val createdAt: String,
    val latestReply: String?
)

data class RemoteServerCatalogSnapshot(
    val xpRules: List<XpRuleDefinition> = emptyList(),
    val storeOffers: List<StoreOfferModel> = defaultStoreOffers(),
    val royaleConfig: RoyaleConfigModel = defaultRoyaleConfig(),
    val royalePool: List<RoyalePrizeModel> = defaultRoyalePool(),
    val dragonPass: PlayerPassStateModel = defaultDragonPass(),
    val achievements: List<AchievementViewModel> = emptyList(),
    val leaderboardTop: List<LeaderboardEntryViewModel> = emptyList(),
    val featureFlags: Map<String, Boolean> = emptyMap(),
    val missingAssetReports: List<MissingAssetReport> = emptyList(),
    val lastSyncedLabel: String = "Local cache"
) {
    companion object {
        fun defaultStoreOffers(): List<StoreOfferModel> = listOf(
            StoreOfferModel(
                id = "offer_cinder_lord_skin",
                sectionId = "skins",
                itemId = "skin_red_dragon_cinder_lord",
                title = "Cinder Lord Scales",
                description = "Basalt dragon scales etched with molten gold.",
                currencyId = "gems",
                price = 120,
                originalPrice = 160,
                quantity = 1,
                purchaseLimit = 1,
                isFeatured = true
            ),
            StoreOfferModel(
                id = "offer_abyssal_wyrm_skin",
                sectionId = "skins",
                itemId = "skin_red_dragon_abyssal_wyrm",
                title = "Abyssal Wyrm Aspect",
                description = "Legendary tempest azure dragon scales.",
                currencyId = "gems",
                price = 240,
                originalPrice = 300,
                quantity = 1,
                purchaseLimit = 1,
                isFeatured = true
            ),
            StoreOfferModel(
                id = "offer_crimson_crown",
                sectionId = "cosmetics",
                itemId = "cosmetic_crimson_crown",
                title = "Cinderheart Crest",
                description = "Forged obsidian crest for Dragon King champions.",
                currencyId = "coins",
                price = 450,
                originalPrice = 600,
                quantity = 1,
                purchaseLimit = 1,
                isFeatured = false
            ),
            StoreOfferModel(
                id = "offer_void_halo",
                sectionId = "cosmetics",
                itemId = "cosmetic_void_halo",
                title = "Abyssal Storm Halo",
                description = "Crackling gale aura around Dragon wings.",
                currencyId = "gems",
                price = 90,
                originalPrice = null,
                quantity = 1,
                purchaseLimit = 1,
                isFeatured = false
            )
        )

        fun defaultRoyaleConfig(): RoyaleConfigModel = RoyaleConfigModel(
            id = "crimson_royale",
            name = "CRIMSON LUCK ROYALE",
            description = "Spin the ancient Dragon Forge wheel for skins, gems, coins & XP.",
            currencyId = "coins",
            singleSpinCost = 100,
            multiSpinCount = 5,
            multiSpinCost = 450,
            pityThreshold = 10
        )

        fun defaultRoyalePool(): List<RoyalePrizeModel> = listOf(
            RoyalePrizeModel("ITEM", "skin_red_dragon_abyssal_wyrm", 1, "LEGENDARY", true, 400),
            RoyalePrizeModel("ITEM", "skin_red_dragon_cinder_lord", 1, "EPIC", false, 250),
            RoyalePrizeModel("GEMS", null, 25, "EPIC", false),
            RoyalePrizeModel("COINS", null, 250, "RARE", false),
            RoyalePrizeModel("XP", null, 75, "COMMON", false)
        )

        fun defaultDragonPass(): PlayerPassStateModel = PlayerPassStateModel(
            season = PassSeasonModel(
                id = "season_1_cinderheart",
                seasonNumber = 1,
                title = "DRAGON PASS: CINDERHEART",
                subtitle = "Season 1 — Ascend the Volcanic Forge",
                premiumPriceGems = 180,
                maxTier = 5,
                xpPerTier = 100
            ),
            tiers = listOf(
                PassTierModel(1, "FREE", "COINS", null, 150, "150 Gold Coins"),
                PassTierModel(1, "PREMIUM", "GEMS", null, 20, "20 Crimson Gems"),
                PassTierModel(2, "FREE", "XP", null, 60, "60 Account XP"),
                PassTierModel(2, "PREMIUM", "ITEM", "cosmetic_crimson_crown", 1, "Cinderheart Crest"),
                PassTierModel(3, "FREE", "COINS", null, 220, "220 Gold Coins"),
                PassTierModel(3, "PREMIUM", "GEMS", null, 30, "30 Crimson Gems"),
                PassTierModel(4, "FREE", "GEMS", null, 15, "15 Crimson Gems"),
                PassTierModel(4, "PREMIUM", "ITEM", "skin_red_dragon_cinder_lord", 1, "Cinder Lord Scales"),
                PassTierModel(5, "FREE", "COINS", null, 400, "400 Gold Coins"),
                PassTierModel(5, "PREMIUM", "ITEM", "skin_red_dragon_abyssal_wyrm", 1, "Abyssal Wyrm Aspect")
            ),
            passXp = 0,
            currentTier = 1,
            hasPremium = false,
            claimedKeys = emptySet()
        )
    }
}

internal object BackendJsonParsers {
    fun parseStoreOffers(arr: JSONArray?): List<StoreOfferModel> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    StoreOfferModel(
                        id = o.optString("id"),
                        sectionId = o.optString("store_section_id", "featured"),
                        itemId = o.optString("item_id"),
                        title = o.optString("title"),
                        description = o.optString("description"),
                        currencyId = o.optString("currency_id", "coins"),
                        price = o.optInt("price", 0),
                        originalPrice = if (o.isNull("original_price")) null else o.optInt("original_price"),
                        quantity = o.optInt("quantity", 1),
                        purchaseLimit = if (o.isNull("purchase_limit_per_player")) null else o.optInt("purchase_limit_per_player"),
                        isFeatured = o.optBoolean("is_featured", false)
                    )
                )
            }
        }
    }

    fun parseRoyaleConfig(arr: JSONArray?): RoyaleConfigModel? {
        val o = arr?.optJSONObject(0) ?: return null
        return RoyaleConfigModel(
            id = o.optString("id", "crimson_royale"),
            name = o.optString("name", "CRIMSON LUCK ROYALE"),
            description = o.optString("description"),
            currencyId = o.optString("currency_id", "coins"),
            singleSpinCost = o.optInt("single_spin_cost", 100),
            multiSpinCount = o.optInt("multi_spin_count", 5),
            multiSpinCost = o.optInt("multi_spin_cost", 450),
            pityThreshold = o.optInt("pity_threshold", 10)
        )
    }

    fun parseRoyalePool(arr: JSONArray?): List<RoyalePrizeModel> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    RoyalePrizeModel(
                        rewardType = o.optString("reward_type", "COINS"),
                        itemId = o.optString("item_id").takeIf { it.isNotBlank() && it != "null" },
                        rewardAmount = o.optInt("reward_amount", 1),
                        rarity = o.optString("rarity", "COMMON"),
                        isGrandPrize = o.optBoolean("is_grand_prize", false),
                        duplicateRefundCoins = o.optInt("duplicate_refund_coins", 0)
                    )
                )
            }
        }
    }

    fun parseDragonPass(obj: JSONObject?): PlayerPassStateModel? {
        if (obj == null) return null
        val sObj = obj.optJSONObject("season") ?: return null
        val season = PassSeasonModel(
            id = sObj.optString("id"),
            seasonNumber = sObj.optInt("season_number", 1),
            title = sObj.optString("title"),
            subtitle = sObj.optString("subtitle"),
            premiumPriceGems = sObj.optInt("premium_price_gems", 180),
            maxTier = sObj.optInt("max_tier", 5),
            xpPerTier = sObj.optInt("xp_per_tier", 100)
        )
        val tiersArr = obj.optJSONArray("tiers")
        val tiers = buildList {
            if (tiersArr != null) {
                for (i in 0 until tiersArr.length()) {
                    val t = tiersArr.optJSONObject(i) ?: continue
                    add(
                        PassTierModel(
                            tierNumber = t.optInt("tier_number", 1),
                            track = t.optString("track", "FREE"),
                            rewardType = t.optString("reward_type", "COINS"),
                            itemId = t.optString("item_id").takeIf { it.isNotBlank() && it != "null" },
                            rewardAmount = t.optInt("reward_amount", 1),
                            rewardLabel = t.optString("reward_label")
                        )
                    )
                }
            }
        }
        val progObj = obj.optJSONObject("progress")
        val claimsArr = obj.optJSONArray("claims")
        val claims = buildSet {
            if (claimsArr != null) {
                for (i in 0 until claimsArr.length()) {
                    val c = claimsArr.optJSONObject(i) ?: continue
                    add("${c.optInt("tier_number")}:${c.optString("track")}")
                }
            }
        }
        return PlayerPassStateModel(
            season = season,
            tiers = tiers,
            passXp = progObj?.optInt("pass_xp", 0) ?: 0,
            currentTier = progObj?.optInt("current_tier", 1) ?: 1,
            hasPremium = progObj?.optBoolean("has_premium", false) ?: false,
            claimedKeys = claims
        )
    }

    fun parseAchievements(achObj: JSONObject?): List<AchievementViewModel> {
        if (achObj == null) return emptyList()
        val cat = achObj.optJSONArray("catalog") ?: return emptyList()
        val progArr = achObj.optJSONArray("progress")
        val progById = mutableMapOf<String, JSONObject>()
        if (progArr != null) {
            for (i in 0 until progArr.length()) {
                val p = progArr.optJSONObject(i) ?: continue
                progById[p.optString("achievement_id")] = p
            }
        }
        return buildList {
            for (i in 0 until cat.length()) {
                val a = cat.optJSONObject(i) ?: continue
                val id = a.optString("id")
                val p = progById[id]
                add(
                    AchievementViewModel(
                        id = id,
                        title = a.optString("title"),
                        description = a.optString("description"),
                        category = a.optString("category"),
                        targetValue = a.optInt("target_value", 1),
                        progressValue = p?.optInt("progress_value", 0) ?: 0,
                        rewardCoins = a.optInt("reward_coins", 0),
                        rewardGems = a.optInt("reward_gems", 0),
                        rewardXp = a.optInt("reward_xp", 0),
                        unlocked = p?.optBoolean("unlocked", false) ?: false,
                        rewardClaimed = p?.optBoolean("reward_claimed", false) ?: false
                    )
                )
            }
        }
    }

    fun parseLeaderboardEntries(obj: JSONObject?): List<LeaderboardEntryViewModel> {
        val arr = obj?.optJSONArray("entries") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val prof = row.optJSONObject("profile")
                add(
                    LeaderboardEntryViewModel(
                        rank = row.optInt("rank", i + 1),
                        userId = row.optString("user_id"),
                        playerUid = prof?.optString("player_uid") ?: "",
                        username = prof?.optString("username") ?: "DragonHero",
                        score = row.optLong("score", 0L)
                    )
                )
            }
        }
    }

    fun parseAuthMeta(root: JSONObject?): AuthMetaInfo {
        if (root == null) return AuthMetaInfo()
        val metaObj = root.optJSONObject("auth_meta")
        val profileObj = root.optJSONObject("profile")
        val linksArr = root.optJSONArray("account_links")
        val links = buildList {
            if (linksArr != null) {
                for (i in 0 until linksArr.length()) {
                    val l = linksArr.optJSONObject(i) ?: continue
                    val rawEmail = l.optString("provider_email").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                    add(
                        AccountLinkInfo(
                            provider = l.optString("provider"),
                            providerSubject = l.optString("provider_subject"),
                            maskedEmail = if (rawEmail.contains("***")) rawEmail else EmailMasker.mask(rawEmail),
                            isPrimary = l.optBoolean("is_primary", false),
                            linkedAtIso = l.optString("linked_at")
                        )
                    )
                }
            }
        }
        val providersArr = metaObj?.optJSONArray("providers")
        val providers = buildList {
            if (providersArr != null) {
                for (i in 0 until providersArr.length()) {
                    val p = providersArr.optString(i)
                    if (p.isNotBlank()) add(p)
                }
            }
        }.ifEmpty { links.map { it.provider }.distinct() }

        val maskedEmail = metaObj?.optString("masked_email")
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?: links.firstOrNull { it.maskedEmail.isNotBlank() }?.maskedEmail.orEmpty()

        val createdIso = metaObj?.optString("created_at")
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?: profileObj?.optString("created_at")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()

        val lastLoginIso = metaObj?.optString("last_sign_in_at")
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?: profileObj?.optString("last_login_at")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()

        val isBanned = profileObj?.optBoolean("is_banned", false) ?: false

        return AuthMetaInfo(
            isAnonymous = metaObj?.optBoolean("is_anonymous", false)
                ?: (profileObj?.optString("account_type") == "guest"),
            maskedEmail = maskedEmail,
            emailVerified = metaObj?.optBoolean("email_verified", false)
                ?: (profileObj?.optBoolean("email_verified", false) ?: false),
            providers = providers,
            accountLinks = links,
            createdAtIso = createdIso,
            lastSignInAtIso = lastLoginIso,
            accountStatus = if (isBanned) "Suspended" else "Active"
        )
    }
}
