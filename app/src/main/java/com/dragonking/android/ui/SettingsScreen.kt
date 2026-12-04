package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dragonking.android.R
import com.dragonking.android.backup.BackupStorageStatus
import com.dragonking.android.backup.BackupUiState
import com.dragonking.android.graphics.CompatibilityEvaluation
import com.dragonking.android.graphics.CompatibilityStatus
import com.dragonking.android.graphics.DeviceCapabilityDetector
import com.dragonking.android.graphics.DeviceCapabilityProfile
import com.dragonking.android.graphics.DeviceTier
import com.dragonking.android.graphics.GraphicsCompatibilityMatrix
import com.dragonking.android.graphics.PerformanceTelemetrySnapshot
import com.dragonking.android.progression.LocalPlayerAccount
import com.dragonking.android.settings.AmbientOcclusionLevel
import com.dragonking.android.settings.AnisotropicFilteringLevel
import com.dragonking.android.settings.AntiAliasingMode
import com.dragonking.android.settings.BloomLevel
import com.dragonking.android.settings.ColorGradingLevel
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.ControlsSettingsState
import com.dragonking.android.settings.EffectQualityTier
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.JoystickMode
import com.dragonking.android.settings.JumpInputMode
import com.dragonking.android.settings.LightingTier
import com.dragonking.android.settings.NotificationSettingsState
import com.dragonking.android.settings.NotificationTypeId
import com.dragonking.android.settings.ParticleTier
import com.dragonking.android.settings.ReflectionQuality
import com.dragonking.android.settings.RenderViewDistance
import com.dragonking.android.settings.SettingsCategory
import com.dragonking.android.settings.ShadowTier
import com.dragonking.android.settings.SoundChannelId
import com.dragonking.android.settings.SoundSettingsState
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.settings.TextureQualityTier
import com.dragonking.android.settings.VibrationEventId
import com.dragonking.android.settings.VibrationSettingsState
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderMuted
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Suppress("UNUSED_PARAMETER")
@Composable
fun SettingsWindowOverlay(
    settings: GameSettings,
    activeCategory: SettingsCategory,
    onSelectCategory: (SettingsCategory) -> Unit,
    onClose: () -> Unit,
    onOpenHudEditor: () -> Unit,
    onControlModeChange: (ControlMode) -> Unit,
    onJoystickModeChange: (JoystickMode) -> Unit,
    onJumpInputModeChange: (JumpInputMode) -> Unit,
    onViewDistanceChange: (ViewDistance) -> Unit,
    onControlOpacityChange: (Float) -> Unit = {},
    onResetControls: () -> Unit,
    onGraphicsQualityChange: (GraphicsQuality) -> Unit,
    onTargetFpsChange: (TargetFps) -> Unit,
    onShadowsEnabledChange: (Boolean) -> Unit,
    onMasterSoundChange: (Boolean) -> Unit,
    onMasterVolumeChange: (Int) -> Unit,
    onSoundChannelToggle: (SoundChannelId, Boolean) -> Unit,
    onSoundChannelVolume: (SoundChannelId, Int) -> Unit,
    onMasterVibrationChange: (Boolean) -> Unit,
    onVibrationIntensityChange: (Int) -> Unit,
    onVibrationEventToggle: (VibrationEventId, Boolean) -> Unit,
    onMasterNotificationsChange: (Boolean) -> Unit,
    onNotificationTypeToggle: (NotificationTypeId, Boolean) -> Unit,
    deviceCapabilities: DeviceCapabilityProfile = DeviceCapabilityDetector.detect(null),
    performanceTelemetry: PerformanceTelemetrySnapshot = PerformanceTelemetrySnapshot(),
    benchmarkRunning: Boolean = false,
    benchmarkProgress: Float = 0f,
    onEvaluateCompatibility: (GraphicsSettingsState) -> CompatibilityEvaluation = {
        GraphicsCompatibilityMatrix.evaluate(it, deviceCapabilities)
    },
    onApplyGraphicsSettings: (GraphicsSettingsState) -> Boolean = { true },
    onResetGraphicsToDefault: () -> Unit = {},
    onApplyRecommendedGraphics: () -> Unit = {},
    onRunGraphicsBenchmark: () -> Unit = {},
    playerAccount: LocalPlayerAccount = LocalPlayerAccount(),
    backupState: BackupUiState = BackupUiState(),
    onSaveUsername: (String) -> Unit = {},
    onSelectBackupFolder: () -> Unit = {},
    onSyncBackupFolderNow: () -> Unit = {},
    onToggleAutoSyncFolder: (Boolean) -> Unit = {},
    onExportBackupZip: () -> Unit = {},
    onImportBackupZip: () -> Unit = {},
    onConfirmZipRestore: () -> Unit = {},
    onDismissZipRestore: () -> Unit = {},
    onConfirmFolderRestore: () -> Unit = {},
    onConfirmLinkFolderWithoutOverwrite: () -> Unit = {},
    onDismissFolderRestore: () -> Unit = {},
    onClearBackupFeedback: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showResetConfirm by remember { mutableStateOf(false) }
    var pendingWarningGraphics by remember { mutableStateOf<Pair<GraphicsSettingsState, CompatibilityEvaluation>?>(null) }

    BackHandler {
        when {
            backupState.pendingZipRestore != null -> onDismissZipRestore()
            backupState.pendingFolderBackupDecision != null -> onDismissFolderRestore()
            pendingWarningGraphics != null -> pendingWarningGraphics = null
            showResetConfirm -> showResetConfirm = false
            else -> onClose()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xEB07090E))
            .testTag("settings_window")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            val leftRailWidth = (maxWidth * 0.21f).coerceIn(124.dp, 162.dp)

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SettingsPaneBg)
            ) {
                // Left Vertical Category Rail
                Column(
                    modifier = Modifier
                        .width(leftRailWidth)
                        .fillMaxHeight()
                        .background(SettingsRailBg)
                        .padding(top = 44.dp, bottom = 8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SettingsCategory.entries.forEach { category ->
                            SettingsCategoryTabButton(
                                category = category,
                                selected = category == activeCategory,
                                onClick = { onSelectCategory(category) }
                            )
                        }
                    }
                }

                // Vertical Hairline Divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(SettingsDividerHairline)
                )

                // Right Content Pane
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(SettingsPaneBg)
                ) {
                    // Compact Top Header Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(start = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(14.dp)
                                    .background(DragonGold)
                            )
                            Text(
                                text = activeCategory.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    letterSpacing = 0.9.sp
                                ),
                                color = DragonGold,
                                modifier = Modifier.testTag("settings_active_category_title")
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SettingsCompactActionButton(
                                label = stringResource(R.string.settings_backup_header_btn),
                                primaryGold = activeCategory == SettingsCategory.BACKUP,
                                accentColor = DragonGold,
                                borderColor = UiBorderGold,
                                minWidth = 82.dp,
                                fontSize = 10.sp,
                                tag = "settings_backup_button",
                                onClick = {
                                    onClearBackupFeedback()
                                    onSelectCategory(SettingsCategory.BACKUP)
                                }
                            )
                            Text(
                                text = stringResource(R.string.settings_title),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    letterSpacing = 1.1.sp
                                ),
                                color = UiTextPrimary
                            )
                            DragonCloseIconButton(
                                onClick = onClose,
                                visualSize = 28.dp,
                                iconSize = 11.dp,
                                contentDesc = stringResource(R.string.settings_close),
                                tag = "settings_close_button"
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(SettingsDividerHairline)
                    )

                    AnimatedContent(
                        targetState = activeCategory,
                        transitionSpec = {
                            fadeIn(tween(120)) togetherWith fadeOut(tween(100))
                        },
                        label = "settings_category_content",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) { category ->
                        when (category) {
                            SettingsCategory.CONTROLS -> ControlsSettingsPage(
                                state = settings.controls,
                                onControlModeChange = onControlModeChange,
                                onJoystickModeChange = onJoystickModeChange,
                                onJumpInputModeChange = onJumpInputModeChange,
                                onViewDistanceChange = onViewDistanceChange,
                                onControlOpacityChange = onControlOpacityChange,
                                onOpenHudEditor = onOpenHudEditor,
                                onRequestReset = { showResetConfirm = true }
                            )
                            SettingsCategory.GRAPHICS -> GraphicsSettingsPage(
                                state = settings.graphics,
                                deviceCapabilities = deviceCapabilities,
                                benchmarkRunning = benchmarkRunning,
                                benchmarkProgress = benchmarkProgress,
                                onEvaluateCompatibility = onEvaluateCompatibility,
                                onApplyGraphics = { candidate, eval ->
                                    if (eval.requiresConfirmationWarning) {
                                        pendingWarningGraphics = candidate to eval
                                    } else {
                                        onApplyGraphicsSettings(candidate)
                                    }
                                },
                                onResetToDefault = onResetGraphicsToDefault,
                                onApplyRecommended = onApplyRecommendedGraphics,
                                onRunBenchmark = onRunGraphicsBenchmark,
                                onQuickQualityPreview = onGraphicsQualityChange,
                                onQuickFpsPreview = onTargetFpsChange,
                                onQuickShadowsPreview = onShadowsEnabledChange
                            )
                            SettingsCategory.SOUND -> SoundSettingsPage(
                                state = settings.sound,
                                onMasterToggle = onMasterSoundChange,
                                onMasterVolumeChange = onMasterVolumeChange,
                                onChannelToggle = onSoundChannelToggle,
                                onChannelVolumeChange = onSoundChannelVolume
                            )
                            SettingsCategory.VIBRATION -> VibrationSettingsPage(
                                state = settings.vibration,
                                onMasterToggle = onMasterVibrationChange,
                                onIntensityChange = onVibrationIntensityChange,
                                onEventToggle = onVibrationEventToggle
                            )
                            SettingsCategory.NOTIFICATIONS -> NotificationsSettingsPage(
                                state = settings.notifications,
                                onMasterToggle = onMasterNotificationsChange,
                                onTypeToggle = onNotificationTypeToggle
                            )
                            SettingsCategory.BACKUP -> ProfileBackupSettingsPage(
                                account = playerAccount,
                                backupState = backupState,
                                onSaveUsername = onSaveUsername,
                                onSelectFolder = onSelectBackupFolder,
                                onSyncNow = onSyncBackupFolderNow,
                                onToggleAutoSync = onToggleAutoSyncFolder,
                                onExportZip = onExportBackupZip,
                                onImportZip = onImportBackupZip,
                                onClearFeedback = onClearBackupFeedback
                            )
                        }
                    }
                }
            }
        }

        if (showResetConfirm) {
            SettingsConfirmationDialog(
                title = stringResource(R.string.settings_reset_dialog_title),
                body = stringResource(R.string.settings_reset_dialog_body),
                confirmLabel = stringResource(R.string.settings_confirm),
                cancelLabel = stringResource(R.string.settings_cancel),
                onConfirm = {
                    showResetConfirm = false
                    onResetControls()
                },
                onDismiss = { showResetConfirm = false },
                modifier = Modifier.fillMaxSize()
            )
        }

        pendingWarningGraphics?.let { (candidate, eval) ->
            GraphicsCompatibilityWarningDialog(
                evaluation = eval,
                onApplyAnyway = {
                    pendingWarningGraphics = null
                    onApplyGraphicsSettings(candidate)
                },
                onUseRecommended = {
                    pendingWarningGraphics = null
                    onApplyRecommendedGraphics()
                },
                onDismiss = { pendingWarningGraphics = null },
                modifier = Modifier.fillMaxSize()
            )
        }

        backupState.pendingZipRestore?.let { payload ->
            val preview = payload.preview
            BackupRestorePreviewDialog(
                title = stringResource(R.string.backup_zip_restore_title),
                body = stringResource(
                    R.string.backup_restore_preview_body,
                    preview.username,
                    preview.playerId,
                    preview.accountLevel,
                    preview.coins,
                    preview.gems,
                    preview.unlockedStageCount
                ),
                confirmLabel = stringResource(R.string.backup_restore_action),
                cancelLabel = stringResource(R.string.settings_cancel),
                dialogTag = "backup_restore_confirm_dialog",
                confirmTag = "backup_restore_confirm_button",
                cancelTag = "backup_restore_cancel_button",
                onConfirm = onConfirmZipRestore,
                onCancel = onDismissZipRestore
            )
        }

        backupState.pendingFolderBackupDecision?.let { payload ->
            val preview = payload.preview
            BackupRestorePreviewDialog(
                title = stringResource(R.string.backup_existing_found_title),
                body = stringResource(
                    R.string.backup_existing_found_body,
                    preview.username,
                    preview.accountLevel,
                    preview.coins,
                    preview.gems,
                    preview.unlockedStageCount
                ),
                confirmLabel = stringResource(R.string.backup_restore_action),
                cancelLabel = stringResource(R.string.backup_link_keep_current),
                dialogTag = "backup_folder_restore_dialog",
                confirmTag = "backup_folder_restore_button",
                cancelTag = "backup_folder_link_keep_button",
                onConfirm = onConfirmFolderRestore,
                onCancel = onConfirmLinkFolderWithoutOverwrite,
                onDismissRequest = onDismissFolderRestore
            )
        }
    }
}

