package com.dragonking.android.entities.bosses.vorak

import com.dragonking.android.graphics.PixelPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Zero-allocation orthographic 3D-to-pixel-art voxel rasterizer for VORAK.
 * Uses the same Z-buffered flat-shaded triangle pipeline and 1px dark silhouette outline
 * as [com.dragonking.android.entities.enemies.basicenemy.VoxelBasicEnemyRasterizer] and
 * [com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer], ready for
 * future boss integration without touching existing rendering systems.
 */
class VoxelVorakRasterizer(
    private val forgedBumpPixels: IntArray = VorakModelData.createForgedBumpPixels()
) {
    companion object {
        const val SCRATCH_W = 104
        const val SCRATCH_H = 96
        const val ANCHOR_X = 52f
        const val ANCHOR_Y = 84f
        private const val MODEL_TO_PX = 10.5f // ~5.4 model units tall -> ~57px tall

        const val HI_W = 256
        const val HI_H = 240
        const val HI_ANCHOR_X = 128f
        const val HI_ANCHOR_Y = 212f
        private const val HI_MODEL_TO_PX = MODEL_TO_PX * 2.5f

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
    private var activeCoreBoost = 1f
    private var activeEyeBoost = 1f
    private var activeVeinBoost = 1f

    private var curMinX = 0
    private var curMaxX = 0
    private var curMinY = 0
    private var curMaxY = 0

    private val matWorld = FloatArray(16)
    private val matBox = FloatArray(16)
    private val cornerSx = FloatArray(8)
    private val cornerSy = FloatArray(8)
    private val cornerSz = FloatArray(8)

    fun clearCaches() {
        hiPixels = null
        hiZBuffer = null
        hiOccupiedMask = null
        prevDirtyMinX[0] = 0; prevDirtyMaxX[0] = SCRATCH_W - 1
        prevDirtyMinY[0] = 0; prevDirtyMaxY[0] = SCRATCH_H - 1
        prevDirtyMinX[1] = 0; prevDirtyMaxX[1] = HI_W - 1
        prevDirtyMinY[1] = 0; prevDirtyMaxY[1] = HI_H - 1
    }

    fun renderVorak(
        rig: VorakRigRuntime,
        facingRight: Boolean,
        hitFlashAmount: Float,
        anchorScreenX: Int,
        anchorScreenY: Int,
        destBuffer: IntArray,
        destWidth: Int,
        destHeight: Int
    ) {
        rasterizeToScratch(rig, facingRight, hitFlashAmount)
        val drawX = anchorScreenX - ANCHOR_X.roundToInt()
        val drawY = anchorScreenY - ANCHOR_Y.roundToInt()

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
        rig: VorakRigRuntime,
        facingRight: Boolean = true,
        hitFlashAmount: Float = 0f
    ): IntArray {
        activeTier = 0
        activePixels = scratchPixels
        activeZ = zBuffer
        activeMask = occupiedMask
        activeW = SCRATCH_W
        activeH = SCRATCH_H
        activeAnchorX = ANCHOR_X
        activeAnchorY = ANCHOR_Y
        activeScale = MODEL_TO_PX
        activeHitFlash = hitFlashAmount.coerceIn(0f, 1f)
        rasterizeActive(rig, facingRight)
        return scratchPixels
    }

    fun rasterizeHighRes(
        rig: VorakRigRuntime,
        facingRight: Boolean = true,
        hitFlashAmount: Float = 0f
    ): IntArray {
        val pixels = hiPixels ?: IntArray(HI_W * HI_H).also {
            hiPixels = it
            hiZBuffer = FloatArray(HI_W * HI_H)
            hiOccupiedMask = BooleanArray(HI_W * HI_H)
            prevDirtyMinX[1] = 0; prevDirtyMaxX[1] = HI_W - 1
            prevDirtyMinY[1] = 0; prevDirtyMaxY[1] = HI_H - 1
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
        activeHitFlash = hitFlashAmount.coerceIn(0f, 1f)
        rasterizeActive(rig, facingRight)
        return pixels
    }

    private fun rasterizeActive(rig: VorakRigRuntime, facingRight: Boolean) {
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

        activeCoreBoost = (rig.coreIntensity / 2.8f).coerceIn(0f, 2f)
        activeEyeBoost = (rig.eyeIntensity / 3.6f).coerceIn(0f, 2f)
        activeVeinBoost = (rig.veinIntensity / 1.8f).coerceIn(0f, 2f)

        val yaw = if (facingRight) {
            (PI.toFloat() * 0.5f) - VIEW_YAW_OFFSET
        } else {
            -(PI.toFloat() * 0.5f) + VIEW_YAW_OFFSET
        }

        VorakMat4.setIdentity(matWorld)
        VorakMat4.rotateX(matWorld, VIEW_PITCH)
        VorakMat4.rotateY(matWorld, yaw)

        rig.updateTransforms(twoHandBlend = 0f, worldMat = matWorld)

        drawBoxes(VorakModelData.pelvisBoxes, rig.matPelvis)
        drawBoxes(VorakModelData.torsoBoxes, rig.matTorso)
        drawBoxes(VorakModelData.headBoxes, rig.matHead)
        drawBoxes(VorakModelData.leftHornBoxes, rig.matLeftHorn)
        drawBoxes(VorakModelData.rightHornBoxes, rig.matRightHorn)

        drawBoxes(VorakModelData.leftShoulderBoxes, rig.matLeftShoulder)
        drawBoxes(VorakModelData.leftUpperArmBoxes, rig.matLeftUpperArm)
        drawBoxes(VorakModelData.leftForearmBoxes, rig.matLeftForearm)
        drawBoxes(VorakModelData.leftHandBoxes, rig.matLeftHand)

        drawBoxes(VorakModelData.rightShoulderBoxes, rig.matRightShoulder)
        drawBoxes(VorakModelData.rightUpperArmBoxes, rig.matRightUpperArm)
        drawBoxes(VorakModelData.rightForearmBoxes, rig.matRightForearm)
        drawBoxes(VorakModelData.rightHandBoxes, rig.matRightHand)

        drawBoxes(VorakModelData.leftThighBoxes, rig.matLeftThigh)
        drawBoxes(VorakModelData.shinBoxes, rig.matLeftShin)
        drawBoxes(VorakModelData.footBoxes, rig.matLeftFoot)

        drawBoxes(VorakModelData.rightThighBoxes, rig.matRightThigh)
        drawBoxes(VorakModelData.shinBoxes, rig.matRightShin)
        drawBoxes(VorakModelData.footBoxes, rig.matRightFoot)

        drawBoxes(VorakModelData.warhammerShaftBoxes, rig.matWarhammer)
        drawBoxes(VorakModelData.warhammerHeadBoxes, rig.matWarhammerHead)

        for (i in VorakModelData.floatingFragments.indices) {
            drawBoxes(VorakModelData.floatingFragments[i].boxes, rig.matFragments[i])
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

    private fun drawBoxes(boxes: List<VorakBoxSpec>, parentMat: FloatArray) {
        for (i in boxes.indices) {
            drawBox(boxes[i], parentMat)
        }
    }

    private fun drawBox(box: VorakBoxSpec, parentMat: FloatArray) {
        VorakMat4.copy(parentMat, matBox)
        VorakMat4.translate(matBox, box.x, box.y, box.z)
        if (box.rx != 0f || box.ry != 0f || box.rz != 0f) {
            VorakMat4.rotateXYZ(matBox, box.rx, box.ry, box.rz)
        }
        VorakMat4.scale(matBox, box.w, box.h, box.d)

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

        val matSpec = VorakModelData.materials[box.material]!!
        val emissiveFactor = when (box.material) {
            VorakMaterialId.CRIMSON_CORE -> 0.8f * activeCoreBoost
            VorakMaterialId.CRIMSON_EYES -> 0.9f * activeEyeBoost
            VorakMaterialId.CRIMSON_VEIN -> 0.55f * activeVeinBoost
            else -> 0f
        }

        for (f in 0 until 6) {
            val nx0 = FACE_NX[f]
            val ny0 = FACE_NY[f]
            val nz0 = FACE_NZ[f]
            val wnx = matBox[0] * nx0 / box.w + matBox[4] * ny0 / box.h + matBox[8] * nz0 / box.d
            val wny = matBox[1] * nx0 / box.w + matBox[5] * ny0 / box.h + matBox[9] * nz0 / box.d
            val wnz = matBox[2] * nx0 / box.w + matBox[6] * ny0 / box.h + matBox[10] * nz0 / box.d
            if (wnz <= 0.001f) continue

            val nLen = sqrt(wnx * wnx + wny * wny + wnz * wnz).coerceAtLeast(1e-5f)
            val bumpMod = if (matSpec.usesForgedBump && forgedBumpPixels.isNotEmpty()) {
                val sampleIdx = ((f * 17 + (box.x * 13f).toInt()) and 63) *
                    VorakModelData.FORGED_BUMP_SIZE + ((f * 23 + (box.y * 19f).toInt()) and 63)
                val lum = (forgedBumpPixels[sampleIdx] and 0xFF) / 128f - 1f
                lum * matSpec.bumpScale * 1.4f
            } else {
                0f
            }

            val shadedColor = shadeColor(
                matSpec.argb,
                emissiveFactor,
                bumpMod,
                wnx / nLen,
                wny / nLen,
                wnz / nLen
            )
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

    private fun shadeColor(
        baseArgb: Int,
        emissive: Float,
        bumpMod: Float,
        nx: Float,
        ny: Float,
        nz: Float
    ): Int {
        val r = (baseArgb ushr 16) and 0xFF
        val g = (baseArgb ushr 8) and 0xFF
        val b = baseArgb and 0xFF

        val keyDot = (nx * K_LX + ny * K_LY + nz * K_LZ).coerceAtLeast(0f)
        val rimDot = (nx * R_LX + ny * R_LY + nz * R_LZ).coerceAtLeast(0f)
        val frontFill = nz.coerceAtLeast(0f) * 0.16f
        val grazingRim = if (rimDot > 0.42f) (rimDot - 0.42f) * 0.24f else 0f

        val lightR = (0.58f + keyDot * 0.56f + frontFill + grazingRim + bumpMod + emissive * 0.35f).coerceIn(0.45f, 1.28f)
        val lightG = (0.54f + keyDot * 0.54f + frontFill * 0.94f + grazingRim * 0.92f + bumpMod + emissive * 0.28f).coerceIn(0.42f, 1.22f)
        val lightB = (0.56f + keyDot * 0.54f + frontFill * 0.96f + grazingRim * 1.05f + bumpMod + emissive * 0.28f).coerceIn(0.44f, 1.22f)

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
}
