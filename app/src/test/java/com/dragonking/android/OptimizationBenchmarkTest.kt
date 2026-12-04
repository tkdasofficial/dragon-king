package com.dragonking.android

import android.graphics.Bitmap
import android.graphics.Canvas
import com.dragonking.android.audio.RetroSoundPlayer
import com.dragonking.android.audio.SoundCue
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputState
import com.dragonking.android.entities.bosses.vorak.VorakRigRuntime
import com.dragonking.android.entities.bosses.vorak.VoxelVorakRasterizer
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.world.LevelRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OptimizationBenchmarkTest {

    @Test
    fun `jvm microbenchmarks - engine, vorak rasterizer, 2_5d renderer, and audio`() {
        // 1. GameEngine.stepFrame + getHudSnapshot across Level 1 and Level 5
        val engineL1 = GameEngine(LevelRegistry.LEVEL_1)
        val engineL5 = GameEngine(LevelRegistry.LEVEL_5)
        val inputWalkFire = InputState(moveRight = true, fireHeld = true)
        repeat(60) {
            engineL1.stepFrame(GameConstants.FIXED_DT, inputWalkFire, 340)
            engineL1.getHudSnapshot()
        }
        val t0 = System.nanoTime()
        var hudAccum = 0L
        repeat(1000) { idx ->
            val inp = if (idx % 30 == 0) InputState(moveRight = true, jumpJustPressed = true, jumpHeld = true) else inputWalkFire
            engineL1.stepFrame(GameConstants.FIXED_DT, inp, 340)
            hudAccum += engineL1.getHudSnapshot().distancePercent
            engineL5.stepFrame(GameConstants.FIXED_DT, inp, 340)
            hudAccum += engineL5.getHudSnapshot().hp
        }
        val engineStepUs = (System.nanoTime() - t0) / 2_000_000.0

        // 2. VoxelVorakRasterizer steady pose vs changing pose (120 calls each at 252x240)
        val vorak = VoxelVorakRasterizer()
        val rig = VorakRigRuntime()
        vorak.rasterizeHighRes(rig, facingRight = true, hitFlashAmount = 0f)
        val t1 = System.nanoTime()
        repeat(120) {
            val px = vorak.rasterizeHighRes(rig, facingRight = true, hitFlashAmount = 0f)
            hudAccum += px[0]
        }
        val vorakSteadyUs = (System.nanoTime() - t1) / 120_000.0

        val t2 = System.nanoTime()
        repeat(120) { i ->
            rig.torsoRx = (i % 15) * 0.04f
            rig.weaponRx = 0.2f + (i % 10) * 0.05f
            val px = vorak.rasterizeHighRes(rig, facingRight = true, hitFlashAmount = 0f)
            hudAccum += px[0]
        }
        val vorakAnimUs = (System.nanoTime() - t2) / 120_000.0

        // 3. PixelRenderer 2.5D Canvas render across STANDARD and HDR (non-TAA avoids Robolectric ShadowLegacyCanvas ping-pong)
        val renderer = PixelRenderer()
        val renderEngine = GameEngine(LevelRegistry.LEVEL_3)
        repeat(15) {
            renderEngine.stepFrame(GameConstants.FIXED_DT, inputWalkFire, renderer.virtualWidth, renderer.virtualHeight)
        }

        renderer.graphicsSettings = GraphicsSettingsState().withPreset(GraphicsQuality.STANDARD)
        repeat(3) {
            val b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
            renderer.render(renderEngine, Canvas(b), 960, 540)
            b.recycle()
        }

        val t3 = System.nanoTime()
        repeat(30) {
            renderEngine.stepFrame(GameConstants.FIXED_DT, inputWalkFire, renderer.virtualWidth, renderer.virtualHeight)
            val b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
            renderer.render(renderEngine, Canvas(b), 960, 540)
            b.recycle()
        }
        val renderStandardMs = (System.nanoTime() - t3) / 30_000_000.0

        renderer.graphicsSettings = GraphicsSettingsState().withPreset(GraphicsQuality.HDR)
        repeat(3) {
            val b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
            renderer.render(renderEngine, Canvas(b), 960, 540)
            b.recycle()
        }
        val t4 = System.nanoTime()
        repeat(20) {
            renderEngine.stepFrame(GameConstants.FIXED_DT, inputWalkFire, renderer.virtualWidth, renderer.virtualHeight)
            val b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
            renderer.render(renderEngine, Canvas(b), 960, 540)
            b.recycle()
        }
        val renderHdrMs = (System.nanoTime() - t4) / 20_000_000.0
        renderer.releaseOffscreenResources()

        // 4. RetroSoundPlayer warmUp + rapid play dispatch
        val audio = RetroSoundPlayer()
        audio.warmUpAudio()
        val t5 = System.nanoTime()
        repeat(50) { i ->
            audio.play(if (i % 2 == 0) SoundCue.COIN else SoundCue.FIRE)
        }
        val audioDispatchUs = (System.nanoTime() - t5) / 50_000.0
        audio.release()

        println(
            "BENCHMARK_METRICS: engine_step_us=${"%.2f".format(engineStepUs)} " +
                "vorak_steady_us=${"%.2f".format(vorakSteadyUs)} " +
                "vorak_anim_us=${"%.2f".format(vorakAnimUs)} " +
                "render_standard_ms=${"%.2f".format(renderStandardMs)} " +
                "render_hdr_ms=${"%.2f".format(renderHdrMs)} " +
                "audio_dispatch_us=${"%.2f".format(audioDispatchUs)} " +
                "guard=$hudAccum"
        )
        assertTrue(hudAccum != Long.MIN_VALUE)
    }
}