@Composable
private fun ControlsSettingsPage(
    state: ControlsSettingsState,
    onControlModeChange: (ControlMode) -> Unit,
    onJoystickModeChange: (JoystickMode) -> Unit,
    onJumpInputModeChange: (JumpInputMode) -> Unit,
    onViewDistanceChange: (ViewDistance) -> Unit,
    onControlOpacityChange: (Float) -> Unit,
    onOpenHudEditor: () -> Unit,
    onRequestReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("settings_page_controls"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        SettingsSectionHeader(stringResource(R.string.settings_controls_section_mode))

        SettingsRowContainer(
            label = stringResource(R.string.settings_controls_mode_label),
            featured = true
        ) {
            SettingsSegmentedControl(
                options = ControlMode.entries,
                selected = state.controlMode,
                labelOf = { it.label },
                tagOf = { "ctrl_mode_${it.name.lowercase()}" },
                onSelect = onControlModeChange
            )
        }

        SettingsSectionHeader(stringResource(R.string.settings_controls_section_input))

        SettingsRowContainer(
            label = stringResource(R.string.settings_controls_joystick_label),
            enabled = state.controlMode == ControlMode.JOYSTICK
        ) {
            SettingsSegmentedControl(
                options = JoystickMode.entries,
                selected = state.joystickMode,
                labelOf = { it.label },
                tagOf = { "ctrl_joystick_${it.name.lowercase()}" },
                onSelect = onJoystickModeChange,
                enabled = state.controlMode == ControlMode.JOYSTICK
            )
        }

        SettingsRowContainer(
            label = stringResource(R.string.settings_controls_jump_label)
        ) {
            SettingsSegmentedControl(
                options = JumpInputMode.entries,
                selected = state.jumpInputMode,
                labelOf = { it.label },
                tagOf = { "ctrl_jump_${it.name.lowercase()}" },
                onSelect = onJumpInputModeChange
            )
        }

        SettingsSectionHeader(stringResource(R.string.settings_controls_section_hud))

        SettingsRowContainer(
            label = stringResource(R.string.settings_controls_view_distance_label)
        ) {
            SettingsSegmentedControl(
                options = ViewDistance.entries,
                selected = state.viewDistance,
                labelOf = { it.label },
                tagOf = { "ctrl_view_${it.name.lowercase()}" },
                onSelect = onViewDistanceChange
            )
        }

        SettingsRowContainer(
            label = stringResource(R.string.settings_controls_opacity_label)
        ) {
            SettingsSliderControl(
                value = (state.clampedOpacity * 100f).roundToInt(),
                minValue = 25,
                maxValue = 100,
                step = 5,
                valueSuffix = "%",
                onValueChange = { pct -> onControlOpacityChange(pct / 100f) },
                tagPrefix = "ctrl_opacity"
            )
        }

        SettingsRowContainer(
            label = stringResource(R.string.settings_controls_custom_hud_label)
        ) {
            SettingsCompactActionButton(
                label = stringResource(R.string.settings_controls_custom_hud_btn),
                primaryGold = true,
                minWidth = 104.dp,
                tag = "settings_custom_hud_button",
                onClick = onOpenHudEditor
            )
        }

        SettingsRowContainer(
            label = stringResource(R.string.settings_controls_reset_label)
        ) {
            SettingsCompactActionButton(
                label = stringResource(R.string.settings_controls_reset_btn),
                accentColor = UiCrimsonLight,
                borderColor = UiCrimsonLight.copy(alpha = 0.65f),
                minWidth = 104.dp,
                tag = "settings_reset_controls_button",
                onClick = onRequestReset
            )
        }
    }
}

