package com.dragonking.android.ui

import android.content.Context
import com.dragonking.android.audio.HapticFeedbackManager
import com.dragonking.android.audio.RetroSoundPlayer
import com.dragonking.android.audio.SoundCue
import com.dragonking.android.backend.ActiveMatchRecoveryRecord
import com.dragonking.android.backend.ActiveMatchRecoveryStore
import com.dragonking.android.backend.AuthMetaInfo
import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.AuthoritativeRestoredMatchState
import com.dragonking.android.backend.BackendResult
import com.dragonking.android.backend.BackendSyncCoordinator
import com.dragonking.android.backend.CloudSyncStatus
import com.dragonking.android.backend.ConnectionLostUiState
import com.dragonking.android.backend.ConnectivityChecker
import com.dragonking.android.backend.CoopCampaignState
import com.dragonking.android.backend.CoopCompletionOutcome
import com.dragonking.android.backend.CoopMatchAssignment
import com.dragonking.android.backend.EmailMasker
import com.dragonking.android.backend.FriendsSnapshot
import com.dragonking.android.backend.MatchHeartChangeResult
import com.dragonking.android.backend.MatchLifecycleSnapshot
import com.dragonking.android.backend.MatchParticipantConnectionState
import com.dragonking.android.backend.MatchParticipantLifeState
import com.dragonking.android.backend.MatchParticipantLifecycle
import com.dragonking.android.backend.MatchRoundResult
import com.dragonking.android.backend.PlayerReportReason
import com.dragonking.android.backend.GoogleCredentialHelper
import com.dragonking.android.backend.GoogleSignInCredentialResult
import com.dragonking.android.backend.GoogleUsernamePromptState
import com.dragonking.android.backend.HeavenOtpFlowState
import com.dragonking.android.backend.HeavenOtpStep
import com.dragonking.android.backend.IncomingFriendRequestItem
import com.dragonking.android.backend.LeaderboardEntryViewModel
import com.dragonking.android.backend.NetworkConnectivityMonitor
import com.dragonking.android.backend.OtherPlayerProfileDetails
import com.dragonking.android.backend.OutgoingFriendRequestItem
import com.dragonking.android.backend.PlayerTeamState
import com.dragonking.android.backend.PlayerXpCalculator
import com.dragonking.android.backend.ActivityXpGrantResult
import com.dragonking.android.backend.PvpMatchHistoryEntry
import com.dragonking.android.backend.PvpMatchStatus
import com.dragonking.android.backend.PvpMatchmakingStateSnapshot
import com.dragonking.android.backend.PvpQueueStatus
import com.dragonking.android.backend.RemoteServerCatalogSnapshot
import com.dragonking.android.backend.RoyalePrizeModel
import com.dragonking.android.backend.RoyaleSpinOutcome
import com.dragonking.android.backend.SocialPlayerSummary
import com.dragonking.android.backend.Stage5ModeKind
import com.dragonking.android.backend.Stage5ProgressionConfig
import com.dragonking.android.backend.SupabaseConfig
import com.dragonking.android.backend.SupportTicketViewModel
import com.dragonking.android.backend.TeamVoiceManager
import com.dragonking.android.backend.VoiceAudioRoute
import com.dragonking.android.backend.VoiceAudioRouter
import com.dragonking.android.backend.VoiceConnectionStatus
import com.dragonking.android.backend.VoiceRoomSnapshot
import com.dragonking.android.backend.VoiceTransport
import com.dragonking.android.backend.WorldRequestItem
import com.dragonking.android.backend.WorldRequestsSnapshot
import com.dragonking.android.core.ActivityContributionTracker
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
import com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer
import com.dragonking.android.graphics.CompatibilityEvaluation
import com.dragonking.android.graphics.DeviceCapabilityDetector
import com.dragonking.android.graphics.DeviceCapabilityProfile
import com.dragonking.android.graphics.FramePerformanceMonitor
import com.dragonking.android.graphics.GraphicsBenchmarkRunner
import com.dragonking.android.graphics.GraphicsCompatibilityMatrix
import com.dragonking.android.graphics.PerformanceTelemetrySnapshot
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.network.MultiplayerEndpointConfig
import com.dragonking.android.network.NetworkConnectionManager
import com.dragonking.android.network.NetworkStateSnapshot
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
    CAMPAIGN_LEVEL_SELECT,
    RANDOM_PLAY_ENTRY,
    PROFILE,
    CHARACTERS,
    INVENTORY,
    EVENTS,
    MAIL,
    LEVEL_LOADING,
    PLAYING
}

