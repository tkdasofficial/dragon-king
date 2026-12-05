package com.dragonking.android.graphics.gl3d

import android.opengl.GLES20
import android.opengl.Matrix
import com.dragonking.android.core.ParticleKind
import com.dragonking.android.core.world3d.BlockMaterial3D
import com.dragonking.android.core.world3d.GateKind3D
import com.dragonking.android.core.world3d.RenderLodTier
import com.dragonking.android.core.world3d.World3DLevel
import com.dragonking.android.core.world3d.WorldChunk3D
import com.dragonking.android.entities.dragons.reddragon.RedDragon3DMesh
import com.dragonking.android.entities.dragons.reddragon.RedDragonColors
import com.dragonking.android.entities.enemies.basicenemy.BasicEnemyColors
import com.dragonking.android.settings.ViewDistance
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class World3DDynamicSnapshot {
    var world: World3DLevel? = null
    var dragonX: Float = 0f
    var dragonY: Float = 0f
    var dragonZ: Float = 0f
    var dragonYawRad: Float = 0f
    var camPosX: Float = 0f
    var camPosY: Float = 10f
    var camPosZ: Float = -25f
    var camTargetX: Float = 0f
    var camTargetY: Float = 2.8f
    var camTargetZ: Float = 0f
    var animTime: Float = 0f
    var isIndoor: Boolean = false
    var goalLocked: Boolean = false
    var viewDistance: ViewDistance = ViewDistance.NORMAL

    val enemySnapshots = ArrayList<Enemy3DRenderItem>(16)
    val particleSnapshots = ArrayList<Particle3DRenderItem>(96)
    val movingPlatformPositions = ArrayList<MovingPlatformRenderItem>(8)
    val gateStates = ArrayList<GateRenderItem>(4)
    val doorStates = ArrayList<DoorRenderItem>(4)
    val hazardStates = ArrayList<HazardRenderItem>(8)
    val coinStates = ArrayList<CoinRenderItem>(96)
    val checkpointStates = ArrayList<CheckpointRenderItem>(4)
    val brazierStates = ArrayList<BrazierRenderItem>(4)
    val switchStates = ArrayList<SwitchRenderItem>(4)
    val breakableStates = ArrayList<BreakableRenderItem>(8)

    fun copyFrom(other: World3DDynamicSnapshot) {
        world = other.world
        dragonX = other.dragonX
        dragonY = other.dragonY
        dragonZ = other.dragonZ
        dragonYawRad = other.dragonYawRad
        camPosX = other.camPosX
        camPosY = other.camPosY
        camPosZ = other.camPosZ
        camTargetX = other.camTargetX
        camTargetY = other.camTargetY
        camTargetZ = other.camTargetZ
        animTime = other.animTime
        isIndoor = other.isIndoor
        goalLocked = other.goalLocked
        viewDistance = other.viewDistance

        enemySnapshots.clear(); enemySnapshots.addAll(other.enemySnapshots)
        particleSnapshots.clear(); particleSnapshots.addAll(other.particleSnapshots)
        movingPlatformPositions.clear(); movingPlatformPositions.addAll(other.movingPlatformPositions)
        gateStates.clear(); gateStates.addAll(other.gateStates)
        doorStates.clear(); doorStates.addAll(other.doorStates)
        hazardStates.clear(); hazardStates.addAll(other.hazardStates)
        coinStates.clear(); coinStates.addAll(other.coinStates)
        checkpointStates.clear(); checkpointStates.addAll(other.checkpointStates)
        brazierStates.clear(); brazierStates.addAll(other.brazierStates)
        switchStates.clear(); switchStates.addAll(other.switchStates)
        breakableStates.clear(); breakableStates.addAll(other.breakableStates)
    }
}

data class Enemy3DRenderItem(
    val x: Float,
    val y: Float,
    val z: Float,
    val yawRad: Float,
    val isElite: Boolean,
    val alive: Boolean,
    val hitFlash: Boolean,
    val walkPhase: Float,
    val swingActive: Boolean
)

