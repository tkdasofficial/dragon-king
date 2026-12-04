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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.dragonking.android.R
import com.dragonking.android.backup.BackupUiState
import com.dragonking.android.core.MainLoadingUiState
import com.dragonking.android.core.StartupBannerUiState
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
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
 * Full-bleed launch artwork backdrop (`loading_dragon`) with a light bottom contrast gradient
 * so the minimal numerical progress indicator and slim bar stay crisp without obscuring the art.
 */
@Composable
internal fun LaunchDragonLoadingBackdrop(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Image(
            painter = painterResource(id = R.drawable.loading_dragon),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .testTag("loading_dragon_artwork")
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x33000000),
                        0.20f to Color.Transparent,
                        0.72f to Color.Transparent,
                        0.88f to Color(0x8C000000),
                        1.0f to Color(0xD9000000)
                    )
                )
        )
    }
}

/**
 * Stage 3: Post-Brand-Icon Launch Loading Screen seamlessly introducing `loading_dragon` artwork
 * with the clean slim bottom progress indicator (0) before Stage 4 asset loading climbs to 100.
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
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "banner_alpha"
    )

    val sweep by rememberInfiniteTransition(label = "banner_loader").animateFloat(
        initialValue = 0.04f,
        targetValue = 0.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "banner_bar_sweep"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("startup_banner_screen")
    ) {
        LaunchDragonLoadingBackdrop(
            modifier = Modifier
                .fillMaxSize()
                .alpha(entranceAlpha)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 18.dp)
                .alpha(entranceAlpha)
        ) {
            if (state.errorMessage != null) {
                LoadingErrorOverlay(
                    title = stringResource(R.string.startup_banner_error_title),
                    message = state.errorMessage,
                    onRetry = onRetry,
                    retryTag = "banner_retry_button",
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                MinimalLoadingProgressCluster(
                    percent = 0,
                    progress = sweep,
                    percentTag = "banner_loading_percent",
                    barTag = "banner_loading_progress_bar",
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

/**
 * Stage 4: Main Game Loading Screen showcasing `loading_dragon` artwork with genuine 0..100
 * numerical progress and a slim minimal progress bar comfortably inset from the bottom edge.
 */
@Composable
fun MainGameLoadingScreen(
    state: MainLoadingUiState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = state.progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "main_loading_bar"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("startup_main_loading_screen")
    ) {
        LaunchDragonLoadingBackdrop(modifier = Modifier.fillMaxSize())

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 18.dp)
        ) {
            if (state.errorMessage != null) {
                LoadingErrorOverlay(
                    title = stringResource(R.string.loading_error_title),
                    message = state.errorMessage,
                    onRetry = onRetry,
                    retryTag = "main_loading_retry_button",
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                MinimalLoadingProgressCluster(
                    percent = state.percent.coerceIn(0, 100),
                    progress = animatedProgress,
                    percentTag = "main_loading_percent",
                    barTag = "main_loading_progress_bar",
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

@Composable
private fun MinimalLoadingProgressCluster(
    percent: Int,
    progress: Float,
    percentTag: String,
    barTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(min = 240.dp, max = 560.dp)
            .fillMaxWidth(0.76f)
            .padding(bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "$percent",
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                letterSpacing = 0.8.sp,
                fontFeatureSettings = "tnum"
            ),
            color = DragonGold,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag(percentTag)
        )

        SlimLaunchProgressBar(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth()
                .height(3.5.dp)
                .testTag(barTag)
        )
    }
}

@Composable
private fun SlimLaunchProgressBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    val trackShape = RoundedCornerShape(2.dp)
    Box(
        modifier = modifier
            .clip(trackShape)
            .background(Color(0x99120D0C), trackShape)
            .border(0.5.dp, Color(0x55E2B74B), trackShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(clamped)
                .background(
                    Brush.horizontalGradient(listOf(UiGoldDeep, UiGoldMid, UiGoldLight)),
                    trackShape
                )
        )
    }
}

@Composable
private fun LoadingErrorOverlay(
    title: String,
    message: String,
    onRetry: () -> Unit,
    retryTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(min = 280.dp, max = 460.dp)
            .dragonGlassPanel(
                topColor = Color(0xEE221116),
                bottomColor = Color(0xF5110A0D),
                borderColor = UiCrimsonLight,
                borderWidth = 1.dp
            )
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = UiCrimsonLight
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 12.sp),
            color = UiTextPrimary,
            textAlign = TextAlign.Center
        )
        DragonGoldActionButton(
            label = stringResource(R.string.loading_retry),
            onClick = onRetry,
            tag = retryTag,
            modifier = Modifier.width(160.dp)
        )
    }
}

@Composable
internal fun DragonLoadingProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    accentStart: Color = UiGoldDeep,
    accentMid: Color = UiGoldMid,
    accentEnd: Color = UiGoldLight,
    innerPadding: Dp = 2.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .background(Color(0xFF0B0D14), RectangleShape)
            .border(1.dp, UiBorderSubtle, RectangleShape)
            .padding(innerPadding)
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
    val profile = LocalUiVisualQualityProfile.current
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

