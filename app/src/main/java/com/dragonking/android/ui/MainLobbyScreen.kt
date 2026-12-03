package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.backend.CoopCampaignState
import com.dragonking.android.backend.IncomingFriendRequestItem
import com.dragonking.android.backend.PlayerTeamState
import com.dragonking.android.backend.RemoteServerCatalogSnapshot
import com.dragonking.android.backend.RoyaleSpinOutcome
import com.dragonking.android.backend.SocialPlayerSummary
import com.dragonking.android.backend.VoiceConnectionStatus
import com.dragonking.android.backend.WorldRequestItem
import com.dragonking.android.progression.PlayerWallet
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiEmeraldDeep
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary
import kotlin.math.PI

enum class LobbyPlaceholderSection(
    val title: String,
    val icon: PixelHudIconKind
) {
    COINS("COINS", PixelHudIconKind.COIN),
    GEMS("GEMS", PixelHudIconKind.RED_HEX_GEM),
    MAIL("MAIL", PixelHudIconKind.MAIL),
    SETTINGS("SETTINGS", PixelHudIconKind.SETTINGS),
    STORE("STORE", PixelHudIconKind.SHOP),
    LUCK_ROYAL("LUCK ROYAL", PixelHudIconKind.REWARDS),
    DRAGON_PASS("DRAGON PASS", PixelHudIconKind.DRAGON_PASS),
    CHARACTERS("CHARACTERS", PixelHudIconKind.CHARACTERS),
    INVENTORY("INVENTORY", PixelHudIconKind.INVENTORY),
    EVENTS("EVENTS", PixelHudIconKind.EVENTS)
}

