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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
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
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassCard
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextMuted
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
 * Repeating zigzag/wave placement pattern matching the reference layout:
 * Level 1 (index 0) -> CENTER (0f)
 * Level 2 (index 1) -> UPPER (-1f)
 * Level 3 (index 2) -> CENTER (0f)
 * Level 4 (index 3) -> LOWER (+1f)
 * Level 5 (index 4) -> CENTER (0f)
 * Level 6 (index 5) -> UPPER (-1f)
 * Level 7 (index 6) -> CENTER (0f)
 * Level 8 (index 7) -> LOWER (+1f)
 */
internal fun waveSlotForIndex(index: Int): Float {
    if (index <= 0) return 0f
    return when (index % 4) {
        0 -> 0f
        1 -> -1f
        2 -> 0f
        else -> 1f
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
        // 1. SIMPLE, CLEAN WARM YELLOW BLOCK-BASED BACKDROP (Minecraft-inspired fantasy)
        WarmYellowBlockyBackdrop(modifier = Modifier.fillMaxSize())

        // 2. FULL-SCREEN LANDSCAPE LEVEL SELECTION LAYOUT
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            val vpW = maxWidth
            val vpH = maxHeight
            val logicalW = minOf(vpW, vpH * 2.0f)
            val topBarH = (vpH * 0.13f).coerceIn(48.dp, 60.dp)
            val bottomBarH = (vpH * 0.14f).coerceIn(50.dp, 64.dp)

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Header: CLOSE (X) + RANK MODE / Selected Level + Account XP
                ModeSelectTopBar(
                    barHeight = topBarH,
                    logicalWidth = logicalW,
                    selectedLevelNumber = selectedLevelNumber,
                    selectedLevelName = selectedLevel.config.name,
                    onClose = onClose
                )

                // Center Content: Compact Hexagonal Nodes on Center-Upper-Center-Lower Zigzag Path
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
                        onSelectLevel = onSelectLevel
                    )
                }

                // Bottom Bar: Account XP Hint + Single CREATE ROOM Button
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
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Clean warm cream -> soft yellow -> pale golden sandy sky gradient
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

        // Subtle warm overhead sun glow
        val sunCenter = Offset(w * 0.50f, h * 0.14f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x77FFFFFF), Color(0x00FFFFFF)),
                center = sunCenter,
                radius = w * 0.36f
            ),
            radius = w * 0.36f,
            center = sunCenter
        )

        // Subtle minimal cream blocky clouds (uncluttered)
        fun drawSimpleBlockCloud(x: Float, y: Float, bw: Float, bh: Float) {
            drawRect(
                color = Color(0x99FFFDF4),
                topLeft = Offset(x, y),
                size = Size(bw, bh)
            )
            drawRect(
                color = Color(0xBBFFFFFF),
                topLeft = Offset(x + bw * 0.18f, y - bh * 0.48f),
                size = Size(bw * 0.62f, bh * 0.52f)
            )
        }
        drawSimpleBlockCloud(w * 0.08f, h * 0.22f, w * 0.11f, h * 0.05f)
        drawSimpleBlockCloud(w * 0.78f, h * 0.20f, w * 0.13f, h * 0.055f)

        // Subtle faint blocky grid texture in background for Minecraft block identity
        val blockStep = 44.dp.toPx()
        var bx = 0f
        while (bx < w) {
            drawLine(
                color = Color(0x14B88A24),
                start = Offset(bx, 0f),
                end = Offset(bx, h),
                strokeWidth = 1f
            )
            bx += blockStep
        }
        var by = 0f
        while (by < h) {
            drawLine(
                color = Color(0x12B88A24),
                start = Offset(0f, by),
                end = Offset(w, by),
                strokeWidth = 1f
            )
            by += blockStep
        }

        // Simple stepped blocky sandy hills along bottom edge
        val terrainBlocks = listOf(
            // (startRatio, widthRatio, heightRatio, color)
            Triple(0.00f, 0.24f, 0.16f) to Color(0xFFE5BA55),
            Triple(0.18f, 0.22f, 0.11f) to Color(0xFFDFB149),
            Triple(0.38f, 0.26f, 0.09f) to Color(0xFFE8BF5B),
            Triple(0.60f, 0.22f, 0.13f) to Color(0xFFDFB149),
            Triple(0.78f, 0.24f, 0.18f) to Color(0xFFE5BA55)
        )
        for ((dims, col) in terrainBlocks) {
            val (sx, sw, sh) = dims
            val topY = h * (1f - sh)
            drawRect(
                color = col,
                topLeft = Offset(w * sx, topY),
                size = Size(w * sw, h * sh)
            )
            // Subtle sunlit top block highlight strip
            drawRect(
                color = Color(0xFFF6D984),
                topLeft = Offset(w * sx, topY),
                size = Size(w * sw, 4.dp.toPx())
            )
            // Darker sandy base band
            drawRect(
                color = Color(0xFFD2A138),
                topLeft = Offset(w * sx, h - 18.dp.toPx()),
                size = Size(w * sw, 18.dp.toPx())
            )
        }
    }
}