data class Particle3DRenderItem(
    val x: Float,
    val y: Float,
    val z: Float,
    val size: Float,
    val kind: ParticleKind,
    val isFireBlast: Boolean,
    val lifeRatio: Float
)

data class MovingPlatformRenderItem(
    val x: Float, val y: Float, val z: Float,
    val halfW: Float, val height: Float, val halfD: Float,
    val colorHex: Int
)

data class GateRenderItem(
    val minX: Float, val minY: Float, val minZ: Float,
    val maxX: Float, val maxY: Float, val maxZ: Float,
    val kind: GateKind3D, val openProgress: Float
)

data class DoorRenderItem(
    val minX: Float, val minY: Float, val minZ: Float,
    val maxX: Float, val maxY: Float, val maxZ: Float,
    val openProgress: Float
)

data class HazardRenderItem(
    val x: Float, val y: Float, val z: Float,
    val halfW: Float, val height: Float, val halfD: Float,
    val lethal: Boolean, val warning: Boolean
)

data class CoinRenderItem(
    val x: Float, val y: Float, val z: Float,
    val isCrystal: Boolean
)

data class CheckpointRenderItem(
    val x: Float, val y: Float, val z: Float,
    val activated: Boolean
)

data class BrazierRenderItem(
    val x: Float, val y: Float, val z: Float,
    val lit: Boolean
)

data class SwitchRenderItem(
    val x: Float, val y: Float, val z: Float,
    val activated: Boolean
)

data class BreakableRenderItem(
    val x: Float, val y: Float, val z: Float,
    val halfW: Float, val height: Float, val halfD: Float,
    val colorHex: Int
)

/**
 * OpenGL ES 2.0 renderer for the full 3D World chunks (per-chunk VBOs + distance culling),
 * dynamic interactive objects, 3D enemies, and 3D particles with atmospheric distance fog.
 */
