package com.dragonking.android.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.dragonking.android.settings.VibrationEventId
import com.dragonking.android.settings.VibrationSettingsState
import kotlin.math.roundToInt

/**
 * Hardware haptic feedback dispatcher honoring master toggle, intensity (0..100),
 * and per-event toggles. Safe no-op when running on headless JVM tests or devices without vibrator.
 */
class HapticFeedbackManager(context: Context? = null) {
    private val vibrator: Vibrator? = runCatching {
        if (context == null) {
            null
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    fun trigger(event: VibrationEventId, settings: VibrationSettingsState) {
        if (!settings.isEventEnabled(event)) return
        val vib = vibrator ?: return
        runCatching {
            if (!vib.hasVibrator()) return
            val baseDurationMs = when (event) {
                VibrationEventId.BUTTON_INTERACTION -> 14L
                VibrationEventId.REWARD_COLLECTED -> 18L
                VibrationEventId.LANDING -> 20L
                VibrationEventId.CHARACTER_JUMP -> 22L
                VibrationEventId.ENEMY_DEFEATED -> 32L
                VibrationEventId.GAME_START -> 36L
                VibrationEventId.TAKING_DAMAGE -> 65L
                VibrationEventId.LEVEL_COMPLETED -> 85L
                VibrationEventId.CHARACTER_DEATH -> 125L
            }
            val baseAmplitude = when (event) {
                VibrationEventId.BUTTON_INTERACTION -> 95
                VibrationEventId.REWARD_COLLECTED -> 125
                VibrationEventId.LANDING -> 120
                VibrationEventId.CHARACTER_JUMP -> 135
                VibrationEventId.ENEMY_DEFEATED -> 175
                VibrationEventId.GAME_START -> 150
                VibrationEventId.TAKING_DAMAGE -> 220
                VibrationEventId.LEVEL_COMPLETED -> 210
                VibrationEventId.CHARACTER_DEATH -> 255
            }
            val scaledAmp = ((baseAmplitude * settings.intensity) / 100f)
                .roundToInt()
                .coerceIn(1, 255)
            val scaledDuration = (baseDurationMs * (0.55f + 0.45f * (settings.intensity / 100f)))
                .roundToInt()
                .toLong()
                .coerceAtLeast(8L)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(scaledDuration, scaledAmp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(scaledDuration)
            }
        }
    }
}
