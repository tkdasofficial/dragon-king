package com.dragonking.android.ui

import android.content.Context
import com.dragonking.android.audio.HapticFeedbackManager
import com.dragonking.android.audio.RetroSoundPlayer
import com.dragonking.android.audio.SoundCue
import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.BackendResult
import com.dragonking.android.backend.BackendSyncCoordinator
import com.dragonking.android.backend.CloudSyncStatus
import com.dragonking.android.backend.GoogleCredentialHelper
import com.dragonking.android.backend.GoogleSignInCredentialResult
import com.dragonking.android.backend.LeaderboardEntryViewModel
import com.dragonking.android.backend.PlayerXpCalculator
import com.dragonking.android.backend.RemoteServerCatalogSnapshot
import com.dragonking.android.backend.RoyalePrizeModel
import com.dragonking.android.backend.RoyaleSpinOutcome
import com.dragonking.android.backend.SupabaseConfig
import com.dragonking.android.backend.SupportTicketViewModel
import com.dragonking.android.core.DefaultLoadingExecutionHooks
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.HudSnapshot
import com.dragonking.android.core.InputController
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
import com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer
import com.dragonking.android.graphics.CompatibilityEvaluation
import com.dragonking.android.graphics.DeviceCapabilityDetector
import com.dragonking.android.graphics.DeviceCapabilityProfile
import com.dragonking.android.graphics.FramePerformanceMonitor
import com.dragonking.android.graphics.GraphicsBenchmarkRunner
import com.dragonking.android.graphics.GraphicsCompatibilityMatrix
import com.dragonking.android.graphics.PerformanceTelemetrySnapshot
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.progression.AuthProvider
import com.dragonking.android.progression.DailyLoginState
import com.dragonking.android.progression.DailyMissionEventType
import com.dragonking.android.progression.DailyMissionState
import com.dragonking.android.progression.EquipmentSlot
import com.dragonking.android.progression.GameReward
import com.dragonking.android.progression.GuestAccountFormState
import com.dragonking.android.progression.GuestAccountValidator
import com.dragonking.android.progression.LocalPlayerAccount
import com.dragonking.android.progression.MailEntryState
import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.progression.PlayerProgressionState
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
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.random.Random
import org.json.JSONObject

enum class GameScreenMode {
    STARTUP_BLACK,
    STARTUP_HEAVEN,
    STARTUP_BANNER,
    STARTUP_MAIN_LOADING,
    AUTH_SELECTION,
    GUEST_ACCOUNT_CREATION,
    HOME,
    MODE_SELECT,
    PROFILE,
    CHARACTERS,
    INVENTORY,
    EVENTS,
    MAIL,
    LEVEL_LOADING,
    PLAYING
}

