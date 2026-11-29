package com.dragonking.android.ui

import com.dragonking.android.audio.RetroSoundPlayer
import com.dragonking.android.audio.SoundCue
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.HudSnapshot
import com.dragonking.android.core.InputState
import com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.world.LevelRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

enum class GameScreenMode {
    HOME,
    MODE_SELECT,
    PROFILE,
    PLAYING
}

data class PlayerProfileStats(
    val playerId: String = "DK-00001",
    val accountLevel: Int = 1,
    val currentXp: Int = 0,
    val nextLevelXp: Int = 100,
    val totalPlayTimeSeconds: Float = 0f,
    val totalCoinsCollected: Int = 0,
    val totalEnemiesDefeated: Int = 0,
    val totalCratesBurned: Int = 0,
    val totalBraziersLit: Int = 0,
    val totalLevelClears: Int = 0
) {
    val xpProgress: Float
        get() = if (nextLevelXp <= 0) 0f else (currentXp.toFloat() / nextLevelXp.toFloat()).coerceIn(0f, 1f)

    val xpRemainingToNextLevel: Int
        get() = (nextLevelXp - currentXp).coerceAtLeast(0)
}

enum class GamePlayMode(
    val displayName: String,
    val shortTag: String
) {
    RANK("RANK MODE", "RANK"),
    PVP("PVP MODE", "PVP"),
    CHALLENGE("CHALLENGE MODE", "CHALLENGE")
}

class GameViewModel {
    val engine = GameEngine()
    val renderer = PixelRenderer()
    private val soundPlayer = RetroSoundPlayer()

    private val _screenMode = MutableStateFlow(GameScreenMode.HOME)
    val screenMode: StateFlow<GameScreenMode> = _screenMode.asStateFlow()

    private val _selectedMode = MutableStateFlow(GamePlayMode.RANK)
    val selectedMode: StateFlow<GamePlayMode> = _selectedMode.asStateFlow()

    private val _unlockedLevelIds = MutableStateFlow(setOf(LevelRegistry.defaultLevel.config.id))
    val unlockedLevelIds: StateFlow<Set<String>> = _unlockedLevelIds.asStateFlow()

    private val _selectedLevelId = MutableStateFlow(
        LevelRegistry.all.lastOrNull { it.config.id in _unlockedLevelIds.value }?.config?.id
            ?: LevelRegistry.defaultLevel.config.id
    )
    val selectedLevelId: StateFlow<String> = _selectedLevelId.asStateFlow()

    private val _hudState = MutableStateFlow(engine.getHudSnapshot())
    val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _soundEnabled = MutableStateFlow(true)
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    private val _bestStarsByLevel = MutableStateFlow<Map<String, Int>>(emptyMap())
    val bestStarsByLevel: StateFlow<Map<String, Int>> = _bestStarsByLevel.asStateFlow()

    private val _profileStats = MutableStateFlow(PlayerProfileStats())
    val profileStats: StateFlow<PlayerProfileStats> = _profileStats.asStateFlow()

    private val _nextLevelNotice = MutableStateFlow(false)
    val nextLevelNotice: StateFlow<Boolean> = _nextLevelNotice.asStateFlow()

    // Volatile input flags updated by multi-touch controls and keyboard events
    @Volatile var touchLeft = false
    @Volatile var touchRight = false
    @Volatile var touchJump = false
    @Volatile var touchFire = false

    @Volatile var keyLeft = false
    @Volatile var keyRight = false
    @Volatile var keyJump = false
    @Volatile var keyFire = false

    private var prevJumpHeld = false
    private var prevFireHeld = false

    @Volatile var lobbyDragonYaw: Float = VoxelDragonRasterizer.HERO_YAW
        private set
    private var lobbyYawVelocity: Float = 0f
    private var lobbyDragging: Boolean = false

    fun startLobbyDragonDrag() {
        lobbyDragging = true
        lobbyYawVelocity = 0f
    }

    fun rotateLobbyDragon(deltaYawRad: Float) {
        lobbyDragonYaw = wrapYawRad(lobbyDragonYaw + deltaYawRad)
        val instantVel = (deltaYawRad / 0.016f).coerceIn(-10f, 10f)
        lobbyYawVelocity = lobbyYawVelocity * 0.45f + instantVel * 0.55f
    }