@Composable
fun MainLobbyOverlay(
    selectedLevelNumber: Int,
    stageName: String,
    bestStars: Int,
    soundEnabled: Boolean,
    playerName: String = "",
    accountLevel: Int = 1,
    accountXpProgress: Float = 0f,
    walletCoins: Int = 0,
    walletGems: Int = 0,
    unreadMailCount: Int = 0,
    hasEventsNotification: Boolean = false,
    activePlaceholder: LobbyPlaceholderSection?,
    onSelectPlaceholder: (LobbyPlaceholderSection) -> Unit,
    onDismissPlaceholder: () -> Unit,
    onToggleSound: () -> Unit,
    onOpenSettings: () -> Unit = {},
    settingsOpen: Boolean = false,
    onOpenProfile: () -> Unit,
    onOpenCharacters: () -> Unit = {},
    onOpenInventory: () -> Unit = {},
    onOpenEvents: () -> Unit = {},
    onOpenMail: () -> Unit = {},
    onOpenModeSelection: () -> Unit,
    onStartGame: () -> Unit,
    onDragonDragStart: () -> Unit = {},
    onDragonDrag: (Float) -> Unit = {},
    onDragonDragEnd: () -> Unit = {},
    wallet: PlayerWallet = PlayerWallet(coins = walletCoins, gems = walletGems),
    ownedItemIds: Set<String> = emptySet(),
    equippedCosmeticId: String? = null,
    remoteCatalog: RemoteServerCatalogSnapshot = RemoteServerCatalogSnapshot(),
    royalePityCount: Int = 0,
    royaleLastOutcome: RoyaleSpinOutcome? = null,
    liveOpsFeedback: String? = null,
    onClearLiveOpsFeedback: () -> Unit = {},
    onClearRoyaleOutcome: () -> Unit = {},
    onPurchaseStoreOffer: (String) -> Unit = {},
    onSpinRoyale: (Int) -> Unit = {},
    onClaimPassTier: (Int, String) -> Unit = { _, _ -> },
    onUnlockPassPremium: () -> Unit = {},
    selectedTeamMode: TeamMode = TeamMode.SOLO,
    teamPanelExpanded: Boolean = false,
    onToggleTeamPanel: () -> Unit = {},
    onSelectTeamMode: (TeamMode) -> Unit = {},
    friendsPanelOpen: Boolean = false,
    friendsList: List<SocialPlayerSummary> = emptyList(),
    incomingFriendRequests: List<IncomingFriendRequestItem> = emptyList(),
    socialSearchResults: List<SocialPlayerSummary> = emptyList(),
    socialSearchQuery: String = "",
    socialBusy: Boolean = false,
    socialFeedbackMessage: String? = null,
    onOpenFriendsPanel: () -> Unit = {},
    onCloseFriendsPanel: () -> Unit = {},
    onSocialSearchQueryChange: (String) -> Unit = {},
    onSocialSearchSubmit: (String) -> Unit = {},
    onAcceptFriendRequest: (String) -> Unit = {},
    onRejectFriendRequest: (String) -> Unit = {},
    onSendFriendRequest: (String) -> Unit = {},
    onInspectPlayerProfile: (String) -> Unit = {},
    onClearSocialFeedback: () -> Unit = {},
    worldRequestsPanelOpen: Boolean = false,
    worldRequests: List<WorldRequestItem> = emptyList(),
    teamState: PlayerTeamState = PlayerTeamState(),
    currentUserId: String = "",
    worldRequestsBusy: Boolean = false,
    worldRequestFeedback: String? = null,
    onOpenWorldRequestsPanel: () -> Unit = {},
    onCloseWorldRequestsPanel: () -> Unit = {},
    onCreateWorldRequest: () -> Unit = {},
    onCancelWorldRequest: () -> Unit = {},
    onInstantJoinWorldRequest: (String) -> Unit = {},
    onLeaveTeam: () -> Unit = {},
    onClearWorldRequestFeedback: () -> Unit = {},
    coopCampaignState: CoopCampaignState = CoopCampaignState(),
    coopMatchFeedback: String? = null,
    coopMatchBusy: Boolean = false,
    onClearCoopMatchFeedback: () -> Unit = {},
    onConfirmCoopReady: () -> Unit = {},
    onCancelCoopMatchPrep: () -> Unit = {},
    voiceMicEnabled: Boolean = false,
    voiceConnectionStatus: VoiceConnectionStatus = VoiceConnectionStatus.DISCONNECTED,
    voiceIsSpeaking: Boolean = false,
    onToggleVoiceMic: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = (activePlaceholder != null || teamPanelExpanded || friendsPanelOpen || worldRequestsPanelOpen) && !settingsOpen) {
        when {
            activePlaceholder != null -> onDismissPlaceholder()
            worldRequestsPanelOpen -> onCloseWorldRequestsPanel()
            friendsPanelOpen -> onCloseFriendsPanel()
            teamPanelExpanded -> onToggleTeamPanel()
        }
    }

    val uiQuality = LocalGraphicsSettings.current.toUiVisualQualityProfile()

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_lobby_screen")
    ) {
        // Subtle top & bottom gradient scrims for crisp HUD contrast without obscuring the 3D dragon
        val scrimAlpha = if (uiQuality.isHdrVisual) 0.54f else if (uiQuality.tierRank >= 2) 0.49f else 0.44f
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF070910).copy(alpha = scrimAlpha), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xFF070910).copy(alpha = scrimAlpha))
                    )
                )
        )

        // Full-stage 3D turntable drag layer behind HUD controls so left/right swipes rotate the Dragon 360°
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(activePlaceholder == null && !settingsOpen && !friendsPanelOpen && !worldRequestsPanelOpen) {
                    if (activePlaceholder != null || settingsOpen || friendsPanelOpen || worldRequestsPanelOpen) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { onDragonDragStart() },
                        onDragEnd = { onDragonDragEnd() },
                        onDragCancel = { onDragonDragEnd() },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val w = size.width.coerceAtLeast(1).toFloat()
                            val deltaYaw = (dragAmount / w) * (PI.toFloat() * 2.25f)
                            onDragonDrag(deltaYaw)
                        }
                    )
                }
                .testTag("lobby_dragon_rotate_area")
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            val vpW = maxWidth
            val vpH = maxHeight
            val logicalW = minOf(vpW, vpH * 1.95f)

            val topBarHeight = 48.dp

            val leftNavWidth = (logicalW * 0.205f).coerceIn(136.dp, 168.dp)
            val leftNavCount = 6
            val leftTopOffset = topBarHeight + 4.dp
            val leftBottomLogoutReserve = 56.dp
            val leftAvailableH = (vpH - leftTopOffset - leftBottomLogoutReserve).coerceAtLeast(184.dp)
            val leftVisualHeight = ((leftAvailableH - 18.dp) / leftNavCount.toFloat()).coerceIn(28.dp, 36.dp)
            val leftTouchHeight = 48.dp
            val leftItemSpacing = if (leftAvailableH < leftTouchHeight * leftNavCount) {
                -((leftTouchHeight.value * leftNavCount - leftAvailableH.value) / (leftNavCount - 1).toFloat())
                    .coerceIn(0f, 12f).dp
            } else {
                0.dp
            }

            val actionWidth = (logicalW * 0.235f).coerceIn(170.dp, 224.dp)
            val levelBtnHeight = (vpH * 0.125f).coerceIn(48.dp, 52.dp)
            val teamBtnGap = 6.dp
            val startBtnHeight = (vpH * 0.145f).coerceIn(50.dp, 58.dp)
            val startTotalWidth = actionWidth + teamBtnGap + levelBtnHeight

            // 1. TOP BAR: Profile + Coins + Red Hex Gems (Left) | Mail + Settings (Right)
            LobbyTopBar(
                barHeight = topBarHeight,
                playerName = playerName,
                accountLevel = accountLevel,
                accountXpProgress = accountXpProgress,
                walletCoins = walletCoins,
                walletGems = walletGems,
                unreadMailCount = unreadMailCount,
                activePlaceholder = activePlaceholder,
                settingsOpen = settingsOpen,
                onProfileClick = onOpenProfile,
                onCoinsClick = { onSelectPlaceholder(LobbyPlaceholderSection.COINS) },
                onGemsClick = { onSelectPlaceholder(LobbyPlaceholderSection.GEMS) },
                onMailClick = onOpenMail,
                onSettingsClick = onOpenSettings,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // 2. LEFT VERTICAL MENU: STORE, LUCK ROYAL, DRAGON PASS, CHARACTERS, INVENTORY, EVENTS
            LobbyLeftMenuColumn(
                btnWidth = leftNavWidth,
                visualHeight = leftVisualHeight,
                touchHeight = leftTouchHeight,
                verticalSpacing = leftItemSpacing,
                activePlaceholder = activePlaceholder,
                hasEventsNotification = hasEventsNotification,
                onNavClick = { section ->
                    when (section) {
                        LobbyPlaceholderSection.CHARACTERS -> onOpenCharacters()
                        LobbyPlaceholderSection.INVENTORY -> onOpenInventory()
                        LobbyPlaceholderSection.EVENTS -> onOpenEvents()
                        LobbyPlaceholderSection.MAIL -> onOpenMail()
                        LobbyPlaceholderSection.SETTINGS -> onOpenSettings()
                        else -> onSelectPlaceholder(section)
                    }
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = leftTopOffset)
            )

            // 2b. RIGHT-SIDE UTILITY: TEAM VOICE MIC TOGGLE (Duo/Squad only) + FRIENDS BUTTON
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = topBarHeight + 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isTeamVoiceEligible = selectedTeamMode == TeamMode.DUO ||
                    selectedTeamMode == TeamMode.SQUAD ||
                    (!teamState.teamId.isNullOrBlank() && !teamState.teamMode.equals("SOLO", ignoreCase = true))
                if (isTeamVoiceEligible) {
                    LobbyVoiceMicButton(
                        micEnabled = voiceMicEnabled,
                        connectionStatus = voiceConnectionStatus,
                        isSpeaking = voiceIsSpeaking,
                        onClick = onToggleVoiceMic
                    )
                }
                LobbyIconUtilityButton(
                    icon = PixelHudIconKind.FRIENDS,
                    iconTint = UiTextPrimary,
                    selected = friendsPanelOpen,
                    showBadge = incomingFriendRequests.isNotEmpty(),
                    contentDesc = stringResource(R.string.lobby_friends_button_desc),
                    tag = "lobby_friends_button",
                    onClick = onOpenFriendsPanel
                )
            }

            // 2c. BOTTOM-LEFT UTILITY: WORLD REQUESTS (GLOBE) BUTTON
            LobbyIconUtilityButton(
                icon = PixelHudIconKind.GLOBE_WORLD,
                iconTint = UiTextPrimary,
                selected = worldRequestsPanelOpen,
                showBadge = worldRequests.any { it.creatorId != currentUserId },
                contentDesc = stringResource(R.string.lobby_world_requests_desc),
                tag = "lobby_world_requests_button",
                onClick = onOpenWorldRequestsPanel,
                modifier = Modifier.align(Alignment.BottomStart)
            )

            // 3. BOTTOM-RIGHT ACTION STACK: MODE/LEVEL CARD + SQUARE TEAM MODE BUTTON + START
            LobbyActionStack(
                selectedLevelNumber = selectedLevelNumber,
                stageName = stageName,
                bestStars = bestStars,
                levelBtnWidth = actionWidth,
                levelBtnHeight = levelBtnHeight,
                teamBtnGap = teamBtnGap,
                startBtnWidth = startTotalWidth,
                startBtnHeight = startBtnHeight,
                selectedTeamMode = selectedTeamMode,
                teamPanelExpanded = teamPanelExpanded,
                onLevelSelectionClick = onOpenModeSelection,
                onToggleTeamPanel = onToggleTeamPanel,
                onStartClick = onStartGame,
                modifier = Modifier.align(Alignment.BottomEnd)
            )

            // 3b. EXPANDABLE/COLLAPSIBLE TEAM PANEL (OPENS UPWARD ABOVE TEAM MODE BUTTON; NO X BUTTON)
            AnimatedVisibility(
                visible = teamPanelExpanded,
                enter = expandVertically(
                    expandFrom = Alignment.Bottom,
                    animationSpec = tween(160)
                ) + fadeIn(tween(140)),
                exit = shrinkVertically(
                    shrinkTowards = Alignment.Bottom,
                    animationSpec = tween(130)
                ) + fadeOut(tween(110)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = startBtnHeight + 8.dp + levelBtnHeight + 8.dp)
            ) {
                LobbyTeamModePanel(
                    selectedTeamMode = selectedTeamMode,
                    onSelectTeamMode = onSelectTeamMode
                )
            }

            // 3b-ii. Compact Team Capacity & Eligibility Pill above Action Stack
            if (!teamPanelExpanded && !teamState.teamId.isNullOrBlank() && teamState.members.isNotEmpty()) {
                val myMember = teamState.members.firstOrNull { it.userId == currentUserId }
                val isLeader = teamState.leaderId.isBlank() || teamState.leaderId == currentUserId
                val belowSelectedStage = myMember != null && myMember.highestUnlockedLevel < selectedLevelNumber
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = startBtnHeight + 8.dp + levelBtnHeight + 6.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (belowSelectedStage) {
                        Box(
                            modifier = Modifier
                                .background(Color(0xDC3A2105), RectangleShape)
                                .border(0.9.dp, Color(0xFFFFB300), RectangleShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .semantics(mergeDescendants = true) {}
                                .testTag("coop_eligibility_notice")
                        ) {
                            Text(
                                text = stringResource(R.string.coop_member_ineligible_unlock_notice),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    shadow = null
                                ),
                                color = DragonGold,
                                maxLines = 1
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .dragonGlassPanel(
                                cornerRadius = 0.dp,
                                topColor = UiGlassInset,
                                bottomColor = Color(0xD80A1120),
                                borderColor = UiBorderGoldSoft,
                                borderWidth = 0.8.dp
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .semantics(mergeDescendants = true) {}
                            .testTag("lobby_coop_team_badge")
                    ) {
                        Text(
                            text = "${teamState.teamMode} ${teamState.members.size}/${teamState.maxCapacity} • ${if (isLeader) "LEADER" else "MEMBER"}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp,
                                shadow = null
                            ),
                            color = if (isLeader) McXpGreen else DragonGold,
                            maxLines = 1
                        )
                    }
                }
            }

            // 3b-iii. Stage 3 Authoritative Co-op Match Status / Feedback Card
            val activeMatch = coopCampaignState.activeMatch
            if (activeMatch != null || !coopMatchFeedback.isNullOrBlank()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topBarHeight + 6.dp)
                        .widthIn(min = 240.dp, max = 380.dp)
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = UiGlassTop,
                            bottomColor = UiGlassBottom,
                            borderColor = UiBorderGold,
                            borderWidth = 1.dp
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("coop_match_status_card"),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (activeMatch != null) {
                        Text(
                            text = "${stringResource(R.string.coop_match_status_title)} • ${activeMatch.teamMode} LV ${activeMatch.levelNumber}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                shadow = null
                            ),
                            color = DragonGold
                        )
                        Text(
                            text = "MATCH ${activeMatch.matchId.take(8)} • ${activeMatch.status}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontSize = 9.5.sp,
                                shadow = null
                            ),
                            color = UiTextPrimary,
                            modifier = Modifier.testTag("coop_match_id_text")
                        )
                        val myPart = activeMatch.participants.firstOrNull { it.userId == currentUserId }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (activeMatch.status == "PREPARING" && myPart?.connectionStatus == "PREPARING") {
                                DragonTacticalButton(
                                    label = stringResource(R.string.coop_confirm_ready),
                                    fontSize = 9.5.sp,
                                    borderColor = McXpGreen,
                                    textColor = McXpGreen,
                                    onClick = { if (!coopMatchBusy) onConfirmCoopReady() },
                                    tag = "coop_confirm_ready_button",
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                            if (activeMatch.status == "PREPARING") {
                                DragonTacticalButton(
                                    label = stringResource(R.string.coop_cancel_prep),
                                    fontSize = 9.5.sp,
                                    borderColor = DragonCrimson,
                                    textColor = Color(0xFFFF8A80),
                                    onClick = { if (!coopMatchBusy) onCancelCoopMatchPrep() },
                                    tag = "coop_cancel_match_button",
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }
                    }
                    if (!coopMatchFeedback.isNullOrBlank()) {
                        Text(
                            text = coopMatchFeedback,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontSize = 9.5.sp,
                                shadow = null
                            ),
                            color = Color(0xFFFFE082),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clickable(onClick = onClearCoopMatchFeedback)
                                .testTag("coop_feedback_banner")
                        )
                    }
                }
            }
        }

        // 3c. SLIDE-OUT FRIENDS & REQUESTS PANEL
        AnimatedVisibility(
            visible = friendsPanelOpen,
            enter = slideInHorizontally(initialOffsetX = { it / 2 }, animationSpec = tween(180)) + fadeIn(tween(150)),
            exit = slideOutHorizontally(targetOffsetX = { it / 2 }, animationSpec = tween(140)) + fadeOut(tween(120))
        ) {
            LobbyFriendsPanelDrawer(
                friends = friendsList,
                incomingRequests = incomingFriendRequests,
                searchResults = socialSearchResults,
                searchQuery = socialSearchQuery,
                isBusy = socialBusy,
                feedbackMessage = socialFeedbackMessage,
                onSearchQueryChange = onSocialSearchQueryChange,
                onSearchSubmit = onSocialSearchSubmit,
                onAcceptRequest = onAcceptFriendRequest,
                onRejectRequest = onRejectFriendRequest,
                onSendFriendRequest = onSendFriendRequest,
                onInspectPlayerProfile = onInspectPlayerProfile,
                onClearFeedback = onClearSocialFeedback,
                onClose = onCloseFriendsPanel
            )
        }

        // 3d. SLIDE-OUT WORLD REQUESTS CAROUSEL DRAWER
        AnimatedVisibility(
            visible = worldRequestsPanelOpen,
            enter = slideInHorizontally(initialOffsetX = { it / 2 }, animationSpec = tween(180)) + fadeIn(tween(150)),
            exit = slideOutHorizontally(targetOffsetX = { it / 2 }, animationSpec = tween(140)) + fadeOut(tween(120))
        ) {
            LobbyWorldRequestsDrawer(
                worldRequests = worldRequests,
                teamState = teamState,
                currentUserId = currentUserId,
                isBusy = worldRequestsBusy,
                feedbackMessage = worldRequestFeedback,
                onCreateWorldRequest = onCreateWorldRequest,
                onCancelWorldRequest = onCancelWorldRequest,
                onInstantJoinRequest = onInstantJoinWorldRequest,
                onLeaveTeam = onLeaveTeam,
                onInspectCreatorProfile = onInspectPlayerProfile,
                onClearFeedback = onClearWorldRequestFeedback,
                onClose = onCloseWorldRequestsPanel
            )
        }

        // 4. MODAL DIALOG OVERLAY (Currencies, Mail, Settings, Left Menu)
        AnimatedVisibility(
            visible = activePlaceholder != null,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120))
        ) {
            activePlaceholder?.let { section ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x9906080E))
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismissPlaceholder
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedVisibility(
                        visible = true,
                        enter = scaleIn(initialScale = 0.94f, animationSpec = tween(160)) + fadeIn(tween(160)),
                        exit = scaleOut(targetScale = 0.94f, animationSpec = tween(120)) + fadeOut(tween(120))
                    ) {
                        when (section) {
                            LobbyPlaceholderSection.STORE -> StoreCatalogDialog(
                                wallet = wallet,
                                ownedItemIds = ownedItemIds,
                                equippedCosmeticId = equippedCosmeticId,
                                catalog = remoteCatalog,
                                feedbackMessage = liveOpsFeedback,
                                onClearFeedback = onClearLiveOpsFeedback,
                                onBuyOrEquip = onPurchaseStoreOffer,
                                onDismiss = onDismissPlaceholder
                            )
                            LobbyPlaceholderSection.LUCK_ROYAL -> LuckRoyaleDialog(
                                wallet = wallet,
                                catalog = remoteCatalog,
                                pityCount = royalePityCount,
                                lastOutcome = royaleLastOutcome,
                                feedbackMessage = liveOpsFeedback,
                                onClearOutcome = {
                                    onClearLiveOpsFeedback()
                                    onClearRoyaleOutcome()
                                },
                                onSpin = onSpinRoyale,
                                onDismiss = onDismissPlaceholder
                            )
                            LobbyPlaceholderSection.DRAGON_PASS -> DragonPassDialog(
                                wallet = wallet,
                                catalog = remoteCatalog,
                                feedbackMessage = liveOpsFeedback,
                                onClaimTier = onClaimPassTier,
                                onUnlockPremium = onUnlockPassPremium,
                                onDismiss = {
                                    onClearLiveOpsFeedback()
                                    onDismissPlaceholder()
                                }
                            )
                            LobbyPlaceholderSection.COINS,
                            LobbyPlaceholderSection.GEMS -> CurrencyOverviewDialog(
                                isGems = section == LobbyPlaceholderSection.GEMS,
                                wallet = wallet,
                                onOpenStore = {
                                    onClearLiveOpsFeedback()
                                    onSelectPlaceholder(LobbyPlaceholderSection.STORE)
                                },
                                onOpenEvents = {
                                    onDismissPlaceholder()
                                    onOpenEvents()
                                },
                                onDismiss = onDismissPlaceholder
                            )
                            else -> LobbyPlaceholderDialog(
                                section = section,
                                soundEnabled = soundEnabled,
                                onToggleSound = onToggleSound,
                                onDismiss = onDismissPlaceholder
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LogoutConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAD06080E))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(20.dp)
            .testTag("logout_confirm_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 280.dp, max = 390.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderGoldSoft,
                    borderWidth = 1.dp
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.logout_confirm_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    letterSpacing = 0.8.sp
                ),
                color = DragonGold
            )
            Text(
                text = stringResource(R.string.logout_confirm_body),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                ),
                color = UiTextPrimary,
                textAlign = TextAlign.Center
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DragonTacticalButton(
                    label = stringResource(R.string.logout_cancel_action),
                    onClick = onDismiss,
                    tag = "logout_cancel_button",
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                )
                DragonTacticalButton(
                    label = stringResource(R.string.logout_confirm_action),
                    topColor = Color(0xEB6B222E),
                    bottomColor = Color(0xEB46141D),
                    borderColor = com.dragonking.android.ui.theme.UiCrimsonLight,
                    textColor = UiTextPrimary,
                    onClick = onConfirm,
                    tag = "logout_confirm_button",
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                )
            }
        }
    }
}