enum class TeamMode(
    val maxCapacity: Int,
    val label: String
) {
    SOLO(1, "SOLO"),
    DUO(2, "DUO"),
    SQUAD(4, "SQUAD")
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
    private val loadingHooks: LoadingExecutionHooks = DefaultLoadingExecutionHooks,
    backendSyncCoordinatorOverride: BackendSyncCoordinator? = null,
    connectivityCheckerOverride: ConnectivityChecker? = null,
    networkConnectionManagerOverride: NetworkConnectionManager? = null,
    private val strictOnlineMode: Boolean = (appContext != null || backendSyncCoordinatorOverride != null || connectivityCheckerOverride != null),
    activeMatchRecoveryStoreOverride: ActiveMatchRecoveryStore? = null,
    voiceAudioRouterOverride: VoiceAudioRouter? = null,
    voiceTransportOverride: VoiceTransport? = null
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
    val backendSyncCoordinator: BackendSyncCoordinator =
        backendSyncCoordinatorOverride ?: BackendSyncCoordinator(appContext)
    val activeMatchRecoveryStore: ActiveMatchRecoveryStore =
        activeMatchRecoveryStoreOverride ?: ActiveMatchRecoveryStore(appContext)
    val teamVoiceManager: TeamVoiceManager = TeamVoiceManager(
        appContext = appContextOrNull,
        backendSyncCoordinator = backendSyncCoordinator,
        scope = vmScope,
        audioRouter = voiceAudioRouterOverride ?: appContextOrNull?.let { com.dragonking.android.backend.AndroidVoiceAudioRouter(it) },
        transport = voiceTransportOverride ?: appContextOrNull?.let { com.dragonking.android.backend.AndroidWebRtcTransport(it) }
    )
    private val connectivityChecker: ConnectivityChecker =
        connectivityCheckerOverride ?: NetworkConnectivityMonitor(appContext)
    val networkConnectionManager: NetworkConnectionManager =
        networkConnectionManagerOverride ?: NetworkConnectionManager()
    val authSessionState: StateFlow<AuthSessionState> = backendSyncCoordinator.sessionManager.session
    val networkConnected: StateFlow<Boolean> = connectivityChecker.isConnected
    val networkState: StateFlow<NetworkStateSnapshot> = networkConnectionManager.state

    private var startupJob: Job? = null
    private var levelLoadJob: Job? = null
    private var benchmarkJob: Job? = null
    private var settingsSyncJob: Job? = null
    private var otpCooldownJob: Job? = null
    private var heavenOtpJob: Job? = null
    private var heavenOtpSessionToken: Long = 0L
    private var networkObserverJob: Job? = null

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

    private val _teamMode = MutableStateFlow(TeamMode.SOLO)
    val teamMode: StateFlow<TeamMode> = _teamMode.asStateFlow()

    private val _teamPanelExpanded = MutableStateFlow(false)
    val teamPanelExpanded: StateFlow<Boolean> = _teamPanelExpanded.asStateFlow()

    private val _friendsPanelOpen = MutableStateFlow(false)
    val friendsPanelOpen: StateFlow<Boolean> = _friendsPanelOpen.asStateFlow()

    private val _friendsList = MutableStateFlow<List<SocialPlayerSummary>>(emptyList())
    val friendsList: StateFlow<List<SocialPlayerSummary>> = _friendsList.asStateFlow()

    private val _incomingFriendRequests = MutableStateFlow<List<IncomingFriendRequestItem>>(emptyList())
    val incomingFriendRequests: StateFlow<List<IncomingFriendRequestItem>> = _incomingFriendRequests.asStateFlow()

    private val _outgoingFriendRequests = MutableStateFlow<List<OutgoingFriendRequestItem>>(emptyList())
    val outgoingFriendRequests: StateFlow<List<OutgoingFriendRequestItem>> = _outgoingFriendRequests.asStateFlow()

    private val _socialSearchResults = MutableStateFlow<List<SocialPlayerSummary>>(emptyList())
    val socialSearchResults: StateFlow<List<SocialPlayerSummary>> = _socialSearchResults.asStateFlow()

    private val _socialSearchQuery = MutableStateFlow("")
    val socialSearchQuery: StateFlow<String> = _socialSearchQuery.asStateFlow()

    private val _socialBusy = MutableStateFlow(false)
    val socialBusy: StateFlow<Boolean> = _socialBusy.asStateFlow()

    private val _socialFeedbackMessage = MutableStateFlow<String?>(null)
    val socialFeedbackMessage: StateFlow<String?> = _socialFeedbackMessage.asStateFlow()

    private val _inspectedPlayerProfile = MutableStateFlow<OtherPlayerProfileDetails?>(null)
    val inspectedPlayerProfile: StateFlow<OtherPlayerProfileDetails?> = _inspectedPlayerProfile.asStateFlow()

    private val _inspectedPlayerBusy = MutableStateFlow(false)
    val inspectedPlayerBusy: StateFlow<Boolean> = _inspectedPlayerBusy.asStateFlow()

    private val _worldRequestsPanelOpen = MutableStateFlow(false)
    val worldRequestsPanelOpen: StateFlow<Boolean> = _worldRequestsPanelOpen.asStateFlow()

    private val _worldRequests = MutableStateFlow<List<WorldRequestItem>>(emptyList())
    val worldRequests: StateFlow<List<WorldRequestItem>> = _worldRequests.asStateFlow()

    private val _teamState = MutableStateFlow(PlayerTeamState())
    val teamState: StateFlow<PlayerTeamState> = _teamState.asStateFlow()

    private val _worldRequestsBusy = MutableStateFlow(false)
    val worldRequestsBusy: StateFlow<Boolean> = _worldRequestsBusy.asStateFlow()

    private val _worldRequestFeedback = MutableStateFlow<String?>(null)
    val worldRequestFeedback: StateFlow<String?> = _worldRequestFeedback.asStateFlow()

    private val _worldRequestTtlSeconds = MutableStateFlow(300)
    val worldRequestTtlSeconds: StateFlow<Int> = _worldRequestTtlSeconds.asStateFlow()

    private val _coopCampaignState = MutableStateFlow(CoopCampaignState())
    val coopCampaignState: StateFlow<CoopCampaignState> = _coopCampaignState.asStateFlow()

    private val _coopMatchFeedback = MutableStateFlow<String?>(null)
    val coopMatchFeedback: StateFlow<String?> = _coopMatchFeedback.asStateFlow()

    private val _coopMatchBusy = MutableStateFlow(false)
    val coopMatchBusy: StateFlow<Boolean> = _coopMatchBusy.asStateFlow()

    private val _coopLastOutcome = MutableStateFlow<CoopCompletionOutcome?>(null)
    val coopLastOutcome: StateFlow<CoopCompletionOutcome?> = _coopLastOutcome.asStateFlow()

    // Stage 4 Batch A: Match Lifecycle, Personal Pause, Leave Match & Auto Reconnect
    private val _isMultiplayerMatchActive = MutableStateFlow(false)
    val isMultiplayerMatchActive: StateFlow<Boolean> = _isMultiplayerMatchActive.asStateFlow()

    private val _leaveMatchDialogVisible = MutableStateFlow(false)
    val leaveMatchDialogVisible: StateFlow<Boolean> = _leaveMatchDialogVisible.asStateFlow()

    private val _leaveMatchBusy = MutableStateFlow(false)
    val leaveMatchBusy: StateFlow<Boolean> = _leaveMatchBusy.asStateFlow()

    private val _disconnectProtectionActive = MutableStateFlow(false)
    val disconnectProtectionActive: StateFlow<Boolean> = _disconnectProtectionActive.asStateFlow()

    private val _disconnectProtectionUntilIso = MutableStateFlow<String?>(null)
    val disconnectProtectionUntilIso: StateFlow<String?> = _disconnectProtectionUntilIso.asStateFlow()

    private val _autoReconnectBusy = MutableStateFlow(false)
    val autoReconnectBusy: StateFlow<Boolean> = _autoReconnectBusy.asStateFlow()

    private val _matchLifecycleState = MutableStateFlow<MatchLifecycleSnapshot?>(null)
    val matchLifecycleState: StateFlow<MatchLifecycleSnapshot?> = _matchLifecycleState.asStateFlow()

    private val _multiplayerClientTick = MutableStateFlow(0L)
    val multiplayerClientTick: StateFlow<Long> = _multiplayerClientTick.asStateFlow()

    // Stage 4 Batch B: Elimination, Spectator & Reporting
    private val _isSpectating = MutableStateFlow(false)
    val isSpectating: StateFlow<Boolean> = _isSpectating.asStateFlow()

    private val _spectatingTargetUserId = MutableStateFlow<String?>(null)
    val spectatingTargetUserId: StateFlow<String?> = _spectatingTargetUserId.asStateFlow()

    private val _roundResult = MutableStateFlow<MatchRoundResult?>(null)
    val roundResult: StateFlow<MatchRoundResult?> = _roundResult.asStateFlow()

    private val _spectatorReportDialogOpen = MutableStateFlow(false)
    val spectatorReportDialogOpen: StateFlow<Boolean> = _spectatorReportDialogOpen.asStateFlow()

    private val _spectatorFeedbackMessage = MutableStateFlow<String?>(null)
    val spectatorFeedbackMessage: StateFlow<String?> = _spectatorFeedbackMessage.asStateFlow()

    private val _spectatorLikeBusy = MutableStateFlow(false)
    val spectatorLikeBusy: StateFlow<Boolean> = _spectatorLikeBusy.asStateFlow()

    private val _spectatorReportBusy = MutableStateFlow(false)
    val spectatorReportBusy: StateFlow<Boolean> = _spectatorReportBusy.asStateFlow()

    private val _likedInCurrentMatchUserIds = MutableStateFlow<Set<String>>(emptySet())
    val likedInCurrentMatchUserIds: StateFlow<Set<String>> = _likedInCurrentMatchUserIds.asStateFlow()

    private val _reportedInCurrentMatchUserIds = MutableStateFlow<Set<String>>(emptySet())
    val reportedInCurrentMatchUserIds: StateFlow<Set<String>> = _reportedInCurrentMatchUserIds.asStateFlow()

    // Stage 4 Batch C: Team-Only WebRTC Voice Chat
    private val _voicePreferredMicEnabled = MutableStateFlow(false)
    val voicePreferredMicEnabled: StateFlow<Boolean> = _voicePreferredMicEnabled.asStateFlow()

    private val _voiceTeamAudioPanelOpen = MutableStateFlow(false)
    val voiceTeamAudioPanelOpen: StateFlow<Boolean> = _voiceTeamAudioPanelOpen.asStateFlow()

    private val _voicePermissionFeedback = MutableStateFlow<String?>(null)
    val voicePermissionFeedback: StateFlow<String?> = _voicePermissionFeedback.asStateFlow()

    val voiceRoomSnapshot: StateFlow<VoiceRoomSnapshot?> = teamVoiceManager.roomSnapshot
    val voiceConnectionStatus: StateFlow<VoiceConnectionStatus> = teamVoiceManager.connectionStatus
    val voiceAudioRoute: StateFlow<VoiceAudioRoute> = teamVoiceManager.audioRoute
    val voiceSpeakingUserIds: StateFlow<Set<String>> = teamVoiceManager.activeSpeakingUserIds
    val voiceErrorMessage: StateFlow<String?> = teamVoiceManager.voiceErrorMessage

    // Stage 5: PvP Matchmaking, Activity XP & Anti-AFK (Features 40-47)
    val activityTracker = ActivityContributionTracker()
    private val _stage5Config = MutableStateFlow(Stage5ProgressionConfig())
    private val _afkWarningActive = MutableStateFlow(false)
    val afkWarningActive: StateFlow<Boolean> = _afkWarningActive.asStateFlow()

    private val _afkCountdownSeconds = MutableStateFlow(0)
    val afkCountdownSeconds: StateFlow<Int> = _afkCountdownSeconds.asStateFlow()

    private val _lastActivityXpResult = MutableStateFlow<ActivityXpGrantResult?>(null)
    val lastActivityXpResult: StateFlow<ActivityXpGrantResult?> = _lastActivityXpResult.asStateFlow()

    private val _pvpState = MutableStateFlow(PvpMatchmakingStateSnapshot())
    val pvpState: StateFlow<PvpMatchmakingStateSnapshot> = _pvpState.asStateFlow()

    private val _pvpBusy = MutableStateFlow(false)
    val pvpBusy: StateFlow<Boolean> = _pvpBusy.asStateFlow()

    private val _pvpFeedback = MutableStateFlow<String?>(null)
    val pvpFeedback: StateFlow<String?> = _pvpFeedback.asStateFlow()

    private val _pvpMatchHistory = MutableStateFlow<List<PvpMatchHistoryEntry>>(emptyList())
    val pvpMatchHistory: StateFlow<List<PvpMatchHistoryEntry>> = _pvpMatchHistory.asStateFlow()

    private val _pvpResultsOverlayOpen = MutableStateFlow(false)
    val pvpResultsOverlayOpen: StateFlow<Boolean> = _pvpResultsOverlayOpen.asStateFlow()

    private val _pvpHistorySheetOpen = MutableStateFlow(false)
    val pvpHistorySheetOpen: StateFlow<Boolean> = _pvpHistorySheetOpen.asStateFlow()

    private var pvpPollingJob: Job? = null
    private var activitySyncAccumSeconds: Float = 0f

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

    private val _heavenOtpState = MutableStateFlow(HeavenOtpFlowState())
    val heavenOtpState: StateFlow<HeavenOtpFlowState> = _heavenOtpState.asStateFlow()

    private val _googleUsernamePrompt = MutableStateFlow(GoogleUsernamePromptState())
    val googleUsernamePrompt: StateFlow<GoogleUsernamePromptState> = _googleUsernamePrompt.asStateFlow()

    private val _connectionLostState = MutableStateFlow<ConnectionLostUiState?>(null)
    val connectionLostState: StateFlow<ConnectionLostUiState?> = _connectionLostState.asStateFlow()

    private val _authMetaInfo = MutableStateFlow(AuthMetaInfo())
    val authMetaInfo: StateFlow<AuthMetaInfo> = _authMetaInfo.asStateFlow()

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
        if (strictOnlineMode) {
            connectivityChecker.startMonitoring()
            networkObserverJob = vmScope.launch {
                var wasConnected = connectivityChecker.isNetworkAvailableNow()
                connectivityChecker.isConnected.collect { connected ->
                    networkConnectionManager.onDeviceConnectivityChanged(connected)
                    if (!connected && (isActiveAuthenticatedScreen(_screenMode.value) || _isMultiplayerMatchActive.value)) {
                        handleRuntimeDisconnect()
                    } else if (connected && !wasConnected) {
                        val rec = activeMatchRecoveryStore.load()
                        if (rec != null && !rec.explicitLeft &&
                            (_disconnectProtectionActive.value || _connectionLostState.value != null || _isMultiplayerMatchActive.value)
                        ) {
                            attemptAutoReconnectIfEligible()
                        }
                    }
                    wasConnected = connected
                }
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
        mergeWithPendingChanges: Boolean,
        overwriteAccountFromServer: Boolean = false
    ) {
        if (!mergeWithPendingChanges) {
            _progressionState.value = loaded.progression
            _profileStats.value = loaded.profileStats
            _bestStarsByLevel.value = loaded.bestStarsByLevel
            _unlockedLevelIds.value = loaded.unlockedLevelIds
            if (overwriteAccountFromServer || !_guestAccount.value.hasValidAccount) {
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
        val multiplayerActive = _isMultiplayerMatchActive.value
        val personalOverlayBlocking = _isPaused.value ||
            _settingsOpen.value ||
            _hudEditorOpen.value ||
            _leaveMatchDialogVisible.value ||
            _voiceTeamAudioPanelOpen.value
        if (!multiplayerActive && personalOverlayBlocking) {
            return
        }

        val currentSettings = _settings.value
        val prevRunTime = engine.runTimeSeconds
        val rawInput = inputController.consumeFrameInput()
        // Feature 23 & 32: Personal pause / modal overlay / spectator state disables local gameplay controls,
        // while keeping the authoritative multiplayer world and character running and vulnerable.
        val input = if (personalOverlayBlocking || _isSpectating.value) {
            InputState()
        } else {
            rawInput
        }
        if (multiplayerActive) {
            _multiplayerClientTick.value = _multiplayerClientTick.value + 1L
        }

        val hasActiveInput = input.moveLeft || input.moveRight || input.jumpHeld || input.jumpJustPressed ||
            input.fireHeld || input.fireJustPressed || input.abilityHeldMask != 0 || input.abilityJustPressedMask != 0
        val dominantInputTag = when {
            input.jumpJustPressed || input.jumpHeld -> "JUMP"
            input.fireJustPressed || input.fireHeld -> "FIRE"
            input.abilityJustPressedMask != 0 -> "AB_${input.abilityJustPressedMask}"
            input.abilityHeldMask != 0 -> "ABH_${input.abilityHeldMask}"
            input.moveLeft -> "LEFT"
            input.moveRight -> "RIGHT"
            else -> null
        }

        val holdToJump = currentSettings.controls.jumpInputMode == JumpInputMode.HOLD
        if (multiplayerActive && _isSpectating.value && _roundResult.value == null) {
            syncSpectatorTargetTracking(deltaSeconds)
        }
        engine.stepFrame(
            rawDeltaSeconds = deltaSeconds,
            input = input,
            virtualWidth = renderer.virtualWidth,
            virtualHeight = renderer.virtualHeight,
            holdToJump = holdToJump
        )

        activityTracker.recordFrameStep(
            dtSeconds = deltaSeconds,
            playerX = engine.dragonX,
            isPaused = personalOverlayBlocking,
            isSpectating = _isSpectating.value || engine.isSpectatingMode,
            hasMovementOrActionInput = hasActiveInput,
            inputKindTag = dominantInputTag
        )
        if (_afkWarningActive.value != activityTracker.afkWarningActive) {
            _afkWarningActive.value = activityTracker.afkWarningActive
        }
        if (_afkCountdownSeconds.value != activityTracker.afkWarningRemainingSeconds) {
            _afkCountdownSeconds.value = activityTracker.afkWarningRemainingSeconds
        }

        stepEvents.clear()
        engine.drainEvents(stepEvents)
        for (i in stepEvents.indices) {
            activityTracker.recordGameplayEvent(stepEvents[i])
        }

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
                    if (multiplayerActive) {
                        onMultiplayerLocalHeartLost(isEliminationHit = false)
                    }
                }
                is GameplayEvent.PlayerDefeated -> {
                    hadDefeat = true
                    runHadDeath = true
                    clearHeldInputs()
                    soundPlayer.play(SoundCue.DEATH)
                    haptics.trigger(VibrationEventId.CHARACTER_DEATH, vib)
                    if (multiplayerActive) {
                        onMultiplayerLocalHeartLost(isEliminationHit = true)
                    }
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

        if (dtPlay > 0f && activityTracker.hasPendingContributionData()) {
            activitySyncAccumSeconds += dtPlay
            if (activitySyncAccumSeconds >= 15f) {
                activitySyncAccumSeconds = 0f
                submitCurrentActivityContributionAsync()
            }
        }
        if (hadDefeat) {
            submitCurrentActivityContributionAsync()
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
            val activeCoopMatch = _coopCampaignState.value.activeMatch
            val useRemoteServerXp = SupabaseConfig.current().isConfigured &&
                backendSyncCoordinator.sessionManager.current.isSignedIn
            val useRemoteCoopCompletion = activeCoopMatch != null && strictOnlineMode && useRemoteServerXp
            val eligibleForProgressionUpdate = !useRemoteCoopCompletion

            if (cleared.stars > prevBest && (!useRemoteCoopCompletion || (activeCoopMatch?.mySnapshot?.eligibleForUnlock == true))) {
                _bestStarsByLevel.value = currentMap + (levelId to max(prevBest, cleared.stars))
            }
            if (eligibleForProgressionUpdate && nextLevelId != null && nextLevelId !in _unlockedLevelIds.value) {
                _unlockedLevelIds.value = _unlockedLevelIds.value + nextLevelId
            }
            // Server-authoritative XP (Feature 40 & 41): never grant client-side XP when server backend is active
            if (useRemoteServerXp) {
                submitCurrentActivityContributionAsync()
            } else if (!strictOnlineMode) {
                val stageXp = PlayerXpCalculator.computeStageClearXp(
                    firstClear = firstClear,
                    starsEarned = cleared.stars,
                    bossDefeated = (levelId == "level-4" || levelId == "level-5"),
                    coinsCollected = cleared.coins,
                    serverRules = _remoteCatalogSnapshot.value.xpRules
                )
                grantLocalAccountXp(stageXp)
            }
            grantLocalPassXp(if (firstClear) 75 else 35)
            userModifiedStarsOrLevels = true
            persistCurrentBundle()
            if (useRemoteCoopCompletion && activeCoopMatch != null) {
                dispatchCoopMatchCompletionSync(
                    matchId = activeCoopMatch.matchId,
                    starsEarned = cleared.stars,
                    heartsRemaining = latest.hp,
                    coinsCollected = cleared.coins,
                    enemiesDefeated = engine.enemiesDefeated,
                    bossDefeated = (levelId == "level-4" || levelId == "level-5"),
                    cratesBurned = engine.cratesBurned,
                    braziersLit = engine.braziersLit,
                    runDurationSeconds = cleared.elapsedSeconds.toInt().coerceAtLeast(5)
                )
            } else {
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
    }

    fun onAppResume() {
        appInForeground = true
        applyRuntimeSettings(_settings.value, persist = false)
        networkConnectionManager.onAppForeground()
        if (strictOnlineMode && (isActiveAuthenticatedScreen(_screenMode.value) || _isMultiplayerMatchActive.value)) {
            vmScope.launch {
                val rec = activeMatchRecoveryStore.load()
                if (rec != null && !rec.explicitLeft &&
                    (_isMultiplayerMatchActive.value || _disconnectProtectionActive.value || _connectionLostState.value != null)
                ) {
                    attemptAutoReconnectNow()
                } else {
                    verifyActiveSessionAndConnection(syncOnSuccess = false)
                }
            }
        }
    }

    fun onAppPause() {
        appInForeground = false
        clearHeldInputs()
        soundPlayer.stopMusic()
        networkConnectionManager.onAppBackground()
        if (_isMultiplayerMatchActive.value && !_leaveMatchBusy.value) {
            onUnexpectedDisconnectDetected("App backgrounded")
        }
        if (hasLoadedInitialProgression || userModifiedProgression || userModifiedProfileStats || userModifiedStarsOrLevels) {
            persistCurrentBundle()
        }
    }

    fun onWindowFocusLost() {
        clearHeldInputs()
    }

    fun release() {
        clearHeldInputs()
        onCleanupMatchVoiceSession()
        pvpPollingJob?.cancel()
        connectivityChecker.stopMonitoring()
        networkObserverJob?.cancel()
        otpCooldownJob?.cancel()
        networkConnectionManager.release()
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
        _teamPanelExpanded.value = false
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

    fun openCampaignLevelSelection() {
        clearHeldInputs()
        _isPaused.value = false
        _teamPanelExpanded.value = false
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
        _screenMode.value = GameScreenMode.MODE_SELECT
        triggerUiFeedback()
    }

    fun openRandomPlayEntry() {
        clearHeldInputs()
        _isPaused.value = false
        _teamPanelExpanded.value = false
        _pvpFeedback.value = null
        _screenMode.value = GameScreenMode.RANDOM_PLAY_ENTRY
        triggerUiFeedback()
        refreshPvpMatchmakingState()
        refreshPvpMatchHistory()
    }

    fun closeRandomPlayEntry() {
        _screenMode.value = GameScreenMode.MODE_SELECT
        triggerUiFeedback()
    }

    fun toggleTeamPanel() {
        _teamPanelExpanded.value = !_teamPanelExpanded.value
        triggerUiFeedback()
    }

    fun setTeamPanelExpanded(expanded: Boolean) {
        _teamPanelExpanded.value = expanded
    }

    fun isCurrentPlayerTeamLeader(): Boolean {
        val team = _teamState.value
        if (team.teamId.isNullOrBlank()) return true
        val uid = backendSyncCoordinator.sessionManager.current.userId
        if (uid.isBlank() || team.leaderId.isBlank()) return true
        return team.leaderId == uid
    }

    fun selectTeamMode(mode: TeamMode) {
        val team = _teamState.value
        if (!team.teamId.isNullOrBlank()) {
            if (!isCurrentPlayerTeamLeader()) {
                val msg = "Only the Team Leader can change team mode."
                _worldRequestFeedback.value = msg
                _coopMatchFeedback.value = msg
                return
            }
            if (team.members.size > mode.maxCapacity) {
                val msg = "Team has ${team.members.size} players; cannot switch to ${mode.label} (${mode.maxCapacity} max)."
                _worldRequestFeedback.value = msg
                _coopMatchFeedback.value = msg
                return
            }
        }
        if (_teamMode.value != mode) {
            _teamMode.value = mode
        }
        if (mode == TeamMode.SOLO) {
            _voiceTeamAudioPanelOpen.value = false
            onCleanupMatchVoiceSession()
        } else {
            syncTeamVoiceRoomIfEligible()
        }
        triggerUiFeedback()
        if (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn) {
            vmScope.launch {
                when (val res = backendSyncCoordinator.setTeamModeRemote(mode.name)) {
                    is BackendResult.Success -> applyWorldRequestsSnapshot(res.data)
                    is BackendResult.Error -> {
                        _worldRequestFeedback.value = res.message
                        _coopMatchFeedback.value = res.message
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Stage 1 Batch C: World Requests & Teams (Features 14-18)
    // -------------------------------------------------------------------------

    fun openWorldRequestsPanel() {
        _teamPanelExpanded.value = false
        _friendsPanelOpen.value = false
        _worldRequestsPanelOpen.value = true
        _worldRequestFeedback.value = null
        triggerUiFeedback()
        if (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn) {
            refreshWorldRequests()
        }
    }

    fun closeWorldRequestsPanel() {
        _worldRequestsPanelOpen.value = false
        _worldRequestFeedback.value = null
        triggerUiFeedback()
    }

    fun toggleWorldRequestsPanel() {
        if (_worldRequestsPanelOpen.value) closeWorldRequestsPanel() else openWorldRequestsPanel()
    }

    fun clearWorldRequestFeedback() {
        _worldRequestFeedback.value = null
    }

    fun refreshWorldRequests() {
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) {
            return
        }
        if (strictOnlineMode && !connectivityChecker.isNetworkAvailableNow()) {
            _worldRequestFeedback.value = offlineConnectErrorMessage()
            return
        }
        vmScope.launch {
            _worldRequestsBusy.value = true
            when (val res = backendSyncCoordinator.fetchWorldRequestsAndTeamState()) {
                is BackendResult.Success -> applyWorldRequestsSnapshot(res.data)
                is BackendResult.Error -> _worldRequestFeedback.value = res.message
            }
            _worldRequestsBusy.value = false
        }
    }

    fun createWorldRequest() {
        if (!requireStrictOnlineForGameplayAction("create world request")) return
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return

        // Feature 16: Solo creator automatically switches to Squad before publishing
        if (_teamMode.value == TeamMode.SOLO) {
            _teamMode.value = TeamMode.SQUAD
        }

        vmScope.launch {
            _worldRequestsBusy.value = true
            when (val res = backendSyncCoordinator.createWorldRequest()) {
                is BackendResult.Success -> {
                    applyWorldRequestsSnapshot(res.data)
                    _worldRequestFeedback.value = if (res.data.switchedFromSoloToSquad) {
                        "Switched to SQUAD and published World Request!"
                    } else {
                        "World Request published!"
                    }
                    soundPlayer.play(SoundCue.COIN)
                }
                is BackendResult.Error -> {
                    _worldRequestFeedback.value = res.message
                }
            }
            _worldRequestsBusy.value = false
        }
    }

    fun joinWorldRequestInstant(requestId: String) {
        val cleanId = requestId.trim()
        if (cleanId.isBlank()) return
        if (!requireStrictOnlineForGameplayAction("join world request")) return
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return

        vmScope.launch {
            _worldRequestsBusy.value = true
            when (val res = backendSyncCoordinator.joinWorldRequestInstant(cleanId)) {
                is BackendResult.Success -> {
                    applyWorldRequestsSnapshot(res.data)
                    _worldRequestFeedback.value = "Joined team (${res.data.teamState.teamMode})!"
                    soundPlayer.play(SoundCue.VICTORY)
                }
                is BackendResult.Error -> {
                    _worldRequestFeedback.value = res.message
                    // Refresh feed in case request expired or team filled concurrently
                    when (val refreshRes = backendSyncCoordinator.fetchWorldRequestsAndTeamState()) {
                        is BackendResult.Success -> applyWorldRequestsSnapshot(refreshRes.data)
                        is BackendResult.Error -> Unit
                    }
                }
            }
            _worldRequestsBusy.value = false
        }
    }

    fun cancelWorldRequest() {
        if (!requireStrictOnlineForGameplayAction("cancel world request")) return
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return

        vmScope.launch {
            _worldRequestsBusy.value = true
            when (val res = backendSyncCoordinator.cancelWorldRequest()) {
                is BackendResult.Success -> {
                    applyWorldRequestsSnapshot(res.data)
                    _worldRequestFeedback.value = "World Request cancelled."
                    soundPlayer.play(SoundCue.UI_CLICK)
                }
                is BackendResult.Error -> _worldRequestFeedback.value = res.message
            }
            _worldRequestsBusy.value = false
        }
    }

    fun leaveTeam() {
        if (!requireStrictOnlineForGameplayAction("leave team")) return
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return

        vmScope.launch {
            _worldRequestsBusy.value = true
            when (val res = backendSyncCoordinator.leaveTeam()) {
                is BackendResult.Success -> {
                    applyWorldRequestsSnapshot(res.data)
                    _teamMode.value = TeamMode.SOLO
                    onCleanupMatchVoiceSession()
                    _worldRequestFeedback.value = "Left team."
                    soundPlayer.play(SoundCue.UI_CLICK)
                }
                is BackendResult.Error -> _worldRequestFeedback.value = res.message
            }
            _worldRequestsBusy.value = false
        }
    }

    private fun applyWorldRequestsSnapshot(snapshot: WorldRequestsSnapshot) {
        _teamState.value = snapshot.teamState
        _worldRequests.value = snapshot.worldRequests
        _worldRequestTtlSeconds.value = snapshot.ttlSeconds
        val mappedMode = when (snapshot.teamState.teamMode.uppercase()) {
            "DUO" -> TeamMode.DUO
            "SQUAD" -> TeamMode.SQUAD
            else -> TeamMode.SOLO
        }
        _teamMode.value = mappedMode

        val existingCoop = _coopCampaignState.value
        val nextSelectedId = if (!snapshot.teamState.teamId.isNullOrBlank()) {
            snapshot.teamState.selectedLevelId
        } else {
            _selectedLevelId.value
        }
        _coopCampaignState.value = existingCoop.copy(
            teamState = snapshot.teamState,
            selectedLevelId = nextSelectedId,
            leaderId = snapshot.teamState.leaderId.ifBlank { existingCoop.leaderId }
        )
        // Non-leaders reflect leader's selected stage without unlocking it individually
        if (!snapshot.teamState.teamId.isNullOrBlank() &&
            snapshot.teamState.members.size > 1 &&
            LevelRegistry.all.any { it.config.id == snapshot.teamState.selectedLevelId }
        ) {
            _selectedLevelId.value = snapshot.teamState.selectedLevelId
        }
        if (mappedMode == TeamMode.SOLO || snapshot.teamState.teamId.isNullOrBlank()) {
            if (!_isMultiplayerMatchActive.value) {
                onCleanupMatchVoiceSession()
            }
        } else {
            syncTeamVoiceRoomIfEligible()
        }
    }

    // -------------------------------------------------------------------------
    // Stage 3: Campaign Co-op System (Features 20-22)
    // -------------------------------------------------------------------------

    fun clearCoopMatchFeedback() {
        _coopMatchFeedback.value = null
    }

    fun clearCoopLastOutcome() {
        _coopLastOutcome.value = null
    }

    private fun applyCoopCampaignState(state: CoopCampaignState) {
        _coopCampaignState.value = state
        _teamState.value = state.teamState
        _teamMode.value = when (state.teamState.teamMode.uppercase()) {
            "DUO" -> TeamMode.DUO
            "SQUAD" -> TeamMode.SQUAD
            else -> TeamMode.SOLO
        }
        val activeOrTeamLevel = state.activeMatch?.levelId ?: state.selectedLevelId
        if (!state.teamState.teamId.isNullOrBlank() &&
            LevelRegistry.all.any { it.config.id == activeOrTeamLevel }
        ) {
            _selectedLevelId.value = activeOrTeamLevel
        }
    }

    fun refreshCoopCampaignState() {
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) {
            return
        }
        vmScope.launch {
            when (val res = backendSyncCoordinator.fetchCoopCampaignState()) {
                is BackendResult.Success -> applyCoopCampaignState(res.data)
                is BackendResult.Error -> _coopMatchFeedback.value = res.message
            }
        }
    }

    fun startAuthoritativeCoopMatch(
        disconnectedUserIds: List<String> = emptyList(),
        autoReadyMemberIds: List<String> = emptyList()
    ) {
        if (!requireStrictOnlineForGameplayAction("start campaign match")) return
        if (!isCurrentPlayerTeamLeader()) {
            _coopMatchFeedback.value = "Only the Team Leader can start the campaign match."
            return
        }
        if (_coopCampaignState.value.activeMatch?.status in listOf("PREPARING", "ACTIVE")) {
            _coopMatchFeedback.value = "You already have an active campaign match assignment."
            return
        }

        vmScope.launch {
            _coopMatchBusy.value = true
            _coopMatchFeedback.value = null
            when (val prep = backendSyncCoordinator.prepareCoopCampaignMatch(
                levelId = _selectedLevelId.value,
                disconnectedUserIds = disconnectedUserIds,
                autoReadyMemberIds = autoReadyMemberIds
            )) {
                is BackendResult.Error -> {
                    _coopMatchFeedback.value = prep.message
                }
                is BackendResult.Success -> {
                    val preparedState = prep.data
                    applyCoopCampaignState(preparedState)
                    val match = preparedState.activeMatch
                    if (match != null) {
                        val allReady = match.participants.isNotEmpty() &&
                            match.participants.all { it.connectionStatus == "READY" }
                        if (allReady) {
                            when (val started = backendSyncCoordinator.startCoopCampaignMatch(match.matchId)) {
                                is BackendResult.Success -> {
                                    applyCoopCampaignState(started.data)
                                    launchStartedCoopMatchIfServerAvailable(started.data)
                                }
                                is BackendResult.Error -> {
                                    _coopMatchFeedback.value = started.message
                                    refreshCoopCampaignState()
                                }
                            }
                        } else {
                            _coopMatchFeedback.value = "Match ${match.matchId.take(8)} prepared (${match.teamMode}) — waiting for teammates to confirm readiness."
                        }
                    }
                }
            }
            _coopMatchBusy.value = false
        }
    }

    fun confirmCoopMatchReady() {
        val match = _coopCampaignState.value.activeMatch ?: return
        if (!requireStrictOnlineForGameplayAction("confirm match readiness")) return
        vmScope.launch {
            _coopMatchBusy.value = true
            when (val res = backendSyncCoordinator.confirmCoopParticipantReady(match.matchId)) {
                is BackendResult.Success -> {
                    applyCoopCampaignState(res.data)
                    _coopMatchFeedback.value = "Ready confirmed for match ${match.matchId.take(8)}."
                }
                is BackendResult.Error -> _coopMatchFeedback.value = res.message
            }
            _coopMatchBusy.value = false
        }
    }

    fun markCoopPreparationDisconnected(
        disconnectedUserId: String? = null,
        reason: String = "PLAYER_DISCONNECTED_DURING_PREP"
    ) {
        val match = _coopCampaignState.value.activeMatch ?: return
        vmScope.launch {
            _coopMatchBusy.value = true
            when (val res = backendSyncCoordinator.markCoopPrepDisconnected(
                matchId = match.matchId,
                disconnectedUserId = disconnectedUserId,
                reason = reason
            )) {
                is BackendResult.Success -> {
                    applyCoopCampaignState(res.data)
                    _coopMatchFeedback.value = "Match preparation aborted safely after disconnect."
                }
                is BackendResult.Error -> _coopMatchFeedback.value = res.message
            }
            _coopMatchBusy.value = false
        }
    }

    fun cancelActiveCoopMatchPreparation() {
        val match = _coopCampaignState.value.activeMatch ?: return
        vmScope.launch {
            _coopMatchBusy.value = true
            when (val res = backendSyncCoordinator.cancelCoopMatchPreparation(match.matchId)) {
                is BackendResult.Success -> {
                    applyCoopCampaignState(res.data)
                    _coopMatchFeedback.value = "Match preparation cancelled."
                }
                is BackendResult.Error -> _coopMatchFeedback.value = res.message
            }
            _coopMatchBusy.value = false
        }
    }

    private fun launchStartedCoopMatchIfServerAvailable(state: CoopCampaignState) {
        val match = state.activeMatch ?: return
        val hasServerEndpoint = !match.dedicatedServerRequired ||
            !match.dedicatedServerUrl.isNullOrBlank() ||
            MultiplayerEndpointConfig.current() != null
        if (!hasServerEndpoint) {
            // Honest blocker: never fake multiplayer locally or via Supabase Realtime
            _coopMatchFeedback.value = "Match ${match.matchId.take(8)} (${match.teamMode}) started on Supabase with immutable snapshots, but live co-op gameplay is blocked until a dedicated game server endpoint is deployed."
            return
        }
        enterMultiplayerMatchSession(match = match, lifecycleSnapshot = null)
        val targetLevel = LevelRegistry.getById(match.levelId)
        if (useLevelLoadingScreen) {
            beginLevelLoading(targetLevel.config.id)
        } else {
            if (engine.currentLevel.config.id != targetLevel.config.id) {
                engine.loadLevel(targetLevel)
            } else {
                engine.resetLevel()
            }
            val serverMaxHearts = computeServerValidatedMaxHearts()
            engine.configureMaxHearts(serverMaxHearts)
            enterLoadedLevelGameplay()
        }
    }

    // -------------------------------------------------------------------------
    // Stage 4 Batch A: Match Lifecycle, Personal Pause, Leave Match & Reconnect
    // -------------------------------------------------------------------------

    private fun computeServerValidatedMaxHearts(): Int {
        // Server rule (0016 SQL fn_get_player_validated_max_hearts):
        // default 3 hearts; 4..5 only if character upgrades explicitly grant extra max hearts.
        val eqCharId = _progressionState.value.equippedCharacterId
        val charLevel = _progressionState.value.characterLevel(eqCharId)
        return when {
            charLevel >= 5 -> 5
            charLevel >= 4 -> 4
            else -> 3
        }
    }

    private fun onCleanupMatchVoiceSession() {
        _voiceTeamAudioPanelOpen.value = false
        _voicePermissionFeedback.value = null
        teamVoiceManager.leaveAndRelease(notifyServer = true)
    }

    fun isTeamVoiceEligibleForCurrentMode(): Boolean {
        val activePvp = _pvpState.value.activeMatch
        if (activePvp != null && (activePvp.status == PvpMatchStatus.ACTIVE || activePvp.status == PvpMatchStatus.CONFIRMING)) {
            return activePvp.teamMode == TeamMode.DUO || activePvp.teamMode == TeamMode.SQUAD
        }
        val activeMatchMode = _coopCampaignState.value.activeMatch?.teamMode
            ?: _matchLifecycleState.value?.teamMode
        val effective = activeMatchMode?.trim()?.uppercase()
            ?: _teamState.value.teamMode.takeIf { !_teamState.value.teamId.isNullOrBlank() }?.trim()?.uppercase()
            ?: _teamMode.value.name
        return effective == TeamMode.DUO.name || effective == TeamMode.SQUAD.name
    }

    fun syncTeamVoiceRoomIfEligible() {
        val activePvp = _pvpState.value.activeMatch
            ?.takeIf { it.status == PvpMatchStatus.ACTIVE || it.status == PvpMatchStatus.CONFIRMING }
        val activeMatch = _coopCampaignState.value.activeMatch
        val lifecycle = _matchLifecycleState.value
        val matchId = activeMatch?.matchId ?: lifecycle?.matchId
        val pvpMatchId = activePvp?.matchId
        val teamId = _teamState.value.teamId ?: activeMatch?.teamId ?: lifecycle?.teamId
        val mode = activePvp?.teamMode?.name
            ?: activeMatch?.teamMode
            ?: lifecycle?.teamMode
            ?: _teamState.value.teamMode.takeIf { !teamId.isNullOrBlank() }
            ?: _teamMode.value.name
        val cleanMode = mode.trim().uppercase()
        if (cleanMode != TeamMode.DUO.name && cleanMode != TeamMode.SQUAD.name) {
            onCleanupMatchVoiceSession()
            return
        }
        if (teamId.isNullOrBlank() && matchId.isNullOrBlank() && pvpMatchId.isNullOrBlank()) return
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) return

        val myUserId = currentLocalMatchUserId()
        val hasMicPerm = hasRecordAudioPermission()
        vmScope.launch {
            teamVoiceManager.joinOrSyncVoiceRoom(
                teamMode = cleanMode,
                matchId = if (pvpMatchId != null) null else matchId,
                teamId = if (pvpMatchId != null) null else teamId,
                myUserId = myUserId,
                preferredMicEnabled = _voicePreferredMicEnabled.value,
                hasRecordPermission = hasMicPerm,
                pvpMatchId = pvpMatchId
            )
        }
    }

    // -------------------------------------------------------------------------
    // Stage 5: Activity XP & PvP Matchmaking Actions (Features 40-47)
    // -------------------------------------------------------------------------

    fun submitCurrentActivityContributionAsync(isLosingTeam: Boolean = false) {
        if (activityTracker.sessionKey.isBlank()) return
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return
        if (strictOnlineMode && !connectivityChecker.isNetworkAvailableNow()) return

        val payload = activityTracker.buildPayload(
            isSpectator = _isSpectating.value || engine.isSpectatingMode,
            isLosingTeam = isLosingTeam
        )
        vmScope.launch {
            when (val res = backendSyncCoordinator.submitGameplayContribution(payload)) {
                is BackendResult.Success -> {
                    _lastActivityXpResult.value = res.data
                    val xp = res.data.playerXp
                    val cur = _profileStats.value
                    val curTotal = PlayerXpCalculator.cumulativeXpToReachLevel(cur.accountLevel) + cur.currentXp
                    if (xp.totalXp >= curTotal) {
                        _profileStats.value = cur.copy(
                            accountLevel = xp.accountLevel,
                            currentXp = xp.currentLevelXp,
                            nextLevelXp = xp.xpToNextLevel.coerceAtLeast(1)
                        )
                        persistCurrentBundle()
                    }
                    if (res.data.isAfkIneligible) {
                        _pvpFeedback.value = "Inactivity detected: session XP/rewards withheld."
                    }
                }
                is BackendResult.Error -> Unit
            }
        }
    }

    fun refreshPvpMatchmakingState() {
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return
        if (strictOnlineMode && !connectivityChecker.isNetworkAvailableNow()) return
        vmScope.launch {
            when (val cfgRes = backendSyncCoordinator.fetchProgressionSummary()) {
                is BackendResult.Success -> {
                    _stage5Config.value = cfgRes.data
                    activityTracker.updateThresholds(cfgRes.data.afkWarningSeconds, cfgRes.data.afkThresholdSeconds)
                }
                is BackendResult.Error -> Unit
            }
            when (val res = backendSyncCoordinator.fetchPvpState()) {
                is BackendResult.Success -> applyPvpStateSnapshot(res.data)
                is BackendResult.Error -> Unit
            }
        }
    }

    fun enterPvpQueue(modeOverride: TeamMode? = null) {
        if (!requireStrictOnlineForGameplayAction("enter PvP matchmaking queue")) return
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) {
            _pvpFeedback.value = "Sign in to play Random Play PvP."
            return
        }
        val targetMode = modeOverride ?: _teamMode.value
        val curTeam = _teamState.value
        if (!curTeam.teamId.isNullOrBlank()) {
            if (targetMode == TeamMode.SOLO && curTeam.members.size > 1) {
                _pvpFeedback.value = "Leave or reduce your party to queue 1v1 SOLO PvP."
                return
            }
            if (curTeam.members.size > 1 && !isCurrentPlayerTeamLeader()) {
                _pvpFeedback.value = "Only the Team Leader can queue the party."
                return
            }
            if (curTeam.members.size > targetMode.maxCapacity) {
                _pvpFeedback.value = "Party exceeds ${targetMode.label} PvP limit (${targetMode.maxCapacity})."
                return
            }
        }
        _pvpBusy.value = true
        _pvpFeedback.value = null
        // Use real measured ping when available; pass null cleanly if gameplay server endpoint is not active
        val realMeasuredLatency = networkConnectionManager.state.value.latencyMs
        vmScope.launch {
            when (val res = backendSyncCoordinator.enterPvpQueue(targetMode, realMeasuredLatency)) {
                is BackendResult.Success -> {
                    applyPvpStateSnapshot(res.data)
                    startPvpPollingIfNeeded(targetMode)
                }
                is BackendResult.Error -> {
                    _pvpFeedback.value = res.message
                }
            }
            _pvpBusy.value = false
        }
    }

    fun cancelPvpQueue() {
        if (_pvpBusy.value) return
        pvpPollingJob?.cancel()
        _pvpBusy.value = true
        vmScope.launch {
            when (val res = backendSyncCoordinator.cancelPvpQueue()) {
                is BackendResult.Success -> {
                    applyPvpStateSnapshot(res.data)
                    _pvpFeedback.value = "Matchmaking queue cancelled."
                }
                is BackendResult.Error -> {
                    _pvpFeedback.value = res.message
                }
            }
            _pvpBusy.value = false
        }
    }

    fun confirmPvpMatch(matchId: String) {
        respondPvpConfirmation(matchId, accept = true)
    }

    fun declinePvpMatch(matchId: String) {
        respondPvpConfirmation(matchId, accept = false)
    }

    private fun respondPvpConfirmation(matchId: String, accept: Boolean) {
        if (_pvpBusy.value) return
        _pvpBusy.value = true
        vmScope.launch {
            when (val res = backendSyncCoordinator.respondPvpMatchConfirmation(matchId, accept)) {
                is BackendResult.Success -> {
                    applyPvpStateSnapshot(res.data)
                    if (!accept) {
                        _pvpFeedback.value = "Match confirmation declined."
                    }
                }
                is BackendResult.Error -> {
                    _pvpFeedback.value = res.message
                }
            }
            _pvpBusy.value = false
        }
    }

    fun refreshPvpMatchHistory() {
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return
        vmScope.launch {
            when (val res = backendSyncCoordinator.fetchPvpMatchHistory()) {
                is BackendResult.Success -> _pvpMatchHistory.value = res.data
                is BackendResult.Error -> Unit
            }
        }
    }

    fun openPvpHistorySheet() {
        _pvpHistorySheetOpen.value = true
        refreshPvpMatchHistory()
    }

    fun closePvpHistorySheet() {
        _pvpHistorySheetOpen.value = false
    }

    fun openPvpResultsOverlay() {
        _pvpResultsOverlayOpen.value = true
    }

    fun closePvpResultsOverlay() {
        _pvpResultsOverlayOpen.value = false
    }

    fun clearPvpFeedback() {
        _pvpFeedback.value = null
    }

    private fun applyPvpStateSnapshot(snap: PvpMatchmakingStateSnapshot) {
        _pvpState.value = snap
        val active = snap.activeMatch
        if (active != null) {
            if (active.status == PvpMatchStatus.ACTIVE) {
                pvpPollingJob?.cancel()
                if (active.teamMode == TeamMode.DUO || active.teamMode == TeamMode.SQUAD) {
                    syncTeamVoiceRoomIfEligible()
                }
                val endpoint = MultiplayerEndpointConfig.current()
                if (endpoint == null || !endpoint.isValidWebSocketUrl) {
                    _pvpFeedback.value =
                        "PvP match ${active.matchId.take(8)} (${active.teamMode.label}) confirmed! " +
                            "Dedicated authoritative PvP game server is not connected yet to launch live PvP combat."
                }
            } else if (active.status == PvpMatchStatus.COMPLETED) {
                pvpPollingJob?.cancel()
                _pvpResultsOverlayOpen.value = true
                refreshPvpMatchHistory()
            } else if (active.status == PvpMatchStatus.CANCELLED) {
                _pvpFeedback.value = "Match cancelled before start."
            }
        } else if (snap.queueTicket?.status == PvpQueueStatus.EXPIRED ||
            snap.queueTicket?.status == PvpQueueStatus.CANCELLED
        ) {
            pvpPollingJob?.cancel()
        }
    }

    private fun startPvpPollingIfNeeded(mode: TeamMode) {
        pvpPollingJob?.cancel()
        pvpPollingJob = vmScope.launch {
            while (true) {
                val cur = _pvpState.value
                val stillWaiting = cur.isQueued || cur.isConfirmingMatch
                if (!stillWaiting) break
                delay(2000L)
                if (!backendSyncCoordinator.sessionManager.current.isSignedIn) break
                when (val res = backendSyncCoordinator.pollPvpMatchmaking(mode)) {
                    is BackendResult.Success -> applyPvpStateSnapshot(res.data)
                    is BackendResult.Error -> break
                }
            }
        }
    }

    private fun hasRecordAudioPermission(): Boolean {
        val ctx = appContextOrNull ?: return true
        return runCatching {
            androidx.core.content.ContextCompat.checkSelfPermission(
                ctx,
                android.Manifest.permission.RECORD_AUDIO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun toggleTeamVoiceMic(hasRecordPermission: Boolean = hasRecordAudioPermission()) {
        if (!isTeamVoiceEligibleForCurrentMode()) {
            _voicePreferredMicEnabled.value = false
            onCleanupMatchVoiceSession()
            return
        }
        val targetOn = !_voicePreferredMicEnabled.value
        if (targetOn && !hasRecordPermission) {
            _voicePreferredMicEnabled.value = false
            _voicePermissionFeedback.value = "Microphone permission is required to speak in team voice."
            vmScope.launch {
                teamVoiceManager.updateMicState(desiredMicOn = false, hasRecordPermission = false)
            }
            return
        }
        _voicePermissionFeedback.value = null
        _voicePreferredMicEnabled.value = targetOn
        val activeRoom = teamVoiceManager.roomSnapshot.value
        val activePvp = _pvpState.value.activeMatch
            ?.takeIf { it.status == PvpMatchStatus.ACTIVE || it.status == PvpMatchStatus.CONFIRMING }
        val activeMatch = _coopCampaignState.value.activeMatch
        val lifecycle = _matchLifecycleState.value
        val matchId = activeMatch?.matchId ?: lifecycle?.matchId
        val pvpMatchId = activePvp?.matchId
        val teamId = _teamState.value.teamId ?: activeMatch?.teamId ?: lifecycle?.teamId
        vmScope.launch {
            if (activeRoom == null &&
                (!matchId.isNullOrBlank() || !teamId.isNullOrBlank() || !pvpMatchId.isNullOrBlank()) &&
                backendSyncCoordinator.sessionManager.current.isSignedIn
            ) {
                val mode = activePvp?.teamMode?.name
                    ?: activeMatch?.teamMode
                    ?: lifecycle?.teamMode
                    ?: _teamState.value.teamMode.takeIf { !teamId.isNullOrBlank() }
                    ?: _teamMode.value.name
                teamVoiceManager.joinOrSyncVoiceRoom(
                    teamMode = mode,
                    matchId = if (pvpMatchId != null) null else matchId,
                    teamId = if (pvpMatchId != null) null else teamId,
                    myUserId = currentLocalMatchUserId(),
                    preferredMicEnabled = targetOn,
                    hasRecordPermission = hasRecordPermission,
                    pvpMatchId = pvpMatchId
                )
            } else {
                teamVoiceManager.updateMicState(
                    desiredMicOn = targetOn,
                    hasRecordPermission = hasRecordPermission
                )
            }
        }
    }

    fun openTeamAudioPanel() {
        if (!_isMultiplayerMatchActive.value || !isTeamVoiceEligibleForCurrentMode()) return
        clearHeldInputs()
        _voiceTeamAudioPanelOpen.value = true
        if (teamVoiceManager.roomSnapshot.value == null) {
            syncTeamVoiceRoomIfEligible()
        } else {
            vmScope.launch { teamVoiceManager.pollOnceNow() }
        }
    }

    fun closeTeamAudioPanel() {
        _voiceTeamAudioPanelOpen.value = false
    }

    fun toggleTeamAudioPanel() {
        if (_voiceTeamAudioPanelOpen.value) closeTeamAudioPanel() else openTeamAudioPanel()
    }

    fun toggleVoicePeerPairwiseMute(peerUserId: String) {
        val cleanId = peerUserId.trim()
        if (cleanId.isBlank() || cleanId == currentLocalMatchUserId()) return
        val currentlyMuted = teamVoiceManager.roomSnapshot.value
            ?.participants
            ?.firstOrNull { it.userId == cleanId }
            ?.pairwiseMuted
            ?: teamVoiceManager.isPeerInboundMuted(cleanId)
        vmScope.launch {
            teamVoiceManager.setPairwiseMute(cleanId, !currentlyMuted)
        }
    }

    fun setVoiceAudioRoute(route: VoiceAudioRoute) {
        vmScope.launch {
            teamVoiceManager.setAudioRoute(route)
        }
    }

    fun enterMultiplayerMatchSession(
        match: CoopMatchAssignment,
        lifecycleSnapshot: MatchLifecycleSnapshot? = null
    ) {
        val currentUserId = backendSyncCoordinator.sessionManager.current.userId
            .ifBlank { match.mySnapshot?.userId ?: "" }
            .ifBlank { "local_player" }
        _isMultiplayerMatchActive.value = true
        _leaveMatchDialogVisible.value = false
        _leaveMatchBusy.value = false
        _disconnectProtectionActive.value = false
        _disconnectProtectionUntilIso.value = null
        _isSpectating.value = false
        _spectatingTargetUserId.value = null
        _roundResult.value = lifecycleSnapshot?.roundResult
        _spectatorReportDialogOpen.value = false
        _spectatorFeedbackMessage.value = null
        _spectatorLikeBusy.value = false
        _spectatorReportBusy.value = false
        _likedInCurrentMatchUserIds.value = emptySet()
        _reportedInCurrentMatchUserIds.value = emptySet()
        _voiceTeamAudioPanelOpen.value = false
        _matchLifecycleState.value = lifecycleSnapshot
        val initialTick = maxOf(1L, lifecycleSnapshot?.serverTick ?: 1L)
        _multiplayerClientTick.value = initialTick
        val serverValidatedMax = lifecycleSnapshot?.participantById(currentUserId)?.maxHearts
            ?: computeServerValidatedMaxHearts()
        engine.configureMaxHearts(serverValidatedMax)
        activeMatchRecoveryStore.save(
            ActiveMatchRecoveryRecord(
                matchId = match.matchId,
                userId = currentUserId,
                teamId = match.teamId,
                teamMode = match.teamMode,
                levelId = match.levelId,
                reconnectToken = "",
                lastServerTick = initialTick,
                explicitLeft = false
            )
        )
        if (lifecycleSnapshot != null) {
            applyLifecycleSnapshot(lifecycleSnapshot)
        }
        syncTeamVoiceRoomIfEligible()
        _hudState.value = engine.getHudSnapshot()
    }

    fun requestLeaveMatchConfirmation() {
        if (!_isMultiplayerMatchActive.value || _leaveMatchBusy.value) return
        clearHeldInputs()
        _leaveMatchDialogVisible.value = true
    }

    fun cancelLeaveMatchConfirmation() {
        if (_leaveMatchBusy.value) return
        _leaveMatchDialogVisible.value = false
    }

    fun confirmLeaveMultiplayerMatch() {
        if (_leaveMatchBusy.value) return
        _leaveMatchBusy.value = true
        val matchId = _coopCampaignState.value.activeMatch?.matchId
            ?: _matchLifecycleState.value?.matchId
            ?: activeMatchRecoveryStore.load()?.matchId
        val clientTick = _multiplayerClientTick.value

        // Permanently mark explicit leave BEFORE finishing network call so no race triggers auto-reconnect.
        activeMatchRecoveryStore.markExplicitLeaveAndClear()
        onCleanupMatchVoiceSession()

        vmScope.launch {
            var feedbackNotice = "Left multiplayer match."
            if (!matchId.isNullOrBlank() &&
                (SupabaseConfig.current().isConfigured || strictOnlineMode) &&
                backendSyncCoordinator.sessionManager.current.isSignedIn
            ) {
                when (val res = backendSyncCoordinator.leaveMatchExplicitly(matchId, clientTick)) {
                    is BackendResult.Success -> {
                        if (res.data.idempotent) {
                            feedbackNotice = "Match leave already recorded."
                        }
                    }
                    is BackendResult.Error -> {
                        // Even if network is momentarily degraded, local explicit leave still disconnects player safely.
                        feedbackNotice = res.message.ifBlank { feedbackNotice }
                    }
                }
            }
            _leaveMatchDialogVisible.value = false
            _isMultiplayerMatchActive.value = false
            _disconnectProtectionActive.value = false
            _disconnectProtectionUntilIso.value = null
            _matchLifecycleState.value = null
            _isSpectating.value = false
            _spectatingTargetUserId.value = null
            _roundResult.value = null
            _multiplayerClientTick.value = 0L
            _coopCampaignState.value = _coopCampaignState.value.copy(activeMatch = null)
            _coopMatchFeedback.value = feedbackNotice
            goHome(clearRecoveryRecord = true)
            _leaveMatchBusy.value = false
        }
    }

    fun onUnexpectedDisconnectDetected(reason: String? = null) {
        if (_leaveMatchBusy.value) return
        val rec = activeMatchRecoveryStore.load()
        val matchId = _coopCampaignState.value.activeMatch?.matchId
            ?: _matchLifecycleState.value?.matchId
            ?: rec?.matchId
        if (!_isMultiplayerMatchActive.value && matchId.isNullOrBlank()) return

        activeMatchRecoveryStore.updateServerTick(_multiplayerClientTick.value)
        _disconnectProtectionActive.value = true
        clearHeldInputs()
        _coopMatchFeedback.value = reason?.takeIf { it.isNotBlank() }
            ?: "Connection lost — disconnect protection active while reconnecting."

        if (!matchId.isNullOrBlank() &&
            backendSyncCoordinator.sessionManager.current.isSignedIn &&
            connectivityChecker.isNetworkAvailableNow()
        ) {
            vmScope.launch {
                when (val res = backendSyncCoordinator.reportUnexpectedDisconnect(matchId, _multiplayerClientTick.value)) {
                    is BackendResult.Success -> {
                        _matchLifecycleState.value = res.data
                        val me = res.data.participantById(backendSyncCoordinator.sessionManager.current.userId)
                        _disconnectProtectionUntilIso.value = me?.protectedUntilIso
                    }
                    is BackendResult.Error -> Unit
                }
            }
        }
    }

    fun attemptAutoReconnectIfEligible() {
        vmScope.launch {
            attemptAutoReconnectNow()
        }
    }

    suspend fun attemptAutoReconnectNow(): Boolean {
        if (_autoReconnectBusy.value || _leaveMatchBusy.value) return false
        val rec = activeMatchRecoveryStore.load() ?: return false
        if (rec.explicitLeft) return false

        val signedInUserId = backendSyncCoordinator.sessionManager.current.userId
        if (signedInUserId.isNotBlank() && rec.userId.isNotBlank() && signedInUserId != rec.userId) {
            return false
        }
        if (strictOnlineMode && !connectivityChecker.isNetworkAvailableNow()) {
            return false
        }
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) {
            return false
        }

        _autoReconnectBusy.value = true
        val res = backendSyncCoordinator.attemptMatchReconnect(
            matchId = rec.matchId,
            reconnectToken = rec.reconnectToken.ifBlank { null },
            lastClientTick = rec.lastServerTick
        )
        _autoReconnectBusy.value = false

        return when (res) {
            is BackendResult.Success -> {
                applyAuthoritativeRestoredMatchState(res.data)
                true
            }
            is BackendResult.Error -> {
                val terminal = res.code in setOf(
                    "EXPLICIT_LEAVE_FORBIDDEN",
                    "EXPLICIT_LEAVE_NO_RECONNECT",
                    "INVALID_RECONNECT_TOKEN",
                    "MATCH_ALREADY_ENDED",
                    "RECONNECT_WINDOW_EXPIRED",
                    "MATCH_NOT_FOUND"
                )
                if (terminal) {
                    activeMatchRecoveryStore.markExplicitLeaveAndClear()
                    _isMultiplayerMatchActive.value = false
                    _disconnectProtectionActive.value = false
                    _disconnectProtectionUntilIso.value = null
                    _matchLifecycleState.value = null
                    _isSpectating.value = false
                    _coopCampaignState.value = _coopCampaignState.value.copy(activeMatch = null)
                    _coopMatchFeedback.value = res.message
                } else {
                    _disconnectProtectionActive.value = true
                }
                false
            }
        }
    }

    fun applyAuthoritativeRestoredMatchState(restored: AuthoritativeRestoredMatchState): Boolean {
        val currentMatchId = _coopCampaignState.value.activeMatch?.matchId ?: _matchLifecycleState.value?.matchId
        if (_isMultiplayerMatchActive.value &&
            currentMatchId == restored.matchId &&
            restored.serverTick < _multiplayerClientTick.value
        ) {
            // Feature 26: Reject stale / older state updates cleanly
            return false
        }
        val level = LevelRegistry.getById(restored.levelId)
        if (engine.currentLevel.config.id != level.config.id) {
            engine.loadLevel(level)
        }
        val isEliminated = restored.lifeState.isSpectating || restored.heartsRemaining <= 0
        engine.restoreAuthoritativeMultiplayerState(
            posX = restored.posX,
            posY = restored.posY,
            checkpointId = restored.checkpointId,
            heartsRemaining = restored.heartsRemaining,
            validatedMaxHearts = restored.maxHearts,
            lifeState = restored.lifeState.name
        )

        _isMultiplayerMatchActive.value = true
        _disconnectProtectionActive.value = false
        _disconnectProtectionUntilIso.value = null
        _connectionLostState.value = null
        _isPaused.value = false
        _leaveMatchDialogVisible.value = false
        _multiplayerClientTick.value = restored.serverTick
        _matchLifecycleState.value = restored.lifecycleSnapshot
        _roundResult.value = restored.lifecycleSnapshot?.roundResult

        if (isEliminated) {
            _isSpectating.value = true
            val firstTarget = restored.spectatingTargetUserId
                ?: restored.lifecycleSnapshot?.activeAliveSurvivors()?.firstOrNull { it.userId != restored.userId }?.userId
            _spectatingTargetUserId.value = firstTarget
            val targetParticipant = restored.lifecycleSnapshot?.participants?.firstOrNull { it.userId == firstTarget }
            engine.enterSpectatorMode(
                targetX = targetParticipant?.posX ?: restored.posX,
                targetY = targetParticipant?.posY ?: restored.posY
            )
            clearHeldInputs()
        } else {
            _isSpectating.value = false
            _spectatingTargetUserId.value = null
        }

        val existingRecord = activeMatchRecoveryStore.load()
        activeMatchRecoveryStore.save(
            ActiveMatchRecoveryRecord(
                matchId = restored.matchId,
                userId = restored.userId,
                teamId = restored.lifecycleSnapshot?.teamId ?: existingRecord?.teamId,
                teamMode = restored.teamMode,
                levelId = restored.levelId,
                reconnectToken = restored.reconnectToken ?: existingRecord?.reconnectToken.orEmpty(),
                lastServerTick = restored.serverTick,
                explicitLeft = false
            )
        )

        val currentActiveMatch = _coopCampaignState.value.activeMatch
        if (currentActiveMatch == null || currentActiveMatch.matchId != restored.matchId) {
            _coopCampaignState.value = _coopCampaignState.value.copy(
                activeMatch = CoopMatchAssignment(
                    matchId = restored.matchId,
                    teamId = restored.lifecycleSnapshot?.teamId ?: existingRecord?.teamId ?: "",
                    leaderId = restored.lifecycleSnapshot?.leaderId ?: "",
                    teamMode = restored.teamMode,
                    levelId = restored.levelId,
                    status = restored.lifecycleSnapshot?.status ?: "ACTIVE"
                )
            )
        }

        _hudState.value = engine.getHudSnapshot()
        _screenMode.value = GameScreenMode.PLAYING
        networkConnectionManager.onGameplaySessionStarted()
        syncTeamVoiceRoomIfEligible()
        _coopMatchFeedback.value = if (isEliminated) {
            "Reconnected as Spectator — match ${restored.matchId.take(8)} restored."
        } else {
            "Reconnected to match ${restored.matchId.take(8)}."
        }
        return true
    }

    // -------------------------------------------------------------------------
    // Stage 4 Batch B: Individual Hearts, Elimination, Spectator & Reporting
    // -------------------------------------------------------------------------

    private fun currentLocalMatchUserId(): String {
        val signedIn = backendSyncCoordinator.sessionManager.current.userId
        if (signedIn.isNotBlank()) return signedIn
        val fromRecovery = activeMatchRecoveryStore.load()?.userId.orEmpty()
        if (fromRecovery.isNotBlank()) return fromRecovery
        return _coopCampaignState.value.activeMatch?.mySnapshot?.userId ?: "local_player"
    }

    private fun activeMatchIdOrNull(): String? {
        return _coopCampaignState.value.activeMatch?.matchId
            ?: _matchLifecycleState.value?.matchId
            ?: activeMatchRecoveryStore.load()?.matchId
    }

    private fun onMultiplayerLocalHeartLost(isEliminationHit: Boolean) {
        val matchId = activeMatchIdOrNull()
        val myUserId = currentLocalMatchUserId()
        val posX = engine.dragonX
        val posY = engine.dragonY
        val cpId = engine.activeCheckpointId
        val tick = _multiplayerClientTick.value

        if (isEliminationHit) {
            // Immediate local spectator lock / round check so 0-heart player never moves/respawns while awaiting server ack
            val snapshot = _matchLifecycleState.value
            val alivePeers = snapshot?.activeAliveSurvivors()
                ?.filter { it.userId != myUserId }
                .orEmpty()
            if (alivePeers.isNotEmpty()) {
                val target = resolveValidSpectatorTarget(snapshot, _spectatingTargetUserId.value) ?: alivePeers.first()
                _isSpectating.value = true
                _spectatingTargetUserId.value = target.userId
                engine.enterSpectatorMode(target.posX, target.posY, renderer.virtualWidth, renderer.virtualHeight)
            } else if (snapshot != null && snapshot.participants.any { it.userId != myUserId }) {
                // Other teammates existed in snapshot and none remain alive -> round ended
                _isSpectating.value = false
                if (_roundResult.value == null) {
                    _roundResult.value = MatchRoundResult(
                        outcome = "DEFEAT_ALL_ELIMINATED",
                        activeSurvivorsCount = 0,
                        eliminatedCount = snapshot.participants.size,
                        endServerTick = tick
                    )
                }
            } else if (snapshot == null) {
                // Solo/minimal multiplayer session snapshot unavailable: enter spectator mode cleanly until server responds
                _isSpectating.value = true
                engine.enterSpectatorMode(posX, posY, renderer.virtualWidth, renderer.virtualHeight)
            }
            _hudState.value = engine.getHudSnapshot()
        }

        if (!matchId.isNullOrBlank() &&
            (SupabaseConfig.current().isConfigured || strictOnlineMode) &&
            backendSyncCoordinator.sessionManager.current.isSignedIn
        ) {
            vmScope.launch {
                when (
                    val res = backendSyncCoordinator.reportMatchHeartChange(
                        matchId = matchId,
                        delta = -1,
                        posX = posX,
                        posY = posY,
                        checkpointId = cpId,
                        clientTick = tick
                    )
                ) {
                    is BackendResult.Success -> applyHeartChangeResult(res.data)
                    is BackendResult.Error -> {
                        if (res.code == "DISCONNECT_PROTECTION_ACTIVE") {
                            // Server protected the disconnected player from losing a heart; restore server value cleanly
                            val me = _matchLifecycleState.value?.participantById(myUserId)
                            if (me != null) {
                                engine.syncAuthoritativeHearts(me.heartsRemaining, me.maxHearts, me.lifeState.name)
                                _hudState.value = engine.getHudSnapshot()
                            }
                        } else if (res.code == "MATCH_ALREADY_ENDED") {
                            if (_roundResult.value == null) {
                                _roundResult.value = MatchRoundResult(
                                    outcome = "DEFEAT_ALL_ELIMINATED",
                                    endServerTick = tick
                                )
                            }
                            _isSpectating.value = false
                        }
                    }
                }
            }
        }
    }

    private fun applyHeartChangeResult(result: MatchHeartChangeResult) {
        val snap = result.lifecycleSnapshot
        if (snap != null) {
            applyLifecycleSnapshot(snap)
            return
        }
        val myUserId = currentLocalMatchUserId()
        val prevSnapshot = _matchLifecycleState.value
        if (prevSnapshot != null) {
            val updatedParticipants = prevSnapshot.participants.map { p ->
                if (p.userId == myUserId) {
                    p.copy(
                        heartsRemaining = result.heartsRemaining,
                        maxHearts = result.maxHearts,
                        lifeState = result.lifeState,
                        spectatingTargetUserId = result.spectatingTargetUserId
                    )
                } else p
            }
            applyLifecycleSnapshot(
                prevSnapshot.copy(
                    status = if (result.roundEnded) "COMPLETED" else prevSnapshot.status,
                    roundStatus = if (result.roundEnded) "ROUND_ENDED" else prevSnapshot.roundStatus,
                    roundResult = if (result.roundEnded) {
                        prevSnapshot.roundResult ?: MatchRoundResult(
                            outcome = "DEFEAT_ALL_ELIMINATED",
                            activeSurvivorsCount = 0,
                            eliminatedCount = updatedParticipants.count { it.heartsRemaining <= 0 },
                            endServerTick = _multiplayerClientTick.value
                        )
                    } else prevSnapshot.roundResult,
                    participants = updatedParticipants
                )
            )
            return
        }

        engine.syncAuthoritativeHearts(result.heartsRemaining, result.maxHearts, result.lifeState.name)
        if (result.roundEnded) {
            _isSpectating.value = false
            if (_roundResult.value == null) {
                _roundResult.value = MatchRoundResult(
                    outcome = "DEFEAT_ALL_ELIMINATED",
                    endServerTick = _multiplayerClientTick.value
                )
            }
            activeMatchRecoveryStore.markExplicitLeaveAndClear()
            onCleanupMatchVoiceSession()
        } else if (result.lifeState.isSpectating || result.heartsRemaining <= 0) {
            _isSpectating.value = true
            _spectatingTargetUserId.value = result.spectatingTargetUserId ?: _spectatingTargetUserId.value
        }
        _hudState.value = engine.getHudSnapshot()
    }

    fun applyLifecycleSnapshot(snapshot: MatchLifecycleSnapshot) {
        _matchLifecycleState.value = snapshot
        if (snapshot.serverTick > _multiplayerClientTick.value) {
            _multiplayerClientTick.value = snapshot.serverTick
        }
        val myUserId = currentLocalMatchUserId()
        val me = snapshot.participantById(myUserId)

        val roundHasEnded = snapshot.roundResult != null ||
            snapshot.roundStatus.equals("ROUND_ENDED", ignoreCase = true) ||
            snapshot.status.equals("COMPLETED", ignoreCase = true) ||
            snapshot.status.equals("ENDED", ignoreCase = true)

        if (roundHasEnded) {
            if (_roundResult.value == null) {
                _roundResult.value = snapshot.roundResult ?: MatchRoundResult(
                    outcome = if (snapshot.roundEndReason?.contains("VICTORY", true) == true) "VICTORY" else "DEFEAT_ALL_ELIMINATED",
                    endedAtIso = snapshot.roundEndedAtIso.orEmpty(),
                    activeSurvivorsCount = snapshot.activeAliveSurvivors().size,
                    eliminatedCount = snapshot.participants.count { it.lifeState.isSpectating || it.heartsRemaining <= 0 },
                    endServerTick = snapshot.serverTick
                )
            }
            _isSpectating.value = false
            _spectatingTargetUserId.value = null
            _spectatorReportDialogOpen.value = false
            activeMatchRecoveryStore.markExplicitLeaveAndClear()
            onCleanupMatchVoiceSession()
            clearHeldInputs()
            if (me != null) {
                engine.syncAuthoritativeHearts(me.heartsRemaining, me.maxHearts, me.lifeState.name)
            }
            _hudState.value = engine.getHudSnapshot()
            return
        }

        if (me != null) {
            engine.syncAuthoritativeHearts(me.heartsRemaining, me.maxHearts, me.lifeState.name)
            if (me.lifeState.isSpectating || me.heartsRemaining <= 0) {
                val target = resolveValidSpectatorTarget(
                    snapshot = snapshot,
                    preferredId = _spectatingTargetUserId.value ?: me.spectatingTargetUserId
                )
                if (target != null) {
                    _isSpectating.value = true
                    _spectatingTargetUserId.value = target.userId
                    if (!engine.isSpectatingMode) {
                        engine.enterSpectatorMode(target.posX, target.posY, renderer.virtualWidth, renderer.virtualHeight)
                    } else {
                        engine.updateSpectatorCamera(target.posX, target.posY, renderer.virtualWidth, renderer.virtualHeight, 1f)
                    }
                    clearHeldInputs()
                } else {
                    // No active teammates remain alive -> round ends cleanly and idempotently
                    _isSpectating.value = false
                    _spectatingTargetUserId.value = null
                    if (_roundResult.value == null) {
                        _roundResult.value = MatchRoundResult(
                            outcome = "DEFEAT_ALL_ELIMINATED",
                            activeSurvivorsCount = 0,
                            eliminatedCount = snapshot.participants.count { it.lifeState.isSpectating || it.heartsRemaining <= 0 },
                            endServerTick = snapshot.serverTick
                        )
                    }
                    activeMatchRecoveryStore.markExplicitLeaveAndClear()
                    onCleanupMatchVoiceSession()
                }
            } else {
                _isSpectating.value = false
                _spectatingTargetUserId.value = null
            }
        }
        _hudState.value = engine.getHudSnapshot()
    }

    private fun resolveValidSpectatorTarget(
        snapshot: MatchLifecycleSnapshot?,
        preferredId: String?
    ): MatchParticipantLifecycle? {
        snapshot ?: return null
        val myId = currentLocalMatchUserId()
        val eligible = snapshot.activeAliveSurvivors().filter { it.userId != myId }
        if (eligible.isEmpty()) return null
        val connectedEligible = eligible.filter { it.connectionStatus != MatchParticipantConnectionState.DISCONNECTED }
        val pool = connectedEligible.ifEmpty { eligible }
        if (!preferredId.isNullOrBlank()) {
            pool.firstOrNull { it.userId == preferredId }?.let { return it }
        }
        return pool.first()
    }

    private fun syncSpectatorTargetTracking(dt: Float) {
        val snapshot = _matchLifecycleState.value ?: return
        val myId = currentLocalMatchUserId()
        val currentId = _spectatingTargetUserId.value
        val current = currentId?.let { snapshot.participantById(it) }
        val validCurrent = current != null &&
            current.userId != myId &&
            current.isEligibleSpectateTarget &&
            (current.connectionStatus != MatchParticipantConnectionState.DISCONNECTED ||
                snapshot.activeAliveSurvivors().none { it.userId != myId && it.connectionStatus != MatchParticipantConnectionState.DISCONNECTED })

        val target = if (validCurrent) {
            current!!
        } else {
            resolveValidSpectatorTarget(snapshot, null)
        }

        if (target == null) {
            if (snapshot.activeAliveSurvivors().isEmpty() && _roundResult.value == null) {
                _isSpectating.value = false
                _spectatingTargetUserId.value = null
                _roundResult.value = MatchRoundResult(
                    outcome = "DEFEAT_ALL_ELIMINATED",
                    activeSurvivorsCount = 0,
                    eliminatedCount = snapshot.participants.count { it.lifeState.isSpectating || it.heartsRemaining <= 0 },
                    endServerTick = _multiplayerClientTick.value
                )
                activeMatchRecoveryStore.markExplicitLeaveAndClear()
                onCleanupMatchVoiceSession()
            }
            return
        }

        if (target.userId != currentId) {
            _spectatingTargetUserId.value = target.userId
            val matchId = activeMatchIdOrNull()
            if (!matchId.isNullOrBlank() &&
                (SupabaseConfig.current().isConfigured || strictOnlineMode) &&
                backendSyncCoordinator.sessionManager.current.isSignedIn
            ) {
                vmScope.launch {
                    backendSyncCoordinator.switchSpectatorTarget(matchId, target.userId)
                }
            }
        }
        engine.updateSpectatorCamera(
            targetX = target.posX,
            targetY = target.posY,
            virtualWidth = renderer.virtualWidth,
            virtualHeight = renderer.virtualHeight,
            dt = dt
        )
    }

    fun switchSpectatorTarget(stepDelta: Int) {
        if (!_isMultiplayerMatchActive.value || !_isSpectating.value || _roundResult.value != null) return
        val snapshot = _matchLifecycleState.value ?: return
        val myId = currentLocalMatchUserId()
        val eligible = snapshot.activeAliveSurvivors().filter { it.userId != myId }
        val connected = eligible.filter { it.connectionStatus != MatchParticipantConnectionState.DISCONNECTED }
        val candidates = connected.ifEmpty { eligible }
        if (candidates.isEmpty()) {
            _spectatorFeedbackMessage.value = "Waiting for teammates…"
            return
        }
        val currentIdx = candidates.indexOfFirst { it.userId == _spectatingTargetUserId.value }
        val nextIdx = if (currentIdx < 0) {
            0
        } else {
            val dir = if (stepDelta >= 0) 1 else -1
            (currentIdx + dir).mod(candidates.size)
        }
        val next = candidates[nextIdx]
        _spectatingTargetUserId.value = next.userId
        _spectatorFeedbackMessage.value = null
        engine.updateSpectatorCamera(
            targetX = next.posX,
            targetY = next.posY,
            virtualWidth = renderer.virtualWidth,
            virtualHeight = renderer.virtualHeight,
            dt = 1f
        )

        val matchId = activeMatchIdOrNull()
        if (!matchId.isNullOrBlank() &&
            (SupabaseConfig.current().isConfigured || strictOnlineMode) &&
            backendSyncCoordinator.sessionManager.current.isSignedIn
        ) {
            vmScope.launch {
                when (val res = backendSyncCoordinator.switchSpectatorTarget(matchId, next.userId)) {
                    is BackendResult.Success -> applyLifecycleSnapshot(res.data)
                    is BackendResult.Error -> _spectatorFeedbackMessage.value = res.message
                }
            }
        }
    }

    fun refreshActiveMatchLifecycleState() {
        val matchId = activeMatchIdOrNull() ?: return
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) return
        vmScope.launch {
            when (val res = backendSyncCoordinator.fetchMatchLifecycleState(matchId)) {
                is BackendResult.Success -> applyLifecycleSnapshot(res.data)
                is BackendResult.Error -> Unit
            }
        }
    }

    fun attemptSpectatorGameplayCommand(commandType: String): Boolean {
        if (!_isSpectating.value && !engine.isSpectatingMode) return true
        clearHeldInputs()
        _spectatorFeedbackMessage.value = "Spectators cannot perform gameplay actions."
        val matchId = activeMatchIdOrNull()
        if (!matchId.isNullOrBlank() &&
            (SupabaseConfig.current().isConfigured || strictOnlineMode) &&
            backendSyncCoordinator.sessionManager.current.isSignedIn
        ) {
            vmScope.launch {
                backendSyncCoordinator.validateSpectatorAction(matchId, commandType)
            }
        }
        return false
    }

    fun likeSpectatedPlayer() {
        val targetId = _spectatingTargetUserId.value?.trim().orEmpty()
        if (targetId.isBlank()) return
        if (targetId == currentLocalMatchUserId()) return
        if (targetId in _likedInCurrentMatchUserIds.value) {
            _spectatorFeedbackMessage.value = "Already liked this teammate in this match."
            return
        }
        if (_spectatorLikeBusy.value) return
        if (!SupabaseConfig.current().isConfigured && !strictOnlineMode) {
            _spectatorFeedbackMessage.value = "Player Likes backend is unavailable."
            return
        }
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) {
            _spectatorFeedbackMessage.value = "Sign in required to like players."
            return
        }
        vmScope.launch {
            _spectatorLikeBusy.value = true
            when (val res = backendSyncCoordinator.likePlayerProfile(targetId)) {
                is BackendResult.Success -> {
                    val (alreadyLiked, totalLikes) = res.data
                    _likedInCurrentMatchUserIds.value = _likedInCurrentMatchUserIds.value + targetId
                    _friendsList.value = _friendsList.value.map {
                        if (it.userId == targetId) it.copy(likesCount = totalLikes) else it
                    }
                    _spectatorFeedbackMessage.value = if (alreadyLiked) {
                        "Already liked this teammate."
                    } else {
                        "Liked teammate! ($totalLikes)"
                    }
                    if (!alreadyLiked) soundPlayer.play(SoundCue.COIN)
                }
                is BackendResult.Error -> {
                    _spectatorFeedbackMessage.value = res.message.ifBlank { "Unable to like player." }
                }
            }
            _spectatorLikeBusy.value = false
        }
    }

    fun openSpectatorReportDialog() {
        val targetId = _spectatingTargetUserId.value?.trim().orEmpty()
        if (targetId.isBlank() || targetId == currentLocalMatchUserId()) return
        if (targetId in _reportedInCurrentMatchUserIds.value) {
            _spectatorFeedbackMessage.value = "Already reported this teammate for this match."
            return
        }
        clearHeldInputs()
        _spectatorFeedbackMessage.value = null
        _spectatorReportDialogOpen.value = true
    }

    fun dismissSpectatorReportDialog() {
        if (_spectatorReportBusy.value) return
        _spectatorReportDialogOpen.value = false
    }

    fun submitSpectatorReport(reason: PlayerReportReason, details: String) {
        val targetId = _spectatingTargetUserId.value?.trim().orEmpty()
        if (targetId.isBlank() || targetId == currentLocalMatchUserId() || _spectatorReportBusy.value) return
        if (targetId in _reportedInCurrentMatchUserIds.value) {
            _spectatorReportDialogOpen.value = false
            _spectatorFeedbackMessage.value = "Already reported this teammate for this match."
            return
        }
        if (!SupabaseConfig.current().isConfigured && !strictOnlineMode) {
            _spectatorFeedbackMessage.value = "Moderation reporting backend is unavailable."
            return
        }
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) {
            _spectatorFeedbackMessage.value = "Sign in required to submit player reports."
            return
        }
        val matchId = activeMatchIdOrNull()
        vmScope.launch {
            _spectatorReportBusy.value = true
            when (
                val res = backendSyncCoordinator.submitPlayerReport(
                    reportedUserId = targetId,
                    matchId = matchId,
                    reason = reason,
                    details = details
                )
            ) {
                is BackendResult.Success -> {
                    _reportedInCurrentMatchUserIds.value = _reportedInCurrentMatchUserIds.value + targetId
                    _spectatorReportDialogOpen.value = false
                    _spectatorFeedbackMessage.value = res.data.message.ifBlank {
                        "Report submitted for moderation review."
                    }
                    soundPlayer.play(SoundCue.UI_CLICK)
                }
                is BackendResult.Error -> {
                    if (res.code == "ALREADY_REPORTED_IN_MATCH") {
                        _reportedInCurrentMatchUserIds.value = _reportedInCurrentMatchUserIds.value + targetId
                        _spectatorReportDialogOpen.value = false
                    }
                    _spectatorFeedbackMessage.value = res.message.ifBlank { "Unable to submit report." }
                }
            }
            _spectatorReportBusy.value = false
        }
    }

    fun returnToLobbyFromEndedRound() {
        _coopCampaignState.value = _coopCampaignState.value.copy(activeMatch = null)
        goHome(clearRecoveryRecord = true)
    }

    private fun dispatchCoopMatchCompletionSync(
        matchId: String,
        starsEarned: Int,
        heartsRemaining: Int,
        coinsCollected: Int,
        enemiesDefeated: Int,
        bossDefeated: Boolean,
        cratesBurned: Int,
        braziersLit: Int,
        runDurationSeconds: Int
    ) {
        if (!SupabaseConfig.current().isConfigured || !strictOnlineMode) return
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) return
        vmScope.launch {
            val res = backendSyncCoordinator.completeCoopCampaignMatch(
                matchId = matchId,
                starsEarned = starsEarned,
                heartsRemaining = heartsRemaining,
                coinsCollected = coinsCollected,
                enemiesDefeated = enemiesDefeated,
                bossDefeated = bossDefeated,
                cratesBurned = cratesBurned,
                braziersLit = braziersLit,
                runDurationSeconds = runDurationSeconds
            )
            when (res) {
                is BackendResult.Success -> {
                    val (outcome, nextState) = res.data
                    _coopLastOutcome.value = outcome
                    applyCoopCampaignState(nextState)
                    if (outcome.unlockGranted && !outcome.unlockedLevelId.isNullOrBlank()) {
                        _unlockedLevelIds.value = _unlockedLevelIds.value + outcome.unlockedLevelId
                    }
                    updateProgression { prog ->
                        prog.copy(
                            wallet = prog.wallet.copy(
                                coins = outcome.walletCoins ?: (prog.wallet.coins + outcome.coinsGranted),
                                gems = outcome.walletGems ?: (prog.wallet.gems + outcome.gemsGranted)
                            )
                        )
                    }
                    persistCurrentBundle()
                    _coopMatchFeedback.value = if (outcome.unlockGranted && outcome.unlockedLevelId != null) {
                        "Co-op Victory! Next stage unlocked (+${outcome.coinsGranted} coins)."
                    } else if (!outcome.eligibleForUnlock) {
                        "Co-op Victory! Participation rewards earned (+${outcome.coinsGranted} coins; stage locked in your progression)."
                    } else {
                        "Co-op Victory! Rewards earned (+${outcome.coinsGranted} coins)."
                    }
                }
                is BackendResult.Error -> {
                    _coopMatchFeedback.value = res.message
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Stage 1 Batch B: Friends Panel, Requests, Friend Profile & Likes
    // -------------------------------------------------------------------------

    fun openFriendsPanel() {
        _teamPanelExpanded.value = false
        _worldRequestsPanelOpen.value = false
        _friendsPanelOpen.value = true
        _socialFeedbackMessage.value = null
        triggerUiFeedback()
        if (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn) {
            refreshFriendsData(includeSearch = true)
        }
    }

    fun closeFriendsPanel() {
        _friendsPanelOpen.value = false
        _socialFeedbackMessage.value = null
        triggerUiFeedback()
    }

    fun toggleFriendsPanel() {
        if (_friendsPanelOpen.value) closeFriendsPanel() else openFriendsPanel()
    }

    fun clearSocialFeedback() {
        _socialFeedbackMessage.value = null
    }

    fun updateSocialSearchQuery(query: String) {
        _socialSearchQuery.value = query
    }

    fun refreshFriendsData(includeSearch: Boolean = true) {
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) {
            return
        }
        if (strictOnlineMode && !connectivityChecker.isNetworkAvailableNow()) {
            _socialFeedbackMessage.value = offlineConnectErrorMessage()
            return
        }
        vmScope.launch {
            _socialBusy.value = true
            when (val res = backendSyncCoordinator.fetchFriendsSnapshot()) {
                is BackendResult.Success -> applyFriendsSnapshot(res.data)
                is BackendResult.Error -> _socialFeedbackMessage.value = res.message
            }
            if (includeSearch) {
                when (val searchRes = backendSyncCoordinator.searchSocialPlayers(_socialSearchQuery.value)) {
                    is BackendResult.Success -> _socialSearchResults.value = searchRes.data
                    is BackendResult.Error -> Unit
                }
            }
            _socialBusy.value = false
        }
    }

    fun searchSocialPlayers(query: String = _socialSearchQuery.value) {
        _socialSearchQuery.value = query
        if (!requireStrictOnlineForGameplayAction("search players")) return
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return
        vmScope.launch {
            _socialBusy.value = true
            when (val res = backendSyncCoordinator.searchSocialPlayers(query)) {
                is BackendResult.Success -> _socialSearchResults.value = res.data
                is BackendResult.Error -> _socialFeedbackMessage.value = res.message
            }
            _socialBusy.value = false
        }
    }

    fun sendFriendRequest(targetUserId: String) {
        val cleanId = targetUserId.trim()
        if (cleanId.isBlank()) return
        if (!requireStrictOnlineForGameplayAction("send friend request")) return
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return
        vmScope.launch {
            _socialBusy.value = true
            when (val res = backendSyncCoordinator.sendFriendRequest(cleanId)) {
                is BackendResult.Success -> {
                    applyFriendsSnapshot(res.data)
                    _socialFeedbackMessage.value = "Friend request sent!"
                    soundPlayer.play(SoundCue.UI_CLICK)
                }
                is BackendResult.Error -> _socialFeedbackMessage.value = res.message
            }
            _socialBusy.value = false
        }
    }

    fun acceptFriendRequest(requestId: String) {
        respondFriendRequest(requestId, "accept")
    }

    fun rejectFriendRequest(requestId: String) {
        respondFriendRequest(requestId, "reject")
    }

    private fun respondFriendRequest(requestId: String, decision: String) {
        val cleanId = requestId.trim()
        if (cleanId.isBlank()) return
        if (!requireStrictOnlineForGameplayAction("respond to friend request")) return
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return
        vmScope.launch {
            _socialBusy.value = true
            when (val res = backendSyncCoordinator.respondFriendRequest(cleanId, decision)) {
                is BackendResult.Success -> {
                    applyFriendsSnapshot(res.data)
                    _socialFeedbackMessage.value = if (decision == "accept") {
                        "Friend added!"
                    } else {
                        "Friend request declined."
                    }
                    soundPlayer.play(if (decision == "accept") SoundCue.COIN else SoundCue.UI_CLICK)
                }
                is BackendResult.Error -> _socialFeedbackMessage.value = res.message
            }
            _socialBusy.value = false
        }
    }

    fun viewPlayerProfile(targetUserId: String) {
        val cleanId = targetUserId.trim()
        if (cleanId.isBlank()) return
        val selfId = backendSyncCoordinator.sessionManager.current.userId
        if (selfId.isNotBlank() && cleanId == selfId) return

        val cached = findCachedSocialPlayer(cleanId)
        if (cached != null) {
            _inspectedPlayerProfile.value = OtherPlayerProfileDetails(
                userId = cached.userId,
                playerUid = cached.playerUid,
                username = cached.username,
                avatarId = cached.avatarId,
                frameId = cached.frameId,
                titleId = cached.titleId,
                accountLevel = cached.accountLevel,
                totalLevelClears = cached.totalLevelClears,
                likesCount = cached.likesCount,
                isFriend = cached.isFriend,
                incomingRequestId = cached.incomingRequestId,
                outgoingRequestId = cached.outgoingRequestId
            )
        } else {
            val lb = _leaderboardEntries.value.firstOrNull { it.userId == cleanId }
            if (lb != null) {
                _inspectedPlayerProfile.value = OtherPlayerProfileDetails(
                    userId = lb.userId,
                    playerUid = lb.playerUid,
                    username = lb.username,
                    totalXp = lb.score,
                    isFriend = _friendsList.value.any { it.userId == cleanId },
                    incomingRequestId = _incomingFriendRequests.value.firstOrNull { it.sender.userId == cleanId }?.requestId,
                    outgoingRequestId = _outgoingFriendRequests.value.firstOrNull { it.receiver.userId == cleanId }?.requestId
                )
            }
        }
        triggerUiFeedback()

        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) {
            return
        }
        if (strictOnlineMode && !connectivityChecker.isNetworkAvailableNow()) {
            _socialFeedbackMessage.value = offlineConnectErrorMessage()
            return
        }
        vmScope.launch {
            _inspectedPlayerBusy.value = true
            when (val res = backendSyncCoordinator.fetchOtherPlayerProfile(cleanId)) {
                is BackendResult.Success -> _inspectedPlayerProfile.value = res.data
                is BackendResult.Error -> _socialFeedbackMessage.value = res.message
            }
            _inspectedPlayerBusy.value = false
        }
    }

    fun dismissPlayerProfile() {
        _inspectedPlayerProfile.value = null
        _inspectedPlayerBusy.value = false
    }

    fun deleteFriend(targetUserId: String) {
        val cleanId = targetUserId.trim()
        if (cleanId.isBlank()) return
        if (!requireStrictOnlineForGameplayAction("delete friend")) return
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return
        vmScope.launch {
            _socialBusy.value = true
            _inspectedPlayerBusy.value = true
            when (val res = backendSyncCoordinator.deleteFriend(cleanId)) {
                is BackendResult.Success -> {
                    applyFriendsSnapshot(res.data)
                    _inspectedPlayerProfile.value = _inspectedPlayerProfile.value?.let { cur ->
                        if (cur.userId == cleanId) cur.copy(
                            isFriend = false,
                            incomingRequestId = null,
                            outgoingRequestId = null
                        ) else cur
                    }
                    _socialFeedbackMessage.value = "Friend removed."
                    soundPlayer.play(SoundCue.UI_CLICK)
                }
                is BackendResult.Error -> _socialFeedbackMessage.value = res.message
            }
            _socialBusy.value = false
            _inspectedPlayerBusy.value = false
        }
    }

    fun likeInspectedPlayer(targetUserId: String) {
        val cleanId = targetUserId.trim()
        if (cleanId.isBlank()) return
        if (!requireStrictOnlineForGameplayAction("like player profile")) return
        if (!SupabaseConfig.current().isConfigured || !backendSyncCoordinator.sessionManager.current.isSignedIn) return
        vmScope.launch {
            _inspectedPlayerBusy.value = true
            when (val res = backendSyncCoordinator.likePlayerProfile(cleanId)) {
                is BackendResult.Success -> {
                    val (alreadyLiked, totalLikes) = res.data
                    _inspectedPlayerProfile.value = _inspectedPlayerProfile.value?.let { cur ->
                        if (cur.userId == cleanId) cur.copy(likesCount = totalLikes, likedByMe = true) else cur
                    }
                    _friendsList.value = _friendsList.value.map {
                        if (it.userId == cleanId) it.copy(likesCount = totalLikes) else it
                    }
                    _socialSearchResults.value = _socialSearchResults.value.map {
                        if (it.userId == cleanId) it.copy(likesCount = totalLikes) else it
                    }
                    _socialFeedbackMessage.value = if (alreadyLiked) {
                        "You already liked this player."
                    } else {
                        "Liked player profile!"
                    }
                    if (!alreadyLiked) soundPlayer.play(SoundCue.COIN)
                }
                is BackendResult.Error -> _socialFeedbackMessage.value = res.message
            }
            _inspectedPlayerBusy.value = false
        }
    }

    private fun findCachedSocialPlayer(userId: String): SocialPlayerSummary? {
        return _friendsList.value.firstOrNull { it.userId == userId }
            ?: _socialSearchResults.value.firstOrNull { it.userId == userId }
            ?: _incomingFriendRequests.value.firstOrNull { it.sender.userId == userId }?.sender
            ?: _outgoingFriendRequests.value.firstOrNull { it.receiver.userId == userId }?.receiver
    }

    private fun applyFriendsSnapshot(snapshot: FriendsSnapshot) {
        _friendsList.value = snapshot.friends
        _incomingFriendRequests.value = snapshot.incomingRequests
        _outgoingFriendRequests.value = snapshot.outgoingRequests

        val friendIds = snapshot.friends.map { it.userId }.toSet()
        val incomingMap = snapshot.incomingRequests.associate { it.sender.userId to it.requestId }
        val outgoingMap = snapshot.outgoingRequests.associate { it.receiver.userId to it.requestId }

        _socialSearchResults.value = _socialSearchResults.value.map { item ->
            item.copy(
                isFriend = item.userId in friendIds,
                incomingRequestId = incomingMap[item.userId],
                outgoingRequestId = outgoingMap[item.userId]
            )
        }
        _inspectedPlayerProfile.value = _inspectedPlayerProfile.value?.let { cur ->
            val friendMatch = snapshot.friends.firstOrNull { it.userId == cur.userId }
            cur.copy(
                isFriend = cur.userId in friendIds,
                incomingRequestId = incomingMap[cur.userId],
                outgoingRequestId = outgoingMap[cur.userId],
                likesCount = friendMatch?.likesCount ?: cur.likesCount
            )
        }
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
        if (!requireStrictOnlineForGameplayAction("claim daily login")) return false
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
        if (!requireStrictOnlineForGameplayAction("claim daily mission")) return false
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
        if (!requireStrictOnlineForGameplayAction("claim mail reward")) return false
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
        if (!requireStrictOnlineForGameplayAction("claim all mail")) return 0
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
    // Strict Online-Only Startup, Session Restoration & Auth Flows
    // -------------------------------------------------------------------------

    private fun isActiveAuthenticatedScreen(mode: GameScreenMode): Boolean = when (mode) {
        GameScreenMode.HOME,
        GameScreenMode.MODE_SELECT,
        GameScreenMode.CAMPAIGN_LEVEL_SELECT,
        GameScreenMode.RANDOM_PLAY_ENTRY,
        GameScreenMode.PROFILE,
        GameScreenMode.CHARACTERS,
        GameScreenMode.INVENTORY,
        GameScreenMode.EVENTS,
        GameScreenMode.MAIL,
        GameScreenMode.LEVEL_LOADING,
        GameScreenMode.PLAYING -> true
        else -> false
    }

    private fun offlineConnectErrorMessage(): String =
        "Unable to connect to Dragon King servers. Please check your internet connection and try again."

    private fun handleRuntimeDisconnect(detail: String? = null) {
        if (_isMultiplayerMatchActive.value) {
            onUnexpectedDisconnectDetected(detail)
        } else if (_screenMode.value == GameScreenMode.PLAYING) {
            _isPaused.value = true
            clearHeldInputs()
        }
        val current = _connectionLostState.value
        if (current == null || (!current.requiresReauth)) {
            _connectionLostState.value = ConnectionLostUiState(
                message = offlineConnectErrorMessage(),
                isRetrying = false,
                errorDetail = detail,
                requiresReauth = false
            )
        }
    }

    private suspend fun handleConfirmedSessionExpired(message: String) {
        if (_screenMode.value == GameScreenMode.PLAYING && !_isMultiplayerMatchActive.value) {
            _isPaused.value = true
            clearHeldInputs()
        }
        _connectionLostState.value = null
        logoutAccountInternal(statusNotice = message)
    }

    fun retryActiveConnection() {
        val currentLost = _connectionLostState.value ?: ConnectionLostUiState()
        if (currentLost.isRetrying) return
        if (currentLost.requiresReauth) {
            vmScope.launch {
                logoutAccountInternal(statusNotice = currentLost.message)
            }
            return
        }
        _connectionLostState.value = currentLost.copy(isRetrying = true, errorDetail = null)
        vmScope.launch {
            verifyActiveSessionAndConnection(syncOnSuccess = true)
            val rec = activeMatchRecoveryStore.load()
            if (_connectionLostState.value == null && rec != null && !rec.explicitLeft) {
                attemptAutoReconnectNow()
            }
        }
    }

    private suspend fun verifyActiveSessionAndConnection(syncOnSuccess: Boolean) {
        if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
            handleRuntimeDisconnect("No active internet connection.")
            return
        }
        when (val health = backendSyncCoordinator.client.checkServerReachable()) {
            is BackendResult.Error -> {
                handleRuntimeDisconnect(health.message)
                return
            }
            is BackendResult.Success -> Unit
        }
        val session = backendSyncCoordinator.sessionManager.current
        if (!session.isSignedIn) {
            handleConfirmedSessionExpired("No active server session. Please sign in again.")
            return
        }
        when (val validated = backendSyncCoordinator.client.validateOrRefreshSession()) {
            is BackendResult.Error -> {
                if (validated.code == "SESSION_EXPIRED" || (!validated.isNetworkError && validated.httpStatus in listOf(401, 403))) {
                    handleConfirmedSessionExpired(validated.message)
                } else {
                    handleRuntimeDisconnect(validated.message)
                }
                return
            }
            is BackendResult.Success -> {
                if (syncOnSuccess) {
                    val syncRes = backendSyncCoordinator.fetchBootstrap(
                        currentBundle = currentBundleSnapshot(),
                        deviceId = _profileStats.value.playerId.ifBlank { "android_device" },
                        appVersion = com.dragonking.android.BuildConfig.VERSION_NAME
                    )
                    when (syncRes) {
                        is BackendResult.Success -> applyHydratedBootstrap(syncRes.data)
                        is BackendResult.Error -> {
                            if (syncRes.code == "SESSION_EXPIRED" || (!syncRes.isNetworkError && syncRes.httpStatus in listOf(401, 403))) {
                                handleConfirmedSessionExpired(syncRes.message)
                                return
                            } else {
                                handleRuntimeDisconnect(syncRes.message)
                                return
                            }
                        }
                    }
                }
                _connectionLostState.value = null
            }
        }
    }

    fun beginStartupFlow() {
        startupJob?.cancel()
        startupJob = vmScope.launch {
            _screenMode.value = GameScreenMode.STARTUP_BLACK
            _heavenLogoAlpha.value = 0f
            _startupBannerState.value = StartupBannerUiState(isInitializing = true, errorMessage = null)
            _mainLoadingState.value = MainLoadingUiState()
            _connectionLostState.value = null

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

            // Stage 3: Dragon King Banner Screen + Core System & Backend Connectivity Initialization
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

        if (strictOnlineMode) {
            if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
                _startupBannerState.value = StartupBannerUiState(
                    isInitializing = false,
                    errorMessage = offlineConnectErrorMessage()
                )
                return
            }
            when (backendSyncCoordinator.client.checkServerReachable()) {
                is BackendResult.Error -> {
                    _startupBannerState.value = StartupBannerUiState(
                        isInitializing = false,
                        errorMessage = offlineConnectErrorMessage()
                    )
                    return
                }
                is BackendResult.Success -> Unit
            }
        }

        _startupBannerState.value = StartupBannerUiState(isInitializing = false, errorMessage = null)

        // Stage 4: Main Game Loading Screen (real 0%-100% progress + strict online session restore)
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

        if (strictOnlineMode) {
            if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
                _mainLoadingState.value = _mainLoadingState.value.copy(
                    isComplete = false,
                    errorMessage = offlineConnectErrorMessage()
                )
                return
            }
            when (backendSyncCoordinator.client.checkServerReachable()) {
                is BackendResult.Error -> {
                    _mainLoadingState.value = _mainLoadingState.value.copy(
                        isComplete = false,
                        errorMessage = offlineConnectErrorMessage()
                    )
                    return
                }
                is BackendResult.Success -> Unit
            }
        }

        val session = backendSyncCoordinator.sessionManager.load()
        if (!session.isSignedIn) {
            _screenMode.value = GameScreenMode.AUTH_SELECTION
            return
        }

        // Strict session validation & refresh: never wipe tokens on network loss
        when (val validated = backendSyncCoordinator.client.validateOrRefreshSession()) {
            is BackendResult.Error -> {
                if (validated.code == "SESSION_EXPIRED" || (!validated.isNetworkError && validated.httpStatus in listOf(401, 403))) {
                    logoutAccountInternal(statusNotice = validated.message)
                } else {
                    _mainLoadingState.value = _mainLoadingState.value.copy(
                        isComplete = false,
                        errorMessage = offlineConnectErrorMessage()
                    )
                }
                return
            }
            is BackendResult.Success -> {
                val bootstrap = backendSyncCoordinator.fetchBootstrap(
                    currentBundle = currentBundleSnapshot(),
                    deviceId = _profileStats.value.playerId.ifBlank { "android_device" },
                    appVersion = com.dragonking.android.BuildConfig.VERSION_NAME
                )
                when (bootstrap) {
                    is BackendResult.Error -> {
                        if (bootstrap.code == "SESSION_EXPIRED" || (!bootstrap.isNetworkError && bootstrap.httpStatus in listOf(401, 403))) {
                            logoutAccountInternal(statusNotice = bootstrap.message)
                        } else {
                            _mainLoadingState.value = _mainLoadingState.value.copy(
                                isComplete = false,
                                errorMessage = offlineConnectErrorMessage()
                            )
                        }
                        return
                    }
                    is BackendResult.Success -> {
                        applyHydratedBootstrap(bootstrap.data)
                        val hydratedAcc = bootstrap.data.bundle.account
                        val verifiedSession = validated.data
                        if (!hydratedAcc.usernameClaimed && verifiedSession.accountType != "GUEST") {
                            _screenMode.value = GameScreenMode.AUTH_SELECTION
                            if (verifiedSession.accountType == "GOOGLE" || hydratedAcc.authProvider == AuthProvider.GOOGLE) {
                                _googleUsernamePrompt.value = GoogleUsernamePromptState(visible = true)
                            } else {
                                _heavenOtpState.value = HeavenOtpFlowState(
                                    visible = true,
                                    isUpgradeFromGuest = false,
                                    step = HeavenOtpStep.USERNAME_CREATION,
                                    emailInput = verifiedSession.email
                                )
                            }
                            return
                        }
                        val reconnected = attemptAutoReconnectNow()
                        if (!reconnected) {
                            _screenMode.value = GameScreenMode.HOME
                        }
                    }
                }
            }
        }
    }

    fun selectContinueAsGuest() {
        signInAsGuestOnline()
    }

    fun signInAsGuestOnline() {
        if (_authActionBusy.value) return
        if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
            _authActionError.value = offlineConnectErrorMessage()
            return
        }
        clearAuthFeedback()
        _authActionBusy.value = true
        vmScope.launch {
            when (val anon = backendSyncCoordinator.client.signInAnonymouslyAsGuest()) {
                is BackendResult.Success -> {
                    val bootstrap = backendSyncCoordinator.fetchBootstrap(
                        currentBundle = playerDataRepository.defaultInitialBundle(),
                        deviceId = _profileStats.value.playerId.ifBlank { "android_device" },
                        appVersion = com.dragonking.android.BuildConfig.VERSION_NAME
                    )
                    when (bootstrap) {
                        is BackendResult.Success -> {
                            applyHydratedBootstrap(bootstrap.data)
                            _screenMode.value = GameScreenMode.HOME
                            triggerUiFeedback()
                        }
                        is BackendResult.Error -> {
                            backendSyncCoordinator.sessionManager.clear()
                            _authActionError.value = bootstrap.message.ifBlank { offlineConnectErrorMessage() }
                        }
                    }
                }
                is BackendResult.Error -> {
                    _authActionError.value = anon.message.ifBlank { offlineConnectErrorMessage() }
                }
            }
            _authActionBusy.value = false
        }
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
        signInAsGuestOnline()
        return true
    }

    fun selectMode(mode: GamePlayMode) {
        _selectedMode.value = mode
    }

    fun selectLevel(levelId: String) {
        if (LevelRegistry.all.none { it.config.id == levelId }) return
        if (!_teamState.value.teamId.isNullOrBlank() && !isCurrentPlayerTeamLeader()) {
            _coopMatchFeedback.value = "Only the Team Leader can select the campaign level."
            return
        }
        if (levelId !in _unlockedLevelIds.value) {
            _coopMatchFeedback.value = "Selected campaign level is locked."
            return
        }
        _selectedLevelId.value = levelId
        _coopMatchFeedback.value = null
        if (!_teamState.value.teamId.isNullOrBlank() &&
            strictOnlineMode &&
            SupabaseConfig.current().isConfigured &&
            backendSyncCoordinator.sessionManager.current.isSignedIn
        ) {
            vmScope.launch {
                when (val res = backendSyncCoordinator.selectCoopCampaignLevel(levelId)) {
                    is BackendResult.Success -> applyCoopCampaignState(res.data)
                    is BackendResult.Error -> _coopMatchFeedback.value = res.message
                }
            }
        } else {
            syncEquipmentSelectionAsync(selectedLevelId = levelId)
        }
    }

    fun startGame() {
        if (!requireStrictOnlineForGameplayAction("start stage")) return
        val inTeam = !_teamState.value.teamId.isNullOrBlank()
        if (inTeam && !isCurrentPlayerTeamLeader()) {
            _coopMatchFeedback.value = "Only the Team Leader can start the campaign match."
            return
        }
        if (_coopCampaignState.value.activeMatch?.status in listOf("PREPARING", "ACTIVE")) {
            _coopMatchFeedback.value = "You are already in an active campaign match."
            return
        }
        val shouldUseRemoteCoop = (_teamMode.value != TeamMode.SOLO || inTeam) &&
            strictOnlineMode &&
            SupabaseConfig.current().isConfigured &&
            backendSyncCoordinator.sessionManager.current.isSignedIn
        if (shouldUseRemoteCoop) {
            startAuthoritativeCoopMatch()
            return
        }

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
        if (_isMultiplayerMatchActive.value) {
            engine.configureMaxHearts(computeServerValidatedMaxHearts())
        }
        val activeCoopId = _coopCampaignState.value.activeMatch?.matchId
        val activePvpId = _pvpState.value.activeMatch
            ?.takeIf { it.status == PvpMatchStatus.ACTIVE }
            ?.matchId
        val stage5Mode = when {
            activePvpId != null -> Stage5ModeKind.PVP
            activeCoopId != null -> Stage5ModeKind.COOP
            else -> Stage5ModeKind.CAMPAIGN
        }
        val cfg = _stage5Config.value
        activitySyncAccumSeconds = 0f
        activityTracker.beginSession(
            sessionKey = activePvpId?.let { "pvp_$it" }
                ?: activeCoopId?.let { "coop_$it" }
                ?: "run_${UUID.randomUUID()}",
            modeKind = stage5Mode,
            levelId = engine.currentLevel.config.id,
            pvpMatchId = activePvpId,
            campaignMatchId = activeCoopId,
            spawnX = engine.spawnX,
            warningSeconds = cfg.afkWarningSeconds,
            thresholdSeconds = cfg.afkThresholdSeconds
        )
        _afkWarningActive.value = false
        _afkCountdownSeconds.value = 0

        _isPaused.value = false
        _settingsOpen.value = false
        _hudEditorOpen.value = false
        _nextLevelNotice.value = false
        _hudState.value = engine.getHudSnapshot()
        _screenMode.value = GameScreenMode.PLAYING
        networkConnectionManager.onGameplaySessionStarted()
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

    fun goHome(clearRecoveryRecord: Boolean = true) {
        levelLoadJob?.cancel()
        if (activityTracker.hasPendingContributionData()) {
            submitCurrentActivityContributionAsync()
        }
        activityTracker.clear()
        _afkWarningActive.value = false
        _afkCountdownSeconds.value = 0
        networkConnectionManager.onGameplaySessionEnded()
        if (clearRecoveryRecord) {
            activeMatchRecoveryStore.markExplicitLeaveAndClear()
            onCleanupMatchVoiceSession()
        }
        _isMultiplayerMatchActive.value = false
        _leaveMatchDialogVisible.value = false
        _disconnectProtectionActive.value = false
        _disconnectProtectionUntilIso.value = null
        _isSpectating.value = false
        _spectatingTargetUserId.value = null
        _roundResult.value = null
        _matchLifecycleState.value = null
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
        if (!next) {
            _leaveMatchDialogVisible.value = false
        }
        if (next) {
            clearHeldInputs()
            if (hasLoadedInitialProgression || userModifiedProgression || userModifiedProfileStats || userModifiedStarsOrLevels) {
                persistCurrentBundle()
            }
        }
    }

    fun resumeGame() {
        _leaveMatchDialogVisible.value = false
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
        if (_isMultiplayerMatchActive.value) return
        engine.resetLevel()
        runHadDeath = false
        val cfg = _stage5Config.value
        activitySyncAccumSeconds = 0f
        activityTracker.beginSession(
            sessionKey = "run_${UUID.randomUUID()}",
            modeKind = Stage5ModeKind.CAMPAIGN,
            levelId = engine.currentLevel.config.id,
            spawnX = engine.spawnX,
            warningSeconds = cfg.afkWarningSeconds,
            thresholdSeconds = cfg.afkThresholdSeconds
        )
        _afkWarningActive.value = false
        _afkCountdownSeconds.value = 0
        clearHeldInputs()
        _isPaused.value = false
        _settingsOpen.value = false
        _hudEditorOpen.value = false
        _nextLevelNotice.value = false
        _hudState.value = engine.getHudSnapshot()
    }

    fun retryFromDefeat() {
        if (_isMultiplayerMatchActive.value) return
        engine.respawnAtCheckpoint()
        clearHeldInputs()
        _isPaused.value = false
        _settingsOpen.value = false
        _hudEditorOpen.value = false
        _nextLevelNotice.value = false
        _hudState.value = engine.getHudSnapshot()
    }

    fun playNextLevel() {
        if (!requireStrictOnlineForGameplayAction("advance to next stage")) return
        val activeCoop = _coopCampaignState.value.activeMatch
        if (activeCoop != null && strictOnlineMode) {
            // In co-op mode, only unlocked next stage (decided by server snapshot) can be entered by Team Leader
            if (!isCurrentPlayerTeamLeader()) {
                _coopMatchFeedback.value = "Only the Team Leader can select the next campaign stage."
                return
            }
            val next = LevelRegistry.nextLevelAfter(engine.currentLevel.config.id)
            if (next != null && next.config.id in _unlockedLevelIds.value) {
                _selectedLevelId.value = next.config.id
                goHome()
            } else {
                _nextLevelNotice.value = true
            }
            return
        }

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

    private fun requireStrictOnlineForGameplayAction(actionLabel: String): Boolean {
        if (!strictOnlineMode) return true
        if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
            handleRuntimeDisconnect("Network unavailable during $actionLabel.")
            _liveOpsFeedback.value = "Internet connection required to $actionLabel."
            return false
        }
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) {
            _liveOpsFeedback.value = "Sign in online required to $actionLabel."
            return false
        }
        return true
    }

    private suspend fun applyHydratedBootstrap(hydrated: com.dragonking.android.backend.BootstrapHydrationResult) {
        _remoteCatalogSnapshot.value = hydrated.remoteCatalog
        _authMetaInfo.value = hydrated.authMeta
        applyLoadedBundle(
            loaded = hydrated.bundle,
            mergeWithPendingChanges = false,
            overwriteAccountFromServer = true
        )
        runCatching { playerDataRepository.saveBundleAwait(hydrated.bundle) }
        val pending = runCatching { backendSyncCoordinator.pendingCount() }.getOrDefault(0)
        _cloudSyncStatus.value = CloudSyncStatus(
            isConfigured = SupabaseConfig.current().isConfigured,
            isSyncing = false,
            pendingQueueCount = pending,
            lastSyncEpochMillis = System.currentTimeMillis(),
            lastSyncMessage = "Synced (${hydrated.remoteCatalog.storeOffers.size} store offers)"
        )
        if (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn) {
            refreshFriendsData(includeSearch = false)
            refreshWorldRequests()
        }
    }

    private fun scheduleSettingsCloudSync(settings: GameSettings) {
        if (!SupabaseConfig.current().isConfigured || !strictOnlineMode) return
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) return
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
        if (!SupabaseConfig.current().isConfigured || !strictOnlineMode) return
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) return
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
        if (!SupabaseConfig.current().isConfigured || !strictOnlineMode) return
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) return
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
            when (res) {
                is BackendResult.Success -> applyServerMutationEnvelope(res.data)
                is BackendResult.Error -> {
                    if (res.isNetworkError) handleRuntimeDisconnect(res.message)
                }
            }
            refreshPendingSyncCount()
        }
    }

    private fun dispatchClaimRewardAsync(source: String, targetId: String) {
        if (!SupabaseConfig.current().isConfigured || !strictOnlineMode) return
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) return
        vmScope.launch {
            val body = JSONObject()
                .put("reward_source", source)
                .put("target_id", targetId)
                .put("idempotency_key", "$source:$targetId:${UUID.randomUUID()}")
            val res = backendSyncCoordinator.client.invokeFunction("claim-reward", body)
            when (res) {
                is BackendResult.Success -> applyServerMutationEnvelope(res.data)
                is BackendResult.Error -> {
                    if (res.isNetworkError) {
                        handleRuntimeDisconnect(res.message)
                    } else if (res.code == "SESSION_EXPIRED" || res.httpStatus in listOf(401, 403)) {
                        handleConfirmedSessionExpired(res.message)
                    }
                }
            }
            refreshPendingSyncCount()
        }
    }

    private fun dispatchMailClaimAsync(mailId: String) {
        if (!SupabaseConfig.current().isConfigured || !strictOnlineMode) return
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) return
        vmScope.launch {
            val body = JSONObject()
                .put("mail_id", mailId)
                .put("idempotency_key", "mail:$mailId")
            val res = backendSyncCoordinator.client.invokeFunction("claim-mail-attachment", body)
            when (res) {
                is BackendResult.Success -> applyServerMutationEnvelope(res.data)
                is BackendResult.Error -> {
                    if (res.isNetworkError) {
                        handleRuntimeDisconnect(res.message)
                    } else if (res.code == "SESSION_EXPIRED" || res.httpStatus in listOf(401, 403)) {
                        handleConfirmedSessionExpired(res.message)
                    }
                }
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
                lastSyncMessage = "Backend not configured"
            )
            return
        }
        if (!connectivityChecker.isNetworkAvailableNow()) {
            handleRuntimeDisconnect("Offline during manual cloud sync.")
            _cloudSyncStatus.value = _cloudSyncStatus.value.copy(
                isConfigured = true,
                isSyncing = false,
                lastSyncMessage = "No internet connection"
            )
            return
        }
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) {
            _cloudSyncStatus.value = _cloudSyncStatus.value.copy(
                isConfigured = true,
                isSyncing = false,
                lastSyncMessage = "Authentication required"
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
                appVersion = com.dragonking.android.BuildConfig.VERSION_NAME
            )
            val pending = runCatching { backendSyncCoordinator.pendingCount() }.getOrDefault(0)
            when (res) {
                is BackendResult.Success -> applyHydratedBootstrap(res.data)
                is BackendResult.Error -> {
                    if (res.code == "SESSION_EXPIRED" || (!res.isNetworkError && res.httpStatus in listOf(401, 403))) {
                        handleConfirmedSessionExpired(res.message)
                    } else {
                        _cloudSyncStatus.value = _cloudSyncStatus.value.copy(
                            isConfigured = true,
                            isSyncing = false,
                            pendingQueueCount = pending,
                            lastSyncMessage = "Sync failed: ${res.message}"
                        )
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // HEAVEN 3-Step 8-Digit Email OTP Flow (Login, Signup & Guest Upgrade)
    // -------------------------------------------------------------------------

    fun openHeavenOtpPopup(isUpgradeFromGuest: Boolean = false) {
        if (isUpgradeFromGuest && !backendSyncCoordinator.sessionManager.current.isSignedIn) {
            _authActionError.value = "Active server session required to upgrade Guest account."
            return
        }
        clearAuthFeedback()
        heavenOtpSessionToken++
        heavenOtpJob?.cancel()
        otpCooldownJob?.cancel()
        _heavenOtpState.value = HeavenOtpFlowState(
            visible = true,
            isUpgradeFromGuest = isUpgradeFromGuest,
            step = HeavenOtpStep.EMAIL_ENTRY
        )
    }

    fun closeHeavenOtpPopup() {
        heavenOtpSessionToken++
        heavenOtpJob?.cancel()
        otpCooldownJob?.cancel()
        _heavenOtpState.value = HeavenOtpFlowState()
        clearAuthFeedback()
    }

    fun updateHeavenEmailInput(rawEmail: String) {
        _heavenOtpState.value = _heavenOtpState.value.copy(
            emailInput = rawEmail,
            errorMessage = null
        )
    }

    fun submitHeavenEmailOtpRequest() {
        val state = _heavenOtpState.value
        if (state.isBusy) return
        val email = state.emailInput.trim()
        if (email.isBlank() || !email.contains("@") || !email.substringAfter("@").contains(".")) {
            _heavenOtpState.value = state.copy(errorMessage = "Enter a valid email address.")
            return
        }
        if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
            _heavenOtpState.value = state.copy(errorMessage = offlineConnectErrorMessage())
            return
        }
        val opToken = heavenOtpSessionToken
        _heavenOtpState.value = state.copy(isBusy = true, errorMessage = null, statusMessage = null)
        heavenOtpJob?.cancel()
        heavenOtpJob = vmScope.launch {
            val res = if (state.isUpgradeFromGuest) {
                backendSyncCoordinator.client.sendGuestUpgradeEmailOtp(email)
            } else {
                backendSyncCoordinator.client.sendHeavenEmailOtp(email)
            }
            if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
            when (res) {
                is BackendResult.Success -> {
                    val masked = EmailMasker.mask(email).ifBlank { email }
                    _heavenOtpState.value = _heavenOtpState.value.copy(
                        step = HeavenOtpStep.OTP_VERIFY,
                        otpDigits = List(8) { "" },
                        isBusy = false,
                        errorMessage = null,
                        statusMessage = "Enter the 8-digit verification code sent to $masked."
                    )
                    startOtpResendCooldown(60)
                }
                is BackendResult.Error -> {
                    _heavenOtpState.value = _heavenOtpState.value.copy(
                        isBusy = false,
                        errorMessage = res.message
                    )
                }
            }
        }
    }

    fun resendHeavenEmailOtp() {
        val state = _heavenOtpState.value
        if (state.isBusy || state.resendCooldownSeconds > 0) return
        val email = state.emailInput.trim()
        if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
            _heavenOtpState.value = state.copy(errorMessage = offlineConnectErrorMessage())
            return
        }
        val opToken = heavenOtpSessionToken
        _heavenOtpState.value = state.copy(isBusy = true, errorMessage = null)
        heavenOtpJob?.cancel()
        heavenOtpJob = vmScope.launch {
            val res = if (state.isUpgradeFromGuest) {
                backendSyncCoordinator.client.sendGuestUpgradeEmailOtp(email)
            } else {
                backendSyncCoordinator.client.sendHeavenEmailOtp(email)
            }
            if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
            when (res) {
                is BackendResult.Success -> {
                    val masked = EmailMasker.mask(email).ifBlank { email }
                    _heavenOtpState.value = _heavenOtpState.value.copy(
                        isBusy = false,
                        errorMessage = null,
                        statusMessage = "A new 8-digit verification code was sent to $masked."
                    )
                    startOtpResendCooldown(60)
                }
                is BackendResult.Error -> {
                    _heavenOtpState.value = _heavenOtpState.value.copy(
                        isBusy = false,
                        errorMessage = res.message
                    )
                }
            }
        }
    }

    fun updateHeavenOtpDigit(index: Int, rawInput: String) {
        if (index !in 0..7) return
        val digitsOnly = rawInput.filter { it.isDigit() }
        if (digitsOnly.length >= 2) {
            pasteHeavenOtpCode(digitsOnly, startIndex = if (digitsOnly.length >= 8) 0 else index)
            return
        }
        val nextDigits = _heavenOtpState.value.otpDigits.toMutableList()
        nextDigits[index] = digitsOnly.take(1)
        _heavenOtpState.value = _heavenOtpState.value.copy(
            otpDigits = nextDigits,
            errorMessage = null
        )
    }

    fun pasteHeavenOtpCode(rawCode: String, startIndex: Int = 0) {
        val digitsOnly = rawCode.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return
        val nextDigits = _heavenOtpState.value.otpDigits.toMutableList()
        val effectiveStart = if (digitsOnly.length >= 8) 0 else startIndex.coerceIn(0, 7)
        for (i in digitsOnly.indices) {
            val targetIdx = effectiveStart + i
            if (targetIdx in 0..7) {
                nextDigits[targetIdx] = digitsOnly[i].toString()
            }
        }
        _heavenOtpState.value = _heavenOtpState.value.copy(
            otpDigits = nextDigits,
            errorMessage = null
        )
    }

    fun submitHeavenOtpVerification() {
        val state = _heavenOtpState.value
        if (state.isBusy) return
        val code = state.otpCode
        if (code.length != 8 || !code.all { it.isDigit() }) {
            _heavenOtpState.value = state.copy(errorMessage = "Enter the complete 8-digit verification code.")
            return
        }
        if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
            _heavenOtpState.value = state.copy(errorMessage = offlineConnectErrorMessage())
            return
        }
        val email = state.emailInput.trim()
        val opToken = heavenOtpSessionToken
        _heavenOtpState.value = state.copy(isBusy = true, errorMessage = null)
        heavenOtpJob?.cancel()
        heavenOtpJob = vmScope.launch {
            if (state.isUpgradeFromGuest) {
                when (val upgradeRes = backendSyncCoordinator.client.verifyGuestUpgradeEmailOtp(email, code)) {
                    is BackendResult.Success -> {
                        if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
                        val bootstrap = backendSyncCoordinator.fetchBootstrap(
                            currentBundle = currentBundleSnapshot(),
                            deviceId = _profileStats.value.playerId.ifBlank { "android_device" },
                            appVersion = com.dragonking.android.BuildConfig.VERSION_NAME
                        )
                        if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
                        if (bootstrap is BackendResult.Success) {
                            applyHydratedBootstrap(bootstrap.data)
                        } else {
                            val updatedAcc = _guestAccount.value.copy(
                                authProvider = AuthProvider.EMAIL,
                                maskedEmail = upgradeRes.data.resolveMaskedEmail()
                            )
                            _guestAccount.value = updatedAcc
                            playerDataRepository.saveBundleAwait(currentBundleSnapshot())
                        }
                        otpCooldownJob?.cancel()
                        _heavenOtpState.value = HeavenOtpFlowState()
                        _authActionMessage.value = "Guest account upgraded to HEAVEN Email (${EmailMasker.mask(email)})!"
                        triggerUiFeedback()
                    }
                    is BackendResult.Error -> {
                        if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
                        _heavenOtpState.value = _heavenOtpState.value.copy(
                            isBusy = false,
                            errorMessage = upgradeRes.message
                        )
                    }
                }
                return@launch
            }

            when (val verifyRes = backendSyncCoordinator.client.verifyHeavenEmailOtp(email, code)) {
                is BackendResult.Success -> {
                    if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
                    val bootstrap = backendSyncCoordinator.fetchBootstrap(
                        currentBundle = playerDataRepository.defaultInitialBundle(),
                        deviceId = _profileStats.value.playerId.ifBlank { "android_device" },
                        appVersion = com.dragonking.android.BuildConfig.VERSION_NAME
                    )
                    if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
                    when (bootstrap) {
                        is BackendResult.Success -> {
                            applyHydratedBootstrap(bootstrap.data)
                            otpCooldownJob?.cancel()
                            if (bootstrap.data.bundle.account.usernameClaimed) {
                                _heavenOtpState.value = HeavenOtpFlowState()
                                _screenMode.value = GameScreenMode.HOME
                                triggerUiFeedback()
                            } else {
                                _heavenOtpState.value = _heavenOtpState.value.copy(
                                    step = HeavenOtpStep.USERNAME_CREATION,
                                    isBusy = false,
                                    errorMessage = null,
                                    statusMessage = "Email verified! Choose your unique Dragon King username."
                                )
                            }
                        }
                        is BackendResult.Error -> {
                            _heavenOtpState.value = _heavenOtpState.value.copy(
                                isBusy = false,
                                errorMessage = bootstrap.message.ifBlank { offlineConnectErrorMessage() }
                            )
                        }
                    }
                }
                is BackendResult.Error -> {
                    if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
                    _heavenOtpState.value = _heavenOtpState.value.copy(
                        isBusy = false,
                        errorMessage = verifyRes.message
                    )
                }
            }
        }
    }

    fun updateHeavenUsernameInput(rawInput: String) {
        _heavenOtpState.value = _heavenOtpState.value.copy(
            usernameInput = rawInput,
            errorMessage = null
        )
    }

    fun submitHeavenUsernameCreation() {
        val state = _heavenOtpState.value
        if (state.isBusy) return
        val candidate = state.usernameInput.trim()
        val formatCheck = GuestAccountValidator.validateUsername(candidate)
        if (!formatCheck.isValid) {
            _heavenOtpState.value = state.copy(errorMessage = formatCheck.errorOrNull ?: "Invalid username.")
            return
        }
        if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
            _heavenOtpState.value = state.copy(errorMessage = offlineConnectErrorMessage())
            return
        }
        val opToken = heavenOtpSessionToken
        _heavenOtpState.value = state.copy(isBusy = true, errorMessage = null)
        heavenOtpJob?.cancel()
        heavenOtpJob = vmScope.launch {
            when (val availRes = backendSyncCoordinator.client.checkUsernameAvailable(candidate)) {
                is BackendResult.Error -> {
                    if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
                    _heavenOtpState.value = _heavenOtpState.value.copy(
                        isBusy = false,
                        errorMessage = availRes.message
                    )
                    return@launch
                }
                is BackendResult.Success -> {
                    if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
                    if (!availRes.data.first) {
                        _heavenOtpState.value = _heavenOtpState.value.copy(
                            isBusy = false,
                            errorMessage = availRes.data.second ?: "This username is already taken."
                        )
                        return@launch
                    }
                }
            }
            when (val claimRes = backendSyncCoordinator.client.claimUsername(candidate, provider = "heaven")) {
                is BackendResult.Error -> {
                    if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
                    _heavenOtpState.value = _heavenOtpState.value.copy(
                        isBusy = false,
                        errorMessage = claimRes.message
                    )
                }
                is BackendResult.Success -> {
                    if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
                    val bootstrap = backendSyncCoordinator.fetchBootstrap(
                        currentBundle = currentBundleSnapshot(),
                        deviceId = _profileStats.value.playerId.ifBlank { "android_device" },
                        appVersion = com.dragonking.android.BuildConfig.VERSION_NAME
                    )
                    if (opToken != heavenOtpSessionToken || !_heavenOtpState.value.visible) return@launch
                    when (bootstrap) {
                        is BackendResult.Success -> {
                            applyHydratedBootstrap(bootstrap.data)
                            _heavenOtpState.value = HeavenOtpFlowState()
                            _screenMode.value = GameScreenMode.HOME
                            triggerUiFeedback()
                        }
                        is BackendResult.Error -> {
                            _heavenOtpState.value = _heavenOtpState.value.copy(
                                isBusy = false,
                                errorMessage = bootstrap.message.ifBlank { offlineConnectErrorMessage() }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun startOtpResendCooldown(seconds: Int) {
        otpCooldownJob?.cancel()
        otpCooldownJob = vmScope.launch {
            var remaining = seconds.coerceAtLeast(0)
            while (remaining >= 0) {
                _heavenOtpState.value = _heavenOtpState.value.copy(resendCooldownSeconds = remaining)
                if (remaining == 0) break
                delay(1_000L)
                remaining--
            }
        }
    }

    // -------------------------------------------------------------------------
    // Google Sign-In, Guest -> Google Upgrade & First-Time Username Prompt
    // -------------------------------------------------------------------------

    fun signInWithGoogle(activityContext: Context) {
        if (_authActionBusy.value) return
        if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
            _authActionError.value = offlineConnectErrorMessage()
            return
        }
        clearAuthFeedback()
        _authActionBusy.value = true
        vmScope.launch {
            when (val cred = GoogleCredentialHelper.requestGoogleIdToken(activityContext)) {
                is GoogleSignInCredentialResult.Success -> {
                    when (val res = backendSyncCoordinator.client.signInWithGoogleIdToken(cred.idToken, cred.rawNonce)) {
                        is BackendResult.Success -> {
                            val bootstrap = backendSyncCoordinator.fetchBootstrap(
                                currentBundle = playerDataRepository.defaultInitialBundle(),
                                deviceId = _profileStats.value.playerId.ifBlank { "android_device" },
                                appVersion = com.dragonking.android.BuildConfig.VERSION_NAME
                            )
                            when (bootstrap) {
                                is BackendResult.Success -> {
                                    applyHydratedBootstrap(bootstrap.data)
                                    if (bootstrap.data.bundle.account.usernameClaimed) {
                                        _screenMode.value = GameScreenMode.HOME
                                        triggerUiFeedback()
                                    } else {
                                        _googleUsernamePrompt.value = GoogleUsernamePromptState(visible = true)
                                    }
                                }
                                is BackendResult.Error -> {
                                    backendSyncCoordinator.sessionManager.clear()
                                    _authActionError.value = bootstrap.message.ifBlank { offlineConnectErrorMessage() }
                                }
                            }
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

    fun updateGooglePromptUsername(rawInput: String) {
        _googleUsernamePrompt.value = _googleUsernamePrompt.value.copy(
            usernameInput = rawInput,
            errorMessage = null
        )
    }

    fun submitGooglePromptUsername() {
        val state = _googleUsernamePrompt.value
        if (state.isBusy) return
        val candidate = state.usernameInput.trim()
        val formatCheck = GuestAccountValidator.validateUsername(candidate)
        if (!formatCheck.isValid) {
            _googleUsernamePrompt.value = state.copy(errorMessage = formatCheck.errorOrNull ?: "Invalid username.")
            return
        }
        if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
            _googleUsernamePrompt.value = state.copy(errorMessage = offlineConnectErrorMessage())
            return
        }
        _googleUsernamePrompt.value = state.copy(isBusy = true, errorMessage = null)
        vmScope.launch {
            when (val availRes = backendSyncCoordinator.client.checkUsernameAvailable(candidate)) {
                is BackendResult.Error -> {
                    _googleUsernamePrompt.value = _googleUsernamePrompt.value.copy(
                        isBusy = false,
                        errorMessage = availRes.message
                    )
                    return@launch
                }
                is BackendResult.Success -> {
                    if (!availRes.data.first) {
                        _googleUsernamePrompt.value = _googleUsernamePrompt.value.copy(
                            isBusy = false,
                            errorMessage = availRes.data.second ?: "This username is already taken."
                        )
                        return@launch
                    }
                }
            }
            when (val claimRes = backendSyncCoordinator.client.claimUsername(candidate, provider = "google")) {
                is BackendResult.Error -> {
                    _googleUsernamePrompt.value = _googleUsernamePrompt.value.copy(
                        isBusy = false,
                        errorMessage = claimRes.message
                    )
                }
                is BackendResult.Success -> {
                    val bootstrap = backendSyncCoordinator.fetchBootstrap(
                        currentBundle = currentBundleSnapshot(),
                        deviceId = _profileStats.value.playerId.ifBlank { "android_device" },
                        appVersion = com.dragonking.android.BuildConfig.VERSION_NAME
                    )
                    when (bootstrap) {
                        is BackendResult.Success -> {
                            applyHydratedBootstrap(bootstrap.data)
                            _googleUsernamePrompt.value = GoogleUsernamePromptState()
                            _screenMode.value = GameScreenMode.HOME
                            triggerUiFeedback()
                        }
                        is BackendResult.Error -> {
                            _googleUsernamePrompt.value = _googleUsernamePrompt.value.copy(
                                isBusy = false,
                                errorMessage = bootstrap.message.ifBlank { offlineConnectErrorMessage() }
                            )
                        }
                    }
                }
            }
        }
    }

    fun dismissGooglePrompt() {
        if (_googleUsernamePrompt.value.isBusy) return
        _googleUsernamePrompt.value = GoogleUsernamePromptState()
        logoutAccount()
    }

    fun linkGuestWithGoogle(activityContext: Context) {
        if (_authActionBusy.value) return
        if (_guestAccount.value.authProvider != AuthProvider.GUEST) {
            _authActionError.value = "Only Guest accounts can be upgraded via Google link."
            return
        }
        if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
            _authActionError.value = offlineConnectErrorMessage()
            return
        }
        if (!backendSyncCoordinator.sessionManager.current.isSignedIn) {
            _authActionError.value = "Active server session required to link Google Account."
            return
        }
        clearAuthFeedback()
        _authActionBusy.value = true
        vmScope.launch {
            when (val cred = GoogleCredentialHelper.requestGoogleIdToken(activityContext)) {
                is GoogleSignInCredentialResult.Success -> {
                    when (val res = backendSyncCoordinator.client.linkGuestWithGoogleIdToken(cred.idToken, cred.rawNonce)) {
                        is BackendResult.Success -> {
                            val bootstrap = backendSyncCoordinator.fetchBootstrap(
                                currentBundle = currentBundleSnapshot(),
                                deviceId = _profileStats.value.playerId.ifBlank { "android_device" },
                                appVersion = com.dragonking.android.BuildConfig.VERSION_NAME
                            )
                            if (bootstrap is BackendResult.Success) {
                                applyHydratedBootstrap(bootstrap.data)
                            } else {
                                _guestAccount.value = _guestAccount.value.copy(
                                    authProvider = AuthProvider.GOOGLE,
                                    maskedEmail = res.data.resolveMaskedEmail()
                                )
                                playerDataRepository.saveBundleAwait(currentBundleSnapshot())
                            }
                            _authActionMessage.value = "Guest account linked to Google (${res.data.resolveMaskedEmail()})!"
                            triggerUiFeedback()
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

    fun logoutAccount() {
        vmScope.launch {
            logoutAccountInternal(statusNotice = null)
        }
    }

    fun switchOrSignOutAccount() {
        logoutAccount()
    }

    private suspend fun logoutAccountInternal(statusNotice: String?) {
        settingsSyncJob?.cancel()
        heavenOtpSessionToken++
        heavenOtpJob?.cancel()
        otpCooldownJob?.cancel()
        clearHeldInputs()
        appContextOrNull?.let { ctx ->
            runCatching { GoogleCredentialHelper.clearCredentialState(ctx) }
        }
        backendSyncCoordinator.client.signOut()
        runCatching { playerDataRepository.clearAccountForSwitch() }
        runCatching { backendSyncCoordinator.clearPendingMemoryQueue() }
        hasLoadedInitialProgression = false
        userModifiedProgression = false
        userModifiedProfileStats = false
        userModifiedStarsOrLevels = false
        _guestAccount.value = LocalPlayerAccount()
        _authMetaInfo.value = AuthMetaInfo()
        _heavenOtpState.value = HeavenOtpFlowState()
        _googleUsernamePrompt.value = GoogleUsernamePromptState()
        _connectionLostState.value = null
        _progressionState.value = playerDataRepository.defaultInitialState()
        _profileStats.value = PlayerProfileStats()
        _bestStarsByLevel.value = emptyMap()
        _unlockedLevelIds.value = setOf(LevelRegistry.defaultLevel.config.id)
        _selectedLevelId.value = LevelRegistry.defaultLevel.config.id
        _remoteCatalogSnapshot.value = RemoteServerCatalogSnapshot()
        _royaleLastOutcome.value = null
        _royalePityCount.value = 0
        _supportTickets.value = emptyList()
        _friendsPanelOpen.value = false
        _friendsList.value = emptyList()
        _incomingFriendRequests.value = emptyList()
        _outgoingFriendRequests.value = emptyList()
        _socialSearchResults.value = emptyList()
        _socialSearchQuery.value = ""
        _socialFeedbackMessage.value = null
        _inspectedPlayerProfile.value = null
        _inspectedPlayerBusy.value = false
        _worldRequestsPanelOpen.value = false
        _worldRequests.value = emptyList()
        _teamState.value = PlayerTeamState()
        _worldRequestsBusy.value = false
        _worldRequestFeedback.value = null
        _worldRequestTtlSeconds.value = 300
        _coopCampaignState.value = CoopCampaignState()
        _coopMatchFeedback.value = null
        _coopMatchBusy.value = false
        _coopLastOutcome.value = null
        _teamMode.value = TeamMode.SOLO
        _teamPanelExpanded.value = false
        _voicePreferredMicEnabled.value = false
        onCleanupMatchVoiceSession()
        _settingsOpen.value = false
        _hudEditorOpen.value = false
        _activeSettingsCategory.value = SettingsCategory.CONTROLS
        clearAuthFeedback()
        if (!statusNotice.isNullOrBlank()) {
            _authActionError.value = statusNotice
        }
        _screenMode.value = GameScreenMode.AUTH_SELECTION
        triggerUiFeedback()
    }

    fun purchaseStoreOffer(offerId: String) {
        if (!requireStrictOnlineForGameplayAction("purchase store offer")) return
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

        if (strictOnlineMode || (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn)) {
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
        if (!requireStrictOnlineForGameplayAction("spin Luck Royale")) return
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

        if (strictOnlineMode || (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn)) {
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

        // Pure local unit test mode (strictOnlineMode == false)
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
        if (!requireStrictOnlineForGameplayAction("claim Dragon Pass tier")) return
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

        if (strictOnlineMode || (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn)) {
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
        if (!requireStrictOnlineForGameplayAction("unlock Dragon Pass Premium")) return
        val snap = _remoteCatalogSnapshot.value
        val pass = snap.dragonPass
        val season = pass.season ?: return
        if (pass.hasPremium) return
        if (_progressionState.value.wallet.gems < season.premiumPriceGems) {
            _liveOpsFeedback.value = "Need ${season.premiumPriceGems} gems to unlock Premium Pass."
            return
        }

        if (strictOnlineMode || (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn)) {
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
        if (!requireStrictOnlineForGameplayAction("claim achievement")) return
        val item = effectiveAchievements().firstOrNull { it.id == achievementId } ?: return
        if (!item.unlocked || item.rewardClaimed) return

        if (strictOnlineMode || (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn)) {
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
        if (strictOnlineMode) {
            if (!connectivityChecker.isNetworkAvailableNow() || !SupabaseConfig.current().isConfigured) {
                _authActionError.value = offlineConnectErrorMessage()
                return
            }
            if (!backendSyncCoordinator.sessionManager.current.isSignedIn) {
                _authActionError.value = "Please sign in first to submit a support ticket."
                return
            }
        }
        clearAuthFeedback()
        _authActionBusy.value = true
        vmScope.launch {
            if (strictOnlineMode || (SupabaseConfig.current().isConfigured && backendSyncCoordinator.sessionManager.current.isSignedIn)) {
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
                    status = "LOCAL_DRAFT",
                    createdAt = "Just now",
                    latestReply = null
                )
                _supportTickets.value = listOf(localTicket) + _supportTickets.value
                _authActionMessage.value = "Support ticket recorded (${localTicket.status})."
            }
            _authActionBusy.value = false
        }
    }
}
