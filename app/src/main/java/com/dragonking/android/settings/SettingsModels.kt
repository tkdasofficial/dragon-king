package com.dragonking.android.settings

enum class SettingsCategory(val title: String, val tag: String) {
    CONTROLS("CONTROLS", "settings_nav_controls"),
    GRAPHICS("GRAPHICS", "settings_nav_graphics"),
    SOUND("SOUND", "settings_nav_sound"),
    VIBRATION("VIBRATION", "settings_nav_vibration"),
    NOTIFICATIONS("NOTIFICATIONS", "settings_nav_notifications"),
    BACKUP("PROFILE & BACKUP", "settings_nav_backup")
}

enum class ControlMode(val label: String) {
    BUTTONS("Buttons"),
    JOYSTICK("Joystick")
}

enum class JoystickMode(val label: String) {
    FIXED("Fixed"),
    DYNAMIC("Dynamic")
}

enum class JumpInputMode(val label: String) {
    TAP("Tap"),
    HOLD("Hold")
}

enum class ViewDistance(val label: String, val virtualHeight: Int) {
    CLOSE("Close", 156),
    NORMAL("Normal", 192),
    FAR("Far", 232)
}

enum class TextureQualityTier(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    ULTRA("Ultra")
}

enum class LightingTier(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    ULTRA("Ultra")
}

enum class ShadowTier(val label: String) {
    NONE("Off"),
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    ULTRA("Ultra")
}

enum class AntiAliasingMode(val label: String) {
    OFF("Off"),
    FXAA("FXAA"),
    MSAA("MSAA"),
    TAA("TAA")
}

enum class AnisotropicFilteringLevel(val label: String, val factor: Int) {
    OFF("Off", 1),
    X2("2x", 2),
    X4("4x", 4),
    X8("8x", 8),
    X16("16x", 16)
}

enum class AmbientOcclusionLevel(val label: String) {
    OFF("Off"),
    LOW("Low"),
    HIGH("High")
}

enum class ParticleTier(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    ULTRA("Ultra")
}

enum class RenderViewDistance(val label: String, val virtualHeight: Int, val lodMarginTiles: Int) {
    NEAR("Near", 156, 1),
    MEDIUM("Medium", 192, 2),
    FAR("Far", 232, 3),
    ULTRA("Ultra", 256, 4)
}

enum class ReflectionQuality(val label: String) {
    OFF("Off"),
    LOW("Low"),
    HIGH("High")
}

enum class BloomLevel(val label: String) {
    OFF("Off"),
    LOW("Low"),
    HIGH("High")
}

enum class ColorGradingLevel(val label: String) {
    LOW("Low"),
    HIGH("High")
}

enum class EffectQualityTier(val label: String) {
    OFF("Off"),
    LOW("Low"),
    HIGH("High")
}

data class PostProcessingSettings(
    val bloom: BloomLevel = BloomLevel.LOW,
    val motionBlur: Boolean = false,
    val depthOfField: Boolean = false,
    val colorGrading: ColorGradingLevel = ColorGradingLevel.LOW
)

data class EnvironmentalEffectsSettings(
    val fogQuality: EffectQualityTier = EffectQualityTier.LOW,
    val atmosphericEffects: EffectQualityTier = EffectQualityTier.LOW,
    val weatherEffects: EffectQualityTier = EffectQualityTier.LOW,
    val environmentalParticles: EffectQualityTier = EffectQualityTier.LOW
)

data class AdvancedGraphicsSettings(
    val textureQuality: TextureQualityTier = TextureQualityTier.MEDIUM,
    val shadowQuality: ShadowTier = ShadowTier.LOW,
    val antiAliasing: AntiAliasingMode = AntiAliasingMode.FXAA,
    val anisotropicFiltering: AnisotropicFilteringLevel = AnisotropicFilteringLevel.X2,
    val ambientOcclusion: AmbientOcclusionLevel = AmbientOcclusionLevel.OFF,
    val lightingQuality: LightingTier = LightingTier.MEDIUM,
    val particleQuality: ParticleTier = ParticleTier.MEDIUM,
    val viewDistance: RenderViewDistance = RenderViewDistance.MEDIUM,
    val reflectionQuality: ReflectionQuality = ReflectionQuality.OFF,
    val postProcessing: PostProcessingSettings = PostProcessingSettings(),
    val environmentalEffects: EnvironmentalEffectsSettings = EnvironmentalEffectsSettings()
)

