package com.dragonking.android.world.level4

import com.dragonking.android.core.DestructibleMaterial
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import com.dragonking.android.entities.enemies.basicenemy.EnemyConfig
import com.dragonking.android.entities.enemies.basicenemy.EnemySpawnConfig
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemy
import com.dragonking.android.entities.enemies.eliteenemy.EliteEnemySpawnConfig
import com.dragonking.android.world.AirPocketConfig
import com.dragonking.android.world.CollapsingPlatformConfig
import com.dragonking.android.world.CrusherConfig
import com.dragonking.android.world.DestructibleConfig
import com.dragonking.android.world.GlideZoneConfig
import com.dragonking.android.world.HiddenBladeConfig
import com.dragonking.android.world.LevelBlueprint
import com.dragonking.android.world.LevelLayoutParser
import com.dragonking.android.world.MovingPlatformConfig
import com.dragonking.android.world.PressurePlateConfig
import com.dragonking.android.world.RotatingBladeConfig
import com.dragonking.android.world.TimedDoorConfig
import com.dragonking.android.world.WaterZoneConfig
import com.dragonking.android.world.WindZoneConfig

/**
 * Multi-tier vertical & horizontal blueprint for Level 4 ("Shattered Abyss", 62 rows x 170 cols).
 * Integrates underwater basin + air pockets, updraft glide shaft, storm wind bridge,
 * destructible abyssal crystals, timed pressure-plate doors, crushers/blades/saws,
 * 3 Silver checkpoints, and 4 Red-Black Elite Enemies guarding the Golden Gate (col 163).
 */
object Level4Layout {
    private const val ROWS = 62
    private const val COLS = 170

    val rows: List<String> = buildRows()

    private fun buildRows(): List<String> {
        val grid = Array(ROWS) { CharArray(COLS) { '.' } }

        fun fill(r: Int, c1: Int, c2: Int, ch: Char) {
            for (c in c1..c2) grid[r][c] = ch
        }

        // Zone 1: Abyssal Entry & Sunken Water Basin (rows 55..61, cols 0..42)
        fill(59, 0, 16, 'G')
        fill(60, 0, 16, 'D')
        fill(61, 0, 16, 'D')

        // Submerged stone basin floor (row 60..61) so player swims safely and exits onto col 34..42
        fill(60, 17, 33, 'S')
        fill(61, 17, 33, 'D')
        fill(59, 34, 52, 'G')
        fill(60, 34, 52, 'D')
        fill(61, 34, 52, 'D')

        // Collectibles in Zone 1
        grid[58][6] = '*'
        grid[58][7] = '*'
        grid[58][12] = 'B'
        grid[57][20] = '*'
        grid[58][24] = '*'
        grid[57][28] = '*'
        grid[58][38] = 'P' // Silver Gate 1

        // Zone 2: Vertical Updraft Ascent Shaft (cols 42..56, climbing from row 59 up to row 30)
        // Stepped ledges every 3..4 rows so ascent is 100% possible via jumps OR updraft glide
        fill(55, 44, 49, 'M')
        grid[54][46] = '*'
        fill(51, 49, 54, 'M')
        grid[50][51] = '*'
        fill(47, 43, 48, 'M')
        grid[46][45] = '*'
        fill(43, 49, 54, 'M')
        grid[42][51] = '*'
        fill(39, 43, 48, 'M')
        grid[38][45] = '*'
        fill(35, 49, 54, 'M')
        grid[34][51] = '*'
        fill(31, 44, 48, 'M')

        // Zone 3: Upper Shattered Bastion & Trap Gauntlet (row 30 floor, cols 52..90 & 95..114)
        fill(30, 52, 90, 'G')
        fill(31, 52, 90, 'S')
        fill(32, 52, 90, 'D')

        // Corridor ceiling above PressurePlate/TimedDoor (cols 73..81)
        fill(24, 73, 81, 'S')
        fill(25, 73, 81, 'S')

        grid[29][55] = 'P' // Silver Gate 2
        grid[29][60] = '*'
        grid[29][61] = '*'
        grid[29][68] = 'B'
        grid[29][84] = '*'
        grid[29][85] = '*'

        // Storm Wind Chasm [91..95] (5-tile chasm bridged by MovingPlatform + GlideZone)
        fill(30, 96, 113, 'G')
        fill(31, 96, 113, 'S')
        fill(32, 96, 113, 'D')
        grid[29][100] = '*'
        grid[29][104] = '*'
        grid[29][108] = 'B'

        // Zone 4: Final Vanguard Encounter & Golden Gate (cols 115..169, floor row 30)
        fill(30, 115, 169, 'G')
        fill(31, 115, 169, 'S')
        fill(32, 115, 169, 'D')

        // Elevated arena perches (row 26, easily reached with single/double jump)
        fill(26, 126, 130, 'M')
        fill(25, 127, 129, '*')
        fill(26, 150, 154, 'M')
        fill(25, 151, 153, '*')

        grid[29][118] = 'P' // Silver Gate 3 right before final encounter area
        grid[29][122] = 'B'
        grid[29][158] = 'B'
        grid[29][163] = 'F' // Golden Gate (unlocks when all 4 Elite Enemies are defeated)
        grid[29][166] = 'B'

        // Solid back wall at far right edge of boss arena
        fill(22, 168, 169, 'S')
        fill(23, 168, 169, 'S')
        fill(24, 168, 169, 'S')
        fill(25, 168, 169, 'S')
        fill(26, 168, 169, 'S')
        fill(27, 168, 169, 'S')
        fill(28, 168, 169, 'S')
        fill(29, 168, 169, 'S')

        return grid.map { String(it) }
    }

