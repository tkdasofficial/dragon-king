package com.dragonking.android.world.level2

import com.dragonking.android.core.MovingPlatform
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemySpawnConfig
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelLayoutParser
import com.dragonking.android.world.MovingPlatformConfig

/**
 * Data-driven layout blueprint for Level 2 ("Obsidian Crags", 12 rows x 143 cols, Golden Gate at col 135):
 * - ~130% playable distance of Level 1 (2148 px vs 1652 px).
 * - Rail-guided Moving Platforms (horizontal ravine gliders and a vertical lift).
 * - 6 Basic Enemy warriors (including an elevated stone-bridge sentinel),
 *   1 Red-Black Elite Enemy guarding the final approach (cols 123..132),
 *   3 Silver Checkpoint Gates (cols 49, 80, 105), and risk-reward high moss ledges.
 */
object Level2Layout {
    val rows: List<String> = listOf(
        "...............................................................................................................................................",
        "...............................................................................................................................................",
        "...............................................................................................................................................",
        ".....................................................................................***.......................................................",
        "......***....***...............***...................................................MMM....***................................................",
        ".....MMMM....MMM...............MMM..........................*.B.***..E...*..................MMM................................................",
        ".........................**.................**.............SSSSSSSSSSSSSSSS........................*..*.....**.................................",
        ".............*.*...............*.*.....................*...............................................................***.............F.......",
        ".......S.....................................C...............................................................C........................SSS......",
        "...B...S............C...E..............E....CC.B.P.............E.......^^^..C.B.P.............E..........P..CC...E.........B...E.....SDDD..B...",
        "GGGGGGGGGGGG......GGGGGGGGGGGG.....GGGGGGGGGGGGGGGGGG.....GGGGGGGGGGGGGGGGGGGGGGGGG.......GGGGGGGGG.....GGGGGGGGGGGGGGG...GGGGGGGGGGGGGGGGGGGGG",
        "DDDDDDDDDDDD......DDDDDDDDDDDD.....DDDDDDDDDDDDDDDDDD.....DDDDDDDDDDDDDDDDDDDDDDDDD.......DDDDDDDDD.....DDDDDDDDDDDDDDD...DDDDDDDDDDDDDDDDDDDDD"
    )

    val enemySpawns: List<EnemySpawnConfig> = listOf(
        EnemySpawnConfig(
            id = 1, col = 69, row = 5, patrolMinCol = 61, patrolMaxCol = 73, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
        ),
        EnemySpawnConfig(
            id = 2, col = 24, row = 9, patrolMinCol = 21, patrolMaxCol = 28, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 3, col = 39, row = 9, patrolMinCol = 36, patrolMaxCol = 42, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 4, col = 63, row = 9, patrolMinCol = 59, patrolMaxCol = 68, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 5, col = 94, row = 9, patrolMinCol = 91, patrolMaxCol = 97, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 6, col = 113, row = 9, patrolMinCol = 110, patrolMaxCol = 117, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
        )
    )

    val eliteEnemySpawns: List<EliteEnemySpawnConfig> = listOf(
        EliteEnemySpawnConfig(
            id = 101, col = 128, row = 9, patrolMinCol = 123, patrolMaxCol = 132, facingRight = false
        )
    )

    val movingPlatformConfigs: List<MovingPlatformConfig> = listOf(
        MovingPlatformConfig(
            id = 1,
            startCol = 12f,
            startRow = 9f,
            widthTiles = 2f,
            minCol = 12f,
            maxCol = 16f,
            minRow = 9f,
            maxRow = 9f,
            speedX = 40f
        ),
        MovingPlatformConfig(
            id = 2,
            startCol = 54f,
            startRow = 9.5f,
            widthTiles = 2f,
            minCol = 54f,
            maxCol = 54f,
            minRow = 5.5f,
            maxRow = 9.5f,
            speedY = 38f,
            startReversed = true
        ),
        MovingPlatformConfig(
            id = 3,
            startCol = 83f,
            startRow = 9f,
            widthTiles = 2f,
            minCol = 83f,
            maxCol = 88f,
            minRow = 9f,
            maxRow = 9f,
            speedX = 46f
        ),
        MovingPlatformConfig(
            id = 4,
            startCol = 102f,
            startRow = 7f,
            widthTiles = 2f,
            minCol = 99f,
            maxCol = 102f,
            minRow = 7f,
            maxRow = 7f,
            speedX = 42f,
            startReversed = true
        )
    )

    val blueprint = LevelBlueprint(
        config = Level2Config.config,
        rows = rows,
        enemySpawns = enemySpawns,
        eliteEnemySpawns = eliteEnemySpawns,
        movingPlatforms = movingPlatformConfigs
    )

    fun createGrid(): Array<Array<TileType>> = LevelLayoutParser.parseGrid(rows)

    fun createEnemies(): MutableList<BasicEnemy> = LevelLayoutParser.createEnemies(enemySpawns)

    fun createEliteEnemies(): MutableList<EliteEnemy> = LevelLayoutParser.createEliteEnemies(eliteEnemySpawns)

    fun createMovingPlatforms(): MutableList<MovingPlatform> =
        LevelLayoutParser.createMovingPlatforms(movingPlatformConfigs)
}
