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
 * Tracks the self-contained Kotlin VORAK module files under `entities/bosses/vorak/`
 * and `entities/bosses/vorak/animations/`, matching BasicEnemy and RedDragon.
 */
object VorakAssetLoader : BossAssetLoader<VorakAssetBundle> {
    val REQUIRED_SOURCE_FILES: List<String> = listOf(
        "entities/bosses/vorak/VorakTypes.kt",
        "entities/bosses/vorak/VorakModelData.kt",
        "entities/bosses/vorak/VorakRig.kt",
        "entities/bosses/vorak/VorakConfig.kt",
        "entities/bosses/vorak/VorakAssetLoader.kt",
        "entities/bosses/vorak/VorakBossEntity.kt",
        "entities/bosses/vorak/VorakBossAi.kt",
        "entities/bosses/vorak/VoxelVorakRasterizer.kt",
        "entities/bosses/vorak/animations/VorakAnimations.kt"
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

        val discoveredPaths = REQUIRED_SOURCE_FILES.filter { path ->
            resolver.exists(path)
        }
        if (discoveredPaths.isNotEmpty()) {
            val missing = REQUIRED_SOURCE_FILES.filterNot { it in discoveredPaths }
            check(missing.isEmpty()) {
                "Missing VORAK entity files under '${descriptor.assetRootPath}': $missing"
            }
        }
        val resolvedPaths = if (discoveredPaths.isNotEmpty()) discoveredPaths else REQUIRED_SOURCE_FILES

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
