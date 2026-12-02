package com.dragonking.android.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.dragonking.android.settings.SoundChannelId
import com.dragonking.android.settings.SoundSettingsState
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

enum class SoundCue(val channel: SoundChannelId) {
    JUMP(SoundChannelId.JUMP_SOUNDS),
    DOUBLE_JUMP(SoundChannelId.JUMP_SOUNDS),
    LANDING(SoundChannelId.LANDING_SOUNDS),
    COIN(SoundChannelId.REWARD_SOUNDS),
    FIRE(SoundChannelId.COMBAT_SOUNDS),
    TAIL_SWIPE(SoundChannelId.COMBAT_SOUNDS),
    FIRE_BLAST(SoundChannelId.COMBAT_SOUNDS),
    CRATE_BURN(SoundChannelId.COMBAT_SOUNDS),
    HURT(SoundChannelId.CHARACTER_SOUNDS),
    DEATH(SoundChannelId.CHARACTER_SOUNDS),
    ENEMY_DEFEAT(SoundChannelId.ENEMY_SOUNDS),
    ENVIRONMENT(SoundChannelId.ENVIRONMENT_SOUNDS),
    RUMBLE(SoundChannelId.ENVIRONMENT_SOUNDS),
    SPLASH(SoundChannelId.ENVIRONMENT_SOUNDS),
    CRACK_BREAK(SoundChannelId.COMBAT_SOUNDS),
    TRAP_TRIGGER(SoundChannelId.ENVIRONMENT_SOUNDS),
    WIND_GUST(SoundChannelId.ENVIRONMENT_SOUNDS),
    BOSS_ROAR(SoundChannelId.ENEMY_SOUNDS),
    UI_CLICK(SoundChannelId.UI_SOUNDS),
    VICTORY(SoundChannelId.REWARD_SOUNDS)
}

/**
 * Lightweight, allocation-minimal 8-bit chiptune PCM sound & music synthesizer.
 * Honors master volume, master toggle, and individual channel volumes/toggles.
 * Safe against headless/emulator audio failures.
 */
class RetroSoundPlayer {
    @Volatile
    var enabled: Boolean = true

    @Volatile
    var soundSettings: SoundSettingsState = SoundSettingsState()

    @Volatile
    private var musicShouldPlay: Boolean = false

    @Volatile
    private var musicGain: Float = 0f

    private var musicThread: Thread? = null
    private val musicLock = Any()

    private val sfxThreadCounter = AtomicInteger(0)
    private val activeSfxCount = AtomicInteger(0)
    private val lastCuePlayMs = ConcurrentHashMap<SoundCue, Long>()
    @Volatile
    private var released: Boolean = false

    private val executor by lazy {
        Executors.newFixedThreadPool(4) { runnable ->
            Thread(runnable, "DragonKingSfx-${sfxThreadCounter.incrementAndGet()}").apply {
                isDaemon = true
            }
        }
    }
    private val clips: Map<SoundCue, ShortArray> by lazy { buildClips() }
    private val musicLoopSamples: ShortArray by lazy { buildMusicLoop() }

    fun applySettings(settings: SoundSettingsState, allowMusicPlayback: Boolean) {
        if (released) return
        soundSettings = settings
        enabled = settings.masterEnabled
        val targetMusicGain = if (allowMusicPlayback) {
            settings.effectiveGain(SoundChannelId.BACKGROUND_MUSIC)
        } else {
            0f
        }
        musicGain = targetMusicGain
        val wantMusic = targetMusicGain > 0.01f
        if (wantMusic != musicShouldPlay) {
            musicShouldPlay = wantMusic
            if (wantMusic) {
                startMusicLoopIfNeeded()
            }
        }
    }

    fun stopMusic() {
        musicShouldPlay = false
    }

    fun release() {
        released = true
        musicShouldPlay = false
        runCatching { executor.shutdownNow() }
    }

    fun warmUpAudio(): Int {
        // Materializes synthesized chiptune PCM clips and the background music buffer up front
        val clipCount = clips.size
        val loopLen = musicLoopSamples.size
        return clipCount + if (loopLen > 0) 1 else 0
    }

