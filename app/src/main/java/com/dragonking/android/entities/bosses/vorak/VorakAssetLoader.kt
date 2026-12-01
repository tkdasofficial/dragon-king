package com.dragonking.android.entities.bosses.vorak

import com.dragonking.android.entities.bosses.BossAssetBundle
import com.dragonking.android.entities.bosses.BossAssetLoader
import com.dragonking.android.entities.bosses.BossAssetPathResolver
import com.dragonking.android.entities.bosses.BossDescriptor
import com.dragonking.android.entities.bosses.BossRegistry
import com.dragonking.android.entities.bosses.vorak.animations.VorakAnimationEvaluator
import com.dragonking.android.entities.bosses.vorak.animations.VorakAnimations

/**
 * Loaded VORAK asset bundle containing verified source file paths from `Bosses/Vorak/`,
 * materials, procedural 64x64 forged-metal bump texture, complete rig spec, and all 13 animations.
 */
data class VorakAssetBundle(
    override val descriptor: BossDescriptor,
    val materials: Map<VorakMaterialId, VorakMaterialSpec>,
    val forgedBumpSize: Int,
    val forgedBumpPixels: IntArray,
    val rigSpec: VorakRigSpec,
    val animations: Map<VorakAnimationId, VorakAnimationEvaluator>,
    override val resolvedAssetPaths: List<String>,
    override val isLoaded: Boolean = true
) : BossAssetBundle {
    override val animationCount: Int get() = animations.size

    fun createDriver(initialAnimation: VorakAnimationId = VorakAnimationId.IDLE) =
        com.dragonking.android.entities.bosses.vorak.animations.VorakAnimationDriver(
            rig = VorakRigRuntime(),
            initialAnimation = initialAnimation
        )

    fun createRasterizer(): VoxelVorakRasterizer =
        VoxelVorakRasterizer(forgedBumpPixels = forgedBumpPixels)
}

/**
 * Independent VORAK asset loader & validator registered under [BossRegistry].
 * Verifies all 14 source & animation files in `Bosses/Vorak/` and `Bosses/Vorak/Animations/`
 * via [BossAssetPathResolver] (Android APK `AssetManager` or workspace `models/`).
 */
object VorakAssetLoader : BossAssetLoader<VorakAssetBundle> {
    val REQUIRED_SOURCE_FILES: List<String> = listOf(
        "Bosses/Vorak/README.md",
        "Bosses/Vorak/index.ts",
        "Bosses/Vorak/types.ts",
        "Bosses/Vorak/materials.ts",
        "Bosses/Vorak/buildVorakRig.ts",
        "Bosses/Vorak/buildWeaponAndHead.ts",
        "Bosses/Vorak/twoHandIk.ts",
        "Bosses/Vorak/animateVorak.ts",
        "Bosses/Vorak/vfx.ts",
        "Bosses/Vorak/Animations/index.ts",
        "Bosses/Vorak/Animations/types.ts",
        "Bosses/Vorak/Animations/movement.ts",
        "Bosses/Vorak/Animations/combat.ts",
        "Bosses/Vorak/Animations/reactions.ts"
    )

    override val descriptor: BossDescriptor
        get() = BossRegistry.VORAK

    @Volatile
    private var cachedBundle: VorakAssetBundle? = null

    @Synchronized
    override fun load(resolver: BossAssetPathResolver): VorakAssetBundle {
        cachedBundle?.let { existing ->
            if (existing.isLoaded && existing.resolvedAssetPaths.size == REQUIRED_SOURCE_FILES.size) {
                return existing
            }
        }

        val resolvedPaths = REQUIRED_SOURCE_FILES.filter { path ->
            resolver.exists(path)
        }

        // If any asset source in Bosses/Vorak/ is resolvable, ensure ALL 14 imported files resolve cleanly.
        val rootEntries = resolver.list(descriptor.assetRootPath)
        val animEntries = resolver.list(descriptor.animationsPath)
        if (rootEntries.isNotEmpty() || animEntries.isNotEmpty() || resolvedPaths.isNotEmpty()) {
            val missing = REQUIRED_SOURCE_FILES.filterNot { it in resolvedPaths }
            check(missing.isEmpty()) {
                "Missing VORAK boss asset files under '${descriptor.assetRootPath}': $missing"
            }
        }

        val bumpPixels = VorakModelData.createForgedBumpPixels()
        check(bumpPixels.size == VorakModelData.FORGED_BUMP_SIZE * VorakModelData.FORGED_BUMP_SIZE) {
            "VORAK forged bump texture size mismatch."
        }
        val rigSpec = VorakModelData.createRigSpec()
        val animations = VorakAnimations.evaluators
        check(animations.size == descriptor.animationCount) {
            "Expected ${descriptor.animationCount} VORAK animations, found ${animations.size}."
        }

        return VorakAssetBundle(
            descriptor = descriptor,
            materials = VorakModelData.materials,
            forgedBumpSize = VorakModelData.FORGED_BUMP_SIZE,
            forgedBumpPixels = bumpPixels,
            rigSpec = rigSpec,
            animations = animations,
            resolvedAssetPaths = resolvedPaths,
            isLoaded = true
        ).also { cachedBundle = it }
    }

    override fun isLoaded(): Boolean = cachedBundle?.isLoaded == true

    override fun getCached(): VorakAssetBundle? = cachedBundle

    @Synchronized
    override fun clearCache() {
        cachedBundle = null
    }
}
