package com.dragonking.android.graphics

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LightingColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import com.dragonking.android.core.AtmosphereParticleKind
import com.dragonking.android.core.CollapsingPlatformState
import com.dragonking.android.core.CrusherPhase
import com.dragonking.android.core.DestructibleMaterial
import com.dragonking.android.core.DestructionStage
import com.dragonking.android.core.FallingRockState
import com.dragonking.android.core.ForgeCartPhase
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.HiddenBladePhase
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.ParticleKind
import com.dragonking.android.core.SteamVentPhase
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.bosses.vorak.VorakBossState
import com.dragonking.android.entities.bosses.vorak.VoxelVorakRasterizer
import com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.EnemyLifecycleState
import com.dragonking.android.entities.enemies.basicenemy.VoxelBasicEnemyRasterizer
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyLifecycleState
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemyPose
import com.dragonking.android.entities.enemies.eliteenemy.VoxelEliteEnemyRasterizer
import com.dragonking.android.settings.AdvancedGraphicsSettings
import com.dragonking.android.settings.AmbientOcclusionLevel
import com.dragonking.android.settings.AnisotropicFilteringLevel
import com.dragonking.android.settings.AntiAliasingMode
import com.dragonking.android.settings.BloomLevel
import com.dragonking.android.settings.ColorGradingLevel
import com.dragonking.android.settings.EffectQualityTier
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.LightingTier
import com.dragonking.android.settings.ParticleTier
import com.dragonking.android.settings.ReflectionQuality
import com.dragonking.android.settings.RenderViewDistance
import com.dragonking.android.settings.ShadowTier
import com.dragonking.android.settings.TextureQualityTier
import com.dragonking.android.settings.ViewDistance
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dual-mode renderer:
 * - High-resolution 2.5D Minecraft-style hardware Canvas pipeline for live gameplay & lobby rendering
 *   connected to all 7 presets, HDR F16/tone-mapping, Dynamic Resolution Scaling, and Advanced A-K controls.
 * - Software IntArray buffer pipeline (`renderToBuffer` / `renderLobbyToBuffer`) preserved for deterministic tests.
 */
class PixelRenderer {
    var virtualWidth: Int = 340
        private set
    var virtualHeight: Int = GameConstants.VIRTUAL_HEIGHT
        private set

    @Volatile var viewDistance: ViewDistance = ViewDistance.NORMAL
    @Volatile var graphicsSettings: GraphicsSettingsState = GraphicsSettingsState()
    var graphicsQuality: GraphicsQuality
        get() = graphicsSettings.quality
        set(value) {
            if (graphicsSettings.quality != value) {
                graphicsSettings = graphicsSettings.withPreset(value)
            }
        }
    var shadowsEnabled: Boolean
        get() = graphicsSettings.shadowsEnabled
        set(value) {
            if (graphicsSettings.shadowsEnabled != value) {
                graphicsSettings = graphicsSettings.withShadowsToggle(value)
            }
        }

    @Volatile var dynamicResolutionScale: Float = 1.0f
    @Volatile var supportsHdrSurface: Boolean = false
    @Volatile var activeRenderSpec: RenderResolutionSpec? = null
        private set

    private var pixelBuffer = IntArray(virtualWidth * virtualHeight)
    private var bitmapA: Bitmap? = null
    private var bitmapB: Bitmap? = null
    private var useBufferA = true
    private val srcRect by lazy { Rect(0, 0, virtualWidth, virtualHeight) }
    private val dstRect by lazy { Rect() }
    private val dragonRasterizer = VoxelDragonRasterizer()
    private val basicEnemyRasterizer = VoxelBasicEnemyRasterizer()
    private val eliteEnemyRasterizer = VoxelEliteEnemyRasterizer()
    private val vorakRasterizer = VoxelVorakRasterizer()
    private val mouthOffsetScratch = FloatArray(2)

