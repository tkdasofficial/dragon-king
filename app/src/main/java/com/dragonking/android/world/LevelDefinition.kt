package com.dragonking.android.world

import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.MovingPlatform
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.world.level1.Level1
import com.dragonking.android.world.level2.Level2

/**
 * Shared configuration & contract for data-driven levels organized under `world/level-<n>/`.
 * Future levels only declare a [LevelBlueprint] (ASCII rows, enemy spawn configs, moving
 * platform configs, and gate/biome metadata) without duplicating gameplay logic.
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

data class MovingPlatformConfig(
    val id: Int,
    val startCol: Float,
    val startRow: Float,
    val widthTiles: Float,
    val heightPx: Float = 10f,
    val minCol: Float,
    val maxCol: Float,
    val minRow: Float,
    val maxRow: Float,
    val speedX: Float = 0f,
    val speedY: Float = 0f,
    val pauseSeconds: Float = 0.28f,
    val startReversed: Boolean = false
)

data class LevelBlueprint(
    val config: LevelConfig,
    val rows: List<String>,
    val enemySpawns: List<EnemySpawnConfig>,
    val movingPlatforms: List<MovingPlatformConfig> = emptyList(),
    val defaultEnemyConfig: EnemyConfig = EnemyConfig()
)

object LevelLayoutParser {
    fun parseGrid(rows: List<String>): Array<Array<TileType>> {
        val height = rows.size
        val width = rows.maxOfOrNull { it.length } ?: 0
        return Array(height) { row ->
            val line = rows[row]
            Array(width) { col ->
                val ch = if (col < line.length) line[col] else '.'
                when (ch) {
                    'G' -> TileType.GRASS_TOP
                    'D' -> TileType.DIRT
                    'S' -> TileType.STONE
                    'M' -> TileType.MOSS_STONE
                    'C' -> TileType.CRATE
                    '^' -> TileType.SPIKE
                    'B' -> TileType.BRAZIER_OFF
                    '*' -> TileType.GEM
                    'P' -> TileType.CHECKPOINT_OFF
                    'F' -> TileType.GOAL
                    else -> TileType.EMPTY
                }
            }
        }
    }

    fun createEnemies(
        spawns: List<EnemySpawnConfig>,
        defaultConfig: EnemyConfig = EnemyConfig()
    ): MutableList<BasicEnemy> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return spawns.map { spawn ->
            val cfg = spawn.config
            val sx = spawn.col * ts
            val sy = (spawn.row + 1) * ts - BasicEnemy.HEIGHT
            BasicEnemy(
                id = spawn.id,
                x = sx,
                y = sy,
                startX = sx,
                patrolMinX = spawn.patrolMinCol * ts + 2f,
                patrolMaxX = (spawn.patrolMaxCol + 1) * ts - BasicEnemy.WIDTH - 2f,
                facingRight = spawn.facingRight,
                hp = cfg.maxHp,
                maxHp = cfg.maxHp,
                config = if (cfg == EnemyConfig() && defaultConfig != EnemyConfig()) defaultConfig else cfg
            )
        }.toMutableList()
    }

    fun createMovingPlatforms(configs: List<MovingPlatformConfig>): MutableList<MovingPlatform> {
        val ts = GameConstants.TILE_SIZE.toFloat()
        return configs.map { cfg ->
            MovingPlatform(
                id = cfg.id,
                x = cfg.startCol * ts,
                y = cfg.startRow * ts,
                width = cfg.widthTiles * ts,
                height = cfg.heightPx,
                minX = cfg.minCol * ts,
                maxX = cfg.maxCol * ts,
                minY = cfg.minRow * ts,
                maxY = cfg.maxRow * ts,
                speedX = cfg.speedX,
                speedY = cfg.speedY,
                pauseSeconds = cfg.pauseSeconds,
                startReversed = cfg.startReversed
            )
        }.toMutableList()
    }
}

interface GameLevel {
    val config: LevelConfig
    val rows: List<String>

    fun createGrid(): Array<Array<TileType>>
    fun createEnemies(): MutableList<BasicEnemy>
    fun createMovingPlatforms(): MutableList<MovingPlatform> = mutableListOf()
}

open class BlueprintGameLevel(
    val blueprint: LevelBlueprint
) : GameLevel {
    override val config: LevelConfig get() = blueprint.config
    override val rows: List<String> get() = blueprint.rows

    override fun createGrid(): Array<Array<TileType>> = LevelLayoutParser.parseGrid(blueprint.rows)

    override fun createEnemies(): MutableList<BasicEnemy> =
        LevelLayoutParser.createEnemies(blueprint.enemySpawns, blueprint.defaultEnemyConfig)

    override fun createMovingPlatforms(): MutableList<MovingPlatform> =
        LevelLayoutParser.createMovingPlatforms(blueprint.movingPlatforms)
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
