package com.dragonking.android.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.core.HudSnapshot
import com.dragonking.android.graphics.PerformanceTelemetrySnapshot
import com.dragonking.android.network.NetworkStateSnapshot
import com.dragonking.android.settings.HudElementTransform
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McObsidian
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary
import com.dragonking.android.world.LevelRegistry
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun GameScreen(
    gameViewModel: GameViewModel = remember { GameViewModel() }
) {
    val screenMode by gameViewModel.screenMode.collectAsState()
    val settings by gameViewModel.settings.collectAsState()
    val settingsOpen by gameViewModel.settingsOpen.collectAsState()
    val hudEditorOpen by gameViewModel.hudEditorOpen.collectAsState()
    val activeSettingsCategory by gameViewModel.activeSettingsCategory.collectAsState()
    val bestStarsByLevel by gameViewModel.bestStarsByLevel.collectAsState()
    val profileStats by gameViewModel.profileStats.collectAsState()
    val nextLevelNotice by gameViewModel.nextLevelNotice.collectAsState()
    val selectedLevelId by gameViewModel.selectedLevelId.collectAsState()
    val unlockedLevelIds by gameViewModel.unlockedLevelIds.collectAsState()
    val progressionState by gameViewModel.progressionState.collectAsState()
    val heavenLogoAlpha by gameViewModel.heavenLogoAlpha.collectAsState()
    val startupBannerState by gameViewModel.startupBannerState.collectAsState()
    val mainLoadingState by gameViewModel.mainLoadingState.collectAsState()
    val levelLoadingState by gameViewModel.levelLoadingState.collectAsState()
    val guestAccount by gameViewModel.guestAccount.collectAsState()
    val guestFormState by gameViewModel.guestFormState.collectAsState()
    val deviceCapabilities by gameViewModel.deviceCapabilities.collectAsState()
    val benchmarkRunning by gameViewModel.benchmarkRunning.collectAsState()
    val benchmarkProgress by gameViewModel.benchmarkProgress.collectAsState()
    val soundEnabled by gameViewModel.soundEnabled.collectAsState()
    val authSessionState by gameViewModel.authSessionState.collectAsState()
    val cloudSyncStatus by gameViewModel.cloudSyncStatus.collectAsState()
    val remoteCatalogSnapshot by gameViewModel.remoteCatalogSnapshot.collectAsState()
    val leaderboardEntries by gameViewModel.leaderboardEntries.collectAsState()
    val supportTickets by gameViewModel.supportTickets.collectAsState()
    val royaleLastOutcome by gameViewModel.royaleLastOutcome.collectAsState()
    val royalePityCount by gameViewModel.royalePityCount.collectAsState()
    val liveOpsFeedback by gameViewModel.liveOpsFeedback.collectAsState()
    val authActionBusy by gameViewModel.authActionBusy.collectAsState()
    val authActionError by gameViewModel.authActionError.collectAsState()
    val authActionMessage by gameViewModel.authActionMessage.collectAsState()
    val heavenOtpState by gameViewModel.heavenOtpState.collectAsState()
    val googleUsernamePrompt by gameViewModel.googleUsernamePrompt.collectAsState()
    val connectionLostState by gameViewModel.connectionLostState.collectAsState()
    val authMetaInfo by gameViewModel.authMetaInfo.collectAsState()
    val teamMode by gameViewModel.teamMode.collectAsState()
    val teamPanelExpanded by gameViewModel.teamPanelExpanded.collectAsState()
    val friendsPanelOpen by gameViewModel.friendsPanelOpen.collectAsState()
    val friendsList by gameViewModel.friendsList.collectAsState()
    val incomingFriendRequests by gameViewModel.incomingFriendRequests.collectAsState()
    val socialSearchResults by gameViewModel.socialSearchResults.collectAsState()
    val socialSearchQuery by gameViewModel.socialSearchQuery.collectAsState()
    val socialBusy by gameViewModel.socialBusy.collectAsState()
    val socialFeedbackMessage by gameViewModel.socialFeedbackMessage.collectAsState()
    val inspectedPlayerProfile by gameViewModel.inspectedPlayerProfile.collectAsState()
    val inspectedPlayerBusy by gameViewModel.inspectedPlayerBusy.collectAsState()
    val worldRequestsPanelOpen by gameViewModel.worldRequestsPanelOpen.collectAsState()
    val worldRequests by gameViewModel.worldRequests.collectAsState()
    val teamState by gameViewModel.teamState.collectAsState()
    val worldRequestsBusy by gameViewModel.worldRequestsBusy.collectAsState()
    val worldRequestFeedback by gameViewModel.worldRequestFeedback.collectAsState()
    val coopCampaignState by gameViewModel.coopCampaignState.collectAsState()
    val coopMatchFeedback by gameViewModel.coopMatchFeedback.collectAsState()
    val coopMatchBusy by gameViewModel.coopMatchBusy.collectAsState()
    val isMultiplayerMatchActive by gameViewModel.isMultiplayerMatchActive.collectAsState()
    val leaveMatchDialogVisible by gameViewModel.leaveMatchDialogVisible.collectAsState()
    val leaveMatchBusy by gameViewModel.leaveMatchBusy.collectAsState()
    val disconnectProtectionActive by gameViewModel.disconnectProtectionActive.collectAsState()
    val autoReconnectBusy by gameViewModel.autoReconnectBusy.collectAsState()
    val voicePreferredMicEnabled by gameViewModel.voicePreferredMicEnabled.collectAsState()
    val voiceTeamAudioPanelOpen by gameViewModel.voiceTeamAudioPanelOpen.collectAsState()
    val voiceConnectionStatus by gameViewModel.voiceConnectionStatus.collectAsState()
    val voiceSpeakingUserIds by gameViewModel.voiceSpeakingUserIds.collectAsState()
    val voicePermissionFeedback by gameViewModel.voicePermissionFeedback.collectAsState()
    val networkState by gameViewModel.networkState.collectAsState()
    val pvpState by gameViewModel.pvpState.collectAsState()
    val pvpBusy by gameViewModel.pvpBusy.collectAsState()
    val pvpFeedback by gameViewModel.pvpFeedback.collectAsState()
    val pvpMatchHistory by gameViewModel.pvpMatchHistory.collectAsState()
    val pvpResultsOverlayOpen by gameViewModel.pvpResultsOverlayOpen.collectAsState()
    val pvpHistorySheetOpen by gameViewModel.pvpHistorySheetOpen.collectAsState()
    val activePvpConfirmation = pvpState.activeMatch?.takeIf {
        it.status == com.dragonking.android.backend.PvpMatchStatus.CONFIRMING
    }
    val requestToggleVoiceMic = rememberVoiceMicPermissionRequester { granted ->
        gameViewModel.toggleTeamVoiceMic(granted)
    }
    val context = LocalContext.current
    var activeLobbyPlaceholder by remember { androidx.compose.runtime.mutableStateOf<LobbyPlaceholderSection?>(null) }
    val frameTickState = remember { mutableLongStateOf(0L) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(screenMode) {
        gameViewModel.syncDailyDateIfNeeded()
        if (screenMode == GameScreenMode.PROFILE) {
            gameViewModel.refreshLeaderboard()
        }
    }

    DisposableEffect(gameViewModel.renderer) {
        onDispose {
            gameViewModel.renderer.releaseOffscreenResources()
        }
    }

    LaunchedEffect(settings, screenMode, settingsOpen) {
        if (screenMode == GameScreenMode.PLAYING || screenMode == GameScreenMode.HOME) {
            frameTickState.longValue = System.nanoTime()
        }
    }

    if (screenMode == GameScreenMode.PLAYING && !settingsOpen && !hudEditorOpen) {
        PlayingBackHandler(gameViewModel = gameViewModel)
    }

    androidx.activity.compose.BackHandler(enabled = inspectedPlayerProfile != null) {
        gameViewModel.dismissPlayerProfile()
    }

    LaunchedEffect(screenMode, settings.graphics.targetFps) {
        withFrameNanos { }
        runCatching { focusRequester.requestFocus() }
        when (screenMode) {
            GameScreenMode.STARTUP_BLACK,
            GameScreenMode.STARTUP_HEAVEN,
            GameScreenMode.STARTUP_BANNER,
            GameScreenMode.STARTUP_MAIN_LOADING,
            GameScreenMode.AUTH_SELECTION,
            GameScreenMode.GUEST_ACCOUNT_CREATION,
            GameScreenMode.LEVEL_LOADING,
            GameScreenMode.MODE_SELECT,
            GameScreenMode.CAMPAIGN_LEVEL_SELECT,
            GameScreenMode.RANDOM_PLAY_ENTRY,
            GameScreenMode.EVENTS,
            GameScreenMode.MAIL -> return@LaunchedEffect
            GameScreenMode.HOME,
            GameScreenMode.PROFILE,
            GameScreenMode.CHARACTERS,
            GameScreenMode.INVENTORY,
            GameScreenMode.PLAYING -> Unit
        }
        var prevVsyncNanos = 0L
        var lastStepNanos = 0L
        var frameBudgetNs = 0L
        val targetFps = settings.graphics.targetFps
        val targetIntervalNs = when (targetFps) {
            TargetFps.FPS_30 -> 33_333_333L
            TargetFps.FPS_60 -> 16_666_667L
            TargetFps.FPS_90 -> 11_111_111L
        }
        val triggerThresholdNs = targetIntervalNs - 2_200_000L
        val nominalDt = 1f / targetFps.fps.toFloat()

        while (isActive) {
            withFrameNanos { frameNanos ->
                if (prevVsyncNanos == 0L) {
                    prevVsyncNanos = frameNanos
                    lastStepNanos = frameNanos
                    when (screenMode) {
                        GameScreenMode.HOME,
                        GameScreenMode.PROFILE,
                        GameScreenMode.CHARACTERS,
                        GameScreenMode.INVENTORY -> gameViewModel.tickLobbyPreview(nominalDt)
                        GameScreenMode.PLAYING -> gameViewModel.tick(nominalDt)
                        GameScreenMode.STARTUP_BLACK,
                        GameScreenMode.STARTUP_HEAVEN,
                        GameScreenMode.STARTUP_BANNER,
                        GameScreenMode.STARTUP_MAIN_LOADING,
                        GameScreenMode.AUTH_SELECTION,
                        GameScreenMode.GUEST_ACCOUNT_CREATION,
                        GameScreenMode.LEVEL_LOADING,
                        GameScreenMode.MODE_SELECT,
                        GameScreenMode.CAMPAIGN_LEVEL_SELECT,
                        GameScreenMode.RANDOM_PLAY_ENTRY,
                        GameScreenMode.EVENTS,
                        GameScreenMode.MAIL -> Unit
                    }
                    frameTickState.longValue = frameNanos
                } else {
                    val rawVsyncDeltaNs = (frameNanos - prevVsyncNanos).coerceAtLeast(0L)
                    prevVsyncNanos = frameNanos
                    // Smooth resume after background suspend or long pause stall
                    if (rawVsyncDeltaNs > 150_000_000L) {
                        lastStepNanos = frameNanos - targetIntervalNs
                        frameBudgetNs = targetIntervalNs
                    } else {
                        frameBudgetNs = (frameBudgetNs + rawVsyncDeltaNs).coerceAtMost(targetIntervalNs * 2L)
                    }

                    if (frameBudgetNs >= triggerThresholdNs) {
                        val rawStepElapsedNs = (frameNanos - lastStepNanos).coerceAtLeast(1L)
                        lastStepNanos = frameNanos
                        frameBudgetNs = if (frameBudgetNs >= targetIntervalNs) {
                            (frameBudgetNs - targetIntervalNs).coerceAtMost(targetIntervalNs)
                        } else {
                            0L
                        }
                        val dt = if (rawVsyncDeltaNs > 150_000_000L || kotlin.math.abs(rawStepElapsedNs - targetIntervalNs) <= 2_800_000L) {
                            nominalDt
                        } else {
                            (rawStepElapsedNs / 1_000_000_000f).coerceIn(0f, 0.05f)
                        }
                        when (screenMode) {
                            GameScreenMode.HOME,
                            GameScreenMode.PROFILE,
                            GameScreenMode.CHARACTERS,
                            GameScreenMode.INVENTORY -> {
                                gameViewModel.tickLobbyPreview(dt)
                                if (screenMode == GameScreenMode.HOME && rawVsyncDeltaNs <= 150_000_000L && rawStepElapsedNs < 120_000_000L) {
                                    gameViewModel.recordFramePerformance(rawStepElapsedNs)
                                }
                            }
                            GameScreenMode.PLAYING -> {
                                gameViewModel.tick(dt)
                                val pausedOrModal = gameViewModel.isPaused.value ||
                                    gameViewModel.settingsOpen.value ||
                                    gameViewModel.hudEditorOpen.value
                                if (!pausedOrModal && rawVsyncDeltaNs <= 150_000_000L && rawStepElapsedNs < 120_000_000L) {
                                    gameViewModel.recordFramePerformance(rawStepElapsedNs)
                                }
                            }
                            GameScreenMode.STARTUP_BLACK,
                            GameScreenMode.STARTUP_HEAVEN,
                            GameScreenMode.STARTUP_BANNER,
                            GameScreenMode.STARTUP_MAIN_LOADING,
                            GameScreenMode.AUTH_SELECTION,
                            GameScreenMode.GUEST_ACCOUNT_CREATION,
                            GameScreenMode.LEVEL_LOADING,
                            GameScreenMode.MODE_SELECT,
                            GameScreenMode.CAMPAIGN_LEVEL_SELECT,
                            GameScreenMode.RANDOM_PLAY_ENTRY,
                            GameScreenMode.EVENTS,
                            GameScreenMode.MAIL -> Unit
                        }
                        val shouldAdvanceFrameTick = when (screenMode) {
                            GameScreenMode.PLAYING -> if (gameViewModel.isMultiplayerMatchActive.value) {
                                !(gameViewModel.settingsOpen.value || gameViewModel.hudEditorOpen.value)
                            } else {
                                !(gameViewModel.isPaused.value ||
                                    gameViewModel.settingsOpen.value ||
                                    gameViewModel.hudEditorOpen.value)
                            }
                            else -> true
                        }
                        if (shouldAdvanceFrameTick) {
                            frameTickState.longValue = frameNanos
                        }
                    }
                }
            }
        }
    }

    val rootBackgroundColor = if (
        screenMode == GameScreenMode.STARTUP_BLACK ||
        screenMode == GameScreenMode.STARTUP_HEAVEN
    ) {
        Color.Black
    } else {
        McObsidian
    }

    CompositionLocalProvider(LocalGraphicsSettings provides settings.graphics) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(rootBackgroundColor)
                .focusRequester(focusRequester)
                .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (settingsOpen || hudEditorOpen || connectionLostState != null) {
                    return@onPreviewKeyEvent false
                }
                if (screenMode != GameScreenMode.HOME && screenMode != GameScreenMode.PLAYING) {
                    return@onPreviewKeyEvent false
                }
                if (screenMode == GameScreenMode.HOME) {
                    if (activeLobbyPlaceholder == null &&
                        keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                        (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER ||
                            keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_SPACE)
                    ) {
                        if (keyEvent.nativeKeyEvent.repeatCount == 0) {
                            gameViewModel.startGame()
                        }
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }
                val isDown = keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN
                val isUp = keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_UP
                if (!isDown && !isUp) return@onPreviewKeyEvent false
                val isRepeatDown = isDown && keyEvent.nativeKeyEvent.repeatCount > 0
                val gameplayInputsBlocked = gameViewModel.isPaused.value ||
                    gameViewModel.leaveMatchDialogVisible.value ||
                    gameViewModel.voiceTeamAudioPanelOpen.value ||
                    gameViewModel.isSpectating.value ||
                    gameViewModel.engine.isDead ||
                    gameViewModel.engine.levelCleared
                val pressed = isDown && !gameplayInputsBlocked
                when (keyEvent.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                        if (!isRepeatDown || gameplayInputsBlocked) {
                            gameViewModel.inputController.setKeyLeft(pressed)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                        if (!isRepeatDown || gameplayInputsBlocked) {
                            gameViewModel.inputController.setKeyRight(pressed)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_Z -> {
                        if (!isRepeatDown || gameplayInputsBlocked) {
                            gameViewModel.inputController.setKeyJump(pressed)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_ENTER -> {
                        if (!isRepeatDown || gameplayInputsBlocked) {
                            gameViewModel.inputController.setKeyFire(pressed)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_L -> {
                        if (!isRepeatDown || gameplayInputsBlocked) {
                            gameViewModel.inputController.setKeyAbility(1, pressed)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_U -> {
                        if (!isRepeatDown || gameplayInputsBlocked) {
                            gameViewModel.inputController.setKeyAbility(2, pressed)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_P, KeyEvent.KEYCODE_ESCAPE -> {
                        if (isDown && !isRepeatDown && !gameViewModel.engine.isDead && !gameViewModel.engine.levelCleared) {
                            if (gameViewModel.leaveMatchDialogVisible.value) {
                                gameViewModel.cancelLeaveMatchConfirmation()
                            } else {
                                gameViewModel.togglePause()
                            }
                        }
                        true
                    }
                    KeyEvent.KEYCODE_R -> {
                        if (isDown && !isRepeatDown && !gameViewModel.isMultiplayerMatchActive.value && !gameViewModel.isSpectating.value) {
                            gameViewModel.resetLevel()
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        val showsFullScreenStageCanvas = screenMode == GameScreenMode.HOME ||
            screenMode == GameScreenMode.PROFILE ||
            screenMode == GameScreenMode.CHARACTERS ||
            screenMode == GameScreenMode.PLAYING
        if (showsFullScreenStageCanvas) {
            StageCanvasLayer(
                screenMode = screenMode,
                gameViewModel = gameViewModel,
                frameTickState = frameTickState,
                cosmeticAuraId = progressionState.equippedCosmeticId
            )
        }

        when (screenMode) {
            GameScreenMode.STARTUP_BLACK -> InitialBlackScreen()
            GameScreenMode.STARTUP_HEAVEN -> HeavenSplashScreen(targetAlpha = heavenLogoAlpha)
            GameScreenMode.STARTUP_BANNER -> DragonKingBannerScreen(
                state = startupBannerState,
                onRetry = { gameViewModel.retryStartupBanner() }
            )
            GameScreenMode.STARTUP_MAIN_LOADING -> MainGameLoadingScreen(
                state = mainLoadingState,
                onRetry = { gameViewModel.retryMainLoading() }
            )
            GameScreenMode.AUTH_SELECTION,
            GameScreenMode.GUEST_ACCOUNT_CREATION -> AuthSelectionScreen(
                onContinueAsGuest = { gameViewModel.signInAsGuestOnline() },
                authBusy = authActionBusy,
                authErrorMessage = authActionError,
                authStatusMessage = authActionMessage,
                supportTickets = supportTickets,
                onOpenHeavenOtp = { gameViewModel.openHeavenOtpPopup(isUpgradeFromGuest = false) },
                onGoogleSignIn = { gameViewModel.signInWithGoogle(context) },
                onSubmitSupportTicket = { cat, subj, desc ->
                    gameViewModel.submitSupportTicket(cat, subj, desc)
                },
                onClearAuthFeedback = { gameViewModel.clearAuthFeedback() }
            )
            GameScreenMode.LEVEL_LOADING -> LevelLoadingScreen(
                state = levelLoadingState,
                onRetry = { gameViewModel.retryLevelLoading() },
                onBackToLobby = { gameViewModel.cancelLevelLoadingToLobby() }
            )
            GameScreenMode.HOME -> {
                val allLevels = LevelRegistry.all
                val levelIndex = allLevels.indexOfFirst { it.config.id == selectedLevelId }.coerceAtLeast(0)
                val selectedLevel = allLevels.getOrNull(levelIndex) ?: LevelRegistry.defaultLevel
                val bestStars = bestStarsByLevel[selectedLevel.config.id] ?: 0
                MainLobbyOverlay(
                    selectedLevelNumber = levelIndex + 1,
                    stageName = selectedLevel.config.name,
                    bestStars = bestStars,
                    soundEnabled = soundEnabled,
                    playerName = guestAccount.username,
                    accountLevel = profileStats.accountLevel,
                    accountXpProgress = profileStats.xpProgress,
                    walletCoins = progressionState.wallet.coins,
                    walletGems = progressionState.wallet.gems,
                    unreadMailCount = gameViewModel.unreadMailCount(progressionState),
                    hasEventsNotification = gameViewModel.hasEventsNotification(progressionState),
                    activePlaceholder = activeLobbyPlaceholder,
                    onSelectPlaceholder = { activeLobbyPlaceholder = it },
                    onDismissPlaceholder = { activeLobbyPlaceholder = null },
                    onToggleSound = { gameViewModel.toggleSound() },
                    onOpenSettings = {
                        activeLobbyPlaceholder = null
                        gameViewModel.openSettings()
                    },
                    settingsOpen = settingsOpen,
                    onOpenProfile = {
                        activeLobbyPlaceholder = null
                        gameViewModel.openProfile()
                    },
                    onOpenCharacters = {
                        activeLobbyPlaceholder = null
                        gameViewModel.openCharacters()
                    },
                    onOpenInventory = {
                        activeLobbyPlaceholder = null
                        gameViewModel.openInventory()
                    },
                    onOpenEvents = {
                        activeLobbyPlaceholder = null
                        gameViewModel.openEvents()
                    },
                    onOpenMail = {
                        activeLobbyPlaceholder = null
                        gameViewModel.openMail()
                    },
                    onOpenModeSelection = {
                        activeLobbyPlaceholder = null
                        gameViewModel.openModeSelection()
                    },
                    onStartGame = {
                        activeLobbyPlaceholder = null
                        gameViewModel.startGame()
                    },
                    onDragonDragStart = { gameViewModel.startLobbyDragonDrag() },
                    onDragonDrag = { deltaYawRad -> gameViewModel.rotateLobbyDragon(deltaYawRad) },
                    onDragonDragEnd = { gameViewModel.endLobbyDragonDrag() },
                    wallet = progressionState.wallet,
                    ownedItemIds = progressionState.ownedItemIds,
                    equippedCosmeticId = progressionState.equippedCosmeticId,
                    remoteCatalog = remoteCatalogSnapshot,
                    royalePityCount = royalePityCount,
                    royaleLastOutcome = royaleLastOutcome,
                    liveOpsFeedback = liveOpsFeedback,
                    onClearLiveOpsFeedback = { gameViewModel.clearLiveOpsFeedback() },
                    onClearRoyaleOutcome = { gameViewModel.clearRoyaleOutcome() },
                    onPurchaseStoreOffer = { gameViewModel.purchaseStoreOffer(it) },
                    onSpinRoyale = { gameViewModel.spinLuckRoyale(it) },
                    onClaimPassTier = { tier, track -> gameViewModel.claimDragonPassTier(tier, track) },
                    onUnlockPassPremium = { gameViewModel.unlockDragonPassPremium() },
                    selectedTeamMode = teamMode,
                    teamPanelExpanded = teamPanelExpanded,
                    onToggleTeamPanel = { gameViewModel.toggleTeamPanel() },
                    onSelectTeamMode = { gameViewModel.selectTeamMode(it) },
                    friendsPanelOpen = friendsPanelOpen,
                    friendsList = friendsList,
                    incomingFriendRequests = incomingFriendRequests,
                    socialSearchResults = socialSearchResults,
                    socialSearchQuery = socialSearchQuery,
                    socialBusy = socialBusy,
                    socialFeedbackMessage = socialFeedbackMessage,
                    onOpenFriendsPanel = {
                        activeLobbyPlaceholder = null
                        gameViewModel.openFriendsPanel()
                    },
                    onCloseFriendsPanel = { gameViewModel.closeFriendsPanel() },
                    onSocialSearchQueryChange = { gameViewModel.updateSocialSearchQuery(it) },
                    onSocialSearchSubmit = { gameViewModel.searchSocialPlayers(it) },
                    onAcceptFriendRequest = { gameViewModel.acceptFriendRequest(it) },
                    onRejectFriendRequest = { gameViewModel.rejectFriendRequest(it) },
                    onSendFriendRequest = { gameViewModel.sendFriendRequest(it) },
                    onInspectPlayerProfile = { gameViewModel.viewPlayerProfile(it) },
                    onClearSocialFeedback = { gameViewModel.clearSocialFeedback() },
                    worldRequestsPanelOpen = worldRequestsPanelOpen,
                    worldRequests = worldRequests,
                    teamState = teamState,
                    currentUserId = authSessionState.userId,
                    worldRequestsBusy = worldRequestsBusy,
                    worldRequestFeedback = worldRequestFeedback,
                    onOpenWorldRequestsPanel = {
                        activeLobbyPlaceholder = null
                        gameViewModel.openWorldRequestsPanel()
                    },
                    onCloseWorldRequestsPanel = { gameViewModel.closeWorldRequestsPanel() },
                    onCreateWorldRequest = { gameViewModel.createWorldRequest() },
                    onCancelWorldRequest = { gameViewModel.cancelWorldRequest() },
                    onInstantJoinWorldRequest = { gameViewModel.joinWorldRequestInstant(it) },
                    onLeaveTeam = { gameViewModel.leaveTeam() },
                    onClearWorldRequestFeedback = { gameViewModel.clearWorldRequestFeedback() },
                    coopCampaignState = coopCampaignState,
                    coopMatchFeedback = coopMatchFeedback,
                    coopMatchBusy = coopMatchBusy,
                    onClearCoopMatchFeedback = { gameViewModel.clearCoopMatchFeedback() },
                    onConfirmCoopReady = { gameViewModel.confirmCoopMatchReady() },
                    onCancelCoopMatchPrep = { gameViewModel.cancelActiveCoopMatchPreparation() },
                    voiceMicEnabled = voicePreferredMicEnabled,
                    voiceConnectionStatus = voiceConnectionStatus,
                    voiceIsSpeaking = authSessionState.userId.isNotBlank() && authSessionState.userId in voiceSpeakingUserIds,
                    onToggleVoiceMic = requestToggleVoiceMic
                )
            }
            GameScreenMode.PROFILE -> PlayerProfilePage(
                stats = profileStats,
                levels = LevelRegistry.all,
                unlockedLevelIds = unlockedLevelIds,
                selectedLevelId = selectedLevelId,
                bestStarsByLevel = bestStarsByLevel,
                onClose = { gameViewModel.closeProfile() },
                playerName = guestAccount.username,
                walletCoins = progressionState.wallet.coins,
                walletGems = progressionState.wallet.gems,
                onDragonDragStart = { gameViewModel.startLobbyDragonDrag() },
                onDragonDrag = { deltaYawRad -> gameViewModel.rotateLobbyDragon(deltaYawRad) },
                onDragonDragEnd = { gameViewModel.endLobbyDragonDrag() },
                achievements = gameViewModel.effectiveAchievements(),
                leaderboardEntries = leaderboardEntries,
                onClaimAchievement = { gameViewModel.claimAchievement(it) },
                onRefreshLeaderboard = { gameViewModel.refreshLeaderboard(it) },
                currentUserId = authSessionState.userId,
                onInspectPlayerProfile = { gameViewModel.viewPlayerProfile(it) }
            )
            GameScreenMode.CHARACTERS -> CharactersPage(
                progression = progressionState,
                onEquipCharacter = { gameViewModel.equipCharacter(it) },
                onClose = { gameViewModel.closeCharacters() },
                onDragonDragStart = { gameViewModel.startLobbyDragonDrag() },
                onDragonDrag = { deltaYawRad -> gameViewModel.rotateLobbyDragon(deltaYawRad) },
                onDragonDragEnd = { gameViewModel.endLobbyDragonDrag() },
                graphicsSettings = settings.graphics
            )
            GameScreenMode.INVENTORY -> {
                InventoryPageWrapper(
                    frameTickState = frameTickState,
                    progression = progressionState,
                    gameViewModel = gameViewModel,
                    graphicsSettings = settings.graphics
                )
            }
            GameScreenMode.EVENTS -> EventsPage(
                progression = progressionState,
                dailyMissions = gameViewModel.dailyMissionsForState(progressionState),
                dailyLoginState = gameViewModel.dailyLoginForState(progressionState),
                onClaimDailyLogin = { gameViewModel.claimDailyLoginReward() },
                onClaimDailyMission = { gameViewModel.claimDailyMission(it) },
                onClose = { gameViewModel.closeEvents() }
            )
            GameScreenMode.MAIL -> MailPage(
                mails = gameViewModel.mailsForState(progressionState),
                onMarkRead = { gameViewModel.markMailRead(it) },
                onClaimMail = { gameViewModel.claimMailReward(it) },
                onClaimAllMails = { gameViewModel.claimAllMailRewards() },
                onDeleteMail = { gameViewModel.deleteMail(it) },
                onClose = { gameViewModel.closeMail() }
            )
            GameScreenMode.MODE_SELECT -> {
                val allLevels = LevelRegistry.all
                val levelIndex = allLevels.indexOfFirst { it.config.id == selectedLevelId }.coerceAtLeast(0)
                ModeSelectionHubPage(
                    selectedLevelNumber = levelIndex + 1,
                    unlockedCount = allLevels.count { it.config.id in unlockedLevelIds }.coerceAtLeast(1),
                    totalLevels = allLevels.size,
                    teamMode = teamMode,
                    onOpenLevelMode = { gameViewModel.openCampaignLevelSelection() },
                    onOpenRandomPlay = { gameViewModel.openRandomPlayEntry() },
                    onClose = { gameViewModel.closeModeSelection() }
                )
            }
            GameScreenMode.CAMPAIGN_LEVEL_SELECT -> ModeSelectionPage(
                levels = LevelRegistry.all,
                unlockedLevelIds = unlockedLevelIds,
                selectedLevelId = selectedLevelId,
                bestStarsByLevel = bestStarsByLevel,
                onSelectLevel = { gameViewModel.selectLevel(it) },
                onClose = { gameViewModel.closeCampaignLevelSelection() },
                isTeamLeader = gameViewModel.isCurrentPlayerTeamLeader(),
                teamMode = teamMode,
                teamSize = teamState.members.size.coerceAtLeast(1)
            )
            GameScreenMode.RANDOM_PLAY_ENTRY -> RandomPlayEntryPage(
                teamMode = teamMode,
                teamState = teamState,
                pvpState = pvpState,
                pvpBusy = pvpBusy,
                pvpFeedback = pvpFeedback,
                measuredLatencyMs = networkState.latencyMs,
                accountLevel = profileStats.accountLevel,
                accountXpProgress = profileStats.xpProgress,
                voiceMicEnabled = voicePreferredMicEnabled,
                voiceConnectionStatus = voiceConnectionStatus,
                onSelectMode = { gameViewModel.selectTeamMode(it) },
                onEnterQueue = { gameViewModel.enterPvpQueue() },
                onCancelQueue = { gameViewModel.cancelPvpQueue() },
                onToggleVoiceMic = requestToggleVoiceMic,
                onOpenHistory = { gameViewModel.openPvpHistorySheet() },
                onClearFeedback = { gameViewModel.clearPvpFeedback() },
                onClose = { gameViewModel.closeRandomPlayEntry() }
            )
            GameScreenMode.PLAYING -> {
                PlayingHudAndBannerLayer(
                    gameViewModel = gameViewModel,
                    pauseTransform = settings.controls.hudLayout.pauseButton,
                    onToggleVoiceMic = requestToggleVoiceMic
                )
                PlayingSpectatorLayer(gameViewModel = gameViewModel)
                PlayingTouchControlsLayer(
                    gameViewModel = gameViewModel,
                    controlsSettings = settings.controls,
                    blockedByModal = settingsOpen ||
                        hudEditorOpen ||
                        connectionLostState != null ||
                        voiceTeamAudioPanelOpen ||
                        activePvpConfirmation != null ||
                        pvpResultsOverlayOpen ||
                        pvpHistorySheetOpen
                )
                PlayingStateOverlaysLayer(
                    gameViewModel = gameViewModel,
                    soundEnabled = soundEnabled,
                    settingsOpen = settingsOpen,
                    hudEditorOpen = hudEditorOpen,
                    nextLevelNotice = nextLevelNotice,
                    onToggleVoiceMic = requestToggleVoiceMic
                )
            }
        }

        PerformanceOverlayAndNoticeLayer(
            gameViewModel = gameViewModel,
            screenMode = screenMode,
            showPerformanceOverlay = settings.graphics.showPerformanceOverlay
        )

        if ((screenMode == GameScreenMode.HOME || screenMode == GameScreenMode.PLAYING) &&
            !voicePermissionFeedback.isNullOrBlank() &&
            !voiceTeamAudioPanelOpen
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 60.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0xEB2A140B),
                        bottomColor = Color(0xEB180B06),
                        borderColor = DragonAmber,
                        borderWidth = 1.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("voice_permission_feedback_banner")
            ) {
                Text(
                    text = voicePermissionFeedback.orEmpty(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp
                    ),
                    color = DragonGold
                )
            }
        }

        if (settingsOpen) {
            val performanceTelemetry by gameViewModel.performanceTelemetry.collectAsState()
            SettingsWindowOverlay(
                settings = settings,
                activeCategory = activeSettingsCategory,
                onSelectCategory = { gameViewModel.selectSettingsCategory(it) },
                onClose = { gameViewModel.closeSettings() },
                onOpenHudEditor = { gameViewModel.openHudEditor() },
                onControlModeChange = { gameViewModel.setControlMode(it) },
                onJoystickModeChange = { gameViewModel.setJoystickMode(it) },
                onJumpInputModeChange = { gameViewModel.setJumpInputMode(it) },
                onViewDistanceChange = { gameViewModel.setViewDistance(it) },
                onControlOpacityChange = { gameViewModel.setControlOpacity(it) },
                onResetControls = { gameViewModel.resetControls() },
                onGraphicsQualityChange = { gameViewModel.setGraphicsQuality(it) },
                onTargetFpsChange = { gameViewModel.setTargetFps(it) },
                onShadowsEnabledChange = { gameViewModel.setShadowsEnabled(it) },
                onMasterSoundChange = { gameViewModel.setMasterSoundEnabled(it) },
                onMasterVolumeChange = { gameViewModel.setMasterVolume(it) },
                onSoundChannelToggle = { ch, en -> gameViewModel.setSoundChannelEnabled(ch, en) },
                onSoundChannelVolume = { ch, vol -> gameViewModel.setSoundChannelVolume(ch, vol) },
                onMasterVibrationChange = { gameViewModel.setMasterVibrationEnabled(it) },
                onVibrationIntensityChange = { gameViewModel.setVibrationIntensity(it) },
                onVibrationEventToggle = { ev, en -> gameViewModel.setVibrationEventEnabled(ev, en) },
                onMasterNotificationsChange = { gameViewModel.setMasterNotificationsEnabled(it) },
                onNotificationTypeToggle = { t, en -> gameViewModel.setNotificationTypeEnabled(t, en) },
                deviceCapabilities = deviceCapabilities,
                performanceTelemetry = performanceTelemetry,
                benchmarkRunning = benchmarkRunning,
                benchmarkProgress = benchmarkProgress,
                onEvaluateCompatibility = { gameViewModel.evaluateCompatibility(it) },
                onApplyGraphicsSettings = { gameViewModel.applyGraphicsSettings(it) },
                onResetGraphicsToDefault = { gameViewModel.resetGraphicsToDefault() },
                onApplyRecommendedGraphics = { gameViewModel.applyRecommendedGraphics() },
                onRunGraphicsBenchmark = { gameViewModel.runGraphicsBenchmark() },
                playerAccount = guestAccount,
                authSession = authSessionState,
                authMetaInfo = authMetaInfo,
                cloudSyncStatus = cloudSyncStatus,
                authBusy = authActionBusy,
                authErrorMessage = authActionError,
                authStatusMessage = authActionMessage,
                supportTickets = supportTickets,
                onManualCloudSync = { gameViewModel.triggerManualCloudSync() },
                onOpenHeavenOtpUpgrade = { gameViewModel.openHeavenOtpPopup(isUpgradeFromGuest = true) },
                onLinkGuestWithGoogle = { gameViewModel.linkGuestWithGoogle(context) },
                onSubmitSupportTicket = { cat, subj, desc ->
                    gameViewModel.submitSupportTicket(cat, subj, desc)
                },
                onSwitchOrSignOut = { gameViewModel.switchOrSignOutAccount() },
                onClearAuthFeedback = { gameViewModel.clearAuthFeedback() }
            )
        }

        if (hudEditorOpen) {
            CustomHudEditorOverlay(
                initialLayout = settings.controls.hudLayout,
                controlMode = settings.controls.controlMode,
                controlOpacity = settings.controls.clampedOpacity,
                onSave = { layout ->
                    gameViewModel.updateHudLayout(layout)
                    gameViewModel.closeHudEditor()
                },
                onCancel = { gameViewModel.closeHudEditor() }
            )
        }

        if (heavenOtpState.visible) {
            HeavenEmailOtpDialog(
                state = heavenOtpState,
                onEmailChange = { gameViewModel.updateHeavenEmailInput(it) },
                onRequestOtp = { gameViewModel.submitHeavenEmailOtpRequest() },
                onOtpDigitChange = { idx, value -> gameViewModel.updateHeavenOtpDigit(idx, value) },
                onPasteOtp = { code, startIdx -> gameViewModel.pasteHeavenOtpCode(code, startIdx) },
                onResendOtp = { gameViewModel.resendHeavenEmailOtp() },
                onVerifyOtp = { gameViewModel.submitHeavenOtpVerification() },
                onBackToEmail = { gameViewModel.openHeavenOtpPopup(heavenOtpState.isUpgradeFromGuest) },
                onUsernameChange = { gameViewModel.updateHeavenUsernameInput(it) },
                onSubmitUsername = { gameViewModel.submitHeavenUsernameCreation() },
                onDismiss = { gameViewModel.closeHeavenOtpPopup() }
            )
        }

        if (googleUsernamePrompt.visible) {
            GoogleUsernamePromptDialog(
                state = googleUsernamePrompt,
                onUsernameChange = { gameViewModel.updateGooglePromptUsername(it) },
                onSubmit = { gameViewModel.submitGooglePromptUsername() },
                onCancelSignOut = { gameViewModel.dismissGooglePrompt() }
            )
        }

        inspectedPlayerProfile?.let { profile ->
            OtherPlayerProfileDialog(
                profile = profile,
                isBusy = inspectedPlayerBusy || socialBusy,
                feedbackMessage = socialFeedbackMessage,
                onSendFriendRequest = { gameViewModel.sendFriendRequest(it) },
                onAcceptRequest = { gameViewModel.acceptFriendRequest(it) },
                onDeleteFriend = { gameViewModel.deleteFriend(it) },
                onLikePlayer = { gameViewModel.likeInspectedPlayer(it) },
                onDismiss = { gameViewModel.dismissPlayerProfile() }
            )
        }

        activePvpConfirmation?.let { confirmingMatch ->
            PvpMatchConfirmationOverlay(
                match = confirmingMatch,
                currentUserId = authSessionState.userId,
                busy = pvpBusy,
                onConfirm = { matchId -> gameViewModel.confirmPvpMatch(matchId) },
                onDecline = { matchId -> gameViewModel.declinePvpMatch(matchId) }
            )
        }

        if (pvpResultsOverlayOpen) {
            pvpState.activeMatch?.takeIf { it.result != null }?.let { finishedMatch ->
                PvpResultsOverlay(
                    match = finishedMatch,
                    currentUserId = authSessionState.userId,
                    onClose = { gameViewModel.closePvpResultsOverlay() }
                )
            }
        }

        if (pvpHistorySheetOpen) {
            PvpMatchHistoryDialog(
                entries = pvpMatchHistory,
                onClose = { gameViewModel.closePvpHistorySheet() }
            )
        }

        connectionLostState?.let { lost ->
            ConnectionLostBlockingOverlay(
                message = lost.message,
                retrying = lost.isRetrying,
                onRetry = { gameViewModel.retryActiveConnection() }
            )
        }
        }
    }
}

@Composable
private fun StageCanvasLayer(
    screenMode: GameScreenMode,
    gameViewModel: GameViewModel,
    frameTickState: LongState,
    cosmeticAuraId: String?
) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("game_canvas")
    ) {
        // Deferred state read inside Canvas draw scope: skips Compose recomposition every frame!
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickState.longValue
        val w = size.width.toInt().coerceAtLeast(1)
        val h = size.height.toInt().coerceAtLeast(1)
        drawIntoCanvas { canvas ->
            if (screenMode == GameScreenMode.HOME ||
                screenMode == GameScreenMode.PROFILE ||
                screenMode == GameScreenMode.CHARACTERS
            ) {
                val stageCenterXRatio = when (screenMode) {
                    GameScreenMode.PROFILE -> 0.345f
                    GameScreenMode.CHARACTERS -> 0.44f
                    else -> 0.5f
                }
                gameViewModel.renderer.renderLobby(
                    engine = gameViewModel.engine,
                    targetCanvas = canvas.nativeCanvas,
                    targetWidth = w,
                    targetHeight = h,
                    dragonYawRad = gameViewModel.lobbyDragonYaw,
                    stageCenterXRatio = stageCenterXRatio,
                    cosmeticAuraId = cosmeticAuraId
                )
            } else {
                gameViewModel.renderer.render(
                    engine = gameViewModel.engine,
                    targetCanvas = canvas.nativeCanvas,
                    targetWidth = w,
                    targetHeight = h
                )
            }
        }
    }
}

@Composable
private fun InventoryPageWrapper(
    frameTickState: LongState,
    progression: com.dragonking.android.progression.PlayerProgressionState,
    gameViewModel: GameViewModel,
    graphicsSettings: com.dragonking.android.settings.GraphicsSettingsState
) {
    @Suppress("UNUSED_VARIABLE")
    val tickRead = frameTickState.longValue
    InventoryPage(
        progression = progression,
        dragonModel = gameViewModel.engine.dragonModel,
        dragonYawRad = gameViewModel.lobbyDragonYaw,
        animTime = gameViewModel.engine.animTime,
        onEquipItem = { gameViewModel.equipInventoryItem(it) },
        onUnequipItem = { gameViewModel.unequipInventoryItem(it) },
        onClose = { gameViewModel.closeInventory() },
        onDragonDragStart = { gameViewModel.startLobbyDragonDrag() },
        onDragonDrag = { deltaYawRad -> gameViewModel.rotateLobbyDragon(deltaYawRad) },
        onDragonDragEnd = { gameViewModel.endLobbyDragonDrag() },
        graphicsSettings = graphicsSettings
    )
}

@Composable
private fun PlayingBackHandler(gameViewModel: GameViewModel) {
    BackHandler {
        when {
            gameViewModel.leaveMatchDialogVisible.value -> gameViewModel.cancelLeaveMatchConfirmation()
            gameViewModel.voiceTeamAudioPanelOpen.value -> gameViewModel.closeTeamAudioPanel()
            gameViewModel.spectatorReportDialogOpen.value -> gameViewModel.dismissSpectatorReportDialog()
            gameViewModel.roundResult.value != null -> Unit
            gameViewModel.engine.levelCleared || (gameViewModel.engine.isDead && !gameViewModel.isSpectating.value) -> {
                if (!gameViewModel.isMultiplayerMatchActive.value) {
                    gameViewModel.goHome()
                }
            }
            gameViewModel.isPaused.value -> gameViewModel.resumeGame()
            else -> gameViewModel.togglePause()
        }
    }
}

@Composable
private fun PlayingSpectatorLayer(gameViewModel: GameViewModel) {
    val isSpectating by gameViewModel.isSpectating.collectAsState()
    val roundResult by gameViewModel.roundResult.collectAsState()
    val hud by gameViewModel.hudState.collectAsState()
    if (!isSpectating || roundResult != null || hud.levelCleared) return

    val spectatingTargetUserId by gameViewModel.spectatingTargetUserId.collectAsState()
    val matchLifecycleState by gameViewModel.matchLifecycleState.collectAsState()
    val spectatorFeedbackMessage by gameViewModel.spectatorFeedbackMessage.collectAsState()
    val spectatorLikeBusy by gameViewModel.spectatorLikeBusy.collectAsState()
    val likedIds by gameViewModel.likedInCurrentMatchUserIds.collectAsState()
    val reportedIds by gameViewModel.reportedInCurrentMatchUserIds.collectAsState()

    val observedPlayer = remember(matchLifecycleState, spectatingTargetUserId) {
        val snap = matchLifecycleState
        if (snap == null) {
            null
        } else {
            val targetId = spectatingTargetUserId
            (targetId?.let { snap.participantById(it) }?.takeIf { it.isEligibleSpectateTarget }
                ?: snap.activeAliveSurvivors().firstOrNull())
        }
    }
    val canSwitchTarget = remember(matchLifecycleState) {
        (matchLifecycleState?.activeAliveSurvivors()?.size ?: 0) > 1
    }
    val targetId = observedPlayer?.userId.orEmpty()

    SpectatorHudAndDetailsLayer(
        observedPlayer = observedPlayer,
        canSwitchTarget = canSwitchTarget,
        likedAlready = targetId.isNotBlank() && targetId in likedIds,
        reportedAlready = targetId.isNotBlank() && targetId in reportedIds,
        likeBusy = spectatorLikeBusy,
        feedbackMessage = spectatorFeedbackMessage,
        onPrevTarget = { gameViewModel.switchSpectatorTarget(-1) },
        onNextTarget = { gameViewModel.switchSpectatorTarget(1) },
        onLikeTarget = { gameViewModel.likeSpectatedPlayer() },
        onOpenReport = { gameViewModel.openSpectatorReportDialog() }
    )
}

@Composable
private fun PlayingHudAndBannerLayer(
    gameViewModel: GameViewModel,
    pauseTransform: HudElementTransform,
    onToggleVoiceMic: () -> Unit
) {
    val hud by gameViewModel.hudState.collectAsState()
    val networkState by gameViewModel.networkState.collectAsState()
    val disconnectProtectionActive by gameViewModel.disconnectProtectionActive.collectAsState()
    val autoReconnectBusy by gameViewModel.autoReconnectBusy.collectAsState()
    val isSpectating by gameViewModel.isSpectating.collectAsState()
    val roundResult by gameViewModel.roundResult.collectAsState()
    val isMultiplayer by gameViewModel.isMultiplayerMatchActive.collectAsState()
    val teamMode by gameViewModel.teamMode.collectAsState()
    val teamState by gameViewModel.teamState.collectAsState()
    val coopCampaignState by gameViewModel.coopCampaignState.collectAsState()
    val authSessionState by gameViewModel.authSessionState.collectAsState()
    val voicePreferredMicEnabled by gameViewModel.voicePreferredMicEnabled.collectAsState()
    val voiceConnectionStatus by gameViewModel.voiceConnectionStatus.collectAsState()
    val voiceSpeakingUserIds by gameViewModel.voiceSpeakingUserIds.collectAsState()
    val voiceTeamAudioPanelOpen by gameViewModel.voiceTeamAudioPanelOpen.collectAsState()
    val afkWarningActive by gameViewModel.afkWarningActive.collectAsState()
    val afkCountdownSeconds by gameViewModel.afkCountdownSeconds.collectAsState()
    val showVoiceHudControls = remember(isMultiplayer, teamMode, teamState, coopCampaignState, roundResult, hud.levelCleared) {
        isMultiplayer &&
            roundResult == null &&
            !hud.levelCleared &&
            gameViewModel.isTeamVoiceEligibleForCurrentMode()
    }
    val localVoiceId = authSessionState.userId.ifBlank { "local_player" }
    val localSpeaking = localVoiceId in voiceSpeakingUserIds
    val teammateSpeaking = voiceSpeakingUserIds.any { it != localVoiceId }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 12.dp, end = 12.dp, top = 10.dp)
    ) {
        TopHudBar(
            hud = hud,
            networkState = networkState,
            pauseTransform = pauseTransform,
            pauseAreaWidth = maxWidth,
            pauseAreaHeight = maxHeight,
            onPauseClick = {
                if ((!hud.isDead || isSpectating) && !hud.levelCleared && roundResult == null) {
                    gameViewModel.togglePause()
                }
            },
            showVoiceHudControls = showVoiceHudControls,
            voiceMicEnabled = voicePreferredMicEnabled,
            voiceConnectionStatus = voiceConnectionStatus,
            voiceLocalSpeaking = localSpeaking,
            voiceTeammateSpeaking = teammateSpeaking,
            voiceTeamAudioPanelOpen = voiceTeamAudioPanelOpen,
            onToggleVoiceMic = onToggleVoiceMic,
            onToggleTeamAudioPanel = { gameViewModel.toggleTeamAudioPanel() },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        if (afkWarningActive && !hud.levelCleared && roundResult == null) {
            AfkWarningHudBanner(
                remainingSeconds = afkCountdownSeconds,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 82.dp)
            )
        }

        if ((autoReconnectBusy || disconnectProtectionActive) && !hud.levelCleared) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 46.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0xEB2A140B),
                        bottomColor = Color(0xEB180B06),
                        borderColor = DragonAmber,
                        borderWidth = 1.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp)
                    .testTag("multiplayer_reconnect_status_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(if (autoReconnectBusy) DragonGold else DragonAmber)
                )
                Text(
                    text = if (autoReconnectBusy) {
                        stringResource(R.string.multiplayer_reconnecting_banner)
                    } else {
                        stringResource(R.string.multiplayer_disconnect_protected_banner)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 0.8.sp
                    ),
                    color = DragonGold
                )
            }
        }

        if (hud.checkpointActivatedRecently && !hud.isDead && !hud.levelCleared) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 50.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0xE0132436),
                        bottomColor = Color(0xE00C1522),
                        borderColor = Color(0xFF8BE9FD),
                        borderWidth = 1.dp
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .testTag("checkpoint_saved_badge"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(Color(0xFF8BE9FD))
                )
                Text(
                    text = stringResource(R.string.checkpoint_saved_banner),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        letterSpacing = 1.1.sp
                    ),
                    color = Color(0xFFE0FAFF)
                )
            }
        } else if (hud.bossActive && !hud.isDead && !hud.levelCleared) {
            val maxHp = hud.bossMaxHp.coerceAtLeast(1)
            val segSpan = maxHp / 3
            val rem = maxHp - segSpan * 3
            val segLimits = intArrayOf(segSpan, segSpan, segSpan + rem)
            var consumed = 0
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp)
                    .widthIn(min = 210.dp, max = 278.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0xEB220B14),
                        bottomColor = Color(0xEB10050A),
                        borderColor = Color(0xFFE61E3A),
                        borderWidth = 1.1.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("vorak_boss_hp_hud"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = hud.bossName.ifBlank { stringResource(R.string.boss_vorak_name) },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.1.sp
                        ),
                        color = DragonGold
                    )
                    Text(
                        text = "${hud.bossHp}/${hud.bossMaxHp}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = UiTextPrimary
                    )
                }
                if (hud.bossTitle.isNotBlank()) {
                    Text(
                        text = hud.bossTitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 8.5.sp,
                            letterSpacing = 0.7.sp
                        ),
                        color = UiCrimsonLight,
                        maxLines = 1
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    for (segIdx in 0..2) {
                        val span = segLimits[segIdx].coerceAtLeast(1)
                        val segFill = ((hud.bossHp - consumed).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                        consumed += span
                        val isCurrentPhaseSeg = (hud.bossPhase == 1 && segIdx == 2) ||
                            (hud.bossPhase == 2 && segIdx == 1) ||
                            (hud.bossPhase >= 3 && segIdx == 0)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(7.dp)
                                .background(Color(0xAA0C060A))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(segFill)
                                    .height(7.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            if (isCurrentPhaseSeg) {
                                                listOf(Color(0xFFFF384F), DragonAmber)
                                            } else {
                                                listOf(DragonCrimson, Color(0xFFB3243B))
                                            }
                                        )
                                    )
                            )
                        }
                    }
                }
                if (hud.goalLocked) {
                    Text(
                        text = stringResource(R.string.goal_locked_boss_hint),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 8.5.sp,
                            letterSpacing = 0.5.sp
                        ),
                        color = UiCrimsonLight,
                        maxLines = 1
                    )
                }
            }
        } else if (hud.eliteActive && hud.distancePercent >= 74 && !hud.isDead && !hud.levelCleared) {
            val hpFraction = if (hud.eliteMaxHp > 0) {
                (hud.eliteHp.toFloat() / hud.eliteMaxHp.toFloat()).coerceIn(0f, 1f)
            } else 0f
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp)
                    .widthIn(min = 180.dp, max = 240.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0xE6261219),
                        bottomColor = Color(0xE614090D),
                        borderColor = DragonCrimson,
                        borderWidth = 1.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp)
                    .testTag("elite_boss_hp_hud"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = hud.eliteTitle.ifBlank { stringResource(R.string.boss_citadel_warden) },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.9.sp
                        ),
                        color = DragonGold
                    )
                    Text(
                        text = "${hud.eliteHp}/${hud.eliteMaxHp}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = UiTextPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(Color(0xAA0C080D))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(hpFraction)
                            .height(6.dp)
                            .background(Brush.horizontalGradient(listOf(DragonCrimson, DragonAmber)))
                    )
                }
                if (hud.goalLocked && hud.distancePercent >= 84) {
                    Text(
                        text = stringResource(R.string.goal_locked_elite_hint),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 8.5.sp,
                            letterSpacing = 0.5.sp
                        ),
                        color = UiCrimsonLight,
                        maxLines = 1
                    )
                }
            }
        }

        // Underwater Oxygen Gauge (Level 4 Drowned Depths)
        if ((hud.isUnderwater || hud.oxygenRatio < 0.99f) && !hud.isDead && !hud.levelCleared) {
            val o2Color = if (hud.oxygenRatio < 0.30f) UiCrimsonLight else Color(0xFF4FE3FF)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 50.dp, start = 4.dp)
                    .width(136.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0xCC102230),
                        bottomColor = Color(0xCC09131C),
                        borderColor = o2Color,
                        borderWidth = 0.9.dp
                    )
                    .padding(horizontal = 8.dp, vertical = 5.dp)
                    .testTag("oxygen_hud_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.hud_oxygen_label),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp
                    ),
                    color = o2Color
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .background(Color(0xAA080D14))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(hud.oxygenRatio.coerceIn(0f, 1f))
                            .height(5.dp)
                            .background(o2Color)
                    )
                }
            }
        }

        // Traversal & Storm Telemetry Chips
        if (!hud.isDead && !hud.levelCleared) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 56.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (hud.isGliding) {
                    Text(
                        text = stringResource(R.string.hud_gliding_badge),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            letterSpacing = 0.8.sp
                        ),
                        color = Color(0xFF8BE9FD),
                        modifier = Modifier
                            .dragonGlassPanel(
                                cornerRadius = 0.dp,
                                topColor = Color(0xCC112030),
                                bottomColor = Color(0xCC0B1420),
                                borderColor = Color(0xFF8BE9FD),
                                borderWidth = 0.8.dp
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("gliding_hud_badge")
                    )
                }
                if (hud.isFreefalling) {
                    Text(
                        text = stringResource(R.string.hud_freefall_badge),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            letterSpacing = 0.8.sp
                        ),
                        color = DragonAmber,
                        modifier = Modifier
                            .dragonGlassPanel(
                                cornerRadius = 0.dp,
                                topColor = Color(0xCC241812),
                                bottomColor = Color(0xCC140D0A),
                                borderColor = DragonAmber,
                                borderWidth = 0.8.dp
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("freefall_hud_badge")
                    )
                }
                if (hud.windWarning > 0.1f || kotlin.math.abs(hud.windForceX) > 8f) {
                    Text(
                        text = stringResource(R.string.hud_wind_warning),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            letterSpacing = 0.8.sp
                        ),
                        color = UiCrimsonLight,
                        modifier = Modifier
                            .dragonGlassPanel(
                                cornerRadius = 0.dp,
                                topColor = Color(0xCC2A1216),
                                bottomColor = Color(0xCC16090B),
                                borderColor = DragonCrimson,
                                borderWidth = 0.8.dp
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("wind_warning_hud_badge")
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayingTouchControlsLayer(
    gameViewModel: GameViewModel,
    controlsSettings: com.dragonking.android.settings.ControlsSettingsState,
    blockedByModal: Boolean
) {
    val isPaused by gameViewModel.isPaused.collectAsState()
    val leaveMatchDialogVisible by gameViewModel.leaveMatchDialogVisible.collectAsState()
    val voiceTeamAudioPanelOpen by gameViewModel.voiceTeamAudioPanelOpen.collectAsState()
    val isSpectating by gameViewModel.isSpectating.collectAsState()
    val roundResult by gameViewModel.roundResult.collectAsState()
    val runEnded by remember(gameViewModel) {
        gameViewModel.hudState
            .map { it.isDead || it.levelCleared }
            .distinctUntilChanged()
    }.collectAsState(initial = false)
    val abilitySlots by remember(gameViewModel) {
        gameViewModel.hudState
            .map { it.abilitySlots }
            .distinctUntilChanged()
    }.collectAsState(initial = gameViewModel.hudState.value.abilitySlots)
    val onLeft = remember(gameViewModel) { gameViewModel.inputController::setTouchLeft }
    val onRight = remember(gameViewModel) { gameViewModel.inputController::setTouchRight }
    val onJump = remember(gameViewModel) { gameViewModel.inputController::setTouchJump }
    val onFire = remember(gameViewModel) { gameViewModel.inputController::setTouchFire }
    val onAbility = remember(gameViewModel) { gameViewModel.inputController::setTouchAbility }

    if (!isSpectating && roundResult == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            GameTouchControls(
                onLeftChanged = onLeft,
                onRightChanged = onRight,
                onJumpChanged = onJump,
                onFireChanged = onFire,
                controlsSettings = controlsSettings,
                enabled = !isPaused && !leaveMatchDialogVisible && !voiceTeamAudioPanelOpen && !isSpectating && roundResult == null && !runEnded && !blockedByModal,
                abilitySlots = abilitySlots,
                onAbilityChanged = onAbility,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun PlayingStateOverlaysLayer(
    gameViewModel: GameViewModel,
    soundEnabled: Boolean,
    settingsOpen: Boolean,
    hudEditorOpen: Boolean,
    nextLevelNotice: Boolean,
    onToggleVoiceMic: () -> Unit
) {
    val isPaused by gameViewModel.isPaused.collectAsState()
    val hud by gameViewModel.hudState.collectAsState()
    val isMultiplayer by gameViewModel.isMultiplayerMatchActive.collectAsState()
    val leaveDialogVisible by gameViewModel.leaveMatchDialogVisible.collectAsState()
    val leaveBusy by gameViewModel.leaveMatchBusy.collectAsState()
    val isSpectating by gameViewModel.isSpectating.collectAsState()
    val spectatingTargetUserId by gameViewModel.spectatingTargetUserId.collectAsState()
    val matchLifecycleState by gameViewModel.matchLifecycleState.collectAsState()
    val roundResult by gameViewModel.roundResult.collectAsState()
    val spectatorReportDialogOpen by gameViewModel.spectatorReportDialogOpen.collectAsState()
    val spectatorReportBusy by gameViewModel.spectatorReportBusy.collectAsState()
    val spectatorFeedbackMessage by gameViewModel.spectatorFeedbackMessage.collectAsState()
    val voiceTeamAudioPanelOpen by gameViewModel.voiceTeamAudioPanelOpen.collectAsState()
    val voicePreferredMicEnabled by gameViewModel.voicePreferredMicEnabled.collectAsState()
    val voiceRoomSnapshot by gameViewModel.voiceRoomSnapshot.collectAsState()
    val voiceConnectionStatus by gameViewModel.voiceConnectionStatus.collectAsState()
    val voiceAudioRoute by gameViewModel.voiceAudioRoute.collectAsState()
    val voiceSpeakingUserIds by gameViewModel.voiceSpeakingUserIds.collectAsState()
    val voicePermissionFeedback by gameViewModel.voicePermissionFeedback.collectAsState()
    val voiceErrorMessage by gameViewModel.voiceErrorMessage.collectAsState()
    val authSessionState by gameViewModel.authSessionState.collectAsState()

    if (isPaused && (!hud.isDead || isSpectating) && !hud.levelCleared && roundResult == null && !settingsOpen && !hudEditorOpen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x990A0B10))
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    }
            )
            PauseMenuOverlay(
                soundEnabled = soundEnabled,
                isMultiplayer = isMultiplayer,
                onResume = { gameViewModel.resumeGame() },
                onRestart = { gameViewModel.resetLevel() },
                onToggleSound = { gameViewModel.toggleSound() },
                onOpenSettings = { gameViewModel.openSettings() },
                onHome = { gameViewModel.goHome() },
                onLeaveMatch = { gameViewModel.requestLeaveMatchConfirmation() }
            )
        }
    }

    if (isMultiplayer && voiceTeamAudioPanelOpen && !hud.levelCleared && roundResult == null && !settingsOpen && !hudEditorOpen) {
        TeamAudioControlPanel(
            currentUserId = authSessionState.userId,
            voiceRoom = voiceRoomSnapshot,
            localMicEnabled = voicePreferredMicEnabled,
            connectionStatus = voiceConnectionStatus,
            audioRoute = voiceAudioRoute,
            activeSpeakingUserIds = voiceSpeakingUserIds,
            feedbackMessage = voicePermissionFeedback ?: voiceErrorMessage,
            onToggleOwnMic = onToggleVoiceMic,
            onTogglePeerMute = { gameViewModel.toggleVoicePeerPairwiseMute(it) },
            onSelectAudioRoute = { gameViewModel.setVoiceAudioRoute(it) },
            onClose = { gameViewModel.closeTeamAudioPanel() }
        )
    }

    if (isSpectating && spectatorReportDialogOpen && roundResult == null && !settingsOpen && !hudEditorOpen) {
        val targetName = spectatingTargetUserId
            ?.let { matchLifecycleState?.participantById(it)?.username }
            ?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.player_profile_fallback)
        SpectatorReportDialog(
            targetUsername = targetName,
            busy = spectatorReportBusy,
            errorMessage = spectatorFeedbackMessage,
            onSubmit = { reason, details -> gameViewModel.submitSpectatorReport(reason, details) },
            onCancel = { gameViewModel.dismissSpectatorReportDialog() }
        )
    }

    if (leaveDialogVisible && !settingsOpen && !hudEditorOpen) {
        LeaveMatchConfirmationDialog(
            busy = leaveBusy,
            onConfirm = { gameViewModel.confirmLeaveMultiplayerMatch() },
            onCancel = { gameViewModel.cancelLeaveMatchConfirmation() }
        )
    }

    if (hud.levelCleared) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x880A0B10))
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    }
            )
            VictoryPopupOverlay(
                hud = hud,
                nextLevelNotice = nextLevelNotice,
                onHome = { gameViewModel.goHome() },
                onRestart = { gameViewModel.resetLevel() },
                onNext = { gameViewModel.playNextLevel() }
            )
        }
    } else if (isMultiplayer && roundResult != null) {
        RoundEndedOverlay(
            roundResult = roundResult!!,
            onReturnLobby = { gameViewModel.returnToLobbyFromEndedRound() }
        )
    } else if (hud.isDead && !isMultiplayer && !isSpectating) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x880A0B10))
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    }
            )
            DefeatBannerOverlay(
                hud = hud,
                onRetry = { gameViewModel.retryFromDefeat() },
                onHome = { gameViewModel.goHome() }
            )
        }
    }
}

