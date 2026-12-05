package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.world.GameLevel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Horizontal Hexagon Level Selection:
 * All hexagonal level nodes align cleanly in a straight horizontal row ordered left to right.
 */
@Suppress("UNUSED_PARAMETER")
internal fun waveSlotForIndex(index: Int): Float = 0f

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
    BackHandler {
        onClose()
    }

    val selectedIndex = levels.indexOfFirst { it.config.id == selectedLevelId }.coerceAtLeast(0)
    val selectedLevel = levels.getOrNull(selectedIndex)
    val unlockedCount = levels.count { it.config.id in unlockedLevelIds }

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
        WarmYellowBlockyBackdrop(modifier = Modifier.fillMaxSize())

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                ModeSelectTopBar(
                    unlockedCount = unlockedCount,
                    totalCount = levels.size,
                    onClose = onClose
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedLevel == null) {
                        LevelsComingSoonShowcase(
                            pulse = subtleGlowPulse,
                            onClose = onClose
                        )
                    } else {
                        ZigzagHexLevelPath(
                            levels = levels,
                            unlockedLevelIds = unlockedLevelIds,
                            selectedLevelId = selectedLevel.config.id,
                            bestStarsByLevel = bestStarsByLevel,
                            pulse = subtleGlowPulse,
                            onSelectLevel = onSelectLevel
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun WarmYellowBlockyBackdrop(modifier: Modifier = Modifier) {
    val profile = LocalUiVisualQualityProfile.current
    Canvas(modifier = modifier) {
        val w = size.width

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
            val sunCenter = Offset(w * 0.50f, size.height * 0.14f)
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
    unlockedCount: Int,
    totalCount: Int,
    onClose: () -> Unit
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
        Box(
            modifier = Modifier
                .background(Color(0xD9101829), RectangleShape)
                .border(1.dp, UiBorderGoldSoft, RectangleShape)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .semantics(mergeDescendants = true) {}
                .testTag("mode_select_stage_count_badge")
        ) {
            Text(
                text = if (totalCount > 0) {
                    stringResource(R.string.campaign_stages_unlocked_format, unlockedCount, totalCount)
                } else {
                    stringResource(R.string.mode_levels_coming_soon_badge)
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    shadow = null
                ),
                color = if (totalCount > 0) UiTextPrimary else DragonGold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LevelsComingSoonShowcase(
    pulse: Float,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth(0.84f)
            .widthIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .dragonGlassPanel(
                cornerRadius = 0.dp,
                topColor = Color(0xEB151D2E),
                bottomColor = Color(0xEB0B0F18),
                borderColor = DragonGold,
                borderWidth = 1.2.dp
            )
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("levels_coming_soon_card"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.size(52.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val radius = size.minDimension * 0.44f
                val glowR = radius * (1.25f + 0.14f * pulse)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x88FFE047),
                            Color(0x28FFB300),
                            Color(0x00FFB300)
                        ),
                        center = Offset(cx, cy),
                        radius = glowR
                    ),
                    radius = glowR,
                    center = Offset(cx, cy)
                )
                val hexPath = Path().apply {
                    for (i in 0 until 6) {
                        val angleRad = (60.0 * i) * (PI / 180.0)
                        val px = cx + radius * cos(angleRad).toFloat()
                        val py = cy + radius * sin(angleRad).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(
                    path = hexPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFD54F), Color(0xFFE08B08))
                    )
                )
                drawPath(
                    path = hexPath,
                    color = Color(0xCC8A5000),
                    style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
                )
            }
            PixelHudIcon(
                kind = PixelHudIconKind.MAP,
                tint = McObsidian,
                modifier = Modifier.size(24.dp)
            )
        }

        Text(
            text = stringResource(R.string.mode_levels_coming_soon_title),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                letterSpacing = 1.2.sp,
                shadow = null
            ),
            color = DragonGold,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("levels_coming_soon_title")
        )

        Text(
            text = stringResource(R.string.mode_levels_coming_soon_body),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 17.5.sp,
                shadow = null
            ),
            color = UiTextPrimary.copy(alpha = 0.88f),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(2.dp))

        DragonGoldActionButton(
            label = stringResource(R.string.mode_levels_back_to_lobby),
            fontSize = 12.5.sp,
            letterSpacing = 0.9.sp,
            cornerRadius = 0.dp,
            onClick = onClose,
            tag = "levels_coming_soon_back_button",
            modifier = Modifier
                .width(210.dp)
                .height(48.dp)
        )
    }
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

                            drawPath(
                                path = curvePath,
                                color = Color(0xCC161922),
                                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                            )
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
                            drawPath(
                                path = curvePath,
                                color = if (segmentActive) Color(0xAAFFFBE6) else Color(0x66D6DEEB),
                                style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }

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