    fun endLobbyDragonDrag() {
        lobbyDragging = false
    }

    private fun wrapYawRad(rad: Float): Float {
        val twoPi = (PI * 2.0).toFloat()
        var wrapped = (rad + PI.toFloat()) % twoPi
        if (wrapped < 0f) wrapped += twoPi
        return wrapped - PI.toFloat()
    }

    fun tickLobbyPreview(deltaSeconds: Float) {
        val dt = deltaSeconds.coerceIn(0f, 0.05f)
        if (!lobbyDragging && abs(lobbyYawVelocity) > 0.01f) {
            lobbyDragonYaw = wrapYawRad(lobbyDragonYaw + lobbyYawVelocity * dt)
            lobbyYawVelocity *= exp(-5.2f * dt)
            if (abs(lobbyYawVelocity) <= 0.01f) {
                lobbyYawVelocity = 0f
            }
        }
        engine.stepLobbyPreview(deltaSeconds)
    }

    fun tick(deltaSeconds: Float) {
        if (_isPaused.value) {
            return
        }

        val prevJumpsRemaining = engine.jumpsRemaining
        val prevOnGround = engine.onGround
        val prevGems = engine.gemsCollected
        val prevSlimes = engine.slimesDefeated
        val prevCrates = engine.cratesBurned
        val prevBraziers = engine.braziersLit
        val prevRunTime = engine.runTimeSeconds
        val prevHp = engine.hp
        val prevCleared = engine.levelCleared

        val jumpHeld = touchJump || keyJump
        val fireHeld = touchFire || keyFire
        val input = InputState(
            moveLeft = touchLeft || keyLeft,
            moveRight = touchRight || keyRight,
            jumpHeld = jumpHeld,
            jumpJustPressed = jumpHeld && !prevJumpHeld,
            jumpJustReleased = !jumpHeld && prevJumpHeld,
            fireHeld = fireHeld
        )
        prevJumpHeld = jumpHeld

        engine.stepFrame(deltaSeconds, input, renderer.virtualWidth)

        if (engine.levelCleared && !prevCleared) {
            clearHeldInputs()
        }

        // Accumulate real observed gameplay deltas for the Player Profile without altering XP or currency logic
        val dtPlay = (engine.runTimeSeconds - prevRunTime).coerceAtLeast(0f)
        val dCoins = (engine.gemsCollected - prevGems).coerceAtLeast(0)
        val dEnemies = (engine.slimesDefeated - prevSlimes).coerceAtLeast(0)
        val dCrates = (engine.cratesBurned - prevCrates).coerceAtLeast(0)
        val dBraziers = (engine.braziersLit - prevBraziers).coerceAtLeast(0)
        val dClears = if (engine.levelCleared && !prevCleared) 1 else 0
        if (dtPlay > 0f || dCoins > 0 || dEnemies > 0 || dCrates > 0 || dBraziers > 0 || dClears > 0) {
            val curStats = _profileStats.value
            _profileStats.value = curStats.copy(
                totalPlayTimeSeconds = curStats.totalPlayTimeSeconds + dtPlay,
                totalCoinsCollected = curStats.totalCoinsCollected + dCoins,
                totalEnemiesDefeated = curStats.totalEnemiesDefeated + dEnemies,
                totalCratesBurned = curStats.totalCratesBurned + dCrates,
                totalBraziersLit = curStats.totalBraziersLit + dBraziers,
                totalLevelClears = curStats.totalLevelClears + dClears
            )
        }

        // Dispatch audio cues when enabled
        if (soundPlayer.enabled) {
            if (engine.gemsCollected > prevGems) {
                soundPlayer.play(SoundCue.COIN)
            }
            if (engine.hp < prevHp) {
                soundPlayer.play(SoundCue.HURT)
            }
            if (engine.levelCleared && !prevCleared) {
                soundPlayer.play(SoundCue.VICTORY)
            }
            if (fireHeld && !prevFireHeld) {
                soundPlayer.play(SoundCue.FIRE)
            }
            if (engine.jumpsRemaining < prevJumpsRemaining) {
                if (prevOnGround) {
                    soundPlayer.play(SoundCue.JUMP)
                } else {
                    soundPlayer.play(SoundCue.DOUBLE_JUMP)
                }
            }
        }
        prevFireHeld = fireHeld

        val latest = engine.getHudSnapshot()
        if (latest != _hudState.value) {
            _hudState.value = latest
        }

        if (latest.levelCleared && !prevCleared) {
            val levelId = engine.currentLevel.config.id
            val currentMap = _bestStarsByLevel.value
            val prevBest = currentMap[levelId] ?: 0
            if (latest.victoryStars > prevBest) {
                _bestStarsByLevel.value = currentMap + (levelId to max(prevBest, latest.victoryStars))
            }
        }
    }

