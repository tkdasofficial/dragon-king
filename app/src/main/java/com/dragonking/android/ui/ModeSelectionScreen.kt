package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McObsidian
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassCard
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary
import com.dragonking.android.world.GameLevel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class RoomType(val titleRes: Int) {
    CHALLENGE(R.string.room_challenge_title),
    PVP(R.string.room_pvp_title)
}

/**
 * Expandable local configuration state for Challenge Room & PVP Room.
 * Prepared for future multiplayer backend integration without fake networking.
 */
data class RoomDraftConfig(
    val roomType: RoomType = RoomType.CHALLENGE,
    val challengeSquadSize: String = "2 PLAYERS",
    val challengeObjective: String = "STANDARD",
    val pvpFormat: String = "1V1 DUEL",
    val pvpVictoryRule: String = "FIRST TO 3",
    val pvpHazards: String = "ENABLED"
)

/**
 * Stage 1 Redesigned Horizontal Hexagon Level Selection:
 * All hexagonal level nodes align strictly in one straight horizontal row (0f vertical offset),
 * ordered left to right with horizontal scrolling.
 */
@Suppress("UNUSED_PARAMETER")
internal fun waveSlotForIndex(index: Int): Float = 0f

@Composable
fun ModeSelectionHubPage(
    selectedLevelNumber: Int,
    unlockedCount: Int,
    totalLevels: Int,
    teamMode: TeamMode,
    onOpenLevelMode: () -> Unit,
    onOpenRandomPlay: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onClose()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("mode_selection_hub_page")
    ) {
        WarmYellowBlockyBackdrop(modifier = Modifier.fillMaxSize())

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            val vpH = maxHeight
            val vpW = maxWidth
            val cardSize = minOf(
                ((vpH - 76.dp) * 0.84f).coerceIn(146.dp, 228.dp),
                ((vpW - 56.dp) * 0.44f).coerceIn(146.dp, 228.dp)
            )

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DragonCloseIconButton(
                            onClick = onClose,
                            visualSize = 38.dp,
                            iconSize = 14.dp,
                            contentDesc = stringResource(R.string.mode_select_close),
                            tag = "mode_select_close_button"
                        )
                        Text(
                            text = stringResource(R.string.mode_hub_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 1.1.sp,
                                shadow = null
                            ),
                            color = McObsidian
                        )
                    }

                    Row(
                        modifier = Modifier
                            .dragonGlassPanel(
                                cornerRadius = 0.dp,
                                topColor = UiGlassTop,
                                bottomColor = UiGlassBottom,
                                borderColor = UiBorderGoldSoft,
                                borderWidth = 1.dp
                            )
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PixelHudIcon(
                            kind = when (teamMode) {
                                TeamMode.SOLO -> PixelHudIconKind.TEAM_SOLO
                                TeamMode.DUO -> PixelHudIconKind.TEAM_DUO
                                TeamMode.SQUAD -> PixelHudIconKind.TEAM_SQUAD
                            },
                            tint = DragonGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = teamMode.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                letterSpacing = 0.8.sp,
                                shadow = null
                            ),
                            color = DragonGold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ModeSelectionSquareCard(
                            title = stringResource(R.string.mode_hub_level_mode_title),
                            subtitle = stringResource(R.string.mode_hub_level_mode_desc),
                            badgeText = "STAGE $selectedLevelNumber • $unlockedCount/$totalLevels",
                            icon = PixelHudIconKind.MAP,
                            accentColor = DragonGold,
                            topColor = Color(0xF01C263B),
                            bottomColor = Color(0xF00D1320),
                            cardSize = cardSize,
                            tag = "mode_card_level_mode",
                            onClick = onOpenLevelMode
                        )

                        ModeSelectionSquareCard(
                            title = stringResource(R.string.mode_hub_random_play_title),
                            subtitle = stringResource(R.string.mode_hub_random_play_desc),
                            badgeText = "PVP ARENA",
                            icon = PixelHudIconKind.MODE_PVP,
                            accentColor = UiCrimsonLight,
                            topColor = Color(0xF02B1420),
                            bottomColor = Color(0xF0140A10),
                            cardSize = cardSize,
                            tag = "mode_card_random_play",
                            onClick = onOpenRandomPlay
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun ModeSelectionSquareCard(
    title: String,
    subtitle: String,
    badgeText: String,
    icon: PixelHudIconKind,
    accentColor: Color,
    topColor: Color,
    bottomColor: Color,
    cardSize: Dp,
    tag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Column(
        modifier = Modifier
            .size(cardSize)
            .aspectRatio(1f)
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = if (pressed) topColor.copy(alpha = 0.98f) else topColor,
                bottomColor = bottomColor,
                borderColor = if (pressed) Color.White else accentColor,
                borderWidth = if (pressed) 1.8.dp else 1.4.dp
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .background(accentColor.copy(alpha = 0.16f))
                .border(0.8.dp, accentColor.copy(alpha = 0.65f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    letterSpacing = 0.7.sp,
                    shadow = null
                ),
                color = accentColor,
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .size((cardSize * 0.34f).coerceIn(48.dp, 72.dp))
                .background(accentColor.copy(alpha = 0.14f))
                .border(1.dp, accentColor.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center
        ) {
            PixelHudIcon(
                kind = icon,
                tint = accentColor,
                modifier = Modifier.size((cardSize * 0.20f).coerceIn(28.dp, 42.dp))
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (cardSize.value * 0.082f).coerceIn(13.5f, 16.5f).sp,
                    letterSpacing = 0.9.sp,
                    shadow = null
                ),
                color = UiTextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 10.5.sp,
                    lineHeight = 13.5.sp,
                    shadow = null
                ),
                color = UiTextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

@Composable
fun RandomPlayEntryPage(
    teamMode: TeamMode,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onClose()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("random_play_entry_page")
    ) {
        WarmYellowBlockyBackdrop(modifier = Modifier.fillMaxSize())

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DragonCloseIconButton(
                        onClick = onClose,
                        visualSize = 38.dp,
                        iconSize = 14.dp,
                        contentDesc = stringResource(R.string.random_play_close),
                        tag = "random_play_close_button"
                    )
                    Text(
                        text = stringResource(R.string.random_play_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            letterSpacing = 1.0.sp,
                            shadow = null
                        ),
                        color = McObsidian
                    )
                }

                Column(
                    modifier = Modifier
                        .widthIn(min = 320.dp, max = 460.dp)
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = UiGlassTop,
                            bottomColor = UiGlassBottom,
                            borderColor = UiCrimsonLight,
                            borderWidth = 1.3.dp
                        )
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(UiCrimsonLight.copy(alpha = 0.15f))
                            .border(1.dp, UiCrimsonLight.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        PixelHudIcon(
                            kind = PixelHudIconKind.MODE_PVP,
                            tint = UiCrimsonLight,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Text(
                        text = stringResource(R.string.random_play_subtitle),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 0.9.sp,
                            shadow = null
                        ),
                        color = DragonGold
                    )

                    Text(
                        text = "TEAM FORMAT: ${teamMode.label}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.7.sp,
                            shadow = null
                        ),
                        color = UiTextPrimary
                    )

                    Text(
                        text = stringResource(R.string.random_play_notice),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            shadow = null
                        ),
                        color = UiTextSecondary,
                        textAlign = TextAlign.Center
                    )

                    DragonTacticalButton(
                        label = stringResource(R.string.action_close),
                        onClick = onClose,
                        tag = "random_play_return_button",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
fun ModeSelectionPage(
    levels: List<GameLevel>,
    unlockedLevelIds: Set<String>,
    selectedLevelId: String,
    bestStarsByLevel: Map<String, Int>,
    onSelectLevel: (String) -> Unit,
    onClose: () -> Unit,
    isTeamLeader: Boolean = true,
    teamMode: TeamMode = TeamMode.SOLO,
    teamSize: Int = 1,
    modifier: Modifier = Modifier
) {
    var showRoomDialog by remember { mutableStateOf(false) }
    var roomConfig by remember { mutableStateOf(RoomDraftConfig()) }

    BackHandler {
        if (showRoomDialog) {
            showRoomDialog = false
        } else {
            onClose()
        }
    }

    val selectedIndex = levels.indexOfFirst { it.config.id == selectedLevelId }.coerceAtLeast(0)
    val selectedLevel = levels.getOrNull(selectedIndex) ?: levels.first()
    val selectedLevelNumber = selectedIndex + 1

    val subtleGlowPulse by rememberInfiniteTransition(label = "node_glow_pulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("mode_selection_page")
    ) {
        // 1. CLEAN SUNLIT WARM GOLDEN BACKDROP
        WarmYellowBlockyBackdrop(modifier = Modifier.fillMaxSize())

        // 2. DECLUTTERED LANDSCAPE LEVEL SELECTION LAYOUT
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            val vpW = maxWidth
            val vpH = maxHeight
            val logicalW = minOf(vpW, vpH * 2.0f)
            val bottomBarH = (vpH * 0.135f).coerceIn(48.dp, 56.dp)

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Minimal Top Header: CLOSE (X) + Team Mode capacity / Leader lock indicator
                ModeSelectTopBar(
                    onClose = onClose,
                    isTeamLeader = isTeamLeader,
                    teamMode = teamMode,
                    teamSize = teamSize
                )

                // Center Content: Refined Hexagonal Level Badges & Smooth Path Lines
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    ZigzagHexLevelPath(
                        levels = levels,
                        unlockedLevelIds = unlockedLevelIds,
                        selectedLevelId = selectedLevel.config.id,
                        bestStarsByLevel = bestStarsByLevel,
                        pulse = subtleGlowPulse,
                        isLeaderSelecting = isTeamLeader,
                        onSelectLevel = onSelectLevel
                    )
                }

                // Minimal Bottom Bar: Single CREATE ROOM Action at Bottom-Right
                ModeSelectBottomBar(
                    barHeight = bottomBarH,
                    logicalWidth = logicalW,
                    onOpenCreateRoom = { showRoomDialog = true }
                )
            }
        }

        // 3. CREATE ROOM WINDOW POPUP
        AnimatedVisibility(
            visible = showRoomDialog,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x991A1407))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showRoomDialog = false }
                    ),
                contentAlignment = Alignment.Center
            ) {
                AnimatedVisibility(
                    visible = true,
                    enter = scaleIn(initialScale = 0.94f) + fadeIn(),
                    exit = scaleOut(targetScale = 0.94f) + fadeOut()
                ) {
                    RoomCreationDialog(
                        config = roomConfig,
                        selectedLevelNumber = selectedLevelNumber,
                        selectedLevelName = selectedLevel.config.name,
                        onUpdateConfig = { roomConfig = it },
                        onDismiss = { showRoomDialog = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun WarmYellowBlockyBackdrop(modifier: Modifier = Modifier) {
    val profile = LocalGraphicsSettings.current.toUiVisualQualityProfile()
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Clean warm sunlit golden sky gradient without noisy grid lines
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFFFFCEB),
                    Color(0xFFFFF2B8),
                    Color(0xFFFCE28B),
                    Color(0xFFF2CD6B)
                )
            ),
            size = size
        )

        if (profile.tierRank >= 1) {
            val bloomAlpha = (0.35f + profile.bloomIntensity * 0.45f).coerceIn(0.2f, 0.82f)
            val sunCenter = Offset(w * 0.50f, h * 0.14f)
            val sunRadius = w * 0.36f * profile.ambientGlowScale.coerceAtLeast(0.8f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = bloomAlpha), Color(0x00FFFFFF)),
                    center = sunCenter,
                    radius = sunRadius
                ),
                radius = sunRadius,
                center = sunCenter
            )
        }
    }
}

