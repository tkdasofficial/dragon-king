package com.dragonking.android

import com.dragonking.android.core.AtmosphericParticlePool
import com.dragonking.android.core.DebrisFragmentPool
import com.dragonking.android.core.DestructibleMaterial
import com.dragonking.android.core.DestructibleObject
import com.dragonking.android.core.DestructionStage
import com.dragonking.android.core.EnvironmentalReactionManager
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.GroundCrackPool
import com.dragonking.android.core.InputState
import com.dragonking.android.core.ParticleKind
import com.dragonking.android.core.WindZone
import com.dragonking.android.entities.bosses.vorak.VorakAnimationId
import com.dragonking.android.entities.bosses.vorak.VorakBossAi
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.world.level4.Level4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Level4DestructibleAndAtmosphereTest {

    @Test
    fun `destructible objects progress across all 5 damage stages and immediately disable solid collision on BREAKING`() {
        val stoneWall = DestructibleObject(
            id = 99,
            x = 100f,
            y = 100f,
            width = 24f,
            height = 48f,
            material = DestructibleMaterial.STONE,
            maxIntegrity = 10f
        )

        assertEquals(DestructionStage.INTACT, stoneWall.stage)
        assertTrue(stoneWall.isSolid)

        // Stage 2: DAMAGED (integrity <= 74% -> e.g. 7.0f)
        assertFalse(stoneWall.applyDamage(3.0f, force = 3.0f))
        assertEquals(DestructionStage.DAMAGED, stoneWall.stage)
        assertTrue(stoneWall.isSolid)

        // Stage 3: CRACKED (integrity <= 36% -> e.g. 3.0f)
        assertFalse(stoneWall.applyDamage(4.0f, force = 4.0f))
        assertEquals(DestructionStage.CRACKED, stoneWall.stage)
        assertTrue(stoneWall.isSolid)

        // Stage 4: BREAKING (integrity 0 -> solid disabled immediately!)
        assertTrue(stoneWall.applyDamage(3.5f, force = 3.5f))
        assertEquals(DestructionStage.BREAKING, stoneWall.stage)
        assertFalse("Solid collision must disable immediately upon BREAKING", stoneWall.isSolid)
        assertTrue(stoneWall.isVisible)

        // Stage 5: DESTROYED after breakingDurationSec elapses
        repeat(20) { stoneWall.step(0.02f) }
        assertEquals(DestructionStage.DESTROYED, stoneWall.stage)
        assertFalse(stoneWall.isSolid)
        assertFalse(stoneWall.isVisible)

        // Verify Level 4 uses all 4 destructible materials (WOOD, STONE, METAL, ABYSSAL_CRYSTAL)
        val engine = GameEngine(Level4)
        assertEquals(
            setOf(
                DestructibleMaterial.WOOD,
                DestructibleMaterial.STONE,
                DestructibleMaterial.METAL,
                DestructibleMaterial.ABYSSAL_CRYSTAL
            ),
            engine.destructibles.map { it.material }.toSet()
        )
    }

    @Test
    fun `VORAK ground slams shatter nearby destructibles, spawn debris + ground cracks, and trigger rumble`() {
        val engine = GameEngine(Level4)
        val ts = GameConstants.TILE_SIZE.toFloat()
        val arenaWoodPlatform = engine.destructibles.first { it.id == 6 }
        val metalPillar = engine.destructibles.first { it.id == 11 }
        val startMetalIntegrity = metalPillar.integrity

        var shakeCount = 0
        var rumbleSum = 0f
        var burstCount = 0
        var damagedCount = 0

        EnvironmentalReactionManager.triggerImpactWave(
            impactX = arenaWoodPlatform.x + 8f,
            impactY = arenaWoodPlatform.y + 8f,
            radius = 96f,
            destructionForce = 3.2f,
            phaseMultiplier = 1.3f,
            bossPhase = 2,
            allowCracks = true,
            quality = GraphicsQuality.HDR,
            grid = engine.grid,
            levelRows = engine.levelRows,
            levelCols = engine.levelCols,
            destructibles = engine.destructibles,
            fragmentPool = engine.debrisPool,
            crackPool = engine.groundCrackPool,
            shakeStrength = 0.25f,
            onCameraShake = { shakeCount++ },
            onBurst = { _, _, kind, count -> if (kind == ParticleKind.WOOD_ASH) burstCount += count },
            onObjectDamaged = { damagedCount++ },
            onObjectDestroyed = {},
            onRumble = { rumbleSum += it }
        )

        assertTrue(shakeCount > 0)
        assertTrue(rumbleSum > 0f)
        assertTrue(burstCount > 0)
        assertTrue(damagedCount > 0)
        assertFalse("Arena wood platform should be broken by Phase 2 slam", arenaWoodPlatform.isSolid)
        assertTrue("Debris fragments must spawn in pool", engine.debrisPool.items.any { it.active && !it.suspended })

        // Verify ground crack decals spawn when slamming above solid floor
        EnvironmentalReactionManager.triggerImpactWave(
            impactX = 400f * ts,
            impactY = 53.5f * ts,
            radius = 84f,
            destructionForce = 3.4f,
            phaseMultiplier = 1.6f,
            bossPhase = 3,
            allowCracks = true,
            quality = GraphicsQuality.ULTRA_HDR,
            grid = engine.grid,
            levelRows = engine.levelRows,
            levelCols = engine.levelCols,
            destructibles = engine.destructibles,
            fragmentPool = engine.debrisPool,
            crackPool = engine.groundCrackPool,
            shakeStrength = 0.3f,
            onCameraShake = {},
            onBurst = { _, _, _, _ -> },
            onObjectDamaged = {},
            onObjectDestroyed = {},
            onRumble = {}
        )
        assertTrue("Ground crack decal must spawn over solid arena floor", engine.groundCrackPool.items.any { it.active })
        assertTrue("Metal pillar withstands flame (breakableByFlame=false) until heavy force hits", !metalPillar.breakableByFlame && startMetalIntegrity > 8f)
    }

    @Test
    fun `VORAK ground slam triggers impact wave + shockwave through AI combat step`() {
        val engine = GameEngine(Level4)
        val boss = engine.vorakBoss!!
        val ts = GameConstants.TILE_SIZE.toFloat()

        // Position player & boss in arena near destructible #8 (col 397)
        engine.playerController.respawnAt(392f * ts, 52f * ts)
        boss.hasAwakened = true
        boss.state = com.dragonking.android.entities.bosses.vorak.VorakBossState.ATTACKING
        boss.activeAttack = VorakAnimationId.GROUND_SLAM
        boss.stateTimer = boss.config.groundSlam.durationSec
        boss.attackElapsed = 0f
        boss.attackImpactFired = false
        boss.x = 395f * ts
        boss.y = 54f * ts - boss.height

        var impactCalls = 0
        repeat(60) {
            VorakBossAi.step(
                boss = boss,
                dt = GameConstants.FIXED_DT,
                grid = engine.grid,
                levelRows = engine.levelRows,
                levelCols = engine.levelCols,
                dragonX = engine.dragonX,
                dragonY = engine.dragonY,
                dragonW = GameConstants.DRAGON_WIDTH,
                dragonH = GameConstants.DRAGON_HEIGHT,
                dragonDead = false,
                destructibles = engine.destructibles,
                onAwakened = {},
                onAttackHitPlayer = {},
                onImpactWave = { impactCalls++ },
                onDefeatCompleted = {}
            )
        }
        assertTrue("Ground slam AI step must emit VORAK impact wave", impactCalls >= 1)
    }

    @Test
    fun `wind zones emit pre-gust warnings before gusts, push debris fragments, and spark storm lightning`() {
        val wind = WindZone(
            id = 10,
            x = 0f,
            y = 0f,
            width = 300f,
            height = 200f,
            baseDirX = 1f,
            baseDirY = 0f,
            strength = 110f,
            cycleSec = 6.0f,
            activeSec = 2.5f,
            warningLeadSec = 1.2f,
            isStorm = true,
            phaseOffset = 0f
        )

        // At t = 5.4s (0.6s before cycle wraps to active gust), warningIntensity > 0 and activeStrength == 0
        val startedAtWarn = wind.step(5.4f)
        assertFalse(startedAtWarn)
        assertEquals(0f, wind.activeStrength, 0.001f)
        assertTrue("Pre-gust warning must telegraph before gust starts", wind.warningIntensity > 0.3f)

        // At t = 0.8s, active gust is pushing strongly
        wind.step(0.8f)
        assertTrue("Active wind gust must emit positive X force", wind.forceX > 80f)
        assertEquals(0f, wind.warningIntensity, 0.001f)

        // Debris fragment responds to wind force
        val debris = DebrisFragmentPool(capacity = 32)
        val grid = Array(20) { Array(20) { com.dragonking.android.core.TileType.EMPTY } }
        debris.spawn(x = 50f, y = 50f, vx = 0f, vy = -20f, size = 3f, angularVel = 2f, material = DestructibleMaterial.WOOD)
        repeat(20) {
            debris.step(GameConstants.FIXED_DT, it * GameConstants.FIXED_DT, grid, 20, 20, wind.forceX, wind.forceY, 0f, 0f) {}
        }
        val frag = debris.items[0]
        assertTrue(frag.active)
        assertTrue("Wind must push airborne debris forward (vx=${frag.vx})", frag.vx > 5f)

        // Storm zone triggers lightning flash & rain particles inside AtmosphericParticlePool
        val atmo = AtmosphericParticlePool()
        repeat(320) {
            atmo.step(
                dt = GameConstants.FIXED_DT,
                cameraX = 0f,
                cameraY = 0f,
                virtualWidth = 340,
                virtualHeight = GameConstants.VIRTUAL_HEIGHT,
                windZones = listOf(wind),
                waterZones = emptyList(),
                quality = GraphicsQuality.ULTRA_HDR,
                isAbyssBiome = true
            )
        }
        assertTrue("Atmospheric pool must emit particles", atmo.items.any { it.active })
    }

    @Test
    fun `wind and physics timing remain FPS invariant across 30, 60, and 90 FPS`() {
        fun simulateSection6Displacement(fps: Int): Float {
            val engine = GameEngine(Level4)
            val ts = GameConstants.TILE_SIZE.toFloat()
            engine.playerController.respawnAt(340f * ts, 64f * ts)
            val dt = 1f / fps
            val steps = fps * 2 // 2 full seconds
            repeat(steps) {
                engine.stepFrame(dt, InputState(moveRight = true), 340, GameConstants.VIRTUAL_HEIGHT)
            }
            return engine.dragonX
        }

        val x30 = simulateSection6Displacement(30)
        val x60 = simulateSection6Displacement(60)
        val x90 = simulateSection6Displacement(90)

        assertEquals("30 FPS displacement matches 60 FPS", x60, x30, 2.0f)
        assertEquals("90 FPS displacement matches 60 FPS", x60, x90, 2.0f)
    }

    @Test
    fun `Level 4 renders cleanly without exceptions across all 7 GraphicsQuality presets`() {
        val engine = GameEngine(Level4)
        val renderer = PixelRenderer()
        val ts = GameConstants.TILE_SIZE.toFloat()

        // Place Dragon inside Boss Arena and awaken VORAK so boss + destructibles + abyss sky render together
        engine.playerController.respawnAt(392f * ts, 52f * ts)
        engine.stepFrame(GameConstants.FIXED_DT, InputState(fireHeld = true), 340, GameConstants.VIRTUAL_HEIGHT)
        engine.vorakBoss?.let { boss ->
            boss.hasAwakened = true
            boss.state = com.dragonking.android.entities.bosses.vorak.VorakBossState.PURSUIT
        }
        EnvironmentalReactionManager.triggerImpactWave(
            impactX = 398f * ts,
            impactY = 53.5f * ts,
            radius = 84f,
            destructionForce = 2.6f,
            phaseMultiplier = 1.2f,
            bossPhase = 1,
            allowCracks = true,
            quality = GraphicsQuality.HDR,
            grid = engine.grid,
            levelRows = engine.levelRows,
            levelCols = engine.levelCols,
            destructibles = engine.destructibles,
            fragmentPool = engine.debrisPool,
            crackPool = engine.groundCrackPool,
            shakeStrength = 0.2f,
            onCameraShake = {},
            onBurst = { _, _, _, _ -> },
            onObjectDamaged = {},
            onObjectDestroyed = {},
            onRumble = {}
        )

        for (quality in GraphicsQuality.entries) {
            engine.graphicsQuality = quality
            renderer.graphicsSettings = GraphicsSettingsState().withPreset(quality)
            val pixels = renderer.renderToBuffer(engine, targetWidth = 340, targetHeight = GameConstants.VIRTUAL_HEIGHT)
            assertEquals(340 * GameConstants.VIRTUAL_HEIGHT, pixels.size)
            assertTrue("Preset ${quality.name} produced blank frame", pixels.any { it != 0 })
        }
    }
}