@Composable
private fun PerformanceOverlayAndNoticeLayer(
    gameViewModel: GameViewModel,
    screenMode: GameScreenMode,
    showPerformanceOverlay: Boolean
) {
    val activeScreen = screenMode == GameScreenMode.HOME || screenMode == GameScreenMode.PLAYING
    if (!activeScreen) return
    val graphicsRollbackNotice by gameViewModel.graphicsRollbackNotice.collectAsState()
    if (!showPerformanceOverlay && graphicsRollbackNotice == null) {
        val fallbackFlow = remember(gameViewModel) {
            gameViewModel.performanceTelemetry.map { it.fallbackNotification }.distinctUntilChanged()
        }
        val fallback by fallbackFlow.collectAsState(initial = null)
        if (fallback != null) {
            Box(modifier = Modifier.fillMaxSize()) {
                GraphicsNoticeBanner(
                    message = fallback!!,
                    isError = false,
                    onDismiss = { gameViewModel.dismissPerformanceFallbackNotice() },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(top = 10.dp)
                )
            }
        }
        return
    }

    val performanceTelemetry by gameViewModel.performanceTelemetry.collectAsState()
    Box(modifier = Modifier.fillMaxSize()) {
        if (showPerformanceOverlay) {
            PerformanceOverlayPill(
                telemetry = performanceTelemetry,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 8.dp)
            )
        }

        val activeNotice = graphicsRollbackNotice ?: performanceTelemetry.fallbackNotification
        if (activeNotice != null) {
            GraphicsNoticeBanner(
                message = activeNotice,
                isError = graphicsRollbackNotice != null,
                onDismiss = {
                    if (graphicsRollbackNotice != null) {
                        gameViewModel.clearGraphicsRollbackNotice()
                    } else {
                        gameViewModel.dismissPerformanceFallbackNotice()
                    }
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = if (showPerformanceOverlay) 40.dp else 10.dp)
            )
        }
    }
}