@Composable
private fun GraphicsSettingsPage(
    state: GraphicsSettingsState,
    deviceCapabilities: DeviceCapabilityProfile,
    benchmarkRunning: Boolean,
    benchmarkProgress: Float,
    onEvaluateCompatibility: (GraphicsSettingsState) -> CompatibilityEvaluation,
    onApplyGraphics: (GraphicsSettingsState, CompatibilityEvaluation) -> Unit,
    onResetToDefault: () -> Unit,
    onApplyRecommended: () -> Unit,
    onRunBenchmark: () -> Unit,
    onQuickQualityPreview: (GraphicsQuality) -> Unit,
    onQuickFpsPreview: (TargetFps) -> Unit,
    onQuickShadowsPreview: (Boolean) -> Unit
) {
    var draft by remember { mutableStateOf(state) }
    var expectedPreviewState by remember { mutableStateOf<GraphicsSettingsState?>(null) }
    var advancedExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        if (state == expectedPreviewState) {
            expectedPreviewState = null
        } else {
            draft = state
            expectedPreviewState = null
        }
    }

    val draftCompat = remember(draft, deviceCapabilities) {
        onEvaluateCompatibility(draft)
    }
    val activeProfile = draft.quality.profile
    val hasPendingChanges = draft != state

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_page_graphics")
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // 1. Compact Single-Row Device Profile & Actions
            DevicePerformanceInfoRow(
                device = deviceCapabilities,
                benchmarkRunning = benchmarkRunning,
                benchmarkProgress = benchmarkProgress,
                onApplyRecommended = onApplyRecommended,
                onRunBenchmark = onRunBenchmark
            )

            // 2. Graphics Quality — All 7 Presets on ONE Single Line
            SettingsSectionHeader(stringResource(R.string.settings_graphics_section_preset))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SettingsRowFeaturedBg, RectangleShape)
                    .border(width = 1.dp, color = UiBorderGold, shape = RectangleShape)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_graphics_quality_label),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        ),
                        color = UiTextPrimary
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (draft.effectiveUseHdrPipeline) {
                            Box(
                                modifier = Modifier
                                    .background(Color(0x2EFF8F00), RectangleShape)
                                    .border(0.8.dp, DragonAmber, RectangleShape)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = if (deviceCapabilities.isPhysicalHdrDisplay) "HDR10" else "HDR",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = HudBodyFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.sp
                                    ),
                                    color = DragonGold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .background(SettingsSegmentTrackBg, RectangleShape)
                                .border(0.8.dp, UiBorderGold, RectangleShape)
                                .padding(horizontal = 7.dp, vertical = 1.dp)
                                .testTag("gfx_active_resolution_badge")
                        ) {
                            Text(
                                text = "${activeProfile.referenceWidth}×${activeProfile.referenceHeight}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp
                                ),
                                color = DragonGold
                            )
                        }
                    }
                }

                GraphicsPresetOneLineBar(
                    options = GraphicsQuality.entries,
                    selected = draft.quality,
                    onSelect = { preset ->
                        val nextDraft = draft.withPreset(preset)
                        draft = nextDraft
                        if (!onEvaluateCompatibility(nextDraft).requiresConfirmationWarning) {
                            expectedPreviewState = state.withPreset(preset)
                            onQuickQualityPreview(preset)
                        }
                    }
                )
            }

            // 3. Compact Warning Strip (only rendered when compatibility warning/caution applies)
            if (draftCompat.status != CompatibilityStatus.SUPPORTED) {
                CompatibilityStatusStrip(evaluation = draftCompat)
            }

            // 4. Display & Performance Toggles
            SettingsSectionHeader(stringResource(R.string.settings_graphics_section_performance))

            SettingsRowContainer(
                label = stringResource(R.string.settings_graphics_fps_label)
            ) {
                SettingsSegmentedControl(
                    options = TargetFps.entries,
                    selected = draft.targetFps,
                    labelOf = { it.label },
                    tagOf = { "gfx_fps_${it.fps}" },
                    onSelect = { fps ->
                        draft = draft.copy(targetFps = fps)
                        expectedPreviewState = state.copy(targetFps = fps)
                        onQuickFpsPreview(fps)
                    }
                )
            }

            SettingsRowContainer(
                label = stringResource(R.string.settings_graphics_shadows_label)
            ) {
                SettingsOnOffSwitch(
                    checked = draft.shadowsEnabled,
                    onCheckedChange = { enabled ->
                        draft = draft.withShadowsToggle(enabled)
                        expectedPreviewState = state.withShadowsToggle(enabled)
                        onQuickShadowsPreview(enabled)
                    },
                    tagPrefix = "gfx_shadows"
                )
            }

            SettingsRowContainer(
                label = stringResource(R.string.settings_graphics_dynres_label)
            ) {
                SettingsOnOffSwitch(
                    checked = draft.dynamicResolutionEnabled,
                    onCheckedChange = { enabled ->
                        draft = draft.copy(dynamicResolutionEnabled = enabled)
                    },
                    tagPrefix = "gfx_dynres"
                )
            }

            SettingsRowContainer(
                label = stringResource(R.string.settings_graphics_autofps_label)
            ) {
                SettingsOnOffSwitch(
                    checked = draft.autoFpsFallbackEnabled,
                    onCheckedChange = { enabled ->
                        draft = draft.copy(autoFpsFallbackEnabled = enabled)
                    },
                    tagPrefix = "gfx_autofps"
                )
            }

            SettingsRowContainer(
                label = stringResource(R.string.settings_graphics_overlay_label)
            ) {
                SettingsOnOffSwitch(
                    checked = draft.showPerformanceOverlay,
                    onCheckedChange = { enabled ->
                        draft = draft.copy(showPerformanceOverlay = enabled)
                    },
                    tagPrefix = "gfx_overlay"
                )
            }

            // 5. Collapsible Advanced Section
            SettingsRowContainer(
                label = stringResource(R.string.settings_graphics_section_advanced)
            ) {
                SettingsCompactActionButton(
                    label = stringResource(
                        if (advancedExpanded) R.string.settings_graphics_advanced_hide
                        else R.string.settings_graphics_advanced_show
                    ),
                    accentColor = DragonGold,
                    borderColor = UiBorderGold,
                    minWidth = 97.dp,
                    tag = "gfx_advanced_toggle",
                    onClick = { advancedExpanded = !advancedExpanded }
                )
            }

            if (advancedExpanded) {
                AdvancedGraphicsControlsBlock(
                    draft = draft,
                    onUpdate = { draft = it }
                )
            }
        }

        // Compact Sticky Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .background(SettingsRailBg)
                .border(width = 0.8.dp, color = SettingsDividerHairline, shape = RectangleShape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hasPendingChanges) {
                Text(
                    text = "Unsaved changes",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp
                    ),
                    color = DragonGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            SettingsCompactActionButton(
                label = stringResource(R.string.settings_graphics_reset_default),
                accentColor = UiCrimsonLight,
                borderColor = UiCrimsonLight.copy(alpha = 0.65f),
                minWidth = 92.dp,
                tag = "gfx_reset_button",
                onClick = onResetToDefault
            )

            SettingsCompactActionButton(
                label = stringResource(R.string.settings_graphics_apply),
                primaryGold = true,
                minWidth = 92.dp,
                tag = "gfx_apply_button",
                onClick = { onApplyGraphics(draft, draftCompat) }
            )
        }
    }
}

