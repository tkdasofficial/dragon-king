package com.dragonking.android.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.settings.AntiAliasingMode
import com.dragonking.android.settings.BloomLevel
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.LightingTier
import com.dragonking.android.settings.ParticleTier
import com.dragonking.android.settings.ReflectionQuality
import com.dragonking.android.settings.TextureQualityTier
import kotlin.math.PI
import kotlin.math.cos

/**
 * Crisp static/remembered 3D voxel portrait of Red Dragon using the real [VoxelDragonRasterizer].
 * Used inside 16:9 Character Selection cards and Inventory item thumbnails.
 */
@Composable
fun RedDragonVoxelPortrait(
    modifier: Modifier = Modifier,
    yawRad: Float = VoxelDragonRasterizer.HERO_YAW,
    contentScale: ContentScale = ContentScale.Fit,
    graphicsSettings: GraphicsSettingsState = GraphicsSettingsState()
) {
    val texTier = graphicsSettings.advanced.textureQuality
    val aaMode = graphicsSettings.advanced.antiAliasing
    val filterQuality = remember(aaMode) {
        when {
            aaMode >= AntiAliasingMode.MSAA -> FilterQuality.High
            aaMode == AntiAliasingMode.FXAA -> FilterQuality.Medium
            else -> FilterQuality.Low
        }
    }

    val portraitBmp = remember(yawRad, texTier) {
        val model = RedDragonModel().apply {
            step(dt = 0.016f, walking = false, mouthOpen = false, attacking = false)
        }
        val rasterizer = VoxelDragonRasterizer()
        val (w, h, pixels) = when (texTier) {
            TextureQualityTier.LOW -> Triple(
                VoxelDragonRasterizer.SCRATCH_W,
                VoxelDragonRasterizer.SCRATCH_H,
                rasterizer.rasterizeToScratch(model, facingRight = true)
            )
            TextureQualityTier.MEDIUM -> Triple(
                VoxelDragonRasterizer.HI_W,
                VoxelDragonRasterizer.HI_H,
                rasterizer.rasterizeHighRes(
                    model = model,
                    facingRight = true,
                    heroThreeQuarter = true,
                    customYawRad = yawRad
                )
            )
            TextureQualityTier.HIGH, TextureQualityTier.ULTRA -> Triple(
                VoxelDragonRasterizer.ULTRA_W,
                VoxelDragonRasterizer.ULTRA_H,
                rasterizer.rasterizeUltraRes(
                    model = model,
                    facingRight = true,
                    heroThreeQuarter = true,
                    customYawRad = yawRad
                )
            )
        }
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }.also {
            rasterizer.clearCaches()
        }
    }

    DisposableEffect(portraitBmp) {
        onDispose {
            if (!portraitBmp.isRecycled) portraitBmp.recycle()
        }
    }

    Image(
        bitmap = portraitBmp.asImageBitmap(),
        contentDescription = "Red Dragon 3D voxel portrait",
        contentScale = contentScale,
        filterQuality = filterQuality,
        modifier = modifier
    )
}

/**
 * Interactive live 3D/2.5D Red Dragon preview stage for embedded panels (e.g. Inventory right pane).
 * Preserves the exact [RedDragonModel] animation, 360-degree drag rotation, and reflects equipped cosmetics
 * plus active GraphicsSettingsState quality tiers while allocating only the active tier bitmap.
 */
