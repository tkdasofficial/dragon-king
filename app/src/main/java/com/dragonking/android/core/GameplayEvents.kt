package com.dragonking.android.core

/**
 * Structured gameplay events emitted by [GameEngine] / [LevelSessionManager] during a simulation step.
 * Consumed by [com.dragonking.android.ui.GameViewModel] so audio, haptics, profile stats, and
 * progression rewards never rely on fragile counter-diff polling.
 */
sealed interface GameplayEvent {
    data class CoinCollected(val coinId: String, val amount: Int = 1) : GameplayEvent
    data class EnemyDefeated(val enemyId: Int) : GameplayEvent
    data class CrateBurned(val row: Int, val col: Int) : GameplayEvent
    data class HiddenPassageOpened(val row: Int, val col: Int) : GameplayEvent
    data class BrazierLit(val row: Int, val col: Int) : GameplayEvent
    data class SwitchActivated(val switchId: Int, val gateId: Int) : GameplayEvent
    data class SilverGateOpened(val gateId: Int, val title: String) : GameplayEvent
    data class GoldenGateOpened(val gateId: Int, val title: String) : GameplayEvent
    data class SecretFound(val secretId: Int, val title: String, val bonusCoins: Int, val bonusXp: Int) : GameplayEvent
    data class PlatformCollapsed(val platformId: Int) : GameplayEvent
    data class EliteDefeated(val enemyId: Int) : GameplayEvent
    data class BossAwakened(val bossId: String, val title: String) : GameplayEvent
    data class BossPhaseChanged(val bossId: String, val phase: Int, val title: String) : GameplayEvent
    data class BossDefeated(val bossId: String, val coins: Int, val gems: Int, val xp: Int) : GameplayEvent
    data class ObjectDamaged(val objectId: Int, val stage: DestructionStage) : GameplayEvent
    data class ObjectDestroyed(val objectId: Int, val material: DestructibleMaterial) : GameplayEvent
    data class TrapTriggered(val trapId: Int) : GameplayEvent
    data class WindGustStarted(val zoneId: Int, val isStorm: Boolean) : GameplayEvent
    data class SplashEntered(val zoneId: Int) : GameplayEvent
    data class EnvironmentalRumble(val strength: Float) : GameplayEvent
    data class CheckpointActivated(val col: Int, val spawnX: Float, val spawnY: Float, val checkpointNumber: Int = col) : GameplayEvent
    data class PlayerJumped(val jumpNumber: Int) : GameplayEvent
    data object PlayerLanded : GameplayEvent
    data object PlayerFired : GameplayEvent
    data object PlayerTailSwiped : GameplayEvent
    data object PlayerFireBlasted : GameplayEvent
    data class PlayerDamaged(val remainingHp: Int, val fellInPit: Boolean) : GameplayEvent
    data object PlayerDefeated : GameplayEvent
    data class PlayerRespawned(val spawnX: Float, val spawnY: Float) : GameplayEvent
    data class LevelCleared(
        val levelId: String,
        val stars: Int,
        val coins: Int,
        val totalCoins: Int,
        val elapsedSeconds: Int
    ) : GameplayEvent
}

/**
 * Tracks a single level run's session lifecycle and guarantees victory/progression events
 * fire at most once per run, with clean reset on retry or exit.
 */
class LevelSessionManager {
    private val pendingEvents = mutableListOf<GameplayEvent>()
    var levelId: String = ""
        private set
    var runHadDeath: Boolean = false
        private set
    var victorySettled: Boolean = false
        private set

    fun beginSession(levelId: String) {
        this.levelId = levelId
        runHadDeath = false
        victorySettled = false
        pendingEvents.clear()
    }

    fun emit(event: GameplayEvent) {
        if (event is GameplayEvent.PlayerDefeated) {
            runHadDeath = true
        }
        if (event is GameplayEvent.LevelCleared) {
            if (victorySettled) return
            victorySettled = true
        }
        pendingEvents.add(event)
    }

    fun drainEvents(into: MutableList<GameplayEvent>) {
        if (pendingEvents.isEmpty()) return
        into.addAll(pendingEvents)
        pendingEvents.clear()
    }

    fun clear() {
        pendingEvents.clear()
        runHadDeath = false
        victorySettled = false
    }
}