data class GraphicsQualityProfile(
    val quality: GraphicsQuality,
    val referenceWidth: Int,
    val referenceHeight: Int,
    val useHdrPipeline: Boolean,
    val defaultAdvanced: AdvancedGraphicsSettings
) {
    val textureQuality: TextureQualityTier get() = defaultAdvanced.textureQuality
    val lightingQuality: LightingTier get() = defaultAdvanced.lightingQuality
    val shadowQuality: ShadowTier get() = defaultAdvanced.shadowQuality
    val particleQuality: ParticleTier get() = defaultAdvanced.particleQuality
    val shadowsDefaultEnabled: Boolean get() = defaultAdvanced.shadowQuality != ShadowTier.NONE
    val filterTextures: Boolean
        get() = defaultAdvanced.antiAliasing != AntiAliasingMode.OFF ||
            defaultAdvanced.anisotropicFiltering != AnisotropicFilteringLevel.OFF
    val useLowResTerrainTextures: Boolean get() = defaultAdvanced.textureQuality == TextureQualityTier.LOW
    val useHighResGameplayEntities: Boolean get() = defaultAdvanced.textureQuality >= TextureQualityTier.MEDIUM
    val useUltraResLobbyDragon: Boolean get() = defaultAdvanced.textureQuality >= TextureQualityTier.HIGH

    val summaryText: String
        get() = buildString {
            append("${referenceWidth}×${referenceHeight}")
            if (useHdrPipeline) append(" HDR")
            append(" • ${textureQuality.label} Tex • ${lightingQuality.label} Light • ${shadowQuality.label} Shadow • ${defaultAdvanced.antiAliasing.label}")
        }
}

