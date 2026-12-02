package com.dragonking.android

import com.dragonking.android.audio.RetroSoundPlayer
import com.dragonking.android.audio.SoundCue
import com.dragonking.android.core.CollapsingPlatform
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputState
import com.dragonking.android.core.PlayerMovementState
import com.dragonking.android.core.TileType
import com.dragonking.android.core.WaterZone
import com.dragonking.android.entities.bosses.vorak.VorakBossState
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.world.BlueprintGameLevel
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelRegistry
import com.dragonking.android.world.level3.Level3
import com.dragonking.android.world.level4.Level4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
        repeat(50) {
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

    @Test
    fun `blocked jump under collapsing platform with tight 3_5px gap stays grounded with zero camera shake`() {
        val ts = GameConstants.TILE_SIZE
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
                    id = "collapsing-ceiling-lock",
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
        // Place collapsing platform 3.5px above dragon's settled head (< 4.5f headroom threshold)
        val headY = 11 * ts - GameConstants.DRAGON_HEIGHT
        val bridgeHeight = 6f
        engine.collapsingPlatforms.add(
            CollapsingPlatform(
                id = 501,
                x = 16f,
                y = headY - 3.5f - bridgeHeight,
                width = 40f,
                height = bridgeHeight
            )
        )

        val closeVh = ViewDistance.CLOSE.virtualHeight
        repeat(50) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 320, virtualHeight = closeVh)
        }
        assertTrue(engine.onGround)
        val settledY = engine.dragonY
        val settledCamY = engine.cameraY
        val events = mutableListOf<GameplayEvent>()
        engine.drainEvents(events)
        events.clear()

        repeat(4) {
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

        assertTrue("Dragon must remain grounded under low collapsing bridge", engine.onGround)
        assertEquals(settledY, engine.dragonY, 0.001f)
        assertEquals(settledCamY, engine.cameraY, 0.001f)
        assertEquals(0f, engine.screenShakeTimer, 0.0001f)
        assertFalse(events.any { it is GameplayEvent.PlayerJumped })

        // Walk past the collapsing bridge and verify jump works immediately once clear
        repeat(35) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), virtualWidth = 320, virtualHeight = closeVh)
        }
        assertTrue(engine.dragonX > 58f)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true), virtualWidth = 320, virtualHeight = closeVh)
        repeat(15) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), virtualWidth = 320, virtualHeight = closeVh)
        }
        assertTrue("Jump must succeed once clear of collapsing bridge", engine.dragonY < settledY - 30f)
    }

    @Test
    fun `buffered jump and holdToJump exit shallow water surface cleanly`() {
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
                    id = "water-buffer-hold-test",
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
        engine.waterZones.add(WaterZone(id = 1, x = 0f, y = 162f, width = 320f, height = 48f, tideAmplitude = 0f))

        repeat(15) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 320, virtualHeight = ViewDistance.CLOSE.virtualHeight)
        }
        assertTrue(engine.onGround)
        assertTrue(engine.playerController.isUnderwater)

        // Hold-to-jump mode must cleanly launch out of shallow water without getting clamped to -86
        var minY = engine.dragonY
        for (i in 0 until 24) {
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(jumpHeld = true, jumpJustPressed = false),
                virtualWidth = 320,
                virtualHeight = ViewDistance.CLOSE.virtualHeight,
                holdToJump = true
            )
            minY = minOf(minY, engine.dragonY)
        }
        assertFalse("holdToJump must exit shallow water cleanly", engine.playerController.isUnderwater)
        assertTrue("Dragon should arc above water surface in holdToJump mode (minY=$minY)", minY < 130f)
    }

    @Test
    fun `Level 3 switch unlocks gate and elite warden defeat unlocks Golden Gate`() {
        val engine = GameEngine(Level3)
        val ts = GameConstants.TILE_SIZE.toFloat()

        assertTrue("Level 3 Golden Gate must start locked behind Elite Warden", engine.isGoalLocked)
        val gate = engine.lockedGates.first()
        assertFalse("Level 3 switch gate starts closed", gate.isOpen)

        // Move player over Switch at col 53, row 9
        engine.playerController.respawnAt(53f * ts + 2f, 9f * ts - 2f)
        repeat(6) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 320, virtualHeight = 192)
        }
        assertTrue("Stepping on Level 3 switch must activate it", engine.switches.first().activated)
        assertTrue("Level 3 LockedGate must open when switch activates", gate.isOpen)

        // Attempt Golden Gate before Elite defeat: must remain blocked
        engine.playerController.respawnAt(153f * ts + 2f, 9f * ts - 2f)
        repeat(4) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 320, virtualHeight = 192)
        }
        assertFalse("Golden Gate must stay locked while Elite Warden lives", engine.levelCleared)

        // Defeat Elite Warden with real flame breath and verify Golden Gate unlocks & clears
        val elite = engine.enemies.first { it.isElite }
        var steps = 0
        while (!elite.isPermanentlyDead && steps < 400) {
            if (engine.isDead) engine.respawnAtCheckpoint()
            if (steps % 4 == 0) {
                engine.playerController.respawnAt(
                    elite.x - GameConstants.DRAGON_WIDTH - 10f,
                    elite.y + elite.height - GameConstants.DRAGON_HEIGHT
                )
            }
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(moveRight = true, fireHeld = true, fireJustPressed = steps % 4 == 0),
                virtualWidth = 320,
                virtualHeight = 192
            )
            steps++
        }
        assertTrue("Elite Warden must be permanently defeated", elite.isPermanentlyDead)
        assertFalse("Golden Gate must unlock after Elite Warden is permanently defeated", engine.isGoalLocked)

        engine.playerController.respawnAt(152.5f * ts, 9f * ts - 2f)
        repeat(24) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), virtualWidth = 320, virtualHeight = 192)
        }
        assertTrue("Reaching Golden Gate after Elite defeat must clear Level 3", engine.levelCleared)
    }

    @Test
    fun `Level 4 underwater air pocket, updraft glide, pressure plate, respawn reset, and VORAK defeat unlock Golden Gate`() {
        val engine = GameEngine(Level4)
        val ts = GameConstants.TILE_SIZE.toFloat()
        val boss = engine.vorakBoss
        assertNotNull("Level 4 must initialize VORAK boss", boss)
        assertEquals(VorakBossState.DORMANT, boss!!.state)
        assertTrue("Level 4 Golden Gate must start locked behind VORAK", engine.isGoalLocked)

        // 1. Sunken water basin + air pocket oxygen recharge (col 25.5, row 58.2)
        engine.playerController.respawnAt(25.2f * ts, 58f * ts)
        engine.playerController.oxygenSeconds = 3.0f
        repeat(10) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 320, virtualHeight = 192)
        }
        assertTrue(engine.playerController.isUnderwater)
        assertTrue("Air pocket must recharge oxygen underwater", engine.playerController.oxygenSeconds > 3.5f)

        // 2. Vertical updraft WindZone + GlideZone shaft (cols 43..54, rows 31..55; open air at col 45.5, row 42.5)
        engine.playerController.respawnAt(45.5f * ts, 42.5f * ts)
        val startGlideY = engine.dragonY
        repeat(20) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), virtualWidth = 320, virtualHeight = 192)
        }
        assertTrue("Holding Jump inside Level 4 glide shaft activates gliding", engine.playerController.isGliding)
        // Net glide acceleration in updraft shaft (~33 px/s^2) slows descent dramatically vs normal gravity (~880 px/s^2 -> ~49px drop in 20 frames)
        assertTrue(
            "Updraft WindZone + GlideZone must strongly cushion descent (drop=${engine.dragonY - startGlideY}px)",
            engine.dragonY - startGlideY < 10f
        )

        // 3. PressurePlate (col 74, row 29) opens TimedDoor (col 79), and pit respawn resets transient mechanics
        val door = engine.timedDoors.first()
        assertFalse(door.isOpen)
        engine.playerController.respawnAt(74f * ts + 2f, 29f * ts)
        repeat(10) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 320, virtualHeight = 192)
        }
        assertTrue("Pressure plate must open TimedDoor", door.isOpen)

        // Trigger pit fall respawn and verify transient mechanics reset cleanly
        engine.playerController.respawnAt(50f * ts, engine.worldHeight + 24f)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 320, virtualHeight = 192)
        assertFalse("TimedDoor must reset on pit respawn", door.isOpen)
        assertFalse("Player stays alive with remaining HP after pit respawn", engine.isDead)

        // 4. Enter VORAK arena (triggerCol = 128), phase transition, defeat, and Golden Gate clear
        engine.playerController.respawnAt(130f * ts, 28.5f * ts)
        repeat(5) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 320, virtualHeight = 192)
        }
        assertTrue("VORAK must awaken when player enters arena", boss.hasAwakened)
        repeat(105) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), virtualWidth = 320, virtualHeight = 192)
        }
        assertEquals(VorakBossState.COMBAT, boss.state)

        // Burn VORAK down through phases to defeat using real flame particles
        val events = mutableListOf<GameplayEvent>()
        var safetySteps = 0
        while (!boss.isPermanentlyDefeated && safetySteps < 1600) {
            if (engine.isDead) {
                engine.respawnAtCheckpoint()
            }
            val attackFromRight = boss.isDefending && !boss.facingRight
            val standX = if (attackFromRight) {
                boss.x + boss.width + 12f
            } else {
                boss.x - GameConstants.DRAGON_WIDTH - 12f
            }
            val standY = boss.y + boss.height - GameConstants.DRAGON_HEIGHT
            if (safetySteps % 4 == 0 && !boss.isTransitionImmune && boss.state == VorakBossState.COMBAT) {
                engine.playerController.respawnAt(standX, standY)
            }
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(
                    moveLeft = attackFromRight,
                    moveRight = !attackFromRight,
                    fireHeld = true,
                    fireJustPressed = safetySteps % 4 == 0
                ),
                virtualWidth = 320,
                virtualHeight = 192
            )
            engine.drainEvents(events)
            safetySteps++
        }
        assertTrue("VORAK must transition through phases and become permanently defeated", boss.isPermanentlyDefeated)
        assertTrue("BossDefeated event must fire", events.any { it is GameplayEvent.BossDefeated })
        assertFalse("Golden Gate must unlock once VORAK is defeated", engine.isGoalLocked)

        engine.playerController.respawnAt(162.5f * ts, 29f * ts - 2f)
        repeat(24) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), virtualWidth = 320, virtualHeight = 192)
        }
        assertTrue("Reaching Golden Gate after VORAK defeat must clear Level 4", engine.levelCleared)
    }
}
