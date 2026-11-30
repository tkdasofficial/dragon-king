package com.dragonking.android.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.dragons.reddragon.VoxelDragonRasterizer
import com.dragonking.android.progression.PlayerCatalog
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Crisp static/remembered 3D voxel portrait of Red Dragon using the real [VoxelDragonRasterizer].
 * Used inside 16:9 Character Selection cards and Inventory item thumbnails.
 */
@Composable
fun RedDragonVoxelPortrait(
    modifier: Modifier = Modifier,
    yawRad: Float = VoxelDragonRasterizer.HERO_YAW,
    contentScale: ContentScale = ContentScale.Fit
) {
    val imageBitmap = remember(yawRad) {
        val model = RedDragonModel().apply {
            step(dt = 0.016f, walking = false, mouthOpen = false, attacking = false)
        }
        val rasterizer = VoxelDragonRasterizer()
        val pixels = rasterizer.rasterizeHighRes(
            model = model,
            facingRight = true,
            heroThreeQuarter = true,
            customYawRad = yawRad
        )
        val bmp = Bitmap.createBitmap(
            VoxelDragonRasterizer.HI_W,
            VoxelDragonRasterizer.HI_H,
            Bitmap.Config.ARGB_8888
        )
        bmp.setPixels(
            pixels,
            0,
            VoxelDragonRasterizer.HI_W,
            0,
            0,
            VoxelDragonRasterizer.HI_W,
            VoxelDragonRasterizer.HI_H
        )
        bmp.asImageBitmap()
    }

    Image(
        bitmap = imageBitmap,
        contentDescription = "Red Dragon 3D voxel portrait",
        contentScale = contentScale,
        modifier = modifier
    )
}

/**
 * Interactive live 3D/2.5D Red Dragon preview stage for embedded panels (e.g. Inventory right pane).
 * Preserves the exact [RedDragonModel] animation, 360-degree drag rotation, and reflects equipped cosmetics.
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
    modifier: Modifier = Modifier
) {
    val rasterizer = remember { VoxelDragonRasterizer() }
    val backingBitmap = remember {
        Bitmap.createBitmap(
            VoxelDragonRasterizer.HI_W,
            VoxelDragonRasterizer.HI_H,
            Bitmap.Config.ARGB_8888
        )
    }

    val hasEmberAura = cosmeticAppearanceId == PlayerCatalog.COSMETIC_EMBER_AURA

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

            // Back radial aura (boosted warmly when Ember Flare Aura is equipped)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (hasEmberAura) {
                        listOf(Color(0x88FF9E2C), Color(0x44FF5722), Color.Transparent)
                    } else {
                        listOf(Color(0x55A77BFF), Color(0x22623D9E), Color.Transparent)
                    },
                    center = Offset(cx, h * 0.48f),
                    radius = minOf(w, h) * 0.48f
                ),
                radius = minOf(w, h) * 0.48f,
                center = Offset(cx, h * 0.48f)
            )

            // Elliptical stage dais ring
            val rx = w * 0.30f
            val ry = h * 0.075f
            drawOval(
                color = Color(0xFF281D3D),
                topLeft = Offset(cx - rx, stageY - ry),
                size = Size(rx * 2f, ry * 2f)
            )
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
                for (i in 0 until 7) {
                    val phase = (animTime * 0.6f + i * 0.14f) % 1f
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

        // Rasterize live RedDragonModel at 192x152 preserving exact voxel shading & yaw
        @Suppress("UNUSED_VARIABLE")
        val tickRead = animTime
        val pixels = rasterizer.rasterizeHighRes(
            model = dragonModel,
            facingRight = true,
            heroThreeQuarter = true,
            customYawRad = dragonYawRad
        )
        backingBitmap.setPixels(
            pixels,
            0,
            VoxelDragonRasterizer.HI_W,
            0,
            0,
            VoxelDragonRasterizer.HI_W,
            VoxelDragonRasterizer.HI_H
        )

        Image(
            bitmap = backingBitmap.asImageBitmap(),
            contentDescription = "Red Dragon live 3D preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize(0.92f)
        )
    }
}
