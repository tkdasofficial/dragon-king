package com.dragonking.android

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GameplayEvent
import com.dragonking.android.core.HudAbilitySlotSnapshot
import com.dragonking.android.core.InputController
import com.dragonking.android.core.InputState
import com.dragonking.android.entities.dragons.DragonAbilityRegistry
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyAiState
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.ControlsSettingsState
import com.dragonking.android.settings.CustomHudLayout
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.settings.HudElementId
import com.dragonking.android.settings.SettingsCategory
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.CustomHudEditorOverlay
import com.dragonking.android.ui.GameTouchControls
import com.dragonking.android.ui.SettingsWindowOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DragonAbilitiesAndHudTest {

    @get:Rule
    val composeRule = createComposeRule()

    /**
     * Creates a 3D sandbox GameEngine with the dragon rotated to face +X (yaw = +PI/2)
     * and settled motionless so 3D flames travel along +X at z ≈ 0.
     */
    private fun makeDragonFacingPlusXEngine(): GameEngine {
        return GameEngine().also { eng ->
            // With camYaw = 0, moveX = -1 steers along +X (yaw = +PI/2)
            repeat(35) { eng.stepFrame(GameConstants.FIXED_DT, InputState(moveX = -1f)) }
            repeat(30) { eng.stepFrame(GameConstants.FIXED_DT, InputState()) }
        }
    }

    private fun makeDummyEnemy(
        id: Int,
        x: Float,
        y: Float,
        hp: Int = 20,
        patrolMinX: Float = -500f,
        patrolMaxX: Float = 500f
    ): BasicEnemy = BasicEnemy(
        id = id,
        x = x,
        y = y,
        startX = x,
        patrolMinX = patrolMinX,
        patrolMaxX = patrolMaxX,
        facingRight = false,
        hp = hp,
        maxHp = hp,
        config = EnemyConfig(
            patrolSpeed = 0f,
            chaseSpeed = 0f,
            searchSpeed = 0f,
            lungeSpeed = 0f,
            canDefend = false,
            maxHp = hp
        )
    )

    @Test
    fun `all 3 Red Dragon abilities are unlocked from start without progression gating`() {
        val profile = DragonAbilityRegistry.RED_DRAGON_PROFILE
        assertEquals(3, profile.unlockedAbilities.size)
        assertTrue(profile.unlockedAbilities.all { it.unlockedFromStart })
        assertEquals(
            listOf("normal_fire_breath", "tail_swipe", "dragon_fire_blast"),
            profile.unlockedAbilities.map { it.id }
        )

        val engine = GameEngine()
        val hud = engine.getHudSnapshot()
        assertEquals(3, hud.abilitySlots.size)
        assertEquals(0f, hud.abilitySlots[0].cooldownTotal, 0.001f)
        assertEquals(1.0f, hud.abilitySlots[1].cooldownTotal, 0.001f)
        assertEquals(5.0f, hud.abilitySlots[2].cooldownTotal, 0.001f)
    }

    @Test
    fun `normal fire breath fires continuously without cooldown and honors controlled hit interval`() {
        val engine = makeDragonFacingPlusXEngine()
        // Place enemy directly ahead of dragon mouth along +X at z = 0
        val enemy = makeDummyEnemy(
            id = 1,
            x = engine.dragonX + 22f,
            y = 4f,
            hp = 20
        )
        engine.enemies.add(enemy)

        // Hold normal fire continuously for 0.60s (36 frames).
        // Hit interval is 0.24s, so it must NOT deal 36 damage; only controlled ~2-3 hits!
        repeat(36) {
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(fireHeld = true, fireJustPressed = (it == 0))
            )
        }
        val damageDealt = 20 - enemy.hp
        assertTrue("Normal fire should damage enemy within 3D range (damage=$damageDealt)", damageDealt in 1..4)
        assertEquals(0f, engine.getHudSnapshot().abilitySlots[0].cooldownRemaining, 0.001f)
    }

    @Test
    fun `tail swipe performs rigged 360 tail orbit, enforces 1s cooldown, and hits enemies front and behind with knockback`() {
        val model = RedDragonModel()
        model.tailSwipe(GameConstants.TAIL_SWIPE_DURATION)
        var maxTailYaw = 0f
        repeat(24) {
            model.step(dt = 1f / 60f, walking = false, mouthOpen = false, attacking = false, walkSpeed = 0f)
            maxTailYaw = maxOf(maxTailYaw, model.tailOrbitYaw)
        }
        assertTrue("Rigged tail must sweep nearly full 360 degrees (maxYaw=$maxTailYaw)", maxTailYaw > (PI.toFloat() * 1.85f))

        val engine = GameEngine()
        val startX = engine.dragonX
        val behindEnemy = makeDummyEnemy(id = 10, x = startX - 15f, y = 0f, hp = 5)
        val frontEnemy = makeDummyEnemy(id = 11, x = startX + 7f, y = 0f, hp = 5)
        engine.enemies.add(behindEnemy)
        engine.enemies.add(frontEnemy)

        val events = mutableListOf<GameplayEvent>()
        engine.drainEvents(events)
        events.clear()

        // Trigger Tail Swipe (slot 1)
        engine.stepFrame(
            GameConstants.FIXED_DT,
            InputState(abilityHeldMask = (1 shl 1), abilityJustPressedMask = (1 shl 1))
        )
        engine.drainEvents(events)
        assertTrue(events.any { it is GameplayEvent.PlayerTailSwiped })
        assertEquals("Dragon position must not teleport during Tail Swipe", startX, engine.dragonX, 0.001f)
        assertEquals(5 - GameConstants.TAIL_SWIPE_DAMAGE, behindEnemy.hp)
        assertEquals(5 - GameConstants.TAIL_SWIPE_DAMAGE, frontEnemy.hp)
        assertEquals(BasicEnemyAiState.HIT, behindEnemy.aiState)
        assertEquals(BasicEnemyAiState.HIT, frontEnemy.aiState)
        assertTrue("Behind enemy must receive negative away-knockback velocity", behindEnemy.vx < -20f)
        assertTrue("Front enemy must receive positive away-knockback velocity", frontEnemy.vx > 20f)

        // Attempt immediate re-trigger while on 1.0s cooldown -> must be blocked
        val hpBeforeCooldownAttempt = frontEnemy.hp
        events.clear()
        engine.stepFrame(
            GameConstants.FIXED_DT,
            InputState(abilityHeldMask = (1 shl 1), abilityJustPressedMask = (1 shl 1))
        )
        engine.drainEvents(events)
        assertFalse("Tail Swipe must stay on 1s cooldown", events.any { it is GameplayEvent.PlayerTailSwiped })
        assertEquals(hpBeforeCooldownAttempt, frontEnemy.hp)

        // Advance past 1.0s cooldown -> Tail Swipe becomes ready again
        repeat(60) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertEquals(0f, engine.getHudSnapshot().abilitySlots[1].cooldownRemaining, 0.001f)
    }

    @Test
    fun `dragon fire blast has exact 2x range, exact 3x base damage, and 5s cooldown`() {
        assertEquals(GameConstants.FIRE_RANGE_X * 2f, GameConstants.FIRE_BLAST_RANGE_X, 0.001f)
        assertEquals(GameConstants.NORMAL_FIRE_DAMAGE * 3, GameConstants.FIRE_BLAST_DAMAGE)
        assertEquals(5.0f, GameConstants.FIRE_BLAST_COOLDOWN, 0.001f)

        val engine = makeDragonFacingPlusXEngine()
        // Beyond Normal Fire Breath (34u from mouth), well within Fire Blast (68u from mouth)
        val farEnemy = makeDummyEnemy(
            id = 20,
            x = engine.dragonX + 54f,
            y = 4f,
            hp = 10
        )
        engine.enemies.add(farEnemy)

        // Hold normal fire for 0.6s -> must NOT reach farEnemy beyond 1x range
        repeat(36) {
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(fireHeld = true, fireJustPressed = (it == 0))
            )
        }
        assertEquals("Normal Fire Breath must NOT hit beyond 1x range", 10, farEnemy.hp)

        // Trigger Dragon Fire Blast (slot 2) -> must reach 2x range and deal exact 3x base damage (3)
        val events = mutableListOf<GameplayEvent>()
        engine.drainEvents(events)
        events.clear()
        engine.stepFrame(
            GameConstants.FIXED_DT,
            InputState(abilityHeldMask = (1 shl 2), abilityJustPressedMask = (1 shl 2))
        )
        repeat(35) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState())
        }
        engine.drainEvents(events)
        assertTrue(events.any { it is GameplayEvent.PlayerFireBlasted })
        assertEquals(
            "Fire Blast must deal exact 3x Normal Fire damage (${GameConstants.FIRE_BLAST_DAMAGE}) at extended 3D range",
            10 - GameConstants.FIRE_BLAST_DAMAGE,
            farEnemy.hp
        )

        val blastCdAfterHalfSec = engine.getHudSnapshot().abilitySlots[2].cooldownRemaining
        assertTrue("5s cooldown must still be >4s active after 0.6s (got $blastCdAfterHalfSec)", blastCdAfterHalfSec > 4.0f)

        // Attempting re-cast at 2.0s must be ignored
        events.clear()
        repeat(90) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        engine.stepFrame(
            GameConstants.FIXED_DT,
            InputState(abilityHeldMask = (1 shl 2), abilityJustPressedMask = (1 shl 2))
        )
        engine.drainEvents(events)
        assertFalse("Fire Blast must not re-fire before 5s cooldown completes", events.any { it is GameplayEvent.PlayerFireBlasted })

        // Finish remaining ~3s cooldown -> becomes ready
        repeat(200) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertEquals(0f, engine.getHudSnapshot().abilitySlots[2].cooldownRemaining, 0.001f)
    }

    @Config(qualifiers = "w800dp-h480dp-land")
    @Test
    fun `3D HUD renders bottom-left joystick, run button, right-half camera drag zone, jump, and dynamic ability slots`() {
        val redSlots = DragonAbilityRegistry.RED_DRAGON_PROFILE.unlockedAbilities.map {
            HudAbilitySlotSnapshot(
                abilityId = it.id,
                slotIndex = it.slotIndex,
                name = it.name,
                iconKind = it.iconKind,
                cooldownTotal = it.cooldownSeconds,
                cooldownRemaining = if (it.slotIndex == 2) 3.4f else 0f
            )
        }

        var lastMoveVec = 0f to 0f
        var runHeldSeen = false
        var runToggleCount = 0
        var cameraDeltaYawSum = 0f
        var cameraDeltaPitchSum = 0f
        var jumpCount = 0
        var fireBlastActive = false
        var activeProfile by mutableStateOf(redSlots)

        composeRule.setContent {
            GameTouchControls(
                onLeftChanged = {},
                onRightChanged = {},
                onJumpChanged = { if (it) jumpCount++ },
                onFireChanged = {},
                controlsSettings = ControlsSettingsState(),
                enabled = true,
                abilitySlots = activeProfile,
                onAbilityChanged = { slot, pressed ->
                    if (slot == 2 && pressed) fireBlastActive = true
                },
                onMoveVectorChanged = { mx, my -> lastMoveVec = mx to my },
                isRunActive = false,
                onRunHeldChanged = { if (it) runHeldSeen = true },
                onRunToggle = { runToggleCount++ },
                onCameraRotate = { dYaw, dPitch ->
                    cameraDeltaYawSum += dYaw
                    cameraDeltaPitchSum += dPitch
                }
            )
        }

        // Left: virtual joystick + separate Run button; Right: camera drag zone, jump button, 3 ability slots
        composeRule.onNodeWithTag("joystick_pad").assertExists()
        composeRule.onNodeWithTag("run_button").assertExists()
        composeRule.onNodeWithTag("camera_drag_zone").assertExists()
        composeRule.onNodeWithTag("jump_button").assertExists()
        composeRule.onNodeWithTag("ability_slot_1").assertExists()
        composeRule.onNodeWithTag("ability_slot_2").assertExists()
        composeRule.onNodeWithTag("ability_slot_3").assertExists()
        composeRule.onNodeWithTag("ability_slot_4").assertDoesNotExist()
        composeRule.onNodeWithTag("ability_slot_5").assertDoesNotExist()
        composeRule.onNodeWithTag("ability_slot_6").assertDoesNotExist()

        // Drag joystick diagonally up-right -> updates analog 360 vector cleanly
        composeRule.onNodeWithTag("joystick_pad").performTouchInput {
            down(pointerId = 1, center)
            moveBy(pointerId = 1, Offset(width * 0.35f, -height * 0.35f))
        }
        assertTrue("Diagonal joystick drag should produce positive X (got ${lastMoveVec.first})", lastMoveVec.first > 0.3f)
        assertTrue("Diagonal joystick drag should produce positive forward Y (got ${lastMoveVec.second})", lastMoveVec.second > 0.3f)
        composeRule.onNodeWithTag("joystick_pad").performTouchInput {
            up(pointerId = 1)
        }
        assertEquals(0f, lastMoveVec.first, 0.001f)
        assertEquals(0f, lastMoveVec.second, 0.001f)

        // Tap Run button -> triggers hold & tap-toggle cleanly
        composeRule.onNodeWithTag("run_button").performTouchInput {
            down(pointerId = 4, center)
            up(pointerId = 4)
        }
        assertTrue("Run button hold should trigger onRunHeldChanged(true)", runHeldSeen)
        assertEquals("Quick tap on Run button should toggle run state", 1, runToggleCount)

        // Drag on right-half camera zone -> emits yaw & pitch rotation deltas
        composeRule.onNodeWithTag("camera_drag_zone").performTouchInput {
            down(pointerId = 5, Offset(width * 0.25f, height * 0.35f))
            moveBy(pointerId = 5, Offset(80f, -45f))
            up(pointerId = 5)
        }
        assertTrue("Horizontal drag should emit yaw delta ($cameraDeltaYawSum)", abs(cameraDeltaYawSum) > 0.05f)
        assertTrue("Vertical drag should emit pitch delta ($cameraDeltaPitchSum)", abs(cameraDeltaPitchSum) > 0.05f)

        // Cooldown text displays on ability 3 while jump & abilities remain interactive
        composeRule.onNodeWithTag("ability_cooldown_3").assertExists()
        composeRule.onNodeWithTag("jump_button").performTouchInput {
            down(pointerId = 2, center)
            up(pointerId = 2)
        }
        assertEquals(1, jumpCount)

        composeRule.onNodeWithTag("ability_slot_3").performTouchInput {
            down(pointerId = 3, center)
            up(pointerId = 3)
        }
        assertTrue(fireBlastActive)

        // Dynamically switch to 6-ability character profile -> all 6 slots render cleanly
        activeProfile = DragonAbilityRegistry.profileWithUnlockedCount(unlockedCount = 6).unlockedAbilities.map {
            HudAbilitySlotSnapshot(
                abilityId = it.id,
                slotIndex = it.slotIndex,
                name = it.name,
                iconKind = it.iconKind,
                cooldownTotal = it.cooldownSeconds,
                cooldownRemaining = 0f
            )
        }
        composeRule.waitForIdle()
        for (slotNum in 1..6) {
            composeRule.onNodeWithTag("ability_slot_$slotNum").assertExists()
        }

        // Dynamically switch to 1-ability profile -> only slot 1 visible, slots 2..6 hidden
        activeProfile = activeProfile.take(1)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ability_slot_1").assertExists()
        for (slotNum in 2..6) {
            composeRule.onNodeWithTag("ability_slot_$slotNum").assertDoesNotExist()
        }
    }

    @Config(qualifiers = "w800dp-h480dp-land")
    @Test
    fun `HUD editor displays only slot numbers 1 to 6 without attack names and customizes Pause, Move Left, Move Right, Jump, and Slots 1 to 6`() {
        var savedLayout: CustomHudLayout? = null
        composeRule.setContent {
            CustomHudEditorOverlay(
                initialLayout = CustomHudLayout(),
                controlMode = ControlMode.BUTTONS,
                onSave = { savedLayout = it },
                onCancel = {}
            )
        }

        composeRule.onNodeWithTag("hud_editor_item_pause").assertExists()
        composeRule.onNodeWithTag("hud_editor_item_move_left").assertExists()
        composeRule.onNodeWithTag("hud_editor_item_move_right").assertExists()
        composeRule.onNodeWithTag("hud_editor_item_jump").assertExists()
        for (n in 1..6) {
            composeRule.onNodeWithTag("hud_editor_item_ability_$n").assertExists()
            composeRule.onNodeWithTag("hud_editor_slot_number_$n", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithText(n.toString(), useUnmergedTree = true).assertExists()
        }

        composeRule.onNodeWithText("Normal Fire Breath", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Tail Swipe", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Dragon Fire Blast", substring = true, ignoreCase = true).assertDoesNotExist()

        composeRule.onNodeWithTag("hud_editor_item_ability_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SLOT 2").assertExists()
        composeRule.onNodeWithTag("hud_scale_plus").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hud_editor_item_move_right").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("MOVE RIGHT").assertExists()
        composeRule.onNodeWithTag("hud_scale_minus").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hud_editor_save").performClick()
        composeRule.waitForIdle()

        val layout = savedLayout
        assertNotNull(layout)
        assertTrue("Slot 2 scale should increase above 1.0", layout!!.get(HudElementId.ABILITY_2).scale > 1.0f)
        assertTrue("Move Right scale should decrease below 1.0", layout.get(HudElementId.MOVE_RIGHT).scale < 1.0f)
    }

    @Config(qualifiers = "w800dp-h480dp-land")
    @Test
    fun `control opacity slider updates state and persists across SettingsRepository`() {
        var settings by mutableStateOf(GameSettings())
        composeRule.setContent {
            SettingsWindowOverlay(
                settings = settings,
                activeCategory = SettingsCategory.CONTROLS,
                onSelectCategory = {},
                onClose = {},
                onOpenHudEditor = {},
                onControlModeChange = {},
                onJoystickModeChange = {},
                onJumpInputModeChange = {},
                onViewDistanceChange = {},
                onControlOpacityChange = { opacity ->
                    settings = settings.copy(controls = settings.controls.copy(controlOpacity = opacity))
                },
                onResetControls = {},
                onGraphicsQualityChange = {},
                onTargetFpsChange = {},
                onShadowsEnabledChange = {},
                onMasterSoundChange = {},
                onMasterVolumeChange = {},
                onSoundChannelToggle = { _, _ -> },
                onSoundChannelVolume = { _, _ -> },
                onMasterVibrationChange = {},
                onVibrationIntensityChange = {},
                onVibrationEventToggle = { _, _ -> },
                onMasterNotificationsChange = {},
                onNotificationTypeToggle = { _, _ -> }
            )
        }

        composeRule.onNodeWithTag("ctrl_opacity_minus").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0.80f, settings.controls.controlOpacity, 0.01f)

        val prefs = mutablePreferencesOf()
        SettingsRepository.encode(prefs, settings)
        val restored = SettingsRepository.decode(prefs)
        assertEquals(0.80f, restored.controls.controlOpacity, 0.01f)
    }

    @Test
    fun `InputController handles simultaneous 3D movement, run, camera delta, jump, and multi-slot ability triggers cleanly`() {
        val controller = InputController()
        controller.setTouchMoveVector(0.6f, 0.8f)
        controller.setTouchRunHeld(true)
        controller.addCameraRotationDelta(0.12f, -0.05f)
        controller.setTouchJump(true)
        controller.setTouchAbility(1, true)
        controller.setTouchAbility(2, true)

        val frame1 = controller.consumeFrameInput()
        assertEquals(0.6f, frame1.moveX, 0.001f)
        assertEquals(0.8f, frame1.moveY, 0.001f)
        assertTrue(frame1.runHeld)
        assertEquals(0.12f, frame1.cameraDeltaYawRad, 0.0001f)
        assertEquals(-0.05f, frame1.cameraDeltaPitchRad, 0.0001f)
        assertTrue(frame1.jumpHeld)
        assertTrue(frame1.jumpJustPressed)
        assertTrue(frame1.isAbilityHeld(1))
        assertTrue(frame1.isAbilityJustPressed(1))
        assertTrue(frame1.isAbilityHeld(2))
        assertTrue(frame1.isAbilityJustPressed(2))

        val frame2 = controller.consumeFrameInput()
        assertEquals("One-shot camera deltas must drain per frame", 0f, frame2.cameraDeltaYawRad, 0.0001f)
        assertEquals(0f, frame2.cameraDeltaPitchRad, 0.0001f)
        assertFalse(frame2.jumpJustPressed)
        assertFalse(frame2.isAbilityJustPressed(1))
        assertFalse(frame2.isAbilityJustPressed(2))

        controller.toggleTouchRun()
        assertTrue(controller.touchRunToggled)
        controller.clearAll()
        val frame3 = controller.consumeFrameInput()
        assertEquals(0f, frame3.moveX, 0.0001f)
        assertEquals(0f, frame3.moveY, 0.0001f)
        assertFalse(frame3.runHeld)
        assertFalse(frame3.isAbilityHeld(1))
        assertFalse(frame3.isAbilityHeld(2))
    }
}
