package com.dragonking.android.core.world3d

import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyArchetype
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class BlockMaterial3D(
    val colorHex: Int,
    val occludesCamera: Boolean = true
) {
    GRASS(0xFF3E8E3A.toInt()),
    GRASS_MEADOW(0xFF4CA444.toInt()),
    GRASS_DARK(0xFF2D6E2E.toInt()),
    DIRT(0xFF6E4B32.toInt()),
    STONE(0xFF6B737F.toInt()),
    CLIFF_ROCK(0xFF565E6B.toInt()),
    CLIFF_DARK(0xFF3F4652.toInt()),
    ROCK_SLATE(0xFF636B78.toInt()),
    BOULDER_MOSS(0xFF587059.toInt()),
    MOSS_STONE(0xFF4C7252.toInt()),
    RUINS_STONE(0xFF8C8678.toInt()),
    RUINS_PILLAR(0xFFA8A090.toInt()),
    DARK_BRICK(0xFF2F3340.toInt()),
    DARK_SLATE(0xFF212430.toInt()),
    WOOD_BRIDGE(0xFF8A5B32.toInt()),
    WOOD_TRUNK(0xFF5B3B22.toInt()),
    FOLIAGE(0xFF25682D.toInt()),
    FOLIAGE_LIGHT(0xFF3A8738.toInt()),
    PINE_NEEDLE(0xFF1F5729.toInt()),
    PINE_DARK(0xFF163E1E.toInt()),
    BUSH_LEAF(0xFF317B36.toInt()),
    FERN_GREEN(0xFF57AD46.toInt()),
    VALLEY_FLOOR(0xFF2A5932.toInt()),
    DISTANT_FOREST_HILLS(0xFF2F5E41.toInt()),
    DISTANT_MOUNTAIN(0xFF53697D.toInt()),
    SNOW_CAP(0xFFE5EEF6.toInt()),
    WATER_STREAM(0xFF2E8AB8.toInt(), occludesCamera = false),
    FLOWER_GOLD(0xFFF4CA3B.toInt(), occludesCamera = false),
    FLOWER_CRIMSON(0xFFE04D59.toInt(), occludesCamera = false),
    FLOWER_SKY(0xFF62C6FF.toInt(), occludesCamera = false),
    FLOWER_LAVENDER(0xFFBD87F5.toInt(), occludesCamera = false),
    CRACKED_STONE(0xFF605B55.toInt()),
    CRATE_WOOD(0xFF9F6A34.toInt()),
    BRAMBLE_VINE(0xFF355E29.toInt()),
    SILVER_METAL(0xFFB8C7D9.toInt()),
    GOLD_TRIM(0xFFE5B43C.toInt()),
    TORCH_EMISSIVE(0xFFFF982B.toInt(), occludesCamera = false),
    CRYSTAL_CYAN(0xFF5CE1FF.toInt(), occludesCamera = false),
    GOAL_PORTAL(0xFF54E88B.toInt(), occludesCamera = false),
    HAZARD_SPIKE(0xFFD93B3B.toInt(), occludesCamera = false)
}

enum class RenderLodTier {
    STRUCTURAL,
    DETAIL,
    DISTANT_VISTA
}

/**
 * Axis-aligned 3D solid block or platform.
 */
data class SolidBox3D(
    val id: Int,
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float,
    val material: BlockMaterial3D,
    val occludesCamera: Boolean = material.occludesCamera,
    val decorativeOnly: Boolean = false,
    val lodTier: RenderLodTier = RenderLodTier.STRUCTURAL
) {
    fun containsXZ(x: Float, z: Float, margin: Float = 0f): Boolean =
        x >= minX - margin && x <= maxX + margin && z >= minZ - margin && z <= maxZ + margin
}

/**
 * Walkable sloped ramp interpolated smoothly along Z from [yAtMinZ] to [yAtMaxZ].
 */
data class Ramp3D(
    val id: Int,
    val minX: Float,
    val maxX: Float,
    val minZ: Float,
    val maxZ: Float,
    val yAtMinZ: Float,
    val yAtMaxZ: Float,
    val yBottom: Float,
    val material: BlockMaterial3D,
    val occludesCamera: Boolean = true,
    val decorativeOnly: Boolean = false,
    val lodTier: RenderLodTier = RenderLodTier.STRUCTURAL
) {
    fun surfaceYAt(z: Float): Float {
        val len = (maxZ - minZ).coerceAtLeast(0.001f)
        val t = ((z - minZ) / len).coerceIn(0f, 1f)
        return yAtMinZ + (yAtMaxZ - yAtMinZ) * t
    }

    fun containsXZ(x: Float, z: Float, margin: Float = 0f): Boolean =
        x >= minX - margin && x <= maxX + margin && z >= minZ - margin && z <= maxZ + margin
}

