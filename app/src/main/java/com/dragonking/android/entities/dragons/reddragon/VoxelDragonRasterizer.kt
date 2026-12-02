package com.dragonking.android.entities.dragons.reddragon

import com.dragonking.android.graphics.PixelPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Zero-allocation orthographic 3D-to-pixel-art voxel rasterizer for [RedDragonModel].
 * Renders the articulated 3D bone hierarchy (`legL`, `legR`, `body`, `wingL`, `wingR`,
 * `armL`, `armR`, 4-segment `tail`, `head`, `jaw`) into a crisp pixel buffer with Z-buffering,
 * flat-shaded dual directional lights (matching `DragonScene.tsx`), emissive eyes,
 * and a 1px dark silhouette outline matching the 16-bit pixel-art world.
 */
class VoxelDragonRasterizer {
    companion object {
        const val SCRATCH_W = 48
        const val SCRATCH_H = 38
        private const val ANCHOR_X = 24f
        private const val ANCHOR_Y = 33f
        private const val VOXEL_TO_PX = 1.24f // 18.2 voxels * 1.24 ≈ 22.6px height

        const val HI_W = 192
        const val HI_H = 152
        private const val HI_ANCHOR_X = 96f
        private const val HI_ANCHOR_Y = 132f
        private const val HI_VOXEL_TO_PX = 1.24f * 4f

        const val ULTRA_W = 768
        const val ULTRA_H = 608
        private const val ULTRA_ANCHOR_X = 384f
        private const val ULTRA_ANCHOR_Y = 528f
        private const val ULTRA_VOXEL_TO_PX = 1.24f * 16f

        // Perspective projection parameters matching ~42° FOV demo camera
        private const val PERSP_CAMERA_DIST = 44f
        private const val PERSP_CENTER_Y = 7.5f

        // Strict depth epsilon prevents coplanar z-fighting flicker during rotation & wing flap
        private const val Z_EPS = 1e-4f

        // Heroic 3/4 side-view camera angles for gameplay, and true front-3/4 hero stance for Lobby
        private const val VIEW_YAW_OFFSET = 0.34f
        private const val VIEW_PITCH = 0.14f
        const val HERO_YAW = 0.44f
        private const val HERO_PITCH = 0.20f

        private val CORNER_X = floatArrayOf(-0.5f, 0.5f, 0.5f, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f)
        private val CORNER_Y = floatArrayOf(-0.5f, -0.5f, 0.5f, 0.5f, -0.5f, -0.5f, 0.5f, 0.5f)
        private val CORNER_Z = floatArrayOf(0.5f, 0.5f, 0.5f, 0.5f, -0.5f, -0.5f, -0.5f, -0.5f)

        // 6 faces in CCW order matching right-hand rule: cross(v1 - v0, v2 - v0) == outward normal
        private val FACE_INDICES = arrayOf(
            intArrayOf(2, 1, 5, 6), // +X
            intArrayOf(7, 4, 0, 3), // -X
            intArrayOf(7, 3, 2, 6), // +Y
            intArrayOf(0, 4, 5, 1), // -Y
            intArrayOf(3, 0, 1, 2), // +Z
            intArrayOf(6, 5, 4, 7)  // -Z
        )
        private val FACE_NX = floatArrayOf(1f, -1f, 0f, 0f, 0f, 0f)
        private val FACE_NY = floatArrayOf(0f, 0f, 1f, -1f, 0f, 0f)
        private val FACE_NZ = floatArrayOf(0f, 0f, 0f, 0f, 1f, -1f)

        // Normalized directional lights mirroring RedDragon demo:
        // Key light (5, 8, 4) warm #ffe2c2; Rim light (-5, 3, -4) cool #7aa0ff
        private const val K_LEN = 10.246951f // sqrt(25+64+16)
        private const val K_LX = 5f / K_LEN
        private const val K_LY = 8f / K_LEN
        private const val K_LZ = 4f / K_LEN

        private const val R_LEN = 7.071068f // sqrt(25+9+16)
        private const val R_LX = -5f / R_LEN
        private const val R_LY = 3f / R_LEN
        private const val R_LZ = -4f / R_LEN
    }

    private val scratchPixels = IntArray(SCRATCH_W * SCRATCH_H)
    private val zBuffer = FloatArray(SCRATCH_W * SCRATCH_H)
    private val occupiedMask = BooleanArray(SCRATCH_W * SCRATCH_H)

    private var hiPixels: IntArray? = null
    private var hiZBuffer: FloatArray? = null
    private var hiOccupiedMask: BooleanArray? = null