@Composable
private fun LobbyTopBar(
    barHeight: Dp,
    playerName: String,
    accountLevel: Int,
    accountXpProgress: Float,
    walletCoins: Int,
    walletGems: Int,
    unreadMailCount: Int,
    activePlaceholder: LobbyPlaceholderSection?,
    settingsOpen: Boolean,
    onProfileClick: () -> Unit,
    onCoinsClick: () -> Unit,
    onGemsClick: () -> Unit,
    onMailClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Top-Left Cluster: Sleek Profile Card + Low-Profile Coins & Red Hex Gems Pills
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LobbyProfilePanel(
                playerName = playerName,
                accountLevel = accountLevel,
                accountXpProgress = accountXpProgress,
                onClick = onProfileClick
            )

            LobbyCurrencyPill(
                icon = PixelHudIconKind.COIN,
                iconTint = DragonGold,
                amountText = walletCoins.toString(),
                contentDesc = "Coins",
                tag = "lobby_currency_pill",
                selected = activePlaceholder == LobbyPlaceholderSection.COINS,
                onClick = onCoinsClick
            )

            LobbyCurrencyPill(
                icon = PixelHudIconKind.RED_HEX_GEM,
                iconTint = DragonCrimson,
                amountText = walletGems.toString(),
                contentDesc = "Gems",
                tag = "lobby_gems_pill",
                selected = activePlaceholder == LobbyPlaceholderSection.GEMS,
                onClick = onGemsClick
            )
        }

        // Top-Right Cluster: Crisp Utility Icon Buttons (Mail + Settings)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            LobbyIconUtilityButton(
                icon = PixelHudIconKind.MAIL,
                iconTint = UiTextPrimary,
                selected = activePlaceholder == LobbyPlaceholderSection.MAIL,
                showBadge = unreadMailCount > 0,
                contentDesc = stringResource(R.string.lobby_mail),
                tag = "lobby_mail_button",
                onClick = onMailClick
            )

            LobbyIconUtilityButton(
                icon = PixelHudIconKind.SETTINGS,
                iconTint = UiTextPrimary,
                selected = settingsOpen || activePlaceholder == LobbyPlaceholderSection.SETTINGS,
                contentDesc = stringResource(R.string.lobby_settings),
                tag = "lobby_settings_button",
                onClick = onSettingsClick
            )
        }
    }
}

