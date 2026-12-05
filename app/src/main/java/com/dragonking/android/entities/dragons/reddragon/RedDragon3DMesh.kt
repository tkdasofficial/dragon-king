package com.dragonking.android.entities.dragons.reddragon

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin procedural 3D geometry and articulated skeletal transform hierarchy for [RedDragonModel].
 *
 * Generates native 3D primitives (24-vertex/36-index unit cubes with outward CCW normals,
 * a 24-segment contact shadow disc, and a 32-segment Tail Swipe orbital shockwave ring)
 * and evaluates the full hierarchical 4x4 bone transform stack with zero per-frame allocations.
 */
object RedDragon3DMesh {
    const val FLOATS_PER_VERTEX = 6 // px, py, pz, nx, ny, nz
    const val BYTES_PER_FLOAT = 4
    const val BYTES_PER_SHORT = 2
    const val VERTEX_STRIDE_BYTES = FLOATS_PER_VERTEX * BYTES_PER_FLOAT

    /**
     * In local [RedDragonBoneHierarchy] space at idle stance, hips sit at y = +5.0 and
     * foot/claw bottoms reach y = -4.75 relative to the hip pivot, so the lowest foot vertex
     * sits at +0.25 local units above root origin.
     */
    const val FOOT_BOTTOM_LOCAL_Y = 0.25f

    /** Computes root world Y so the dragon's standing feet rest flush on [groundY]. */
    fun computeRootWorldY(groundY: Float, scale: Float): Float =
        groundY - (FOOT_BOTTOM_LOCAL_Y * scale)

    /**
     * Unit cube centered at origin (-0.5..+0.5 on each axis), 24 vertices (4 per face),
     * ordered CCW for right-hand outward normals.
     */
    val UNIT_CUBE_VERTICES: FloatArray = floatArrayOf(
        // +X face (nx = +1, ny = 0, nz = 0)
        0.5f, 0.5f, 0.5f, 1f, 0f, 0f,
        0.5f, -0.5f, 0.5f, 1f, 0f, 0f,
        0.5f, -0.5f, -0.5f, 1f, 0f, 0f,
        0.5f, 0.5f, -0.5f, 1f, 0f, 0f,

        // -X face (nx = -1, ny = 0, nz = 0)
        -0.5f, 0.5f, -0.5f, -1f, 0f, 0f,
        -0.5f, -0.5f, -0.5f, -1f, 0f, 0f,
        -0.5f, -0.5f, 0.5f, -1f, 0f, 0f,
        -0.5f, 0.5f, 0.5f, -1f, 0f, 0f,

        // +Y face (nx = 0, ny = +1, nz = 0)
        -0.5f, 0.5f, -0.5f, 0f, 1f, 0f,
        -0.5f, 0.5f, 0.5f, 0f, 1f, 0f,
        0.5f, 0.5f, 0.5f, 0f, 1f, 0f,
        0.5f, 0.5f, -0.5f, 0f, 1f, 0f,

        // -Y face (nx = 0, ny = -1, nz = 0)
        -0.5f, -0.5f, 0.5f, 0f, -1f, 0f,
        -0.5f, -0.5f, -0.5f, 0f, -1f, 0f,
        0.5f, -0.5f, -0.5f, 0f, -1f, 0f,
        0.5f, -0.5f, 0.5f, 0f, -1f, 0f,

        // +Z face (nx = 0, ny = 0, nz = +1)
        -0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
        -0.5f, -0.5f, 0.5f, 0f, 0f, 1f,
        0.5f, -0.5f, 0.5f, 0f, 0f, 1f,
        0.5f, 0.5f, 0.5f, 0f, 0f, 1f,

        // -Z face (nx = 0, ny = 0, nz = -1)
        0.5f, 0.5f, -0.5f, 0f, 0f, -1f,
        0.5f, -0.5f, -0.5f, 0f, 0f, -1f,
        -0.5f, -0.5f, -0.5f, 0f, 0f, -1f,
        -0.5f, 0.5f, -0.5f, 0f, 0f, -1f
    )

    val UNIT_CUBE_INDICES: ShortArray = shortArrayOf(
        0, 1, 2, 0, 2, 3,
        4, 5, 6, 4, 6, 7,
        8, 9, 10, 8, 10, 11,
        12, 13, 14, 12, 14, 15,
        16, 17, 18, 16, 18, 19,
        20, 21, 22, 20, 22, 23
    )

    const val UNIT_CUBE_VERTEX_COUNT = 24
    const val UNIT_CUBE_INDEX_COUNT = 36