    fun play(cue: SoundCue) {
        if (released || !enabled) return
        val gain = soundSettings.effectiveGain(cue.channel)
        if (gain <= 0.01f) return
        val nowMs = System.currentTimeMillis()
        val prevMs = lastCuePlayMs[cue] ?: 0L
        if (nowMs - prevMs < 24L) return
        if (activeSfxCount.get() >= MAX_CONCURRENT_SFX) return
        lastCuePlayMs[cue] = nowMs
        runCatching {
            val samples = clips[cue] ?: return
            executor.execute {
                if (released) return@execute
                activeSfxCount.incrementAndGet()
                try {
                    playSamples(samples, gain)
                } finally {
                    activeSfxCount.decrementAndGet()
                }
            }
        }
    }

    private fun startMusicLoopIfNeeded() {
        synchronized(musicLock) {
            if (musicThread?.isAlive == true) return
            val t = Thread({
                runCatching {
                    val sampleRate = 22050
                    val chunkSamples = 2205 // 100ms chunks for responsive mute/volume changes
                    val minBufBytes = AudioTrack.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                    ).coerceAtLeast(chunkSamples * 4)

                    val track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(minBufBytes)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()

                    val loop = musicLoopSamples
                    val scaledBuf = ShortArray(chunkSamples)
                    var cursor = 0
                    track.play()

                    try {
                        while (musicShouldPlay && enabled) {
                            val g = musicGain
                            if (g <= 0.01f) {
                                Thread.sleep(80L)
                                continue
                            }
                            for (i in 0 until chunkSamples) {
                                val raw = loop[cursor]
                                scaledBuf[i] = (raw * g).roundToInt()
                                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                    .toShort()
                                cursor++
                                if (cursor >= loop.size) cursor = 0
                            }
                            track.write(scaledBuf, 0, chunkSamples)
                        }
                    } finally {
                        runCatching {
                            track.pause()
                            track.flush()
                            track.stop()
                            track.release()
                        }
                    }
                }
            }, "DragonKingBgmThread").apply {
                isDaemon = true
            }
            musicThread = t
            t.start()
        }
    }

    private fun playSamples(baseSamples: ShortArray, gain: Float) {
        runCatching {
            val sampleRate = 22050
            val samples = if (gain >= 0.99f) {
                baseSamples
            } else {
                ShortArray(baseSamples.size) { i ->
                    (baseSamples[i] * gain).roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }
            }
            val minBufBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(samples.size * 2)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBufBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(samples, 0, samples.size)
            track.play()
            val durationMs = ((samples.size * 1000L) / sampleRate) + 30L
            Thread.sleep(durationMs)
            track.stop()
            track.release()
        }
    }

    private fun buildClips(): Map<SoundCue, ShortArray> = mapOf(
        SoundCue.JUMP to synthSweep(startHz = 280f, endHz = 560f, durationSec = 0.09f, amp = 0.25f),
        SoundCue.DOUBLE_JUMP to synthSweep(startHz = 420f, endHz = 820f, durationSec = 0.11f, amp = 0.26f),
        SoundCue.LANDING to synthSweep(startHz = 150f, endHz = 72f, durationSec = 0.06f, amp = 0.20f),
        SoundCue.COIN to synthTwoTone(hz1 = 880f, hz2 = 1318f, durationSec = 0.12f, amp = 0.24f),
        SoundCue.FIRE to synthNoiseBurst(durationSec = 0.09f, amp = 0.20f),
        SoundCue.TAIL_SWIPE to synthSweep(startHz = 360f, endHz = 115f, durationSec = 0.14f, amp = 0.27f),
        SoundCue.FIRE_BLAST to synthSweep(startHz = 220f, endHz = 78f, durationSec = 0.22f, amp = 0.30f),
        SoundCue.CRATE_BURN to synthNoiseBurst(durationSec = 0.12f, amp = 0.22f),
        SoundCue.HURT to synthSweep(startHz = 260f, endHz = 110f, durationSec = 0.18f, amp = 0.30f),
        SoundCue.DEATH to synthSweep(startHz = 220f, endHz = 68f, durationSec = 0.34f, amp = 0.32f),
        SoundCue.ENEMY_DEFEAT to synthTwoTone(hz1 = 330f, hz2 = 660f, durationSec = 0.12f, amp = 0.25f),
        SoundCue.ENVIRONMENT to synthTwoTone(hz1 = 523f, hz2 = 784f, durationSec = 0.13f, amp = 0.20f),
        SoundCue.RUMBLE to synthSweep(startHz = 95f, endHz = 42f, durationSec = 0.26f, amp = 0.28f),
        SoundCue.SPLASH to synthNoiseBurst(durationSec = 0.14f, amp = 0.19f),
        SoundCue.CRACK_BREAK to synthNoiseBurst(durationSec = 0.16f, amp = 0.25f),
        SoundCue.TRAP_TRIGGER to synthTwoTone(hz1 = 440f, hz2 = 220f, durationSec = 0.11f, amp = 0.21f),
        SoundCue.WIND_GUST to synthSweep(startHz = 180f, endHz = 340f, durationSec = 0.20f, amp = 0.14f),
        SoundCue.BOSS_ROAR to synthSweep(startHz = 145f, endHz = 56f, durationSec = 0.36f, amp = 0.31f),
        SoundCue.UI_CLICK to synthSweep(startHz = 660f, endHz = 880f, durationSec = 0.035f, amp = 0.14f),
        SoundCue.VICTORY to synthTwoTone(hz1 = 587f, hz2 = 1175f, durationSec = 0.28f, amp = 0.26f)
    )

    private fun buildMusicLoop(): ShortArray {
        val sr = 22050
        // 16-step gentle fantasy adventure chiptune arpeggio (D minor / F major heroic progression)
        val notes = floatArrayOf(
            293.66f, 349.23f, 440.00f, 523.25f,
            440.00f, 349.23f, 293.66f, 329.63f,
            261.63f, 329.63f, 392.00f, 523.25f,
            392.00f, 329.63f, 293.66f, 220.00f
        )
        val noteSamples = (sr * 0.22f).toInt()
        val total = notes.size * noteSamples
        val out = ShortArray(total)
        var phase = 0.0
        var bassPhase = 0.0
        for (nIdx in notes.indices) {
            val freq = notes[nIdx]
            val bassFreq = if (nIdx < 8) 146.83f else 130.81f
            for (i in 0 until noteSamples) {
                val localT = i.toFloat() / noteSamples.toFloat()
                phase += 2.0 * PI * freq / sr
                bassPhase += 2.0 * PI * bassFreq / sr
                val lead = (sin(phase) * 0.65 + sin(phase * 2.0) * 0.20).toFloat()
                val bass = (if (sin(bassPhase) >= 0.0) 0.28f else -0.28f)
                val env = (1f - localT * 0.65f) * (localT * 12f).coerceAtMost(1f)
                val sample = (lead * 0.09f * env) + (bass * 0.05f * (1f - localT * 0.4f))
                out[nIdx * noteSamples + i] = (sample * 32767f).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
        }
        return out
    }

    private fun synthSweep(startHz: Float, endHz: Float, durationSec: Float, amp: Float): ShortArray {
        val sr = 22050
        val count = (sr * durationSec).toInt().coerceAtLeast(1)
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val freq = startHz + (endHz - startHz) * t
            phase += 2.0 * PI * freq / sr
            val wave = if (sin(phase) >= 0.0) 1f else -1f
            val env = (1f - t)
            out[i] = (wave * amp * env * 32767f).toInt().toShort()
        }
        return out
    }

    private fun synthTwoTone(hz1: Float, hz2: Float, durationSec: Float, amp: Float): ShortArray {
        val sr = 22050
        val count = (sr * durationSec).toInt().coerceAtLeast(1)
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val freq = if (t < 0.4f) hz1 else hz2
            phase += 2.0 * PI * freq / sr
            val wave = if (sin(phase) >= 0.0) 1f else -1f
            val env = (1f - t * 0.7f)
            out[i] = (wave * amp * env * 32767f).toInt().toShort()
        }
        return out
    }

    private fun synthNoiseBurst(durationSec: Float, amp: Float): ShortArray {
        val sr = 22050
        val count = (sr * durationSec).toInt().coerceAtLeast(1)
        val out = ShortArray(count)
        val rng = Random(7)
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val sample = (rng.nextFloat() * 2f - 1f) * (1f - t) * amp
            out[i] = (sample * 32767f).toInt().toShort()
        }
        return out
    }

    companion object {
        private const val MAX_CONCURRENT_SFX = 6
    }
}
