package com.dragonking.android.ui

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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.dragonking.android.entities.dragons.reddragon.RedDragonGlRenderer
import com.dragonking.android.entities.dragons.reddragon.RedDragonModel
import com.dragonking.android.entities.dragons.reddragon.RedDragonNative3DEmbeddedView
import com.dragonking.android.entities.dragons.reddragon.RedDragonOffscreenPortraitRenderer
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.settings.AntiAliasingMode
import com.dragonking.android.settings.BloomLevel
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.LightingTier
import com.dragonking.android.settings.ReflectionQuality
import kotlin.math.PI

/**
 * Pure native OpenGL ES 3D offscreen portrait of Red Dragon rendered independently of PixelRenderer.
 * Used inside 16:9 Character Selection cards and Inventory item thumbnails.
 */
@Composable
fun RedDragonVoxelPortrait(
    modifier: Modifier = Modifier,
    yawRad: Float = RedDragonGlRenderer.HERO_YAW,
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
        RedDragonOffscreenPortraitRenderer.renderPortraitBitmap(
            yawRad = yawRad,
            graphicsSettings = graphicsSettings
        )
    }

    Image(
        bitmap = portraitBmp.asImageBitmap(),
        contentDescription = "Red Dragon 3D portrait",
        contentScale = contentScale,
        filterQuality = filterQuality,
        modifier = modifier
    )
}

/**
 * Interactive live native OpenGL ES 3D Red Dragon preview stage for embedded panels (e.g. Inventory right pane).
 * Preserves the exact [RedDragonModel] animation, 360-degree drag rotation, mirrored floor reflection,
 * and equipped Ember Flare Aura 3D particles independently of PixelRenderer.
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
    graphicsSettings: GraphicsSettingsState = GraphicsSettingsState(),
    frameTickState: androidx.compose.runtime.LongState? = null,
    dragonYawProvider: (() -> Float)? = null,
    animTimeProvider: (() -> Float)? = null
) {
    val adv = graphicsSettings.advanced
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
        // Stage dais backdrop & radial bloom (no dragon drawn here)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val stageY = h * 0.80f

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
        }

        // Pure native OpenGL ES 2.0 3D Red Dragon preview (with mirrored reflection, fire cubes & ember cubes)
        RedDragonNative3DEmbeddedView(
            dragonModel = dragonModel,
            dragonYawRad = dragonYawRad,
            animTime = animTime,
            cosmeticAppearanceId = cosmeticAppearanceId,
            graphicsSettings = graphicsSettings,
            frameTickState = frameTickState,
            dragonYawProvider = dragonYawProvider,
            animTimeProvider = animTimeProvider,
            modifier = Modifier.fillMaxSize()
        )
    }
}
