package com.dragonking.android.entities.enemies.basicenemy

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.TileType

/**
 * Centralized manager for all active enemies in a level.
 * Orchestrates AI updates, spawn-safe relocation on checkpoint respawn, and previous-position snapshots.
 */
class EnemyController {
    val enemies: MutableList<BasicEnemy> = mutableListOf()

    fun load(initialEnemies: List<BasicEnemy>) {
        enemies.clear()
        enemies.addAll(initialEnemies)
    }

    fun snapshotRenderPositions() {
        for (i in enemies.indices) {
            val e = enemies[i]
            e.renderPrevX = e.x
            e.renderPrevY = e.y
        }
    }

    fun relocateAwayFromSpawn(spawnX: Float, dragonWidth: Float) {
        for (enemy in enemies) {
            if (!enemy.isPermanentlyDead) {
                if (enemy.x + enemy.width > spawnX - 10f &&
                    enemy.x < spawnX + dragonWidth + 10f
                ) {
                    if (enemy.startX + enemy.width < spawnX - 12f) {
                        enemy.x = enemy.startX
                        enemy.renderPrevX = enemy.startX
                        enemy.vx = 0f
                    }
                }
                if (enemy.aiState == BasicEnemyAiState.ATTACK_SLASH ||
                    enemy.aiState == BasicEnemyAiState.DEFEND ||
                    enemy.aiState == BasicEnemyAiState.STUNNED
                ) {
                    enemy.aiState = BasicEnemyAiState.PATROL
                    enemy.hasHitPlayerThisSwing = false
                    enemy.comboChainRemaining = 0
                    enemy.guardHitsBlocked = 0
                    enemy.stunnedVulnerableBonus = false
                    enemy.attackCooldownTimer = 0.25f
                }
            }
        }
    }

    fun updateAll(
        dt: Float,
        grid: Array<Array<TileType>>,
        levelCols: Int,
        levelRows: Int,
        dragonX: Float,
        dragonY: Float,
        dragonOnGround: Boolean,
        dragonDead: Boolean,
        cameraX: Float,
        cameraY: Float,
        virtualWidth: Int,
        virtualHeight: Int,
        onHitPlayer: () -> Unit,
        gridRevision: Int = 0,
        dragonAttacking: Boolean = false
    ) {
        for (i in enemies.indices) {
            val enemy = enemies[i]
            if (enemy.lifecycleState == EnemyLifecycleState.CLEANUP) continue
            BasicEnemyAi.update(
                enemy = enemy,
                dt = dt,
                grid = grid,
                levelCols = levelCols,
                levelRows = levelRows,
                dragonX = dragonX,
                dragonY = dragonY,
                dragonWidth = GameConstants.DRAGON_WIDTH,
                dragonHeight = GameConstants.DRAGON_HEIGHT,
                dragonOnGround = dragonOnGround,
                dragonDead = dragonDead,
                cameraX = cameraX,
                cameraY = cameraY,
                virtualWidth = virtualWidth,
                virtualHeight = virtualHeight,
                onHitPlayer = onHitPlayer,
                gridRevision = gridRevision,
                dragonAttacking = dragonAttacking
            )
        }
    }

    fun clear() {
        enemies.clear()
    }
}
