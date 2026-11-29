package com.dragonking.android.graphics

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.ParticleKind
import com.dragonking.android.core.TileType
import com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dual-mode renderer:
 * - High-resolution 2.5D Minecraft-style hardware Canvas pipeline for live gameplay & lobby rendering
 *   (32x32 procedural Minecraft block textures, oblique 3D extruded top/side faces, smooth sky/gradients,
 *    volumetric 2.5D clouds/trees/slimes/beacon, and 192x152 high-res 3D voxel Red Dragon).
 * - Software IntArray buffer pipeline (`renderToBuffer` / `renderLobbyToBuffer`) preserved for deterministic tests.
 */
class PixelRenderer {
    var virtualWidth: Int = 340
        private set
    val virtualHeight: Int = GameConstants.VIRTUAL_HEIGHT

    private var pixelBuffer = IntArray(virtualWidth * virtualHeight)
    private var bitmapA: Bitmap? = null
    private var bitmapB: Bitmap? = null
    private var useBufferA = true
    private val srcRect by lazy { Rect(0, 0, virtualWidth, virtualHeight) }
    private val dstRect by lazy { Rect() }
    private val dragonRasterizer = VoxelDragonRasterizer()
    private val mouthOffsetScratch = FloatArray(2)

    // Preallocated 2.5D high-res Canvas objects (zero per-frame GC churn)
    private val blockSrcRect = Rect(0, 0, MinecraftBlockTextures.TEX_SIZE, MinecraftBlockTextures.TEX_SIZE)
    private val dragonHiSrcRect = Rect(0, 0, VoxelDragonRasterizer.HI_W, VoxelDragonRasterizer.HI_H)
    private val dstRectF = RectF()
    private val shadowRectF = RectF()
    private val blockBitmapPaint by lazy {
        Paint().apply {
            isAntiAlias = false
            isFilterBitmap = false
            isDither = false
        }
    }
    private val dragonBitmapPaint by lazy {
        Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
            isDither = false
        }
    }
    private val fillPaint by lazy {
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.FILL
        }
    }
    private val strokePaint by lazy {
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
        }
    }
    private val skyPaint by lazy { Paint().apply { style = Paint.Style.FILL } }
    private var cachedSkyHeight = -1
    private val lobbySkyPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyFloorPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyAuraPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyFloorGlowPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyHorizonPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyBeamPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private val lobbyPadPaint by lazy { Paint().apply { isAntiAlias = true; isDither = true; style = Paint.Style.FILL } }
    private var cachedLobbyW = -1
    private var cachedLobbyH = -1
    private var cachedLobbyCenterRatio = -1f
    private val workPath = Path()

    private val hiDragonBitmap: Bitmap by lazy {
        Bitmap.createBitmap(
            VoxelDragonRasterizer.HI_W,
            VoxelDragonRasterizer.HI_H,
            Bitmap.Config.ARGB_8888
        )
    }

    fun updateVirtualWidth(canvasWidth: Int, canvasHeight: Int, allocateBitmap: Boolean = true) {
        if (canvasHeight <= 0 || canvasWidth <= 0) return
        val aspect = canvasWidth.toFloat() / canvasHeight.toFloat()
        val desiredW = (virtualHeight * aspect).roundToInt()
            .coerceIn(GameConstants.MIN_VIRTUAL_WIDTH, GameConstants.MAX_VIRTUAL_WIDTH)
        if (desiredW != virtualWidth || (allocateBitmap && (bitmapA == null || bitmapB == null))) {
            virtualWidth = desiredW
            if (pixelBuffer.size != virtualWidth * virtualHeight) {
                pixelBuffer = IntArray(virtualWidth * virtualHeight)
            }
            if (allocateBitmap) {
                bitmapA = Bitmap.createBitmap(virtualWidth, virtualHeight, Bitmap.Config.ARGB_8888)
                bitmapB = Bitmap.createBitmap(virtualWidth, virtualHeight, Bitmap.Config.ARGB_8888)
                srcRect.set(0, 0, virtualWidth, virtualHeight)
            }
        }
    }

    // -------------------------------------------------------------------------
    // HIGH-RESOLUTION 2.5D MINECRAFT-STYLE HARDWARE CANVAS PIPELINE
    // -------------------------------------------------------------------------

    fun render(engine: GameEngine, targetCanvas: Canvas, targetWidth: Int, targetHeight: Int) {
        if (targetWidth <= 0 || targetHeight <= 0) return
        updateVirtualWidth(targetWidth, targetHeight, allocateBitmap = false)

        val scaleX = targetWidth.toFloat() / virtualWidth.toFloat()
        val scaleY = targetHeight.toFloat() / virtualHeight.toFloat()

        val shakeX = if (engine.screenShakeTimer > 0f) {
            (((engine.animTime * 90f).toInt() % 3) - 1) * 0.9f
        } else 0f
        val camX = engine.cameraX + shakeX
        val camY = engine.cameraY

        // 1. Smooth Twilight Sky Gradient + Twinkling Stars + Glowing Block Sun
        drawSkyAndSun25D(targetCanvas, targetWidth, targetHeight, scaleX, scaleY, camX, engine.animTime)

        // 2. 2.5D Volumetric Clouds & Faceted Far Mountains (0.16x)
        drawClouds25D(targetCanvas, scaleX, scaleY, camX, engine.animTime)
        drawMountains25D(
            canvas = targetCanvas,
            scaleX = scaleX,
            scaleY = scaleY,
            scrollX = camX * 0.16f,
            baseY = 152f,
            period = 96f,
            baseHeight = 58f,
            litColor = PixelPalette.MTN_FAR_LIT,
            shadeColor = PixelPalette.MTN_FAR_SHADE,
            snowLit = PixelPalette.MTN_FAR_SNOW_LIT,
            snowShade = PixelPalette.MTN_FAR_SNOW_SHADE,
            snowRatio = 0.28f
        )

        // 3. Midground 2.5D Faceted Peaks (0.34x)
        drawMountains25D(
            canvas = targetCanvas,
            scaleX = scaleX,
            scaleY = scaleY,
            scrollX = camX * 0.34f,
            baseY = 168f,
            period = 72f,
            baseHeight = 42f,
            litColor = PixelPalette.MTN_MID_LIT,
            shadeColor = PixelPalette.MTN_MID_SHADE,
            snowLit = PixelPalette.MTN_MID_RIM,
            snowShade = PixelPalette.MTN_MID_SHADE,
            snowRatio = 0.08f
        )

        // 4. Rolling Foreground Hills & 2.5D Blocky Minecraft Trees (0.60x)
        drawHillsAndTrees25D(targetCanvas, scaleX, scaleY, camX * 0.60f)

        // 5. Ambient World Glows behind Tiles
        drawWorldGlows25D(targetCanvas, engine, scaleX, scaleY, camX, camY)

        // 6. 2.5D Extruded Minecraft World Blocks (Top/Right Extrusions + Drop Shadows + 32x32 Front Faces)
        drawTiles25D(targetCanvas, engine, scaleX, scaleY, camX, camY)

        // 7. 2.5D Finish Line Beacon & Waving Flag
        drawFinishLine25D(targetCanvas, engine, scaleX, scaleY, camX, camY)

        // 8. 2.5D Extruded Shadow Slimes
        drawSlimes25D(targetCanvas, engine, scaleX, scaleY, camX, camY)

        // 9. High-Res 192x152 Articulated 3D Red Dragon + Soft Ground Shadow + Fire Glow
        drawDragonKing25D(targetCanvas, engine, scaleX, scaleY, camX, camY)

        // 10. Smooth Glowing Fire Cubes, Embers & Soft Smoke Particles
        drawParticles25D(targetCanvas, engine, scaleX, scaleY, camX, camY)
    }

    fun renderLobby(
        engine: GameEngine,
        targetCanvas: Canvas,
        targetWidth: Int,
        targetHeight: Int,
        dragonYawRad: Float? = null,
        stageCenterXRatio: Float = 0.5f
    ) {
        if (targetWidth <= 0 || targetHeight <= 0) return
        updateVirtualWidth(targetWidth, targetHeight, allocateBitmap = false)

        val scaleX = targetWidth.toFloat() / virtualWidth.toFloat()
        val scaleY = targetHeight.toFloat() / virtualHeight.toFloat()
        val clampedRatio = stageCenterXRatio.coerceIn(0.15f, 0.85f)
        val centerX = virtualWidth * clampedRatio
        val daisTopY = 148f

        // 1. Smooth Plain Twilight-to-Warm-Horizon Stage Backdrop & Perspective Floor (no trees/mountains/clutter)
        drawSmoothLobbyStage25D(
            canvas = targetCanvas,
            targetW = targetWidth,
            targetH = targetHeight,
            scaleX = scaleX,
            scaleY = scaleY,
            centerRatio = clampedRatio,
            centerX = centerX,
            daisTopY = daisTopY,
            animTime = engine.animTime
        )

        // 2. High-Res 192x152 3D Red Dragon with interactive 360° Yaw Rotation
        drawLobbyDragon25D(targetCanvas, engine, scaleX, scaleY, centerX, daisTopY, dragonYawRad)
    }

    private fun drawSkyAndSun25D(
        canvas: Canvas,
        targetW: Int,
        targetH: Int,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        animTime: Float
    ) {
        if (cachedSkyHeight != targetH) {
            cachedSkyHeight = targetH
            skyPaint.shader = LinearGradient(
                0f, 0f, 0f, targetH.toFloat(),
                PixelPalette.SKY_BANDS,
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, targetW.toFloat(), targetH.toFloat(), skyPaint)

        // Crisp twinkling block stars in upper twilight sky
        val starScroll = camX * 0.03f
        for (i in 0 until 20) {
            val sx = (((i * 47f + 19f - starScroll) % virtualWidth + virtualWidth) % virtualWidth) * scaleX
            val sy = ((i * 23 + 7) % 58) * scaleY
            val twinkle = sin(animTime * 2.5f + i * 1.7f)
            if (twinkle > 0.05f) {
                val alpha = ((twinkle * 0.85f + 0.15f) * 220f).toInt().coerceIn(30, 235)
                fillPaint.color = (alpha shl 24) or (PixelPalette.CLOUD_HIGHLIGHT and 0x00FFFFFF)
                val sz = (if (twinkle > 0.65f) 1.3f else 0.9f) * scaleX
                canvas.drawRect(sx - sz * 0.5f, sy - sz * 0.5f, sx + sz * 0.5f, sy + sz * 0.5f, fillPaint)
            }
        }

        // Minecraft-style glowing square Sun with multi-layer atmospheric bloom
        val sunCx = (virtualWidth - 64f - ((camX * 0.04f) % 36f)) * scaleX
        val sunCy = 32f * scaleY
        val sunRadius = 11f * scaleX

        drawSoftGlow25D(canvas, sunCx, sunCy, sunRadius * 3.6f, PixelPalette.SUN_GLOW_WARM, 95)
        drawSoftGlow25D(canvas, sunCx, sunCy, sunRadius * 2.1f, PixelPalette.SUN_INNER, 130)

        // Outer sun halo square + inner bright sun square + core
        fillPaint.color = PixelPalette.SUN_HALO
        canvas.drawRect(sunCx - sunRadius, sunCy - sunRadius, sunCx + sunRadius, sunCy + sunRadius, fillPaint)
        fillPaint.color = PixelPalette.SUN_INNER
        val innerR = sunRadius * 0.78f
        canvas.drawRect(sunCx - innerR, sunCy - innerR, sunCx + innerR, sunCy + innerR, fillPaint)
        fillPaint.color = PixelPalette.SUN_CORE
        val coreR = sunRadius * 0.52f
        canvas.drawRect(sunCx - coreR, sunCy - coreR, sunCx + coreR, sunCy + coreR, fillPaint)
    }

    private fun drawClouds25D(
        canvas: Canvas,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        animTime: Float
    ) {
        val drift = animTime * 5f
        val scroll = camX * 0.11f + drift
        val span = virtualWidth + 110f
        val positions = floatArrayOf(22f, 134f, 250f, 358f)
        val heights = floatArrayOf(18f, 35f, 14f, 27f)
        val widths = floatArrayOf(34f, 28f, 38f, 30f)

        val ex = 3.2f * scaleX
        val ey = -2.4f * scaleY

        for (i in positions.indices) {
            val vx = (((positions[i] - scroll) % span + span) % span) - 42f
            val vy = heights[i]
            val bw = widths[i] * scaleX
            val bh = 7.5f * scaleY
            val sx = vx * scaleX
            val sy = vy * scaleY

            // Upper crown block (stepped 2.5D Minecraft cloud silhouette)
            val cw = bw * 0.56f
            val ch = 4.6f * scaleY
            val cx = sx + bw * 0.22f
            val cy = sy - ch + 0.5f

            drawExtrudedBox25D(
                canvas = canvas,
                x = sx, y = sy, w = bw, h = bh,
                dx = ex, dy = ey,
                frontColor = PixelPalette.CLOUD_LIGHT,
                topColor = PixelPalette.CLOUD_HIGHLIGHT,
                sideColor = PixelPalette.CLOUD_MID
            )
            // Soft cloud underside shadow strip
            fillPaint.color = PixelPalette.CLOUD_SHADOW
            canvas.drawRect(sx, sy + bh - 2.2f * scaleY, sx + bw, sy + bh, fillPaint)

            drawExtrudedBox25D(
                canvas = canvas,
                x = cx, y = cy, w = cw, h = ch,
                dx = ex, dy = ey,
                frontColor = PixelPalette.CLOUD_LIGHT,
                topColor = PixelPalette.CLOUD_HIGHLIGHT,
                sideColor = PixelPalette.CLOUD_MID
            )
        }
    }

    private fun drawMountains25D(
        canvas: Canvas,
        scaleX: Float,
        scaleY: Float,
        scrollX: Float,
        baseY: Float,
        period: Float,
        baseHeight: Float,
        litColor: Int,
        shadeColor: Int,
        snowLit: Int,
        snowShade: Int,
        snowRatio: Float
    ) {
        val half = period * 0.5f
        val startIdx = kotlin.math.floor(scrollX / period).toInt() - 1
        val endIdx = kotlin.math.ceil((scrollX + virtualWidth) / period).toInt() + 1

        for (peakIdx in startIdx..endIdx) {
            val worldCenter = peakIdx * period + half
            val peakVar = (((peakIdx * 37) and 0x7) * 3f) - 8f
            val peakH = (baseHeight + peakVar).coerceAtLeast(22f)
            val cx = (worldCenter - scrollX) * scaleX
            val leftX = (worldCenter - half - scrollX) * scaleX
            val rightX = (worldCenter + half - scrollX) * scaleX
            val topY = (baseY - peakH).coerceAtLeast(16f) * scaleY
            val botY = baseY * scaleY
            val ridgeShift = (((peakIdx * 17) and 3) - 1.5f) * 3.5f * scaleX
            val apexX = cx + ridgeShift

            // Lit left slope facet
            workPath.reset()
            workPath.moveTo(leftX, botY)
            workPath.lineTo(apexX, topY)
            workPath.lineTo(cx, botY)
            workPath.close()
            fillPaint.color = litColor
            canvas.drawPath(workPath, fillPaint)

            // Shaded right slope facet (strong 2.5D angular depth)
            workPath.reset()
            workPath.moveTo(apexX, topY)
            workPath.lineTo(rightX, botY)
            workPath.lineTo(cx, botY)
            workPath.close()
            fillPaint.color = shadeColor
            canvas.drawPath(workPath, fillPaint)

            // Snow cap facets
            if (snowRatio > 0f) {
                val snowY = topY + (botY - topY) * snowRatio
                val snowLeftX = apexX + (leftX - apexX) * snowRatio
                val snowMidX = apexX + (cx - apexX) * snowRatio
                val snowRightX = apexX + (rightX - apexX) * snowRatio

                workPath.reset()
                workPath.moveTo(snowLeftX, snowY)
                workPath.lineTo(apexX, topY)
                workPath.lineTo(snowMidX, snowY + 3f * scaleY)
                workPath.close()
                fillPaint.color = snowLit
                canvas.drawPath(workPath, fillPaint)

                workPath.reset()
                workPath.moveTo(apexX, topY)
                workPath.lineTo(snowRightX, snowY)
                workPath.lineTo(snowMidX, snowY + 3f * scaleY)
                workPath.close()
                fillPaint.color = snowShade
                canvas.drawPath(workPath, fillPaint)
            }
        }
    }

    private fun drawHillsAndTrees25D(
        canvas: Canvas,
        scaleX: Float,
        scaleY: Float,
        scrollX: Float
    ) {
        val hillPeriod = 128f
        val startHill = kotlin.math.floor(scrollX / hillPeriod).toInt() - 1
        val endHill = kotlin.math.ceil((scrollX + virtualWidth) / hillPeriod).toInt() + 1

        // Smooth rolling hill contour
        workPath.reset()
        val firstScreenX = -16f * scaleX
        workPath.moveTo(firstScreenX, virtualHeight * scaleY)
        var vx = -16f
        while (vx <= virtualWidth + 20f) {
            val wx = vx + scrollX
            val hillIdx = kotlin.math.floor(wx / hillPeriod).toInt()
            val phase = ((wx % hillPeriod) + hillPeriod) % hillPeriod
            val norm = (phase - hillPeriod * 0.5f) / (hillPeriod * 0.5f)
            val amp = 18f + (Math.floorMod(hillIdx * 5, 3) * 4f)
            val topY = (166f - (1f - norm * norm) * amp).coerceIn(128f, virtualHeight.toFloat())
            workPath.lineTo(vx * scaleX, topY * scaleY)
            vx += 4f
        }
        workPath.lineTo((virtualWidth + 20f) * scaleX, virtualHeight * scaleY)
        workPath.close()

        fillPaint.color = PixelPalette.HILL_BODY
        canvas.drawPath(workPath, fillPaint)

        // Bright sunlit rim along top of rolling hills
        strokePaint.color = PixelPalette.HILL_HIGHLIGHT
        strokePaint.strokeWidth = 2.4f * scaleY
        workPath.reset()
        var started = false
        vx = -16f
        while (vx <= virtualWidth + 20f) {
            val wx = vx + scrollX
            val hillIdx = kotlin.math.floor(wx / hillPeriod).toInt()
            val phase = ((wx % hillPeriod) + hillPeriod) % hillPeriod
            val norm = (phase - hillPeriod * 0.5f) / (hillPeriod * 0.5f)
            val amp = 18f + (Math.floorMod(hillIdx * 5, 3) * 4f)
            val topY = (166f - (1f - norm * norm) * amp).coerceIn(128f, virtualHeight.toFloat())
            if (!started) {
                workPath.moveTo(vx * scaleX, topY * scaleY)
                started = true
            } else {
                workPath.lineTo(vx * scaleX, topY * scaleY)
            }
            vx += 4f
        }
        canvas.drawPath(workPath, strokePaint)

        // 2.5D Minecraft-style Blocky Pine & Oak Trees anchored to hills
        val treeStep = 68f
        val firstTree = (kotlin.math.floor((scrollX - 28f) / treeStep).toInt()) * treeStep
        val ex = 2.6f * scaleX
        val ey = -2.0f * scaleY
        var tx = firstTree
        while (tx < scrollX + virtualWidth + 28f) {
            val screenX = (tx - scrollX) * scaleX
            val idx = kotlin.math.floor(tx / treeStep).toInt()
            val cx = tx + 8f
            val hillIdx = kotlin.math.floor(cx / hillPeriod).toInt()
            val phase = ((cx % hillPeriod) + hillPeriod) % hillPeriod
            val norm = (phase - hillPeriod * 0.5f) / (hillPeriod * 0.5f)
            val amp = 18f + (Math.floorMod(hillIdx * 5, 3) * 4f)
            val hillTopY = (166f - (1f - norm * norm) * amp).coerceIn(128f, virtualHeight.toFloat()) * scaleY

            when (Math.floorMod(idx, 4)) {
                0, 3 -> drawBlockTreePine25D(canvas, screenX, hillTopY, scaleX, scaleY, ex, ey)
                1 -> drawBlockTreeOak25D(canvas, screenX, hillTopY, scaleX, scaleY, ex, ey)
                else -> drawBlockBush25D(canvas, screenX, hillTopY, scaleX, scaleY, ex, ey)
            }
            tx += treeStep
        }
        @Suppress("UNUSED_VARIABLE")
        val unused = startHill + endHill
    }

    private fun drawBlockTreePine25D(
        canvas: Canvas,
        baseX: Float,
        groundY: Float,
        scaleX: Float,
        scaleY: Float,
        ex: Float,
        ey: Float
    ) {
        // Trunk block
        val trunkW = 4.2f * scaleX
        val trunkH = 9f * scaleY
        drawExtrudedBox25D(
            canvas,
            baseX + 5.8f * scaleX, groundY - trunkH, trunkW, trunkH,
            ex * 0.7f, ey * 0.7f,
            PixelPalette.TRUNK_LIGHT, PixelPalette.TRUNK_HIGHLIGHT, PixelPalette.TRUNK_DARK
        )
        // 3 stacked tapering 2.5D leaf cube tiers
        drawExtrudedBox25D(
            canvas,
            baseX + 1f * scaleX, groundY - 14.5f * scaleY, 14f * scaleX, 6f * scaleY,
            ex, ey,
            PixelPalette.LEAF_MID, PixelPalette.LEAF_LIGHT, PixelPalette.LEAF_DARK
        )
        drawExtrudedBox25D(
            canvas,
            baseX + 2.8f * scaleX, groundY - 19.5f * scaleY, 10.4f * scaleX, 5.5f * scaleY,
            ex, ey,
            PixelPalette.LEAF_LIGHT, PixelPalette.LEAF_HIGHLIGHT, PixelPalette.LEAF_MID
        )
        drawExtrudedBox25D(
            canvas,
            baseX + 5.2f * scaleX, groundY - 24f * scaleY, 5.6f * scaleX, 4.8f * scaleY,
            ex * 0.8f, ey * 0.8f,
            PixelPalette.LEAF_LIGHT, PixelPalette.LEAF_HIGHLIGHT, PixelPalette.LEAF_MID
        )
    }

    private fun drawBlockTreeOak25D(
        canvas: Canvas,
        baseX: Float,
        groundY: Float,
        scaleX: Float,
        scaleY: Float,
        ex: Float,
        ey: Float
    ) {
        val trunkW = 4.8f * scaleX
        val trunkH = 9.5f * scaleY
        drawExtrudedBox25D(
            canvas,
            baseX + 7.6f * scaleX, groundY - trunkH, trunkW, trunkH,
            ex * 0.7f, ey * 0.7f,
            PixelPalette.TRUNK_LIGHT, PixelPalette.TRUNK_HIGHLIGHT, PixelPalette.TRUNK_DARK
        )
        // Main cube canopy + upper crown block
        drawExtrudedBox25D(
            canvas,
            baseX + 1.5f * scaleX, groundY - 17.5f * scaleY, 17f * scaleX, 8.5f * scaleY,
            ex, ey,
            PixelPalette.LEAF_MID, PixelPalette.LEAF_LIGHT, PixelPalette.LEAF_DARK
        )
        drawExtrudedBox25D(
            canvas,
            baseX + 4.5f * scaleX, groundY - 22f * scaleY, 11f * scaleX, 5f * scaleY,
            ex, ey,
            PixelPalette.LEAF_LIGHT, PixelPalette.LEAF_HIGHLIGHT, PixelPalette.LEAF_MID
        )
    }

    private fun drawBlockBush25D(
        canvas: Canvas,
        baseX: Float,
        groundY: Float,
        scaleX: Float,
        scaleY: Float,
        ex: Float,
        ey: Float
    ) {
        drawExtrudedBox25D(
            canvas,
            baseX + 1f * scaleX, groundY - 6f * scaleY, 14f * scaleX, 6.2f * scaleY,
            ex * 0.75f, ey * 0.75f,
            PixelPalette.LEAF_MID, PixelPalette.LEAF_HIGHLIGHT, PixelPalette.LEAF_DARK
        )
    }

    private fun drawWorldGlows25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val ts = GameConstants.TILE_SIZE
        val startCol = (camX / ts - 1f).toInt().coerceAtLeast(0)
        val endCol = ((camX + virtualWidth) / ts + 1f).toInt().coerceAtMost(engine.levelCols - 1)

        for (r in 0 until engine.levelRows) {
            val cy = (r * ts + 8f - camY) * scaleY
            for (c in startCol..endCol) {
                val tile = engine.grid[r][c]
                val cx = (c * ts + 8f - camX) * scaleX
                when (tile) {
                    TileType.GEM -> {
                        val pulse = 0.78f + 0.22f * sin(engine.animTime * 4.5f + c * 0.9f)
                        drawSoftGlow25D(canvas, cx, cy - 2f * scaleY, 13f * scaleX, PixelPalette.GEM_LIGHT, (82 * pulse).toInt())
                    }
                    TileType.BRAZIER_ON -> {
                        val flicker = 0.8f + 0.2f * sin(engine.animTime * 16f + c)
                        drawSoftGlow25D(canvas, cx, cy - 5f * scaleY, 22f * scaleX, PixelPalette.FIRE_ORANGE, (112 * flicker).toInt())
                    }
                    TileType.GOAL -> {
                        val pulse = 0.75f + 0.25f * sin(engine.animTime * 3.5f)
                        drawSoftGlow25D(canvas, cx, cy - 3f * scaleY, 24f * scaleX, PixelPalette.SHRINE_GLOW, (105 * pulse).toInt())
                    }
                    else -> {}
                }
            }
        }
    }

    private fun drawTiles25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val ts = GameConstants.TILE_SIZE
        val startCol = (camX / ts - 2f).toInt().coerceAtLeast(0)
        val endCol = ((camX + virtualWidth) / ts + 2f).toInt().coerceAtMost(engine.levelCols - 1)

        val ex = 4.2f * scaleX
        val ey = -3.4f * scaleY
        val tileW = ts * scaleX
        val tileH = ts * scaleY

        fun isSolid(r: Int, c: Int): Boolean {
            if (r !in 0 until engine.levelRows || c !in 0 until engine.levelCols) return false
            return engine.grid[r][c].solid
        }

        // Pass 1: 2.5D Oblique Top & Right Extrusion Faces + Contact Drop Shadows behind Blocks
        for (r in 0 until engine.levelRows) {
            val sy = (r * ts - camY) * scaleY
            for (c in startCol..endCol) {
                val tile = engine.grid[r][c]
                if (!tile.solid && tile != TileType.GOAL) continue
                val faceColors = MinecraftBlockTextures.faceColorsFor(tile) ?: continue
                val sx = (c * ts - camX) * scaleX

                // Ambient drop shadow below floating blocks
                if (tile.solid && !isSolid(r + 1, c)) {
                    fillPaint.color = 0x45140C1C
                    canvas.drawRect(sx + 1.5f * scaleX, sy + tileH, sx + tileW + ex * 0.55f, sy + tileH + 2.8f * scaleY, fillPaint)
                }

                // Sunlit Top Face Parallelogram when tile above is open
                if (!isSolid(r - 1, c)) {
                    drawParallelogramTop(canvas, sx, sy, tileW, ex, ey, faceColors.topLit, faceColors.topDetail)
                }

                // Shaded Right Side Face Parallelogram when tile to the right is open
                if (!isSolid(r, c + 1)) {
                    drawParallelogramRight(canvas, sx + tileW, sy, tileH, ex, ey, faceColors.sideShade, faceColors.sideDeep)
                }
            }
        }

        // Pass 2: High-detail 32x32 Minecraft Block Front Faces & Non-solid Props
        val frameTick = (engine.animTime * 7f).toInt()
        for (r in 0 until engine.levelRows) {
            val sy = (r * ts - camY) * scaleY
            for (c in startCol..endCol) {
                val tile = engine.grid[r][c]
                if (tile == TileType.EMPTY) continue
                val sx = (c * ts - camX) * scaleX

                val bobY = if (tile == TileType.GEM) {
                    sin(engine.animTime * 4.2f + c * 0.8f) * 1.6f * scaleY
                } else 0f

                val bmp = when (tile) {
                    TileType.GRASS_TOP -> MinecraftBlockTextures.grassTop
                    TileType.DIRT -> MinecraftBlockTextures.dirt
                    TileType.STONE -> MinecraftBlockTextures.stone
                    TileType.MOSS_STONE -> MinecraftBlockTextures.mossStone
                    TileType.CRATE -> MinecraftBlockTextures.crate
                    TileType.SPIKE -> MinecraftBlockTextures.spike
                    TileType.BRAZIER_OFF -> MinecraftBlockTextures.brazierOff
                    TileType.BRAZIER_ON -> if ((frameTick + c) % 2 == 0) MinecraftBlockTextures.brazierOn1 else MinecraftBlockTextures.brazierOn2
                    TileType.GEM -> if ((frameTick + c) % 4 == 0) MinecraftBlockTextures.gem2 else MinecraftBlockTextures.gem1
                    TileType.CHECKPOINT_OFF -> MinecraftBlockTextures.checkpointOff
                    TileType.CHECKPOINT_ON -> MinecraftBlockTextures.checkpointOn
                    TileType.GOAL -> MinecraftBlockTextures.goalShrine
                    TileType.EMPTY -> null
                }

                if (bmp != null) {
                    // Add tiny 0.5px overlap on solid tiles to prevent subpixel hairline seams on scrolling
                    val pad = if (tile.solid) 0.5f else 0f
                    dstRectF.set(sx - pad, sy + bobY - pad, sx + tileW + pad, sy + bobY + tileH + pad)
                    canvas.drawBitmap(bmp, blockSrcRect, dstRectF, blockBitmapPaint)
                }
            }
        }
    }

    private fun drawFinishLine25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val lineVx = engine.finishLineX - camX
        if (lineVx < -24f || lineVx > virtualWidth + 24f) return

        val topY = (18f - camY) * scaleY
        val bottomY = ((engine.levelRows - 2) * GameConstants.TILE_SIZE - camY) * scaleY
        val sx = lineVx * scaleX
        val poleW = 3.5f * scaleX
        val ex = 2.5f * scaleX
        val ey = -2.0f * scaleY
        val pulse = 0.72f + 0.28f * sin(engine.animTime * 4.5f)

        // Glowing Minecraft Beacon vertical light beam behind the checkered pole
        fillPaint.color = ((76 * pulse).toInt() shl 24) or (PixelPalette.SHRINE_GLOW and 0x00FFFFFF)
        canvas.drawRect(sx - 4f * scaleX, 0f, sx + poleW + 4f * scaleX, bottomY, fillPaint)
        fillPaint.color = ((125 * pulse).toInt() shl 24) or (PixelPalette.DRAGON_GOLD_HIGHLIGHT and 0x00FFFFFF)
        canvas.drawRect(sx - 1.2f * scaleX, 0f, sx + poleW + 1.2f * scaleX, bottomY, fillPaint)

        // 2.5D Checkered Finish Pole
        val segH = 4f * scaleY
        var y = topY
        var idx = 0
        while (y < bottomY) {
            val h = minOf(segH, bottomY - y)
            val isLight = (idx and 1) == 0
            drawExtrudedBox25D(
                canvas = canvas,
                x = sx, y = y, w = poleW, h = h,
                dx = ex * 0.6f, dy = ey * 0.6f,
                frontColor = if (isLight) PixelPalette.CLOUD_HIGHLIGHT else PixelPalette.OUTLINE,
                topColor = PixelPalette.DRAGON_GOLD_LIGHT,
                sideColor = if (isLight) PixelPalette.STEEL_MID else PixelPalette.OUTLINE
            )
            y += segH
            idx++
        }

        // Golden Cube Finial on top with radial glow
        drawSoftGlow25D(canvas, sx + poleW * 0.5f, topY, 16f * scaleX, PixelPalette.DRAGON_GOLD_LIGHT, (115 * pulse).toInt())
        drawExtrudedBox25D(
            canvas = canvas,
            x = sx - 1.5f * scaleX, y = topY - 4f * scaleY, w = 6.5f * scaleX, h = 5f * scaleY,
            dx = ex * 0.8f, dy = ey * 0.8f,
            frontColor = PixelPalette.DRAGON_GOLD_LIGHT,
            topColor = PixelPalette.DRAGON_GOLD_HIGHLIGHT,
            sideColor = PixelPalette.DRAGON_GOLD_DARK
        )

        // Waving 2.5D Crimson & Gold Finish Pennant Flag
        val wave = sin(engine.animTime * 6f) * 1.1f * scaleY
        val fx = sx + poleW
        val fy = topY + 2f * scaleY
        val fw = 15f * scaleX
        val fh = 9f * scaleY

        // Dark outline frame + crimson/gold body
        fillPaint.color = PixelPalette.OUTLINE
        canvas.drawRect(fx - 1f, fy - 1f, fx + fw + 1f, fy + fh + 1f + abs(wave * 0.5f), fillPaint)

        // Checkered hoist stripe + crimson field + gold stripe
        for (col in 0 until 5) {
            val segX = fx + col * (fw / 5f)
            val segW = fw / 5f + 0.5f
            val yWave = if (col >= 2) wave * ((col - 1) / 3f) else 0f
            if (col == 0) {
                fillPaint.color = PixelPalette.CLOUD_HIGHLIGHT
                canvas.drawRect(segX, fy, segX + segW, fy + fh * 0.5f, fillPaint)
                fillPaint.color = PixelPalette.OUTLINE
                canvas.drawRect(segX, fy + fh * 0.5f, segX + segW, fy + fh, fillPaint)
            } else {
                fillPaint.color = PixelPalette.DRAGON_SCALE_MID
                canvas.drawRect(segX, fy + yWave, segX + segW, fy + fh + yWave, fillPaint)
                fillPaint.color = PixelPalette.DRAGON_GOLD_LIGHT
                canvas.drawRect(segX, fy + fh * 0.34f + yWave, segX + segW, fy + fh * 0.66f + yWave, fillPaint)
            }
        }
    }

    private fun drawSlimes25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        val ex = 3.2f * scaleX
        val ey = -2.4f * scaleY
        for (slime in engine.slimes) {
            if (!slime.alive) continue
            val bounce = abs(sin(engine.animTime * 5.2f + slime.id))
            val squashY = 1f - bounce * 0.14f
            val stretchX = 1f + bounce * 0.10f

            val baseW = 14f * stretchX * scaleX
            val baseH = 10.5f * squashY * scaleY
            val sx = (slime.x - camX + 7f - 7f * stretchX) * scaleX
            val sy = (slime.y - camY + 10.5f * (1f - squashY)) * scaleY

            // Soft contact shadow
            fillPaint.color = 0x55140C1C
            shadowRectF.set(sx + 1f * scaleX, sy + baseH - 1f * scaleY, sx + baseW + ex * 0.7f, sy + baseH + 2f * scaleY)
            canvas.drawOval(shadowRectF, fillPaint)

            // 2.5D Minecraft-style Shadow Slime Cube (outer jelly + inner darker core + glowing eyes)
            drawExtrudedBox25D(
                canvas = canvas,
                x = sx, y = sy, w = baseW, h = baseH,
                dx = ex, dy = ey,
                frontColor = PixelPalette.SLIME_LIGHT,
                topColor = PixelPalette.SLIME_HIGHLIGHT,
                sideColor = PixelPalette.SLIME_MID
            )
            // Dark inner core cube (authentic Minecraft slime core look!)
            fillPaint.color = PixelPalette.SLIME_DARK
            canvas.drawRect(
                sx + baseW * 0.18f,
                sy + baseH * 0.22f,
                sx + baseW * 0.82f,
                sy + baseH * 0.84f,
                fillPaint
            )
            // Crisp dark border around slime front
            strokePaint.color = PixelPalette.OUTLINE
            strokePaint.strokeWidth = 1.1f * scaleX
            canvas.drawRect(sx, sy, sx + baseW, sy + baseH, strokePaint)

            // Facing-directional glowing crimson Minecraft eyes
            val lookDir = if (slime.vx >= 0f) 1f else -1f
            val eyeSize = 2.2f * scaleX
            val eyeY = sy + baseH * 0.34f
            val centerX = sx + baseW * 0.5f + lookDir * baseW * 0.10f
            fillPaint.color = PixelPalette.RUBY_GLOW
            canvas.drawRect(centerX - eyeSize * 1.45f, eyeY, centerX - eyeSize * 0.45f, eyeY + eyeSize, fillPaint)
            canvas.drawRect(centerX + eyeSize * 0.45f, eyeY, centerX + eyeSize * 1.45f, eyeY + eyeSize, fillPaint)
            fillPaint.color = PixelPalette.FIRE_WHITE
            canvas.drawRect(centerX - eyeSize * 1.35f, eyeY + 0.3f * scaleY, centerX - eyeSize * 0.9f, eyeY + eyeSize * 0.5f, fillPaint)
            canvas.drawRect(centerX + eyeSize * 0.55f, eyeY + 0.3f * scaleY, centerX + eyeSize * 1.0f, eyeY + eyeSize * 0.5f, fillPaint)
        }
    }

    private fun drawDragonKing25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        if (engine.isDead) return

        // Soft elliptical ground shadow when grounded
        if (engine.onGround) {
            val cx = (engine.dragonX + GameConstants.DRAGON_WIDTH * 0.5f - camX) * scaleX
            val cy = (engine.dragonY + GameConstants.DRAGON_HEIGHT - camY) * scaleY
            fillPaint.color = 0x6A140C1C
            shadowRectF.set(cx - 8f * scaleX, cy - 1.5f * scaleY, cx + 8f * scaleX, cy + 2.2f * scaleY)
            canvas.drawOval(shadowRectF, fillPaint)
        }

        if (engine.invulnTimer > 0f && ((engine.animTime * 18f).toInt() % 2 == 0)) {
            return
        }

        val isFireBlast = engine.fireTimer > 0f
        val isMouthOpen = isFireBlast || engine.ambientMouthOpen
        engine.dragonModel.mouthOffsetPx(engine.facingRight, mouthOffsetScratch)
        val mouthScreenX = (engine.dragonX + mouthOffsetScratch[0] - camX) * scaleX
        val mouthScreenY = (engine.dragonY + mouthOffsetScratch[1] - camY) * scaleY

        if (isFireBlast) {
            drawSoftGlow25D(canvas, mouthScreenX, mouthScreenY, 19f * scaleX, PixelPalette.FIRE_ORANGE, 128)
        } else if (isMouthOpen) {
            drawSoftGlow25D(canvas, mouthScreenX, mouthScreenY, 9f * scaleX, PixelPalette.FIRE_YELLOW, 64)
        }

        // Rasterize crisp 4x high-resolution 192x152 3D voxel Red Dragon and blit smoothly
        val hiPixels = dragonRasterizer.rasterizeHighRes(engine.dragonModel, engine.facingRight)
        hiDragonBitmap.setPixels(
            hiPixels, 0, VoxelDragonRasterizer.HI_W, 0, 0,
            VoxelDragonRasterizer.HI_W, VoxelDragonRasterizer.HI_H
        )

        val vx = engine.dragonX + GameConstants.DRAGON_WIDTH * 0.5f - 24f
        val vy = engine.dragonY + GameConstants.DRAGON_HEIGHT - 33f
        dstRectF.set(
            vx = vx, vy = vy, vw = 48f, vh = 38f,
            camX = camX, camY = camY, scaleX = scaleX, scaleY = scaleY
        )
        canvas.drawBitmap(hiDragonBitmap, dragonHiSrcRect, dstRectF, dragonBitmapPaint)
    }

    private fun drawParticles25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        camX: Float,
        camY: Float
    ) {
        // Pass 1: Smooth radial glows behind flames & sparks
        for (i in engine.particles.indices) {
            val p = engine.particles[i]
            if (!p.active) continue
            if (p.kind == ParticleKind.FLAME && (i and 1) == 0) {
                val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
                val alpha = ((1f - progress) * 76f).toInt().coerceIn(0, 76)
                if (alpha > 8) {
                    drawSoftGlow25D(
                        canvas,
                        (p.x + p.size * 0.5f - camX) * scaleX,
                        (p.y + p.size * 0.5f - camY) * scaleY,
                        9f * scaleX,
                        PixelPalette.FIRE_ORANGE,
                        alpha
                    )
                }
            } else if (p.kind == ParticleKind.AMBIENT_SPARK) {
                val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
                val alpha = ((1f - progress) * 56f).toInt().coerceIn(0, 56)
                if (alpha > 6) {
                    drawSoftGlow25D(
                        canvas,
                        (p.x - camX) * scaleX,
                        (p.y - camY) * scaleY,
                        6f * scaleX,
                        PixelPalette.FIRE_YELLOW,
                        alpha
                    )
                }
            }
        }

        // Pass 2: Crisp 2.5D glowing particle blocks
        for (p in engine.particles) {
            if (!p.active) continue
            val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
            val px = (p.x - camX) * scaleX
            val py = (p.y - camY) * scaleY
            val pw = p.size * scaleX
            val ph = p.size * scaleY

            if (p.kind == ParticleKind.SMOKE) {
                val alpha = ((1f - progress) * 145f).toInt().coerceIn(0, 255)
                fillPaint.color = (alpha shl 24) or (PixelPalette.FIRE_SMOKE and 0x00FFFFFF)
                canvas.drawRect(px, py, px + pw, py + ph, fillPaint)
            } else {
                val color = when (p.kind) {
                    ParticleKind.FLAME -> when {
                        progress < 0.16f -> PixelPalette.FIRE_WHITE
                        progress < 0.38f -> PixelPalette.FIRE_YELLOW
                        progress < 0.68f -> PixelPalette.FIRE_ORANGE
                        progress < 0.86f -> PixelPalette.FIRE_RED
                        else -> PixelPalette.FIRE_CRIMSON
                    }
                    ParticleKind.AMBIENT_SPARK -> when {
                        progress < 0.35f -> PixelPalette.FIRE_WHITE
                        progress < 0.72f -> PixelPalette.FIRE_YELLOW
                        else -> PixelPalette.FIRE_ORANGE
                    }
                    ParticleKind.SPARK -> if (progress < 0.5f) PixelPalette.FIRE_YELLOW else PixelPalette.FIRE_ORANGE
                    ParticleKind.WOOD_ASH -> if (progress < 0.45f) PixelPalette.WOOD_LIGHT else PixelPalette.WOOD_DARK
                    ParticleKind.SMOKE -> PixelPalette.FIRE_SMOKE
                }
                fillPaint.color = color
                canvas.drawRect(px, py, px + pw, py + ph, fillPaint)
            }
        }
    }

    private fun drawSmoothLobbyStage25D(
        canvas: Canvas,
        targetW: Int,
        targetH: Int,
        scaleX: Float,
        scaleY: Float,
        centerRatio: Float,
        centerX: Float,
        daisTopY: Float,
        animTime: Float
    ) {
        val horizonY = 122f
        val horizonPxY = horizonY * scaleY
        val cx = centerX * scaleX
        val auraCy = (daisTopY - 46f) * scaleY
        val auraRadius = 148f * maxOf(scaleX, scaleY)
        val floorCenterY = (daisTopY + 2f) * scaleY
        val floorGlowRadius = 156f * scaleX

        if (cachedLobbyW != targetW || cachedLobbyH != targetH || cachedLobbyCenterRatio != centerRatio) {
            cachedLobbyW = targetW
            cachedLobbyH = targetH
            cachedLobbyCenterRatio = centerRatio

            lobbySkyPaint.shader = LinearGradient(
                0f, 0f, 0f, horizonPxY,
                intArrayOf(
                    0xFF130F28.toInt(),
                    0xFF231942.toInt(),
                    0xFF422C63.toInt(),
                    0xFF7D4E6D.toInt(),
                    0xFFD08D6E.toInt(),
                    0xFFEBB988.toInt()
                ),
                floatArrayOf(0f, 0.24f, 0.54f, 0.78f, 0.93f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyFloorPaint.shader = LinearGradient(
                0f, horizonPxY, 0f, targetH.toFloat(),
                intArrayOf(
                    0xFF2F2147.toInt(),
                    0xFF221836.toInt(),
                    0xFF171128.toInt(),
                    0xFF100C1C.toInt()
                ),
                floatArrayOf(0f, 0.28f, 0.68f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyAuraPaint.shader = RadialGradient(
                cx, auraCy, auraRadius,
                intArrayOf(0x66FFE2AC, 0x489E6CE8, 0x20603C96, 0x001D1434),
                floatArrayOf(0f, 0.34f, 0.68f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyFloorGlowPaint.shader = RadialGradient(
                cx, floorCenterY, floorGlowRadius,
                intArrayOf(0x52B784FF, 0x2C7C4EC2, 0x00181229),
                floatArrayOf(0f, 0.52f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyHorizonPaint.shader = LinearGradient(
                0f, horizonPxY, targetW.toFloat(), horizonPxY,
                intArrayOf(0x00F6C892, 0x55D4A0FF, 0xC8FFE7BA.toInt(), 0x55D4A0FF, 0x00F6C892),
                floatArrayOf(0f, 0.22f, 0.5f, 0.78f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyBeamPaint.shader = LinearGradient(
                cx, 0f, cx, horizonPxY + 20f * scaleY,
                intArrayOf(0x00FFE4AA, 0x1EFFE4AA, 0x28CFA2FF, 0x00CFA2FF),
                floatArrayOf(0f, 0.22f, 0.72f, 1.0f),
                Shader.TileMode.CLAMP
            )

            lobbyPadPaint.shader = LinearGradient(
                0f, (daisTopY - 12f) * scaleY, 0f, (daisTopY + 12f) * scaleY,
                intArrayOf(0xFF33264F.toInt(), 0xFF1E1633.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }

        // Smooth atmospheric sky
        canvas.drawRect(0f, 0f, targetW.toFloat(), horizonPxY + 2f, lobbySkyPaint)

        // Subtle soft stage wash beams behind the central Dragon
        workPath.reset()
        workPath.moveTo(cx - 46f * scaleX, 0f)
        workPath.lineTo(cx + 46f * scaleX, 0f)
        workPath.lineTo(cx + 128f * scaleX, horizonPxY + 8f * scaleY)
        workPath.lineTo(cx - 128f * scaleX, horizonPxY + 8f * scaleY)
        workPath.close()
        canvas.drawPath(workPath, lobbyBeamPaint)

        // Soft radiant center halo behind the Dragon
        val pulse = 0.94f + 0.06f * sin(animTime * 1.8f)
        lobbyAuraPaint.alpha = (255 * pulse).toInt().coerceIn(210, 255)
        canvas.drawCircle(cx, auraCy, auraRadius, lobbyAuraPaint)

        // Smooth perspective stage floor
        canvas.drawRect(0f, horizonPxY, targetW.toFloat(), targetH.toFloat(), lobbyFloorPaint)

        // Soft floor reflection bloom beneath the Dragon
        canvas.save()
        canvas.scale(1f, 0.34f, cx, floorCenterY)
        canvas.drawCircle(cx, floorCenterY, floorGlowRadius, lobbyFloorGlowPaint)
        canvas.restore()

        // Smooth luminous horizon transition seam
        canvas.drawRect(
            0f,
            horizonPxY - 2.2f * scaleY,
            targetW.toFloat(),
            horizonPxY + 2.2f * scaleY,
            lobbyHorizonPaint
        )

        // Subtle smooth elliptical lobby platform ring grounding the Dragon
        val padCy = (daisTopY - 2f) * scaleY
        val padRx = 56f * scaleX
        val padRy = 11.5f * scaleY

        // Soft ambient rim shadow under platform disc
        fillPaint.color = 0x550C0816
        shadowRectF.set(cx - padRx * 1.07f, padCy - padRy * 0.9f, cx + padRx * 1.07f, padCy + padRy * 1.25f)
        canvas.drawOval(shadowRectF, fillPaint)

        // Smooth disc fill
        shadowRectF.set(cx - padRx, padCy - padRy, cx + padRx, padCy + padRy)
        canvas.drawOval(shadowRectF, lobbyPadPaint)

        // Outer soft violet-gold rim stroke
        strokePaint.color = 0xAA9E7BE0.toInt()
        strokePaint.strokeWidth = 1.6f * scaleY
        canvas.drawOval(shadowRectF, strokePaint)

        // Inner warm golden stage ring
        shadowRectF.set(cx - padRx * 0.78f, padCy - padRy * 0.72f, cx + padRx * 0.78f, padCy + padRy * 0.72f)
        strokePaint.color = 0x88FFD56B.toInt()
        strokePaint.strokeWidth = 1.2f * scaleY
        canvas.drawOval(shadowRectF, strokePaint)
    }

    private fun drawLobbyDragon25D(
        canvas: Canvas,
        engine: GameEngine,
        scaleX: Float,
        scaleY: Float,
        centerX: Float,
        daisTopY: Float,
        dragonYawRad: Float? = null
    ) {
        // Multi-layer realistic ground contact shadow on top of the 2.5D hero podium
        val cx = centerX * scaleX
        val cy = (daisTopY - 3f) * scaleY
        fillPaint.color = 0x550C0A12
        shadowRectF.set(cx - 34f * scaleX, cy - 5.5f * scaleY, cx + 34f * scaleX, cy + 6.5f * scaleY)
        canvas.drawOval(shadowRectF, fillPaint)
        fillPaint.color = 0x990A0810.toInt()
        shadowRectF.set(cx - 22f * scaleX, cy - 3.2f * scaleY, cx + 22f * scaleX, cy + 3.8f * scaleY)
        canvas.drawOval(shadowRectF, fillPaint)

        // Subtle warm fire shimmer at mouth during idle breathing cycle, rotated with dragon yaw
        val effectiveYaw = dragonYawRad ?: VoxelDragonRasterizer.HERO_YAW
        if (engine.dragonModel.jaw > 0.15f && cos(effectiveYaw) > -0.35f) {
            val mouthShiftX = 28f * sin(effectiveYaw)
            drawSoftGlow25D(
                canvas,
                (centerX + mouthShiftX) * scaleX,
                (daisTopY - 62f) * scaleY,
                24f * scaleX,
                PixelPalette.FIRE_YELLOW,
                (92f * ((cos(effectiveYaw) + 0.35f) / 1.35f).coerceIn(0.25f, 1f)).toInt()
            )
        }

        // High-res 192x152 3D Red Dragon centered cleanly on the podium
        val hiPixels = dragonRasterizer.rasterizeHighRes(
            model = engine.dragonModel,
            facingRight = true,
            heroThreeQuarter = true,
            customYawRad = dragonYawRad
        )
        hiDragonBitmap.setPixels(
            hiPixels, 0, VoxelDragonRasterizer.HI_W, 0, 0,
            VoxelDragonRasterizer.HI_W, VoxelDragonRasterizer.HI_H
        )
        val vx = centerX - 96f
        val vy = daisTopY - 134f
        dstRectF.set(
            vx = vx, vy = vy, vw = 192f, vh = 152f,
            camX = 0f, camY = 0f, scaleX = scaleX, scaleY = scaleY
        )
        canvas.drawBitmap(hiDragonBitmap, dragonHiSrcRect, dstRectF, dragonBitmapPaint)
    }

    private fun drawParallelogramTop(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        dx: Float,
        dy: Float,
        colorLit: Int,
        colorDetail: Int
    ) {
        workPath.reset()
        workPath.moveTo(x, y)
        workPath.lineTo(x + dx, y + dy)
        workPath.lineTo(x + w + dx, y + dy)
        workPath.lineTo(x + w, y)
        workPath.close()
        fillPaint.color = colorLit
        canvas.drawPath(workPath, fillPaint)

        // Subtle stepped top-face detail band for Minecraft surface richness
        workPath.reset()
        workPath.moveTo(x + w * 0.25f, y + dy * 0.35f)
        workPath.lineTo(x + w * 0.25f + dx * 0.45f, y + dy * 0.80f)
        workPath.lineTo(x + w * 0.78f + dx * 0.45f, y + dy * 0.80f)
        workPath.lineTo(x + w * 0.78f, y + dy * 0.35f)
        workPath.close()
        fillPaint.color = colorDetail
        canvas.drawPath(workPath, fillPaint)

        // Crisp subtle bevel edge
        strokePaint.color = 0x55140C1C
        strokePaint.strokeWidth = 1f
        canvas.drawLine(x, y, x + dx, y + dy, strokePaint)
        canvas.drawLine(x + dx, y + dy, x + w + dx, y + dy, strokePaint)
    }

    private fun drawParallelogramRight(
        canvas: Canvas,
        x: Float,
        y: Float,
        h: Float,
        dx: Float,
        dy: Float,
        colorShade: Int,
        colorDeep: Int
    ) {
        workPath.reset()
        workPath.moveTo(x, y)
        workPath.lineTo(x + dx, y + dy)
        workPath.lineTo(x + dx, y + h + dy)
        workPath.lineTo(x, y + h)
        workPath.close()
        fillPaint.color = colorShade
        canvas.drawPath(workPath, fillPaint)

        // Lower half slightly deeper shade for 2.5D Minecraft ambient depth
        workPath.reset()
        workPath.moveTo(x, y + h * 0.45f)
        workPath.lineTo(x + dx, y + h * 0.45f + dy)
        workPath.lineTo(x + dx, y + h + dy)
        workPath.lineTo(x, y + h)
        workPath.close()
        fillPaint.color = colorDeep
        canvas.drawPath(workPath, fillPaint)

        strokePaint.color = 0x66140C1C
        strokePaint.strokeWidth = 1f
        canvas.drawLine(x + dx, y + dy, x + dx, y + h + dy, strokePaint)
        canvas.drawLine(x, y + h, x + dx, y + h + dy, strokePaint)
    }

    private fun drawExtrudedBox25D(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        dx: Float,
        dy: Float,
        frontColor: Int,
        topColor: Int,
        sideColor: Int
    ) {
        // Top face
        workPath.reset()
        workPath.moveTo(x, y)
        workPath.lineTo(x + dx, y + dy)
        workPath.lineTo(x + w + dx, y + dy)
        workPath.lineTo(x + w, y)
        workPath.close()
        fillPaint.color = topColor
        canvas.drawPath(workPath, fillPaint)

        // Right face
        workPath.reset()
        workPath.moveTo(x + w, y)
        workPath.lineTo(x + w + dx, y + dy)
        workPath.lineTo(x + w + dx, y + h + dy)
        workPath.lineTo(x + w, y + h)
        workPath.close()
        fillPaint.color = sideColor
        canvas.drawPath(workPath, fillPaint)

        // Front face
        fillPaint.color = frontColor
        canvas.drawRect(x, y, x + w, y + h, fillPaint)
    }

    private fun drawSoftGlow25D(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        glowColor: Int,
        maxAlpha: Int
    ) {
        if (radius <= 1f || maxAlpha <= 0) return
        val rgb = glowColor and 0x00FFFFFF
        fillPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf((maxAlpha shl 24) or rgb, ((maxAlpha / 3) shl 24) or rgb, 0x00000000),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, fillPaint)
        fillPaint.shader = null
    }

    private fun RectF.set(
        vx: Float,
        vy: Float,
        vw: Float,
        vh: Float,
        camX: Float,
        camY: Float,
        scaleX: Float,
        scaleY: Float
    ) {
        left = (vx - camX) * scaleX
        top = (vy - camY) * scaleY
        right = (vx + vw - camX) * scaleX
        bottom = (vy + vh - camY) * scaleY
    }

    // -------------------------------------------------------------------------
    // SOFTWARE BUFFER PIPELINE (Preserved for deterministic unit tests)
    // -------------------------------------------------------------------------

    fun renderToBuffer(engine: GameEngine, targetWidth: Int, targetHeight: Int, allocateBitmap: Boolean = false): IntArray {
        updateVirtualWidth(targetWidth, targetHeight, allocateBitmap = allocateBitmap)

        val shakeX = if (engine.screenShakeTimer > 0f) {
            ((engine.animTime * 90f).toInt() % 3) - 1
        } else 0
        val camX = engine.cameraX.roundToInt() + shakeX
        val camY = engine.cameraY.roundToInt()

        drawSkyAndSun(camX, engine.animTime)
        drawClouds(camX, engine.animTime)
        drawJaggedMountains(
            scrollX = (camX * 0.16f).roundToInt(),
            baseY = 150,
            period = 96,
            baseHeight = 56,
            litColor = PixelPalette.MTN_FAR_LIT,
            shadeColor = PixelPalette.MTN_FAR_SHADE,
            snowLit = PixelPalette.MTN_FAR_SNOW_LIT,
            snowShade = PixelPalette.MTN_FAR_SNOW_SHADE,
            snowThreshold = 15,
            rimHighlight = false
        )
        drawJaggedMountains(
            scrollX = (camX * 0.34f).roundToInt(),
            baseY = 166,
            period = 72,
            baseHeight = 40,
            litColor = PixelPalette.MTN_MID_LIT,
            shadeColor = PixelPalette.MTN_MID_SHADE,
            snowLit = PixelPalette.MTN_MID_RIM,
            snowShade = PixelPalette.MTN_MID_SHADE,
            snowThreshold = 3,
            rimHighlight = true
        )
        drawHillsAndTrees(scrollX = (camX * 0.60f).roundToInt())
        drawWorldGlows(engine, camX, camY)
        drawTiles(engine, camX, camY)
        drawFinishLine(engine, camX, camY)
        drawSlimes(engine, camX, camY)
        drawDragonKing(engine, camX, camY)
        drawParticles(engine, camX, camY)

        return pixelBuffer
    }

    fun renderLobbyToBuffer(engine: GameEngine, targetWidth: Int, targetHeight: Int, allocateBitmap: Boolean = false): IntArray {
        updateVirtualWidth(targetWidth, targetHeight, allocateBitmap = allocateBitmap)

        val centerX = virtualWidth / 2
        val daisTopY = 144
        drawSmoothLobbyStageToBuffer(centerX, daisTopY)
        drawLobbyDragon(engine, centerX, daisTopY)

        return pixelBuffer
    }

    private fun drawSmoothLobbyStageToBuffer(centerX: Int, daisTopY: Int) {
        val horizonY = 122
        for (y in 0 until virtualHeight) {
            val rowCol = if (y < horizonY) {
                val t = y.toFloat() / horizonY.toFloat()
                when {
                    t < 0.28f -> lerpArgb(0xFF130F28.toInt(), 0xFF231942.toInt(), t / 0.28f)
                    t < 0.62f -> lerpArgb(0xFF231942.toInt(), 0xFF5D3A6A.toInt(), (t - 0.28f) / 0.34f)
                    else -> lerpArgb(0xFF5D3A6A.toInt(), 0xFFEBB988.toInt(), (t - 0.62f) / 0.38f)
                }
            } else {
                val t = (y - horizonY).toFloat() / (virtualHeight - horizonY).coerceAtLeast(1).toFloat()
                lerpArgb(0xFF2F2147.toInt(), 0xFF100C1C.toInt(), t)
            }
            val rowOffset = y * virtualWidth
            for (x in 0 until virtualWidth) {
                pixelBuffer[rowOffset + x] = rowCol
            }
        }
        drawRadialPixelGlow(centerX, daisTopY - 46, 72, 0xFFE8B4FF.toInt(), 48)
    }

    private fun lerpArgb(c0: Int, c1: Int, tRaw: Float): Int {
        val t = tRaw.coerceIn(0f, 1f)
        val a = ((c0 ushr 24) and 0xFF) + (((c1 ushr 24) and 0xFF) - ((c0 ushr 24) and 0xFF)) * t
        val r = ((c0 ushr 16) and 0xFF) + (((c1 ushr 16) and 0xFF) - ((c0 ushr 16) and 0xFF)) * t
        val g = ((c0 ushr 8) and 0xFF) + (((c1 ushr 8) and 0xFF) - ((c0 ushr 8) and 0xFF)) * t
        val b = (c0 and 0xFF) + ((c1 and 0xFF) - (c0 and 0xFF)) * t
        return (a.roundToInt() shl 24) or (r.roundToInt() shl 16) or (g.roundToInt() shl 8) or b.roundToInt()
    }

    private fun drawLobbyDragon(engine: GameEngine, centerX: Int, daisTopY: Int) {
        val scale = 4
        val scratchW = VoxelDragonRasterizer.SCRATCH_W
        val scratchH = VoxelDragonRasterizer.SCRATCH_H
        val scratch = dragonRasterizer.rasterizeToScratch(engine.dragonModel, facingRight = true)

        for (dx in -24..24) {
            val alpha = if (abs(dx) < 16) 125 else 75
            blendPixel(centerX + dx, daisTopY, PixelPalette.OUTLINE, alpha)
            blendPixel(centerX + dx, daisTopY + 1, PixelPalette.OUTLINE, alpha / 2)
        }

        val drawX = centerX - (24 * scale)
        val drawY = daisTopY - (33 * scale)

        if (engine.dragonModel.jaw > 0.15f) {
            val mouthX = centerX + 24
            val mouthY = daisTopY - 62
            drawRadialPixelGlow(mouthX, mouthY, 20, PixelPalette.FIRE_YELLOW, 76)
        }

        for (sy in 0 until scratchH) {
            val srcRow = sy * scratchW
            val dstBaseY = drawY + sy * scale
            for (sx in 0 until scratchW) {
                val col = scratch[srcRow + sx]
                if (col == 0) continue
                val dstBaseX = drawX + sx * scale
                fillRect(dstBaseX, dstBaseY, scale, scale, col)
            }
        }
    }

    private fun drawSkyAndSun(camX: Int, animTime: Float) {
        val bands = PixelPalette.SKY_BANDS
        val bandH = (virtualHeight / bands.size).coerceAtLeast(1)
        for (y in 0 until virtualHeight) {
            val idx = (y / bandH).coerceAtMost(bands.lastIndex)
            val nextIdx = (idx + 1).coerceAtMost(bands.lastIndex)
            val localY = y % bandH
            val rowOffset = y * virtualWidth
            val baseColor = bands[idx]
            if (localY >= bandH - 2 && idx != nextIdx) {
                val nextColor = bands[nextIdx]
                for (x in 0 until virtualWidth) {
                    pixelBuffer[rowOffset + x] = if (((x + y) and 1) == 0) nextColor else baseColor
                }
            } else {
                pixelBuffer.fill(baseColor, rowOffset, rowOffset + virtualWidth)
            }
        }

        val starScroll = (camX * 0.03f).roundToInt()
        for (i in 0 until 16) {
            val sx = Math.floorMod(i * 47 + 19 - starScroll, virtualWidth)
            val sy = (i * 23 + 7) % 52
            val twinkle = sin(animTime * 2.5f + i * 1.7f)
            if (twinkle > 0.1f) {
                val alpha = if (twinkle > 0.65f) 210 else 110
                blendPixel(sx, sy, PixelPalette.CLOUD_HIGHLIGHT, alpha)
            }
        }

        val sunCx = virtualWidth - 64 - ((camX * 0.04f).roundToInt() % 36)
        val sunCy = 32
        drawRadialPixelGlow(sunCx, sunCy, radius = 32, glowColor = PixelPalette.SUN_GLOW_WARM, maxAlpha = 88)
        drawRadialPixelGlow(sunCx, sunCy, radius = 18, glowColor = PixelPalette.SUN_INNER, maxAlpha = 115)

        for (dy in -10..10) {
            for (dx in -10..10) {
                val d2 = dx * dx + dy * dy
                if (d2 <= 104) {
                    val col = when {
                        d2 <= 38 -> PixelPalette.SUN_CORE
                        d2 <= 74 -> PixelPalette.SUN_INNER
                        else -> PixelPalette.SUN_HALO
                    }
                    setPixel(sunCx + dx, sunCy + dy, col)
                }
            }
        }
    }

    private fun drawClouds(camX: Int, animTime: Float) {
        val drift = (animTime * 5f).roundToInt()
        val scroll = (camX * 0.11f).roundToInt() + drift
        val span = virtualWidth + 96
        val positions = intArrayOf(24, 136, 252, 358)
        val heights = intArrayOf(18, 36, 14, 28)
        for (i in positions.indices) {
            val sx = Math.floorMod(positions[i] - scroll, span) - 36
            blitSprite(SpriteAtlas.cloudSmall, sx, heights[i], flipX = (i % 2 == 1))
        }
    }

    private fun drawJaggedMountains(
        scrollX: Int,
        baseY: Int,
        period: Int,
        baseHeight: Int,
        litColor: Int,
        shadeColor: Int,
        snowLit: Int,
        snowShade: Int,
        snowThreshold: Int,
        rimHighlight: Boolean
    ) {
        val half = period / 2
        for (x in 0 until virtualWidth) {
            val wx = x + scrollX
            val peakIdx = Math.floorDiv(wx, period)
            val phase = Math.floorMod(wx, period)
            val peakVar = ((peakIdx * 37) and 0x7) * 3 - 8
            val peakH = (baseHeight + peakVar).coerceAtLeast(22)
            val distFromPeak = abs(phase - half)
            val crag = (((wx * 13 + peakIdx * 7) and 3) - 1)
            val slopeHeight = peakH - (distFromPeak * peakH) / half + crag
            val h = slopeHeight.coerceIn(6, peakH + 4)

            val topY = (baseY - h).coerceAtLeast(16)
            val bottomY = baseY.coerceAtMost(virtualHeight - 1)
            val isLitSide = phase <= half

            for (y in topY..bottomY) {
                val depthFromTop = y - topY
                val snowJitter = if ((wx and 3) == 0) 2 else 0
                val color = when {
                    rimHighlight && depthFromTop < 2 && isLitSide -> snowLit
                    !rimHighlight && depthFromTop < snowThreshold + snowJitter -> {
                        if (isLitSide) snowLit else snowShade
                    }
                    isLitSide -> litColor
                    else -> shadeColor
                }
                pixelBuffer[y * virtualWidth + x] = color
            }
        }
    }

    private fun drawHillsAndTrees(scrollX: Int) {
        val hillPeriod = 128
        for (x in 0 until virtualWidth) {
            val wx = x + scrollX
            val hillIdx = Math.floorDiv(wx, hillPeriod)
            val phase = Math.floorMod(wx, hillPeriod)
            val norm = (phase - hillPeriod / 2).toFloat() / (hillPeriod / 2f)
            val amp = 18f + (Math.floorMod(hillIdx * 5, 3) * 4f)
            val h = ((1f - norm * norm) * amp).toInt()
            val topY = (166 - h).coerceIn(128, virtualHeight - 1)
            for (y in topY until virtualHeight) {
                val depth = y - topY
                pixelBuffer[y * virtualWidth + x] = when {
                    depth == 0 -> PixelPalette.HILL_HIGHLIGHT
                    depth < 4 -> PixelPalette.HILL_TOP
                    depth < 14 -> PixelPalette.HILL_BODY
                    else -> PixelPalette.HILL_DEEP
                }
            }
        }

        val treeStep = 68
        val firstTree = ((scrollX - 28) / treeStep) * treeStep
        var tx = firstTree
        while (tx < scrollX + virtualWidth + 28) {
            val screenX = tx - scrollX
            val idx = Math.floorDiv(tx, treeStep)
            val hillIdx = Math.floorDiv(tx + 8, hillPeriod)
            val phase = Math.floorMod(tx + 8, hillPeriod)
            val norm = (phase - hillPeriod / 2).toFloat() / (hillPeriod / 2f)
            val amp = 18f + (Math.floorMod(hillIdx * 5, 3) * 4f)
            val hillTopY = (166 - ((1f - norm * norm) * amp).toInt()).coerceIn(128, virtualHeight - 1)

            when (Math.floorMod(idx, 4)) {
                0 -> blitSprite(SpriteAtlas.treePine, screenX, hillTopY - 23)
                1 -> blitSprite(SpriteAtlas.treeOak, screenX, hillTopY - 19)
                2 -> blitSprite(SpriteAtlas.bush, screenX, hillTopY - 6)
                else -> blitSprite(SpriteAtlas.treePine, screenX, hillTopY - 22, flipX = true)
            }
            tx += treeStep
        }
    }

    private fun drawWorldGlows(engine: GameEngine, camX: Int, camY: Int) {
        val ts = GameConstants.TILE_SIZE
        val startCol = (camX / ts - 1).coerceAtLeast(0)
        val endCol = ((camX + virtualWidth) / ts + 1).coerceAtMost(engine.levelCols - 1)

        for (r in 0 until engine.levelRows) {
            val cy = r * ts + 8 - camY
            for (c in startCol..endCol) {
                val tile = engine.grid[r][c]
                val cx = c * ts + 8 - camX
                if (tile == TileType.GEM) {
                    val pulse = 0.78f + 0.22f * sin(engine.animTime * 4.5f + c * 0.9f)
                    drawRadialPixelGlow(cx, cy - 2, 11, PixelPalette.GEM_LIGHT, (68 * pulse).toInt())
                } else if (tile == TileType.BRAZIER_ON) {
                    val flicker = 0.8f + 0.2f * sin(engine.animTime * 16f + c)
                    drawRadialPixelGlow(cx, cy - 5, 18, PixelPalette.FIRE_ORANGE, (96 * flicker).toInt())
                } else if (tile == TileType.GOAL) {
                    val pulse = 0.75f + 0.25f * sin(engine.animTime * 3.5f)
                    drawRadialPixelGlow(cx, cy - 3, 20, PixelPalette.SHRINE_GLOW, (95 * pulse).toInt())
                }
            }
        }
    }

    private fun drawTiles(engine: GameEngine, camX: Int, camY: Int) {
        val ts = GameConstants.TILE_SIZE
        val startCol = (camX / ts - 1).coerceAtLeast(0)
        val endCol = ((camX + virtualWidth) / ts + 1).coerceAtMost(engine.levelCols - 1)
        val frameTick = (engine.animTime * 7f).toInt()

        for (r in 0 until engine.levelRows) {
            val sy = r * ts - camY
            for (c in startCol..endCol) {
                val tile = engine.grid[r][c]
                if (tile == TileType.EMPTY) continue
                val sx = c * ts - camX
                val sprite = when (tile) {
                    TileType.GRASS_TOP -> SpriteAtlas.tileGrassTop
                    TileType.DIRT -> SpriteAtlas.tileDirt
                    TileType.STONE -> SpriteAtlas.tileStone
                    TileType.MOSS_STONE -> SpriteAtlas.tileMossStone
                    TileType.CRATE -> SpriteAtlas.tileCrate
                    TileType.SPIKE -> SpriteAtlas.tileSpike
                    TileType.BRAZIER_OFF -> SpriteAtlas.tileBrazierOff
                    TileType.BRAZIER_ON -> if ((frameTick + c) % 2 == 0) SpriteAtlas.tileBrazierOn1 else SpriteAtlas.tileBrazierOn2
                    TileType.GEM -> if ((frameTick + c) % 3 == 0) SpriteAtlas.tileGem2 else SpriteAtlas.tileGem1
                    TileType.CHECKPOINT_OFF -> SpriteAtlas.tileCheckpointOff
                    TileType.CHECKPOINT_ON -> SpriteAtlas.tileCheckpointOn
                    TileType.GOAL -> SpriteAtlas.tileGoalShrine
                    TileType.EMPTY -> null
                }
                if (sprite != null) {
                    blitSprite(sprite, sx, sy)
                }
            }
        }
    }

    private fun drawFinishLine(engine: GameEngine, camX: Int, camY: Int) {
        val lineX = engine.finishLineX.roundToInt() - camX
        if (lineX < -24 || lineX > virtualWidth + 24) return

        val topY = 18 - camY
        val bottomY = (engine.levelRows - 2) * GameConstants.TILE_SIZE - camY
        val pulse = 0.72f + 0.28f * sin(engine.animTime * 4.5f)

        drawRadialPixelGlow(lineX, topY + 6, 14, PixelPalette.DRAGON_GOLD_LIGHT, (96 * pulse).toInt())
        for (y in topY until bottomY) {
            val checker = ((y / 4) and 1) == 0
            val beamColor = if (checker) PixelPalette.DRAGON_GOLD_HIGHLIGHT else PixelPalette.SHRINE_GLOW
            blendPixel(lineX - 1, y, beamColor, if (checker) 165 else 95)
            setPixel(lineX, y, PixelPalette.OUTLINE)
            setPixel(lineX + 1, y, if (checker) PixelPalette.CLOUD_HIGHLIGHT else PixelPalette.OUTLINE)
            setPixel(lineX + 2, y, if (checker) PixelPalette.OUTLINE else PixelPalette.DRAGON_GOLD_LIGHT)
            setPixel(lineX + 3, y, PixelPalette.OUTLINE)
        }

        for (dy in -3..2) {
            for (dx in -1..4) {
                val edge = dy == -3 || dy == 2 || dx == -1 || dx == 4
                val c = when {
                    edge -> PixelPalette.OUTLINE
                    dy <= -1 && dx <= 1 -> PixelPalette.DRAGON_GOLD_HIGHLIGHT
                    else -> PixelPalette.DRAGON_GOLD_LIGHT
                }
                setPixel(lineX + dx, topY + dy, c)
            }
        }

        val wave = if (((engine.animTime * 6f).toInt() and 1) == 0) 0 else 1
        val flagW = 14
        val flagH = 9
        for (fy in 0 until flagH) {
            val rowLen = flagW - (fy / 3)
            for (fx in 0 until rowLen) {
                val wy = topY + 3 + fy + (if (fx > 6) wave else 0)
                val wx = lineX + 3 + fx
                val isBorder = fy == 0 || fy == flagH - 1 || fx == rowLen - 1
                val isCheck = ((fx / 3) + (fy / 3)) and 1 == 0
                val c = when {
                    isBorder -> PixelPalette.OUTLINE
                    fx < 4 -> if (isCheck) PixelPalette.CLOUD_HIGHLIGHT else PixelPalette.OUTLINE
                    fy in 3..5 -> PixelPalette.DRAGON_GOLD_LIGHT
                    else -> PixelPalette.DRAGON_SCALE_MID
                }
                setPixel(wx, wy, c)
            }
        }
    }

    private fun drawSlimes(engine: GameEngine, camX: Int, camY: Int) {
        val frame = ((engine.animTime * 5f).toInt() % 2)
        val sprite = if (frame == 0) SpriteAtlas.slime1 else SpriteAtlas.slime2
        for (slime in engine.slimes) {
            if (!slime.alive) continue
            val sx = slime.x.roundToInt() - camX - 1
            val sy = slime.y.roundToInt() - camY
            blitSprite(sprite, sx, sy, flipX = slime.vx < 0f)
        }
    }

    private fun drawDragonKing(engine: GameEngine, camX: Int, camY: Int) {
        if (engine.isDead) return

        if (engine.onGround) {
            val shadowX = engine.dragonX.roundToInt() - camX + 1
            val shadowY = (engine.dragonY + GameConstants.DRAGON_HEIGHT).roundToInt() - camY
            for (dx in 0 until 10) {
                blendPixel(shadowX + dx, shadowY, PixelPalette.OUTLINE, 95)
            }
        }

        if (engine.invulnTimer > 0f && ((engine.animTime * 18f).toInt() % 2 == 0)) {
            return
        }

        val isFireBlast = engine.fireTimer > 0f
        val isMouthOpen = isFireBlast || engine.ambientMouthOpen
        engine.dragonModel.mouthOffsetPx(engine.facingRight, mouthOffsetScratch)
        val mouthScreenX = (engine.dragonX + mouthOffsetScratch[0]).roundToInt() - camX
        val mouthScreenY = (engine.dragonY + mouthOffsetScratch[1]).roundToInt() - camY

        if (isFireBlast) {
            drawRadialPixelGlow(mouthScreenX, mouthScreenY, 17, PixelPalette.FIRE_ORANGE, 102)
        } else if (isMouthOpen) {
            drawRadialPixelGlow(mouthScreenX, mouthScreenY, 8, PixelPalette.FIRE_YELLOW, 52)
        }

        dragonRasterizer.renderDragon(
            model = engine.dragonModel,
            facingRight = engine.facingRight,
            hitboxScreenX = engine.dragonX.roundToInt() - camX,
            hitboxScreenY = engine.dragonY.roundToInt() - camY,
            hitboxWidth = GameConstants.DRAGON_WIDTH.roundToInt(),
            hitboxHeight = GameConstants.DRAGON_HEIGHT.roundToInt(),
            destBuffer = pixelBuffer,
            destWidth = virtualWidth,
            destHeight = virtualHeight
        )
    }

    private fun drawParticles(engine: GameEngine, camX: Int, camY: Int) {
        for (i in engine.particles.indices) {
            val p = engine.particles[i]
            if (!p.active) continue
            if (p.kind == ParticleKind.FLAME && (i and 1) == 0) {
                val px = p.x.roundToInt() - camX
                val py = p.y.roundToInt() - camY
                val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
                val alpha = ((1f - progress) * 64f).toInt().coerceIn(0, 68)
                if (alpha > 8) {
                    drawRadialPixelGlow(px + 1, py + 1, 8, PixelPalette.FIRE_ORANGE, alpha)
                }
            } else if (p.kind == ParticleKind.AMBIENT_SPARK) {
                val px = p.x.roundToInt() - camX
                val py = p.y.roundToInt() - camY
                val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
                val alpha = ((1f - progress) * 48f).toInt().coerceIn(0, 50)
                if (alpha > 6) {
                    drawRadialPixelGlow(px, py, 5, PixelPalette.FIRE_YELLOW, alpha)
                }
            }
        }

        for (p in engine.particles) {
            if (!p.active) continue
            val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
            val px = p.x.roundToInt() - camX
            val py = p.y.roundToInt() - camY
            if (p.kind == ParticleKind.SMOKE) {
                blendRect(px, py, p.size, p.size, PixelPalette.FIRE_SMOKE, ((1f - progress) * 145).toInt())
            } else {
                val color = when (p.kind) {
                    ParticleKind.FLAME -> when {
                        progress < 0.16f -> PixelPalette.FIRE_WHITE
                        progress < 0.38f -> PixelPalette.FIRE_YELLOW
                        progress < 0.68f -> PixelPalette.FIRE_ORANGE
                        progress < 0.86f -> PixelPalette.FIRE_RED
                        else -> PixelPalette.FIRE_CRIMSON
                    }
                    ParticleKind.AMBIENT_SPARK -> when {
                        progress < 0.35f -> PixelPalette.FIRE_WHITE
                        progress < 0.72f -> PixelPalette.FIRE_YELLOW
                        else -> PixelPalette.FIRE_ORANGE
                    }
                    ParticleKind.SPARK -> if (progress < 0.5f) PixelPalette.FIRE_YELLOW else PixelPalette.FIRE_ORANGE
                    ParticleKind.WOOD_ASH -> if (progress < 0.45f) PixelPalette.WOOD_LIGHT else PixelPalette.WOOD_DARK
                    ParticleKind.SMOKE -> PixelPalette.FIRE_SMOKE
                }
                fillRect(px, py, p.size, p.size, color)
            }
        }
    }

    private fun drawRadialPixelGlow(cx: Int, cy: Int, radius: Int, glowColor: Int, maxAlpha: Int) {
        if (maxAlpha <= 0 || radius <= 0) return
        val rSq = radius * radius
        val minY = maxOf(0, cy - radius)
        val maxY = minOf(virtualHeight - 1, cy + radius)
        val minX = maxOf(0, cx - radius)
        val maxX = minOf(virtualWidth - 1, cx + radius)
        if (minX > maxX || minY > maxY) return

        val gr = (glowColor ushr 16) and 0xFF
        val gg = (glowColor ushr 8) and 0xFF
        val gb = glowColor and 0xFF

        for (y in minY..maxY) {
            val dy = y - cy
            val dy2 = dy * dy
            val rowOffset = y * virtualWidth
            for (x in minX..maxX) {
                val dx = x - cx
                val d2 = dx * dx + dy2
                if (d2 >= rSq) continue
                val norm = 1f - (d2.toFloat() / rSq.toFloat())
                val quantized = ((norm * norm * 5f).toInt() / 5f)
                val alpha = (maxAlpha * quantized).toInt()
                if (alpha <= 2) continue

                val dst = pixelBuffer[rowOffset + x]
                val dr = (dst ushr 16) and 0xFF
                val dg = (dst ushr 8) and 0xFF
                val db = dst and 0xFF
                val inv = 255 - alpha
                val nr = ((dr * inv + gr * alpha) ushr 8).coerceAtMost(255)
                val ng = ((dg * inv + gg * alpha) ushr 8).coerceAtMost(255)
                val nb = ((db * inv + gb * alpha) ushr 8).coerceAtMost(255)
                pixelBuffer[rowOffset + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
    }

    private fun blitSprite(sprite: PixelSprite, destX: Int, destY: Int, flipX: Boolean = false) {
        if (destX + sprite.width <= 0 || destX >= virtualWidth || destY + sprite.height <= 0 || destY >= virtualHeight) {
            return
        }
        val startY = maxOf(0, -destY)
        val endY = minOf(sprite.height, virtualHeight - destY)
        val startX = maxOf(0, -destX)
        val endX = minOf(sprite.width, virtualWidth - destX)

        val srcPixels = sprite.pixels
        val sw = sprite.width
        for (sy in startY until endY) {
            val dstRow = (destY + sy) * virtualWidth
            val srcRow = sy * sw
            for (sx in startX until endX) {
                val srcCol = if (flipX) (sw - 1 - sx) else sx
                val color = srcPixels[srcRow + srcCol]
                if (color != PixelPalette.TRANSPARENT) {
                    pixelBuffer[dstRow + destX + sx] = color
                }
            }
        }
    }

    private fun fillRect(x: Int, y: Int, w: Int, h: Int, color: Int) {
        val startX = maxOf(0, x)
        val endX = minOf(virtualWidth, x + w)
        val startY = maxOf(0, y)
        val endY = minOf(virtualHeight, y + h)
        if (startX >= endX || startY >= endY) return
        for (py in startY until endY) {
            pixelBuffer.fill(color, py * virtualWidth + startX, py * virtualWidth + endX)
        }
    }

    private fun blendRect(x: Int, y: Int, w: Int, h: Int, color: Int, alpha: Int) {
        if (alpha <= 0) return
        val startX = maxOf(0, x)
        val endX = minOf(virtualWidth, x + w)
        val startY = maxOf(0, y)
        val endY = minOf(virtualHeight, y + h)
        for (py in startY until endY) {
            for (px in startX until endX) {
                blendPixel(px, py, color, alpha)
            }
        }
    }

    private fun blendPixel(x: Int, y: Int, color: Int, alpha: Int) {
        if (x !in 0 until virtualWidth || y !in 0 until virtualHeight || alpha <= 0) return
        val a = alpha.coerceIn(0, 255)
        val inv = 255 - a
        val idx = y * virtualWidth + x
        val dst = pixelBuffer[idx]
        val sr = (color ushr 16) and 0xFF
        val sg = (color ushr 8) and 0xFF
        val sb = color and 0xFF
        val dr = (dst ushr 16) and 0xFF
        val dg = (dst ushr 8) and 0xFF
        val db = dst and 0xFF
        val nr = ((dr * inv + sr * a) ushr 8).coerceAtMost(255)
        val ng = ((dg * inv + sg * a) ushr 8).coerceAtMost(255)
        val nb = ((db * inv + sb * a) ushr 8).coerceAtMost(255)
        pixelBuffer[idx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    private fun setPixel(x: Int, y: Int, color: Int) {
        if (x in 0 until virtualWidth && y in 0 until virtualHeight) {
            pixelBuffer[y * virtualWidth + x] = color
        }
    }
}