    private var ultraPixels: IntArray? = null
    private var ultraZBuffer: FloatArray? = null
    private var ultraOccupiedMask: BooleanArray? = null

    private val tierInitialized = BooleanArray(3)
    private val prevDirtyMinX = IntArray(3)
    private val prevDirtyMaxX = IntArray(3) { -1 }
    private val prevDirtyMinY = IntArray(3)
    private val prevDirtyMaxY = IntArray(3) { -1 }
    private val lastPoseKeys = LongArray(3) { Long.MIN_VALUE }
    private val cacheVersions = LongArray(3)

    private var curMinX = Int.MAX_VALUE
    private var curMaxX = Int.MIN_VALUE
    private var curMinY = Int.MAX_VALUE
    private var curMaxY = Int.MIN_VALUE

    // Active target references for zero-allocation shared rasterizer methods
    private var activeTier = 0
    private var activePixels = scratchPixels
    private var activeZ = zBuffer
    private var activeMask = occupiedMask
    private var activeW = SCRATCH_W
    private var activeH = SCRATCH_H
    private var activeAnchorX = ANCHOR_X
    private var activeAnchorY = ANCHOR_Y
    private var activeScale = VOXEL_TO_PX
    private var activePerspective = false

    // Preallocated matrix stack (no allocations per frame)
    private val matRoot = FloatArray(16)
    private val matLegL = FloatArray(16)
    private val matLegR = FloatArray(16)
    private val matBody = FloatArray(16)
    private val matWingL = FloatArray(16)
    private val matWingR = FloatArray(16)
    private val matArmL = FloatArray(16)
    private val matArmR = FloatArray(16)
    private val matTail = Array(4) { FloatArray(16) }
    private val matTailTip = FloatArray(16)
    private val matHead = FloatArray(16)
    private val matJaw = FloatArray(16)
    private val matBox = FloatArray(16)

    // Projected corner scratch arrays
    private val cornerSx = FloatArray(8)
    private val cornerSy = FloatArray(8)
    private val cornerSz = FloatArray(8)

    fun renderDragon(
        model: RedDragonModel,
        facingRight: Boolean,
        hitboxScreenX: Int,
        hitboxScreenY: Int,
        hitboxWidth: Int,
        hitboxHeight: Int,
        destBuffer: IntArray,
        destWidth: Int,
        destHeight: Int
    ) {
        rasterizeToScratch(model, facingRight)

        // Align dragon feet (ANCHOR_Y) with hitbox bottom, centered horizontally around hitbox
        val drawX = hitboxScreenX + hitboxWidth / 2 - ANCHOR_X.roundToInt()
        val drawY = hitboxScreenY + hitboxHeight - ANCHOR_Y.roundToInt()

        val startY = max(0, -drawY)
        val endY = min(SCRATCH_H, destHeight - drawY)
        val startX = max(0, -drawX)
        val endX = min(SCRATCH_W, destWidth - drawX)
        if (startX >= endX || startY >= endY) return

        for (sy in startY until endY) {
            val dstRow = (drawY + sy) * destWidth + drawX
            val srcRow = sy * SCRATCH_W
            for (sx in startX until endX) {
                val col = scratchPixels[srcRow + sx]
                if (col != 0) {
                    destBuffer[dstRow + sx] = col
                }
            }
        }
    }

    fun cacheVersion(tier: Int): Long = cacheVersions[tier.coerceIn(0, 2)]

    fun clearCaches() {
        hiPixels = null
        hiZBuffer = null
        hiOccupiedMask = null
        ultraPixels = null
        ultraZBuffer = null
        ultraOccupiedMask = null
        tierInitialized[1] = false
        tierInitialized[2] = false
        for (i in 0 until 3) {
            lastPoseKeys[i] = Long.MIN_VALUE
            cacheVersions[i]++
        }
        prevDirtyMinX[1] = 0; prevDirtyMaxX[1] = -1; prevDirtyMinY[1] = 0; prevDirtyMaxY[1] = -1
        prevDirtyMinX[2] = 0; prevDirtyMaxX[2] = -1; prevDirtyMinY[2] = 0; prevDirtyMaxY[2] = -1
    }

    fun rasterizeToScratch(model: RedDragonModel, facingRight: Boolean): IntArray {
        activeTier = 0
        activePixels = scratchPixels
        activeZ = zBuffer
        activeMask = occupiedMask
        activeW = SCRATCH_W
        activeH = SCRATCH_H
        activeAnchorX = ANCHOR_X
        activeAnchorY = ANCHOR_Y
        activeScale = VOXEL_TO_PX
        activePerspective = false
        rasterizeActive(model, facingRight, outlineRadius = 1, heroThreeQuarter = false)
        return scratchPixels
    }