data class MovingPlatform3D(
    val id: Int,
    val halfW: Float,
    val height: Float,
    val halfD: Float,
    val startX: Float,
    val startY: Float,
    val startZ: Float,
    val endX: Float,
    val endY: Float,
    val endZ: Float,
    val speed: Float,
    val pauseSec: Float = 0.35f,
    val material: BlockMaterial3D = BlockMaterial3D.WOOD_BRIDGE,
    val startProgress: Float = 0f
) {
    var x: Float = startX + (endX - startX) * startProgress
    var y: Float = startY + (endY - startY) * startProgress
    var z: Float = startZ + (endZ - startZ) * startProgress
    var prevX: Float = x
    var prevY: Float = y
    var prevZ: Float = z
    var dx: Float = 0f
    var dy: Float = 0f
    var dz: Float = 0f
    private var progress: Float = startProgress
    private var dir: Float = 1f
    private var pauseTimer: Float = 0f

    fun reset() {
        progress = startProgress
        dir = 1f
        pauseTimer = 0f
        x = startX + (endX - startX) * progress
        y = startY + (endY - startY) * progress
        z = startZ + (endZ - startZ) * progress
        prevX = x
        prevY = y
        prevZ = z
        dx = 0f
        dy = 0f
        dz = 0f
    }

    fun step(dt: Float) {
        prevX = x
        prevY = y
        prevZ = z
        val dist = kotlin.math.sqrt(
            (endX - startX) * (endX - startX) +
                (endY - startY) * (endY - startY) +
                (endZ - startZ) * (endZ - startZ)
        ).coerceAtLeast(0.01f)
        if (pauseTimer > 0f) {
            pauseTimer = max(0f, pauseTimer - dt)
            dx = 0f; dy = 0f; dz = 0f
            return
        }
        progress += (speed / dist) * dir * dt
        if (progress >= 1f) {
            progress = 1f
            dir = -1f
            pauseTimer = pauseSec
        } else if (progress <= 0f) {
            progress = 0f
            dir = 1f
            pauseTimer = pauseSec
        }
        val nx = startX + (endX - startX) * progress
        val ny = startY + (endY - startY) * progress
        val nz = startZ + (endZ - startZ) * progress
        dx = nx - x
        dy = ny - y
        dz = nz - z
        x = nx; y = ny; z = nz
    }
}

enum class GateKind3D {
    SILVER,
    GOLDEN
}

data class Gate3D(
    val id: Int,
    val kind: GateKind3D,
    val title: String,
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float,
    val requiredBrazierIds: List<Int> = emptyList(),
    val requiredSwitchIds: List<Int> = emptyList()
) {
    var isOpen: Boolean = false
    var openProgress: Float = 0f

    val isSolid: Boolean
        get() = openProgress < 0.72f

    fun reset() {
        isOpen = false
        openProgress = 0f
    }
}

data class TimedDoor3D(
    val id: Int,
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float,
    val openDurationSec: Float = 8.0f
) {
    var timer: Float = 0f
    var openProgress: Float = 0f

    val isOpen: Boolean get() = timer > 0f
    val isSolid: Boolean get() = openProgress < 0.72f

    fun trigger() {
        timer = openDurationSec
    }

    fun reset() {
        timer = 0f
        openProgress = 0f
    }
}

data class PressurePlate3D(
    val id: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val radius: Float = 2.6f,
    val targetDoorIds: List<Int> = emptyList()
) {
    var activeTimer: Float = 0f
    val isPressed: Boolean get() = activeTimer > 0f

    fun reset() {
        activeTimer = 0f
    }
}

data class PuzzleBrazier3D(
    val id: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val radius: Float = 3.0f
) {
    var lit: Boolean = false

    fun reset() {
        lit = false
    }
}

data class AncientSwitch3D(
    val id: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val radius: Float = 2.8f,
    val targetGateId: Int
) {
    var activated: Boolean = false

    fun reset() {
        activated = false
    }
}

data class BreakableProp3D(
    val id: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val halfW: Float,
    val height: Float,
    val halfD: Float,
    val material: BlockMaterial3D,
    val maxHp: Float = 2f,
    val fireBlastOnly: Boolean = false
) {
    var hp: Float = maxHp
    val broken: Boolean get() = hp <= 0f

    fun reset() {
        hp = maxHp
    }
}

enum class HazardKind3D {
    FLOOR_SPIKE,
    TIMED_SPIKE,
    MOVING_BLADE,
    CRUSHER
}

