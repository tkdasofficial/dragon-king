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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.ControlsSettingsState
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.JoystickMode
import com.dragonking.android.settings.JumpInputMode
import com.dragonking.android.settings.NotificationSettingsState
import com.dragonking.android.settings.NotificationTypeId
import com.dragonking.android.settings.SettingsCategory
import com.dragonking.android.settings.SoundChannelId
import com.dragonking.android.settings.SoundSettingsState
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.settings.VibrationEventId
import com.dragonking.android.settings.VibrationSettingsState
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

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
    modifier: Modifier = Modifier
) {
    var showResetConfirm by remember { mutableStateOf(false) }

    BackHandler {
        if (showResetConfirm) {
            showResetConfirm = false
        } else {
            onClose()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xEB07090E))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("settings_window")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            val leftRailWidth = (maxWidth * 0.22f).coerceIn(136.dp, 194.dp)

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .border(width = 0.8.dp, color = SettingsRowBorder, shape = RectangleShape)
            ) {
                // Left Vertical Category Navigation Rail
                Column(
                    modifier = Modifier
                        .width(leftRailWidth)
                        .fillMaxHeight()
                        .background(SettingsRailBg)
                        .padding(top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    SettingsCategory.entries.forEach { category ->
                        SettingsCategoryTabButton(
                            category = category,
                            selected = category == activeCategory,
                            onClick = { onSelectCategory(category) }
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = "DRAGON KING",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp,
                                letterSpacing = 1.1.sp
                            ),
                            color = UiTextSecondary.copy(alpha = 0.55f)
                        )
                    }
                }

                // Vertical separator line
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(SettingsDividerHairline)
                )

                // Right Content Area
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(SettingsPaneBg)
                ) {
                    // Top header bar with upper-right "SETTINGS" title + Close (X) button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(start = 16.dp, end = 6.dp),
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
                                    .height(16.dp)
                                    .background(DragonGold)
                            )
                            Text(
                                text = activeCategory.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    letterSpacing = 1.0.sp
                                ),
                                color = DragonGold,
                                modifier = Modifier.testTag("settings_active_category_title")
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_title),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    letterSpacing = 1.2.sp
                                ),
                                color = UiTextPrimary
                            )
                            DragonCloseIconButton(
                                onClick = onClose,
                                visualSize = 30.dp,
                                iconSize = 12.dp,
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
                                onOpenHudEditor = onOpenHudEditor,
                                onRequestReset = { showResetConfirm = true }
                            )
                            SettingsCategory.GRAPHICS -> GraphicsSettingsPage(
                                state = settings.graphics,
                                onQualityChange = onGraphicsQualityChange,
                                onTargetFpsChange = onTargetFpsChange,
                                onShadowsChange = onShadowsEnabledChange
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
    }
}

@Composable
private fun ControlsSettingsPage(
    state: ControlsSettingsState,
    onControlModeChange: (ControlMode) -> Unit,
    onJoystickModeChange: (JoystickMode) -> Unit,
    onJumpInputModeChange: (JumpInputMode) -> Unit,
    onViewDistanceChange: (ViewDistance) -> Unit,
    onOpenHudEditor: () -> Unit,
    onRequestReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("settings_page_controls"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SettingsSectionHeader(stringResource(R.string.settings_controls_section_mode))

        SettingsRowContainer(
            label = stringResource(R.string.settings_controls_mode_label),
            description = stringResource(R.string.settings_controls_mode_desc),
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
            description = stringResource(R.string.settings_controls_joystick_desc),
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
            label = stringResource(R.string.settings_controls_jump_label),
            description = stringResource(R.string.settings_controls_jump_desc)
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
            label = stringResource(R.string.settings_controls_view_distance_label),
            description = stringResource(R.string.settings_controls_view_distance_desc)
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
            label = stringResource(R.string.settings_controls_custom_hud_label),
            description = stringResource(R.string.settings_controls_custom_hud_desc)
        ) {
            DragonGoldActionButton(
                label = stringResource(R.string.settings_controls_custom_hud_btn),
                icon = PixelHudIconKind.HUD_EDIT,
                iconSize = 15.dp,
                fontSize = 11.5.sp,
                letterSpacing = 0.6.sp,
                tag = "settings_custom_hud_button",
                onClick = onOpenHudEditor
            )
        }

        SettingsRowContainer(
            label = stringResource(R.string.settings_controls_reset_label),
            description = stringResource(R.string.settings_controls_reset_desc)
        ) {
            DragonTacticalButton(
                label = stringResource(R.string.settings_controls_reset_btn),
                icon = PixelHudIconKind.RESET,
                iconTint = UiCrimsonLight,
                borderColor = UiCrimsonLight.copy(alpha = 0.65f),
                fontSize = 11.5.sp,
                tag = "settings_reset_controls_button",
                onClick = onRequestReset
            )
        }
    }
}