    fun rasterizeHighRes(
        model: RedDragonModel,
        facingRight: Boolean,
        heroThreeQuarter: Boolean = false,
        customYawRad: Float? = null
    ): IntArray {
        val pixels = hiPixels ?: IntArray(HI_W * HI_H).also {
            hiPixels = it
            hiZBuffer = FloatArray(HI_W * HI_H) { Float.NEGATIVE_INFINITY }
            hiOccupiedMask = BooleanArray(HI_W * HI_H)
            tierInitialized[1] = true
        }
        activeTier = 1
        activePixels = pixels
        activeZ = hiZBuffer!!
        activeMask = hiOccupiedMask!!
        activeW = HI_W
        activeH = HI_H
        activeAnchorX = HI_ANCHOR_X
        activeAnchorY = HI_ANCHOR_Y
        activeScale = HI_VOXEL_TO_PX
        activePerspective = false
        rasterizeActive(
            model = model,
            facingRight = facingRight,
            outlineRadius = 1,
            heroThreeQuarter = heroThreeQuarter,
            customYawRad = customYawRad
        )
        return pixels
    }

    fun rasterizeUltraRes(
        model: RedDragonModel,
        facingRight: Boolean,
        heroThreeQuarter: Boolean = false,
        customYawRad: Float? = null
    ): IntArray {
        val pixels = ultraPixels ?: IntArray(ULTRA_W * ULTRA_H).also {
            ultraPixels = it
            ultraZBuffer = FloatArray(ULTRA_W * ULTRA_H) { Float.NEGATIVE_INFINITY }
            ultraOccupiedMask = BooleanArray(ULTRA_W * ULTRA_H)
            tierInitialized[2] = true
        }
        activeTier = 2
        activePixels = pixels
        activeZ = ultraZBuffer!!
        activeMask = ultraOccupiedMask!!
        activeW = ULTRA_W
        activeH = ULTRA_H
        activeAnchorX = ULTRA_ANCHOR_X
        activeAnchorY = ULTRA_ANCHOR_Y
        activeScale = ULTRA_VOXEL_TO_PX
        activePerspective = true
        rasterizeActive(
            model = model,
            facingRight = facingRight,
            outlineRadius = 1,
            heroThreeQuarter = heroThreeQuarter,
            customYawRad = customYawRad,
            softAntiAliasedOutline = true
        )
        return pixels
    }

    private fun computePoseKey(
        model: RedDragonModel,
        yaw: Float,
        pitch: Float,
        softAntiAliasedOutline: Boolean,
        outlineRadius: Int
    ): Long {
        var h = 1125899906842597L
        fun mix(v: Int) { h = h * 1099511628211L + v.toLong() }
        fun mixQ(f: Float) { mix((f * 1000f).roundToInt()) }
        mixQ(yaw)
        mixQ(pitch)
        mix(if (activePerspective) 1 else 0)
        mix(if (softAntiAliasedOutline) 1 else 0)
        mix(outlineRadius)
        mixQ(model.legLRotX)
        mixQ(model.legRRotX)
        mixQ(model.armLRotX)
        mixQ(model.armRRotX)
        mixQ(model.bodyPosY)
        mixQ(model.bodyRotZ)
        mixQ(model.headRotX)
        mixQ(model.jawRotX)
        for (i in 0 until 4) mixQ(model.tailRotY[i])
        mixQ(model.tailOrbitYaw)
        mixQ(model.tailPitchX)
        mixQ(model.wingRotZ[0])
        mixQ(model.wingRotZ[1])
        return h
    }

