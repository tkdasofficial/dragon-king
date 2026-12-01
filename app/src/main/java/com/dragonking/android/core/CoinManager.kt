package com.dragonking.android.core

/**
 * Centralized coin registry and collection manager.
 * Assigns deterministic unique IDs (`row:col`) to every coin tile and tracks collected IDs
 * across checkpoint respawns and retries so coins can never be duplicated or lost mid-run.
 */
class CoinManager {
    private val collectedCoinIds = mutableSetOf<String>()

    var coinsCollected: Int = 0
        private set
    var totalCoins: Int = 0
        private set

    fun initializeFromGrid(grid: Array<Array<TileType>>) {
        collectedCoinIds.clear()
        coinsCollected = 0
        var count = 0
        for (r in grid.indices) {
            for (c in grid[r].indices) {
                if (grid[r][c] == TileType.GEM) {
                    count++
                }
            }
        }
        totalCoins = count
    }

    fun hasCollected(row: Int, col: Int): Boolean = "$row:$col" in collectedCoinIds

    fun collectAt(
        row: Int,
        col: Int,
        grid: Array<Array<TileType>>,
        session: LevelSessionManager,
        onCollectBurst: (Float, Float) -> Unit
    ): Boolean {
        if (row !in grid.indices || col !in grid[row].indices) return false
        if (grid[row][col] != TileType.GEM) return false

        val coinId = "$row:$col"
        grid[row][col] = TileType.EMPTY
        if (!collectedCoinIds.add(coinId)) {
            return false
        }
        coinsCollected++
        val ts = GameConstants.TILE_SIZE.toFloat()
        onCollectBurst(col * ts + 8f, row * ts + 8f)
        session.emit(GameplayEvent.CoinCollected(coinId = coinId, amount = 1))
        return true
    }

    fun clear() {
        collectedCoinIds.clear()
        coinsCollected = 0
        totalCoins = 0
    }
}
