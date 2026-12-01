package com.dragonking.android.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import com.dragonking.android.core.MainLoadingUiState
import com.dragonking.android.core.StartupBannerUiState
import com.dragonking.android.core.StartupLoadingStep
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.PixelFontFamily
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiGoldDeep
import com.dragonking.android.ui.theme.UiGoldLight
import com.dragonking.android.ui.theme.UiGoldMid
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

/**
 * Stage 1: Pure #000000 black initialization screen with zero auth, menus, or gameplay overlays.
 */
@Composable
fun InitialBlackScreen(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("startup_black_screen")
    )
}

/**
 * Stage 2: Centered HEAVEN company VectorDrawable wordmark on pure #000000 black with smooth fade-in/out.
 */
@Composable
fun HeavenSplashScreen(
    targetAlpha: Float,
    modifier: Modifier = Modifier
) {
    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "heaven_logo_fade"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("startup_heaven_screen"),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_heaven_logo),
            contentDescription = stringResource(R.string.heaven_logo_desc),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .widthIn(min = 180.dp, max = 340.dp)
                .fillMaxWidth(0.46f)
                .alpha(animatedAlpha)
                .testTag("heaven_splash_logo")
        )
    }
}

/**
 * Stage 3: Cinematic Dragon King Banner Screen featuring the VectorDrawable emblem and bottom initialization strip.
 */
@Composable
fun DragonKingBannerScreen(
    state: StartupBannerUiState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }

    val entranceAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "banner_alpha"
    )
    val entranceScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.92f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "banner_scale"
    )

    val pulse by rememberInfiniteTransition(label = "banner_loader").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "banner_bar_sweep"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070403))
            .testTag("startup_banner_screen")
    ) {
        AtmosphericEmberBackdrop(modifier = Modifier.fillMaxSize())

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            val emblemSize = (maxHeight * 0.42f).coerceIn(96.dp, 168.dp)
            val compactHeight = maxHeight < 300.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(entranceAlpha),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.height(4.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .scale(entranceScale),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(emblemSize)
                            .border(1.5.dp, UiBorderGold, RectangleShape)
                            .background(Color(0xFF070403), RectangleShape)
                            .padding(4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_dragon_king_emblem),
                            contentDescription = stringResource(R.string.dragon_king_emblem_desc),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("banner_emblem_image")
                        )
                    }

                    Spacer(modifier = Modifier.height(if (compactHeight) 10.dp else 16.dp))

                    Text(
                        text = stringResource(R.string.lobby_title),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = PixelFontFamily,
                            fontSize = if (compactHeight) 20.sp else 26.sp,
                            letterSpacing = 2.6.sp
                        ),
                        color = DragonGold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = stringResource(R.string.startup_banner_subtitle),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            letterSpacing = 2.2.sp
                        ),
                        color = UiTextSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                if (state.errorMessage != null) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .dragonGlassPanel(
                                topColor = Color(0xEC241216),
                                bottomColor = Color(0xF0120B0E),
                                borderColor = UiCrimsonLight
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.startup_banner_error_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = UiCrimsonLight
                        )
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 12.sp),
                            color = UiTextPrimary,
                            textAlign = TextAlign.Center
                        )
                        DragonGoldActionButton(
                            label = stringResource(R.string.loading_retry),
                            onClick = onRetry,
                            tag = "banner_retry_button",
                            modifier = Modifier.width(160.dp)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .widthIn(min = 240.dp, max = 380.dp)
                            .fillMaxWidth(0.55f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.startup_banner_initializing),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontSize = 10.5.sp,
                                letterSpacing = 1.4.sp
                            ),
                            color = DragonGold
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .background(Color(0xFF171311), RectangleShape)
                                .border(0.8.dp, UiBorderGoldSoft, RectangleShape)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(0.32f + pulse * 0.68f)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(UiGoldDeep, UiGoldMid, UiGoldLight)
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Stage 4: Main Game Loading Screen displaying genuine 0%-100% progress bar and numerical percentage.
 */