    private fun rasterizeActive(
        model: RedDragonModel,
        facingRight: Boolean,
        outlineRadius: Int,
        heroThreeQuarter: Boolean,
        customYawRad: Float? = null,
        softAntiAliasedOutline: Boolean = false
    ) {
        val yaw = customYawRad ?: if (heroThreeQuarter) {
            if (facingRight) HERO_YAW else -HERO_YAW
        } else if (facingRight) {
            (PI.toFloat() * 0.5f) - VIEW_YAW_OFFSET
        } else {
            -(PI.toFloat() * 0.5f) + VIEW_YAW_OFFSET
        }
        val pitch = if (heroThreeQuarter) HERO_PITCH else VIEW_PITCH

        val poseKey = computePoseKey(model, yaw, pitch, softAntiAliasedOutline, outlineRadius)
        if (tierInitialized[activeTier] && lastPoseKeys[activeTier] == poseKey) {
            return
        }

        if (!tierInitialized[activeTier]) {
            activePixels.fill(0)
            activeZ.fill(Float.NEGATIVE_INFINITY)
            activeMask.fill(false)
            tierInitialized[activeTier] = true
        } else {
            val prevMinX = prevDirtyMinX[activeTier]
            val prevMaxX = prevDirtyMaxX[activeTier]
            val prevMinY = prevDirtyMinY[activeTier]
            val prevMaxY = prevDirtyMaxY[activeTier]
            if (prevMaxX >= prevMinX && prevMaxY >= prevMinY) {
                val cMinX = prevMinX.coerceIn(0, activeW - 1)
                val cMaxX = (prevMaxX + 1).coerceIn(cMinX, activeW)
                val cMinY = prevMinY.coerceIn(0, activeH - 1)
                val cMaxY = prevMaxY.coerceIn(cMinY, activeH - 1)
                for (y in cMinY..cMaxY) {
                    val row = y * activeW
                    activePixels.fill(0, row + cMinX, row + cMaxX)
                    activeZ.fill(Float.NEGATIVE_INFINITY, row + cMinX, row + cMaxX)
                    activeMask.fill(false, row + cMinX, row + cMaxX)
                }
            }
        }

        curMinX = Int.MAX_VALUE
        curMaxX = Int.MIN_VALUE
        curMinY = Int.MAX_VALUE
        curMaxY = Int.MIN_VALUE

        // Root camera/model transform (raw voxel units -> camera space)
        setIdentity(matRoot)
        rotateX(matRoot, pitch)
        rotateY(matRoot, yaw)

        // Legs
        copyMat(matRoot, matLegL)
        translate(matLegL, -1.9f, 5f, 0f)
        rotateX(matLegL, model.legLRotX)
        drawBoxes(RedDragonRigData.legBoxes, matLegL)

        copyMat(matRoot, matLegR)
        translate(matLegR, 1.9f, 5f, 0f)
        rotateX(matLegR, model.legRRotX)
        drawBoxes(RedDragonRigData.legBoxes, matLegR)

        // Body
        copyMat(matRoot, matBody)
        translate(matBody, 0f, model.bodyPosY, 0f)
        rotateZ(matBody, model.bodyRotZ)
        drawBoxes(RedDragonRigData.torsoBoxes, matBody)

        // Wings
        copyMat(matBody, matWingL)
        translate(matWingL, -2.8f, 10.6f, -2f)
        rotateY(matWingL, -1.25f)
        rotateZ(matWingL, model.wingRotZ[0])
        drawBoxes(RedDragonRigData.wingLeftBoxes, matWingL)

        copyMat(matBody, matWingR)
        translate(matWingR, 2.8f, 10.6f, -2f)
        rotateY(matWingR, 1.25f)
        rotateZ(matWingR, model.wingRotZ[1])
        drawBoxes(RedDragonRigData.wingRightBoxes, matWingR)

        // Arms
        copyMat(matBody, matArmL)
        translate(matArmL, -3.6f, 9.3f, 1.8f)
        rotateX(matArmL, model.armLRotX)
        drawBoxes(RedDragonRigData.armBoxes, matArmL)

        copyMat(matBody, matArmR)
        translate(matArmR, 3.6f, 9.3f, 1.8f)
        rotateX(matArmR, model.armRRotX)
        drawBoxes(RedDragonRigData.armBoxes, matArmR)

        // 4-segment articulated tail chain + gold spade tip (360° orbit around spine waist)
        copyMat(matBody, matTail[0])
        translate(matTail[0], 0f, 6.8f, 0f)
        rotateY(matTail[0], model.tailOrbitYaw)
        rotateX(matTail[0], model.tailPitchX)
        translate(matTail[0], 0f, 0f, -3.4f)
        for (i in 0 until 4) {
            if (i > 0) {
                copyMat(matTail[i - 1], matTail[i])
                val yOff = -0.25f + (if (i == 1) -0.4f else 0.1f)
                translate(matTail[i], 0f, yOff, -2f)
            }
            rotateY(matTail[i], model.tailRotY[i])
            drawBoxes(RedDragonRigData.tailSegmentBoxes[i], matTail[i])
        }
        copyMat(matTail[3], matTailTip)
        translate(matTailTip, 0f, -0.15f, -2f)
        drawBoxes(RedDragonRigData.tailTipBoxes, matTailTip)

        // Head & articulated jaw
        copyMat(matBody, matHead)
        translate(matHead, 0f, 11.6f, 1.6f)
        rotateX(matHead, model.headRotX)
        drawBoxes(RedDragonRigData.headBoxes, matHead)

        copyMat(matHead, matJaw)
        translate(matJaw, 0f, 0.7f, 1.4f)
        rotateX(matJaw, model.jawRotX)
        drawBoxes(RedDragonRigData.jawBoxes, matJaw)

        val margin = if (softAntiAliasedOutline) 1 else outlineRadius.coerceAtLeast(1)
        if (curMaxX < curMinX || curMaxY < curMinY) {
            prevDirtyMinX[activeTier] = 0
            prevDirtyMaxX[activeTier] = -1
            prevDirtyMinY[activeTier] = 0
            prevDirtyMaxY[activeTier] = -1
            return
        }
        val scanMinX = max(0, curMinX - margin)
        val scanMaxX = min(activeW - 1, curMaxX + margin)
        val scanMinY = max(0, curMinY - margin)
        val scanMaxY = min(activeH - 1, curMaxY + margin)
        prevDirtyMinX[activeTier] = scanMinX
        prevDirtyMaxX[activeTier] = scanMaxX
        prevDirtyMinY[activeTier] = scanMinY
        prevDirtyMaxY[activeTier] = scanMaxY

        if (softAntiAliasedOutline) {
            applySilhouetteAntiAliasing(scanMinX, scanMaxX, scanMinY, scanMaxY)
        } else {
            applyPixelOutline(outlineRadius, scanMinX, scanMaxX, scanMinY, scanMaxY)
        }
        lastPoseKeys[activeTier] = poseKey
        cacheVersions[activeTier]++
    }