@Composable
private fun PerformanceOverlayPill(
    telemetry: PerformanceTelemetrySnapshot,
    modifier: Modifier = Modifier
) {
    val summary = buildString {
        append("${telemetry.averageFps} FPS")
        append(" • ${String.format(Locale.US, "%.1f", telemetry.avgFrameTimeMs)}ms")
        append(" • ${telemetry.activeInternalWidth}×${telemetry.activeInternalHeight}")
        if (telemetry.isDynamicScalingActive) {
            append(" • DYN ${(telemetry.dynamicScaleFactor * 100f).roundToInt()}%")
        }
        if (telemetry.isHdrBufferActive) {
            append(" • HDR")
        }
    }
    Row(
        modifier = modifier
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xCC0D131E),
                bottomColor = Color(0xCC080B12),
                borderColor = if (telemetry.memoryPressureWarning) DragonAmber else UiBorderGoldSoft,
                borderWidth = 0.8.dp
            )
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("performance_overlay_pill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(if (telemetry.averageFps >= 50) McXpGreen else DragonAmber)
        )
        Text(
            text = summary,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.4.sp
            ),
            color = UiTextPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun GraphicsNoticeBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val border = if (isError) UiCrimsonLight else DragonGold
    Row(
        modifier = modifier
            .widthIn(max = 460.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xEB1B202E),
                bottomColor = Color(0xEB10141E),
                borderColor = border,
                borderWidth = 1.dp
            )
            .padding(start = 12.dp, top = 2.dp, end = 4.dp, bottom = 2.dp)
            .testTag("graphics_notice_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp
            ),
            color = UiTextPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 2
        )
        Box(
            modifier = Modifier
                .height(48.dp)
                .clickable(onClick = onDismiss)
                .padding(horizontal = 10.dp)
                .testTag("graphics_notice_dismiss"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "OK",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp
                ),
                color = border
            )
        }
    }
}

