package com.dragonking.android

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputController
import com.dragonking.android.core.InputState
import com.dragonking.android.core.MovingPlatform
import com.dragonking.android.core.PlayerMovementState
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAi
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAiState
import com.dragonking.android.entities.enemies.basicenemy.SwordSocket
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.world.BlueprintGameLevel
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelConfig
import com.dragonking.android.world.LevelRegistry
import com.dragonking.android.world.MovingPlatformConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CoreGameplayStabilizationTest {

    @Test
    fun `jump height is deterministic across tap lengths and 30 60 90 FPS`() {
        fun measureJumpPeak(fps: Int, quickTap: Boolean): Float {
            val dt = 1f / fps.toFloat()
            val engine = GameEngine()
            for (r in 0..9) {
                for (c in 0..10) engine.grid[r][c] = TileType.EMPTY
            }
            val settleSteps = (0.25f * fps).toInt().coerceAtLeast(5)
            repeat(settleSteps) { engine.stepFrame(dt, InputState(), 340) }
            assertTrue("Should settle on ground at $fps FPS", engine.onGround)
            val groundY = engine.dragonY

            var minY = groundY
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
                engine.stepFrame(dt, input, 340)
                if (engine.dragonY < minY) minY = engine.dragonY
            }
            return groundY - minY
        }

        val quick60 = measureJumpPeak(fps = 60, quickTap = true)
        val hold60 = measureJumpPeak(fps = 60, quickTap = false)
        val quick30 = measureJumpPeak(fps = 30, quickTap = true)
        val quick90 = measureJumpPeak(fps = 90, quickTap = true)
        val hold90 = measureJumpPeak(fps = 90, quickTap = false)

        assertTrue("Quick tap at 60 FPS should reach calibrated 60% height (was $quick60)", quick60 in 54f..61f)
        assertEquals("Quick tap and full hold jump heights must match cleanly", hold60, quick60, 0.5f)
        assertEquals("30 FPS jump height must match 60 FPS", hold60, quick30, 1.5f)
        assertEquals("90 FPS quick tap jump height must match 60 FPS", hold60, quick90, 1.5f)
        assertEquals("90 FPS hold jump height must match 60 FPS", hold60, hold90, 1.5f)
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

        // 2) 90 FPS: press on frame 0, release on frame 1 (11.1ms) -> no same-frame jump cut
        val vm90 = GameViewModel()
        vm90.startGame()
        repeat(24) { vm90.tick(1f / 90f) }
        val groundY = vm90.engine.dragonY

        vm90.inputController.setTouchJump(true)
        vm90.tick(1f / 90f)
        vm90.inputController.setTouchJump(false)
        vm90.tick(1f / 90f)
        var minY = vm90.engine.dragonY
        repeat(75) {
            vm90.tick(1f / 90f)
            if (vm90.engine.dragonY < minY) minY = vm90.engine.dragonY
        }
        val height90 = groundY - minY
        assertTrue("90 FPS sub-frame tap-release must still reach calibrated height (was $height90)", height90 in 54f..61f)

        // 3) Holding jump in TAP mode must NOT cause repeated auto-jumps upon landing
        val holdSingleEngine = GameEngine()
        repeat(8) { holdSingleEngine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        holdSingleEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        repeat(120) {
            holdSingleEngine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340)
        }
        assertTrue("Holding jump in TAP mode must settle back on ground without auto-rejumping", holdSingleEngine.onGround)
        assertEquals(GameConstants.MAX_JUMPS, holdSingleEngine.jumpsRemaining)
        assertEquals(PlayerMovementState.GROUNDED, holdSingleEngine.movementState)
    }

    @Test
    fun `jump buffer triggers on landing and clears after consumption`() {
        val engine = GameEngine()
        for (r in 0..9) {
            for (c in 0..10) engine.grid[r][c] = TileType.EMPTY
        }
        repeat(8) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        // Consume 2nd air jump early so we can detect ground reset + buffered jump on touch-down
        repeat(15) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        assertEquals(0, engine.jumpsRemaining)

        // Fall until ~3 frames above ground, then buffer a jump press
        var safety = 0
        val groundFeetTarget = 10f * GameConstants.TILE_SIZE
        while (engine.dragonY + GameConstants.DRAGON_HEIGHT < groundFeetTarget - 14f && safety++ < 120) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
        }
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), 340)
        assertTrue("Jump buffer should be active prior to landing", engine.jumpBufferTimer > 0f)

        var sawRejump = false
        repeat(12) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340)
            if (engine.dragonVy < -250f) sawRejump = true
        }
        assertTrue("Buffered jump should fire immediately upon landing", sawRejump)
        assertEquals("Jump buffer must clear immediately once consumed", 0f, engine.jumpBufferTimer, 0.0001f)
    }

    @Test
    fun `ground, floating platform, moving horizontal and vertical lifts restore jump while wall sides do not`() {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val rows = List(12) { r ->
            when (r) {
                6 -> ".....MMM............" // static floating platform at cols 5..7, row 6
                7, 8, 9 -> "............S......." // tall stone wall at col 12, rows 7..9
                10 -> "GGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDD"
                else -> "...................."
            }
        }
        val liftLevel = BlueprintGameLevel(
            LevelBlueprint(
                config = LevelRegistry.defaultLevel.config.copy(id = "surface-test", cols = 20, spawnX = 24f, spawnRow = 10),
                rows = rows,
                enemySpawns = emptyList(),
                movingPlatforms = listOf(
                    MovingPlatformConfig(
                        id = 1,
                        startCol = 15f,
                        startRow = 6f,
                        widthTiles = 2f,
                        minCol = 15f,
                        maxCol = 15f,
                        minRow = 6f,
                        maxRow = 9f,
                        speedY = 40f // descends downward right after start
                    )
                )
            )
        )

        val engine = GameEngine(liftLevel)
        repeat(6) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue(engine.onGround)
        assertEquals(PlayerMovementState.GROUNDED, engine.movementState)

        // 1) Land on static floating platform at cols 5..7 (x=80..128, y=6*16=96)
        engine.playerController.reset(spawnX = 5.5f * ts, spawnY = 4f * ts, groundedInitially = false)
        repeat(40) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue("Dragon should land on floating MOSS_STONE platform", engine.onGround)
        assertEquals(6f * ts - GameConstants.DRAGON_HEIGHT, engine.dragonY, 0.5f)
        assertEquals(GameConstants.MAX_JUMPS, engine.jumpsRemaining)

        // 2) Wall-side grazing must NEVER grant ground state or restore jumps
        engine.playerController.reset(spawnX = 12f * ts - GameConstants.DRAGON_WIDTH, spawnY = 8f * ts, groundedInitially = false)
        engine.playerController.jumpsRemaining = 0
        repeat(3) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
            assertFalse("Touching side of wall must NOT set onGround", engine.onGround)
            assertEquals("Touching side of wall must NOT reset jumpsRemaining", 0, engine.jumpsRemaining)
        }

        // 3) Downward vertical moving platform keeps continuous grounded contact & jump availability
        val lift = engine.movingPlatforms.first()
        lift.reset()
        engine.playerController.reset(spawnX = 15.3f * ts, spawnY = lift.y - GameConstants.DRAGON_HEIGHT - 0.5f, groundedInitially = false)
        repeat(6) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        var groundedFramesOnDescendingLift = 0
        val startLiftY = lift.y
        repeat(40) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340)
            if (engine.onGround && abs((engine.dragonY + GameConstants.DRAGON_HEIGHT) - lift.y) < 1.5f) {
                groundedFramesOnDescendingLift++
            }
        }
        assertTrue("Lift should move downward during test", lift.y > startLiftY + 10f)
        assertTrue("Dragon should stay grounded on downward lift without flicker ($groundedFramesOnDescendingLift/40)", groundedFramesOnDescendingLift >= 38)
        assertEquals(GameConstants.MAX_JUMPS, engine.jumpsRemaining)
    }

    @Test
    fun `simultaneous move jump and fire work together and inputs clear cleanly across pause defeat victory`() {
        val vm = GameViewModel()
        vm.startGame()
        repeat(6) { vm.tick(GameConstants.FIXED_DT) }
        val startX = vm.engine.dragonX
        val startY = vm.engine.dragonY

        // Simultaneous Move + Jump + Fire
        vm.inputController.setTouchRight(true)
        vm.inputController.setTouchJump(true)
        vm.inputController.setTouchFire(true)
        repeat(6) { vm.tick(GameConstants.FIXED_DT) }
        assertTrue("Simultaneous right move should advance X", vm.engine.dragonX > startX + 3f)
        assertTrue("Simultaneous jump should lift Y", vm.engine.dragonY < startY - 10f)
        assertTrue("Simultaneous fire should emit flame particles", vm.engine.fireTimer > 0f)

        // Pause clears both touch & keyboard held inputs
        vm.inputController.setKeyLeft(true)
        vm.togglePause()
        assertFalse(vm.inputController.touchRight)
        assertFalse(vm.inputController.touchJump)
        assertFalse(vm.inputController.touchFire)
        assertFalse(vm.inputController.keyLeft)
        vm.resumeGame()

        // Mixed source release: keyLeft false does not cancel held touchLeft
        vm.inputController.setTouchLeft(true)
        vm.inputController.setKeyLeft(true)
        vm.inputController.setKeyLeft(false)
        assertTrue(vm.inputController.consumeFrameInput().moveLeft)
        vm.inputController.clearAll()

        // Settle back onto the ground from the earlier jump before walking through the GOAL arch
        var settleGuard = 0
        while (!vm.engine.onGround && settleGuard++ < 90) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue(vm.engine.onGround)

        // Victory clears held inputs and prevents post-victory duplicate events
        vm.engine.grid[9][4] = TileType.GOAL
        vm.inputController.setTouchRight(true)
        var guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(GameConstants.FIXED_DT)
        }
        assertTrue("Dragon should clear level when walking through GOAL arch", vm.hudState.value.levelCleared)
        assertFalse("Victory must clear held inputs", vm.inputController.touchRight)
        val clearsAfterWin = vm.profileStats.value.totalLevelClears
        repeat(20) { vm.tick(GameConstants.FIXED_DT) }
        assertEquals("Victory must never re-trigger in the same run", clearsAfterWin, vm.profileStats.value.totalLevelClears)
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
        val level = BlueprintGameLevel(
            LevelBlueprint(
                config = LevelRegistry.defaultLevel.config.copy(id = "enemy-death-test", cols = 24),
                rows = rows,
                enemySpawns = listOf(
                    com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig(
                        id = 1, col = 4, row = 9, patrolMinCol = 2, patrolMaxCol = 8
                    )
                )
            )
        )
        val engine = GameEngine(level)
        val enemy = engine.enemies.first()

        // Put enemy mid-swing / moving, then deliver lethal hits
        repeat(50) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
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

        val hpBeforeCorpseWalk = engine.hp
        val deadX = enemy.x
        val deadY = enemy.y

        // Walk right on top of the dead enemy, breathe fire at it, jump over it for 3 seconds
        repeat(180) { i ->
            val fire = (i in 10..40)
            val right = (i in 45..70)
            val left = (i in 80..105)
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveLeft = left, moveRight = right, fireHeld = fire), 340)
            // Even calling applyDamage directly must fail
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
        assertEquals("Dead enemy must NEVER damage player", hpBeforeCorpseWalk, engine.hp)
    }

    @Test
    fun `levels 1 through 5 run cleanly through centralized blueprint architecture`() {
        assertEquals(listOf("level-1", "level-2", "level-3", "level-4", "level-5"), LevelRegistry.all.map { it.config.id })
        for (level in LevelRegistry.all) {
            val engine = GameEngine(level)
            val events = mutableListOf<GameplayEvent>()
            repeat(60) {
                engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340)
                engine.drainEvents(events)
            }
            assertTrue(engine.dragonX > level.config.spawnX)
            assertTrue(engine.totalGems > 0)
            assertTrue(engine.enemies.isNotEmpty())
        }
    }
}