@Composable
private fun ModeSelectTopBar(
    barHeight: Dp,
    logicalWidth: Dp,
    selectedLevelNumber: Int,
    selectedLevelName: String,
    onClose: () -> Unit
) {
    val closeInteraction = remember { MutableInteractionSource() }
    val closePressed by closeInteraction.collectIsPressedAsState()

    val infoFontSize = (barHeight.value * 0.22f).coerceIn(10.5f, 12.5f).sp
    val smallFontSize = (barHeight.value * 0.175f).coerceIn(8.8f, 10.5f).sp
    val xpWidth = (logicalWidth * 0.11f).coerceIn(70.dp, 122.dp)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top-Left CLOSE (X) Button
        val closeDesc = stringResource(R.string.mode_select_close)
        Box(
            modifier = Modifier
                .size(barHeight.coerceAtLeast(48.dp))
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = if (closePressed) Color(0xEB3B1820) else UiGlassTop,
                    bottomColor = if (closePressed) Color(0xEB220E14) else UiGlassBottom,
                    borderColor = if (closePressed) DragonGold else UiBorderGoldSoft,
                    borderWidth = 1.dp
                )
                .clickable(
                    interactionSource = closeInteraction,
                    indication = null,
                    onClick = onClose
                )
                .testTag("mode_select_close_button")
                .semantics { contentDescription = closeDesc },
            contentAlignment = Alignment.Center
        ) {
            PixelHudIcon(
                kind = PixelHudIconKind.CLOSE_X,
                tint = if (closePressed) DragonGold else UiTextPrimary,
                modifier = Modifier.size((barHeight * 0.36f).coerceIn(16.dp, 20.dp))
            )
        }

        // Center Dynamic Selected Level & Rank Mode Banner
        Row(
            modifier = Modifier
                .weight(1f)
                .height(barHeight.coerceAtLeast(48.dp))
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderGoldSoft,
                    borderWidth = 1.dp
                )
                .padding(horizontal = 13.dp)
                .testTag("selected_info_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelHudIcon(
                    kind = PixelHudIconKind.MODE_RANK,
                    tint = DragonGold,
                    modifier = Modifier.size((barHeight * 0.38f).coerceIn(17.dp, 21.dp))
                )
                Text(
                    text = stringResource(R.string.mode_rank),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = infoFontSize,
                        letterSpacing = 0.5.sp
                    ),
                    color = DragonGold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("selected_mode_text")
                )
            }

            Box(
                modifier = Modifier
                    .padding(horizontal = 10.dp)
                    .width(1.dp)
                    .height(barHeight * 0.48f)
                    .background(UiBorderGoldSoft)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stringResource(R.string.selected_level_prefix),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = smallFontSize,
                        shadow = null
                    ),
                    color = UiTextSecondary,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "LEVEL $selectedLevelNumber • ${selectedLevelName.uppercase()}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = infoFontSize
                    ),
                    color = UiTextPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("selected_level_text")
                )
            }
        }

        // Right: Account Progression Pill (kept independent from Game Level)
        Column(
            modifier = Modifier
                .height(barHeight.coerceAtLeast(48.dp))
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderSubtle,
                    borderWidth = 0.9.dp
                )
                .padding(horizontal = 11.dp, vertical = 6.dp)
                .testTag("mode_account_xp_badge"),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.End
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.mode_rank_xp_title),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = smallFontSize,
                        shadow = null
                    ),
                    color = UiTextSecondary,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .clip(DragonCompactShape)
                        .background(Color(0xD90E1A14))
                        .border(0.7.dp, McXpGreen.copy(alpha = 0.6f), DragonCompactShape)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = stringResource(R.string.lobby_player_level),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = smallFontSize,
                            shadow = null
                        ),
                        color = McXpGreen,
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AccountXpBar(
                    progress = 0.22f,
                    modifier = Modifier
                        .width(xpWidth)
                        .height(7.dp)
                )
                Text(
                    text = stringResource(R.string.lobby_xp_label),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = smallFontSize,
                        shadow = null
                    ),
                    color = UiTextPrimary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun AccountXpBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    DragonSegmentedProgressBar(
        progress = progress,
        modifier = modifier
    )
}