@Composable
private fun ModeSelectTopBar(
    onClose: () -> Unit,
    isTeamLeader: Boolean = true,
    teamMode: TeamMode = TeamMode.SOLO,
    teamSize: Int = 1
) {
    val closeDesc = stringResource(R.string.campaign_level_select_close)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DragonCloseIconButton(
            onClick = onClose,
            visualSize = 38.dp,
            iconSize = 14.dp,
            contentDesc = closeDesc,
            tag = "mode_select_close_button"
        )
        Text(
            text = stringResource(R.string.campaign_level_select_title),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                letterSpacing = 1.0.sp,
                shadow = null
            ),
            color = McObsidian,
            modifier = Modifier.weight(1f)
        )
        if (!isTeamLeader) {
            Box(
                modifier = Modifier
                    .background(Color(0xD93E2307), RectangleShape)
                    .border(1.dp, Color(0xFFFFB300), RectangleShape)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .semantics(mergeDescendants = true) {}
                    .testTag("campaign_leader_lock_notice")
            ) {
                Text(
                    text = stringResource(R.string.coop_leader_only_level_notice),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        shadow = null
                    ),
                    color = DragonGold,
                    maxLines = 1
                )
            }
        }
        Box(
            modifier = Modifier
                .background(Color(0xD9101829), RectangleShape)
                .border(1.dp, UiBorderGoldSoft, RectangleShape)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .semantics(mergeDescendants = true) {}
                .testTag("mode_select_team_capacity_badge")
        ) {
            Text(
                text = "${teamMode.label} $teamSize/${teamMode.maxCapacity}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    shadow = null
                ),
                color = UiTextPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ZigzagHexLevelPath(
    levels: List<GameLevel>,
    unlockedLevelIds: Set<String>,
    selectedLevelId: String,
    bestStarsByLevel: Map<String, Int>,
    pulse: Float,
    isLeaderSelecting: Boolean = true,
    onSelectLevel: (String) -> Unit
) {
    val scrollState = rememberScrollState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val stageW = maxWidth
        val stageH = maxHeight

        val hexSize = (stageH * 0.30f).coerceIn(66.dp, 84.dp)
        val hexSpacing = (hexSize * 2.05f).coerceIn(136.dp, 174.dp)
        val firstNodeCenterX = if (levels.size <= 1) {
            stageW * 0.50f
        } else {
            (stageW * 0.18f).coerceAtLeast(hexSize * 0.95f)
        }
        val mapWidth = if (levels.size <= 1) {
            stageW
        } else {
            maxOf(
                stageW * 1.15f,
                firstNodeCenterX + hexSpacing * (levels.size - 1) + stageW * 0.25f
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(scrollState)
                .testTag("rank_level_map_scroll")
        ) {
            Box(
                modifier = Modifier
                    .width(mapWidth)
                    .fillMaxHeight()
            ) {
                // Refined Connecting Path Lines (clean smooth curves with subtle edge/center contrast)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val h = size.height
                    val centerY = h * 0.49f
                    val waveAmp = (h * 0.25f).coerceIn(32.dp.toPx(), 64.dp.toPx())
                    val firstCx = firstNodeCenterX.toPx()
                    val stepPx = hexSpacing.toPx()

                    val nodeCenters = levels.indices.map { idx ->
                        val cx = firstCx + stepPx * idx
                        val cy = centerY + waveSlotForIndex(idx) * waveAmp
                        Offset(cx, cy)
                    }

                    if (nodeCenters.size > 1) {
                        for (i in 0 until nodeCenters.lastIndex) {
                            val from = nodeCenters[i]
                            val to = nodeCenters[i + 1]
                            val nextUnlocked = levels[i + 1].config.id in unlockedLevelIds
                            val currUnlocked = levels[i].config.id in unlockedLevelIds
                            val segmentActive = currUnlocked && nextUnlocked

                            val midX = (from.x + to.x) * 0.5f
                            val curvePath = Path().apply {
                                moveTo(from.x, from.y)
                                cubicTo(midX, from.y, midX, to.y, to.x, to.y)
                            }

                            // Crisp thin dark border casing
                            drawPath(
                                path = curvePath,
                                color = Color(0xCC161922),
                                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                            )
                            // Clean inner golden or muted slate track
                            drawPath(
                                path = curvePath,
                                brush = Brush.linearGradient(
                                    colors = if (segmentActive) {
                                        listOf(Color(0xFFFFC93C), Color(0xFFFFE082))
                                    } else {
                                        listOf(Color(0xFF8C96AA), Color(0xFF6B7487))
                                    },
                                    start = from,
                                    end = to
                                ),
                                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                            )
                            // Delicate inner highlight thread
                            drawPath(
                                path = curvePath,
                                color = if (segmentActive) Color(0xAAFFFBE6) else Color(0x66D6DEEB),
                                style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }

                // Render Existing Levels as Clean Refined Hexagonal Badges
                val centerTopY = (stageH - hexSize) * 0.49f
                val waveAmpDp = (stageH * 0.25f).coerceIn(32.dp, 64.dp)

                levels.forEachIndexed { idx, level ->
                    val isUnlocked = level.config.id in unlockedLevelIds
                    val isSelected = level.config.id == selectedLevelId
                    val stars = bestStarsByLevel[level.config.id] ?: 0

                    val cx = firstNodeCenterX + hexSpacing * idx
                    val cy = centerTopY + waveAmpDp * waveSlotForIndex(idx)
                    val nodeLeft = cx - hexSize * 0.5f

                    CompactHexagonNode(
                        levelNumber = idx + 1,
                        isUnlocked = isUnlocked,
                        isSelected = isSelected,
                        isLeaderSelecting = isLeaderSelecting,
                        stars = stars,
                        hexSize = hexSize,
                        pulse = pulse,
                        onClick = { onSelectLevel(level.config.id) },
                        modifier = Modifier.offset {
                            IntOffset(
                                nodeLeft.roundToPx(),
                                cy.roundToPx()
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactHexagonNode(
    levelNumber: Int,
    isUnlocked: Boolean,
    isSelected: Boolean,
    isLeaderSelecting: Boolean = true,
    stars: Int,
    hexSize: Dp,
    pulse: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCompleted = stars > 0
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val pressOffset = if (pressed) 2 else 0

    Column(
        modifier = modifier
            .offset { IntOffset(0, pressOffset) }
            .semantics {
                contentDescription = "Level $levelNumber" +
                    (if (isSelected) " Selected" else "") +
                    (if (isCompleted) " Completed" else "")
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(hexSize)
                .clickable(
                    enabled = isUnlocked && isLeaderSelecting,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .testTag("mode_level_node_level-$levelNumber"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val radius = size.minDimension * 0.45f

                fun buildHexPath(centerX: Float, centerY: Float, r: Float): Path {
                    return Path().apply {
                        for (i in 0 until 6) {
                            val angleRad = (60.0 * i) * (PI / 180.0)
                            val px = centerX + r * cos(angleRad).toFloat()
                            val py = centerY + r * sin(angleRad).toFloat()
                            if (i == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
                }

                // Soft ambient halo around selected or unlocked node (scaled by GraphicsQuality)
                if (isSelected && isUnlocked) {
                    val glowR = radius * (1.20f + 0.14f * pulse)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xB8FFE047),
                                Color(0x3DFFB300),
                                Color(0x00FFB300)
                            ),
                            center = Offset(cx, cy),
                            radius = glowR
                        ),
                        radius = glowR,
                        center = Offset(cx, cy)
                    )
                }

                // Clean single hexagon fill (zero nested concentric or bottom-lip lines)
                val hexPath = buildHexPath(cx, cy, radius)
                val fillBrush = when {
                    !isUnlocked -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF5D6678), Color(0xFF39404E))
                    )
                    isSelected -> Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFD54F), Color(0xFFE08B08))
                    )
                    isCompleted -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF28A35B), Color(0xFF156939))
                    )
                    else -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF218CD6), Color(0xFF0E538D))
                    )
                }
                drawPath(path = hexPath, brush = fillBrush)

                // Single subtle border edge
                drawPath(
                    path = hexPath,
                    color = when {
                        !isUnlocked -> Color(0x991C212B)
                        isSelected -> Color(0xCC8A5000)
                        isCompleted -> Color(0xCC0D4222)
                        else -> Color(0xCC093A63)
                    },
                    style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val numberFontSize = (hexSize.value * 0.34f).coerceIn(22f, 28f).sp
                Text(
                    text = levelNumber.toString(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = numberFontSize,
                        shadow = null
                    ),
                    color = when {
                        !isUnlocked -> Color(0xFF9EA7B8)
                        isSelected -> McObsidian
                        else -> Color(0xFFFFFFFF)
                    },
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
                if (!isUnlocked) {
                    Spacer(modifier = Modifier.height(2.dp))
                    PixelHudIcon(
                        kind = PixelHudIconKind.LOCK,
                        tint = Color(0xFFD0D6E0),
                        modifier = Modifier
                            .size(13.dp)
                            .testTag("level_${levelNumber}_lock_icon")
                    )
                }
            }
        }

        // Clear status indicator below hexagon: earned stars (completed), SELECTED, UNLOCKED, or LOCKED
        Spacer(modifier = Modifier.height(4.dp))
        when {
            isCompleted -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("level_${levelNumber}_completion_badge")
                ) {
                    for (s in 1..3) {
                        val earned = s <= stars.coerceIn(1, 3)
                        PixelHudIcon(
                            kind = if (earned) PixelHudIconKind.STAR_FULL else PixelHudIconKind.STAR_EMPTY,
                            tint = if (earned) DragonGold else Color(0x884A5368),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
            !isUnlocked -> {
                Text(
                    text = stringResource(R.string.mode_level_locked),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 0.6.sp,
                        shadow = null
                    ),
                    color = Color(0xFF475063),
                    modifier = Modifier.testTag("level_${levelNumber}_locked_label")
                )
            }
            isSelected -> {
                Text(
                    text = stringResource(R.string.mode_level_selected),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 0.6.sp,
                        shadow = null
                    ),
                    color = Color(0xFF8A5000)
                )
            }
            else -> {
                Text(
                    text = stringResource(R.string.mode_level_unlocked),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 0.6.sp,
                        shadow = null
                    ),
                    color = Color(0xFF0E538D)
                )
            }
        }
    }
}

