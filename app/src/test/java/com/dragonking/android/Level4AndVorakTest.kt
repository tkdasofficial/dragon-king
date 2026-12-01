package com.dragonking.android

import com.dragonking.android.core.CollapsingPlatformState
import com.dragonking.android.core.FallingRockState
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputState
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.PlayerMovementState
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.bosses.vorak.VorakBossAi
import com.dragonking.android.entities.bosses.vorak.VorakBossState
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.world.LevelRegistry
import com.dragonking.android.world.level4.Level4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Level4AndVorakTest {

    @Test
    fun `level 4 blueprint has exact 128x440 dimensions, 5 checkpoints, 27 enemies, and no Level 5`() {
        val level4 = LevelRegistry.LEVEL_4
        val ts = GameConstants.TILE_SIZE.toFloat()

        assertEquals("level-4", level4.config.id)
        assertEquals(Level4, level4)
        assertEquals(Level4, LevelRegistry.nextLevelAfter("level-3"))
        assertNull("Level 5 must NOT exist", LevelRegistry.nextLevelAfter("level-4"))
        assertEquals(128, level4.rows.size)
        assertTrue(level4.rows.all { it.length == 440 })
        assertEquals(LevelBiome.SHATTERED_ABYSS, level4.config.biome)
        assertTrue(level4.config.requireBossDefeat)
        assertEquals("VORAK", level4.config.bossId)

        val engine = GameEngine(Level4)
        assertEquals(440 * ts, engine.worldWidth, 0.01f)
        assertEquals(128 * ts, engine.worldHeight, 0.01f)

        // 27 regular enemies across all 4 behavioral types with valid solid footing & headroom
        assertEquals(27, engine.enemies.size)
        val behaviors = engine.enemies.map { it.config.archetype }.toSet()
        assertEquals(
            setOf(
                BasicEnemyArchetype.GUARD,
                BasicEnemyArchetype.SKIRMISHER,
                BasicEnemyArchetype.BRUTE,
                BasicEnemyArchetype.SENTINEL
            ),
            behaviors
        )

        for (enemy in engine.enemies) {
            val col = ((enemy.x + enemy.width * 0.5f) / ts).toInt().coerceIn(0, engine.levelCols - 1)
            val floorRow = ((enemy.y + enemy.height + 0.5f) / ts).toInt().coerceIn(1, engine.levelRows - 1)
            assertTrue("Enemy ${enemy.id} must stand on solid tile at ($floorRow,$col)", engine.grid[floorRow][col].solid)
            assertFalse("Enemy ${enemy.id} body row ${floorRow - 1} must be non-solid", engine.grid[floorRow - 1][col].solid)
            assertFalse("Enemy ${enemy.id} head row ${floorRow - 2} must be non-solid", engine.grid[floorRow - 2][col].solid)
        }

        // Verify 5 Silver Gate checkpoints and 1 Golden Gate exit
        val silverGates = mutableListOf<Pair<Int, Int>>()
        val goldenGates = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until engine.levelRows) {
            for (c in 0 until engine.levelCols) {
                when (engine.grid[r][c]) {
                    TileType.CHECKPOINT_OFF -> silverGates.add(r to c)
                    TileType.GOAL -> goldenGates.add(r to c)
                    else -> {}
                }
            }
        }
        assertEquals(5, silverGates.size)
        assertEquals(1, goldenGates.size)
        assertEquals(434, goldenGates.first().second)

        for ((r, c) in silverGates) {
            assertTrue("Silver gate ($r,$c) must have solid floor", engine.grid[r + 1][c].solid)
            assertFalse("Silver gate ($r,$c) approach must be unobstructed", engine.grid[r][c - 1].solid)
        }
    }

    @Test
    fun `level 4 includes all 12 torture mechanisms and interactive pressure plate chains`() {
        val engine = GameEngine(Level4)

        // All 12 torture trap categories populated
        assertTrue("Trap #1 False Floors missing", engine.collapsingPlatforms.any { it.isFalseFloor })
        assertTrue("Trap #2 Timed Crushers missing", engine.trapCrushers.any { !it.horizontal && !it.plateTriggeredOnly })
        assertTrue("Trap #3 Hidden Blades missing", engine.hiddenBlades.any { !it.plateTriggeredOnly })
        assertTrue("Trap #4 Pressure Plates missing", engine.pressurePlates.isNotEmpty())
        assertTrue("Trap #5 Collapsing Bridges missing", engine.collapsingPlatforms.any { !it.isFalseFloor })
        assertTrue("Trap #6 Chain Traps missing", engine.swingingHazards.isNotEmpty())
        assertTrue("Trap #7 Falling Rocks missing", engine.fallingRocks.isNotEmpty())
        assertTrue("Trap #8 Moving Walls missing", engine.trapCrushers.any { it.horizontal })
        assertTrue("Trap #9 Rotating Blades missing", engine.rotatingBlades.isNotEmpty())
        assertTrue("Trap #10 Timed Doors missing", engine.timedDoors.isNotEmpty())
        assertTrue("Trap #11 Moving Platforms missing", engine.movingPlatforms.isNotEmpty())
        assertTrue(
            "Trap #12 Multi-stage Pressure Plate chains missing",
            engine.pressurePlates.any { it.targetDoorIds.isNotEmpty() && it.targetCrusherIds.isNotEmpty() && it.targetBladeIds.isNotEmpty() }
        )

        // Trigger Pressure Plate #1 (col 266, row 93) -> unlocks Timed Door #1 AND triggers Crusher #5 + Blade #4
        val ts = GameConstants.TILE_SIZE.toFloat()
        val plate = engine.pressurePlates.first { it.id == 1 }
        val timedDoor1 = engine.timedDoors.first { it.id == 1 }
        val multiCrusher = engine.trapCrushers.first { it.id == 5 }
        val multiBlade = engine.hiddenBlades.first { it.id == 4 }

        assertFalse(timedDoor1.isOpen)
        engine.playerController.respawnAt(plate.col * ts + 2f, (plate.row + 1) * ts - GameConstants.DRAGON_HEIGHT)
        val events = mutableListOf<GameplayEvent>()
        repeat(6) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
            engine.drainEvents(events)
        }
        assertTrue("Pressure plate #1 must press", plate.pressed)
        assertTrue("Timed Door #1 must open when pressure plate activates", timedDoor1.isOpen)
        assertTrue("Multi-stage crusher must arm from plate", multiCrusher.phase != com.dragonking.android.core.CrusherPhase.OPEN_IDLE)
        assertTrue("Multi-stage hidden blade must telegraph from plate", multiBlade.phase != com.dragonking.android.core.HiddenBladePhase.RETRACTED)
        assertTrue(events.any { it is GameplayEvent.TrapTriggered && it.trapId == 1 })

        // Move Dragon to safe Checkpoint 3 terrace so Section 5 hazards do not defeat Dragon while waiting for Timed Door #1 to close
        engine.playerController.respawnAt(236f * ts, 93f * ts - GameConstants.DRAGON_HEIGHT)
        repeat(360) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertFalse("Timed Door #1 must close after timer expires", timedDoor1.isOpen)

        // Verify False Floor collapses fast when stood upon (fresh engine state)
        engine.resetLevel()
        val falseFloor = engine.collapsingPlatforms.first { it.isFalseFloor }
        engine.playerController.reset(falseFloor.x + 4f, falseFloor.y - GameConstants.DRAGON_HEIGHT, groundedInitially = true)
        repeat(30) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertEquals(CollapsingPlatformState.COLLAPSED, falseFloor.state)

        // Verify Falling Rock drops when player enters trigger zone beneath it
        val rock = engine.fallingRocks.first { it.id == 1 }
        engine.playerController.respawnAt(rock.x, rock.startY + 48f)
        repeat(75) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertTrue(
            "Falling rock should have warned/fallen (state=${rock.state}, y=${rock.y})",
            rock.y > rock.startY || rock.state != FallingRockState.IDLE
        )
    }

    @Test
    fun `camera tracks 2D vertical + horizontal space and snaps cleanly on pit respawn`() {
        val engine = GameEngine(Level4)
        val initialCamY = engine.cameraY

        // Teleport down to Section 2 floor (row 109) and step -> cameraY must smoothly descend
        val ts = GameConstants.TILE_SIZE.toFloat()
        engine.playerController.respawnAt(70f * ts, 108f * ts)
        repeat(45) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertTrue("2D cameraY must track downward vertical descent ($initialCamY -> ${engine.cameraY})", engine.cameraY > initialCamY + 250f)

        // Trigger pit fall -> camera must snap immediately back toward spawn without drift
        engine.playerController.respawnAt(24f * ts, engine.worldHeight + 16f)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
        assertTrue("Pit respawn must snap cameraY back near spawn (${engine.cameraY})", engine.cameraY < initialCamY + 120f)
    }

    @Test
    fun `swimming, air pockets, oxygen depletion, freefall, and gliding work deterministically`() {
        val engine = GameEngine(Level4)
        val ts = GameConstants.TILE_SIZE.toFloat()

        // 1. Freefall state during high-velocity Voidfall drop (col 148, row 30)
        engine.playerController.respawnAt(148f * ts, 30f * ts)
        repeat(45) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertTrue("Voidfall high downward speed must set isFreefalling", engine.playerController.isFreefalling)

        // 2. Wing Gliding inside Section 3 GlideZone when jump is held
        repeat(20) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, moveRight = true), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertTrue("Holding jump in GlideZone must activate wing gliding", engine.playerController.isGliding)
        assertEquals(PlayerMovementState.GLIDING, engine.movementState)
        assertTrue("HudSnapshot must surface gliding flag", engine.getHudSnapshot().isGliding)

        // Outside GlideZone (Section 1 col 10 row 55) gliding must NOT activate
        engine.playerController.respawnAt(10f * ts, 52f * ts)
        repeat(18) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertFalse("Gliding must remain disabled outside designated GlideZones", engine.playerController.isGliding)

        // 3. Swimming in Section 4 WaterZone #1 (col 188, row 104): 4-way movement + oxygen drain + air pocket recharge
        engine.playerController.respawnAt(188f * ts, 104f * ts)
        repeat(10) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertTrue(engine.playerController.isUnderwater)
        assertEquals(PlayerMovementState.SWIMMING, engine.movementState)
        val oxAfterDive = engine.playerController.oxygenRatio
        repeat(120) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertTrue("Deep underwater must deplete oxygen (${engine.playerController.oxygenRatio} < $oxAfterDive)", engine.playerController.oxygenRatio < oxAfterDive)

        // Move into Air Pocket #1 (col 194, row 95.5) -> oxygen restores toward 1.0
        val lowOx = engine.playerController.oxygenRatio
        engine.playerController.respawnAt(193.5f * ts, 95f * ts)
        repeat(45) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertTrue("Air pocket must recharge oxygen (${engine.playerController.oxygenRatio} > $lowOx)", engine.playerController.oxygenRatio > lowOx)
    }

    @Test
    fun `VORAK enforces 45 HP, 3 phases, transition immunity, arena pursuit, and Golden Gate lock until death`() {
        val engine = GameEngine(Level4)
        val boss = engine.vorakBoss
        assertNotNull(boss)
        boss!!

        assertEquals(45, boss.maxHp)
        assertEquals(45, boss.hp)
        assertEquals(9.5f, boss.config.aggression, 0.01f)
        assertEquals(VorakBossState.DORMANT, boss.state)
        assertTrue("Golden Gate must be locked while VORAK lives", engine.isGoalLocked)
        assertTrue(engine.getHudSnapshot().goalLocked)

        // Stepping onto Golden Gate while VORAK lives must NOT clear level
        val ts = GameConstants.TILE_SIZE.toFloat()
        engine.playerController.respawnAt(434f * ts, 52.5f * ts)
        repeat(10) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertFalse("Level must NOT clear while VORAK is alive", engine.levelCleared)

        // Awaken VORAK at trigger threshold and verify pursuit even left of arenaMinX
        engine.resetLevel()
        val activeBoss = engine.vorakBoss!!
        val events = mutableListOf<GameplayEvent>()
        engine.playerController.respawnAt(384f * ts, 52f * ts)
        repeat(10) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
            engine.drainEvents(events)
        }
        assertTrue(activeBoss.hasAwakened)
        assertTrue(events.any { it is GameplayEvent.BossAwakened && it.bossId == "VORAK" })

        // Let awakening complete, remove unrelated Section 6 patrols, and place player on Checkpoint 5 promenade (< arenaMinCol 371) -> VORAK pursues outside arena
        engine.enemies.forEach { it.alive = false }
        repeat(190) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        engine.playerController.reset(367f * ts, 50f * ts - GameConstants.DRAGON_HEIGHT, groundedInitially = true)
        val startX = activeBoss.x
        repeat(900) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertTrue(
            "VORAK must pursue player outside original arena bounds (${activeBoss.x} < ${activeBoss.arenaMinX})",
            activeBoss.x < activeBoss.arenaMinX && activeBoss.x < startX
        )

        // Ensure Dragon is alive and safe before stepping VORAK phase transitions & death animation
        engine.respawnAtCheckpoint()

        // Phase transitions & transition immunity: drop HP from 45 -> 30 (Phase 2)
        activeBoss.hitInvulnTimer = 0f
        activeBoss.isTransitionImmune = false
        activeBoss.isDefending = false
        activeBoss.state = VorakBossState.PURSUIT
        while (activeBoss.hp > 31) {
            activeBoss.hitInvulnTimer = 0f
            VorakBossAi.applyFlameDamage(activeBoss, 1, engine.dragonX, { _, _ -> }, {})
        }
        activeBoss.hitInvulnTimer = 0f
        VorakBossAi.applyFlameDamage(activeBoss, 1, engine.dragonX, { _, _ -> }, {})
        assertEquals(30, activeBoss.hp)
        assertEquals(2, activeBoss.currentPhase)
        assertEquals(VorakBossState.PHASE_TRANSITION, activeBoss.state)
        assertTrue("VORAK must be immune during phase transition", activeBoss.isTransitionImmune)
        val blockedDuringTransition = VorakBossAi.applyFlameDamage(activeBoss, 5, engine.dragonX, { _, _ -> }, {})
        assertFalse("Damage during PHASE_TRANSITION must be ignored", blockedDuringTransition)
        assertEquals(30, activeBoss.hp)

        // Advance through Phase 2 -> Phase 3 (15 HP) -> Death (0 HP) -> full DEATH animation completes
        repeat(180) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertFalse(activeBoss.isTransitionImmune)
        activeBoss.hp = 1
        activeBoss.hitInvulnTimer = 0f
        activeBoss.isDefending = false
        activeBoss.state = VorakBossState.PURSUIT
        VorakBossAi.applyFlameDamage(activeBoss, 1, engine.dragonX, { _, _ -> }, {})
        assertEquals(VorakBossState.DYING, activeBoss.state)
        assertTrue("Golden Gate remains locked until DEATH animation completes", engine.isGoalLocked)

        // Finish DEATH animation
        events.clear()
        repeat(240) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
            engine.drainEvents(events)
        }
        assertEquals(VorakBossState.DEFEATED, activeBoss.state)
        assertTrue(activeBoss.isPermanentlyDefeated)
        assertFalse("Golden Gate must unlock once VORAK finishes DEATH animation", engine.isGoalLocked)
        assertTrue(events.any { it is GameplayEvent.BossDefeated && it.coins == 250 && it.gems == 10 && it.xp == 500 })

        // Now stepping into Golden Gate clears Level 4 cleanly
        engine.playerController.respawnAt(434f * ts, 52.5f * ts)
        repeat(15) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertTrue("Level 4 must clear cleanly once VORAK is defeated", engine.levelCleared)
    }

    @Test
    fun `dying at Checkpoint 5 before defeating VORAK resets the VORAK encounter cleanly`() {
        val vm = GameViewModel()
        vm.startGame()
        vm.playNextLevel() // level-2
        vm.playNextLevel() // level-3
        vm.playNextLevel() // level-4
        val engine = vm.engine
        assertEquals("level-4", engine.currentLevel.config.id)
        val ts = GameConstants.TILE_SIZE.toFloat()

        // Activate Checkpoint 5 (col 367, row 49) by running cleanly across gateExitX (col 368 * 16)
        engine.playerController.reset(366f * ts, 50f * ts - GameConstants.DRAGON_HEIGHT, groundedInitially = true)
        repeat(60) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveRight = true), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        assertTrue(engine.hasActiveCheckpoint)
        assertEquals(367, engine.activeCheckpointCol)

        // Awaken VORAK and chip HP down to 36
        engine.playerController.respawnAt(384f * ts, 52f * ts)
        repeat(20) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
        }
        val boss = engine.vorakBoss!!
        assertTrue(boss.hasAwakened)
        boss.hp = 36

        // Kill player and respawn via ViewModel -> VORAK resets to full 45 HP dormant state
        repeat(GameConstants.MAX_HP) {
            engine.playerController.respawnAt(132f * ts, 102.5f * ts)
            repeat(80) {
                engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340, GameConstants.VIRTUAL_HEIGHT)
            }
        }
        assertTrue("Dragon should be defeated after lethal spike hits", engine.isDead)
        vm.retryFromDefeat()
        assertEquals(45, boss.hp)
        assertEquals(VorakBossState.DORMANT, boss.state)
        assertFalse(boss.hasAwakened)
    }
}
