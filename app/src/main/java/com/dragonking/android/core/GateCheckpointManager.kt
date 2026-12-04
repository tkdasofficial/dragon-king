package com.dragonking.android.core

import com.dragonking.android.world.LevelConfig
import kotlin.math.max

/**
 * Manages level spawn point, Silver Gate checkpoints (TileType.CHECKPOINT_OFF -> CHECKPOINT_ON),
 * and Golden Gate finish line (TileType.GOAL).
 */
class GateCheckpointManager {
    var finishLineCol: Int = 0
        private set
    var finishLineX: Float = 0f
        private set
    var spawnX: Float = 32f
        private set
    var spawnY: Float = 140f
        private set
    var hasActiveCheckpoint: Boolean = false
        private set
    var activeCheckpointCol: Int = -1
        private set
    var checkpointBannerTimer: Float = 0f
        private set
    var checkpointsActivated: Int = 0
        private set

    fun initialize(grid: Array<Array<TileType>>, config: LevelConfig, levelCols: Int) {
        val ts = GameConstants.TILE_SIZE.toFloat()
        spawnX = config.spawnX
        spawnY = (config.spawnRow + 1) * ts - GameConstants.DRAGON_HEIGHT
        hasActiveCheckpoint = false
        activeCheckpointCol = -1
        checkpointBannerTimer = 0f
        checkpointsActivated = 0

        var goalCol = -1
        for (r in grid.indices) {
            for (c in grid[r].indices) {
                if (grid[r][c] == TileType.GOAL) {
                    goalCol = c
                    break
                }
            }
            if (goalCol >= 0) break
        }
        finishLineCol = if (goalCol >= 0) goalCol else max(1, levelCols - 3)
        finishLineX = finishLineCol * ts
    }

    fun stepTimer(dt: Float) {
        if (checkpointBannerTimer > 0f) {
            checkpointBannerTimer = max(0f, checkpointBannerTimer - dt)
        }
    }

    fun evaluateGateCrossings(
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        prevDragonX: Float,
        dragonX: Float,
        dragonY: Float,
        session: LevelSessionManager,
        onGateBurst: (Float, Float) -> Unit,
        onVictory: (Float, Float) -> Unit,
        goalLocked: Boolean = false
    ): Boolean {
        val ts = GameConstants.TILE_SIZE
        val tsF = ts.toFloat()
        val leftCol = (dragonX / tsF).toInt().coerceIn(0, levelCols - 1)
        val rightCol = ((dragonX + GameConstants.DRAGON_WIDTH - 0.01f) / tsF).toInt().coerceIn(0, levelCols - 1)
        val topRow = (dragonY / tsF).toInt().coerceIn(0, levelRows - 1)
        val bottomRow = ((dragonY + GameConstants.DRAGON_HEIGHT - 0.01f) / tsF).toInt().coerceIn(0, levelRows - 1)

        // Checkpoints
        for (r in topRow..bottomRow) {
            for (c in leftCol..rightCol) {
                if (grid[r][c] == TileType.CHECKPOINT_OFF) {
                    for (rr in 0 until levelRows) {
                        if (grid[rr][c] == TileType.CHECKPOINT_OFF) {
                            grid[rr][c] = TileType.CHECKPOINT_ON
                        }
                    }
                    hasActiveCheckpoint = true
                    activeCheckpointCol = c
                    checkpointsActivated++
                    checkpointBannerTimer = 2.4f
                    spawnX = c * tsF + 2f
                    spawnY = (r + 1) * tsF - GameConstants.DRAGON_HEIGHT
                    val bx = c * tsF + 8f
                    val by = r * tsF + 8f
                    onGateBurst(bx, by)
                    session.emit(GameplayEvent.CheckpointActivated(c, spawnX, spawnY))
                }
            }
        }

        // Golden Gate Goal
        if (!goalLocked) {
            var touchedGoal = false
            for (r in topRow..bottomRow) {
                for (c in leftCol..rightCol) {
                    if (grid[r][c] == TileType.GOAL) {
                        touchedGoal = true
                        break
                    }
                }
                if (touchedGoal) break
            }
            val crossedLine = prevDragonX + GameConstants.DRAGON_WIDTH < finishLineX + 6f &&
                dragonX + GameConstants.DRAGON_WIDTH >= finishLineX + 6f
            if (touchedGoal || crossedLine) {
                onVictory(finishLineX + 4f, dragonY + GameConstants.DRAGON_HEIGHT * 0.5f)
                return true
            }
        }

        return false
    }
}