@Composable
private fun ModeSelectBottomBar(
    barHeight: Dp,
    logicalWidth: Dp,
    onOpenCreateRoom: () -> Unit
) {
    val roomWidth = (logicalWidth * 0.25f).coerceIn(168.dp, 224.dp)
    val fontSize = (logicalWidth.value * 0.0155f).coerceIn(11.5f, 13.5f).sp
    val iconSize = (barHeight * 0.38f).coerceIn(17.dp, 21.dp)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.Bottom
    ) {
        DragonGoldActionButton(
            label = stringResource(R.string.mode_create_room),
            icon = PixelHudIconKind.CREATE_ROOM,
            iconSize = iconSize,
            fontSize = fontSize,
            letterSpacing = 0.7.sp,
            cornerRadius = 0.dp,
            onClick = onOpenCreateRoom,
            tag = "create_room_button",
            modifier = Modifier
                .width(roomWidth)
                .height(barHeight.coerceAtLeast(48.dp))
        )
    }
}

@Composable
private fun RoomCreationDialog(
    config: RoomDraftConfig,
    selectedLevelNumber: Int,
    selectedLevelName: String,
    onUpdateConfig: (RoomDraftConfig) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(min = 380.dp, max = 500.dp)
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
            .testTag("mode_room_dialog"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.CREATE_ROOM,
                    tint = DragonGold,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.room_popup_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.5.sp,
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

        // Exactly Two Room Type Options: CHALLENGE ROOM and PVP ROOM
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RoomTypeSelectorCard(
                title = stringResource(R.string.room_challenge_title),
                subtitle = stringResource(R.string.room_challenge_desc),
                icon = PixelHudIconKind.MODE_CHALLENGE,
                selected = config.roomType == RoomType.CHALLENGE,
                accentColor = McXpGreen,
                tag = "room_option_challenge",
                onClick = { onUpdateConfig(config.copy(roomType = RoomType.CHALLENGE)) },
                modifier = Modifier.weight(1f)
            )
            RoomTypeSelectorCard(
                title = stringResource(R.string.room_pvp_title),
                subtitle = stringResource(R.string.room_pvp_desc),
                icon = PixelHudIconKind.MODE_PVP,
                selected = config.roomType == RoomType.PVP,
                accentColor = UiCrimsonLight,
                tag = "room_option_pvp",
                onClick = { onUpdateConfig(config.copy(roomType = RoomType.PVP)) },
                modifier = Modifier.weight(1f)
            )
        }

        // Dynamic Room-Specific Configuration Settings
        AnimatedContent(
            targetState = config.roomType,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
            label = "room_config_transition"
        ) { activeRoomType ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassInset,
                        bottomColor = Color(0xD6080B12),
                        borderColor = if (activeRoomType == RoomType.CHALLENGE) {
                            UiEmeraldLight.copy(alpha = 0.65f)
                        } else {
                            UiCrimsonLight.copy(alpha = 0.65f)
                        },
                        borderWidth = 0.9.dp
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag(
                        if (activeRoomType == RoomType.CHALLENGE) "room_config_challenge" else "room_config_pvp"
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(
                        if (activeRoomType == RoomType.CHALLENGE) {
                            R.string.room_config_challenge_header
                        } else {
                            R.string.room_config_pvp_header
                        }
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 10.5.sp,
                        letterSpacing = 0.6.sp,
                        shadow = null
                    ),
                    color = if (activeRoomType == RoomType.CHALLENGE) McXpGreen else Color(0xFFFF7A7A)
                )

                if (activeRoomType == RoomType.CHALLENGE) {
                    RoomConfigStaticRow(
                        label = stringResource(R.string.room_config_stage_label),
                        value = "LEVEL $selectedLevelNumber • ${selectedLevelName.uppercase()}"
                    )
                    RoomConfigChoiceRow(
                        label = stringResource(R.string.room_config_squad_label),
                        options = listOf("2 PLAYERS", "4 PLAYERS"),
                        selectedOption = config.challengeSquadSize,
                        accentColor = McXpGreen,
                        onSelect = { onUpdateConfig(config.copy(challengeSquadSize = it)) }
                    )
                    RoomConfigChoiceRow(
                        label = stringResource(R.string.room_config_objective_label),
                        options = listOf("STANDARD", "SPEEDRUN", "3-HEART"),
                        selectedOption = config.challengeObjective,
                        accentColor = McXpGreen,
                        onSelect = { onUpdateConfig(config.copy(challengeObjective = it)) }
                    )
                } else {
                    RoomConfigChoiceRow(
                        label = stringResource(R.string.room_config_format_label),
                        options = listOf("1V1 DUEL", "2V2 CLASH"),
                        selectedOption = config.pvpFormat,
                        accentColor = Color(0xFFFF7A7A),
                        onSelect = { onUpdateConfig(config.copy(pvpFormat = it)) }
                    )
                    RoomConfigChoiceRow(
                        label = stringResource(R.string.room_config_rules_label),
                        options = listOf("FIRST TO 3", "TIMED 3M"),
                        selectedOption = config.pvpVictoryRule,
                        accentColor = Color(0xFFFF7A7A),
                        onSelect = { onUpdateConfig(config.copy(pvpVictoryRule = it)) }
                    )
                    RoomConfigChoiceRow(
                        label = stringResource(R.string.room_config_hazards_label),
                        options = listOf("ENABLED", "CLASSIC"),
                        selectedOption = config.pvpHazards,
                        accentColor = Color(0xFFFF7A7A),
                        onSelect = { onUpdateConfig(config.copy(pvpHazards = it)) }
                    )
                }

                Text(
                    text = stringResource(
                        R.string.room_alpha_notice,
                        stringResource(activeRoomType.titleRes)
                    ),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 11.sp,
                        shadow = null
                    ),
                    color = UiTextSecondary
                )
            }
        }

        // CLOSE button
        DragonGoldActionButton(
            label = stringResource(R.string.action_close),
            fontSize = 12.5.sp,
            letterSpacing = 0.9.sp,
            onClick = onDismiss,
            tag = "room_popup_close_button",
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        )
    }
}