    // Procedural XZ ground contact shadow disc (24 radial segments, unit radius = 1)
    private const val DISC_SEGMENTS = 24
    val DISC_VERTICES: FloatArray = FloatArray((DISC_SEGMENTS + 2) * FLOATS_PER_VERTEX).apply {
        // Center vertex at (0, 0, 0), normal +Y
        this[0] = 0f; this[1] = 0f; this[2] = 0f
        this[3] = 0f; this[4] = 1f; this[5] = 0f
        for (i in 0..DISC_SEGMENTS) {
            val angle = (i.toFloat() / DISC_SEGMENTS.toFloat()) * (2f * PI.toFloat())
            val off = (i + 1) * FLOATS_PER_VERTEX
            this[off] = cos(angle)
            this[off + 1] = 0f
            this[off + 2] = -sin(angle) // CCW when viewed from +Y
            this[off + 3] = 0f
            this[off + 4] = 1f
            this[off + 5] = 0f
        }
    }
    val DISC_INDICES: ShortArray = ShortArray(DISC_SEGMENTS * 3).apply {
        for (i in 0 until DISC_SEGMENTS) {
            val o = i * 3
            this[o] = 0
            this[o + 1] = (i + 1).toShort()
            this[o + 2] = (i + 2).toShort()
        }
    }

    // Procedural XZ 3D Tail Swipe shockwave ring (32 segments, outer radius = 1.0, inner radius = 0.78)
    private const val RING_SEGMENTS = 32
    val RING_VERTICES: FloatArray = FloatArray((RING_SEGMENTS + 1) * 2 * FLOATS_PER_VERTEX).apply {
        val innerR = 0.78f
        val outerR = 1.0f
        for (i in 0..RING_SEGMENTS) {
            val angle = (i.toFloat() / RING_SEGMENTS.toFloat()) * (2f * PI.toFloat())
            val c = cos(angle)
            val s = -sin(angle)
            val oIn = i * 2 * FLOATS_PER_VERTEX
            this[oIn] = c * innerR; this[oIn + 1] = 0f; this[oIn + 2] = s * innerR
            this[oIn + 3] = 0f; this[oIn + 4] = 1f; this[oIn + 5] = 0f

            val oOut = (i * 2 + 1) * FLOATS_PER_VERTEX
            this[oOut] = c * outerR; this[oOut + 1] = 0f; this[oOut + 2] = s * outerR
            this[oOut + 3] = 0f; this[oOut + 4] = 1f; this[oOut + 5] = 0f
        }
    }
    val RING_INDICES: ShortArray = ShortArray(RING_SEGMENTS * 6).apply {
        for (i in 0 until RING_SEGMENTS) {
            val v0 = (i * 2).toShort()
            val v1 = (i * 2 + 1).toShort()
            val v2 = ((i + 1) * 2).toShort()
            val v3 = ((i + 1) * 2 + 1).toShort()
            val o = i * 6
            this[o] = v0; this[o + 1] = v1; this[o + 2] = v3
            this[o + 3] = v0; this[o + 4] = v3; this[o + 5] = v2
        }
    }

    fun createUnitCubeVertexBuffer(): FloatBuffer =
        ByteBuffer.allocateDirect(UNIT_CUBE_VERTICES.size * BYTES_PER_FLOAT)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(UNIT_CUBE_VERTICES)
                position(0)
            }

    fun createUnitCubeIndexBuffer(): ShortBuffer =
        ByteBuffer.allocateDirect(UNIT_CUBE_INDICES.size * BYTES_PER_SHORT)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply {
                put(UNIT_CUBE_INDICES)
                position(0)
            }

    fun createDiscVertexBuffer(): FloatBuffer =
        ByteBuffer.allocateDirect(DISC_VERTICES.size * BYTES_PER_FLOAT)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(DISC_VERTICES)
                position(0)
            }

    fun createDiscIndexBuffer(): ShortBuffer =
        ByteBuffer.allocateDirect(DISC_INDICES.size * BYTES_PER_SHORT)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply {
                put(DISC_INDICES)
                position(0)
            }

    fun createRingVertexBuffer(): FloatBuffer =
        ByteBuffer.allocateDirect(RING_VERTICES.size * BYTES_PER_FLOAT)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(RING_VERTICES)
                position(0)
            }

    fun createRingIndexBuffer(): ShortBuffer =
        ByteBuffer.allocateDirect(RING_INDICES.size * BYTES_PER_SHORT)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply {
                put(RING_INDICES)
                position(0)
            }

    /** Total voxel primitives forming the Red Dragon body rig. */
    val RIG_BOX_COUNT: Int =
        RedDragonRigData.legBoxes.size * 2 +
            RedDragonRigData.armBoxes.size * 2 +
            RedDragonRigData.torsoBoxes.size +
            RedDragonRigData.wingLeftBoxes.size +
            RedDragonRigData.wingRightBoxes.size +
            RedDragonRigData.tailSegmentBoxes.sumOf { it.size } +
            RedDragonRigData.tailTipBoxes.size +
            RedDragonRigData.headBoxes.size +
            RedDragonRigData.jawBoxes.size
}