@Composable
fun MainGameLoadingScreen(
    state: MainLoadingUiState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = state.progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "main_loading_bar"
    )

    val stepTextRes = when (state.step) {
        StartupLoadingStep.CATALOG -> R.string.loading_step_catalog
        StartupLoadingStep.SPRITES -> R.string.loading_step_sprites
        StartupLoadingStep.TEXTURES -> R.string.loading_step_textures
        StartupLoadingStep.RENDERER -> R.string.loading_step_renderer
        StartupLoadingStep.AUDIO -> R.string.loading_step_audio
        StartupLoadingStep.WORLD -> R.string.loading_step_world
        StartupLoadingStep.READY -> R.string.loading_step_ready
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A090B))
            .testTag("startup_main_loading_screen")
    ) {
        AtmosphericEmberBackdrop(modifier = Modifier.fillMaxSize())

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            val compact = maxHeight < 310.dp
            val emblemSize = if (compact) 76.dp else 104.dp

            Column(
                modifier = Modifier
                    .widthIn(min = 320.dp, max = 560.dp)
                    .fillMaxWidth(0.76f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp)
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
                            text = stringResource(R.string.lobby_title),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = PixelFontFamily,
                                fontSize = if (compact) 16.sp else 20.sp,
                                letterSpacing = 1.8.sp
                            ),
                            color = DragonGold
                        )
                        Text(
                            text = stringResource(R.string.loading_main_title),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 11.5.sp,
                                letterSpacing = 1.3.sp
                            ),
                            color = UiTextSecondary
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
                            text = stringResource(stepTextRes),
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
                            modifier = Modifier.testTag("main_loading_percent")
                        )
                    }

                    DragonLoadingProgressBar(
                        progress = animatedProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .testTag("main_loading_progress_bar")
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
                            DragonGoldActionButton(
                                label = stringResource(R.string.loading_retry),
                                onClick = onRetry,
                                tag = "main_loading_retry_button",
                                modifier = Modifier.width(160.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DragonLoadingProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    accentStart: Color = UiGoldDeep,
    accentMid: Color = UiGoldMid,
    accentEnd: Color = UiGoldLight
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .background(Color(0xFF0B0D14), RectangleShape)
            .border(1.dp, UiBorderSubtle, RectangleShape)
            .padding(2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(clamped)
                .background(
                    Brush.horizontalGradient(listOf(accentStart, accentMid, accentEnd)),
                    RectangleShape
                )
        )
    }
}

@Composable
internal fun AtmosphericEmberBackdrop(
    modifier: Modifier = Modifier,
    primaryGlow: Color = DragonCrimson,
    secondaryGlow: Color = DragonAmber
) {
    val profile = LocalGraphicsSettings.current.toUiVisualQualityProfile()
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF0A0708),
                    if (profile.tierRank >= 2) Color(0xFF170C0E) else Color(0xFF120A0B),
                    Color(0xFF09080C)
                )
            ),
            size = size
        )
        if (profile.tierRank >= 1) {
            val primaryAlpha = (0.14f + profile.bloomIntensity * 0.16f).coerceIn(0.10f, 0.34f)
            val secondaryAlpha = (0.08f + profile.bloomIntensity * 0.12f).coerceIn(0.06f, 0.24f)
            val radiusScale = profile.ambientGlowScale.coerceAtLeast(0.75f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryGlow.copy(alpha = primaryAlpha), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.42f),
                    radius = w * 0.42f * radiusScale
                ),
                center = Offset(w * 0.5f, h * 0.42f),
                radius = w * 0.42f * radiusScale
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondaryGlow.copy(alpha = secondaryAlpha), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.88f),
                    radius = w * 0.48f * radiusScale
                ),
                center = Offset(w * 0.5f, h * 0.88f),
                radius = w * 0.48f * radiusScale
            )
        }
    }
}
