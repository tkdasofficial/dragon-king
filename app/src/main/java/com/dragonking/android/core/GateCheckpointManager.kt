package com.dragonking.android.core

import com.dragonking.android.world.LevelConfig
import kotlin.math.max
import kotlin.math.min

/**
 * Centralized Silver Gate (checkpoint & safe respawn) and Golden Gate (victory finish) manager.
 * Guarantees full arch-crossing semantics, monotonic checkpoint advancement, single-trigger victory,
 * and safe solid-ground spawn coordinate resolution.
 */
class GateCheckpointManager {
    var spawnX: Float = 28f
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
    var finishLineCol: Int = 0
        private set
    var finishLineX: Float = 0f
        private set

    fun initialize(grid: Array<Array<TileType>>, config: LevelConfig, levelCols: Int) {
        var detectedGoalCol = -1
        for (r in grid.indices) {
            for (c in grid[r].indices) {
                if (grid[r][c] == TileType.GOAL && detectedGoalCol < 0) {
                    detectedGoalCol = c
                    break
                }
            }
            if (detectedGoalCol >= 0) break
        }
        finishLineCol = if (detectedGoalCol >= 0) detectedGoalCol else (levelCols - 4).coerceAtLeast(1)
        finishLineX = finishLineCol * GameConstants.TILE_SIZE + 4f

        spawnX = config.spawnX
        spawnY = config.spawnRow * config.tileSize - GameConstants.DRAGON_HEIGHT
        hasActiveCheckpoint = false
        activeCheckpointCol = -1
        checkpointBannerTimer = 0f
        checkpointsActivated = 0
    }

    fun restoreCheckpointById(
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        checkpointId: String?
    ) {
        val parsedCol = checkpointId
            ?.removePrefix("cp_col_")
            ?.toIntOrNull()
            ?: return
        if (parsedCol !in 0 until levelCols) return
        for (r in grid.indices) {
            if (grid[r][parsedCol] == TileType.CHECKPOINT_OFF || grid[r][parsedCol] == TileType.CHECKPOINT_ON) {
                grid[r][parsedCol] = TileType.CHECKPOINT_ON
                activeCheckpointCol = parsedCol
                hasActiveCheckpoint = true
                checkpointsActivated = max(checkpointsActivated, 1)
                val safePos = findSafeSpawnAfterGate(grid, levelRows, levelCols, r, parsedCol)
                spawnX = safePos.first
                spawnY = safePos.second
                break
            }
        }
    }

    fun stepTimer(dt: Float) {
        if (checkpointBannerTimer > 0f) {
            checkpointBannerTimer = max(0f, checkpointBannerTimer - dt)
        }
    }

    /**
     * Sweeps columns between [prevDragonX] and [dragonX] so Silver Gate and Golden Gate crossings
     * are never skipped at any framerate or horizontal speed.
     *
     * @return true if a Golden Gate victory crossing occurred on this step.
     */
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
        val sweepMinCol = (min(prevDragonX, dragonX) / ts).toInt().coerceIn(0, levelCols - 1)
        val sweepMaxCol =
            ((max(prevDragonX, dragonX) + GameConstants.DRAGON_WIDTH - 0.01f) / ts).toInt()
                .coerceIn(0, levelCols - 1)

        for (r in grid.indices) {
            for (c in sweepMinCol..sweepMaxCol) {
                val tile = grid[r][c]
                if (tile == TileType.CHECKPOINT_OFF) {
                    val gateExitX = (c + 1) * ts.toFloat()
                    val gateArchTop = (r - 1) * ts - 10f
                    val gateArchBottom = (r + 1) * ts.toFloat()
                    val throughArch =
                        (dragonY + GameConstants.DRAGON_HEIGHT > gateArchTop) && (dragonY < gateArchBottom)
                    val crossedRight = prevDragonX < gateExitX && dragonX >= gateExitX
                    val crossedLeft = prevDragonX + GameConstants.DRAGON_WIDTH > c * ts.toFloat() &&
                        dragonX + GameConstants.DRAGON_WIDTH <= c * ts.toFloat()
                    if (throughArch && (crossedRight || crossedLeft)) {
                        grid[r][c] = TileType.CHECKPOINT_ON
                        if (c > activeCheckpointCol) {
                            activeCheckpointCol = c
                            hasActiveCheckpoint = true
                            checkpointsActivated++
                            checkpointBannerTimer = 2.2f
                            val safePos = findSafeSpawnAfterGate(grid, levelRows, levelCols, r, c)
                            spawnX = safePos.first
                            spawnY = safePos.second
                            session.emit(
                                GameplayEvent.CheckpointActivated(
                                    col = c,
                                    spawnX = spawnX,
                                    spawnY = spawnY
                                )
                            )
                        }
                        onGateBurst(c * ts + 8f, r * ts + 4f)
                    }
                } else if (tile == TileType.GOAL && !goalLocked) {
                    val gateExitX = (c + 1) * ts.toFloat()
                    val gateArchTop = (r - 2) * ts - 10f
                    val gateArchBottom = (r + 1) * ts.toFloat()
                    val throughArch =
                        (dragonY + GameConstants.DRAGON_HEIGHT > gateArchTop) && (dragonY < gateArchBottom)
                    val crossedRight = prevDragonX < gateExitX && dragonX >= gateExitX
                    if (throughArch && crossedRight) {
                        onVictory(c * ts + 8f, r * ts + 6f)
                        return true
                    }
                }
            }
        }

        if (!goalLocked) {
            val finishExitX = (finishLineCol + 1) * ts.toFloat()
            if (prevDragonX < finishExitX && dragonX >= finishExitX) {
                onVictory(finishLineX, dragonY + GameConstants.DRAGON_HEIGHT * 0.5f)
                return true
            }
        }
        return false
    }

    private fun findSafeSpawnAfterGate(
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        gateRow: Int,
        gateCol: Int
    ): Pair<Float, Float> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        val searchEnd = min(levelCols - 1, gateCol + 5)
        for (c in (gateCol + 1)..searchEnd) {
            if (isSafeGroundColumn(grid, levelRows, levelCols, gateRow, c)) {
                return Pair(c * ts + 2f, (gateRow + 1) * ts - GameConstants.DRAGON_HEIGHT)
            }
        }
        if (isSafeGroundColumn(grid, levelRows, levelCols, gateRow, gateCol)) {
            return Pair(gateCol * ts + 2f, (gateRow + 1) * ts - GameConstants.DRAGON_HEIGHT)
        }
        return Pair(spawnX, spawnY)
    }

    private fun isSafeGroundColumn(
        grid: Array<Array<TileType>>,
        levelRows: Int,
        levelCols: Int,
        row: Int,
        col: Int
    ): Boolean {
        if (col !in 0 until levelCols || row + 1 !in 0 until levelRows) return false
        val floorTile = grid[row + 1][col]
        if (!floorTile.solid || floorTile.lethal) return false
        val bodyTile = grid[row][col]
        if (bodyTile.solid || bodyTile.lethal ||
            bodyTile == TileType.BRAZIER_OFF || bodyTile == TileType.BRAZIER_ON
        ) {
            return false
        }
        if (row - 1 >= 0 && grid[row - 1][col].solid) return false
        return true
    }
}