enum class GraphicsQuality(
    val label: String,
    val referenceWidth: Int,
    val referenceHeight: Int
) {
    SMOOTH("Smooth", 960, 540),
    STANDARD("Standard", 1280, 720),
    HD("HD", 1600, 900),
    FULL_HD("Full HD", 1920, 1080),
    HDR("HDR", 1920, 1080),
    ULTRA_HDR("Ultra HDR", 2560, 1440),
    EXTREME("Extreme", 3840, 2160);

    val profile: GraphicsQualityProfile
        get() = when (this) {
            SMOOTH -> GraphicsQualityProfile(
                quality = SMOOTH,
                referenceWidth = 960,
                referenceHeight = 540,
                useHdrPipeline = false,
                defaultAdvanced = AdvancedGraphicsSettings(
                    textureQuality = TextureQualityTier.LOW,
                    shadowQuality = ShadowTier.NONE,
                    antiAliasing = AntiAliasingMode.OFF,
                    anisotropicFiltering = AnisotropicFilteringLevel.OFF,
                    ambientOcclusion = AmbientOcclusionLevel.OFF,
                    lightingQuality = LightingTier.LOW,
                    particleQuality = ParticleTier.LOW,
                    viewDistance = RenderViewDistance.NEAR,
                    reflectionQuality = ReflectionQuality.OFF,
                    postProcessing = PostProcessingSettings(
                        bloom = BloomLevel.OFF,
                        motionBlur = false,
                        depthOfField = false,
                        colorGrading = ColorGradingLevel.LOW
                    ),
                    environmentalEffects = EnvironmentalEffectsSettings(
                        fogQuality = EffectQualityTier.OFF,
                        atmosphericEffects = EffectQualityTier.OFF,
                        weatherEffects = EffectQualityTier.OFF,
                        environmentalParticles = EffectQualityTier.OFF
                    )
                )
            )
            STANDARD -> GraphicsQualityProfile(
                quality = STANDARD,
                referenceWidth = 1280,
                referenceHeight = 720,
                useHdrPipeline = false,
                defaultAdvanced = AdvancedGraphicsSettings(
                    textureQuality = TextureQualityTier.MEDIUM,
                    shadowQuality = ShadowTier.LOW,
                    antiAliasing = AntiAliasingMode.FXAA,
                    anisotropicFiltering = AnisotropicFilteringLevel.X2,
                    ambientOcclusion = AmbientOcclusionLevel.OFF,
                    lightingQuality = LightingTier.MEDIUM,
                    particleQuality = ParticleTier.MEDIUM,
                    viewDistance = RenderViewDistance.MEDIUM,
                    reflectionQuality = ReflectionQuality.OFF,
                    postProcessing = PostProcessingSettings(
                        bloom = BloomLevel.LOW,
                        motionBlur = false,
                        depthOfField = false,
                        colorGrading = ColorGradingLevel.LOW
                    ),
                    environmentalEffects = EnvironmentalEffectsSettings(
                        fogQuality = EffectQualityTier.LOW,
                        atmosphericEffects = EffectQualityTier.LOW,
                        weatherEffects = EffectQualityTier.LOW,
                        environmentalParticles = EffectQualityTier.LOW
                    )
                )
            )
            HD -> GraphicsQualityProfile(
                quality = HD,
                referenceWidth = 1600,
                referenceHeight = 900,
                useHdrPipeline = false,
                defaultAdvanced = AdvancedGraphicsSettings(
                    textureQuality = TextureQualityTier.HIGH,
                    shadowQuality = ShadowTier.MEDIUM,
                    antiAliasing = AntiAliasingMode.FXAA,
                    anisotropicFiltering = AnisotropicFilteringLevel.X4,
                    ambientOcclusion = AmbientOcclusionLevel.LOW,
                    lightingQuality = LightingTier.HIGH,
                    particleQuality = ParticleTier.HIGH,
                    viewDistance = RenderViewDistance.MEDIUM,
                    reflectionQuality = ReflectionQuality.LOW,
                    postProcessing = PostProcessingSettings(
                        bloom = BloomLevel.LOW,
                        motionBlur = false,
                        depthOfField = false,
                        colorGrading = ColorGradingLevel.HIGH
                    ),
                    environmentalEffects = EnvironmentalEffectsSettings(
                        fogQuality = EffectQualityTier.LOW,
                        atmosphericEffects = EffectQualityTier.HIGH,
                        weatherEffects = EffectQualityTier.LOW,
                        environmentalParticles = EffectQualityTier.HIGH
                    )
                )
            )
            FULL_HD -> GraphicsQualityProfile(
                quality = FULL_HD,
                referenceWidth = 1920,
                referenceHeight = 1080,
                useHdrPipeline = false,
                defaultAdvanced = AdvancedGraphicsSettings(
                    textureQuality = TextureQualityTier.HIGH,
                    shadowQuality = ShadowTier.HIGH,
                    antiAliasing = AntiAliasingMode.MSAA,
                    anisotropicFiltering = AnisotropicFilteringLevel.X8,
                    ambientOcclusion = AmbientOcclusionLevel.LOW,
                    lightingQuality = LightingTier.HIGH,
                    particleQuality = ParticleTier.HIGH,
                    viewDistance = RenderViewDistance.FAR,
                    reflectionQuality = ReflectionQuality.LOW,
                    postProcessing = PostProcessingSettings(
                        bloom = BloomLevel.HIGH,
                        motionBlur = false,
                        depthOfField = false,
                        colorGrading = ColorGradingLevel.HIGH
                    ),
                    environmentalEffects = EnvironmentalEffectsSettings(
                        fogQuality = EffectQualityTier.HIGH,
                        atmosphericEffects = EffectQualityTier.HIGH,
                        weatherEffects = EffectQualityTier.HIGH,
                        environmentalParticles = EffectQualityTier.HIGH
                    )
                )
            )
            HDR -> GraphicsQualityProfile(
                quality = HDR,
                referenceWidth = 1920,
                referenceHeight = 1080,
                useHdrPipeline = true,
                defaultAdvanced = AdvancedGraphicsSettings(
                    textureQuality = TextureQualityTier.ULTRA,
                    shadowQuality = ShadowTier.HIGH,
                    antiAliasing = AntiAliasingMode.MSAA,
                    anisotropicFiltering = AnisotropicFilteringLevel.X8,
                    ambientOcclusion = AmbientOcclusionLevel.HIGH,
                    lightingQuality = LightingTier.ULTRA,
                    particleQuality = ParticleTier.ULTRA,
                    viewDistance = RenderViewDistance.FAR,
                    reflectionQuality = ReflectionQuality.HIGH,
                    postProcessing = PostProcessingSettings(
                        bloom = BloomLevel.HIGH,
                        motionBlur = false,
                        depthOfField = true,
                        colorGrading = ColorGradingLevel.HIGH
                    ),
                    environmentalEffects = EnvironmentalEffectsSettings(
                        fogQuality = EffectQualityTier.HIGH,
                        atmosphericEffects = EffectQualityTier.HIGH,
                        weatherEffects = EffectQualityTier.HIGH,
                        environmentalParticles = EffectQualityTier.HIGH
                    )
                )
            )
            ULTRA_HDR -> GraphicsQualityProfile(
                quality = ULTRA_HDR,
                referenceWidth = 2560,
                referenceHeight = 1440,
                useHdrPipeline = true,
                defaultAdvanced = AdvancedGraphicsSettings(
                    textureQuality = TextureQualityTier.ULTRA,
                    shadowQuality = ShadowTier.ULTRA,
                    antiAliasing = AntiAliasingMode.TAA,
                    anisotropicFiltering = AnisotropicFilteringLevel.X16,
                    ambientOcclusion = AmbientOcclusionLevel.HIGH,
                    lightingQuality = LightingTier.ULTRA,
                    particleQuality = ParticleTier.ULTRA,
                    viewDistance = RenderViewDistance.ULTRA,
                    reflectionQuality = ReflectionQuality.HIGH,
                    postProcessing = PostProcessingSettings(
                        bloom = BloomLevel.HIGH,
                        motionBlur = true,
                        depthOfField = true,
                        colorGrading = ColorGradingLevel.HIGH
                    ),
                    environmentalEffects = EnvironmentalEffectsSettings(
                        fogQuality = EffectQualityTier.HIGH,
                        atmosphericEffects = EffectQualityTier.HIGH,
                        weatherEffects = EffectQualityTier.HIGH,
                        environmentalParticles = EffectQualityTier.HIGH
                    )
                )
            )
            EXTREME -> GraphicsQualityProfile(
                quality = EXTREME,
                referenceWidth = 3840,
                referenceHeight = 2160,
                useHdrPipeline = true,
                defaultAdvanced = AdvancedGraphicsSettings(
                    textureQuality = TextureQualityTier.ULTRA,
                    shadowQuality = ShadowTier.ULTRA,
                    antiAliasing = AntiAliasingMode.TAA,
                    anisotropicFiltering = AnisotropicFilteringLevel.X16,
                    ambientOcclusion = AmbientOcclusionLevel.HIGH,
                    lightingQuality = LightingTier.ULTRA,
                    particleQuality = ParticleTier.ULTRA,
                    viewDistance = RenderViewDistance.ULTRA,
                    reflectionQuality = ReflectionQuality.HIGH,
                    postProcessing = PostProcessingSettings(
                        bloom = BloomLevel.HIGH,
                        motionBlur = true,
                        depthOfField = true,
                        colorGrading = ColorGradingLevel.HIGH
                    ),
                    environmentalEffects = EnvironmentalEffectsSettings(
                        fogQuality = EffectQualityTier.HIGH,
                        atmosphericEffects = EffectQualityTier.HIGH,
                        weatherEffects = EffectQualityTier.HIGH,
                        environmentalParticles = EffectQualityTier.HIGH
                    )
                )
            )
        }

    fun fallbackLower(): GraphicsQuality? = when (this) {
        EXTREME -> ULTRA_HDR
        ULTRA_HDR -> HDR
        HDR -> FULL_HD
        FULL_HD -> HD
        HD -> STANDARD
        STANDARD -> SMOOTH
        SMOOTH -> null
    }

    companion object {
        fun fromStored(raw: String?): GraphicsQuality? {
            if (raw.isNullOrBlank()) return null
            return when (raw.trim().uppercase()) {
                "SMOOTH", "LOW" -> SMOOTH
                "STANDARD", "MEDIUM" -> STANDARD
                "HD" -> HD
                "FULL_HD", "FULL HD", "HIGH" -> FULL_HD
                "HDR" -> HDR
                "ULTRA_HDR", "ULTRA HDR" -> ULTRA_HDR
                "EXTREME" -> EXTREME
                else -> null
            }
        }
    }
}