    // Preallocated internal offscreen target for TAA / hardware F16 HDR rendering (zero per-frame GC)
    private var internalRenderBitmap: Bitmap? = null
    private var internalCanvas: Canvas? = null
    private var taaHistoryBitmap: Bitmap? = null
    private var taaHistoryCanvas: Canvas? = null
    private var taaFrameCounter = 0
    private var lastAppliedQuality: GraphicsQuality? = null
    private var lastTextureTier: TextureQualityTier? = null
    private val presentSrcRect = Rect()
    private val presentDstRect = RectF()
    private val presentPaint by lazy {
        Paint().apply {
            isAntiAlias = false
            isFilterBitmap = true
            isDither = false
        }
    }
    private val taaBlendPaint by lazy {
        Paint().apply {
            isFilterBitmap = true
            alpha = 40
        }
    }
    private val hdrFilmicFilter: ColorMatrixColorFilter by lazy {
        val cm = ColorMatrix(
            floatArrayOf(
                1.09f, 0.02f, -0.01f, 0f, 3f,
                0.01f, 1.07f, 0.01f, 0f, 2f,
                -0.01f, 0.02f, 1.08f, 0f, -1f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        ColorMatrixColorFilter(cm)
    }
    private val highContrastFilter: ColorMatrixColorFilter by lazy {
        val cm = ColorMatrix(
            floatArrayOf(
                1.05f, 0f, 0f, 0f, 1f,
                0f, 1.05f, 0f, 0f, 1f,
                0f, 0f, 1.05f, 0f, 1f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        ColorMatrixColorFilter(cm)
    }

    // Preallocated 2.5D high-res Canvas objects (zero per-frame GC churn)
    private val blockSrcRect = Rect(0, 0, MinecraftBlockTextures.TEX_SIZE, MinecraftBlockTextures.TEX_SIZE)
    private val blockLowSrcRect = Rect(0, 0, MinecraftBlockTextures.TEX_SIZE_LOW, MinecraftBlockTextures.TEX_SIZE_LOW)
    private val blockUltraSrcRect = Rect(0, 0, MinecraftBlockTextures.TEX_SIZE_ULTRA, MinecraftBlockTextures.TEX_SIZE_ULTRA)
    private val dragonScratchSrcRect = Rect(0, 0, VoxelDragonRasterizer.SCRATCH_W, VoxelDragonRasterizer.SCRATCH_H)
    private val dragonHiSrcRect = Rect(0, 0, VoxelDragonRasterizer.HI_W, VoxelDragonRasterizer.HI_H)
    private val dragonUltraSrcRect = Rect(0, 0, VoxelDragonRasterizer.ULTRA_W, VoxelDragonRasterizer.ULTRA_H)
    private val enemyScratchSrcRect = Rect(0, 0, VoxelBasicEnemyRasterizer.SCRATCH_W, VoxelBasicEnemyRasterizer.SCRATCH_H)
    private val enemyHiSrcRect = Rect(0, 0, VoxelBasicEnemyRasterizer.HI_W, VoxelBasicEnemyRasterizer.HI_H)
    private val eliteScratchSrcRect = Rect(0, 0, VoxelEliteEnemyRasterizer.SCRATCH_W, VoxelEliteEnemyRasterizer.SCRATCH_H)
    private val eliteHiSrcRect = Rect(0, 0, VoxelEliteEnemyRasterizer.HI_W, VoxelEliteEnemyRasterizer.HI_H)
    private val vorakScratchSrcRect = Rect(0, 0, VoxelVorakRasterizer.SCRATCH_W, VoxelVorakRasterizer.SCRATCH_H)
    private val vorakHiSrcRect = Rect(0, 0, VoxelVorakRasterizer.HI_W, VoxelVorakRasterizer.HI_H)
    private val dstRectF = RectF()
    private val shadowRectF = RectF()
    private val glowSrcRect = Rect(0, 0, GLOW_MASK_SIZE, GLOW_MASK_SIZE)
    private val glowDstRect = RectF()
    private val glowPaint by lazy {
        Paint().apply {
            isAntiAlias = false
            isFilterBitmap = true
            isDither = false
        }
    }
    private val glowColorFilterCache = HashMap<Int, LightingColorFilter>(8)
    private val glowMaskBitmap: Bitmap by lazy { createRadialGlowMaskBitmap() }
    private val blockBitmapPaint by lazy {
        Paint().apply {
            isAntiAlias = false
            isFilterBitmap = false
            isDither = false
        }
    }
    private val dragonBitmapPaint by lazy {
        Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
            isDither = false
        }
    }
    private val fillPaint by lazy {
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.FILL
        }
    }
    private val strokePaint by lazy {
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
        }
    }
    private val skyPaint by lazy { Paint().apply { style = Paint.Style.FILL } }
    private var cachedSkyHeight = -1
    private var cachedSkyBiome: LevelBiome? = null
    private val lobbySkyPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyFloorPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyAuraPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyFloorGlowPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyHorizonPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyBeamPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyPadPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private var cachedLobbyW = -1
    private var cachedLobbyH = -1
    private var cachedLobbyCenterRatio = -1f
    private val workPath = Path()

    private var scratchDragonBitmap: Bitmap? = null
    private var hiDragonBitmap: Bitmap? = null
    private var ultraDragonBitmap: Bitmap? = null
    private var lastUploadedDragonScratchVer = -1L
    private var lastUploadedDragonHiVer = -1L
    private var lastUploadedDragonUltraVer = -1L

    private var poolUsageSeq = 0L

    private val enemyPoolBitmaps = arrayOfNulls<Bitmap>(ENEMY_POOL_SIZE)
    private val enemyPoolIsHi = BooleanArray(ENEMY_POOL_SIZE)
    private val enemyPoolKeys = LongArray(ENEMY_POOL_SIZE) { Long.MIN_VALUE }
    private val enemyPoolIds = IntArray(ENEMY_POOL_SIZE) { -1 }
    private val enemyPoolLastUsed = LongArray(ENEMY_POOL_SIZE)

    private val elitePoolBitmaps = arrayOfNulls<Bitmap>(ELITE_POOL_SIZE)
    private val elitePoolIsHi = BooleanArray(ELITE_POOL_SIZE)
    private val elitePoolKeys = LongArray(ELITE_POOL_SIZE) { Long.MIN_VALUE }
    private val elitePoolIds = IntArray(ELITE_POOL_SIZE) { -1 }
    private val elitePoolLastUsed = LongArray(ELITE_POOL_SIZE)

    private var vorakScratchBitmap: Bitmap? = null
    private var vorakHiBitmap: Bitmap? = null
    private var lastVorakFrameKey = Long.MIN_VALUE
    private var lastVorakHiRes = false

    private class TerrainChunkEntry(
        val bitmap: Bitmap,
        val gridSignature: Long
    )

    private val terrainChunkCache = LinkedHashMap<Int, TerrainChunkEntry>(MAX_TERRAIN_CHUNKS + 2, 0.75f, true)
    private var terrainChunkVisualKey: Long = Long.MIN_VALUE
    private var terrainChunkGridRev: Int = -1
    private var terrainChunkLevelId: String = ""
    private var terrainChunkPadLeft: Float = 0f
    private var terrainChunkPadTop: Float = 0f
    private val terrainChunkPaint by lazy {
        Paint().apply {
            isAntiAlias = false
            isFilterBitmap = false
            isDither = false
        }
    }

    companion object {
        private const val GLOW_MASK_SIZE = 64
        private const val ENEMY_POOL_SIZE = 20
        private const val ELITE_POOL_SIZE = 8
        private const val TERRAIN_CHUNK_COLS = 8
        private const val MAX_TERRAIN_CHUNKS = 6
        private val CLOUD_POSITIONS = floatArrayOf(22f, 134f, 250f, 358f)
        private val CLOUD_HEIGHTS = floatArrayOf(18f, 35f, 14f, 27f)
        private val CLOUD_WIDTHS = floatArrayOf(34f, 28f, 38f, 30f)

        private fun createRadialGlowMaskBitmap(): Bitmap {
            val size = GLOW_MASK_SIZE
            val pixels = IntArray(size * size)
            val half = (size - 1) * 0.5f
            for (y in 0 until size) {
                val dy = (y - half) / half
                for (x in 0 until size) {
                    val dx = (x - half) / half
                    val dist = kotlin.math.sqrt(dx * dx + dy * dy).coerceIn(0f, 1f)
                    val aFloat = when {
                        dist >= 1f -> 0f
                        dist <= 0.55f -> {
                            val t = dist / 0.55f
                            1f - t * (1f - 0.333f)
                        }
                        else -> {
                            val t = (dist - 0.55f) / 0.45f
                            0.333f * (1f - t) * (1f - t)
                        }
                    }
                    val alpha = (aFloat * 255f).roundToInt().coerceIn(0, 255)
                    pixels[y * size + x] = (alpha shl 24) or 0x00FFFFFF
                }
            }
            return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, size, 0, 0, size, size)
            }
        }
    }

    fun updateVirtualWidth(
        canvasWidth: Int,
        canvasHeight: Int,
        allocateBitmap: Boolean = true,
        targetVirtualHeight: Int = GameConstants.VIRTUAL_HEIGHT
    ) {
        if (canvasHeight <= 0 || canvasWidth <= 0) return
        val aspect = canvasWidth.toFloat() / canvasHeight.toFloat()
        val maxW = if (targetVirtualHeight > GameConstants.VIRTUAL_HEIGHT) 580 else GameConstants.MAX_VIRTUAL_WIDTH
        val minW = if (targetVirtualHeight < GameConstants.VIRTUAL_HEIGHT) 208 else GameConstants.MIN_VIRTUAL_WIDTH
        val desiredW = (targetVirtualHeight * aspect).roundToInt().coerceIn(minW, maxW)
        if (desiredW != virtualWidth || targetVirtualHeight != virtualHeight || (allocateBitmap && (bitmapA == null || bitmapB == null))) {
            virtualWidth = desiredW
            virtualHeight = targetVirtualHeight
            if (pixelBuffer.size != virtualWidth * virtualHeight) {
                pixelBuffer = IntArray(virtualWidth * virtualHeight)
            }
            if (allocateBitmap) {
                bitmapA = Bitmap.createBitmap(virtualWidth, virtualHeight, Bitmap.Config.ARGB_8888)
                bitmapB = Bitmap.createBitmap(virtualWidth, virtualHeight, Bitmap.Config.ARGB_8888)
                srcRect.set(0, 0, virtualWidth, virtualHeight)
            }
        }
    }

    fun warmUpPipeline(engine: GameEngine) {
        @Suppress("UNUSED_EXPRESSION")
        engine
        basicEnemyRasterizer.rasterizeHighRes(
            pose = com.dragonking.android.entities.enemies.basicenemy.BasicEnemyPose(),
            facingRight = true,
            hitFlashAmount = 0f
        )
        eliteEnemyRasterizer.rasterizeHighRes(
            pose = EliteEnemyPose(),
            facingRight = true,
            hitFlashAmount = 0f
        )
        runCatching { glowMaskBitmap }
    }

    fun releaseOffscreenResources() {
        internalCanvas = null
        internalRenderBitmap?.let { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        internalRenderBitmap = null
        taaHistoryCanvas = null
        taaHistoryBitmap?.let { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        taaHistoryBitmap = null
        clearTerrainChunkCache()
        cachedSkyHeight = -1
        cachedLobbyW = -1
        cachedLobbyH = -1
    }

    fun clearTerrainChunkCache() {
        for (entry in terrainChunkCache.values) {
            if (!entry.bitmap.isRecycled) entry.bitmap.recycle()
        }
        terrainChunkCache.clear()
        terrainChunkVisualKey = Long.MIN_VALUE
        terrainChunkGridRev = -1
        terrainChunkLevelId = ""
    }

    internal fun cachedTerrainChunkCount(): Int = terrainChunkCache.size

    internal fun cachedTerrainChunkSignature(chunkIdx: Int): Long? = terrainChunkCache[chunkIdx]?.gridSignature

    fun clearEnemyBitmapPool() {
        for (i in enemyPoolBitmaps.indices) {
            enemyPoolBitmaps[i]?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            enemyPoolBitmaps[i] = null
            enemyPoolKeys[i] = Long.MIN_VALUE
            enemyPoolIds[i] = -1
            enemyPoolLastUsed[i] = 0L
        }
        for (i in elitePoolBitmaps.indices) {
            elitePoolBitmaps[i]?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            elitePoolBitmaps[i] = null
            elitePoolKeys[i] = Long.MIN_VALUE
            elitePoolIds[i] = -1
            elitePoolLastUsed[i] = 0L
        }
    }

    fun clearCaches() {
        trimMemory(80)
    }

    fun trimMemory(level: Int) {
        dragonRasterizer.clearCaches()
        basicEnemyRasterizer.clearCaches()
        eliteEnemyRasterizer.clearCaches()
        vorakRasterizer.clearCaches()
        lastUploadedDragonScratchVer = -1L
        lastUploadedDragonHiVer = -1L
        lastUploadedDragonUltraVer = -1L
        lastVorakFrameKey = Long.MIN_VALUE

        if (level >= 10) {
            ultraDragonBitmap?.let { if (!it.isRecycled) it.recycle() }
            ultraDragonBitmap = null
            hiDragonBitmap?.let { if (!it.isRecycled) it.recycle() }
            hiDragonBitmap = null
            scratchDragonBitmap?.let { if (!it.isRecycled) it.recycle() }
            scratchDragonBitmap = null
            vorakHiBitmap?.let { if (!it.isRecycled) it.recycle() }
            vorakHiBitmap = null
            vorakScratchBitmap?.let { if (!it.isRecycled) it.recycle() }
            vorakScratchBitmap = null
            clearEnemyBitmapPool()
            releaseOffscreenResources()
            com.dragonking.android.entities.dragons.reddragon.RedDragonOffscreenPortraitRenderer.clearCache()
            MinecraftBlockTextures.releaseLowQualityCache()
            MinecraftBlockTextures.releaseUltraQualityCache()
        } else if (level >= 5) {
            ultraDragonBitmap?.let { if (!it.isRecycled) it.recycle() }
            ultraDragonBitmap = null
            vorakHiBitmap?.let { if (!it.isRecycled) it.recycle() }
            vorakHiBitmap = null
            clearEnemyBitmapPool()
            clearTerrainChunkCache()
            com.dragonking.android.entities.dragons.reddragon.RedDragonOffscreenPortraitRenderer.clearCache()
            taaHistoryCanvas = null
            taaHistoryBitmap?.let { if (!it.isRecycled) it.recycle() }
            taaHistoryBitmap = null
        }
    }

    private fun effectiveShadowTier(settings: GraphicsSettingsState): ShadowTier {
        if (!settings.shadowsEnabled) return ShadowTier.NONE
        return settings.advanced.shadowQuality
    }

    private fun prepareInternalTarget(
        targetCanvas: Canvas,
        targetWidth: Int,
        targetHeight: Int
    ): Pair<RenderResolutionSpec, Canvas?> {
        val currentSettings = graphicsSettings
        val requested = currentSettings.quality
        val texTier = currentSettings.advanced.textureQuality
        if (lastAppliedQuality != requested || lastTextureTier != texTier) {
            if (texTier != TextureQualityTier.LOW) {
                MinecraftBlockTextures.releaseLowQualityCache()
            }
            if (texTier != TextureQualityTier.ULTRA) {
                MinecraftBlockTextures.releaseUltraQualityCache()
            }
            cachedSkyHeight = -1
            cachedLobbyW = -1
            cachedLobbyH = -1
            lastAppliedQuality = requested
            lastTextureTier = texTier
        }
        if (currentSettings.advanced.antiAliasing != AntiAliasingMode.TAA) {
            taaHistoryBitmap?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            taaHistoryBitmap = null
        }

        val maxCanvasDim = minOf(
            targetCanvas.maximumBitmapWidth.takeIf { it > 0 } ?: RenderResolutionPlanner.DEFAULT_MAX_BITMAP_DIM,
            targetCanvas.maximumBitmapHeight.takeIf { it > 0 } ?: RenderResolutionPlanner.DEFAULT_MAX_BITMAP_DIM
        )
        val maxBufferPixels = RenderResolutionPlanner.maxBufferPixelsForHeap(Runtime.getRuntime().maxMemory())
        val dynScale = if (currentSettings.dynamicResolutionEnabled) dynamicResolutionScale else 1.0f
        var spec = RenderResolutionPlanner.plan(
            requestedQuality = requested,
            screenWidth = targetWidth,
            screenHeight = targetHeight,
            maxSupportedDimension = maxCanvasDim,
            maxBufferPixels = maxBufferPixels,
            dynamicScaleFactor = dynScale,
            wantsHdrSurface = currentSettings.effectiveUseHdrPipeline,
            supportsHdrSurface = supportsHdrSurface
        )

        val needsOffscreen = currentSettings.advanced.antiAliasing == AntiAliasingMode.TAA || spec.isHdrSurface
        if (!needsOffscreen) {
            if (internalRenderBitmap != null) {
                internalCanvas = null
                internalRenderBitmap?.let { bmp -> if (!bmp.isRecycled) bmp.recycle() }
                internalRenderBitmap = null
            }
            activeRenderSpec = spec
            return spec to null
        }

        val desiredConfig = if (spec.isHdrSurface && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Bitmap.Config.RGBA_F16
        } else {
            Bitmap.Config.ARGB_8888
        }

        val currentBmp = internalRenderBitmap
        if (currentBmp == null ||
            currentBmp.isRecycled ||
            currentBmp.width != spec.internalWidth ||
            currentBmp.height != spec.internalHeight ||
            currentBmp.config != desiredConfig
        ) {
            var newBmp: Bitmap? = null
            var candidateSpec = spec
            var candidateConfig = desiredConfig
            var attempts = 0
            while (newBmp == null && attempts < 8) {
                attempts++
                newBmp = try {
                    Bitmap.createBitmap(
                        candidateSpec.internalWidth,
                        candidateSpec.internalHeight,
                        candidateConfig
                    )
                } catch (_: OutOfMemoryError) {
                    if (candidateConfig != Bitmap.Config.ARGB_8888) {
                        candidateConfig = Bitmap.Config.ARGB_8888
                        candidateSpec = candidateSpec.copy(isHdrSurface = false)
                    } else {
                        val lower = candidateSpec.effectiveQuality.fallbackLower()
                        if (lower != null) {
                            candidateSpec = RenderResolutionPlanner.plan(
                                requestedQuality = lower,
                                screenWidth = targetWidth,
                                screenHeight = targetHeight,
                                maxSupportedDimension = maxCanvasDim,
                                maxBufferPixels = maxBufferPixels,
                                dynamicScaleFactor = dynScale,
                                wantsHdrSurface = false,
                                supportsHdrSurface = false
                            ).copy(requestedQuality = requested, isFallbackActive = true)
                        } else {
                            break
                        }
                    }
                    null
                } catch (_: IllegalArgumentException) {
                    if (candidateConfig != Bitmap.Config.ARGB_8888) {
                        candidateConfig = Bitmap.Config.ARGB_8888
                        candidateSpec = candidateSpec.copy(isHdrSurface = false)
                    } else {
                        val lower = candidateSpec.effectiveQuality.fallbackLower()
                        if (lower != null) {
                            candidateSpec = RenderResolutionPlanner.plan(
                                requestedQuality = lower,
                                screenWidth = targetWidth,
                                screenHeight = targetHeight,
                                maxSupportedDimension = maxCanvasDim,
                                maxBufferPixels = maxBufferPixels,
                                dynamicScaleFactor = dynScale,
                                wantsHdrSurface = false,
                                supportsHdrSurface = false
                            ).copy(requestedQuality = requested, isFallbackActive = true)
                        } else {
                            break
                        }
                    }
                    null
                }
            }

            if (newBmp != null) {
                val oldBmp = internalRenderBitmap
                internalRenderBitmap = newBmp
                internalCanvas = Canvas(newBmp)
                if (oldBmp != null && oldBmp !== newBmp && !oldBmp.isRecycled) {
                    oldBmp.recycle()
                }
                spec = candidateSpec
            } else {
                internalCanvas = null
            }
        }

        activeRenderSpec = spec
        return spec to internalCanvas
    }

    private fun presentInternalTarget(
        targetCanvas: Canvas,
        spec: RenderResolutionSpec,
        settings: GraphicsSettingsState
    ) {
        val bmp = internalRenderBitmap ?: return
        if (bmp.isRecycled) return
        if (spec.isLetterboxed) {
            targetCanvas.drawColor(Color.BLACK)
        }
        val adv = settings.advanced
        // Optional Temporal Anti-Aliasing (TAA) lightweight frame accumulation pass
        if (adv.antiAliasing == AntiAliasingMode.TAA) {
            val hist = taaHistoryBitmap
            if (hist != null && !hist.isRecycled && hist.width == bmp.width && hist.height == bmp.height) {
                internalCanvas?.drawBitmap(hist, 0f, 0f, taaBlendPaint)
            }
            val nextHist = taaHistoryBitmap
            if (nextHist == null || nextHist.isRecycled || nextHist.width != bmp.width || nextHist.height != bmp.height) {
                taaHistoryCanvas = null
                nextHist?.let { if (!it.isRecycled) it.recycle() }
                taaHistoryBitmap = runCatching {
                    Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                }.getOrNull()?.also { created ->
                    taaHistoryCanvas = Canvas(created)
                }
            }
            val histCanvas = taaHistoryCanvas
            val dstHist = taaHistoryBitmap
            if (dstHist != null && !dstHist.isRecycled && histCanvas != null) {
                presentSrcRect.set(0, 0, bmp.width, bmp.height)
                histCanvas.drawBitmap(bmp, presentSrcRect, presentSrcRect, null)
            }
        }

        presentSrcRect.set(0, 0, bmp.width, bmp.height)
        presentDstRect.set(
            spec.viewportLeft,
            spec.viewportTop,
            spec.viewportLeft + spec.viewportDrawWidth,
            spec.viewportTop + spec.viewportDrawHeight
        )
        presentPaint.isFilterBitmap = adv.antiAliasing != AntiAliasingMode.OFF ||
            adv.anisotropicFiltering != AnisotropicFilteringLevel.OFF
        presentPaint.colorFilter = when {
            settings.effectiveUseHdrPipeline -> hdrFilmicFilter
            adv.postProcessing.colorGrading == ColorGradingLevel.HIGH -> highContrastFilter
            else -> null
        }
        targetCanvas.drawBitmap(bmp, presentSrcRect, presentDstRect, presentPaint)
    }

    private fun applyProfilePaintConfig(settings: GraphicsSettingsState, directHardwareTarget: Boolean) {
        val adv = settings.advanced
        val aa = adv.antiAliasing
        val aniso = adv.anisotropicFiltering
        dragonBitmapPaint.isFilterBitmap = aa != AntiAliasingMode.OFF || aniso >= AnisotropicFilteringLevel.X2
        dragonBitmapPaint.isAntiAlias = aa == AntiAliasingMode.MSAA || aa == AntiAliasingMode.TAA || aa == AntiAliasingMode.FXAA
        dragonBitmapPaint.isDither = adv.lightingQuality >= LightingTier.HIGH
        blockBitmapPaint.isFilterBitmap = aniso >= AnisotropicFilteringLevel.X4
        blockBitmapPaint.isAntiAlias = aa >= AntiAliasingMode.MSAA
        skyPaint.isDither = adv.lightingQuality >= LightingTier.MEDIUM
        fillPaint.isAntiAlias = aa != AntiAliasingMode.OFF
        strokePaint.isAntiAlias = aa != AntiAliasingMode.OFF

        val sceneFilter = if (directHardwareTarget) {
            when {
                settings.effectiveUseHdrPipeline -> hdrFilmicFilter
                adv.postProcessing.colorGrading == ColorGradingLevel.HIGH -> highContrastFilter
                else -> null
            }
        } else {
            null
        }
        skyPaint.colorFilter = sceneFilter
        blockBitmapPaint.colorFilter = sceneFilter
        dragonBitmapPaint.colorFilter = sceneFilter
        fillPaint.colorFilter = sceneFilter
        strokePaint.colorFilter = sceneFilter
        lobbySkyPaint.colorFilter = sceneFilter
        lobbyFloorPaint.colorFilter = sceneFilter
        lobbyAuraPaint.colorFilter = sceneFilter
        lobbyFloorGlowPaint.colorFilter = sceneFilter
        lobbyHorizonPaint.colorFilter = sceneFilter
        lobbyBeamPaint.colorFilter = sceneFilter
        lobbyPadPaint.colorFilter = sceneFilter
    }

    // -------------------------------------------------------------------------
    // HIGH-RESOLUTION 2.5D MINECRAFT-STYLE HARDWARE CANVAS PIPELINE
    // -------------------------------------------------------------------------

    fun renderWorldBackground(engine: GameEngine, targetCanvas: Canvas, targetWidth: Int, targetHeight: Int) {
        renderInternal(engine, targetCanvas, targetWidth, targetHeight, includeDragon = false, includeForeground = false)
    }

    fun renderWorldForeground(engine: GameEngine, targetCanvas: Canvas, targetWidth: Int, targetHeight: Int) {
        if (targetWidth <= 0 || targetHeight <= 0) return
        val settings = graphicsSettings
        val adv = settings.advanced
        val spec = activeRenderSpec ?: RenderResolutionPlanner.plan(
            requestedQuality = settings.quality,
            screenWidth = targetWidth,
            screenHeight = targetHeight,
            dynamicScaleFactor = if (settings.dynamicResolutionEnabled) dynamicResolutionScale else 1.0f,
            wantsHdrSurface = settings.effectiveUseHdrPipeline,
            supportsHdrSurface = supportsHdrSurface
        )
        val letterboxHardware = spec.isLetterboxed
        val renderW: Int
        val renderH: Int
        if (letterboxHardware) {
            targetCanvas.save()
            targetCanvas.clipRect(
                spec.viewportLeft,
                spec.viewportTop,
                spec.viewportLeft + spec.viewportDrawWidth,
                spec.viewportTop + spec.viewportDrawHeight
            )
            targetCanvas.translate(spec.viewportLeft, spec.viewportTop)
            renderW = spec.viewportDrawWidth.roundToInt().coerceAtLeast(64)
            renderH = spec.viewportDrawHeight.roundToInt().coerceAtLeast(48)
        } else {
            renderW = targetWidth
            renderH = targetHeight
        }

        val targetVH = viewDistance.virtualHeight
        val scaleY = renderH.toFloat() / targetVH.toFloat()
        val scaleX = scaleY
        virtualHeight = targetVH
        virtualWidth = (renderW.toFloat() / scaleX).roundToInt().coerceAtLeast(GameConstants.MIN_VIRTUAL_WIDTH)

        applyProfilePaintConfig(settings, directHardwareTarget = true)

        val taaJitterX = if (adv.antiAliasing == AntiAliasingMode.TAA) {
            if ((taaFrameCounter and 1) == 0) 0.08f else -0.08f
        } else 0f
        val shakeX = if (engine.screenShakeTimer > 0f) {
            (((engine.animTime * 90f).toInt() % 3) - 1) * 0.9f
        } else 0f
        val camX = engine.renderCameraX + shakeX + taaJitterX
        val camY = engine.renderCameraY
        val biome = engine.currentLevel?.config?.biome ?: LevelBiome.EMERALD_FOOTHILLS

        drawWorldForegroundLayers(targetCanvas, engine, renderW, renderH, scaleX, scaleY, camX, camY, biome, settings)

        if (letterboxHardware) {
            targetCanvas.restore()
        }
    }

    fun render(engine: GameEngine, targetCanvas: Canvas, targetWidth: Int, targetHeight: Int) {
        renderInternal(engine, targetCanvas, targetWidth, targetHeight, includeDragon = true, includeForeground = true)
    }

    private fun renderInternal(
        engine: GameEngine,
        targetCanvas: Canvas,
        targetWidth: Int,
        targetHeight: Int,
        includeDragon: Boolean,
        includeForeground: Boolean
    ) {
        if (targetWidth <= 0 || targetHeight <= 0) return
        val settings = graphicsSettings
        val adv = settings.advanced
        val (spec, offscreenCanvas) = prepareInternalTarget(targetCanvas, targetWidth, targetHeight)
        val drawCanvas = offscreenCanvas ?: targetCanvas
        val letterboxHardware = offscreenCanvas == null && spec.isLetterboxed
        val renderW: Int
        val renderH: Int
        if (offscreenCanvas != null) {
            renderW = spec.internalWidth
            renderH = spec.internalHeight
        } else if (letterboxHardware) {
            targetCanvas.drawColor(Color.BLACK)
            targetCanvas.save()
            targetCanvas.clipRect(
                spec.viewportLeft,
                spec.viewportTop,
                spec.viewportLeft + spec.viewportDrawWidth,
                spec.viewportTop + spec.viewportDrawHeight
            )
            targetCanvas.translate(spec.viewportLeft, spec.viewportTop)
            renderW = spec.viewportDrawWidth.roundToInt().coerceAtLeast(64)
            renderH = spec.viewportDrawHeight.roundToInt().coerceAtLeast(48)
        } else {
            renderW = targetWidth
            renderH = targetHeight
        }

        // Honor Controls ViewDistance framing height directly; adv.viewDistance.lodMarginTiles controls LOD culling
        val targetVH = viewDistance.virtualHeight
        val scaleY = renderH.toFloat() / targetVH.toFloat()
        val scaleX = scaleY // Exact 1:1 square pixels, zero aspect stretching
        virtualHeight = targetVH
        virtualWidth = (renderW.toFloat() / scaleX).roundToInt().coerceAtLeast(GameConstants.MIN_VIRTUAL_WIDTH)

        val lighting = adv.lightingQuality
        val shadowTier = effectiveShadowTier(settings)
        val lodMargin = adv.viewDistance.lodMarginTiles
        applyProfilePaintConfig(settings, directHardwareTarget = (offscreenCanvas == null))

        taaFrameCounter++
        val taaJitterX = if (adv.antiAliasing == AntiAliasingMode.TAA) {
            if ((taaFrameCounter and 1) == 0) 0.08f else -0.08f
        } else 0f

        val shakeX = if (engine.screenShakeTimer > 0f) {
            (((engine.animTime * 90f).toInt() % 3) - 1) * 0.9f
        } else 0f
        val camX = engine.renderCameraX + shakeX + taaJitterX
        val camY = engine.renderCameraY
        val biome = engine.currentLevel?.config?.biome ?: LevelBiome.EMERALD_FOOTHILLS

        // 1. Sky Gradient + Stars + Sun + Atmospheric Shafts & Bloom
        drawSkyAndSun25D(drawCanvas, renderW, renderH, scaleX, scaleY, camX, engine.animTime, biome, settings)

        // 2. 2.5D Volumetric Clouds & Faceted Far/Mid Mountains (culled smoothly by Lighting + View Distance)
        if (lighting >= LightingTier.MEDIUM || adv.viewDistance >= RenderViewDistance.FAR) {
            drawClouds25D(drawCanvas, scaleX, scaleY, camX, engine.animTime, biome)
            val farLit = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_FAR_LIT
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_FAR_LIT
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_FAR_LIT
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_FAR_LIT
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_FAR_LIT
            }
            val farShade = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_FAR_SHADE
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_FAR_SHADE
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_FAR_SHADE
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_FAR_SHADE
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_FAR_SHADE
            }
            val farRimLit = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_FAR_RIM_LIT
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_FAR_RIM_LIT
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_FAR_RIM_LIT
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_FAR_RIM_LIT
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_FAR_SNOW_LIT
            }
            val farRimShade = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_FAR_RIM_SHADE
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_FAR_RIM_SHADE
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_FAR_RIM_SHADE
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_FAR_RIM_SHADE
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_FAR_SNOW_SHADE
            }
            drawMountains25D(
                canvas = drawCanvas,
                scaleX = scaleX,
                scaleY = scaleY,
                scrollX = camX * 0.16f,
                baseY = 152f - camY * 0.08f,
                period = 96f,
                baseHeight = 58f,
                litColor = farLit,
                shadeColor = farShade,
                snowLit = farRimLit,
                snowShade = farRimShade,
                snowRatio = if (biome == LevelBiome.EMERALD_FOOTHILLS) 0.28f else 0.18f
            )

            // 3. Midground 2.5D Faceted Peaks (0.34x)
            drawMountains25D(
                canvas = drawCanvas,
                scaleX = scaleX,
                scaleY = scaleY,
                scrollX = camX * 0.34f,
                baseY = 168f - camY * 0.14f,
                period = 72f,
                baseHeight = 42f,
                litColor = when (biome) {
                    LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_MID_LIT
                    LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_MID_LIT
                    LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_MID_LIT
                    LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_MID_LIT
                    LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_MID_LIT
                },
                shadeColor = when (biome) {
                    LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_MID_SHADE
                    LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_MID_SHADE
                    LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_MID_SHADE
                    LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_MID_SHADE
                    LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_MID_SHADE
                },
                snowLit = when (biome) {
                    LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_MID_RIM
                    LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_MID_RIM
                    LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_MID_RIM
                    LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_MID_RIM
                    LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_MID_RIM
                },
                snowShade = when (biome) {
                    LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_MID_SHADE
                    LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_MID_SHADE
                    LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_MID_SHADE
                    LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_MID_SHADE
                    LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_MID_SHADE
                },
                snowRatio = 0.08f
            )
        }

        // 4. Rolling Foreground Hills & 2.5D Biome Landmarks
        drawHillsAndTrees25D(drawCanvas, scaleX, scaleY, camX * 0.60f, camY * 0.18f, biome, lighting)

        // 4b. Depth of Field & Environmental Fog Veil over distant background only (never obscures foreground!)
        drawBackgroundFogAndDof25D(drawCanvas, renderW, renderH, scaleY, biome, adv)

        // 5. Ambient World Glows & Glide Zone Shimmer behind Tiles
        if (lighting >= LightingTier.MEDIUM || adv.postProcessing.bloom != BloomLevel.OFF) {
            drawWorldGlows25D(drawCanvas, engine, scaleX, scaleY, camX, camY, settings)
        }
        drawGlideZones25D(drawCanvas, engine, scaleX, scaleY, camX, camY)

        // 6. 2.5D Extruded Minecraft World Blocks (Texture Tier + Aniso Bevel + Ambient Occlusion + Reflections)
        drawTiles25D(drawCanvas, engine, renderW, renderH, scaleX, scaleY, camX, camY, biome, settings, shadowTier, lodMargin)
        drawGroundCracks25D(drawCanvas, engine, scaleX, scaleY, camX, camY)

        // 6b. Rail-Guided Moving Platforms, Collapsing Bridges, Destructibles, Switches, Locked Gates & Torture Traps
        drawMovingPlatforms25D(drawCanvas, engine, scaleX, scaleY, camX, camY, shadowTier, adv.ambientOcclusion)
        drawCollapsingPlatforms25D(drawCanvas, engine, scaleX, scaleY, camX, camY, shadowTier)
        drawDestructibles25D(drawCanvas, engine, scaleX, scaleY, camX, camY, shadowTier)
        drawSwitches25D(drawCanvas, engine, scaleX, scaleY, camX, camY)
        drawLockedGates25D(drawCanvas, engine, scaleX, scaleY, camX, camY)
        drawTrapMechanisms25D(drawCanvas, engine, scaleX, scaleY, camX, camY)
        drawCrucibleMechanics25D(drawCanvas, engine, scaleX, scaleY, camX, camY)

        // 7a. 2.5D Silver & Golden Gate Back Jambs + Luminous Portal Curtains
        drawGatesBack25D(drawCanvas, engine, scaleX, scaleY, camX, camY)

        // 7b. Dynamic Dungeon Hazards (Swinging Pendulums & Falling Rocks)
        drawSwingingHazards25D(drawCanvas, engine, scaleX, scaleY, camX, camY)
        drawFallingRocks25D(drawCanvas, engine, scaleX, scaleY, camX, camY)

        // 8. 3D Articulated Basic Enemy Warriors, Red-Black Elite Enemies & VORAK Boss
        drawBasicEnemies25D(drawCanvas, engine, scaleX, scaleY, camX, camY, adv.textureQuality, shadowTier)
        drawEliteEnemies25D(drawCanvas, engine, scaleX, scaleY, camX, camY, adv.textureQuality, shadowTier)
        drawVorakBoss25D(drawCanvas, engine, scaleX, scaleY, camX, camY, adv.textureQuality, shadowTier)

        if (includeDragon) {
            // 9. Articulated 3D Red Dragon (legacy software/canvas compatibility path)
            drawDragonKing25D(drawCanvas, engine, scaleX, scaleY, camX, camY, settings, shadowTier)
        }

        if (includeForeground) {
            drawWorldForegroundLayers(drawCanvas, engine, renderW, renderH, scaleX, scaleY, camX, camY, biome, settings)
        }

        if (offscreenCanvas != null) {
            presentInternalTarget(targetCanvas, spec, settings)
        } else if (letterboxHardware) {
            targetCanvas.restore()
        }
    }

    private fun drawWorldForegroundLayers(
        drawCanvas: Canvas,
        engine: GameEngine,
        renderW: Int,
        renderH: Int,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        biome: LevelBiome,
        settings: GraphicsSettingsState
    ) {
        val adv = settings.advanced
        // 9b. 2.5D Silver & Golden Gate Foreground Jambs + Overhead Arch Crowns
        drawGatesFront25D(drawCanvas, engine, scaleX, scaleY, camX, camY)

        // 9c. Translucent Abyssal Water Basins, Tides & Air Pockets
        drawWaterZones25D(drawCanvas, engine, scaleX, scaleY, camX, camY)

        // 10. Glowing Fire Cubes, Debris Fragments, Wind Gusts, Weather & Atmospheric Particles
        drawDebrisFragments25D(drawCanvas, engine, scaleX, scaleY, camX, camY)
        drawParticles25D(drawCanvas, engine, scaleX, scaleY, camX, camY, settings)
        drawWindAndAtmosphere25D(drawCanvas, engine, renderW, renderH, scaleX, scaleY, camX, camY, adv)
        drawEnvironmentalWeather25D(drawCanvas, renderW, renderH, scaleX, scaleY, camX, engine.animTime, biome, adv)
    }

    fun renderLobbyStageOnly(
        engine: GameEngine,
        targetCanvas: Canvas,
        targetWidth: Int,
        targetHeight: Int,
        stageCenterXRatio: Float = 0.5f,
        cosmeticAuraId: String? = null
    ) {
        renderLobbyInternal(
            engine = engine,
            targetCanvas = targetCanvas,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            dragonYawRad = null,
            stageCenterXRatio = stageCenterXRatio,
            cosmeticAuraId = cosmeticAuraId,
            includeDragon = false
        )
    }

    fun renderLobby(
        engine: GameEngine,
        targetCanvas: Canvas,
        targetWidth: Int,
        targetHeight: Int,
        dragonYawRad: Float? = null,
        stageCenterXRatio: Float = 0.5f,
        cosmeticAuraId: String? = null
    ) {
        renderLobbyInternal(
            engine = engine,
            targetCanvas = targetCanvas,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            dragonYawRad = dragonYawRad,
            stageCenterXRatio = stageCenterXRatio,
            cosmeticAuraId = cosmeticAuraId,
            includeDragon = true
        )
    }

    private fun renderLobbyInternal(
        engine: GameEngine,
        targetCanvas: Canvas,
        targetWidth: Int,
        targetHeight: Int,
        dragonYawRad: Float? = null,
        stageCenterXRatio: Float = 0.5f,
        cosmeticAuraId: String? = null,
        includeDragon: Boolean = true
    ) {
        if (targetWidth <= 0 || targetHeight <= 0) return
        val settings = graphicsSettings
        val (spec, offscreenCanvas) = prepareInternalTarget(targetCanvas, targetWidth, targetHeight)
        val drawCanvas = offscreenCanvas ?: targetCanvas
        val letterboxHardware = offscreenCanvas == null && spec.isLetterboxed
        val renderW: Int
        val renderH: Int
        if (offscreenCanvas != null) {
            renderW = spec.internalWidth
            renderH = spec.internalHeight
        } else if (letterboxHardware) {
            targetCanvas.drawColor(Color.BLACK)
            targetCanvas.save()
            targetCanvas.clipRect(
                spec.viewportLeft,
                spec.viewportTop,
                spec.viewportLeft + spec.viewportDrawWidth,
                spec.viewportTop + spec.viewportDrawHeight
            )
            targetCanvas.translate(spec.viewportLeft, spec.viewportTop)
            renderW = spec.viewportDrawWidth.roundToInt().coerceAtLeast(64)
            renderH = spec.viewportDrawHeight.roundToInt().coerceAtLeast(48)
        } else {
            renderW = targetWidth
            renderH = targetHeight
        }

        val lobbyVH = GameConstants.VIRTUAL_HEIGHT
        val scaleY = renderH.toFloat() / lobbyVH.toFloat()
        val scaleX = scaleY
        virtualHeight = lobbyVH
        virtualWidth = (renderW.toFloat() / scaleX).roundToInt().coerceAtLeast(GameConstants.MIN_VIRTUAL_WIDTH)

        applyProfilePaintConfig(settings, directHardwareTarget = (offscreenCanvas == null))

        val clampedRatio = stageCenterXRatio.coerceIn(0.15f, 0.85f)
        val centerX = (renderW.toFloat() / scaleX) * clampedRatio
        val daisTopY = 148f

        // 1. Twilight-to-Warm-Horizon Stage Backdrop & Perspective Floor
        drawSmoothLobbyStage25D(
            canvas = drawCanvas,
            targetW = renderW,
            targetH = renderH,
            scaleX = scaleX,
            scaleY = scaleY,
            centerRatio = clampedRatio,
            centerX = centerX,
            daisTopY = daisTopY,
            animTime = engine.animTime,
            settings = settings
        )

        if (!includeDragon && cosmeticAuraId == "cosmetic_ember_aura" && settings.advanced.lightingQuality >= LightingTier.MEDIUM) {
            val cx = centerX * scaleX
            val auraCy = (daisTopY - 54f) * scaleY
            val pulse = 0.92f + 0.08f * sin(engine.animTime * 4.0f)
            drawSoftGlow25D(drawCanvas, cx, auraCy, 66f * scaleX * pulse, PixelPalette.FIRE_ORANGE, 120)
            drawSoftGlow25D(drawCanvas, cx, auraCy, 42f * scaleX * pulse, PixelPalette.FIRE_YELLOW, 105)
        }

        if (includeDragon) {
            // 2. Legacy resolution-tiered 3D Red Dragon (test compatibility path)
            drawLobbyDragon25D(
                canvas = drawCanvas,
                engine = engine,
                scaleX = scaleX,
                scaleY = scaleY,
                centerX = centerX,
                daisTopY = daisTopY,
                dragonYawRad = dragonYawRad,
                cosmeticAuraId = cosmeticAuraId,
                settings = settings
            )
        }

        if (offscreenCanvas != null) {
            presentInternalTarget(targetCanvas, spec, settings)
        } else if (letterboxHardware) {
            targetCanvas.restore()
        }
    }

    private fun drawSkyAndSun25D(
        canvas: Canvas,
        targetW: Int,
        targetH: Int,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        animTime: Float,
        biome: LevelBiome,
        settings: GraphicsSettingsState
    ) {
        val adv = settings.advanced
        val lighting = adv.lightingQuality
        val skyBands = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_SKY_BANDS
            LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_SKY_BANDS
            LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_SKY_BANDS
            LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_SKY_BANDS
            LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.SKY_BANDS
        }
        if (cachedSkyHeight != targetH || cachedSkyBiome != biome) {
            cachedSkyHeight = targetH
            cachedSkyBiome = biome
            skyPaint.shader = LinearGradient(
                0f, 0f, 0f, targetH.toFloat(),
                skyBands,
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, targetW.toFloat(), targetH.toFloat(), skyPaint)

        // Crisp twinkling block stars / rising ash embers in upper sky (HIGH / ULTRA lighting)
        if (lighting >= LightingTier.HIGH) {
            val starCount = if (lighting == LightingTier.ULTRA) 28 else 18
            val starScroll = camX * 0.03f
            for (i in 0 until starCount) {
                val sx = (((i * 47f + 19f - starScroll) % virtualWidth + virtualWidth) % virtualWidth) * scaleX
                val sy = ((i * 23 + 7) % 58) * scaleY
                val twinkle = sin(animTime * 2.5f + i * 1.7f)
                if (twinkle > 0.05f) {
                    val alpha = ((twinkle * 0.85f + 0.15f) * 220f).toInt().coerceIn(30, 235)
                    val tint = when {
                        biome == LevelBiome.OBSIDIAN_CRAGS && i % 3 == 0 -> PixelPalette.OBSIDIAN_SUN_INNER
                        biome == LevelBiome.FORSAKEN_CITADEL && i % 3 == 0 -> PixelPalette.CITADEL_MOON_INNER
                        biome == LevelBiome.SHATTERED_ABYSS && i % 2 == 0 -> PixelPalette.ABYSS_ECLIPSE_RIM
                        biome == LevelBiome.CINDERHEART_CRUCIBLE && i % 2 == 0 -> PixelPalette.CRUCIBLE_CORE_INNER
                        else -> PixelPalette.CLOUD_HIGHLIGHT
                    }
                    fillPaint.color = (alpha shl 24) or (tint and 0x00FFFFFF)
                    val sz = (if (twinkle > 0.65f) 1.3f else 0.9f) * scaleX
                    canvas.drawRect(sx - sz * 0.5f, sy - sz * 0.5f, sx + sz * 0.5f, sy + sz * 0.5f, fillPaint)
                }
            }
        }

        // Minecraft-style glowing square Sun / Pale Moon / Crimson Blood-Eclipse / Volcanic Forge Core
        val sunCx = (virtualWidth - 64f - ((camX * 0.04f) % 36f)) * scaleX
        val sunCy = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> 40f
            LevelBiome.FORSAKEN_CITADEL -> 30f
            LevelBiome.SHATTERED_ABYSS -> 34f
            LevelBiome.CINDERHEART_CRUCIBLE -> 38f
            LevelBiome.EMERALD_FOOTHILLS -> 32f
        } * scaleY
        val sunRadius = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> 13f
            LevelBiome.FORSAKEN_CITADEL -> 12f
            LevelBiome.SHATTERED_ABYSS -> 14f
            LevelBiome.CINDERHEART_CRUCIBLE -> 15f
            LevelBiome.EMERALD_FOOTHILLS -> 11f
        } * scaleX

        val halo = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_SUN_HALO
            LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MOON_HALO
            LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_ECLIPSE_HALO
            LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_CORE_HALO
            LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.SUN_HALO
        }
        val inner = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_SUN_INNER
            LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MOON_INNER
            LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_ECLIPSE_RIM
            LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_CORE_INNER
            LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.SUN_INNER
        }
        val core = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_SUN_CORE
            LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MOON_CORE
            LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_ECLIPSE_CORE
            LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_CORE_CENTER
            LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.SUN_CORE
        }

        val bloomBoost = when (adv.postProcessing.bloom) {
            BloomLevel.OFF -> 0.5f
            BloomLevel.LOW -> 1.0f
            BloomLevel.HIGH -> 1.32f
        }
        val hdrBoost = if (settings.effectiveUseHdrPipeline) 1.25f else 1.0f

        when (lighting) {
            LightingTier.LOW -> Unit
            LightingTier.MEDIUM -> {
                if (adv.postProcessing.bloom != BloomLevel.OFF) {
                    drawSoftGlow25D(canvas, sunCx, sunCy, sunRadius * 2.5f * bloomBoost, halo, (80 * hdrBoost).toInt().coerceAtMost(175))
                }
            }
            LightingTier.HIGH -> {
                drawSoftGlow25D(canvas, sunCx, sunCy, sunRadius * 3.6f * bloomBoost, halo, (105 * hdrBoost).toInt().coerceAtMost(195))
                drawSoftGlow25D(canvas, sunCx, sunCy, sunRadius * 2.0f * bloomBoost, inner, (125 * hdrBoost).toInt().coerceAtMost(215))
            }
            LightingTier.ULTRA -> {
                drawSoftGlow25D(canvas, sunCx, sunCy, sunRadius * 4.5f * bloomBoost, halo, (125 * hdrBoost).toInt().coerceAtMost(215))
                drawSoftGlow25D(canvas, sunCx, sunCy, sunRadius * 2.5f * bloomBoost, inner, (145 * hdrBoost).toInt().coerceAtMost(230))
                drawSoftGlow25D(canvas, sunCx, sunCy, sunRadius * 1.45f, if (biome == LevelBiome.SHATTERED_ABYSS) inner else core, 150)
            }
        }

        // Subtle atmospheric light shafts when Atmospheric Effects are enabled
        if (adv.environmentalEffects.atmosphericEffects != EffectQualityTier.OFF &&
            biome != LevelBiome.OBSIDIAN_CRAGS &&
            biome != LevelBiome.SHATTERED_ABYSS &&
            biome != LevelBiome.CINDERHEART_CRUCIBLE
        ) {
            val rayAlpha = if (adv.environmentalEffects.atmosphericEffects == EffectQualityTier.HIGH) 24 else 12
            fillPaint.color = (rayAlpha shl 24) or (core and 0x00FFFFFF)
            workPath.reset()
            workPath.moveTo(sunCx - sunRadius * 0.4f, sunCy)
            workPath.lineTo(sunCx + sunRadius * 0.6f, sunCy)
            workPath.lineTo(sunCx - 48f * scaleX, targetH * 0.65f)
            workPath.lineTo(sunCx - 92f * scaleX, targetH * 0.65f)
            workPath.close()
            canvas.drawPath(workPath, fillPaint)
        }

        // Outer sun/moon/eclipse halo square + inner bright square + core
        fillPaint.color = halo
        canvas.drawRect(sunCx - sunRadius, sunCy - sunRadius, sunCx + sunRadius, sunCy + sunRadius, fillPaint)
        fillPaint.color = inner
        val innerR = sunRadius * 0.78f
        canvas.drawRect(sunCx - innerR, sunCy - innerR, sunCx + innerR, sunCy + innerR, fillPaint)
        fillPaint.color = core
        val coreR = if (biome == LevelBiome.SHATTERED_ABYSS) sunRadius * 0.64f else sunRadius * 0.52f
        canvas.drawRect(sunCx - coreR, sunCy - coreR, sunCx + coreR, sunCy + coreR, fillPaint)
    }

    private fun drawBackgroundFogAndDof25D(
        canvas: Canvas,
        renderW: Int,
        renderH: Int,
        scaleY: Float,
        biome: LevelBiome,
        adv: AdvancedGraphicsSettings
    ) {
        val fog = adv.environmentalEffects.fogQuality
        val dof = adv.postProcessing.depthOfField
        if (fog == EffectQualityTier.OFF && !dof) return
        val fogColor = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> 0x002C1824
            LevelBiome.FORSAKEN_CITADEL -> 0x00253147
            LevelBiome.SHATTERED_ABYSS -> 0x001E0A16
            LevelBiome.CINDERHEART_CRUCIBLE -> 0x002B0D0C
            LevelBiome.EMERALD_FOOTHILLS -> 0x00C6E4FF
        }
        val baseAlpha = when {
            fog == EffectQualityTier.HIGH && dof -> 68
            fog == EffectQualityTier.HIGH || dof -> 48
            else -> 28
        }
        val horizonTop = renderH * 0.34f
        val horizonBot = renderH * 0.86f
        fillPaint.color = (baseAlpha shl 24) or fogColor
        canvas.drawRect(0f, horizonTop, renderW.toFloat(), horizonBot, fillPaint)
        if (fog == EffectQualityTier.HIGH) {
            val lowColor = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> 0x003D1A12
                LevelBiome.FORSAKEN_CITADEL -> 0x001B2336
                LevelBiome.SHATTERED_ABYSS -> 0x002B0B17
                LevelBiome.CINDERHEART_CRUCIBLE -> 0x0047140E
                LevelBiome.EMERALD_FOOTHILLS -> 0x00A7D4F5
            }
            fillPaint.color = ((baseAlpha + 22) shl 24) or lowColor
            canvas.drawRect(0f, renderH - 28f * scaleY, renderW.toFloat(), renderH.toFloat(), fillPaint)
        }
    }

    private fun drawClouds25D(
        canvas: Canvas,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        animTime: Float,
        biome: LevelBiome
    ) {
        val cLight = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_CLOUD_LIGHT
            LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_CLOUD_LIGHT
            LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_CLOUD_LIGHT
            LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_CLOUD_LIGHT
            LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.CLOUD_LIGHT
        }
        val cTop = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_CLOUD_TOP
            LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_CLOUD_TOP
            LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_CLOUD_TOP
            LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_CLOUD_TOP
            LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.CLOUD_HIGHLIGHT
        }
        val cMid = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_CLOUD_MID
            LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_CLOUD_MID
            LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_CLOUD_MID
            LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_CLOUD_MID
            LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.CLOUD_MID
        }
        val cShadow = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_CLOUD_SHADOW
            LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_CLOUD_SHADOW
            LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_CLOUD_SHADOW
            LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_CLOUD_SHADOW
            LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.CLOUD_SHADOW
        }

        val drift = animTime * 5f
        val scroll = camX * 0.11f + drift
        val span = virtualWidth + 110f
        val positions = CLOUD_POSITIONS
        val heights = CLOUD_HEIGHTS
        val widths = CLOUD_WIDTHS

        val ex = 3.2f * scaleX
        val ey = -2.4f * scaleY

        for (i in positions.indices) {
            val vx = (((positions[i] - scroll) % span + span) % span) - 42f
            val vy = heights[i]
            val bw = widths[i] * scaleX
            val bh = 7.5f * scaleY
            val sx = vx * scaleX
            val sy = vy * scaleY

            // Upper crown block (stepped 2.5D Minecraft cloud silhouette)
            val cw = bw * 0.56f
            val ch = 4.6f * scaleY
            val cx = sx + bw * 0.22f
            val cy = sy - ch + 0.5f

            drawExtrudedBox25D(
                canvas = canvas,
                x = sx, y = sy, w = bw, h = bh,
                dx = ex, dy = ey,
                frontColor = cLight,
                topColor = cTop,
                sideColor = cMid
            )
            // Soft cloud underside shadow strip
            fillPaint.color = cShadow
            canvas.drawRect(sx, sy + bh - 2.2f * scaleY, sx + bw, sy + bh, fillPaint)

            drawExtrudedBox25D(
                canvas = canvas,
                x = cx, y = cy, w = cw, h = ch,
                dx = ex, dy = ey,
                frontColor = cLight,
                topColor = cTop,
                sideColor = cMid
            )
        }
    }

    private fun drawMountains25D(
        canvas: Canvas,
        scaleX: Float,
        scaleY: Float,
        scrollX: Float,
        baseY: Float,
        period: Float,
        baseHeight: Float,
        litColor: Int,
        shadeColor: Int,
        snowLit: Int,
        snowShade: Int,
        snowRatio: Float
    ) {
        val half = period * 0.5f
        val startIdx = kotlin.math.floor(scrollX / period).toInt() - 1
        val endIdx = kotlin.math.ceil((scrollX + virtualWidth) / period).toInt() + 1

        for (peakIdx in startIdx..endIdx) {
            val worldCenter = peakIdx * period + half
            val peakVar = (((peakIdx * 37) and 0x7) * 3f) - 8f
            val peakH = (baseHeight + peakVar).coerceAtLeast(22f)
            val cx = (worldCenter - scrollX) * scaleX
            val leftX = (worldCenter - half - scrollX) * scaleX
            val rightX = (worldCenter + half - scrollX) * scaleX
            val topY = (baseY - peakH).coerceAtLeast(16f) * scaleY
            val botY = baseY * scaleY
            val ridgeShift = (((peakIdx * 17) and 3) - 1.5f) * 3.5f * scaleX
            val apexX = cx + ridgeShift

            // Lit left slope facet
            workPath.reset()
            workPath.moveTo(leftX, botY)
            workPath.lineTo(apexX, topY)
            workPath.lineTo(cx, botY)
            workPath.close()
            fillPaint.color = litColor
            canvas.drawPath(workPath, fillPaint)

            // Shaded right slope facet (strong 2.5D angular depth)
            workPath.reset()
            workPath.moveTo(apexX, topY)
            workPath.lineTo(rightX, botY)
            workPath.lineTo(cx, botY)
            workPath.close()
            fillPaint.color = shadeColor
            canvas.drawPath(workPath, fillPaint)

            // Snow cap facets
            if (snowRatio > 0f) {
                val snowY = topY + (botY - topY) * snowRatio
                val snowLeftX = apexX + (leftX - apexX) * snowRatio
                val snowMidX = apexX + (cx - apexX) * snowRatio
                val snowRightX = apexX + (rightX - apexX) * snowRatio

                workPath.reset()
                workPath.moveTo(snowLeftX, snowY)
                workPath.lineTo(apexX, topY)
                workPath.lineTo(snowMidX, snowY + 3f * scaleY)
                workPath.close()
                fillPaint.color = snowLit
                canvas.drawPath(workPath, fillPaint)

                workPath.reset()
                workPath.moveTo(apexX, topY)
                workPath.lineTo(snowRightX, snowY)
                workPath.lineTo(snowMidX, snowY + 3f * scaleY)
                workPath.close()
                fillPaint.color = snowShade
                canvas.drawPath(workPath, fillPaint)
            }
        }
    }

    private fun drawHillsAndTrees25D(
        canvas: Canvas,
        scaleX: Float,
        scaleY: Float,
        scrollX: Float,
        hillShiftY: Float = 0f,
        biome: LevelBiome = LevelBiome.EMERALD_FOOTHILLS,
        lighting: LightingTier = LightingTier.MEDIUM
    ) {
        val hillPeriod = 128f
        val startHill = kotlin.math.floor(scrollX / hillPeriod).toInt() - 1
        val endHill = kotlin.math.ceil((scrollX + virtualWidth) / hillPeriod).toInt() + 1

        // Smooth rolling hill contour
        workPath.reset()
        val firstScreenX = -16f * scaleX
        workPath.moveTo(firstScreenX, virtualHeight * scaleY)
        var vx = -16f
        while (vx <= virtualWidth + 20f) {
            val wx = vx + scrollX
            val hillIdx = kotlin.math.floor(wx / hillPeriod).toInt()
            val phase = ((wx % hillPeriod) + hillPeriod) % hillPeriod
            val norm = (phase - hillPeriod * 0.5f) / (hillPeriod * 0.5f)
            val amp = 18f + (Math.floorMod(hillIdx * 5, 3) * 4f)
            val topY = (166f - hillShiftY - (1f - norm * norm) * amp).coerceIn(96f, virtualHeight.toFloat())
            workPath.lineTo(vx * scaleX, topY * scaleY)
            vx += 8f
        }
        workPath.lineTo((virtualWidth + 20f) * scaleX, virtualHeight * scaleY)
        workPath.close()

        fillPaint.color = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_HILL_BODY
            LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_HILL_BODY
            LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_HILL_BODY
            LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_HILL_BODY
            LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.HILL_BODY
        }
        canvas.drawPath(workPath, fillPaint)

        // Bright sunlit / moonlit rim along top of rolling hills / crags
        strokePaint.color = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_HILL_HIGHLIGHT
            LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_HILL_HIGHLIGHT
            LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_HILL_HIGHLIGHT
            LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_HILL_HIGHLIGHT
            LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.HILL_HIGHLIGHT
        }
        strokePaint.strokeWidth = 2.4f * scaleY
        workPath.reset()
        var started = false
        vx = -16f
        while (vx <= virtualWidth + 20f) {
            val wx = vx + scrollX
            val hillIdx = kotlin.math.floor(wx / hillPeriod).toInt()
            val phase = ((wx % hillPeriod) + hillPeriod) % hillPeriod
            val norm = (phase - hillPeriod * 0.5f) / (hillPeriod * 0.5f)
            val amp = 18f + (Math.floorMod(hillIdx * 5, 3) * 4f)
            val topY = (166f - hillShiftY - (1f - norm * norm) * amp).coerceIn(96f, virtualHeight.toFloat())
            if (!started) {
                workPath.moveTo(vx * scaleX, topY * scaleY)
                started = true
            } else {
                workPath.lineTo(vx * scaleX, topY * scaleY)
            }
            vx += 8f
        }
        canvas.drawPath(workPath, strokePaint)

        // 2.5D Minecraft-style Landmarks
        if (lighting >= LightingTier.MEDIUM) {
            val treeStep = 68f
            val firstTree = (kotlin.math.floor((scrollX - 28f) / treeStep).toInt()) * treeStep
            val ex = 2.6f * scaleX
            val ey = -2.0f * scaleY
            var tx = firstTree
            while (tx < scrollX + virtualWidth + 28f) {
                val screenX = (tx - scrollX) * scaleX
                val idx = kotlin.math.floor(tx / treeStep).toInt()
                val cx = tx + 8f
                val hillIdx = kotlin.math.floor(cx / hillPeriod).toInt()
                val phase = ((cx % hillPeriod) + hillPeriod) % hillPeriod
                val norm = (phase - hillPeriod * 0.5f) / (hillPeriod * 0.5f)
                val amp = 18f + (Math.floorMod(hillIdx * 5, 3) * 4f)
                val hillTopY = (166f - hillShiftY - (1f - norm * norm) * amp).coerceIn(96f, virtualHeight.toFloat()) * scaleY

                when (biome) {
                    LevelBiome.OBSIDIAN_CRAGS -> {
                        drawBasaltSpire25D(canvas, screenX, hillTopY, Math.floorMod(idx, 3), scaleX, scaleY, ex, ey)
                    }
                    LevelBiome.FORSAKEN_CITADEL -> {
                        drawRuinedCitadelTower25D(canvas, screenX, hillTopY, Math.floorMod(idx, 3), scaleX, scaleY, ex, ey)
                    }
                    LevelBiome.SHATTERED_ABYSS -> {
                        drawBasaltSpire25D(canvas, screenX, hillTopY, Math.floorMod(idx + 1, 3), scaleX, scaleY, ex, ey)
                    }
                    LevelBiome.CINDERHEART_CRUCIBLE -> {
                        drawForgeChimney25D(canvas, screenX, hillTopY, Math.floorMod(idx, 3), scaleX, scaleY, ex, ey)
                    }
                    LevelBiome.EMERALD_FOOTHILLS -> {
                        when (Math.floorMod(idx, 4)) {
                            0, 3 -> drawBlockTreePine25D(canvas, screenX, hillTopY, scaleX, scaleY, ex, ey)
                            1 -> drawBlockTreeOak25D(canvas, screenX, hillTopY, scaleX, scaleY, ex, ey)
                            else -> drawBlockBush25D(canvas, screenX, hillTopY, scaleX, scaleY, ex, ey)
                        }
                    }
                }
                tx += treeStep
            }
        }
        @Suppress("UNUSED_VARIABLE")
        val unused = startHill + endHill
    }

    private fun drawRuinedCitadelTower25D(
        canvas: Canvas,
        baseX: Float,
        groundY: Float,
        variant: Int,
        scaleX: Float,
        scaleY: Float,
        ex: Float,
        ey: Float
    ) {
        val towerH = when (variant) {
            0 -> 26f
            1 -> 18f
            else -> 32f
        }
        val towerW = if (variant == 1) 14f else 11.5f
        drawExtrudedBox25D(
            canvas,
            baseX + 1.5f * scaleX, groundY - towerH * scaleY, towerW * scaleX, towerH * scaleY,
            ex, ey,
            PixelPalette.CITADEL_WALL_MID, PixelPalette.CITADEL_WALL_LIGHT, PixelPalette.CITADEL_WALL_DARK
        )
        // Broken crenellations / battlements on top
        drawExtrudedBox25D(
            canvas,
            baseX + 1.2f * scaleX, groundY - (towerH + 4.2f) * scaleY, 4.0f * scaleX, 4.2f * scaleY,
            ex * 0.8f, ey * 0.8f,
            PixelPalette.CITADEL_WALL_LIGHT, PixelPalette.CITADEL_HILL_HIGHLIGHT, PixelPalette.CITADEL_WALL_DARK
        )
        if (variant != 1) {
            drawExtrudedBox25D(
                canvas,
                baseX + (towerW - 2.6f) * scaleX, groundY - (towerH + 3.2f) * scaleY, 3.6f * scaleX, 3.2f * scaleY,
                ex * 0.8f, ey * 0.8f,
                PixelPalette.CITADEL_WALL_LIGHT, PixelPalette.CITADEL_HILL_HIGHLIGHT, PixelPalette.CITADEL_WALL_DARK
            )
            // Warm distant torchlight slit inside ruined turret
            fillPaint.color = PixelPalette.FIRE_ORANGE
            canvas.drawRect(
                baseX + 6.0f * scaleX,
                groundY - (towerH * 0.62f) * scaleY,
                baseX + 8.0f * scaleX,
                groundY - (towerH * 0.62f - 3.6f) * scaleY,
                fillPaint
            )
        }
    }

    private fun drawBasaltSpire25D(
        canvas: Canvas,
        baseX: Float,
        groundY: Float,
        variant: Int,
        scaleX: Float,
        scaleY: Float,
        ex: Float,
        ey: Float
    ) {
        val h1 = when (variant) {
            0 -> 20f
            1 -> 14f
            else -> 25f
        }
        drawExtrudedBox25D(
            canvas,
            baseX + 2.5f * scaleX, groundY - h1 * scaleY, 9.5f * scaleX, h1 * scaleY,
            ex, ey,
            PixelPalette.OBSIDIAN_BASALT_MID, PixelPalette.OBSIDIAN_BASALT_LIGHT, PixelPalette.OBSIDIAN_BASALT_DARK
        )
        drawExtrudedBox25D(
            canvas,
            baseX + 4.4f * scaleX, groundY - (h1 + 5.5f) * scaleY, 5.6f * scaleX, 5.5f * scaleY,
            ex * 0.75f, ey * 0.75f,
            PixelPalette.OBSIDIAN_BASALT_LIGHT, PixelPalette.OBSIDIAN_MTN_MID_RIM, PixelPalette.OBSIDIAN_BASALT_DARK
        )
        // Small ember fissure crystal on basalt spire
        if (variant != 1) {
            fillPaint.color = PixelPalette.ASH_RIM
            canvas.drawRect(
                baseX + 5.8f * scaleX,
                groundY - (h1 * 0.55f) * scaleY,
                baseX + 8.4f * scaleX,
                groundY - (h1 * 0.55f - 3.2f) * scaleY,
                fillPaint
            )
        }
    }

    private fun drawForgeChimney25D(
        canvas: Canvas,
        baseX: Float,
        groundY: Float,
        variant: Int,
        scaleX: Float,
        scaleY: Float,
        ex: Float,
        ey: Float
    ) {
        val towerH = when (variant) {
            0 -> 28f
            1 -> 20f
            else -> 34f
        }
        val towerW = if (variant == 1) 13f else 10.5f
        drawExtrudedBox25D(
            canvas,
            baseX + 1.8f * scaleX, groundY - towerH * scaleY, towerW * scaleX, towerH * scaleY,
            ex, ey,
            PixelPalette.CRUCIBLE_STONE_MID, PixelPalette.CRUCIBLE_STONE_HIGHLIGHT, PixelPalette.CRUCIBLE_STONE_DARK
        )
        // Heavy iron smelter collar near chimney crown
        drawExtrudedBox25D(
            canvas,
            baseX + 1.0f * scaleX, groundY - (towerH + 3.6f) * scaleY, (towerW + 1.6f) * scaleX, 3.6f * scaleY,
            ex * 0.85f, ey * 0.85f,
            PixelPalette.STEEL_DARK, PixelPalette.CRUCIBLE_HILL_HIGHLIGHT, PixelPalette.CRUCIBLE_MORTAR
        )
        // Glowing blast-furnace slit
        fillPaint.color = if (variant == 2) PixelPalette.CRUCIBLE_LAVA_CORE else PixelPalette.CRUCIBLE_EMBER_VEIN
        canvas.drawRect(
            baseX + 5.0f * scaleX,
            groundY - (towerH * 0.58f) * scaleY,
            baseX + (towerW - 1.5f) * scaleX,
            groundY - (towerH * 0.58f - 3.8f) * scaleY,
            fillPaint
        )
    }

    private fun drawBlockTreePine25D(
        canvas: Canvas,
        baseX: Float,
        groundY: Float,
        scaleX: Float,
        scaleY: Float,
        ex: Float,
        ey: Float
    ) {
        // Trunk block
        val trunkW = 4.2f * scaleX
        val trunkH = 9f * scaleY
        drawExtrudedBox25D(
            canvas,
            baseX + 5.8f * scaleX, groundY - trunkH, trunkW, trunkH,
            ex * 0.7f, ey * 0.7f,
            PixelPalette.TRUNK_LIGHT, PixelPalette.TRUNK_HIGHLIGHT, PixelPalette.TRUNK_DARK
        )
        // 3 stacked tapering 2.5D leaf cube tiers
        drawExtrudedBox25D(
            canvas,
            baseX + 1f * scaleX, groundY - 14.5f * scaleY, 14f * scaleX, 6f * scaleY,
            ex, ey,
            PixelPalette.LEAF_MID, PixelPalette.LEAF_LIGHT, PixelPalette.LEAF_DARK
        )
        drawExtrudedBox25D(
            canvas,
            baseX + 2.8f * scaleX, groundY - 19.5f * scaleY, 10.4f * scaleX, 5.5f * scaleY,
            ex, ey,
            PixelPalette.LEAF_LIGHT, PixelPalette.LEAF_HIGHLIGHT, PixelPalette.LEAF_MID
        )
        drawExtrudedBox25D(
            canvas,
            baseX + 5.2f * scaleX, groundY - 24f * scaleY, 5.6f * scaleX, 4.8f * scaleY,
            ex * 0.8f, ey * 0.8f,
            PixelPalette.LEAF_LIGHT, PixelPalette.LEAF_HIGHLIGHT, PixelPalette.LEAF_MID
        )
    }

    private fun drawBlockTreeOak25D(
        canvas: Canvas,
        baseX: Float,
        groundY: Float,
        scaleX: Float,
        scaleY: Float,
        ex: Float,
        ey: Float
    ) {
        val trunkW = 4.8f * scaleX
        val trunkH = 9.5f * scaleY
        drawExtrudedBox25D(
            canvas,
            baseX + 7.6f * scaleX, groundY - trunkH, trunkW, trunkH,
            ex * 0.7f, ey * 0.7f,
            PixelPalette.TRUNK_LIGHT, PixelPalette.TRUNK_HIGHLIGHT, PixelPalette.TRUNK_DARK
        )
        // Main cube canopy + upper crown block
        drawExtrudedBox25D(
            canvas,
            baseX + 1.5f * scaleX, groundY - 17.5f * scaleY, 17f * scaleX, 8.5f * scaleY,
            ex, ey,
            PixelPalette.LEAF_MID, PixelPalette.LEAF_LIGHT, PixelPalette.LEAF_DARK
        )
        drawExtrudedBox25D(
            canvas,
            baseX + 4.5f * scaleX, groundY - 22f * scaleY, 11f * scaleX, 5f * scaleY,
            ex, ey,
            PixelPalette.LEAF_LIGHT, PixelPalette.LEAF_HIGHLIGHT, PixelPalette.LEAF_MID
        )
    }

    private fun drawBlockBush25D(
        canvas: Canvas,
        baseX: Float,
        groundY: Float,
        scaleX: Float,
        scaleY: Float,
        ex: Float,
        ey: Float
    ) {
        drawExtrudedBox25D(
            canvas,
            baseX + 1f * scaleX, groundY - 6f * scaleY, 14f * scaleX, 6.2f * scaleY,
            ex * 0.75f, ey * 0.75f,
            PixelPalette.LEAF_MID, PixelPalette.LEAF_HIGHLIGHT, PixelPalette.LEAF_DARK
        )
    }

    private fun drawWorldGlows25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        settings: GraphicsSettingsState
    ) {
        val adv = settings.advanced
        val lighting = adv.lightingQuality
        val ts = GameConstants.TILE_SIZE
        val startCol = (camX / ts - 1f).toInt().coerceAtLeast(0)
        val endCol = ((camX + virtualWidth) / ts + 1f).toInt().coerceAtMost(engine.levelCols - 1)
        val bloomFactor = when (adv.postProcessing.bloom) {
            BloomLevel.OFF -> 0.35f
            BloomLevel.LOW -> 0.9f
            BloomLevel.HIGH -> 1.25f
        }
        val hdrBoost = if (settings.effectiveUseHdrPipeline) 1.22f else 1.0f
        val glowScale = when (lighting) {
            LightingTier.LOW -> if (adv.postProcessing.bloom == BloomLevel.OFF) 0f else 0.58f * bloomFactor
            LightingTier.MEDIUM -> 0.80f * bloomFactor
            LightingTier.HIGH -> 1.06f * bloomFactor
            LightingTier.ULTRA -> 1.28f * bloomFactor
        }
        val alphaBoost = when (lighting) {
            LightingTier.LOW -> if (adv.postProcessing.bloom == BloomLevel.OFF) 0f else 0.45f * hdrBoost
            LightingTier.MEDIUM -> 0.74f * hdrBoost
            LightingTier.HIGH -> 1.05f * hdrBoost
            LightingTier.ULTRA -> 1.25f * hdrBoost
        }
        if (glowScale <= 0f || alphaBoost <= 0f) return

        val startRow = (camY / ts - 2f).toInt().coerceAtLeast(0)
        val endRow = ((camY + virtualHeight) / ts + 2f).toInt().coerceAtMost(engine.levelRows - 1)

        for (r in startRow..endRow) {
            val cy = (r * ts + 8f - camY) * scaleY
            for (c in startCol..endCol) {
                val tile = engine.grid[r][c]
                val cx = (c * ts + 8f - camX) * scaleX
                when (tile) {
                    TileType.GEM -> {
                        val pulse = 0.78f + 0.22f * sin(engine.animTime * 4.5f + c * 0.9f)
                        drawSoftGlow25D(canvas, cx, cy - 1f * scaleY, 12f * scaleX * glowScale, PixelPalette.DRAGON_GOLD_LIGHT, (78 * pulse * alphaBoost).toInt().coerceIn(0, 175))
                    }
                    TileType.BRAZIER_ON -> {
                        val flicker = 0.8f + 0.2f * sin(engine.animTime * 16f + c)
                        drawSoftGlow25D(canvas, cx, cy - 5f * scaleY, 22f * scaleX * glowScale, PixelPalette.FIRE_ORANGE, (112 * flicker * alphaBoost).toInt().coerceIn(0, 210))
                    }
                    TileType.CHECKPOINT_ON -> {
                        val pulse = 0.76f + 0.24f * sin(engine.animTime * 4.2f + c)
                        drawSoftGlow25D(canvas, cx, cy - 6f * scaleY, 20f * scaleX * glowScale, PixelPalette.SHRINE_GLOW, (92 * pulse * alphaBoost).toInt().coerceIn(0, 185))
                    }
                    TileType.CRACKED_STONE -> {
                        val pulse = 0.65f + 0.35f * sin(engine.animTime * 4.0f + c)
                        drawSoftGlow25D(canvas, cx, cy, 11f * scaleX * glowScale, PixelPalette.CRACKED_FISSURE, (44 * pulse * alphaBoost).toInt().coerceIn(0, 110))
                    }
                    TileType.GOAL -> {
                        val pulse = 0.75f + 0.25f * sin(engine.animTime * 3.5f)
                        val goalColor = if (engine.isGoalLocked) PixelPalette.FIRE_RED else PixelPalette.DRAGON_GOLD_LIGHT
                        drawSoftGlow25D(canvas, cx, cy - 10f * scaleY, 30f * scaleX * glowScale, goalColor, (115 * pulse * alphaBoost).toInt().coerceIn(0, 215))
                    }
                    else -> {}
                }
            }
        }
    }

    private fun staticTileKeyBits(tile: TileType): Int {
        return when (tile) {
            TileType.GRASS_TOP,
            TileType.DIRT,
            TileType.STONE,
            TileType.MOSS_STONE,
            TileType.CRACKED_STONE,
            TileType.CRATE,
            TileType.SPIKE -> tile.ordinal + 1
            else -> 0
        }
    }

    private fun computeChunkStaticSignature(
        engine: GameEngine,
        c0: Int,
        c1: Int
    ): Long {
        // Sample the chunk columns plus 1 neighbor column on each side (for extrusion & corner AO adjacency)
        val scanMinC = (c0 - 1).coerceAtLeast(0)
        val scanMaxC = (c1 + 1).coerceAtMost(engine.levelCols - 1)
        var h = 1469598103934665603L
        val grid = engine.grid
        for (r in 0 until engine.levelRows) {
            val row = grid[r]
            for (c in scanMinC..scanMaxC) {
                h = (h xor staticTileKeyBits(row[c]).toLong()) * 1099511628211L
            }
        }
        return h
    }

    private fun blockBitmapFor(tile: TileType, biome: LevelBiome): Bitmap? {
        return when (tile) {
            TileType.GRASS_TOP -> when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> MinecraftBlockTextures.obsidianGrassTop
                LevelBiome.FORSAKEN_CITADEL -> MinecraftBlockTextures.citadelGrassTop
                LevelBiome.SHATTERED_ABYSS -> MinecraftBlockTextures.abyssGrassTop
                LevelBiome.CINDERHEART_CRUCIBLE -> MinecraftBlockTextures.crucibleGrassTop
                LevelBiome.EMERALD_FOOTHILLS -> MinecraftBlockTextures.grassTop
            }
            TileType.DIRT -> when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> MinecraftBlockTextures.obsidianDirt
                LevelBiome.FORSAKEN_CITADEL -> MinecraftBlockTextures.citadelDirt
                LevelBiome.SHATTERED_ABYSS -> MinecraftBlockTextures.abyssDirt
                LevelBiome.CINDERHEART_CRUCIBLE -> MinecraftBlockTextures.crucibleDirt
                LevelBiome.EMERALD_FOOTHILLS -> MinecraftBlockTextures.dirt
            }
            TileType.STONE -> when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> MinecraftBlockTextures.obsidianStone
                LevelBiome.FORSAKEN_CITADEL -> MinecraftBlockTextures.citadelStone
                LevelBiome.SHATTERED_ABYSS -> MinecraftBlockTextures.abyssStone
                LevelBiome.CINDERHEART_CRUCIBLE -> MinecraftBlockTextures.crucibleStone
                LevelBiome.EMERALD_FOOTHILLS -> MinecraftBlockTextures.stone
            }
            TileType.MOSS_STONE -> when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> MinecraftBlockTextures.obsidianEmberStone
                LevelBiome.FORSAKEN_CITADEL -> MinecraftBlockTextures.citadelMossStone
                LevelBiome.SHATTERED_ABYSS -> MinecraftBlockTextures.abyssVeinStone
                LevelBiome.CINDERHEART_CRUCIBLE -> MinecraftBlockTextures.crucibleEmberStone
                LevelBiome.EMERALD_FOOTHILLS -> MinecraftBlockTextures.mossStone
            }
            TileType.CRACKED_STONE -> MinecraftBlockTextures.crackedStone
            TileType.CRATE -> MinecraftBlockTextures.crate
            TileType.SPIKE -> MinecraftBlockTextures.spike
            TileType.BRAZIER_OFF -> MinecraftBlockTextures.brazierOff
            else -> null
        }
    }

    private fun renderStaticTileRange(
        canvas: Canvas,
        engine: GameEngine,
        startRow: Int,
        endRow: Int,
        startCol: Int,
        endCol: Int,
        offsetX: Float,
        offsetY: Float,
        scaleX: Float,
        scaleY: Float,
        biome: LevelBiome,
        texTier: TextureQualityTier,
        shadowTier: ShadowTier,
        aoLevel: AmbientOcclusionLevel,
        aniso: AnisotropicFilteringLevel,
        reflections: ReflectionQuality
    ) {
        val ts = GameConstants.TILE_SIZE
        val ex = 4.2f * scaleX
        val ey = -3.4f * scaleY
        val tileW = ts * scaleX
        val tileH = ts * scaleY

        fun isSolid(r: Int, c: Int): Boolean {
            if (r !in 0 until engine.levelRows || c !in 0 until engine.levelCols) return false
            return engine.grid[r][c].solid
        }

        // Pass 1: 2.5D Oblique Top & Right Extrusion Faces + Contact Drop Shadows
        for (r in startRow..endRow) {
            val sy = r * tileH + offsetY
            for (c in startCol..endCol) {
                val tile = engine.grid[r][c]
                if (!tile.solid) continue
                val faceColors = MinecraftBlockTextures.faceColorsFor(tile, biome) ?: continue
                val sx = c * tileW + offsetX

                if (shadowTier != ShadowTier.NONE && !isSolid(r + 1, c)) {
                    fillPaint.color = when (shadowTier) {
                        ShadowTier.NONE -> 0
                        ShadowTier.LOW -> 0x38140C1C
                        ShadowTier.MEDIUM -> 0x48140C1C
                        ShadowTier.HIGH -> 0x5C140C1C
                        ShadowTier.ULTRA -> 0x6E140C1C
                    }
                    val depthScale = when (shadowTier) {
                        ShadowTier.HIGH -> 3.4f
                        ShadowTier.ULTRA -> 4.1f
                        else -> 2.8f
                    }
                    canvas.drawRect(
                        sx + 1.5f * scaleX,
                        sy + tileH,
                        sx + tileW + ex * 0.55f,
                        sy + tileH + depthScale * scaleY,
                        fillPaint
                    )
                }

                if (!isSolid(r - 1, c)) {
                    drawParallelogramTop(canvas, sx, sy, tileW, ex, ey, faceColors.topLit, faceColors.topDetail)
                    if (aniso >= AnisotropicFilteringLevel.X8) {
                        strokePaint.color = 0x44FFFFFF
                        strokePaint.strokeWidth = 0.9f
                        canvas.drawLine(sx + 1f, sy, sx + tileW - 1f, sy, strokePaint)
                    }
                    if (reflections >= ReflectionQuality.LOW && (tile == TileType.STONE || tile == TileType.MOSS_STONE)) {
                        fillPaint.color = if (reflections == ReflectionQuality.HIGH) 0x38FFFFFF else 0x1EFFFFFF
                        canvas.drawRect(
                            sx + tileW * 0.14f,
                            sy - 0.8f * scaleY,
                            sx + tileW * 0.74f,
                            sy + 0.7f * scaleY,
                            fillPaint
                        )
                    }
                }

                if (!isSolid(r, c + 1)) {
                    drawParallelogramRight(canvas, sx + tileW, sy, tileH, ex, ey, faceColors.sideShade, faceColors.sideDeep)
                }
            }
        }

        // Pass 2: Static block front faces + corner/crevice Ambient Occlusion
        for (r in startRow..endRow) {
            val sy = r * tileH + offsetY
            for (c in startCol..endCol) {
                val tile = engine.grid[r][c]
                if (staticTileKeyBits(tile) == 0) continue
                val hiBmp = blockBitmapFor(tile, biome) ?: continue
                val drawBmp = when (texTier) {
                    TextureQualityTier.LOW -> MinecraftBlockTextures.lowQualityOf(hiBmp)
                    TextureQualityTier.MEDIUM, TextureQualityTier.HIGH -> hiBmp
                    TextureQualityTier.ULTRA -> MinecraftBlockTextures.ultraQualityOf(hiBmp)
                }
                val src = when (drawBmp.width) {
                    MinecraftBlockTextures.TEX_SIZE_LOW -> blockLowSrcRect
                    MinecraftBlockTextures.TEX_SIZE_ULTRA -> blockUltraSrcRect
                    else -> blockSrcRect
                }
                val sx = c * tileW + offsetX
                val pad = if (tile.solid) 0.5f else 0f
                dstRectF.set(sx - pad, sy - pad, sx + tileW + pad, sy + tileH + pad)
                canvas.drawBitmap(drawBmp, src, dstRectF, blockBitmapPaint)

                if (aoLevel != AmbientOcclusionLevel.OFF && tile.solid) {
                    val aoAlpha = if (aoLevel == AmbientOcclusionLevel.HIGH) 0x4A else 0x2C
                    fillPaint.color = (aoAlpha shl 24) or 0x100818
                    if (isSolid(r - 1, c - 1) && !isSolid(r - 1, c)) {
                        canvas.drawRect(sx, sy, sx + tileW * 0.28f, sy + tileH * 0.24f, fillPaint)
                    }
                    if (isSolid(r - 1, c + 1) && !isSolid(r - 1, c)) {
                        canvas.drawRect(sx + tileW * 0.72f, sy, sx + tileW, sy + tileH * 0.24f, fillPaint)
                    }
                    if (aoLevel == AmbientOcclusionLevel.HIGH && isSolid(r + 1, c - 1) && !isSolid(r, c - 1)) {
                        canvas.drawRect(sx, sy + tileH * 0.78f, sx + tileW * 0.22f, sy + tileH, fillPaint)
                    }
                }
            }
        }
    }

    private fun drawTiles25D(
        canvas: Canvas,
        engine: GameEngine,
        renderW: Int,
        renderH: Int,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        biome: LevelBiome,
        settings: GraphicsSettingsState,
        shadowTier: ShadowTier,
        lodMargin: Int
    ) {
        val adv = settings.advanced
        val texTier = adv.textureQuality
        val aoLevel = adv.ambientOcclusion
        val aniso = adv.anisotropicFiltering
        val reflections = adv.reflectionQuality
        val ts = GameConstants.TILE_SIZE
        val startRow = (camY / ts - lodMargin).toInt().coerceAtLeast(0)
        val endRow = ((camY + virtualHeight) / ts + lodMargin).toInt().coerceAtMost(engine.levelRows - 1)
        val startCol = (camX / ts - lodMargin).toInt().coerceAtLeast(0)
        val endCol = ((camX + virtualWidth) / ts + lodMargin).toInt().coerceAtMost(engine.levelCols - 1)
        if (startRow > endRow || startCol > endCol) return

        val tileW = ts * scaleX
        val tileH = ts * scaleY
        val levelId = engine.currentLevel?.config?.id ?: "sandbox-3d"
        val gridRev = engine.mapManager.combatManager.gridRevision

        var vk = 1469598103934665603L
        fun mixVk(v: Int) {
            vk = (vk xor v.toLong()) * 1099511628211L
        }
        mixVk(biome.ordinal)
        mixVk(texTier.ordinal)
        mixVk(shadowTier.ordinal)
        mixVk(aoLevel.ordinal)
        mixVk(aniso.ordinal)
        mixVk(reflections.ordinal)
        mixVk((scaleX * 1000f).roundToInt())
        mixVk((scaleY * 1000f).roundToInt())
        mixVk(engine.levelRows)
        mixVk(engine.levelCols)

        if (terrainChunkLevelId != levelId || terrainChunkVisualKey != vk) {
            clearTerrainChunkCache()
            terrainChunkLevelId = levelId
            terrainChunkVisualKey = vk
            terrainChunkGridRev = gridRev
        } else if (terrainChunkGridRev != gridRev) {
            terrainChunkGridRev = gridRev
        }

        val padLeft = kotlin.math.ceil(2f).toInt()
        val padRight = kotlin.math.ceil(4.5f * scaleX + 2f).toInt()
        val padTop = kotlin.math.ceil(4.0f * scaleY + 2f).toInt()
        val padBottom = kotlin.math.ceil(4.5f * scaleY + 2f).toInt()
        terrainChunkPadLeft = padLeft.toFloat()
        terrainChunkPadTop = padTop.toFloat()

        val worldOriginY = -camY * scaleY
        val chunkH = kotlin.math.ceil(engine.levelRows * tileH).toInt() + padTop + padBottom
        val firstChunk = startCol / TERRAIN_CHUNK_COLS
        val lastChunk = endCol / TERRAIN_CHUNK_COLS
        val sceneFilter = blockBitmapPaint.colorFilter
        terrainChunkPaint.colorFilter = sceneFilter

        var usedChunkPipeline = true
        val maxDim = minOf(
            canvas.maximumBitmapWidth.takeIf { it > 0 } ?: 4096,
            canvas.maximumBitmapHeight.takeIf { it > 0 } ?: 4096
        )

        val viewRight = renderW.toFloat() - 1f
        val viewBottom = renderH.toFloat() - 1f
        val blitY = worldOriginY - terrainChunkPadTop
        if (blitY + chunkH > 1f && blitY < viewBottom) {
            for (chunkIdx in firstChunk..lastChunk) {
                val c0 = chunkIdx * TERRAIN_CHUNK_COLS
                val c1 = minOf(engine.levelCols - 1, c0 + TERRAIN_CHUNK_COLS - 1)
                val colsInChunk = c1 - c0 + 1
                val chunkW = kotlin.math.ceil(colsInChunk * tileW).toInt() + padLeft + padRight
                if (chunkW <= 0 || chunkH <= 0 || chunkW > maxDim || chunkH > maxDim) {
                    usedChunkPipeline = false
                    break
                }
                val blitX = c0 * tileW - camX * scaleX - terrainChunkPadLeft
                if (blitX + chunkW <= 1f || blitX >= viewRight) {
                    continue
                }

                val sig = computeChunkStaticSignature(engine, c0, c1)
                var entry = terrainChunkCache[chunkIdx]
                if (entry == null || entry.bitmap.isRecycled || entry.gridSignature != sig ||
                    entry.bitmap.width != chunkW || entry.bitmap.height != chunkH
                ) {
                    val created = runCatching {
                        Bitmap.createBitmap(chunkW, chunkH, Bitmap.Config.ARGB_8888)
                    }.getOrNull()
                    if (created == null) {
                        usedChunkPipeline = false
                        break
                    }
                    entry?.bitmap?.let { old -> if (!old.isRecycled) old.recycle() }

                    val chunkCanvas = Canvas(created)
                    val prevBlockFilter = blockBitmapPaint.colorFilter
                    val prevFillFilter = fillPaint.colorFilter
                    val prevStrokeFilter = strokePaint.colorFilter
                    blockBitmapPaint.colorFilter = null
                    fillPaint.colorFilter = null
                    strokePaint.colorFilter = null
                    try {
                        renderStaticTileRange(
                            canvas = chunkCanvas,
                            engine = engine,
                            startRow = 0,
                            endRow = engine.levelRows - 1,
                            startCol = c0,
                            endCol = c1,
                            offsetX = terrainChunkPadLeft - c0 * tileW,
                            offsetY = terrainChunkPadTop,
                            scaleX = scaleX,
                            scaleY = scaleY,
                            biome = biome,
                            texTier = texTier,
                            shadowTier = shadowTier,
                            aoLevel = aoLevel,
                            aniso = aniso,
                            reflections = reflections
                        )
                    } finally {
                        blockBitmapPaint.colorFilter = prevBlockFilter
                        fillPaint.colorFilter = prevFillFilter
                        strokePaint.colorFilter = prevStrokeFilter
                    }

                    entry = TerrainChunkEntry(created, sig)
                    terrainChunkCache[chunkIdx] = entry
                    while (terrainChunkCache.size > MAX_TERRAIN_CHUNKS) {
                        val iter = terrainChunkCache.entries.iterator()
                        if (!iter.hasNext()) break
                        val oldest = iter.next()
                        if (oldest.key == chunkIdx) break
                        iter.remove()
                        if (!oldest.value.bitmap.isRecycled) oldest.value.bitmap.recycle()
                    }
                }

                canvas.drawBitmap(entry.bitmap, blitX, blitY, terrainChunkPaint)
            }
        }

        if (!usedChunkPipeline) {
            renderStaticTileRange(
                canvas = canvas,
                engine = engine,
                startRow = startRow,
                endRow = endRow,
                startCol = startCol,
                endCol = endCol,
                offsetX = -camX * scaleX,
                offsetY = worldOriginY,
                scaleX = scaleX,
                scaleY = scaleY,
                biome = biome,
                texTier = texTier,
                shadowTier = shadowTier,
                aoLevel = aoLevel,
                aniso = aniso,
                reflections = reflections
            )
        }

        // Dynamic sparse tiles pass: animated coins and unlit/lit braziers
        val frameTick = (engine.animTime * 7f).toInt()
        for (r in startRow..endRow) {
            val sy = (r * ts - camY) * scaleY
            val row = engine.grid[r]
            for (c in startCol..endCol) {
                when (row[c]) {
                    TileType.GEM -> {
                        val sx = (c * ts - camX) * scaleX
                        val bobY = sin(engine.animTime * 4.2f + c * 0.8f) * 1.5f * scaleY
                        drawCoin25D(
                            canvas = canvas,
                            sx = sx,
                            sy = sy + bobY,
                            tileW = tileW,
                            tileH = tileH,
                            animTime = engine.animTime,
                            colIndex = c
                        )
                    }
                    TileType.BRAZIER_OFF, TileType.BRAZIER_ON -> {
                        val sx = (c * ts - camX) * scaleX
                        val hiBmp = if (row[c] == TileType.BRAZIER_OFF) {
                            MinecraftBlockTextures.brazierOff
                        } else if ((frameTick + c) % 2 == 0) {
                            MinecraftBlockTextures.brazierOn1
                        } else {
                            MinecraftBlockTextures.brazierOn2
                        }
                        val drawBmp = when (texTier) {
                            TextureQualityTier.LOW -> MinecraftBlockTextures.lowQualityOf(hiBmp)
                            TextureQualityTier.MEDIUM, TextureQualityTier.HIGH -> hiBmp
                            TextureQualityTier.ULTRA -> MinecraftBlockTextures.ultraQualityOf(hiBmp)
                        }
                        val src = when (drawBmp.width) {
                            MinecraftBlockTextures.TEX_SIZE_LOW -> blockLowSrcRect
                            MinecraftBlockTextures.TEX_SIZE_ULTRA -> blockUltraSrcRect
                            else -> blockSrcRect
                        }
                        dstRectF.set(sx, sy, sx + tileW, sy + tileH)
                        canvas.drawBitmap(drawBmp, src, dstRectF, blockBitmapPaint)
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun drawMovingPlatforms25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        shadowTier: ShadowTier,
        aoLevel: AmbientOcclusionLevel
    ) {
        if (engine.movingPlatforms.isEmpty()) return
        val ex = 4.0f * scaleX
        val ey = -3.2f * scaleY

        for (mp in engine.movingPlatforms) {
            // Visible guide rail track across full travel span so motion is always predictable
            val trackLeft = (mp.minX + mp.width * 0.5f - camX) * scaleX
            val trackRight = (mp.maxX + mp.width * 0.5f - camX) * scaleX
            val trackTop = (mp.minY + mp.height * 0.5f - camY) * scaleY
            val trackBot = (mp.maxY + mp.height * 0.5f - camY) * scaleY

            strokePaint.color = 0x993D3856.toInt()
            strokePaint.strokeWidth = 2.0f * scaleX
            canvas.drawLine(trackLeft + ex * 0.5f, trackTop + ey * 0.5f, trackRight + ex * 0.5f, trackBot + ey * 0.5f, strokePaint)

            // Endpoint rail anchor rivets
            fillPaint.color = PixelPalette.OBSIDIAN_MTN_MID_RIM
            val capR = 2.1f * scaleX
            canvas.drawRect(trackLeft + ex * 0.5f - capR, trackTop + ey * 0.5f - capR, trackLeft + ex * 0.5f + capR, trackTop + ey * 0.5f + capR, fillPaint)
            canvas.drawRect(trackRight + ex * 0.5f - capR, trackBot + ey * 0.5f - capR, trackRight + ex * 0.5f + capR, trackBot + ey * 0.5f + capR, fillPaint)

            val alpha = engine.renderAlpha
            val interpX = mp.renderPrevX + (mp.x - mp.renderPrevX) * alpha
            val interpY = mp.renderPrevY + (mp.y - mp.renderPrevY) * alpha
            val sx = (interpX - camX) * scaleX
            val sy = (interpY - camY) * scaleY
            val pw = mp.width * scaleX
            val ph = mp.height * scaleY

            // Soft underside shadow
            if (shadowTier != ShadowTier.NONE) {
                fillPaint.color = when (shadowTier) {
                    ShadowTier.ULTRA -> 0x7A140C1C
                    ShadowTier.HIGH -> 0x6A140C1C
                    else -> 0x50140C1C
                }
                canvas.drawRect(sx + 1f * scaleX, sy + ph, sx + pw + ex * 0.5f, sy + ph + 2.6f * scaleY, fillPaint)
            }

            // 2.5D Extruded basalt-bronze moving shuttle block
            drawExtrudedBox25D(
                canvas = canvas,
                x = sx,
                y = sy,
                w = pw,
                h = ph,
                dx = ex,
                dy = ey,
                frontColor = PixelPalette.OBSIDIAN_STONE_MID,
                topColor = PixelPalette.DRAGON_GOLD_LIGHT,
                sideColor = PixelPalette.OBSIDIAN_STONE_DARK
            )

            if (aoLevel != AmbientOcclusionLevel.OFF) {
                fillPaint.color = if (aoLevel == AmbientOcclusionLevel.HIGH) 0x42140C1C else 0x26140C1C
                canvas.drawRect(sx, sy + ph - 1.5f * scaleY, sx + pw, sy + ph, fillPaint)
            }

            // Luminous amber energy stripe & brass corner rivets
            fillPaint.color = PixelPalette.ASH_RIM
            canvas.drawRect(sx + 1.5f * scaleX, sy + ph * 0.38f, sx + pw - 1.5f * scaleX, sy + ph * 0.58f, fillPaint)
            fillPaint.color = PixelPalette.DRAGON_GOLD_HIGHLIGHT
            val rSz = 1.6f * scaleX
            canvas.drawRect(sx + 1.5f * scaleX, sy + 1.4f * scaleY, sx + 1.5f * scaleX + rSz, sy + 1.4f * scaleY + rSz, fillPaint)
            canvas.drawRect(sx + pw - 1.5f * scaleX - rSz, sy + 1.4f * scaleY, sx + pw - 1.5f * scaleX, sy + 1.4f * scaleY + rSz, fillPaint)
        }
    }

    private fun drawCoin25D(
        canvas: Canvas,
        sx: Float,
        sy: Float,
        tileW: Float,
        tileH: Float,
        animTime: Float,
        colIndex: Int
    ) {
        val cx = sx + tileW * 0.5f
        val cy = sy + tileH * 0.48f
        val radius = minOf(tileW, tileH) * 0.36f
        val rimOffset = radius * 0.14f

        // 3D lower gold edge shadow (matching Lobby PixelHudIconKind.COIN)
        fillPaint.color = 0xFF8C5600.toInt()
        canvas.drawCircle(cx, cy + rimOffset, radius, fillPaint)

        // Bright gold coin disc
        fillPaint.color = 0xFFFFD54F.toInt()
        canvas.drawCircle(cx, cy, radius * 0.98f, fillPaint)

        // Dark outer crisp outline
        strokePaint.color = PixelPalette.OUTLINE
        strokePaint.strokeWidth = maxOf(1f, radius * 0.14f)
        canvas.drawCircle(cx, cy, radius, strokePaint)

        // Inner recessed bright gold ring
        strokePaint.color = 0xFFFFF3B0.toInt()
        strokePaint.strokeWidth = maxOf(1f, radius * 0.13f)
        canvas.drawCircle(cx, cy, radius * 0.72f, strokePaint)

        // Center vertical rounded bar emblem
        val barW = radius * 0.28f
        val barH = radius * 0.82f
        fillPaint.color = 0xFFB36B00.toInt()
        shadowRectF.set(cx - barW * 0.5f, cy - barH * 0.5f, cx + barW * 0.5f, cy + barH * 0.5f)
        canvas.drawRoundRect(shadowRectF, barW * 0.4f, barW * 0.4f, fillPaint)

        // Subtle periodic specular glint on upper-left rim
        val glint = sin(animTime * 4.8f + colIndex * 1.1f)
        if (glint > 0.35f) {
            val alpha = ((glint - 0.35f) / 0.65f * 200f).toInt().coerceIn(0, 200)
            fillPaint.color = (alpha shl 24) or 0x00FFFFFF
            canvas.drawCircle(cx - radius * 0.38f, cy - radius * 0.38f, radius * 0.16f, fillPaint)
        }
    }

    private fun drawCollapsingPlatforms25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        shadowTier: ShadowTier
    ) {
        if (engine.collapsingPlatforms.isEmpty()) return
        val ex = 3.6f * scaleX
        val ey = -2.8f * scaleY

        for (cp in engine.collapsingPlatforms) {
            if (cp.state == CollapsingPlatformState.COLLAPSED) {
                // Faint ghost outline showing where bridge will reform
                val gx = (cp.x - camX) * scaleX
                val gy = (cp.y - camY) * scaleY
                strokePaint.color = 0x558A91A6
                strokePaint.strokeWidth = 1.0f * scaleX
                canvas.drawRect(gx, gy, gx + cp.width * scaleX, gy + cp.height * scaleY, strokePaint)
                continue
            }
            val rattleX = if (cp.state == CollapsingPlatformState.SHAKING) {
                sin(engine.animTime * 48f + cp.id) * 1.4f
            } else 0f
            val sx = (cp.x + rattleX - camX) * scaleX
            val sy = (cp.y - camY) * scaleY
            val pw = cp.width * scaleX
            val ph = cp.height * scaleY

            if (shadowTier != ShadowTier.NONE) {
                fillPaint.color = 0x4A140C1C
                canvas.drawRect(sx + 1f * scaleX, sy + ph, sx + pw + ex * 0.5f, sy + ph + 2.4f * scaleY, fillPaint)
            }

            drawExtrudedBox25D(
                canvas = canvas,
                x = sx, y = sy, w = pw, h = ph,
                dx = ex, dy = ey,
                frontColor = when {
                    cp.state == CollapsingPlatformState.SHAKING -> PixelPalette.CRACKED_FISSURE
                    cp.isFalseFloor -> PixelPalette.ABYSS_STONE_MID
                    else -> PixelPalette.WOOD_MID
                },
                topColor = if (cp.isFalseFloor) PixelPalette.ABYSS_STONE_HIGHLIGHT else PixelPalette.CITADEL_STONE_LIGHT,
                sideColor = if (cp.isFalseFloor) PixelPalette.ABYSS_STONE_DARK else PixelPalette.WOOD_DARK
            )

            // Visible fracture cracks across collapsing planks / false floors
            strokePaint.color = if (cp.isFalseFloor) PixelPalette.ABYSS_VEIN_CRIMSON else PixelPalette.CRACKED_DEEP
            strokePaint.strokeWidth = 1.1f * scaleX
            canvas.drawLine(sx + pw * 0.28f, sy, sx + pw * 0.36f, sy + ph, strokePaint)
            canvas.drawLine(sx + pw * 0.68f, sy, sx + pw * 0.62f, sy + ph, strokePaint)
        }
    }

    private fun drawSwitches25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val ts = GameConstants.TILE_SIZE
        val ex = 2.4f * scaleX
        val ey = -1.8f * scaleY
        for (sw in engine.switches) {
            val sx = (sw.col * ts - camX) * scaleX
            val sy = (sw.row * ts - camY) * scaleY
            val tileW = ts * scaleX
            val tileH = ts * scaleY

            // Pedestal base
            drawExtrudedBox25D(
                canvas,
                sx + tileW * 0.18f, sy + tileH * 0.68f, tileW * 0.64f, tileH * 0.32f,
                ex, ey, PixelPalette.CITADEL_STONE_MID, PixelPalette.CITADEL_STONE_HIGHLIGHT, PixelPalette.CITADEL_STONE_DARK
            )

            // Crystal / Lever head (warm amber unlit -> bright cyan active)
            val crystalColor = if (sw.activated) PixelPalette.SHRINE_GLOW else PixelPalette.FIRE_ORANGE
            val crystalTop = if (sw.activated) PixelPalette.GEM_WHITE else PixelPalette.DRAGON_GOLD_HIGHLIGHT
            val cx = sx + tileW * 0.5f
            val cy = sy + tileH * 0.42f
            drawSoftGlow25D(canvas, cx, cy, 13f * scaleX, crystalColor, if (sw.activated) 125 else 85)
            drawExtrudedBox25D(
                canvas,
                sx + tileW * 0.34f, sy + tileH * 0.24f, tileW * 0.32f, tileH * 0.44f,
                ex * 0.7f, ey * 0.7f, crystalColor, crystalTop, PixelPalette.CITADEL_MORTAR
            )
        }
    }

    private fun drawLockedGates25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val ts = GameConstants.TILE_SIZE
        for (gate in engine.lockedGates) {
            if (gate.openProgress >= 0.99f) continue
            val sx = (gate.col * ts + 2f - camX) * scaleX
            val topY = (gate.topRow * ts - camY) * scaleY
            val fullH = ((gate.bottomRow - gate.topRow + 1) * ts) * scaleY
            val visibleH = fullH * (1f - gate.openProgress)
            if (visibleH <= 1f) continue
            val barW = 12f * scaleX

            // Portcullis frame & vertical iron bars
            fillPaint.color = PixelPalette.CITADEL_MORTAR
            canvas.drawRect(sx, topY, sx + barW, topY + visibleH, fillPaint)
            fillPaint.color = PixelPalette.STEEL_MID
            canvas.drawRect(sx + barW * 0.14f, topY, sx + barW * 0.32f, topY + visibleH, fillPaint)
            canvas.drawRect(sx + barW * 0.68f, topY, sx + barW * 0.86f, topY + visibleH, fillPaint)
            // Locking rune core
            fillPaint.color = if (gate.isOpen) PixelPalette.SHRINE_GLOW else PixelPalette.FIRE_RED
            canvas.drawRect(sx + barW * 0.35f, topY + visibleH * 0.42f, sx + barW * 0.65f, topY + visibleH * 0.56f, fillPaint)
        }
    }

    private fun drawSwingingHazards25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val alpha = engine.renderAlpha
        for (sh in engine.swingingHazards) {
            val px = (sh.pivotX - camX) * scaleX
            val py = (sh.pivotY - camY) * scaleY
            val bobX = ((sh.renderPrevBobX + (sh.bobX - sh.renderPrevBobX) * alpha) - camX) * scaleX
            val bobY = ((sh.renderPrevBobY + (sh.bobY - sh.renderPrevBobY) * alpha) - camY) * scaleY
            val r = sh.bobRadiusPx * scaleX

            // Chain link
            strokePaint.color = PixelPalette.STEEL_DARK
            strokePaint.strokeWidth = 2.2f * scaleX
            canvas.drawLine(px, py, bobX, bobY, strokePaint)
            strokePaint.color = PixelPalette.STEEL_LIGHT
            strokePaint.strokeWidth = 0.9f * scaleX
            canvas.drawLine(px, py, bobX, bobY, strokePaint)

            // Pivot anchor block
            fillPaint.color = PixelPalette.CITADEL_STONE_HIGHLIGHT
            canvas.drawRect(px - 2.5f * scaleX, py - 2f * scaleY, px + 2.5f * scaleX, py + 2f * scaleY, fillPaint)

            // Spiked iron mace bob
            fillPaint.color = PixelPalette.OUTLINE
            canvas.drawCircle(bobX, bobY, r * 1.15f, fillPaint)
            fillPaint.color = PixelPalette.STEEL_MID
            canvas.drawCircle(bobX, bobY, r * 0.92f, fillPaint)
            fillPaint.color = PixelPalette.FIRE_RED
            canvas.drawCircle(bobX - r * 0.2f, bobY - r * 0.2f, r * 0.35f, fillPaint)
        }
    }

    private fun drawFallingRocks25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val alpha = engine.renderAlpha
        val ex = 3.2f * scaleX
        val ey = -2.4f * scaleY
        for (rock in engine.fallingRocks) {
            if (rock.state == FallingRockState.COOLDOWN) continue
            val interpY = rock.renderPrevY + (rock.y - rock.renderPrevY) * alpha
            val rattleX = if (rock.state == FallingRockState.WARNING) {
                sin(engine.animTime * 54f + rock.id) * 1.2f
            } else 0f
            val sx = (rock.x + rattleX - camX) * scaleX
            val sy = (interpY - camY) * scaleY
            val rw = rock.width * scaleX
            val rh = rock.height * scaleY

            drawExtrudedBox25D(
                canvas,
                sx, sy, rw, rh, ex, ey,
                PixelPalette.CITADEL_STONE_MID,
                PixelPalette.CITADEL_STONE_HIGHLIGHT,
                PixelPalette.CITADEL_STONE_DARK
            )

            // Pulsing danger warning telegraph underneath hanging boulder
            if (rock.state == FallingRockState.WARNING) {
                val pulse = 0.65f + 0.35f * sin(engine.animTime * 22f)
                fillPaint.color = ((210 * pulse).toInt().coerceIn(80, 230) shl 24) or (PixelPalette.FIRE_RED and 0x00FFFFFF)
                val cx = sx + rw * 0.5f
                workPath.reset()
                workPath.moveTo(cx - 4f * scaleX, sy + rh + 2f * scaleY)
                workPath.lineTo(cx + 4f * scaleX, sy + rh + 2f * scaleY)
                workPath.lineTo(cx, sy + rh + 9f * scaleY)
                workPath.close()
                canvas.drawPath(workPath, fillPaint)
            }
        }
    }

    private fun drawGatesBack25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        forEachVisibleGate(engine, camX, camY) { tile, r, c ->
            when (tile) {
                TileType.CHECKPOINT_OFF -> drawSilverGateBack25D(
                    canvas, r, c, activated = false, engine.animTime, scaleX, scaleY, camX, camY
                )
                TileType.CHECKPOINT_ON -> drawSilverGateBack25D(
                    canvas, r, c, activated = true, engine.animTime, scaleX, scaleY, camX, camY
                )
                TileType.GOAL -> drawGoldenGateBack25D(
                    canvas, r, c, engine.animTime, scaleX, scaleY, camX, camY
                )
                else -> {}
            }
        }
    }

    private fun drawGatesFront25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        forEachVisibleGate(engine, camX, camY) { tile, r, c ->
            when (tile) {
                TileType.CHECKPOINT_OFF -> drawSilverGateFront25D(
                    canvas, r, c, activated = false, engine.animTime, scaleX, scaleY, camX, camY
                )
                TileType.CHECKPOINT_ON -> drawSilverGateFront25D(
                    canvas, r, c, activated = true, engine.animTime, scaleX, scaleY, camX, camY
                )
                TileType.GOAL -> {
                    drawGoldenGateFront25D(
                        canvas, r, c, engine.animTime, scaleX, scaleY, camX, camY
                    )
                    if (engine.isGoalLocked) {
                        val ts = GameConstants.TILE_SIZE
                        val gx = (c * ts - camX) * scaleX
                        val gy = ((r - 2) * ts - camY) * scaleY
                        val pulse = 0.7f + 0.3f * sin(engine.animTime * 8f)
                        fillPaint.color = ((180 * pulse).toInt().coerceIn(80, 210) shl 24) or (PixelPalette.FIRE_RED and 0x00FFFFFF)
                        canvas.drawRect(gx + 1f * scaleX, gy, gx + 15f * scaleX, gy + 3f * ts * scaleY, fillPaint)
                    }
                }
                else -> {}
            }
        }
    }

    private inline fun forEachVisibleGate(
        engine: GameEngine,
        camX: Float,
        camY: Float,
        onGate: (TileType, Int, Int) -> Unit
    ) {
        val ts = GameConstants.TILE_SIZE
        val startRow = (camY / ts - 5f).toInt().coerceAtLeast(0)
        val endRow = ((camY + virtualHeight) / ts + 5f).toInt().coerceAtMost(engine.levelRows - 1)
        val startCol = (camX / ts - 3f).toInt().coerceAtLeast(0)
        val endCol = ((camX + virtualWidth) / ts + 3f).toInt().coerceAtMost(engine.levelCols - 1)
        var drewGoalGate = false

        for (r in startRow..endRow) {
            for (c in startCol..endCol) {
                val tile = engine.grid[r][c]
                if (tile == TileType.CHECKPOINT_OFF || tile == TileType.CHECKPOINT_ON) {
                    onGate(tile, r, c)
                } else if (tile == TileType.GOAL) {
                    drewGoalGate = true
                    onGate(tile, r, c)
                }
            }
        }
        if (!drewGoalGate && engine.finishLineCol in startCol..endCol) {
            val fallbackRow = (engine.levelRows - 3).coerceIn(0, engine.levelRows - 1)
            if (fallbackRow in startRow..endRow) {
                onGate(TileType.GOAL, fallbackRow, engine.finishLineCol)
            }
        }
    }

    private fun drawSilverGateBack25D(
        canvas: Canvas,
        gateRow: Int,
        gateCol: Int,
        activated: Boolean,
        animTime: Float,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val ts = GameConstants.TILE_SIZE
        val tileLeftX = (gateCol * ts - camX) * scaleX
        val groundY = ((gateRow + 1) * ts - camY) * scaleY
        val gateH = 38f * scaleY
        val pillarW = 3.8f * scaleX
        val lintelH = 5.0f * scaleY
        val ex = 2.6f * scaleX
        val ey = -2.0f * scaleY

        // Z-depth span across the pathway so Dragon passes BETWEEN Back Jamb and Front Jamb
        val backX = tileLeftX + 10.6f * scaleX
        val backGroundY = groundY - 3.6f * scaleY
        val backTopY = backGroundY - gateH
        val frontX = tileLeftX + 1.2f * scaleX
        val frontGroundY = groundY + 1.8f * scaleY
        val frontTopY = frontGroundY - gateH

        // Threshold stone sill across pathway floor
        workPath.reset()
        workPath.moveTo(frontX, frontGroundY)
        workPath.lineTo(backX + pillarW, backGroundY)
        workPath.lineTo(backX + pillarW + ex * 0.6f, backGroundY - 1.8f * scaleY)
        workPath.lineTo(frontX + ex * 0.6f, frontGroundY - 1.8f * scaleY)
        workPath.close()
        fillPaint.color = PixelPalette.STONE_MID
        canvas.drawPath(workPath, fillPaint)

        // Rear 2.5D Plinth + Silver Pillar (drawn behind the Dragon)
        val pillarFront = if (activated) PixelPalette.STEEL_BRIGHT else PixelPalette.STEEL_LIGHT
        val pillarSide = if (activated) PixelPalette.STEEL_MID else PixelPalette.STEEL_DARK
        drawExtrudedBox25D(
            canvas, backX - 0.8f * scaleX, backGroundY - 3.6f * scaleY, pillarW + 1.8f * scaleX, 3.6f * scaleY,
            ex * 0.8f, ey * 0.8f, PixelPalette.STONE_MID, PixelPalette.STONE_HIGHLIGHT, PixelPalette.STONE_DARK
        )
        drawExtrudedBox25D(
            canvas, backX, backTopY + lintelH, pillarW, gateH - lintelH - 3.6f * scaleY,
            ex, ey, pillarFront, PixelPalette.STEEL_BRIGHT, pillarSide
        )

        // Luminous Portal Curtain spanning the Z-depth archway opening (Dragon walks in front of back half)
        workPath.reset()
        workPath.moveTo(frontX + pillarW * 0.5f, frontTopY + lintelH)
        workPath.lineTo(backX + pillarW * 0.4f, backTopY + lintelH)
        workPath.lineTo(backX + pillarW * 0.4f, backGroundY - 1.5f * scaleY)
        workPath.lineTo(frontX + pillarW * 0.5f, frontGroundY - 1.5f * scaleY)
        workPath.close()
        if (activated) {
            val pulse = 0.72f + 0.28f * sin(animTime * 5.2f + gateCol)
            val portalAlpha = (128 * pulse).toInt().coerceIn(55, 148)
            fillPaint.color = (portalAlpha shl 24) or (PixelPalette.SHRINE_GLOW and 0x00FFFFFF)
            canvas.drawPath(workPath, fillPaint)

            // Skyward beacon shimmer above the activated Silver Gate
            fillPaint.color = ((52 * pulse).toInt() shl 24) or (PixelPalette.SHRINE_GLOW and 0x00FFFFFF)
            canvas.drawRect(backX - 2f * scaleX, backTopY - 26f * scaleY, backX + pillarW + 2f * scaleX, backTopY, fillPaint)
        } else {
            fillPaint.color = 0x2A929EB8
            canvas.drawPath(workPath, fillPaint)
        }
    }

    private fun drawSilverGateFront25D(
        canvas: Canvas,
        gateRow: Int,
        gateCol: Int,
        activated: Boolean,
        animTime: Float,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val ts = GameConstants.TILE_SIZE
        val tileLeftX = (gateCol * ts - camX) * scaleX
        val groundY = ((gateRow + 1) * ts - camY) * scaleY
        val gateH = 38f * scaleY
        val pillarW = 3.8f * scaleX
        val lintelH = 5.0f * scaleY
        val ex = 2.6f * scaleX
        val ey = -2.0f * scaleY

        val backX = tileLeftX + 10.6f * scaleX
        val backGroundY = groundY - 3.6f * scaleY
        val backTopY = backGroundY - gateH
        val frontX = tileLeftX + 1.2f * scaleX
        val frontGroundY = groundY + 1.8f * scaleY
        val frontTopY = frontGroundY - gateH

        val pillarFront = if (activated) PixelPalette.STEEL_BRIGHT else PixelPalette.STEEL_LIGHT
        val pillarSide = if (activated) PixelPalette.STEEL_MID else PixelPalette.STEEL_DARK

        // Foreground 2.5D Plinth + Silver Pillar (rendered in front of Dragon as it enters)
        drawExtrudedBox25D(
            canvas, frontX - 0.9f * scaleX, frontGroundY - 3.6f * scaleY, pillarW + 1.8f * scaleX, 3.6f * scaleY,
            ex * 0.8f, ey * 0.8f, PixelPalette.STONE_MID, PixelPalette.STONE_HIGHLIGHT, PixelPalette.STONE_DARK
        )
        drawExtrudedBox25D(
            canvas, frontX, frontTopY + lintelH, pillarW, gateH - lintelH - 3.6f * scaleY,
            ex, ey, pillarFront, PixelPalette.STEEL_BRIGHT, pillarSide
        )

        // Overhead 2.5D Archway Lintel spanning from Front Pillar up-right to Back Pillar
        // Top sunlit face
        workPath.reset()
        workPath.moveTo(frontX - 1.2f * scaleX, frontTopY)
        workPath.lineTo(backX + pillarW + 1.2f * scaleX, backTopY)
        workPath.lineTo(backX + pillarW + 1.2f * scaleX + ex, backTopY + ey)
        workPath.lineTo(frontX - 1.2f * scaleX + ex, frontTopY + ey)
        workPath.close()
        fillPaint.color = PixelPalette.STEEL_BRIGHT
        canvas.drawPath(workPath, fillPaint)

        // Front sloped lintel beam
        workPath.reset()
        workPath.moveTo(frontX - 1.2f * scaleX, frontTopY)
        workPath.lineTo(backX + pillarW + 1.2f * scaleX, backTopY)
        workPath.lineTo(backX + pillarW + 1.2f * scaleX, backTopY + lintelH)
        workPath.lineTo(frontX - 1.2f * scaleX, frontTopY + lintelH)
        workPath.close()
        fillPaint.color = if (activated) PixelPalette.STEEL_LIGHT else PixelPalette.STEEL_MID
        canvas.drawPath(workPath, fillPaint)

        // Crown Checkpoint Crystal centered over archway
        val gemW = 4.6f * scaleX
        val gemH = 4.4f * scaleY
        val gemX = (frontX + backX + pillarW) * 0.5f - gemW * 0.5f
        val gemY = (frontTopY + backTopY) * 0.5f - gemH * 0.85f
        drawExtrudedBox25D(
            canvas, gemX, gemY, gemW, gemH,
            ex * 0.7f, ey * 0.7f,
            if (activated) PixelPalette.SHRINE_GLOW else PixelPalette.STEEL_MID,
            if (activated) PixelPalette.GEM_WHITE else PixelPalette.STEEL_LIGHT,
            if (activated) PixelPalette.DRAGON_GOLD_LIGHT else PixelPalette.STONE_DARK
        )
        if (activated) {
            val pulse = 0.75f + 0.25f * sin(animTime * 5.2f + gateCol)
            drawSoftGlow25D(
                canvas,
                gemX + gemW * 0.5f,
                gemY + gemH * 0.5f,
                12f * scaleX,
                PixelPalette.SHRINE_GLOW,
                (140 * pulse).toInt()
            )
        }
    }

    private fun drawGoldenGateBack25D(
        canvas: Canvas,
        gateRow: Int,
        gateCol: Int,
        animTime: Float,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val ts = GameConstants.TILE_SIZE
        val tileLeftX = (gateCol * ts - camX) * scaleX
        val groundY = ((gateRow + 1) * ts - camY) * scaleY
        val gateH = 50f * scaleY
        val pillarW = 4.4f * scaleX
        val crownH = 6.2f * scaleY
        val ex = 3.4f * scaleX
        val ey = -2.6f * scaleY
        val pulse = 0.74f + 0.26f * sin(animTime * 4.2f)

        val backX = tileLeftX + 11.4f * scaleX
        val backGroundY = groundY - 4.0f * scaleY
        val backTopY = backGroundY - gateH
        val frontX = tileLeftX + 0.4f * scaleX
        val frontGroundY = groundY + 2.0f * scaleY
        val frontTopY = frontGroundY - gateH

        // Skyward Golden Victory Beacon Beam
        fillPaint.color = ((55 * pulse).toInt() shl 24) or (PixelPalette.DRAGON_GOLD_LIGHT and 0x00FFFFFF)
        canvas.drawRect(frontX - 1f * scaleX, 0f, backX + pillarW + 3f * scaleX, groundY, fillPaint)

        // Carved Golden Threshold Sill
        workPath.reset()
        workPath.moveTo(frontX, frontGroundY)
        workPath.lineTo(backX + pillarW, backGroundY)
        workPath.lineTo(backX + pillarW + ex * 0.7f, backGroundY - 2.2f * scaleY)
        workPath.lineTo(frontX + ex * 0.7f, frontGroundY - 2.2f * scaleY)
        workPath.close()
        fillPaint.color = PixelPalette.DRAGON_GOLD_DARK
        canvas.drawPath(workPath, fillPaint)

        // Rear Golden Pedestal + Rear Pillar (behind Dragon)
        drawExtrudedBox25D(
            canvas, backX - 1.0f * scaleX, backGroundY - 4.5f * scaleY, pillarW + 2.2f * scaleX, 4.5f * scaleY,
            ex * 0.9f, ey * 0.9f, PixelPalette.DRAGON_GOLD_DARK, PixelPalette.DRAGON_GOLD_LIGHT, PixelPalette.OUTLINE
        )
        drawExtrudedBox25D(
            canvas, backX, backTopY + crownH, pillarW, gateH - crownH - 4.5f * scaleY,
            ex, ey, PixelPalette.DRAGON_GOLD_LIGHT, PixelPalette.DRAGON_GOLD_HIGHLIGHT, PixelPalette.DRAGON_GOLD_DARK
        )

        // Luminous Golden-Cyan Portal Curtain inside the Golden Gate
        workPath.reset()
        workPath.moveTo(frontX + pillarW * 0.5f, frontTopY + crownH)
        workPath.lineTo(backX + pillarW * 0.4f, backTopY + crownH)
        workPath.lineTo(backX + pillarW * 0.4f, backGroundY - 1.5f * scaleY)
        workPath.lineTo(frontX + pillarW * 0.5f, frontGroundY - 1.5f * scaleY)
        workPath.close()
        fillPaint.color = ((140 * pulse).toInt() shl 24) or (PixelPalette.SHRINE_GLOW and 0x00FFFFFF)
        canvas.drawPath(workPath, fillPaint)

        fillPaint.color = ((125 * pulse).toInt() shl 24) or (PixelPalette.DRAGON_GOLD_HIGHLIGHT and 0x00FFFFFF)
        canvas.drawRect(frontX + pillarW * 0.8f, backTopY + crownH + 2f * scaleY, backX, backGroundY, fillPaint)
    }

    private fun drawGoldenGateFront25D(
        canvas: Canvas,
        gateRow: Int,
        gateCol: Int,
        animTime: Float,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val ts = GameConstants.TILE_SIZE
        val tileLeftX = (gateCol * ts - camX) * scaleX
        val groundY = ((gateRow + 1) * ts - camY) * scaleY
        val gateH = 50f * scaleY
        val pillarW = 4.4f * scaleX
        val crownH = 6.2f * scaleY
        val ex = 3.4f * scaleX
        val ey = -2.6f * scaleY
        val pulse = 0.74f + 0.26f * sin(animTime * 4.2f)

        val backX = tileLeftX + 11.4f * scaleX
        val backGroundY = groundY - 4.0f * scaleY
        val backTopY = backGroundY - gateH
        val frontX = tileLeftX + 0.4f * scaleX
        val frontGroundY = groundY + 2.0f * scaleY
        val frontTopY = frontGroundY - gateH

        // Foreground Golden Pedestal + Foreground Pillar (in front of Dragon as it crosses)
        drawExtrudedBox25D(
            canvas, frontX - 1.0f * scaleX, frontGroundY - 4.5f * scaleY, pillarW + 2.2f * scaleX, 4.5f * scaleY,
            ex * 0.9f, ey * 0.9f, PixelPalette.DRAGON_GOLD_DARK, PixelPalette.DRAGON_GOLD_LIGHT, PixelPalette.OUTLINE
        )
        drawExtrudedBox25D(
            canvas, frontX, frontTopY + crownH, pillarW, gateH - crownH - 4.5f * scaleY,
            ex, ey, PixelPalette.DRAGON_GOLD_LIGHT, PixelPalette.DRAGON_GOLD_HIGHLIGHT, PixelPalette.DRAGON_GOLD_DARK
        )

        // Grand Stepped Golden Crown Archway connecting Front & Back Pillars overhead
        workPath.reset()
        workPath.moveTo(frontX - 1.6f * scaleX, frontTopY)
        workPath.lineTo(backX + pillarW + 1.6f * scaleX, backTopY)
        workPath.lineTo(backX + pillarW + 1.6f * scaleX + ex, backTopY + ey)
        workPath.lineTo(frontX - 1.6f * scaleX + ex, frontTopY + ey)
        workPath.close()
        fillPaint.color = PixelPalette.DRAGON_GOLD_HIGHLIGHT
        canvas.drawPath(workPath, fillPaint)

        workPath.reset()
        workPath.moveTo(frontX - 1.6f * scaleX, frontTopY)
        workPath.lineTo(backX + pillarW + 1.6f * scaleX, backTopY)
        workPath.lineTo(backX + pillarW + 1.6f * scaleX, backTopY + crownH)
        workPath.lineTo(frontX - 1.6f * scaleX, frontTopY + crownH)
        workPath.close()
        fillPaint.color = PixelPalette.DRAGON_GOLD_LIGHT
        canvas.drawPath(workPath, fillPaint)

        // Radiant Dragon Crest Core atop the Golden Gate
        val crestW = 5.6f * scaleX
        val crestH = 5.6f * scaleY
        val crestCx = (frontX + backX + pillarW) * 0.5f
        val crestCy = (frontTopY + backTopY) * 0.5f - 4.4f * scaleY
        drawSoftGlow25D(canvas, crestCx, crestCy, 18f * scaleX, PixelPalette.DRAGON_GOLD_LIGHT, (130 * pulse).toInt())
        drawExtrudedBox25D(
            canvas, crestCx - crestW * 0.5f, crestCy - crestH * 0.5f, crestW, crestH,
            ex * 0.7f, ey * 0.7f, PixelPalette.SHRINE_GLOW, PixelPalette.GEM_WHITE, PixelPalette.DRAGON_GOLD_DARK
        )
    }

    private fun drawBasicEnemies25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        textureQuality: TextureQualityTier,
        shadowTier: ShadowTier
    ) {
        val useHighResEntities = textureQuality >= TextureQualityTier.MEDIUM
        val alpha = engine.renderAlpha
        for (enemy in engine.enemies) {
            if (enemy.lifecycleState == EnemyLifecycleState.CLEANUP) continue
            val enemyX = enemy.renderPrevX + (enemy.x - enemy.renderPrevX) * alpha
            val enemyY = enemy.renderPrevY + (enemy.y - enemy.renderPrevY) * alpha
            if (enemyX + 48f < camX || enemyX - 48f > camX + virtualWidth ||
                enemyY + 48f < camY || enemyY - 48f > camY + virtualHeight
            ) continue

            val corpseFade = if (enemy.lifecycleState == EnemyLifecycleState.DEAD && enemy.corpseLingerTimer < 0.30f) {
                (enemy.corpseLingerTimer / 0.30f).coerceIn(0f, 1f)
            } else 1f

            // Tiered ground contact shadow beneath armored warrior
            if (shadowTier != ShadowTier.NONE) {
                val cx = (enemyX + enemy.width * 0.5f - camX) * scaleX
                val cy = (enemyY + enemy.height - camY) * scaleY
                val rx = (if (enemy.alive) (if (enemy.isElite) 11f else 8.5f) else 13f) * scaleX
                if (shadowTier >= ShadowTier.MEDIUM) {
                    fillPaint.color = if (shadowTier == ShadowTier.ULTRA) 0x4A140C1C else 0x3D140C1C
                    shadowRectF.set(cx - rx * 1.25f, cy - 2.0f * scaleY, cx + rx * 1.25f, cy + 2.8f * scaleY)
                    canvas.drawOval(shadowRectF, fillPaint)
                }
                fillPaint.color = when (shadowTier) {
                    ShadowTier.ULTRA -> 0x8A140C1C.toInt()
                    ShadowTier.HIGH -> 0x7A140C1C
                    else -> 0x62140C1C
                }
                shadowRectF.set(cx - rx, cy - 1.5f * scaleY, cx + rx, cy + 2.2f * scaleY)
                canvas.drawOval(shadowRectF, fillPaint)
            }

            if (enemy.isElite && enemy.lifecycleState == EnemyLifecycleState.ALIVE) {
                val auraCx = (enemyX + enemy.width * 0.5f - camX) * scaleX
                val auraCy = (enemyY + enemy.height * 0.5f - camY) * scaleY
                drawSoftGlow25D(canvas, auraCx, auraCy, 19f * scaleX, PixelPalette.FIRE_RED, 110)
            }

            val hitFlash = (enemy.hitFlashTimer / 0.18f).coerceIn(0f, 1f)
            val vx = enemyX + enemy.width * 0.5f - VoxelBasicEnemyRasterizer.ANCHOR_X
            val vy = enemyY + enemy.height - VoxelBasicEnemyRasterizer.ANCHOR_Y
            dstRectF.set(
                vx = vx,
                vy = vy,
                vw = VoxelBasicEnemyRasterizer.SCRATCH_W.toFloat(),
                vh = VoxelBasicEnemyRasterizer.SCRATCH_H.toFloat(),
                camX = camX,
                camY = camY,
                scaleX = scaleX,
                scaleY = scaleY
            )
            val slot = acquirePoolSlot(enemy.id, enemyPoolIds, enemyPoolLastUsed, ENEMY_POOL_SIZE)
            val poseKey = basicEnemyRasterizer.computePoseKey(enemy.animPlayer.pose, enemy.facingRight, hitFlash)
            val needW = if (useHighResEntities) VoxelBasicEnemyRasterizer.HI_W else VoxelBasicEnemyRasterizer.SCRATCH_W
            val needH = if (useHighResEntities) VoxelBasicEnemyRasterizer.HI_H else VoxelBasicEnemyRasterizer.SCRATCH_H
            var pooledBmp = enemyPoolBitmaps[slot]
            if (pooledBmp == null || pooledBmp.isRecycled || enemyPoolIsHi[slot] != useHighResEntities) {
                pooledBmp?.let { if (!it.isRecycled) it.recycle() }
                pooledBmp = Bitmap.createBitmap(needW, needH, Bitmap.Config.ARGB_8888)
                enemyPoolBitmaps[slot] = pooledBmp
                enemyPoolIsHi[slot] = useHighResEntities
                enemyPoolIds[slot] = -1
                enemyPoolKeys[slot] = Long.MIN_VALUE
            }
            if (enemyPoolIds[slot] != enemy.id || enemyPoolKeys[slot] != poseKey) {
                val pixels = if (useHighResEntities) {
                    basicEnemyRasterizer.rasterizeHighRes(
                        pose = enemy.animPlayer.pose,
                        facingRight = enemy.facingRight,
                        hitFlashAmount = hitFlash
                    )
                } else {
                    basicEnemyRasterizer.rasterizeToScratch(
                        pose = enemy.animPlayer.pose,
                        facingRight = enemy.facingRight,
                        hitFlashAmount = hitFlash
                    )
                }
                pooledBmp.setPixels(pixels, 0, needW, 0, 0, needW, needH)
                enemyPoolIds[slot] = enemy.id
                enemyPoolKeys[slot] = poseKey
            }
            val prevAlpha = dragonBitmapPaint.alpha
            if (corpseFade < 1f) {
                dragonBitmapPaint.alpha = (corpseFade * 255f).roundToInt().coerceIn(0, 255)
            }
            canvas.drawBitmap(
                pooledBmp,
                if (useHighResEntities) enemyHiSrcRect else enemyScratchSrcRect,
                dstRectF,
                dragonBitmapPaint
            )
            dragonBitmapPaint.alpha = prevAlpha

            // Elite golden crown crest & Crimson HP bar
            if (enemy.isElite && enemy.lifecycleState == EnemyLifecycleState.ALIVE) {
                val crownX = (enemyX + enemy.width * 0.5f - camX) * scaleX
                val crownY = (enemyY - 3.5f - camY) * scaleY
                fillPaint.color = PixelPalette.DRAGON_GOLD_LIGHT
                canvas.drawRect(crownX - 4f * scaleX, crownY - 2.2f * scaleY, crownX + 4f * scaleX, crownY, fillPaint)
                canvas.drawRect(crownX - 4f * scaleX, crownY - 4f * scaleY, crownX - 2f * scaleX, crownY - 2f * scaleY, fillPaint)
                canvas.drawRect(crownX - 1f * scaleX, crownY - 4.5f * scaleY, crownX + 1f * scaleX, crownY - 2f * scaleY, fillPaint)
                canvas.drawRect(crownX + 2f * scaleX, crownY - 4f * scaleY, crownX + 4f * scaleX, crownY - 2f * scaleY, fillPaint)
            }

            if (enemy.lifecycleState == EnemyLifecycleState.ALIVE && (enemy.hp < enemy.maxHp || enemy.isElite)) {
                val barW = (if (enemy.isElite) 22f else 14f) * scaleX
                val barH = (if (enemy.isElite) 2.6f else 2.0f) * scaleY
                val bx = (enemyX + enemy.width * 0.5f - camX) * scaleX - barW * 0.5f
                val by = (enemyY - (if (enemy.isElite) 9.5f else 5f) - camY) * scaleY
                fillPaint.color = 0xAA140C1C.toInt()
                canvas.drawRect(bx - 0.8f * scaleX, by - 0.8f * scaleY, bx + barW + 0.8f * scaleX, by + barH + 0.8f * scaleY, fillPaint)
                fillPaint.color = if (enemy.isElite) PixelPalette.DRAGON_GOLD_LIGHT else PixelPalette.FIRE_RED
                val fillW = barW * (enemy.hp.toFloat() / enemy.maxHp.toFloat()).coerceIn(0f, 1f)
                canvas.drawRect(bx, by, bx + fillW, by + barH, fillPaint)
            }
        }
    }

    private fun drawEliteEnemies25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        textureQuality: TextureQualityTier,
        shadowTier: ShadowTier
    ) {
        if (engine.eliteEnemies.isEmpty()) return
        val useHighResEntities = textureQuality >= TextureQualityTier.MEDIUM
        val alpha = engine.renderAlpha
        for (elite in engine.eliteEnemies) {
            if (elite.lifecycleState == EliteEnemyLifecycleState.CLEANUP) continue
            val eliteX = elite.renderPrevX + (elite.x - elite.renderPrevX) * alpha
            val eliteY = elite.renderPrevY + (elite.y - elite.renderPrevY) * alpha
            if (eliteX + 56f < camX || eliteX - 56f > camX + virtualWidth ||
                eliteY + 56f < camY || eliteY - 56f > camY + virtualHeight
            ) continue

            val corpseFade = if (elite.lifecycleState == EliteEnemyLifecycleState.DEAD && elite.corpseLingerTimer < 0.30f) {
                (elite.corpseLingerTimer / 0.30f).coerceIn(0f, 1f)
            } else 1f

            if (shadowTier != ShadowTier.NONE) {
                val cx = (eliteX + elite.width * 0.5f - camX) * scaleX
                val cy = (eliteY + elite.height - camY) * scaleY
                val rx = (if (elite.alive) 11.5f else 14f) * scaleX
                if (shadowTier >= ShadowTier.MEDIUM) {
                    fillPaint.color = if (shadowTier == ShadowTier.ULTRA) 0x5212080E else 0x4212080E
                    shadowRectF.set(cx - rx * 1.25f, cy - 2.2f * scaleY, cx + rx * 1.25f, cy + 3.0f * scaleY)
                    canvas.drawOval(shadowRectF, fillPaint)
                }
                fillPaint.color = when (shadowTier) {
                    ShadowTier.ULTRA -> 0x9212080E.toInt()
                    ShadowTier.HIGH -> 0x8012080E.toInt()
                    else -> 0x6812080E
                }
                shadowRectF.set(cx - rx, cy - 1.6f * scaleY, cx + rx, cy + 2.4f * scaleY)
                canvas.drawOval(shadowRectF, fillPaint)
            }

            if (elite.lifecycleState == EliteEnemyLifecycleState.ALIVE) {
                val auraCx = (eliteX + elite.width * 0.5f - camX) * scaleX
                val auraCy = (eliteY + elite.height * 0.5f - camY) * scaleY
                drawSoftGlow25D(canvas, auraCx, auraCy, 19f * scaleX, 0xFFD61C2E.toInt(), 92)
            }

            val hitFlash = (elite.hitFlashTimer / 0.16f).coerceIn(0f, 1f)
            val vx = eliteX + elite.width * 0.5f - VoxelEliteEnemyRasterizer.ANCHOR_X
            val vy = eliteY + elite.height - VoxelEliteEnemyRasterizer.ANCHOR_Y
            dstRectF.set(
                vx = vx,
                vy = vy,
                vw = VoxelEliteEnemyRasterizer.SCRATCH_W.toFloat(),
                vh = VoxelEliteEnemyRasterizer.SCRATCH_H.toFloat(),
                camX = camX,
                camY = camY,
                scaleX = scaleX,
                scaleY = scaleY
            )
            val slot = acquirePoolSlot(elite.id, elitePoolIds, elitePoolLastUsed, ELITE_POOL_SIZE)
            val poseKey = eliteEnemyRasterizer.computePoseKey(elite.animPlayer.pose, elite.facingRight, hitFlash)
            val needW = if (useHighResEntities) VoxelEliteEnemyRasterizer.HI_W else VoxelEliteEnemyRasterizer.SCRATCH_W
            val needH = if (useHighResEntities) VoxelEliteEnemyRasterizer.HI_H else VoxelEliteEnemyRasterizer.SCRATCH_H
            var pooledBmp = elitePoolBitmaps[slot]
            if (pooledBmp == null || pooledBmp.isRecycled || elitePoolIsHi[slot] != useHighResEntities) {
                pooledBmp?.let { if (!it.isRecycled) it.recycle() }
                pooledBmp = Bitmap.createBitmap(needW, needH, Bitmap.Config.ARGB_8888)
                elitePoolBitmaps[slot] = pooledBmp
                elitePoolIsHi[slot] = useHighResEntities
                elitePoolIds[slot] = -1
                elitePoolKeys[slot] = Long.MIN_VALUE
            }
            if (elitePoolIds[slot] != elite.id || elitePoolKeys[slot] != poseKey) {
                val pixels = if (useHighResEntities) {
                    eliteEnemyRasterizer.rasterizeHighRes(
                        pose = elite.animPlayer.pose,
                        facingRight = elite.facingRight,
                        hitFlashAmount = hitFlash
                    )
                } else {
                    eliteEnemyRasterizer.rasterizeToScratch(
                        pose = elite.animPlayer.pose,
                        facingRight = elite.facingRight,
                        hitFlashAmount = hitFlash
                    )
                }
                pooledBmp.setPixels(pixels, 0, needW, 0, 0, needW, needH)
                elitePoolIds[slot] = elite.id
                elitePoolKeys[slot] = poseKey
            }
            val prevAlpha = dragonBitmapPaint.alpha
            if (corpseFade < 1f) {
                dragonBitmapPaint.alpha = (corpseFade * 255f).roundToInt().coerceIn(0, 255)
            }
            canvas.drawBitmap(
                pooledBmp,
                if (useHighResEntities) eliteHiSrcRect else eliteScratchSrcRect,
                dstRectF,
                dragonBitmapPaint
            )
            dragonBitmapPaint.alpha = prevAlpha

            if (elite.lifecycleState == EliteEnemyLifecycleState.ALIVE) {
                val barW = 22f * scaleX
                val barH = 2.6f * scaleY
                val bx = (eliteX + elite.width * 0.5f - camX) * scaleX - barW * 0.5f
                val by = (eliteY - 6.5f - camY) * scaleY
                fillPaint.color = 0xCC11090E.toInt()
                canvas.drawRect(bx - 0.8f * scaleX, by - 0.8f * scaleY, bx + barW + 0.8f * scaleX, by + barH + 0.8f * scaleY, fillPaint)
                fillPaint.color = 0xFFE32638.toInt()
                val fillW = barW * (elite.hp.toFloat() / elite.maxHp.toFloat()).coerceIn(0f, 1f)
                canvas.drawRect(bx, by, bx + fillW, by + barH, fillPaint)
            }
        }
    }

    private fun acquirePoolSlot(
        entityId: Int,
        poolIds: IntArray,
        poolLastUsed: LongArray,
        poolSize: Int
    ): Int {
        var freeSlot = -1
        var oldestSlot = 0
        var oldestSeq = Long.MAX_VALUE
        for (i in 0 until poolSize) {
            val id = poolIds[i]
            if (id == entityId) {
                poolLastUsed[i] = ++poolUsageSeq
                return i
            }
            if (id == -1 && freeSlot == -1) {
                freeSlot = i
            }
            val seq = poolLastUsed[i]
            if (seq < oldestSeq) {
                oldestSeq = seq
                oldestSlot = i
            }
        }
        val chosen = if (freeSlot >= 0) freeSlot else oldestSlot
        poolLastUsed[chosen] = ++poolUsageSeq
        return chosen
    }

    private fun drawDragonKing25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        settings: GraphicsSettingsState,
        shadowTier: ShadowTier
    ) {
        if (engine.isDead) return
        val adv = settings.advanced
        val lighting = adv.lightingQuality
        val texTier = adv.textureQuality

        val drawDragonX = engine.renderDragonX
        val drawDragonY = engine.renderDragonY

        // Tiered Dragon ground shadow (with airborne raycast height projection on HIGH / ULTRA shadow tiers)
        if (shadowTier != ShadowTier.NONE) {
            val dragonMidX = drawDragonX + GameConstants.DRAGON_WIDTH * 0.5f
            val dragonBottomY = drawDragonY + GameConstants.DRAGON_HEIGHT
            if (engine.onGround) {
                val cx = (dragonMidX - camX) * scaleX
                val cy = (dragonBottomY - camY) * scaleY
                if (shadowTier >= ShadowTier.MEDIUM) {
                    fillPaint.color = if (shadowTier == ShadowTier.ULTRA) 0x52140C1C else 0x42140C1C
                    shadowRectF.set(cx - 10.5f * scaleX, cy - 2.1f * scaleY, cx + 10.5f * scaleX, cy + 2.9f * scaleY)
                    canvas.drawOval(shadowRectF, fillPaint)
                }
                fillPaint.color = when (shadowTier) {
                    ShadowTier.ULTRA -> 0x90140C1C.toInt()
                    ShadowTier.HIGH -> 0x80140C1C.toInt()
                    else -> 0x6A140C1C
                }
                shadowRectF.set(cx - 8f * scaleX, cy - 1.5f * scaleY, cx + 8f * scaleX, cy + 2.2f * scaleY)
                canvas.drawOval(shadowRectF, fillPaint)
            } else if (shadowTier >= ShadowTier.HIGH) {
                val ts = GameConstants.TILE_SIZE
                val col = (dragonMidX / ts).toInt().coerceIn(0, engine.levelCols - 1)
                val startRow = (dragonBottomY / ts).toInt().coerceIn(0, engine.levelRows - 1)
                var groundTopY = -1f
                for (r in startRow until engine.levelRows) {
                    if (engine.grid[r][col].solid) {
                        groundTopY = (r * ts).toFloat()
                        break
                    }
                }
                if (groundTopY > dragonBottomY) {
                    val dist = (groundTopY - dragonBottomY).coerceIn(0f, 78f)
                    val t = 1f - (dist / 78f)
                    if (t > 0.1f) {
                        val cx = (dragonMidX - camX) * scaleX
                        val cy = (groundTopY - camY) * scaleY
                        val rx = (4.5f + 4.2f * t) * scaleX
                        val maxA = if (shadowTier == ShadowTier.ULTRA) 110f else 95f
                        val alpha = (maxA * t).toInt().coerceIn(12, 110)
                        fillPaint.color = (alpha shl 24) or 0x140C1C
                        shadowRectF.set(cx - rx, cy - 1.2f * scaleY, cx + rx, cy + 1.8f * scaleY)
                        canvas.drawOval(shadowRectF, fillPaint)
                    }
                }
            }
        }

        if (engine.invulnTimer > 0f && ((engine.animTime * 18f).toInt() % 2 == 0)) {
            return
        }

        val isFireBlast = engine.fireTimer > 0f || engine.fireBlastTimer > 0f
        val isBigFireBlast = engine.fireBlastTimer > 0f
        val isMouthOpen = isFireBlast || engine.ambientMouthOpen
        engine.dragonModel.mouthOffsetPx(engine.facingRight, mouthOffsetScratch)
        val mouthScreenX = (drawDragonX + mouthOffsetScratch[0] - camX) * scaleX
        val mouthScreenY = (drawDragonY + mouthOffsetScratch[1] - camY) * scaleY

        if (lighting >= LightingTier.MEDIUM || adv.postProcessing.bloom != BloomLevel.OFF) {
            val glowMul = when (lighting) {
                LightingTier.LOW -> 0.72f
                LightingTier.MEDIUM -> 1.0f
                LightingTier.HIGH -> 1.25f
                LightingTier.ULTRA -> 1.42f
            } * if (settings.effectiveUseHdrPipeline) 1.15f else 1.0f
            if (isBigFireBlast) {
                drawSoftGlow25D(canvas, mouthScreenX, mouthScreenY, 27f * scaleX * glowMul, PixelPalette.FIRE_YELLOW, 168)
            } else if (isFireBlast) {
                drawSoftGlow25D(canvas, mouthScreenX, mouthScreenY, 19f * scaleX * glowMul, PixelPalette.FIRE_ORANGE, 138)
            } else if (isMouthOpen) {
                drawSoftGlow25D(canvas, mouthScreenX, mouthScreenY, 9f * scaleX * glowMul, PixelPalette.FIRE_YELLOW, 72)
            }
        }

        if (engine.tailSwipeTimer > 0f) {
            val swipeNorm = (1f - (engine.tailSwipeTimer / GameConstants.TAIL_SWIPE_DURATION)).coerceIn(0f, 1f)
            val ringCenterX = (drawDragonX + GameConstants.DRAGON_WIDTH * 0.5f - camX) * scaleX
            val ringCenterY = (drawDragonY + GameConstants.DRAGON_HEIGHT * 0.55f - camY) * scaleY
            val ringRadiusX = (14f + swipeNorm * (GameConstants.TAIL_SWIPE_RADIUS - 12f)) * scaleX
            val ringRadiusY = ringRadiusX * 0.52f
            val ringAlpha = ((1f - swipeNorm) * 205f).toInt().coerceIn(0, 210)
            if (ringAlpha > 8) {
                strokePaint.style = android.graphics.Paint.Style.STROKE
                strokePaint.strokeWidth = (2.6f - swipeNorm * 1.1f).coerceAtLeast(1.1f) * scaleX
                strokePaint.color = (ringAlpha shl 24) or (PixelPalette.DRAGON_GOLD_LIGHT and 0x00FFFFFF)
                shadowRectF.set(
                    ringCenterX - ringRadiusX,
                    ringCenterY - ringRadiusY,
                    ringCenterX + ringRadiusX,
                    ringCenterY + ringRadiusY
                )
                canvas.drawOval(shadowRectF, strokePaint)
                strokePaint.color = ((ringAlpha * 2 / 3) shl 24) or (PixelPalette.FIRE_ORANGE and 0x00FFFFFF)
                strokePaint.strokeWidth = 1.4f * scaleX
                shadowRectF.inset(ringRadiusX * 0.16f, ringRadiusY * 0.16f)
                canvas.drawOval(shadowRectF, strokePaint)
            }
        }

        val vx = drawDragonX + GameConstants.DRAGON_WIDTH * 0.5f - 24f
        val vy = drawDragonY + GameConstants.DRAGON_HEIGHT - 33f
        dstRectF.set(
            vx = vx, vy = vy, vw = 48f, vh = 38f,
            camX = camX, camY = camY, scaleX = scaleX, scaleY = scaleY
        )

        val bmp: Bitmap
        val srcRectUsed: Rect
        when (texTier) {
            TextureQualityTier.LOW -> {
                val scratchPixels = dragonRasterizer.rasterizeToScratch(engine.dragonModel, engine.facingRight)
                val targetBmp = scratchDragonBitmap?.takeIf { !it.isRecycled } ?: Bitmap.createBitmap(
                    VoxelDragonRasterizer.SCRATCH_W,
                    VoxelDragonRasterizer.SCRATCH_H,
                    Bitmap.Config.ARGB_8888
                ).also {
                    scratchDragonBitmap = it
                    lastUploadedDragonScratchVer = -1L
                }
                val ver = dragonRasterizer.cacheVersion(0)
                if (lastUploadedDragonScratchVer != ver) {
                    targetBmp.setPixels(
                        scratchPixels, 0, VoxelDragonRasterizer.SCRATCH_W, 0, 0,
                        VoxelDragonRasterizer.SCRATCH_W, VoxelDragonRasterizer.SCRATCH_H
                    )
                    lastUploadedDragonScratchVer = ver
                }
                bmp = targetBmp
                srcRectUsed = dragonScratchSrcRect
            }
            TextureQualityTier.MEDIUM, TextureQualityTier.HIGH -> {
                val hiPixels = dragonRasterizer.rasterizeHighRes(engine.dragonModel, engine.facingRight)
                val targetBmp = hiDragonBitmap?.takeIf { !it.isRecycled } ?: Bitmap.createBitmap(
                    VoxelDragonRasterizer.HI_W,
                    VoxelDragonRasterizer.HI_H,
                    Bitmap.Config.ARGB_8888
                ).also {
                    hiDragonBitmap = it
                    lastUploadedDragonHiVer = -1L
                }
                val ver = dragonRasterizer.cacheVersion(1)
                if (lastUploadedDragonHiVer != ver) {
                    targetBmp.setPixels(
                        hiPixels, 0, VoxelDragonRasterizer.HI_W, 0, 0,
                        VoxelDragonRasterizer.HI_W, VoxelDragonRasterizer.HI_H
                    )
                    lastUploadedDragonHiVer = ver
                }
                bmp = targetBmp
                srcRectUsed = dragonHiSrcRect
            }
            TextureQualityTier.ULTRA -> {
                val ultraPixels = dragonRasterizer.rasterizeUltraRes(
                    model = engine.dragonModel,
                    facingRight = engine.facingRight,
                    heroThreeQuarter = false
                )
                val targetBmp = ultraDragonBitmap?.takeIf { !it.isRecycled } ?: Bitmap.createBitmap(
                    VoxelDragonRasterizer.ULTRA_W,
                    VoxelDragonRasterizer.ULTRA_H,
                    Bitmap.Config.ARGB_8888
                ).also {
                    ultraDragonBitmap = it
                    lastUploadedDragonUltraVer = -1L
                }
                val ver = dragonRasterizer.cacheVersion(2)
                if (lastUploadedDragonUltraVer != ver) {
                    targetBmp.setPixels(
                        ultraPixels, 0, VoxelDragonRasterizer.ULTRA_W, 0, 0,
                        VoxelDragonRasterizer.ULTRA_W, VoxelDragonRasterizer.ULTRA_H
                    )
                    lastUploadedDragonUltraVer = ver
                }
                bmp = targetBmp
                srcRectUsed = dragonUltraSrcRect
            }
        }

        // Velocity-driven Motion Blur ghost trail when enabled
        if (adv.postProcessing.motionBlur && (abs(engine.dragonVx) > 95f || abs(engine.dragonVy) > 150f)) {
            val trailDx = (-engine.dragonVx * 0.014f).coerceIn(-4.5f, 4.5f) * scaleX
            val trailDy = (-engine.dragonVy * 0.008f).coerceIn(-3.0f, 3.0f) * scaleY
            val prevAlpha = dragonBitmapPaint.alpha
            dragonBitmapPaint.alpha = 56
            shadowRectF.set(
                dstRectF.left + trailDx,
                dstRectF.top + trailDy,
                dstRectF.right + trailDx,
                dstRectF.bottom + trailDy
            )
            canvas.drawBitmap(bmp, srcRectUsed, shadowRectF, dragonBitmapPaint)
            dragonBitmapPaint.alpha = prevAlpha
        }

        canvas.drawBitmap(bmp, srcRectUsed, dstRectF, dragonBitmapPaint)
    }

    private fun drawParticles25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        settings: GraphicsSettingsState
    ) {
        val adv = settings.advanced
        val particleTier = adv.particleQuality
        val bloom = adv.postProcessing.bloom
        // Pass 1: Smooth radial glows behind flames & sparks
        if (particleTier >= ParticleTier.HIGH && bloom != BloomLevel.OFF) {
            val drawAllFlames = particleTier == ParticleTier.ULTRA
            val bloomMul = if (bloom == BloomLevel.HIGH) 1.18f else 0.92f
            for (i in engine.particles.indices) {
                val p = engine.particles[i]
                if (!p.active) continue
                if (p.kind == ParticleKind.FLAME && (p.isFireBlast || drawAllFlames || (i and 1) == 0)) {
                    val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
                    val peakAlpha = (if (p.isFireBlast) 115f else if (drawAllFlames) 88f else 72f) * bloomMul
                    val alpha = ((1f - progress) * peakAlpha).toInt().coerceIn(0, 145)
                    if (alpha > 8) {
                        val glowRad = if (p.isFireBlast) 14.5f else if (drawAllFlames) 10.5f else 9f
                        val glowColor = if (p.isFireBlast && progress < 0.35f) PixelPalette.FIRE_YELLOW else PixelPalette.FIRE_ORANGE
                        drawSoftGlow25D(
                            canvas,
                            (p.x + p.size * 0.5f - camX) * scaleX,
                            (p.y + p.size * 0.5f - camY) * scaleY,
                            glowRad * scaleX * bloomMul,
                            glowColor,
                            alpha
                        )
                    }
                } else if (p.kind == ParticleKind.AMBIENT_SPARK) {
                    val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
                    val alpha = ((1f - progress) * 56f * bloomMul).toInt().coerceIn(0, 74)
                    if (alpha > 6) {
                        drawSoftGlow25D(
                            canvas,
                            (p.x - camX) * scaleX,
                            (p.y - camY) * scaleY,
                            6f * scaleX,
                            PixelPalette.FIRE_YELLOW,
                            alpha
                        )
                    }
                }
            }
        }

        // Pass 2: Tiered 2.5D particle cubes (Low / Medium / High / Ultra)
        for (i in engine.particles.indices) {
            val p = engine.particles[i]
            if (!p.active) continue

            when (particleTier) {
                ParticleTier.LOW -> {
                    if (p.kind == ParticleKind.FLAME) {
                        if ((i and 1) != 0) continue
                    } else if (i % 3 != 0) {
                        continue
                    }
                }
                ParticleTier.MEDIUM -> {
                    if ((p.kind == ParticleKind.SMOKE || p.kind == ParticleKind.AMBIENT_SPARK) && i % 3 == 2) {
                        continue
                    }
                }
                ParticleTier.HIGH, ParticleTier.ULTRA -> Unit
            }

            val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
            val px = (p.x - camX) * scaleX
            val py = (p.y - camY) * scaleY
            val pw = p.size * scaleX
            val ph = p.size * scaleY

            if (p.kind == ParticleKind.SMOKE) {
                val alpha = ((1f - progress) * 145f).toInt().coerceIn(0, 255)
                fillPaint.color = (alpha shl 24) or (PixelPalette.FIRE_SMOKE and 0x00FFFFFF)
                canvas.drawRect(px, py, px + pw, py + ph, fillPaint)
            } else {
                val color = when (p.kind) {
                    ParticleKind.FLAME -> when {
                        progress < 0.16f -> PixelPalette.FIRE_WHITE
                        progress < 0.38f -> PixelPalette.FIRE_YELLOW
                        progress < 0.68f -> PixelPalette.FIRE_ORANGE
                        progress < 0.86f -> PixelPalette.FIRE_RED
                        else -> PixelPalette.FIRE_CRIMSON
                    }
                    ParticleKind.AMBIENT_SPARK -> when {
                        progress < 0.35f -> PixelPalette.FIRE_WHITE
                        progress < 0.72f -> PixelPalette.FIRE_YELLOW
                        else -> PixelPalette.FIRE_ORANGE
                    }
                    ParticleKind.SPARK -> if (progress < 0.5f) PixelPalette.FIRE_YELLOW else PixelPalette.FIRE_ORANGE
                    ParticleKind.TAIL_SHOCK -> if (progress < 0.4f) PixelPalette.DRAGON_GOLD_LIGHT else PixelPalette.FIRE_ORANGE
                    ParticleKind.WOOD_ASH -> if (progress < 0.45f) PixelPalette.WOOD_LIGHT else PixelPalette.WOOD_DARK
                    ParticleKind.SMOKE -> PixelPalette.FIRE_SMOKE
                }
                fillPaint.color = color
                canvas.drawRect(px, py, px + pw, py + ph, fillPaint)
            }
        }
    }

    private fun drawEnvironmentalWeather25D(
        canvas: Canvas,
        renderW: Int,
        renderH: Int,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        animTime: Float,
        biome: LevelBiome,
        adv: AdvancedGraphicsSettings
    ) {
        val weatherTier = adv.environmentalEffects.weatherEffects
        val envParticleTier = adv.environmentalEffects.environmentalParticles
        if (weatherTier == EffectQualityTier.OFF && envParticleTier == EffectQualityTier.OFF) return

        val count = when {
            weatherTier == EffectQualityTier.HIGH || envParticleTier == EffectQualityTier.HIGH -> 18
            else -> 9
        }
        val isObsidian = biome == LevelBiome.OBSIDIAN_CRAGS
        val isCitadel = biome == LevelBiome.FORSAKEN_CITADEL
        val isAbyss = biome == LevelBiome.SHATTERED_ABYSS
        val isCrucible = biome == LevelBiome.CINDERHEART_CRUCIBLE
        val spanW = renderW.toFloat().coerceAtLeast(1f)
        val spanH = renderH.toFloat().coerceAtLeast(1f)

        for (i in 0 until count) {
            val seedX = (i * 97.3f + camX * 0.4f)
            val speedY = when {
                isCrucible -> -(22f + (i % 4) * 8f)
                isObsidian -> -(18f + (i % 4) * 7f)
                isAbyss -> -(12f + (i % 4) * 5f)
                isCitadel -> 10f + (i % 4) * 4f
                else -> 16f + (i % 4) * 6f
            }
            val xNorm = (((seedX - animTime * (12f + (i % 3) * 5f)) % virtualWidth + virtualWidth) % virtualWidth) / virtualWidth.toFloat()
            val yNorm = ((((i * 53.7f) + animTime * speedY) % virtualHeight + virtualHeight) % virtualHeight) / virtualHeight.toFloat()
            val px = xNorm * spanW
            val py = yNorm * spanH
            val sz = (if (i % 3 == 0) 2.2f else 1.4f) * scaleX
            val color = when {
                isCrucible -> if (i % 2 == 0) PixelPalette.CRUCIBLE_LAVA_CORE else PixelPalette.CRUCIBLE_EMBER_VEIN
                isObsidian -> if (i % 2 == 0) PixelPalette.FIRE_ORANGE else PixelPalette.ASH_RIM
                isAbyss -> if (i % 2 == 0) PixelPalette.ABYSS_ECLIPSE_RIM else PixelPalette.ABYSS_CLOUD_TOP
                isCitadel -> if (i % 3 == 0) PixelPalette.CITADEL_MOON_CORE else PixelPalette.CITADEL_CLOUD_TOP
                else -> if (i % 2 == 0) PixelPalette.LEAF_HIGHLIGHT else PixelPalette.CLOUD_HIGHLIGHT
            }
            val alpha = if (weatherTier == EffectQualityTier.HIGH) 145 else 95
            fillPaint.color = (alpha shl 24) or (color and 0x00FFFFFF)
            canvas.drawRect(px, py, px + sz, py + sz * (if (isObsidian || isAbyss || isCrucible) 1f else 0.7f), fillPaint)
        }
        @Suppress("UNUSED_VARIABLE")
        val unusedScale = scaleY
    }

    private fun drawGlideZones25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        if (engine.glideZones.isEmpty()) return
        for (gz in engine.glideZones) {
            if (gz.x + gz.width < camX || gz.x > camX + virtualWidth ||
                gz.y + gz.height < camY || gz.y > camY + virtualHeight
            ) continue
            val sx = (gz.x - camX) * scaleX
            val sy = (gz.y - camY) * scaleY
            val sw = gz.width * scaleX
            val sh = gz.height * scaleY
            fillPaint.color = 0x1640E8FF
            canvas.drawRect(sx, sy, sx + sw, sy + sh, fillPaint)
            strokePaint.color = 0x558BE9FD
            strokePaint.strokeWidth = 1.2f * scaleX
            for (i in 0..4) {
                val laneX = sx + sw * (0.14f + i * 0.18f)
                val flowOffset = ((engine.animTime * 28f + i * 19f) % gz.height) * scaleY
                val segY = sy + sh - flowOffset
                val topSegY = maxOf(sy, segY - 12f * scaleY)
                if (segY > sy) {
                    canvas.drawLine(laneX, segY, laneX, topSegY, strokePaint)
                }
            }
        }
    }

    private fun drawGroundCracks25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        for (c in engine.groundCrackPool.items) {
            if (!c.active) continue
            if (c.x + c.width < camX || c.x - c.width > camX + virtualWidth ||
                c.y + 18f < camY || c.y - 12f > camY + virtualHeight
            ) continue
            val fade = ((c.maxLife - c.life) / 2.5f).coerceIn(0f, 1f)
            val alpha = (fade * 215f).toInt().coerceIn(0, 215)
            val cx = (c.x - camX) * scaleX
            val cy = (c.y - camY) * scaleY
            val halfW = c.width * 0.5f * scaleX
            strokePaint.color = (alpha shl 24) or (PixelPalette.ABYSS_VEIN_CRIMSON and 0x00FFFFFF)
            strokePaint.strokeWidth = (1.1f + c.severity * 0.45f) * scaleY
            canvas.drawLine(cx - halfW, cy + 1f * scaleY, cx - halfW * 0.35f, cy + 4.2f * scaleY, strokePaint)
            canvas.drawLine(cx - halfW * 0.35f, cy + 4.2f * scaleY, cx + halfW * 0.25f, cy + 2.5f * scaleY, strokePaint)
            canvas.drawLine(cx + halfW * 0.25f, cy + 2.5f * scaleY, cx + halfW, cy + 5.5f * scaleY, strokePaint)
            strokePaint.color = (alpha shl 24) or (PixelPalette.OUTLINE and 0x00FFFFFF)
            strokePaint.strokeWidth = 0.9f * scaleY
            canvas.drawLine(cx - halfW * 0.7f, cy + 0.5f * scaleY, cx + halfW * 0.7f, cy + 2.2f * scaleY, strokePaint)
        }
    }

    private fun drawDestructibles25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        shadowTier: ShadowTier
    ) {
        if (engine.destructibles.isEmpty()) return
        val ex = 3.6f * scaleX
        val ey = -2.8f * scaleY
        for (obj in engine.destructibles) {
            if (!obj.isVisible) continue
            if (obj.x + obj.width + 8f < camX || obj.x - 8f > camX + virtualWidth ||
                obj.y + obj.height + 8f < camY || obj.y - 8f > camY + virtualHeight
            ) continue

            val rattleX = if (obj.shakeTimer > 0f) sin(engine.animTime * 58f + obj.id) * obj.shakeAmp else 0f
            val sx = (obj.x + rattleX - camX) * scaleX
            val sy = (obj.y - camY) * scaleY
            val pw = obj.width * scaleX
            val ph = obj.height * scaleY

            if (shadowTier != ShadowTier.NONE && obj.isFloatingPlatform) {
                fillPaint.color = 0x48140C1C
                canvas.drawRect(sx + 1f * scaleX, sy + ph, sx + pw + ex * 0.5f, sy + ph + 2.4f * scaleY, fillPaint)
            }

            val baseFront: Int
            val baseTop: Int
            val baseSide: Int
            when (obj.material) {
                DestructibleMaterial.WOOD, DestructibleMaterial.CRATE -> {
                    baseFront = PixelPalette.WOOD_MID
                    baseTop = PixelPalette.WOOD_HIGHLIGHT
                    baseSide = PixelPalette.WOOD_DARK
                }
                DestructibleMaterial.STONE -> {
                    baseFront = PixelPalette.ABYSS_STONE_MID
                    baseTop = PixelPalette.ABYSS_STONE_HIGHLIGHT
                    baseSide = PixelPalette.ABYSS_STONE_DARK
                }
                DestructibleMaterial.METAL -> {
                    baseFront = PixelPalette.STEEL_MID
                    baseTop = PixelPalette.STEEL_LIGHT
                    baseSide = PixelPalette.STEEL_DARK
                }
                DestructibleMaterial.ABYSSAL_CRYSTAL -> {
                    baseFront = PixelPalette.RUBY_GLOW
                    baseTop = PixelPalette.ABYSS_ECLIPSE_RIM
                    baseSide = PixelPalette.ABYSS_ECLIPSE_HALO
                }
            }

            val flash = obj.hitFlashTimer > 0f
            val frontCol = if (flash) PixelPalette.FIRE_WHITE else baseFront
            val topCol = if (flash) PixelPalette.FIRE_YELLOW else baseTop
            val sideCol = if (flash) PixelPalette.FIRE_ORANGE else baseSide

            if (obj.stage == DestructionStage.BREAKING) {
                val split = (1f - (obj.breakingTimer / obj.breakingDurationSec).coerceIn(0f, 1f)) * 4f * scaleX
                drawExtrudedBox25D(canvas, sx - split, sy + split * 0.4f, pw * 0.48f, ph, ex * 0.6f, ey * 0.6f, frontCol, topCol, sideCol)
                drawExtrudedBox25D(canvas, sx + pw * 0.52f + split, sy + split * 0.7f, pw * 0.48f, ph, ex * 0.6f, ey * 0.6f, frontCol, topCol, sideCol)
            } else {
                drawExtrudedBox25D(canvas, sx, sy, pw, ph, ex, ey, frontCol, topCol, sideCol)
            }

            if (obj.material == DestructibleMaterial.ABYSSAL_CRYSTAL) {
                drawSoftGlow25D(canvas, sx + pw * 0.5f, sy + ph * 0.5f, maxOf(pw, ph) * 0.7f, PixelPalette.ABYSS_ECLIPSE_RIM, 95)
            }

            // Multi-stage damage & fracture overlays
            if (obj.stage == DestructionStage.DAMAGED || obj.stage == DestructionStage.CRACKED || obj.stage == DestructionStage.BREAKING) {
                strokePaint.color = PixelPalette.OUTLINE
                strokePaint.strokeWidth = 1.2f * scaleX
                canvas.drawLine(sx + pw * 0.22f, sy + ph * 0.1f, sx + pw * 0.42f, sy + ph * 0.58f, strokePaint)
                canvas.drawLine(sx + pw * 0.42f, sy + ph * 0.58f, sx + pw * 0.34f, sy + ph * 0.92f, strokePaint)
            }
            if (obj.stage == DestructionStage.CRACKED || obj.stage == DestructionStage.BREAKING) {
                strokePaint.color = PixelPalette.CRACKED_FISSURE
                strokePaint.strokeWidth = 1.3f * scaleX
                canvas.drawLine(sx + pw * 0.66f, sy + ph * 0.08f, sx + pw * 0.54f, sy + ph * 0.52f, strokePaint)
                canvas.drawLine(sx + pw * 0.54f, sy + ph * 0.52f, sx + pw * 0.74f, sy + ph * 0.95f, strokePaint)
                canvas.drawLine(sx + pw * 0.15f, sy + ph * 0.5f, sx + pw * 0.85f, sy + ph * 0.44f, strokePaint)
            }
        }
    }

    private fun drawTrapMechanisms25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val alpha = engine.renderAlpha
        val ex = 2.8f * scaleX
        val ey = -2.2f * scaleY

        // 1. Pressure Plates
        for (plate in engine.pressurePlates) {
            val px = plate.col * ts
            val py = plate.row * ts
            if (px + ts < camX || px > camX + virtualWidth || py + ts < camY || py - ts > camY + virtualHeight) continue
            val sx = (px - camX) * scaleX
            val drop = if (plate.pressed) 2.2f else 0f
            val sy = (py + ts - 4.2f + drop - camY) * scaleY
            val pw = (ts - 2f) * scaleX
            val ph = (4.2f - drop * 0.7f) * scaleY
            drawExtrudedBox25D(
                canvas, sx + 1f * scaleX, sy, pw, ph, ex * 0.5f, ey * 0.5f,
                if (plate.pressed) PixelPalette.SHRINE_GLOW else PixelPalette.FIRE_ORANGE,
                if (plate.pressed) PixelPalette.GEM_WHITE else PixelPalette.DRAGON_GOLD_LIGHT,
                PixelPalette.STEEL_DARK
            )
            if (plate.detectsEnemies) {
                fillPaint.color = if (plate.pressed) PixelPalette.SHRINE_GLOW else PixelPalette.CRUCIBLE_LAVA_CORE
                canvas.drawRect(sx + pw * 0.3f, sy - 1.2f * scaleY, sx + pw * 0.7f, sy + 1.2f * scaleY, fillPaint)
            }
        }

        // 2. Timed Doors
        for (door in engine.timedDoors) {
            val dx = door.col * ts
            val topWorldY = door.topRow * ts
            val botWorldY = (door.bottomRow + 1) * ts
            if (dx + ts < camX || dx > camX + virtualWidth || botWorldY < camY || topWorldY > camY + virtualHeight) continue
            val sx = (dx + 2f - camX) * scaleX
            val topY = (topWorldY - camY) * scaleY
            val fullH = (botWorldY - topWorldY) * scaleY
            val visH = fullH * (1f - door.openProgress)
            if (visH > 1f) {
                drawExtrudedBox25D(
                    canvas, sx, topY, 12f * scaleX, visH, ex * 0.7f, ey * 0.7f,
                    PixelPalette.STEEL_DARK, PixelPalette.STEEL_LIGHT, PixelPalette.OUTLINE
                )
                fillPaint.color = if (door.isOpen) PixelPalette.SHRINE_GLOW else PixelPalette.ABYSS_VEIN_CRIMSON
                canvas.drawRect(sx + 4f * scaleX, topY + visH * 0.42f, sx + 8f * scaleX, topY + visH * 0.56f, fillPaint)
            }
            if (door.isOpen && door.remainingRatio > 0f) {
                val barW = 14f * scaleX
                fillPaint.color = 0xAA100814.toInt()
                canvas.drawRect(sx - 1f * scaleX, topY - 5f * scaleY, sx - 1f * scaleX + barW, topY - 2f * scaleY, fillPaint)
                fillPaint.color = PixelPalette.SHRINE_GLOW
                canvas.drawRect(sx - 1f * scaleX, topY - 5f * scaleY, sx - 1f * scaleX + barW * door.remainingRatio, topY - 2f * scaleY, fillPaint)
            }
        }

        // 3. Timed Crushers & Moving Walls
        for (cr in engine.trapCrushers) {
            val cx = cr.prevX + (cr.x - cr.prevX) * alpha
            val cy = cr.prevY + (cr.y - cr.prevY) * alpha
            if (cx + cr.width + 24f < camX || cx - 24f > camX + virtualWidth ||
                cy + cr.height + 24f < camY || cy - 24f > camY + virtualHeight
            ) continue
            val shakeX = if (cr.phase == CrusherPhase.TELEGRAPH_SHAKE) sin(engine.animTime * 64f + cr.id) * 1.4f else 0f
            val sx = (cx + shakeX - camX) * scaleX
            val sy = (cy - camY) * scaleY
            val pw = cr.width * scaleX
            val ph = cr.height * scaleY

            drawExtrudedBox25D(
                canvas, sx, sy, pw, ph, ex, ey,
                if (cr.phase == CrusherPhase.TELEGRAPH_SHAKE) PixelPalette.ABYSS_VEIN_CRIMSON else PixelPalette.ABYSS_STONE_MID,
                PixelPalette.STEEL_LIGHT,
                PixelPalette.ABYSS_STONE_DARK
            )
            // Crimson danger teeth
            fillPaint.color = PixelPalette.STEEL_BRIGHT
            if (cr.horizontal) {
                val edgeX = if (cr.directionSign >= 0f) sx + pw else sx - 3f * scaleX
                canvas.drawRect(edgeX, sy + 2f * scaleY, edgeX + 3f * scaleX, sy + ph - 2f * scaleY, fillPaint)
            } else {
                canvas.drawRect(sx + 2f * scaleX, sy + ph, sx + pw - 2f * scaleX, sy + ph + 3f * scaleY, fillPaint)
            }
        }

        // 4. Hidden Blades
        for (blade in engine.hiddenBlades) {
            if (blade.x + blade.width < camX || blade.x > camX + virtualWidth ||
                blade.y + 8f < camY || blade.y - blade.maxHeight - 8f > camY + virtualHeight
            ) continue
            val sx = (blade.x - camX) * scaleX
            val baseY = (blade.y - camY) * scaleY
            val bw = blade.width * scaleX
            // Recessed slit on floor
            fillPaint.color = PixelPalette.OUTLINE
            canvas.drawRect(sx, baseY - 2f * scaleY, sx + bw, baseY + 1f * scaleY, fillPaint)

            if (blade.phase == HiddenBladePhase.WARNING_GLINT) {
                val pulse = 0.55f + 0.45f * sin(engine.animTime * 28f)
                fillPaint.color = ((225 * pulse).toInt().coerceIn(80, 240) shl 24) or (PixelPalette.ABYSS_VEIN_CRIMSON and 0x00FFFFFF)
                canvas.drawRect(sx + bw * 0.2f, baseY - 4f * scaleY, sx + bw * 0.8f, baseY, fillPaint)
            }
            if (blade.extensionRatio > 0.05f) {
                val h = blade.maxHeight * blade.extensionRatio * scaleY
                val spikes = 3
                val spikeW = bw / spikes
                for (s in 0 until spikes) {
                    val bx = sx + s * spikeW
                    workPath.reset()
                    workPath.moveTo(bx, baseY)
                    workPath.lineTo(bx + spikeW * 0.5f, baseY - h)
                    workPath.lineTo(bx + spikeW, baseY)
                    workPath.close()
                    fillPaint.color = PixelPalette.STEEL_BRIGHT
                    canvas.drawPath(workPath, fillPaint)
                }
            }
        }

        // 5. Rotating Saw Blades
        for (saw in engine.rotatingBlades) {
            val bx = saw.prevX + (saw.x - saw.prevX) * alpha
            val by = saw.prevY + (saw.y - saw.prevY) * alpha
            if (bx + saw.radius + 16f < camX || bx - saw.radius - 16f > camX + virtualWidth ||
                by + saw.radius + 16f < camY || by - saw.radius - 16f > camY + virtualHeight
            ) continue

            // Rail track
            strokePaint.color = 0x883D3856.toInt()
            strokePaint.strokeWidth = 1.6f * scaleX
            canvas.drawLine(
                (saw.minX - camX) * scaleX, (saw.minY - camY) * scaleY,
                (saw.maxX - camX) * scaleX, (saw.maxY - camY) * scaleY, strokePaint
            )

            val scx = (bx - camX) * scaleX
            val scy = (by - camY) * scaleY
            val rad = saw.radius * scaleX
            fillPaint.color = PixelPalette.OUTLINE
            canvas.drawCircle(scx, scy, rad * 1.08f, fillPaint)
            fillPaint.color = PixelPalette.STEEL_LIGHT
            canvas.drawCircle(scx, scy, rad * 0.88f, fillPaint)

            strokePaint.color = PixelPalette.ABYSS_VEIN_CRIMSON
            strokePaint.strokeWidth = 1.8f * scaleX
            for (t in 0 until 4) {
                val a = saw.angleRad + t * (kotlin.math.PI.toFloat() * 0.5f)
                val dx = cos(a) * rad * 1.15f
                val dy = sin(a) * rad * 1.15f
                canvas.drawLine(scx - dx, scy - dy, scx + dx, scy + dy, strokePaint)
            }
            fillPaint.color = PixelPalette.ABYSS_ECLIPSE_CORE
            canvas.drawCircle(scx, scy, rad * 0.28f, fillPaint)
        }
    }

    private fun drawCrucibleMechanics25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val alpha = engine.renderAlpha
        val ex = 2.8f * scaleX
        val ey = -2.2f * scaleY

        // 1. Thermal Updraft Columns
        for (uz in engine.thermalUpdrafts) {
            if (uz.x + uz.width < camX || uz.x > camX + virtualWidth ||
                uz.y + uz.height < camY || uz.y > camY + virtualHeight
            ) continue
            val sx = (uz.x - camX) * scaleX
            val sy = (uz.y - camY) * scaleY
            val sw = uz.width * scaleX
            val sh = uz.height * scaleY
            fillPaint.color = 0x1CFF5722
            canvas.drawRect(sx, sy, sx + sw, sy + sh, fillPaint)
            strokePaint.color = 0x77FF9100
            strokePaint.strokeWidth = 1.3f * scaleY
            val scroll = (engine.animTime * 42f) % 20f
            var ry = uz.y + uz.height - 8f - scroll
            while (ry > uz.y + 6f) {
                val screenRy = (ry - camY) * scaleY
                val midX = sx + sw * 0.5f
                val arm = (sw * 0.26f).coerceAtMost(9f * scaleX)
                canvas.drawLine(midX - arm, screenRy + 3f * scaleY, midX, screenRy, strokePaint)
                canvas.drawLine(midX, screenRy, midX + arm, screenRy + 3f * scaleY, strokePaint)
                ry -= 20f
            }
        }

        // 2. Redirectable Lava Channels
        for (ch in engine.lavaChannels) {
            if (ch.x + ch.width < camX || ch.x > camX + virtualWidth ||
                ch.y + ch.height + 8f < camY || ch.y - 8f > camY + virtualHeight
            ) continue
            val sx = (ch.x - camX) * scaleX
            val sw = ch.width * scaleX
            val baseBot = (ch.y + ch.height - camY) * scaleY
            val bedTop = (ch.y + ch.height * 0.72f - camY) * scaleY
            fillPaint.color = PixelPalette.CRUCIBLE_SLAG_COLD
            canvas.drawRect(sx, bedTop, sx + sw, baseBot, fillPaint)

            if (ch.fillLevel > 0.04f) {
                val fillH = ch.height * ch.fillLevel * scaleY
                val topY = baseBot - fillH
                fillPaint.color = if (ch.isLethal) PixelPalette.CRUCIBLE_LAVA_DEEP else 0xAA802214.toInt()
                canvas.drawRect(sx, topY, sx + sw, baseBot, fillPaint)
                fillPaint.color = if (ch.isLethal) PixelPalette.CRUCIBLE_LAVA_BRIGHT else PixelPalette.FIRE_ORANGE
                canvas.drawRect(sx, topY, sx + sw, topY + (3.2f * scaleY).coerceAtMost(fillH), fillPaint)
                // Pulsing magma surface cells
                val seg = 10f
                var wx = ch.x + 2f
                while (wx < ch.x + ch.width - 6f) {
                    val pulse = 0.5f + 0.5f * sin(engine.animTime * 5.2f + wx * 0.25f)
                    if (pulse > 0.55f) {
                        fillPaint.color = PixelPalette.CRUCIBLE_LAVA_CORE
                        val cellX = (wx - camX) * scaleX
                        canvas.drawRect(cellX, topY, cellX + 4.5f * scaleX, topY + 1.8f * scaleY, fillPaint)
                    }
                    wx += seg
                }
            }
        }

        // 3. Sluice Gates & Switches
        for (gate in engine.sluiceGates) {
            if (gate.x + gate.width + 8f < camX || gate.x - 8f > camX + virtualWidth ||
                gate.y + gate.height + 8f < camY || gate.y - 8f > camY + virtualHeight
            ) continue
            val sx = (gate.x - camX) * scaleX
            val sy = (gate.y - camY) * scaleY
            val gw = gate.width * scaleX
            val fullH = gate.height * scaleY
            val closedH = fullH * (1f - gate.openProgress)
            // Side guide rails
            fillPaint.color = PixelPalette.CRUCIBLE_MORTAR
            canvas.drawRect(sx - 1.5f * scaleX, sy, sx + 1.5f * scaleX, sy + fullH, fillPaint)
            canvas.drawRect(sx + gw - 1.5f * scaleX, sy, sx + gw + 1.5f * scaleX, sy + fullH, fillPaint)
            if (closedH > 1.5f) {
                drawExtrudedBox25D(
                    canvas, sx, sy, gw, closedH, ex * 0.6f, ey * 0.6f,
                    PixelPalette.STEEL_DARK, PixelPalette.STEEL_LIGHT, PixelPalette.CRUCIBLE_MORTAR
                )
            }
        }

        for (sw in engine.sluiceSwitches) {
            val wx = sw.col * ts
            val wy = sw.row * ts
            if (wx + ts + 8f < camX || wx - 8f > camX + virtualWidth ||
                wy + ts + 8f < camY || wy - 8f > camY + virtualHeight
            ) continue
            val sx = (wx - camX) * scaleX
            val sy = (wy - camY) * scaleY
            drawExtrudedBox25D(
                canvas, sx + 3f * scaleX, sy + 10f * scaleY, 10f * scaleX, 6f * scaleY,
                ex * 0.5f, ey * 0.5f,
                PixelPalette.CRUCIBLE_STONE_MID, PixelPalette.CRUCIBLE_STONE_HIGHLIGHT, PixelPalette.CRUCIBLE_MORTAR
            )
            val leverX = if (sw.toggled) sx + 10f * scaleX else sx + 4f * scaleX
            strokePaint.color = PixelPalette.STEEL_LIGHT
            strokePaint.strokeWidth = 2.0f * scaleX
            canvas.drawLine(sx + 8f * scaleX, sy + 10f * scaleY, leverX, sy + 3f * scaleY, strokePaint)
            fillPaint.color = if (sw.toggled) PixelPalette.SHRINE_GLOW else PixelPalette.CRUCIBLE_LAVA_CORE
            canvas.drawCircle(leverX, sy + 3f * scaleY, 2.4f * scaleX, fillPaint)
        }

        // 4. Timed Steam & Fire Vents
        for (vent in engine.steamVents) {
            if (vent.x + vent.width + 8f < camX || vent.x - 8f > camX + virtualWidth ||
                vent.nozzleY + 12f < camY || vent.nozzleY - vent.jetHeight - 12f > camY + virtualHeight
            ) continue
            val sx = (vent.x - camX) * scaleX
            val ny = (vent.nozzleY - camY) * scaleY
            val vw = vent.width * scaleX
            drawExtrudedBox25D(
                canvas, sx, ny - 3f * scaleY, vw, 4f * scaleY, ex * 0.5f, ey * 0.5f,
                PixelPalette.STEEL_MID, PixelPalette.STEEL_BRIGHT, PixelPalette.CRUCIBLE_MORTAR
            )
            when (vent.phase) {
                SteamVentPhase.WARNING -> {
                    val pulse = 0.5f + 0.5f * sin(engine.animTime * 26f)
                    fillPaint.color = ((180 * pulse).toInt().coerceIn(60, 210) shl 24) or
                        ((if (vent.isFireVent) PixelPalette.CRUCIBLE_LAVA_CORE else 0xFFDCE8F5.toInt()) and 0x00FFFFFF)
                    canvas.drawRect(sx + 2f * scaleX, ny - 8f * scaleY, sx + vw - 2f * scaleX, ny - 3f * scaleY, fillPaint)
                }
                SteamVentPhase.ACTIVE -> {
                    val h = vent.jetHeight * vent.jetRatio * scaleY
                    val outerCol = if (vent.isFireVent) PixelPalette.FIRE_RED else 0xAA8DA4BF.toInt()
                    val coreCol = if (vent.isFireVent) PixelPalette.CRUCIBLE_LAVA_CORE else 0xDDECF4FA.toInt()
                    fillPaint.color = outerCol
                    canvas.drawRect(sx + 1f * scaleX, ny - 3f * scaleY - h, sx + vw - 1f * scaleX, ny - 3f * scaleY, fillPaint)
                    fillPaint.color = coreCol
                    canvas.drawRect(sx + 3.5f * scaleX, ny - 3f * scaleY - h * 0.92f, sx + vw - 3.5f * scaleX, ny - 3f * scaleY, fillPaint)
                }
                SteamVentPhase.IDLE -> Unit
            }
        }

        // 5. Moving Forge Carts
        for (cart in engine.forgeCarts) {
            val cx = cart.renderPrevX + (cart.x - cart.renderPrevX) * alpha
            if (cart.maxX + cart.width + 12f < camX || cart.minX - 12f > camX + virtualWidth ||
                cart.y + 12f < camY || cart.y - cart.height - 16f > camY + virtualHeight
            ) continue
            // Steel rail
            val railY = (cart.y - camY) * scaleY
            strokePaint.color = PixelPalette.STEEL_MID
            strokePaint.strokeWidth = 1.6f * scaleY
            canvas.drawLine(
                (cart.minX - camX) * scaleX, railY - 1f * scaleY,
                (cart.maxX + cart.width - camX) * scaleX, railY - 1f * scaleY, strokePaint
            )

            val sx = (cx - camX) * scaleX
            val cartTopY = (cart.y - cart.height - camY) * scaleY
            val cw = cart.width * scaleX
            val ch = (cart.height - 3f) * scaleY
            drawExtrudedBox25D(
                canvas, sx, cartTopY, cw, ch, ex * 0.7f, ey * 0.7f,
                PixelPalette.STEEL_DARK, PixelPalette.STEEL_LIGHT, PixelPalette.CRUCIBLE_MORTAR
            )
            // Glowing slag load inside cart
            fillPaint.color = PixelPalette.CRUCIBLE_LAVA_BRIGHT
            canvas.drawRect(sx + 3f * scaleX, cartTopY - 1.5f * scaleY, sx + cw - 3f * scaleX, cartTopY + 1.5f * scaleY, fillPaint)
            // Warning telegraph light
            if (cart.phase == ForgeCartPhase.WARNING) {
                val blink = sin(engine.animTime * 22f) > 0f
                fillPaint.color = if (blink) PixelPalette.CRUCIBLE_LAVA_CORE else PixelPalette.FIRE_RED
                canvas.drawCircle(sx + cw * 0.5f, cartTopY - 4f * scaleY, 2.4f * scaleX, fillPaint)
            }
            // Spinning wheels
            val wheelR = 2.6f * scaleX
            val wy = railY - 1.8f * scaleY
            fillPaint.color = PixelPalette.STEEL_LIGHT
            canvas.drawCircle(sx + 4.5f * scaleX, wy, wheelR, fillPaint)
            canvas.drawCircle(sx + cw - 4.5f * scaleX, wy, wheelR, fillPaint)
        }

        // 6. Giant Rotating Forge Hammer (head-only hitbox matching visual head)
        for (h in engine.rotatingHammers) {
            val hxWorld = h.renderPrevHeadX + (h.headCenterX - h.renderPrevHeadX) * alpha
            val hyWorld = h.renderPrevHeadY + (h.headCenterY - h.renderPrevHeadY) * alpha
            val bound = h.armLengthPx + h.headWidth + 16f
            if (h.pivotX + bound < camX || h.pivotX - bound > camX + virtualWidth ||
                h.pivotY + bound < camY || h.pivotY - bound > camY + virtualHeight
            ) continue

            val px = (h.pivotX - camX) * scaleX
            val py = (h.pivotY - camY) * scaleY
            val hx = (hxWorld - camX) * scaleX
            val hy = (hyWorld - camY) * scaleY

            if (h.isWarningSweep) {
                strokePaint.color = 0x55FF3D1F
                strokePaint.strokeWidth = 2.2f * scaleX
                val r = h.armLengthPx * scaleX
                shadowRectF.set(px - r, py - r, px + r, py + r)
                canvas.drawArc(shadowRectF, 25f, 130f, false, strokePaint)
            }

            // Heavy steel shaft (harmless)
            strokePaint.color = PixelPalette.STEEL_MID
            strokePaint.strokeWidth = 3.2f * scaleX
            canvas.drawLine(px, py, hx, hy, strokePaint)

            // Pivot axle hub (harmless)
            fillPaint.color = PixelPalette.STEEL_BRIGHT
            canvas.drawCircle(px, py, 4.2f * scaleX, fillPaint)

            // Lethal massive forge hammer head
            val hw = h.headWidth * scaleX
            val hh = h.headHeight * scaleY
            drawExtrudedBox25D(
                canvas,
                hx - hw * 0.5f,
                hy - hh * 0.5f,
                hw,
                hh,
                ex * 0.8f,
                ey * 0.8f,
                if (h.isWarningSweep) PixelPalette.CRUCIBLE_TURF_BRIGHT else PixelPalette.STEEL_DARK,
                PixelPalette.STEEL_LIGHT,
                PixelPalette.CRUCIBLE_MORTAR
            )
            fillPaint.color = PixelPalette.CRUCIBLE_EMBER_VEIN
            canvas.drawRect(hx - hw * 0.35f, hy - hh * 0.18f, hx + hw * 0.35f, hy + hh * 0.18f, fillPaint)
        }
    }

    private fun drawVorakBoss25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        textureQuality: TextureQualityTier,
        shadowTier: ShadowTier
    ) {
        val boss = engine.vorakBoss ?: return

        // Shockwave rings (rendered even shortly after death)
        for (ring in boss.shockwaves) {
            if (!ring.active) continue
            val rcx = (ring.x - camX) * scaleX
            val rcy = (ring.y - camY) * scaleY
            val rr = ring.radius * scaleX
            val ringAlpha = ((1f - ring.progress) * 210f).toInt().coerceIn(0, 210)
            strokePaint.color = (ringAlpha shl 24) or (PixelPalette.ABYSS_ECLIPSE_RIM and 0x00FFFFFF)
            strokePaint.strokeWidth = (2.2f + ring.phase * 0.6f) * scaleY
            shadowRectF.set(rcx - rr, rcy - rr * 0.28f, rcx + rr, rcy + rr * 0.28f)
            canvas.drawOval(shadowRectF, strokePaint)
        }

        if (boss.state == VorakBossState.DEFEATED && boss.isPermanentlyDefeated) return

        val bx = engine.renderVorakX
        val by = engine.renderVorakY
        if (bx + 90f < camX || bx - 90f > camX + virtualWidth ||
            by + 90f < camY || by - 90f > camY + virtualHeight
        ) return

        val feetCx = (bx + boss.width * 0.5f - camX) * scaleX
        val feetCy = (by + boss.height - camY) * scaleY

        // Heavy Ground Contact Shadow
        if (shadowTier != ShadowTier.NONE) {
            fillPaint.color = if (shadowTier >= ShadowTier.HIGH) 0x99100814.toInt() else 0x6E100814
            shadowRectF.set(feetCx - 24f * scaleX, feetCy - 4f * scaleY, feetCx + 24f * scaleX, feetCy + 5f * scaleY)
            canvas.drawOval(shadowRectF, fillPaint)
        }

        // Phase 2/3 & Awakening Crimson Aura
        if (boss.currentPhase >= 2 || boss.state == VorakBossState.PHASE_TRANSITION || boss.state == VorakBossState.AWAKENING) {
            val auraR = (28f + boss.currentPhase * 6f) * scaleX
            val auraAlpha = if (boss.isTransitionImmune) 170 else 95 + boss.currentPhase * 22
            drawSoftGlow25D(canvas, feetCx, feetCy - 28f * scaleY, auraR, PixelPalette.ABYSS_ECLIPSE_RIM, auraAlpha.coerceIn(0, 220))
        }

        val useHighRes = textureQuality >= TextureQualityTier.MEDIUM
        val hitFlash = (boss.hitFlashTimer / 0.16f).coerceIn(0f, 1f)
        val frameKey = vorakRasterizer.computePoseKey(boss.driver.rig, boss.facingRight, hitFlash)

        val needW = if (useHighRes) VoxelVorakRasterizer.HI_W else VoxelVorakRasterizer.SCRATCH_W
        val needH = if (useHighRes) VoxelVorakRasterizer.HI_H else VoxelVorakRasterizer.SCRATCH_H
        val targetBmp: Bitmap = if (useHighRes) {
            vorakHiBitmap?.takeIf { !it.isRecycled } ?: Bitmap.createBitmap(needW, needH, Bitmap.Config.ARGB_8888).also {
                vorakHiBitmap = it
                lastVorakFrameKey = Long.MIN_VALUE
            }
        } else {
            vorakScratchBitmap?.takeIf { !it.isRecycled } ?: Bitmap.createBitmap(needW, needH, Bitmap.Config.ARGB_8888).also {
                vorakScratchBitmap = it
                lastVorakFrameKey = Long.MIN_VALUE
            }
        }

        if (lastVorakFrameKey != frameKey || lastVorakHiRes != useHighRes) {
            val pixels = if (useHighRes) {
                vorakRasterizer.rasterizeHighRes(boss.driver.rig, boss.facingRight, hitFlash)
            } else {
                vorakRasterizer.rasterizeToScratch(boss.driver.rig, boss.facingRight, hitFlash)
            }
            targetBmp.setPixels(pixels, 0, needW, 0, 0, needW, needH)
            lastVorakFrameKey = frameKey
            lastVorakHiRes = useHighRes
        }

        // World scale ~1.12x scratch (anchor at feet => ~64px tall boss body, 3.5x player dragon)
        val worldScale = 1.12f
        val worldW = VoxelVorakRasterizer.SCRATCH_W * worldScale
        val worldH = VoxelVorakRasterizer.SCRATCH_H * worldScale
        val anchorWorldX = bx + boss.width * 0.5f
        val anchorWorldY = by + boss.height
        val vx = anchorWorldX - VoxelVorakRasterizer.ANCHOR_X * worldScale
        val vy = anchorWorldY - VoxelVorakRasterizer.ANCHOR_Y * worldScale
        dstRectF.set(vx, vy, worldW, worldH, camX, camY, scaleX, scaleY)
        canvas.drawBitmap(targetBmp, if (useHighRes) vorakHiSrcRect else vorakScratchSrcRect, dstRectF, dragonBitmapPaint)

        // Transition Shield or Defend Barrier indicator
        if (boss.isTransitionImmune) {
            strokePaint.color = 0xCCFF4060.toInt()
            strokePaint.strokeWidth = 2.0f * scaleX
            canvas.drawCircle(feetCx, feetCy - 26f * scaleY, 26f * scaleX, strokePaint)
        } else if (boss.isDefending) {
            val shieldX = feetCx + (if (boss.facingRight) 16f else -16f) * scaleX
            strokePaint.color = 0xCC8BE9FD.toInt()
            strokePaint.strokeWidth = 2.4f * scaleX
            canvas.drawLine(shieldX, feetCy - 40f * scaleY, shieldX, feetCy - 6f * scaleY, strokePaint)
        }
    }

    private fun drawWaterZones25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        if (engine.waterZones.isEmpty()) return
        for (wz in engine.waterZones) {
            if (wz.x + wz.width < camX || wz.x > camX + virtualWidth ||
                wz.y + wz.height < camY || wz.surfaceY > camY + virtualHeight
            ) continue
            val sx = (wz.x - camX) * scaleX
            val sy = (wz.surfaceY - camY) * scaleY
            val right = (wz.x + wz.width - camX) * scaleX
            val bot = (wz.y + wz.height - camY) * scaleY
            if (bot <= sy) continue

            fillPaint.color = PixelPalette.ABYSS_WATER_FILL
            canvas.drawRect(sx, sy, right, bot, fillPaint)

            // Oscillating wave crest at water surface
            strokePaint.color = PixelPalette.ABYSS_WATER_SURFACE
            strokePaint.strokeWidth = 2.2f * scaleY
            canvas.drawLine(sx, sy, right, sy, strokePaint)

            // Current direction chevrons inside deep water
            if (kotlin.math.abs(wz.currentVx) > 2f) {
                val flowAlpha = 75
                strokePaint.color = (flowAlpha shl 24) or 0x008BE9FD
                strokePaint.strokeWidth = 1.2f * scaleY
                val shift = ((engine.animTime * wz.currentVx) % 36f)
                var fx = wz.x + 12f + shift
                while (fx < wz.x + wz.width - 12f) {
                    val fy = (wz.surfaceY + (wz.y + wz.height)) * 0.5f
                    val screenFx = (fx - camX) * scaleX
                    val screenFy = (fy - camY) * scaleY
                    val dir = if (wz.currentVx >= 0f) 4f * scaleX else -4f * scaleX
                    canvas.drawLine(screenFx - dir, screenFy - 3f * scaleY, screenFx + dir, screenFy, strokePaint)
                    canvas.drawLine(screenFx + dir, screenFy, screenFx - dir, screenFy + 3f * scaleY, strokePaint)
                    fx += 36f
                }
            }

            // Air Pockets underwater
            for (pocket in wz.airPockets) {
                val px = (pocket.x - camX) * scaleX
                val py = (pocket.y - camY) * scaleY
                val pr = pocket.radius * scaleX
                fillPaint.color = 0x448BE9FD
                canvas.drawCircle(px, py, pr, fillPaint)
                strokePaint.color = 0xCC8BE9FD.toInt()
                strokePaint.strokeWidth = 1.3f * scaleX
                canvas.drawCircle(px, py, pr, strokePaint)
            }
        }
    }

    private fun drawDebrisFragments25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val alpha = engine.renderAlpha
        for (f in engine.debrisPool.items) {
            if (!f.active) continue
            val fx = f.prevX + (f.x - f.prevX) * alpha
            val fy = f.prevY + (f.y - f.prevY) * alpha
            if (fx + f.size < camX || fx - f.size > camX + virtualWidth ||
                fy + f.size < camY || fy - f.size > camY + virtualHeight
            ) continue
            val sx = (fx - camX) * scaleX
            val sy = (fy - camY) * scaleY
            val sz = f.size * scaleX
            val baseCol = when (f.material) {
                DestructibleMaterial.WOOD, DestructibleMaterial.CRATE -> PixelPalette.WOOD_LIGHT
                DestructibleMaterial.STONE -> PixelPalette.ABYSS_STONE_LIGHT
                DestructibleMaterial.METAL -> PixelPalette.STEEL_LIGHT
                DestructibleMaterial.ABYSSAL_CRYSTAL -> PixelPalette.ABYSS_ECLIPSE_RIM
            }
            val a = (f.alpha * 255f).toInt().coerceIn(0, 255)
            fillPaint.color = (a shl 24) or (baseCol and 0x00FFFFFF)
            canvas.save()
            canvas.rotate(Math.toDegrees(f.angle.toDouble()).toFloat(), sx, sy)
            canvas.drawRect(sx - sz * 0.5f, sy - sz * 0.4f, sx + sz * 0.5f, sy + sz * 0.4f, fillPaint)
            if (f.canHurtPlayer) {
                strokePaint.color = (a shl 24) or (PixelPalette.FIRE_RED and 0x00FFFFFF)
                strokePaint.strokeWidth = 1.0f * scaleX
                canvas.drawRect(sx - sz * 0.5f, sy - sz * 0.4f, sx + sz * 0.5f, sy + sz * 0.4f, strokePaint)
            }
            canvas.restore()
        }
    }

    private fun drawWindAndAtmosphere25D(
        canvas: Canvas,
        engine: GameEngine,
        renderW: Int,
        renderH: Int,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float,
        adv: AdvancedGraphicsSettings
    ) {
        // Pre-gust & active wind overlays
        for (wz in engine.windZones) {
            if (wz.x + wz.width < camX || wz.x > camX + virtualWidth ||
                wz.y + wz.height < camY || wz.y > camY + virtualHeight
            ) continue
            if (wz.warningIntensity > 0.05f) {
                val warnA = (wz.warningIntensity * 90f).toInt().coerceIn(0, 100)
                fillPaint.color = (warnA shl 24) or (PixelPalette.FIRE_ORANGE and 0x00FFFFFF)
                val sx = (wz.x - camX) * scaleX
                val sy = (wz.y - camY) * scaleY
                canvas.drawRect(sx, sy, sx + wz.width * scaleX, sy + wz.height * scaleY, fillPaint)
            }
        }

        if (adv.environmentalEffects.environmentalParticles != EffectQualityTier.OFF) {
            for (p in engine.atmospherePool.items) {
                if (!p.active) continue
                val sx = (p.x - camX) * scaleX
                val sy = (p.y - camY) * scaleY
                if (sx < -16f || sx > renderW + 16f || sy < -16f || sy > renderH + 16f) continue
                val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
                val fadeAlpha = ((1f - progress) * 185f).toInt().coerceIn(0, 195)
                when (p.kind) {
                    AtmosphereParticleKind.WIND_STREAK -> {
                        strokePaint.color = (fadeAlpha shl 24) or 0x00D8E8FF
                        strokePaint.strokeWidth = 1.2f * scaleY
                        canvas.drawLine(sx, sy, sx + p.vx * 0.06f * scaleX, sy + p.vy * 0.06f * scaleY, strokePaint)
                    }
                    AtmosphereParticleKind.STORM_RAIN -> {
                        strokePaint.color = (fadeAlpha shl 24) or 0x008AB4D8
                        strokePaint.strokeWidth = 1.0f * scaleX
                        canvas.drawLine(sx, sy, sx + p.vx * 0.03f * scaleX, sy + p.vy * 0.03f * scaleY, strokePaint)
                    }
                    AtmosphereParticleKind.BUBBLE -> {
                        strokePaint.color = (fadeAlpha shl 24) or 0x00A6F4FF
                        strokePaint.strokeWidth = 1.0f * scaleX
                        canvas.drawCircle(sx, sy, p.size * scaleX, strokePaint)
                    }
                    AtmosphereParticleKind.ASH -> {
                        fillPaint.color = (fadeAlpha shl 24) or (PixelPalette.ABYSS_ECLIPSE_RIM and 0x00FFFFFF)
                        canvas.drawRect(sx, sy, sx + p.size * scaleX, sy + p.size * scaleY, fillPaint)
                    }
                    AtmosphereParticleKind.SPORE, AtmosphereParticleKind.DUST -> {
                        fillPaint.color = ((fadeAlpha * 0.7f).toInt() shl 24) or (PixelPalette.ABYSS_CLOUD_TOP and 0x00FFFFFF)
                        canvas.drawRect(sx, sy, sx + p.size * scaleX, sy + p.size * scaleY, fillPaint)
                    }
                }
            }
        }

        // Brief storm lightning screen flash in Shattered Abyss
        val flashAlpha = engine.atmospherePool.lightningFlashAlpha
        if (flashAlpha > 0.01f) {
            val a = (flashAlpha * 180f).toInt().coerceIn(0, 140)
            fillPaint.color = (a shl 24) or 0x00E8EEFF
            canvas.drawRect(0f, 0f, renderW.toFloat(), renderH.toFloat(), fillPaint)
        }
    }

    private fun drawSmoothLobbyStage25D(
        canvas: Canvas,
        targetW: Int,
        targetH: Int,
        scaleX: Float,
        scaleY: Float,
        centerRatio: Float,
        centerX: Float,
        daisTopY: Float,
        animTime: Float,
        settings: GraphicsSettingsState
    ) {
        val adv = settings.advanced
        val lighting = adv.lightingQuality
        val horizonY = 122f
        val horizonPxY = horizonY * scaleY
        val cx = centerX * scaleX
        val auraCy = (daisTopY - 46f) * scaleY
        val auraRadius = 148f * maxOf(scaleX, scaleY)
        val floorCenterY = (daisTopY + 2f) * scaleY
        val floorGlowRadius = 156f * scaleX

        if (cachedLobbyW != targetW || cachedLobbyH != targetH || cachedLobbyCenterRatio != centerRatio) {
            cachedLobbyW = targetW
            cachedLobbyH = targetH
            cachedLobbyCenterRatio = centerRatio

            lobbySkyPaint.shader = LinearGradient(
                0f, 0f, 0f, horizonPxY,
                intArrayOf(
                    0xFF130F28.toInt(),
                    0xFF231942.toInt(),
                    0xFF422C63.toInt(),
                    0xFF7D4E6D.toInt(),
                    0xFFD08D6E.toInt(),
                    0xFFEBB988.toInt()
                ),
                floatArrayOf(0f, 0.24f, 0.54f, 0.78f, 0.93f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyFloorPaint.shader = LinearGradient(
                0f, horizonPxY, 0f, targetH.toFloat(),
                intArrayOf(
                    0xFF2F2147.toInt(),
                    0xFF221836.toInt(),
                    0xFF171128.toInt(),
                    0xFF100C1C.toInt()
                ),
                floatArrayOf(0f, 0.28f, 0.68f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyAuraPaint.shader = RadialGradient(
                cx, auraCy, auraRadius,
                intArrayOf(0x66FFE2AC, 0x489E6CE8, 0x20603C96, 0x001D1434),
                floatArrayOf(0f, 0.34f, 0.68f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyFloorGlowPaint.shader = RadialGradient(
                cx, floorCenterY, floorGlowRadius,
                intArrayOf(0x52B784FF, 0x2C7C4EC2, 0x00181229),
                floatArrayOf(0f, 0.52f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyHorizonPaint.shader = LinearGradient(
                0f, horizonPxY, targetW.toFloat(), horizonPxY,
                intArrayOf(0x00F6C892, 0x55D4A0FF, 0xC8FFE7BA.toInt(), 0x55D4A0FF, 0x00F6C892),
                floatArrayOf(0f, 0.22f, 0.5f, 0.78f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyBeamPaint.shader = LinearGradient(
                cx, 0f, cx, horizonPxY + 20f * scaleY,
                intArrayOf(0x00FFE4AA, 0x1EFFE4AA, 0x28CFA2FF, 0x00CFA2FF),
                floatArrayOf(0f, 0.22f, 0.72f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyPadPaint.shader = LinearGradient(
                0f, (daisTopY - 12f) * scaleY, 0f, (daisTopY + 12f) * scaleY,
                intArrayOf(0xFF33264F.toInt(), 0xFF1E1633.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }

        // Smooth atmospheric sky
        canvas.drawRect(0f, 0f, targetW.toFloat(), horizonPxY + 2f, lobbySkyPaint)

        // Subtle soft stage wash beams behind the central Dragon (HIGH / ULTRA lighting or Atmospheric HIGH)
        if (lighting >= LightingTier.HIGH || adv.environmentalEffects.atmosphericEffects == EffectQualityTier.HIGH) {
            workPath.reset()
            workPath.moveTo(cx - 46f * scaleX, 0f)
            workPath.lineTo(cx + 46f * scaleX, 0f)
            workPath.lineTo(cx + 128f * scaleX, horizonPxY + 8f * scaleY)
            workPath.lineTo(cx - 128f * scaleX, horizonPxY + 8f * scaleY)
            workPath.close()
            canvas.drawPath(workPath, lobbyBeamPaint)
        }

        // Soft radiant center halo behind the Dragon
        if (lighting >= LightingTier.MEDIUM && adv.postProcessing.bloom != BloomLevel.OFF) {
            val pulse = 0.94f + 0.06f * sin(animTime * 1.8f)
            val baseAlpha = when (lighting) {
                LightingTier.ULTRA -> 255
                LightingTier.HIGH -> 235
                else -> 205
            }
            lobbyAuraPaint.alpha = (baseAlpha * pulse).toInt().coerceIn(160, 255)
            canvas.drawCircle(cx, auraCy, auraRadius, lobbyAuraPaint)
        }

        // Smooth perspective stage floor
        canvas.drawRect(0f, horizonPxY, targetW.toFloat(), targetH.toFloat(), lobbyFloorPaint)

        // Soft floor reflection bloom beneath the Dragon
        if (lighting >= LightingTier.MEDIUM || adv.reflectionQuality != ReflectionQuality.OFF) {
            canvas.save()
            canvas.scale(1f, 0.34f, cx, floorCenterY)
            canvas.drawCircle(cx, floorCenterY, floorGlowRadius, lobbyFloorGlowPaint)
            canvas.restore()
        }

        // Smooth luminous horizon transition seam
        canvas.drawRect(
            0f,
            horizonPxY - 2.2f * scaleY,
            targetW.toFloat(),
            horizonPxY + 2.2f * scaleY,
            lobbyHorizonPaint
        )

        // Subtle smooth elliptical lobby platform ring grounding the Dragon
        val padCy = (daisTopY - 2f) * scaleY
        val padRx = 56f * scaleX
        val padRy = 11.5f * scaleY

        // Soft ambient rim shadow under platform disc
        fillPaint.color = 0x550C0816
        shadowRectF.set(cx - padRx * 1.07f, padCy - padRy * 0.9f, cx + padRx * 1.07f, padCy + padRy * 1.25f)
        canvas.drawOval(shadowRectF, fillPaint)

        // Smooth disc fill
        shadowRectF.set(cx - padRx, padCy - padRy, cx + padRx, padCy + padRy)
        canvas.drawOval(shadowRectF, lobbyPadPaint)

        // Outer soft violet-gold rim stroke
        strokePaint.color = 0xAA9E7BE0.toInt()
        strokePaint.strokeWidth = 1.6f * scaleY
        canvas.drawOval(shadowRectF, strokePaint)

        // Inner warm golden stage ring
        shadowRectF.set(cx - padRx * 0.78f, padCy - padRy * 0.72f, cx + padRx * 0.78f, padCy + padRy * 0.72f)
        strokePaint.color = 0x88FFD56B.toInt()
        strokePaint.strokeWidth = 1.2f * scaleY
        canvas.drawOval(shadowRectF, strokePaint)
    }

    private fun drawLobbyDragon25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        centerX: Float,
        daisTopY: Float,
        dragonYawRad: Float? = null,
        cosmeticAuraId: String? = null,
        settings: GraphicsSettingsState = graphicsSettings
    ) {
        val adv = settings.advanced
        val hasEmberAura = cosmeticAuraId == "cosmetic_ember_aura"
        val lighting = adv.lightingQuality
        val shadowTier = effectiveShadowTier(settings)
        val cx = centerX * scaleX

        // Optional Ember Flare Aura halo behind the 3D Red Dragon
        if (hasEmberAura && lighting >= LightingTier.MEDIUM) {
            val auraCy = (daisTopY - 54f) * scaleY
            val pulse = 0.92f + 0.08f * sin(engine.animTime * 4.0f)
            drawSoftGlow25D(canvas, cx, auraCy, 66f * scaleX * pulse, PixelPalette.FIRE_ORANGE, 120)
            drawSoftGlow25D(canvas, cx, auraCy, 42f * scaleX * pulse, PixelPalette.FIRE_YELLOW, 105)
        }

        // Tiered realistic ground contact shadow on top of the 2.5D hero podium
        if (shadowTier != ShadowTier.NONE) {
            val cy = (daisTopY - 3f) * scaleY
            if (shadowTier >= ShadowTier.MEDIUM) {
                fillPaint.color = if (shadowTier == ShadowTier.ULTRA) 0x660C0A12 else 0x550C0A12
                shadowRectF.set(cx - 34f * scaleX, cy - 5.5f * scaleY, cx + 34f * scaleX, cy + 6.5f * scaleY)
                canvas.drawOval(shadowRectF, fillPaint)
            }
            fillPaint.color = if (shadowTier >= ShadowTier.HIGH) 0xAA0A0810.toInt() else 0x880A0810.toInt()
            shadowRectF.set(cx - 22f * scaleX, cy - 3.2f * scaleY, cx + 22f * scaleX, cy + 3.8f * scaleY)
            canvas.drawOval(shadowRectF, fillPaint)
        }

        // Subtle warm fire shimmer at mouth during idle breathing cycle, rotated with dragon yaw
        val effectiveYaw = dragonYawRad ?: VoxelDragonRasterizer.HERO_YAW
        if (lighting >= LightingTier.MEDIUM && engine.dragonModel.jaw > 0.15f && cos(effectiveYaw) > -0.35f) {
            val mouthShiftX = 28f * sin(effectiveYaw)
            drawSoftGlow25D(
                canvas,
                (centerX + mouthShiftX) * scaleX,
                (daisTopY - 62f) * scaleY,
                24f * scaleX,
                PixelPalette.FIRE_YELLOW,
                (92f * ((cos(effectiveYaw) + 0.35f) / 1.35f).coerceIn(0.25f, 1f)).toInt()
            )
        }

        val vx = centerX - 96f
        val vy = daisTopY - 134f
        dstRectF.set(
            vx = vx, vy = vy, vw = 192f, vh = 152f,
            camX = 0f, camY = 0f, scaleX = scaleX, scaleY = scaleY
        )

        val lobbyBmp: Bitmap
        val lobbySrcRect: Rect
        when (adv.textureQuality) {
            TextureQualityTier.LOW -> {
                val scratchPixels = dragonRasterizer.rasterizeToScratch(engine.dragonModel, facingRight = true)
                val targetBmp = scratchDragonBitmap?.takeIf { !it.isRecycled } ?: Bitmap.createBitmap(
                    VoxelDragonRasterizer.SCRATCH_W,
                    VoxelDragonRasterizer.SCRATCH_H,
                    Bitmap.Config.ARGB_8888
                ).also {
                    scratchDragonBitmap = it
                    lastUploadedDragonScratchVer = -1L
                }
                val ver = dragonRasterizer.cacheVersion(0)
                if (lastUploadedDragonScratchVer != ver) {
                    targetBmp.setPixels(
                        scratchPixels, 0, VoxelDragonRasterizer.SCRATCH_W, 0, 0,
                        VoxelDragonRasterizer.SCRATCH_W, VoxelDragonRasterizer.SCRATCH_H
                    )
                    lastUploadedDragonScratchVer = ver
                }
                lobbyBmp = targetBmp
                lobbySrcRect = dragonScratchSrcRect
            }
            TextureQualityTier.MEDIUM -> {
                val hiPixels = dragonRasterizer.rasterizeHighRes(
                    model = engine.dragonModel,
                    facingRight = true,
                    heroThreeQuarter = true,
                    customYawRad = dragonYawRad
                )
                val targetBmp = hiDragonBitmap?.takeIf { !it.isRecycled } ?: Bitmap.createBitmap(
                    VoxelDragonRasterizer.HI_W,
                    VoxelDragonRasterizer.HI_H,
                    Bitmap.Config.ARGB_8888
                ).also {
                    hiDragonBitmap = it
                    lastUploadedDragonHiVer = -1L
                }
                val ver = dragonRasterizer.cacheVersion(1)
                if (lastUploadedDragonHiVer != ver) {
                    targetBmp.setPixels(
                        hiPixels, 0, VoxelDragonRasterizer.HI_W, 0, 0,
                        VoxelDragonRasterizer.HI_W, VoxelDragonRasterizer.HI_H
                    )
                    lastUploadedDragonHiVer = ver
                }
                lobbyBmp = targetBmp
                lobbySrcRect = dragonHiSrcRect
            }
            TextureQualityTier.HIGH, TextureQualityTier.ULTRA -> {
                val ultraPixels = dragonRasterizer.rasterizeUltraRes(
                    model = engine.dragonModel,
                    facingRight = true,
                    heroThreeQuarter = true,
                    customYawRad = dragonYawRad
                )
                val targetBmp = ultraDragonBitmap?.takeIf { !it.isRecycled } ?: Bitmap.createBitmap(
                    VoxelDragonRasterizer.ULTRA_W,
                    VoxelDragonRasterizer.ULTRA_H,
                    Bitmap.Config.ARGB_8888
                ).also {
                    ultraDragonBitmap = it
                    lastUploadedDragonUltraVer = -1L
                }
                val ver = dragonRasterizer.cacheVersion(2)
                if (lastUploadedDragonUltraVer != ver) {
                    targetBmp.setPixels(
                        ultraPixels, 0, VoxelDragonRasterizer.ULTRA_W, 0, 0,
                        VoxelDragonRasterizer.ULTRA_W, VoxelDragonRasterizer.ULTRA_H
                    )
                    lastUploadedDragonUltraVer = ver
                }
                lobbyBmp = targetBmp
                lobbySrcRect = dragonUltraSrcRect
            }
        }

        // Mirrored floor reflection below podium when Reflections are enabled
        if (adv.reflectionQuality != ReflectionQuality.OFF) {
            val reflAlpha = if (adv.reflectionQuality == ReflectionQuality.HIGH) 56 else 32
            val prevAlpha = dragonBitmapPaint.alpha
            dragonBitmapPaint.alpha = reflAlpha
            canvas.save()
            val pivotY = (daisTopY + 12f) * scaleY
            canvas.scale(1f, -0.35f, cx, pivotY)
            canvas.drawBitmap(lobbyBmp, lobbySrcRect, dstRectF, dragonBitmapPaint)
            canvas.restore()
            dragonBitmapPaint.alpha = prevAlpha
        }

        canvas.drawBitmap(lobbyBmp, lobbySrcRect, dstRectF, dragonBitmapPaint)

        // Rising golden ember cubes in foreground when Ember Flare Aura cosmetic is active
        if (hasEmberAura) {
            val emberCount = when (adv.particleQuality) {
                ParticleTier.LOW -> 3
                ParticleTier.MEDIUM -> 5
                ParticleTier.HIGH -> 8
                ParticleTier.ULTRA -> 14
            }
            for (i in 0 until emberCount) {
                val phase = (engine.animTime * 0.55f + i * (1f / emberCount)) % 1f
                val angle = i * 0.92f + engine.animTime * 1.4f
                val ex = (centerX + cos(angle) * (24f + (i % 3) * 10f)) * scaleX
                val ey = (daisTopY - 12f - phase * 92f) * scaleY
                val sz = (2.8f - phase * 1.6f).coerceAtLeast(1.1f) * scaleX
                val alpha = ((1f - phase) * 230f).toInt().coerceIn(0, 230)
                if (adv.particleQuality == ParticleTier.ULTRA && (i and 1) == 0) {
                    drawSoftGlow25D(canvas, ex, ey, sz * 3.2f, PixelPalette.FIRE_ORANGE, (alpha * 0.45f).toInt())
                }
                fillPaint.color = (alpha shl 24) or ((if (i % 2 == 0) PixelPalette.FIRE_YELLOW else PixelPalette.FIRE_ORANGE) and 0x00FFFFFF)
                canvas.drawRect(ex - sz, ey - sz, ex + sz, ey + sz, fillPaint)
            }
        }
    }

    private fun drawParallelogramTop(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        dx: Float,
        dy: Float,
        colorLit: Int,
        colorDetail: Int
    ) {
        workPath.reset()
        workPath.moveTo(x, y)
        workPath.lineTo(x + dx, y + dy)
        workPath.lineTo(x + w + dx, y + dy)
        workPath.lineTo(x + w, y)
        workPath.close()
        fillPaint.color = colorLit
        canvas.drawPath(workPath, fillPaint)

        // Subtle stepped top-face detail band for Minecraft surface richness
        workPath.reset()
        workPath.moveTo(x + w * 0.25f, y + dy * 0.35f)
        workPath.lineTo(x + w * 0.25f + dx * 0.45f, y + dy * 0.80f)
        workPath.lineTo(x + w * 0.78f + dx * 0.45f, y + dy * 0.80f)
        workPath.lineTo(x + w * 0.78f, y + dy * 0.35f)
        workPath.close()
        fillPaint.color = colorDetail
        canvas.drawPath(workPath, fillPaint)

        // Crisp subtle bevel edge
        strokePaint.color = 0x55140C1C
        strokePaint.strokeWidth = 1f
        canvas.drawLine(x, y, x + dx, y + dy, strokePaint)
        canvas.drawLine(x + dx, y + dy, x + w + dx, y + dy, strokePaint)
    }

    private fun drawParallelogramRight(
        canvas: Canvas,
        x: Float,
        y: Float,
        h: Float,
        dx: Float,
        dy: Float,
        colorShade: Int,
        colorDeep: Int
    ) {
        workPath.reset()
        workPath.moveTo(x, y)
        workPath.lineTo(x + dx, y + dy)
        workPath.lineTo(x + dx, y + h + dy)
        workPath.lineTo(x, y + h)
        workPath.close()
        fillPaint.color = colorShade
        canvas.drawPath(workPath, fillPaint)

        // Lower half slightly deeper shade for 2.5D Minecraft ambient depth
        workPath.reset()
        workPath.moveTo(x, y + h * 0.45f)
        workPath.lineTo(x + dx, y + h * 0.45f + dy)
        workPath.lineTo(x + dx, y + h + dy)
        workPath.lineTo(x, y + h)
        workPath.close()
        fillPaint.color = colorDeep
        canvas.drawPath(workPath, fillPaint)

        strokePaint.color = 0x66140C1C
        strokePaint.strokeWidth = 1f
        canvas.drawLine(x + dx, y + dy, x + dx, y + h + dy, strokePaint)
        canvas.drawLine(x, y + h, x + dx, y + h + dy, strokePaint)
    }

    private fun drawExtrudedBox25D(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        dx: Float,
        dy: Float,
        frontColor: Int,
        topColor: Int,
        sideColor: Int
    ) {
        // Top face
        workPath.reset()
        workPath.moveTo(x, y)
        workPath.lineTo(x + dx, y + dy)
        workPath.lineTo(x + w + dx, y + dy)
        workPath.lineTo(x + w, y)
        workPath.close()
        fillPaint.color = topColor
        canvas.drawPath(workPath, fillPaint)

        // Right face
        workPath.reset()
        workPath.moveTo(x + w, y)
        workPath.lineTo(x + w + dx, y + dy)
        workPath.lineTo(x + w + dx, y + h + dy)
        workPath.lineTo(x + w, y + h)
        workPath.close()
        fillPaint.color = sideColor
        canvas.drawPath(workPath, fillPaint)

        // Front face
        fillPaint.color = frontColor
        canvas.drawRect(x, y, x + w, y + h, fillPaint)
    }

    private fun drawSoftGlow25D(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        glowColor: Int,
        maxAlpha: Int
    ) {
        if (radius <= 1f || maxAlpha <= 0) return
        val rgb = glowColor and 0x00FFFFFF
        var cf = glowColorFilterCache[rgb]
        if (cf == null) {
            cf = LightingColorFilter(rgb, 0)
            glowColorFilterCache[rgb] = cf
        }
        glowPaint.colorFilter = cf
        glowPaint.alpha = maxAlpha.coerceIn(0, 255)
        glowDstRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawBitmap(glowMaskBitmap, glowSrcRect, glowDstRect, glowPaint)
    }

    private fun RectF.set(
        vx: Float,
        vy: Float,
        vw: Float,
        vh: Float,
        camX: Float,
        camY: Float,
        scaleX: Float,
        scaleY: Float
    ) {
        left = (vx - camX) * scaleX
        top = (vy - camY) * scaleY
        right = (vx + vw - camX) * scaleX
        bottom = (vy + vh - camY) * scaleY
    }

    // -------------------------------------------------------------------------
    // SOFTWARE BUFFER PIPELINE (Preserved for deterministic unit tests)
    // -------------------------------------------------------------------------

    fun renderToBuffer(engine: GameEngine, targetWidth: Int, targetHeight: Int, allocateBitmap: Boolean = false): IntArray {
        updateVirtualWidth(targetWidth, targetHeight, allocateBitmap = allocateBitmap, targetVirtualHeight = GameConstants.VIRTUAL_HEIGHT)

        val shakeX = if (engine.screenShakeTimer > 0f) {
            ((engine.animTime * 90f).toInt() % 3) - 1
        } else 0
        val camX = engine.cameraX.roundToInt() + shakeX
        val camY = engine.cameraY.roundToInt()

        val biome = engine.currentLevel?.config?.biome ?: LevelBiome.EMERALD_FOOTHILLS
        drawSkyAndSun(camX, engine.animTime, biome)
        drawClouds(camX, engine.animTime)
        drawJaggedMountains(
            scrollX = (camX * 0.16f).roundToInt(),
            baseY = 150,
            period = 96,
            baseHeight = 56,
            litColor = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_FAR_LIT
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_FAR_LIT
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_FAR_LIT
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_FAR_LIT
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_FAR_LIT
            },
            shadeColor = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_FAR_SHADE
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_FAR_SHADE
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_FAR_SHADE
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_FAR_SHADE
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_FAR_SHADE
            },
            snowLit = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_FAR_RIM_LIT
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_FAR_RIM_LIT
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_FAR_RIM_LIT
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_FAR_RIM_LIT
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_FAR_SNOW_LIT
            },
            snowShade = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_FAR_RIM_SHADE
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_FAR_RIM_SHADE
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_FAR_RIM_SHADE
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_FAR_RIM_SHADE
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_FAR_SNOW_SHADE
            },
            snowThreshold = 15,
            rimHighlight = false
        )
        drawJaggedMountains(
            scrollX = (camX * 0.34f).roundToInt(),
            baseY = 166,
            period = 72,
            baseHeight = 40,
            litColor = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_MID_LIT
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_MID_LIT
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_MID_LIT
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_MID_LIT
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_MID_LIT
            },
            shadeColor = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_MID_SHADE
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_MID_SHADE
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_MID_SHADE
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_MID_SHADE
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_MID_SHADE
            },
            snowLit = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_MID_RIM
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_MID_RIM
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_MID_RIM
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_MID_RIM
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_MID_RIM
            },
            snowShade = when (biome) {
                LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_MTN_MID_SHADE
                LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_MTN_MID_SHADE
                LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_MTN_MID_SHADE
                LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_MTN_MID_SHADE
                LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.MTN_MID_SHADE
            },
            snowThreshold = 3,
            rimHighlight = true
        )
        drawHillsAndTrees(scrollX = (camX * 0.60f).roundToInt())
        drawWorldGlows(engine, camX, camY)
        drawTiles(engine, camX, camY)
        drawMovingPlatforms(engine, camX, camY)
        drawMechanicsToBuffer(engine, camX, camY)
        drawLevel4WorldSystemsToBuffer(engine, camX, camY)
        drawCrucibleMechanicsToBuffer(engine, camX, camY)
        drawFinishLine(engine, camX, camY)
        drawBasicEnemies(engine, camX, camY)
        drawEliteEnemies(engine, camX, camY)
        drawVorakToBuffer(engine, camX, camY)
        drawDragonKing(engine, camX, camY)
        drawWaterAndAtmosphereToBuffer(engine, camX, camY)
        drawParticles(engine, camX, camY)

        return pixelBuffer
    }

    fun renderLobbyToBuffer(engine: GameEngine, targetWidth: Int, targetHeight: Int, allocateBitmap: Boolean = false): IntArray {
        updateVirtualWidth(targetWidth, targetHeight, allocateBitmap = allocateBitmap, targetVirtualHeight = GameConstants.VIRTUAL_HEIGHT)

        val centerX = virtualWidth / 2
        val daisTopY = 144
        drawSmoothLobbyStageToBuffer(centerX, daisTopY)
        drawLobbyDragon(engine, centerX, daisTopY)

        return pixelBuffer
    }

    private fun drawSmoothLobbyStageToBuffer(centerX: Int, daisTopY: Int) {
        val horizonY = 122
        for (y in 0 until virtualHeight) {
            val rowCol = if (y < horizonY) {
                val t = y.toFloat() / horizonY.toFloat()
                when {
                    t < 0.28f -> lerpArgb(0xFF130F28.toInt(), 0xFF231942.toInt(), t / 0.28f)
                    t < 0.62f -> lerpArgb(0xFF231942.toInt(), 0xFF5D3A6A.toInt(), (t - 0.28f) / 0.34f)
                    else -> lerpArgb(0xFF5D3A6A.toInt(), 0xFFEBB988.toInt(), (t - 0.62f) / 0.38f)
                }
            } else {
                val t = (y - horizonY).toFloat() / (virtualHeight - horizonY).coerceAtLeast(1).toFloat()
                lerpArgb(0xFF2F2147.toInt(), 0xFF100C1C.toInt(), t)
            }
            val rowOffset = y * virtualWidth
            for (x in 0 until virtualWidth) {
                pixelBuffer[rowOffset + x] = rowCol
            }
        }
        drawRadialPixelGlow(centerX, daisTopY - 46, 72, 0xFFE8B4FF.toInt(), 48)
    }

    private fun lerpArgb(c0: Int, c1: Int, tRaw: Float): Int {
        val t = tRaw.coerceIn(0f, 1f)
        val a = ((c0 ushr 24) and 0xFF) + (((c1 ushr 24) and 0xFF) - ((c0 ushr 24) and 0xFF)) * t
        val r = ((c0 ushr 16) and 0xFF) + (((c1 ushr 16) and 0xFF) - ((c0 ushr 16) and 0xFF)) * t
        val g = ((c0 ushr 8) and 0xFF) + (((c1 ushr 8) and 0xFF) - ((c0 ushr 8) and 0xFF)) * t
        val b = (c0 and 0xFF) + ((c1 and 0xFF) - (c0 and 0xFF)) * t
        return (a.roundToInt() shl 24) or (r.roundToInt() shl 16) or (g.roundToInt() shl 8) or b.roundToInt()
    }

    private fun drawLobbyDragon(engine: GameEngine, centerX: Int, daisTopY: Int) {
        val scale = 4
        val scratchW = VoxelDragonRasterizer.SCRATCH_W
        val scratchH = VoxelDragonRasterizer.SCRATCH_H
        val scratch = dragonRasterizer.rasterizeToScratch(engine.dragonModel, facingRight = true)

        for (dx in -24..24) {
            val alpha = if (abs(dx) < 16) 125 else 75
            blendPixel(centerX + dx, daisTopY, PixelPalette.OUTLINE, alpha)
            blendPixel(centerX + dx, daisTopY + 1, PixelPalette.OUTLINE, alpha / 2)
        }

        val drawX = centerX - (24 * scale)
        val drawY = daisTopY - (33 * scale)

        if (engine.dragonModel.jaw > 0.15f) {
            val mouthX = centerX + 24
            val mouthY = daisTopY - 62
            drawRadialPixelGlow(mouthX, mouthY, 20, PixelPalette.FIRE_YELLOW, 76)
        }

        for (sy in 0 until scratchH) {
            val srcRow = sy * scratchW
            val dstBaseY = drawY + sy * scale
            for (sx in 0 until scratchW) {
                val col = scratch[srcRow + sx]
                if (col == 0) continue
                val dstBaseX = drawX + sx * scale
                fillRect(dstBaseX, dstBaseY, scale, scale, col)
            }
        }
    }

    private fun drawSkyAndSun(camX: Int, animTime: Float, biome: LevelBiome = LevelBiome.EMERALD_FOOTHILLS) {
        val bands = when (biome) {
            LevelBiome.OBSIDIAN_CRAGS -> PixelPalette.OBSIDIAN_SKY_BANDS
            LevelBiome.FORSAKEN_CITADEL -> PixelPalette.CITADEL_SKY_BANDS
            LevelBiome.SHATTERED_ABYSS -> PixelPalette.ABYSS_SKY_BANDS
            LevelBiome.CINDERHEART_CRUCIBLE -> PixelPalette.CRUCIBLE_SKY_BANDS
            LevelBiome.EMERALD_FOOTHILLS -> PixelPalette.SKY_BANDS
        }
        val bandH = (virtualHeight / bands.size).coerceAtLeast(1)
        for (y in 0 until virtualHeight) {
            val idx = (y / bandH).coerceAtMost(bands.lastIndex)
            val nextIdx = (idx + 1).coerceAtMost(bands.lastIndex)
            val localY = y % bandH
            val rowOffset = y * virtualWidth
            val baseColor = bands[idx]
            if (localY >= bandH - 2 && idx != nextIdx) {
                val nextColor = bands[nextIdx]
                for (x in 0 until virtualWidth) {
                    pixelBuffer[rowOffset + x] = if (((x + y) and 1) == 0) nextColor else baseColor
                }
            } else {
                pixelBuffer.fill(baseColor, rowOffset, rowOffset + virtualWidth)
            }
        }

        val starScroll = (camX * 0.03f).roundToInt()
        for (i in 0 until 16) {
            val sx = Math.floorMod(i * 47 + 19 - starScroll, virtualWidth)
            val sy = (i * 23 + 7) % 52
            val twinkle = sin(animTime * 2.5f + i * 1.7f)
            if (twinkle > 0.1f) {
                val alpha = if (twinkle > 0.65f) 210 else 110
                blendPixel(sx, sy, PixelPalette.CLOUD_HIGHLIGHT, alpha)
            }
        }

        val sunCx = virtualWidth - 64 - ((camX * 0.04f).roundToInt() % 36)
        val sunCy = 32
        drawRadialPixelGlow(sunCx, sunCy, radius = 32, glowColor = PixelPalette.SUN_GLOW_WARM, maxAlpha = 88)
        drawRadialPixelGlow(sunCx, sunCy, radius = 18, glowColor = PixelPalette.SUN_INNER, maxAlpha = 115)

        for (dy in -10..10) {
            for (dx in -10..10) {
                val d2 = dx * dx + dy * dy
                if (d2 <= 104) {
                    val col = when {
                        d2 <= 38 -> PixelPalette.SUN_CORE
                        d2 <= 74 -> PixelPalette.SUN_INNER
                        else -> PixelPalette.SUN_HALO
                    }
                    setPixel(sunCx + dx, sunCy + dy, col)
                }
            }
        }
    }

    private fun drawClouds(camX: Int, animTime: Float) {
        val drift = (animTime * 5f).roundToInt()
        val scroll = (camX * 0.11f).roundToInt() + drift
        val span = virtualWidth + 96
        val positions = intArrayOf(24, 136, 252, 358)
        val heights = intArrayOf(18, 36, 14, 28)
        for (i in positions.indices) {
            val sx = Math.floorMod(positions[i] - scroll, span) - 36
            blitSprite(SpriteAtlas.cloudSmall, sx, heights[i], flipX = (i % 2 == 1))
        }
    }

    private fun drawJaggedMountains(
        scrollX: Int,
        baseY: Int,
        period: Int,
        baseHeight: Int,
        litColor: Int,
        shadeColor: Int,
        snowLit: Int,
        snowShade: Int,
        snowThreshold: Int,
        rimHighlight: Boolean
    ) {
        val half = period / 2
        for (x in 0 until virtualWidth) {
            val wx = x + scrollX
            val peakIdx = Math.floorDiv(wx, period)
            val phase = Math.floorMod(wx, period)
            val peakVar = ((peakIdx * 37) and 0x7) * 3 - 8
            val peakH = (baseHeight + peakVar).coerceAtLeast(22)
            val distFromPeak = abs(phase - half)
            val crag = (((wx * 13 + peakIdx * 7) and 3) - 1)
            val slopeHeight = peakH - (distFromPeak * peakH) / half + crag
            val h = slopeHeight.coerceIn(6, peakH + 4)

            val topY = (baseY - h).coerceAtLeast(16)
            val bottomY = baseY.coerceAtMost(virtualHeight - 1)
            val isLitSide = phase <= half

            for (y in topY..bottomY) {
                val depthFromTop = y - topY
                val snowJitter = if ((wx and 3) == 0) 2 else 0
                val color = when {
                    rimHighlight && depthFromTop < 2 && isLitSide -> snowLit
                    !rimHighlight && depthFromTop < snowThreshold + snowJitter -> {
                        if (isLitSide) snowLit else snowShade
                    }
                    isLitSide -> litColor
                    else -> shadeColor
                }
                pixelBuffer[y * virtualWidth + x] = color
            }
        }
    }

    private fun drawHillsAndTrees(scrollX: Int) {
        val hillPeriod = 128
        for (x in 0 until virtualWidth) {
            val wx = x + scrollX
            val hillIdx = Math.floorDiv(wx, hillPeriod)
            val phase = Math.floorMod(wx, hillPeriod)
            val norm = (phase - hillPeriod / 2).toFloat() / (hillPeriod / 2f)
            val amp = 18f + (Math.floorMod(hillIdx * 5, 3) * 4f)
            val h = ((1f - norm * norm) * amp).toInt()
            val topY = (166 - h).coerceIn(128, virtualHeight - 1)
            for (y in topY until virtualHeight) {
                val depth = y - topY
                pixelBuffer[y * virtualWidth + x] = when {
                    depth == 0 -> PixelPalette.HILL_HIGHLIGHT
                    depth < 4 -> PixelPalette.HILL_TOP
                    depth < 14 -> PixelPalette.HILL_BODY
                    else -> PixelPalette.HILL_DEEP
                }
            }
        }

        val treeStep = 68
        val firstTree = ((scrollX - 28) / treeStep) * treeStep
        var tx = firstTree
        while (tx < scrollX + virtualWidth + 28) {
            val screenX = tx - scrollX
            val idx = Math.floorDiv(tx, treeStep)
            val hillIdx = Math.floorDiv(tx + 8, hillPeriod)
            val phase = Math.floorMod(tx + 8, hillPeriod)
            val norm = (phase - hillPeriod / 2).toFloat() / (hillPeriod / 2f)
            val amp = 18f + (Math.floorMod(hillIdx * 5, 3) * 4f)
            val hillTopY = (166 - ((1f - norm * norm) * amp).toInt()).coerceIn(128, virtualHeight - 1)

            when (Math.floorMod(idx, 4)) {
                0 -> blitSprite(SpriteAtlas.treePine, screenX, hillTopY - 23)
                1 -> blitSprite(SpriteAtlas.treeOak, screenX, hillTopY - 19)
                2 -> blitSprite(SpriteAtlas.bush, screenX, hillTopY - 6)
                else -> blitSprite(SpriteAtlas.treePine, screenX, hillTopY - 22, flipX = true)
            }
            tx += treeStep
        }
    }

    private fun drawWorldGlows(engine: GameEngine, camX: Int, camY: Int) {
        val ts = GameConstants.TILE_SIZE
        val startRow = (camY / ts - 1).coerceAtLeast(0)
        val endRow = ((camY + virtualHeight) / ts + 1).coerceAtMost(engine.levelRows - 1)
        val startCol = (camX / ts - 1).coerceAtLeast(0)
        val endCol = ((camX + virtualWidth) / ts + 1).coerceAtMost(engine.levelCols - 1)

        for (r in startRow..endRow) {
            val cy = r * ts + 8 - camY
            for (c in startCol..endCol) {
                val tile = engine.grid[r][c]
                val cx = c * ts + 8 - camX
                if (tile == TileType.GEM) {
                    val pulse = 0.78f + 0.22f * sin(engine.animTime * 4.5f + c * 0.9f)
                    drawRadialPixelGlow(cx, cy - 2, 11, PixelPalette.GEM_LIGHT, (68 * pulse).toInt())
                } else if (tile == TileType.BRAZIER_ON) {
                    val flicker = 0.8f + 0.2f * sin(engine.animTime * 16f + c)
                    drawRadialPixelGlow(cx, cy - 5, 18, PixelPalette.FIRE_ORANGE, (96 * flicker).toInt())
                } else if (tile == TileType.GOAL) {
                    val pulse = 0.75f + 0.25f * sin(engine.animTime * 3.5f)
                    drawRadialPixelGlow(cx, cy - 3, 20, PixelPalette.SHRINE_GLOW, (95 * pulse).toInt())
                }
            }
        }
    }

    private fun drawTiles(engine: GameEngine, camX: Int, camY: Int) {
        val ts = GameConstants.TILE_SIZE
        val startRow = (camY / ts - 1).coerceAtLeast(0)
        val endRow = ((camY + virtualHeight) / ts + 1).coerceAtMost(engine.levelRows - 1)
        val startCol = (camX / ts - 1).coerceAtLeast(0)
        val endCol = ((camX + virtualWidth) / ts + 1).coerceAtMost(engine.levelCols - 1)
        val frameTick = (engine.animTime * 7f).toInt()

        for (r in startRow..endRow) {
            val sy = r * ts - camY
            for (c in startCol..endCol) {
                val tile = engine.grid[r][c]
                if (tile == TileType.EMPTY) continue
                val sx = c * ts - camX
                val sprite = when (tile) {
                    TileType.GRASS_TOP -> SpriteAtlas.tileGrassTop
                    TileType.DIRT -> SpriteAtlas.tileDirt
                    TileType.STONE -> SpriteAtlas.tileStone
                    TileType.MOSS_STONE -> SpriteAtlas.tileMossStone
                    TileType.CRACKED_STONE -> SpriteAtlas.tileCrackedStone
                    TileType.CRATE -> SpriteAtlas.tileCrate
                    TileType.SPIKE -> SpriteAtlas.tileSpike
                    TileType.BRAZIER_OFF -> SpriteAtlas.tileBrazierOff
                    TileType.BRAZIER_ON -> if ((frameTick + c) % 2 == 0) SpriteAtlas.tileBrazierOn1 else SpriteAtlas.tileBrazierOn2
                    TileType.GEM -> if ((frameTick + c) % 3 == 0) SpriteAtlas.tileGem2 else SpriteAtlas.tileGem1
                    TileType.CHECKPOINT_OFF -> SpriteAtlas.tileCheckpointOff
                    TileType.CHECKPOINT_ON -> SpriteAtlas.tileCheckpointOn
                    TileType.GOAL -> SpriteAtlas.tileGoalShrine
                    TileType.EMPTY -> null
                }
                if (sprite != null) {
                    blitSprite(sprite, sx, sy)
                }
            }
        }
    }

    private fun drawMovingPlatforms(engine: GameEngine, camX: Int, camY: Int) {
        for (mp in engine.movingPlatforms) {
            val sx = mp.x.roundToInt() - camX
            val sy = mp.y.roundToInt() - camY
            val pw = mp.width.roundToInt()
            val ph = mp.height.roundToInt()
            fillRect(sx, sy, pw, 2, PixelPalette.DRAGON_GOLD_LIGHT)
            fillRect(sx, sy + 2, pw, (ph - 2).coerceAtLeast(1), PixelPalette.OBSIDIAN_STONE_MID)
            fillRect(sx + 2, sy + 4, (pw - 4).coerceAtLeast(1), 2, PixelPalette.ASH_RIM)
        }
    }

    private fun drawMechanicsToBuffer(engine: GameEngine, camX: Int, camY: Int) {
        val ts = GameConstants.TILE_SIZE
        for (cp in engine.collapsingPlatforms) {
            if (cp.state == CollapsingPlatformState.COLLAPSED) continue
            val sx = cp.x.roundToInt() - camX
            val sy = cp.y.roundToInt() - camY
            val pw = cp.width.roundToInt()
            val ph = cp.height.roundToInt()
            fillRect(sx, sy, pw, 2, PixelPalette.CITADEL_STONE_LIGHT)
            fillRect(sx, sy + 2, pw, (ph - 2).coerceAtLeast(1), if (cp.state == CollapsingPlatformState.SHAKING) PixelPalette.CRACKED_FISSURE else PixelPalette.WOOD_MID)
        }
        for (sw in engine.switches) {
            val sx = sw.col * ts - camX
            val sy = sw.row * ts - camY
            fillRect(sx + 3, sy + 11, 10, 5, PixelPalette.CITADEL_STONE_MID)
            fillRect(sx + 5, sy + 4, 6, 7, if (sw.activated) PixelPalette.SHRINE_GLOW else PixelPalette.FIRE_ORANGE)
        }
        for (gate in engine.lockedGates) {
            if (gate.openProgress >= 0.99f) continue
            val sx = gate.col * ts + 2 - camX
            val topY = gate.topRow * ts - camY
            val fullH = (gate.bottomRow - gate.topRow + 1) * ts
            val visH = (fullH * (1f - gate.openProgress)).roundToInt().coerceAtLeast(0)
            if (visH > 0) {
                fillRect(sx, topY, 12, visH, PixelPalette.CITADEL_MORTAR)
                fillRect(sx + 2, topY, 2, visH, PixelPalette.STEEL_MID)
                fillRect(sx + 8, topY, 2, visH, PixelPalette.STEEL_MID)
            }
        }
        for (sh in engine.swingingHazards) {
            val bx = sh.bobX.roundToInt() - camX
            val by = sh.bobY.roundToInt() - camY
            val r = sh.bobRadiusPx.roundToInt()
            fillRect(bx - r, by - r, r * 2, r * 2, PixelPalette.STEEL_MID)
            fillRect(bx - 1, by - 1, 3, 3, PixelPalette.FIRE_RED)
        }
        for (rock in engine.fallingRocks) {
            if (rock.state == FallingRockState.COOLDOWN) continue
            val sx = rock.x.roundToInt() - camX
            val sy = rock.y.roundToInt() - camY
            fillRect(sx, sy, rock.width.roundToInt(), rock.height.roundToInt(), PixelPalette.CITADEL_STONE_MID)
            if (rock.state == FallingRockState.WARNING) {
                fillRect(sx + 4, sy + rock.height.roundToInt() + 2, 6, 4, PixelPalette.FIRE_RED)
            }
        }
    }

    private fun drawLevel4WorldSystemsToBuffer(engine: GameEngine, camX: Int, camY: Int) {
        val ts = GameConstants.TILE_SIZE
        for (c in engine.groundCrackPool.items) {
            if (!c.active) continue
            fillRect((c.x - c.width * 0.5f).roundToInt() - camX, c.y.roundToInt() - camY, c.width.roundToInt(), 2, PixelPalette.ABYSS_VEIN_CRIMSON)
        }
        for (obj in engine.destructibles) {
            if (!obj.isVisible) continue
            val col = when (obj.material) {
                DestructibleMaterial.WOOD, DestructibleMaterial.CRATE -> PixelPalette.WOOD_MID
                DestructibleMaterial.STONE -> PixelPalette.ABYSS_STONE_MID
                DestructibleMaterial.METAL -> PixelPalette.STEEL_MID
                DestructibleMaterial.ABYSSAL_CRYSTAL -> PixelPalette.ABYSS_ECLIPSE_RIM
            }
            fillRect(obj.x.roundToInt() - camX, obj.y.roundToInt() - camY, obj.width.roundToInt(), obj.height.roundToInt(), col)
        }
        for (plate in engine.pressurePlates) {
            fillRect(plate.col * ts - camX + 2, plate.row * ts + ts - 4 - camY, 12, 4, if (plate.pressed) PixelPalette.SHRINE_GLOW else PixelPalette.FIRE_ORANGE)
        }
        for (door in engine.timedDoors) {
            if (door.openProgress >= 0.99f) continue
            val fullH = (door.bottomRow - door.topRow + 1) * ts
            val visH = (fullH * (1f - door.openProgress)).roundToInt().coerceAtLeast(0)
            fillRect(door.col * ts + 2 - camX, door.topRow * ts - camY, 12, visH, PixelPalette.STEEL_DARK)
        }
        for (cr in engine.trapCrushers) {
            fillRect(cr.x.roundToInt() - camX, cr.y.roundToInt() - camY, cr.width.roundToInt(), cr.height.roundToInt(), PixelPalette.ABYSS_STONE_MID)
        }
        for (blade in engine.hiddenBlades) {
            if (blade.extensionRatio > 0.1f) {
                val h = (blade.maxHeight * blade.extensionRatio).roundToInt().coerceAtLeast(1)
                fillRect(blade.x.roundToInt() - camX, blade.y.roundToInt() - h - camY, blade.width.roundToInt(), h, PixelPalette.STEEL_BRIGHT)
            }
        }
        for (saw in engine.rotatingBlades) {
            val r = saw.radius.roundToInt()
            fillRect(saw.x.roundToInt() - r - camX, saw.y.roundToInt() - r - camY, r * 2, r * 2, PixelPalette.STEEL_LIGHT)
        }
    }

    private fun drawCrucibleMechanicsToBuffer(engine: GameEngine, camX: Int, camY: Int) {
        val ts = GameConstants.TILE_SIZE
        for (ch in engine.lavaChannels) {
            val sx = ch.x.roundToInt() - camX
            val sy = ch.y.roundToInt() - camY
            val w = ch.width.roundToInt()
            val h = ch.height.roundToInt()
            fillRect(sx, sy + (h * 0.7f).roundToInt(), w, (h * 0.3f).roundToInt().coerceAtLeast(1), PixelPalette.CRUCIBLE_SLAG_COLD)
            if (ch.fillLevel > 0.05f) {
                val fh = (h * ch.fillLevel).roundToInt().coerceAtLeast(1)
                fillRect(sx, sy + h - fh, w, fh, PixelPalette.CRUCIBLE_LAVA_BRIGHT)
            }
        }
        for (gate in engine.sluiceGates) {
            val closedH = (gate.height * (1f - gate.openProgress)).roundToInt()
            if (closedH > 0) {
                fillRect(gate.x.roundToInt() - camX, gate.y.roundToInt() - camY, gate.width.roundToInt(), closedH, PixelPalette.STEEL_DARK)
            }
        }
        for (sw in engine.sluiceSwitches) {
            fillRect(sw.col * ts - camX + 4, sw.row * ts - camY + 6, 8, 10, if (sw.toggled) PixelPalette.SHRINE_GLOW else PixelPalette.CRUCIBLE_LAVA_CORE)
        }
        for (vent in engine.steamVents) {
            val sx = vent.x.roundToInt() - camX
            val ny = vent.nozzleY.roundToInt() - camY
            fillRect(sx, ny - 3, vent.width.roundToInt(), 3, PixelPalette.STEEL_MID)
            if (vent.phase == SteamVentPhase.ACTIVE) {
                val h = (vent.jetHeight * vent.jetRatio).roundToInt().coerceAtLeast(1)
                fillRect(sx + 2, ny - 3 - h, (vent.width - 4f).roundToInt().coerceAtLeast(1), h, if (vent.isFireVent) PixelPalette.CRUCIBLE_LAVA_CORE else PixelPalette.CITADEL_MOON_CORE)
            }
        }
        for (cart in engine.forgeCarts) {
            fillRect(cart.x.roundToInt() - camX, (cart.y - cart.height).roundToInt() - camY, cart.width.roundToInt(), cart.height.roundToInt(), PixelPalette.STEEL_DARK)
        }
        for (h in engine.rotatingHammers) {
            val hw = h.headWidth.roundToInt()
            val hh = h.headHeight.roundToInt()
            fillRect((h.headCenterX - hw * 0.5f).roundToInt() - camX, (h.headCenterY - hh * 0.5f).roundToInt() - camY, hw, hh, PixelPalette.CRUCIBLE_TURF_BRIGHT)
        }
    }

    private fun drawVorakToBuffer(engine: GameEngine, camX: Int, camY: Int) {
        val boss = engine.vorakBoss ?: return
        if (boss.state == VorakBossState.DEFEATED && boss.isPermanentlyDefeated) return
        val hitFlash = (boss.hitFlashTimer / 0.16f).coerceIn(0f, 1f)
        vorakRasterizer.renderVorak(
            rig = boss.driver.rig,
            facingRight = boss.facingRight,
            hitFlashAmount = hitFlash,
            anchorScreenX = (boss.x + boss.width * 0.5f).roundToInt() - camX,
            anchorScreenY = (boss.y + boss.height).roundToInt() - camY,
            destBuffer = pixelBuffer,
            destWidth = virtualWidth,
            destHeight = virtualHeight
        )
    }

    private fun drawWaterAndAtmosphereToBuffer(engine: GameEngine, camX: Int, camY: Int) {
        for (wz in engine.waterZones) {
            val sx = wz.x.roundToInt() - camX
            val sy = wz.surfaceY.roundToInt() - camY
            val h = ((wz.y + wz.height) - wz.surfaceY).roundToInt().coerceAtLeast(0)
            if (h > 0) {
                blendRect(sx, sy, wz.width.roundToInt(), h, 0x0F3A52, 110)
                fillRect(sx, sy, wz.width.roundToInt(), 1, PixelPalette.ABYSS_WATER_SURFACE)
            }
        }
        for (f in engine.debrisPool.items) {
            if (!f.active) continue
            fillRect(f.x.roundToInt() - camX, f.y.roundToInt() - camY, f.size.roundToInt().coerceAtLeast(1), f.size.roundToInt().coerceAtLeast(1), PixelPalette.ABYSS_STONE_LIGHT)
        }
        for (p in engine.atmospherePool.items) {
            if (!p.active) continue
            fillRect(p.x.roundToInt() - camX, p.y.roundToInt() - camY, p.size.roundToInt().coerceAtLeast(1), 1, PixelPalette.ABYSS_CLOUD_TOP)
        }
    }

    private fun drawFinishLine(engine: GameEngine, camX: Int, camY: Int) {
        val lineX = engine.finishLineX.roundToInt() - camX
        if (lineX < -24 || lineX > virtualWidth + 24) return

        val topY = 18 - camY
        val bottomY = (engine.levelRows - 2) * GameConstants.TILE_SIZE - camY
        val pulse = 0.74f + 0.26f * sin(engine.animTime * 4.2f)
        val glowCol = if (engine.isGoalLocked) PixelPalette.FIRE_RED else PixelPalette.DRAGON_GOLD_LIGHT

        drawRadialPixelGlow(lineX + 4, topY + 10, 18, glowCol, (96 * pulse).toInt())
        for (y in topY until bottomY) {
            blendPixel(lineX + 2, y, if (engine.isGoalLocked) PixelPalette.FIRE_RED else PixelPalette.DRAGON_GOLD_HIGHLIGHT, 90)
            blendPixel(lineX + 3, y, if (engine.isGoalLocked) PixelPalette.FIRE_ORANGE else PixelPalette.SHRINE_GLOW, 110)
            blendPixel(lineX + 4, y, if (engine.isGoalLocked) PixelPalette.FIRE_RED else PixelPalette.DRAGON_GOLD_HIGHLIGHT, 90)
        }
    }

    private fun drawBasicEnemies(engine: GameEngine, camX: Int, camY: Int) {
        for (enemy in engine.enemies) {
            if (enemy.lifecycleState == EnemyLifecycleState.CLEANUP) continue
            val hitFlash = (enemy.hitFlashTimer / 0.18f).coerceIn(0f, 1f)
            basicEnemyRasterizer.renderEnemy(
                pose = enemy.animPlayer.pose,
                facingRight = enemy.facingRight,
                hitFlashAmount = hitFlash,
                hitboxScreenX = enemy.x.roundToInt() - camX,
                hitboxScreenY = enemy.y.roundToInt() - camY,
                hitboxWidth = BasicEnemy.WIDTH.roundToInt(),
                hitboxHeight = BasicEnemy.HEIGHT.roundToInt(),
                destBuffer = pixelBuffer,
                destWidth = virtualWidth,
                destHeight = virtualHeight
            )
            if (enemy.isElite && enemy.lifecycleState == EnemyLifecycleState.ALIVE) {
                val cx = enemy.x.roundToInt() - camX + 4
                val cy = enemy.y.roundToInt() - camY - 3
                fillRect(cx, cy, 8, 2, PixelPalette.DRAGON_GOLD_LIGHT)
            }
        }
    }

    private fun drawEliteEnemies(engine: GameEngine, camX: Int, camY: Int) {
        for (elite in engine.eliteEnemies) {
            if (elite.lifecycleState == EliteEnemyLifecycleState.CLEANUP) continue
            val hitFlash = (elite.hitFlashTimer / 0.16f).coerceIn(0f, 1f)
            eliteEnemyRasterizer.renderEnemy(
                pose = elite.animPlayer.pose,
                facingRight = elite.facingRight,
                hitFlashAmount = hitFlash,
                hitboxScreenX = elite.x.roundToInt() - camX,
                hitboxScreenY = elite.y.roundToInt() - camY,
                hitboxWidth = EliteEnemy.WIDTH.roundToInt(),
                hitboxHeight = EliteEnemy.HEIGHT.roundToInt(),
                destBuffer = pixelBuffer,
                destWidth = virtualWidth,
                destHeight = virtualHeight
            )
            if (elite.lifecycleState == EliteEnemyLifecycleState.ALIVE) {
                val barW = 16
                val bx = elite.x.roundToInt() - camX + (EliteEnemy.WIDTH.roundToInt() - barW) / 2
                val by = elite.y.roundToInt() - camY - 5
                fillRect(bx, by, barW, 2, 0xFF1A0C12.toInt())
                val fillW = ((barW * elite.hp) / elite.maxHp.coerceAtLeast(1)).coerceIn(0, barW)
                fillRect(bx, by, fillW, 2, 0xFFE32638.toInt())
            }
        }
    }

    private fun drawDragonKing(engine: GameEngine, camX: Int, camY: Int) {
        if (engine.isDead) return

        if (engine.onGround) {
            val shadowX = engine.dragonX.roundToInt() - camX + 1
            val shadowY = (engine.dragonY + GameConstants.DRAGON_HEIGHT).roundToInt() - camY
            for (dx in 0 until 10) {
                blendPixel(shadowX + dx, shadowY, PixelPalette.OUTLINE, 95)
            }
        }

        if (engine.invulnTimer > 0f && ((engine.animTime * 18f).toInt() % 2 == 0)) {
            return
        }

        val isFireBlast = engine.fireTimer > 0f || engine.fireBlastTimer > 0f
        val isBigFireBlast = engine.fireBlastTimer > 0f
        val isMouthOpen = isFireBlast || engine.ambientMouthOpen
        engine.dragonModel.mouthOffsetPx(engine.facingRight, mouthOffsetScratch)
        val mouthScreenX = (engine.dragonX + mouthOffsetScratch[0]).roundToInt() - camX
        val mouthScreenY = (engine.dragonY + mouthOffsetScratch[1]).roundToInt() - camY

        if (isBigFireBlast) {
            drawRadialPixelGlow(mouthScreenX, mouthScreenY, 24, PixelPalette.FIRE_YELLOW, 128)
        } else if (isFireBlast) {
            drawRadialPixelGlow(mouthScreenX, mouthScreenY, 17, PixelPalette.FIRE_ORANGE, 102)
        } else if (isMouthOpen) {
            drawRadialPixelGlow(mouthScreenX, mouthScreenY, 8, PixelPalette.FIRE_YELLOW, 52)
        }

        dragonRasterizer.renderDragon(
            model = engine.dragonModel,
            facingRight = engine.facingRight,
            hitboxScreenX = engine.dragonX.roundToInt() - camX,
            hitboxScreenY = engine.dragonY.roundToInt() - camY,
            hitboxWidth = GameConstants.DRAGON_WIDTH.roundToInt(),
            hitboxHeight = GameConstants.DRAGON_HEIGHT.roundToInt(),
            destBuffer = pixelBuffer,
            destWidth = virtualWidth,
            destHeight = virtualHeight
        )
    }

    private fun drawParticles(engine: GameEngine, camX: Int, camY: Int) {
        for (i in engine.particles.indices) {
            val p = engine.particles[i]
            if (!p.active) continue
            if (p.kind == ParticleKind.FLAME && (i and 1) == 0) {
                val px = p.x.roundToInt() - camX
                val py = p.y.roundToInt() - camY
                val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
                val alpha = ((1f - progress) * 64f).toInt().coerceIn(0, 68)
                if (alpha > 8) {
                    drawRadialPixelGlow(px + 1, py + 1, 8, PixelPalette.FIRE_ORANGE, alpha)
                }
            } else if (p.kind == ParticleKind.AMBIENT_SPARK) {
                val px = p.x.roundToInt() - camX
                val py = p.y.roundToInt() - camY
                val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
                val alpha = ((1f - progress) * 48f).toInt().coerceIn(0, 50)
                if (alpha > 6) {
                    drawRadialPixelGlow(px, py, 5, PixelPalette.FIRE_YELLOW, alpha)
                }
            }
        }

        for (p in engine.particles) {
            if (!p.active) continue
            val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
            val px = p.x.roundToInt() - camX
            val py = p.y.roundToInt() - camY
            if (p.kind == ParticleKind.SMOKE) {
                blendRect(px, py, p.size, p.size, PixelPalette.FIRE_SMOKE, ((1f - progress) * 145).toInt())
            } else {
                val color = when (p.kind) {
                    ParticleKind.FLAME -> when {
                        progress < 0.16f -> PixelPalette.FIRE_WHITE
                        progress < 0.38f -> PixelPalette.FIRE_YELLOW
                        progress < 0.68f -> PixelPalette.FIRE_ORANGE
                        progress < 0.86f -> PixelPalette.FIRE_RED
                        else -> PixelPalette.FIRE_CRIMSON
                    }
                    ParticleKind.AMBIENT_SPARK -> when {
                        progress < 0.35f -> PixelPalette.FIRE_WHITE
                        progress < 0.72f -> PixelPalette.FIRE_YELLOW
                        else -> PixelPalette.FIRE_ORANGE
                    }
                    ParticleKind.SPARK -> if (progress < 0.5f) PixelPalette.FIRE_YELLOW else PixelPalette.FIRE_ORANGE
                    ParticleKind.TAIL_SHOCK -> if (progress < 0.4f) PixelPalette.DRAGON_GOLD_LIGHT else PixelPalette.FIRE_ORANGE
                    ParticleKind.WOOD_ASH -> if (progress < 0.45f) PixelPalette.WOOD_LIGHT else PixelPalette.WOOD_DARK
                    ParticleKind.SMOKE -> PixelPalette.FIRE_SMOKE
                }
                fillRect(px, py, p.size, p.size, color)
            }
        }
    }

    private fun drawRadialPixelGlow(cx: Int, cy: Int, radius: Int, glowColor: Int, maxAlpha: Int) {
        if (maxAlpha <= 0 || radius <= 0) return
        val rSq = radius * radius
        val minY = maxOf(0, cy - radius)
        val maxY = minOf(virtualHeight - 1, cy + radius)
        val minX = maxOf(0, cx - radius)
        val maxX = minOf(virtualWidth - 1, cx + radius)
        if (minX > maxX || minY > maxY) return

        val gr = (glowColor ushr 16) and 0xFF
        val gg = (glowColor ushr 8) and 0xFF
        val gb = glowColor and 0xFF

        for (y in minY..maxY) {
            val dy = y - cy
            val dy2 = dy * dy
            val rowOffset = y * virtualWidth
            for (x in minX..maxX) {
                val dx = x - cx
                val d2 = dx * dx + dy2
                if (d2 >= rSq) continue
                val norm = 1f - (d2.toFloat() / rSq.toFloat())
                val quantized = ((norm * norm * 5f).toInt() / 5f)
                val alpha = (maxAlpha * quantized).toInt()
                if (alpha <= 2) continue

                val dst = pixelBuffer[rowOffset + x]
                val dr = (dst ushr 16) and 0xFF
                val dg = (dst ushr 8) and 0xFF
                val db = dst and 0xFF
                val inv = 255 - alpha
                val nr = ((dr * inv + gr * alpha) ushr 8).coerceAtMost(255)
                val ng = ((dg * inv + gg * alpha) ushr 8).coerceAtMost(255)
                val nb = ((db * inv + gb * alpha) ushr 8).coerceAtMost(255)
                pixelBuffer[rowOffset + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
    }

    private fun blitSprite(sprite: PixelSprite, destX: Int, destY: Int, flipX: Boolean = false) {
        if (destX + sprite.width <= 0 || destX >= virtualWidth || destY + sprite.height <= 0 || destY >= virtualHeight) {
            return
        }
        val startY = maxOf(0, -destY)
        val endY = minOf(sprite.height, virtualHeight - destY)
        val startX = maxOf(0, -destX)
        val endX = minOf(sprite.width, virtualWidth - destX)

        val srcPixels = sprite.pixels
        val sw = sprite.width
        for (sy in startY until endY) {
            val dstRow = (destY + sy) * virtualWidth
            val srcRow = sy * sw
            for (sx in startX until endX) {
                val srcCol = if (flipX) (sw - 1 - sx) else sx
                val color = srcPixels[srcRow + srcCol]
                if (color != PixelPalette.TRANSPARENT) {
                    pixelBuffer[dstRow + destX + sx] = color
                }
            }
        }
    }

    private fun fillRect(x: Int, y: Int, w: Int, h: Int, color: Int) {
        val startX = maxOf(0, x)
        val endX = minOf(virtualWidth, x + w)
        val startY = maxOf(0, y)
        val endY = minOf(virtualHeight, y + h)
        if (startX >= endX || startY >= endY) return
        for (py in startY until endY) {
            pixelBuffer.fill(color, py * virtualWidth + startX, py * virtualWidth + endX)
        }
    }

    private fun blendRect(x: Int, y: Int, w: Int, h: Int, color: Int, alpha: Int) {
        if (alpha <= 0) return
        val startX = maxOf(0, x)
        val endX = minOf(virtualWidth, x + w)
        val startY = maxOf(0, y)
        val endY = minOf(virtualHeight, y + h)
        for (py in startY until endY) {
            for (px in startX until endX) {
                blendPixel(px, py, color, alpha)
            }
        }
    }

    private fun blendPixel(x: Int, y: Int, color: Int, alpha: Int) {
        if (x !in 0 until virtualWidth || y !in 0 until virtualHeight || alpha <= 0) return
        val a = alpha.coerceIn(0, 255)
        val inv = 255 - a
        val idx = y * virtualWidth + x
        val dst = pixelBuffer[idx]
        val sr = (color ushr 16) and 0xFF
        val sg = (color ushr 8) and 0xFF
        val sb = color and 0xFF
        val dr = (dst ushr 16) and 0xFF
        val dg = (dst ushr 8) and 0xFF
        val db = dst and 0xFF
        val nr = ((dr * inv + sr * a) ushr 8).coerceAtMost(255)
        val ng = ((dg * inv + sg * a) ushr 8).coerceAtMost(255)
        val nb = ((db * inv + sb * a) ushr 8).coerceAtMost(255)
        pixelBuffer[idx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    private fun setPixel(x: Int, y: Int, color: Int) {
        if (x in 0 until virtualWidth && y in 0 until virtualHeight) {
            pixelBuffer[y * virtualWidth + x] = color
        }
    }
}