@Composable
private fun RoomTypeSelectorCard(
    title: String,
    subtitle: String,
    icon: PixelHudIconKind,
    selected: Boolean,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Column(
        modifier = modifier
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = if (selected) Color(0xEB222D43) else if (pressed) Color(0xEB1D2436) else UiGlassCard,
                bottomColor = if (selected) Color(0xEB131B2B) else Color(0xC8101521),
                borderColor = if (selected) accentColor else UiBorderSubtle,
                borderWidth = if (selected) 1.1.dp else 0.8.dp
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 11.dp, vertical = 9.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            PixelHudIcon(
                kind = icon,
                tint = if (selected) accentColor else UiTextSecondary,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    shadow = null
                ),
                color = if (selected) accentColor else UiTextPrimary,
                maxLines = 1
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                shadow = null
            ),
            color = if (selected) UiTextPrimary else UiTextSecondary,
            maxLines = 2
        )
    }
}

@Composable
private fun RoomConfigStaticRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                shadow = null
            ),
            color = UiTextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                shadow = null
            ),
            color = DragonGold,
            maxLines = 1
        )
    }
}

@Composable
private fun RoomConfigChoiceRow(
    label: String,
    options: List<String>,
    selectedOption: String,
    accentColor: Color,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                shadow = null
            ),
            color = UiTextSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { option ->
                val isChosen = option == selectedOption
                Box(
                    modifier = Modifier
                        .clip(DragonCompactShape)
                        .background(if (isChosen) Color(0xEB27334B) else Color(0xCC161B26))
                        .border(
                            width = if (isChosen) 1.dp else 0.8.dp,
                            color = if (isChosen) accentColor else UiBorderSubtle,
                            shape = DragonCompactShape
                        )
                        .clickable { onSelect(option) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 9.5.sp,
                            shadow = null
                        ),
                        color = if (isChosen) accentColor else UiTextSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
