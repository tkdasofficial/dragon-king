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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.settings.SettingsCategory
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderMuted
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiGoldDeep
import com.dragonking.android.ui.theme.UiGoldLight
import com.dragonking.android.ui.theme.UiGoldMid
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextOnGold
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary
import kotlin.math.roundToInt

internal val SettingsRailBg = Color(0xF50A0C11)
internal val SettingsPaneBg = Color(0xF0121620)
internal val SettingsRowBg = Color(0xE6171B26)
internal val SettingsRowFeaturedBg = Color(0xEB1C212E)
internal val SettingsRowBorder = Color(0xFF2B3244)
internal val SettingsSegmentTrackBg = Color(0xFF0E121A)
internal val SettingsSegmentBorder = Color(0xFF3A4357)
internal val SettingsActiveIvory = Color(0xFFF1F4F9)
internal val SettingsActiveInk = Color(0xFF11141C)
internal val SettingsDividerHairline = Color(0x38FFFFFF)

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
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RectangleShape)
            .background(
                brush = if (selected) {
                    Brush.horizontalGradient(
                        colors = listOf(UiGoldMid, UiGoldLight, UiGoldDeep)
                    )
                } else {
                    Brush.horizontalGradient(
                        colors = if (pressed) {
                            listOf(Color(0xFF1A202D), Color(0xFF151A25))
                        } else {
                            listOf(Color(0xFF10131B), Color(0xFF0C0E15))
                        }
                    )
                },
                shape = RectangleShape
            )
            .drawBehind {
                if (selected) {
                    // Subtle right-edge notch & bright top highlight matching reference IN-MATCH active tab
                    drawRect(
                        color = Color(0xCCFFF6BF),
                        topLeft = Offset.Zero,
                        size = Size(size.width, 1.dp.toPx())
                    )
                    drawRect(
                        color = Color(0xFFFFF8D6),
                        topLeft = Offset(size.width - 3.dp.toPx(), 0f),
                        size = Size(3.dp.toPx(), size.height)
                    )
                } else {
                    drawLine(
                        color = Color(0x1EFFFFFF),
                        start = Offset(0f, size.height - 0.8.dp.toPx()),
                        end = Offset(size.width, size.height - 0.8.dp.toPx()),
                        strokeWidth = 0.8.dp.toPx()
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(category.tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        PixelHudIcon(
            kind = icon,
            tint = if (selected) SettingsActiveInk else UiTextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = category.title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                letterSpacing = 0.7.sp
            ),
            color = if (selected) SettingsActiveInk else UiTextPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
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
            .padding(top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .background(DragonAmber)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 0.9.sp
            ),
            color = UiTextPrimary,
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
            .heightIn(min = 50.dp)
            .background(bgColor, RectangleShape)
            .border(width = if (featured) 1.dp else 0.8.dp, color = borderColor, shape = RectangleShape)
            .alpha(if (enabled) 1f else 0.52f)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    lineHeight = 16.sp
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
                        fontSize = 10.sp,
                        lineHeight = 13.sp
                    ),
                    color = UiTextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        control()
    }
}

@Composable
internal fun <T> SettingsSegmentedControl(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    tagOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .heightIn(min = 34.dp)
            .background(SettingsSegmentTrackBg, RectangleShape)
            .border(width = 1.dp, color = SettingsSegmentBorder, shape = RectangleShape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, option ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(34.dp)
                        .background(SettingsSegmentBorder)
                )
            }
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 56.dp)
                    .clickable(enabled = enabled) { onSelect(option) }
                    .testTag(tagOf(option)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .widthIn(min = 56.dp)
                        .background(
                            color = if (isSelected) SettingsActiveIvory else Color.Transparent,
                            shape = RectangleShape
                        )
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelOf(option),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = HudBodyFontFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 11.sp,
                            letterSpacing = 0.2.sp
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

    Row(
        modifier = modifier
            .background(SettingsSegmentTrackBg, RectangleShape)
            .border(width = 1.dp, color = SettingsSegmentBorder, shape = RectangleShape)
            .testTag("${tagPrefix}_switch"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clickable(enabled = enabled) { onCheckedChange(false) }
                .testTag("${tagPrefix}_off")
                .semantics { contentDescription = "$tagPrefix Off" },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .widthIn(min = 48.dp)
                    .background(if (!checked) SettingsActiveIvory else Color.Transparent, RectangleShape)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = offText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = if (!checked) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 11.sp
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
                .height(32.dp)
                .background(SettingsSegmentBorder)
        )

        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clickable(enabled = enabled) { onCheckedChange(true) }
                .testTag("${tagPrefix}_on")
                .semantics { contentDescription = "$tagPrefix On" },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .widthIn(min = 48.dp)
                    .background(if (checked) SettingsActiveIvory else Color.Transparent, RectangleShape)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = onText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = if (checked) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 11.sp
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
    enabled: Boolean = true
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
        modifier = modifier.heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$clamped$valueSuffix",
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            ),
            color = UiTextPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier
                .widthIn(min = 34.dp)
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
                .widthIn(min = 110.dp, max = 180.dp)
                .weight(1f, fill = false)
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
                    .height(18.dp)
            ) {
                val trackH = 5.dp.toPx()
                val trackTop = (size.height - trackH) * 0.5f
                val fillW = size.width * fraction

                // Dark recessed track
                drawRect(
                    color = Color(0xFF282F3E),
                    topLeft = Offset(0f, trackTop),
                    size = Size(size.width, trackH)
                )

                // Golden-yellow gradient fill
                if (fillW > 1f) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(UiGoldDeep, UiGoldMid, UiGoldLight)
                        ),
                        topLeft = Offset(0f, trackTop),
                        size = Size(fillW, trackH)
                    )
                }

                // Crisp white vertical thumb matching Reference Image 1
                val thumbW = 6.dp.toPx()
                val thumbH = 16.dp.toPx()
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
            .size(width = 36.dp, height = 48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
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
                    fontSize = 13.sp,
                    lineHeight = 13.sp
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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DragonTacticalButton(
                    label = cancelLabel,
                    borderColor = UiBorderMuted,
                    fontSize = 12.sp,
                    tag = "settings_confirm_cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                DragonTacticalButton(
                    label = confirmLabel,
                    topColor = Color(0xEB6B222E),
                    bottomColor = Color(0xEB46141D),
                    borderColor = UiCrimsonLight,
                    textColor = UiTextPrimary,
                    fontSize = 12.sp,
                    tag = "settings_confirm_accept",
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