    val enemySpawns: List<EnemySpawnConfig> = listOf(
        EnemySpawnConfig(
            id = 1, col = 10, row = 58, patrolMinCol = 6, patrolMaxCol = 14, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SKIRMISHER)
        ),
        EnemySpawnConfig(
            id = 2, col = 63, row = 29, patrolMinCol = 59, patrolMaxCol = 67, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.GUARD)
        ),
        EnemySpawnConfig(
            id = 3, col = 86, row = 29, patrolMinCol = 82, patrolMaxCol = 89, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.SENTINEL)
        ),
        EnemySpawnConfig(
            id = 4, col = 106, row = 29, patrolMinCol = 99, patrolMaxCol = 111, facingRight = false,
            config = EnemyConfig.forArchetype(BasicEnemyArchetype.BRUTE)
        )
    )

    val eliteEnemySpawns: List<EliteEnemySpawnConfig> = listOf(
        EliteEnemySpawnConfig(
            id = 201, col = 127, row = 29, patrolMinCol = 124, patrolMaxCol = 132, facingRight = false
        ),
        EliteEnemySpawnConfig(
            id = 202, col = 139, row = 29, patrolMinCol = 137, patrolMaxCol = 142, facingRight = false
        ),
        EliteEnemySpawnConfig(
            id = 203, col = 145, row = 29, patrolMinCol = 142, patrolMaxCol = 147, facingRight = false
        ),
        EliteEnemySpawnConfig(
            id = 204, col = 155, row = 29, patrolMinCol = 151, patrolMaxCol = 160, facingRight = false
        )
    )

    val movingPlatforms: List<MovingPlatformConfig> = listOf(
        MovingPlatformConfig(
            id = 1, startCol = 91.5f, startRow = 30f, widthTiles = 2f,
            minCol = 91.2f, maxCol = 94.0f, minRow = 30f, maxRow = 30f, speedX = 38f
        )
    )

    val collapsingPlatforms: List<CollapsingPlatformConfig> = listOf(
        CollapsingPlatformConfig(id = 1, col = 113.2f, row = 30f, widthTiles = 1.8f, shakeDelay = 0.55f, respawnDelay = 2.4f)
    )

    val destructibles: List<DestructibleConfig> = listOf(
        DestructibleConfig(
            id = 1, col = 58f, row = 28f, widthTiles = 1f, heightTiles = 2f,
            material = DestructibleMaterial.WOOD, maxIntegrity = 3f, breakableByFlame = true
        ),
        DestructibleConfig(
            id = 2, col = 134f, row = 27f, widthTiles = 1.5f, heightTiles = 3f,
            material = DestructibleMaterial.ABYSSAL_CRYSTAL, maxIntegrity = 5f,
            blocksBossRoute = false, breakableByFlame = true, minImpactForce = 0.5f
        ),
        DestructibleConfig(
            id = 3, col = 148f, row = 27f, widthTiles = 1.5f, heightTiles = 3f,
            material = DestructibleMaterial.ABYSSAL_CRYSTAL, maxIntegrity = 5f,
            blocksBossRoute = false, breakableByFlame = true, minImpactForce = 0.5f
        )
    )

    val waterZones: List<WaterZoneConfig> = listOf(
        WaterZoneConfig(
            id = 1,
            col = 17f,
            row = 55.5f,
            widthTiles = 17f,
            heightTiles = 4.5f,
            currentVx = 14f,
            tideAmplitudeTiles = 0.25f,
            tidePeriodSec = 6f,
            airPockets = listOf(AirPocketConfig(col = 25.5f, row = 58.2f, radiusPx = 22f))
        )
    )

    val windZones: List<WindZoneConfig> = listOf(
        WindZoneConfig(
            id = 1,
            col = 43f,
            row = 31f,
            widthTiles = 12f,
            heightTiles = 27f,
            dirX = 0f,
            dirY = -1f,
            strength = 95f,
            cycleSec = 6f,
            activeSec = 6f,
            warningLeadSec = 0f
        ),
        WindZoneConfig(
            id = 2,
            col = 89f,
            row = 22f,
            widthTiles = 10f,
            heightTiles = 9f,
            dirX = 0.85f,
            dirY = -0.35f,
            strength = 72f,
            cycleSec = 5.8f,
            activeSec = 3.0f,
            warningLeadSec = 1.1f,
            isStorm = true
        )
    )

    val glideZones: List<GlideZoneConfig> = listOf(
        GlideZoneConfig(id = 1, col = 42f, row = 30f, widthTiles = 14f, heightTiles = 28f, liftMultiplier = 1.25f),
        GlideZoneConfig(id = 2, col = 89f, row = 23f, widthTiles = 10f, heightTiles = 8f, liftMultiplier = 1.15f)
    )

    val crushers: List<CrusherConfig> = listOf(
        CrusherConfig(
            id = 1, col = 70f, row = 24f, widthTiles = 1.6f, heightTiles = 1.6f,
            travelTiles = 4.2f, horizontal = false, directionSign = 1f,
            idleSec = 1.5f, telegraphSec = 0.65f, extendSpeed = 165f, holdExtendedSec = 0.5f, retractSpeed = 64f
        )
    )

    val hiddenBlades: List<HiddenBladeConfig> = listOf(
        HiddenBladeConfig(id = 1, col = 66f, row = 30f, retractedSec = 1.8f, warningSec = 0.6f, extendedSec = 0.8f),
        HiddenBladeConfig(id = 2, col = 103f, row = 30f, retractedSec = 1.8f, warningSec = 0.6f, extendedSec = 0.8f, phaseOffset = 0.9f)
    )

    val rotatingBlades: List<RotatingBladeConfig> = listOf(
        RotatingBladeConfig(id = 1, minCol = 82f, minRow = 28.5f, maxCol = 88f, maxRow = 28.5f, radiusPx = 8.5f, travelSpeed = 34f)
    )

    val pressurePlates: List<PressurePlateConfig> = listOf(
        PressurePlateConfig(id = 1, col = 74, row = 29, targetDoorIds = listOf(1), retriggerCooldownSec = 1.5f)
    )

    val timedDoors: List<TimedDoorConfig> = listOf(
        TimedDoorConfig(id = 1, col = 79, topRow = 26, bottomRow = 29, openDurationSec = 6.5f)
    )

    val blueprint = LevelBlueprint(
        config = Level4Config.config,
        rows = rows,
        enemySpawns = enemySpawns,
        eliteEnemySpawns = eliteEnemySpawns,
        movingPlatforms = movingPlatforms,
        collapsingPlatforms = collapsingPlatforms,
        destructibles = destructibles,
        waterZones = waterZones,
        windZones = windZones,
        glideZones = glideZones,
        crushers = crushers,
        hiddenBlades = hiddenBlades,
        rotatingBlades = rotatingBlades,
        pressurePlates = pressurePlates,
        timedDoors = timedDoors
    )

    fun createGrid(): Array<Array<TileType>> = LevelLayoutParser.parseGrid(rows)
    fun createEnemies(): MutableList<BasicEnemy> = LevelLayoutParser.createEnemies(enemySpawns)
    fun createEliteEnemies(): MutableList<EliteEnemy> = LevelLayoutParser.createEliteEnemies(eliteEnemySpawns)
}
