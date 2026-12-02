package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.LevelLoadingStep
import com.dragonking.android.core.LevelLoadingUiState
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.PixelFontFamily
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGoldDeep
import com.dragonking.android.ui.theme.UiGoldLight
import com.dragonking.android.ui.theme.UiGoldMid
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

/**
 * Reusable Level-Specific Loading Screen shown whenever entering or advancing to any game level.
 * Tracks real 0%-100% progress across level validation, grid construction, biome assets,
 * entity spawning, and audio readiness before entering active gameplay.
 */
@Composable
fun LevelLoadingScreen(
    state: LevelLoadingUiState,
    onRetry: () -> Unit,
    onBackToLobby: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = state.errorMessage != null) {
        onBackToLobby()
    }

    val animatedProgress by animateFloatAsState(
        targetValue = state.progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "level_loading_progress"
    )

    val isObsidian = state.biome == LevelBiome.OBSIDIAN_CRAGS
    val isCitadel = state.biome == LevelBiome.FORSAKEN_CITADEL
    val isAbyss = state.biome == LevelBiome.SHATTERED_ABYSS
    val isCrucible = state.biome == LevelBiome.CINDERHEART_CRUCIBLE
    val primaryGlow = when {
        isCrucible -> Color(0xFFFF3D1F)
        isAbyss -> Color(0xFFE61E3A)
        isObsidian -> DragonCrimson
        isCitadel -> Color(0xFF6B8FFF)
        else -> UiEmeraldLight
    }
    val secondaryGlow = when {
        isCrucible -> Color(0xFFFF9800)
        isAbyss -> Color(0xFF7B3CE0)
        isObsidian -> DragonAmber
        isCitadel -> Color(0xFFB5CCFF)
        else -> DragonGold
    }

    val stepLabelRes = when (state.step) {
        LevelLoadingStep.VALIDATE_LEVEL -> R.string.level_loading_step_validate
        LevelLoadingStep.BUILD_MAP -> R.string.level_loading_step_map
        LevelLoadingStep.PRELOAD_BIOME -> R.string.level_loading_step_biome
        LevelLoadingStep.SPAWN_ENTITIES -> R.string.level_loading_step_entities
        LevelLoadingStep.PREPARE_AUDIO -> R.string.level_loading_step_audio
        LevelLoadingStep.READY -> R.string.loading_step_ready
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF09090D))
            .testTag("level_loading_screen")
    ) {
        AtmosphericEmberBackdrop(
            modifier = Modifier.fillMaxSize(),
            primaryGlow = primaryGlow,
            secondaryGlow = secondaryGlow
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            val compact = maxHeight < 310.dp
            val emblemSize = if (compact) 68.dp else 88.dp

            Column(
                modifier = Modifier
                    .widthIn(min = 320.dp, max = 580.dp)
                    .fillMaxWidth(0.78f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(emblemSize)
                            .border(1.2.dp, UiBorderGold, RectangleShape)
                            .background(Color(0xFF070403), RectangleShape)
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_dragon_king_emblem),
                            contentDescription = stringResource(R.string.dragon_king_emblem_desc),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.level_loading_header),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                letterSpacing = 1.6.sp
                            ),
                            color = when {
                                isCrucible -> Color(0xFFFF6E40)
                                isAbyss -> Color(0xFFFF5C74)
                                isObsidian -> UiCrimsonLight
                                isCitadel -> Color(0xFFA8C5FF)
                                else -> McXpGreen
                            }
                        )
                        val stageTitle = stringResource(
                            R.string.level_loading_stage_label,
                            state.levelNumber,
                            state.levelName.ifBlank { "STAGE" }.uppercase()
                        )
                        Text(
                            text = stageTitle,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = PixelFontFamily,
                                fontSize = if (compact) 13.sp else 16.sp,
                                lineHeight = if (compact) 18.sp else 22.sp,
                                letterSpacing = 1.2.sp
                            ),
                            color = DragonGold,
                            modifier = Modifier.testTag("level_loading_title")
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dragonGlassPanel(
                            topColor = Color(0xDE161A26),
                            bottomColor = Color(0xEA0C0E16),
                            borderColor = UiBorderGoldSoft,
                            borderWidth = 1.dp
                        )
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(stepLabelRes),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = UiTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "${state.percent}%",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                letterSpacing = 0.8.sp
                            ),
                            color = DragonGold,
                            modifier = Modifier.testTag("level_loading_percent")
                        )
                    }

                    DragonLoadingProgressBar(
                        progress = animatedProgress,
                        accentStart = when {
                            isCrucible -> Color(0xFFB71C1C)
                            isObsidian -> DragonCrimson
                            isCitadel -> Color(0xFF3E63B8)
                            else -> UiGoldDeep
                        },
                        accentMid = when {
                            isCrucible -> Color(0xFFFF5722)
                            isObsidian -> DragonAmber
                            isCitadel -> Color(0xFF7CA4FF)
                            else -> UiGoldMid
                        },
                        accentEnd = when {
                            isCrucible -> Color(0xFFFFD54F)
                            isObsidian -> DragonGold
                            isCitadel -> Color(0xFFDCEBFF)
                            else -> UiGoldLight
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .testTag("level_loading_progress_bar")
                    )

                    if (state.errorMessage != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0x33EF4444), RectangleShape)
                                .border(0.8.dp, UiCrimsonLight, RectangleShape)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.loading_error_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = UiCrimsonLight
                            )
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 12.sp),
                                color = UiTextPrimary,
                                textAlign = TextAlign.Center
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DragonTacticalButton(
                                    label = stringResource(R.string.loading_back_lobby),
                                    onClick = onBackToLobby,
                                    tag = "level_loading_lobby_button",
                                    modifier = Modifier.weight(1f)
                                )
                                DragonGoldActionButton(
                                    label = stringResource(R.string.loading_retry),
                                    onClick = onRetry,
                                    tag = "level_loading_retry_button",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
