package com.dragonking.android.settings

enum class SettingsCategory(val title: String, val tag: String) {
    CONTROLS("CONTROLS", "settings_nav_controls"),
    GRAPHICS("GRAPHICS", "settings_nav_graphics"),
    SOUND("SOUND", "settings_nav_sound"),
    VIBRATION("VIBRATION", "settings_nav_vibration"),
    NOTIFICATIONS("NOTIFICATIONS", "settings_nav_notifications")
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

enum class GraphicsQuality(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High")
}

enum class TargetFps(val label: String, val fps: Int) {
    FPS_30("30 FPS", 30),
    FPS_60("60 FPS", 60)
}

enum class HudElementId(val displayName: String) {
    MOVE("MOVE CONTROL"),
    FIRE("FIRE BUTTON"),
    JUMP("JUMP BUTTON"),
    PAUSE("PAUSE BUTTON")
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
    val pauseButton: HudElementTransform = HudElementTransform()
) {
    fun get(id: HudElementId): HudElementTransform = when (id) {
        HudElementId.MOVE -> moveControl
        HudElementId.FIRE -> fireButton
        HudElementId.JUMP -> jumpButton
        HudElementId.PAUSE -> pauseButton
    }

    fun updated(id: HudElementId, transform: HudElementTransform): CustomHudLayout {
        val safe = transform.clamped()
        return when (id) {
            HudElementId.MOVE -> copy(moveControl = safe)
            HudElementId.FIRE -> copy(fireButton = safe)
            HudElementId.JUMP -> copy(jumpButton = safe)
            HudElementId.PAUSE -> copy(pauseButton = safe)
        }
    }
}

data class ControlsSettingsState(
    val controlMode: ControlMode = ControlMode.BUTTONS,
    val joystickMode: JoystickMode = JoystickMode.FIXED,
    val jumpInputMode: JumpInputMode = JumpInputMode.TAP,
    val viewDistance: ViewDistance = ViewDistance.NORMAL,
    val hudLayout: CustomHudLayout = CustomHudLayout()
)

data class GraphicsSettingsState(
    val quality: GraphicsQuality = GraphicsQuality.HIGH,
    val targetFps: TargetFps = TargetFps.FPS_60,
    val shadowsEnabled: Boolean = true
)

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