@Composable
private fun ZigzagHexLevelPath(
    levels: List<GameLevel>,
    unlockedLevelIds: Set<String>,
    selectedLevelId: String,
    bestStarsByLevel: Map<String, Int>,
    pulse: Float,
    onSelectLevel: (String) -> Unit
) {
    val scrollState = rememberScrollState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val stageW = maxWidth
        val stageH = maxHeight

        // Small, compact six-sided hexagon matching reference image proportions
        val hexSize = (stageH * 0.27f).coerceIn(58.dp, 76.dp)
        val hexSpacing = (hexSize * 2.08f).coerceIn(124.dp, 162.dp)
        val firstNodeCenterX = if (levels.size <= 1) {
            stageW * 0.50f
        } else {
            (stageW * 0.18f).coerceAtLeast(hexSize * 0.9f)
        }
        val mapWidth = maxOf(
            stageW * 1.25f,
            firstNodeCenterX + hexSpacing * (levels.size - 1).coerceAtLeast(0) + stageW * 0.32f
        )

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
                // Continuous Zigzag Connecting Path (Center -> Upper -> Center -> Lower -> Center)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val h = size.height
                    val centerY = h * 0.50f
                    val waveAmp = (h * 0.26f).coerceIn(34.dp.toPx(), 68.dp.toPx())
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

                            // Outer dark border beam
                            drawLine(
                                color = McObsidian,
                                start = from,
                                end = to,
                                strokeWidth = 11.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            // Inner dimensional stone/gold beam
                            drawLine(
                                brush = Brush.linearGradient(
                                    colors = if (segmentActive) {
                                        listOf(Color(0xFFFFD54F), Color(0xFFFFE082))
                                    } else {
                                        listOf(Color(0xFF9AA3B5), Color(0xFF6B7384))
                                    },
                                    start = from,
                                    end = to
                                ),
                                start = from,
                                end = to,
                                strokeWidth = 6.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            // Center bright highlight stripe
                            drawLine(
                                color = if (segmentActive) Color(0xFFFFF8DC) else Color(0xFFC4CCD9),
                                start = from,
                                end = to,
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    } else if (nodeCenters.size == 1) {
                        // Clean short incoming & outgoing path markers for single-level Alpha without fake nodes
                        val node = nodeCenters.first()
                        val leadStart = Offset((node.x - 68.dp.toPx()).coerceAtLeast(16.dp.toPx()), node.y)
                        drawLine(
                            color = McObsidian,
                            start = leadStart,
                            end = node,
                            strokeWidth = 9.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = Color(0xFFFFD54F),
                            start = leadStart,
                            end = node,
                            strokeWidth = 5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        val trailEnd = Offset(node.x + 76.dp.toPx(), node.y - waveAmp * 0.45f)
                        drawLine(
                            color = Color(0x888B6E24),
                            start = node,
                            end = trailEnd,
                            strokeWidth = 4.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                        )
                    }
                }

                // Render ONLY Existing Levels as Compact Six-Sided Hexagons
                val centerTopY = (stageH - hexSize) * 0.50f
                val waveAmpDp = (stageH * 0.26f).coerceIn(34.dp, 68.dp)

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
                        isCompleted = stars > 0,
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
    isCompleted: Boolean,
    hexSize: Dp,
    pulse: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                    enabled = isUnlocked,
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

                // Subtle golden/yellow glow for selected node, softer glow for unlocked/completed
                if (isSelected && isUnlocked) {
                    val glowR = radius * (1.30f + 0.08f * pulse)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xCCFFE047),
                                Color(0x55FFB300),
                                Color(0x00FFB300)
                            ),
                            center = Offset(cx, cy),
                            radius = glowR
                        ),
                        radius = glowR,
                        center = Offset(cx, cy)
                    )
                } else if (isUnlocked) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                if (isCompleted) Color(0x664ADE80) else Color(0x6638BDF8),
                                Color(0x00000000)
                            ),
                            center = Offset(cx, cy),
                            radius = radius * 1.18f
                        ),
                        radius = radius * 1.18f,
                        center = Offset(cx, cy)
                    )
                }

                // Slightly dimensional 3D bottom lip
                val lipShift = if (pressed) 1.dp.toPx() else 3.5.dp.toPx()
                val lipColor = when {
                    !isUnlocked -> Color(0xFF282D38)
                    isSelected -> Color(0xFF7A4B00)
                    isCompleted -> Color(0xFF14532D)
                    else -> Color(0xFF0C4A6E)
                }
                drawPath(
                    path = buildHexPath(cx, cy + lipShift, radius),
                    color = lipColor
                )

                // Outer Double-Bevel Hexagon Shell (matching reference image's layered hex bezel)
                val outerHex = buildHexPath(cx, cy, radius)
                val bezelColor = when {
                    !isUnlocked -> Color(0xFF8C94A4)
                    isSelected -> Color(0xFFFFD84D)
                    isCompleted -> Color(0xFF4ADE80)
                    else -> Color(0xFF38BDF8)
                }
                drawPath(path = outerHex, color = bezelColor)

                // Crisp dark obsidian outer outline
                drawPath(
                    path = outerHex,
                    color = McObsidian,
                    style = Stroke(width = 2.2.dp.toPx(), join = StrokeJoin.Miter)
                )

                // Inner Recessed Dark Groove
                val grooveHex = buildHexPath(cx, cy, radius * 0.84f)
                drawPath(
                    path = grooveHex,
                    color = McObsidian,
                    style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Miter)
                )

                // Inner Dimensional Hexagonal Face
                val innerHex = buildHexPath(cx, cy, radius * 0.80f)
                val innerBrush = when {
                    !isUnlocked -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF565E6E), Color(0xFF343A46))
                    )
                    isSelected -> Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFC125), Color(0xFFD98407))
                    )
                    isCompleted -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF228B4E), Color(0xFF135E33))
                    )
                    else -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF1A7DC4), Color(0xFF0E4B80))
                    )
                }
                drawPath(path = innerHex, brush = innerBrush)

                // Inner subtle edge bevel highlight
                drawPath(
                    path = buildHexPath(cx, cy, radius * 0.74f),
                    color = when {
                        !isUnlocked -> Color(0xFF717A8C)
                        isSelected -> Color(0xFFFFEE99)
                        isCompleted -> Color(0xFF86EFAC)
                        else -> Color(0xFF93E0FF)
                    },
                    style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Miter)
                )
            }

            // ONLY the level number centered inside the hexagon
            val numberFontSize = (hexSize.value * 0.34f).coerceIn(20f, 26f).sp
            Text(
                text = levelNumber.toString(),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = numberFontSize,
                    shadow = if (isSelected && isUnlocked) null else MaterialTheme.typography.titleMedium.shadow
                ),
                color = when {
                    !isUnlocked -> Color(0xFFD0D6E0)
                    isSelected -> McObsidian
                    else -> Color(0xFFFFFFFF)
                },
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }

        // Separate distinct completed indicator neatly beneath the hexagon
        if (isCompleted) {
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .clip(DragonCompactShape)
                    .background(Color(0xEB102C1C))
                    .border(0.9.dp, McXpGreen.copy(alpha = 0.75f), DragonCompactShape)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("level_${levelNumber}_completion_badge"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.mode_level_cleared),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.sp,
                        letterSpacing = 0.4.sp,
                        shadow = null
                    ),
                    color = McXpGreen,
                    maxLines = 1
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
    val roomWidth = (logicalWidth * 0.26f).coerceIn(170.dp, 236.dp)
    val fontSize = (logicalWidth.value * 0.0155f).coerceIn(11.5f, 13.5f).sp
    val iconSize = (barHeight * 0.38f).coerceIn(17.dp, 22.dp)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        // Account XP Note Chip (keeps Game Level and Account XP separate)
        Row(
            modifier = Modifier
                .widthIn(max = 390.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderSubtle,
                    borderWidth = 0.9.dp
                )
                .padding(horizontal = 11.dp, vertical = 8.dp)
                .testTag("rank_account_xp_card"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PixelHudIcon(
                kind = PixelHudIconKind.HEART_FULL,
                tint = DragonCrimson,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = stringResource(R.string.mode_rank_xp_note),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    shadow = null
                ),
                color = UiTextPrimary,
                maxLines = 2
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Unified Luminous Gold CREATE ROOM Button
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
