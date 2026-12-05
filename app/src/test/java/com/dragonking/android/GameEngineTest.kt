package com.dragonking.android

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputState
import com.dragonking.android.core.ParticleKind
import com.dragonking.android.core.TileType
import com.dragonking.android.core.calculateVictoryStars
import com.dragonking.android.entities.dragons.DragonRegistry
import com.dragonking.android.entities.dragons.reddragon.RedDragonColors
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer
import com.dragonking.android.graphics.SpriteAtlas
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.formatProfileDuration
import com.dragonking.android.ui.formatRunTimer
import com.dragonking.android.ui.waveSlotForIndex
import com.dragonking.android.world.LevelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

class GameEngineTest {

    @Test
    fun `dragon settles at 3D ground origin and steers forward, backward, left, right, and diagonally with natural body yaw`() {
        val engine = GameEngine()
        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertTrue("Dragon should rest on ground plane y = 0", engine.onGround)
        assertEquals(0f, engine.dragonY, 0.001f)

        // Forward (+Z)
        repeat(24) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveX = 0f, moveY = 1f)) }
        assertTrue("Forward input should move dragon in +Z (z=${engine.dragonZ})", engine.dragonZ > 4f)
        assertEquals("Forward body yaw should align with +Z (0 rad)", 0f, engine.dragonYawRad, 0.1f)

        // Backward (-Z) turns dragon around toward +-PI
        val zAfterForward = engine.dragonZ
        repeat(45) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveX = 0f, moveY = -1f)) }
        assertTrue("Backward input should reverse Z toward camera", engine.dragonZ < zAfterForward - 3f)
        assertTrue("Dragon body yaw should rotate toward -Z (|yaw|=${abs(engine.dragonYawRad)})", abs(engine.dragonYawRad) > 2.4f)

        // Diagonal up-right moves cleanly in both -X and +Z relative to cameraYaw = 0
        engine.resetLevel()
        repeat(30) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveX = 0.707f, moveY = 0.707f)) }
        assertTrue("Diagonal forward-right should move in +Z", engine.dragonZ > 3f)
        assertTrue("Diagonal forward-right should move right-of-camera (-X)", engine.dragonX < -3f)
        assertTrue("Dragon body yaw should point toward (-X, +Z) quadrant", engine.dragonYawRad < -0.5f && engine.dragonYawRad > -1.3f)
    }

    @Test
    fun `run button hold and tap-toggle accelerate movement speed over walking`() {
        val walkEng = GameEngine()
        repeat(45) { walkEng.stepFrame(GameConstants.FIXED_DT, InputState(moveY = 1f, runHeld = false)) }
        val walkDist = walkEng.dragonZ
        assertFalse(walkEng.isRunning)

        val runEng = GameEngine()
        repeat(45) { runEng.stepFrame(GameConstants.FIXED_DT, InputState(moveY = 1f, runHeld = true)) }
        val runDist = runEng.dragonZ
        assertTrue(runEng.isRunning)
        assertTrue("Running must cover substantially more distance than walking (walk=$walkDist, run=$runDist)", runDist > walkDist * 1.5f)

        // ViewModel Run toggle keeps running active while joystick provides directional input
        val vm = GameViewModel()
        vm.startGame()
        vm.onToggleTouchRun()
        assertTrue(vm.runInputActive.value)
        vm.setTouchMoveVector(0f, 1f)
        repeat(45) { vm.tick(GameConstants.FIXED_DT) }
        assertTrue("Toggled run should sustain running speed", vm.engine.isRunning)
        assertTrue("Toggled run should move farther in +Z", vm.engine.dragonZ > 10f)
    }

    @Test
    fun `camera yaw rotation aligns joystick forward vector with player view without jitter`() {
        val engine = GameEngine()
        // Rotate camera +90 degrees (+PI/2 rad -> camera looks toward +X)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(cameraDeltaYawRad = (PI / 2.0).toFloat()))
        assertEquals((PI / 2.0).toFloat(), engine.cameraYawRad, 0.001f)

        // Pushing joystick forward (moveY = +1f) should now move dragon along +X!
        repeat(30) { engine.stepFrame(GameConstants.FIXED_DT, InputState(moveX = 0f, moveY = 1f)) }
        assertTrue("Camera-relative forward at +90 deg yaw should advance +X (x=${engine.dragonX})", engine.dragonX > 6f)
        assertTrue("Side drift in Z should stay negligible (z=${engine.dragonZ})", abs(engine.dragonZ) < 0.1f)
    }

    @Test
    fun `fire breath spawns 3D flame particles along dragon orientation`() {
        val engine = GameEngine()
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        repeat(20) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(fireHeld = true, fireJustPressed = (it == 0)))
        }

        assertTrue("Fire timer should be active", engine.fireTimer > 0f)
        val activeFlames = engine.particles.filter { it.active && it.kind == ParticleKind.FLAME }
        assertTrue("Fire breath should spawn active 3D FLAME particles", activeFlames.isNotEmpty())
        assertTrue("Flames emitted at default +Z facing should travel in +Z", activeFlames.any { it.vz > 40f && it.y > 5f })
    }

    @Test
    fun `ambient mouth cycle opens periodically with non-lethal sparks and closes again`() {
        val engine = GameEngine()
        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertFalse("Mouth starts closed", engine.ambientMouthOpen)

        repeat(100) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertTrue("Mouth should open during cycle", engine.ambientMouthOpen)
        assertTrue(
            "Ambient sparks should emit while mouth is open",
            engine.particles.any { it.active && it.kind == ParticleKind.AMBIENT_SPARK && !it.deadlyToEnemies }
        )

        repeat(35) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertFalse("Mouth should close again after cycle", engine.ambientMouthOpen)
    }

    @Test
    fun `pixel sprites compile to expected grid dimensions`() {
        assertEquals(28 * 24, SpriteAtlas.dragonIdle1.pixels.size)
        assertEquals(28 * 24, SpriteAtlas.dragonWalk1.pixels.size)
        assertEquals(28 * 24, SpriteAtlas.dragonWalk4.pixels.size)
        assertEquals(9 * 4, SpriteAtlas.dragonMouthFirePatch.pixels.size)
        assertEquals(16 * 16, SpriteAtlas.tileGrassTop.pixels.size)
        assertEquals(16 * 16, SpriteAtlas.tileSpike.pixels.size)
    }

    @Test
    fun `pixel renderer lobby buffer executes safely across edge screen dimensions`() {
        val vm = GameViewModel()
        vm.setTouchMoveVector(0.8f, 0.5f)
        vm.inputController.setTouchFire(true)
        repeat(30) { vm.tick(GameConstants.FIXED_DT) }
        val sizes = listOf(
            1 to 1,
            1080 to 1920,
            1280 to 800,
            1920 to 1080,
            2400 to 1080
        )
        for ((w, h) in sizes) {
            val buf = vm.renderer.renderLobbyToBuffer(vm.engine, w, h, allocateBitmap = false)
            assertEquals(vm.renderer.virtualWidth * vm.renderer.virtualHeight, buf.size)
            assertTrue("Buffer should contain non-zero pixels", buf.any { it != 0 })
        }
        vm.resetLevel()
        assertEquals(0, vm.hudState.value.gems)
        assertEquals(0f, hypot(vm.engine.dragonX, vm.engine.dragonZ), 0.001f)
    }

    @Test
    fun `red dragon model is registered and animates walk, jaw, wings, tail and fire`() {
        val registry = DragonRegistry
        assertEquals("red-dragon", registry.defaultDragon.id)
        assertEquals("models/dragons/red-dragon", registry.defaultDragon.modelPath)

        val model = RedDragonModel()
        repeat(20) {
            model.step(GameConstants.FIXED_DT, walking = true, mouthOpen = false, attacking = false, walkSpeed = 1f)
        }
        assertTrue("walkAmt should blend toward 1 while walking", model.walkAmt > 0.7f)
        assertTrue("Legs should swing in opposite directions", model.legLRotX * model.legRRotX < 0f)

        model.fire()
        repeat(15) {
            model.step(GameConstants.FIXED_DT, walking = false, mouthOpen = false, attacking = false, walkSpeed = 1f)
        }
        assertTrue("Attack should open jaw wide", model.jawRotX > 0.5f)
        assertTrue("Attack should pitch head back", model.headRotX < -0.05f)
        assertTrue("Fire cubes should spawn while attacking", model.fireCubes.any { it.active && it.big })
    }

    @Test
    fun `voxel dragon rasterizer produces crisp directional pixel art for both facings`() {
        val rasterizer = VoxelDragonRasterizer()
        val model = RedDragonModel()
        repeat(10) {
            model.step(GameConstants.FIXED_DT, walking = true, mouthOpen = true, attacking = false)
        }

        val rightPixels = rasterizer.rasterizeToScratch(model, facingRight = true).copyOf()
        val leftPixels = rasterizer.rasterizeToScratch(model, facingRight = false).copyOf()

        val rightOpaque = rightPixels.count { it != 0 }
        val leftOpaque = leftPixels.count { it != 0 }
        assertTrue("Right-facing dragon should render substantial pixels ($rightOpaque)", rightOpaque > 120)
        assertTrue("Left-facing dragon should render substantial pixels ($leftOpaque)", leftOpaque > 120)
        assertTrue("Facing left and right should produce distinct silhouettes", !rightPixels.contentEquals(leftPixels))
        assertTrue(
            "Rendered Red Dragon should contain bright emissive eye pixels",
            rightPixels.contains(RedDragonColors.EYE)
        )
    }

    @Test
    fun `3D single jump and capped double jump allow max 2 jumps before landing`() {
        val engine = GameEngine()
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertTrue("Dragon starts on ground", engine.onGround)
        assertEquals(GameConstants.MAX_JUMPS, engine.jumpsRemaining)
        val groundY = engine.dragonY

        // Jump 1 (from ground)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true))
        assertFalse("Dragon should leave ground on jump", engine.onGround)
        assertTrue("Dragon should move upward in +Y", engine.dragonVy > 0f)
        assertEquals(1, engine.jumpsRemaining)

        var maxYAfterFirstJump = engine.dragonY
        repeat(24) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true))
            maxYAfterFirstJump = maxOf(maxYAfterFirstJump, engine.dragonY)
        }
        val singleJumpHeight = maxYAfterFirstJump - groundY
        assertTrue("Single jump should reach ~8.4u (was $singleJumpHeight)", singleJumpHeight in 7.8f..9.2f)

        // Jump 2 (mid-air double jump)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true))
        assertEquals(0, engine.jumpsRemaining)
        assertTrue("Double jump should trigger upward +Y impulse", engine.dragonVy > 30f)
        assertTrue("Double jump should trigger wing boost", engine.doubleJumpWingBoostTimer > 0f)

        // Advance until falling downward (negative vy)
        repeat(35) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true))
        }
        assertTrue("Dragon should now be descending (vy=${engine.dragonVy})", engine.dragonVy < 0f)
        val vyBeforeThirdTry = engine.dragonVy

        // Attempt 3rd mid-air jump -> MUST be prevented
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true))
        assertEquals(0, engine.jumpsRemaining)
        assertTrue("Third mid-air jump must not apply upward velocity", engine.dragonVy < vyBeforeThirdTry)

        // Let dragon land back on ground -> remaining jumps resets to MAX_JUMPS (2)
        repeat(80) {
            engine.stepFrame(GameConstants.FIXED_DT, InputState())
        }
        assertTrue("Dragon should land back on ground", engine.onGround)
        assertEquals(GameConstants.MAX_JUMPS, engine.jumpsRemaining)
    }

    @Test
    fun `wing flapping accelerates during jump and peaks during double jump`() {
        val engine = GameEngine()
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        val idleAmp = engine.dragonModel.lastFlapAmplitude

        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true))
        val singleJumpAmp = engine.dragonModel.lastFlapAmplitude
        assertTrue("Wing flap amplitude should increase during jump", singleJumpAmp > idleAmp)

        repeat(10) { engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true)) }
        engine.stepFrame(GameConstants.FIXED_DT, InputState(jumpHeld = true, jumpJustPressed = true))
        val doubleJumpAmp = engine.dragonModel.lastFlapAmplitude
        assertTrue("Wing flap amplitude should peak on double jump", doubleJumpAmp > singleJumpAmp)
    }

    @Test
    fun `level registry registers 3D Level 1 Emerald Foothills only and GameEngine starts ready`() {
        assertEquals("Only Level 1 should be registered right now", 1, LevelRegistry.all.size)
        assertEquals("level-1", LevelRegistry.defaultLevel.config.id)
        assertEquals("Emerald Foothills", LevelRegistry.defaultLevel.config.name)

        val engine = GameEngine()
        assertNull(engine.currentLevel)
        assertEquals(0f, engine.dragonX, 0.001f)
        assertEquals(0f, engine.dragonY, 0.001f)
        assertEquals(0f, engine.dragonZ, 0.001f)
        assertTrue(engine.enemies.isEmpty())
        assertTrue(engine.eliteEnemies.isEmpty())
        assertNull(engine.vorakBoss)
        assertEquals(0, engine.getHudSnapshot().gems)
    }

    @Test
    fun `run timer advances while active and resets cleanly on restart`() {
        val engine = GameEngine()
        assertEquals(0, engine.getHudSnapshot().elapsedSeconds)

        repeat(90) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertEquals(1, engine.getHudSnapshot().elapsedSeconds)

        repeat(35) { engine.stepFrame(GameConstants.FIXED_DT, InputState()) }
        assertEquals(2, engine.getHudSnapshot().elapsedSeconds)

        engine.resetLevel()
        assertEquals(0f, engine.runTimeSeconds, 0.0001f)
        assertEquals(0, engine.getHudSnapshot().elapsedSeconds)
    }

    @Test
    fun `pause freezes gameplay and clears held inputs until resumed or restarted`() {
        val vm = GameViewModel()
        vm.startGame()
        assertFalse(vm.isPaused.value)

        vm.setTouchMoveVector(0f, 1f)
        vm.onTouchRunHeldChanged(true)
        repeat(15) { vm.tick(GameConstants.FIXED_DT) }
        val zBeforePause = vm.engine.dragonZ
        val timeBeforePause = vm.engine.runTimeSeconds
        assertTrue("Run time should advance before pause", timeBeforePause > 0f)

        vm.togglePause()
        assertTrue("ViewModel should be paused", vm.isPaused.value)
        assertFalse("Pausing should clear held run inputs", vm.runInputActive.value)
        assertEquals(0f, vm.inputController.touchMoveY, 0.0001f)

        // Attempt to tick with held input while paused -> world remains frozen
        vm.setTouchMoveVector(0f, 1f)
        repeat(30) { vm.tick(GameConstants.FIXED_DT) }
        assertEquals(zBeforePause, vm.engine.dragonZ, 0.0001f)
        assertEquals(timeBeforePause, vm.engine.runTimeSeconds, 0.0001f)

        // Resume restores gameplay progression
        vm.resumeGame()
        assertFalse("Resuming should unpause", vm.isPaused.value)
        repeat(15) { vm.tick(GameConstants.FIXED_DT) }
        assertTrue("Dragon should move again after resume", vm.engine.dragonZ > zBeforePause)
        assertTrue("Timer should advance again after resume", vm.engine.runTimeSeconds > timeBeforePause)

        // Pause then restart unpauses, clears inputs, and resets timer
        vm.togglePause()
        assertTrue(vm.isPaused.value)
        vm.resetLevel()
        assertFalse("Restarting should unpause", vm.isPaused.value)
        assertEquals(0, vm.hudState.value.elapsedSeconds)
    }

    @Test
    fun `sound toggle flips state safely and timer formatter formats mm_ss`() {
        val vm = GameViewModel()
        assertTrue("Sound defaults to enabled", vm.soundEnabled.value)

        vm.toggleSound()
        assertFalse("Sound should toggle off", vm.soundEnabled.value)

        vm.toggleSound()
        assertTrue("Sound should toggle back on safely on JVM", vm.soundEnabled.value)

        assertEquals("00:00", formatRunTimer(0))
        assertEquals("00:09", formatRunTimer(9))
        assertEquals("01:05", formatRunTimer(65))
        assertEquals("99:59", formatRunTimer(99 * 60 + 59))
    }

    @Test
    fun `victory 3-star rating reflects coins, remaining hearts, and completion time`() {
        assertEquals(
            1,
            calculateVictoryStars(
                gems = 0, totalGems = 32, hp = 1, maxHp = 3, elapsedSeconds = 120, parTimeSeconds = 60
            )
        )
        assertEquals(
            2,
            calculateVictoryStars(
                gems = 15, totalGems = 32, hp = 2, maxHp = 3, elapsedSeconds = 75, parTimeSeconds = 60
            )
        )
        assertEquals(
            3,
            calculateVictoryStars(
                gems = 13, totalGems = 32, hp = 3, maxHp = 3, elapsedSeconds = 45, parTimeSeconds = 60
            )
        )
        assertEquals(
            3,
            calculateVictoryStars(
                gems = 24, totalGems = 32, hp = 3, maxHp = 3, elapsedSeconds = 95, parTimeSeconds = 60
            )
        )
    }

    @Test
    fun `home lobby, pause home, restart, and empty campaign selection work cleanly`() {
        val vm = GameViewModel()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)

        repeat(20) { vm.tickLobbyPreview(GameConstants.FIXED_DT) }
        assertTrue(vm.engine.animTime > 0f)
        assertEquals(0, vm.hudState.value.elapsedSeconds)

        vm.startGame()
        assertEquals(GameScreenMode.PLAYING, vm.screenMode.value)
        assertFalse(vm.isPaused.value)

        vm.setTouchMoveVector(0.5f, 0.5f)
        vm.togglePause()
        assertTrue(vm.isPaused.value)
        assertEquals(0f, vm.inputController.touchMoveX, 0.0001f)

        vm.goHome()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertFalse(vm.isPaused.value)

        vm.startGame()
        vm.playNextLevel()
        assertTrue("Next button shows fallback notice when no 3D campaign levels are added yet", vm.nextLevelNotice.value)

        vm.resetLevel()
        assertFalse(vm.hudState.value.levelCleared)
        assertFalse(vm.nextLevelNotice.value)
        assertEquals(0, vm.hudState.value.gems)
        assertEquals(0, vm.hudState.value.elapsedSeconds)
        assertEquals(GameConstants.MAX_HP, vm.hudState.value.hp)
    }

    @Test
    fun `main lobby renders centered idle red dragon across 16_9 to 20_9 landscape resolutions without advancing run timer`() {
        val vm = GameViewModel()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)

        repeat(160) { vm.tickLobbyPreview(GameConstants.FIXED_DT) }
        assertEquals(0f, vm.engine.runTimeSeconds, 0.0001f)
        assertEquals(0, vm.hudState.value.elapsedSeconds)

        val lobbyScratch = VoxelDragonRasterizer().rasterizeToScratch(vm.engine.dragonModel, facingRight = true)
        var scratchMinY = Int.MAX_VALUE
        var scratchMaxY = Int.MIN_VALUE
        for (sy in 0 until VoxelDragonRasterizer.SCRATCH_H) {
            for (sx in 0 until VoxelDragonRasterizer.SCRATCH_W) {
                if (lobbyScratch[sy * VoxelDragonRasterizer.SCRATCH_W + sx] != 0) {
                    scratchMinY = minOf(scratchMinY, sy)
                    scratchMaxY = maxOf(scratchMaxY, sy)
                }
            }
        }
        val lobbyDragonHeightRatio = ((scratchMaxY - scratchMinY + 1) * 4f) / GameConstants.VIRTUAL_HEIGHT.toFloat()
        assertTrue(
            "Lobby dragon height should be ~44-55% of viewport including silhouette outline (was $lobbyDragonHeightRatio)",
            lobbyDragonHeightRatio in 0.40f..0.56f
        )

        val landscapeResolutions = listOf(
            1280 to 720,
            1440 to 720,
            2532 to 1170,
            2400 to 1080
        )
        for ((w, h) in landscapeResolutions) {
            val buf = vm.renderer.renderLobbyToBuffer(vm.engine, w, h, allocateBitmap = false)
            assertEquals(vm.renderer.virtualWidth * vm.renderer.virtualHeight, buf.size)

            val centerX = vm.renderer.virtualWidth / 2
            var eyePixels = 0
            var shadedDragonPixels = 0
            for (y in 40..146) {
                for (x in (centerX - 48)..(centerX + 48)) {
                    val col = buf[y * vm.renderer.virtualWidth + x]
                    if (col == RedDragonColors.EYE) {
                        eyePixels++
                    }
                    val r = (col ushr 16) and 0xFF
                    val g = (col ushr 8) and 0xFF
                    val b = col and 0xFF
                    if (r > 130 && r > g * 2 && r > b * 2) {
                        shadedDragonPixels++
                    }
                }
            }
            assertTrue("Lobby $w x $h should render 4x emissive eyes (found $eyePixels)", eyePixels >= 16)
            assertTrue("Lobby $w x $h should render centered dragon body (found $shadedDragonPixels)", shadedDragonPixels > 350)
        }
    }

    @Test
    fun `high resolution 192x152 dragon voxel rasterizer produces crisp directional pixels and emissive eyes`() {
        val model = RedDragonModel()
        model.step(
            dt = GameConstants.FIXED_DT,
            walking = false,
            mouthOpen = false,
            attacking = false,
            walkSpeed = 0f,
            airborne = false,
            doubleJumpBoost = 0f
        )
        val rasterizer = VoxelDragonRasterizer()

        val hiRight = rasterizer.rasterizeHighRes(model, facingRight = true)
        assertEquals(VoxelDragonRasterizer.HI_W * VoxelDragonRasterizer.HI_H, hiRight.size)

        var eyePixels = 0
        var shadedBodyPixels = 0
        var nonZeroPixels = 0
        for (col in hiRight) {
            if (col != 0) nonZeroPixels++
            if (col == RedDragonColors.EYE) {
                eyePixels++
            }
            val r = (col ushr 16) and 0xFF
            val g = (col ushr 8) and 0xFF
            val b = col and 0xFF
            if (r > 130 && r > g * 2 && r > b * 2) {
                shadedBodyPixels++
            }
        }
        assertTrue("High-res 192x152 dragon should have ~16x pixel density over 48x38 (found $nonZeroPixels)", nonZeroPixels > 2500)
        assertTrue("High-res 192x152 dragon should render crisp emissive eyes (found $eyePixels)", eyePixels >= 8)
        assertTrue("High-res 192x152 dragon should render smooth shaded body pixels (found $shadedBodyPixels)", shadedBodyPixels > 300)
        assertTrue(com.dragonking.android.graphics.MinecraftBlockTextures.faceColorsFor(TileType.GRASS_TOP) != null)
        assertTrue(com.dragonking.android.graphics.MinecraftBlockTextures.faceColorsFor(TileType.STONE) != null)
    }

    @Test
    fun `three quarter hero lobby dragon rasterizes rich red pixels, gold accents, and both emissive eyes`() {
        val model = RedDragonModel()
        repeat(15) {
            model.step(
                dt = GameConstants.FIXED_DT,
                walking = false,
                mouthOpen = false,
                attacking = false,
                walkSpeed = 0f,
                airborne = false,
                doubleJumpBoost = 0f
            )
        }
        val rasterizer = VoxelDragonRasterizer()
        val heroPixels = rasterizer.rasterizeHighRes(
            model = model,
            facingRight = true,
            heroThreeQuarter = true
        )
        assertEquals(VoxelDragonRasterizer.HI_W * VoxelDragonRasterizer.HI_H, heroPixels.size)

        var nonZeroPixels = 0
        var eyePixels = 0
        var richRedPixels = 0
        var goldAccentPixels = 0
        for (col in heroPixels) {
            if (col != 0) nonZeroPixels++
            if (col == RedDragonColors.EYE) {
                eyePixels++
            }
            val r = (col ushr 16) and 0xFF
            val g = (col ushr 8) and 0xFF
            val b = col and 0xFF
            if (r > 130 && r > g * 2 && r > b * 2) {
                richRedPixels++
            }
            if (r > 180 && g in 110..235 && b < 110) {
                goldAccentPixels++
            }
        }
        assertTrue("3/4 hero dragon should have dense high-res pixels (found $nonZeroPixels)", nonZeroPixels > 2500)
        assertTrue("3/4 hero dragon should show both emissive eyes (found $eyePixels)", eyePixels >= 10)
        assertTrue("3/4 hero dragon should preserve rich red saturation (found $richRedPixels)", richRedPixels > 300)
        assertTrue("3/4 hero dragon should show vivid gold horn/crown accents (found $goldAccentPixels)", goldAccentPixels > 80)
    }

    @Test
    fun `ultra high resolution 768x608 perspective dragon rasterizer delivers sharp 16x density without wing z-fighting`() {
        val model = RedDragonModel()
        repeat(15) {
            model.step(
                dt = GameConstants.FIXED_DT,
                walking = false,
                mouthOpen = false,
                attacking = false,
                walkSpeed = 0f
            )
        }
        val rasterizer = VoxelDragonRasterizer()
        val firstPass = rasterizer.rasterizeUltraRes(
            model = model,
            facingRight = true,
            heroThreeQuarter = true,
            customYawRad = VoxelDragonRasterizer.HERO_YAW
        ).copyOf()
        assertEquals(VoxelDragonRasterizer.ULTRA_W * VoxelDragonRasterizer.ULTRA_H, firstPass.size)
        assertEquals(768, VoxelDragonRasterizer.ULTRA_W)
        assertEquals(608, VoxelDragonRasterizer.ULTRA_H)

        val secondPass = rasterizer.rasterizeUltraRes(
            model = model,
            facingRight = true,
            heroThreeQuarter = true,
            customYawRad = VoxelDragonRasterizer.HERO_YAW
        )
        assertTrue("Ultra-res rasterization must be deterministic with zero z-fighting", firstPass.contentEquals(secondPass))

        val nonZeroPixels = firstPass.count { it != 0 }
        val eyePixels = firstPass.count { it == RedDragonColors.EYE }
        var richRedPixels = 0
        var goldAccentPixels = 0
        for (col in firstPass) {
            if ((col ushr 24) < 0xFF) continue
            val r = (col ushr 16) and 0xFF
            val g = (col ushr 8) and 0xFF
            val b = col and 0xFF
            if (r > 130 && r > g * 2 && r > b * 2) richRedPixels++
            if (r > 180 && g in 110..240 && b < 120) goldAccentPixels++
        }
        assertTrue("Ultra-res 768x608 dragon should have ~16x pixel density over 192x152 (found $nonZeroPixels)", nonZeroPixels > 45000)
        assertTrue("Ultra-res 768x608 dragon should render crisp emissive eyes (found $eyePixels)", eyePixels >= 160)
        assertTrue("Ultra-res 768x608 dragon should preserve rich red scales (found $richRedPixels)", richRedPixels > 5000)
        assertTrue("Ultra-res 768x608 dragon should show vivid gold horns/belly accents (found $goldAccentPixels)", goldAccentPixels > 1200)

        val backPass = rasterizer.rasterizeUltraRes(
            model = model,
            facingRight = true,
            heroThreeQuarter = true,
            customYawRad = kotlin.math.PI.toFloat() * 0.78f
        ).copyOf()
        val backNonZero = backPass.count { it != 0 }
        assertTrue("Back/side 3/4 view should remain crisp and dense (found $backNonZero)", backNonZero > 40000)
    }

    @Test
    fun `level row pattern aligns horizontally at center and campaign level screen switches cleanly`() {
        for (i in 0..7) {
            assertEquals("Horizontal slot mismatch at level ${i + 1}", 0f, waveSlotForIndex(i), 0.0001f)
        }

        val vm = GameViewModel()
        vm.openModeSelection()
        assertEquals(GameScreenMode.CAMPAIGN_LEVEL_SELECT, vm.screenMode.value)
        vm.closeCampaignLevelSelection()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        vm.openCampaignLevelSelection()
        assertEquals(GameScreenMode.CAMPAIGN_LEVEL_SELECT, vm.screenMode.value)
        vm.closeModeSelection()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
    }

    @Test
    fun `player profile navigation and live gameplay stats track accurately across runs`() {
        val vm = GameViewModel()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertEquals(1, vm.profileStats.value.accountLevel)
        assertEquals(0, vm.profileStats.value.currentXp)
        assertEquals(100, vm.profileStats.value.nextLevelXp)
        assertEquals(0f, vm.profileStats.value.xpProgress, 0.0001f)
        assertEquals(100, vm.profileStats.value.xpRemainingToNextLevel)
        assertEquals("00:00", formatProfileDuration(vm.profileStats.value.totalPlayTimeSeconds))
        assertEquals("01:05", formatProfileDuration(65f))
        assertEquals("1:01:02", formatProfileDuration(3662f))

        vm.openProfile()
        assertEquals(GameScreenMode.PROFILE, vm.screenMode.value)
        vm.tickLobbyPreview(GameConstants.FIXED_DT)
        assertEquals(0f, vm.profileStats.value.totalPlayTimeSeconds, 0.0001f)
        vm.closeProfile()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)

        vm.startGame()
        vm.setTouchMoveVector(0f, 1f)
        repeat(90) {
            vm.tick(GameConstants.FIXED_DT)
        }

        vm.goHome()
        vm.openProfile()
        assertEquals(GameScreenMode.PROFILE, vm.screenMode.value)
        assertTrue("Total play time should persist after goHome", vm.profileStats.value.totalPlayTimeSeconds > 1.0f)
    }
}
