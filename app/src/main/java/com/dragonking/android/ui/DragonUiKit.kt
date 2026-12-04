package com.dragonking.android.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.settings.BloomLevel
import com.dragonking.android.settings.ColorGradingLevel
import com.dragonking.android.settings.EffectQualityTier
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.LightingTier
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.McXpGreenShade
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiGoldBorder
import com.dragonking.android.ui.theme.UiGoldDeep
import com.dragonking.android.ui.theme.UiGoldLight
import com.dragonking.android.ui.theme.UiGoldMid
import com.dragonking.android.ui.theme.UiInnerHighlight
import com.dragonking.android.ui.theme.UiTextOnGold
import com.dragonking.android.ui.theme.UiTextPrimary

val DragonCardShape = RectangleShape
val DragonCompactShape = RectangleShape

data class UiVisualQualityProfile(
    val quality: GraphicsQuality,
    val tierRank: Int,
    val isHdrVisual: Boolean,
    val enableUiBloom: Boolean,
    val enableEdgeSpecular: Boolean,
    val enableAmbientEmbers: Boolean,
    val bloomIntensity: Float,
    val specularAlphaScale: Float,
    val ambientGlowScale: Float
)

fun GraphicsSettingsState.toUiVisualQualityProfile(): UiVisualQualityProfile {
    val tierRank = when (quality) {
        GraphicsQuality.SMOOTH -> 0
        GraphicsQuality.STANDARD -> 1
        GraphicsQuality.HD -> 2
        GraphicsQuality.FULL_HD -> 3
        GraphicsQuality.HDR -> 4
        GraphicsQuality.ULTRA_HDR -> 5
        GraphicsQuality.EXTREME -> 6
    }
    val advBloom = advanced.postProcessing.bloom
    val hdrVisual = effectiveUseHdrPipeline || quality >= GraphicsQuality.HDR
    val uiBloom = tierRank >= 2 || (advBloom != BloomLevel.OFF && tierRank >= 1)
    val specular = tierRank >= 1 || advanced.lightingQuality >= LightingTier.MEDIUM
    val embers = tierRank >= 2 ||
        advanced.environmentalEffects.atmosphericEffects != EffectQualityTier.OFF
    val bloomIntensity = when {
        advBloom == BloomLevel.OFF && tierRank == 0 -> 0f
        tierRank == 0 -> 0f
        tierRank == 1 -> if (advBloom == BloomLevel.OFF) 0.12f else 0.28f
        tierRank == 2 -> 0.50f
        tierRank == 3 -> 0.72f
        tierRank == 4 -> 0.86f
        tierRank == 5 -> 0.94f
        else -> 1.0f
    }
    val specScale = when {
        !specular -> 0.25f
        hdrVisual && advanced.postProcessing.colorGrading == ColorGradingLevel.HIGH -> 1.35f
        tierRank >= 3 -> 1.18f
        tierRank == 2 -> 1.0f
        else -> 0.80f
    }
    val glowScale = when (tierRank) {
        0 -> 0f
        1 -> 0.75f
        2 -> 0.92f
        3 -> 1.0f
        4 -> 1.12f
        5 -> 1.22f
        else -> 1.32f
    }
    return UiVisualQualityProfile(
        quality = quality,
        tierRank = tierRank,
        isHdrVisual = hdrVisual,
        enableUiBloom = uiBloom,
        enableEdgeSpecular = specular,
        enableAmbientEmbers = embers,
        bloomIntensity = bloomIntensity,
        specularAlphaScale = specScale,
        ambientGlowScale = glowScale
    )
}

val LocalGraphicsSettings = compositionLocalOf { GraphicsSettingsState() }
val LocalUiVisualQualityProfile = compositionLocalOf { GraphicsSettingsState().toUiVisualQualityProfile() }

/**
 * Sharp-edged translucent dark tactical glass surface with hairline border & top specular rim.
 */