@Composable
private fun GraphicsPresetOneLineBar(
    options: List<GraphicsQuality>,
    selected: GraphicsQuality,
    onSelect: (GraphicsQuality) -> Unit
) {
    val visualHeight = 30.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .drawBehind {
                val vh = visualHeight.toPx()
                val top = (size.height - vh) * 0.5f
                drawRect(
                    color = SettingsSegmentTrackBg,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, vh)
                )
                drawRect(
                    color = SettingsSegmentBorder,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, vh),
                    style = Stroke(width = 1.dp.toPx())
                )
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, option ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(visualHeight)
                        .background(SettingsSegmentBorder)
                )
            }
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clickable { onSelect(option) }
                    .testTag("gfx_quality_${option.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(visualHeight)
                        .background(
                            color = if (isSelected) SettingsActiveIvory else Color.Transparent,
                            shape = RectangleShape
                        )
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.sp,
                            shadow = null
                        ),
                        color = if (isSelected) SettingsActiveInk else UiTextSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun DevicePerformanceInfoRow(
    device: DeviceCapabilityProfile,
    benchmarkRunning: Boolean,
    benchmarkProgress: Float,
    onApplyRecommended: () -> Unit,
    onRunBenchmark: () -> Unit
) {
    val tierColor = when (device.deviceTier) {
        DeviceTier.FLAGSHIP -> DragonGold
        DeviceTier.HIGH_END -> UiEmeraldLight
        DeviceTier.MID_RANGE -> Color(0xFF7FD4FF)
        DeviceTier.LOW_END -> DragonAmber
    }
    val bench = device.benchmarkResult
    val statusText = when {
        benchmarkRunning -> "Testing ${(benchmarkProgress * 100f).roundToInt()}%"
        bench != null -> "Score ${bench.score} • Rec: ${device.recommendedPreset.label}"
        else -> "Rec: ${device.recommendedPreset.label} • ${device.recommendedFps.label}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(SettingsRowBg, RectangleShape)
            .border(0.8.dp, SettingsRowBorder, RectangleShape)
            .padding(horizontal = 12.dp)
            .testTag("gfx_performance_info_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .background(tierColor.copy(alpha = 0.16f), RectangleShape)
                    .border(0.8.dp, tierColor, RectangleShape)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = device.deviceTier.label.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 0.4.sp
                    ),
                    color = tierColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = UiTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SettingsCompactActionButton(
                label = stringResource(R.string.settings_graphics_apply_recommended),
                accentColor = DragonGold,
                borderColor = UiBorderGold,
                minWidth = 92.dp,
                fontSize = 10.sp,
                tag = "gfx_recommended_button",
                onClick = onApplyRecommended
            )
            SettingsCompactActionButton(
                label = stringResource(
                    if (benchmarkRunning) R.string.settings_graphics_running_benchmark
                    else R.string.settings_graphics_run_benchmark
                ),
                accentColor = if (benchmarkRunning) DragonAmber else UiEmeraldLight,
                borderColor = if (benchmarkRunning) DragonAmber else UiBorderMuted,
                minWidth = 88.dp,
                fontSize = 10.sp,
                tag = "gfx_benchmark_button",
                onClick = onRunBenchmark
            )
        }
    }
}

