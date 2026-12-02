package com.dragonking.android.entities.enemies.eliteenemy

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.TileType
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * Independent mutual visibility system for [EliteEnemy] using camera frustum bounds
 * and solid-tile occlusion raycasting.
 */
object EliteEnemyVisibility {

    fun isWithinCameraFrustum(
        enemyX: Float,
        enemyY: Float,
        enemyWidth: Float,
        enemyHeight: Float,
        cameraX: Float,
        cameraY: Float,
        virtualWidth: Int,
        virtualHeight: Int
    ): Boolean {
        val camRight = cameraX + virtualWidth.toFloat()
        val camBottom = cameraY + virtualHeight.toFloat()
        val enemyRight = enemyX + enemyWidth
        val enemyBottom = enemyY + enemyHeight
        return enemyRight > cameraX &&
            enemyX < camRight &&
            enemyBottom > cameraY &&
            enemyY < camBottom
    }

    fun hasLineOfSight(
        grid: Array<Array<TileType>>,
        levelCols: Int,
        levelRows: Int,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float
    ): Boolean {
        val dx = x1 - x0
        val dy = y1 - y0
        val dist = hypot(dx, dy)
        if (dist <= 1f) return true

        val ts = GameConstants.TILE_SIZE.toFloat()
        val stepPx = 3f
        val steps = ceil(dist / stepPx).toInt().coerceAtLeast(1)
        for (i in 1 until steps) {
            val t = i.toFloat() / steps.toFloat()
            val sx = x0 + dx * t
            val sy = y0 + dy * t
            val col = (sx / ts).toInt()
            val row = (sy / ts).toInt()
            if (row in 0 until levelRows && col in 0 until levelCols) {
                if (grid[row][col].solid) {
                    return false
                }
            }
        }
        return true
    }

    fun canMutuallySeePlayer(
        enemy: EliteEnemy,
        dragonX: Float,
        dragonY: Float,
        dragonWidth: Float,
        dragonHeight: Float,
        dragonDead: Boolean,
        cameraX: Float,
        cameraY: Float,
        virtualWidth: Int,
        virtualHeight: Int,
        grid: Array<Array<TileType>>,
        levelCols: Int,
        levelRows: Int
    ): Boolean {
        if (!enemy.alive || dragonDead) return false
        if (!isWithinCameraFrustum(
                enemyX = enemy.x,
                enemyY = enemy.y,
                enemyWidth = enemy.width,
                enemyHeight = enemy.height,
                cameraX = cameraX,
                cameraY = cameraY,
                virtualWidth = virtualWidth,
                virtualHeight = virtualHeight
            )
        ) {
            return false
        }

        val eyeX = enemy.x + enemy.width * 0.5f
        val eyeY = enemy.y + 6f
        val targetX = dragonX + dragonWidth * 0.5f
        val targetY = dragonY + dragonHeight * 0.45f

        return hasLineOfSight(
            grid = grid,
            levelCols = levelCols,
            levelRows = levelRows,
            x0 = eyeX,
            y0 = eyeY,
            x1 = targetX,
            y1 = targetY
        )
    }
}
