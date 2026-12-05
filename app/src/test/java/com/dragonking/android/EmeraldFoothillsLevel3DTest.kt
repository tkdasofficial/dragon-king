package com.dragonking.android

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.InputState
import com.dragonking.android.core.world3d.BlockMaterial3D
import com.dragonking.android.core.world3d.GateKind3D
import com.dragonking.android.core.world3d.RenderLodTier
import com.dragonking.android.entities.dragons.DragonAbilityRegistry
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.dragonking.android.settings.ControlsSettingsState
import com.dragonking.android.settings.JoystickMode
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.ui.GameTouchControls
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.theme.DragonKingTheme
import com.dragonking.android.world.LevelRegistry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h400dp-land")
class EmeraldFoothillsLevel3DTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `level 1 emerald foothills meets full 3d distance sections checkpoints secrets gates and encounters specs`() {
        assertEquals("Only Level 1 should be registered right now", 1, LevelRegistry.all.size)
        val level = LevelRegistry.defaultLevel
        assertEquals("level-1", level.config.id)
        assertEquals("Emerald Foothills", level.config.name)
        assertTrue("Final Elite defeat required instead of boss", level.config.requireEliteDefeat)
        assertFalse("No Vorak boss fight in Level 1", level.config.requireBossDefeat)

        val world = level.createWorld3D()
        assertNotNull(world)
        world!!

        assertEquals(2500f, world.mainRouteLengthMeters, 1f)
        assertTrue(
            "Exploration length with side paths must be 3000..3500m (was ${world.totalExplorationLengthMeters})",
            world.totalExplorationLengthMeters in 3000f..3500f
        )

        // Verify all 6 ordered sections (~2,500m total)
        assertEquals(6, world.sections.size)
        assertEquals("Starting Camp", world.sections[0].title)
        assertEquals("Deep Forest", world.sections[1].title)
        assertEquals("Broken Mountain Bridge", world.sections[2].title)
        assertEquals("Ancient Ruins", world.sections[3].title)
        assertEquals("Underground Temple", world.sections[4].title)
        assertEquals("Final Mountain Area", world.sections[5].title)
        assertFalse(world.sections[0].isIndoor)
        assertFalse(world.sections[1].isIndoor)
        assertFalse(world.sections[2].isIndoor)
        assertTrue("Underground Temple must be enclosed indoor dungeon", world.sections[4].isIndoor)
        assertFalse(world.sections[5].isIndoor)

        // Checkpoints (2), Secret Zones (3), Silver & Golden Gates
        assertEquals(2, world.checkpoints.size)
        assertEquals(3, world.secrets.size)
        assertTrue(world.gates.any { it.kind == GateKind3D.SILVER })
        assertTrue(world.gates.any { it.kind == GateKind3D.GOLDEN })
        assertTrue("Level 1 must contain moving platforms", world.movingPlatforms.isNotEmpty())
        assertTrue("Level 1 must contain hazards", world.hazards.isNotEmpty())
        assertTrue("Level 1 must contain coins/crystals", world.coins.isNotEmpty())

        // Encounters across sections 1..6 using existing enemies + single final Elite Enemy
        val sectionCounts = world.enemySpawns.groupingBy { it.encounterSection }.eachCount()
        assertEquals("Section 1 has 1 intro enemy", 1, sectionCounts[1])
        assertEquals("Section 2 has 2 forest enemies", 2, sectionCounts[2])
        assertEquals("Section 3 has 3 bridge enemies", 3, sectionCounts[3])
        assertEquals("Section 4 has 3 ruins enemies", 3, sectionCounts[4])
        assertEquals("Section 5 has 4 dungeon enemies", 4, sectionCounts[5])
        assertEquals("Section 6 has 1 final Elite Enemy", 1, sectionCounts[6])