@Composable
fun LiveEmbeddedDragonStage(
    dragonModel: RedDragonModel,
    dragonYawRad: Float,
    animTime: Float,
    cosmeticAppearanceId: String?,
    onDragonDragStart: () -> Unit,
    onDragonDrag: (Float) -> Unit,
    onDragonDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
    graphicsSettings: GraphicsSettingsState = GraphicsSettingsState()
) {
    val adv = graphicsSettings.advanced
    val texTier = adv.textureQuality
    val rasterizer = remember { VoxelDragonRasterizer() }
    val activeBitmap = remember(texTier) {
        val (w, h) = when (texTier) {
            TextureQualityTier.LOW -> VoxelDragonRasterizer.SCRATCH_W to VoxelDragonRasterizer.SCRATCH_H
            TextureQualityTier.MEDIUM -> VoxelDragonRasterizer.HI_W to VoxelDragonRasterizer.HI_H
            TextureQualityTier.HIGH, TextureQualityTier.ULTRA ->
                VoxelDragonRasterizer.ULTRA_W to VoxelDragonRasterizer.ULTRA_H
        }
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    }
    var lastUploadedVer by remember(activeBitmap) { mutableLongStateOf(-1L) }

    DisposableEffect(activeBitmap) {
        onDispose {
            if (!activeBitmap.isRecycled) activeBitmap.recycle()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            rasterizer.clearCaches()
        }
    }

    val hasEmberAura = cosmeticAppearanceId == PlayerCatalog.COSMETIC_EMBER_AURA
    val filterQuality = remember(adv.antiAliasing) {
        when {
            adv.antiAliasing >= AntiAliasingMode.MSAA -> FilterQuality.High
            adv.antiAliasing == AntiAliasingMode.FXAA -> FilterQuality.Medium
            else -> FilterQuality.Low
        }
    }

    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A1432),
                        Color(0xFF2B1D47),
                        Color(0xFF181126)
                    )
                )
            )
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { onDragonDragStart() },
                    onDragEnd = { onDragonDragEnd() },
                    onDragCancel = { onDragonDragEnd() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val w = size.width.coerceAtLeast(1).toFloat()
                        val deltaYaw = (dragAmount / w) * (PI.toFloat() * 2.25f)
                        onDragonDrag(deltaYaw)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val stageY = h * 0.80f

            // Back radial aura scaled by Lighting & Bloom settings
            if (adv.lightingQuality >= LightingTier.MEDIUM && adv.postProcessing.bloom != BloomLevel.OFF) {
                val auraScale = if (adv.lightingQuality >= LightingTier.HIGH) 0.54f else 0.46f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = if (hasEmberAura) {
                            listOf(Color(0x88FF9E2C), Color(0x44FF5722), Color.Transparent)
                        } else {
                            listOf(Color(0x55A77BFF), Color(0x22623D9E), Color.Transparent)
                        },
                        center = Offset(cx, h * 0.48f),
                        radius = minOf(w, h) * auraScale
                    ),
                    radius = minOf(w, h) * auraScale,
                    center = Offset(cx, h * 0.48f)
                )
            }

            // Elliptical stage dais ring
            val rx = w * 0.30f
            val ry = h * 0.075f
            drawOval(
                color = Color(0xFF281D3D),
                topLeft = Offset(cx - rx, stageY - ry),
                size = Size(rx * 2f, ry * 2f)
            )
            if (adv.reflectionQuality != ReflectionQuality.OFF) {
                drawOval(
                    color = Color(if (adv.reflectionQuality == ReflectionQuality.HIGH) 0x38CFA8FF else 0x20CFA8FF),
                    topLeft = Offset(cx - rx * 0.78f, stageY - ry * 0.7f),
                    size = Size(rx * 1.56f, ry * 1.4f)
                )
            }
            drawOval(
                color = if (hasEmberAura) Color(0xCCFFB300) else Color(0xAA9E7BE0),
                topLeft = Offset(cx - rx, stageY - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawOval(
                color = Color(0x77FFD56B),
                topLeft = Offset(cx - rx * 0.72f, stageY - ry * 0.68f),
                size = Size(rx * 1.44f, ry * 1.36f),
                style = Stroke(width = 1.dp.toPx())
            )

            // Rising embers when Ember Flare Aura cosmetic is equipped
            if (hasEmberAura) {
                val emberCount = when (adv.particleQuality) {
                    ParticleTier.LOW -> 3
                    ParticleTier.MEDIUM -> 5
                    ParticleTier.HIGH -> 8
                    ParticleTier.ULTRA -> 12
                }
                for (i in 0 until emberCount) {
                    val phase = (animTime * 0.6f + i * (1f / emberCount)) % 1f
                    val angle = i * 0.9f + animTime * 1.5f
                    val ex = cx + cos(angle) * (w * 0.18f)
                    val ey = stageY - phase * (h * 0.62f)
                    val emberSz = (4.5f - phase * 2.5f).coerceAtLeast(1.8f).dp.toPx()
                    val alpha = (1f - phase) * 0.85f
                    drawRect(
                        color = (if (i % 2 == 0) Color(0xFFFFE14A) else Color(0xFFFF8C1A)).copy(alpha = alpha),
                        topLeft = Offset(ex - emberSz * 0.5f, ey - emberSz * 0.5f),
                        size = Size(emberSz, emberSz)
                    )
                }
            }
        }

        @Suppress("UNUSED_VARIABLE")
        val tickRead = animTime
        when (texTier) {
            TextureQualityTier.LOW -> {
                val pixels = rasterizer.rasterizeToScratch(dragonModel, facingRight = true)
                val ver = rasterizer.cacheVersion(0)
                if (lastUploadedVer != ver) {
                    activeBitmap.setPixels(
                        pixels, 0, VoxelDragonRasterizer.SCRATCH_W, 0, 0,
                        VoxelDragonRasterizer.SCRATCH_W, VoxelDragonRasterizer.SCRATCH_H
                    )
                    lastUploadedVer = ver
                }
            }
            TextureQualityTier.MEDIUM -> {
                val pixels = rasterizer.rasterizeHighRes(
                    model = dragonModel,
                    facingRight = true,
                    heroThreeQuarter = true,
                    customYawRad = dragonYawRad
                )
                val ver = rasterizer.cacheVersion(1)
                if (lastUploadedVer != ver) {
                    activeBitmap.setPixels(
                        pixels, 0, VoxelDragonRasterizer.HI_W, 0, 0,
                        VoxelDragonRasterizer.HI_W, VoxelDragonRasterizer.HI_H
                    )
                    lastUploadedVer = ver
                }
            }
            TextureQualityTier.HIGH, TextureQualityTier.ULTRA -> {
                val pixels = rasterizer.rasterizeUltraRes(
                    model = dragonModel,
                    facingRight = true,
                    heroThreeQuarter = true,
                    customYawRad = dragonYawRad
                )
                val ver = rasterizer.cacheVersion(2)
                if (lastUploadedVer != ver) {
                    activeBitmap.setPixels(
                        pixels, 0, VoxelDragonRasterizer.ULTRA_W, 0, 0,
                        VoxelDragonRasterizer.ULTRA_W, VoxelDragonRasterizer.ULTRA_H
                    )
                    lastUploadedVer = ver
                }
            }
        }

        Image(
            bitmap = activeBitmap.asImageBitmap(),
            contentDescription = "Red Dragon live 3D preview",
            contentScale = ContentScale.Fit,
            filterQuality = filterQuality,
            modifier = Modifier
                .fillMaxSize(0.92f)
        )
    }
}
