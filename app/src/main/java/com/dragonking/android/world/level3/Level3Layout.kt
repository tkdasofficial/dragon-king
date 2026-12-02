package com.dragonking.android.world.level3

import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemySpawnConfig
import com.dragonking.android.world.CollapsingPlatformConfig
import com.dragonking.android.world.FallingRockConfig
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelLayoutParser
import com.dragonking.android.world.LockedGateConfig
import com.dragonking.android.world.MovingPlatformConfig
import com.dragonking.android.world.SwingingHazardConfig
import com.dragonking.android.world.SwitchConfig

/**
 * Data-driven blueprint for Level 3 ("Forsaken Citadel", 12 rows x 160 cols).
 * Features cracked-stone walls, switches & locked gates, collapsing stone bridges,
 * swinging mace pendulums, falling rocks, Silver checkpoints (cols 46, 88, 126),
 * and 2 Red-Black Elite Enemies guarding the Golden Gate (col 153).
 */
object Level3Layout {
    private const val ROWS = 12
    private const val COLS = 160

    val rows: List<String> = buildRows()

    private fun buildRows(): List<String> {
        val grid = Array(ROWS) { CharArray(COLS) { '.' } }

        fun fill(r: Int, c1: Int, c2: Int, ch: Char) {
            for (c in c1..c2) grid[r][c] = ch
        }

        fun groundSpan(c1: Int, c2: Int) {
            fill(10, c1, c2, 'G')
            fill(11, c1, c2, 'D')
        }

        // Solid ground segments (all gaps <= 5 tiles or bridged by platforms)
        groundSpan(0, 15)
        groundSpan(21, 34)
        groundSpan(42, 68)
        groundSpan(75, 91)
        groundSpan(98, 112)
        groundSpan(116, 159)

        // Elevated moss/stone platforms & gem caches
        fill(6, 7, 10, 'M')
        fill(5, 8, 9, '*')
        fill(6, 25, 29, 'M')
        fill(5, 26, 28, '*')
        fill(6, 46, 50, 'M')
        fill(5, 47, 49, '*')
        fill(6, 80, 84, 'M')
        fill(5, 81, 83, '*')
        fill(7, 93, 96, 'M')
        fill(6, 94, 95, '*')
        fill(6, 103, 107, 'M')
        fill(5, 104, 106, '*')
        fill(7, 132, 136, 'M')
        fill(6, 133, 135, '*')
        fill(7, 143, 147, 'M')
        fill(6, 144, 146, '*')

        // Citadel gatehouse arch above LockedGate (col 60)
        fill(4, 59, 61, 'S')
        fill(5, 59, 61, 'S')
        fill(6, 59, 61, 'S')

        // Interactive & collectible props on floor (row 9)
        grid[9][4] = 'B'
        grid[9][6] = '*'
        grid[9][7] = '*'
        grid[9][10] = 'C'
        grid[9][11] = 'C'
        grid[9][23] = 'B'
        grid[9][24] = '*'
        grid[9][31] = '*'
        grid[9][32] = '*'
        grid[9][46] = 'P' // Silver Gate 1
        grid[9][55] = 'B'
        grid[9][57] = 'K' // Burnable cracked stone optional shortcut
        grid[9][66] = '*'
        grid[9][67] = '*'
        grid[9][77] = '*'
        grid[9][85] = 'B'
        grid[9][88] = 'P' // Silver Gate 2
        grid[9][100] = 'C'
        grid[9][101] = '*'
        grid[9][110] = '*'
        grid[9][118] = '*'
        grid[9][126] = 'P' // Silver Gate 3
        grid[9][129] = 'B'
        grid[9][150] = 'B'
        grid[9][153] = 'F' // Golden Gate
        grid[9][156] = 'B'

        // Ground-level gems & spikes on wide spans
        grid[9][83] = '^'
        grid[9][84] = '^'
        grid[9][108] = '^'

        return grid.map { String(it) }
    }