@Composable
private fun CompatibilityStatusStrip(evaluation: CompatibilityEvaluation) {
    val accentColor = when (evaluation.status) {
        CompatibilityStatus.SUPPORTED -> UiEmeraldLight
        CompatibilityStatus.CAUTION_HIGH_END -> DragonAmber
        CompatibilityStatus.FLAGSHIP_BENCHMARK_REQUIRED,
        CompatibilityStatus.WARNING_REFRESH_RATE_LIMITED,
        CompatibilityStatus.WARNING_THERMAL_OR_MEMORY,
        CompatibilityStatus.WARNING_UNSTABLE -> UiCrimsonLight
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(accentColor.copy(alpha = 0.12f), RectangleShape)
            .border(0.8.dp, accentColor.copy(alpha = 0.72f), RectangleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag("gfx_compatibility_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .background(accentColor)
        )
        Text(
            text = "${evaluation.headline} — ${evaluation.detail}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp
            ),
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AdvancedGraphicsControlsBlock(
    draft: GraphicsSettingsState,
    onUpdate: (GraphicsSettingsState) -> Unit
) {
    val adv = draft.advanced
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gfx_advanced_section"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_texture),
            options = TextureQualityTier.entries,
            selected = adv.textureQuality,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_tex",
            onSelect = { onUpdate(draft.withAdvanced(adv.copy(textureQuality = it))) }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_shadow),
            options = ShadowTier.entries,
            selected = adv.shadowQuality,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_shadow",
            onSelect = { onUpdate(draft.withAdvanced(adv.copy(shadowQuality = it))) }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_aa),
            options = AntiAliasingMode.entries,
            selected = adv.antiAliasing,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_aa",
            onSelect = { onUpdate(draft.withAdvanced(adv.copy(antiAliasing = it))) }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_aniso),
            options = AnisotropicFilteringLevel.entries,
            selected = adv.anisotropicFiltering,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_aniso",
            onSelect = { onUpdate(draft.withAdvanced(adv.copy(anisotropicFiltering = it))) }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_ao),
            options = AmbientOcclusionLevel.entries,
            selected = adv.ambientOcclusion,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_ao",
            onSelect = { onUpdate(draft.withAdvanced(adv.copy(ambientOcclusion = it))) }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_lighting),
            options = LightingTier.entries,
            selected = adv.lightingQuality,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_light",
            onSelect = { onUpdate(draft.withAdvanced(adv.copy(lightingQuality = it))) }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_particles),
            options = ParticleTier.entries,
            selected = adv.particleQuality,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_particle",
            onSelect = { onUpdate(draft.withAdvanced(adv.copy(particleQuality = it))) }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_view_dist),
            options = RenderViewDistance.entries,
            selected = adv.viewDistance,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_view",
            onSelect = { onUpdate(draft.withAdvanced(adv.copy(viewDistance = it))) }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_reflection),
            options = ReflectionQuality.entries,
            selected = adv.reflectionQuality,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_refl",
            onSelect = { onUpdate(draft.withAdvanced(adv.copy(reflectionQuality = it))) }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_bloom),
            options = BloomLevel.entries,
            selected = adv.postProcessing.bloom,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_bloom",
            onSelect = {
                onUpdate(draft.withAdvanced(adv.copy(postProcessing = adv.postProcessing.copy(bloom = it))))
            }
        )
        SettingsRowContainer(label = stringResource(R.string.settings_gfx_adv_motion_blur)) {
            SettingsOnOffSwitch(
                checked = adv.postProcessing.motionBlur,
                onCheckedChange = {
                    onUpdate(draft.withAdvanced(adv.copy(postProcessing = adv.postProcessing.copy(motionBlur = it))))
                },
                tagPrefix = "gfx_adv_mblur"
            )
        }
        SettingsRowContainer(label = stringResource(R.string.settings_gfx_adv_dof)) {
            SettingsOnOffSwitch(
                checked = adv.postProcessing.depthOfField,
                onCheckedChange = {
                    onUpdate(draft.withAdvanced(adv.copy(postProcessing = adv.postProcessing.copy(depthOfField = it))))
                },
                tagPrefix = "gfx_adv_dof"
            )
        }
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_color_grading),
            options = ColorGradingLevel.entries,
            selected = adv.postProcessing.colorGrading,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_grade",
            onSelect = {
                onUpdate(draft.withAdvanced(adv.copy(postProcessing = adv.postProcessing.copy(colorGrading = it))))
            }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_fog),
            options = EffectQualityTier.entries,
            selected = adv.environmentalEffects.fogQuality,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_fog",
            onSelect = {
                onUpdate(draft.withAdvanced(adv.copy(environmentalEffects = adv.environmentalEffects.copy(fogQuality = it))))
            }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_atmospheric),
            options = EffectQualityTier.entries,
            selected = adv.environmentalEffects.atmosphericEffects,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_atmo",
            onSelect = {
                onUpdate(draft.withAdvanced(adv.copy(environmentalEffects = adv.environmentalEffects.copy(atmosphericEffects = it))))
            }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_weather),
            options = EffectQualityTier.entries,
            selected = adv.environmentalEffects.weatherEffects,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_weather",
            onSelect = {
                onUpdate(draft.withAdvanced(adv.copy(environmentalEffects = adv.environmentalEffects.copy(weatherEffects = it))))
            }
        )
        AdvancedSegmentedRow(
            label = stringResource(R.string.settings_gfx_adv_env_particles),
            options = EffectQualityTier.entries,
            selected = adv.environmentalEffects.environmentalParticles,
            labelOf = { it.label },
            tagPrefix = "gfx_adv_envpart",
            onSelect = {
                onUpdate(draft.withAdvanced(adv.copy(environmentalEffects = adv.environmentalEffects.copy(environmentalParticles = it))))
            }
        )
    }
}

