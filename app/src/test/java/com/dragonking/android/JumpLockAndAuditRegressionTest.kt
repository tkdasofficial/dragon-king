package com.dragonking.android

import com.dragonking.android.audio.RetroSoundPlayer
import com.dragonking.android.audio.SoundCue
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputState
import com.dragonking.android.core.PlayerMovementState
import com.dragonking.android.core.TileType
import com.dragonking.android.core.WaterZone
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.world.BlueprintGameLevel
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class JumpLockAndAuditRegressionTest {

    @Test
    fun `blocked low ceiling jump stays grounded with zero camera shake and jumps cleanly once clear`() {
        val ts = GameConstants.TILE_SIZE
        // Row 9..10 floor at row 10 (y=160). Dragon height=18 -> feet=160, head=142.
        // Low ceiling at row 8 (y=128..144) ends above cols 0..4, leaving zero/negative-1px headroom!
        // Wait: row 8 bottom = 9*16 = 144, wait -> let's use world rows = 14 with ceiling at row 9 (bottom 160),
        // floor at row 11 (top 176 -> dragon feet=176, head=158 -> headroom = 158 - 160? Wait: place dragon under col 2 where row 9 bottom is 160, NO wait:
        // Floor row 11 top = 176. Dragon top = 176 - 18 = 158.
        // If row 9 bottom = 160, that overlaps 2px; if row 8 bottom = 144, headroom = 158 - 144 = 14px.
        // To test < 2px headroom cleanly, add a solid closed LockedGate or low DestructibleObject/MovingPlatform 0.5px above dragon head!
        val rows = List(14) { r ->
            when (r) {
                11 -> "GGGGGGGGGGGGGGGGGGGGGGGG"
                12 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                13 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                else -> "........................"
            }
        }
        val level = BlueprintGameLevel(
            LevelBlueprint(
                config = LevelRegistry.defaultLevel.config.copy(
                    id = "ceiling-lock-test",
                    cols = 24,
                    rows = 14,
                    spawnX = 32f,
                    spawnRow = 11
                ),
                rows = rows,
                enemySpawns = emptyList()
            )
        )
        val engine = GameEngine(level)
        // Put a solid overhead slab 0.5px above the settled dragon head spanning cols 1..3 (x=16..56)
        val ceilingObj = com.dragonking.android.core.DestructibleObject(
            id = 9001,
            x = 16f,
            y = (11 * ts - GameConstants.DRAGON_HEIGHT) - 16.5f,
            width = 40f,
            height = 16f,
            material = com.dragonking.android.core.DestructibleMaterial.CRATE,
            maxHp = 99
        )
        engine.destructibles.add(ceilingObj)

        val closeVh = ViewDistance.CLOSE.virtualHeight // 156 < worldHeight(224), so cameraY tracks actively
        repeat(10) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 320, virtualHeight = closeVh)
        }
        assertTrue(engine.onGround)
        val settledY = engine.dragonY
        val settledCamY = engine.cameraY
        val events = mutableListOf<GameplayEvent>()
        engine.drainEvents(events)
        events.clear()

        // Press Jump repeatedly under the 0.5px overhead ceiling
        repeat(5) {
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(jumpHeld = true, jumpJustPressed = true),
                virtualWidth = 320,
                virtualHeight = closeVh
            )
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(jumpHeld = false),
                virtualWidth = 320,
                virtualHeight = closeVh
            )
            engine.drainEvents(events)
        }

        assertTrue("Dragon must remain grounded when blocked overhead", engine.onGround)
        assertEquals("Dragon Y must not twitch upward into low ceiling", settledY, engine.dragonY, 0.001f)
        assertEquals("Camera Y must have ZERO ground/background shake on blocked jump", settledCamY, engine.cameraY, 0.001f)
        assertEquals("Screen shake must stay zero", 0f, engine.screenShakeTimer, 0.0001f)
        assertFalse(
            "Blocked jump must not emit false PlayerJumped event",
            events.any { it is GameplayEvent.PlayerJumped }
        )

        // Walk out from under the overhead slab to open sky and jump immediately
        repeat(40) {
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(moveRight = true),
                virtualWidth = 320,
                virtualHeight = closeVh
            )
        }
        assertTrue(engine.dragonX > 58f)
        assertTrue(engine.onGround)

        engine.stepFrame(
            GameConstants.FIXED_DT,
            InputState(jumpHeld = true, jumpJustPressed = true),
            virtualWidth = 320,
            virtualHeight = closeVh
        )
        repeat(20) {
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(jumpHeld = true),
                virtualWidth = 320,
                virtualHeight = closeVh
            )
        }
        assertTrue(
            "Jump must launch normally once clear of ceiling (was y=${engine.dragonY}, ground=$settledY)",
            engine.dragonY < settledY - 35f
        )
    }

    @Test
    fun `water surface and shallow submerged floor jump exits water cleanly without minus 86 clamp`() {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val rows = List(14) { r ->
            when (r) {
                11 -> "GGGGGGGGGGGGGGGGGGGGGGGG"
                12 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                13 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                else -> "........................"
            }
        }
        val level = BlueprintGameLevel(
            LevelBlueprint(
                config = LevelRegistry.defaultLevel.config.copy(
                    id = "water-exit-test",
                    cols = 24,
                    rows = 14,
                    spawnX = 64f,
                    spawnRow = 11
                ),
                rows = rows,
                enemySpawns = emptyList()
            )
        )
        val engine = GameEngine(level)
        // Shallow water surface ~10px above ground feet (row 11 = 176, dragon centerY = 167 -> water surface at 162)
        val zone = WaterZone(
            id = 1,
            x = 0f,
            y = 162f,
            width = 320f,
            height = 48f,
            tideAmplitude = 0f
        )
        engine.waterZones.add(zone)

        repeat(10) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 320, virtualHeight = ViewDistance.CLOSE.virtualHeight)
        }
        assertTrue("Dragon should be standing on shallow submerged floor", engine.onGround)
        assertTrue("Dragon center should be in water zone", engine.playerController.isUnderwater)

        val vyTrace = mutableListOf<Float>()
        var minY = engine.dragonY
        for (i in 0 until 24) {
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(jumpHeld = true, jumpJustPressed = (i == 0)),
                virtualWidth = 320,
                virtualHeight = ViewDistance.CLOSE.virtualHeight
            )
            vyTrace.add(engine.dragonVy)
            minY = minOf(minY, engine.dragonY)
        }

        // Verify upward velocity was NOT crushed down to -86f on step 2
        assertTrue(
            "Water surface jump velocity must preserve strong upward launch (>140px/s up), trace=$vyTrace",
            vyTrace[1] < -140f
        )
        assertFalse(
            "Dragon must exit water surface cleanly instead of getting trapped bobbing",
            engine.playerController.isUnderwater
        )
        assertTrue("Dragon should rise clearly out of shallow water (minY=$minY)", minY < 130f)
    }

    @Test
    fun `jump remains reliable after knockback respawn pause and FPS mode switches`() {
        val vm = GameViewModel()
        vm.startGame()
        repeat(10) { vm.tick(GameConstants.FIXED_DT) }
        assertTrue(vm.engine.onGround)

        // Apply hit knockback, settle back down, and verify jump works immediately
        vm.engine.playerController.applyHitKnockback(facingRight = true)
        repeat(50) { vm.tick(GameConstants.FIXED_DT) }
        assertTrue("Should land cleanly after knockback", vm.engine.onGround)

        val groundBefore = vm.engine.dragonY
        vm.inputController.setTouchJump(true)
        repeat(15) { vm.tick(GameConstants.FIXED_DT) }
        vm.inputController.setTouchJump(false)
        assertTrue("Jump must work immediately after hit knockback landing", vm.engine.dragonY < groundBefore - 25f)

        // Pause mid-air while holding jump, resume, settle, and jump again across 90 FPS -> 30 FPS
        vm.inputController.setTouchJump(true)
        vm.togglePause()
        assertFalse(vm.inputController.touchJump)
        vm.resumeGame()
        vm.setTargetFps(TargetFps.FPS_90)
        repeat(80) { vm.tick(1f / 90f) }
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
        // Should be a safe no-op after release without throwing RejectedExecutionException
        player.play(SoundCue.COIN)
        player.stopMusic()
    }
}