enum class TargetFps(val label: String, val fps: Int) {
    FPS_30("30 FPS", 30),
    FPS_60("60 FPS", 60),
    FPS_90("90 FPS", 90);

    fun fallbackLower(): TargetFps? = when (this) {
        FPS_90 -> FPS_60
        FPS_60 -> FPS_30
        FPS_30 -> null
    }

    companion object {
        fun fromStored(raw: String?): TargetFps? {
            if (raw.isNullOrBlank()) return null
            return when (raw.trim().uppercase()) {
                "FPS_30", "30", "30 FPS" -> FPS_30
                "FPS_60", "60", "60 FPS" -> FPS_60
                "FPS_90", "90", "90 FPS" -> FPS_90
                else -> null
            }
        }
    }
}

enum class HudElementId(val displayName: String) {
    MOVE("MOVE CONTROL"),
    MOVE_LEFT("MOVE LEFT"),
    MOVE_RIGHT("MOVE RIGHT"),
    FIRE("SLOT 1"),
    JUMP("JUMP"),
    PAUSE("PAUSE"),
    ABILITY_1("SLOT 1"),
    ABILITY_2("SLOT 2"),
    ABILITY_3("SLOT 3"),
    ABILITY_4("SLOT 4"),
    ABILITY_5("SLOT 5"),
    ABILITY_6("SLOT 6");