data class Hazard3D(
    val id: Int,
    val kind: HazardKind3D,
    val baseX: Float,
    val baseY: Float,
    val baseZ: Float,
    val halfW: Float,
    val height: Float,
    val halfD: Float,
    val cycleSec: Float = 3.2f,
    val activeStartFraction: Float = 0.45f,
    val activeEndFraction: Float = 0.85f,
    val phaseOffsetSec: Float = 0f,
    val moveSpanX: Float = 0f,
    val dropHeightY: Float = 0f
) {
    var x: Float = baseX
    var y: Float = baseY
    var z: Float = baseZ
    var lethal: Boolean = true
    var warning: Boolean = false

    fun reset() {
        x = baseX
        y = baseY
        z = baseZ
        lethal = kind == HazardKind3D.FLOOR_SPIKE || kind == HazardKind3D.MOVING_BLADE
        warning = false
    }
}

data class Coin3D(
    val id: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val coinValue: Int = 1,
    val xpValue: Int = 10,
    val isCrystal: Boolean = false
) {
    var collected: Boolean = false

    fun reset() {
        collected = false
    }
}

data class Checkpoint3D(
    val id: Int,
    val number: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val spawnYawRad: Float = 0f,
    val radius: Float = 4.6f
) {
    var activated: Boolean = false

    fun reset() {
        activated = false
    }
}

data class SecretZone3D(
    val id: Int,
    val number: Int,
    val title: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val radius: Float = 8.0f,
    val bonusCoins: Int = 10,
    val bonusXp: Int = 60
) {
    var discovered: Boolean = false

    fun reset() {
        discovered = false
    }
}

data class Enemy3DSpawn(
    val id: Int,
    val isElite: Boolean = false,
    val archetype: BasicEnemyArchetype = BasicEnemyArchetype.GUARD,
    val x: Float,
    val y: Float,
    val z: Float,
    val patrolRadius: Float = 9f,
    val encounterSection: Int,
    val facingYawRad: Float = PI.toFloat(),
    val hpOverride: Int? = null
)

data class SectionZone3D(
    val index: Int,
    val title: String,
    val subtitle: String,
    val minZ: Float,
    val maxZ: Float,
    val isIndoor: Boolean = false
)

/**
 * Spatial 50m Z-chunk containing immutable level solids/ramps for both fast O(1) collision
 * queries and distance-culled static OpenGL VBO rendering.
 */
data class WorldChunk3D(
    val chunkIndex: Int,
    val minZ: Float,
    val maxZ: Float,
    val solids: List<SolidBox3D>,
    val ramps: List<Ramp3D>,
    @Volatile var dirtyRevision: Int = 0
)

