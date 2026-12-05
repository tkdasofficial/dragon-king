package com.dragonking.android.core

import com.dragonking.android.audio.RetroSoundPlayer
import com.dragonking.android.entities.bosses.BossAssetPathResolver
import com.dragonking.android.entities.bosses.BossRegistry
import com.dragonking.android.entities.bosses.WorkspaceFileBossPathResolver
import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.graphics.MinecraftBlockTextures
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.graphics.SpriteAtlas
import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelRegistry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

data class StartupTimingConfig(
    val blackScreenMillis: Long = 380L,
    val heavenFadeInMillis: Long = 650L,
    val heavenHoldMillis: Long = 950L,
    val heavenFadeOutMillis: Long = 550L,
    val bannerMinShowcaseMillis: Long = 1200L
)

enum class StartupLoadingStep {
    CATALOG,
    SPRITES,
    TEXTURES,
    RENDERER,
    AUDIO,
    WORLD,
    READY
}

enum class LevelLoadingStep {
    VALIDATE_LEVEL,
    BUILD_MAP,
    PRELOAD_BIOME,
    SPAWN_ENTITIES,
    PREPARE_AUDIO,
    READY
}

data class StartupBannerUiState(
    val isInitializing: Boolean = true,
    val errorMessage: String? = null
)

data class MainLoadingUiState(
    val progressFraction: Float = 0f,
    val percent: Int = 0,
    val step: StartupLoadingStep = StartupLoadingStep.CATALOG,
    val isComplete: Boolean = false,
    val errorMessage: String? = null
)

data class LevelLoadingUiState(
    val levelId: String = "",
    val levelNumber: Int = 1,
    val levelName: String = "",
    val biome: LevelBiome = LevelBiome.EMERALD_FOOTHILLS,
    val progressFraction: Float = 0f,
    val percent: Int = 0,
    val step: LevelLoadingStep = LevelLoadingStep.VALIDATE_LEVEL,
    val isComplete: Boolean = false,
    val errorMessage: String? = null
)

data class CoreStartupResult(
    val settings: GameSettings,
    val bundle: PersistedPlayerBundle
)

interface LoadingExecutionHooks {
    fun onValidateCatalog() {}
    fun onCompileSprites() {}
    fun onBakeTexturesStep(stepIndex: Int) {}
    fun onWarmRenderer() {}
    fun onWarmAudio() {}
    fun onPrepareWorld() {}
    fun onBeforeLevelStep(levelId: String, step: LevelLoadingStep) {}
}

object DefaultLoadingExecutionHooks : LoadingExecutionHooks

/**
 * Coordinates genuine asynchronous initialization for Stage 3 (Core Systems),
 * Stage 4 (Main Game Assets 0%..100%), and Reusable Individual Level Loading (0%..100%).
 */