class World3DGlRenderer {
    companion object {
        private const val CHUNK_VS = """
            uniform mat4 uVpMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec3 aColor;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vColor;
            void main() {
                vWorldPos = aPosition;
                vWorldNormal = aNormal;
                vColor = aColor;
                gl_Position = uVpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val CHUNK_FS = """
            precision mediump float;
            uniform vec3 uCameraPos;
            uniform vec3 uFogColor;
            uniform float uFogStart;
            uniform float uFogEnd;
            uniform float uIndoorDim;
            varying vec3 vWorldPos;
            varying vec3 vWorldNormal;
            varying vec3 vColor;
            void main() {
                vec3 n = normalize(vWorldNormal);
                vec3 sunDir = normalize(vec3(0.45, 0.85, 0.25));
                float sun = max(dot(n, sunDir), 0.0);
                float sky = (0.5 + 0.5 * n.y) * 0.24;
                float ambient = mix(0.44, 0.30, uIndoorDim);
                vec3 lit = vColor * (ambient + sky + sun * mix(0.58, 0.28, uIndoorDim));
                float dist = length(uCameraPos - vWorldPos);
                float fog = clamp((dist - uFogStart) / max(1.0, uFogEnd - uFogStart), 0.0, 1.0);
                vec3 finalRgb = mix(clamp(lit, 0.0, 1.0), uFogColor, fog * 0.88);
                gl_FragColor = vec4(finalRgb, 1.0);
            }
        """
    }

    private var chunkProg = 0
    private var chunkVs = 0
    private var chunkFs = 0
    private var aPosLoc = -1
    private var aNormLoc = -1
    private var aColLoc = -1
    private var uVpLoc = -1
    private var uCamLoc = -1
    private var uFogColLoc = -1
    private var uFogStartLoc = -1
    private var uFogEndLoc = -1
    private var uIndoorDimLoc = -1

    private class ChunkVboEntry(val vboId: Int, val vertexCount: Int)
    private var cachedWorld: World3DLevel? = null
    private val chunkVbos = HashMap<Int, ChunkVboEntry>()
    private val detailChunkVbos = HashMap<Int, ChunkVboEntry>()
    private val vistaChunkVbos = HashMap<Int, ChunkVboEntry>()

    private val modelMat = FloatArray(16)
    private val mvpMat = FloatArray(16)
    private val normMat3 = FloatArray(9)

    fun onSurfaceCreated(): Boolean {
        release()
        chunkVs = compileShader(GLES20.GL_VERTEX_SHADER, CHUNK_VS)
        chunkFs = compileShader(GLES20.GL_FRAGMENT_SHADER, CHUNK_FS)
        if (chunkVs == 0 || chunkFs == 0) return false
        val prog = GLES20.glCreateProgram()
        if (prog == 0) return false
        GLES20.glAttachShader(prog, chunkVs)
        GLES20.glAttachShader(prog, chunkFs)
        GLES20.glLinkProgram(prog)
        val link = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, link, 0)
        if (link[0] == 0) {
            GLES20.glDeleteProgram(prog)
            return false
        }
        chunkProg = prog
        aPosLoc = GLES20.glGetAttribLocation(prog, "aPosition")
        aNormLoc = GLES20.glGetAttribLocation(prog, "aNormal")
        aColLoc = GLES20.glGetAttribLocation(prog, "aColor")
        uVpLoc = GLES20.glGetUniformLocation(prog, "uVpMatrix")
        uCamLoc = GLES20.glGetUniformLocation(prog, "uCameraPos")
        uFogColLoc = GLES20.glGetUniformLocation(prog, "uFogColor")
        uFogStartLoc = GLES20.glGetUniformLocation(prog, "uFogStart")
        uFogEndLoc = GLES20.glGetUniformLocation(prog, "uFogEnd")
        uIndoorDimLoc = GLES20.glGetUniformLocation(prog, "uIndoorDim")
        return true
    }

    fun release() {
        clearChunkVbos()
        if (chunkProg != 0) { GLES20.glDeleteProgram(chunkProg); chunkProg = 0 }
        if (chunkVs != 0) { GLES20.glDeleteShader(chunkVs); chunkVs = 0 }
        if (chunkFs != 0) { GLES20.glDeleteShader(chunkFs); chunkFs = 0 }
    }

    private fun clearChunkVbos() {
        fun deleteMap(map: HashMap<Int, ChunkVboEntry>) {
            if (map.isNotEmpty()) {
                val ids = map.values.filter { it.vboId != 0 }.map { it.vboId }.toIntArray()
                if (ids.isNotEmpty()) {
                    GLES20.glDeleteBuffers(ids.size, ids, 0)
                }
                map.clear()
            }
        }
        deleteMap(chunkVbos)
        deleteMap(detailChunkVbos)
        deleteMap(vistaChunkVbos)
        cachedWorld = null
    }

    private fun getOrBuildVbo(
        cache: HashMap<Int, ChunkVboEntry>,
        chunk: WorldChunk3D,
        lodFilter: RenderLodTier?
    ): ChunkVboEntry = cache.getOrPut(chunk.chunkIndex) {
        val built = World3DGlMeshBuilder.buildChunkMesh(chunk, lodFilter)
        if (built.vertexCount <= 0) {
            ChunkVboEntry(0, 0)
        } else {
            val arr = IntArray(1)
            GLES20.glGenBuffers(1, arr, 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, arr[0])
            GLES20.glBufferData(
                GLES20.GL_ARRAY_BUFFER,
                built.vertexCount * World3DGlMeshBuilder.VERTEX_STRIDE_BYTES,
                built.vertexBuffer,
                GLES20.GL_STATIC_DRAW
            )
            ChunkVboEntry(arr[0], built.vertexCount)
        }
    }

    private fun drawVboEntry(entry: ChunkVboEntry) {
        if (entry.vboId != 0 && entry.vertexCount > 0) {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, entry.vboId)
            GLES20.glEnableVertexAttribArray(aPosLoc)
            GLES20.glVertexAttribPointer(aPosLoc, 3, GLES20.GL_FLOAT, false, World3DGlMeshBuilder.VERTEX_STRIDE_BYTES, 0)
            GLES20.glEnableVertexAttribArray(aNormLoc)
            GLES20.glVertexAttribPointer(aNormLoc, 3, GLES20.GL_FLOAT, false, World3DGlMeshBuilder.VERTEX_STRIDE_BYTES, 12)
            GLES20.glEnableVertexAttribArray(aColLoc)
            GLES20.glVertexAttribPointer(aColLoc, 3, GLES20.GL_FLOAT, false, World3DGlMeshBuilder.VERTEX_STRIDE_BYTES, 24)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, entry.vertexCount)
        }
    }

    fun drawWorldChunks(
        vpMatrix: FloatArray,
        snap: World3DDynamicSnapshot
    ) {
        val world = snap.world ?: return
        if (chunkProg == 0) return
        if (cachedWorld !== world) {
            clearChunkVbos()
            cachedWorld = world
        }

        val cullDist = when (snap.viewDistance) {
            ViewDistance.CLOSE -> 185f
            ViewDistance.NORMAL -> 260f
            ViewDistance.FAR -> 340f
        }
        val detailCullDist = when (snap.viewDistance) {
            ViewDistance.CLOSE -> 105f
            ViewDistance.NORMAL -> 145f
            ViewDistance.FAR -> 185f
        }
        val fogR = if (snap.isIndoor) 0.08f else 0.46f
        val fogG = if (snap.isIndoor) 0.08f else 0.72f
        val fogB = if (snap.isIndoor) 0.14f else 0.88f

        GLES20.glUseProgram(chunkProg)
        GLES20.glUniformMatrix4fv(uVpLoc, 1, false, vpMatrix, 0)
        GLES20.glUniform3f(uCamLoc, snap.camPosX, snap.camPosY, snap.camPosZ)
        GLES20.glUniform3f(uFogColLoc, fogR, fogG, fogB)
        GLES20.glUniform1f(uIndoorDimLoc, if (snap.isIndoor) 1f else 0f)

        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glFrontFace(GLES20.GL_CCW)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)

        // 1. Distant Mountain & Valley Vista Pass (outdoors only, ultra-low draw count, atmospheric mountain haze)
        if (!snap.isIndoor && world.distantVistaChunks.isNotEmpty()) {
            val vistaMaxDist = when (snap.viewDistance) {
                ViewDistance.CLOSE -> 360f
                ViewDistance.NORMAL -> 460f
                ViewDistance.FAR -> 540f
            }
            GLES20.glUniform1f(uFogStartLoc, vistaMaxDist * 0.42f)
            GLES20.glUniform1f(uFogEndLoc, vistaMaxDist * 1.02f)
            world.forEachDistantVistaChunkNearZ(snap.camPosZ - 260f, snap.camPosZ + vistaMaxDist) { vistaChunk ->
                drawVboEntry(getOrBuildVbo(vistaChunkVbos, vistaChunk, RenderLodTier.DISTANT_VISTA))
            }
        }

        // 2. Main Structural Terrain, Cliffs, Trees, Bridges, Ruins, & Dungeon Chunks
        GLES20.glUniform1f(uFogStartLoc, cullDist * 0.48f)
        GLES20.glUniform1f(uFogEndLoc, cullDist * 0.98f)
        val minZ = snap.camPosZ - 65f
        val maxZ = snap.camPosZ + cullDist
        world.forEachChunkNearZ(minZ, maxZ) { chunk ->
            drawVboEntry(getOrBuildVbo(chunkVbos, chunk, RenderLodTier.STRUCTURAL))
        }

        // 3. Near Detail LOD Pass (bushes, grass tufts, wildflowers, small pebbles) culled closer for mobile FPS
        val detailMinZ = snap.camPosZ - 45f
        val detailMaxZ = snap.camPosZ + detailCullDist
        world.forEachChunkNearZ(detailMinZ, detailMaxZ) { chunk ->
            drawVboEntry(getOrBuildVbo(detailChunkVbos, chunk, RenderLodTier.DETAIL))
        }

        GLES20.glDisableVertexAttribArray(aColLoc)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    /**
     * Draws dynamic world objects, 3D enemies, and 3D particles using the shared Cube VBO + shader
     * already bound by [com.dragonking.android.entities.dragons.reddragon.RedDragonGlRenderer].
     */
    fun drawDynamicEntitiesAndEffects(
        vpMatrix: FloatArray,
        snap: World3DDynamicSnapshot,
        uMvpLoc: Int,
        uModelLoc: Int,
        uNormalLoc: Int,
        uColorLoc: Int,
        uAlphaLoc: Int,
        uEmissiveLoc: Int,
        uEffectModeLoc: Int
    ) {
        val cullDist = when (snap.viewDistance) {
            ViewDistance.CLOSE -> 185f
            ViewDistance.NORMAL -> 260f
            ViewDistance.FAR -> 340f
        }
        val minZ = snap.camPosZ - 50f
        val maxZ = snap.camPosZ + cullDist

        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        GLES20.glUniform1f(uAlphaLoc, 1.0f)
        GLES20.glUniform1f(uEffectModeLoc, 0.0f)
        GLES20.glUniform1f(uEmissiveLoc, 0.0f)

        // 1. Sandbox ground visual checker reference plane when no Level 3D world is loaded
        if (snap.world == null) {
            drawBox(vpMatrix, 0f, -0.5f, 0f, 180f, 1.0f, 180f, 0f, BlockMaterial3D.GRASS.colorHex, 0f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
            for (zGrid in -60..80 step 20) {
                if (zGrid != 0) {
                    drawBox(vpMatrix, 0f, 0.02f, zGrid.toFloat(), 140f, 0.04f, 0.6f, 0f, BlockMaterial3D.MOSS_STONE.colorHex, 0f,
                        uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
                }
            }
        }

        // 2. Moving Platforms
        for (i in snap.movingPlatformPositions.indices) {
            val mp = snap.movingPlatformPositions[i]
            if (mp.z !in minZ..maxZ) continue
            drawBox(vpMatrix, mp.x, mp.y + mp.height * 0.5f, mp.z, mp.halfW * 2f, mp.height, mp.halfD * 2f, 0f, mp.colorHex, 0f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
        }

        // 3. Silver & Golden Gates
        for (i in snap.gateStates.indices) {
            val g = snap.gateStates[i]
            val h = (g.maxY - g.minY)
            val lift = h * 0.92f * g.openProgress
            val col = if (g.kind == GateKind3D.SILVER) BlockMaterial3D.SILVER_METAL.colorHex else BlockMaterial3D.GOLD_TRIM.colorHex
            drawBox(
                vpMatrix,
                (g.minX + g.maxX) * 0.5f,
                (g.minY + g.maxY) * 0.5f + lift,
                (g.minZ + g.maxZ) * 0.5f,
                g.maxX - g.minX, h, g.maxZ - g.minZ,
                0f, col, if (g.kind == GateKind3D.GOLDEN) 0.15f else 0.05f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc
            )
        }

        // 4. Timed Doors
        for (i in snap.doorStates.indices) {
            val d = snap.doorStates[i]
            val h = d.maxY - d.minY
            val lift = h * 0.92f * d.openProgress
            drawBox(
                vpMatrix,
                (d.minX + d.maxX) * 0.5f,
                (d.minY + d.maxY) * 0.5f + lift,
                (d.minZ + d.maxZ) * 0.5f,
                d.maxX - d.minX, h, d.maxZ - d.minZ,
                0f, BlockMaterial3D.RUINS_PILLAR.colorHex, 0f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc
            )
        }

        // 5. Breakables (Brambles, Crates, Cracked Walls)
        for (i in snap.breakableStates.indices) {
            val br = snap.breakableStates[i]
            if (br.z !in minZ..maxZ) continue
            drawBox(vpMatrix, br.x, br.y + br.height * 0.5f, br.z, br.halfW * 2f, br.height, br.halfD * 2f, 0f, br.colorHex, 0f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
        }

        // 6. Braziers, Switches, Checkpoints, Hazards, Coins
        for (i in snap.brazierStates.indices) {
            val br = snap.brazierStates[i]
            if (br.z !in minZ..maxZ) continue
            drawBox(vpMatrix, br.x, br.y + 0.7f, br.z, 2.2f, 1.4f, 2.2f, 0f, BlockMaterial3D.DARK_BRICK.colorHex, 0f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
            if (br.lit) {
                val pulse = 1.4f + sin(snap.animTime * 8f + i) * 0.25f
                drawBox(vpMatrix, br.x, br.y + 1.8f, br.z, 1.4f, pulse, 1.4f, snap.animTime, 0xFFFF881C.toInt(), 2f,
                    uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
            }
        }

        for (i in snap.switchStates.indices) {
            val sw = snap.switchStates[i]
            if (sw.z !in minZ..maxZ) continue
            val crystalCol = if (sw.activated) 0xFF47FF8C.toInt() else 0xFFFFB233.toInt()
            drawBox(vpMatrix, sw.x, sw.y + 0.8f, sw.z, 1.6f, 1.6f, 1.6f, 0f, BlockMaterial3D.RUINS_STONE.colorHex, 0f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
            drawBox(vpMatrix, sw.x, sw.y + 2.2f, sw.z, 1.0f, 1.4f, 1.0f, snap.animTime * 1.8f, crystalCol, 1.5f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
        }

        for (i in snap.checkpointStates.indices) {
            val cp = snap.checkpointStates[i]
            if (cp.z !in minZ..maxZ) continue
            val col = if (cp.activated) 0xFF39FFE0.toInt() else 0xFF9AA3B5.toInt()
            drawBox(vpMatrix, cp.x - 4.2f, cp.y + 2.5f, cp.z, 0.9f, 5.0f, 0.9f, 0f, BlockMaterial3D.SILVER_METAL.colorHex, 0f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
            drawBox(vpMatrix, cp.x - 4.2f, cp.y + 5.6f, cp.z, 1.3f, 1.3f, 1.3f, snap.animTime * 2.2f, col, if (cp.activated) 2f else 0f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
        }

        for (i in snap.hazardStates.indices) {
            val h = snap.hazardStates[i]
            if (h.z !in minZ..maxZ) continue
            val col = when {
                h.lethal -> 0xFFE63939.toInt()
                h.warning -> 0xFFFFA826.toInt()
                else -> 0xFF565D68.toInt()
            }
            val drawH = if (h.lethal || h.warning) h.height else 0.35f
            drawBox(vpMatrix, h.x, h.y + drawH * 0.5f, h.z, h.halfW * 2f, drawH, h.halfD * 2f, 0f, col, if (h.lethal) 0.4f else 0f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
        }

        for (i in snap.coinStates.indices) {
            val c = snap.coinStates[i]
            if (c.z !in minZ..maxZ) continue
            val bob = sin(snap.animTime * 4.2f + i * 0.7f) * 0.32f
            val col = if (c.isCrystal) 0xFF54ECFF.toInt() else 0xFFFFD13B.toInt()
            val sz = if (c.isCrystal) 1.05f else 0.78f
            drawBox(vpMatrix, c.x, c.y + bob, c.z, sz, sz * 1.25f, sz * 0.45f, snap.animTime * 2.6f + i, col, 1.2f,
                uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
        }

        // Goal Portal glow state
        snap.world?.let { w ->
            if (w.goalZ in minZ..maxZ) {
                val pCol = if (snap.goalLocked) 0xFFE03A4A.toInt() else 0xFF4BFF9B.toInt()
                val pulse = 1.0f + sin(snap.animTime * 4.5f) * 0.08f
                drawBox(vpMatrix, w.goalX, w.goalY + 4.5f, w.goalZ, 6.0f * pulse, 7.2f * pulse, 0.7f, 0f, pCol, 1.8f,
                    uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
            }
        }

        // 7. 3D Articulated Enemies
        for (i in snap.enemySnapshots.indices) {
            val e = snap.enemySnapshots[i]
            if (!e.alive || e.z !in minZ..maxZ) continue
            drawEnemyCharacter(vpMatrix, e, uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
        }

        // 8. Pooled 3D Fire, Spark, Smoke & Tail-Shock Particles (translucent, depth write OFF)
        if (snap.particleSnapshots.isNotEmpty()) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            GLES20.glUniform1f(uEffectModeLoc, 2.0f)
            GLES20.glUniform1f(uEmissiveLoc, 2.0f)
            for (i in snap.particleSnapshots.indices) {
                val p = snap.particleSnapshots[i]
                val col = when (p.kind) {
                    ParticleKind.FLAME -> if (p.isFireBlast) RedDragonColors.FIRE_RAMP[1] else RedDragonColors.FIRE_RAMP[(p.lifeRatio * 4f).toInt().coerceIn(0, 4)]
                    ParticleKind.SPARK -> 0xFFFFE566.toInt()
                    ParticleKind.AMBIENT_SPARK -> 0xFFFFA62B.toInt()
                    ParticleKind.TAIL_SHOCK -> 0xFFFFD147.toInt()
                    ParticleKind.SMOKE, ParticleKind.WOOD_ASH -> 0xFF6B625E.toInt()
                }
                val alpha = (1f - p.lifeRatio * 0.85f).coerceIn(0.15f, 0.95f)
                GLES20.glUniform1f(uAlphaLoc, alpha)
                val sz = p.size * 0.24f * (1f - p.lifeRatio * 0.35f)
                drawBox(vpMatrix, p.x, p.y, p.z, sz, sz, sz, p.lifeRatio * 3f, col, 2.0f,
                    uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
            }
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glUniform1f(uEffectModeLoc, 0.0f)
            GLES20.glUniform1f(uAlphaLoc, 1.0f)
        }
    }

    private fun drawEnemyCharacter(
        vpMatrix: FloatArray,
        e: Enemy3DRenderItem,
        uMvpLoc: Int,
        uModelLoc: Int,
        uNormalLoc: Int,
        uColorLoc: Int,
        uEmissiveLoc: Int
    ) {
        val sc = if (e.isElite) 1.32f else 1.0f
        val armorCol = if (e.hitFlash) 0xFFFFFFFF.toInt() else if (e.isElite) 0xFF3E3556.toInt() else BasicEnemyColors.SILVER
        val trimCol = if (e.hitFlash) 0xFFFFFFFF.toInt() else if (e.isElite) 0xFFE5B43C.toInt() else BasicEnemyColors.CLOTH
        val bladeCol = if (e.isElite) 0xFFFF5967.toInt() else BasicEnemyColors.BLADE
        val yawDeg = e.yawRad * (180f / PI.toFloat())
        val swing = sin(e.walkPhase) * 0.45f
        val sinY = sin(e.yawRad)
        val cosY = cos(e.yawRad)

        // Torso
        drawBox(vpMatrix, e.x, e.y + 1.95f * sc, e.z, 1.05f * sc, 1.45f * sc, 0.58f * sc, e.yawRad, armorCol, 0f,
            uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
        // Armor pauldrons / crest
        drawBox(vpMatrix, e.x, e.y + 2.55f * sc, e.z, 1.45f * sc, 0.35f * sc, 0.68f * sc, e.yawRad, trimCol, 0f,
            uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
        // Head + Visor
        drawBox(vpMatrix, e.x, e.y + 3.25f * sc, e.z, 0.96f * sc, 0.96f * sc, 0.96f * sc, e.yawRad, armorCol, 0f,
            uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
        drawBox(vpMatrix, e.x + sinY * 0.42f * sc, e.y + 3.28f * sc, e.z + cosY * 0.42f * sc, 0.72f * sc, 0.22f * sc, 0.22f * sc, e.yawRad,
            if (e.isElite) 0xFFFF4040.toInt() else BasicEnemyColors.VISOR, if (e.isElite) 1.5f else 0f,
            uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)

        // Legs (animated alternating stride)
        val rx = cosY * 0.32f * sc
        val rz = -sinY * 0.32f * sc
        drawBox(vpMatrix, e.x + rx + sinY * swing * 0.4f, e.y + 0.65f * sc, e.z + rz + cosY * swing * 0.4f,
            0.42f * sc, 1.3f * sc, 0.42f * sc, e.yawRad, BasicEnemyColors.DARK, 0f,
            uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)
        drawBox(vpMatrix, e.x - rx - sinY * swing * 0.4f, e.y + 0.65f * sc, e.z - rz - cosY * swing * 0.4f,
            0.42f * sc, 1.3f * sc, 0.42f * sc, e.yawRad, BasicEnemyColors.DARK, 0f,
            uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc)

        // Sword arm & blade
        val swordRaise = if (e.swingActive) 0.55f else 0f
        drawBox(
            vpMatrix,
            e.x - cosY * 0.78f * sc + sinY * (0.65f + swordRaise * 0.5f) * sc,
            e.y + (2.05f + swordRaise) * sc,
            e.z + sinY * 0.78f * sc + cosY * (0.65f + swordRaise * 0.5f) * sc,
            0.22f * sc, 1.75f * sc, 0.26f * sc,
            e.yawRad + (if (e.swingActive) 0.7f else 0f),
            bladeCol, if (e.isElite) 1.2f else 0f,
            uMvpLoc, uModelLoc, uNormalLoc, uColorLoc, uEmissiveLoc
        )
        @Suppress("UNUSED_VARIABLE")
        val unusedYawDeg = yawDeg
    }

    private fun drawBox(
        vpMatrix: FloatArray,
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        rotYRad: Float,
        colorHex: Int,
        emissive: Float,
        uMvpLoc: Int,
        uModelLoc: Int,
        uNormalLoc: Int,
        uColorLoc: Int,
        uEmissiveLoc: Int
    ) {
        Matrix.setIdentityM(modelMat, 0)
        Matrix.translateM(modelMat, 0, x, y, z)
        if (abs(rotYRad) > 0.001f) {
            Matrix.rotateM(modelMat, 0, rotYRad * (180f / PI.toFloat()), 0f, 1f, 0f)
        }
        Matrix.scaleM(modelMat, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMat, 0, vpMatrix, 0, modelMat, 0)

        normMat3[0] = modelMat[0]; normMat3[1] = modelMat[1]; normMat3[2] = modelMat[2]
        normMat3[3] = modelMat[4]; normMat3[4] = modelMat[5]; normMat3[5] = modelMat[6]
        normMat3[6] = modelMat[8]; normMat3[7] = modelMat[9]; normMat3[8] = modelMat[10]

        GLES20.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMat, 0)
        GLES20.glUniformMatrix4fv(uModelLoc, 1, false, modelMat, 0)
        GLES20.glUniformMatrix3fv(uNormalLoc, 1, false, normMat3, 0)

        val r = ((colorHex ushr 16) and 0xFF) / 255f
        val g = ((colorHex ushr 8) and 0xFF) / 255f
        val b = (colorHex and 0xFF) / 255f
        GLES20.glUniform3f(uColorLoc, r, g, b)
        GLES20.glUniform1f(uEmissiveLoc, emissive)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, RedDragon3DMesh.UNIT_CUBE_INDEX_COUNT, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    private fun compileShader(type: Int, src: String): Int {
        val sh = GLES20.glCreateShader(type)
        if (sh == 0) return 0
        GLES20.glShaderSource(sh, src)
        GLES20.glCompileShader(sh)
        val st = IntArray(1)
        GLES20.glGetShaderiv(sh, GLES20.GL_COMPILE_STATUS, st, 0)
        if (st[0] == 0) {
            GLES20.glDeleteShader(sh)
            return 0
        }
        return sh
    }
}