class World3DLevel(
    val levelId: String,
    val levelName: String,
    val mainRouteLengthMeters: Float,
    val totalExplorationLengthMeters: Float,
    val spawnX: Float,
    val spawnY: Float,
    val spawnZ: Float,
    val pitY: Float,
    val goalX: Float,
    val goalY: Float,
    val goalZ: Float,
    val goalRadius: Float,
    val requireFinalEliteDefeat: Boolean,
    val sections: List<SectionZone3D>,
    val chunks: List<WorldChunk3D>,
    val chunkSizeZ: Float,
    val minChunkIndex: Int,
    val movingPlatforms: List<MovingPlatform3D>,
    val gates: List<Gate3D>,
    val timedDoors: List<TimedDoor3D>,
    val pressurePlates: List<PressurePlate3D>,
    val braziers: List<PuzzleBrazier3D>,
    val switches: List<AncientSwitch3D>,
    val breakables: List<BreakableProp3D>,
    val hazards: List<Hazard3D>,
    val coins: List<Coin3D>,
    val checkpoints: List<Checkpoint3D>,
    val secrets: List<SecretZone3D>,
    val enemySpawns: List<Enemy3DSpawn>,
    val distantVistaChunks: List<WorldChunk3D> = emptyList(),
    val distantChunkSizeZ: Float = 250f,
    val minDistantChunkIndex: Int = -1
) {
    val totalCoinsValue: Int = coins.sumOf { it.coinValue } + secrets.sumOf { it.bonusCoins }

    fun resetDynamicObjects(preserveCheckpointsAndPermanentProgress: Boolean) {
        movingPlatforms.forEach { it.reset() }
        timedDoors.forEach { it.reset() }
        pressurePlates.forEach { it.reset() }
        hazards.forEach { it.reset() }
        if (!preserveCheckpointsAndPermanentProgress) {
            gates.forEach { it.reset() }
            braziers.forEach { it.reset() }
            switches.forEach { it.reset() }
            breakables.forEach { it.reset() }
            coins.forEach { it.reset() }
            checkpoints.forEach { it.reset() }
            secrets.forEach { it.reset() }
        }
    }

    fun sectionAt(z: Float): SectionZone3D {
        for (i in sections.indices) {
            val s = sections[i]
            if (z >= s.minZ && z < s.maxZ) return s
        }
        return if (z < (sections.firstOrNull()?.minZ ?: 0f)) {
            sections.first()
        } else {
            sections.last()
        }
    }

    fun forEachChunkNearZ(minZQuery: Float, maxZQuery: Float, action: (WorldChunk3D) -> Unit) {
        if (chunks.isEmpty()) return
        val firstIdx = ((minZQuery / chunkSizeZ).toInt() - minChunkIndex).coerceIn(0, chunks.lastIndex)
        val lastIdx = ((maxZQuery / chunkSizeZ).toInt() - minChunkIndex).coerceIn(0, chunks.lastIndex)
        for (idx in firstIdx..lastIdx) {
            action(chunks[idx])
        }
    }

    fun forEachDistantVistaChunkNearZ(minZQuery: Float, maxZQuery: Float, action: (WorldChunk3D) -> Unit) {
        if (distantVistaChunks.isEmpty()) return
        val firstIdx = (kotlin.math.floor(minZQuery / distantChunkSizeZ).toInt() - minDistantChunkIndex)
            .coerceIn(0, distantVistaChunks.lastIndex)
        val lastIdx = (kotlin.math.floor(maxZQuery / distantChunkSizeZ).toInt() - minDistantChunkIndex)
            .coerceIn(0, distantVistaChunks.lastIndex)
        for (idx in firstIdx..lastIdx) {
            action(distantVistaChunks[idx])
        }
    }

    /**
     * Exact slab raycast against world solids, ramps, closed gates, and closed timed doors
     * for third-person camera occlusion prevention. Returns closest hit fraction t in [0, 1] or 1f.
     */
    fun raycastCameraOcclusion(
        originX: Float,
        originY: Float,
        originZ: Float,
        endX: Float,
        endY: Float,
        endZ: Float
    ): Float {
        val dx = endX - originX
        val dy = endY - originY
        val dz = endZ - originZ
        var bestT = 1.0f

        val minQ = min(originZ, endZ) - 4f
        val maxQ = max(originZ, endZ) + 4f

        forEachChunkNearZ(minQ, maxQ) { chunk ->
            val solids = chunk.solids
            for (i in solids.indices) {
                val b = solids[i]
                if (!b.occludesCamera || b.decorativeOnly) continue
                val hitT = intersectRayAabb(originX, originY, originZ, dx, dy, dz, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ)
                if (hitT < bestT) bestT = hitT
            }
            val ramps = chunk.ramps
            for (i in ramps.indices) {
                val r = ramps[i]
                if (!r.occludesCamera) continue
                val topMax = max(r.yAtMinZ, r.yAtMaxZ)
                val hitT = intersectRayAabb(originX, originY, originZ, dx, dy, dz, r.minX, r.yBottom, r.minZ, r.maxX, topMax, r.maxZ)
                if (hitT < bestT) {
                    // Refine against actual sloped height
                    val hx = originX + dx * hitT
                    val hy = originY + dy * hitT
                    val hz = originZ + dz * hitT
                    if (hy <= r.surfaceYAt(hz) + 0.35f) {
                        bestT = hitT
                    }
                }
            }
        }

        for (i in gates.indices) {
            val g = gates[i]
            if (!g.isSolid) continue
            val hitT = intersectRayAabb(originX, originY, originZ, dx, dy, dz, g.minX, g.minY, g.minZ, g.maxX, g.maxY, g.maxZ)
            if (hitT < bestT) bestT = hitT
        }

        for (i in timedDoors.indices) {
            val d = timedDoors[i]
            if (!d.isSolid) continue
            val hitT = intersectRayAabb(originX, originY, originZ, dx, dy, dz, d.minX, d.minY, d.minZ, d.maxX, d.maxY, d.maxZ)
            if (hitT < bestT) bestT = hitT
        }

        return bestT
    }

    private fun intersectRayAabb(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
        minX: Float,
        minY: Float,
        minZ: Float,
        maxX: Float,
        maxY: Float,
        maxZ: Float
    ): Float {
        var tMin = 0f
        var tMax = 1f

        if (abs(dx) < 1e-6f) {
            if (ox < minX || ox > maxX) return 1f
        } else {
            val inv = 1f / dx
            var t1 = (minX - ox) * inv
            var t2 = (maxX - ox) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            if (tMin > tMax) return 1f
        }

        if (abs(dy) < 1e-6f) {
            if (oy < minY || oy > maxY) return 1f
        } else {
            val inv = 1f / dy
            var t1 = (minY - oy) * inv
            var t2 = (maxY - oy) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            if (tMin > tMax) return 1f
        }

        if (abs(dz) < 1e-6f) {
            if (oz < minZ || oz > maxZ) return 1f
        } else {
            val inv = 1f / dz
            var t1 = (minZ - oz) * inv
            var t2 = (maxZ - oz) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            if (tMin > tMax) return 1f
        }

        return if (tMin in 0.001f..1f) tMin else 1f
    }
}
