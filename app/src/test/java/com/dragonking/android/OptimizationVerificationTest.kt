package com.dragonking.android

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.Canvas
import com.dragonking.android.audio.RetroSoundPlayer
import com.dragonking.android.audio.SoundCue
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputState
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.bosses.vorak.VorakRigRuntime
import com.dragonking.android.entities.bosses.vorak.VoxelVorakRasterizer
import com.dragonking.android.entities.dragons.reddragon.RedDragonGlRenderer
import com.dragonking.android.entities.dragons.reddragon.RedDragonOffscreenPortraitRenderer
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.SoundChannelId
import com.dragonking.android.settings.SoundChannelState
import com.dragonking.android.settings.SoundSettingsState
import com.dragonking.android.world.LevelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OptimizationVerificationTest {

    @Test
    fun `VoxelVorakRasterizer pose key caching and dirty box clear preserve pixels and clear safely`() {
        val vorak = VoxelVorakRasterizer()
        val rig = VorakRigRuntime()

        val keyBase = vorak.computePoseKey(rig, facingRight = true, hitFlashAmount = 0f)
        val keyFlipped = vorak.computePoseKey(rig, facingRight = false, hitFlashAmount = 0f)
        val keyFlash = vorak.computePoseKey(rig, facingRight = true, hitFlashAmount = 0.8f)
        assertNotEquals(keyBase, keyFlipped)
        assertNotEquals(keyBase, keyFlash)

        val scratchFirst = vorak.rasterizeToScratch(rig, facingRight = true, hitFlashAmount = 0f)
        val scratchSecond = vorak.rasterizeToScratch(rig, facingRight = true, hitFlashAmount = 0f)
        assertSame(scratchFirst, scratchSecond)
        assertTrue(scratchFirst.any { it != 0 })

        val hiFirst = vorak.rasterizeHighRes(rig, facingRight = true, hitFlashAmount = 0f)
        val hiSecond = vorak.rasterizeHighRes(rig, facingRight = true, hitFlashAmount = 0f)
        assertSame(hiFirst, hiSecond)
        assertTrue(hiFirst.any { it != 0 })

        // Animate arm & weapon far outside initial bounds, then restore and ensure no ghost pixels remain
        rig.weaponRx = 1.4f
        rig.leftArmRx = -1.1f
        vorak.rasterizeToScratch(rig, facingRight = true, hitFlashAmount = 0f)

        rig.weaponRx = 0.2f
        rig.leftArmRx = 0f
        val restored = vorak.rasterizeToScratch(rig, facingRight = true, hitFlashAmount = 0f).copyOf()

        val fresh = VoxelVorakRasterizer().rasterizeToScratch(VorakRigRuntime(), facingRight = true, hitFlashAmount = 0f)
        assertTrue(restored.contentEquals(fresh))

        vorak.clearCaches()
        val afterClear = vorak.rasterizeHighRes(rig, facingRight = true, hitFlashAmount = 0f)
        assertTrue(afterClear.any { it != 0 })
    }

    @Test
    fun `PixelRenderer static terrain chunks invalidate on grid edit and trim cleanly on memory pressure`() {
        val rows = List(12) { r ->
            when (r) {
                10 -> "GGGGGGGGGGGGGGGGGGGGGGGG"
                11 -> "DDDDDDDDDDDDDDDDDDDDDDDD"
                else -> "........................"
            }
        }
        val customLevel = com.dragonking.android.world.BlueprintGameLevel(
            com.dragonking.android.world.LevelBlueprint(
                config = com.dragonking.android.world.LevelConfig(
                    id = "chunk-cache-test",
                    name = "Chunk Test",
                    biome = com.dragonking.android.core.LevelBiome.EMERALD_FOOTHILLS,
                    folderPath = "levels/chunk-cache-test",
                    cols = 24,
                    rows = 12,
                    spawnX = 32f,
                    spawnRow = 10,
                    parTimeSeconds = 60
                ),
                rows = rows,
                enemySpawns = emptyList()
            )
        )
        val engine = GameEngine(customLevel)
        val renderer = PixelRenderer().apply {
            graphicsSettings = GraphicsSettingsState().withPreset(GraphicsQuality.STANDARD)
        }
        val bmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            // Render twice to populate & hit static chunk cache
            renderer.render(engine, canvas, 640, 360)
            renderer.render(engine, canvas, 640, 360)
            assertTrue("Expected cached terrain chunks after render", renderer.cachedTerrainChunkCount() > 0)
            val initialChunk0Sig = renderer.cachedTerrainChunkSignature(0)
            assertTrue(initialChunk0Sig != null)

            // Add colliding-modulo enemies (> 20) to verify LRU pool handles IDs safely without crashes
            val baseColX = engine.dragonX + 24f
            for (i in 0 until 26) {
                engine.enemies.add(
                    BasicEnemy(
                        id = 1000 + i * 20, // all collide modulo 20
                        x = baseColX + (i % 6) * 14f,
                        y = engine.dragonY,
                        startX = baseColX,
                        patrolMinX = baseColX - 20f,
                        patrolMaxX = baseColX + 80f
                    )
                )
            }
            renderer.render(engine, canvas, 640, 360)

            // Find a non-empty static tile in chunk 0 (cols 0..7) and mutate it directly
            var editedRow = -1
            var editedCol = -1
            for (r in 0 until engine.levelRows) {
                for (c in 0 until 8.coerceAtMost(engine.levelCols)) {
                    val t = engine.grid[r][c]
                    if (t == TileType.STONE || t == TileType.DIRT || t == TileType.GRASS_TOP) {
                        editedRow = r
                        editedCol = c
                        break
                    }
                }
                if (editedRow >= 0) break
            }
            assertTrue(editedRow >= 0 && editedCol >= 0)
            engine.grid[editedRow][editedCol] = TileType.EMPTY

            renderer.render(engine, canvas, 640, 360)
            val rebuiltChunk0Sig = renderer.cachedTerrainChunkSignature(0)
            assertNotEquals("Static chunk signature should detect direct tile edit", initialChunk0Sig, rebuiltChunk0Sig)

            renderer.trimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
            assertEquals(0, renderer.cachedTerrainChunkCount())
            renderer.render(engine, canvas, 640, 360)
            assertTrue(renderer.cachedTerrainChunkCount() > 0)
        } finally {
            renderer.releaseOffscreenResources()
            bmp.recycle()
        }
    }

    @Test
    fun `GameEngine getHudSnapshot reuses cached instance when unchanged and updates on state change`() {
        val engine = GameEngine()
        val s1 = engine.getHudSnapshot()
        val s2 = engine.getHudSnapshot()
        assertSame("Consecutive calls without state change should return cached HudSnapshot", s1, s2)

        // Advance simulation with 3D movement & camera rotation -> snapshot updates
        repeat(35) {
            engine.stepFrame(
                GameConstants.FIXED_DT,
                InputState(moveY = 1f, cameraDeltaYawRad = 0.01f),
                340
            )
        }
        val s3 = engine.getHudSnapshot()
        assertNotSame(s1, s3)
        assertTrue(s3.dragonZ != s1.dragonZ || s3.cameraYawRad != s1.cameraYawRad)
        val s4 = engine.getHudSnapshot()
        assertSame(s3, s4)
    }

    @Test
    fun `RetroSoundPlayer warmUp, pooled playback, settings mute, and release execute safely`() {
        val player = RetroSoundPlayer()
        val warmed = player.warmUpAudio()
        assertEquals(SoundCue.entries.size + 1, warmed)

        SoundCue.entries.forEach { cue -> player.play(cue) }

        val mutedChannels = SoundSettingsState(
            masterEnabled = true,
            masterVolume = 70
        ).withChannel(SoundChannelId.COMBAT_SOUNDS, SoundChannelState(enabled = false, volume = 0))
        player.applySettings(mutedChannels, allowMusicPlayback = false)
        player.play(SoundCue.FIRE)
        player.play(SoundCue.COIN)

        player.stopMusic()
        player.release()
        player.play(SoundCue.JUMP)
    }

    @Test
    fun `RedDragonOffscreenPortraitRenderer clearCache and external recycle recovery are safe`() {
        RedDragonOffscreenPortraitRenderer.clearCache()
        val first = RedDragonOffscreenPortraitRenderer.renderPortraitBitmap(
            yawRad = RedDragonGlRenderer.HERO_YAW,
            graphicsSettings = GraphicsSettingsState()
        )
        assertFalse(first.isRecycled)
        first.recycle()

        val second = RedDragonOffscreenPortraitRenderer.renderPortraitBitmap(
            yawRad = RedDragonGlRenderer.HERO_YAW,
            graphicsSettings = GraphicsSettingsState()
        )
        assertFalse(second.isRecycled)
        second.recycle()
        RedDragonOffscreenPortraitRenderer.clearCache()
    }
}