@Composable
private fun LobbyProfilePanel(
    playerName: String,
    accountLevel: Int,
    accountXpProgress: Float,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = tween(80),
        label = "profile_card_scale"
    )

    Box(
        modifier = Modifier
            .width(150.dp)
            .height(48.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .testTag("lobby_profile_card"),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .width(150.dp)
                .height(45.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = if (pressed) Color(0xEB222A3D) else Color(0xD4141A27),
                    bottomColor = Color(0xDE0B0F18),
                    borderColor = if (pressed) DragonGold else UiBorderGoldSoft,
                    borderWidth = 0.9.dp
                )
                .padding(start = 5.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(33.dp)
                    .background(UiGlassInset, RectangleShape)
                    .border(width = 1.dp, color = UiBorderGold, shape = RectangleShape),
                contentAlignment = Alignment.Center
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.DRAGON_CREST,
                    tint = DragonCrimson,
                    modifier = Modifier.size(21.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = playerName.ifBlank { stringResource(R.string.lobby_player_name) },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        letterSpacing = 0.35.sp
                    ),
                    color = UiTextPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("lobby_player_name_text")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .background(McXpGreen, RectangleShape)
                    )
                    Text(
                        text = "LV. ${accountLevel.coerceAtLeast(1)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp,
                            letterSpacing = 0.3.sp,
                            shadow = null
                        ),
                        color = DragonGold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                MinecraftXpBar(
                    progress = accountXpProgress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .testTag("lobby_account_xp_bar")
                )
            }
        }
    }
}

