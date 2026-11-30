package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.CustomHudLayout
import com.dragonking.android.settings.HudElementId
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderMuted
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary
import kotlin.math.roundToInt

@Composable
fun CustomHudEditorOverlay(
    initialLayout: CustomHudLayout,
    controlMode: ControlMode,
    onSave: (CustomHudLayout) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draftLayout by remember(initialLayout) { mutableStateOf(initialLayout) }
    var selectedElement by remember { mutableStateOf(HudElementId.MOVE) }

    BackHandler {
        onCancel()
    }

    val selectedTransform = draftLayout.get(selectedElement)
    val scalePercent = (selectedTransform.scale * 100f).roundToInt().coerceIn(70, 145)
    val alphaPercent = (selectedTransform.alpha * 100f).roundToInt().coerceIn(25, 100)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xE8080A10))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("custom_hud_editor")
    ) {
        // Subtle alignment grid canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 36.dp.toPx()
            val gridColor = Color(0x16FFFFFF)
            var x = step
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top-left / top-right movable PAUSE element layer + central editor inspector panel
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val areaW = maxWidth
                val areaH = maxHeight
                val areaWPx = with(density) { areaW.toPx() }.coerceAtLeast(1f)
                val areaHPx = with(density) { areaH.toPx() }.coerceAtLeast(1f)

                fun dragElement(id: HudElementId, dxPx: Float, dyPx: Float) {
                    selectedElement = id
                    val current = draftLayout.get(id)
                    val updated = current.copy(
                        offsetXFraction = current.offsetXFraction + (dxPx / areaWPx),
                        offsetYFraction = current.offsetYFraction + (dyPx / areaHPx)
                    ).clamped()
                    draftLayout = draftLayout.updated(id, updated)
                }

                // 1. Draggable PAUSE Button
                val pauseT = draftLayout.pauseButton.clamped()
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = areaW * pauseT.offsetXFraction, y = areaH * pauseT.offsetYFraction)
                        .graphicsLayer {
                            scaleX = pauseT.scale
                            scaleY = pauseT.scale
                            alpha = pauseT.alpha
                        }
                        .border(
                            width = if (selectedElement == HudElementId.PAUSE) 1.6.dp else 0.8.dp,
                            color = if (selectedElement == HudElementId.PAUSE) DragonGold else UiBorderSubtle,
                            shape = RectangleShape
                        )
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { selectedElement = HudElementId.PAUSE }
                            ) { change, dragAmount ->
                                change.consume()
                                dragElement(HudElementId.PAUSE, dragAmount.x, dragAmount.y)
                            }
                        }
                        .clickable { selectedElement = HudElementId.PAUSE }
                        .testTag("hud_editor_item_pause")
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .dragonGlassPanel(
                                cornerRadius = 0.dp,
                                topColor = Color(0xCC1E2638),
                                bottomColor = Color(0xCC111622),
                                borderColor = UiBorderSubtle
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        PixelHudIcon(
                            kind = PixelHudIconKind.PAUSE,
                            tint = UiTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 2. Draggable MOVE Control (Buttons or Joystick)
                val moveT = draftLayout.moveControl.clamped()
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = 6.dp)
                        .offset(x = areaW * moveT.offsetXFraction, y = areaH * moveT.offsetYFraction)
                        .graphicsLayer {
                            scaleX = moveT.scale
                            scaleY = moveT.scale
                            alpha = moveT.alpha
                        }
                        .border(
                            width = if (selectedElement == HudElementId.MOVE) 1.6.dp else 0.8.dp,
                            color = if (selectedElement == HudElementId.MOVE) DragonGold else UiBorderSubtle,
                            shape = RectangleShape
                        )
                        .padding(3.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { selectedElement = HudElementId.MOVE }
                            ) { change, dragAmount ->
                                change.consume()
                                dragElement(HudElementId.MOVE, dragAmount.x, dragAmount.y)
                            }
                        }
                        .clickable { selectedElement = HudElementId.MOVE }
                        .testTag("hud_editor_item_move")
                ) {
                    HudMovePreviewBadge(controlMode = controlMode)
                }

                // 3. Draggable FIRE Button
                val fireT = draftLayout.fireButton.clamped()
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = 6.dp)
                        .offset(
                            x = (-84).dp + (areaW * fireT.offsetXFraction),
                            y = areaH * fireT.offsetYFraction
                        )
                        .graphicsLayer {
                            scaleX = fireT.scale
                            scaleY = fireT.scale
                            alpha = fireT.alpha
                        }
                        .border(
                            width = if (selectedElement == HudElementId.FIRE) 1.6.dp else 0.8.dp,
                            color = if (selectedElement == HudElementId.FIRE) DragonGold else UiBorderSubtle,
                            shape = RectangleShape
                        )
                        .padding(2.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { selectedElement = HudElementId.FIRE }
                            ) { change, dragAmount ->
                                change.consume()
                                dragElement(HudElementId.FIRE, dragAmount.x, dragAmount.y)
                            }
                        }
                        .clickable { selectedElement = HudElementId.FIRE }
                        .testTag("hud_editor_item_fire")
                ) {
                    HudFirePreviewBadge()
                }

                // 4. Draggable JUMP Button
                val jumpT = draftLayout.jumpButton.clamped()
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = 6.dp)
                        .offset(
                            x = areaW * jumpT.offsetXFraction,
                            y = areaH * jumpT.offsetYFraction
                        )
                        .graphicsLayer {
                            scaleX = jumpT.scale
                            scaleY = jumpT.scale
                            alpha = jumpT.alpha
                        }
                        .border(
                            width = if (selectedElement == HudElementId.JUMP) 1.6.dp else 0.8.dp,
                            color = if (selectedElement == HudElementId.JUMP) DragonGold else UiBorderSubtle,
                            shape = RectangleShape
                        )
                        .padding(2.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { selectedElement = HudElementId.JUMP }
                            ) { change, dragAmount ->
                                change.consume()
                                dragElement(HudElementId.JUMP, dragAmount.x, dragAmount.y)
                            }
                        }
                        .clickable { selectedElement = HudElementId.JUMP }
                        .testTag("hud_editor_item_jump")
                ) {
                    HudJumpPreviewBadge()
                }

                // Floating Compact Inspector Panel centered near top
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .widthIn(min = 320.dp, max = 450.dp)
                        .dragonGlassPanel(
                            cornerRadius = 0.dp,
                            topColor = UiGlassTop,
                            bottomColor = UiGlassBottom,
                            borderColor = UiBorderGold,
                            borderWidth = 1.dp
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = stringResource(R.string.hud_editor_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    letterSpacing = 0.9.sp
                                ),
                                color = DragonGold
                            )
                            Text(
                                text = stringResource(R.string.hud_editor_hint),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontSize = 9.5.sp
                                ),
                                color = UiTextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(SettingsRowFeaturedBg, RectangleShape)
                                .border(0.8.dp, UiBorderGold, RectangleShape)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = selectedElement.displayName,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = DragonGold,
                                modifier = Modifier.testTag("hud_editor_selected_label")
                            )
                        }
                    }

                    SettingsRowContainer(label = stringResource(R.string.hud_editor_size)) {
                        SettingsSliderControl(
                            value = scalePercent,
                            minValue = 70,
                            maxValue = 145,
                            step = 5,
                            valueSuffix = "%",
                            onValueChange = { pct ->
                                draftLayout = draftLayout.updated(
                                    selectedElement,
                                    selectedTransform.copy(scale = pct / 100f)
                                )
                            },
                            tagPrefix = "hud_scale"
                        )
                    }

                    SettingsRowContainer(label = stringResource(R.string.hud_editor_alpha)) {
                        SettingsSliderControl(
                            value = alphaPercent,
                            minValue = 25,
                            maxValue = 100,
                            step = 5,
                            valueSuffix = "%",
                            onValueChange = { pct ->
                                draftLayout = draftLayout.updated(
                                    selectedElement,
                                    selectedTransform.copy(alpha = pct / 100f)
                                )
                            },
                            tagPrefix = "hud_alpha"
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DragonTacticalButton(
                            label = stringResource(R.string.settings_reset),
                            icon = PixelHudIconKind.RESET,
                            iconTint = UiCrimsonLight,
                            borderColor = UiCrimsonLight.copy(alpha = 0.65f),
                            fontSize = 11.5.sp,
                            tag = "hud_editor_reset",
                            onClick = { draftLayout = CustomHudLayout() },
                            modifier = Modifier.weight(1f)
                        )
                        DragonTacticalButton(
                            label = stringResource(R.string.settings_cancel),
                            borderColor = UiBorderMuted,
                            fontSize = 11.5.sp,
                            tag = "hud_editor_cancel",
                            onClick = onCancel,
                            modifier = Modifier.weight(1f)
                        )
                        DragonGoldActionButton(
                            label = stringResource(R.string.settings_save),
                            fontSize = 12.sp,
                            letterSpacing = 0.8.sp,
                            tag = "hud_editor_save",
                            onClick = { onSave(draftLayout) },
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                }
            }
        }
    }
}
