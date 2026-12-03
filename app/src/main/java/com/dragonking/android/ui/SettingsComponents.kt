package com.dragonking.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.settings.SettingsCategory
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderMuted
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiGoldBorder
import com.dragonking.android.ui.theme.UiGoldDeep
import com.dragonking.android.ui.theme.UiGoldLight
import com.dragonking.android.ui.theme.UiGoldMid
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextOnGold
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary
import kotlin.math.roundToInt

internal val SettingsRailBg = Color(0xFA080A0F)
internal val SettingsPaneBg = Color(0xEB11151E)
internal val SettingsRowBg = Color(0xE8151A24)
internal val SettingsRowFeaturedBg = Color(0xEE181D29)
internal val SettingsRowBorder = Color(0xFF282F40)
internal val SettingsSegmentTrackBg = Color(0xFF0C1018)
internal val SettingsSegmentBorder = Color(0xFF3E475B)
internal val SettingsActiveIvory = Color(0xFFF2F5FA)
internal val SettingsActiveInk = Color(0xFF10131B)
internal val SettingsDividerHairline = Color(0x30FFFFFF)

@Composable
internal fun SettingsCategoryTabButton(
    category: SettingsCategory,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (category) {
        SettingsCategory.CONTROLS -> PixelHudIconKind.CONTROLS
        SettingsCategory.GRAPHICS -> PixelHudIconKind.GRAPHICS
        SettingsCategory.SOUND -> PixelHudIconKind.SOUND_ON
        SettingsCategory.VIBRATION -> PixelHudIconKind.VIBRATION
        SettingsCategory.NOTIFICATIONS -> PixelHudIconKind.NOTIFICATIONS
        SettingsCategory.ACCOUNT -> PixelHudIconKind.ACCOUNT
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val tabShape = if (selected) CutCornerShape(bottomEnd = 8.dp) else RectangleShape

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(category.tag),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(tabShape)
                .background(
                    brush = if (selected) {
                        Brush.horizontalGradient(
                            colors = listOf(UiGoldLight, UiGoldMid, UiGoldDeep)
                        )
                    } else {
                        Brush.horizontalGradient(
                            colors = if (pressed) {
                                listOf(Color(0xFF1A202D), Color(0xFF131823))
                            } else {
                                listOf(Color.Transparent, Color.Transparent)
                            }
                        )
                    },
                    shape = tabShape
                )
                .drawBehind {
                    if (selected) {
                        drawLine(
                            color = Color(0xCCFFF6BF),
                            start = Offset.Zero,
                            end = Offset(size.width, 0f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            PixelHudIcon(
                kind = icon,
                tint = if (selected) SettingsActiveInk else UiTextSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = category.title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    letterSpacing = 0.75.sp,
                    shadow = null
                ),
                color = if (selected) SettingsActiveInk else UiTextPrimary.copy(alpha = 0.9f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SettingsRailLogoutButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val logoutContentDesc = stringResource(R.string.logout_icon_desc)
    val logoutLabel = stringResource(R.string.logout_confirm_action).uppercase()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag("settings_left_logout_button")
            .semantics { contentDescription = logoutContentDesc },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(
                    brush = Brush.horizontalGradient(
                        colors = if (pressed) {
                            listOf(Color(0xFF4A1B24), Color(0xFF2B1016))
                        } else {
                            listOf(Color(0xFF2C131A), Color(0xFF190C12))
                        }
                    ),
                    shape = RectangleShape
                )
                .drawBehind {
                    drawRect(
                        color = UiCrimsonLight.copy(alpha = if (pressed) 0.95f else 0.7f),
                        topLeft = Offset.Zero,
                        size = Size(2.5.dp.toPx(), size.height)
                    )
                    drawLine(
                        color = UiCrimsonLight.copy(alpha = 0.35f),
                        start = Offset.Zero,
                        end = Offset(size.width, 0f),
                        strokeWidth = 0.8.dp.toPx()
                    )
                }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            PixelHudIcon(
                kind = PixelHudIconKind.LOGOUT,
                tint = UiCrimsonLight,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = logoutLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    letterSpacing = 0.75.sp,
                    shadow = null
                ),
                color = UiCrimsonLight,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(11.dp)
                .background(DragonAmber)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                letterSpacing = 0.8.sp
            ),
            color = UiTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun SettingsRowContainer(
    label: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    featured: Boolean = false,
    enabled: Boolean = true,
    control: @Composable () -> Unit
) {
    val bgColor = if (featured) SettingsRowFeaturedBg else SettingsRowBg
    val borderColor = if (featured) UiBorderGold else SettingsRowBorder

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(bgColor, RectangleShape)
            .border(width = if (featured) 1.dp else 0.8.dp, color = borderColor, shape = RectangleShape)
            .alpha(if (enabled) 1f else 0.48f)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    lineHeight = 14.sp
                ),
                color = UiTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp
                    ),
                    color = UiTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        control()
    }
}

/**
 * Compact 28dp sharp tactical button centered inside a 48dp accessible hit area
 * so all settings row controls (switches, segments, and action buttons) align identically.
 */
@Composable
internal fun SettingsCompactActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primaryGold: Boolean = false,
    accentColor: Color = UiTextPrimary,
    borderColor: Color = SettingsSegmentBorder,
    fillColor: Color = Color(0xFF1A2130),
    minWidth: Dp = 96.dp,
    fontSize: TextUnit = 10.5.sp,
    tag: String = ""
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val visualHeight = 28.dp

    Box(
        modifier = modifier
            .height(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .let { if (tag.isNotEmpty()) it.testTag(tag) else it },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(visualHeight)
                .widthIn(min = minWidth)
                .background(
                    brush = if (primaryGold) {
                        Brush.verticalGradient(
                            if (pressed) listOf(UiGoldMid, UiGoldDeep) else listOf(UiGoldLight, UiGoldMid, UiGoldDeep)
                        )
                    } else {
                        Brush.verticalGradient(
                            if (pressed) listOf(fillColor.copy(alpha = 0.85f), fillColor) else listOf(fillColor, Color(0xFF101520))
                        )
                    },
                    shape = RectangleShape
                )
                .border(
                    width = 0.9.dp,
                    color = if (primaryGold) UiGoldBorder else borderColor,
                    shape = RectangleShape
                )
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = fontSize,
                    letterSpacing = 0.45.sp,
                    shadow = null
                ),
                color = if (primaryGold) UiTextOnGold else accentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Compact sharp segmented bar:
 * 28dp tall visual track with flush edge-to-edge ivory active highlight inside a 48dp accessible hit area.
 */
@Composable
internal fun <T> SettingsSegmentedControl(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    tagOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minSegmentWidth: Dp = 48.dp
) {
    val visualHeight = 28.dp
    val resolvedMinWidth = minSegmentWidth.coerceAtLeast(48.dp)
    Row(
        modifier = modifier
            .height(48.dp)
            .drawBehind {
                val vh = visualHeight.toPx()
                val top = (size.height - vh) * 0.5f
                drawRect(
                    color = SettingsSegmentTrackBg,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, vh)
                )
                drawRect(
                    color = SettingsSegmentBorder,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, vh),
                    style = Stroke(width = 1.dp.toPx())
                )
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, option ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(visualHeight)
                        .background(SettingsSegmentBorder)
                )
            }
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .widthIn(min = resolvedMinWidth)
                    .clickable(enabled = enabled) { onSelect(option) }
                    .testTag(tagOf(option)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .height(visualHeight)
                        .widthIn(min = resolvedMinWidth)
                        .background(
                            color = if (isSelected) SettingsActiveIvory else Color.Transparent,
                            shape = RectangleShape
                        )
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelOf(option),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.2.sp,
                            shadow = null
                        ),
                        color = if (isSelected) SettingsActiveInk else UiTextSecondary,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Compact Off / On segmented switch:
 * 28dp tall flush bordered track centered inside 48dp accessible hit targets.
 */
@Composable
internal fun SettingsOnOffSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val offText = stringResource(R.string.settings_off)
    val onText = stringResource(R.string.settings_on)
    val visualHeight = 28.dp

    Row(
        modifier = modifier
            .height(48.dp)
            .drawBehind {
                val vh = visualHeight.toPx()
                val top = (size.height - vh) * 0.5f
                drawRect(
                    color = SettingsSegmentTrackBg,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, vh)
                )
                drawRect(
                    color = SettingsSegmentBorder,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, vh),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            .testTag("${tagPrefix}_switch"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .height(48.dp)
                .width(48.dp)
                .clickable(enabled = enabled) { onCheckedChange(false) }
                .testTag("${tagPrefix}_off")
                .semantics { contentDescription = "$tagPrefix Off" },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .height(visualHeight)
                    .width(48.dp)
                    .background(if (!checked) SettingsActiveIvory else Color.Transparent, RectangleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = offText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = if (!checked) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        shadow = null
                    ),
                    color = if (!checked) SettingsActiveInk else UiTextSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Box(
            modifier = Modifier
                .width(1.dp)
                .height(visualHeight)
                .background(SettingsSegmentBorder)
        )

        Box(
            modifier = Modifier
                .height(48.dp)
                .width(48.dp)
                .clickable(enabled = enabled) { onCheckedChange(true) }
                .testTag("${tagPrefix}_on")
                .semantics { contentDescription = "$tagPrefix On" },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .height(visualHeight)
                    .width(48.dp)
                    .background(if (checked) SettingsActiveIvory else Color.Transparent, RectangleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = onText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = if (checked) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        shadow = null
                    ),
                    color = if (checked) SettingsActiveInk else UiTextSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun SettingsSliderControl(
    value: Int,
    onValueChange: (Int) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier,
    minValue: Int = 0,
    maxValue: Int = 100,
    step: Int = 5,
    valueSuffix: String = "",
    enabled: Boolean = true,
    compactTrack: Boolean = false
) {
    val safeRange = (maxValue - minValue).coerceAtLeast(1)
    val clamped = value.coerceIn(minValue, maxValue)
    val fraction = ((clamped - minValue).toFloat() / safeRange.toFloat()).coerceIn(0f, 1f)
    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    fun updateFromPx(xPx: Float) {
        val ratio = (xPx / trackWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val next = (minValue + (ratio * safeRange).roundToInt()).coerceIn(minValue, maxValue)
        if (next != clamped) onValueChange(next)
    }

    Row(
        modifier = modifier.height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compactTrack) 3.dp else 6.dp)
    ) {
        Text(
            text = "$clamped$valueSuffix",
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            color = UiTextPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier
                .width(28.dp)
                .testTag("${tagPrefix}_value")
        )

        SliderStepSquareButton(
            symbol = "-",
            contentDesc = "Decrease $tagPrefix",
            tag = "${tagPrefix}_minus",
            enabled = enabled && clamped > minValue,
            onClick = { onValueChange((clamped - step).coerceIn(minValue, maxValue)) }
        )

        Box(
            modifier = Modifier
                .width(if (compactTrack) 96.dp else 136.dp)
                .height(48.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(enabled, minValue, maxValue) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        updateFromPx(offset.x)
                    }
                }
                .pointerInput(enabled, minValue, maxValue) {
                    if (!enabled) return@pointerInput
                    detectDragGestures { change, _ ->
                        change.consume()
                        updateFromPx(change.position.x)
                    }
                }
                .testTag("${tagPrefix}_slider"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
            ) {
                val trackH = 3.5.dp.toPx()
                val trackTop = (size.height - trackH) * 0.5f
                val fillW = size.width * fraction

                drawRect(
                    color = Color(0xFF282F3E),
                    topLeft = Offset(0f, trackTop),
                    size = Size(size.width, trackH)
                )

                if (fillW > 1f) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(UiGoldDeep, UiGoldMid, UiGoldLight)
                        ),
                        topLeft = Offset(0f, trackTop),
                        size = Size(fillW, trackH)
                    )
                }

                val thumbW = 4.5.dp.toPx()
                val thumbH = 13.dp.toPx()
                val thumbX = (fillW - thumbW * 0.5f).coerceIn(0f, (size.width - thumbW).coerceAtLeast(0f))
                val thumbY = (size.height - thumbH) * 0.5f
                drawRect(
                    color = Color(0x66000000),
                    topLeft = Offset(thumbX + 1.dp.toPx(), thumbY + 1.dp.toPx()),
                    size = Size(thumbW, thumbH)
                )
                drawRect(
                    color = SettingsActiveIvory,
                    topLeft = Offset(thumbX, thumbY),
                    size = Size(thumbW, thumbH)
                )
            }
        }

        SliderStepSquareButton(
            symbol = "+",
            contentDesc = "Increase $tagPrefix",
            tag = "${tagPrefix}_plus",
            enabled = enabled && clamped < maxValue,
            onClick = { onValueChange((clamped + step).coerceIn(minValue, maxValue)) }
        )
    }
}

@Composable
private fun SliderStepSquareButton(
    symbol: String,
    contentDesc: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 28.dp, height = 48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(19.dp)
                .background(
                    color = if (enabled) SettingsActiveIvory else Color(0xFF2A3140),
                    shape = RectangleShape
                )
                .border(
                    width = 0.8.dp,
                    color = if (enabled) Color.White else SettingsRowBorder,
                    shape = RectangleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = symbol,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 12.sp,
                    shadow = null
                ),
                color = if (enabled) SettingsActiveInk else UiTextMuted
            )
        }
    }
}

@Composable
internal fun SettingsConfirmationDialog(
    title: String,
    body: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(Color(0xAD06080E))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 290.dp, max = 400.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderGold,
                    borderWidth = 1.dp
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .testTag("settings_confirm_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 0.9.sp
                ),
                color = DragonGold
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(SettingsDividerHairline)
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                ),
                color = UiTextSecondary,
                textAlign = TextAlign.Center
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsCompactActionButton(
                    label = cancelLabel,
                    borderColor = UiBorderMuted,
                    minWidth = 88.dp,
                    fontSize = 11.sp,
                    tag = "settings_confirm_cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                SettingsCompactActionButton(
                    label = confirmLabel,
                    fillColor = Color(0xEB5B1B26),
                    borderColor = UiCrimsonLight,
                    accentColor = UiTextPrimary,
                    minWidth = 88.dp,
                    fontSize = 11.sp,
                    tag = "settings_confirm_accept",
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