@Composable
fun Modifier.dragonGlassPanel(
    cornerRadius: Dp = 0.dp,
    topColor: Color = UiGlassTop,
    bottomColor: Color = UiGlassBottom,
    borderColor: Color = UiBorderSubtle,
    borderWidth: Dp = 0.9.dp,
    topHighlight: Color = UiInnerHighlight
): Modifier {
    val profile = LocalUiVisualQualityProfile.current
    val shape = if (cornerRadius > 0.dp) RoundedCornerShape(cornerRadius) else RectangleShape
    val effectiveHighlight = topHighlight.copy(
        alpha = (topHighlight.alpha * profile.specularAlphaScale).coerceIn(0.05f, 0.45f)
    )
    val baseModifier = this
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(colors = listOf(topColor, bottomColor)),
            shape = shape
        )
    val styledModifier = if (profile.enableEdgeSpecular) {
        baseModifier.drawBehind {
            val inset = borderWidth.toPx().coerceAtLeast(1f)
            drawLine(
                color = effectiveHighlight,
                start = Offset(inset, inset),
                end = Offset((size.width - inset).coerceAtLeast(inset), inset),
                strokeWidth = 0.8.dp.toPx()
            )
            if (profile.enableUiBloom && profile.bloomIntensity >= 0.5f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFFFFF).copy(alpha = 0.04f * profile.bloomIntensity),
                            Color.Transparent
                        ),
                        endY = size.height * 0.45f
                    ),
                    size = size
                )
            }
        }
    } else {
        baseModifier
    }
    return styledModifier.border(width = borderWidth, color = borderColor, shape = shape)
}

/**
 * Primary luminous gold CTA button with sharp corners & diagonal geometric facets (START, CREATE ROOM).
 */