    val enemySpawns: List<EnemySpawnConfig> = listOf(
        EnemySpawnConfig(
            id = 1, col = 27, row = 9, patrolMinCol = 22, patrolMaxCol = 33, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 2, col = 50, row = 9, patrolMinCol = 47, patrolMaxCol = 52, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 3, col = 64, row = 9, patrolMinCol = 62, patrolMaxCol = 67, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
        ),
        EnemySpawnConfig(
            id = 4, col = 79, row = 9, patrolMinCol = 76, patrolMaxCol = 82, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 5, col = 104, row = 9, patrolMinCol = 101, patrolMaxCol = 107, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
        ),
        EnemySpawnConfig(
            id = 6, col = 121, row = 9, patrolMinCol = 117, patrolMaxCol = 124, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        )
    )

    val eliteEnemySpawns: List<EliteEnemySpawnConfig> = listOf(
        EliteEnemySpawnConfig(
            id = 101, col = 136, row = 9, patrolMinCol = 131, patrolMaxCol = 141, facingRight = false
        ),
        EliteEnemySpawnConfig(
            id = 102, col = 146, row = 9, patrolMinCol = 141, patrolMaxCol = 150, facingRight = false
        )
    )

    val movingPlatforms: List<MovingPlatformConfig> = listOf(
        MovingPlatformConfig(
            id = 1, startCol = 16.5f, startRow = 9.5f, widthTiles = 2f,
            minCol = 16.5f, maxCol = 19.5f, minRow = 9.5f, maxRow = 9.5f, speedX = 36f
        ),
        MovingPlatformConfig(
            id = 2, startCol = 69.5f, startRow = 9.5f, widthTiles = 2f,
            minCol = 69.5f, maxCol = 73.0f, minRow = 9.5f, maxRow = 9.5f, speedX = 40f
        )
    )

    val collapsingPlatforms: List<CollapsingPlatformConfig> = listOf(
        CollapsingPlatformConfig(id = 1, col = 35.5f, row = 9.5f, widthTiles = 2.5f, shakeDelay = 0.55f, respawnDelay = 2.4f),
        CollapsingPlatformConfig(id = 2, col = 39.0f, row = 9.5f, widthTiles = 2.0f, shakeDelay = 0.55f, respawnDelay = 2.4f),
        CollapsingPlatformConfig(id = 3, col = 92.5f, row = 9.5f, widthTiles = 2.5f, shakeDelay = 0.52f, respawnDelay = 2.4f)
    )

    val swingingHazards: List<SwingingHazardConfig> = listOf(
        SwingingHazardConfig(id = 1, pivotCol = 28f, pivotRow = 3.5f, lengthTiles = 4.2f, maxAngleRad = 0.72f, speedRadPerSec = 2.3f),
        SwingingHazardConfig(id = 2, pivotCol = 81f, pivotRow = 3.5f, lengthTiles = 4.2f, maxAngleRad = 0.75f, speedRadPerSec = 2.5f, phaseOffset = 1.2f),
        SwingingHazardConfig(id = 3, pivotCol = 120f, pivotRow = 3.5f, lengthTiles = 4.2f, maxAngleRad = 0.70f, speedRadPerSec = 2.4f, phaseOffset = 2.1f)
    )

    val fallingRocks: List<FallingRockConfig> = listOf(
        FallingRockConfig(id = 1, col = 56f, startRow = 2f, triggerRangePx = 40f, warningDelay = 0.6f),
        FallingRockConfig(id = 2, col = 105f, startRow = 2f, triggerRangePx = 40f, warningDelay = 0.6f)
    )

    val switches: List<SwitchConfig> = listOf(
        SwitchConfig(id = 1, col = 53, row = 9, targetGateId = 1)
    )

    val lockedGates: List<LockedGateConfig> = listOf(
        LockedGateConfig(id = 1, col = 60, topRow = 7, bottomRow = 9)
    )

    val blueprint = LevelBlueprint(
        config = Level3Config.config,
        rows = rows,
        enemySpawns = enemySpawns,
        eliteEnemySpawns = eliteEnemySpawns,
        movingPlatforms = movingPlatforms,
        collapsingPlatforms = collapsingPlatforms,
        swingingHazards = swingingHazards,
        fallingRocks = fallingRocks,
        switches = switches,
        lockedGates = lockedGates
    )

    fun createGrid(): Array<Array<TileType>> = LevelLayoutParser.parseGrid(rows)
    fun createEnemies(): MutableList<BasicEnemy> = LevelLayoutParser.createEnemies(enemySpawns)
    fun createEliteEnemies(): MutableList<EliteEnemy> = LevelLayoutParser.createEliteEnemies(eliteEnemySpawns)
}