/**
 * Snapshot of [RedDragonModel] skeletal parameters & active 3D fire cubes.
 * Preallocated to avoid GC allocations in frame updates and OpenGL render passes.
 */
class RedDragonPoseSnapshot {
    var legLRotX: Float = 0f
    var legRRotX: Float = 0f
    var armLRotX: Float = 0f
    var armRRotX: Float = 0f
    var bodyPosY: Float = 0f
    var bodyRotZ: Float = 0f
    val tailRotY = FloatArray(4)
    var tailOrbitYaw: Float = 0f
    var tailPitchX: Float = 0f
    val wingRotZ = floatArrayOf(-0.35f, 0.35f)
    var headRotX: Float = 0f
    var jawRotX: Float = 0f
    var jaw: Float = 0f
    val fireCubes = Array(RedDragonConstants.MAX_PARTICLES) { RedDragonFireCube() }

    fun copyFrom(model: RedDragonModel) {
        legLRotX = model.legLRotX
        legRRotX = model.legRRotX
        armLRotX = model.armLRotX
        armRRotX = model.armRRotX
        bodyPosY = model.bodyPosY
        bodyRotZ = model.bodyRotZ
        for (i in 0 until 4) tailRotY[i] = model.tailRotY[i]
        tailOrbitYaw = model.tailOrbitYaw
        tailPitchX = model.tailPitchX
        wingRotZ[0] = model.wingRotZ[0]
        wingRotZ[1] = model.wingRotZ[1]
        headRotX = model.headRotX
        jawRotX = model.jawRotX
        jaw = model.jaw
        for (i in fireCubes.indices) {
            val src = model.fireCubes[i]
            val dst = fireCubes[i]
            dst.active = src.active
            if (src.active) {
                dst.x = src.x
                dst.y = src.y
                dst.z = src.z
                dst.vx = src.vx
                dst.vy = src.vy
                dst.vz = src.vz
                dst.life = src.life
                dst.maxLife = src.maxLife
                dst.size = src.size
                dst.big = src.big
                dst.color = src.color
            }
        }
    }
}

/**
 * Evaluates the exact column-major 4x4 bone hierarchy of [RedDragonModel] in pure Kotlin
 * so both the OpenGL ES 2.0 renderer and headless JVM unit tests share identical kinematics.
 */
class RedDragonBoneHierarchy {
    val matRoot = FloatArray(16)
    val matLegL = FloatArray(16)
    val matLegR = FloatArray(16)
    val matBody = FloatArray(16)
    val matWingL = FloatArray(16)
    val matWingR = FloatArray(16)
    val matArmL = FloatArray(16)
    val matArmR = FloatArray(16)
    val matTailWaist = FloatArray(16)
    val matTail = Array(4) { FloatArray(16) }
    val matTailTip = FloatArray(16)
    val matHead = FloatArray(16)
    val matJaw = FloatArray(16)
    val matBox = FloatArray(16)

