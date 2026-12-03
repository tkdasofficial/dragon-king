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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.dragonking.android.backend.AuthMetaInfo
import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.CloudSyncStatus
import com.dragonking.android.backend.EmailMasker
import com.dragonking.android.backend.SupportTicketViewModel
import com.dragonking.android.graphics.CompatibilityEvaluation
import com.dragonking.android.graphics.CompatibilityStatus
import com.dragonking.android.graphics.DeviceCapabilityDetector
import com.dragonking.android.graphics.DeviceCapabilityProfile
import com.dragonking.android.graphics.DeviceTier
import com.dragonking.android.graphics.GraphicsCompatibilityMatrix
import com.dragonking.android.graphics.PerformanceTelemetrySnapshot
import com.dragonking.android.progression.AuthProvider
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
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary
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
    authSession: AuthSessionState = AuthSessionState(),
    authMetaInfo: AuthMetaInfo = AuthMetaInfo(),
    cloudSyncStatus: CloudSyncStatus = CloudSyncStatus(),
    authBusy: Boolean = false,
    authErrorMessage: String? = null,
    authStatusMessage: String? = null,
    supportTickets: List<SupportTicketViewModel> = emptyList(),
    onManualCloudSync: () -> Unit = {},
    onOpenHeavenOtpUpgrade: () -> Unit = {},
    onLinkGuestWithGoogle: () -> Unit = {},
    onSubmitSupportTicket: (String, String, String) -> Unit = { _, _, _ -> },
    onSwitchOrSignOut: () -> Unit = {},
    onClearAuthFeedback: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showResetConfirm by remember { mutableStateOf(false) }
    var pendingWarningGraphics by remember { mutableStateOf<Pair<GraphicsSettingsState, CompatibilityEvaluation>?>(null) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    BackHandler {
        when {
            showLogoutConfirm -> showLogoutConfirm = false
            showSupportDialog -> showSupportDialog = false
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
            val leftRailWidth = (maxWidth * 0.19f).coerceIn(118.dp, 150.dp)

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

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(SettingsDividerHairline)
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    SettingsRailLogoutButton(
                        onClick = { showLogoutConfirm = true }
                    )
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
                                label = "ACCOUNT",
                                primaryGold = activeCategory == SettingsCategory.ACCOUNT,
                                accentColor = DragonGold,
                                borderColor = UiBorderGold,
                                minWidth = 82.dp,
                                fontSize = 10.sp,
                                tag = "settings_account_button",
                                onClick = {
                                    onClearAuthFeedback()
                                    onSelectCategory(SettingsCategory.ACCOUNT)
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
                            SettingsCategory.ACCOUNT -> AccountSettingsPage(
                                account = playerAccount,
                                session = authSession,
                                authMeta = authMetaInfo,
                                syncStatus = cloudSyncStatus,
                                busy = authBusy,
                                errorMessage = authErrorMessage,
                                statusMessage = authStatusMessage,
                                onOpenHeavenOtpUpgrade = onOpenHeavenOtpUpgrade,
                                onLinkGuestWithGoogle = onLinkGuestWithGoogle,
                                onManualSync = onManualCloudSync,
                                onOpenSupport = {
                                    onClearAuthFeedback()
                                    showSupportDialog = true
                                },
                                onRequestLogout = { showLogoutConfirm = true }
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

        if (showLogoutConfirm) {
            LogoutConfirmationDialog(
                onConfirm = {
                    showLogoutConfirm = false
                    onSwitchOrSignOut()
                },
                onDismiss = { showLogoutConfirm = false }
            )
        }

        if (showSupportDialog) {
            SupportTicketFormDialog(
                tickets = supportTickets,
                busy = authBusy,
                errorMessage = authErrorMessage,
                statusMessage = authStatusMessage,
                onSubmitTicket = onSubmitSupportTicket,
                onDismiss = {
                    onClearAuthFeedback()
                    showSupportDialog = false
                }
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
private fun AccountSettingsPage(
    account: LocalPlayerAccount,
    session: AuthSessionState,
    authMeta: AuthMetaInfo,
    syncStatus: CloudSyncStatus,
    busy: Boolean,
    errorMessage: String?,
    statusMessage: String?,
    onOpenHeavenOtpUpgrade: () -> Unit,
    onLinkGuestWithGoogle: () -> Unit,
    onManualSync: () -> Unit,
    onOpenSupport: () -> Unit,
    onRequestLogout: () -> Unit
) {
    var showAdvanced by remember { mutableStateOf(false) }

    val accountTypeLabel = when (account.authProvider) {
        AuthProvider.EMAIL -> "HEAVEN"
        AuthProvider.GOOGLE -> "Google"
        AuthProvider.GUEST -> "Guest"
        AuthProvider.NONE -> "Unassigned"
    }
    val linkedMethodsLabel = remember(authMeta.providers, account.authProvider) {
        val mapped = authMeta.providers.mapNotNull { raw ->
            when (raw.trim().lowercase()) {
                "heaven", "email" -> "HEAVEN"
                "google" -> "Google"
                "guest", "anonymous" -> "Guest"
                "" -> null
                else -> raw.trim().replaceFirstChar { ch -> ch.uppercase() }
            }
        }.distinct()
        if (mapped.isNotEmpty()) mapped.joinToString(", ") else accountTypeLabel
    }
    val resolvedMaskedEmail = remember(authMeta.maskedEmail, account.maskedEmail, session.maskedEmail, session.email) {
        val raw = authMeta.maskedEmail.ifBlank {
            account.maskedEmail.ifBlank { session.resolveMaskedEmail() }
        }
        when {
            raw.isBlank() -> "Not linked"
            "***" in raw -> raw
            else -> EmailMasker.mask(raw).ifBlank { "Not linked" }
        }
    }
    val createdDateLabel = remember(authMeta.createdAtIso, account.createdAtIso) {
        val iso = authMeta.createdAtIso.ifBlank { account.createdAtIso }
        if (iso.length >= 10) iso.take(10) else "Active"
    }
    val accountStatusLabel = authMeta.accountStatus.ifBlank {
        if (session.isSignedIn) "Online" else "Pending"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_page_account")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            errorMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(UiCrimsonLight.copy(alpha = 0.14f), RectangleShape)
                        .border(0.8.dp, UiCrimsonLight, RectangleShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("settings_account_error")
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = UiCrimsonLight
                    )
                }
            }
            statusMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(UiEmeraldLight.copy(alpha = 0.14f), RectangleShape)
                        .border(0.8.dp, UiEmeraldLight, RectangleShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("settings_account_status")
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = UiEmeraldLight
                    )
                }
            }

            SettingsSectionHeader(stringResource(R.string.settings_account_section_overview))

            AccountKeyValueRow(
                label = "Username",
                value = account.username.ifBlank { "DragonHero" },
                valueTag = "account_value_username",
                highlight = true
            )
            AccountKeyValueRow(
                label = "Player ID",
                value = account.playerId.ifBlank { "PENDING" },
                valueTag = "account_value_player_id"
            )
            AccountKeyValueRow(
                label = "Account Type",
                value = accountTypeLabel,
                valueTag = "account_value_type"
            )
            AccountKeyValueRow(
                label = "Linked Methods",
                value = linkedMethodsLabel,
                valueTag = "account_value_linked_methods"
            )
            AccountKeyValueRow(
                label = "Email",
                value = resolvedMaskedEmail,
                valueTag = "account_value_masked_email"
            )
            AccountKeyValueRow(
                label = "Created",
                value = createdDateLabel,
                valueTag = "account_value_created_date"
            )
            AccountKeyValueRow(
                label = "Status",
                value = accountStatusLabel,
                valueTag = "account_value_status",
                valueColor = UiEmeraldLight
            )

            SettingsSectionHeader(stringResource(R.string.settings_account_section_security))

            if (account.authProvider == AuthProvider.GUEST) {
                SettingsRowContainer(
                    label = "HEAVEN Email (OTP)",
                    description = "Upgrade Guest with 8-digit verification",
                    featured = true
                ) {
                    SettingsCompactActionButton(
                        label = if (busy) "BUSY" else "LINK EMAIL",
                        primaryGold = true,
                        minWidth = 96.dp,
                        tag = "account_link_heaven_otp_button",
                        onClick = { if (!busy) onOpenHeavenOtpUpgrade() }
                    )
                }
                SettingsRowContainer(
                    label = "Google Account",
                    description = "Link Google without losing Guest progress",
                    featured = true
                ) {
                    SettingsCompactActionButton(
                        label = if (busy) "BUSY" else "LINK GOOGLE",
                        accentColor = DragonGold,
                        borderColor = UiBorderGold,
                        minWidth = 96.dp,
                        tag = "account_link_google_button",
                        onClick = { if (!busy) onLinkGuestWithGoogle() }
                    )
                }
            }

            SettingsRowContainer(
                label = "Cloud Sync",
                description = "${syncStatus.lastSyncMessage} (${syncStatus.pendingQueueCount} pending)"
            ) {
                SettingsCompactActionButton(
                    label = if (syncStatus.isSyncing) "SYNCING" else "SYNC NOW",
                    minWidth = 90.dp,
                    tag = "account_sync_now_button",
                    onClick = onManualSync
                )
            }

            SettingsRowContainer(
                label = "Player Support",
                description = "Tickets & account assistance"
            ) {
                SettingsCompactActionButton(
                    label = "SUPPORT",
                    minWidth = 90.dp,
                    tag = "account_open_support_button",
                    onClick = onOpenSupport
                )
            }

            SettingsRowContainer(
                label = "Session",
                description = "Sign out of this Dragon King account"
            ) {
                SettingsCompactActionButton(
                    label = "LOGOUT",
                    accentColor = UiCrimsonLight,
                    borderColor = UiCrimsonLight.copy(alpha = 0.75f),
                    fillColor = Color(0xFF281219),
                    minWidth = 90.dp,
                    tag = "account_sign_out_button",
                    onClick = onRequestLogout
                )
            }

            SettingsSectionHeader(stringResource(R.string.settings_account_section_advanced))

            SettingsRowContainer(
                label = "Technical Details",
                description = if (showAdvanced) "Tap to collapse" else "Safe session metadata (no tokens)"
            ) {
                SettingsCompactActionButton(
                    label = if (showAdvanced) "HIDE" else "VIEW",
                    minWidth = 76.dp,
                    tag = "settings_account_advanced_toggle",
                    onClick = { showAdvanced = !showAdvanced }
                )
            }

            if (showAdvanced) {
                val safeLastSignIn = remember(authMeta.lastSignInAtIso, account.lastLoginAtIso) {
                    val iso = authMeta.lastSignInAtIso.ifBlank { account.lastLoginAtIso }
                    if (iso.length >= 16) iso.take(16).replace("T", " ") else if (iso.isBlank()) "Current session" else iso
                }
                val safeProviders = linkedMethodsLabel
                val maskedUidRef = remember(session.userId, account.playerId) {
                    val uid = session.userId.ifBlank { account.playerId }
                    if (uid.length > 8) "${uid.take(4)}...${uid.takeLast(4)}" else uid.ifBlank { "N/A" }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SettingsRowBg, RectangleShape)
                        .border(0.8.dp, SettingsRowBorder, RectangleShape)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("account_advanced_panel"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AdvancedAccountLine("Account Ref", maskedUidRef)
                    AdvancedAccountLine("Auth Providers", safeProviders)
                    AdvancedAccountLine("Email Verified", if (authMeta.emailVerified) "Yes" else "No")
                    AdvancedAccountLine("Last Sign-In", safeLastSignIn)
                    AdvancedAccountLine("Cloud Queue", "${syncStatus.pendingQueueCount} pending")
                }
            }
        }
    }
}

@Composable
private fun AccountKeyValueRow(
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
                fontSize = 11.5.sp
            ),
            color = if (highlight) DragonGold else valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier
                .widthIn(max = 200.dp)
                .testTag(valueTag)
        )
    }
}

@Composable
private fun AdvancedAccountLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontSize = 10.sp
            ),
            color = UiTextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp
            ),
            color = UiTextPrimary
        )
    }
}
