package com.dragonking.android.backend

import android.util.Log
import com.dragonking.android.entities.bosses.BossRegistry
import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.world.LevelRegistry

enum class ApkAssetKind {
    CHARACTER_MODEL,
    SKIN_OR_COSMETIC,
    ABILITY,
    BOSS_MODEL,
    LEVEL_STAGE
}

data class ResolvedApkAsset(
    val serverId: String,
    val assetKey: String,
    val kind: ApkAssetKind,
    val isAvailableInApk: Boolean,
    val fallbackAssetKey: String? = null,
    val cosmeticAppearanceId: String? = null
)

data class MissingAssetReport(
    val serverId: String,
    val requestedAssetKey: String,
    val kind: ApkAssetKind,
    val fallbackUsed: String?
)

/**
 * Matches server-owned catalog/inventory IDs and asset keys against visuals packaged inside the APK.
 * Prevents crashes when future LiveOps catalog entries arrive before an APK update by degrading safely
 * to known fallback visuals and reporting missing asset keys.
 */
object ApkAssetRegistry {
    private const val TAG = "ApkAssetRegistry"

    private val packagedCharacterModels = mapOf(
        DragonRegistry.RED_DRAGON.id to "dragon_red_voxel",
        "dragon_red_voxel" to "dragon_red_voxel"
    )

    private val packagedSkinOrCosmetics = mapOf(
        PlayerCatalog.COSMETIC_CLASSIC_SCALES to PlayerCatalog.COSMETIC_CLASSIC_SCALES,
        PlayerCatalog.COSMETIC_EMBER_AURA to PlayerCatalog.COSMETIC_EMBER_AURA,
        "skin_red_dragon_classic" to PlayerCatalog.COSMETIC_CLASSIC_SCALES,
        "skin_red_dragon_cinder_lord" to PlayerCatalog.COSMETIC_EMBER_AURA,
        "skin_red_dragon_abyssal_wyrm" to PlayerCatalog.COSMETIC_EMBER_AURA,
        "cosmetic_crimson_crown" to PlayerCatalog.COSMETIC_EMBER_AURA,
        "cosmetic_void_halo" to PlayerCatalog.COSMETIC_EMBER_AURA
    )

    private val packagedAbilities = setOf(
        "ability_fire_breath",
        "ability_tail_swipe",
        "ability_wing_gust"
    )

    private val packagedBossModels = setOf(
        BossRegistry.VORAK.id.lowercase(),
        "boss_vorak"
    )

    private val packagedLevels: Set<String>
        get() = LevelRegistry.all.map { it.config.id }.toSet()

    fun resolveCharacter(characterId: String, serverAssetKey: String? = null): ResolvedApkAsset {
        val key = serverAssetKey?.takeIf { it.isNotBlank() } ?: characterId
        val matched = packagedCharacterModels[characterId] ?: packagedCharacterModels[key]
        return if (matched != null) {
            ResolvedApkAsset(characterId, matched, ApkAssetKind.CHARACTER_MODEL, true)
        } else {
            runCatching { Log.w(TAG, "Missing character APK asset '$key' for '$characterId'; falling back to red dragon") }
            ResolvedApkAsset(
                serverId = characterId,
                assetKey = key,
                kind = ApkAssetKind.CHARACTER_MODEL,
                isAvailableInApk = false,
                fallbackAssetKey = "dragon_red_voxel"
            )
        }
    }

    fun resolveCosmeticOrSkin(itemId: String, serverAssetKey: String? = null): ResolvedApkAsset {
        val key = serverAssetKey?.takeIf { it.isNotBlank() } ?: itemId
        val mapped = packagedSkinOrCosmetics[itemId] ?: packagedSkinOrCosmetics[key]
        return if (mapped != null) {
            ResolvedApkAsset(
                serverId = itemId,
                assetKey = key,
                kind = ApkAssetKind.SKIN_OR_COSMETIC,
                isAvailableInApk = true,
                cosmeticAppearanceId = mapped
            )
        } else {
            runCatching { Log.w(TAG, "Missing skin/cosmetic APK asset '$key' for '$itemId'; falling back to classic scales") }
            ResolvedApkAsset(
                serverId = itemId,
                assetKey = key,
                kind = ApkAssetKind.SKIN_OR_COSMETIC,
                isAvailableInApk = false,
                fallbackAssetKey = PlayerCatalog.COSMETIC_CLASSIC_SCALES,
                cosmeticAppearanceId = PlayerCatalog.COSMETIC_CLASSIC_SCALES
            )
        }
    }

    fun resolveAbility(abilityId: String): ResolvedApkAsset {
        val present = abilityId in packagedAbilities
        return ResolvedApkAsset(
            serverId = abilityId,
            assetKey = abilityId,
            kind = ApkAssetKind.ABILITY,
            isAvailableInApk = present,
            fallbackAssetKey = if (present) null else "ability_fire_breath"
        )
    }

    fun resolveBoss(bossId: String): ResolvedApkAsset {
        val normalized = bossId.lowercase()
        val present = normalized in packagedBossModels || "boss_$normalized" in packagedBossModels
        return ResolvedApkAsset(
            serverId = bossId,
            assetKey = normalized,
            kind = ApkAssetKind.BOSS_MODEL,
            isAvailableInApk = present,
            fallbackAssetKey = if (present) null else "boss_vorak"
        )
    }

    fun resolveLevel(levelId: String): ResolvedApkAsset {
        val present = levelId in packagedLevels
        return ResolvedApkAsset(
            serverId = levelId,
            assetKey = levelId,
            kind = ApkAssetKind.LEVEL_STAGE,
            isAvailableInApk = present,
            fallbackAssetKey = if (present) null else LevelRegistry.defaultLevel.config.id
        )
    }

    fun auditCatalogBindings(
        serverItemKeys: List<Pair<String, String>>,
        serverLevelIds: List<String>
    ): List<MissingAssetReport> {
        val missing = mutableListOf<MissingAssetReport>()
        serverItemKeys.forEach { (itemId, assetKey) ->
            val resolved = resolveCosmeticOrSkin(itemId, assetKey)
            if (!resolved.isAvailableInApk) {
                missing += MissingAssetReport(
                    serverId = itemId,
                    requestedAssetKey = assetKey,
                    kind = ApkAssetKind.SKIN_OR_COSMETIC,
                    fallbackUsed = resolved.fallbackAssetKey
                )
            }
        }
        serverLevelIds.forEach { levelId ->
            val resolved = resolveLevel(levelId)
            if (!resolved.isAvailableInApk) {
                missing += MissingAssetReport(
                    serverId = levelId,
                    requestedAssetKey = levelId,
                    kind = ApkAssetKind.LEVEL_STAGE,
                    fallbackUsed = resolved.fallbackAssetKey
                )
            }
        }
        return missing
    }
}