    companion object {
        fun forAbilitySlot(slotIndex: Int): HudElementId = when (slotIndex) {
            0 -> ABILITY_1
            1 -> ABILITY_2
            2 -> ABILITY_3
            3 -> ABILITY_4
            4 -> ABILITY_5
            5 -> ABILITY_6
            else -> ABILITY_1
        }
    }
}

enum class SoundChannelId(val label: String, val description: String) {
    BACKGROUND_MUSIC("Background Music", "Adventure chiptune background score"),
    CHARACTER_SOUNDS("Character Sounds", "Dragon damage, defeat, and vocal cues"),
    JUMP_SOUNDS("Jump Sounds", "Takeoff and mid-air double-jump wings"),
    LANDING_SOUNDS("Landing Sounds", "Ground touchdown impact thud"),
    COMBAT_SOUNDS("Combat Sounds", "Fire breath bursts and crate ignition"),
    ENEMY_SOUNDS("Enemy Sounds", "Enemy defeats and combat reactions"),
    ENVIRONMENT_SOUNDS("Environment Sounds", "Braziers, checkpoints, and world props"),
    UI_SOUNDS("UI Sounds", "Menu navigation and button clicks"),
    REWARD_SOUNDS("Reward Sounds", "Coin pickups and level clear fanfare")
}

enum class VibrationEventId(val label: String, val description: String) {
    GAME_START("Game Start", "Subtle pulse when launching a stage"),
    CHARACTER_JUMP("Character Jump", "Crisp tap on takeoff and double jump"),
    LANDING("Landing", "Light thud when touching down on ground"),
    TAKING_DAMAGE("Taking Damage", "Sharp alert pulse when losing a heart"),
    CHARACTER_DEATH("Character Death", "Strong pulse when the dragon falls"),
    ENEMY_DEFEATED("Enemy Defeated", "Impact feedback on defeating enemies"),
    LEVEL_COMPLETED("Level Completed", "Celebration pulse on crossing the goal"),
    REWARD_COLLECTED("Reward Collected", "Quick tick when collecting gold coins"),
    BUTTON_INTERACTION("Button Interaction", "Light tactile feedback on UI presses")
}

enum class NotificationTypeId(val label: String, val description: String) {
    GAME_UPDATES("Game Updates", "Patch notes, new stages, and feature releases"),
    NEW_EVENTS("New Events", "Limited-time dragon trials and seasonal quests"),
    MISSION_REWARDS("Mission Rewards", "Alerts when stage objectives are ready to claim"),
    DAILY_REWARDS("Daily Rewards", "Daily login bonus and streak reminders"),
    SPECIAL_ANNOUNCEMENTS("Special Announcements", "Important Dragon King news and notices")
}

data class HudElementTransform(
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = 0f,
    val scale: Float = 1f,
    val alpha: Float = 1f
) {
    fun clamped(): HudElementTransform = copy(
        offsetXFraction = offsetXFraction.coerceIn(-0.45f, 0.45f),
        offsetYFraction = offsetYFraction.coerceIn(-0.65f, 0.25f),
        scale = scale.coerceIn(0.70f, 1.45f),
        alpha = alpha.coerceIn(0.25f, 1.0f)
    )
}