    fun evaluate(pose: RedDragonPoseSnapshot, rootTransform: FloatArray? = null) {
        if (rootTransform != null) {
            rootTransform.copyInto(matRoot)
        } else {
            setIdentity(matRoot)
        }

        // Legs (pivoted at hip joints (-1.9, 5, 0) and (+1.9, 5, 0))
        matRoot.copyInto(matLegL)
        translate(matLegL, -1.9f, 5f, 0f)
        rotateX(matLegL, pose.legLRotX)

        matRoot.copyInto(matLegR)
        translate(matLegR, 1.9f, 5f, 0f)
        rotateX(matLegR, pose.legRRotX)

        // Torso / Body
        matRoot.copyInto(matBody)
        translate(matBody, 0f, pose.bodyPosY, 0f)
        rotateZ(matBody, pose.bodyRotZ)

        // Wings anchored to dorsal shoulders of body
        matBody.copyInto(matWingL)
        translate(matWingL, -2.8f, 10.6f, -2f)
        rotateY(matWingL, -1.25f)
        rotateZ(matWingL, pose.wingRotZ[0])

        matBody.copyInto(matWingR)
        translate(matWingR, 2.8f, 10.6f, -2f)
        rotateY(matWingR, 1.25f)
        rotateZ(matWingR, pose.wingRotZ[1])

        // Forearms anchored to chest shoulders of body
        matBody.copyInto(matArmL)
        translate(matArmL, -3.6f, 9.3f, 1.8f)
        rotateX(matArmL, pose.armLRotX)

        matBody.copyInto(matArmR)
        translate(matArmR, 3.6f, 9.3f, 1.8f)
        rotateX(matArmR, pose.armRRotX)

        // 4-segment articulated tail chain + gold spade tip anchored at spine waist (0, 6.8, 0)
        matBody.copyInto(matTailWaist)
        translate(matTailWaist, 0f, 6.8f, 0f)
        rotateY(matTailWaist, pose.tailOrbitYaw)
        rotateX(matTailWaist, pose.tailPitchX)

        matTailWaist.copyInto(matTail[0])
        translate(matTail[0], 0f, 0f, -3.4f)
        for (i in 0 until 4) {
            if (i > 0) {
                matTail[i - 1].copyInto(matTail[i])
                val yOff = -0.25f + (if (i == 1) -0.4f else 0.1f)
                translate(matTail[i], 0f, yOff, -2f)
            }
            rotateY(matTail[i], pose.tailRotY[i])
        }

        matTail[3].copyInto(matTailTip)
        translate(matTailTip, 0f, -0.15f, -2f)

        // Head & articulated jaw anchored to neck of body
        matBody.copyInto(matHead)
        translate(matHead, 0f, 11.6f, 1.6f)
        rotateX(matHead, pose.headRotX)

        matHead.copyInto(matJaw)
        translate(matJaw, 0f, 0.7f, 1.4f)
        rotateX(matJaw, pose.jawRotX)
    }

    fun evaluate(model: RedDragonModel, rootTransform: FloatArray? = null) {
        if (rootTransform != null) {
            rootTransform.copyInto(matRoot)
        } else {
            setIdentity(matRoot)
        }

        matRoot.copyInto(matLegL)
        translate(matLegL, -1.9f, 5f, 0f)
        rotateX(matLegL, model.legLRotX)

        matRoot.copyInto(matLegR)
        translate(matLegR, 1.9f, 5f, 0f)
        rotateX(matLegR, model.legRRotX)

        matRoot.copyInto(matBody)
        translate(matBody, 0f, model.bodyPosY, 0f)
        rotateZ(matBody, model.bodyRotZ)

        matBody.copyInto(matWingL)
        translate(matWingL, -2.8f, 10.6f, -2f)
        rotateY(matWingL, -1.25f)
        rotateZ(matWingL, model.wingRotZ[0])

        matBody.copyInto(matWingR)
        translate(matWingR, 2.8f, 10.6f, -2f)
        rotateY(matWingR, 1.25f)
        rotateZ(matWingR, model.wingRotZ[1])

        matBody.copyInto(matArmL)
        translate(matArmL, -3.6f, 9.3f, 1.8f)
        rotateX(matArmL, model.armLRotX)

        matBody.copyInto(matArmR)
        translate(matArmR, 3.6f, 9.3f, 1.8f)
        rotateX(matArmR, model.armRRotX)

        matBody.copyInto(matTailWaist)
        translate(matTailWaist, 0f, 6.8f, 0f)
        rotateY(matTailWaist, model.tailOrbitYaw)
        rotateX(matTailWaist, model.tailPitchX)

        matTailWaist.copyInto(matTail[0])
        translate(matTail[0], 0f, 0f, -3.4f)
        for (i in 0 until 4) {
            if (i > 0) {
                matTail[i - 1].copyInto(matTail[i])
                val yOff = -0.25f + (if (i == 1) -0.4f else 0.1f)
                translate(matTail[i], 0f, yOff, -2f)
            }
            rotateY(matTail[i], model.tailRotY[i])
        }

        matTail[3].copyInto(matTailTip)
        translate(matTailTip, 0f, -0.15f, -2f)

        matBody.copyInto(matHead)
        translate(matHead, 0f, 11.6f, 1.6f)
        rotateX(matHead, model.headRotX)

        matHead.copyInto(matJaw)
        translate(matJaw, 0f, 0.7f, 1.4f)
        rotateX(matJaw, model.jawRotX)
    }

    fun buildBoxModelMatrix(parentMat: FloatArray, box: VoxelBox, outMat: FloatArray = matBox) {
        parentMat.copyInto(outMat)
        translate(outMat, box.px, box.py, box.pz)
        scale(outMat, box.sx, box.sy, box.sz)
    }

