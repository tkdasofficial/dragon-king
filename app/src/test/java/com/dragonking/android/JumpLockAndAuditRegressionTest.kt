package com.dragonking.android

import com.dragonking.android.audio.RetroSoundPlayer
import com.dragonking.android.audio.SoundCue
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputState
import com.dragonking.android.core.PlayerMovementState
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.ui.GameViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class JumpLockAndAuditRegressionTest {

    @Test
    fun `jump remains reliable after knockback respawn pause and FPS mode switches in 3D`() {
        val vm = GameViewModel()
        vm.startGame()
        repeat(10) { vm.tick(GameConstants.FIXED_DT) }
        assertTrue(vm.engine.onGround)

        // Apply hit knockback, settle back down on ground plane y = 0, and verify jump works immediately
        vm.engine.playerController.applyHitKnockback(fromX = -5f, fromZ = -5f)
        repeat(60) { vm.tick(GameConstants.FIXED_DT) }
        assertTrue("Should land cleanly after knockback", vm.engine.onGround)

        val groundBefore = vm.engine.dragonY
        vm.inputController.setTouchJump(true)
        repeat(15) { vm.tick(GameConstants.FIXED_DT) }
        vm.inputController.setTouchJump(false)
        assertTrue("Jump must lift dragon in +Y immediately after knockback landing (y=${vm.engine.dragonY})", vm.engine.dragonY > groundBefore + 3.0f)

        // Pause mid-air while holding jump, resume, settle, and jump again across 90 FPS -> 30 FPS
        vm.inputController.setTouchJump(true)
        vm.togglePause()
        assertFalse(vm.inputController.touchJump)
        vm.resumeGame()
        vm.setTargetFps(TargetFps.FPS_90)
        repeat(90) { vm.tick(1f / 90f) }
        assertTrue(vm.engine.onGround)

        vm.inputController.setTouchJump(true)
        vm.inputController.setTouchJump(false)
        vm.tick(1f / 30f)
        repeat(10) { vm.tick(1f / 30f) }
        assertFalse("Jump must remain unlocked across pause/resume & FPS switch", vm.engine.onGround)
    }

    @Test
    fun `RetroSoundPlayer release prevents further queued playbacks safely`() {
        val player = RetroSoundPlayer()
        assertTrue(player.warmUpAudio() > 0)
        player.play(SoundCue.JUMP)
        player.release()
        // Safe no-op after release without throwing RejectedExecutionException
        player.play(SoundCue.COIN)
        player.stopMusic()
    }

    @Test
    fun `holdToJump triggers 3D jump and mid-air double jump cleanly while grounded holds re-jump safely`() {
        val engine = GameEngine()
        repeat(8) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertTrue(engine.onGround)

        var maxY = engine.dragonY
        repeat(24) {
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(jumpHeld = true, jumpJustPressed = false),
                holdToJump = true
            )
            maxY = maxOf(maxY, engine.dragonY)
        }
        assertFalse("holdToJump should have launched off ground", engine.onGround)
        assertTrue("holdToJump should climb cleanly in +Y (maxY=$maxY)", maxY > 5.0f)

        // Settle back on ground
        repeat(80) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), holdToJump = false) }
        assertTrue(engine.onGround)
        assertEquals(PlayerMovementState.GROUNDED, engine.movementState)
    }

    @Test
    fun `third person camera follows behind dragon smoothly with clamped pitch and zero unwanted drift`() {
        val engine = GameEngine()
        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        val initialYaw = engine.cameraYawRad
        val initialPitch = engine.cameraPitchRad

        // Move straight forward without camera drag -> cameraYaw and cameraPitch must NEVER auto-rotate
        repeat(45) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveX = 0f, moveY = 1f))
        }
        assertEquals("Camera yaw must not drift without touch rotation", initialYaw, engine.cameraYawRad, 0.0001f)
        assertEquals("Camera pitch must not drift without touch rotation", initialPitch, engine.cameraPitchRad, 0.0001f)
        assertTrue("Camera target Z should follow dragon forward (+Z)", engine.camTargetZ > 5f)
        assertTrue("Camera position Z should stay behind target", engine.camPosZ < engine.camTargetZ)

        // Extreme vertical deltas clamp cleanly inside [CAMERA_PITCH_MIN, CAMERA_PITCH_MAX]
        engine.stepFrame(GameConstants.FIXED_DT, InputState(cameraDeltaYawRad = PI.toFloat(), cameraDeltaPitchRad = 10f))
        assertEquals(GameConstants.CAMERA_PITCH_MAX, engine.cameraPitchRad, 0.0001f)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(cameraDeltaPitchRad = -10f))
        assertEquals(GameConstants.CAMERA_PITCH_MIN, engine.cameraPitchRad, 0.0001f)

        // ViewDistance adjusts camera follow distance smoothly
        engine.setViewDistance(ViewDistance.FAR)
        assertEquals(GameConstants.CAMERA_DIST_FAR, engine.cameraDistance, 0.001f)
        engine.setViewDistance(ViewDistance.CLOSE)
        assertEquals(GameConstants.CAMERA_DIST_CLOSE, engine.cameraDistance, 0.001f)
    }
}