@Composable
private fun LobbyCurrencyPill(
    icon: PixelHudIconKind,
    iconTint: Color,
    amountText: String,
    contentDesc: String,
    tag: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val highlighted = selected || pressed

    Box(
        modifier = Modifier
            .height(48.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .height(31.dp)
                .widthIn(min = 74.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = if (highlighted) Color(0xEB242D42) else Color(0xBF121723),
                    bottomColor = Color(0xCF0A0D15),
                    borderColor = if (highlighted) UiBorderGold else UiBorderSubtle,
                    borderWidth = 0.9.dp
                )
                .padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PixelHudIcon(
                kind = icon,
                tint = iconTint,
                modifier = Modifier
                    .size(16.dp)
                    .semantics { contentDescription = contentDesc }
            )
            Text(
                text = amountText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.3.sp
                ),
                color = UiTextPrimary,
                maxLines = 1,
                softWrap = false
            )
            Box(
                modifier = Modifier
                    .size(17.dp)
                    .background(Color(0x28FFFFFF), RectangleShape)
                    .border(0.6.dp, Color(0x38FFFFFF), RectangleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        lineHeight = 11.sp,
                        shadow = null
                    ),
                    color = if (highlighted) DragonGold else UiTextSecondary
                )
            }
        }
    }
}

