package com.dragonking.android.entities.bosses.vorak

import com.dragonking.android.graphics.PixelPalette
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class VoxelVorakRasterizer(
    private val forgedBumpPixels: IntArray = VorakModelData.createForgedBumpPixels()
) {
    companion object {
        const val SCRATCH_W = 84
        const val SCRATCH_H = 80
        const val ANCHOR_X = 42f
        const val ANCHOR_Y = 72f

        const val HI_W = 252
        const val HI_H = 240
        const val HI_ANCHOR_X = 126f
        const val HI_ANCHOR_Y = 216f

        private const val MODEL_TO_PX = 11.2f
        private const val HI_MODEL_TO_PX = MODEL_TO_PX * 3f
    }

    private val rigSpec: VorakRigSpec = VorakModelData.createRigSpec()
    private val scratchPixels = IntArray(SCRATCH_W * SCRATCH_H)
    private val scratchDepth = FloatArray(SCRATCH_W * SCRATCH_H)
    private val scratchMask = BooleanArray(SCRATCH_W * SCRATCH_H)

    private var hiPixels: IntArray? = null
    private var hiDepth: FloatArray? = null
    private var hiMask: BooleanArray? = null

    private val prevDirtyMinX = intArrayOf(0, 0)
    private val prevDirtyMaxX = intArrayOf(SCRATCH_W - 1, HI_W - 1)
    private val prevDirtyMinY = intArrayOf(0, 0)
    private val prevDirtyMaxY = intArrayOf(SCRATCH_H - 1, HI_H - 1)
    private val lastPoseKeys = longArrayOf(Long.MIN_VALUE, Long.MIN_VALUE)
    private var curMinX = 0
    private var curMaxX = 0
    private var curMinY = 0
    private var curMaxY = 0

    fun clearCaches() {
        lastPoseKeys.fill(Long.MIN_VALUE)
        hiPixels = null
        hiDepth = null
        hiMask = null
        scratchPixels.fill(0)
        scratchDepth.fill(Float.NEGATIVE_INFINITY)
        scratchMask.fill(false)
        prevDirtyMinX[0] = 0; prevDirtyMaxX[0] = SCRATCH_W - 1
        prevDirtyMinY[0] = 0; prevDirtyMaxY[0] = SCRATCH_H - 1
        prevDirtyMinX[1] = 0; prevDirtyMaxX[1] = HI_W - 1
        prevDirtyMinY[1] = 0; prevDirtyMaxY[1] = HI_H - 1
    }

    fun computePoseKey(
        rig: VorakRigRuntime,
        facingRight: Boolean,
        hitFlashAmount: Float = 0f
    ): Long {
        var h = 1469598103934665603L
        fun mix(v: Int) {
            h = (h xor v.toLong()) * 1099511628211L
        }
        fun q(v: Float): Int = (v * 64f).roundToInt()
        mix(if (facingRight) 1 else 0)
        mix((hitFlashAmount.coerceIn(0f, 1f) * 31f).roundToInt())
        mix(q(rig.pelvisY))
        mix(q(rig.rootRx))
        mix(q(rig.torsoRx))
        mix(q(rig.torsoRy))
        mix(q(rig.headRx))
        mix(q(rig.headRy))
        mix(q(rig.leftArmRx))
        mix(q(rig.rightArmRx))
        mix(q(rig.weaponRx))
        mix(q(rig.weaponRy))
        mix(q(rig.weaponCenterOffsetY))
        mix(q(rig.weaponDetachedDropY))
        mix(q(rig.fragmentOrbitPhase))
        mix(if (rig.weaponInCenter) 2 else if (rig.weaponDetached) 1 else 0)
        return if (h == Long.MIN_VALUE) Long.MIN_VALUE + 1L else h
    }

    fun rasterizeToScratch(
        rig: VorakRigRuntime,
        facingRight: Boolean,
        hitFlashAmount: Float = 0f
    ): IntArray {
        val key = computePoseKey(rig, facingRight, hitFlashAmount)
        if (lastPoseKeys[0] == key) {
            return scratchPixels
        }
        clearDirtyBox(
            pixels = scratchPixels,
            depth = scratchDepth,
            mask = scratchMask,
            w = SCRATCH_W,
            minX = prevDirtyMinX[0],
            maxX = prevDirtyMaxX[0],
            minY = prevDirtyMinY[0],
            maxY = prevDirtyMaxY[0]
        )
        curMinX = SCRATCH_W
        curMaxX = -1
        curMinY = SCRATCH_H
        curMaxY = -1
        rasterizeInternal(
            rig = rig,
            facingRight = facingRight,
            hitFlash = hitFlashAmount.coerceIn(0f, 1f),
            outPixels = scratchPixels,
            outDepth = scratchDepth,
            outMask = scratchMask,
            w = SCRATCH_W,
            h = SCRATCH_H,
            anchorX = ANCHOR_X,
            anchorY = ANCHOR_Y,
            scale = MODEL_TO_PX
        )
        recordDirtyBox(0, SCRATCH_W, SCRATCH_H)
        lastPoseKeys[0] = key
        return scratchPixels
    }

    fun rasterizeHighRes(
        rig: VorakRigRuntime,
        facingRight: Boolean,
        hitFlashAmount: Float = 0f
    ): IntArray {
        val existingPixels = hiPixels
        val existingDepth = hiDepth
        val existingMask = hiMask
        val key = computePoseKey(rig, facingRight, hitFlashAmount)
        if (existingPixels != null && existingDepth != null && existingMask != null) {
            if (lastPoseKeys[1] == key) {
                return existingPixels
            }
            clearDirtyBox(
                pixels = existingPixels,
                depth = existingDepth,
                mask = existingMask,
                w = HI_W,
                minX = prevDirtyMinX[1],
                maxX = prevDirtyMaxX[1],
                minY = prevDirtyMinY[1],
                maxY = prevDirtyMaxY[1]
            )
        }
        val pixels = existingPixels ?: IntArray(HI_W * HI_H).also {
            hiPixels = it
            prevDirtyMinX[1] = 0; prevDirtyMaxX[1] = HI_W - 1
            prevDirtyMinY[1] = 0; prevDirtyMaxY[1] = HI_H - 1
        }
        val depth = existingDepth ?: FloatArray(HI_W * HI_H) { Float.NEGATIVE_INFINITY }.also { hiDepth = it }
        val mask = existingMask ?: BooleanArray(HI_W * HI_H).also { hiMask = it }
        curMinX = HI_W
        curMaxX = -1
        curMinY = HI_H
        curMaxY = -1
        rasterizeInternal(
            rig = rig,
            facingRight = facingRight,
            hitFlash = hitFlashAmount.coerceIn(0f, 1f),
            outPixels = pixels,
            outDepth = depth,
            outMask = mask,
            w = HI_W,
            h = HI_H,
            anchorX = HI_ANCHOR_X,
            anchorY = HI_ANCHOR_Y,
            scale = HI_MODEL_TO_PX
        )
        recordDirtyBox(1, HI_W, HI_H)
        lastPoseKeys[1] = key
        return pixels
    }

    private fun clearDirtyBox(
        pixels: IntArray,
        depth: FloatArray,
        mask: BooleanArray,
        w: Int,
        minX: Int,
        maxX: Int,
        minY: Int,
        maxY: Int
    ) {
        if (minX > maxX || minY > maxY) return
        for (y in minY..maxY) {
            val rowStart = y * w + minX
            val rowEnd = y * w + maxX + 1
            pixels.fill(0, rowStart, rowEnd)
            depth.fill(Float.NEGATIVE_INFINITY, rowStart, rowEnd)
            mask.fill(false, rowStart, rowEnd)
        }
    }

    private fun recordDirtyBox(tier: Int, w: Int, h: Int) {
        if (curMaxX < curMinX || curMaxY < curMinY) {
            prevDirtyMinX[tier] = 1
            prevDirtyMaxX[tier] = 0
            prevDirtyMinY[tier] = 1
            prevDirtyMaxY[tier] = 0
        } else {
            prevDirtyMinX[tier] = curMinX.coerceIn(0, w - 1)
            prevDirtyMaxX[tier] = curMaxX.coerceIn(0, w - 1)
            prevDirtyMinY[tier] = curMinY.coerceIn(0, h - 1)
            prevDirtyMaxY[tier] = curMaxY.coerceIn(0, h - 1)
        }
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
                if (col != 0) destBuffer[dstRow + sx] = col
            }
        }
    }

    private fun rasterizeInternal(
        rig: VorakRigRuntime,
        facingRight: Boolean,
        hitFlash: Float,
        outPixels: IntArray,
        outDepth: FloatArray,
        outMask: BooleanArray,
        w: Int,
        h: Int,
        anchorX: Float,
        anchorY: Float,
        scale: Float
    ) {
        val yaw = if (facingRight) 0.42f else -0.42f
        val pelvis = rig.pelvisY

        // 1. Legs
        val legSpread = 0.56f
        drawBoxList(
            rigSpec.legBoxes, -legSpread, pelvis - 0.1f, 0f, rig.leftLegRx, yaw,
            hitFlash, outPixels, outDepth, outMask, w, h, anchorX, anchorY, scale
        )
        drawBoxList(
            rigSpec.legBoxes, legSpread, pelvis - 0.1f, 0f, rig.rightLegRx, yaw,
            hitFlash, outPixels, outDepth, outMask, w, h, anchorX, anchorY, scale
        )

        // 2. Torso
        drawBoxList(
            rigSpec.torsoBoxes, 0f, pelvis, 0f, rig.torsoRx + rig.rootRx, yaw + rig.torsoRy,
            hitFlash, outPixels, outDepth, outMask, w, h, anchorX, anchorY, scale
        )

        // 3. Head
        drawBoxList(
            rigSpec.headBoxes, 0f, pelvis + 2.25f, 0.1f, rig.headRx + rig.torsoRx * 0.5f, yaw + rig.headRy,
            hitFlash, outPixels, outDepth, outMask, w, h, anchorX, anchorY, scale
        )

        // 4. Arms
        drawBoxList(
            rigSpec.leftArmBoxes, -1.45f, pelvis + 1.85f, 0.15f, rig.leftArmRx, yaw,
            hitFlash, outPixels, outDepth, outMask, w, h, anchorX, anchorY, scale
        )
        drawBoxList(
            rigSpec.rightArmBoxes, 1.45f, pelvis + 1.85f, 0.15f, rig.rightArmRx, yaw,
            hitFlash, outPixels, outDepth, outMask, w, h, anchorX, anchorY, scale
        )

        // 5. Warhammer (right-hand or centered IK, or detached on ground)
        val wx = if (rig.weaponDetached) 1.3f else if (rig.weaponInCenter) 0f else if (facingRight) 1.4f else -1.4f
        val wy = if (rig.weaponDetached) max(0.3f, pelvis + rig.weaponDetachedDropY) else pelvis + 1.1f + rig.weaponCenterOffsetY
        val wz = if (rig.weaponInCenter) 0.9f else 0.45f
        val wPitch = rig.weaponRx
        drawBoxList(
            rigSpec.warhammerShaftBoxes, wx, wy, wz, wPitch, yaw + rig.weaponRy,
            hitFlash, outPixels, outDepth, outMask, w, h, anchorX, anchorY, scale
        )
        drawBoxList(
            rigSpec.warhammerHeadBoxes, wx, wy, wz, wPitch, yaw + rig.weaponRy,
            hitFlash, outPixels, outDepth, outMask, w, h, anchorX, anchorY, scale
        )

        // 6. Floating Obsidian/Crimson Crown Fragments
        val phase = rig.fragmentOrbitPhase
        for (i in rigSpec.floatingFragments.indices) {
            val frag = rigSpec.floatingFragments[i]
            val bobY = sin(phase + i * 1.1f) * 0.18f
            val bobX = cos(phase * 0.7f + i * 0.9f) * 0.10f
            drawSingleBox(
                frag, bobX, pelvis + bobY - 1.4f, 0f, 0f, yaw,
                hitFlash, outPixels, outDepth, outMask, w, h, anchorX, anchorY, scale
            )
        }

        // 7. Crisp 1px Obsidian Outline pass scoped to the occupied bounding box
        if (curMaxX < curMinX || curMaxY < curMinY) return
        val outlineCol = PixelPalette.OUTLINE
        val minOx = max(1, curMinX - 1)
        val maxOx = min(w - 2, curMaxX + 1)
        val minOy = max(1, curMinY - 1)
        val maxOy = min(h - 2, curMaxY + 1)
        for (py in minOy..maxOy) {
            val rowOff = py * w
            for (px in minOx..maxOx) {
                val idx = rowOff + px
                if (!outMask[idx]) {
                    if (outMask[idx - 1] || outMask[idx + 1] || outMask[idx - w] || outMask[idx + w]) {
                        outPixels[idx] = outlineCol
                    }
                }
            }
        }
        curMinX = minOx
        curMaxX = maxOx
        curMinY = minOy
        curMaxY = maxOy
    }

    private fun drawBoxList(
        boxes: List<VorakBox>,
        pivotX: Float,
        pivotY: Float,
        pivotZ: Float,
        pitch: Float,
        yaw: Float,
        hitFlash: Float,
        outPixels: IntArray,
        outDepth: FloatArray,
        outMask: BooleanArray,
        w: Int,
        h: Int,
        anchorX: Float,
        anchorY: Float,
        scale: Float
    ) {
        val cp = cos(pitch)
        val sp = sin(pitch)
        val cy = cos(yaw)
        val sy = sin(yaw)
        for (i in boxes.indices) {
            drawSingleBoxTrig(
                boxes[i], pivotX, pivotY, pivotZ, cp, sp, cy, sy,
                hitFlash, outPixels, outDepth, outMask, w, h, anchorX, anchorY, scale
            )
        }
    }

    private fun drawSingleBox(
        box: VorakBox,
        pivotX: Float,
        pivotY: Float,
        pivotZ: Float,
        pitch: Float,
        yaw: Float,
        hitFlash: Float,
        outPixels: IntArray,
        outDepth: FloatArray,
        outMask: BooleanArray,
        w: Int,
        h: Int,
        anchorX: Float,
        anchorY: Float,
        scale: Float
    ) {
        drawSingleBoxTrig(
            box, pivotX, pivotY, pivotZ, cos(pitch), sin(pitch), cos(yaw), sin(yaw),
            hitFlash, outPixels, outDepth, outMask, w, h, anchorX, anchorY, scale
        )
    }

    private fun drawSingleBoxTrig(
        box: VorakBox,
        pivotX: Float,
        pivotY: Float,
        pivotZ: Float,
        cp: Float,
        sp: Float,
        cy: Float,
        sy: Float,
        hitFlash: Float,
        outPixels: IntArray,
        outDepth: FloatArray,
        outMask: BooleanArray,
        w: Int,
        h: Int,
        anchorX: Float,
        anchorY: Float,
        scale: Float
    ) {
        // Rotate local center by precomputed pitch (X) then yaw (Y)
        val py1 = box.py * cp - box.pz * sp
        val pz1 = box.py * sp + box.pz * cp
        val wx = pivotX + box.px * cy + pz1 * sy
        val wy = pivotY + py1
        val wz = pivotZ - box.px * sy + pz1 * cy

        val sxCenter = anchorX + wx * scale
        val syCenter = anchorY - wy * scale
        val halfW = max(1f, (box.sx * 0.5f * (0.85f + 0.15f * kotlin.math.abs(cy))) * scale)
        val halfH = max(1f, (box.sy * 0.5f) * scale)

        val minX = (sxCenter - halfW).roundToInt().coerceIn(1, w - 2)
        val maxX = (sxCenter + halfW).roundToInt().coerceIn(1, w - 2)
        val minY = (syCenter - halfH).roundToInt().coerceIn(1, h - 2)
        val maxY = (syCenter + halfH).roundToInt().coerceIn(1, h - 2)
        if (minX < curMinX) curMinX = minX
        if (maxX > curMaxX) curMaxX = maxX
        if (minY < curMinY) curMinY = minY
        if (maxY > curMaxY) curMaxY = maxY

        val bumpSize = VorakModelData.FORGED_BUMP_SIZE
        val baseR = (box.color ushr 16) and 0xFF
        val baseG = (box.color ushr 8) and 0xFF
        val baseB = box.color and 0xFF

        for (py in minY..maxY) {
            val vNorm = (py - minY).toFloat() / max(1, maxY - minY).toFloat()
            val rowOff = py * w
            for (px in minX..maxX) {
                val uNorm = (px - minX).toFloat() / max(1, maxX - minX).toFloat()
                val idx = rowOff + px
                if (wz < outDepth[idx]) continue
                outDepth[idx] = wz
                outMask[idx] = true

                val bumpPixel = forgedBumpPixels[((py and (bumpSize - 1)) * bumpSize) + (px and (bumpSize - 1))]
                val bumpMod = (((bumpPixel ushr 8) and 0xFF) - 128) * 0.14f
                val shade = if (box.emissive > 0.4f) {
                    1.05f
                } else {
                    (1.12f - vNorm * 0.28f - uNorm * 0.14f) + bumpMod / 255f
                }

                var r = (baseR * shade).roundToInt().coerceIn(0, 255)
                var g = (baseG * shade).roundToInt().coerceIn(0, 255)
                var b = (baseB * shade).roundToInt().coerceIn(0, 255)
                if (hitFlash > 0f) {
                    r = (r + ((255 - r) * hitFlash)).roundToInt().coerceIn(0, 255)
                    g = (g + ((255 - g) * hitFlash)).roundToInt().coerceIn(0, 255)
                    b = (b + ((255 - b) * hitFlash)).roundToInt().coerceIn(0, 255)
                }
                outPixels[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }
}
