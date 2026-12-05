package com.dragonking.android.ui

import android.content.Context
import com.dragonking.android.audio.HapticFeedbackManager
import com.dragonking.android.audio.RetroSoundPlayer
import com.dragonking.android.audio.SoundCue
import com.dragonking.android.backup.BackupOperationResult
import com.dragonking.android.backup.BackupPreferencesRepository
import com.dragonking.android.backup.BackupPreferencesState
import com.dragonking.android.backup.BackupRestorePayload
import com.dragonking.android.backup.BackupStorageStatus
import com.dragonking.android.backup.BackupUiState
import com.dragonking.android.backup.ExternalFolderBackupManager
import com.dragonking.android.backup.FolderInspectionResult
import com.dragonking.android.backup.PendingFolderBackupDecision
import com.dragonking.android.backup.PendingZipRestore
import com.dragonking.android.backup.ZipBackupManager
import com.dragonking.android.backup.ZipImportResult
import com.dragonking.android.core.DefaultLoadingExecutionHooks
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.HudSnapshot
import com.dragonking.android.core.InputController
import com.dragonking.android.core.InputState
import com.dragonking.android.core.LevelLoadingUiState
import com.dragonking.android.core.LoadingExecutionHooks
import com.dragonking.android.core.MainLoadingUiState
import com.dragonking.android.core.StartupAndLoadingCoordinator
import com.dragonking.android.core.StartupBannerUiState
import com.dragonking.android.core.StartupTimingConfig
import com.dragonking.android.entities.bosses.AndroidAssetBossPathResolver
import com.dragonking.android.entities.bosses.BossAssetPathResolver
import com.dragonking.android.entities.bosses.CompositeBossAssetPathResolver
import com.dragonking.android.entities.bosses.WorkspaceFileBossPathResolver
import com.dragonking.android.graphics.CompatibilityEvaluation
import com.dragonking.android.graphics.DeviceCapabilityDetector
import com.dragonking.android.graphics.DeviceCapabilityProfile
import com.dragonking.android.graphics.FramePerformanceMonitor
import com.dragonking.android.graphics.GraphicsBenchmarkRunner
import com.dragonking.android.graphics.GraphicsCompatibilityMatrix
import com.dragonking.android.graphics.PerformanceTelemetrySnapshot
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.progression.AchievementViewModel
import com.dragonking.android.progression.AuthProvider
import com.dragonking.android.progression.DailyLoginState
import com.dragonking.android.progression.DailyMissionEventType
import com.dragonking.android.progression.DailyMissionState
import com.dragonking.android.progression.EquipmentSlot
import com.dragonking.android.progression.GameReward
import com.dragonking.android.progression.GuestAccountValidator
import com.dragonking.android.progression.LocalDragonPassViewState
import com.dragonking.android.progression.LocalLiveOpsCatalog
import com.dragonking.android.progression.LocalLiveOpsCatalogSnapshot
import com.dragonking.android.progression.LocalPlayerAccount
import com.dragonking.android.progression.MailEntryState
import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.progression.PlayerProgressionState
import com.dragonking.android.progression.PlayerXpCalculator
import com.dragonking.android.progression.RoyalePrizeModel
import com.dragonking.android.progression.RoyaleSpinOutcome
import com.dragonking.android.progression.UsernameValidationResult
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.ControlsSettingsState
import com.dragonking.android.settings.CustomHudLayout
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.JoystickMode
import com.dragonking.android.settings.JumpInputMode
import com.dragonking.android.settings.NotificationTypeId
import com.dragonking.android.settings.SettingsCategory
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.settings.SoundChannelId
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.settings.VibrationEventId
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.world.LevelRegistry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

enum class GameScreenMode {
    STARTUP_BLACK,
    STARTUP_HEAVEN,
    STARTUP_BANNER,
    STARTUP_MAIN_LOADING,
    BACKUP_STORAGE_SETUP,
    HOME,
    CAMPAIGN_LEVEL_SELECT,
    PROFILE,
    CHARACTERS,
    INVENTORY,
    EVENTS,
    MAIL,
    LEVEL_LOADING,
    PLAYING
}

data class PlayerProfileStats(
    val playerId: String = "",
    val accountLevel: Int = 1,
    val currentXp: Int = 0,
    val nextLevelXp: Int = 100,
    val totalPlayTimeSeconds: Float = 0f,
    val totalCoinsCollected: Int = 0,
    val totalEnemiesDefeated: Int = 0,
    val totalCratesBurned: Int = 0,
    val totalBraziersLit: Int = 0,
    val totalLevelClears: Int = 0
) {
    val xpProgress: Float
        get() = if (nextLevelXp <= 0) 0f else (currentXp.toFloat() / nextLevelXp.toFloat()).coerceIn(0f, 1f)

    val xpRemainingToNextLevel: Int
        get() = (nextLevelXp - currentXp).coerceAtLeast(0)
}