@Composable
internal fun TopHudBar(
    hud: HudSnapshot,
    networkState: NetworkStateSnapshot = NetworkStateSnapshot(),
    pauseTransform: HudElementTransform,
    pauseAreaWidth: androidx.compose.ui.unit.Dp,
    pauseAreaHeight: androidx.compose.ui.unit.Dp,
    onPauseClick: () -> Unit,
    showVoiceHudControls: Boolean = false,
    voiceMicEnabled: Boolean = false,
    voiceConnectionStatus: com.dragonking.android.backend.VoiceConnectionStatus = com.dragonking.android.backend.VoiceConnectionStatus.DISCONNECTED,
    voiceLocalSpeaking: Boolean = false,
    voiceTeammateSpeaking: Boolean = false,
    voiceTeamAudioPanelOpen: Boolean = false,
    onToggleVoiceMic: () -> Unit = {},
    onToggleTeamAudioPanel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clampedPause = pauseTransform.clamped()
    val density = LocalDensity.current
    val areaWPx = with(density) { pauseAreaWidth.toPx() }
    val areaHPx = with(density) { pauseAreaHeight.toPx() }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        // Top-Left Group: Pause button + Life Hearts capsule + Live Ping Indicator + Team Voice HUD buttons
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val pauseLabel = stringResource(R.string.action_pause)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        translationX = areaWPx * clampedPause.offsetXFraction
                        translationY = areaHPx * clampedPause.offsetYFraction
                        scaleX = clampedPause.scale
                        scaleY = clampedPause.scale
                        alpha = clampedPause.alpha
                    }
                    .clip(CircleShape)
                    .clickable(onClick = onPauseClick)
                    .testTag("pause_button")
                    .semantics { contentDescription = pauseLabel },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(Color(0xD92D384F), Color(0xD9181F2E), Color(0xE00D111A))
                            )
                        )
                        .border(1.2.dp, UiBorderSubtle, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    PixelHudIcon(
                        kind = PixelHudIconKind.PAUSE,
                        tint = UiTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .height(40.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0xBD182030),
                        bottomColor = Color(0xBD0F1420),
                        borderColor = UiBorderSubtle
                    )
                    .padding(horizontal = 12.dp)
                    .testTag("hearts_hud_card"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                for (i in 1..hud.maxHp) {
                    val filled = i <= hud.hp
                    val heartDesc = if (filled) "Heart full" else "Heart empty"
                    PixelHudIcon(
                        kind = if (filled) PixelHudIconKind.HEART_FULL else PixelHudIconKind.HEART_EMPTY,
                        tint = if (filled) DragonCrimson else Color(0xFF4A5368),
                        modifier = Modifier
                            .size(17.dp)
                            .semantics { contentDescription = heartDesc }
                    )
                }
            }

            LivePingIndicator(networkState = networkState)

            if (showVoiceHudControls) {
                GameplayVoiceHudButtons(
                    micEnabled = voiceMicEnabled,
                    connectionStatus = voiceConnectionStatus,
                    isSpeaking = voiceLocalSpeaking,
                    anyTeammateSpeaking = voiceTeammateSpeaking,
                    teamAudioPanelOpen = voiceTeamAudioPanelOpen,
                    onToggleOwnMic = onToggleVoiceMic,
                    onToggleTeamAudioPanel = onToggleTeamAudioPanel
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Top-Right Group: Sleek Coins + Run Timer HUD capsule
        Column(
            modifier = Modifier
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = Color(0xBD182030),
                    bottomColor = Color(0xBD0F1420),
                    borderColor = UiBorderSubtle
                )
                .padding(horizontal = 12.dp, vertical = 7.dp)
                .testTag("top_right_hud"),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.COIN,
                    tint = DragonGold,
                    modifier = Modifier
                        .size(14.dp)
                        .semantics { contentDescription = "Coins" }
                )
                Text(
                    text = "${hud.gems}/${hud.totalGems}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 0.4.sp
                    ),
                    color = UiTextPrimary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.CLOCK,
                    tint = UiTextSecondary,
                    modifier = Modifier
                        .size(13.dp)
                        .semantics { contentDescription = "Timer" }
                )
                Text(
                    text = formatRunTimer(hud.elapsedSeconds),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 0.6.sp
                    ),
                    color = DragonGold
                )
            }
        }
    }
}

