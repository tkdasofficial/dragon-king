package com.dragonking.android.core

import com.dragonking.android.entities.enemies.basicenemy.EnemyController
import com.dragonking.android.world.GameLevel
import kotlin.math.max

/**
 * Centralized map gameplay runtime coordinating:
 * - Level grid construction & moving platform oscillation
 * - Coin collection ([CoinManager])
 * - Silver & Golden Gate triggers ([GateCheckpointManager])
 * - Hazard triggers (spikes & pits) and entity lifecycle ([EnemyController], [CombatDamageManager])
 */
class MapGameplayManager {
    val coinManager = CoinManager()
    val gateManager = GateCheckpointManager()
    val combatManager = CombatDamageManager()
    val enemyController = EnemyController()
    val movingPlatforms = mutableListOf<MovingPlatform>()

    lateinit var grid: Array<Array<TileType>>
        private set

    val levelRows: Int get() = grid.size
    val levelCols: Int get() = grid[0].size
    val worldWidth: Float get() = levelCols * GameConstants.TILE_SIZE.toFloat()
    val worldHeight: Float get() = levelRows * GameConstants.TILE_SIZE.toFloat()

    fun loadLevel(level: GameLevel) {
        grid = level.createGrid()
        enemyController.load(level.createEnemies())
        movingPlatforms.clear()
        movingPlatforms.addAll(level.createMovingPlatforms())
        for (mp in movingPlatforms) {
            mp.reset()
        }
        coinManager.initializeFromGrid(grid)
        gateManager.initialize(grid, level.config, levelCols)
        combatManager.resetStats()
    }

    fun snapshotMovingPlatforms() {
        for (i in movingPlatforms.indices) {
            val mp = movingPlatforms[i]
            mp.renderPrevX = mp.x
            mp.renderPrevY = mp.y
        }
    }

    fun updateMovingPlatforms(dt: Float) {
        for (mp in movingPlatforms) {
            val oldX = mp.x
            val oldY = mp.y
            if (mp.pauseTimer > 0f) {
                mp.pauseTimer = max(0f, mp.pauseTimer - dt)
                mp.dx = 0f
                mp.dy = 0f
                continue
            }

            var hitBound = false
            if (mp.speedX > 0f && mp.maxX > mp.minX) {
                var nx = mp.x + mp.dir * mp.speedX * dt
                if (nx >= mp.maxX) {
                    nx = mp.maxX
                    hitBound = true
                } else if (nx <= mp.minX) {
                    nx = mp.minX
                    hitBound = true
                }
                mp.x = nx
            }
            if (mp.speedY > 0f && mp.maxY > mp.minY) {
                var ny = mp.y + mp.dir * mp.speedY * dt
                if (ny >= mp.maxY) {
                    ny = mp.maxY
                    hitBound = true
                } else if (ny <= mp.minY) {
                    ny = mp.minY
                    hitBound = true
                }
                mp.y = ny
            }

            if (hitBound) {
                mp.dir = -mp.dir
                mp.pauseTimer = mp.pauseSeconds
            }
            mp.dx = mp.x - oldX
            mp.dy = mp.y - oldY
        }
    }

    fun evaluatePlayerTriggers(
        prevDragonX: Float,
        dragonX: Float,
        dragonY: Float,
        session: LevelSessionManager,
        onSparkBurst: (Float, Float, Int) -> Unit,
        onSpikeHit: () -> Unit,
        onVictory: (Float, Float) -> Unit
    ): Boolean {
        val cleared = gateManager.evaluateGateCrossings(
            grid = grid,
            levelRows = levelRows,
            levelCols = levelCols,
            prevDragonX = prevDragonX,
            dragonX = dragonX,
            dragonY = dragonY,
            session = session,
            onGateBurst = { bx, by -> onSparkBurst(bx, by, 12) },
            onVictory = onVictory
        )
        if (cleared) return true

        val ts = GameConstants.TILE_SIZE
        val leftCol = (dragonX / ts).toInt().coerceIn(0, levelCols - 1)
        val rightCol = ((dragonX + GameConstants.DRAGON_WIDTH - 0.01f) / ts).toInt().coerceIn(0, levelCols - 1)
        val topRow = (dragonY / ts).toInt().coerceIn(0, levelRows - 1)
        val bottomRow = ((dragonY + GameConstants.DRAGON_HEIGHT - 0.01f) / ts).toInt().coerceIn(0, levelRows - 1)

        for (r in topRow..bottomRow) {
            for (c in leftCol..rightCol) {
                when (grid[r][c]) {
                    TileType.GEM -> {
                        coinManager.collectAt(
                            row = r,
                            col = c,
                            grid = grid,
                            session = session,
                            onCollectBurst = { bx, by -> onSparkBurst(bx, by, 8) }
                        )
                    }
                    TileType.SPIKE -> {
                        val spikeTop = r * ts + 6f
                        if (dragonY + GameConstants.DRAGON_HEIGHT > spikeTop) {
                            onSpikeHit()
                        }
                    }
                    else -> {}
                }
            }
        }
        return false
    }
}
