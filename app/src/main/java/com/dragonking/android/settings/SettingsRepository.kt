package com.dragonking.android.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.dragonSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dragon_king_settings"
)

/**
 * Local DataStore-backed persistence for all Dragon King settings.
 * Falls back safely to in-memory storage when constructed without a Context (e.g. JVM unit tests).
 */
class SettingsRepository(context: Context? = null) {
    private val dataStore: DataStore<Preferences>? = context?.applicationContext?.dragonSettingsDataStore
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val memoryState = MutableStateFlow(GameSettings())

    fun observe(onLoaded: (GameSettings) -> Unit) {
        val store = dataStore ?: return
        ioScope.launch {
            runCatching {
                store.data.map { prefs -> decode(prefs) }.collect { loaded ->
                    onLoaded(loaded)
                }
            }
        }
    }

    suspend fun loadInitial(): GameSettings {
        val store = dataStore ?: return memoryState.value
        return runCatching {
            val prefs = store.data.first()
            decode(prefs)
        }.getOrDefault(GameSettings())
    }

    fun save(settings: GameSettings) {
        memoryState.value = settings
        val store = dataStore ?: return
        ioScope.launch {
            runCatching {
                store.edit { prefs -> encode(prefs, settings) }
            }
        }
    }

    fun observeFlow(): Flow<GameSettings> =
        dataStore?.data?.map { decode(it) } ?: memoryState