data class CustomHudLayout(
    val moveControl: HudElementTransform = HudElementTransform(),
    val fireButton: HudElementTransform = HudElementTransform(),
    val jumpButton: HudElementTransform = HudElementTransform(),
    val pauseButton: HudElementTransform = HudElementTransform(),
    val moveLeftButton: HudElementTransform = HudElementTransform(),
    val moveRightButton: HudElementTransform = HudElementTransform(),
    val ability2Button: HudElementTransform = HudElementTransform(),
    val ability3Button: HudElementTransform = HudElementTransform(),
    val ability4Button: HudElementTransform = HudElementTransform(),
    val ability5Button: HudElementTransform = HudElementTransform(),
    val ability6Button: HudElementTransform = HudElementTransform()
) {
    fun get(id: HudElementId): HudElementTransform = when (id) {
        HudElementId.MOVE -> moveControl
        HudElementId.MOVE_LEFT -> moveLeftButton
        HudElementId.MOVE_RIGHT -> moveRightButton
        HudElementId.FIRE, HudElementId.ABILITY_1 -> fireButton
        HudElementId.JUMP -> jumpButton
        HudElementId.PAUSE -> pauseButton
        HudElementId.ABILITY_2 -> ability2Button
        HudElementId.ABILITY_3 -> ability3Button
        HudElementId.ABILITY_4 -> ability4Button
        HudElementId.ABILITY_5 -> ability5Button
        HudElementId.ABILITY_6 -> ability6Button
    }

    fun abilitySlot(slotIndex: Int): HudElementTransform = when (slotIndex) {
        0 -> fireButton
        1 -> ability2Button
        2 -> ability3Button
        3 -> ability4Button
        4 -> ability5Button
        5 -> ability6Button
        else -> fireButton
    }

    fun updated(id: HudElementId, transform: HudElementTransform): CustomHudLayout {
        val safe = transform.clamped()
        return when (id) {
            HudElementId.MOVE -> copy(moveControl = safe)
            HudElementId.MOVE_LEFT -> copy(moveLeftButton = safe)
            HudElementId.MOVE_RIGHT -> copy(moveRightButton = safe)
            HudElementId.FIRE, HudElementId.ABILITY_1 -> copy(fireButton = safe)
            HudElementId.JUMP -> copy(jumpButton = safe)
            HudElementId.PAUSE -> copy(pauseButton = safe)
            HudElementId.ABILITY_2 -> copy(ability2Button = safe)
            HudElementId.ABILITY_3 -> copy(ability3Button = safe)
            HudElementId.ABILITY_4 -> copy(ability4Button = safe)
            HudElementId.ABILITY_5 -> copy(ability5Button = safe)
            HudElementId.ABILITY_6 -> copy(ability6Button = safe)
        }
    }
}

data class ControlsSettingsState(
    val controlMode: ControlMode = ControlMode.BUTTONS,
    val joystickMode: JoystickMode = JoystickMode.FIXED,
    val jumpInputMode: JumpInputMode = JumpInputMode.TAP,
    val viewDistance: ViewDistance = ViewDistance.NORMAL,
    val hudLayout: CustomHudLayout = CustomHudLayout(),
    val controlOpacity: Float = 0.85f
) {
    val clampedOpacity: Float get() = controlOpacity.coerceIn(0.25f, 1.0f)
}

data class GraphicsSettingsState(
    val quality: GraphicsQuality = GraphicsQuality.STANDARD,
    val targetFps: TargetFps = TargetFps.FPS_60,
    val shadowsEnabled: Boolean = true,
    val advanced: AdvancedGraphicsSettings = GraphicsQuality.STANDARD.profile.defaultAdvanced,
    val dynamicResolutionEnabled: Boolean = true,
    val autoFpsFallbackEnabled: Boolean = false,
    val showPerformanceOverlay: Boolean = false
) {
    fun withPreset(preset: GraphicsQuality): GraphicsSettingsState {
        val adv = preset.profile.defaultAdvanced
        return copy(
            quality = preset,
            shadowsEnabled = adv.shadowQuality != ShadowTier.NONE,
            advanced = adv
        )
    }

    fun withShadowsToggle(enabled: Boolean): GraphicsSettingsState {
        val nextShadow = if (enabled) {
            if (advanced.shadowQuality == ShadowTier.NONE) {
                quality.profile.defaultAdvanced.shadowQuality.takeIf { it != ShadowTier.NONE } ?: ShadowTier.LOW
            } else {
                advanced.shadowQuality
            }
        } else {
            ShadowTier.NONE
        }
        return copy(
            shadowsEnabled = enabled,
            advanced = advanced.copy(shadowQuality = nextShadow)
        )
    }

    fun withAdvanced(updated: AdvancedGraphicsSettings): GraphicsSettingsState = copy(
        advanced = updated,
        shadowsEnabled = updated.shadowQuality != ShadowTier.NONE
    )

    val effectiveUseHdrPipeline: Boolean
        get() = quality.profile.useHdrPipeline ||
            (advanced.lightingQuality == LightingTier.ULTRA &&
                advanced.postProcessing.colorGrading == ColorGradingLevel.HIGH)
}

