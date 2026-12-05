package com.dragonking.android

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputState
import com.dragonking.android.entities.dragons.DragonAbilityRegistry
import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.entities.dragons.reddragon.RedDragon3DMesh
import com.dragonking.android.entities.dragons.reddragon.RedDragon3DRenderMode
import com.dragonking.android.entities.dragons.reddragon.RedDragonBoneHierarchy
import com.dragonking.android.entities.dragons.reddragon.RedDragonConstants
import com.dragonking.android.entities.dragons.reddragon.RedDragonGlRenderer
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.dragons.reddragon.RedDragonNative3DStageView
import com.dragonking.android.entities.dragons.reddragon.RedDragonOffscreenPortraitRenderer
import com.dragonking.android.entities.dragons.reddragon.RedDragonPoseSnapshot
import com.dragonking.android.entities.dragons.reddragon.RedDragonRenderSnapshot
import com.dragonking.android.entities.dragons.reddragon.RedDragonRigData
import com.dragonking.android.entities.dragons.reddragon.RedDragonSnapshotUpdater
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.ui.LiveEmbeddedDragonStage
import com.dragonking.android.ui.RedDragonVoxelPortrait
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RedDragon3DMigrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `procedural 3D mesh buffers have valid outward normals and indexed triangles`() {
        assertEquals(24, RedDragon3DMesh.UNIT_CUBE_VERTEX_COUNT)
        assertEquals(36, RedDragon3DMesh.UNIT_CUBE_INDEX_COUNT)
        assertEquals(24 * 6, RedDragon3DMesh.UNIT_CUBE_VERTICES.size)
        assertEquals(36, RedDragon3DMesh.UNIT_CUBE_INDICES.size)

        // Verify all cube vertex normals are unit length and indices within bounds
        val verts = RedDragon3DMesh.UNIT_CUBE_VERTICES
        for (v in 0 until RedDragon3DMesh.UNIT_CUBE_VERTEX_COUNT) {
            val base = v * RedDragon3DMesh.FLOATS_PER_VERTEX
            val nx = verts[base + 3]
            val ny = verts[base + 4]
            val nz = verts[base + 5]
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            assertEquals(1f, len, 1e-4f)
        }
        for (idx in RedDragon3DMesh.UNIT_CUBE_INDICES) {
            assertTrue(idx.toInt() in 0 until RedDragon3DMesh.UNIT_CUBE_VERTEX_COUNT)
        }

        // Verify shadow disc and tail-swipe orbital ring procedural buffers
        assertTrue(RedDragon3DMesh.DISC_INDICES.size == 24 * 3)
        assertTrue(RedDragon3DMesh.RING_INDICES.size == 32 * 6)
        assertEquals(RedDragon3DMesh.UNIT_CUBE_VERTICES.size, RedDragon3DMesh.createUnitCubeVertexBuffer().capacity())
        assertEquals(RedDragon3DMesh.UNIT_CUBE_INDICES.size, RedDragon3DMesh.createUnitCubeIndexBuffer().capacity())
        assertTrue(RedDragon3DMesh.RIG_BOX_COUNT > 40)
    }

    @Test
    fun `tail segments, wings, legs, and head remain physically connected across all animation states`() {
        val model = RedDragonModel()
        val bones = RedDragonBoneHierarchy()
        val pose = RedDragonPoseSnapshot()

        fun assertJointConnectivity() {
            pose.copyFrom(model)
            bones.evaluate(pose)

            // Tail waist anchored to body spine at (0, 6.8, 0)
            val distBodyToWaist = RedDragonBoneHierarchy.originDistance(bones.matBody, bones.matTailWaist)
            assertEquals(6.8f, distBodyToWaist, 1e-3f)

            // Tail[0] anchored at z=-3.4 from tail waist
            val distWaistToTail0 = RedDragonBoneHierarchy.originDistance(bones.matTailWaist, bones.matTail[0])
            assertEquals(3.4f, distWaistToTail0, 1e-3f)

            // Tail[0] -> Tail[1] -> Tail[2] -> Tail[3] -> TailTip stay fixed segment distances
            val d01 = RedDragonBoneHierarchy.originDistance(bones.matTail[0], bones.matTail[1])
            val d12 = RedDragonBoneHierarchy.originDistance(bones.matTail[1], bones.matTail[2])
            val d23 = RedDragonBoneHierarchy.originDistance(bones.matTail[2], bones.matTail[3])
            val d3t = RedDragonBoneHierarchy.originDistance(bones.matTail[3], bones.matTailTip)
            assertEquals(sqrt(0.65f * 0.65f + 4f), d01, 1e-3f)
            assertEquals(sqrt(0.15f * 0.15f + 4f), d12, 1e-3f)
            assertEquals(sqrt(0.15f * 0.15f + 4f), d23, 1e-3f)
            assertEquals(sqrt(0.15f * 0.15f + 4f), d3t, 1e-3f)

            // Wings & head stay attached to torso offsets
            val wingDist = RedDragonBoneHierarchy.originDistance(bones.matBody, bones.matWingL)
            assertEquals(sqrt(2.8f * 2.8f + 10.6f * 10.6f + 2f * 2f), wingDist, 1e-3f)
            val headDist = RedDragonBoneHierarchy.originDistance(bones.matBody, bones.matHead)
            assertEquals(sqrt(11.6f * 11.6f + 1.6f * 1.6f), headDist, 1e-3f)
        }

        // 1. Idle state
        repeat(20) {
            model.step(0.016f, walking = false, mouthOpen = false, attacking = false)
        }
        assertJointConnectivity()

        // 2. Running/Walking state
        repeat(20) {
            model.step(0.016f, walking = true, mouthOpen = false, attacking = false, walkSpeed = 1.2f)
        }
        assertTrue(model.walkAmt > 0.5f)
        assertJointConnectivity()

        // 3. Jumping & Double Jump Boost state
        repeat(10) {
            model.step(0.016f, walking = false, mouthOpen = false, attacking = false, airborne = true, doubleJumpBoost = 0.25f)
        }
        assertTrue(model.lastFlapAmplitude > 0.6f)
        assertJointConnectivity()

        // 4. Falling -> Landing
        repeat(10) {
            model.step(0.016f, walking = false, mouthOpen = false, attacking = false, airborne = true, doubleJumpBoost = 0f)
        }
        repeat(10) {
            model.step(0.016f, walking = false, mouthOpen = false, attacking = false, airborne = false, doubleJumpBoost = 0f)
        }
        assertJointConnectivity()

        // 5. Normal Fire Breath
        model.fire(0.28f)
        repeat(12) {
            model.step(0.016f, walking = false, mouthOpen = true, attacking = true)
        }
        assertTrue(model.jaw > RedDragonConstants.JAW_OPEN * 0.5f)
        assertTrue(model.fireCubes.any { it.active })
        assertJointConnectivity()

        // 6. 360-degree Tail Swipe orbit (assert segments stay physically connected mid-orbit)
        model.tailSwipe(0.36f)
        var maxTailOrbit = 0f
        repeat(18) {
            model.step(0.018f, walking = false, mouthOpen = false, attacking = false)
            maxTailOrbit = maxOf(maxTailOrbit, model.tailOrbitYaw)
            assertJointConnectivity()
        }
        assertTrue("Expected tailOrbitYaw to sweep beyond PI during orbit (max=$maxTailOrbit)", maxTailOrbit > PI.toFloat())

        // 7. Powerful Fire Blast
        model.fireBlast(0.45f)
        repeat(12) {
            model.step(0.016f, walking = false, mouthOpen = true, attacking = true)
        }
        assertTrue(model.jawRotX > RedDragonConstants.JAW_OPEN * 1.1f)
        assertJointConnectivity()
    }

    @Test
    fun `normal matrix 3x3 preserves outward normal orientation under non-uniform scale and negative reflection`() {
        val m = FloatArray(16)
        val n3 = FloatArray(9)
        RedDragonBoneHierarchy.setIdentity(m)
        RedDragonBoneHierarchy.scale(m, 3f, -0.35f, 2f) // Mirror reflection Y < 0
        RedDragonBoneHierarchy.computeNormalMatrix3x3(m, n3)

        // With cofactor-transpose (positive multiple of M^{-T}), scaling by (3, -0.35, 2)
        // maps local +X -> +X (>0), mirrored local +Y -> -Y (<0), and local +Z -> +Z (>0).
        assertTrue(n3[0] > 0f)
        assertEquals(0f, n3[3], 1e-4f)
        assertTrue(n3[4] < 0f)
        assertEquals(0f, n3[5], 1e-4f)
        assertTrue(n3[8] > 0f)
    }

    @Test
    fun `red dragon identity, 3 abilities, and gameplay ability triggers remain intact`() {
        val engine = GameEngine()
        assertEquals("red-dragon", engine.activeDragonDescriptor.id)
        assertEquals(DragonRegistry.RED_DRAGON, engine.activeDragonDescriptor)

        val profile = DragonAbilityRegistry.forDragon("red-dragon")
        assertEquals(3, profile.unlockedAbilities.size)
        assertEquals("normal_fire_breath", profile.unlockedAbilities[0].id)
        assertEquals("tail_swipe", profile.unlockedAbilities[1].id)
        assertEquals("dragon_fire_blast", profile.unlockedAbilities[2].id)

        // Trigger all 3 abilities cleanly via GameEngine input API
        engine.stepFrame(
            GameConstants.FIXED_DT,
            InputState(fireHeld = true, fireJustPressed = true),
            virtualWidth = 360
        )
        assertTrue(engine.fireTimer > 0f)

        engine.stepFrame(
            GameConstants.FIXED_DT,
            InputState(abilityHeldMask = (1 shl 1), abilityJustPressedMask = (1 shl 1)),
            virtualWidth = 360
        )
        assertTrue(engine.tailSwipeTimer > 0f)

        engine.stepFrame(
            GameConstants.FIXED_DT,
            InputState(abilityHeldMask = (1 shl 2), abilityJustPressedMask = (1 shl 2)),
            virtualWidth = 360
        )
        assertTrue(engine.fireBlastTimer > 0f)
    }

    @Test
    fun `native 3D snapshot updater aligns gameplay and lobby viewports without PixelRenderer`() {
        val engine = GameEngine()
        val snapshot = RedDragonRenderSnapshot()
        val settings = GraphicsSettingsState().withPreset(GraphicsQuality.HD)

        RedDragonSnapshotUpdater.fillGameplaySnapshot(
            target = snapshot,
            engine = engine,
            surfaceWidth = 1280,
            surfaceHeight = 720,
            viewDistance = ViewDistance.NORMAL,
            graphicsSettings = settings,
            dynamicResolutionScale = 1.0f
        )
        assertEquals(RedDragon3DRenderMode.GAMEPLAY, snapshot.mode)
        assertTrue(snapshot.feetU in 0f..1f)
        assertTrue(snapshot.feetV in 0f..1f)
        assertTrue(snapshot.viewportDrawWidth > 0f && snapshot.viewportDrawHeight > 0f)

        RedDragonSnapshotUpdater.fillLobbySnapshot(
            target = snapshot,
            dragonModel = engine.dragonModel,
            surfaceWidth = 1280,
            surfaceHeight = 720,
            dragonYawRad = 1.25f,
            stageCenterXRatio = 0.44f,
            animTime = 1.5f,
            cosmeticAuraId = PlayerCatalog.COSMETIC_EMBER_AURA,
            graphicsSettings = settings,
            dynamicResolutionScale = 1.0f
        )
        assertEquals(RedDragon3DRenderMode.LOBBY_HERO, snapshot.mode)
        assertEquals(0.44f, snapshot.feetU, 1e-4f)
        assertEquals(1.25f, snapshot.yawRad, 1e-4f)
        assertTrue(snapshot.hasEmberAura)
    }

    @Test
    fun `PixelRenderer split background, stage-only lobby, and foreground passes execute cleanly`() {
        val engine = GameEngine()
        val renderer = PixelRenderer()
        val bmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        renderer.renderLobbyStageOnly(
            engine = engine,
            targetCanvas = canvas,
            targetWidth = 640,
            targetHeight = 360,
            stageCenterXRatio = 0.5f,
            cosmeticAuraId = PlayerCatalog.COSMETIC_EMBER_AURA
        )
        renderer.renderWorldBackground(engine, canvas, 640, 360)
        renderer.renderWorldForeground(engine, canvas, 640, 360)

        assertTrue(renderer.virtualWidth >= GameConstants.MIN_VIRTUAL_WIDTH)
        assertNotEquals(0, RedDragonRigData.headBoxes.size)
        bmp.recycle()
    }

    @Test
    fun `native 3D composables mount and dispose cleanly under Robolectric`() {
        val engine = GameEngine()
        val tickState = mutableLongStateOf(1L)

        composeRule.setContent {
            RedDragonVoxelPortrait(yawRad = RedDragonGlRenderer.HERO_YAW)
            LiveEmbeddedDragonStage(
                dragonModel = engine.dragonModel,
                dragonYawRad = RedDragonGlRenderer.HERO_YAW,
                animTime = 0.5f,
                cosmeticAppearanceId = PlayerCatalog.COSMETIC_EMBER_AURA,
                onDragonDragStart = {},
                onDragonDrag = {},
                onDragonDragEnd = {}
            )
            RedDragonNative3DStageView(
                isLobbyMode = false,
                stageCenterXRatio = 0.5f,
                dragonYawRad = RedDragonGlRenderer.HERO_YAW,
                cosmeticAuraId = null,
                engine = engine,
                viewDistance = ViewDistance.NORMAL,
                graphicsSettings = GraphicsSettingsState(),
                dynamicResolutionScale = 1.0f,
                frameTickState = tickState
            )
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("red_dragon_inventory_3d_view").assertExists()
        composeRule.onNodeWithTag("red_dragon_3d_view").assertExists()

        // Safe offscreen portrait call when EGL_NO_DISPLAY in JVM environment
        val portrait = RedDragonOffscreenPortraitRenderer.renderPortraitBitmap(
            yawRad = RedDragonGlRenderer.HERO_YAW,
            graphicsSettings = GraphicsSettingsState()
        )
        assertFalse(portrait.isRecycled)
        portrait.recycle()
    }

    @Test
    fun `gameplay dragon root Y places standing feet and claws flush on terrain surface`() {
        val dragonScale = 0.24f
        val bones = RedDragonBoneHierarchy()
        val model = RedDragonModel()
        repeat(10) {
            model.step(0.016f, walking = false, mouthOpen = false, attacking = false)
        }
        val pose = RedDragonPoseSnapshot().apply { copyFrom(model) }

        for (groundY in listOf(0f, 8f, 24.5f)) {
            val rootMat = FloatArray(16)
            RedDragonBoneHierarchy.setIdentity(rootMat)
            RedDragonBoneHierarchy.translate(
                rootMat,
                0f,
                RedDragon3DMesh.computeRootWorldY(groundY, dragonScale),
                0f
            )
            RedDragonBoneHierarchy.rotateY(rootMat, 0.7f)
            RedDragonBoneHierarchy.scale(rootMat, dragonScale, dragonScale, dragonScale)
            bones.evaluate(pose, rootMat)

            var lowestFootWorldY = Float.POSITIVE_INFINITY
            for (legMat in listOf(bones.matLegL, bones.matLegR)) {
                for (box in RedDragonRigData.legBoxes) {
                    val boxMat = FloatArray(16)
                    legMat.copyInto(boxMat)
                    RedDragonBoneHierarchy.translate(boxMat, box.px, box.py, box.pz)
                    RedDragonBoneHierarchy.scale(boxMat, box.sx, box.sy, box.sz)
                    // Transform local -Y center bottom (0, -0.5, 0) -> column-major M * [0, -0.5, 0, 1]
                    val bottomY = boxMat[1] * 0f + boxMat[5] * (-0.5f) + boxMat[9] * 0f + boxMat[13]
                    if (bottomY < lowestFootWorldY) {
                        lowestFootWorldY = bottomY
                    }
                }
            }
            assertEquals(
                "Dragon standing claws/feet must touch groundY=$groundY",
                groundY,
                lowestFootWorldY,
                1e-3f
            )
        }
    }
}