    companion object Keys {
        private val CONTROL_MODE = stringPreferencesKey("ctrl_mode")
        private val JOYSTICK_MODE = stringPreferencesKey("ctrl_joystick_mode")
        private val JUMP_INPUT_MODE = stringPreferencesKey("ctrl_jump_mode")
        private val VIEW_DISTANCE = stringPreferencesKey("ctrl_view_distance")

        private val HUD_MOVE_OX = floatPreferencesKey("hud_move_ox")
        private val HUD_MOVE_OY = floatPreferencesKey("hud_move_oy")
        private val HUD_MOVE_SCALE = floatPreferencesKey("hud_move_scale")
        private val HUD_MOVE_ALPHA = floatPreferencesKey("hud_move_alpha")

        private val HUD_FIRE_OX = floatPreferencesKey("hud_fire_ox")
        private val HUD_FIRE_OY = floatPreferencesKey("hud_fire_oy")
        private val HUD_FIRE_SCALE = floatPreferencesKey("hud_fire_scale")
        private val HUD_FIRE_ALPHA = floatPreferencesKey("hud_fire_alpha")

        private val HUD_JUMP_OX = floatPreferencesKey("hud_jump_ox")
        private val HUD_JUMP_OY = floatPreferencesKey("hud_jump_oy")
        private val HUD_JUMP_SCALE = floatPreferencesKey("hud_jump_scale")
        private val HUD_JUMP_ALPHA = floatPreferencesKey("hud_jump_alpha")

        private val HUD_PAUSE_OX = floatPreferencesKey("hud_pause_ox")
        private val HUD_PAUSE_OY = floatPreferencesKey("hud_pause_oy")
        private val HUD_PAUSE_SCALE = floatPreferencesKey("hud_pause_scale")
        private val HUD_PAUSE_ALPHA = floatPreferencesKey("hud_pause_alpha")

        private val GFX_QUALITY = stringPreferencesKey("gfx_quality")
        private val GFX_FPS = stringPreferencesKey("gfx_fps")
        private val GFX_SHADOWS = booleanPreferencesKey("gfx_shadows")

        private val SND_MASTER_ON = booleanPreferencesKey("snd_master_on")
        private val SND_MASTER_VOL = intPreferencesKey("snd_master_vol")

        private val VIB_MASTER_ON = booleanPreferencesKey("vib_master_on")
        private val VIB_INTENSITY = intPreferencesKey("vib_intensity")
        private val VIB_GAME_START = booleanPreferencesKey("vib_game_start")
        private val VIB_CHAR_JUMP = booleanPreferencesKey("vib_char_jump")
        private val VIB_LANDING = booleanPreferencesKey("vib_landing")
        private val VIB_DAMAGE = booleanPreferencesKey("vib_damage")
        private val VIB_DEATH = booleanPreferencesKey("vib_death")
        private val VIB_ENEMY = booleanPreferencesKey("vib_enemy")
        private val VIB_LEVEL_CLEAR = booleanPreferencesKey("vib_level_clear")
        private val VIB_REWARD = booleanPreferencesKey("vib_reward")
        private val VIB_BUTTON = booleanPreferencesKey("vib_button")

        private val NOTIF_MASTER_ON = booleanPreferencesKey("notif_master_on")
        private val NOTIF_UPDATES = booleanPreferencesKey("notif_updates")
        private val NOTIF_EVENTS = booleanPreferencesKey("notif_events")
        private val NOTIF_MISSION = booleanPreferencesKey("notif_mission")
        private val NOTIF_DAILY = booleanPreferencesKey("notif_daily")
        private val NOTIF_SPECIAL = booleanPreferencesKey("notif_special")

        private fun sndOnKey(id: SoundChannelId) = booleanPreferencesKey("snd_${id.name.lowercase()}_on")
        private fun sndVolKey(id: SoundChannelId) = intPreferencesKey("snd_${id.name.lowercase()}_vol")

        fun decode(prefs: Preferences): GameSettings {
            val defaults = GameSettings()
            val controlMode = prefs[CONTROL_MODE]?.let { runCatching { ControlMode.valueOf(it) }.getOrNull() }
                ?: defaults.controls.controlMode
            val joystickMode = prefs[JOYSTICK_MODE]?.let { runCatching { JoystickMode.valueOf(it) }.getOrNull() }
                ?: defaults.controls.joystickMode
            val jumpMode = prefs[JUMP_INPUT_MODE]?.let { runCatching { JumpInputMode.valueOf(it) }.getOrNull() }
                ?: defaults.controls.jumpInputMode
            val viewDistance = prefs[VIEW_DISTANCE]?.let { runCatching { ViewDistance.valueOf(it) }.getOrNull() }
                ?: defaults.controls.viewDistance

            val hudLayout = CustomHudLayout(
                moveControl = HudElementTransform(
                    offsetXFraction = prefs[HUD_MOVE_OX] ?: 0f,
                    offsetYFraction = prefs[HUD_MOVE_OY] ?: 0f,
                    scale = prefs[HUD_MOVE_SCALE] ?: 1f,
                    alpha = prefs[HUD_MOVE_ALPHA] ?: 1f
                ).clamped(),
                fireButton = HudElementTransform(
                    offsetXFraction = prefs[HUD_FIRE_OX] ?: 0f,
                    offsetYFraction = prefs[HUD_FIRE_OY] ?: 0f,
                    scale = prefs[HUD_FIRE_SCALE] ?: 1f,
                    alpha = prefs[HUD_FIRE_ALPHA] ?: 1f
                ).clamped(),
                jumpButton = HudElementTransform(
                    offsetXFraction = prefs[HUD_JUMP_OX] ?: 0f,
                    offsetYFraction = prefs[HUD_JUMP_OY] ?: 0f,
                    scale = prefs[HUD_JUMP_SCALE] ?: 1f,
                    alpha = prefs[HUD_JUMP_ALPHA] ?: 1f
                ).clamped(),
                pauseButton = HudElementTransform(
                    offsetXFraction = prefs[HUD_PAUSE_OX] ?: 0f,
                    offsetYFraction = prefs[HUD_PAUSE_OY] ?: 0f,
                    scale = prefs[HUD_PAUSE_SCALE] ?: 1f,
                    alpha = prefs[HUD_PAUSE_ALPHA] ?: 1f
                ).clamped()
            )

            val gfxQuality = prefs[GFX_QUALITY]?.let { runCatching { GraphicsQuality.valueOf(it) }.getOrNull() }
                ?: defaults.graphics.quality
            val gfxFps = prefs[GFX_FPS]?.let { runCatching { TargetFps.valueOf(it) }.getOrNull() }
                ?: defaults.graphics.targetFps
            val gfxShadows = prefs[GFX_SHADOWS] ?: defaults.graphics.shadowsEnabled

            var sound = SoundSettingsState(
                masterEnabled = prefs[SND_MASTER_ON] ?: defaults.sound.masterEnabled,
                masterVolume = (prefs[SND_MASTER_VOL] ?: defaults.sound.masterVolume).coerceIn(0, 100)
            )
            for (ch in SoundChannelId.entries) {
                val chDefault = defaults.sound.channel(ch)
                sound = sound.withChannel(
                    ch,
                    SoundChannelState(
                        enabled = prefs[sndOnKey(ch)] ?: chDefault.enabled,
                        volume = (prefs[sndVolKey(ch)] ?: chDefault.volume).coerceIn(0, 100)
                    )
                )
            }

            val vibration = VibrationSettingsState(
                masterEnabled = prefs[VIB_MASTER_ON] ?: defaults.vibration.masterEnabled,
                intensity = (prefs[VIB_INTENSITY] ?: defaults.vibration.intensity).coerceIn(0, 100),
                gameStart = prefs[VIB_GAME_START] ?: defaults.vibration.gameStart,
                characterJump = prefs[VIB_CHAR_JUMP] ?: defaults.vibration.characterJump,
                landing = prefs[VIB_LANDING] ?: defaults.vibration.landing,
                takingDamage = prefs[VIB_DAMAGE] ?: defaults.vibration.takingDamage,
                characterDeath = prefs[VIB_DEATH] ?: defaults.vibration.characterDeath,
                enemyDefeated = prefs[VIB_ENEMY] ?: defaults.vibration.enemyDefeated,
                levelCompleted = prefs[VIB_LEVEL_CLEAR] ?: defaults.vibration.levelCompleted,
                rewardCollected = prefs[VIB_REWARD] ?: defaults.vibration.rewardCollected,
                buttonInteraction = prefs[VIB_BUTTON] ?: defaults.vibration.buttonInteraction
            )

            val notifications = NotificationSettingsState(
                masterEnabled = prefs[NOTIF_MASTER_ON] ?: defaults.notifications.masterEnabled,
                gameUpdates = prefs[NOTIF_UPDATES] ?: defaults.notifications.gameUpdates,
                newEvents = prefs[NOTIF_EVENTS] ?: defaults.notifications.newEvents,
                missionRewards = prefs[NOTIF_MISSION] ?: defaults.notifications.missionRewards,
                dailyRewards = prefs[NOTIF_DAILY] ?: defaults.notifications.dailyRewards,
                specialAnnouncements = prefs[NOTIF_SPECIAL] ?: defaults.notifications.specialAnnouncements
            )

            return GameSettings(
                controls = ControlsSettingsState(
                    controlMode = controlMode,
                    joystickMode = joystickMode,
                    jumpInputMode = jumpMode,
                    viewDistance = viewDistance,
                    hudLayout = hudLayout
                ),
                graphics = GraphicsSettingsState(
                    quality = gfxQuality,
                    targetFps = gfxFps,
                    shadowsEnabled = gfxShadows
                ),
                sound = sound,
                vibration = vibration,
                notifications = notifications
            )
        }

        fun encode(prefs: androidx.datastore.preferences.core.MutablePreferences, settings: GameSettings) {
            prefs[CONTROL_MODE] = settings.controls.controlMode.name
            prefs[JOYSTICK_MODE] = settings.controls.joystickMode.name
            prefs[JUMP_INPUT_MODE] = settings.controls.jumpInputMode.name
            prefs[VIEW_DISTANCE] = settings.controls.viewDistance.name

            val hud = settings.controls.hudLayout
            prefs[HUD_MOVE_OX] = hud.moveControl.offsetXFraction
            prefs[HUD_MOVE_OY] = hud.moveControl.offsetYFraction
            prefs[HUD_MOVE_SCALE] = hud.moveControl.scale
            prefs[HUD_MOVE_ALPHA] = hud.moveControl.alpha

            prefs[HUD_FIRE_OX] = hud.fireButton.offsetXFraction
            prefs[HUD_FIRE_OY] = hud.fireButton.offsetYFraction
            prefs[HUD_FIRE_SCALE] = hud.fireButton.scale
            prefs[HUD_FIRE_ALPHA] = hud.fireButton.alpha

            prefs[HUD_JUMP_OX] = hud.jumpButton.offsetXFraction
            prefs[HUD_JUMP_OY] = hud.jumpButton.offsetYFraction
            prefs[HUD_JUMP_SCALE] = hud.jumpButton.scale
            prefs[HUD_JUMP_ALPHA] = hud.jumpButton.alpha

            prefs[HUD_PAUSE_OX] = hud.pauseButton.offsetXFraction
            prefs[HUD_PAUSE_OY] = hud.pauseButton.offsetYFraction
            prefs[HUD_PAUSE_SCALE] = hud.pauseButton.scale
            prefs[HUD_PAUSE_ALPHA] = hud.pauseButton.alpha

            prefs[GFX_QUALITY] = settings.graphics.quality.name
            prefs[GFX_FPS] = settings.graphics.targetFps.name
            prefs[GFX_SHADOWS] = settings.graphics.shadowsEnabled

            prefs[SND_MASTER_ON] = settings.sound.masterEnabled
            prefs[SND_MASTER_VOL] = settings.sound.masterVolume
            for (ch in SoundChannelId.entries) {
                val state = settings.sound.channel(ch)
                prefs[sndOnKey(ch)] = state.enabled
                prefs[sndVolKey(ch)] = state.volume
            }

            prefs[VIB_MASTER_ON] = settings.vibration.masterEnabled
            prefs[VIB_INTENSITY] = settings.vibration.intensity
            prefs[VIB_GAME_START] = settings.vibration.gameStart
            prefs[VIB_CHAR_JUMP] = settings.vibration.characterJump
            prefs[VIB_LANDING] = settings.vibration.landing
            prefs[VIB_DAMAGE] = settings.vibration.takingDamage
            prefs[VIB_DEATH] = settings.vibration.characterDeath
            prefs[VIB_ENEMY] = settings.vibration.enemyDefeated
            prefs[VIB_LEVEL_CLEAR] = settings.vibration.levelCompleted
            prefs[VIB_REWARD] = settings.vibration.rewardCollected
            prefs[VIB_BUTTON] = settings.vibration.buttonInteraction

            prefs[NOTIF_MASTER_ON] = settings.notifications.masterEnabled
            prefs[NOTIF_UPDATES] = settings.notifications.gameUpdates
            prefs[NOTIF_EVENTS] = settings.notifications.newEvents
            prefs[NOTIF_MISSION] = settings.notifications.missionRewards
            prefs[NOTIF_DAILY] = settings.notifications.dailyRewards
            prefs[NOTIF_SPECIAL] = settings.notifications.specialAnnouncements
        }
    }
}