data class SoundChannelState(
    val enabled: Boolean = true,
    val volume: Int = 85
)

data class SoundSettingsState(
    val masterEnabled: Boolean = true,
    val masterVolume: Int = 100,
    val backgroundMusic: SoundChannelState = SoundChannelState(enabled = true, volume = 65),
    val characterSounds: SoundChannelState = SoundChannelState(enabled = true, volume = 90),
    val jumpSounds: SoundChannelState = SoundChannelState(enabled = true, volume = 85),
    val landingSounds: SoundChannelState = SoundChannelState(enabled = true, volume = 80),
    val combatSounds: SoundChannelState = SoundChannelState(enabled = true, volume = 90),
    val enemySounds: SoundChannelState = SoundChannelState(enabled = true, volume = 85),
    val environmentSounds: SoundChannelState = SoundChannelState(enabled = true, volume = 80),
    val uiSounds: SoundChannelState = SoundChannelState(enabled = true, volume = 75),
    val rewardSounds: SoundChannelState = SoundChannelState(enabled = true, volume = 90)
) {
    fun channel(id: SoundChannelId): SoundChannelState = when (id) {
        SoundChannelId.BACKGROUND_MUSIC -> backgroundMusic
        SoundChannelId.CHARACTER_SOUNDS -> characterSounds
        SoundChannelId.JUMP_SOUNDS -> jumpSounds
        SoundChannelId.LANDING_SOUNDS -> landingSounds
        SoundChannelId.COMBAT_SOUNDS -> combatSounds
        SoundChannelId.ENEMY_SOUNDS -> enemySounds
        SoundChannelId.ENVIRONMENT_SOUNDS -> environmentSounds
        SoundChannelId.UI_SOUNDS -> uiSounds
        SoundChannelId.REWARD_SOUNDS -> rewardSounds
    }

    fun withChannel(id: SoundChannelId, state: SoundChannelState): SoundSettingsState {
        val clamped = state.copy(volume = state.volume.coerceIn(0, 100))
        return when (id) {
            SoundChannelId.BACKGROUND_MUSIC -> copy(backgroundMusic = clamped)
            SoundChannelId.CHARACTER_SOUNDS -> copy(characterSounds = clamped)
            SoundChannelId.JUMP_SOUNDS -> copy(jumpSounds = clamped)
            SoundChannelId.LANDING_SOUNDS -> copy(landingSounds = clamped)
            SoundChannelId.COMBAT_SOUNDS -> copy(combatSounds = clamped)
            SoundChannelId.ENEMY_SOUNDS -> copy(enemySounds = clamped)
            SoundChannelId.ENVIRONMENT_SOUNDS -> copy(environmentSounds = clamped)
            SoundChannelId.UI_SOUNDS -> copy(uiSounds = clamped)
            SoundChannelId.REWARD_SOUNDS -> copy(rewardSounds = clamped)
        }
    }

    fun effectiveGain(id: SoundChannelId): Float {
        if (!masterEnabled) return 0f
        val ch = channel(id)
        if (!ch.enabled) return 0f
        return ((masterVolume.coerceIn(0, 100) / 100f) * (ch.volume.coerceIn(0, 100) / 100f))
            .coerceIn(0f, 1f)
    }
}

