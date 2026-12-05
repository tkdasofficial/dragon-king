package com.dragonking.android.graphics.gl3d

import com.dragonking.android.core.world3d.Ramp3D
import com.dragonking.android.core.world3d.SolidBox3D
import com.dragonking.android.core.world3d.WorldChunk3D
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.sqrt

/**
 * Generates batched per-chunk OpenGL ES 2.0 vertex buffers with per-vertex
 * position (3f), normal (3f), and vertex-colored face shading (3f).
 * Stride = 9 floats = 36 bytes.
 */
object World3DGlMeshBuilder {
    const val FLOATS_PER_VERTEX = 9
    const val VERTEX_STRIDE_BYTES = FLOATS_PER_VERTEX * 4

    data class BuiltChunkMesh(
        val vertexBuffer: FloatBuffer,
        val vertexCount: Int
    )

    fun buildChunkMesh(
        chunk: WorldChunk3D,
        lodFilter: com.dragonking.android.core.world3d.RenderLodTier? = null
    ): BuiltChunkMesh {
        var boxCount = 0
        for (i in chunk.solids.indices) {
            if (lodFilter == null || chunk.solids[i].lodTier == lodFilter) boxCount++
        }
        var rampCount = 0
        for (i in chunk.ramps.indices) {
            if (lodFilter == null || chunk.ramps[i].lodTier == lodFilter) rampCount++
        }
        val totalVerts = (boxCount + rampCount) * 36
        if (totalVerts == 0) {
            val empty = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            return BuiltChunkMesh(empty, 0)
        }

        val floatArr = FloatArray(totalVerts * FLOATS_PER_VERTEX)
        var offset = 0

        for (i in chunk.solids.indices) {
            val b = chunk.solids[i]
            if (lodFilter == null || b.lodTier == lodFilter) {
                offset = appendBox(floatArr, offset, b)
            }
        }
        for (i in chunk.ramps.indices) {
            val rp = chunk.ramps[i]
            if (lodFilter == null || rp.lodTier == lodFilter) {
                offset = appendRamp(floatArr, offset, rp)
            }
        }

        val buf = ByteBuffer.allocateDirect(offset * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        buf.put(floatArr, 0, offset)
        buf.position(0)
        return BuiltChunkMesh(buf, offset / FLOATS_PER_VERTEX)
    }

    private fun appendBox(dst: FloatArray, startOffset: Int, b: SolidBox3D): Int {
        var idx = startOffset
        val col = b.material.colorHex
        val r = ((col ushr 16) and 0xFF) / 255f
        val g = ((col ushr 8) and 0xFF) / 255f
        val bl = (col and 0xFF) / 255f

        val x0 = b.minX; val y0 = b.minY; val z0 = b.minZ
        val x1 = b.maxX; val y1 = b.maxY; val z1 = b.maxZ

        // Organic deterministic shade variation per block id for natural grass/stone/foliage depth
        val hash = ((b.id * 2654435761L) ushr 24).toInt() and 0x1F
        val tint = 0.93f + (hash / 31f) * 0.13f
        val tr = (r * 1.08f * tint).coerceAtMost(1f)
        val tg = (g * 1.08f * tint).coerceAtMost(1f)
        val tb = (bl * 1.08f * tint).coerceAtMost(1f)

        val sr = (r * 0.90f * tint).coerceAtMost(1f)
        val sg = (g * 0.90f * tint).coerceAtMost(1f)
        val sb = (bl * 0.90f * tint).coerceAtMost(1f)

        val br = r * 0.65f
        val bg = g * 0.65f
        val bb = bl * 0.65f

        // +Y Top
        idx = emitQuad(dst, idx, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, tr, tg, tb)
        // Skip hidden underground bottom faces on deep valley/distant vista blocks to save GPU fill
        if (y0 > -15f) {
            // -Y Bottom
            idx = emitQuad(dst, idx, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f, br, bg, bb)
        }
        // +Z Front
        idx = emitQuad(dst, idx, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, sr, sg, sb)
        // -Z Back
        idx = emitQuad(dst, idx, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, sr, sg, sb)
        // +X Right
        idx = emitQuad(dst, idx, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, sr * 0.95f, sg * 0.95f, sb * 0.95f)
        // -X Left
        idx = emitQuad(dst, idx, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, sr * 0.95f, sg * 0.95f, sb * 0.95f)
        return idx
    }

    private fun appendRamp(dst: FloatArray, startOffset: Int, rp: Ramp3D): Int {
        var idx = startOffset
        val col = rp.material.colorHex
        val r = ((col ushr 16) and 0xFF) / 255f
        val g = ((col ushr 8) and 0xFF) / 255f
        val b = (col and 0xFF) / 255f

        val x0 = rp.minX; val x1 = rp.maxX
        val z0 = rp.minZ; val z1 = rp.maxZ
        val yb = rp.yBottom
        val y0 = rp.yAtMinZ
        val y1 = rp.yAtMaxZ

        // Compute slope normal
        val dz = (z1 - z0).coerceAtLeast(0.01f)
        val dy = y1 - y0
        val len = sqrt(dz * dz + dy * dy)
        val ny = dz / len
        val nz = -dy / len

        // Sloped top surface
        idx = emitQuad(dst, idx, x0, y1, z1, x1, y1, z1, x1, y0, z0, x0, y0, z0, 0f, ny, nz, r * 1.06f, g * 1.06f, b * 1.06f)
        // Bottom
        idx = emitQuad(dst, idx, x0, yb, z0, x1, yb, z0, x1, yb, z1, x0, yb, z1, 0f, -1f, 0f, r * 0.6f, g * 0.6f, b * 0.6f)
        // Front (+Z)
        idx = emitQuad(dst, idx, x0, yb, z1, x1, yb, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, r * 0.9f, g * 0.9f, b * 0.9f)
        // Back (-Z)
        idx = emitQuad(dst, idx, x1, yb, z0, x0, yb, z0, x0, y0, z0, x1, y0, z0, 0f, 0f, -1f, r * 0.9f, g * 0.9f, b * 0.9f)
        // +X Side
        idx = emitQuad(dst, idx, x1, yb, z1, x1, yb, z0, x1, y0, z0, x1, y1, z1, 1f, 0f, 0f, r * 0.85f, g * 0.85f, b * 0.85f)
        // -X Side
        idx = emitQuad(dst, idx, x0, yb, z0, x0, yb, z1, x0, y1, z1, x0, y0, z0, -1f, 0f, 0f, r * 0.85f, g * 0.85f, b * 0.85f)
        return idx
    }

    private fun emitQuad(
        dst: FloatArray,
        startIdx: Int,
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float,
        dx: Float, dy: Float, dz: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float
    ): Int {
        var i = startIdx
        i = putVert(dst, i, ax, ay, az, nx, ny, nz, r, g, b)
        i = putVert(dst, i, bx, by, bz, nx, ny, nz, r, g, b)
        i = putVert(dst, i, cx, cy, cz, nx, ny, nz, r, g, b)

        i = putVert(dst, i, ax, ay, az, nx, ny, nz, r, g, b)
        i = putVert(dst, i, cx, cy, cz, nx, ny, nz, r, g, b)
        i = putVert(dst, i, dx, dy, dz, nx, ny, nz, r, g, b)
        return i
    }

    private fun putVert(
        dst: FloatArray,
        idx: Int,
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float
    ): Int {
        dst[idx] = x
        dst[idx + 1] = y
        dst[idx + 2] = z
        dst[idx + 3] = nx
        dst[idx + 4] = ny
        dst[idx + 5] = nz
        dst[idx + 6] = r.coerceIn(0f, 1f)
        dst[idx + 7] = g.coerceIn(0f, 1f)
        dst[idx + 8] = b.coerceIn(0f, 1f)
        return idx + FLOATS_PER_VERTEX
    }
}