        val elites = world.enemySpawns.filter { it.isElite }
        assertEquals("Only final Summit Elite Enemy should be elite", 1, elites.size)
        assertEquals(6, elites.first().encounterSection)
    }

    @Test
    fun `third person camera prevents wall clipping tracks jump and rotates relative to player movement`() {
        val engine = GameEngine(LevelRegistry.defaultLevel)
        assertNull("Level 1 uses Final Elite instead of Vorak boss", engine.vorakBoss)

        // Rotate camera yaw +90 deg (looking toward +X); pressing joystick right (moveX > 0) moves camera-relative right (-Z/+X cross)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(cameraDeltaYawRad = (PI / 2.0).toFloat()))
        val yawAfterRotate = engine.cameraYawRad
        assertTrue("Camera yaw should rotate cleanly", abs(yawAfterRotate - (PI / 2.0).toFloat()) < 0.05f)

        // Press forward (moveY = +1): dragon must accelerate along camera horizontal forward (+X) & turn smoothly toward +X
        repeat(35) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveX = 0f, moveY = 1f, runHeld = true))
        }
        assertTrue("Camera-relative forward with +90 deg yaw should advance +X (x=${engine.dragonX})", engine.dragonX > 8f)
        assertTrue("Dragon runs when runHeld=true", engine.isRunning)
        assertTrue("Dragon faces direction of travel smoothly", engine.dragonYawRad > 0.7f)

        // Test raycast camera occlusion pull-in against solid dungeon wall in Section 5 (z=1545, wall at x=14..20)
        engine.playerController.reset(12.2f, 2.0f, 1545f, 0f)
        engine.setViewDistance(ViewDistance.FAR)
        // Rotate camera to look toward -X so camera behind is at +X inside the eastern wall (x > 14)
        val curYaw = engine.cameraYawRad
        val desiredYaw = -(PI / 2.0).toFloat()
        engine.stepFrame(
            GameConstants.FIXED_DT,
            InputState(cameraDeltaYawRad = desiredYaw - curYaw, cameraDeltaPitchRad = -0.15f)
        )
        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertTrue(
            "Camera must pull closer than base FAR distance (${GameConstants.CAMERA_DIST_FAR}) when wall is behind dragon (was ${engine.cameraDistance})",
            engine.cameraDistance < GameConstants.CAMERA_DIST_FAR - 2f
        )
        assertTrue(
            "Camera X (${engine.camPosX}) must not clip deep past east dungeon wall x=14",
            engine.camPosX <= 14.2f
        )
    }

    @Test
    fun `silver gate puzzle unlocks on braziers and switch and elite defeat unlocks goal portal`() {
        val engine = GameEngine(LevelRegistry.defaultLevel)
        val world = engine.activeWorld3D!!
        val silverGate = world.gates.first { it.kind == GateKind3D.SILVER }
        assertFalse(silverGate.isOpen)
        assertTrue("Goal must remain locked while Final Elite is alive", engine.isGoalLocked)

        // Activate Checkpoint #1 (Broken Mountain Bridge bridgehead z=710, y=8)
        engine.playerController.reset(0f, 8.0f, 710f, 0f)
        engine.stepFrame(GameConstants.FIXED_DT, InputState())
        assertTrue(engine.hasActiveCheckpoint)
        assertEquals(1, engine.checkpointsActivated)

        // Falling below pitY triggers checkpoint respawn back at Checkpoint #1 (0, 8, 710)
        engine.playerController.reset(0f, world.pitY - 2f, 780f, 0f)
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertTrue("After pitfall with hearts left or dead/respawn, respawn moves dragon to Checkpoint #1", engine.isDead || abs(engine.dragonZ - 710f) < 2f)
        if (engine.isDead) {
            engine.respawnAtCheckpoint()
        }
        assertEquals(710f, engine.dragonZ, 1.5f)
        assertEquals(8f, engine.dragonY, 1.5f)

        // Light the 2 Ancient Ruins braziers with fire breath and press Switch #1 -> Silver Gate opens
        for (brazier in world.braziers.filter { it.id in silverGate.requiredBrazierIds }) {
            engine.playerController.reset(brazier.x, brazier.y - 1.2f, brazier.z - 8f, 0f)
            repeat(25) {
                engine.stepFrame(GameConstants.FIXED_DT, InputState(fireHeld = true, fireJustPressed = true))
            }
        }
        val runeSwitch = world.switches.first { it.id in silverGate.requiredSwitchIds }
        engine.playerController.reset(runeSwitch.x, runeSwitch.y, runeSwitch.z, 0f)
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertTrue("Silver Gate must open once braziers are lit and switch triggered", silverGate.isOpen)

        val events = mutableListOf<GameplayEvent>()
        engine.drainEvents(events)
        assertTrue(events.any { it is GameplayEvent.SilverGateOpened })

        // Discover Secret #1 (Overgrown Forest Glade)
        val secret1 = world.secrets.first()
        engine.playerController.reset(secret1.x, secret1.y, secret1.z, 0f)
        engine.stepFrame(GameConstants.FIXED_DT, InputState())
        assertTrue(secret1.discovered)
        assertTrue(engine.xpEarned >= secret1.bonusXp)

        // Defeat the Final Elite Enemy using Dragon Fire Blast + Tail Swipe -> unlocks Goal Portal
        val elite = engine.enemy3DController.aliveElite()!!
        var hitsSafety = 0
        while (elite.isAlive && hitsSafety < 40) {
            hitsSafety++
            engine.playerController.reset(elite.x, elite.y, elite.z - 4.0f, 0f)
            engine.abilityCooldowns[DragonAbilityRegistry.TAIL_SWIPE.slotIndex] = 0f
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(abilityJustPressedMask = 1 shl DragonAbilityRegistry.TAIL_SWIPE.slotIndex)
            )
        }
        assertFalse("Final Elite Enemy should be defeated", engine.enemy3DController.hasAliveElite())
        assertFalse("Goal portal unlocks once Elite Enemy is defeated", engine.isGoalLocked)

        // Reach Exit Portal -> Level 1 cleared!
        engine.playerController.reset(world.goalX, world.goalY, world.goalZ, 0f)
        engine.stepFrame(GameConstants.FIXED_DT, InputState())
        assertTrue("Reaching Summit Exit after Elite defeat must clear Level 1", engine.levelCleared)
    }

    @Test
    fun `viewModel touch run toggle keeps running continuously while joystick directional input is held`() {
        val vm = GameViewModel()
        vm.startGame()
        repeat(5) { vm.tick(GameConstants.FIXED_DT) }

        assertFalse(vm.runInputActive.value)
        // Tap Run button to toggle ON
        vm.onToggleTouchRun()
        assertTrue(vm.runInputActive.value)

        // Provide directional joystick input without holding Run manually
        vm.setTouchMoveVector(0f, 1f)
        repeat(75) { vm.tick(GameConstants.FIXED_DT) }
        assertTrue("Continuous Run mode keeps dragon running while joystick moves", vm.engine.isRunning)
        assertTrue("Running dragon should cover >25m in 1.25s", vm.engine.dragonZ > 25f)

        // Tap Run button again to toggle OFF
        vm.onToggleTouchRun()
        assertFalse(vm.runInputActive.value)
        repeat(15) { vm.tick(GameConstants.FIXED_DT) }
        assertFalse("Disabling continuous Run mode stops running", vm.engine.isRunning)
    }

    @Test
    fun `right side buttons do not leak camera rotation while empty right area rotates camera cleanly`() {
        var camDeltaX = 0f
        var camDeltaY = 0f
        var camRotations = 0
        var runToggles = 0
        var jumpPresses = 0
        val abilityPresses = IntArray(3)
        var lastMoveX = 0f
        var lastMoveY = 0f

        composeRule.setContent {
            DragonKingTheme {
                Box(modifier = Modifier.size(800.dp, 400.dp)) {
                    GameTouchControls(
                        onLeftChanged = {},
                        onRightChanged = {},
                        onJumpChanged = { if (it) jumpPresses++ },
                        onFireChanged = { if (it) abilityPresses[0]++ },
                        onAbilityChanged = { slot, pressed ->
                            if (pressed && slot in abilityPresses.indices) abilityPresses[slot]++
                        },
                        onMoveVectorChanged = { x, y ->
                            lastMoveX = x
                            lastMoveY = y
                        },
                        onRunToggle = { runToggles++ },
                        onCameraRotate = { dx, dy ->
                            camRotations++
                            camDeltaX += dx
                            camDeltaY += dy
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Verify all key 3D HUD controls exist and are displayed
        composeRule.onNodeWithTag("joystick_pad").assertIsDisplayed()
        composeRule.onNodeWithTag("run_button").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_drag_zone").assertIsDisplayed()
        composeRule.onNodeWithTag("jump_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ability_slot_1").assertIsDisplayed()
        composeRule.onNodeWithTag("ability_slot_2").assertIsDisplayed()
        composeRule.onNodeWithTag("ability_slot_3").assertIsDisplayed()

        // Tap all right-side gameplay buttons -> must trigger actions, NEVER rotate camera
        composeRule.onNodeWithTag("jump_button").performTouchInput {
            down(center); moveBy(Offset(4f, 4f)); up()
        }
        composeRule.onNodeWithTag("ability_slot_1").performTouchInput {
            down(center); moveBy(Offset(4f, 4f)); up()
        }
        composeRule.onNodeWithTag("ability_slot_2").performTouchInput {
            down(center); moveBy(Offset(4f, 4f)); up()
        }
        composeRule.onNodeWithTag("ability_slot_3").performTouchInput {
            down(center); moveBy(Offset(4f, 4f)); up()
        }
        composeRule.waitForIdle()

        assertEquals("Jump button must fire cleanly", 1, jumpPresses)
        assertEquals("Attack 1 must fire cleanly", 1, abilityPresses[0])
        assertEquals("Attack 2 must fire cleanly", 1, abilityPresses[1])
        assertEquals("Attack 3 must fire cleanly", 1, abilityPresses[2])
        assertEquals("Tapping gameplay buttons must NOT rotate camera", 0, camRotations)

        // Tap left Run button & drag 360 joystick diagonally -> verify vector & run toggle
        composeRule.onNodeWithTag("run_button").performTouchInput {
            down(center); up()
        }
        assertEquals(1, runToggles)

        composeRule.onNodeWithTag("joystick_pad").performTouchInput {
            down(center)
            moveBy(Offset(35f, -35f)) // diagonal up-right
        }
        composeRule.waitForIdle()
        assertTrue("Diagonal joystick input X > 0.4", lastMoveX > 0.4f)
        assertTrue("Diagonal joystick input forward Y > 0.4", lastMoveY > 0.4f)
        assertTrue(hypot(lastMoveX, lastMoveY) in 0.7f..1.05f)
        composeRule.onNodeWithTag("joystick_pad").performTouchInput { up() }

        // Drag empty top/middle region of camera_drag_zone -> rotates camera!
        composeRule.onNodeWithTag("camera_drag_zone").performTouchInput {
            val start = Offset(centerX, top + 60f)
            down(start)
            moveBy(Offset(-90f, 35f))
            up()
        }
        composeRule.waitForIdle()

        assertTrue("Dragging empty right space must rotate camera", camRotations > 0)
        assertTrue("Horizontal camera drag produces positive yaw delta for left drag", camDeltaX > 0.1f)
        assertTrue("Vertical camera drag produces positive pitch delta for downward drag", camDeltaY > 0.05f)
    }

    @Test
    fun `outdoor sections remove artificial side walls, support natural cliff falling, and render rich valley LOD scenery`() {
        val engine = GameEngine(LevelRegistry.defaultLevel)
        val world = engine.activeWorld3D!!

        // 1. Both left & right outdoor sides must contain rich vegetation, boulders, grass/flowers, and distant mountains/valleys
        val allSolids = world.chunks.flatMap { it.solids }
        val leftOutdoor = allSolids.filter { it.maxX <= -24f && it.minZ < 1450f }
        val rightOutdoor = allSolids.filter { it.minX >= 24f && it.minZ < 1450f }
        assertTrue("Left valley side must contain rich trees/terrain/foliage", leftOutdoor.size > 40)
        assertTrue("Right valley side must contain rich trees/terrain/foliage", rightOutdoor.size > 40)

        assertTrue("DETAIL LOD bushes/grass/flowers must be generated", allSolids.any { it.lodTier == RenderLodTier.DETAIL })
        assertTrue(
            "Wildflowers and grass tufts must populate outdoor areas",
            allSolids.any {
                it.material == BlockMaterial3D.FLOWER_GOLD ||
                    it.material == BlockMaterial3D.FLOWER_CRIMSON ||
                    it.material == BlockMaterial3D.FERN_GREEN
            }
        )
        assertTrue(
            "Distant mountain & valley vista LOD chunks must surround Level 1",
            world.distantVistaChunks.any { chunk ->
                chunk.solids.any { it.material == BlockMaterial3D.DISTANT_MOUNTAIN || it.material == BlockMaterial3D.SNOW_CAP }
            }
        )

        // 2. Verify NO continuous artificial side walls block the upper trail (z=115..200) or Broken Bridge (z=725..760) or Final Summit (z=2350..2470)
        // Walking/running laterally past unprotected edges must naturally fall under 3D gravity!
        // Test A: Starting Camp upper trail right edge (x=18, z=155) -> fall off unprotected edge
        engine.playerController.reset(16.5f, 2.5f, 155f, (PI / 2.0).toFloat())
        val initialHp = engine.hp
        repeat(140) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveX = -1f, moveY = 0f, runHeld = true))
        }
        assertTrue(
            "Falling off unprotected outdoor edge in Section 1 must reduce HP / trigger pitfall respawn (hp=$initialHp -> ${engine.hp}, y=${engine.dragonY})",
            engine.hp < initialHp
        )

        // Test B: Broken Mountain Bridge unprotected side edge (z=740) -> falls and respawns at Checkpoint #1
        engine.playerController.reset(0f, 8.0f, 710f, 0f)
        engine.stepFrame(GameConstants.FIXED_DT, InputState())
        assertTrue(engine.hasActiveCheckpoint)
        engine.playerController.reset(5.5f, 8.0f, 740f, (PI / 2.0).toFloat())
        val hpBeforeBridgeFall = engine.hp
        repeat(140) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(moveX = -1f, runHeld = true))
        }
        assertTrue(
            "Falling off unprotected Broken Bridge edge must damage & respawn at Checkpoint #1",
            engine.hp < hpBeforeBridgeFall || engine.isDead
        )

        // Test C: Final Summit Arena side edge (z=2395, x=27) -> no continuous side wall blocking lateral fall
        val engineSummit = GameEngine(LevelRegistry.defaultLevel)
        engineSummit.playerController.reset(26.5f, 20.0f, 2395f, (PI / 2.0).toFloat())
        val hpBeforeSummitFall = engineSummit.hp
        repeat(160) {
            engineSummit.stepFrame(GameConstants.FIXED_DT, InputState(moveX = -1f, runHeld = true))
        }
        assertTrue(
            "Summit Arena edge between corner parapets must allow natural cliff fall",
            engineSummit.hp < hpBeforeSummitFall
        )

        // 3. Verify Section 5 Underground Temple remains enclosed indoor dungeon
        val indoorCeilingAt1600 = allSolids.any {
            it.minZ <= 1600f && it.maxZ >= 1600f && it.minY >= 20f && !it.decorativeOnly
        }
        assertTrue("Section 5 Underground Temple must retain its enclosed stone ceiling", indoorCeilingAt1600)
    }

    @Test
    fun `run button toggles reliably with slight finger drift under dynamic joystick and drives running speed`() {
        val vm = GameViewModel()
        vm.startGame()
        repeat(5) { vm.tick(GameConstants.FIXED_DT) }

        composeRule.setContent {
            DragonKingTheme {
                val isRunActive by vm.runInputActive.collectAsState()
                Box(modifier = Modifier.size(width = 800.dp, height = 400.dp)) {
                    GameTouchControls(
                        onLeftChanged = vm.inputController::setTouchLeft,
                        onRightChanged = vm.inputController::setTouchRight,
                        onJumpChanged = vm.inputController::setTouchJump,
                        onFireChanged = vm.inputController::setTouchFire,
                        controlsSettings = ControlsSettingsState(joystickMode = JoystickMode.DYNAMIC),
                        enabled = true,
                        onMoveVectorChanged = vm::setTouchMoveVector,
                        isRunActive = isRunActive,
                        onRunHeldChanged = vm::onTouchRunHeldChanged,
                        onRunToggle = vm::onToggleTouchRun
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertFalse(vm.runInputActive.value)

        // Tap Run button with realistic thumb drift (~20px) -> must toggle Run ON
        composeRule.onNodeWithTag("run_button").performTouchInput {
            down(center)
            moveBy(Offset(18f, -20f))
            up()
        }
        composeRule.waitForIdle()
        assertTrue("Run button tap with slight finger drift must toggle Run ON", vm.runInputActive.value)

        // Drag dynamic joystick forward -> dragon runs at RUN_SPEED_3D
        composeRule.onNodeWithTag("joystick_pad").performTouchInput {
            down(center)
            moveBy(Offset(0f, -45f))
        }
        repeat(35) { vm.tick(GameConstants.FIXED_DT) }
        assertTrue("Engine must report isRunning = true when Run is toggled ON", vm.engine.isRunning)
        val runSpeed = hypot(vm.engine.playerController.vx, vm.engine.playerController.vz)
        assertTrue(
            "Expected speed near RUN_SPEED_3D (${GameConstants.RUN_SPEED_3D}), got $runSpeed",
            runSpeed > GameConstants.WALK_SPEED_3D + 5f
        )
        composeRule.onNodeWithTag("joystick_pad").performTouchInput { up() }

        // Second tap on Run button -> toggles Run OFF and restores WALK speed
        composeRule.onNodeWithTag("run_button").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()
        assertFalse("Second tap on Run button must toggle Run OFF", vm.runInputActive.value)
        composeRule.onNodeWithTag("joystick_pad").performTouchInput {
            down(center)
            moveBy(Offset(0f, -45f))
        }
        repeat(35) { vm.tick(GameConstants.FIXED_DT) }
        assertFalse("Engine must report isRunning = false when Run is toggled OFF", vm.engine.isRunning)
        composeRule.onNodeWithTag("joystick_pad").performTouchInput { up() }
    }
}
