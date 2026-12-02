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

    fun clearCaches() {
        hiPixels = null
        hiDepth = null
        hiMask = null
    }

    fun rasterizeToScratch(
        rig: VorakRigRuntime,
        facingRight: Boolean,
        hitFlashAmount: Float = 0f
    ): IntArray {
        scratchPixels.fill(0)
        scratchDepth.fill(Float.NEGATIVE_INFINITY)
        scratchMask.fill(false)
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
        return scratchPixels
    }

    fun rasterizeHighRes(
        rig: VorakRigRuntime,
        facingRight: Boolean,
        hitFlashAmount: Float = 0f
    ): IntArray {
        val pixels = hiPixels ?: IntArray(HI_W * HI_H).also { hiPixels = it }
        val depth = hiDepth ?: FloatArray(HI_W * HI_H).also { hiDepth = it }
        val mask = hiMask ?: BooleanArray(HI_W * HI_H).also { hiMask = it }
        pixels.fill(0)
        depth.fill(Float.NEGATIVE_INFINITY)
        mask.fill(false)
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
        return pixels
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

        // 7. Crisp 1px Obsidian Outline pass
        val outlineCol = PixelPalette.OUTLINE
        for (py in 1 until h - 1) {
            val rowOff = py * w
            for (px in 1 until w - 1) {
                val idx = rowOff + px
                if (!outMask[idx]) {
                    if (outMask[idx - 1] || outMask[idx + 1] || outMask[idx - w] || outMask[idx + w]) {
                        outPixels[idx] = outlineCol
                    }
                }
            }
        }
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
        for (i in boxes.indices) {
            drawSingleBox(
                boxes[i], pivotX, pivotY, pivotZ, pitch, yaw,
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
        // Rotate local center by pitch (X) then yaw (Y)
        val cp = cos(pitch)
        val sp = sin(pitch)
        val cy = cos(yaw)
        val sy = sin(yaw)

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
