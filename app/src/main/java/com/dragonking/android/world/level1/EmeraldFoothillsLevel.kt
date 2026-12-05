package com.dragonking.android.world.level1

import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.TileType
import com.dragonking.android.core.world3d.World3DLevel
import com.dragonking.android.core.world3d.WorldChunk3D
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemy
import com.dragonking.android.world.GameLevel
import com.dragonking.android.world.LevelConfig
import com.dragonking.android.world.LevelLayoutParser

/**
 * Level 1: Emerald Foothills (~2,500m main route, ~3.25km total exploration).
 * Full 3D hybrid outdoor/indoor adventure platformer level featuring 6 sections,
 * 2 checkpoints, 3 secret areas, Silver & optional Golden gates, and 6 encounters
 * culminating in an Elite Enemy summit duel.
 */
object EmeraldFoothillsLevel : GameLevel {
    private const val CHUNK_SIZE_Z = 50f

    override val config = LevelConfig(
        id = "level-1",
        name = "Emerald Foothills",
        folderPath = "world/level-1",
        rows = 4,
        cols = 8,
        spawnX = 0f,
        spawnRow = 0,
        parTimeSeconds = 420,
        biome = LevelBiome.EMERALD_FOOTHILLS,
        requireEliteDefeat = true,
        requireBossDefeat = false
    )

    // Minimal valid fallback grid for legacy tile-grid preview checks
    override val rows: List<String> = listOf(
        "........",
        "........",
        "GGGGGGGG",
        "DDDDDDDD"
    )

    override fun createGrid(): Array<Array<TileType>> = LevelLayoutParser.parseGrid(rows)

    override fun createEnemies(): MutableList<BasicEnemy> = mutableListOf()

    override fun createWorld3D(): World3DLevel {
        val acc = EmeraldWorldAccumulator()
        EmeraldFoothillsOutdoorBuilder.appendSections(acc)
        EmeraldFoothillsDungeonBuilder.appendSections(acc)
        EmeraldFoothillsSceneryBuilder.appendOpenValleyScenery(acc)

        val minChunk = -2 // covers z = -100 .. +2700m
        val maxChunk = 53
        val chunkCount = maxChunk - minChunk + 1
        val solidsPerChunk = Array(chunkCount) { mutableListOf<com.dragonking.android.core.world3d.SolidBox3D>() }
        val rampsPerChunk = Array(chunkCount) { mutableListOf<com.dragonking.android.core.world3d.Ramp3D>() }

        for (box in acc.solids) {
            val cStart = (kotlin.math.floor(box.minZ / CHUNK_SIZE_Z).toInt() - minChunk).coerceIn(0, chunkCount - 1)
            val cEnd = (kotlin.math.floor(box.maxZ / CHUNK_SIZE_Z).toInt() - minChunk).coerceIn(0, chunkCount - 1)
            for (c in cStart..cEnd) {
                solidsPerChunk[c].add(box)
            }
        }
        for (ramp in acc.ramps) {
            val cStart = (kotlin.math.floor(ramp.minZ / CHUNK_SIZE_Z).toInt() - minChunk).coerceIn(0, chunkCount - 1)
            val cEnd = (kotlin.math.floor(ramp.maxZ / CHUNK_SIZE_Z).toInt() - minChunk).coerceIn(0, chunkCount - 1)
            for (c in cStart..cEnd) {
                rampsPerChunk[c].add(ramp)
            }
        }

        val chunks = List(chunkCount) { idx ->
            val chunkIdx = minChunk + idx
            WorldChunk3D(
                chunkIndex = chunkIdx,
                minZ = chunkIdx * CHUNK_SIZE_Z,
                maxZ = (chunkIdx + 1) * CHUNK_SIZE_Z,
                solids = solidsPerChunk[idx],
                ramps = rampsPerChunk[idx]
            )
        }

        val distantChunkSizeZ = 250f
        val minDistantChunk = -1 // covers z = -250 .. +3000m
        val maxDistantChunk = 11
        val distantCount = maxDistantChunk - minDistantChunk + 1
        val vistaPerChunk = Array(distantCount) { mutableListOf<com.dragonking.android.core.world3d.SolidBox3D>() }
        for (box in acc.distantVistaSolids) {
            val cStart = (kotlin.math.floor(box.minZ / distantChunkSizeZ).toInt() - minDistantChunk)
                .coerceIn(0, distantCount - 1)
            val cEnd = (kotlin.math.floor(box.maxZ / distantChunkSizeZ).toInt() - minDistantChunk)
                .coerceIn(0, distantCount - 1)
            for (c in cStart..cEnd) {
                vistaPerChunk[c].add(box)
            }
        }
        val distantVistaChunks = List(distantCount) { idx ->
            val chunkIdx = minDistantChunk + idx
            WorldChunk3D(
                chunkIndex = chunkIdx,
                minZ = chunkIdx * distantChunkSizeZ,
                maxZ = (chunkIdx + 1) * distantChunkSizeZ,
                solids = vistaPerChunk[idx],
                ramps = emptyList()
            )
        }

        return World3DLevel(
            levelId = config.id,
            levelName = config.name,
            mainRouteLengthMeters = 2500f,
            totalExplorationLengthMeters = 3250f,
            spawnX = 0f,
            spawnY = 0f,
            spawnZ = 0f,
            pitY = -18f,
            goalX = 0f,
            goalY = 20f,
            goalZ = 2492f,
            goalRadius = 6.5f,
            requireFinalEliteDefeat = true,
            sections = acc.sections.sortedBy { it.index },
            chunks = chunks,
            chunkSizeZ = CHUNK_SIZE_Z,
            minChunkIndex = minChunk,
            movingPlatforms = acc.movingPlatforms,
            gates = acc.gates,
            timedDoors = acc.timedDoors,
            pressurePlates = acc.pressurePlates,
            braziers = acc.braziers,
            switches = acc.switches,
            breakables = acc.breakables,
            hazards = acc.hazards,
            coins = acc.coins,
            checkpoints = acc.checkpoints,
            secrets = acc.secrets,
            enemySpawns = acc.enemySpawns,
            distantVistaChunks = distantVistaChunks,
            distantChunkSizeZ = distantChunkSizeZ,
            minDistantChunkIndex = minDistantChunk
        )
    }
}