@Composable
internal fun MinecraftXpBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    DragonSegmentedProgressBar(
        progress = progress,
        modifier = modifier
    )
}

@Composable
private fun LobbyIconUtilityButton(
    icon: PixelHudIconKind,
    iconTint: Color,
    selected: Boolean,
    showBadge: Boolean = false,
    contentDesc: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val highlighted = selected || pressed
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(80),
        label = "utility_btn_scale"
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(tag)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = if (highlighted) Color(0xEB263046) else Color(0xAD151B28),
                    bottomColor = Color(0xC40D111A),
                    borderColor = if (highlighted) UiBorderGold else UiBorderSubtle,
                    borderWidth = 0.9.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            PixelHudIcon(
                kind = icon,
                tint = if (highlighted) DragonGold else iconTint,
                modifier = Modifier.size(18.dp)
            )
            if (showBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 4.dp)
                        .size(7.dp)
                        .background(DragonCrimson, RectangleShape)
                        .border(0.8.dp, DragonGold, RectangleShape)
                        .testTag("${tag}_badge")
                )
            }
        }
    }
}

@Composable
private fun LobbyLeftMenuColumn(
    btnWidth: Dp,
    visualHeight: Dp,
    touchHeight: Dp,
    verticalSpacing: Dp,
    activePlaceholder: LobbyPlaceholderSection?,
    hasEventsNotification: Boolean,
    onNavClick: (LobbyPlaceholderSection) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = remember {
        listOf(
            Triple(LobbyPlaceholderSection.STORE, R.string.lobby_nav_store, "lobby_nav_store"),
            Triple(LobbyPlaceholderSection.LUCK_ROYAL, R.string.lobby_nav_luck_royal, "lobby_nav_luck_royal"),
            Triple(LobbyPlaceholderSection.DRAGON_PASS, R.string.lobby_nav_dragon_pass, "lobby_nav_dragon_pass"),
            Triple(LobbyPlaceholderSection.CHARACTERS, R.string.lobby_nav_characters, "lobby_nav_characters"),
            Triple(LobbyPlaceholderSection.INVENTORY, R.string.lobby_nav_inventory, "lobby_nav_inventory"),
            Triple(LobbyPlaceholderSection.EVENTS, R.string.lobby_nav_events, "lobby_events_button")
        )
    }

    val iconSize = (visualHeight * 0.46f).coerceIn(14.dp, 18.dp)
    val labelFontSize = (btnWidth.value * 0.072f).coerceIn(10.5f, 12.2f).sp

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
        horizontalAlignment = Alignment.Start
    ) {
        items.forEach { (section, labelRes, tag) ->
            LobbyLeftMenuButton(
                label = stringResource(labelRes),
                icon = section.icon,
                selected = activePlaceholder == section,
                showBadge = (section == LobbyPlaceholderSection.EVENTS && hasEventsNotification),
                btnWidth = btnWidth,
                visualHeight = visualHeight,
                touchHeight = touchHeight,
                iconSize = iconSize,
                labelFontSize = labelFontSize,
                tag = tag,
                onClick = { onNavClick(section) }
            )
        }
    }
}