data class PlayerProfileStats(
    val playerId: String = "DK-00001",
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

enum class GamePlayMode(
    val displayName: String,
    val shortTag: String
) {
    RANK("RANK MODE", "RANK"),
    PVP("PVP MODE", "PVP"),
    CHALLENGE("CHALLENGE MODE", "CHALLENGE")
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
    private val loadingHooks: LoadingExecutionHooks = DefaultLoadingExecutionHooks
) {
    private val appContextOrNull: Context? = appContext?.applicationContext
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
    val backendSyncCoordinator = BackendSyncCoordinator(appContext)
    val authSessionState: StateFlow<AuthSessionState> = backendSyncCoordinator.sessionManager.session

    private var startupJob: Job? = null
    private var levelLoadJob: Job? = null
    private var benchmarkJob: Job? = null
    private var settingsSyncJob: Job? = null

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

    private val _guestFormState = MutableStateFlow(GuestAccountFormState())
    val guestFormState: StateFlow<GuestAccountFormState> = _guestFormState.asStateFlow()

    private val _selectedMode = MutableStateFlow(GamePlayMode.RANK)
    val selectedMode: StateFlow<GamePlayMode> = _selectedMode.asStateFlow()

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

    private val _cloudSyncStatus = MutableStateFlow(
        CloudSyncStatus(isConfigured = SupabaseConfig.current().isConfigured)
    )
    val cloudSyncStatus: StateFlow<CloudSyncStatus> = _cloudSyncStatus.asStateFlow()

    private val _remoteCatalogSnapshot = MutableStateFlow(RemoteServerCatalogSnapshot())
    val remoteCatalogSnapshot: StateFlow<RemoteServerCatalogSnapshot> = _remoteCatalogSnapshot.asStateFlow()

    private val _leaderboardEntries = MutableStateFlow<List<LeaderboardEntryViewModel>>(emptyList())
    val leaderboardEntries: StateFlow<List<LeaderboardEntryViewModel>> = _leaderboardEntries.asStateFlow()

    private val _supportTickets = MutableStateFlow<List<SupportTicketViewModel>>(emptyList())
    val supportTickets: StateFlow<List<SupportTicketViewModel>> = _supportTickets.asStateFlow()

    private val _royaleLastOutcome = MutableStateFlow<RoyaleSpinOutcome?>(null)
    val royaleLastOutcome: StateFlow<RoyaleSpinOutcome?> = _royaleLastOutcome.asStateFlow()

    private val _royalePityCount = MutableStateFlow(0)
    val royalePityCount: StateFlow<Int> = _royalePityCount.asStateFlow()

    private val _liveOpsFeedback = MutableStateFlow<String?>(null)
    val liveOpsFeedback: StateFlow<String?> = _liveOpsFeedback.asStateFlow()

    private val _authActionBusy = MutableStateFlow(false)
    val authActionBusy: StateFlow<Boolean> = _authActionBusy.asStateFlow()

    private val _authActionError = MutableStateFlow<String?>(null)
    val authActionError: StateFlow<String?> = _authActionError.asStateFlow()

    private val _authActionMessage = MutableStateFlow<String?>(null)
    val authActionMessage: StateFlow<String?> = _authActionMessage.asStateFlow()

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
        if (appContextOrNull != null) {
            vmScope.launch(workerDispatcher) {
                backendSyncCoordinator.sessionManager.load()
                refreshPendingSyncCount()
            }
        }
        if (startWithStartupFlow) {
            beginStartupFlow()
        }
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
            if (!_guestAccount.value.hasValidAccount) {
                _guestAccount.value = loaded.account
            }
            _knownLocalUsernames.value = _knownLocalUsernames.value + loaded.knownLocalUsernames
            val validSelection = LevelRegistry.all.any {
                it.config.id == _selectedLevelId.value && it.config.id in loaded.unlockedLevelIds
            }
            if (!validSelection) {
                _selectedLevelId.value = LevelRegistry.all
                    .lastOrNull { it.config.id in loaded.unlockedLevelIds }
                    ?.config?.id
                    ?: LevelRegistry.defaultLevel.config.id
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
            seenEventsTabToday = baseProg.seenEventsTabToday || curProg.seenEventsTabToday
        )

        val curStats = _profileStats.value
        val baseStats = loaded.profileStats
        val activeAcc = if (_guestAccount.value.hasValidAccount) _guestAccount.value else loaded.account
        val mergedStats = baseStats.copy(
            playerId = activeAcc.playerId.ifBlank { baseStats.playerId },
            accountLevel = max(baseStats.accountLevel, curStats.accountLevel),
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
        persistCurrentBundle()
    }

    // Input delegates backed by thread-safe InputController (zero dropped quick taps, clean reset)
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

    @Volatile var lobbyDragonYaw: Float = VoxelDragonRasterizer.HERO_YAW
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
        if (_isPaused.value || _settingsOpen.value || _hudEditorOpen.value) {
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
            var changed = false
            if (cleared.stars > prevBest) {
                _bestStarsByLevel.value = currentMap + (levelId to max(prevBest, cleared.stars))
                changed = true
            }
            if (nextLevelId != null && nextLevelId !in _unlockedLevelIds.value) {
                _unlockedLevelIds.value = _unlockedLevelIds.value + nextLevelId
                changed = true
            }
            val stageXp = PlayerXpCalculator.computeStageClearXp(
                firstClear = firstClear,
                starsEarned = cleared.stars,
                bossDefeated = (levelId == "level-4" || levelId == "level-5"),
                coinsCollected = cleared.coins,
                serverRules = _remoteCatalogSnapshot.value.xpRules
            )
            grantLocalAccountXp(stageXp)
            grantLocalPassXp(if (firstClear) 75 else 35)
            userModifiedStarsOrLevels = true
            persistCurrentBundle()
            dispatchLevelCompletionSync(
                levelId = levelId,
                starsEarned = cleared.stars,
                heartsRemaining = latest.hp,
                coinsCollected = cleared.coins,
                enemiesDefeated = engine.enemiesDefeated,
                bossDefeated = (levelId == "level-4" || levelId == "level-5"),
                cratesBurned = engine.cratesBurned,
                braziersLit = engine.braziersLit,
                runDurationSeconds = cleared.elapsedSeconds.toFloat()
            )
        }
    }

    fun onAppResume() {
        appInForeground = true
        applyRuntimeSettings(_settings.value, persist = false)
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
        renderer.viewDistance = s.controls.viewDistance
        renderer.graphicsSettings = s.graphics
        refreshCompatibilityEvaluation()
        soundPlayer.applySettings(s.sound, allowMusicPlayback = appInForeground)
        if (persist) {
            settingsRepository.save(s)
            scheduleSettingsCloudSync(s)
        }
    }

    fun openModeSelection() {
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
        _screenMode.value = GameScreenMode.MODE_SELECT
    }

    fun closeModeSelection() {
        _screenMode.value = GameScreenMode.HOME
    }

    fun openProfile() {
        clearHeldInputs()
        _isPaused.value = false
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
        syncEquipmentSelectionAsync(equippedCharacterId = def.id)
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
                    syncEquipmentSelectionAsync(equippedCharacterId = PlayerCatalog.redDragonDefinition.id)
                }
            }
            EquipmentSlot.SKIN_AURA -> {
                updateProgression { it.copy(equippedCosmeticId = def.id) }
                syncEquipmentSelectionAsync(toggleEquipItemId = def.id)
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
        syncEquipmentSelectionAsync(toggleEquipItemId = itemId)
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
            dispatchClaimRewardAsync("DAILY_LOGIN", today)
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
            dispatchClaimRewardAsync("DAILY_MISSION", missionId)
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
            dispatchMailClaimAsync(mailId)
            soundPlayer.play(SoundCue.COIN)
            haptics.trigger(VibrationEventId.REWARD_COLLECTED, _settings.value.vibration)
        }
        return claimedNow
    }

    fun claimAllMailRewards(): Int {
        var claimedCount = 0
        val claimedIds = mutableListOf<String>()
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
                    claimedIds += mail.id
                    next = applyReward(next, attachment).copy(
                        readMailIds = next.readMailIds + mail.id,
                        claimedMailIds = next.claimedMailIds + mail.id
                    )
                }
            }
            next
        }
        if (claimedCount > 0) {
            claimedIds.forEach { dispatchMailClaimAsync(it) }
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
        persistCurrentBundle()
    }

    private fun persistCurrentBundle() {
        playerDataRepository.saveBundle(
            PersistedPlayerBundle(
                progression = _progressionState.value,
                profileStats = _profileStats.value,
                bestStarsByLevel = _bestStarsByLevel.value,
                unlockedLevelIds = _unlockedLevelIds.value,
                account = _guestAccount.value,
                knownLocalUsernames = _knownLocalUsernames.value
            )
        )
    }

    // -------------------------------------------------------------------------
    // 4-Stage Startup Flow, Offline Auth Selection & Guest Account Creation
    // -------------------------------------------------------------------------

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

            // Stage 2: HEAVEN Splash Screen (pure #000000 black + centered white vector logo)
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

            // Stage 3: Dragon King Banner Screen + Core System Initialization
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
            if (!_guestAccount.value.hasValidAccount && coreData.bundle.account.hasValidAccount) {
                _guestAccount.value = coreData.bundle.account
            }
            _knownLocalUsernames.value = _knownLocalUsernames.value + coreData.bundle.knownLocalUsernames
        }
        _startupBannerState.value = StartupBannerUiState(isInitializing = false, errorMessage = null)

        // Stage 4: Main Game Loading Screen (real 0%-100% progress)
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

        // Restore cached cloud bootstrap & refresh session if signed in
        val cachedBootstrap = runCatching {
            backendSyncCoordinator.loadCachedBootstrap(currentBundleSnapshot())
        }.getOrNull()
        if (cachedBootstrap != null) {
            _remoteCatalogSnapshot.value = cachedBootstrap.remoteCatalog
        }

        val session = backendSyncCoordinator.sessionManager.load()
        // Route only after 100% completion: returning account/session -> Lobby; first-time user -> Auth Selection
        if (_guestAccount.value.hasValidAccount || session.isSignedIn) {
            _screenMode.value = GameScreenMode.HOME
            if (SupabaseConfig.current().isConfigured && appContextOrNull != null && session.isSignedIn) {
                vmScope.launch {
                    val validated = backendSyncCoordinator.client.validateOrRefreshSession()
                    if (validated is BackendResult.Success) {
                        triggerManualCloudSync()
                    }
                }
            }
        } else {
            _screenMode.value = GameScreenMode.AUTH_SELECTION
        }
    }

    fun selectContinueAsGuest() {
        if (_guestAccount.value.hasValidAccount) {
            _screenMode.value = GameScreenMode.HOME
            return
        }
        _guestFormState.value = GuestAccountFormState()
        _screenMode.value = GameScreenMode.GUEST_ACCOUNT_CREATION
        triggerUiFeedback()
    }

    fun backToAuthSelection() {
        _guestFormState.value = GuestAccountFormState()
        _screenMode.value = GameScreenMode.AUTH_SELECTION
        triggerUiFeedback()
    }

    fun updateGuestUsernameInput(rawInput: String) {
        val current = _guestFormState.value
        val nextError = if (current.usernameError != null) {
            GuestAccountValidator.validateUsername(rawInput, _knownLocalUsernames.value).errorOrNull
        } else {
            null
        }
        _guestFormState.value = current.copy(
            usernameInput = rawInput,
            usernameError = nextError
        )
    }

    fun updateGuestAgeInput(rawInput: String) {
        val current = _guestFormState.value
        val nextError = if (current.ageError != null) {
            GuestAccountValidator.validateAge(rawInput).errorOrNull
        } else {
            null
        }
        _guestFormState.value = current.copy(
            ageInput = rawInput,
            ageError = nextError
        )
    }

    fun submitGuestAccountCreation(): Boolean {
        val form = _guestFormState.value
        if (form.isSubmitting) return false
        val usernameCheck = GuestAccountValidator.validateUsername(
            rawInput = form.usernameInput,
            existingNormalizedUsernames = _knownLocalUsernames.value
        )
        val ageCheck = GuestAccountValidator.validateAge(form.ageInput)
        if (!usernameCheck.isValid || !ageCheck.isValid) {
            _guestFormState.value = form.copy(
                usernameError = usernameCheck.errorOrNull,
                ageError = ageCheck.errorOrNull
            )
            return false
        }

        val parsedAge = form.ageInput.toInt()
        val stableId = _guestAccount.value.playerId.takeIf { it.isNotBlank() }
            ?: GuestAccountValidator.generateStablePlayerId()
        val newAccount = LocalPlayerAccount(
            playerId = stableId,
            username = form.usernameInput,
            age = parsedAge,
            accountCreated = true,
            authProvider = AuthProvider.GUEST,
            createdAtEpochMillis = System.currentTimeMillis()
        )
        val updatedKnown = _knownLocalUsernames.value + form.usernameInput.lowercase(Locale.US)
        val updatedStats = _profileStats.value.copy(playerId = stableId)
        val today = playerDataRepository.currentDateKey()
        val initializedProgression = PlayerDataRepository.normalizeForDate(_progressionState.value, today)

        hasLoadedInitialProgression = true
        userModifiedProgression = true
        userModifiedProfileStats = true
        _guestAccount.value = newAccount
        _knownLocalUsernames.value = updatedKnown
        _profileStats.value = updatedStats
        _progressionState.value = initializedProgression
        _guestFormState.value = form.copy(
            usernameError = null,
            ageError = null,
            isSubmitting = true
        )

        val bundle = PersistedPlayerBundle(
            progression = initializedProgression,
            profileStats = updatedStats,
            bestStarsByLevel = _bestStarsByLevel.value,
            unlockedLevelIds = _unlockedLevelIds.value,
            account = newAccount,
            knownLocalUsernames = updatedKnown
        )
        vmScope.launch {
            runCatching { playerDataRepository.saveBundleAwait(bundle) }
            _guestFormState.value = _guestFormState.value.copy(isSubmitting = false)
            _screenMode.value = GameScreenMode.HOME
            triggerUiFeedback()
            if (SupabaseConfig.current().isConfigured && appContextOrNull != null) {
                val anonRes = backendSyncCoordinator.client.signInAnonymouslyAsGuest(
                    username = newAccount.username,
                    age = newAccount.age
                )
                if (anonRes is BackendResult.Success) {
                    triggerManualCloudSync()
                }
            }
        }
        return true
    }

    fun selectMode(mode: GamePlayMode) {
        _selectedMode.value = mode
    }

    fun selectLevel(levelId: String) {
        if (levelId in _unlockedLevelIds.value && LevelRegistry.all.any { it.config.id == levelId }) {
            _selectedLevelId.value = levelId
            syncEquipmentSelectionAsync(selectedLevelId = levelId)
        }
    }

    fun startGame() {
        val chosen = LevelRegistry.getById(_selectedLevelId.value)
        if (useLevelLoadingScreen) {
            beginLevelLoading(chosen.config.id)
        } else {
            if (engine.currentLevel.config.id != chosen.config.id) {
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
        val next = LevelRegistry.nextLevelAfter(engine.currentLevel.config.id)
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
    }

    // -------------------------------------------------------------------------
    // Supabase Authentication, Cloud Sync, XP 1..100 & LiveOps Systems
    // -------------------------------------------------------------------------

    private fun currentBundleSnapshot(): PersistedPlayerBundle = PersistedPlayerBundle(
        progression = _progressionState.value,
        profileStats = _profileStats.value,
        bestStarsByLevel = _bestStarsByLevel.value,
        unlockedLevelIds = _unlockedLevelIds.value,
        account = _guestAccount.value,
        knownLocalUsernames = _knownLocalUsernames.value
    )

    private fun grantLocalAccountXp(amount: Int) {
        if (amount <= 0) return
        userModifiedProfileStats = true
        val stats = _profileStats.value
        val curTotal = PlayerXpCalculator.cumulativeXpToReachLevel(stats.accountLevel) + stats.currentXp
        val breakdown = PlayerXpCalculator.computeBreakdown(curTotal + amount.toLong())
        _profileStats.value = stats.copy(
            accountLevel = breakdown.accountLevel,
            currentXp = breakdown.currentLevelXp,
            nextLevelXp = breakdown.xpToNextLevel.coerceAtLeast(1)
        )
        persistCurrentBundle()
    }

    private fun grantLocalPassXp(amount: Int) {
        if (amount <= 0) return
        val snap = _remoteCatalogSnapshot.value
        val pass = snap.dragonPass
        val season = pass.season ?: return
        val nextXp = pass.passXp + amount
        val nextTier = ((nextXp / season.xpPerTier.coerceAtLeast(1)) + 1).coerceIn(1, season.maxTier)
        _remoteCatalogSnapshot.value = snap.copy(
            dragonPass = pass.copy(
                passXp = nextXp,
                currentTier = maxOf(pass.currentTier, nextTier)
            )
        )
    }

    private fun refreshPendingSyncCount() {
        vmScope.launch {
            val count = runCatching { backendSyncCoordinator.pendingCount() }.getOrDefault(0)
            _cloudSyncStatus.value = _cloudSyncStatus.value.copy(
                isConfigured = SupabaseConfig.current().isConfigured,
                pendingQueueCount = count
            )
        }
    }

    private fun scheduleSettingsCloudSync(settings: GameSettings) {
        if (!SupabaseConfig.current().isConfigured || appContextOrNull == null) return
        settingsSyncJob?.cancel()
        settingsSyncJob = vmScope.launch {
            delay(450L)
            backendSyncCoordinator.syncPlayerSettings(settings)
            refreshPendingSyncCount()
        }
    }

    private fun syncEquipmentSelectionAsync(
        selectedLevelId: String? = null,
        equippedCharacterId: String? = null,
        toggleEquipItemId: String? = null
    ) {
        if (!SupabaseConfig.current().isConfigured || appContextOrNull == null) return
        vmScope.launch {
            backendSyncCoordinator.syncEquipmentOrStage(
                selectedLevelId = selectedLevelId,
                equippedCharacterId = equippedCharacterId,
                toggleEquipItemId = toggleEquipItemId
            )
            refreshPendingSyncCount()
        }
    }

    private fun dispatchLevelCompletionSync(
        levelId: String,
        starsEarned: Int,
        heartsRemaining: Int,
        coinsCollected: Int,
        enemiesDefeated: Int,
        bossDefeated: Boolean,
        cratesBurned: Int,
        braziersLit: Int,
        runDurationSeconds: Float
    ) {
        if (!SupabaseConfig.current().isConfigured || appContextOrNull == null) return
        vmScope.launch {
            val res = backendSyncCoordinator.syncLevelCompletion(
                levelId = levelId,
                starsEarned = starsEarned,
                heartsRemaining = heartsRemaining,
                coinsCollected = coinsCollected,
                enemiesDefeated = enemiesDefeated,
                bossDefeated = bossDefeated,
                cratesBurned = cratesBurned,
                braziersLit = braziersLit,
                runDurationSeconds = runDurationSeconds
            )
            if (res is BackendResult.Success) {
                applyServerMutationEnvelope(res.data)
            }
            refreshPendingSyncCount()
        }
    }

    private fun dispatchClaimRewardAsync(source: String, targetId: String) {
        if (!SupabaseConfig.current().isConfigured || appContextOrNull == null) return
        vmScope.launch {
            val body = JSONObject()
                .put("reward_source", source)
                .put("target_id", targetId)
                .put("idempotency_key", "$source:$targetId:${UUID.randomUUID()}")
            val res = backendSyncCoordinator.client.invokeFunction("claim-reward", body)
            if (res is BackendResult.Error && res.isNetworkError) {
                backendSyncCoordinator.enqueueOperation("claim-reward", body)
            }
            refreshPendingSyncCount()
        }
    }

    private fun dispatchMailClaimAsync(mailId: String) {
        if (!SupabaseConfig.current().isConfigured || appContextOrNull == null) return
        vmScope.launch {
            val body = JSONObject()
                .put("mail_id", mailId)
                .put("idempotency_key", "mail:$mailId")
            val res = backendSyncCoordinator.client.invokeFunction("claim-mail-attachment", body)
            if (res is BackendResult.Error && res.isNetworkError) {
                backendSyncCoordinator.enqueueOperation("claim-mail-attachment", body)
            }
            refreshPendingSyncCount()
        }
    }

    private fun applyServerMutationEnvelope(data: JSONObject) {
        data.optJSONObject("wallet")?.let { w ->
            updateProgression { state ->
                state.copy(
                    wallet = state.wallet.copy(
                        coins = w.optInt("coins", state.wallet.coins),
                        gems = w.optInt("gems", state.wallet.gems)
                    )
                )
            }
        }
        data.optJSONObject("xp")?.let { xpObj ->
            val totalXp = xpObj.optLong("total_xp", -1L)
            if (totalXp >= 0L) {
                val breakdown = PlayerXpCalculator.computeBreakdown(totalXp)
                _profileStats.value = _profileStats.value.copy(
                    accountLevel = breakdown.accountLevel,
                    currentXp = breakdown.currentLevelXp,
                    nextLevelXp = breakdown.xpToNextLevel.coerceAtLeast(1)
                )
                persistCurrentBundle()
            }
        }
    }

    fun clearAuthFeedback() {
        _authActionError.value = null
        _authActionMessage.value = null
    }

    fun clearLiveOpsFeedback() {
        _liveOpsFeedback.value = null
    }

    fun clearRoyaleOutcome() {
        _royaleLastOutcome.value = null
    }

    fun triggerManualCloudSync() {
        val cfg = SupabaseConfig.current()
        if (!cfg.isConfigured) {
            _cloudSyncStatus.value = CloudSyncStatus(
                isConfigured = false,
                isSyncing = false,
                pendingQueueCount = 0,
                lastSyncMessage = "Offline mode (configure SUPABASE_URL & SUPABASE_ANON_KEY in supabase/config/config.kt)"
            )
            return
        }
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) {
            _cloudSyncStatus.value = _cloudSyncStatus.value.copy(
                isConfigured = true,
                isSyncing = false,
                lastSyncMessage = "Sign in with HEAVEN or Google to sync to cloud"
            )
            return
        }
        vmScope.launch {
            _cloudSyncStatus.value = _cloudSyncStatus.value.copy(
                isConfigured = true,
                isSyncing = true,
                lastSyncMessage = "Syncing with Dragon King Cloud..."
            )
            val res = backendSyncCoordinator.fetchBootstrap(
                currentBundle = currentBundleSnapshot(),
                deviceId = _profileStats.value.playerId.ifBlank { "android_device" },
                appVersion = "1.00.0"
            )
            val pending = runCatching { backendSyncCoordinator.pendingCount() }.getOrDefault(0)
            when (res) {
                is BackendResult.Success -> {
                    val hydrated = res.data
                    _remoteCatalogSnapshot.value = hydrated.remoteCatalog
                    applyLoadedBundle(hydrated.bundle, mergeWithPendingChanges = false)
                    playerDataRepository.saveBundleAwait(hydrated.bundle)
                    _cloudSyncStatus.value = CloudSyncStatus(
                        isConfigured = true,
                        isSyncing = false,
                        pendingQueueCount = pending,
                        lastSyncEpochMillis = System.currentTimeMillis(),
                        lastSyncMessage = "Synced (${hydrated.remoteCatalog.storeOffers.size} store offers)"
                    )
                }
                is BackendResult.Error -> {
                    _cloudSyncStatus.value = _cloudSyncStatus.value.copy(
                        isConfigured = true,
                        isSyncing = false,
                        pendingQueueCount = pending,
                        lastSyncMessage = "Sync deferred: ${res.message}"
                    )
                }
            }
        }
    }

    fun signInHeavenEmail(email: String, password: String) {
        if (_authActionBusy.value) return
        if (email.isBlank() || !email.contains("@")) {
            _authActionError.value = "Enter a valid email address."
            return
        }
        if (password.length < 6) {
            _authActionError.value = "Password must be at least 6 characters."
            return
        }
        if (!SupabaseConfig.current().isConfigured) {
            _authActionError.value = "Supabase credentials not configured in supabase/config/config.kt."
            return
        }
        clearAuthFeedback()
        _authActionBusy.value = true
        vmScope.launch {
            when (val res = backendSyncCoordinator.client.signInHeavenEmail(email, password)) {
                is BackendResult.Success -> {
                    completeCloudSignIn(AuthProvider.EMAIL, fallbackName = email.substringBefore("@"))
                }
                is BackendResult.Error -> {
                    _authActionError.value = res.message
                }
            }
            _authActionBusy.value = false
        }
    }

    fun signUpHeavenEmail(email: String, password: String, username: String, ageText: String) {
        if (_authActionBusy.value) return
        if (email.isBlank() || !email.contains("@")) {
            _authActionError.value = "Enter a valid email address."
            return
        }
        if (password.length < 6) {
            _authActionError.value = "Password must be at least 6 characters."
            return
        }
        val userCheck = GuestAccountValidator.validateUsername(username)
        if (!userCheck.isValid) {
            _authActionError.value = userCheck.errorOrNull ?: "Invalid username."
            return
        }
        val ageCheck = GuestAccountValidator.validateAge(ageText)
        if (!ageCheck.isValid) {
            _authActionError.value = ageCheck.errorOrNull ?: "Invalid age."
            return
        }
        if (!SupabaseConfig.current().isConfigured) {
            _authActionError.value = "Supabase credentials not configured in supabase/config/config.kt."
            return
        }
        clearAuthFeedback()
        _authActionBusy.value = true
        vmScope.launch {
            when (val res = backendSyncCoordinator.client.signUpHeavenEmail(
                email = email,
                password = password,
                username = username.trim(),
                age = ageText.toIntOrNull()
            )) {
                is BackendResult.Success -> {
                    completeCloudSignIn(AuthProvider.EMAIL, fallbackName = username.trim(), age = ageText.toIntOrNull() ?: 18)
                }
                is BackendResult.Error -> {
                    if (res.code == "EMAIL_CONFIRMATION_REQUIRED") {
                        _authActionMessage.value = res.message
                    } else {
                        _authActionError.value = res.message
                    }
                }
            }
            _authActionBusy.value = false
        }
    }

    fun sendHeavenPasswordReset(email: String) {
        if (email.isBlank() || !email.contains("@")) {
            _authActionError.value = "Enter your account email first."
            return
        }
        if (!SupabaseConfig.current().isConfigured) {
            _authActionError.value = "Supabase credentials not configured in supabase/config/config.kt."
            return
        }
        clearAuthFeedback()
        _authActionBusy.value = true
        vmScope.launch {
            when (val res = backendSyncCoordinator.client.sendPasswordReset(email)) {
                is BackendResult.Success -> _authActionMessage.value = "Password reset link sent to ${email.trim()}."
                is BackendResult.Error -> _authActionError.value = res.message
            }
            _authActionBusy.value = false
        }
    }

    fun resendHeavenVerification(email: String) {
        if (email.isBlank() || !email.contains("@")) {
            _authActionError.value = "Enter your account email first."
            return
        }
        if (!SupabaseConfig.current().isConfigured) {
            _authActionError.value = "Supabase credentials not configured in supabase/config/config.kt."
            return
        }
        clearAuthFeedback()
        _authActionBusy.value = true
        vmScope.launch {
            when (val res = backendSyncCoordinator.client.resendVerificationEmail(email)) {
                is BackendResult.Success -> _authActionMessage.value = "Verification email resent to ${email.trim()}."
                is BackendResult.Error -> _authActionError.value = res.message
            }
            _authActionBusy.value = false
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        if (_authActionBusy.value) return
        if (!SupabaseConfig.current().isConfigured) {
            _authActionError.value = "Supabase URL & Anon Key must be configured in supabase/config/config.kt first."
            return
        }
        clearAuthFeedback()
        _authActionBusy.value = true
        vmScope.launch {
            when (val cred = GoogleCredentialHelper.requestGoogleIdToken(activityContext)) {
                is GoogleSignInCredentialResult.Success -> {
                    when (val res = backendSyncCoordinator.client.signInWithGoogleIdToken(cred.idToken, cred.rawNonce)) {
                        is BackendResult.Success -> {
                            val name = cred.displayName?.filter { it.isLetterOrDigit() }?.take(16)
                                ?.takeIf { it.length >= 3 }
                                ?: cred.email?.substringBefore("@")?.filter { it.isLetterOrDigit() }?.take(16)
                                ?: "DragonHero"
                            completeCloudSignIn(AuthProvider.GOOGLE, fallbackName = name)
                        }
                        is BackendResult.Error -> _authActionError.value = res.message
                    }
                }
                is GoogleSignInCredentialResult.NotConfigured -> _authActionError.value = cred.message
                is GoogleSignInCredentialResult.Cancelled -> _authActionMessage.value = cred.reason
                is GoogleSignInCredentialResult.Failed -> _authActionError.value = cred.message
            }
            _authActionBusy.value = false
        }
    }

    private suspend fun completeCloudSignIn(
        provider: AuthProvider,
        fallbackName: String,
        age: Int = 18
    ) {
        val seedAccount = LocalPlayerAccount(
            playerId = _guestAccount.value.playerId.ifBlank { GuestAccountValidator.generateStablePlayerId() },
            username = fallbackName.filter { it.isLetterOrDigit() }.ifBlank { "DragonHero" }.take(16),
            age = age.coerceIn(GuestAccountValidator.MIN_AGE, GuestAccountValidator.MAX_AGE),
            accountCreated = true,
            authProvider = provider,
            createdAtEpochMillis = System.currentTimeMillis()
        )
        _guestAccount.value = seedAccount
        val bootstrap = backendSyncCoordinator.fetchBootstrap(
            currentBundle = currentBundleSnapshot().copy(account = seedAccount),
            deviceId = seedAccount.playerId,
            appVersion = "1.00.0"
        )
        if (bootstrap is BackendResult.Success) {
            _remoteCatalogSnapshot.value = bootstrap.data.remoteCatalog
            applyLoadedBundle(bootstrap.data.bundle, mergeWithPendingChanges = false)
            playerDataRepository.saveBundleAwait(bootstrap.data.bundle)
        } else {
            playerDataRepository.saveBundleAwait(currentBundleSnapshot())
        }
        _screenMode.value = GameScreenMode.HOME
        triggerUiFeedback()
    }

    fun linkGuestAccountToHeaven(email: String, password: String) {
        if (_authActionBusy.value) return
        if (email.isBlank() || !email.contains("@")) {
            _authActionError.value = "Enter a valid email address."
            return
        }
        if (password.length < 6) {
            _authActionError.value = "Password must be at least 6 characters."
            return
        }
        clearAuthFeedback()
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) {
            _authActionError.value = "Connect Supabase & sign in online to upgrade this Guest account."
            return
        }
        _authActionBusy.value = true
        vmScope.launch {
            when (val res = backendSyncCoordinator.client.linkGuestToHeavenEmail(email, password)) {
                is BackendResult.Success -> {
                    val upgraded = _guestAccount.value.copy(authProvider = AuthProvider.EMAIL)
                    _guestAccount.value = upgraded
                    playerDataRepository.saveBundleAwait(currentBundleSnapshot())
                    _authActionMessage.value = "Account linked to ${email.trim()}! Check your inbox to verify."
                }
                is BackendResult.Error -> _authActionError.value = res.message
            }
            _authActionBusy.value = false
        }
    }

    fun switchOrSignOutAccount() {
        vmScope.launch {
            backendSyncCoordinator.client.signOut()
            playerDataRepository.clearAccountForSwitch()
            hasLoadedInitialProgression = false
            userModifiedProgression = false
            userModifiedProfileStats = false
            userModifiedStarsOrLevels = false
            _guestAccount.value = LocalPlayerAccount()
            _progressionState.value = playerDataRepository.defaultInitialState()
            _profileStats.value = PlayerProfileStats()
            _bestStarsByLevel.value = emptyMap()
            _unlockedLevelIds.value = setOf(LevelRegistry.defaultLevel.config.id)
            _selectedLevelId.value = LevelRegistry.defaultLevel.config.id
            _remoteCatalogSnapshot.value = RemoteServerCatalogSnapshot()
            _royaleLastOutcome.value = null
            _settingsOpen.value = false
            _hudEditorOpen.value = false
            clearAuthFeedback()
            _screenMode.value = GameScreenMode.AUTH_SELECTION
            triggerUiFeedback()
        }
    }

    fun purchaseStoreOffer(offerId: String) {
        val offer = _remoteCatalogSnapshot.value.storeOffers.firstOrNull { it.id == offerId } ?: return
        val prog = _progressionState.value
        if (offer.itemId in prog.ownedItemIds) {
            equipInventoryItem(offer.itemId)
            _liveOpsFeedback.value = "${offer.title} equipped!"
            return
        }

        val hasBalance = if (offer.currencyId == "gems") {
            prog.wallet.gems >= offer.price
        } else {
            prog.wallet.coins >= offer.price
        }
        if (!hasBalance) {
            _liveOpsFeedback.value = "Not enough ${offer.currencyId} (${offer.price} needed)."
            return
        }

        if (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn) {
            vmScope.launch {
                when (val res = backendSyncCoordinator.purchaseStoreOffer(offerId)) {
                    is BackendResult.Success -> {
                        applyServerMutationEnvelope(res.data)
                        updateProgression { state ->
                            state.copy(ownedItemIds = state.ownedItemIds + offer.itemId)
                        }
                        _liveOpsFeedback.value = "Purchased ${offer.title}!"
                        soundPlayer.play(SoundCue.COIN)
                    }
                    is BackendResult.Error -> _liveOpsFeedback.value = res.message
                }
            }
            return
        }

        updateProgression { state ->
            val nextWallet = if (offer.currencyId == "gems") {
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
        val snap = _remoteCatalogSnapshot.value
        val cfg = snap.royaleConfig
        val count = if (spinCount >= cfg.multiSpinCount) cfg.multiSpinCount else 1
        val cost = if (count > 1) cfg.multiSpinCost else cfg.singleSpinCost
        val prog = _progressionState.value
        val hasBalance = if (cfg.currencyId == "gems") prog.wallet.gems >= cost else prog.wallet.coins >= cost
        if (!hasBalance) {
            _liveOpsFeedback.value = "Need $cost ${cfg.currencyId} for ${count}x spin."
            return
        }

        if (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn) {
            vmScope.launch {
                when (val res = backendSyncCoordinator.performRoyaleSpin(cfg.id, count)) {
                    is BackendResult.Success -> {
                        val w = res.data.optJSONObject("wallet")
                        val newCoins = w?.optInt("coins", prog.wallet.coins) ?: prog.wallet.coins
                        val newGems = w?.optInt("gems", prog.wallet.gems) ?: prog.wallet.gems
                        val pityAfter = res.data.optInt("pity_after", 0)
                        val arr = res.data.optJSONArray("results")
                        val wonItems = mutableSetOf<String>()
                        val parsedResults = buildList {
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val r = arr.optJSONObject(i) ?: continue
                                    val itemId = r.optString("item_id").takeIf { it.isNotBlank() && it != "null" }
                                    if (itemId != null && r.optString("reward_type") == "ITEM") {
                                        wonItems += itemId
                                    }
                                    add(
                                        RoyalePrizeModel(
                                            rewardType = r.optString("reward_type", "COINS"),
                                            itemId = itemId,
                                            rewardAmount = r.optInt("reward_amount", 1),
                                            rarity = r.optString("rarity", "COMMON"),
                                            isGrandPrize = r.optBoolean("is_grand_prize", false)
                                        )
                                    )
                                }
                            }
                        }
                        updateProgression { state ->
                            state.copy(
                                wallet = state.wallet.copy(coins = newCoins, gems = newGems),
                                ownedItemIds = state.ownedItemIds + wonItems
                            )
                        }
                        _royalePityCount.value = pityAfter
                        _royaleLastOutcome.value = RoyaleSpinOutcome(
                            results = parsedResults,
                            pityAfter = pityAfter,
                            pityThreshold = cfg.pityThreshold,
                            newCoins = newCoins,
                            newGems = newGems
                        )
                        soundPlayer.play(SoundCue.VICTORY)
                    }
                    is BackendResult.Error -> _liveOpsFeedback.value = res.message
                }
            }
            return
        }

        // Local deterministic/random fallback when offline
        val pool = snap.royalePool
        var pity = _royalePityCount.value
        var coins = prog.wallet.coins - if (cfg.currencyId == "coins") cost else 0
        var gems = prog.wallet.gems - if (cfg.currencyId == "gems") cost else 0
        val owned = prog.ownedItemIds.toMutableSet()
        var xpEarned = 0
        val results = mutableListOf<RoyalePrizeModel>()

        repeat(count) {
            pity++
            val prize = if (pity >= cfg.pityThreshold) {
                pity = 0
                pool.firstOrNull { it.isGrandPrize } ?: pool.first()
            } else {
                val roll = Random.nextInt(100)
                when {
                    roll < 6 -> pool.firstOrNull { it.isGrandPrize } ?: pool.first()
                    roll < 20 -> pool.getOrElse(1) { pool.first() }
                    roll < 45 -> pool.getOrElse(2) { pool.last() }
                    roll < 72 -> pool.getOrElse(3) { pool.last() }
                    else -> pool.last()
                }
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

        if (xpEarned > 0) grantLocalAccountXp(xpEarned)
        updateProgression { state ->
            state.copy(
                wallet = state.wallet.copy(coins = coins.coerceAtLeast(0), gems = gems.coerceAtLeast(0)),
                ownedItemIds = owned
            )
        }
        _royalePityCount.value = pity
        _royaleLastOutcome.value = RoyaleSpinOutcome(
            results = results,
            pityAfter = pity,
            pityThreshold = cfg.pityThreshold,
            newCoins = coins.coerceAtLeast(0),
            newGems = gems.coerceAtLeast(0)
        )
        soundPlayer.play(SoundCue.VICTORY)
        haptics.trigger(VibrationEventId.REWARD_COLLECTED, _settings.value.vibration)
    }

    fun claimDragonPassTier(tierNumber: Int, track: String) {
        val snap = _remoteCatalogSnapshot.value
        val pass = snap.dragonPass
        val season = pass.season ?: return
        val key = "$tierNumber:$track"
        if (key in pass.claimedKeys) return
        if (pass.currentTier < tierNumber) {
            _liveOpsFeedback.value = "Reach Pass Tier $tierNumber first!"
            return
        }
        if (track == "PREMIUM" && !pass.hasPremium) {
            _liveOpsFeedback.value = "Unlock Premium Dragon Pass first!"
            return
        }
        val tier = pass.tiers.firstOrNull { it.tierNumber == tierNumber && it.track == track } ?: return

        if (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn) {
            vmScope.launch {
                when (val res = backendSyncCoordinator.claimPassTier(season.id, tierNumber, track)) {
                    is BackendResult.Success -> {
                        applyServerMutationEnvelope(res.data)
                        val extraItem = tier.itemId
                        if (tier.rewardType == "ITEM" && extraItem != null) {
                            updateProgression { it.copy(ownedItemIds = it.ownedItemIds + extraItem) }
                        }
                        _remoteCatalogSnapshot.value = _remoteCatalogSnapshot.value.copy(
                            dragonPass = _remoteCatalogSnapshot.value.dragonPass.copy(
                                claimedKeys = _remoteCatalogSnapshot.value.dragonPass.claimedKeys + key
                            )
                        )
                        _liveOpsFeedback.value = "Claimed ${tier.rewardLabel}!"
                        soundPlayer.play(SoundCue.COIN)
                    }
                    is BackendResult.Error -> _liveOpsFeedback.value = res.message
                }
            }
            return
        }

        when (tier.rewardType) {
            "COINS" -> updateProgression { it.copy(wallet = it.wallet.copy(coins = it.wallet.coins + tier.rewardAmount)) }
            "GEMS" -> updateProgression { it.copy(wallet = it.wallet.copy(gems = it.wallet.gems + tier.rewardAmount)) }
            "XP" -> grantLocalAccountXp(tier.rewardAmount)
            "ITEM" -> tier.itemId?.let { id -> updateProgression { it.copy(ownedItemIds = it.ownedItemIds + id) } }
        }
        _remoteCatalogSnapshot.value = snap.copy(
            dragonPass = pass.copy(claimedKeys = pass.claimedKeys + key)
        )
        _liveOpsFeedback.value = "Claimed ${tier.rewardLabel}!"
        soundPlayer.play(SoundCue.COIN)
    }

    fun unlockDragonPassPremium() {
        val snap = _remoteCatalogSnapshot.value
        val pass = snap.dragonPass
        val season = pass.season ?: return
        if (pass.hasPremium) return
        if (_progressionState.value.wallet.gems < season.premiumPriceGems) {
            _liveOpsFeedback.value = "Need ${season.premiumPriceGems} gems to unlock Premium Pass."
            return
        }

        if (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn) {
            vmScope.launch {
                when (val res = backendSyncCoordinator.unlockPremiumPass(season.id)) {
                    is BackendResult.Success -> {
                        applyServerMutationEnvelope(res.data)
                        _remoteCatalogSnapshot.value = _remoteCatalogSnapshot.value.copy(
                            dragonPass = _remoteCatalogSnapshot.value.dragonPass.copy(hasPremium = true)
                        )
                        _liveOpsFeedback.value = "Dragon Pass Premium unlocked!"
                        soundPlayer.play(SoundCue.VICTORY)
                    }
                    is BackendResult.Error -> _liveOpsFeedback.value = res.message
                }
            }
            return
        }

        updateProgression { it.copy(wallet = it.wallet.copy(gems = (it.wallet.gems - season.premiumPriceGems).coerceAtLeast(0))) }
        _remoteCatalogSnapshot.value = snap.copy(dragonPass = pass.copy(hasPremium = true))
        _liveOpsFeedback.value = "Dragon Pass Premium unlocked!"
        soundPlayer.play(SoundCue.VICTORY)
    }

    fun effectiveAchievements(): List<com.dragonking.android.backend.AchievementViewModel> {
        val server = _remoteCatalogSnapshot.value.achievements
        if (server.isNotEmpty()) return server
        val stats = _profileStats.value
        val clears = _bestStarsByLevel.value.values.count { it > 0 }
        val totalStars = _bestStarsByLevel.value.values.sum()
        val vorakCleared = (_bestStarsByLevel.value["level-4"] ?: 0) > 0
        val crucibleCleared = (_bestStarsByLevel.value["level-5"] ?: 0) > 0
        return listOf(
            com.dragonking.android.backend.AchievementViewModel(
                id = "ach_first_flight",
                title = "First Flight",
                description = "Complete your first campaign stage.",
                category = "PROGRESSION",
                targetValue = 1,
                progressValue = clears.coerceAtMost(1),
                rewardCoins = 100,
                rewardGems = 5,
                rewardXp = 50,
                unlocked = clears >= 1,
                rewardClaimed = "ach_first_flight" in _localClaimedAchievements
            ),
            com.dragonking.android.backend.AchievementViewModel(
                id = "ach_vorak_slayer",
                title = "Slayer of VORAK",
                description = "Conquer The Shattered Abyss and defeat VORAK.",
                category = "BOSS",
                targetValue = 1,
                progressValue = if (vorakCleared) 1 else 0,
                rewardCoins = 250,
                rewardGems = 20,
                rewardXp = 120,
                unlocked = vorakCleared,
                rewardClaimed = "ach_vorak_slayer" in _localClaimedAchievements
            ),
            com.dragonking.android.backend.AchievementViewModel(
                id = "ach_crucible_victor",
                title = "Crucible Conqueror",
                description = "Complete Level 5: The Cinderheart Crucible.",
                category = "PROGRESSION",
                targetValue = 1,
                progressValue = if (crucibleCleared) 1 else 0,
                rewardCoins = 350,
                rewardGems = 30,
                rewardXp = 150,
                unlocked = crucibleCleared,
                rewardClaimed = "ach_crucible_victor" in _localClaimedAchievements
            ),
            com.dragonking.android.backend.AchievementViewModel(
                id = "ach_star_collector",
                title = "Star Sovereign",
                description = "Earn 12 total campaign stars across stages.",
                category = "MASTERY",
                targetValue = 12,
                progressValue = totalStars.coerceAtMost(12),
                rewardCoins = 200,
                rewardGems = 15,
                rewardXp = 100,
                unlocked = totalStars >= 12,
                rewardClaimed = "ach_star_collector" in _localClaimedAchievements
            ),
            com.dragonking.android.backend.AchievementViewModel(
                id = "ach_slime_hunter",
                title = "Dragon Fury",
                description = "Defeat 50 enemies across adventure stages.",
                category = "COMBAT",
                targetValue = 50,
                progressValue = stats.totalEnemiesDefeated.coerceAtMost(50),
                rewardCoins = 150,
                rewardGems = 10,
                rewardXp = 80,
                unlocked = stats.totalEnemiesDefeated >= 50,
                rewardClaimed = "ach_slime_hunter" in _localClaimedAchievements
            )
        )
    }

    private val _localClaimedAchievements = mutableSetOf<String>()

    fun claimAchievement(achievementId: String) {
        val item = effectiveAchievements().firstOrNull { it.id == achievementId } ?: return
        if (!item.unlocked || item.rewardClaimed) return

        if (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn) {
            vmScope.launch {
                when (val res = backendSyncCoordinator.claimAchievement(achievementId)) {
                    is BackendResult.Success -> {
                        applyServerMutationEnvelope(res.data)
                        val updated = _remoteCatalogSnapshot.value.achievements.map {
                            if (it.id == achievementId) it.copy(rewardClaimed = true) else it
                        }
                        _remoteCatalogSnapshot.value = _remoteCatalogSnapshot.value.copy(achievements = updated)
                        _liveOpsFeedback.value = "Achievement claimed: +${item.rewardCoins} coins, +${item.rewardGems} gems!"
                        soundPlayer.play(SoundCue.COIN)
                    }
                    is BackendResult.Error -> _liveOpsFeedback.value = res.message
                }
            }
            return
        }

        _localClaimedAchievements += achievementId
        updateProgression { state ->
            state.copy(
                wallet = state.wallet.copy(
                    coins = state.wallet.coins + item.rewardCoins,
                    gems = state.wallet.gems + item.rewardGems
                )
            )
        }
        grantLocalAccountXp(item.rewardXp)
        _liveOpsFeedback.value = "Claimed ${item.title}!"
        soundPlayer.play(SoundCue.COIN)
    }

    fun refreshLeaderboard(leaderboardId: String = "lb_total_xp") {
        val localPlayerTotalXp = PlayerXpCalculator.cumulativeXpToReachLevel(_profileStats.value.accountLevel) +
            _profileStats.value.currentXp
        val localEntry = LeaderboardEntryViewModel(
            rank = 1,
            userId = backendSyncCoordinator.sessionManager.current.userId.ifBlank { "local" },
            playerUid = _profileStats.value.playerId,
            username = _guestAccount.value.username.ifBlank { "DragonHero" },
            score = when (leaderboardId) {
                "lb_level5_speedrun" -> (_bestStarsByLevel.value["level-5"] ?: 0).toLong()
                "lb_total_coins" -> _profileStats.value.totalCoinsCollected.toLong()
                else -> localPlayerTotalXp
            }
        )
        if (!SupabaseConfig.current().isConfigured) {
            _leaderboardEntries.value = listOf(localEntry)
            return
        }
        vmScope.launch {
            when (val res = backendSyncCoordinator.fetchLeaderboard(leaderboardId)) {
                is BackendResult.Success -> {
                    _leaderboardEntries.value = res.data.ifEmpty { listOf(localEntry) }
                }
                is BackendResult.Error -> {
                    _leaderboardEntries.value = listOf(localEntry)
                }
            }
        }
    }

    fun submitSupportTicket(category: String, subject: String, description: String) {
        if (subject.trim().length < 3 || description.trim().length < 8) {
            _authActionError.value = "Please enter a brief subject and description (min 8 characters)."
            return
        }
        clearAuthFeedback()
        _authActionBusy.value = true
        vmScope.launch {
            if (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn) {
                when (val res = backendSyncCoordinator.submitSupportTicket(category, subject.trim(), description.trim())) {
                    is BackendResult.Success -> {
                        _supportTickets.value = listOf(res.data) + _supportTickets.value
                        _authActionMessage.value = "Support ticket #${res.data.id.take(8)} submitted."
                    }
                    is BackendResult.Error -> _authActionError.value = res.message
                }
            } else {
                val localTicket = SupportTicketViewModel(
                    id = "local-${UUID.randomUUID().toString().take(8)}",
                    category = category,
                    subject = subject.trim(),
                    description = description.trim(),
                    status = if (SupabaseConfig.current().isConfigured) "QUEUED" else "LOCAL_DRAFT",
                    createdAt = "Just now",
                    latestReply = null
                )
                if (SupabaseConfig.current().isConfigured) {
                    backendSyncCoordinator.enqueueOperation(
                        "support-tickets",
                        JSONObject()
                            .put("category", category)
                            .put("subject", subject.trim())
                            .put("description", description.trim())
                    )
                    refreshPendingSyncCount()
                }
                _supportTickets.value = listOf(localTicket) + _supportTickets.value
                _authActionMessage.value = "Support ticket recorded (${localTicket.status})."
            }
            _authActionBusy.value = false
        }
    }
}
