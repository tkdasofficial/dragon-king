package com.dragonking.android

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputController
import com.dragonking.android.core.InputState
import com.dragonking.android.core.PlayerMovementState
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAiState
import com.dragonking.android.entities.enemies.basicenemy.SwordSocket
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.world.LevelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CoreGameplayStabilizationTest {

    @Test
    fun `jump height is deterministic across tap lengths and 30 60 90 FPS in 3D`() {
        fun measureJumpPeak(fps: Int, quickTap: Boolean): Float {
            val dt = 1f / fps.toFloat()
            val engine = GameEngine()
            val settleSteps = (0.25f * fps).toInt().coerceAtLeast(5)
            repeat(settleSteps) { engine.stepFrame(dt, InputState()) }
            assertTrue("Should settle on ground at $fps FPS", engine.onGround)
            val groundY = engine.dragonY

            var maxY = groundY
            val totalSteps = (1.0f * fps).toInt()
            for (i in 0 until totalSteps) {
                val input = if (quickTap) {
                    InputState(
                        jumpHeld = (i == 0),
                        jumpJustPressed = (i == 0),
                        jumpJustReleased = (i == 1)
                    )
                } else {
                    InputState(
                        jumpHeld = true,
                        jumpJustPressed = (i == 0)
                    )
                }
                engine.stepFrame(dt, input)
                if (engine.dragonY > maxY) maxY = engine.dragonY
            }
            return maxY - groundY
        }

        val quick60 = measureJumpPeak(fps = 60, quickTap = true)
        val hold60 = measureJumpPeak(fps = 60, quickTap = false)
        val quick30 = measureJumpPeak(fps = 30, quickTap = true)
        val quick90 = measureJumpPeak(fps = 90, quickTap = true)
        val hold90 = measureJumpPeak(fps = 90, quickTap = false)

        assertTrue("Quick tap at 60 FPS should reach calibrated 3D height ~8.4u (was $quick60)", quick60 in 7.8f..9.2f)
        assertEquals("Quick tap and full hold jump heights must match cleanly", hold60, quick60, 0.2f)
        assertEquals("30 FPS jump height must match 60 FPS", hold60, quick30, 0.6f)
        assertEquals("90 FPS quick tap jump height must match 60 FPS", hold60, quick90, 0.6f)
        assertEquals("90 FPS hold jump height must match 60 FPS", hold60, hold90, 0.6f)
    }

    @Test
    fun `first jump and sub-frame quick taps register reliably at 30 FPS and 90 FPS via InputController`() {
        // 1) 30 FPS: press and release inside one render interval before tick()
        val vm30 = GameViewModel()
        vm30.startGame()
        repeat(8) { vm30.tick(1f / 30f) }
        assertTrue(vm30.engine.onGround)

        vm30.inputController.setTouchJump(true)
        vm30.inputController.setTouchJump(false)
        vm30.tick(1f / 30f)
        assertFalse("30 FPS quick tap between ticks must still launch jump", vm30.engine.onGround)
        assertEquals(1, vm30.engine.jumpsRemaining)

        // 2) 90 FPS: press on frame 0, release on frame 1 (11.1ms)
        val vm90 = GameViewModel()
        vm90.startGame()
        repeat(24) { vm90.tick(1f / 90f) }
        val groundY = vm90.engine.dragonY

        vm90.inputController.setTouchJump(true)
        vm90.tick(1f / 90f)
        vm90.inputController.setTouchJump(false)
        vm90.tick(1f / 90f)
        var maxY = vm90.engine.dragonY
        repeat(75) {
            vm90.tick(1f / 90f)
            if (vm90.engine.dragonY > maxY) maxY = vm90.engine.dragonY
        }
        val height90 = maxY - groundY
        assertTrue("90 FPS sub-frame tap-release must still reach calibrated height (was $height90)", height90 in 7.6f..9.2f)

        // 3) Holding jump in TAP mode must NOT cause repeated auto-jumps upon landing
        val holdSingleEngine = GameEngine()
        repeat(8) { holdSingleEngine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        holdSingleEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true))
        repeat(120) {
            holdSingleEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true))
        }
        assertTrue("Holding jump in TAP mode must settle back on ground without auto-rejumping", holdSingleEngine.onGround)
        assertEquals(GameConstants.MAX_JUMPS, holdSingleEngine.jumpsRemaining)
        assertEquals(PlayerMovementState.GROUNDED, holdSingleEngine.movementState)
    }

    @Test
    fun `jump buffer triggers on landing and clears after consumption`() {
        val engine = GameEngine()
        repeat(8) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true))
        // Consume 2nd air jump early so we can detect ground reset + buffered jump on touch-down
        repeat(15) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true))
        assertEquals(0, engine.jumpsRemaining)

        // Fall until just above ground plane y = 0, then buffer a jump press
        var safety = 0
        while ((engine.dragonVy >= 0f || engine.dragonY > 2.2f) && safety++ < 120) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState())
        }
        assertTrue("Dragon should be near ground while falling (y=${engine.dragonY}, vy=${engine.dragonVy})", engine.dragonY > 0f && engine.dragonVy < 0f)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true))
        assertTrue("Jump buffer should be active prior to landing", engine.jumpBufferTimer > 0f)

        var sawRejump = false
        repeat(12) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true))
            if (engine.dragonVy > 30f) sawRejump = true
        }
        assertTrue("Buffered jump should fire immediately upon landing", sawRejump)
        assertEquals("Jump buffer must clear immediately once consumed", 0f, engine.jumpBufferTimer, 0.0001f)
    }

    @Test
    fun `simultaneous 3D joystick move, run, jump, and fire work together and inputs clear cleanly across pause and reset`() {
        val vm = GameViewModel()
        vm.startGame()
        repeat(6) { vm.tick(GameConstants.FIXED_DT) }
        val startZ = vm.engine.dragonZ
        val startY = vm.engine.dragonY

        // Simultaneous Forward + Run + Jump + Fire
        vm.setTouchMoveVector(0f, 1f)
        vm.onTouchRunHeldChanged(true)
        vm.inputController.setTouchJump(true)
        vm.inputController.setTouchFire(true)
        repeat(15) { vm.tick(GameConstants.FIXED_DT) }
        assertTrue("Simultaneous forward joystick + run should advance +Z (${vm.engine.dragonZ})", vm.engine.dragonZ > startZ + 1.5f)
        assertTrue("Run boost should remain active", vm.engine.isRunning)
        assertTrue("Simultaneous jump should lift +Y (${vm.engine.dragonY})", vm.engine.dragonY > startY + 2.5f)
        assertTrue("Simultaneous fire should emit flame particles", vm.engine.fireTimer > 0f)

        // Pause clears both touch & keyboard held inputs including run toggle/hold
        vm.inputController.setKeyLeft(true)
        vm.togglePause()
        assertFalse(vm.inputController.touchJump)
        assertFalse(vm.inputController.touchFire)
        assertFalse(vm.inputController.touchRunHeld)
        assertFalse(vm.inputController.keyLeft)
        assertFalse(vm.runInputActive.value)
        vm.resumeGame()

        // Mixed source release: keyLeft false does not cancel held touchLeft
        vm.inputController.setTouchLeft(true)
        vm.inputController.setKeyLeft(true)
        vm.inputController.setKeyLeft(false)
        assertTrue(vm.inputController.consumeFrameInput().moveLeft)
        vm.inputController.clearAll()

        // Reset restores clean arena spawn state
        vm.resetLevel()
        assertEquals(0f, vm.engine.dragonX, 0.001f)
        assertEquals(0f, vm.engine.dragonY, 0.001f)
        assertEquals(0f, vm.engine.dragonZ, 0.001f)
        assertFalse(vm.engine.isRunning)
    }

    @Test
    fun `enemy death is permanently terminal with zero movement attacks or revival`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                else -> "........................"
            }
        }
        val grid = Array(12) { r ->
            Array(24) { c ->
                when (rows[r][c]) {
                    'G' -> TileType.GRASS_TOP
                    'D' -> TileType.DIRT
                    else -> TileType.EMPTY
                }
            }
        }
        val ts = GameConstants.TILE_SIZE.toFloat()
        val enemy = BasicEnemy(
            id = 1,
            x = 4 * ts,
            y = 10 * ts - BasicEnemy.HEIGHT,
            startX = 4 * ts,
            patrolMinX = 2 * ts,
            patrolMaxX = 8 * ts,
            facingRight = false
        )

        repeat(50) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = 24,
                levelRows = 12,
                dragonX = 2 * ts,
                dragonY = 10 * ts - GameConstants.DRAGON_HEIGHT,
                dragonWidth = GameConstants.DRAGON_WIDTH,
                dragonHeight = GameConstants.DRAGON_HEIGHT,
                dragonOnGround = true,
                dragonDead = false,
                cameraX = 0f,
                cameraY = 0f,
                virtualWidth = 340,
                virtualHeight = GameConstants.VIRTUAL_HEIGHT,
                onHitPlayer = {}
            )
        }
        repeat(3) {
            enemy.hitInvulnTimer = 0f
            BasicEnemyAi.applyDamage(enemy, amount = 1, knockbackDir = 1f)
        }

        assertTrue(enemy.isPermanentlyDead)
        assertFalse(enemy.alive)
        assertEquals(0, enemy.hp)
        assertEquals(BasicEnemyAiState.DEAD, enemy.aiState)
        assertEquals(0f, enemy.vx, 0.0001f)
        assertEquals(0f, enemy.vy, 0.0001f)

        val deadX = enemy.x
        val deadY = enemy.y
        var hitCalls = 0

        repeat(180) {
            BasicEnemyAi.update(
                enemy = enemy,
                dt = GameConstants.FIXED_DT,
                grid = grid,
                levelCols = 24,
                levelRows = 12,
                dragonX = deadX,
                dragonY = 10 * ts - GameConstants.DRAGON_HEIGHT,
                dragonWidth = GameConstants.DRAGON_WIDTH,
                dragonHeight = GameConstants.DRAGON_HEIGHT,
                dragonOnGround = true,
                dragonDead = false,
                cameraX = 0f,
                cameraY = 0f,
                virtualWidth = 340,
                virtualHeight = GameConstants.VIRTUAL_HEIGHT,
                onHitPlayer = { hitCalls++ }
            )
            assertFalse(BasicEnemyAi.applyDamage(enemy, 5, -1f))
            assertFalse(enemy.alive)
            assertEquals(0, enemy.hp)
            assertEquals(BasicEnemyAiState.DEAD, enemy.aiState)
            assertEquals(0f, enemy.vx, 0.0001f)
        }

        assertEquals(deadX, enemy.x, 0.0001f)
        assertEquals(deadY, enemy.y, 0.0001f)
        assertEquals(SwordSocket.GROUND, enemy.animPlayer.pose.socket)
        assertTrue(enemy.animPlayer.finished)
        assertEquals("Dead enemy must NEVER damage player", 0, hitCalls)
    }

    @Test
    fun `legacy level 1 through 5 2D maps are removed and 3D sandbox starts ready for future 3D levels`() {
        assertTrue("Level 1-5 legacy 2D maps should be removed", LevelRegistry.all.isEmpty())
        assertNull("Default legacy level should be null", LevelRegistry.defaultLevel)

        val engine = GameEngine()
        assertNull(engine.currentLevel)
        assertTrue(engine.enemies.isEmpty())
        assertTrue(engine.eliteEnemies.isEmpty())
        assertNull(engine.vorakBoss)

        // 3D sandbox accepts full directional movement + camera rotation immediately
        repeat(45) {
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(moveX = 0.707f, moveY = 0.707f, runHeld = true)
            )
        }
        assertTrue("Dragon moves forward in +Z", engine.dragonZ > 10f)
        assertTrue("Dragon moves right-of-camera in -X", engine.dragonX < -10f)
        assertTrue("Dragon run flag stays active", engine.isRunning)
        assertTrue("Dragon orientation turns smoothly toward diagonal travel", abs(engine.dragonYawRad) > 0.3f)
    }
}