@Composable
private fun LobbyLeftMenuButton(
    label: String,
    icon: PixelHudIconKind,
    selected: Boolean,
    showBadge: Boolean = false,
    btnWidth: Dp,
    visualHeight: Dp,
    touchHeight: Dp,
    iconSize: Dp,
    labelFontSize: TextUnit,
    tag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val highlighted = selected || pressed

    Box(
        modifier = Modifier
            .width(btnWidth)
            .height(touchHeight)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(tag),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .width(btnWidth)
                .height(visualHeight)
                .clip(RectangleShape)
                .background(
                    brush = Brush.horizontalGradient(
                        0.0f to if (highlighted) Color(0xE8232C42) else Color(0xBF101521),
                        0.68f to if (highlighted) Color(0xC81D2538) else Color(0x8C131926),
                        1.0f to if (highlighted) Color(0x66192032) else Color(0x28131926)
                    )
                )
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    // Subtle fading top/bottom hairline rim inspired by sleek modern lobby strips
                    val rimBrush = Brush.horizontalGradient(
                        0.0f to if (highlighted) UiBorderGold else Color(0x3DFFFFFF),
                        0.75f to if (highlighted) UiBorderGoldSoft else Color(0x18FFFFFF),
                        1.0f to Color.Transparent
                    )
                    drawLine(
                        brush = rimBrush,
                        start = Offset(0f, 0.5.dp.toPx()),
                        end = Offset(w, 0.5.dp.toPx()),
                        strokeWidth = 0.8.dp.toPx()
                    )
                    drawLine(
                        brush = rimBrush,
                        start = Offset(0f, h - 0.5.dp.toPx()),
                        end = Offset(w, h - 0.5.dp.toPx()),
                        strokeWidth = 0.8.dp.toPx()
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            // Crisp left tactical indicator bar
            Box(
                modifier = Modifier
                    .width(if (highlighted) 3.5.dp else 2.5.dp)
                    .fillMaxHeight()
                    .background(if (highlighted) DragonGold else Color(0x88B89B50))
            )
            Spacer(modifier = Modifier.width(10.dp))
            PixelHudIcon(
                kind = icon,
                tint = if (highlighted) DragonGold else UiTextPrimary,
                modifier = Modifier.size(iconSize)
            )
            Spacer(modifier = Modifier.width(9.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = labelFontSize,
                    lineHeight = labelFontSize * 1.1f,
                    letterSpacing = 0.65.sp
                ),
                color = if (highlighted) DragonGold else UiTextPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (showBadge) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(DragonCrimson, RectangleShape)
                        .border(0.8.dp, DragonGold, RectangleShape)
                        .testTag("${tag}_badge")
                )
            }
        }
    }
}

@Composable
private fun LobbyActionStack(
    selectedLevelNumber: Int,
    stageName: String,
    bestStars: Int,
    levelBtnWidth: Dp,
    levelBtnHeight: Dp,
    teamBtnGap: Dp,
    startBtnWidth: Dp,
    startBtnHeight: Dp,
    selectedTeamMode: TeamMode,
    teamPanelExpanded: Boolean,
    onLevelSelectionClick: () -> Unit,
    onToggleTeamPanel: () -> Unit,
    onStartClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val levelInteraction = remember { MutableInteractionSource() }
    val levelPressed by levelInteraction.collectIsPressedAsState()
    val levelScale by animateFloatAsState(
        targetValue = if (levelPressed) 0.98f else 1f,
        animationSpec = tween(80),
        label = "level_card_scale"
    )

    val teamInteraction = remember { MutableInteractionSource() }
    val teamPressed by teamInteraction.collectIsPressedAsState()
    val teamHighlighted = teamPanelExpanded || teamPressed
    val teamScale by animateFloatAsState(
        targetValue = if (teamPressed) 0.95f else 1f,
        animationSpec = tween(80),
        label = "team_btn_scale"
    )

    val badgeSize = (levelBtnHeight - 16.dp).coerceIn(30.dp, 36.dp)
    val levelIconSize = (badgeSize * 0.58f).coerceIn(16.dp, 20.dp)
    val startFontSize = (startBtnHeight.value * 0.295f).coerceIn(14.5f, 18.sp.value).sp
    val teamDesc = stringResource(R.string.lobby_team_mode_desc)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Side-by-side controls: Left retains original Level Selection size (opens Mode Selection), Right is square Team Mode icon button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(teamBtnGap)
        ) {
            Row(
                modifier = Modifier
                    .width(levelBtnWidth)
                    .height(levelBtnHeight)
                    .graphicsLayer {
                        scaleX = levelScale
                        scaleY = levelScale
                    }
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = if (levelPressed) Color(0xEB263459) else Color(0xE01A284A),
                        bottomColor = Color(0xE60E162B),
                        borderColor = if (levelPressed) DragonGold else Color(0x888EA6D6),
                        borderWidth = 1.dp
                    )
                    .clickable(
                        interactionSource = levelInteraction,
                        indication = null,
                        onClick = onLevelSelectionClick
                    )
                    .padding(horizontal = 9.dp)
                    .testTag("lobby_level_select_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(badgeSize)
                        .background(Color(0x24FFD54F), RectangleShape)
                        .border(width = 0.8.dp, color = UiBorderGoldSoft, shape = RectangleShape),
                    contentAlignment = Alignment.Center
                ) {
                    PixelHudIcon(
                        kind = PixelHudIconKind.MAP,
                        tint = DragonGold,
                        modifier = Modifier.size(levelIconSize)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = "LEVEL $selectedLevelNumber",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            lineHeight = 13.sp,
                            letterSpacing = 0.5.sp
                        ),
                        color = UiTextPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("lobby_selected_level_text")
                    )
                    Text(
                        text = stageName.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.8.sp,
                            lineHeight = 11.5.sp,
                            letterSpacing = 0.35.sp,
                            shadow = null
                        ),
                        color = DragonGold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (bestStars > 0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.semantics { contentDescription = "Best rating $bestStars of 3 stars" }
                    ) {
                        for (i in 1..3) {
                            val earned = i <= bestStars
                            PixelHudIcon(
                                kind = if (earned) PixelHudIconKind.STAR_FULL else PixelHudIconKind.STAR_EMPTY,
                                tint = if (earned) DragonGold else UiTextMuted,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }

            // Right square Team Mode icon button
            Box(
                modifier = Modifier
                    .size(levelBtnHeight)
                    .graphicsLayer {
                        scaleX = teamScale
                        scaleY = teamScale
                    }
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = if (teamHighlighted) Color(0xEB28365A) else Color(0xE01A284A),
                        bottomColor = Color(0xE60E162B),
                        borderColor = if (teamHighlighted) DragonGold else Color(0x888EA6D6),
                        borderWidth = if (teamHighlighted) 1.3.dp else 1.dp
                    )
                    .clickable(
                        interactionSource = teamInteraction,
                        indication = null,
                        onClick = onToggleTeamPanel
                    )
                    .semantics { contentDescription = "$teamDesc ${selectedTeamMode.label}" }
                    .testTag("lobby_team_mode_button"),
                contentAlignment = Alignment.Center
            ) {
                PixelHudIcon(
                    kind = teamModeIcon(selectedTeamMode),
                    tint = if (teamHighlighted) DragonGold else UiTextPrimary,
                    modifier = Modifier.size((levelBtnHeight * 0.46f).coerceIn(20.dp, 24.dp))
                )
            }
        }

        // Primary Luminous Gold START Button (sharp corners matching reference)
        DragonGoldActionButton(
            label = stringResource(R.string.lobby_start),
            icon = PixelHudIconKind.PLAY,
            iconSize = (startBtnHeight * 0.36f).coerceIn(16.dp, 21.dp),
            fontSize = startFontSize,
            letterSpacing = 1.2.sp,
            cornerRadius = 0.dp,
            onClick = onStartClick,
            tag = "lobby_start_button",
            modifier = Modifier
                .width(startBtnWidth)
                .height(startBtnHeight)
        )
    }
}