    companion object {
        fun setIdentity(m: FloatArray) {
            m.fill(0f)
            m[0] = 1f
            m[5] = 1f
            m[10] = 1f
            m[15] = 1f
        }

        fun translate(m: FloatArray, x: Float, y: Float, z: Float) {
            m[12] += m[0] * x + m[4] * y + m[8] * z
            m[13] += m[1] * x + m[5] * y + m[9] * z
            m[14] += m[2] * x + m[6] * y + m[10] * z
        }

        fun scale(m: FloatArray, x: Float, y: Float, z: Float) {
            m[0] *= x; m[1] *= x; m[2] *= x
            m[4] *= y; m[5] *= y; m[6] *= y
            m[8] *= z; m[9] *= z; m[10] *= z
        }

        fun rotateX(m: FloatArray, rad: Float) {
            if (rad == 0f) return
            val c = cos(rad)
            val s = sin(rad)
            val m4 = m[4]; val m5 = m[5]; val m6 = m[6]
            val m8 = m[8]; val m9 = m[9]; val m10 = m[10]
            m[4] = m4 * c + m8 * s
            m[5] = m5 * c + m9 * s
            m[6] = m6 * c + m10 * s
            m[8] = m8 * c - m4 * s
            m[9] = m9 * c - m5 * s
            m[10] = m10 * c - m6 * s
        }

        fun rotateY(m: FloatArray, rad: Float) {
            if (rad == 0f) return
            val c = cos(rad)
            val s = sin(rad)
            val m0 = m[0]; val m1 = m[1]; val m2 = m[2]
            val m8 = m[8]; val m9 = m[9]; val m10 = m[10]
            m[0] = m0 * c - m8 * s
            m[1] = m1 * c - m9 * s
            m[2] = m2 * c - m10 * s
            m[8] = m0 * s + m8 * c
            m[9] = m1 * s + m9 * c
            m[10] = m2 * s + m10 * c
        }

        fun rotateZ(m: FloatArray, rad: Float) {
            if (rad == 0f) return
            val c = cos(rad)
            val s = sin(rad)
            val m0 = m[0]; val m1 = m[1]; val m2 = m[2]
            val m4 = m[4]; val m5 = m[5]; val m6 = m[6]
            m[0] = m0 * c + m4 * s
            m[1] = m1 * c + m5 * s
            m[2] = m2 * c + m6 * s
            m[4] = m4 * c - m0 * s
            m[5] = m5 * c - m1 * s
            m[6] = m6 * c - m2 * s
        }

        /**
         * Computes the cofactor-transpose upper-left 3x3 normal matrix from a 4x4 model matrix,
         * preserving exact outward surface normals under arbitrary non-uniform scaling & mirror reflections.
         */
        fun computeNormalMatrix3x3(model4x4: FloatArray, out3x3: FloatArray) {
            val a00 = model4x4[0]; val a01 = model4x4[4]; val a02 = model4x4[8]
            val a10 = model4x4[1]; val a11 = model4x4[5]; val a12 = model4x4[9]
            val a20 = model4x4[2]; val a21 = model4x4[6]; val a22 = model4x4[10]

            val c00 = a11 * a22 - a12 * a21
            val c01 = -(a10 * a22 - a12 * a20)
            val c02 = a10 * a21 - a11 * a20

            val c10 = -(a01 * a22 - a02 * a21)
            val c11 = a00 * a22 - a02 * a20
            val c12 = -(a00 * a21 - a01 * a20)

            val c20 = a01 * a12 - a02 * a11
            val c21 = -(a00 * a12 - a02 * a10)
            val c22 = a00 * a11 - a01 * a10

            // Invert sign if determinant < 0 (e.g. mirrored floor reflection) so outward normals stay outward
            val det = a00 * c00 + a01 * c01 + a02 * c02
            val invScale = if (det < 0f) -1f else 1f

            // Store column-major for GLSL mat3
            out3x3[0] = c00 * invScale; out3x3[1] = c10 * invScale; out3x3[2] = c20 * invScale
            out3x3[3] = c01 * invScale; out3x3[4] = c11 * invScale; out3x3[5] = c21 * invScale
            out3x3[6] = c02 * invScale; out3x3[7] = c12 * invScale; out3x3[8] = c22 * invScale
        }

        fun originDistance(matA: FloatArray, matB: FloatArray): Float {
            val dx = matA[12] - matB[12]
            val dy = matA[13] - matB[13]
            val dz = matA[14] - matB[14]
            return sqrt(dx * dx + dy * dy + dz * dz)
        }
    }
}