    fun openModeSelection() {
        clearHeldInputs()
        _isPaused.value = false
        val validSelection = LevelRegistry.all.any {
            it.config.id == _selectedLevelId.value && it.config.id in _unlockedLevelIds.value
        }
        if (!validSelection) {
            _selectedLevelId.value = LevelRegistry.all
                .lastOrNull { it.config.id in _unlockedLevelIds.value }
                ?.config?.id
                ?: LevelRegistry.defaultLevel.config.id
        }
        _screenMode.value = GameScreenMode.MODE_SELECT
    }

    fun closeModeSelection() {
        _screenMode.value = GameScreenMode.HOME
    }

    fun openProfile() {
        clearHeldInputs()
        _isPaused.value = false
        _screenMode.value = GameScreenMode.PROFILE
    }

    fun closeProfile() {
        _screenMode.value = GameScreenMode.HOME
    }

    fun selectMode(mode: GamePlayMode) {
        _selectedMode.value = mode
    }

    fun selectLevel(levelId: String) {
        if (levelId in _unlockedLevelIds.value && LevelRegistry.all.any { it.config.id == levelId }) {
            _selectedLevelId.value = levelId
        }
    }

    fun startGame() {
        val chosen = LevelRegistry.getById(_selectedLevelId.value)
        if (engine.currentLevel.config.id != chosen.config.id) {
            engine.loadLevel(chosen)
        } else {
            engine.resetLevel()
        }
        clearHeldInputs()
        _isPaused.value = false
        _nextLevelNotice.value = false
        _hudState.value = engine.getHudSnapshot()
        _screenMode.value = GameScreenMode.PLAYING
    }

    fun goHome() {
        engine.resetLevel()
        clearHeldInputs()
        _isPaused.value = false
        _nextLevelNotice.value = false
        _hudState.value = engine.getHudSnapshot()
        _screenMode.value = GameScreenMode.HOME
    }

    fun togglePause() {
        val next = !_isPaused.value
        _isPaused.value = next
        if (next) {
            clearHeldInputs()
        }
    }

    fun resumeGame() {
        _isPaused.value = false
    }

    fun toggleSound() {
        val next = !_soundEnabled.value
        _soundEnabled.value = next
        soundPlayer.enabled = next
        if (next) {
            soundPlayer.play(SoundCue.COIN)
        }
    }

    fun resetLevel() {
        engine.resetLevel()
        clearHeldInputs()
        _isPaused.value = false
        _nextLevelNotice.value = false
        _hudState.value = engine.getHudSnapshot()
    }

    fun playNextLevel() {
        val next = LevelRegistry.nextLevelAfter(engine.currentLevel.config.id)
        if (next != null) {
            _unlockedLevelIds.value = _unlockedLevelIds.value + next.config.id
            _selectedLevelId.value = next.config.id
            engine.loadLevel(next)
            clearHeldInputs()
            _isPaused.value = false
            _nextLevelNotice.value = false
            _hudState.value = engine.getHudSnapshot()
            _screenMode.value = GameScreenMode.PLAYING
        } else {
            _nextLevelNotice.value = true
        }
    }

    fun dismissNextLevelNotice() {
        _nextLevelNotice.value = false
    }

    private fun clearHeldInputs() {
        touchLeft = false
        touchRight = false
        touchJump = false
        touchFire = false
        keyLeft = false
        keyRight = false
        keyJump = false
        keyFire = false
        prevJumpHeld = false
        prevFireHeld = false
    }
}
