package com.dragonking.android.world

import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.MovingPlatform
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.world.level1.Level1
import com.dragonking.android.world.level2.Level2

/**
 * Shared configuration & contract for levels organized under `levels/level-<n>/`.
 * Mirrors `/levels/index.ts` so additional levels can be registered cleanly.
 */
data class LevelConfig(
    val id: String,
    val name: String,
    val folderPath: String,
    val tileSize: Int,
    val rows: Int,
    val cols: Int,
    val spawnX: Float,
    val spawnRow: Int,
    val floatingPlatformMinRow: Int,
    val floatingPlatformMaxRow: Int,
    val defaultDragonId: String = "red-dragon",
    val parTimeSeconds: Int = 60,
    val biome: LevelBiome = LevelBiome.EMERALD_FOOTHILLS
)

interface GameLevel {
    val config: LevelConfig
    val rows: List<String>

    fun createGrid(): Array<Array<TileType>>
    fun createEnemies(): MutableList<BasicEnemy>
    fun createMovingPlatforms(): MutableList<MovingPlatform> = mutableListOf()
}

object LevelRegistry {
    val LEVEL_1: GameLevel = Level1
    val LEVEL_2: GameLevel = Level2

    val all: List<GameLevel> = listOf(
        LEVEL_1,
        LEVEL_2
    )

    val defaultLevel: GameLevel = LEVEL_1

    fun getById(id: String): GameLevel = all.firstOrNull { it.config.id == id } ?: defaultLevel

    fun nextLevelAfter(currentId: String): GameLevel? {
        val idx = all.indexOfFirst { it.config.id == currentId }
        return if (idx in 0 until all.lastIndex) all[idx + 1] else null
    }
}
