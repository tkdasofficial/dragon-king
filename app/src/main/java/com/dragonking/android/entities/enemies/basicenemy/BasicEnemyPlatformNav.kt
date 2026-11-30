package com.dragonking.android.entities.enemies.basicenemy

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.TileType
import kotlin.math.abs

data class WalkableSpan(
    val floorRow: Int,
    val minX: Float,
    val maxX: Float
)

/**
 * Platform-aware ground navigation for non-jumping enemies.
 * Computes contiguous walkable ground intervals on solid tiles, avoiding gaps, spikes, and walls.
 */
object BasicEnemyPlatformNav {
    private const val EDGE_MARGIN_PX = 2f

    private fun isColumnWalkable(
        grid: Array<Array<TileType>>,
        levelCols: Int,
        levelRows: Int,
        floorRow: Int,
        col: Int
    ): Boolean {
        if (col !in 0 until levelCols) return false
        if (floorRow !in 1 until levelRows) return false
        if (!grid[floorRow][col].solid) return false

        val bodyBottomRow = floorRow - 1
        if (grid[bodyBottomRow][col].solid || grid[bodyBottomRow][col].lethal) return false

        val headRow = floorRow - 2
        if (headRow >= 0 && grid[headRow][col].solid) return false

        return true
    }

    fun computeWalkableSpan(
        grid: Array<Array<TileType>>,
        levelCols: Int,
        levelRows: Int,
        enemyX: Float,
        enemyY: Float,
        enemyWidth: Float,
        enemyHeight: Float
    ): WalkableSpan {
        val ts = GameConstants.TILE_SIZE
        val centerCol = ((enemyX + enemyWidth * 0.5f) / ts).toInt().coerceIn(0, levelCols - 1)
        val floorRow = ((enemyY + enemyHeight + 0.5f) / ts).toInt().coerceIn(1, levelRows - 1)

        if (!isColumnWalkable(grid, levelCols, levelRows, floorRow, centerCol)) {
            val clampedX = enemyX.coerceIn(0f, (levelCols * ts - enemyWidth).coerceAtLeast(0f))
            return WalkableSpan(floorRow = floorRow, minX = clampedX, maxX = clampedX)
        }

        var leftCol = centerCol
        while (leftCol > 0 && isColumnWalkable(grid, levelCols, levelRows, floorRow, leftCol - 1)) {
            leftCol--
        }

        var rightCol = centerCol
        while (rightCol < levelCols - 1 && isColumnWalkable(grid, levelCols, levelRows, floorRow, rightCol + 1)) {
            rightCol++
        }

        val minX = (leftCol * ts + EDGE_MARGIN_PX).coerceAtMost(rightCol * ts + EDGE_MARGIN_PX)
        val maxX = ((rightCol + 1) * ts - enemyWidth - EDGE_MARGIN_PX).coerceAtLeast(minX)
        return WalkableSpan(floorRow = floorRow, minX = minX, maxX = maxX)
    }

    /**
     * Returns true when the Player is grounded on the exact same continuous reachable platform
     * level as this Enemy (so the Enemy can run directly to the Player without jumping or falling).
     */
    fun isPlayerOnSameReachablePlatform(
        span: WalkableSpan,
        dragonX: Float,
        dragonY: Float,
        dragonWidth: Float,
        dragonHeight: Float,
        dragonOnGround: Boolean
    ): Boolean {
        if (!dragonOnGround) return false
        val ts = GameConstants.TILE_SIZE.toFloat()
        val platformTopY = span.floorRow * ts
        val dragonFeetY = dragonY + dragonHeight
        if (abs(dragonFeetY - platformTopY) > 6f) return false

        val dragonCenterX = dragonX + dragonWidth * 0.5f
        val spanLeft = span.minX - 6f
        val spanRight = span.maxX + GameConstants.DRAGON_WIDTH + 6f
        return dragonCenterX in spanLeft..spanRight
    }
}