class GameViewModel(
    appContext: Context? = null,
    private val playerDataRepository: PlayerDataRepository = PlayerDataRepository(appContext),
    private val settingsRepository: SettingsRepository = SettingsRepository(appContext),
    private val startWithStartupFlow: Boolean = (appContext != null),
    private val useLevelLoadingScreen: Boolean = startWithStartupFlow,
    private val startupTimingConfig: StartupTimingConfig = StartupTimingConfig(),
    mainDispatcher: CoroutineDispatcher? = null,
    private val workerDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val loadingHooks: LoadingExecutionHooks = DefaultLoadingExecutionHooks,
    private val backupPreferencesRepository: BackupPreferencesRepository = BackupPreferencesRepository(appContext),
    externalFolderBackupManagerOverride: ExternalFolderBackupManager? = null,
    private val zipBackupManager: ZipBackupManager = ZipBackupManager()
) {
    private val appContextOrNull: Context? = appContext?.applicationContext
    private val externalFolderBackupManager: ExternalFolderBackupManager? =
        externalFolderBackupManagerOverride ?: appContextOrNull?.let { ExternalFolderBackupManager(it) }

    private val bossAssetResolver: BossAssetPathResolver = appContextOrNull?.assets?.let { assets ->
        CompositeBossAssetPathResolver(
            listOf(
                AndroidAssetBossPathResolver(assets),
                WorkspaceFileBossPathResolver()
            )
        )
    } ?: WorkspaceFileBossPathResolver()

    val engine = GameEngine(bossAssetResolver = bossAssetResolver)
    val renderer = PixelRenderer()
    val framePerformanceMonitor = FramePerformanceMonitor()
    private val soundPlayer = RetroSoundPlayer()
    private val haptics = HapticFeedbackManager(appContext)
    private val secureRandom = SecureRandom()

    private val resolvedMainDispatcher: CoroutineDispatcher =
        mainDispatcher ?: if (appContext != null) Dispatchers.Main.immediate else Dispatchers.Unconfined
    private val vmScope = CoroutineScope(SupervisorJob() + resolvedMainDispatcher)

    private val coordinator = StartupAndLoadingCoordinator(
        settingsRepository = settingsRepository,
        playerDataRepository = playerDataRepository,
        workerDispatcher = workerDispatcher,
        hooks = loadingHooks,
        bossAssetResolver = bossAssetResolver
    )

    private var startupJob: Job? = null
    private var levelLoadJob: Job? = null
    private var benchmarkJob: Job? = null
    private var autoSyncJob: Job? = null

    private val _screenMode = MutableStateFlow(
        if (startWithStartupFlow) GameScreenMode.STARTUP_BLACK else GameScreenMode.HOME
    )
    val screenMode: StateFlow<GameScreenMode> = _screenMode.asStateFlow()

    private val _heavenLogoAlpha = MutableStateFlow(0f)
    val heavenLogoAlpha: StateFlow<Float> = _heavenLogoAlpha.asStateFlow()

    private val _startupBannerState = MutableStateFlow(StartupBannerUiState())
    val startupBannerState: StateFlow<StartupBannerUiState> = _startupBannerState.asStateFlow()

    private val _mainLoadingState = MutableStateFlow(MainLoadingUiState())
    val mainLoadingState: StateFlow<MainLoadingUiState> = _mainLoadingState.asStateFlow()

    private val _levelLoadingState = MutableStateFlow(LevelLoadingUiState())
    val levelLoadingState: StateFlow<LevelLoadingUiState> = _levelLoadingState.asStateFlow()

    private val _guestAccount = MutableStateFlow(LocalPlayerAccount())
    val guestAccount: StateFlow<LocalPlayerAccount> = _guestAccount.asStateFlow()

    private val _knownLocalUsernames = MutableStateFlow<Set<String>>(emptySet())
    val knownLocalUsernames: StateFlow<Set<String>> = _knownLocalUsernames.asStateFlow()

    private val _unlockedLevelIds = MutableStateFlow(setOf(LevelRegistry.defaultLevel.config.id))
    val unlockedLevelIds: StateFlow<Set<String>> = _unlockedLevelIds.asStateFlow()

    private val _selectedLevelId = MutableStateFlow(
        LevelRegistry.all.lastOrNull { it.config.id in _unlockedLevelIds.value }?.config?.id
            ?: LevelRegistry.defaultLevel.config.id
    )
    val selectedLevelId: StateFlow<String> = _selectedLevelId.asStateFlow()

    private val _hudState = MutableStateFlow(engine.getHudSnapshot())
    val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _runInputActive = MutableStateFlow(false)
    val runInputActive: StateFlow<Boolean> = _runInputActive.asStateFlow()

    private val _soundEnabled = MutableStateFlow(true)
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    private val _settings = MutableStateFlow(GameSettings())
    val settings: StateFlow<GameSettings> = _settings.asStateFlow()

    private val _settingsOpen = MutableStateFlow(false)
    val settingsOpen: StateFlow<Boolean> = _settingsOpen.asStateFlow()

    private val _hudEditorOpen = MutableStateFlow(false)
    val hudEditorOpen: StateFlow<Boolean> = _hudEditorOpen.asStateFlow()

    private val _activeSettingsCategory = MutableStateFlow(SettingsCategory.CONTROLS)
    val activeSettingsCategory: StateFlow<SettingsCategory> = _activeSettingsCategory.asStateFlow()

    private val _bestStarsByLevel = MutableStateFlow<Map<String, Int>>(emptyMap())
    val bestStarsByLevel: StateFlow<Map<String, Int>> = _bestStarsByLevel.asStateFlow()

    private val _profileStats = MutableStateFlow(PlayerProfileStats())
    val profileStats: StateFlow<PlayerProfileStats> = _profileStats.asStateFlow()

    private val _progressionState = MutableStateFlow(playerDataRepository.defaultInitialState())
    val progressionState: StateFlow<PlayerProgressionState> = _progressionState.asStateFlow()

    private val _nextLevelNotice = MutableStateFlow(false)
    val nextLevelNotice: StateFlow<Boolean> = _nextLevelNotice.asStateFlow()

    private val _deviceCapabilities = MutableStateFlow(DeviceCapabilityDetector.detect(null))
    val deviceCapabilities: StateFlow<DeviceCapabilityProfile> = _deviceCapabilities.asStateFlow()

    private val _compatibilityEvaluation = MutableStateFlow(
        GraphicsCompatibilityMatrix.evaluate(_settings.value.graphics, _deviceCapabilities.value)
    )
    val compatibilityEvaluation: StateFlow<CompatibilityEvaluation> = _compatibilityEvaluation.asStateFlow()

    private val _performanceTelemetry = MutableStateFlow(framePerformanceMonitor.latestTelemetry)
    val performanceTelemetry: StateFlow<PerformanceTelemetrySnapshot> = _performanceTelemetry.asStateFlow()

    private val _benchmarkRunning = MutableStateFlow(false)
    val benchmarkRunning: StateFlow<Boolean> = _benchmarkRunning.asStateFlow()

    private val _benchmarkProgress = MutableStateFlow(0f)
    val benchmarkProgress: StateFlow<Float> = _benchmarkProgress.asStateFlow()

    private val _graphicsRollbackNotice = MutableStateFlow<String?>(null)
    val graphicsRollbackNotice: StateFlow<String?> = _graphicsRollbackNotice.asStateFlow()

    private val _localCatalogSnapshot = MutableStateFlow(LocalLiveOpsCatalogSnapshot())
    val localCatalogSnapshot: StateFlow<LocalLiveOpsCatalogSnapshot> = _localCatalogSnapshot.asStateFlow()

    private val _royaleLastOutcome = MutableStateFlow<RoyaleSpinOutcome?>(null)
    val royaleLastOutcome: StateFlow<RoyaleSpinOutcome?> = _royaleLastOutcome.asStateFlow()

    private val _royalePityCount = MutableStateFlow(0)
    val royalePityCount: StateFlow<Int> = _royalePityCount.asStateFlow()

    private val _liveOpsFeedback = MutableStateFlow<String?>(null)
    val liveOpsFeedback: StateFlow<String?> = _liveOpsFeedback.asStateFlow()

    private val _backupUiState = MutableStateFlow(BackupUiState())
    val backupUiState: StateFlow<BackupUiState> = _backupUiState.asStateFlow()

    @Volatile private var userModifiedSettings = false
    @Volatile private var hasLoadedInitialSettings = false
    @Volatile private var userModifiedProgression = false
    @Volatile private var userModifiedProfileStats = false
    @Volatile private var userModifiedStarsOrLevels = false
    @Volatile private var hasLoadedInitialProgression = false
    @Volatile private var appInForeground = appContext != null
    private var runHadDeath = false
    private var playTimePersistAccum = 0f
    val inputController = InputController()
    private val stepEvents = mutableListOf<GameplayEvent>()

    init {
        applyRuntimeSettings(_settings.value, persist = false)
        syncLiveOpsViewFromProgression(_progressionState.value)

        if (appContextOrNull != null) {
            vmScope.launch(workerDispatcher) {
                val detected = runCatching { DeviceCapabilityDetector.detect(appContextOrNull) }.getOrNull()
                if (detected != null) {
                    renderer.supportsHdrSurface = detected.supportsRgbaF16
                    _deviceCapabilities.value = detected
                    refreshCompatibilityEvaluation()
                }
            }
        }

        vmScope.launch {
            val prefs = backupPreferencesRepository.loadInitial()
            val checkedPrefs = evaluateBackupFolderGrant(prefs)
            _backupUiState.value = _backupUiState.value.copy(preferences = checkedPrefs)
        }

        settingsRepository.observe { loaded ->
            if (!hasLoadedInitialSettings && !userModifiedSettings) {
                hasLoadedInitialSettings = true
                _settings.value = loaded
                applyRuntimeSettings(loaded, persist = false)
            }
        }

        playerDataRepository.observeBundle { loaded ->
            if (!hasLoadedInitialProgression) {
                val modifiedBeforeLoad = userModifiedProgression ||
                    userModifiedProfileStats ||
                    userModifiedStarsOrLevels
                hasLoadedInitialProgression = true
                applyLoadedBundle(loaded, mergeWithPendingChanges = modifiedBeforeLoad)
            }
        }

        if (appContext == null) {
            ensureLocalProfileInitialized()
        }

        if (startWithStartupFlow) {
            beginStartupFlow()
        }
    }

    private fun ensureLocalProfileInitialized(): Boolean {
        val currentAcc = _guestAccount.value
        val currentStats = _profileStats.value
        val existingId = currentAcc.playerId.ifBlank { currentStats.playerId }.trim()
        if (currentAcc.hasValidAccount && existingId.isNotBlank()) {
            if (currentStats.playerId != existingId) {
                _profileStats.value = currentStats.copy(playerId = existingId)
            }
            return false
        }

        val now = System.currentTimeMillis()
        val playerId = existingId.ifBlank { GuestAccountValidator.generateStablePlayerId() }
        val username = currentAcc.username.trim().ifBlank { "DragonHero" }
        val createdAcc = LocalPlayerAccount(
            playerId = playerId,
            username = username,
            age = currentAcc.age.coerceAtLeast(0),
            authProvider = AuthProvider.LOCAL,
            accountCreated = true,
            createdAtEpochMillis = if (currentAcc.createdAtEpochMillis > 0L) currentAcc.createdAtEpochMillis else now,
            lastLoginAtEpochMillis = now
        )
        _guestAccount.value = createdAcc
        _profileStats.value = currentStats.copy(playerId = playerId)
        _knownLocalUsernames.value = _knownLocalUsernames.value + username.lowercase()
        return true
    }

    private fun applyLoadedBundle(
        loaded: PersistedPlayerBundle,
        mergeWithPendingChanges: Boolean
    ) {
        if (!mergeWithPendingChanges) {
            _progressionState.value = loaded.progression
            _profileStats.value = loaded.profileStats
            _bestStarsByLevel.value = loaded.bestStarsByLevel
            _unlockedLevelIds.value = loaded.unlockedLevelIds
            _guestAccount.value = loaded.account
            _knownLocalUsernames.value = _knownLocalUsernames.value + loaded.knownLocalUsernames

            val initializedNow = ensureLocalProfileInitialized()
            syncLiveOpsViewFromProgression(loaded.progression)

            val validSelection = LevelRegistry.all.any {
                it.config.id == _selectedLevelId.value && it.config.id in loaded.unlockedLevelIds
            }
            if (!validSelection) {
                _selectedLevelId.value = LevelRegistry.all
                    .lastOrNull { it.config.id in loaded.unlockedLevelIds }
                    ?.config?.id
                    ?: LevelRegistry.defaultLevel.config.id
            }
            if (initializedNow) {
                persistCurrentBundle()
            }
            return
        }

        val today = playerDataRepository.currentDateKey()
        val defProg = playerDataRepository.defaultInitialState()
        val curProg = _progressionState.value
        val baseProg = PlayerDataRepository.normalizeForDate(loaded.progression, today)

        val deltaCoins = (curProg.wallet.coins - defProg.wallet.coins).coerceAtLeast(0)
        val deltaGems = (curProg.wallet.gems - defProg.wallet.gems).coerceAtLeast(0)
        val deltaActCoins = (curProg.activityCoinsCollected - defProg.activityCoinsCollected).coerceAtLeast(0)
        val deltaActEnemies = (curProg.activityEnemiesDefeated - defProg.activityEnemiesDefeated).coerceAtLeast(0)
        val deltaActClears = (curProg.activityLevelClears - defProg.activityLevelClears).coerceAtLeast(0)

        val mergedMissions = baseProg.dailyMissionProgress.toMutableMap()
        for (mission in PlayerCatalog.dailyMissions) {
            val baseVal = baseProg.dailyMissionProgress[mission.id] ?: 0
            val curVal = curProg.dailyMissionProgress[mission.id] ?: 0
            val combined = (baseVal + curVal).coerceAtMost(mission.targetProgress)
            if (combined > 0) {
                mergedMissions[mission.id] = combined
            }
        }

        val mergedProg = baseProg.copy(
            wallet = baseProg.wallet.copy(
                coins = baseProg.wallet.coins + deltaCoins,
                gems = baseProg.wallet.gems + deltaGems
            ),
            equippedCharacterId = if (curProg.equippedCharacterId != defProg.equippedCharacterId) {
                curProg.equippedCharacterId
            } else {
                baseProg.equippedCharacterId
            },
            ownedItemIds = baseProg.ownedItemIds + curProg.ownedItemIds,
            equippedCosmeticId = if (curProg.equippedCosmeticId != defProg.equippedCosmeticId) {
                curProg.equippedCosmeticId
            } else {
                baseProg.equippedCosmeticId
            },
            dailyLoginLastClaimedDate = curProg.dailyLoginLastClaimedDate ?: baseProg.dailyLoginLastClaimedDate,
            dailyMissionProgress = mergedMissions,
            dailyMissionClaimed = baseProg.dailyMissionClaimed + curProg.dailyMissionClaimed,
            activityCoinsCollected = baseProg.activityCoinsCollected + deltaActCoins,
            activityEnemiesDefeated = baseProg.activityEnemiesDefeated + deltaActEnemies,
            activityLevelClears = baseProg.activityLevelClears + deltaActClears,
            readMailIds = baseProg.readMailIds + curProg.readMailIds,
            claimedMailIds = baseProg.claimedMailIds + curProg.claimedMailIds,
            deletedMailIds = baseProg.deletedMailIds + curProg.deletedMailIds,
            seenEventsTabToday = baseProg.seenEventsTabToday || curProg.seenEventsTabToday,
            royalePityCount = max(baseProg.royalePityCount, curProg.royalePityCount),
            dragonPassXp = max(baseProg.dragonPassXp, curProg.dragonPassXp),
            dragonPassCurrentTier = max(baseProg.dragonPassCurrentTier, curProg.dragonPassCurrentTier),
            dragonPassHasPremium = baseProg.dragonPassHasPremium || curProg.dragonPassHasPremium,
            dragonPassClaimedKeys = baseProg.dragonPassClaimedKeys + curProg.dragonPassClaimedKeys,
            claimedAchievementIds = baseProg.claimedAchievementIds + curProg.claimedAchievementIds
        )

        val curStats = _profileStats.value
        val baseStats = loaded.profileStats
        val activeAcc = if (_guestAccount.value.hasValidAccount) _guestAccount.value else loaded.account
        val resolvedPlayerId = activeAcc.playerId.ifBlank { baseStats.playerId }.ifBlank { curStats.playerId }
        val mergedStats = baseStats.copy(
            playerId = resolvedPlayerId,
            accountLevel = max(baseStats.accountLevel, curStats.accountLevel),
            currentXp = max(baseStats.currentXp, curStats.currentXp),
            nextLevelXp = curStats.nextLevelXp.coerceAtLeast(1),
            totalPlayTimeSeconds = baseStats.totalPlayTimeSeconds + curStats.totalPlayTimeSeconds,
            totalCoinsCollected = baseStats.totalCoinsCollected + curStats.totalCoinsCollected,
            totalEnemiesDefeated = baseStats.totalEnemiesDefeated + curStats.totalEnemiesDefeated,
            totalCratesBurned = baseStats.totalCratesBurned + curStats.totalCratesBurned,
            totalBraziersLit = baseStats.totalBraziersLit + curStats.totalBraziersLit,
            totalLevelClears = baseStats.totalLevelClears + curStats.totalLevelClears
        )

        val mergedStars = loaded.bestStarsByLevel.toMutableMap()
        for ((k, v) in _bestStarsByLevel.value) {
            mergedStars[k] = max(mergedStars[k] ?: 0, v)
        }
        val mergedUnlocked = loaded.unlockedLevelIds + _unlockedLevelIds.value
        val mergedKnown = loaded.knownLocalUsernames + _knownLocalUsernames.value

        _progressionState.value = mergedProg
        _profileStats.value = mergedStats
        _bestStarsByLevel.value = mergedStars
        _unlockedLevelIds.value = mergedUnlocked
        _guestAccount.value = activeAcc
        _knownLocalUsernames.value = mergedKnown
        ensureLocalProfileInitialized()
        syncLiveOpsViewFromProgression(mergedProg)
        persistCurrentBundle()
    }

    // Input delegates backed by thread-safe InputController
    var touchLeft: Boolean
        get() = inputController.touchLeft
        set(value) = inputController.setTouchLeft(value)
    var touchRight: Boolean
        get() = inputController.touchRight
        set(value) = inputController.setTouchRight(value)
    var touchJump: Boolean
        get() = inputController.touchJump
        set(value) = inputController.setTouchJump(value)
    var touchFire: Boolean
        get() = inputController.touchFire
        set(value) = inputController.setTouchFire(value)

    var keyLeft: Boolean
        get() = inputController.keyLeft
        set(value) = inputController.setKeyLeft(value)
    var keyRight: Boolean
        get() = inputController.keyRight
        set(value) = inputController.setKeyRight(value)
    var keyJump: Boolean
        get() = inputController.keyJump
        set(value) = inputController.setKeyJump(value)
    var keyFire: Boolean
        get() = inputController.keyFire
        set(value) = inputController.setKeyFire(value)

    fun setTouchMoveVector(x: Float, y: Float) {
        inputController.setTouchMoveVector(x, y)
    }

    fun onTouchRunHeldChanged(held: Boolean) {
        inputController.setTouchRunHeld(held)
        syncRunInputActive()
    }

    fun onToggleTouchRun() {
        inputController.toggleTouchRun()
        syncRunInputActive()
        triggerUiFeedback()
    }

    fun onCameraRotate(deltaYawRad: Float, deltaPitchRad: Float) {
        inputController.addCameraRotationDelta(deltaYawRad, deltaPitchRad)
    }

    fun setKeyForward(pressed: Boolean) {
        inputController.setKeyForward(pressed)
    }

    fun setKeyBackward(pressed: Boolean) {
        inputController.setKeyBackward(pressed)
    }

    fun setKeyRun(pressed: Boolean) {
        inputController.setKeyRun(pressed)
        syncRunInputActive()
    }

    private fun syncRunInputActive() {
        _runInputActive.value =
            inputController.touchRunHeld || inputController.touchRunToggled || inputController.keyRun
    }

    @Volatile var lobbyDragonYaw: Float = com.dragonking.android.entities.dragons.reddragon.RedDragonGlRenderer.HERO_YAW
        private set
    private var lobbyYawVelocity: Float = 0f
    private var lobbyDragging: Boolean = false

    fun startLobbyDragonDrag() {
        lobbyDragging = true
        lobbyYawVelocity = 0f
    }

    fun rotateLobbyDragon(deltaYawRad: Float) {
        lobbyDragonYaw = wrapYawRad(lobbyDragonYaw + deltaYawRad)
        val instantVel = (deltaYawRad / 0.016f).coerceIn(-10f, 10f)
        lobbyYawVelocity = lobbyYawVelocity * 0.45f + instantVel * 0.55f
    }

    fun endLobbyDragonDrag() {
        lobbyDragging = false
    }

    private fun wrapYawRad(rad: Float): Float {
        val twoPi = (PI * 2.0).toFloat()
        var wrapped = (rad + PI.toFloat()) % twoPi
        if (wrapped < 0f) wrapped += twoPi
        return wrapped - PI.toFloat()
    }

    fun tickLobbyPreview(deltaSeconds: Float) {
        val dt = deltaSeconds.coerceIn(0f, 0.05f)
        if (!lobbyDragging && abs(lobbyYawVelocity) > 0.01f) {
            lobbyDragonYaw = wrapYawRad(lobbyDragonYaw + lobbyYawVelocity * dt)
            lobbyYawVelocity *= exp(-5.2f * dt)
            if (abs(lobbyYawVelocity) <= 0.01f) {
                lobbyYawVelocity = 0f
            }
        }
        engine.stepLobbyPreview(deltaSeconds)
    }

    fun tick(deltaSeconds: Float) {
        val personalOverlayBlocking = _isPaused.value || _settingsOpen.value || _hudEditorOpen.value
        if (personalOverlayBlocking) {
            return
        }

        val currentSettings = _settings.value
        val prevRunTime = engine.runTimeSeconds
        val input = inputController.consumeFrameInput()
        val holdToJump = currentSettings.controls.jumpInputMode == JumpInputMode.HOLD

        engine.stepFrame(
            rawDeltaSeconds = deltaSeconds,
            input = input,
            virtualWidth = renderer.virtualWidth,
            virtualHeight = renderer.virtualHeight,
            holdToJump = holdToJump
        )

        stepEvents.clear()
        engine.drainEvents(stepEvents)

        var coinsDelta = 0
        var enemiesDelta = 0
        var cratesDelta = 0
        var braziersDelta = 0
        var clearsDelta = 0
        var clearEvent: GameplayEvent.LevelCleared? = null
        var hadDefeat = false

        val vib = currentSettings.vibration
        for (i in stepEvents.indices) {
            when (val ev = stepEvents[i]) {
                is GameplayEvent.CoinCollected -> {
                    coinsDelta += ev.amount
                    soundPlayer.play(SoundCue.COIN)
                    haptics.trigger(VibrationEventId.REWARD_COLLECTED, vib)
                }
                is GameplayEvent.EnemyDefeated -> {
                    enemiesDelta++
                    soundPlayer.play(SoundCue.ENEMY_DEFEAT)
                    haptics.trigger(VibrationEventId.ENEMY_DEFEATED, vib)
                }
                is GameplayEvent.CrateBurned -> {
                    cratesDelta++
                    soundPlayer.play(SoundCue.CRATE_BURN)
                }
                is GameplayEvent.BrazierLit -> {
                    braziersDelta++
                    soundPlayer.play(SoundCue.ENVIRONMENT)
                }
                is GameplayEvent.HiddenPassageOpened -> {
                    soundPlayer.play(SoundCue.CRATE_BURN)
                }
                is GameplayEvent.SwitchActivated -> {
                    soundPlayer.play(SoundCue.ENVIRONMENT)
                    haptics.trigger(VibrationEventId.REWARD_COLLECTED, vib)
                }
                is GameplayEvent.SilverGateOpened -> {
                    soundPlayer.play(SoundCue.VICTORY)
                    haptics.trigger(VibrationEventId.REWARD_COLLECTED, vib)
                }
                is GameplayEvent.GoldenGateOpened -> {
                    soundPlayer.play(SoundCue.VICTORY)
                    haptics.trigger(VibrationEventId.REWARD_COLLECTED, vib)
                }
                is GameplayEvent.SecretFound -> {
                    coinsDelta += ev.bonusCoins
                    if (ev.bonusXp > 0) {
                        grantLocalAccountXp(ev.bonusXp)
                    }
                    soundPlayer.play(SoundCue.COIN)
                    haptics.trigger(VibrationEventId.REWARD_COLLECTED, vib)
                }
                is GameplayEvent.PlatformCollapsed -> {
                    soundPlayer.play(SoundCue.LANDING)
                }
                is GameplayEvent.EliteDefeated -> {
                    soundPlayer.play(SoundCue.VICTORY)
                    haptics.trigger(VibrationEventId.ENEMY_DEFEATED, vib)
                }
                is GameplayEvent.BossAwakened -> {
                    soundPlayer.play(SoundCue.BOSS_ROAR)
                    haptics.trigger(VibrationEventId.ENEMY_DEFEATED, vib)
                }
                is GameplayEvent.BossPhaseChanged -> {
                    soundPlayer.play(SoundCue.BOSS_ROAR)
                    haptics.trigger(VibrationEventId.ENEMY_DEFEATED, vib)
                }
                is GameplayEvent.BossDefeated -> {
                    enemiesDelta++
                    coinsDelta += ev.coins
                    soundPlayer.play(SoundCue.VICTORY)
                    haptics.trigger(VibrationEventId.LEVEL_COMPLETED, vib)
                    if (ev.gems > 0) {
                        updateProgression { state ->
                            state.copy(wallet = state.wallet.copy(gems = state.wallet.gems + ev.gems))
                        }
                    }
                }
                is GameplayEvent.ObjectDamaged -> {
                    soundPlayer.play(SoundCue.CRACK_BREAK)
                }
                is GameplayEvent.ObjectDestroyed -> {
                    soundPlayer.play(SoundCue.CRACK_BREAK)
                    haptics.trigger(VibrationEventId.LANDING, vib)
                }
                is GameplayEvent.TrapTriggered -> {
                    soundPlayer.play(SoundCue.TRAP_TRIGGER)
                }
                is GameplayEvent.WindGustStarted -> {
                    soundPlayer.play(SoundCue.WIND_GUST)
                }
                is GameplayEvent.SplashEntered -> {
                    soundPlayer.play(SoundCue.SPLASH)
                }
                is GameplayEvent.EnvironmentalRumble -> {
                    soundPlayer.play(SoundCue.RUMBLE)
                    if (ev.strength >= 2.2f) {
                        haptics.trigger(VibrationEventId.TAKING_DAMAGE, vib)
                    }
                }
                is GameplayEvent.CheckpointActivated -> {
                    soundPlayer.play(SoundCue.ENVIRONMENT)
                }
                is GameplayEvent.PlayerLanded -> {
                    if (!engine.isDead && !engine.levelCleared) {
                        soundPlayer.play(SoundCue.LANDING)
                        haptics.trigger(VibrationEventId.LANDING, vib)
                    }
                }
                is GameplayEvent.PlayerDamaged -> {
                    soundPlayer.play(SoundCue.HURT)
                    haptics.trigger(VibrationEventId.TAKING_DAMAGE, vib)
                }
                is GameplayEvent.PlayerDefeated -> {
                    hadDefeat = true
                    runHadDeath = true
                    clearHeldInputs()
                    soundPlayer.play(SoundCue.DEATH)
                    haptics.trigger(VibrationEventId.CHARACTER_DEATH, vib)
                }
                is GameplayEvent.PlayerRespawned -> {
                    clearHeldInputs()
                }
                is GameplayEvent.PlayerFired -> {
                    soundPlayer.play(SoundCue.FIRE)
                }
                is GameplayEvent.PlayerTailSwiped -> {
                    soundPlayer.play(SoundCue.TAIL_SWIPE)
                }
                is GameplayEvent.PlayerFireBlasted -> {
                    soundPlayer.play(SoundCue.FIRE_BLAST)
                }
                is GameplayEvent.PlayerJumped -> {
                    if (ev.jumpNumber <= 1) {
                        soundPlayer.play(SoundCue.JUMP)
                    } else {
                        soundPlayer.play(SoundCue.DOUBLE_JUMP)
                    }
                    haptics.trigger(VibrationEventId.CHARACTER_JUMP, vib)
                }
                is GameplayEvent.LevelCleared -> {
                    clearsDelta++
                    clearEvent = ev
                    clearHeldInputs()
                    soundPlayer.play(SoundCue.VICTORY)
                    haptics.trigger(VibrationEventId.LEVEL_COMPLETED, vib)
                }
            }
        }

        val dtPlay = (engine.runTimeSeconds - prevRunTime).coerceAtLeast(0f)
        if (dtPlay > 0f || coinsDelta > 0 || enemiesDelta > 0 || cratesDelta > 0 || braziersDelta > 0 || clearsDelta > 0) {
            userModifiedProfileStats = true
            val curStats = _profileStats.value
            _profileStats.value = curStats.copy(
                totalPlayTimeSeconds = curStats.totalPlayTimeSeconds + dtPlay,
                totalCoinsCollected = curStats.totalCoinsCollected + coinsDelta,
                totalEnemiesDefeated = curStats.totalEnemiesDefeated + enemiesDelta,
                totalCratesBurned = curStats.totalCratesBurned + cratesDelta,
                totalBraziersLit = curStats.totalBraziersLit + braziersDelta,
                totalLevelClears = curStats.totalLevelClears + clearsDelta
            )
            playTimePersistAccum += dtPlay
        }

        if (coinsDelta > 0 || enemiesDelta > 0 || clearsDelta > 0) {
            playTimePersistAccum = 0f
            recordGameplayEventsForProgression(
                coinsDelta = coinsDelta,
                enemiesDelta = enemiesDelta,
                clearsDelta = clearsDelta,
                deathlessClear = clearsDelta > 0 && !runHadDeath
            )
        } else if (cratesDelta > 0 || braziersDelta > 0 || hadDefeat || playTimePersistAccum >= 5f) {
            playTimePersistAccum = 0f
            persistCurrentBundle()
        }

        val latest = engine.getHudSnapshot()
        if (latest != _hudState.value) {
            _hudState.value = latest
        }

        val cleared = clearEvent
        if (cleared != null) {
            val levelId = cleared.levelId
            val nextLevelId = LevelRegistry.nextLevelAfter(levelId)?.config?.id
            val currentMap = _bestStarsByLevel.value
            val prevBest = currentMap[levelId] ?: 0
            val firstClear = prevBest == 0

            if (cleared.stars > prevBest) {
                _bestStarsByLevel.value = currentMap + (levelId to max(prevBest, cleared.stars))
            }
            if (nextLevelId != null && nextLevelId !in _unlockedLevelIds.value) {
                _unlockedLevelIds.value = _unlockedLevelIds.value + nextLevelId
            }

            val stageXp = PlayerXpCalculator.computeStageClearXp(
                stars = cleared.stars,
                enemiesDefeated = engine.enemiesDefeated,
                isFirstClear = firstClear,
                flawlessFullHearts = !runHadDeath && latest.hp >= latest.maxHp
            )
            grantLocalAccountXp(stageXp)
            grantLocalPassXp(if (firstClear) 75 else 35)
            userModifiedStarsOrLevels = true
            syncLiveOpsViewFromProgression(_progressionState.value)
            persistCurrentBundle()
        }
    }

    fun onAppResume() {
        appInForeground = true
        applyRuntimeSettings(_settings.value, persist = false)
        vmScope.launch {
            val currentPrefs = backupPreferencesRepository.loadInitial()
            val updated = evaluateBackupFolderGrant(currentPrefs)
            _backupUiState.value = _backupUiState.value.copy(preferences = updated)
        }
    }

    fun onAppPause() {
        appInForeground = false
        clearHeldInputs()
        soundPlayer.stopMusic()
        if (hasLoadedInitialProgression || userModifiedProgression || userModifiedProfileStats || userModifiedStarsOrLevels) {
            persistCurrentBundle()
        }
    }

    fun onWindowFocusLost() {
        clearHeldInputs()
    }

    fun release() {
        clearHeldInputs()
        autoSyncJob?.cancel()
        benchmarkJob?.cancel()
        levelLoadJob?.cancel()
        startupJob?.cancel()
        soundPlayer.release()
        renderer.releaseOffscreenResources()
    }

    fun openSettings(initialCategory: SettingsCategory = SettingsCategory.CONTROLS) {
        clearHeldInputs()
        _activeSettingsCategory.value = initialCategory
        _settingsOpen.value = true
        triggerUiFeedback()
    }

    fun closeSettings() {
        _hudEditorOpen.value = false
        _settingsOpen.value = false
        triggerUiFeedback()
    }

    fun selectSettingsCategory(category: SettingsCategory) {
        if (_activeSettingsCategory.value != category) {
            _activeSettingsCategory.value = category
            triggerUiFeedback()
        }
    }

    fun openHudEditor() {
        clearHeldInputs()
        _hudEditorOpen.value = true
        triggerUiFeedback()
    }

    fun closeHudEditor() {
        _hudEditorOpen.value = false
        triggerUiFeedback()
    }

    fun triggerUiFeedback() {
        soundPlayer.play(SoundCue.UI_CLICK)
        haptics.trigger(VibrationEventId.BUTTON_INTERACTION, _settings.value.vibration)
    }

    // --- Controls Settings ---

    fun setControlMode(mode: ControlMode) {
        if (_settings.value.controls.controlMode == mode) return
        clearHeldInputs()
        updateSettings { it.copy(controls = it.controls.copy(controlMode = mode)) }
        triggerUiFeedback()
    }

    fun setJoystickMode(mode: JoystickMode) {
        if (_settings.value.controls.joystickMode == mode) return
        clearHeldInputs()
        updateSettings { it.copy(controls = it.controls.copy(joystickMode = mode)) }
        triggerUiFeedback()
    }

    fun setJumpInputMode(mode: JumpInputMode) {
        if (_settings.value.controls.jumpInputMode == mode) return
        updateSettings { it.copy(controls = it.controls.copy(jumpInputMode = mode)) }
        triggerUiFeedback()
    }

    fun setViewDistance(distance: ViewDistance) {
        if (_settings.value.controls.viewDistance == distance) return
        updateSettings { it.copy(controls = it.controls.copy(viewDistance = distance)) }
        triggerUiFeedback()
    }

    fun updateHudLayout(layout: CustomHudLayout) {
        updateSettings { it.copy(controls = it.controls.copy(hudLayout = layout)) }
    }

    fun setControlOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.25f, 1.0f)
        if (_settings.value.controls.controlOpacity == clamped) return
        updateSettings { it.copy(controls = it.controls.copy(controlOpacity = clamped)) }
    }

    fun setCharacterAbilityProfile(profile: com.dragonking.android.entities.dragons.CharacterAbilityProfile) {
        engine.setCharacterAbilityProfile(profile)
        _hudState.value = engine.getHudSnapshot()
    }

    fun resetControls() {
        clearHeldInputs()
        updateSettings { it.copy(controls = ControlsSettingsState()) }
        triggerUiFeedback()
    }

    // --- Graphics Settings ---

    fun setGraphicsQuality(quality: GraphicsQuality) {
        val current = _settings.value.graphics
        val next = current.withPreset(quality)
        if (current == next) return
        applyGraphicsSettings(next)
    }

    fun setTargetFps(fps: TargetFps) {
        if (_settings.value.graphics.targetFps == fps) return
        applyGraphicsSettings(_settings.value.graphics.copy(targetFps = fps))
    }

    fun setShadowsEnabled(enabled: Boolean) {
        val next = _settings.value.graphics.withShadowsToggle(enabled)
        if (_settings.value.graphics == next) return
        applyGraphicsSettings(next)
    }

    fun evaluateCompatibility(candidate: GraphicsSettingsState): CompatibilityEvaluation =
        GraphicsCompatibilityMatrix.evaluate(candidate, _deviceCapabilities.value)

    fun applyGraphicsSettings(candidate: GraphicsSettingsState): Boolean {
        val previous = _settings.value.graphics
        return try {
            updateSettings { it.copy(graphics = candidate) }
            framePerformanceMonitor.reset(
                initialWidth = candidate.quality.referenceWidth,
                initialHeight = candidate.quality.referenceHeight
            )
            renderer.dynamicResolutionScale = framePerformanceMonitor.dynamicScaleFactor
            _performanceTelemetry.value = framePerformanceMonitor.latestTelemetry
            _graphicsRollbackNotice.value = null
            triggerUiFeedback()
            true
        } catch (t: Throwable) {
            updateSettings { it.copy(graphics = previous) }
            _graphicsRollbackNotice.value =
                "Graphics configuration failed (${t.javaClass.simpleName}) and was safely restored to ${previous.quality.label}."
            false
        }
    }

    fun resetGraphicsToDefault() {
        applyGraphicsSettings(GraphicsSettingsState())
    }

    fun applyRecommendedGraphics() {
        val cap = _deviceCapabilities.value
        val recommended = GraphicsSettingsState()
            .withPreset(cap.recommendedPreset)
            .copy(targetFps = cap.recommendedFps)
        applyGraphicsSettings(recommended)
    }

    fun clearGraphicsRollbackNotice() {
        _graphicsRollbackNotice.value = null
    }

    fun dismissPerformanceFallbackNotice() {
        framePerformanceMonitor.clearFallbackNotice()
        _performanceTelemetry.value = framePerformanceMonitor.latestTelemetry
    }

    fun runGraphicsBenchmark() {
        if (_benchmarkRunning.value) return
        benchmarkJob?.cancel()
        _benchmarkRunning.value = true
        _benchmarkProgress.value = 0f
        benchmarkJob = vmScope.launch(workerDispatcher) {
            val baseProfile = _deviceCapabilities.value
            val result = runCatching {
                GraphicsBenchmarkRunner.runControlledBenchmark(baseProfile) { progress ->
                    _benchmarkProgress.value = progress
                }
            }.getOrNull()
            if (result != null) {
                val updated = DeviceCapabilityDetector.detect(
                    context = appContextOrNull,
                    existingBenchmark = result
                )
                renderer.supportsHdrSurface = updated.supportsRgbaF16
                _deviceCapabilities.value = updated
                refreshCompatibilityEvaluation()
            }
            _benchmarkProgress.value = 1f
            _benchmarkRunning.value = false
        }
    }

    fun recordFramePerformance(frameDurationNs: Long) {
        val g = _settings.value.graphics
        val fallbackFps = framePerformanceMonitor.recordFrame(
            frameDurationNs = frameDurationNs,
            targetFps = g.targetFps,
            dynamicResolutionEnabled = g.dynamicResolutionEnabled,
            autoFpsFallbackEnabled = g.autoFpsFallbackEnabled,
            renderSpec = renderer.activeRenderSpec,
            displayRefreshHz = _deviceCapabilities.value.currentRefreshRateHz
        )
        renderer.dynamicResolutionScale = framePerformanceMonitor.dynamicScaleFactor
        if (g.autoFpsFallbackEnabled && fallbackFps != null && fallbackFps != g.targetFps) {
            updateSettings { it.copy(graphics = it.graphics.copy(targetFps = fallbackFps)) }
        }
        _performanceTelemetry.value = framePerformanceMonitor.latestTelemetry
    }

    fun refreshDisplayCapabilities() {
        val ctx = appContextOrNull ?: return
        val existingBench = _deviceCapabilities.value.benchmarkResult
        vmScope.launch(workerDispatcher) {
            val updated = runCatching {
                DeviceCapabilityDetector.detect(ctx, existingBenchmark = existingBench)
            }.getOrNull() ?: return@launch
            renderer.supportsHdrSurface = updated.supportsRgbaF16
            _deviceCapabilities.value = updated
            refreshCompatibilityEvaluation()
        }
    }

    private fun refreshCompatibilityEvaluation() {
        _compatibilityEvaluation.value = GraphicsCompatibilityMatrix.evaluate(
            _settings.value.graphics,
            _deviceCapabilities.value
        )
    }

    // --- Sound Settings ---

    fun setMasterSoundEnabled(enabled: Boolean) {
        if (_settings.value.sound.masterEnabled == enabled) return
        updateSettings { it.copy(sound = it.sound.copy(masterEnabled = enabled)) }
        if (enabled) triggerUiFeedback()
    }

    fun setMasterVolume(volume: Int) {
        val clamped = volume.coerceIn(0, 100)
        if (_settings.value.sound.masterVolume == clamped) return
        updateSettings { it.copy(sound = it.sound.copy(masterVolume = clamped)) }
    }

    fun setSoundChannelEnabled(channelId: SoundChannelId, enabled: Boolean) {
        val current = _settings.value.sound.channel(channelId)
        if (current.enabled == enabled) return
        updateSettings {
            it.copy(sound = it.sound.withChannel(channelId, current.copy(enabled = enabled)))
        }
        if (enabled) triggerUiFeedback()
    }

    fun setSoundChannelVolume(channelId: SoundChannelId, volume: Int) {
        val clamped = volume.coerceIn(0, 100)
        val current = _settings.value.sound.channel(channelId)
        if (current.volume == clamped) return
        updateSettings {
            it.copy(sound = it.sound.withChannel(channelId, current.copy(volume = clamped)))
        }
    }

    // --- Vibration Settings ---

    fun setMasterVibrationEnabled(enabled: Boolean) {
        if (_settings.value.vibration.masterEnabled == enabled) return
        updateSettings { it.copy(vibration = it.vibration.copy(masterEnabled = enabled)) }
        triggerUiFeedback()
    }

    fun setVibrationIntensity(intensity: Int) {
        val clamped = intensity.coerceIn(0, 100)
        if (_settings.value.vibration.intensity == clamped) return
        updateSettings { it.copy(vibration = it.vibration.copy(intensity = clamped)) }
    }

    fun setVibrationEventEnabled(eventId: VibrationEventId, enabled: Boolean) {
        if (_settings.value.vibration.rawToggle(eventId) == enabled) return
        updateSettings {
            it.copy(vibration = it.vibration.withEvent(eventId, enabled))
        }
        if (enabled) {
            haptics.trigger(eventId, _settings.value.vibration)
        }
        soundPlayer.play(SoundCue.UI_CLICK)
    }

    // --- Notification Settings ---

    fun setMasterNotificationsEnabled(enabled: Boolean) {
        if (_settings.value.notifications.masterEnabled == enabled) return
        updateSettings { it.copy(notifications = it.notifications.copy(masterEnabled = enabled)) }
        triggerUiFeedback()
    }

    fun setNotificationTypeEnabled(typeId: NotificationTypeId, enabled: Boolean) {
        if (_settings.value.notifications.rawToggle(typeId) == enabled) return
        updateSettings {
            it.copy(notifications = it.notifications.withType(typeId, enabled))
        }
        triggerUiFeedback()
    }

    private inline fun updateSettings(transform: (GameSettings) -> GameSettings) {
        userModifiedSettings = true
        val next = transform(_settings.value)
        _settings.value = next
        applyRuntimeSettings(next, persist = true)
    }

    private fun applyRuntimeSettings(s: GameSettings, persist: Boolean) {
        _soundEnabled.value = s.sound.masterEnabled
        engine.graphicsQuality = s.graphics.quality
        engine.setViewDistance(s.controls.viewDistance)
        renderer.viewDistance = s.controls.viewDistance
        renderer.graphicsSettings = s.graphics
        refreshCompatibilityEvaluation()
        soundPlayer.applySettings(s.sound, allowMusicPlayback = appInForeground)
        if (persist) {
            settingsRepository.save(s)
            scheduleBackupAutoSync()
        }
    }

    // --- Screen Navigation ---

    fun openModeSelection() {
        openCampaignLevelSelection()
    }

    fun closeModeSelection() {
        _screenMode.value = GameScreenMode.HOME
    }

    fun openCampaignLevelSelection() {
        clearHeldInputs()
        _isPaused.value = false
        val validSelection = LevelRegistry.all.any {
            it.config.id == _selectedLevelId.value && it.config.id in _unlockedLevelIds.value
        }
        if (!validSelection) {
            _selectedLevelId.value = LevelRegistry.all
                .lastOrNull { it.config.id in _unlockedLevelIds.value }
                ?.config?.id
                ?: LevelRegistry.defaultLevel.config.id
        }
        _screenMode.value = GameScreenMode.CAMPAIGN_LEVEL_SELECT
        triggerUiFeedback()
    }

    fun closeCampaignLevelSelection() {
        _screenMode.value = GameScreenMode.HOME
        triggerUiFeedback()
    }

    fun openProfile() {
        clearHeldInputs()
        _isPaused.value = false
        syncLiveOpsViewFromProgression(_progressionState.value)
        _screenMode.value = GameScreenMode.PROFILE
    }

    fun closeProfile() {
        _screenMode.value = GameScreenMode.HOME
    }

    fun openCharacters() {
        clearHeldInputs()
        _isPaused.value = false
        _screenMode.value = GameScreenMode.CHARACTERS
        triggerUiFeedback()
    }

    fun closeCharacters() {
        _screenMode.value = GameScreenMode.HOME
        triggerUiFeedback()
    }

    fun openInventory() {
        clearHeldInputs()
        _isPaused.value = false
        _screenMode.value = GameScreenMode.INVENTORY
        triggerUiFeedback()
    }

    fun closeInventory() {
        _screenMode.value = GameScreenMode.HOME
        triggerUiFeedback()
    }

    fun openEvents() {
        clearHeldInputs()
        _isPaused.value = false
        updateProgression { it.copy(seenEventsTabToday = true) }
        _screenMode.value = GameScreenMode.EVENTS
        triggerUiFeedback()
    }

    fun closeEvents() {
        _screenMode.value = GameScreenMode.HOME
        triggerUiFeedback()
    }

    fun openMail() {
        clearHeldInputs()
        _isPaused.value = false
        _screenMode.value = GameScreenMode.MAIL
        triggerUiFeedback()
    }

    fun closeMail() {
        _screenMode.value = GameScreenMode.HOME
        triggerUiFeedback()
    }

    // --- Characters, Inventory, Events, Daily Missions, and Mail Actions ---

    fun equipCharacter(characterId: String) {
        val def = PlayerCatalog.findCharacter(characterId) ?: return
        if (_progressionState.value.equippedCharacterId == def.id) return
        updateProgression { state ->
            state.copy(equippedCharacterId = def.id)
        }
        triggerUiFeedback()
    }

    fun equipInventoryItem(itemId: String): Boolean {
        val def = PlayerCatalog.findItem(itemId) ?: return false
        val current = _progressionState.value
        if (!def.equipable) return false
        if (itemId !in current.ownedItemIds) return false
        if (!def.isCompatibleWith(current.equippedCharacterId)) return false

        when (def.slot) {
            EquipmentSlot.CHARACTER -> {
                if (itemId == PlayerCatalog.CHAR_RED_DRAGON_ITEM_ID) {
                    updateProgression { it.copy(equippedCharacterId = PlayerCatalog.redDragonDefinition.id) }
                }
            }
            EquipmentSlot.SKIN_AURA -> {
                updateProgression { it.copy(equippedCosmeticId = def.id) }
            }
            EquipmentSlot.RELIC, EquipmentSlot.NONE -> return false
        }
        triggerUiFeedback()
        return true
    }

    fun unequipInventoryItem(itemId: String): Boolean {
        val def = PlayerCatalog.findItem(itemId) ?: return false
        val current = _progressionState.value
        if (def.slot != EquipmentSlot.SKIN_AURA) return false
        if (current.equippedCosmeticId != itemId) return false
        updateProgression { it.copy(equippedCosmeticId = null) }
        triggerUiFeedback()
        return true
    }

    fun claimDailyLoginReward(): Boolean {
        val today = playerDataRepository.currentDateKey()
        var claimedNow = false
        updateProgression { normalized ->
            if (normalized.dailyLoginLastClaimedDate == today) {
                normalized
            } else {
                claimedNow = true
                val reward = PlayerCatalog.dailyLoginRewardForStreak(normalized.dailyLoginStreak)
                applyReward(normalized, reward).copy(dailyLoginLastClaimedDate = today)
            }
        }
        if (claimedNow) {
            grantLocalAccountXp(25)
            grantLocalPassXp(25)
            soundPlayer.play(SoundCue.COIN)
            haptics.trigger(VibrationEventId.REWARD_COLLECTED, _settings.value.vibration)
        }
        return claimedNow
    }

    fun claimDailyMission(missionId: String): Boolean {
        val missionDef = PlayerCatalog.dailyMissions.firstOrNull { it.id == missionId } ?: return false
        var claimedNow = false
        updateProgression { normalized ->
            val progress = normalized.dailyMissionProgress[missionId] ?: 0
            if (progress < missionDef.targetProgress || missionId in normalized.dailyMissionClaimed) {
                normalized
            } else {
                claimedNow = true
                applyReward(normalized, missionDef.reward).copy(
                    dailyMissionClaimed = normalized.dailyMissionClaimed + missionId
                )
            }
        }
        if (claimedNow) {
            grantLocalAccountXp(35)
            grantLocalPassXp(40)
            soundPlayer.play(SoundCue.COIN)
            haptics.trigger(VibrationEventId.REWARD_COLLECTED, _settings.value.vibration)
        }
        return claimedNow
    }

    fun markMailRead(mailId: String) {
        if (mailId in _progressionState.value.readMailIds) return
        updateProgression { state ->
            state.copy(readMailIds = state.readMailIds + mailId)
        }
    }

    fun claimMailReward(mailId: String): Boolean {
        val mail = PlayerCatalog.officialMails.firstOrNull { it.id == mailId } ?: return false
        val attachment = mail.attachment
        if (attachment == null || !attachment.hasAnyReward) return false

        var claimedNow = false
        updateProgression { state ->
            if (mailId in state.deletedMailIds || mailId in state.claimedMailIds) {
                state
            } else {
                claimedNow = true
                applyReward(state, attachment).copy(
                    readMailIds = state.readMailIds + mailId,
                    claimedMailIds = state.claimedMailIds + mailId
                )
            }
        }
        if (claimedNow) {
            soundPlayer.play(SoundCue.COIN)
            haptics.trigger(VibrationEventId.REWARD_COLLECTED, _settings.value.vibration)
        }
        return claimedNow
    }

    fun claimAllMailRewards(): Int {
        var claimedCount = 0
        updateProgression { state ->
            var next = state
            for (mail in PlayerCatalog.officialMails) {
                val attachment = mail.attachment
                if (attachment != null &&
                    attachment.hasAnyReward &&
                    mail.id !in next.deletedMailIds &&
                    mail.id !in next.claimedMailIds
                ) {
                    claimedCount++
                    next = applyReward(next, attachment).copy(
                        readMailIds = next.readMailIds + mail.id,
                        claimedMailIds = next.claimedMailIds + mail.id
                    )
                }
            }
            next
        }
        if (claimedCount > 0) {
            soundPlayer.play(SoundCue.COIN)
            haptics.trigger(VibrationEventId.REWARD_COLLECTED, _settings.value.vibration)
        }
        return claimedCount
    }

    fun deleteMail(mailId: String) {
        if (PlayerCatalog.officialMails.none { it.id == mailId }) return
        updateProgression { state ->
            if (mailId in state.deletedMailIds) state
            else state.copy(deletedMailIds = state.deletedMailIds + mailId)
        }
        triggerUiFeedback()
    }

    fun syncDailyDateIfNeeded() {
        val today = playerDataRepository.currentDateKey()
        val current = _progressionState.value
        val normalized = PlayerDataRepository.normalizeForDate(current, today)
        if (normalized != current) {
            userModifiedProgression = true
            _progressionState.value = normalized
            syncLiveOpsViewFromProgression(normalized)
            if (hasLoadedInitialProgression) {
                persistCurrentBundle()
            }
        }
    }

    fun dailyMissionsForState(state: PlayerProgressionState = _progressionState.value): List<DailyMissionState> =
        PlayerCatalog.dailyMissions.map { def ->
            DailyMissionState(
                definition = def,
                progress = state.dailyMissionProgress[def.id] ?: 0,
                claimed = def.id in state.dailyMissionClaimed
            )
        }

    fun dailyLoginForState(state: PlayerProgressionState = _progressionState.value): DailyLoginState =
        DailyLoginState(
            streakDay = state.dailyLoginStreak,
            todayClaimed = state.dailyLoginLastClaimedDate == state.dailyDateKey,
            todayReward = PlayerCatalog.dailyLoginRewardForStreak(state.dailyLoginStreak)
        )

    fun mailsForState(state: PlayerProgressionState = _progressionState.value): List<MailEntryState> =
        PlayerCatalog.officialMails
            .filter { it.id !in state.deletedMailIds }
            .sortedByDescending { it.receivedEpochMillis }
            .map { msg ->
                MailEntryState(
                    message = msg,
                    isRead = msg.id in state.readMailIds,
                    rewardsClaimed = msg.id in state.claimedMailIds
                )
            }

    fun unreadMailCount(state: PlayerProgressionState = _progressionState.value): Int =
        mailsForState(state).count { !it.isRead }

    fun hasEventsNotification(state: PlayerProgressionState = _progressionState.value): Boolean =
        !dailyLoginForState(state).todayClaimed ||
            dailyMissionsForState(state).any { it.canClaim } ||
            !state.seenEventsTabToday

    private fun recordGameplayEventsForProgression(
        coinsDelta: Int = 0,
        enemiesDelta: Int = 0,
        clearsDelta: Int = 0,
        runsStartedDelta: Int = 0,
        deathlessClear: Boolean = false
    ) {
        updateProgression { state ->
            val nextProgress = state.dailyMissionProgress.toMutableMap()
            for (mission in PlayerCatalog.dailyMissions) {
                val prev = nextProgress[mission.id] ?: 0
                val add = when (mission.eventType) {
                    DailyMissionEventType.COLLECT_COINS -> coinsDelta
                    DailyMissionEventType.COMPLETE_LEVEL -> clearsDelta
                    DailyMissionEventType.PLAY_LEVELS -> runsStartedDelta
                    DailyMissionEventType.COMPLETE_LEVEL_NO_DEATH -> if (deathlessClear) 1 else 0
                }
                if (add > 0) {
                    nextProgress[mission.id] = (prev + add).coerceAtMost(mission.targetProgress)
                }
            }
            state.copy(
                wallet = state.wallet.copy(coins = state.wallet.coins + coinsDelta.coerceAtLeast(0)),
                dailyMissionProgress = nextProgress,
                activityCoinsCollected = state.activityCoinsCollected + coinsDelta.coerceAtLeast(0),
                activityEnemiesDefeated = state.activityEnemiesDefeated + enemiesDelta.coerceAtLeast(0),
                activityLevelClears = state.activityLevelClears + clearsDelta.coerceAtLeast(0)
            )
        }
    }

    private fun applyReward(state: PlayerProgressionState, reward: GameReward): PlayerProgressionState {
        val nextOwned = if (reward.itemId != null) {
            state.ownedItemIds + reward.itemId
        } else {
            state.ownedItemIds
        }
        return state.copy(
            wallet = state.wallet.copy(
                coins = state.wallet.coins + reward.coins.coerceAtLeast(0),
                gems = state.wallet.gems + reward.gems.coerceAtLeast(0)
            ),
            ownedItemIds = nextOwned
        )
    }

    private inline fun updateProgression(transform: (PlayerProgressionState) -> PlayerProgressionState) {
        userModifiedProgression = true
        val today = playerDataRepository.currentDateKey()
        val normalized = PlayerDataRepository.normalizeForDate(_progressionState.value, today)
        val next = transform(normalized)
        _progressionState.value = next
        syncLiveOpsViewFromProgression(next)
        persistCurrentBundle()
    }

    private fun currentBundleSnapshot(): PersistedPlayerBundle {
        ensureLocalProfileInitialized()
        return PersistedPlayerBundle(
            progression = _progressionState.value,
            profileStats = _profileStats.value,
            bestStarsByLevel = _bestStarsByLevel.value,
            unlockedLevelIds = _unlockedLevelIds.value,
            account = _guestAccount.value,
            knownLocalUsernames = _knownLocalUsernames.value
        )
    }

    private fun persistCurrentBundle() {
        playerDataRepository.saveBundle(currentBundleSnapshot())
        scheduleBackupAutoSync()
    }

    // --- Pure Offline Startup Sequence ---

    fun beginStartupFlow() {
        startupJob?.cancel()
        startupJob = vmScope.launch {
            _screenMode.value = GameScreenMode.STARTUP_BLACK
            _heavenLogoAlpha.value = 0f
            _startupBannerState.value = StartupBannerUiState(isInitializing = true, errorMessage = null)
            _mainLoadingState.value = MainLoadingUiState()

            if (startupTimingConfig.blackScreenMillis > 0L) {
                delay(startupTimingConfig.blackScreenMillis)
            }

            _screenMode.value = GameScreenMode.STARTUP_HEAVEN
            _heavenLogoAlpha.value = 0f
            if (startupTimingConfig.heavenFadeInMillis > 0L) {
                delay(20L)
                _heavenLogoAlpha.value = 1f
                delay(startupTimingConfig.heavenFadeInMillis)
            } else {
                _heavenLogoAlpha.value = 1f
            }
            if (startupTimingConfig.heavenHoldMillis > 0L) {
                delay(startupTimingConfig.heavenHoldMillis)
            }
            if (startupTimingConfig.heavenFadeOutMillis > 0L) {
                _heavenLogoAlpha.value = 0f
                delay(startupTimingConfig.heavenFadeOutMillis)
            } else {
                _heavenLogoAlpha.value = 0f
            }

            executeStartupBannerStage()
        }
    }

    fun retryStartupBanner() {
        startupJob?.cancel()
        startupJob = vmScope.launch {
            executeStartupBannerStage()
        }
    }

    private suspend fun executeStartupBannerStage() {
        _screenMode.value = GameScreenMode.STARTUP_BANNER
        _startupBannerState.value = StartupBannerUiState(isInitializing = true, errorMessage = null)

        val minShowcaseDeferred = vmScope.async {
            if (startupTimingConfig.bannerMinShowcaseMillis > 0L) {
                delay(startupTimingConfig.bannerMinShowcaseMillis)
            }
        }
        val coreInitResult = runCatching {
            coordinator.initializeStartupCore()
        }
        minShowcaseDeferred.await()

        val coreData = coreInitResult.getOrElse { err ->
            _startupBannerState.value = StartupBannerUiState(
                isInitializing = false,
                errorMessage = err.message ?: "Unable to initialize Dragon King core systems."
            )
            return
        }

        if (!userModifiedSettings) {
            hasLoadedInitialSettings = true
            _settings.value = coreData.settings
            applyRuntimeSettings(coreData.settings, persist = false)
        }
        val modifiedProg = userModifiedProgression || userModifiedProfileStats || userModifiedStarsOrLevels
        val alreadyLoadedFromDb = hasLoadedInitialProgression
        hasLoadedInitialProgression = true
        if (!alreadyLoadedFromDb) {
            applyLoadedBundle(coreData.bundle, mergeWithPendingChanges = modifiedProg)
        } else if (!modifiedProg) {
            applyLoadedBundle(coreData.bundle, mergeWithPendingChanges = false)
        } else {
            ensureLocalProfileInitialized()
            _knownLocalUsernames.value = _knownLocalUsernames.value + coreData.bundle.knownLocalUsernames
        }

        _startupBannerState.value = StartupBannerUiState(isInitializing = false, errorMessage = null)
        executeMainGameLoadingStage()
    }

    fun retryMainLoading() {
        startupJob?.cancel()
        startupJob = vmScope.launch {
            executeMainGameLoadingStage()
        }
    }

    private suspend fun executeMainGameLoadingStage() {
        _screenMode.value = GameScreenMode.STARTUP_MAIN_LOADING
        _mainLoadingState.value = MainLoadingUiState()

        val result = runCatching {
            coordinator.loadMainGameAssets(
                engine = engine,
                renderer = renderer,
                soundPlayer = soundPlayer,
                targetLevelId = _selectedLevelId.value,
                onProgress = { progressState ->
                    _mainLoadingState.value = progressState
                }
            )
        }

        result.onFailure { err ->
            val current = _mainLoadingState.value
            _mainLoadingState.value = current.copy(
                isComplete = false,
                errorMessage = err.message ?: "Failed to prepare game assets."
            )
            return
        }

        val initializedNew = ensureLocalProfileInitialized()
        if (initializedNew) {
            runCatching { playerDataRepository.saveBundleAwait(currentBundleSnapshot()) }
        }

        val prefs = evaluateBackupFolderGrant(backupPreferencesRepository.loadInitial())
        _backupUiState.value = _backupUiState.value.copy(preferences = prefs)

        if (!prefs.backupSetupCompleted) {
            _screenMode.value = GameScreenMode.BACKUP_STORAGE_SETUP
        } else {
            _screenMode.value = GameScreenMode.HOME
        }
    }

    // --- Single-Player Level Lifecycle ---

    fun selectLevel(levelId: String) {
        if (LevelRegistry.all.none { it.config.id == levelId }) return
        if (levelId !in _unlockedLevelIds.value) return
        _selectedLevelId.value = levelId
    }

    fun startGame() {
        if (LevelRegistry.all.isEmpty()) {
            openCampaignLevelSelection()
            return
        }
        val chosen = LevelRegistry.getById(_selectedLevelId.value)
        if (useLevelLoadingScreen) {
            beginLevelLoading(chosen.config.id)
        } else {
            if (engine.currentLevel?.config?.id != chosen.config.id) {
                engine.loadLevel(chosen)
            } else {
                engine.resetLevel()
            }
            enterLoadedLevelGameplay()
        }
    }

    private fun enterLoadedLevelGameplay() {
        runHadDeath = false
        clearHeldInputs()
        _isPaused.value = false
        _settingsOpen.value = false
        _hudEditorOpen.value = false
        _nextLevelNotice.value = false
        _hudState.value = engine.getHudSnapshot()
        _screenMode.value = GameScreenMode.PLAYING
        recordGameplayEventsForProgression(runsStartedDelta = 1)
        haptics.trigger(VibrationEventId.GAME_START, _settings.value.vibration)
    }

    private fun beginLevelLoading(levelId: String) {
        levelLoadJob?.cancel()
        clearHeldInputs()
        _isPaused.value = false
        _settingsOpen.value = false
        _hudEditorOpen.value = false
        _nextLevelNotice.value = false

        val idx = LevelRegistry.all.indexOfFirst { it.config.id == levelId }.coerceAtLeast(0)
        val previewCfg = LevelRegistry.all.getOrNull(idx)?.config ?: LevelRegistry.defaultLevel.config
        _levelLoadingState.value = LevelLoadingUiState(
            levelId = levelId,
            levelNumber = idx + 1,
            levelName = previewCfg.name,
            biome = previewCfg.biome,
            progressFraction = 0f,
            percent = 0
        )
        _screenMode.value = GameScreenMode.LEVEL_LOADING

        levelLoadJob = vmScope.launch {
            val result = runCatching {
                coordinator.loadLevelAssets(
                    levelId = levelId,
                    engine = engine,
                    renderer = renderer,
                    soundPlayer = soundPlayer,
                    onProgress = { progressState ->
                        _levelLoadingState.value = progressState
                    }
                )
            }
            result.onFailure { err ->
                _levelLoadingState.value = _levelLoadingState.value.copy(
                    isComplete = false,
                    errorMessage = err.message ?: "Failed to load selected level."
                )
                return@launch
            }
            enterLoadedLevelGameplay()
        }
    }

    fun retryLevelLoading() {
        val targetId = _levelLoadingState.value.levelId.ifBlank { _selectedLevelId.value }
        beginLevelLoading(targetId)
    }

    fun cancelLevelLoadingToLobby() {
        levelLoadJob?.cancel()
        goHome()
    }

    fun goHome() {
        levelLoadJob?.cancel()
        if (hasLoadedInitialProgression || userModifiedProgression || userModifiedProfileStats || userModifiedStarsOrLevels) {
            persistCurrentBundle()
        }
        engine.resetLevel()
        clearHeldInputs()
        _isPaused.value = false
        _settingsOpen.value = false
        _hudEditorOpen.value = false
        _nextLevelNotice.value = false
        _hudState.value = engine.getHudSnapshot()
        _screenMode.value = GameScreenMode.HOME
    }

    fun togglePause() {
        val next = !_isPaused.value
        _isPaused.value = next
        if (next) {
            clearHeldInputs()
            if (hasLoadedInitialProgression || userModifiedProgression || userModifiedProfileStats || userModifiedStarsOrLevels) {
                persistCurrentBundle()
            }
        }
    }

    fun resumeGame() {
        _isPaused.value = false
    }

    fun toggleSound() {
        val next = !_soundEnabled.value
        setMasterSoundEnabled(next)
        if (next) {
            soundPlayer.play(SoundCue.COIN)
        }
    }

    fun resetLevel() {
        engine.resetLevel()
        runHadDeath = false
        clearHeldInputs()
        _isPaused.value = false
        _settingsOpen.value = false
        _hudEditorOpen.value = false
        _nextLevelNotice.value = false
        _hudState.value = engine.getHudSnapshot()
    }

    fun retryFromDefeat() {
        engine.respawnAtCheckpoint()
        clearHeldInputs()
        _isPaused.value = false
        _settingsOpen.value = false
        _hudEditorOpen.value = false
        _nextLevelNotice.value = false
        _hudState.value = engine.getHudSnapshot()
    }

    fun playNextLevel() {
        val next = engine.currentLevel?.let { LevelRegistry.nextLevelAfter(it.config.id) }
        if (next != null) {
            userModifiedStarsOrLevels = true
            _unlockedLevelIds.value = _unlockedLevelIds.value + next.config.id
            _selectedLevelId.value = next.config.id
            persistCurrentBundle()
            if (useLevelLoadingScreen) {
                beginLevelLoading(next.config.id)
            } else {
                engine.loadLevel(next)
                enterLoadedLevelGameplay()
            }
        } else {
            _nextLevelNotice.value = true
        }
    }

    fun dismissNextLevelNotice() {
        _nextLevelNotice.value = false
    }

    fun trimGraphicsMemory(level: Int) {
        renderer.trimMemory(level)
    }

    private fun clearHeldInputs() {
        inputController.clearAll()
        _runInputActive.value = false
    }

    // --- Offline XP Curve, Store, SecureRandom Luck Royale, Dragon Pass, Achievements ---

    private fun cumulativeXpForLevel(level: Int): Int {
        val target = level.coerceAtLeast(1)
        var sum = 0
        for (lv in 1 until target) {
            sum += PlayerXpCalculator.xpRequiredForLevel(lv)
        }
        return sum
    }

    private fun grantLocalAccountXp(amount: Int) {
        if (amount <= 0) return
        userModifiedProfileStats = true
        val stats = _profileStats.value
        val curTotal = cumulativeXpForLevel(stats.accountLevel) + stats.currentXp.coerceAtLeast(0)
        val breakdown = PlayerXpCalculator.breakdownForTotalXp(curTotal + amount)
        _profileStats.value = stats.copy(
            accountLevel = breakdown.level,
            currentXp = breakdown.xpIntoLevel,
            nextLevelXp = breakdown.xpForNextLevel.coerceAtLeast(1)
        )
        syncLiveOpsViewFromProgression(_progressionState.value)
        persistCurrentBundle()
    }

    private fun grantLocalPassXp(amount: Int) {
        if (amount <= 0) return
        val season = _localCatalogSnapshot.value.dragonPass.season ?: LocalLiveOpsCatalog.defaultPassSeason
        updateProgression { prog ->
            val nextXp = (prog.dragonPassXp + amount).coerceAtLeast(0)
            val nextTier = ((nextXp / season.xpPerTier.coerceAtLeast(1)) + 1).coerceIn(1, season.maxTier)
            prog.copy(
                dragonPassXp = nextXp,
                dragonPassCurrentTier = max(prog.dragonPassCurrentTier, nextTier)
            )
        }
    }

    private fun syncLiveOpsViewFromProgression(prog: PlayerProgressionState) {
        _royalePityCount.value = prog.royalePityCount
        val season = LocalLiveOpsCatalog.defaultPassSeason
        val computedTier = max(
            prog.dragonPassCurrentTier,
            ((prog.dragonPassXp / season.xpPerTier.coerceAtLeast(1)) + 1)
        ).coerceIn(1, season.maxTier)

        val achievements = LocalLiveOpsCatalog.buildAchievements(
            progression = prog,
            bestStarsByLevel = _bestStarsByLevel.value,
            stats = _profileStats.value
        )

        _localCatalogSnapshot.value = LocalLiveOpsCatalogSnapshot(
            storeOffers = LocalLiveOpsCatalog.defaultStoreOffers,
            royaleConfig = LocalLiveOpsCatalog.defaultRoyaleConfig,
            royalePool = LocalLiveOpsCatalog.defaultRoyalePool,
            dragonPass = LocalDragonPassViewState(
                season = season,
                tiers = LocalLiveOpsCatalog.defaultPassTiers,
                currentTier = computedTier,
                passXp = prog.dragonPassXp,
                hasPremium = prog.dragonPassHasPremium,
                claimedKeys = prog.dragonPassClaimedKeys
            ),
            achievements = achievements
        )
    }

    fun clearLiveOpsFeedback() {
        _liveOpsFeedback.value = null
    }

    fun clearRoyaleOutcome() {
        _royaleLastOutcome.value = null
    }

    fun purchaseStoreOffer(offerId: String) {
        val offer = _localCatalogSnapshot.value.storeOffers.firstOrNull { it.id == offerId } ?: return
        val prog = _progressionState.value
        if (offer.itemId in prog.ownedItemIds) {
            equipInventoryItem(offer.itemId)
            _liveOpsFeedback.value = "${offer.title} equipped!"
            return
        }

        val isGems = offer.currencyId.equals("gems", ignoreCase = true)
        val hasBalance = if (isGems) {
            prog.wallet.gems >= offer.price
        } else {
            prog.wallet.coins >= offer.price
        }
        if (!hasBalance) {
            _liveOpsFeedback.value = "Not enough ${offer.currencyId} (${offer.price} needed)."
            return
        }

        updateProgression { state ->
            val nextWallet = if (isGems) {
                state.wallet.copy(gems = (state.wallet.gems - offer.price).coerceAtLeast(0))
            } else {
                state.wallet.copy(coins = (state.wallet.coins - offer.price).coerceAtLeast(0))
            }
            state.copy(
                wallet = nextWallet,
                ownedItemIds = state.ownedItemIds + offer.itemId
            )
        }
        _liveOpsFeedback.value = "Purchased ${offer.title}!"
        soundPlayer.play(SoundCue.COIN)
        haptics.trigger(VibrationEventId.REWARD_COLLECTED, _settings.value.vibration)
    }

    fun spinLuckRoyale(spinCount: Int) {
        val snap = _localCatalogSnapshot.value
        val cfg = snap.royaleConfig
        val pool = snap.royalePool
        if (pool.isEmpty()) return

        val count = if (spinCount >= cfg.multiSpinCount) cfg.multiSpinCount else 1
        val cost = if (count > 1) cfg.multiSpinCost else cfg.singleSpinCost
        val prog = _progressionState.value
        val isGems = cfg.currencyId.equals("gems", ignoreCase = true)
        val hasBalance = if (isGems) prog.wallet.gems >= cost else prog.wallet.coins >= cost
        if (!hasBalance) {
            _liveOpsFeedback.value = "Need $cost ${cfg.currencyId} for ${count}x spin."
            return
        }

        var pity = prog.royalePityCount
        var coins = prog.wallet.coins - if (!isGems) cost else 0
        var gems = prog.wallet.gems - if (isGems) cost else 0
        val owned = prog.ownedItemIds.toMutableSet()
        var xpEarned = 0
        val results = mutableListOf<RoyalePrizeModel>()

        repeat(count) {
            pity++
            val prize = if (pity >= cfg.pityThreshold) {
                pity = 0
                pool.firstOrNull { it.isGrandPrize } ?: pool.first()
            } else {
                val drawn = drawWeightedRoyalePrize(pool)
                if (drawn.isGrandPrize) {
                    pity = 0
                }
                drawn
            }
            when (prize.rewardType) {
                "ITEM" -> {
                    val item = prize.itemId
                    if (item != null && item !in owned) {
                        owned += item
                    } else {
                        coins += prize.duplicateRefundCoins.coerceAtLeast(150)
                    }
                }
                "GEMS" -> gems += prize.rewardAmount
                "COINS" -> coins += prize.rewardAmount
                "XP" -> xpEarned += prize.rewardAmount
            }
            results += prize
        }

        val finalCoins = coins.coerceAtLeast(0)
        val finalGems = gems.coerceAtLeast(0)
        val finalPity = pity.coerceAtLeast(0)
        updateProgression { state ->
            state.copy(
                wallet = state.wallet.copy(coins = finalCoins, gems = finalGems),
                ownedItemIds = owned,
                royalePityCount = finalPity
            )
        }
        if (xpEarned > 0) {
            grantLocalAccountXp(xpEarned)
        }
        _royaleLastOutcome.value = RoyaleSpinOutcome(
            results = results,
            pityAfter = finalPity,
            pityThreshold = cfg.pityThreshold,
            newCoins = finalCoins,
            newGems = finalGems
        )
        _liveOpsFeedback.value = null
        soundPlayer.play(SoundCue.VICTORY)
        haptics.trigger(VibrationEventId.REWARD_COLLECTED, _settings.value.vibration)
    }

    private fun drawWeightedRoyalePrize(pool: List<RoyalePrizeModel>): RoyalePrizeModel {
        val totalWeight = pool.sumOf { it.weight.coerceAtLeast(1) }.coerceAtLeast(1)
        var cursor = secureRandom.nextInt(totalWeight)
        for (prize in pool) {
            val w = prize.weight.coerceAtLeast(1)
            if (cursor < w) return prize
            cursor -= w
        }
        return pool.last()
    }

    fun claimDragonPassTier(tierNumber: Int, track: String) {
        val pass = _localCatalogSnapshot.value.dragonPass
        val key = "$tierNumber:$track"
        if (key in _progressionState.value.dragonPassClaimedKeys) return
        if (pass.currentTier < tierNumber) {
            _liveOpsFeedback.value = "Reach Pass Tier $tierNumber first!"
            return
        }
        if (track == "PREMIUM" && !pass.hasPremium) {
            _liveOpsFeedback.value = "Unlock Premium Dragon Pass first!"
            return
        }
        val tier = pass.tiers.firstOrNull { it.tierNumber == tierNumber && it.track == track } ?: return

        updateProgression { state ->
            var next = state.copy(dragonPassClaimedKeys = state.dragonPassClaimedKeys + key)
            next = when (tier.rewardType) {
                "COINS" -> next.copy(wallet = next.wallet.copy(coins = next.wallet.coins + tier.rewardAmount))
                "GEMS" -> next.copy(wallet = next.wallet.copy(gems = next.wallet.gems + tier.rewardAmount))
                "ITEM" -> tier.itemId?.let { id -> next.copy(ownedItemIds = next.ownedItemIds + id) } ?: next
                else -> next
            }
            next
        }
        if (tier.rewardType == "XP" && tier.rewardAmount > 0) {
            grantLocalAccountXp(tier.rewardAmount)
        }
        _liveOpsFeedback.value = "Claimed ${tier.rewardLabel}!"
        soundPlayer.play(SoundCue.COIN)
        haptics.trigger(VibrationEventId.REWARD_COLLECTED, _settings.value.vibration)
    }

    fun unlockDragonPassPremium() {
        val pass = _localCatalogSnapshot.value.dragonPass
        val season = pass.season ?: return
        if (pass.hasPremium || _progressionState.value.dragonPassHasPremium) return
        if (_progressionState.value.wallet.gems < season.premiumPriceGems) {
            _liveOpsFeedback.value = "Need ${season.premiumPriceGems} gems to unlock Premium Pass."
            return
        }

        updateProgression { state ->
            state.copy(
                wallet = state.wallet.copy(
                    gems = (state.wallet.gems - season.premiumPriceGems).coerceAtLeast(0)
                ),
                dragonPassHasPremium = true
            )
        }
        _liveOpsFeedback.value = "Dragon Pass Premium unlocked!"
        soundPlayer.play(SoundCue.VICTORY)
        haptics.trigger(VibrationEventId.REWARD_COLLECTED, _settings.value.vibration)
    }

    fun effectiveAchievements(): List<AchievementViewModel> {
        val built = LocalLiveOpsCatalog.buildAchievements(
            progression = _progressionState.value,
            bestStarsByLevel = _bestStarsByLevel.value,
            stats = _profileStats.value
        )
        return built
    }

    fun claimAchievement(achievementId: String) {
        val item = effectiveAchievements().firstOrNull { it.id == achievementId } ?: return
        if (!item.unlocked || item.rewardClaimed) return

        updateProgression { state ->
            state.copy(
                wallet = state.wallet.copy(
                    coins = state.wallet.coins + item.rewardCoins,
                    gems = state.wallet.gems + item.rewardGems
                ),
                claimedAchievementIds = state.claimedAchievementIds + achievementId
            )
        }
        grantLocalAccountXp(item.rewardXp)
        _liveOpsFeedback.value = "Claimed ${item.title}!"
        soundPlayer.play(SoundCue.COIN)
        haptics.trigger(VibrationEventId.REWARD_COLLECTED, _settings.value.vibration)
    }

    // --- Local Profile Editing & Zero-Permission SAF + ZIP Backups ---

    fun saveLocalUsername(rawUsername: String): Boolean {
        val normalized = GuestAccountValidator.normalizeUsername(rawUsername)
        when (val validation = GuestAccountValidator.validateUsername(normalized)) {
            is UsernameValidationResult.Invalid -> {
                _backupUiState.value = _backupUiState.value.copy(
                    errorMessage = validation.message,
                    statusMessage = null
                )
                return false
            }
            UsernameValidationResult.Valid -> Unit
        }
        ensureLocalProfileInitialized()
        val now = System.currentTimeMillis()
        _guestAccount.value = _guestAccount.value.copy(
            username = normalized,
            authProvider = AuthProvider.LOCAL,
            accountCreated = true,
            lastLoginAtEpochMillis = now
        )
        _knownLocalUsernames.value = _knownLocalUsernames.value + normalized.lowercase()
        persistCurrentBundle()
        _backupUiState.value = _backupUiState.value.copy(
            statusMessage = "Username updated to $normalized.",
            errorMessage = null
        )
        triggerUiFeedback()
        return true
    }

    fun clearBackupFeedback() {
        _backupUiState.value = _backupUiState.value.copy(
            statusMessage = null,
            errorMessage = null
        )
    }

    fun suggestBackupZipFilename(): String = zipBackupManager.defaultBackupZipFilename()

    fun continueWithoutBackupFolder() {
        vmScope.launch {
            val prefs = backupPreferencesRepository.update {
                it.copy(
                    backupSetupCompleted = true,
                    storageStatus = if (it.backupTreeUri.isNotBlank()) it.storageStatus else BackupStorageStatus.NOT_CONFIGURED,
                    lastBackupStatus = if (it.backupTreeUri.isNotBlank()) it.lastBackupStatus else "Not configured"
                )
            }
            _backupUiState.value = _backupUiState.value.copy(
                preferences = prefs,
                pendingFolderBackupDecision = null,
                errorMessage = null
            )
            if (_screenMode.value == GameScreenMode.BACKUP_STORAGE_SETUP) {
                _screenMode.value = GameScreenMode.HOME
            }
            triggerUiFeedback()
        }
    }

    fun onBackupFolderSelected(treeUri: String) {
        val cleanUri = treeUri.trim()
        if (cleanUri.isBlank()) return
        val manager = externalFolderBackupManager
        if (manager == null) {
            _backupUiState.value = _backupUiState.value.copy(
                errorMessage = "Folder backup manager unavailable.",
                statusMessage = null
            )
            return
        }

        vmScope.launch {
            _backupUiState.value = _backupUiState.value.copy(
                busy = true,
                statusMessage = null,
                errorMessage = null
            )
            val inspection = withContext(workerDispatcher) {
                runCatching { manager.takePersistableGrant(cleanUri) }
                manager.inspectFolder(cleanUri)
            }
            when (inspection) {
                FolderInspectionResult.EmptyFolder -> {
                    val payload = buildBackupPayload()
                    val writeRes = withContext(workerDispatcher) {
                        manager.initializeAndSyncFolder(cleanUri, payload)
                    }
                    when (writeRes) {
                        is BackupOperationResult.Success -> {
                            val label = writeRes.folderLabel.ifBlank { manager.getFolderDisplayLabel(cleanUri) }
                            val prefs = backupPreferencesRepository.update {
                                it.copy(
                                    backupSetupCompleted = true,
                                    backupTreeUri = cleanUri,
                                    backupFolderLabel = label,
                                    lastBackupEpochMillis = writeRes.timestampEpochMillis,
                                    lastBackupStatus = writeRes.message,
                                    storageStatus = BackupStorageStatus.CONFIGURED
                                )
                            }
                            _backupUiState.value = _backupUiState.value.copy(
                                preferences = prefs,
                                busy = false,
                                statusMessage = "Linked $label and created local backup.",
                                errorMessage = null,
                                pendingFolderBackupDecision = null
                            )
                            if (_screenMode.value == GameScreenMode.BACKUP_STORAGE_SETUP) {
                                _screenMode.value = GameScreenMode.HOME
                            }
                            soundPlayer.play(SoundCue.COIN)
                        }
                        is BackupOperationResult.Error -> {
                            _backupUiState.value = _backupUiState.value.copy(
                                busy = false,
                                errorMessage = writeRes.message,
                                statusMessage = null
                            )
                        }
                    }
                }
                is FolderInspectionResult.ExistingValidBackup -> {
                    _backupUiState.value = _backupUiState.value.copy(
                        busy = false,
                        pendingFolderBackupDecision = PendingFolderBackupDecision(
                            treeUri = cleanUri,
                            preview = inspection.preview,
                            payload = inspection.payload
                        )
                    )
                }
                is FolderInspectionResult.InvalidNonEmptyFolder -> {
                    _backupUiState.value = _backupUiState.value.copy(
                        busy = false,
                        errorMessage = inspection.reason,
                        statusMessage = null
                    )
                }
            }
        }
    }

    fun confirmRestoreFromFolder() {
        val decision = _backupUiState.value.pendingFolderBackupDecision ?: return
        val manager = externalFolderBackupManager
        vmScope.launch {
            _backupUiState.value = _backupUiState.value.copy(busy = true, errorMessage = null)
            applyValidatedRestorePayload(decision.payload)
            val label = manager?.getFolderDisplayLabel(decision.treeUri) ?: "DragonKing"
            val prefs = backupPreferencesRepository.update {
                it.copy(
                    backupSetupCompleted = true,
                    backupTreeUri = decision.treeUri,
                    backupFolderLabel = label,
                    lastBackupEpochMillis = decision.preview.createdAtEpochMillis.takeIf { ts -> ts > 0L }
                        ?: System.currentTimeMillis(),
                    lastBackupStatus = "Restored from backup folder",
                    storageStatus = BackupStorageStatus.CONFIGURED
                )
            }
            _backupUiState.value = _backupUiState.value.copy(
                preferences = prefs,
                busy = false,
                pendingFolderBackupDecision = null,
                statusMessage = "Restored profile ${decision.preview.username} from $label.",
                errorMessage = null
            )
            if (_screenMode.value == GameScreenMode.BACKUP_STORAGE_SETUP) {
                _screenMode.value = GameScreenMode.HOME
            }
            soundPlayer.play(SoundCue.VICTORY)
        }
    }

    fun confirmLinkFolderWithoutOverwrite() {
        val decision = _backupUiState.value.pendingFolderBackupDecision ?: return
        val manager = externalFolderBackupManager
        vmScope.launch {
            val label = manager?.getFolderDisplayLabel(decision.treeUri) ?: "DragonKing"
            val prefs = backupPreferencesRepository.update {
                it.copy(
                    backupSetupCompleted = true,
                    backupTreeUri = decision.treeUri,
                    backupFolderLabel = label,
                    lastBackupEpochMillis = decision.preview.createdAtEpochMillis,
                    lastBackupStatus = "Linked without overwriting",
                    storageStatus = BackupStorageStatus.CONFIGURED
                )
            }
            _backupUiState.value = _backupUiState.value.copy(
                preferences = prefs,
                pendingFolderBackupDecision = null,
                statusMessage = "Linked $label without overwriting existing files.",
                errorMessage = null
            )
            if (_screenMode.value == GameScreenMode.BACKUP_STORAGE_SETUP) {
                _screenMode.value = GameScreenMode.HOME
            }
            triggerUiFeedback()
        }
    }

    fun dismissFolderBackupDecision() {
        _backupUiState.value = _backupUiState.value.copy(pendingFolderBackupDecision = null)
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        vmScope.launch {
            val prefs = backupPreferencesRepository.update { it.copy(autoSyncEnabled = enabled) }
            _backupUiState.value = _backupUiState.value.copy(preferences = prefs)
            triggerUiFeedback()
        }
    }

    fun syncBackupFolderNow() {
        vmScope.launch {
            performFolderSyncInternal(isManual = true)
        }
    }

    private fun scheduleBackupAutoSync() {
        val prefs = _backupUiState.value.preferences
        if (externalFolderBackupManager == null ||
            prefs.storageStatus != BackupStorageStatus.CONFIGURED ||
            !prefs.autoSyncEnabled ||
            prefs.backupTreeUri.isBlank()
        ) {
            return
        }
        autoSyncJob?.cancel()
        autoSyncJob = vmScope.launch {
            delay(1200L)
            performFolderSyncInternal(isManual = false)
        }
    }

    private suspend fun performFolderSyncInternal(isManual: Boolean) {
        val prefs = _backupUiState.value.preferences
        val manager = externalFolderBackupManager ?: return
        if (prefs.backupTreeUri.isBlank()) {
            if (isManual) {
                _backupUiState.value = _backupUiState.value.copy(
                    errorMessage = "Select a backup folder first.",
                    statusMessage = null
                )
            }
            return
        }
        val checkedPrefs = evaluateBackupFolderGrant(prefs)
        if (checkedPrefs.storageStatus == BackupStorageStatus.PERMISSION_REQUIRED) {
            _backupUiState.value = _backupUiState.value.copy(
                preferences = checkedPrefs,
                busy = false,
                errorMessage = if (isManual) "Folder access expired. Tap CREATE / CHANGE to re-grant access." else null
            )
            return
        }

        if (isManual) {
            _backupUiState.value = _backupUiState.value.copy(busy = true, errorMessage = null, statusMessage = null)
        }
        val payload = buildBackupPayload()
        val result = withContext(workerDispatcher) {
            manager.syncFolder(checkedPrefs.backupTreeUri, payload)
        }
        when (result) {
            is BackupOperationResult.Success -> {
                val updated = backupPreferencesRepository.update {
                    it.copy(
                        backupSetupCompleted = true,
                        backupFolderLabel = result.folderLabel.ifBlank { it.backupFolderLabel },
                        lastBackupEpochMillis = result.timestampEpochMillis,
                        lastBackupStatus = result.message,
                        storageStatus = BackupStorageStatus.CONFIGURED
                    )
                }
                _backupUiState.value = _backupUiState.value.copy(
                    preferences = updated,
                    busy = false,
                    statusMessage = if (isManual) "Folder backup synced successfully." else _backupUiState.value.statusMessage,
                    errorMessage = null
                )
                if (isManual) soundPlayer.play(SoundCue.COIN)
            }
            is BackupOperationResult.Error -> {
                val updated = evaluateBackupFolderGrant(checkedPrefs)
                _backupUiState.value = _backupUiState.value.copy(
                    preferences = updated,
                    busy = false,
                    errorMessage = if (isManual) result.message else null
                )
            }
        }
    }

    private suspend fun evaluateBackupFolderGrant(prefs: BackupPreferencesState): BackupPreferencesState {
        if (prefs.backupTreeUri.isBlank()) {
            return if (prefs.storageStatus != BackupStorageStatus.NOT_CONFIGURED) {
                backupPreferencesRepository.update { it.copy(storageStatus = BackupStorageStatus.NOT_CONFIGURED) }
            } else {
                prefs
            }
        }
        val manager = externalFolderBackupManager ?: return prefs
        val hasAccess = withContext(workerDispatcher) {
            manager.hasValidFolderAccess(prefs.backupTreeUri)
        }
        val desiredStatus = if (hasAccess) BackupStorageStatus.CONFIGURED else BackupStorageStatus.PERMISSION_REQUIRED
        return if (prefs.storageStatus != desiredStatus) {
            backupPreferencesRepository.update {
                it.copy(
                    storageStatus = desiredStatus,
                    lastBackupStatus = if (!hasAccess) "Permission required" else it.lastBackupStatus
                )
            }
        } else {
            prefs
        }
    }

    fun exportBackupZip(outputStream: OutputStream): Boolean {
        val payload = buildBackupPayload()
        val ok = runCatching {
            zipBackupManager.exportToStream(payload, outputStream)
        }.isSuccess
        _backupUiState.value = if (ok) {
            _backupUiState.value.copy(
                statusMessage = "Backup ZIP exported successfully.",
                errorMessage = null
            )
        } else {
            _backupUiState.value.copy(
                errorMessage = "Failed to export backup ZIP archive.",
                statusMessage = null
            )
        }
        if (ok) soundPlayer.play(SoundCue.COIN)
        return ok
    }

    fun inspectBackupZip(inputStream: InputStream) {
        vmScope.launch {
            _backupUiState.value = _backupUiState.value.copy(
                busy = true,
                statusMessage = null,
                errorMessage = null
            )
            val result = withContext(workerDispatcher) {
                zipBackupManager.inspectAndParseZip(inputStream)
            }
            when (result) {
                is ZipImportResult.Success -> {
                    _backupUiState.value = _backupUiState.value.copy(
                        busy = false,
                        pendingZipRestore = PendingZipRestore(
                            preview = result.preview,
                            payload = result.payload
                        )
                    )
                }
                is ZipImportResult.Failure -> {
                    _backupUiState.value = _backupUiState.value.copy(
                        busy = false,
                        errorMessage = result.reason,
                        statusMessage = null
                    )
                }
            }
        }
    }

    fun confirmRestoreFromZip() {
        val pending = _backupUiState.value.pendingZipRestore ?: return
        vmScope.launch {
            _backupUiState.value = _backupUiState.value.copy(busy = true, errorMessage = null)
            applyValidatedRestorePayload(pending.payload)
            _backupUiState.value = _backupUiState.value.copy(
                busy = false,
                pendingZipRestore = null,
                statusMessage = "Restored profile ${pending.preview.username} from ZIP backup.",
                errorMessage = null
            )
            soundPlayer.play(SoundCue.VICTORY)
        }
    }

    fun dismissZipRestorePreview() {
        _backupUiState.value = _backupUiState.value.copy(pendingZipRestore = null)
    }

    private suspend fun applyValidatedRestorePayload(payload: BackupRestorePayload) {
        val restoredBundle = payload.bundle.copy(
            profileStats = payload.bundle.profileStats.copy(
                playerId = payload.bundle.account.playerId.ifBlank { payload.bundle.profileStats.playerId }
            )
        )
        playerDataRepository.replaceBundleFromRestoreAwait(restoredBundle)
        settingsRepository.save(payload.settings)

        hasLoadedInitialProgression = true
        hasLoadedInitialSettings = true
        userModifiedProgression = false
        userModifiedProfileStats = false
        userModifiedStarsOrLevels = false
        userModifiedSettings = false

        _progressionState.value = restoredBundle.progression
        _profileStats.value = restoredBundle.profileStats
        _bestStarsByLevel.value = restoredBundle.bestStarsByLevel
        _unlockedLevelIds.value = restoredBundle.unlockedLevelIds
        _guestAccount.value = restoredBundle.account
        _knownLocalUsernames.value = restoredBundle.knownLocalUsernames
        _selectedLevelId.value = LevelRegistry.all
            .lastOrNull { it.config.id in restoredBundle.unlockedLevelIds }
            ?.config?.id
            ?: LevelRegistry.defaultLevel.config.id

        _settings.value = payload.settings
        applyRuntimeSettings(payload.settings, persist = false)
        syncLiveOpsViewFromProgression(restoredBundle.progression)
    }

    private fun buildBackupPayload(): BackupRestorePayload {
        val appVer = runCatching { com.dragonking.android.BuildConfig.VERSION_NAME }.getOrDefault("1.0")
        return BackupRestorePayload(
            bundle = currentBundleSnapshot(),
            settings = _settings.value,
            createdAtEpochMillis = System.currentTimeMillis(),
            appVersion = appVer
        )
    }
}