private fun teamModeIcon(mode: TeamMode): PixelHudIconKind = when (mode) {
    TeamMode.SOLO -> PixelHudIconKind.TEAM_SOLO
    TeamMode.DUO -> PixelHudIconKind.TEAM_DUO
    TeamMode.SQUAD -> PixelHudIconKind.TEAM_SQUAD
}

@Composable
private fun LobbyTeamModePanel(
    selectedTeamMode: TeamMode,
    onSelectTeamMode: (TeamMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(138.dp)
            .height(150.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassTop,
                bottomColor = UiGlassBottom,
                borderColor = UiBorderGold,
                borderWidth = 1.2.dp
            )
            .testTag("lobby_team_panel")
    ) {
        val entries = listOf(
            Triple(TeamMode.SOLO, R.string.team_mode_solo, "team_mode_option_solo"),
            Triple(TeamMode.DUO, R.string.team_mode_duo, "team_mode_option_duo"),
            Triple(TeamMode.SQUAD, R.string.team_mode_squad, "team_mode_option_squad")
        )
        entries.forEachIndexed { idx, (mode, labelRes, tag) ->
            val selected = selectedTeamMode == mode
            val labelText = stringResource(labelRes)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(if (selected) Color(0x38FFD54F) else Color.Transparent)
                    .clickable { onSelectTeamMode(mode) }
                    .padding(horizontal = 12.dp)
                    .testTag(tag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PixelHudIcon(
                    kind = teamModeIcon(mode),
                    tint = if (selected) DragonGold else UiTextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.8.sp,
                        shadow = null
                    ),
                    color = if (selected) DragonGold else UiTextPrimary,
                    maxLines = 1
                )
            }
            if (idx < entries.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.8.dp)
                        .background(UiBorderSubtle)
                )
            }
        }
    }
}

@Composable
private fun LobbyPlaceholderDialog(
    section: LobbyPlaceholderSection,
    soundEnabled: Boolean,
    onToggleSound: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(min = 290.dp, max = 384.dp)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = UiGlassTop,
                bottomColor = UiGlassBottom,
                borderColor = UiBorderGold,
                borderWidth = 1.dp
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp)
            .testTag("lobby_placeholder_dialog"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                PixelHudIcon(
                    kind = section.icon,
                    tint = if (section == LobbyPlaceholderSection.GEMS) DragonCrimson else DragonGold,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.sp,
                        letterSpacing = 0.8.sp
                    ),
                    color = DragonGold
                )
            }
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(2.dp)
                    .background(UiBorderGoldSoft)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassInset,
                    bottomColor = Color(0xD6080B12),
                    borderColor = UiBorderSubtle,
                    borderWidth = 0.8.dp
                )
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = stringResource(R.string.lobby_coming_soon_title),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp
                    ),
                    color = DragonAmber
                )
                Text(
                    text = stringResource(
                        R.string.lobby_coming_soon_body,
                        section.title.lowercase().replaceFirstChar { it.uppercase() }
                    ),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    ),
                    color = UiTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (section == LobbyPlaceholderSection.SETTINGS) {
            DragonTacticalButton(
                label = if (soundEnabled) stringResource(R.string.sound_on) else stringResource(R.string.sound_off),
                icon = if (soundEnabled) PixelHudIconKind.SOUND_ON else PixelHudIconKind.SOUND_OFF,
                iconTint = if (soundEnabled) McXpGreen else DragonCrimson,
                topColor = if (soundEnabled) Color(0xEB1A2D24) else Color(0xEB222838),
                bottomColor = if (soundEnabled) Color(0xEB111E18) else Color(0xEB141824),
                borderColor = if (soundEnabled) UiEmeraldLight.copy(alpha = 0.7f) else UiBorderSubtle,
                textColor = UiTextPrimary,
                tag = "lobby_settings_sound_button",
                onClick = onToggleSound,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            )
        }

        DragonGoldActionButton(
            label = stringResource(R.string.action_close),
            fontSize = 12.5.sp,
            letterSpacing = 0.9.sp,
            onClick = onDismiss,
            tag = "lobby_placeholder_close_button",
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        )
    }
}
