package com.dragonking.android.entities.enemies.basicenemy

import com.dragonking.android.graphics.PixelPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Zero-allocation orthographic 3D-to-pixel-art voxel rasterizer for [BasicEnemyPose].
 * Uses the same Z-buffered flat-shaded triangle pipeline and 1px dark silhouette outline
 * as [com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer], preserving
 * the exact geometry, proportions (`U = 1/8`), and materials of `EnemyModel.tsx` + `Sword.tsx`.
 */
class VoxelBasicEnemyRasterizer {
    companion object {
        const val SCRATCH_W = 64
        const val SCRATCH_H = 52
        const val ANCHOR_X = 32f
        const val ANCHOR_Y = 42f
        private const val MODEL_TO_PX = 5.45f // 4.0 model units (32u) ≈ 21.8px tall

        const val HI_W = 256
        const val HI_H = 208
        const val HI_ANCHOR_X = 128f
        const val HI_ANCHOR_Y = 168f
        private const val HI_MODEL_TO_PX = MODEL_TO_PX * 4f

        private const val VIEW_YAW_OFFSET = 0.34f
        private const val VIEW_PITCH = 0.14f

        private val CORNER_X = floatArrayOf(-0.5f, 0.5f, 0.5f, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f)
        private val CORNER_Y = floatArrayOf(-0.5f, -0.5f, 0.5f, 0.5f, -0.5f, -0.5f, 0.5f, 0.5f)
        private val CORNER_Z = floatArrayOf(0.5f, 0.5f, 0.5f, 0.5f, -0.5f, -0.5f, -0.5f, -0.5f)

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

        private const val K_LEN = 10.246951f
        private const val K_LX = 5f / K_LEN
        private const val K_LY = 8f / K_LEN
        private const val K_LZ = 4f / K_LEN

        private const val R_LEN = 7.071068f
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

    private val prevDirtyMinX = intArrayOf(0, 0)
    private val prevDirtyMaxX = intArrayOf(SCRATCH_W - 1, HI_W - 1)
    private val prevDirtyMinY = intArrayOf(0, 0)
    private val prevDirtyMaxY = intArrayOf(SCRATCH_H - 1, HI_H - 1)
    private val lastPoseKeys = longArrayOf(Long.MIN_VALUE, Long.MIN_VALUE)

    private var activeTier = 0
    private var activePixels = scratchPixels
    private var activeZ = zBuffer
    private var activeMask = occupiedMask
    private var activeW = SCRATCH_W
    private var activeH = SCRATCH_H
    private var activeAnchorX = ANCHOR_X
    private var activeAnchorY = ANCHOR_Y
    private var activeScale = MODEL_TO_PX
    private var activeHitFlash = 0f
    private var curMinX = 0
    private var curMaxX = 0
    private var curMinY = 0
    private var curMaxY = 0

    private val rigSolver = BasicEnemyRigSolver()

    private val matWorld = FloatArray(16)
    private val matRoot = FloatArray(16)
    private val matLeg = FloatArray(16)
    private val matShin = FloatArray(16)
    private val matHips = FloatArray(16)
    private val matCape = FloatArray(16)
    private val matStrap = FloatArray(16)
    private val matBackSword = FloatArray(16)
    private val matArm = FloatArray(16)
    private val matFore = FloatArray(16)
    private val matHeldSword = FloatArray(16)
    private val matHead = FloatArray(16)
    private val matGroundSword = FloatArray(16)
    private val matBox = FloatArray(16)

    private val cornerSx = FloatArray(8)
    private val cornerSy = FloatArray(8)
    private val cornerSz = FloatArray(8)

    fun clearCaches() {
        lastPoseKeys.fill(Long.MIN_VALUE)
        hiPixels = null
        hiZBuffer = null
        hiOccupiedMask = null
        prevDirtyMinX[0] = 0; prevDirtyMaxX[0] = SCRATCH_W - 1
        prevDirtyMinY[0] = 0; prevDirtyMaxY[0] = SCRATCH_H - 1
        prevDirtyMinX[1] = 0; prevDirtyMaxX[1] = HI_W - 1
        prevDirtyMinY[1] = 0; prevDirtyMaxY[1] = HI_H - 1
    }

    fun computePoseKey(
        pose: BasicEnemyPose,
        facingRight: Boolean,
        hitFlashAmount: Float
    ): Long {
        var h = 1469598103934665603L
        fun mix(v: Int) {
            h = (h * 1099511628211L) xor v.toLong()
        }
        fun mixQ(f: Float) {
            mix((f * 250f).roundToInt())
        }
        mix(if (facingRight) 1 else 0)
        mix((hitFlashAmount.coerceIn(0f, 1f) * 32f).roundToInt())
        mix(pose.socket.ordinal)
        mixQ(pose.rootY)
        mixQ(pose.rootRx)
        mixQ(pose.hipsY)
        mixQ(pose.hipsRx)
        mixQ(pose.hipsRy)
        mixQ(pose.headRx)
        mixQ(pose.headRy)
        mixQ(pose.armLRx)
        mixQ(pose.armLRy)
        mixQ(pose.armLRz)
        mixQ(pose.elbowL)
        mixQ(pose.armRRx)
        mixQ(pose.armRRy)
        mixQ(pose.armRRz)
        mixQ(pose.elbowR)
        mixQ(pose.legLRx)
        mixQ(pose.legRRx)
        mixQ(pose.kneeL)
        mixQ(pose.kneeR)
        mixQ(pose.cape)
        mixQ(pose.gripX)
        mixQ(pose.gripY)
        mixQ(pose.gripZ)
        mixQ(pose.bladeP)
        mixQ(pose.bladeY)
        mixQ(pose.bladeR)
        mixQ(pose.bladeT)
        mixQ(pose.swordRx)
        mixQ(pose.swordRz)
        mixQ(pose.twoHand)
        return h
    }

    fun renderEnemy(
        pose: BasicEnemyPose,
        facingRight: Boolean,
        hitFlashAmount: Float,
        hitboxScreenX: Int,
        hitboxScreenY: Int,
        hitboxWidth: Int,
        hitboxHeight: Int,
        destBuffer: IntArray,
        destWidth: Int,
        destHeight: Int
    ) {
        rasterizeToScratch(pose, facingRight, hitFlashAmount)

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

    fun rasterizeToScratch(
        pose: BasicEnemyPose,
        facingRight: Boolean,
        hitFlashAmount: Float = 0f
    ): IntArray {
        val clampedFlash = hitFlashAmount.coerceIn(0f, 1f)
        val poseKey = computePoseKey(pose, facingRight, clampedFlash)
        if (lastPoseKeys[0] == poseKey) {
            return scratchPixels
        }
        activeTier = 0
        activePixels = scratchPixels
        activeZ = zBuffer
        activeMask = occupiedMask
        activeW = SCRATCH_W
        activeH = SCRATCH_H
        activeAnchorX = ANCHOR_X
        activeAnchorY = ANCHOR_Y
        activeScale = MODEL_TO_PX
        activeHitFlash = clampedFlash
        rasterizeActive(pose, facingRight)
        lastPoseKeys[0] = poseKey
        return scratchPixels
    }

    fun rasterizeHighRes(
        pose: BasicEnemyPose,
        facingRight: Boolean,
        hitFlashAmount: Float = 0f
    ): IntArray {
        val pixels = hiPixels ?: IntArray(HI_W * HI_H).also {
            hiPixels = it
            hiZBuffer = FloatArray(HI_W * HI_H)
            hiOccupiedMask = BooleanArray(HI_W * HI_H)
            prevDirtyMinX[1] = 0; prevDirtyMaxX[1] = HI_W - 1
            prevDirtyMinY[1] = 0; prevDirtyMaxY[1] = HI_H - 1
            lastPoseKeys[1] = Long.MIN_VALUE
        }
        val clampedFlash = hitFlashAmount.coerceIn(0f, 1f)
        val poseKey = computePoseKey(pose, facingRight, clampedFlash)
        if (lastPoseKeys[1] == poseKey) {
            return pixels
        }
        activeTier = 1
        activePixels = pixels
        activeZ = hiZBuffer!!
        activeMask = hiOccupiedMask!!
        activeW = HI_W
        activeH = HI_H
        activeAnchorX = HI_ANCHOR_X
        activeAnchorY = HI_ANCHOR_Y
        activeScale = HI_MODEL_TO_PX
        activeHitFlash = clampedFlash
        rasterizeActive(pose, facingRight)
        lastPoseKeys[1] = poseKey
        return pixels
    }

    private fun rasterizeActive(pose: BasicEnemyPose, facingRight: Boolean) {
        val clearMinX = prevDirtyMinX[activeTier].coerceIn(0, activeW - 1)
        val clearMaxX = prevDirtyMaxX[activeTier].coerceIn(0, activeW - 1)
        val clearMinY = prevDirtyMinY[activeTier].coerceIn(0, activeH - 1)
        val clearMaxY = prevDirtyMaxY[activeTier].coerceIn(0, activeH - 1)
        if (clearMinX <= clearMaxX && clearMinY <= clearMaxY) {
            if (clearMinX == 0 && clearMaxX == activeW - 1 && clearMinY == 0 && clearMaxY == activeH - 1) {
                activePixels.fill(0)
                activeZ.fill(Float.NEGATIVE_INFINITY)
                activeMask.fill(false)
            } else {
                for (y in clearMinY..clearMaxY) {
                    val from = y * activeW + clearMinX
                    val to = y * activeW + clearMaxX + 1
                    activePixels.fill(0, from, to)
                    activeZ.fill(Float.NEGATIVE_INFINITY, from, to)
                    activeMask.fill(false, from, to)
                }
            }
        }
        curMinX = activeW
        curMaxX = -1
        curMinY = activeH
        curMaxY = -1

        rigSolver.solve(pose)

        val yaw = if (facingRight) {
            (PI.toFloat() * 0.5f) - VIEW_YAW_OFFSET
        } else {
            -(PI.toFloat() * 0.5f) + VIEW_YAW_OFFSET
        }
        val pitch = VIEW_PITCH

        setIdentity(matWorld)
        rotateX(matWorld, pitch)
        rotateY(matWorld, yaw)

        // Root group (vertical offset + death tumble rotation)
        copyMat(matWorld, matRoot)
        translate(matRoot, 0f, pose.rootY, 0f)
        rotateX(matRoot, pose.rootRx)

        val u = BasicEnemyRigConstants.U
        val hipBaseY = 12f * u + pose.hipsY

        // Left & Right Legs
        drawLeg(pose.legLRx, pose.kneeL, -2f * u, hipBaseY)
        drawLeg(pose.legRRx, pose.kneeR, 2f * u, hipBaseY)

        // Hips + Upper Body
        copyMat(matRoot, matHips)
        translate(matHips, 0f, hipBaseY, 0f)
        rotateX(matHips, pose.hipsRx)
        rotateY(matHips, pose.hipsRy)
        drawBoxes(BasicEnemyRigData.torsoBoxes, matHips)

        // Cape
        copyMat(matHips, matCape)
        translate(matCape, 0f, 11.5f * u, -2.3f * u)
        rotateX(matCape, pose.cape)
        drawBoxes(BasicEnemyRigData.capeBoxes, matCape)

        // Back scabbard strap
        copyMat(matHips, matStrap)
        translate(matStrap, 0f, 6f * u, -2.7f * u)
        rotateZ(matStrap, 0.75f)
        drawBoxes(BasicEnemyRigData.backStrapBoxes, matStrap)

        // Back sheathed sword
        if (pose.socket == SwordSocket.BACK) {
            copyMat(matHips, matBackSword)
            translate(matBackSword, 2.6f * u, 11.5f * u, -3.1f * u)
            rotateZ(matBackSword, PI.toFloat() - 0.65f)
            rotateY(matBackSword, (PI * 0.5).toFloat())
            drawBoxes(BasicEnemyRigData.swordBoxes, matBackSword)
        }

        // Left Arm + Forearm
        copyMat(matHips, matArm)
        translate(matArm, -BasicEnemyRigConstants.SHOULDER_X, BasicEnemyRigConstants.SHOULDER_Y, 0f)
        rotateQuat(matArm, rigSolver.armL.upper)
        drawBoxes(BasicEnemyRigData.upperArmLeftBoxes, matArm)

        copyMat(matArm, matFore)
        translate(matFore, 0f, -BasicEnemyRigConstants.UPPER_ARM, 0f)
        rotateQuat(matFore, rigSolver.armL.fore)
        drawBoxes(BasicEnemyRigData.forearmBoxes, matFore)

        // Right Arm + Forearm
        copyMat(matHips, matArm)
        translate(matArm, BasicEnemyRigConstants.SHOULDER_X, BasicEnemyRigConstants.SHOULDER_Y, 0f)
        rotateQuat(matArm, rigSolver.armR.upper)
        drawBoxes(BasicEnemyRigData.upperArmRightBoxes, matArm)

        copyMat(matArm, matFore)
        translate(matFore, 0f, -BasicEnemyRigConstants.UPPER_ARM, 0f)
        rotateQuat(matFore, rigSolver.armR.fore)
        drawBoxes(BasicEnemyRigData.forearmBoxes, matFore)

        // Held Sword (hips space)
        if (rigSolver.sword.visible) {
            copyMat(matHips, matHeldSword)
            translate(matHeldSword, rigSolver.sword.pos.x, rigSolver.sword.pos.y, rigSolver.sword.pos.z)
            rotateQuat(matHeldSword, rigSolver.sword.quat)
            drawBoxes(BasicEnemyRigData.swordBoxes, matHeldSword)
        }

        // Head / Helmet (hips space)
        copyMat(matHips, matHead)
        translate(matHead, 0f, BasicEnemyRigConstants.HEAD_PIVOT_Y, 0f)
        rotateX(matHead, pose.headRx)
        rotateY(matHead, pose.headRy)
        drawBoxes(BasicEnemyRigData.headBoxes, matHead)

        // Dropped Ground Sword (world-character origin space, outside root)
        if (pose.socket == SwordSocket.GROUND) {
            copyMat(matWorld, matGroundSword)
            translate(matGroundSword, 1.1f, 0.1f, 0.4f)
            rotateY(matGroundSword, 0.5f)
            rotateZ(matGroundSword, (PI * 0.5).toFloat())
            drawBoxes(BasicEnemyRigData.swordBoxes, matGroundSword)
        }

        if (curMaxX < curMinX || curMaxY < curMinY) {
            prevDirtyMinX[activeTier] = 0
            prevDirtyMaxX[activeTier] = -1
            prevDirtyMinY[activeTier] = 0
            prevDirtyMaxY[activeTier] = -1
            return
        }
        val scanMinX = max(0, curMinX - 1)
        val scanMaxX = min(activeW - 1, curMaxX + 1)
        val scanMinY = max(0, curMinY - 1)
        val scanMaxY = min(activeH - 1, curMaxY + 1)
        prevDirtyMinX[activeTier] = scanMinX
        prevDirtyMaxX[activeTier] = scanMaxX
        prevDirtyMinY[activeTier] = scanMinY
        prevDirtyMaxY[activeTier] = scanMaxY

        applyPixelOutline(scanMinX, scanMaxX, scanMinY, scanMaxY)
    }

    private fun drawLeg(legRx: Float, kneeRx: Float, xOffset: Float, hipBaseY: Float) {
        copyMat(matRoot, matLeg)
        translate(matLeg, xOffset, hipBaseY, 0f)
        rotateX(matLeg, legRx)
        drawBoxes(BasicEnemyRigData.thighBoxes, matLeg)

        copyMat(matLeg, matShin)
        translate(matShin, 0f, -BasicEnemyRigConstants.THIGH, 0f)
        rotateX(matShin, kneeRx)
        drawBoxes(BasicEnemyRigData.shinBoxes, matShin)
    }

    private fun drawBoxes(boxes: List<EnemyBox>, parentMat: FloatArray) {
        for (i in boxes.indices) {
            drawBox(boxes[i], parentMat)
        }
    }

    private fun drawBox(box: EnemyBox, parentMat: FloatArray) {
        copyMat(parentMat, matBox)
        translate(matBox, box.px, box.py, box.pz)
        scale(matBox, box.sx, box.sy, box.sz)

        for (c in 0 until 8) {
            val lx = CORNER_X[c]
            val ly = CORNER_Y[c]
            val lz = CORNER_Z[c]
            val wx = matBox[0] * lx + matBox[4] * ly + matBox[8] * lz + matBox[12]
            val wy = matBox[1] * lx + matBox[5] * ly + matBox[9] * lz + matBox[13]
            val wz = matBox[2] * lx + matBox[6] * ly + matBox[10] * lz + matBox[14]
            cornerSx[c] = activeAnchorX + wx * activeScale
            cornerSy[c] = activeAnchorY - wy * activeScale
            cornerSz[c] = wz
        }

        for (f in 0 until 6) {
            val nx0 = FACE_NX[f]
            val ny0 = FACE_NY[f]
            val nz0 = FACE_NZ[f]
            val wnx = matBox[0] * nx0 / box.sx + matBox[4] * ny0 / box.sy + matBox[8] * nz0 / box.sz
            val wny = matBox[1] * nx0 / box.sx + matBox[5] * ny0 / box.sy + matBox[9] * nz0 / box.sz
            val wnz = matBox[2] * nx0 / box.sx + matBox[6] * ny0 / box.sy + matBox[10] * nz0 / box.sz
            if (wnz <= 0.001f) continue

            val nLen = sqrt(wnx * wnx + wny * wny + wnz * wnz).coerceAtLeast(1e-5f)
            val shadedColor = shadeColor(box.color, box.emissive, wnx / nLen, wny / nLen, wnz / nLen)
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

            if (!written) {
                val cx = ((cornerSx[i0] + cornerSx[i1] + cornerSx[i2] + cornerSx[i3]) * 0.25f).roundToInt()
                val cy = ((cornerSy[i0] + cornerSy[i1] + cornerSy[i2] + cornerSy[i3]) * 0.25f).roundToInt()
                val cz = (cornerSz[i0] + cornerSz[i1] + cornerSz[i2] + cornerSz[i3]) * 0.25f + 0.02f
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
        if (abs(area) < 1e-4f) return false

        val minX = max(0, floor(min(x0, min(x1, x2))).toInt())
        val maxX = min(activeW - 1, ceil(max(x0, max(x1, x2))).toInt())
        val minY = max(0, floor(min(y0, min(y1, y2))).toInt())
        val maxY = min(activeH - 1, ceil(max(y0, max(y1, y2))).toInt())
        if (minX > maxX || minY > maxY) return false

        val invArea = 1f / area
        val sign = if (area > 0f) 1f else -1f
        val eps = -0.02f * abs(area)
        var anyWritten = false

        for (py in minY..maxY) {
            val cy = py + 0.5f
            for (px in minX..maxX) {
                val cx = px + 0.5f
                val w0 = ((x1 - cx) * (y2 - cy) - (y1 - cy) * (x2 - cx)) * sign
                val w1 = ((x2 - cx) * (y0 - cy) - (y2 - cy) * (x0 - cx)) * sign
                val w2 = ((x0 - cx) * (y1 - cy) - (y0 - cy) * (x1 - cx)) * sign
                if (w0 >= eps && w1 >= eps && w2 >= eps) {
                    val b0 = ((x1 - cx) * (y2 - cy) - (y1 - cy) * (x2 - cx)) * invArea
                    val b1 = ((x2 - cx) * (y0 - cy) - (y2 - cy) * (x0 - cx)) * invArea
                    val b2 = 1f - b0 - b1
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
        if (z >= activeZ[idx]) {
            activeZ[idx] = z
            activePixels[idx] = color
            activeMask[idx] = true
            if (px < curMinX) curMinX = px
            if (px > curMaxX) curMaxX = px
            if (py < curMinY) curMinY = py
            if (py > curMaxY) curMaxY = py
        }
    }

    private fun applyPixelOutline(minX: Int, maxX: Int, minY: Int, maxY: Int) {
        val outline = PixelPalette.OUTLINE
        for (y in minY..maxY) {
            val row = y * activeW
            for (x in minX..maxX) {
                val idx = row + x
                if (activeMask[idx]) continue
                val hasNeighbor =
                    (x > 0 && activeMask[idx - 1]) ||
                        (x < activeW - 1 && activeMask[idx + 1]) ||
                        (y > 0 && activeMask[idx - activeW]) ||
                        (y < activeH - 1 && activeMask[idx + activeW])
                if (hasNeighbor) {
                    activePixels[idx] = outline
                }
            }
        }
    }

    private fun shadeColor(baseArgb: Int, emissive: Float, nx: Float, ny: Float, nz: Float): Int {
        val r = (baseArgb ushr 16) and 0xFF
        val g = (baseArgb ushr 8) and 0xFF
        val b = baseArgb and 0xFF

        val keyDot = (nx * K_LX + ny * K_LY + nz * K_LZ).coerceAtLeast(0f)
        val rimDot = (nx * R_LX + ny * R_LY + nz * R_LZ).coerceAtLeast(0f)
        val frontFill = nz.coerceAtLeast(0f) * 0.16f
        val grazingRim = if (rimDot > 0.42f) (rimDot - 0.42f) * 0.24f else 0f

        val lightR = (0.58f + keyDot * 0.56f + frontFill + grazingRim + emissive * 0.35f).coerceIn(0.48f, 1.18f)
        val lightG = (0.54f + keyDot * 0.54f + frontFill * 0.94f + grazingRim * 0.92f + emissive * 0.35f).coerceIn(0.45f, 1.15f)
        val lightB = (0.56f + keyDot * 0.54f + frontFill * 0.96f + grazingRim * 1.05f + emissive * 0.35f).coerceIn(0.46f, 1.18f)

        var nr = (r * lightR).toInt().coerceIn(0, 255)
        var ng = (g * lightG).toInt().coerceIn(0, 255)
        var nb = (b * lightB).toInt().coerceIn(0, 255)

        if (activeHitFlash > 0f) {
            val f = activeHitFlash * 0.65f
            nr = (nr + (255 - nr) * f).toInt().coerceIn(0, 255)
            ng = (ng + (110 - ng) * f).toInt().coerceIn(0, 255)
            nb = (nb + (70 - nb) * f).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    private fun setIdentity(m: FloatArray) {
        m.fill(0f)
        m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f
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
        m[4] = m4 * c + m8 * s; m[5] = m5 * c + m9 * s; m[6] = m6 * c + m10 * s
        m[8] = m8 * c - m4 * s; m[9] = m9 * c - m5 * s; m[10] = m10 * c - m6 * s
    }

    private fun rotateY(m: FloatArray, rad: Float) {
        if (rad == 0f) return
        val c = cos(rad)
        val s = sin(rad)
        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]
        val m8 = m[8]; val m9 = m[9]; val m10 = m[10]
        m[0] = m0 * c - m8 * s; m[1] = m1 * c - m9 * s; m[2] = m2 * c - m10 * s
        m[8] = m0 * s + m8 * c; m[9] = m1 * s + m9 * c; m[10] = m2 * s + m10 * c
    }

    private fun rotateZ(m: FloatArray, rad: Float) {
        if (rad == 0f) return
        val c = cos(rad)
        val s = sin(rad)
        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]
        val m4 = m[4]; val m5 = m[5]; val m6 = m[6]
        m[0] = m0 * c + m4 * s; m[1] = m1 * c + m5 * s; m[2] = m2 * c + m6 * s
        m[4] = m4 * c - m0 * s; m[5] = m5 * c - m1 * s; m[6] = m6 * c - m2 * s
    }

    private fun rotateQuat(m: FloatArray, q: Quatf) {
        val x = q.x; val y = q.y; val z = q.z; val w = q.w
        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z

        val r00 = 1f - 2f * (yy + zz)
        val r10 = 2f * (xy + wz)
        val r20 = 2f * (xz - wy)

        val r01 = 2f * (xy - wz)
        val r11 = 1f - 2f * (xx + zz)
        val r21 = 2f * (yz + wx)

        val r02 = 2f * (xz + wy)
        val r12 = 2f * (yz - wx)
        val r22 = 1f - 2f * (xx + yy)

        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]
        val m4 = m[4]; val m5 = m[5]; val m6 = m[6]
        val m8 = m[8]; val m9 = m[9]; val m10 = m[10]

        m[0] = m0 * r00 + m4 * r10 + m8 * r20
        m[1] = m1 * r00 + m5 * r10 + m9 * r20
        m[2] = m2 * r00 + m6 * r10 + m10 * r20

        m[4] = m0 * r01 + m4 * r11 + m8 * r21
        m[5] = m1 * r01 + m5 * r11 + m9 * r21
        m[6] = m2 * r01 + m6 * r11 + m10 * r21

        m[8] = m0 * r02 + m4 * r12 + m8 * r22
        m[9] = m1 * r02 + m5 * r12 + m9 * r22
        m[10] = m2 * r02 + m6 * r12 + m10 * r22
    }
}