/**
 * First-launch offline Backup Storage Setup screen shown once right after Stage 4 loading.
 * Allows picking a SAF folder for persistent local DragonKing/ backups, restoring existing saves,
 * or skipping to play immediately while configuring backup later in Settings -> Profile & Backup.
 */
@Composable
fun BackupStorageSetupScreen(
    playerUsername: String,
    playerId: String,
    backupState: BackupUiState,
    onCreateAutomatically: () -> Unit,
    onSelectFolder: () -> Unit,
    onContinueWithoutFolder: () -> Unit,
    onConfirmRestoreFolder: () -> Unit,
    onConfirmLinkFolderWithoutOverwrite: () -> Unit,
    onDismissFolderDecision: () -> Unit,
    onClearFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pendingFolderDecision = backupState.pendingFolderBackupDecision
    BackHandler(enabled = pendingFolderDecision != null || backupState.busy) {
        if (pendingFolderDecision != null && !backupState.busy) {
            onDismissFolderDecision()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("backup_storage_setup_screen")
    ) {
        AtmosphericEmberBackdrop(modifier = Modifier.fillMaxSize())

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 320.dp, max = 560.dp)
                    .fillMaxWidth(0.92f)
                    .heightIn(max = 420.dp)
                    .dragonGlassPanel(
                        cornerRadius = 0.dp,
                        topColor = UiGlassTop,
                        bottomColor = UiGlassBottom,
                        borderColor = UiBorderGold,
                        borderWidth = 1.dp
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PixelHudIcon(
                        kind = PixelHudIconKind.DRAGON_CREST,
                        tint = DragonGold,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.backup_setup_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 0.9.sp
                            ),
                            color = DragonGold
                        )
                        Text(
                            text = "${playerUsername.ifBlank { "DragonHero" }} • ID ${playerId.take(8).uppercase()}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontSize = 10.sp
                            ),
                            color = UiTextSecondary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(UiGlassInset, RectangleShape)
                        .border(0.8.dp, UiBorderGoldSoft, RectangleShape)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.backup_setup_body),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        ),
                        color = UiTextPrimary
                    )
                }

                backupState.errorMessage?.let { err ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(UiCrimsonLight.copy(alpha = 0.14f), RectangleShape)
                            .border(0.8.dp, UiCrimsonLight, RectangleShape)
                            .clickable(onClick = onClearFeedback)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("backup_setup_error_banner"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = UiCrimsonLight
                        )
                    }
                }

                backupState.statusMessage?.let { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(UiEmeraldLight.copy(alpha = 0.14f), RectangleShape)
                            .border(0.8.dp, UiEmeraldLight, RectangleShape)
                            .clickable(onClick = onClearFeedback)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("backup_setup_status_banner"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = UiEmeraldLight
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DragonGoldActionButton(
                        label = stringResource(R.string.backup_setup_create_auto),
                        onClick = { if (!backupState.busy) onCreateAutomatically() },
                        tag = "backup_setup_create_auto_button",
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    )
                    DragonTacticalButton(
                        label = stringResource(R.string.backup_setup_select_folder),
                        borderColor = UiBorderGoldSoft,
                        textColor = DragonGold,
                        onClick = { if (!backupState.busy) onSelectFolder() },
                        tag = "backup_setup_select_folder_button",
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    )
                }

                DragonTacticalButton(
                    label = stringResource(R.string.backup_setup_continue_without),
                    borderColor = UiBorderSubtle,
                    textColor = UiTextSecondary,
                    onClick = { if (!backupState.busy) onContinueWithoutFolder() },
                    tag = "backup_setup_skip_button",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                )
            }
        }

        if (pendingFolderDecision != null) {
            val preview = pendingFolderDecision.preview
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAD06080E))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (!backupState.busy) onDismissFolderDecision() }
                    )
                    .padding(20.dp)
                    .testTag("backup_folder_restore_dialog"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 290.dp, max = 440.dp)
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
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.backup_existing_found_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 0.8.sp
                        ),
                        color = DragonGold
                    )
                    Text(
                        text = stringResource(
                            R.string.backup_existing_found_body,
                            preview.username,
                            preview.accountLevel,
                            preview.coins,
                            preview.gems,
                            preview.unlockedStageCount
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        ),
                        color = UiTextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DragonTacticalButton(
                            label = stringResource(R.string.backup_link_keep_current),
                            onClick = { if (!backupState.busy) onConfirmLinkFolderWithoutOverwrite() },
                            tag = "backup_folder_link_keep_button",
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        )
                        DragonGoldActionButton(
                            label = stringResource(R.string.backup_restore_action),
                            onClick = { if (!backupState.busy) onConfirmRestoreFolder() },
                            tag = "backup_folder_restore_button",
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        )
                    }
                }
            }
        }
    }
}

