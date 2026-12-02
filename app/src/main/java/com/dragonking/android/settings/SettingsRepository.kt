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
        private val CONTROL_OPACITY = floatPreferencesKey("ctrl_opacity")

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

        private fun hudSlotOxKey(slotName: String) = floatPreferencesKey("hud_${slotName}_ox")
        private fun hudSlotOyKey(slotName: String) = floatPreferencesKey("hud_${slotName}_oy")
        private fun hudSlotScaleKey(slotName: String) = floatPreferencesKey("hud_${slotName}_scale")
        private fun hudSlotAlphaKey(slotName: String) = floatPreferencesKey("hud_${slotName}_alpha")

        private val GFX_QUALITY = stringPreferencesKey("gfx_quality")
        private val GFX_FPS = stringPreferencesKey("gfx_fps")
        private val GFX_SHADOWS = booleanPreferencesKey("gfx_shadows")
        private val GFX_DYN_RES = booleanPreferencesKey("gfx_dyn_res")
        private val GFX_AUTO_FPS_FALLBACK = booleanPreferencesKey("gfx_auto_fps_fallback")
        private val GFX_PREFS_VERSION = intPreferencesKey("gfx_prefs_version")
        private val GFX_SHOW_PERF_HUD = booleanPreferencesKey("gfx_show_perf_hud")
        private const val CURRENT_GFX_PREFS_VERSION = 2

        private val GFX_ADV_TEX = stringPreferencesKey("gfx_adv_tex")
        private val GFX_ADV_SHADOW = stringPreferencesKey("gfx_adv_shadow")
        private val GFX_ADV_AA = stringPreferencesKey("gfx_adv_aa")
        private val GFX_ADV_ANISO = stringPreferencesKey("gfx_adv_aniso")
        private val GFX_ADV_AO = stringPreferencesKey("gfx_adv_ao")
        private val GFX_ADV_LIGHT = stringPreferencesKey("gfx_adv_light")
        private val GFX_ADV_PARTICLES = stringPreferencesKey("gfx_adv_particles")
        private val GFX_ADV_VIEW_DIST = stringPreferencesKey("gfx_adv_view_dist")
        private val GFX_ADV_REFLECTION = stringPreferencesKey("gfx_adv_reflection")
        private val GFX_ADV_BLOOM = stringPreferencesKey("gfx_adv_bloom")
        private val GFX_ADV_MOTION_BLUR = booleanPreferencesKey("gfx_adv_motion_blur")
        private val GFX_ADV_DOF = booleanPreferencesKey("gfx_adv_dof")
        private val GFX_ADV_COLOR_GRADING = stringPreferencesKey("gfx_adv_color_grading")
        private val GFX_ADV_FOG = stringPreferencesKey("gfx_adv_fog")
        private val GFX_ADV_ATMOSPHERIC = stringPreferencesKey("gfx_adv_atmospheric")
        private val GFX_ADV_WEATHER = stringPreferencesKey("gfx_adv_weather")
        private val GFX_ADV_ENV_PARTICLES = stringPreferencesKey("gfx_adv_env_particles")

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
            val controlOpacity = (prefs[CONTROL_OPACITY] ?: defaults.controls.controlOpacity).coerceIn(0.25f, 1.0f)

            fun decodeTransform(slotName: String) = HudElementTransform(
                offsetXFraction = prefs[hudSlotOxKey(slotName)] ?: 0f,
                offsetYFraction = prefs[hudSlotOyKey(slotName)] ?: 0f,
                scale = prefs[hudSlotScaleKey(slotName)] ?: 1f,
                alpha = prefs[hudSlotAlphaKey(slotName)] ?: 1f
            ).clamped()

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
                ).clamped(),
                moveLeftButton = decodeTransform("move_left"),
                moveRightButton = decodeTransform("move_right"),
                ability2Button = decodeTransform("ab2"),
                ability3Button = decodeTransform("ab3"),
                ability4Button = decodeTransform("ab4"),
                ability5Button = decodeTransform("ab5"),
                ability6Button = decodeTransform("ab6")
            )

            val gfxQuality = GraphicsQuality.fromStored(prefs[GFX_QUALITY]) ?: defaults.graphics.quality
            val gfxFps = TargetFps.fromStored(prefs[GFX_FPS]) ?: defaults.graphics.targetFps
            val presetAdv = gfxQuality.profile.defaultAdvanced
            val advShadowRaw = prefs[GFX_ADV_SHADOW]?.let { runCatching { ShadowTier.valueOf(it) }.getOrNull() }
            val legacyShadowBool = prefs[GFX_SHADOWS]
            val resolvedShadowTier = advShadowRaw ?: when (legacyShadowBool) {
                false -> ShadowTier.NONE
                true -> presetAdv.shadowQuality.takeIf { it != ShadowTier.NONE } ?: ShadowTier.LOW
                null -> presetAdv.shadowQuality
            }
            val gfxAdvanced = AdvancedGraphicsSettings(
                textureQuality = prefs[GFX_ADV_TEX]?.let { runCatching { TextureQualityTier.valueOf(it) }.getOrNull() }
                    ?: presetAdv.textureQuality,
                shadowQuality = resolvedShadowTier,
                antiAliasing = prefs[GFX_ADV_AA]?.let { runCatching { AntiAliasingMode.valueOf(it) }.getOrNull() }
                    ?: presetAdv.antiAliasing,
                anisotropicFiltering = prefs[GFX_ADV_ANISO]?.let { runCatching { AnisotropicFilteringLevel.valueOf(it) }.getOrNull() }
                    ?: presetAdv.anisotropicFiltering,
                ambientOcclusion = prefs[GFX_ADV_AO]?.let { runCatching { AmbientOcclusionLevel.valueOf(it) }.getOrNull() }
                    ?: presetAdv.ambientOcclusion,
                lightingQuality = prefs[GFX_ADV_LIGHT]?.let { runCatching { LightingTier.valueOf(it) }.getOrNull() }
                    ?: presetAdv.lightingQuality,
                particleQuality = prefs[GFX_ADV_PARTICLES]?.let { runCatching { ParticleTier.valueOf(it) }.getOrNull() }
                    ?: presetAdv.particleQuality,
                viewDistance = prefs[GFX_ADV_VIEW_DIST]?.let { runCatching { RenderViewDistance.valueOf(it) }.getOrNull() }
                    ?: presetAdv.viewDistance,
                reflectionQuality = prefs[GFX_ADV_REFLECTION]?.let { runCatching { ReflectionQuality.valueOf(it) }.getOrNull() }
                    ?: presetAdv.reflectionQuality,
                postProcessing = PostProcessingSettings(
                    bloom = prefs[GFX_ADV_BLOOM]?.let { runCatching { BloomLevel.valueOf(it) }.getOrNull() }
                        ?: presetAdv.postProcessing.bloom,
                    motionBlur = prefs[GFX_ADV_MOTION_BLUR] ?: presetAdv.postProcessing.motionBlur,
                    depthOfField = prefs[GFX_ADV_DOF] ?: presetAdv.postProcessing.depthOfField,
                    colorGrading = prefs[GFX_ADV_COLOR_GRADING]?.let { runCatching { ColorGradingLevel.valueOf(it) }.getOrNull() }
                        ?: presetAdv.postProcessing.colorGrading
                ),
                environmentalEffects = EnvironmentalEffectsSettings(
                    fogQuality = prefs[GFX_ADV_FOG]?.let { runCatching { EffectQualityTier.valueOf(it) }.getOrNull() }
                        ?: presetAdv.environmentalEffects.fogQuality,
                    atmosphericEffects = prefs[GFX_ADV_ATMOSPHERIC]?.let { runCatching { EffectQualityTier.valueOf(it) }.getOrNull() }
                        ?: presetAdv.environmentalEffects.atmosphericEffects,
                    weatherEffects = prefs[GFX_ADV_WEATHER]?.let { runCatching { EffectQualityTier.valueOf(it) }.getOrNull() }
                        ?: presetAdv.environmentalEffects.weatherEffects,
                    environmentalParticles = prefs[GFX_ADV_ENV_PARTICLES]?.let { runCatching { EffectQualityTier.valueOf(it) }.getOrNull() }
                        ?: presetAdv.environmentalEffects.environmentalParticles
                )
            )
            val gfxShadows = resolvedShadowTier != ShadowTier.NONE
            val gfxDynRes = prefs[GFX_DYN_RES] ?: defaults.graphics.dynamicResolutionEnabled
            val prefsVersion = prefs[GFX_PREFS_VERSION] ?: 1
            val gfxAutoFallback = if (prefsVersion < CURRENT_GFX_PREFS_VERSION) {
                false
            } else {
                prefs[GFX_AUTO_FPS_FALLBACK] ?: defaults.graphics.autoFpsFallbackEnabled
            }
            val gfxShowPerf = prefs[GFX_SHOW_PERF_HUD] ?: defaults.graphics.showPerformanceOverlay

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
                    hudLayout = hudLayout,
                    controlOpacity = controlOpacity
                ),
                graphics = GraphicsSettingsState(
                    quality = gfxQuality,
                    targetFps = gfxFps,
                    shadowsEnabled = gfxShadows,
                    advanced = gfxAdvanced,
                    dynamicResolutionEnabled = gfxDynRes,
                    autoFpsFallbackEnabled = gfxAutoFallback,
                    showPerformanceOverlay = gfxShowPerf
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
            prefs[CONTROL_OPACITY] = settings.controls.clampedOpacity

            fun encodeTransform(slotName: String, t: HudElementTransform) {
                prefs[hudSlotOxKey(slotName)] = t.offsetXFraction
                prefs[hudSlotOyKey(slotName)] = t.offsetYFraction
                prefs[hudSlotScaleKey(slotName)] = t.scale
                prefs[hudSlotAlphaKey(slotName)] = t.alpha
            }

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

            encodeTransform("move_left", hud.moveLeftButton)
            encodeTransform("move_right", hud.moveRightButton)
            encodeTransform("ab2", hud.ability2Button)
            encodeTransform("ab3", hud.ability3Button)
            encodeTransform("ab4", hud.ability4Button)
            encodeTransform("ab5", hud.ability5Button)
            encodeTransform("ab6", hud.ability6Button)

            prefs[GFX_QUALITY] = settings.graphics.quality.name
            prefs[GFX_FPS] = settings.graphics.targetFps.name
            prefs[GFX_SHADOWS] = settings.graphics.shadowsEnabled
            prefs[GFX_DYN_RES] = settings.graphics.dynamicResolutionEnabled
            prefs[GFX_AUTO_FPS_FALLBACK] = settings.graphics.autoFpsFallbackEnabled
            prefs[GFX_PREFS_VERSION] = CURRENT_GFX_PREFS_VERSION
            prefs[GFX_SHOW_PERF_HUD] = settings.graphics.showPerformanceOverlay

            val adv = settings.graphics.advanced
            prefs[GFX_ADV_TEX] = adv.textureQuality.name
            prefs[GFX_ADV_SHADOW] = adv.shadowQuality.name
            prefs[GFX_ADV_AA] = adv.antiAliasing.name
            prefs[GFX_ADV_ANISO] = adv.anisotropicFiltering.name
            prefs[GFX_ADV_AO] = adv.ambientOcclusion.name
            prefs[GFX_ADV_LIGHT] = adv.lightingQuality.name
            prefs[GFX_ADV_PARTICLES] = adv.particleQuality.name
            prefs[GFX_ADV_VIEW_DIST] = adv.viewDistance.name
            prefs[GFX_ADV_REFLECTION] = adv.reflectionQuality.name
            prefs[GFX_ADV_BLOOM] = adv.postProcessing.bloom.name
            prefs[GFX_ADV_MOTION_BLUR] = adv.postProcessing.motionBlur
            prefs[GFX_ADV_DOF] = adv.postProcessing.depthOfField
            prefs[GFX_ADV_COLOR_GRADING] = adv.postProcessing.colorGrading.name
            prefs[GFX_ADV_FOG] = adv.environmentalEffects.fogQuality.name
            prefs[GFX_ADV_ATMOSPHERIC] = adv.environmentalEffects.atmosphericEffects.name
            prefs[GFX_ADV_WEATHER] = adv.environmentalEffects.weatherEffects.name
            prefs[GFX_ADV_ENV_PARTICLES] = adv.environmentalEffects.environmentalParticles.name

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