@Composable
private fun <T> AdvancedSegmentedRow(
    label: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    tagPrefix: String,
    onSelect: (T) -> Unit
) {
    SettingsRowContainer(label = label) {
        SettingsSegmentedControl(
            options = options,
            selected = selected,
            labelOf = labelOf,
            tagOf = { "${tagPrefix}_${labelOf(it).lowercase(Locale.US)}" },
            onSelect = onSelect,
            minSegmentWidth = 48.dp
        )
    }
}

@Composable
private fun GraphicsCompatibilityWarningDialog(
    evaluation: CompatibilityEvaluation,
    onApplyAnyway: () -> Unit,
    onUseRecommended: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(Color(0xAD06080E))
            .padding(horizontal = 16.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 300.dp, max = 440.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiCrimsonLight,
                    borderWidth = 1.dp
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .testTag("gfx_compat_confirm_dialog"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.settings_graphics_compat_dialog_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 0.8.sp
                ),
                color = UiCrimsonLight
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(SettingsDividerHairline)
            )
            Text(
                text = evaluation.headline,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp
                ),
                color = DragonGold,
                textAlign = TextAlign.Center
            )
            Text(
                text = evaluation.detail,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 11.5.sp,
                    lineHeight = 15.5.sp
                ),
                color = UiTextSecondary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Recommended: ${evaluation.recommendedQuality.label} @ ${evaluation.recommendedFps.label}",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.5.sp
                ),
                color = UiEmeraldLight
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SettingsCompactActionButton(
                    label = stringResource(R.string.settings_cancel),
                    borderColor = UiBorderMuted,
                    minWidth = 72.dp,
                    fontSize = 10.sp,
                    tag = "gfx_compat_cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.9f)
                )
                SettingsCompactActionButton(
                    label = stringResource(R.string.settings_graphics_compat_use_recommended),
                    primaryGold = true,
                    minWidth = 96.dp,
                    fontSize = 10.sp,
                    tag = "gfx_compat_use_recommended",
                    onClick = onUseRecommended,
                    modifier = Modifier.weight(1.1f)
                )
                SettingsCompactActionButton(
                    label = stringResource(R.string.settings_graphics_compat_apply_anyway),
                    fillColor = Color(0xEB5B1B26),
                    borderColor = UiCrimsonLight,
                    accentColor = UiTextPrimary,
                    minWidth = 96.dp,
                    fontSize = 10.sp,
                    tag = "gfx_compat_apply_anyway",
                    onClick = onApplyAnyway,
                    modifier = Modifier.weight(1.1f)
                )
            }
        }
    }
}