@Composable
internal fun PauseMenuOverlay(
    soundEnabled: Boolean,
    isMultiplayer: Boolean = false,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onToggleSound: () -> Unit,
    onOpenSettings: () -> Unit,
    onHome: () -> Unit,
    onLeaveMatch: () -> Unit = onHome,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(284.dp)
            .verticalScroll(rememberScrollState())
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xF21B2232),
                bottomColor = Color(0xF5111622),
                borderColor = UiBorderGold,
                borderWidth = 1.dp
            )
            .padding(horizontal = 20.dp, vertical = 18.dp)
            .testTag("pause_menu_overlay"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.pause_title),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                letterSpacing = 1.4.sp
            ),
            color = DragonGold
        )
        if (isMultiplayer) {
            Text(
                text = stringResource(R.string.multiplayer_pause_running_notice),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 9.5.sp,
                    letterSpacing = 0.6.sp
                ),
                color = DragonAmber,
                modifier = Modifier.testTag("multiplayer_pause_running_notice")
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, UiBorderGoldSoft, Color.Transparent)
                    )
                )
        )
        Spacer(modifier = Modifier.height(2.dp))

        DragonGoldActionButton(
            label = stringResource(R.string.action_resume),
            onClick = onResume,
            fontSize = 14.sp,
            cornerRadius = 0.dp,
            tag = "resume_button",
            modifier = Modifier.fillMaxWidth()
        )

        if (!isMultiplayer) {
            DragonTacticalButton(
                label = stringResource(R.string.action_restart),
                icon = PixelHudIconKind.RESET,
                iconTint = UiTextPrimary,
                fontSize = 13.sp,
                cornerRadius = 0.dp,
                tag = "restart_button",
                onClick = onRestart,
                modifier = Modifier.fillMaxWidth()
            )
        }

        DragonTacticalButton(
            label = if (soundEnabled) stringResource(R.string.sound_on) else stringResource(R.string.sound_off),
            icon = if (soundEnabled) PixelHudIconKind.SOUND_ON else PixelHudIconKind.SOUND_OFF,
            iconTint = if (soundEnabled) McXpGreen else DragonCrimson,
            borderColor = if (soundEnabled) UiEmeraldLight.copy(alpha = 0.55f) else UiBorderSubtle,
            fontSize = 13.sp,
            cornerRadius = 0.dp,
            tag = "sound_toggle_button",
            onClick = onToggleSound,
            modifier = Modifier.fillMaxWidth()
        )

        DragonTacticalButton(
            label = stringResource(R.string.settings_title),
            icon = PixelHudIconKind.SETTINGS,
            iconTint = DragonGold,
            borderColor = UiBorderGoldSoft,
            fontSize = 13.sp,
            cornerRadius = 0.dp,
            tag = "pause_settings_button",
            onClick = onOpenSettings,
            modifier = Modifier.fillMaxWidth()
        )

        DragonTacticalButton(
            label = if (isMultiplayer) stringResource(R.string.action_leave_match) else stringResource(R.string.action_home),
            icon = if (isMultiplayer) PixelHudIconKind.LOGOUT else PixelHudIconKind.HOME,
            iconTint = if (isMultiplayer) DragonCrimson else DragonGold,
            borderColor = if (isMultiplayer) DragonCrimson.copy(alpha = 0.7f) else UiBorderSubtle,
            fontSize = 13.sp,
            cornerRadius = 0.dp,
            tag = "pause_home_button",
            onClick = if (isMultiplayer) onLeaveMatch else onHome,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun LeaveMatchConfirmationDialog(
    busy: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xB805070B))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                }
        )
        Column(
            modifier = Modifier
                .width(304.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = Color(0xF5251218),
                    bottomColor = Color(0xF514090D),
                    borderColor = DragonCrimson,
                    borderWidth = 1.2.dp
                )
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .testTag("leave_match_confirm_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.leave_match_confirm_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    letterSpacing = 1.2.sp
                ),
                color = UiCrimsonLight
            )
            Text(
                text = stringResource(R.string.leave_match_confirm_body),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 12.sp
                ),
                color = UiTextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DragonTacticalButton(
                    label = stringResource(R.string.leave_match_cancel_action),
                    icon = PixelHudIconKind.CLOSE_X,
                    iconTint = UiTextPrimary,
                    fontSize = 12.5.sp,
                    cornerRadius = 0.dp,
                    tag = "leave_match_cancel_button",
                    onClick = { if (!busy) onCancel() },
                    modifier = Modifier.weight(1f)
                )
                DragonTacticalButton(
                    label = stringResource(R.string.leave_match_confirm_action),
                    icon = PixelHudIconKind.LOGOUT,
                    iconTint = UiCrimsonLight,
                    borderColor = DragonCrimson,
                    fontSize = 12.5.sp,
                    cornerRadius = 0.dp,
                    tag = "leave_match_confirm_button",
                    onClick = { if (!busy) onConfirm() },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun VictoryPopupOverlay(
    hud: HudSnapshot,
    nextLevelNotice: Boolean,
    onHome: () -> Unit,
    onRestart: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stars = hud.victoryStars.coerceIn(1, 3)

    Column(
        modifier = modifier
            .widthIn(min = 356.dp, max = 440.dp)
            .verticalScroll(rememberScrollState())
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xF21C2334),
                bottomColor = Color(0xF5111622),
                borderColor = UiBorderGold,
                borderWidth = 1.dp
            )
            .padding(horizontal = 22.dp, vertical = 18.dp)
            .testTag("victory_popup_overlay"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.banner_victory),
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                letterSpacing = 1.8.sp
            ),
            color = DragonGold
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .testTag("victory_stars_row")
                .semantics { contentDescription = "Victory rating $stars of 3 stars" }
        ) {
            for (i in 1..3) {
                val earned = i <= stars
                val starSize = if (i == 2) 38.dp else 30.dp
                val yOffset = if (i == 2) (-4).dp else 0.dp
                PixelHudIcon(
                    kind = if (earned) PixelHudIconKind.STAR_FULL else PixelHudIconKind.STAR_EMPTY,
                    tint = if (earned) DragonGold else Color(0xFF475066),
                    modifier = Modifier
                        .offset(y = yOffset)
                        .size(starSize)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassInset,
                    bottomColor = Color(0xD90B0E16),
                    borderColor = UiBorderSubtle
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            VictoryStatItem(
                icon = PixelHudIconKind.COIN,
                iconTint = DragonGold,
                valueText = "${hud.gems}/${hud.totalGems}",
                desc = "Coins collected",
                tag = "victory_stat_coins"
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(UiBorderSubtle)
            )
            VictoryStatItem(
                icon = PixelHudIconKind.CLOCK,
                iconTint = UiTextSecondary,
                valueText = formatRunTimer(hud.elapsedSeconds),
                desc = "Completion time",
                tag = "victory_stat_time"
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(UiBorderSubtle)
            )
            VictoryStatItem(
                icon = PixelHudIconKind.HEART_FULL,
                iconTint = DragonCrimson,
                valueText = "${hud.hp}/${hud.maxHp}",
                desc = "Remaining hearts",
                tag = "victory_stat_hearts"
            )
        }

        if (nextLevelNotice) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RectangleShape)
                    .background(Color(0x28F6B83B))
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = Color(0x33F6B83B),
                        bottomColor = Color(0x1EE59A17),
                        borderColor = UiBorderGoldSoft
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("next_level_notice"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.next_level_unavailable),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    ),
                    color = DragonGold
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DragonTacticalButton(
                label = stringResource(R.string.action_home),
                icon = PixelHudIconKind.HOME,
                iconTint = UiTextPrimary,
                fontSize = 12.sp,
                cornerRadius = 0.dp,
                tag = "victory_home_button",
                onClick = onHome,
                modifier = Modifier.weight(1f)
            )
            DragonTacticalButton(
                label = stringResource(R.string.action_restart),
                icon = PixelHudIconKind.RESET,
                iconTint = UiTextPrimary,
                fontSize = 12.sp,
                cornerRadius = 0.dp,
                tag = "victory_restart_button",
                onClick = onRestart,
                modifier = Modifier.weight(1f)
            )
            DragonGoldActionButton(
                label = stringResource(R.string.action_next),
                icon = PixelHudIconKind.NEXT,
                iconSize = 15.dp,
                fontSize = 13.sp,
                cornerRadius = 0.dp,
                tag = "victory_next_button",
                onClick = onNext,
                modifier = Modifier.weight(1.05f)
            )
        }
    }
}

