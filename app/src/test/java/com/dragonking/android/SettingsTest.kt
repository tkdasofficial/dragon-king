package com.dragonking.android

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputState
import com.dragonking.android.core.TileType
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.CustomHudLayout
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.HudElementId
import com.dragonking.android.settings.HudElementTransform
import com.dragonking.android.settings.JoystickMode
import com.dragonking.android.settings.JumpInputMode
import com.dragonking.android.settings.NotificationTypeId
import com.dragonking.android.settings.SettingsCategory
import com.dragonking.android.settings.SoundChannelId
import com.dragonking.android.settings.SoundChannelState
import com.dragonking.android.settings.SoundSettingsState
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.settings.VibrationEventId
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.ui.GameViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {

    @Test
    fun `settings categories follow exact order and default to controls`() {
        val vm = GameViewModel()
        assertEquals(
            listOf(
                SettingsCategory.CONTROLS,
                SettingsCategory.GRAPHICS,
                SettingsCategory.SOUND,
                SettingsCategory.VIBRATION,
                SettingsCategory.NOTIFICATIONS
            ),
            SettingsCategory.entries
        )
        assertEquals(SettingsCategory.CONTROLS, vm.activeSettingsCategory.value)
        assertFalse(vm.settingsOpen.value)

        vm.openSettings()
        assertTrue(vm.settingsOpen.value)
        assertEquals(SettingsCategory.CONTROLS, vm.activeSettingsCategory.value)

        vm.selectSettingsCategory(SettingsCategory.GRAPHICS)
        assertEquals(SettingsCategory.GRAPHICS, vm.activeSettingsCategory.value)
        vm.closeSettings()
        assertFalse(vm.settingsOpen.value)
    }

    @Test
    fun `controls settings, custom hud clamping, and reset controls work end to end`() {
        val vm = GameViewModel()

        vm.setControlMode(ControlMode.JOYSTICK)
        vm.setJoystickMode(JoystickMode.DYNAMIC)
        vm.setJumpInputMode(JumpInputMode.HOLD)
        vm.setViewDistance(ViewDistance.FAR)

        val customLayout = CustomHudLayout().updated(
            HudElementId.JUMP,
            HudElementTransform(offsetXFraction = -0.9f, offsetYFraction = 0.8f, scale = 2.5f, alpha = 0.05f)
        )
        vm.updateHudLayout(customLayout)

        val edited = vm.settings.value.controls
        assertEquals(ControlMode.JOYSTICK, edited.controlMode)
        assertEquals(JoystickMode.DYNAMIC, edited.joystickMode)
        assertEquals(JumpInputMode.HOLD, edited.jumpInputMode)
        assertEquals(ViewDistance.FAR, edited.viewDistance)
        assertEquals(ViewDistance.FAR, vm.renderer.viewDistance)

        val clampedJump = edited.hudLayout.jumpButton
        assertEquals(-0.45f, clampedJump.offsetXFraction, 0.0001f)
        assertEquals(0.25f, clampedJump.offsetYFraction, 0.0001f)
        assertEquals(1.45f, clampedJump.scale, 0.0001f)
        assertEquals(0.25f, clampedJump.alpha, 0.0001f)

        vm.resetControls()
        val reset = vm.settings.value.controls
        assertEquals(ControlMode.BUTTONS, reset.controlMode)
        assertEquals(JoystickMode.FIXED, reset.joystickMode)
        assertEquals(JumpInputMode.TAP, reset.jumpInputMode)
        assertEquals(ViewDistance.NORMAL, reset.viewDistance)
        assertEquals(CustomHudLayout(), reset.hudLayout)
        assertEquals(ViewDistance.NORMAL, vm.renderer.viewDistance)
    }

    @Test
    fun `graphics settings update renderer quality, fps cap, and shadows`() {
        val vm = GameViewModel()
        assertEquals(GraphicsQuality.HIGH, vm.settings.value.graphics.quality)
        assertEquals(TargetFps.FPS_60, vm.settings.value.graphics.targetFps)
        assertTrue(vm.settings.value.graphics.shadowsEnabled)

        vm.setGraphicsQuality(GraphicsQuality.LOW)
        vm.setTargetFps(TargetFps.FPS_30)
        vm.setShadowsEnabled(false)

        assertEquals(GraphicsQuality.LOW, vm.settings.value.graphics.quality)
        assertEquals(TargetFps.FPS_30, vm.settings.value.graphics.targetFps)
        assertFalse(vm.settings.value.graphics.shadowsEnabled)
        assertEquals(GraphicsQuality.LOW, vm.renderer.graphicsQuality)
        assertFalse(vm.renderer.shadowsEnabled)
    }

    @Test
    fun `sound settings compute effective gain and sync master toggle with viewmodel`() {
        val sound = SoundSettingsState(
            masterEnabled = true,
            masterVolume = 50,
            jumpSounds = SoundChannelState(enabled = true, volume = 80),
            uiSounds = SoundChannelState(enabled = false, volume = 100)
        )
        assertEquals(0.40f, sound.effectiveGain(SoundChannelId.JUMP_SOUNDS), 0.0001f)
        assertEquals(0f, sound.effectiveGain(SoundChannelId.UI_SOUNDS), 0.0001f)

        val muted = sound.copy(masterEnabled = false)
        assertEquals(0f, muted.effectiveGain(SoundChannelId.JUMP_SOUNDS), 0.0001f)

        val vm = GameViewModel()
        assertEquals(9, SoundChannelId.entries.size)
        vm.setMasterVolume(60)
        vm.setSoundChannelVolume(SoundChannelId.BACKGROUND_MUSIC, 50)
        vm.setSoundChannelEnabled(SoundChannelId.ENVIRONMENT_SOUNDS, false)
        assertEquals(0.30f, vm.settings.value.sound.effectiveGain(SoundChannelId.BACKGROUND_MUSIC), 0.0001f)
        assertEquals(0f, vm.settings.value.sound.effectiveGain(SoundChannelId.ENVIRONMENT_SOUNDS), 0.0001f)

        vm.toggleSound()
        assertFalse(vm.soundEnabled.value)
        assertFalse(vm.settings.value.sound.masterEnabled)
        vm.toggleSound()
        assertTrue(vm.soundEnabled.value)
        assertTrue(vm.settings.value.sound.masterEnabled)
    }

    @Test
    fun `vibration and notification toggles update cleanly across all items`() {
        val vm = GameViewModel()
        assertEquals(9, VibrationEventId.entries.size)
        assertEquals(5, NotificationTypeId.entries.size)

        vm.setVibrationIntensity(45)
        assertEquals(45, vm.settings.value.vibration.intensity)

        VibrationEventId.entries.forEach { ev ->
            vm.setVibrationEventEnabled(ev, false)
            assertFalse(vm.settings.value.vibration.isEventEnabled(ev))
            vm.setVibrationEventEnabled(ev, true)
            assertTrue(vm.settings.value.vibration.isEventEnabled(ev))
        }

        vm.setMasterVibrationEnabled(false)
        assertFalse(vm.settings.value.vibration.isEventEnabled(VibrationEventId.GAME_START))

        NotificationTypeId.entries.forEach { type ->
            vm.setNotificationTypeEnabled(type, false)
            assertFalse(vm.settings.value.notifications.rawToggle(type))
            vm.setNotificationTypeEnabled(type, true)
            assertTrue(vm.settings.value.notifications.rawToggle(type))
        }
        vm.setMasterNotificationsEnabled(false)
        assertFalse(vm.settings.value.notifications.masterEnabled)
    }

    @Test
    fun `hold to jump mode triggers mid-air double jump while holding button`() {
        val engine = GameEngine()
        for (r in 0..9) {
            for (c in 0..10) engine.grid[r][c] = TileType.EMPTY
        }
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue(engine.onGround)

        // Holding jump without a second press triggers initial jump and then double jump at descent
        repeat(45) {
            engine.stepFrame(
                rawDeltaSeconds = GameConstants.FIXED_DT,
                input = InputState(jumpHeld = true, jumpJustPressed = (it == 0)),
                virtualWidth = 340,
                virtualHeight = 192,
                holdToJump = true
            )
        }
        assertEquals(0, engine.jumpsRemaining)
        assertTrue("Double jump wing boost should fire under Hold mode", engine.doubleJumpWingBoostTimer > 0f)
    }

    @Test
    fun `view distance adjusts vertical camera framing cleanly`() {
        val engineClose = GameEngine()
        repeat(10) {
            engineClose.stepFrame(
                GameConstants.FIXED_DT,
                InputState(),
                virtualWidth = 280,
                virtualHeight = ViewDistance.CLOSE.virtualHeight
            )
        }
        assertTrue("Close view should pan cameraY > 0 around ground dragon", engineClose.cameraY > 0f)

        val engineNormal = GameEngine()
        repeat(10) {
            engineNormal.stepFrame(
                GameConstants.FIXED_DT,
                InputState(),
                virtualWidth = 340,
                virtualHeight = ViewDistance.NORMAL.virtualHeight
            )
        }
        assertEquals(0f, engineNormal.cameraY, 0.001f)
    }
}