@Composable
private fun SoundSettingsPage(
    state: SoundSettingsState,
    onMasterToggle: (Boolean) -> Unit,
    onMasterVolumeChange: (Int) -> Unit,
    onChannelToggle: (SoundChannelId, Boolean) -> Unit,
    onChannelVolumeChange: (SoundChannelId, Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("settings_page_sound"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        SettingsSectionHeader(stringResource(R.string.settings_sound_section_master))

        SettingsRowContainer(
            label = stringResource(R.string.settings_sound_master_toggle_label),
            featured = true
        ) {
            SettingsOnOffSwitch(
                checked = state.masterEnabled,
                onCheckedChange = onMasterToggle,
                tagPrefix = "snd_master"
            )
        }

        SettingsRowContainer(
            label = stringResource(R.string.settings_sound_master_vol_label),
            enabled = state.masterEnabled
        ) {
            SettingsSliderControl(
                value = state.masterVolume,
                onValueChange = onMasterVolumeChange,
                tagPrefix = "snd_master_vol",
                enabled = state.masterEnabled
            )
        }

        SettingsSectionHeader(stringResource(R.string.settings_sound_section_channels))

        SoundChannelId.entries.forEach { chId ->
            val chState = state.channel(chId)
            val channelTag = "snd_${chId.name.lowercase()}"
            val rowActive = state.masterEnabled && chState.enabled

            SettingsRowContainer(
                label = chId.label,
                enabled = state.masterEnabled
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsSliderControl(
                        value = chState.volume,
                        onValueChange = { onChannelVolumeChange(chId, it) },
                        tagPrefix = "${channelTag}_vol",
                        enabled = rowActive,
                        compactTrack = true
                    )

                    SettingsOnOffSwitch(
                        checked = chState.enabled,
                        onCheckedChange = { onChannelToggle(chId, it) },
                        tagPrefix = channelTag,
                        enabled = state.masterEnabled
                    )
                }
            }
        }
    }
}