class StartupAndLoadingCoordinator(
    private val settingsRepository: SettingsRepository,
    private val playerDataRepository: PlayerDataRepository,
    private val workerDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val hooks: LoadingExecutionHooks = DefaultLoadingExecutionHooks,
    private val bossAssetResolver: BossAssetPathResolver = WorkspaceFileBossPathResolver()
) {
    suspend fun initializeStartupCore(): CoreStartupResult = withContext(workerDispatcher) {
        val loadedSettings = settingsRepository.loadInitial()
        val loadedBundle = playerDataRepository.loadInitialBundle()
        check(LevelRegistry.defaultLevel.rows.isNotEmpty()) { "Default stage grid missing." }
        check(DragonRegistry.RED_DRAGON.id.isNotBlank()) { "Primary dragon definition missing." }
        check(BossRegistry.VORAK.id == "VORAK" && BossRegistry.VORAK.displayName == "VORAK") {
            "VORAK boss registration missing."
        }
        CoreStartupResult(settings = loadedSettings, bundle = loadedBundle)
    }

    suspend fun loadMainGameAssets(
        engine: GameEngine,
        renderer: PixelRenderer,
        soundPlayer: RetroSoundPlayer,
        targetLevelId: String,
        onProgress: (MainLoadingUiState) -> Unit
    ): GameLevel = withContext(workerDispatcher) {
        onProgress(MainLoadingUiState(0.04f, 4, StartupLoadingStep.CATALOG))
        hooks.onValidateCatalog()
        check(PlayerCatalog.allCharacters.isNotEmpty()) { "Character catalog is empty." }
        check(PlayerCatalog.allInventoryItems.isNotEmpty()) { "Inventory catalog is empty." }
        check(PlayerCatalog.dailyMissions.isNotEmpty()) { "Daily missions catalog is empty." }
        yield()
        onProgress(MainLoadingUiState(0.15f, 15, StartupLoadingStep.CATALOG))

        onProgress(MainLoadingUiState(0.18f, 18, StartupLoadingStep.SPRITES))
        hooks.onCompileSprites()
        check(SpriteAtlas.dragonIdle1.pixels.isNotEmpty()) { "Dragon sprite compilation failed." }
        check(SpriteAtlas.tileGrassTop.pixels.isNotEmpty()) { "Terrain sprite compilation failed." }
        val loadedBosses = BossRegistry.preloadAll(bossAssetResolver)
        check(loadedBosses[BossRegistry.VORAK.id]?.isLoaded == true) {
            "VORAK boss assets failed to load."
        }
        yield()
        onProgress(MainLoadingUiState(0.30f, 30, StartupLoadingStep.SPRITES))

        val totalTexSteps = MinecraftBlockTextures.WARMUP_STEP_COUNT
        for (i in 0 until totalTexSteps) {
            hooks.onBakeTexturesStep(i)
            MinecraftBlockTextures.warmUpStep(i)
            val pct = 32 + (((i + 1) * 30) / totalTexSteps)
            onProgress(
                MainLoadingUiState(
                    progressFraction = pct / 100f,
                    percent = pct,
                    step = StartupLoadingStep.TEXTURES
                )
            )
            yield()
        }

        onProgress(MainLoadingUiState(0.68f, 68, StartupLoadingStep.RENDERER))
        hooks.onWarmRenderer()
        renderer.warmUpPipeline(engine)
        yield()
        onProgress(MainLoadingUiState(0.80f, 80, StartupLoadingStep.RENDERER))

        onProgress(MainLoadingUiState(0.84f, 84, StartupLoadingStep.AUDIO))
        hooks.onWarmAudio()
        val preparedCues = soundPlayer.warmUpAudio()
        check(preparedCues > 0) { "Audio synthesizer initialization failed." }
        yield()
        onProgress(MainLoadingUiState(0.92f, 92, StartupLoadingStep.AUDIO))

        onProgress(MainLoadingUiState(0.95f, 95, StartupLoadingStep.WORLD))
        hooks.onPrepareWorld()
        val selectedLevel = LevelRegistry.getById(targetLevelId)
        engine.loadLevel(selectedLevel)
        engine.stepLobbyPreview(1f / 60f)
        yield()

        onProgress(
            MainLoadingUiState(
                progressFraction = 1f,
                percent = 100,
                step = StartupLoadingStep.READY,
                isComplete = true
            )
        )
        selectedLevel
    }

    suspend fun loadLevelAssets(
        levelId: String,
        engine: GameEngine,
        renderer: PixelRenderer,
        soundPlayer: RetroSoundPlayer,
        onProgress: (LevelLoadingUiState) -> Unit
    ): GameLevel = withContext(workerDispatcher) {
        val levelIndex = LevelRegistry.all.indexOfFirst { it.config.id == levelId }
        val resolvedLevel = LevelRegistry.all.getOrNull(levelIndex)
            ?: error("Selected stage '$levelId' could not be found.")
        val levelNumber = levelIndex + 1

        fun emit(pct: Int, step: LevelLoadingStep, done: Boolean = false) {
            onProgress(
                LevelLoadingUiState(
                    levelId = resolvedLevel.config.id,
                    levelNumber = levelNumber,
                    levelName = resolvedLevel.config.name,
                    biome = resolvedLevel.config.biome,
                    progressFraction = (pct / 100f).coerceIn(0f, 1f),
                    percent = pct.coerceIn(0, 100),
                    step = step,
                    isComplete = done
                )
            )
        }

        emit(8, LevelLoadingStep.VALIDATE_LEVEL)
        hooks.onBeforeLevelStep(levelId, LevelLoadingStep.VALIDATE_LEVEL)
        val has3DWorld = resolvedLevel.createWorld3D() != null
        check(has3DWorld || resolvedLevel.rows.isNotEmpty()) { "Stage layout is empty for ${resolvedLevel.config.name}." }
        yield()
        emit(18, LevelLoadingStep.VALIDATE_LEVEL)

        emit(25, LevelLoadingStep.BUILD_MAP)
        hooks.onBeforeLevelStep(levelId, LevelLoadingStep.BUILD_MAP)
        if (!has3DWorld) {
            val previewGrid = resolvedLevel.createGrid()
            check(previewGrid.isNotEmpty() && previewGrid[0].isNotEmpty()) {
                "Failed to build tile grid for ${resolvedLevel.config.name}."
            }
        }
        yield()
        emit(42, LevelLoadingStep.BUILD_MAP)

        emit(50, LevelLoadingStep.PRELOAD_BIOME)
        hooks.onBeforeLevelStep(levelId, LevelLoadingStep.PRELOAD_BIOME)
        MinecraftBlockTextures.warmUpBiome(resolvedLevel.config.biome)
        renderer.warmUpPipeline(engine)
        yield()
        emit(66, LevelLoadingStep.PRELOAD_BIOME)

        emit(72, LevelLoadingStep.SPAWN_ENTITIES)
        hooks.onBeforeLevelStep(levelId, LevelLoadingStep.SPAWN_ENTITIES)
        engine.loadLevel(resolvedLevel)
        yield()
        emit(88, LevelLoadingStep.SPAWN_ENTITIES)

        emit(92, LevelLoadingStep.PREPARE_AUDIO)
        hooks.onBeforeLevelStep(levelId, LevelLoadingStep.PREPARE_AUDIO)
        soundPlayer.warmUpAudio()
        yield()

        emit(100, LevelLoadingStep.READY, done = true)
        resolvedLevel
    }
}