    private fun drawBoxes(boxes: List<VoxelBox>, parentMat: FloatArray) {
        for (i in boxes.indices) {
            drawBox(boxes[i], parentMat)
        }
    }

    private fun drawBox(box: VoxelBox, parentMat: FloatArray) {
        copyMat(parentMat, matBox)
        translate(matBox, box.px, box.py, box.pz)
        scale(matBox, box.sx, box.sy, box.sz)

        // Project 8 corners of unit cube to target screen space
        for (c in 0 until 8) {
            val lx = CORNER_X[c]
            val ly = CORNER_Y[c]
            val lz = CORNER_Z[c]
            val wx = matBox[0] * lx + matBox[4] * ly + matBox[8] * lz + matBox[12]
            val wy = matBox[1] * lx + matBox[5] * ly + matBox[9] * lz + matBox[13]
            val wz = matBox[2] * lx + matBox[6] * ly + matBox[10] * lz + matBox[14]
            if (activePerspective) {
                val d = PERSP_CAMERA_DIST / (PERSP_CAMERA_DIST - wz).coerceAtLeast(8f)
                cornerSx[c] = activeAnchorX + wx * activeScale * d
                cornerSy[c] = activeAnchorY - ((wy - PERSP_CENTER_Y) * d + PERSP_CENTER_Y) * activeScale
            } else {
                cornerSx[c] = activeAnchorX + wx * activeScale
                cornerSy[c] = activeAnchorY - wy * activeScale
            }
            cornerSz[c] = wz
        }

        // Rasterize front-facing faces
        for (f in 0 until 6) {
            val nx0 = FACE_NX[f]
            val ny0 = FACE_NY[f]
            val nz0 = FACE_NZ[f]
            val wnx = matBox[0] * nx0 / box.sx + matBox[4] * ny0 / box.sy + matBox[8] * nz0 / box.sz
            val wny = matBox[1] * nx0 / box.sx + matBox[5] * ny0 / box.sy + matBox[9] * nz0 / box.sz
            val wnz = matBox[2] * nx0 / box.sx + matBox[6] * ny0 / box.sy + matBox[10] * nz0 / box.sz
            val nLen = sqrt(wnx * wnx + wny * wny + wnz * wnz).coerceAtLeast(1e-5f)
            val nnx = wnx / nLen
            val nny = wny / nLen
            val nnz = wnz / nLen

            var vnx = 0f
            var vny = 0f
            var vnz = 1f
            if (activePerspective) {
                val fcx = matBox[0] * (nx0 * 0.5f) + matBox[4] * (ny0 * 0.5f) + matBox[8] * (nz0 * 0.5f) + matBox[12]
                val fcy = matBox[1] * (nx0 * 0.5f) + matBox[5] * (ny0 * 0.5f) + matBox[9] * (nz0 * 0.5f) + matBox[13]
                val fcz = matBox[2] * (nx0 * 0.5f) + matBox[6] * (ny0 * 0.5f) + matBox[10] * (nz0 * 0.5f) + matBox[14]
                val rx = -fcx
                val ry = PERSP_CENTER_Y - fcy
                val rz = PERSP_CAMERA_DIST - fcz
                val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-5f)
                vnx = rx / rLen
                vny = ry / rLen
                vnz = rz / rLen
                if (nnx * vnx + nny * vny + nnz * vnz <= 0.001f) continue
            } else {
                if (nnz <= 0.001f) continue
            }

            val shadedColor = shadeColor(box.color, box.emissive, nnx, nny, nnz, vnx, vny, vnz)
            val idx = FACE_INDICES[f]
            val i0 = idx[0]
            val i1 = idx[1]
            val i2 = idx[2]
            val i3 = idx[3]

            var written = rasterizeTriangle(
                cornerSx[i0], cornerSy[i0], cornerSz[i0],
                cornerSx[i1], cornerSy[i1], cornerSz[i1],
                cornerSx[i2], cornerSy[i2], cornerSz[i2],
                shadedColor
            )
            written = rasterizeTriangle(
                cornerSx[i0], cornerSy[i0], cornerSz[i0],
                cornerSx[i2], cornerSy[i2], cornerSz[i2],
                cornerSx[i3], cornerSy[i3], cornerSz[i3],
                shadedColor
            ) || written

            // Ensure tiny sub-pixel features (fangs, pupils, nostrils, claws) never vanish on 48x38
            if (!written && activeW <= SCRATCH_W) {
                val cx = ((cornerSx[i0] + cornerSx[i1] + cornerSx[i2] + cornerSx[i3]) * 0.25f).roundToInt()
                val cy = ((cornerSy[i0] + cornerSy[i1] + cornerSy[i2] + cornerSy[i3]) * 0.25f).roundToInt()
                val cz = (cornerSz[i0] + cornerSz[i1] + cornerSz[i2] + cornerSz[i3]) * 0.25f + 0.002f
                plotPixel(cx, cy, cz, shadedColor)
            }
        }
    }

    private fun rasterizeTriangle(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        color: Int
    ): Boolean {
        val area = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
        val absArea = kotlin.math.abs(area)
        if (absArea < 1e-4f) return false

        val minX = max(0, kotlin.math.floor(min(x0, min(x1, x2))).toInt())
        val maxX = min(activeW - 1, kotlin.math.ceil(max(x0, max(x1, x2))).toInt())
        val minY = max(0, kotlin.math.floor(min(y0, min(y1, y2))).toInt())
        val maxY = min(activeH - 1, kotlin.math.ceil(max(y0, max(y1, y2))).toInt())
        if (minX > maxX || minY > maxY) return false

        val invAbsArea = 1f / absArea
        val sign = if (area > 0f) 1f else -1f
        val eps = -1e-4f * absArea
        var anyWritten = false

        for (py in minY..maxY) {
            val cy = py + 0.5f
            for (px in minX..maxX) {
                val cx = px + 0.5f
                val w0 = ((x1 - cx) * (y2 - cy) - (y1 - cy) * (x2 - cx)) * sign
                val w1 = ((x2 - cx) * (y0 - cy) - (y2 - cy) * (x0 - cx)) * sign
                val w2 = ((x0 - cx) * (y1 - cy) - (y0 - cy) * (x1 - cx)) * sign
                if (w0 >= eps && w1 >= eps && w2 >= eps) {
                    val b0 = (w0 * invAbsArea).coerceIn(0f, 1f)
                    val b1 = (w1 * invAbsArea).coerceIn(0f, 1f)
                    val b2 = (1f - b0 - b1).coerceIn(0f, 1f)
                    val z = b0 * z0 + b1 * z1 + b2 * z2
                    plotPixel(px, py, z, color)
                    anyWritten = true
                }
            }
        }
        return anyWritten
    }

    private fun plotPixel(px: Int, py: Int, z: Float, color: Int) {
        if (px !in 0 until activeW || py !in 0 until activeH) return
        val idx = py * activeW + px
        if (z > activeZ[idx] + Z_EPS) {
            activeZ[idx] = z
            activePixels[idx] = color
            activeMask[idx] = true
            if (px < curMinX) curMinX = px
            if (px > curMaxX) curMaxX = px
            if (py < curMinY) curMinY = py
            if (py > curMaxY) curMaxY = py
        }
    }

    private fun applyPixelOutline(radius: Int, minX: Int, maxX: Int, minY: Int, maxY: Int) {
        val outline = PixelPalette.OUTLINE
        for (y in minY..maxY) {
            val row = y * activeW
            for (x in minX..maxX) {
                val idx = row + x
                if (activeMask[idx]) continue
                var hasNeighbor =
                    (x > 0 && activeMask[idx - 1]) ||
                        (x < activeW - 1 && activeMask[idx + 1]) ||
                        (y > 0 && activeMask[idx - activeW]) ||
                        (y < activeH - 1 && activeMask[idx + activeW])
                if (!hasNeighbor && radius > 1) {
                    hasNeighbor =
                        (x > 1 && activeMask[idx - 2]) ||
                        (x < activeW - 2 && activeMask[idx + 2]) ||
                        (y > 1 && activeMask[idx - activeW * 2]) ||
                        (y < activeH - 2 && activeMask[idx + activeW * 2])
                }
                if (hasNeighbor) {
                    activePixels[idx] = outline
                }
            }
        }
    }

    /**
     * Color-matched MSAA-style silhouette edge coverage anti-aliasing for 3D Showcase views.
     * Eliminates outer staircase jaggies without adding dark 2D sticker borders.
     */
    private fun applySilhouetteAntiAliasing(minX: Int, maxX: Int, minY: Int, maxY: Int) {
        for (y in minY..maxY) {
            val row = y * activeW
            for (x in minX..maxX) {
                val idx = row + x
                if (activeMask[idx]) continue

                var countDirect = 0
                var countDiag = 0
                var sumR = 0
                var sumG = 0
                var sumB = 0

                if (x > 0 && activeMask[idx - 1]) {
                    val c = activePixels[idx - 1]
                    sumR += (c ushr 16) and 0xFF; sumG += (c ushr 8) and 0xFF; sumB += c and 0xFF
                    countDirect++
                }
                if (x < activeW - 1 && activeMask[idx + 1]) {
                    val c = activePixels[idx + 1]
                    sumR += (c ushr 16) and 0xFF; sumG += (c ushr 8) and 0xFF; sumB += c and 0xFF
                    countDirect++
                }
                if (y > 0 && activeMask[idx - activeW]) {
                    val c = activePixels[idx - activeW]
                    sumR += (c ushr 16) and 0xFF; sumG += (c ushr 8) and 0xFF; sumB += c and 0xFF
                    countDirect++
                }
                if (y < activeH - 1 && activeMask[idx + activeW]) {
                    val c = activePixels[idx + activeW]
                    sumR += (c ushr 16) and 0xFF; sumG += (c ushr 8) and 0xFF; sumB += c and 0xFF
                    countDirect++
                }

                if (countDirect == 0) {
                    if (x > 0 && y > 0 && activeMask[idx - activeW - 1]) {
                        val c = activePixels[idx - activeW - 1]
                        sumR += (c ushr 16) and 0xFF; sumG += (c ushr 8) and 0xFF; sumB += c and 0xFF
                        countDiag++
                    }
                    if (x < activeW - 1 && y > 0 && activeMask[idx - activeW + 1]) {
                        val c = activePixels[idx - activeW + 1]
                        sumR += (c ushr 16) and 0xFF; sumG += (c ushr 8) and 0xFF; sumB += c and 0xFF
                        countDiag++
                    }
                    if (x > 0 && y < activeH - 1 && activeMask[idx + activeW - 1]) {
                        val c = activePixels[idx + activeW - 1]
                        sumR += (c ushr 16) and 0xFF; sumG += (c ushr 8) and 0xFF; sumB += c and 0xFF
                        countDiag++
                    }
                    if (x < activeW - 1 && y < activeH - 1 && activeMask[idx + activeW + 1]) {
                        val c = activePixels[idx + activeW + 1]
                        sumR += (c ushr 16) and 0xFF; sumG += (c ushr 8) and 0xFF; sumB += c and 0xFF
                        countDiag++
                    }
                }

                val total = countDirect + countDiag
                if (total > 0) {
                    val alpha = when {
                        countDirect >= 3 -> 210
                        countDirect == 2 -> 165
                        countDirect == 1 -> 95
                        countDiag >= 2 -> 70
                        else -> 36
                    }
                    val avgR = (sumR / total).coerceIn(0, 255)
                    val avgG = (sumG / total).coerceIn(0, 255)
                    val avgB = (sumB / total).coerceIn(0, 255)
                    activePixels[idx] = (alpha shl 24) or (avgR shl 16) or (avgG shl 8) or avgB
                }
            }
        }
    }

    private fun shadeColor(
        baseArgb: Int,
        emissive: Float,
        nx: Float,
        ny: Float,
        nz: Float,
        vnx: Float,
        vny: Float,
        vnz: Float
    ): Int {
        if (emissive >= 1f) return baseArgb
        val r = (baseArgb ushr 16) and 0xFF
        val g = (baseArgb ushr 8) and 0xFF
        val b = baseArgb and 0xFF

        // Match demo lighting rig:
        // ambient 0.35 + Lightformer sky bounce + warm key (5,8,4 #ffe2c2) + cool rim (-5,3,-4 #7aa0ff)
        val keyDot = (nx * K_LX + ny * K_LY + nz * K_LZ).coerceAtLeast(0f)
        val rimDot = (nx * R_LX + ny * R_LY + nz * R_LZ).coerceAtLeast(0f)
        val skyBounce = (0.5f + 0.5f * ny) * 0.14f
        val frontFill = nz.coerceAtLeast(0f) * 0.12f

        // Subtle Blinn-Phong satin specular from warm key light (roughness ~ 0.75)
        var spec = 0f
        var fresnel = 0f
        if (activePerspective) {
            val hx = K_LX + vnx
            val hy = K_LY + vny
            val hz = K_LZ + vnz
            val hLen = sqrt(hx * hx + hy * hy + hz * hz).coerceAtLeast(1e-5f)
            val nDotH = ((nx * hx + ny * hy + nz * hz) / hLen).coerceAtLeast(0f)
            val nDotH2 = nDotH * nDotH
            val nDotH4 = nDotH2 * nDotH2
            val nDotH16 = nDotH4 * nDotH4 * nDotH4 * nDotH4
            spec = nDotH16 * 0.16f

            val nDotV = (nx * vnx + ny * vny + nz * vnz).coerceIn(0f, 1f)
            val invV = 1f - nDotV
            fresnel = invV * invV * 0.11f
        }

        val rawR = 0.38f + skyBounce + frontFill + keyDot * 0.88f + rimDot * 0.19f + fresnel * 0.78f
        val rawG = 0.36f + skyBounce + frontFill * 0.94f + keyDot * 0.78f + rimDot * 0.25f + fresnel * 0.86f
        val rawB = 0.35f + skyBounce + frontFill * 0.90f + keyDot * 0.67f + rimDot * 0.40f + fresnel * 1.00f

        // Soft Filmic shoulder roll-off above 0.90 to avoid harsh flat channel clipping
        val lightR = softToneShoulder(rawR).coerceIn(0.36f, 1.15f)
        val lightG = softToneShoulder(rawG).coerceIn(0.34f, 1.10f)
        val lightB = softToneShoulder(rawB).coerceIn(0.33f, 1.06f)

        val nr = (r * lightR + spec * 44f).toInt().coerceIn(0, 255)
        val ng = (g * lightG + spec * 39f).toInt().coerceIn(0, 255)
        val nb = (b * lightB + spec * 33f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    private fun softToneShoulder(x: Float): Float {
        if (x <= 0.90f) return x
        val over = x - 0.90f
        return 0.90f + (over / (1f + over * 2.1f))
    }

    // --- Minimal column-major 4x4 matrix operations (zero allocations) ---

    private fun setIdentity(m: FloatArray) {
        m.fill(0f)
        m[0] = 1f
        m[5] = 1f
        m[10] = 1f
        m[15] = 1f
    }

    private fun copyMat(src: FloatArray, dst: FloatArray) {
        src.copyInto(dst)
    }

    private fun translate(m: FloatArray, x: Float, y: Float, z: Float) {
        m[12] += m[0] * x + m[4] * y + m[8] * z
        m[13] += m[1] * x + m[5] * y + m[9] * z
        m[14] += m[2] * x + m[6] * y + m[10] * z
    }

    private fun scale(m: FloatArray, x: Float, y: Float, z: Float) {
        m[0] *= x; m[1] *= x; m[2] *= x
        m[4] *= y; m[5] *= y; m[6] *= y
        m[8] *= z; m[9] *= z; m[10] *= z
    }

    private fun rotateX(m: FloatArray, rad: Float) {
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

    private fun rotateY(m: FloatArray, rad: Float) {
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

    private fun rotateZ(m: FloatArray, rad: Float) {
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
}