@Composable
private fun GraphicsSettingsPage(
    state: GraphicsSettingsState,
    onQualityChange: (GraphicsQuality) -> Unit,
    onTargetFpsChange: (TargetFps) -> Unit,
    onShadowsChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("settings_page_graphics"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SettingsSectionHeader(stringResource(R.string.settings_graphics_section_preset))

        SettingsRowContainer(
            label = stringResource(R.string.settings_graphics_quality_label),
            description = stringResource(R.string.settings_graphics_quality_desc),
            featured = true
        ) {
            SettingsSegmentedControl(
                options = GraphicsQuality.entries,
                selected = state.quality,
                labelOf = { it.label },
                tagOf = { "gfx_quality_${it.name.lowercase()}" },
                onSelect = onQualityChange
            )
        }

        SettingsSectionHeader(stringResource(R.string.settings_graphics_section_performance))

        SettingsRowContainer(
            label = stringResource(R.string.settings_graphics_fps_label),
            description = stringResource(R.string.settings_graphics_fps_desc)
        ) {
            SettingsSegmentedControl(
                options = TargetFps.entries,
                selected = state.targetFps,
                labelOf = { it.label },
                tagOf = { "gfx_fps_${it.fps}" },
                onSelect = onTargetFpsChange
            )
        }

        SettingsRowContainer(
            label = stringResource(R.string.settings_graphics_shadows_label),
            description = stringResource(R.string.settings_graphics_shadows_desc)
        ) {
            SettingsOnOffSwitch(
                checked = state.shadowsEnabled,
                onCheckedChange = onShadowsChange,
                tagPrefix = "gfx_shadows"
            )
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
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("settings_page_sound"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SettingsSectionHeader(stringResource(R.string.settings_sound_section_master))

        SettingsRowContainer(
            label = stringResource(R.string.settings_sound_master_toggle_label),
            description = stringResource(R.string.settings_sound_master_toggle_desc),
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SettingsRowBg, RectangleShape)
                    .border(0.8.dp, SettingsRowBorder, RectangleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = chId.label,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        ),
                        color = if (state.masterEnabled) UiTextPrimary else UiTextSecondary
                    )
                    Text(
                        text = chId.description,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 9.8.sp
                        ),
                        color = UiTextSecondary.copy(alpha = 0.7f)
                    )
                }

                SettingsSliderControl(
                    value = chState.volume,
                    onValueChange = { onChannelVolumeChange(chId, it) },
                    tagPrefix = "${channelTag}_vol",
                    enabled = rowActive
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
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("settings_page_vibration"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SettingsSectionHeader(stringResource(R.string.settings_vibration_section_master))

        SettingsRowContainer(
            label = stringResource(R.string.settings_vibration_master_label),
            description = stringResource(R.string.settings_vibration_master_desc),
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
                description = eventId.description,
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
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("settings_page_notifications"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SettingsSectionHeader(stringResource(R.string.settings_notifications_section_master))

        SettingsRowContainer(
            label = stringResource(R.string.settings_notifications_master_label),
            description = stringResource(R.string.settings_notifications_master_desc),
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
                description = typeId.description,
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
