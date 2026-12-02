package com.dragonking.android.entities.enemies.eliteenemy

import com.dragonking.android.core.DestructibleObject
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.TileType
import kotlin.math.abs

/**
 * Centralized manager for all active [EliteEnemy] instances in a level.
 * Coordinates independent AI updates, group encounter spacing so multiple Elites
 * never stack on the same pixel, spawn-safe relocation, and render snapshots.
 */
class EliteEnemyController {
    val enemies: MutableList<EliteEnemy> = mutableListOf()

    fun load(initialElites: List<EliteEnemy>) {
        enemies.clear()
        enemies.addAll(initialElites)
    }

    fun snapshotRenderPositions() {
        for (i in enemies.indices) {
            val e = enemies[i]
            e.renderPrevX = e.x
            e.renderPrevY = e.y
        }
    }

    fun relocateAwayFromSpawn(spawnX: Float, dragonWidth: Float) {
        for (i in enemies.indices) {
            val enemy = enemies[i]
            if (!enemy.isPermanentlyDead) {
                if (enemy.x + enemy.width > spawnX - 10f &&
                    enemy.x < spawnX + dragonWidth + 10f
                ) {
                    if (enemy.startX + enemy.width < spawnX - 12f || enemy.startX > spawnX + dragonWidth + 12f) {
                        enemy.x = enemy.startX
                        enemy.renderPrevX = enemy.startX
                        enemy.vx = 0f
                    }
                }
                if (enemy.aiState == EliteEnemyAiState.ATTACK_SLASH ||
                    enemy.aiState == EliteEnemyAiState.DEFEND ||
                    enemy.aiState == EliteEnemyAiState.STUNNED
                ) {
                    enemy.aiState = EliteEnemyAiState.PATROL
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
        onHitPlayer: (Int) -> Unit,
        gridRevision: Int = 0,
        dragonAttacking: Boolean = false,
        destructibles: List<DestructibleObject> = emptyList()
    ) {
        if (enemies.isEmpty()) return

        // Assign flanking / stagger offsets when multiple living Elites share the encounter floor
        assignGroupFormationOffsets(dragonX)

        for (i in enemies.indices) {
            val enemy = enemies[i]
            if (enemy.lifecycleState == EliteEnemyLifecycleState.CLEANUP) continue

            var peerSlashingNearby = false
            for (j in enemies.indices) {
                if (i == j) continue
                val other = enemies[j]
                if (other.isPermanentlyDead) continue
                if (other.aiState == EliteEnemyAiState.ATTACK_SLASH &&
                    other.animPlayer.progress < 0.72f &&
                    abs(other.y - enemy.y) < 14f &&
                    abs(other.x - enemy.x) < 42f
                ) {
                    peerSlashingNearby = true
                    break
                }
            }

            EliteEnemyAi.update(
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
                dragonAttacking = dragonAttacking,
                destructibles = destructibles,
                peerSlashingNearby = peerSlashingNearby
            )
        }

        // Gentle horizontal separation pass so multiple living Elites never overlap on the same pixel
        separateOverlappingElites(destructibles)
    }

    private fun assignGroupFormationOffsets(dragonX: Float) {
        val dragonCenterX = dragonX + GameConstants.DRAGON_WIDTH * 0.5f
        for (i in enemies.indices) {
            val enemy = enemies[i]
            if (enemy.isPermanentlyDead) {
                enemy.groupSlotOffsetX = 0f
                continue
            }
            var leftRank = 0
            var rightRank = 0
            var sameSideCloserCount = 0
            val myCenter = enemy.x + enemy.width * 0.5f
            val myRightOfPlayer = myCenter >= dragonCenterX

            for (j in enemies.indices) {
                if (i == j) continue
                val other = enemies[j]
                if (other.isPermanentlyDead) continue
                if (abs(other.y - enemy.y) >= 14f) continue
                val otherCenter = other.x + other.width * 0.5f
                val otherRight = otherCenter >= dragonCenterX
                if (otherRight) rightRank++ else leftRank++
                if (otherRight == myRightOfPlayer) {
                    val myDist = abs(myCenter - dragonCenterX)
                    val otherDist = abs(otherCenter - dragonCenterX)
                    if (otherDist < myDist || (otherDist == myDist && other.id < enemy.id)) {
                        sameSideCloserCount++
                    }
                }
            }

            if (leftRank == 0 && rightRank == 0) {
                enemy.groupSlotOffsetX = 0f
            } else {
                val baseSide = if (myRightOfPlayer) 1f else -1f
                enemy.groupSlotOffsetX = baseSide * (sameSideCloserCount * 17f)
            }
        }
    }

    private fun separateOverlappingElites(destructibles: List<DestructibleObject>) {
        if (enemies.size < 2) return
        val minSpacing = EliteEnemy.WIDTH + 4f // 17px center-to-center minimum spacing
        for (i in 0 until enemies.size) {
            val a = enemies[i]
            if (a.isPermanentlyDead) continue
            for (j in i + 1 until enemies.size) {
                val b = enemies[j]
                if (b.isPermanentlyDead) continue
                if (abs(a.y - b.y) >= 12f) continue

                val acx = a.x + a.width * 0.5f
                val bcx = b.x + b.width * 0.5f
                val dx = bcx - acx
                if (abs(dx) < minSpacing) {
                    val push = (minSpacing - abs(dx)) * 0.5f
                    val dir = if (dx >= 0f) 1f else -1f
                    var nextAx = a.x - dir * push
                    var nextBx = b.x + dir * push

                    a.currentSpan?.let { span -> nextAx = nextAx.coerceIn(span.minX, span.maxX) }
                    b.currentSpan?.let { span -> nextBx = nextBx.coerceIn(span.minX, span.maxX) }

                    if (!overlapsSolidDestructible(nextAx, a.y, a.width, a.height, destructibles)) {
                        a.x = nextAx
                    }
                    if (!overlapsSolidDestructible(nextBx, b.y, b.width, b.height, destructibles)) {
                        b.x = nextBx
                    }
                }
            }
        }
    }

    private fun overlapsSolidDestructible(
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        destructibles: List<DestructibleObject>
    ): Boolean {
        for (i in destructibles.indices) {
            val obj = destructibles[i]
            if (!obj.isSolid) continue
            if (x + w > obj.x && x < obj.x + obj.width &&
                y + h > obj.y + 1f && y < obj.y + obj.height - 1f
            ) {
                return true
            }
        }
        return false
    }

    fun clear() {
        enemies.clear()
    }
}