@Composable
private fun VibrationSettingsPage(
    state: VibrationSettingsState,
    onMasterToggle: (Boolean) -> Unit,
    onIntensityChange: (Int) -> Unit,
    onEventToggle: (VibrationEventId, Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("settings_page_vibration"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        SettingsSectionHeader(stringResource(R.string.settings_vibration_section_master))

        SettingsRowContainer(
            label = stringResource(R.string.settings_vibration_master_label),
            featured = true
        ) {
            SettingsOnOffSwitch(
                checked = state.masterEnabled,
                onCheckedChange = onMasterToggle,
                tagPrefix = "vib_master"
            )
        }

        SettingsRowContainer(
            label = stringResource(R.string.settings_vibration_intensity_label),
            enabled = state.masterEnabled
        ) {
            SettingsSliderControl(
                value = state.intensity,
                onValueChange = onIntensityChange,
                tagPrefix = "vib_intensity",
                enabled = state.masterEnabled
            )
        }

        SettingsSectionHeader(stringResource(R.string.settings_vibration_section_events))

        VibrationEventId.entries.forEach { eventId ->
            SettingsRowContainer(
                label = eventId.label,
                enabled = state.masterEnabled
            ) {
                SettingsOnOffSwitch(
                    checked = state.rawToggle(eventId),
                    onCheckedChange = { onEventToggle(eventId, it) },
                    tagPrefix = "vib_${eventId.name.lowercase()}",
                    enabled = state.masterEnabled
                )
            }
        }
    }
}

@Composable
private fun NotificationsSettingsPage(
    state: NotificationSettingsState,
    onMasterToggle: (Boolean) -> Unit,
    onTypeToggle: (NotificationTypeId, Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("settings_page_notifications"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        SettingsSectionHeader(stringResource(R.string.settings_notifications_section_master))

        SettingsRowContainer(
            label = stringResource(R.string.settings_notifications_master_label),
            featured = true
        ) {
            SettingsOnOffSwitch(
                checked = state.masterEnabled,
                onCheckedChange = onMasterToggle,
                tagPrefix = "notif_master"
            )
        }

        SettingsSectionHeader(stringResource(R.string.settings_notifications_section_types))

        NotificationTypeId.entries.forEach { typeId ->
            SettingsRowContainer(
                label = typeId.label,
                enabled = state.masterEnabled
            ) {
                SettingsOnOffSwitch(
                    checked = state.rawToggle(typeId),
                    onCheckedChange = { onTypeToggle(typeId, it) },
                    tagPrefix = "notif_${typeId.name.lowercase()}",
                    enabled = state.masterEnabled
                )
            }
        }
    }
}

@Composable
private fun ProfileBackupSettingsPage(
    account: LocalPlayerAccount,
    backupState: BackupUiState,
    onSaveUsername: (String) -> Unit,
    onSelectFolder: () -> Unit,
    onSyncNow: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onExportZip: () -> Unit,
    onImportZip: () -> Unit,
    onClearFeedback: () -> Unit
) {
    var usernameInput by rememberSaveable(account.username) {
        mutableStateOf(account.username.ifBlank { "DragonHero" })
    }
    val prefs = backupState.preferences

    val statusText = when (prefs.storageStatus) {
        BackupStorageStatus.NOT_CONFIGURED -> stringResource(R.string.backup_status_not_configured)
        BackupStorageStatus.CONFIGURED -> stringResource(R.string.backup_status_configured)
        BackupStorageStatus.PERMISSION_REQUIRED -> stringResource(R.string.backup_status_permission_required)
    }
    val statusColor = when (prefs.storageStatus) {
        BackupStorageStatus.NOT_CONFIGURED -> DragonAmber
        BackupStorageStatus.CONFIGURED -> UiEmeraldLight
        BackupStorageStatus.PERMISSION_REQUIRED -> UiCrimsonLight
    }
    val lastBackupLabel = remember(prefs.lastBackupTimestampMillis) {
        if (prefs.lastBackupTimestampMillis <= 0L) {
            "Never"
        } else {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(prefs.lastBackupTimestampMillis))
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = UiTextPrimary,
        unfocusedTextColor = UiTextPrimary,
        focusedContainerColor = UiGlassInset,
        unfocusedContainerColor = UiGlassInset,
        focusedBorderColor = DragonGold,
        unfocusedBorderColor = SettingsSegmentBorder,
        focusedLabelColor = DragonGold,
        unfocusedLabelColor = UiTextSecondary
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("settings_page_backup"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        backupState.errorMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(UiCrimsonLight.copy(alpha = 0.14f), RectangleShape)
                    .border(0.8.dp, UiCrimsonLight, RectangleShape)
                    .clickable(onClick = onClearFeedback)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("settings_backup_error")
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = UiCrimsonLight
                )
            }
        }

        backupState.statusMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(UiEmeraldLight.copy(alpha = 0.14f), RectangleShape)
                    .border(0.8.dp, UiEmeraldLight, RectangleShape)
                    .clickable(onClick = onClearFeedback)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("settings_backup_status")
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = UiEmeraldLight
                )
            }
        }

        SettingsSectionHeader(stringResource(R.string.settings_profile_section))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SettingsRowFeaturedBg, RectangleShape)
                .border(1.dp, UiBorderGold, RectangleShape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = { usernameInput = it },
                    label = { Text(stringResource(R.string.settings_profile_username_label)) },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RectangleShape,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_username_input")
                )
                SettingsCompactActionButton(
                    label = stringResource(R.string.settings_save),
                    primaryGold = true,
                    minWidth = 84.dp,
                    tag = "profile_save_username_button",
                    onClick = { onSaveUsername(usernameInput) }
                )
            }
            Text(
                text = stringResource(R.string.guest_username_hint),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = UiTextSecondary
            )
        }

        ProfileBackupKeyValueRow(
            label = stringResource(R.string.settings_profile_uuid_label),
            value = account.playerId.ifBlank { "GENERATING..." },
            valueTag = "profile_uuid_value"
        )

        SettingsSectionHeader(stringResource(R.string.settings_backup_folder_section))

        ProfileBackupKeyValueRow(
            label = stringResource(R.string.backup_folder_status_label),
            value = statusText,
            valueTag = "backup_folder_status_value",
            valueColor = statusColor,
            highlight = prefs.storageStatus == BackupStorageStatus.PERMISSION_REQUIRED
        )

        ProfileBackupKeyValueRow(
            label = stringResource(R.string.backup_folder_location_label),
            value = prefs.treeDisplayName.ifBlank { stringResource(R.string.backup_folder_none_selected) },
            valueTag = "backup_folder_name_value"
        )

        ProfileBackupKeyValueRow(
            label = stringResource(R.string.backup_last_sync_label),
            value = lastBackupLabel,
            valueTag = "backup_last_timestamp_value"
        )

        SettingsRowContainer(
            label = stringResource(R.string.backup_auto_sync_label),
            description = stringResource(R.string.backup_auto_sync_desc)
        ) {
            SettingsOnOffSwitch(
                checked = prefs.autoSyncEnabled,
                onCheckedChange = onToggleAutoSync,
                tagPrefix = "backup_autosync"
            )
        }

        SettingsRowContainer(
            label = stringResource(R.string.backup_folder_actions_label),
            description = stringResource(R.string.backup_folder_actions_desc),
            featured = true
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsCompactActionButton(
                    label = stringResource(R.string.backup_change_folder_btn),
                    accentColor = DragonGold,
                    borderColor = UiBorderGold,
                    minWidth = 108.dp,
                    tag = "backup_change_folder_button",
                    onClick = { if (!backupState.busy) onSelectFolder() }
                )
                SettingsCompactActionButton(
                    label = if (backupState.busy) stringResource(R.string.backup_syncing_btn) else stringResource(R.string.backup_sync_now_btn),
                    primaryGold = prefs.storageStatus == BackupStorageStatus.CONFIGURED,
                    minWidth = 90.dp,
                    tag = "backup_sync_now_button",
                    onClick = { if (!backupState.busy) onSyncNow() }
                )
            }
        }

        SettingsSectionHeader(stringResource(R.string.settings_backup_zip_section))

        SettingsRowContainer(
            label = stringResource(R.string.backup_export_zip_label),
            description = stringResource(R.string.backup_export_zip_desc)
        ) {
            SettingsCompactActionButton(
                label = stringResource(R.string.backup_export_zip_btn),
                primaryGold = true,
                minWidth = 128.dp,
                tag = "backup_export_zip_button",
                onClick = { if (!backupState.busy) onExportZip() }
            )
        }

        SettingsRowContainer(
            label = stringResource(R.string.backup_import_zip_label),
            description = stringResource(R.string.backup_import_zip_desc)
        ) {
            SettingsCompactActionButton(
                label = stringResource(R.string.backup_import_zip_btn),
                accentColor = DragonGold,
                borderColor = UiBorderGold,
                minWidth = 128.dp,
                tag = "backup_import_zip_button",
                onClick = { if (!backupState.busy) onImportZip() }
            )
        }
    }
}

@Composable
private fun ProfileBackupKeyValueRow(
    label: String,
    value: String,
    valueTag: String,
    highlight: Boolean = false,
    valueColor: Color = UiTextPrimary
) {
    SettingsRowContainer(
        label = label,
        featured = highlight
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier
                .widthIn(max = 220.dp)
                .testTag(valueTag)
        )
    }
}

@Composable
private fun BackupRestorePreviewDialog(
    title: String,
    body: String,
    confirmLabel: String,
    cancelLabel: String,
    dialogTag: String,
    confirmTag: String,
    cancelTag: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onDismissRequest: () -> Unit = onCancel
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB305070D))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismissRequest
            )
            .padding(20.dp)
            .testTag(dialogTag),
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 0.8.sp
                ),
                color = DragonGold
            )
            Text(
                text = body,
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
                    label = cancelLabel,
                    onClick = onCancel,
                    tag = cancelTag,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                )
                DragonGoldActionButton(
                    label = confirmLabel,
                    onClick = onConfirm,
                    tag = confirmTag,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                )
            }
        }
    }
}