data class VibrationSettingsState(
    val masterEnabled: Boolean = true,
    val intensity: Int = 75,
    val gameStart: Boolean = true,
    val characterJump: Boolean = true,
    val landing: Boolean = true,
    val takingDamage: Boolean = true,
    val characterDeath: Boolean = true,
    val enemyDefeated: Boolean = true,
    val levelCompleted: Boolean = true,
    val rewardCollected: Boolean = true,
    val buttonInteraction: Boolean = true
) {
    fun isEventEnabled(id: VibrationEventId): Boolean {
        if (!masterEnabled || intensity <= 0) return false
        return when (id) {
            VibrationEventId.GAME_START -> gameStart
            VibrationEventId.CHARACTER_JUMP -> characterJump
            VibrationEventId.LANDING -> landing
            VibrationEventId.TAKING_DAMAGE -> takingDamage
            VibrationEventId.CHARACTER_DEATH -> characterDeath
            VibrationEventId.ENEMY_DEFEATED -> enemyDefeated
            VibrationEventId.LEVEL_COMPLETED -> levelCompleted
            VibrationEventId.REWARD_COLLECTED -> rewardCollected
            VibrationEventId.BUTTON_INTERACTION -> buttonInteraction
        }
    }

    fun rawToggle(id: VibrationEventId): Boolean = when (id) {
        VibrationEventId.GAME_START -> gameStart
        VibrationEventId.CHARACTER_JUMP -> characterJump
        VibrationEventId.LANDING -> landing
        VibrationEventId.TAKING_DAMAGE -> takingDamage
        VibrationEventId.CHARACTER_DEATH -> characterDeath
        VibrationEventId.ENEMY_DEFEATED -> enemyDefeated
        VibrationEventId.LEVEL_COMPLETED -> levelCompleted
        VibrationEventId.REWARD_COLLECTED -> rewardCollected
        VibrationEventId.BUTTON_INTERACTION -> buttonInteraction
    }

    fun withEvent(id: VibrationEventId, enabled: Boolean): VibrationSettingsState = when (id) {
        VibrationEventId.GAME_START -> copy(gameStart = enabled)
        VibrationEventId.CHARACTER_JUMP -> copy(characterJump = enabled)
        VibrationEventId.LANDING -> copy(landing = enabled)
        VibrationEventId.TAKING_DAMAGE -> copy(takingDamage = enabled)
        VibrationEventId.CHARACTER_DEATH -> copy(characterDeath = enabled)
        VibrationEventId.ENEMY_DEFEATED -> copy(enemyDefeated = enabled)
        VibrationEventId.LEVEL_COMPLETED -> copy(levelCompleted = enabled)
        VibrationEventId.REWARD_COLLECTED -> copy(rewardCollected = enabled)
        VibrationEventId.BUTTON_INTERACTION -> copy(buttonInteraction = enabled)
    }
}

data class NotificationSettingsState(
    val masterEnabled: Boolean = true,
    val gameUpdates: Boolean = true,
    val newEvents: Boolean = true,
    val missionRewards: Boolean = true,
    val dailyRewards: Boolean = true,
    val specialAnnouncements: Boolean = true
) {
    fun rawToggle(id: NotificationTypeId): Boolean = when (id) {
        NotificationTypeId.GAME_UPDATES -> gameUpdates
        NotificationTypeId.NEW_EVENTS -> newEvents
        NotificationTypeId.MISSION_REWARDS -> missionRewards
        NotificationTypeId.DAILY_REWARDS -> dailyRewards
        NotificationTypeId.SPECIAL_ANNOUNCEMENTS -> specialAnnouncements
    }

    fun withType(id: NotificationTypeId, enabled: Boolean): NotificationSettingsState = when (id) {
        NotificationTypeId.GAME_UPDATES -> copy(gameUpdates = enabled)
        NotificationTypeId.NEW_EVENTS -> copy(newEvents = enabled)
        NotificationTypeId.MISSION_REWARDS -> copy(missionRewards = enabled)
        NotificationTypeId.DAILY_REWARDS -> copy(dailyRewards = enabled)
        NotificationTypeId.SPECIAL_ANNOUNCEMENTS -> copy(specialAnnouncements = enabled)
    }
}

data class GameSettings(
    val controls: ControlsSettingsState = ControlsSettingsState(),
    val graphics: GraphicsSettingsState = GraphicsSettingsState(),
    val sound: SoundSettingsState = SoundSettingsState(),
    val vibration: VibrationSettingsState = VibrationSettingsState(),
    val notifications: NotificationSettingsState = NotificationSettingsState()
)