@Composable
private fun VictoryStatItem(
    icon: PixelHudIconKind,
    iconTint: Color,
    valueText: String,
    desc: String,
    tag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.testTag(tag)
    ) {
        PixelHudIcon(
            kind = icon,
            tint = iconTint,
            modifier = Modifier
                .size(16.dp)
                .semantics { contentDescription = desc }
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            ),
            color = UiTextPrimary
        )
    }
}

@Composable
private fun DefeatBannerOverlay(
    hud: HudSnapshot,
    onRetry: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(min = 300.dp, max = 380.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xF2241A22),
                bottomColor = Color(0xF512141E),
                borderColor = UiCrimsonLight.copy(alpha = 0.72f),
                borderWidth = 1.dp
            )
            .padding(horizontal = 22.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.banner_defeat),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                letterSpacing = 1.4.sp
            ),
            color = UiCrimsonLight
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassInset,
                    bottomColor = Color(0xCC0B0E16),
                    borderColor = UiBorderSubtle
                )
                .padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "COINS ${hud.gems}/${hud.totalGems}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = DragonGold
            )
            Text(
                text = "•",
                style = MaterialTheme.typography.labelSmall,
                color = UiTextMuted
            )
            Text(
                text = "TIME ${formatRunTimer(hud.elapsedSeconds)}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = UiTextSecondary
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DragonTacticalButton(
                label = stringResource(R.string.action_home),
                icon = PixelHudIconKind.HOME,
                iconTint = UiTextPrimary,
                fontSize = 12.sp,
                cornerRadius = 0.dp,
                tag = "defeat_home_button",
                onClick = onHome,
                modifier = Modifier.weight(1f)
            )
            DragonTacticalButton(
                label = stringResource(if (hud.hasCheckpoint) R.string.action_respawn else R.string.action_retry),
                icon = PixelHudIconKind.RESET,
                iconTint = UiTextPrimary,
                topColor = Color(0xEB6B222E),
                bottomColor = Color(0xEB46141D),
                borderColor = UiCrimsonLight,
                textColor = UiTextPrimary,
                fontSize = 12.sp,
                cornerRadius = 0.dp,
                tag = "retry_button",
                onClick = onRetry,
                modifier = Modifier.weight(1.2f)
            )
        }
    }
}

internal fun formatRunTimer(totalSeconds: Int): String {
    val clamped = totalSeconds.coerceAtLeast(0)
    val mins = (clamped / 60).coerceAtMost(99)
    val secs = clamped % 60
    return "%02d:%02d".format(mins, secs)
}