@Composable
fun DragonGoldActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: PixelHudIconKind? = null,
    iconSize: Dp = 18.dp,
    fontSize: TextUnit = 15.sp,
    letterSpacing: TextUnit = 0.9.sp,
    cornerRadius: Dp = 0.dp,
    tag: String = ""
) {
    val profile = LocalUiVisualQualityProfile.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = tween(durationMillis = 80),
        label = "gold_btn_scale"
    )
    val shape = if (cornerRadius > 0.dp) RoundedCornerShape(cornerRadius) else RectangleShape
    val sheenAlpha = if (profile.isHdrVisual) 0.24f else if (profile.enableEdgeSpecular) 0.17f else 0.08f

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = if (pressed) 1.5.dp.toPx() else 0f
            }
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = if (pressed) {
                        listOf(UiGoldMid, UiGoldDeep)
                    } else if (profile.isHdrVisual) {
                        listOf(Color(0xFFFFEC9E), UiGoldLight, UiGoldMid, UiGoldDeep)
                    } else {
                        listOf(UiGoldLight, UiGoldMid, UiGoldDeep)
                    }
                ),
                shape = shape
            )
            .drawBehind {
                val w = size.width
                val h = size.height
                if (profile.tierRank >= 1) {
                    val facetLeft = Path().apply {
                        moveTo(w * 0.08f, 0f)
                        lineTo(w * 0.34f, 0f)
                        lineTo(w * 0.19f, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(path = facetLeft, color = Color.White.copy(alpha = sheenAlpha))

                    val facetRight = Path().apply {
                        moveTo(w * 0.68f, 0f)
                        lineTo(w * 0.85f, 0f)
                        lineTo(w * 0.72f, h)
                        lineTo(w * 0.56f, h)
                        close()
                    }
                    drawPath(path = facetRight, color = Color.White.copy(alpha = sheenAlpha * 0.65f))
                }

                // Sharp top rim glint
                drawLine(
                    color = Color(0xCCFFF8CC).copy(alpha = (0.55f + profile.bloomIntensity * 0.35f).coerceIn(0.4f, 0.95f)),
                    start = Offset(0f, 0.8.dp.toPx()),
                    end = Offset(w, 0.8.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
                // Crisp bottom bevel lip
                drawRect(
                    color = Color(0x5A733D00),
                    topLeft = Offset(0f, h - 2.5.dp.toPx()),
                    size = Size(w, 2.5.dp.toPx())
                )
            }
            .border(
                width = if (profile.isHdrVisual) 1.25.dp else 1.dp,
                color = if (pressed) UiGoldLight else UiGoldBorder,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp)
            .let { if (tag.isNotEmpty()) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            PixelHudIcon(
                kind = icon,
                tint = UiTextOnGold,
                modifier = Modifier.size(iconSize)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                letterSpacing = letterSpacing,
                shadow = null
            ),
            color = UiTextOnGold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Secondary sharp-edged tactical dark/emerald/crimson action button for dialogs, menus, and toggles.
 */
@Composable
fun DragonTacticalButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: PixelHudIconKind? = null,
    iconTint: Color = UiTextPrimary,
    topColor: Color = Color(0xEB222A3C),
    bottomColor: Color = Color(0xEB151B28),
    borderColor: Color = UiBorderSubtle,
    textColor: Color = UiTextPrimary,
    cornerRadius: Dp = 0.dp,
    fontSize: TextUnit = 12.sp,
    tag: String = ""
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = tween(durationMillis = 80),
        label = "tactical_btn_scale"
    )

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .dragonGlassPanel(
                cornerRadius = cornerRadius,
                topColor = if (pressed) topColor.copy(alpha = 0.98f) else topColor,
                bottomColor = bottomColor,
                borderColor = if (pressed) DragonGold else borderColor,
                borderWidth = 1.dp
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp)
            .let { if (tag.isNotEmpty()) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            PixelHudIcon(
                kind = icon,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                letterSpacing = 0.7.sp
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact sharp-edged dark translucent Close [X] button with full 48dp accessible hit area.
 */
@Composable
fun DragonCloseIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    visualSize: Dp = 32.dp,
    iconSize: Dp = 13.dp,
    contentAlignment: Alignment = Alignment.Center,
    contentDesc: String = stringResource(R.string.action_close),
    tag: String = ""
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .let { if (tag.isNotEmpty()) it.testTag(tag) else it }
            .semantics { contentDescription = contentDesc },
        contentAlignment = contentAlignment
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .background(
                    brush = Brush.verticalGradient(
                        colors = if (pressed) {
                            listOf(Color(0xD92B344B), Color(0xD91B2232))
                        } else {
                            listOf(Color(0xB81E2536), Color(0xB8121622))
                        }
                    ),
                    shape = RectangleShape
                )
                .border(
                    width = 0.9.dp,
                    color = if (pressed) UiBorderGold else UiBorderSubtle,
                    shape = RectangleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            PixelHudIcon(
                kind = PixelHudIconKind.CLOSE_X,
                tint = if (pressed) DragonGold else UiTextPrimary,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Sharp-edged segmented tactical progress bar used for Account XP and Game Progress.
 */
@Composable
fun DragonSegmentedProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    fillColor: Color = McXpGreen,
    fillShadeColor: Color = McXpGreenShade,
    trackColor: Color = Color(0xCC0A0D14),
    segments: Int = 5
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        drawRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = size
        )

        val pad = 1.dp.toPx()
        val innerW = (w - pad * 2f).coerceAtLeast(0f)
        val innerH = (h - pad * 2f).coerceAtLeast(0f)

        val fillW = (innerW * progress.coerceIn(0f, 1f)).coerceAtLeast(0f)
        if (fillW > 1.5f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(fillColor, fillShadeColor),
                    startY = pad,
                    endY = pad + innerH
                ),
                topLeft = Offset(pad, pad),
                size = Size(fillW, innerH)
            )
        }

        if (segments > 1) {
            val tickW = 0.9.dp.toPx()
            for (i in 1 until segments) {
                val sx = (w / segments) * i
                drawRect(
                    color = Color(0x8807090E),
                    topLeft = Offset(sx - tickW * 0.5f, pad),
                    size = Size(tickW, innerH)
                )
            }
        }

        drawRect(
            color = UiBorderSubtle,
            topLeft = Offset.Zero,
            size = size,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx())
        )
    }
}
