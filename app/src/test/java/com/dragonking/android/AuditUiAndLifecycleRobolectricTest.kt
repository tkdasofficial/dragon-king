package com.dragonking.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.dragonking.android.core.GameEngine
import com.dragonking.android.graphics.DeviceCapabilityProfile
import com.dragonking.android.graphics.DeviceTier
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.ControlsSettingsState
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.JoystickMode
import com.dragonking.android.settings.SettingsCategory
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.ui.GameTouchControls
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.SettingsWindowOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditUiAndLifecycleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `overlapping multi-touch on jump button does not lock future jump presses while move and fire are held`() {
        var leftHeld = false
        var rightHeld = false
        val jumpEvents = mutableListOf<Boolean>()
        var fireHeld = false

        composeRule.setContent {
            GameTouchControls(
                onLeftChanged = { leftHeld = it },
                onRightChanged = { rightHeld = it },
                onJumpChanged = { jumpEvents.add(it) },
                onFireChanged = { fireHeld = it },
                controlsSettings = ControlsSettingsState(controlMode = ControlMode.BUTTONS),
                enabled = true
            )
        }

        // Hold Move Right via joystick and Fire while overlapping two fingers on Jump
        composeRule.onNodeWithTag("joystick_pad").performTouchInput {
            down(pointerId = 10, center)
            moveBy(pointerId = 10, Offset(44f, 0f))
        }
        composeRule.onNodeWithTag("fire_button").performTouchInput {
            down(pointerId = 11, center)
        }
        assertTrue(rightHeld)
        assertTrue(fireHeld)
        assertFalse(leftHeld)

        // First jump press + secondary overlapping pointer inside jump_button + lift both
        composeRule.onNodeWithTag("jump_button").performTouchInput {
            down(pointerId = 12, center)
            down(pointerId = 13, Offset(center.x + 6f, center.y))
            up(pointerId = 12)
            up(pointerId = 13)
        }
        assertEquals(listOf(true, false), jumpEvents)

        // Immediately tap jump_button again — must never be locked out
        composeRule.onNodeWithTag("jump_button").performTouchInput {
            down(pointerId = 14, center)
            up(pointerId = 14)
        }
        assertEquals(listOf(true, false, true, false), jumpEvents)
    }

    @Test
    fun `joystick secondary stray pointer and release never lock subsequent drags`() {
        var leftHeld = false
        var rightHeld = false

        composeRule.setContent {
            GameTouchControls(
                onLeftChanged = { leftHeld = it },
                onRightChanged = { rightHeld = it },
                onJumpChanged = {},
                onFireChanged = {},
                controlsSettings = ControlsSettingsState(
                    controlMode = ControlMode.JOYSTICK,
                    joystickMode = JoystickMode.FIXED
                ),
                enabled = true
            )
        }

        composeRule.onNodeWithTag("joystick_pad").performTouchInput {
            down(pointerId = 1, center)
            moveTo(pointerId = 1, Offset(center.x + 48f, center.y))
            // Stray second finger touches the joystick zone and lifts while primary lifts
            down(pointerId = 2, Offset(center.x - 10f, center.y))
            up(pointerId = 1)
            up(pointerId = 2)
        }
        assertFalse(rightHeld)

        composeRule.onNodeWithTag("joystick_pad").performTouchInput {
            down(pointerId = 3, center)
            moveTo(pointerId = 3, Offset(center.x - 48f, center.y))
        }
        assertTrue("Joystick must recover cleanly for subsequent left drag", leftHeld)
    }

    @Config(qualifiers = "w800dp-h480dp-land")
    @Test
    fun `SettingsScreen preserves unapplied graphics toggles across quick FPS preview and applies both`() {
        var settings by mutableStateOf(com.dragonking.android.settings.GameSettings())
        var appliedState: GraphicsSettingsState? = null

        val flagship90Hz = DeviceCapabilityProfile(
            deviceTier = DeviceTier.FLAGSHIP,
            currentRefreshRateHz = 90f,
            maxRefreshRateHz = 90f,
            supports90HzPlus = true,
            recommendedPreset = GraphicsQuality.HD,
            recommendedFps = TargetFps.FPS_90
        )

        composeRule.setContent {
            SettingsWindowOverlay(
                settings = settings,
                activeCategory = SettingsCategory.GRAPHICS,
                deviceCapabilities = flagship90Hz,
                onSelectCategory = {},
                onClose = {},
                onOpenHudEditor = {},
                onControlModeChange = {},
                onJoystickModeChange = {},
                onJumpInputModeChange = {},
                onViewDistanceChange = {},
                onResetControls = {},
                onGraphicsQualityChange = { q ->
                    settings = settings.copy(graphics = settings.graphics.withPreset(q))
                },
                onTargetFpsChange = { fps ->
                    settings = settings.copy(graphics = settings.graphics.copy(targetFps = fps))
                },
                onShadowsEnabledChange = { en ->
                    settings = settings.copy(graphics = settings.graphics.withShadowsToggle(en))
                },
                onMasterSoundChange = {},
                onMasterVolumeChange = {},
                onSoundChannelToggle = { _, _ -> },
                onSoundChannelVolume = { _, _ -> },
                onMasterVibrationChange = {},
                onVibrationIntensityChange = {},
                onVibrationEventToggle = { _, _ -> },
                onMasterNotificationsChange = {},
                onNotificationTypeToggle = { _, _ -> },
                onApplyGraphicsSettings = { candidate ->
                    appliedState = candidate
                    settings = settings.copy(graphics = candidate)
                    true
                }
            )
        }

        // Toggle dynamic resolution OFF in draft, then tap FPS 90 (which triggers quick preview callback)
        composeRule.onNodeWithTag("gfx_dynres_off").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Unsaved changes").assertExists()

        composeRule.onNodeWithTag("gfx_fps_90").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gfx_apply_button").performClick()
        composeRule.waitForIdle()

        val applied = appliedState
        assertTrue("Apply callback should fire (applied=$applied)", applied != null)
        assertEquals(TargetFps.FPS_90, applied!!.targetFps)
        assertFalse(
            "Dynamic resolution OFF toggle must NOT be wiped by quick FPS preview (applied=$applied)",
            applied.dynamicResolutionEnabled
        )
    }

    @Config(qualifiers = "w800dp-h480dp-land")
    @Test
    fun `SettingsScreen shows 60Hz compatibility dialog for 90 FPS and confirms via Apply Anyway`() {
        var settings by mutableStateOf(com.dragonking.android.settings.GameSettings())
        var appliedState: GraphicsSettingsState? = null
        val midRange60Hz = DeviceCapabilityProfile(
            deviceTier = DeviceTier.MID_RANGE,
            currentRefreshRateHz = 60f,
            maxRefreshRateHz = 60f,
            supports90HzPlus = false,
            recommendedPreset = GraphicsQuality.STANDARD,
            recommendedFps = TargetFps.FPS_60
        )

        composeRule.setContent {
            SettingsWindowOverlay(
                settings = settings,
                activeCategory = SettingsCategory.GRAPHICS,
                deviceCapabilities = midRange60Hz,
                onSelectCategory = {},
                onClose = {},
                onOpenHudEditor = {},
                onControlModeChange = {},
                onJoystickModeChange = {},
                onJumpInputModeChange = {},
                onViewDistanceChange = {},
                onResetControls = {},
                onGraphicsQualityChange = { q ->
                    settings = settings.copy(graphics = settings.graphics.withPreset(q))
                },
                onTargetFpsChange = { fps ->
                    settings = settings.copy(graphics = settings.graphics.copy(targetFps = fps))
                },
                onShadowsEnabledChange = {},
                onMasterSoundChange = {},
                onMasterVolumeChange = {},
                onSoundChannelToggle = { _, _ -> },
                onSoundChannelVolume = { _, _ -> },
                onMasterVibrationChange = {},
                onVibrationIntensityChange = {},
                onVibrationEventToggle = { _, _ -> },
                onMasterNotificationsChange = {},
                onNotificationTypeToggle = { _, _ -> },
                onApplyGraphicsSettings = { candidate ->
                    appliedState = candidate
                    settings = settings.copy(graphics = candidate)
                    true
                }
            )
        }

        composeRule.onNodeWithTag("gfx_dynres_off").performScrollTo().performClick()
        composeRule.onNodeWithTag("gfx_fps_90").performScrollTo().performClick()
        composeRule.onNodeWithTag("gfx_apply_button").performClick()
        composeRule.onNodeWithTag("gfx_compat_confirm_dialog").assertExists()
        composeRule.onNodeWithTag("gfx_compat_apply_anyway").performClick()

        val applied = appliedState
        assertTrue("Apply Anyway should confirm and commit 90 FPS settings", applied != null)
        assertEquals(TargetFps.FPS_90, applied!!.targetFps)
        assertFalse(applied.dynamicResolutionEnabled)
    }

    @Test
    fun `PixelRenderer honors Controls ViewDistance CLOSE even under ULTRA_HDR preset`() {
        val engine = GameEngine()
        val renderer = PixelRenderer()
        renderer.graphicsSettings = GraphicsSettingsState().withPreset(GraphicsQuality.ULTRA_HDR)
        renderer.viewDistance = ViewDistance.CLOSE

        val bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        renderer.render(engine, Canvas(bitmap), 640, 360)
        assertEquals(ViewDistance.CLOSE.virtualHeight, renderer.virtualHeight)

        renderer.viewDistance = ViewDistance.FAR
        renderer.render(engine, Canvas(bitmap), 640, 360)
        assertEquals(ViewDistance.FAR.virtualHeight, renderer.virtualHeight)
        bitmap.recycle()
    }

    @Test
    fun `GameViewModel onWindowFocusLost clears held touch and keyboard inputs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = GameViewModel(context)
        vm.inputController.setTouchLeft(true)
        vm.inputController.setTouchJump(true)
        vm.inputController.setKeyRight(true)
        vm.inputController.setKeyFire(true)

        vm.onWindowFocusLost()
        val frame = vm.inputController.consumeFrameInput()
        assertFalse(frame.moveLeft)
        assertFalse(frame.moveRight)
        assertFalse(frame.jumpHeld)
        assertFalse(frame.fireHeld)
        vm.release()
    }
}
