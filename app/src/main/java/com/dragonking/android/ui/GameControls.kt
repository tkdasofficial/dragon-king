package com.dragonking.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.ControlsSettingsState
import com.dragonking.android.settings.HudElementTransform
import com.dragonking.android.settings.JoystickMode
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.DragonIvory
import com.dragonking.android.ui.theme.McCrimsonBottom
import com.dragonking.android.ui.theme.McCrimsonFace
import com.dragonking.android.ui.theme.McCrimsonLip
import com.dragonking.android.ui.theme.McCrimsonPressed
import com.dragonking.android.ui.theme.McCrimsonTop
import com.dragonking.android.ui.theme.McEmeraldBottom
import com.dragonking.android.ui.theme.McEmeraldFace
import com.dragonking.android.ui.theme.McEmeraldInner
import com.dragonking.android.ui.theme.McEmeraldLip
import com.dragonking.android.ui.theme.McEmeraldPressed
import com.dragonking.android.ui.theme.McEmeraldTop
import com.dragonking.android.ui.theme.McObsidian
import com.dragonking.android.ui.theme.McSlateBottom
import com.dragonking.android.ui.theme.McSlateFace
import com.dragonking.android.ui.theme.McSlateInner
import com.dragonking.android.ui.theme.McSlateLip
import com.dragonking.android.ui.theme.McSlatePressed
import com.dragonking.android.ui.theme.McSlateTop
import com.dragonking.android.ui.theme.McXpGreen
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiGlassInset
import kotlin.math.hypot

/**
 * 2.5D Minecraft-style beveled block touch controls & optional tactical joystick.
 * Honors ControlMode (Buttons / Joystick), JoystickMode (Fixed / Dynamic), and CustomHudLayout.
 */
@Composable
fun GameTouchControls(
    onLeftChanged: (Boolean) -> Unit,
    onRightChanged: (Boolean) -> Unit,
    onJumpChanged: (Boolean) -> Unit,
    onFireChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    controlsSettings: ControlsSettingsState = ControlsSettingsState(),
    enabled: Boolean = true
) {
    val hud = controlsSettings.hudLayout
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val areaWPx = with(density) { maxWidth.toPx() }
        val areaHPx = with(density) { maxHeight.toPx() }
        val fireBaseOffsetPx = with(density) { (-84).dp.toPx() }

        val moveT = hud.moveControl.clamped()
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .graphicsLayer {
                    translationX = areaWPx * moveT.offsetXFraction
                    translationY = areaHPx * moveT.offsetYFraction
                    scaleX = moveT.scale
                    scaleY = moveT.scale
                    alpha = moveT.alpha
                }
        ) {
            if (controlsSettings.controlMode == ControlMode.BUTTONS) {
                HorizontalDPad(
                    enabled = enabled,
                    onLeftChanged = onLeftChanged,
                    onRightChanged = onRightChanged
                )
            } else {
                TacticalJoystickControl(
                    mode = controlsSettings.joystickMode,
                    enabled = enabled,
                    onLeftChanged = onLeftChanged,
                    onRightChanged = onRightChanged
                )
            }
        }

        val fireT = hud.fireButton.clamped()
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .graphicsLayer {
                    translationX = fireBaseOffsetPx + (areaWPx * fireT.offsetXFraction)
                    translationY = areaHPx * fireT.offsetYFraction
                    scaleX = fireT.scale
                    scaleY = fireT.scale
                    alpha = fireT.alpha
                }
        ) {
            PixelActionButton(
                label = "FIRE",
                kind = PixelIconKind.FIRE,
                faceColor = McCrimsonFace.copy(alpha = 0.86f),
                pressedFaceColor = McCrimsonPressed.copy(alpha = 0.95f),
                bevelLight = McCrimsonTop,
                bevelDark = McCrimsonBottom,
                lipColor = McCrimsonLip,
                accentBorder = DragonAmber,
                contentDesc = "Breathe Fire",
                tag = "fire_button",
                enabled = enabled,
                onPressedChange = onFireChanged
            )
        }

        val jumpT = hud.jumpButton.clamped()
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .graphicsLayer {
                    translationX = areaWPx * jumpT.offsetXFraction
                    translationY = areaHPx * jumpT.offsetYFraction
                    scaleX = jumpT.scale
                    scaleY = jumpT.scale
                    alpha = jumpT.alpha
                }
        ) {
            PixelActionButton(
                label = "JUMP",
                kind = PixelIconKind.JUMP,
                faceColor = McEmeraldFace.copy(alpha = 0.86f),
                pressedFaceColor = McEmeraldPressed.copy(alpha = 0.95f),
                bevelLight = McEmeraldTop,
                bevelDark = McEmeraldBottom,
                lipColor = McEmeraldLip,
                accentBorder = McEmeraldInner,
                contentDesc = "Jump",
                tag = "jump_button",
                enabled = enabled,
                onPressedChange = onJumpChanged
            )
        }
    }
}

private enum class PixelIconKind {
    LEFT, RIGHT, FIRE, JUMP
}

@Composable
internal fun HudMovePreviewBadge(controlMode: ControlMode) {
    if (controlMode == ControlMode.BUTTONS) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            DPadDirectionBlock(
                kind = PixelIconKind.LEFT,
                pressed = false,
                contentDesc = "Move Left Preview",
                tag = "hud_preview_left"
            )
            DPadDirectionBlock(
                kind = PixelIconKind.RIGHT,
                pressed = false,
                contentDesc = "Move Right Preview",
                tag = "hud_preview_right"
            )
        }
    } else {
        JoystickVisualBase(
            knobOffsetPx = Offset.Zero,
            active = false,
            modifier = Modifier.size(118.dp)
        )
    }
}

@Composable
internal fun HudFirePreviewBadge() {
    PixelActionButtonVisual(
        label = "FIRE",
        kind = PixelIconKind.FIRE,
        pressed = false,
        faceColor = McCrimsonFace.copy(alpha = 0.86f),
        pressedFaceColor = McCrimsonPressed.copy(alpha = 0.95f),
        bevelLight = McCrimsonTop,
        bevelDark = McCrimsonBottom,
        lipColor = McCrimsonLip,
        accentBorder = DragonAmber
    )
}

@Composable
internal fun HudJumpPreviewBadge() {
    PixelActionButtonVisual(
        label = "JUMP",
        kind = PixelIconKind.JUMP,
        pressed = false,
        faceColor = McEmeraldFace.copy(alpha = 0.86f),
        pressedFaceColor = McEmeraldPressed.copy(alpha = 0.95f),
        bevelLight = McEmeraldTop,
        bevelDark = McEmeraldBottom,
        lipColor = McEmeraldLip,
        accentBorder = McEmeraldInner
    )
}

@Composable
private fun TacticalJoystickControl(
    mode: JoystickMode,
    enabled: Boolean,
    onLeftChanged: (Boolean) -> Unit,
    onRightChanged: (Boolean) -> Unit
) {
    val density = LocalDensity.current
    val baseSize = 118.dp
    val zoneWidth = if (mode == JoystickMode.DYNAMIC) 172.dp else baseSize
    val zoneHeight = if (mode == JoystickMode.DYNAMIC) 136.dp else baseSize
    val baseRadiusPx = with(density) { (baseSize / 2f).toPx() }
    val baseSizePx = with(density) { baseSize.toPx() }
    val zoneWidthPx = with(density) { zoneWidth.toPx() }
    val zoneHeightPx = with(density) { zoneHeight.toPx() }
    val maxTravelPx = baseRadiusPx * 0.56f
    val deadzonePx = baseRadiusPx * 0.16f

    var active by remember { mutableStateOf(false) }
    var anchorX by remember { mutableFloatStateOf(0f) }
    var anchorY by remember { mutableFloatStateOf(0f) }
    var knobDx by remember { mutableFloatStateOf(0f) }
    var knobDy by remember { mutableFloatStateOf(0f) }
    var leftActive by remember { mutableStateOf(false) }
    var rightActive by remember { mutableStateOf(false) }

    val currentEnabled by rememberUpdatedState(enabled)
    val currentMode by rememberUpdatedState(mode)
    val currentOnLeftChanged by rememberUpdatedState(onLeftChanged)
    val currentOnRightChanged by rememberUpdatedState(onRightChanged)

    fun releaseJoystick() {
        active = false
        knobDx = 0f
        knobDy = 0f
        anchorX = 0f
        anchorY = 0f
        if (leftActive) {
            leftActive = false
            currentOnLeftChanged(false)
        }
        if (rightActive) {
            rightActive = false
            currentOnRightChanged(false)
        }
    }

    LaunchedEffect(enabled) {
        if (!enabled) releaseJoystick()
    }
    DisposableEffect(Unit) {
        onDispose { releaseJoystick() }
    }

    Box(
        modifier = Modifier
            .size(width = zoneWidth, height = zoneHeight)
            .testTag("joystick_pad")
            .semantics {
                contentDescription = if (mode == JoystickMode.DYNAMIC) {
                    "Dynamic Movement Joystick"
                } else {
                    "Fixed Movement Joystick"
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var activePointerId: PointerId? = null
                    var originX = 0f
                    var originY = 0f

                    fun updateVector(px: Float, py: Float, isPressed: Boolean) {
                        if (!isPressed || !currentEnabled) {
                            activePointerId = null
                            releaseJoystick()
                            return
                        }
                        val dx = px - originX
                        val dy = py - originY
                        val dist = hypot(dx, dy)
                        val clampedDx: Float
                        val clampedDy: Float
                        if (dist > maxTravelPx && dist > 0.001f) {
                            val ratio = maxTravelPx / dist
                            clampedDx = dx * ratio
                            clampedDy = dy * ratio
                        } else {
                            clampedDx = dx
                            clampedDy = dy
                        }
                        knobDx = clampedDx
                        knobDy = clampedDy
                        val nextLeft = clampedDx < -deadzonePx
                        val nextRight = clampedDx > deadzonePx
                        if (nextLeft != leftActive) {
                            leftActive = nextLeft
                            currentOnLeftChanged(nextLeft)
                        }
                        if (nextRight != rightActive) {
                            rightActive = nextRight
                            currentOnRightChanged(nextRight)
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (!currentEnabled) {
                                activePointerId = null
                                releaseJoystick()
                                continue
                            }
                            if (activePointerId == null) {
                                val down = event.changes.firstOrNull { change ->
                                    change.pressed &&
                                        change.changedToDownIgnoreConsumed() &&
                                        change.position.x in 0f..size.width.toFloat() &&
                                        change.position.y in 0f..size.height.toFloat()
                                }
                                if (down != null) {
                                    activePointerId = down.id
                                    val cxDefault = size.width / 2f
                                    val cyDefault = size.height / 2f
                                    val activeMode = currentMode
                                    originX = if (activeMode == JoystickMode.DYNAMIC) down.position.x else cxDefault
                                    originY = if (activeMode == JoystickMode.DYNAMIC) down.position.y else cyDefault
                                    anchorX = originX - cxDefault
                                    anchorY = originY - cyDefault
                                    active = true
                                    updateVector(down.position.x, down.position.y, true)
                                    down.consume()
                                }
                            } else {
                                val tracked = event.changes.firstOrNull { it.id == activePointerId }
                                if (tracked == null || !tracked.pressed) {
                                    updateVector(0f, 0f, false)
                                } else {
                                    updateVector(tracked.position.x, tracked.position.y, true)
                                    tracked.consume()
                                }
                            }
                        }
                    } finally {
                        activePointerId = null
                        releaseJoystick()
                    }
                }
            },
        contentAlignment = if (mode == JoystickMode.DYNAMIC) Alignment.BottomStart else Alignment.Center
    ) {
        JoystickVisualBase(
            knobOffsetProvider = { Offset(knobDx, knobDy) },
            activeProvider = { active },
            modifier = Modifier
                .size(baseSize)
                .graphicsLayer {
                    if (currentMode == JoystickMode.DYNAMIC && active) {
                        translationX = anchorX + (zoneWidthPx - baseSizePx) * 0.5f
                        translationY = anchorY - (zoneHeightPx - baseSizePx) * 0.5f
                    } else {
                        translationX = 0f
                        translationY = 0f
                    }
                }
        )
    }
}

@Composable
private fun JoystickVisualBase(
    knobOffsetPx: Offset,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    JoystickVisualBase(
        knobOffsetProvider = { knobOffsetPx },
        activeProvider = { active },
        modifier = modifier
    )
}

@Composable
private fun JoystickVisualBase(
    knobOffsetProvider: () -> Offset,
    activeProvider: () -> Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val knobOffsetPx = knobOffsetProvider()
            val active = activeProvider()
            val r = minOf(size.width, size.height) * 0.45f
            val center = Offset(size.width * 0.5f, size.height * 0.5f)

            drawCircle(
                color = Color(0xA60E121B),
                radius = r,
                center = center
            )
            drawCircle(
                color = if (active) UiBorderGold else UiBorderSubtle,
                radius = r,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx())
            )
            drawCircle(
                color = Color(0x36FFFFFF),
                radius = r * 0.62f,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
            )

            // Subtle left/right directional ticks on the outer bezel
            drawLine(
                color = if (knobOffsetPx.x < -6f) DragonGold else Color(0x66ADB8CE),
                start = Offset(center.x - r * 0.82f, center.y),
                end = Offset(center.x - r * 0.68f, center.y),
                strokeWidth = 2.dp.toPx()
            )
            drawLine(
                color = if (knobOffsetPx.x > 6f) DragonGold else Color(0x66ADB8CE),
                start = Offset(center.x + r * 0.68f, center.y),
                end = Offset(center.x + r * 0.82f, center.y),
                strokeWidth = 2.dp.toPx()
            )

            // Tactical floating thumb puck
            val knobCenter = Offset(center.x + knobOffsetPx.x, center.y + knobOffsetPx.y)
            val knobR = r * 0.40f
            drawCircle(
                color = Color(0x66000000),
                radius = knobR,
                center = Offset(knobCenter.x, knobCenter.y + 2.dp.toPx())
            )
            drawCircle(
                color = if (active) Color(0xFF424B60) else Color(0xFF2B3242),
                radius = knobR,
                center = knobCenter
            )
            drawCircle(
                color = if (active) DragonGold else McSlateTop,
                radius = knobR,
                center = knobCenter,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8.dp.toPx())
            )
            drawCircle(
                color = if (active) DragonGold else DragonIvory.copy(alpha = 0.7f),
                radius = knobR * 0.28f,
                center = knobCenter
            )
        }
    }
}

@Composable
private fun HorizontalDPad(
    enabled: Boolean,
    onLeftChanged: (Boolean) -> Unit,
    onRightChanged: (Boolean) -> Unit
) {
    var leftActive by remember { mutableStateOf(false) }
    var rightActive by remember { mutableStateOf(false) }

    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnLeftChanged by rememberUpdatedState(onLeftChanged)
    val currentOnRightChanged by rememberUpdatedState(onRightChanged)

    fun releasePad() {
        if (leftActive) {
            leftActive = false
            currentOnLeftChanged(false)
        }
        if (rightActive) {
            rightActive = false
            currentOnRightChanged(false)
        }
    }

    LaunchedEffect(enabled) {
        if (!enabled) releasePad()
    }
    DisposableEffect(Unit) {
        onDispose { releasePad() }
    }

    Row(
        modifier = Modifier
            .testTag("dpad_pad")
            .semantics { contentDescription = "Move Left and Right Pad" }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    val activePointers = mutableMapOf<PointerId, Float>()
                    fun syncDirections() {
                        if (!currentEnabled || activePointers.isEmpty()) {
                            releasePad()
                            return
                        }
                        val halfWidth = size.width / 2f
                        val isLeft = activePointers.values.any { it < halfWidth }
                        val isRight = activePointers.values.any { it >= halfWidth }
                        if (isLeft != leftActive) {
                            leftActive = isLeft
                            currentOnLeftChanged(isLeft)
                        }
                        if (isRight != rightActive) {
                            rightActive = isRight
                            currentOnRightChanged(isRight)
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (!currentEnabled) {
                                activePointers.clear()
                                releasePad()
                                continue
                            }
                            for (change in event.changes) {
                                if (change.pressed) {
                                    val inside = change.position.x in 0f..size.width.toFloat() &&
                                        change.position.y in 0f..size.height.toFloat()
                                    if (change.id in activePointers ||
                                        (inside && (change.changedToDownIgnoreConsumed() || event.type == PointerEventType.Press))
                                    ) {
                                        activePointers[change.id] = change.position.x
                                        change.consume()
                                    }
                                } else {
                                    if (activePointers.remove(change.id) != null) {
                                        change.consume()
                                    }
                                }
                            }
                            activePointers.keys.retainAll { trackedId ->
                                event.changes.any { it.id == trackedId && it.pressed }
                            }
                            syncDirections()
                        }
                    } finally {
                        activePointers.clear()
                        releasePad()
                    }
                }
            },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        DPadDirectionBlock(
            kind = PixelIconKind.LEFT,
            pressed = leftActive,
            contentDesc = "Move Left",
            tag = "dpad_left"
        )
        DPadDirectionBlock(
            kind = PixelIconKind.RIGHT,
            pressed = rightActive,
            contentDesc = "Move Right",
            tag = "dpad_right"
        )
    }
}

@Composable
private fun DPadDirectionBlock(
    kind: PixelIconKind,
    pressed: Boolean,
    contentDesc: String,
    tag: String
) {
    val faceColor = if (pressed) McSlatePressed else McSlateFace
    val bevelLight = if (pressed) DragonGold else McSlateTop
    val bevelDark = McSlateBottom

    Box(
        modifier = Modifier
            .size(width = 68.dp, height = 64.dp)
            .graphicsLayer { translationY = if (pressed) 3f else 0f }
            .pixelBevelBlock(
                faceColor = faceColor,
                outerBorder = McObsidian,
                innerBorder = if (pressed) DragonGold else McSlateInner,
                bevelTopLeft = if (pressed) bevelDark else bevelLight,
                bevelBottomRight = if (pressed) bevelLight else bevelDark,
                depthLip = if (pressed) 1.dp else 4.dp,
                lipColor = McSlateLip
            )
            .testTag(tag)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        PixelGlyphIcon(
            kind = kind,
            primaryColor = if (pressed) DragonGold else DragonIvory,
            secondaryColor = DragonAmber,
            modifier = Modifier.size(30.dp)
        )
    }
}

@Composable
private fun PixelActionButton(
    label: String,
    kind: PixelIconKind,
    faceColor: Color,
    pressedFaceColor: Color,
    bevelLight: Color,
    bevelDark: Color,
    lipColor: Color,
    accentBorder: Color,
    contentDesc: String,
    tag: String,
    enabled: Boolean,
    onPressedChange: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnPressedChange by rememberUpdatedState(onPressedChange)

    fun releaseButton() {
        if (pressed) {
            pressed = false
            currentOnPressedChange(false)
        }
    }

    LaunchedEffect(enabled) {
        if (!enabled) releaseButton()
    }
    DisposableEffect(Unit) {
        onDispose { releaseButton() }
    }

    PixelActionButtonVisual(
        label = label,
        kind = kind,
        pressed = pressed,
        faceColor = faceColor,
        pressedFaceColor = pressedFaceColor,
        bevelLight = bevelLight,
        bevelDark = bevelDark,
        lipColor = lipColor,
        accentBorder = accentBorder,
        modifier = Modifier
            .testTag(tag)
            .semantics { contentDescription = contentDesc }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    val activePointers = mutableSetOf<PointerId>()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (!currentEnabled) {
                                activePointers.clear()
                                releaseButton()
                                continue
                            }
                            for (change in event.changes) {
                                if (change.pressed) {
                                    val inside = change.position.x in 0f..size.width.toFloat() &&
                                        change.position.y in 0f..size.height.toFloat()
                                    if (change.id in activePointers ||
                                        (inside && (change.changedToDownIgnoreConsumed() || event.type == PointerEventType.Press))
                                    ) {
                                        activePointers.add(change.id)
                                        change.consume()
                                    }
                                } else {
                                    if (activePointers.remove(change.id)) {
                                        change.consume()
                                    }
                                }
                            }
                            activePointers.retainAll { trackedId ->
                                event.changes.any { it.id == trackedId && it.pressed }
                            }
                            val shouldBePressed = activePointers.isNotEmpty()
                            if (shouldBePressed != pressed) {
                                pressed = shouldBePressed
                                currentOnPressedChange(shouldBePressed)
                            }
                        }
                    } finally {
                        activePointers.clear()
                        releaseButton()
                    }
                }
            }
    )
}

@Composable
private fun PixelActionButtonVisual(
    label: String,
    kind: PixelIconKind,
    pressed: Boolean,
    faceColor: Color,
    pressedFaceColor: Color,
    bevelLight: Color,
    bevelDark: Color,
    lipColor: Color,
    accentBorder: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(width = 70.dp, height = 64.dp)
            .graphicsLayer { translationY = if (pressed) 3f else 0f }
            .pixelBevelBlock(
                faceColor = if (pressed) pressedFaceColor else faceColor,
                outerBorder = McObsidian,
                innerBorder = if (pressed) DragonIvory else accentBorder,
                bevelTopLeft = if (pressed) bevelDark else bevelLight,
                bevelBottomRight = if (pressed) bevelLight else bevelDark,
                depthLip = if (pressed) 1.dp else 4.dp,
                lipColor = lipColor
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            PixelGlyphIcon(
                kind = kind,
                primaryColor = DragonIvory,
                secondaryColor = DragonGold,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = if (pressed) DragonGold else DragonIvory
            )
        }
    }
}

/**
 * 2.5D Minecraft-style stone/wood/emerald beveled slab border modifier.
 * Features sunlit top-left bevel, crisp inner stone groove, shaded bottom-right rim,
 * obsidian outer frame, and a 3D bottom extrusion lip.
 */
fun Modifier.pixelBevelBlock(
    faceColor: Color,
    outerBorder: Color = McObsidian,
    innerBorder: Color = McSlateInner,
    bevelTopLeft: Color = McSlateTop,
    bevelBottomRight: Color = McSlateBottom,
    depthLip: Dp = 3.dp,
    lipColor: Color = McSlateLip
): Modifier = this
    .background(faceColor)
    .drawBehind {
        val w = size.width
        val h = size.height
        val p = 2.dp.toPx()
        val lip = depthLip.toPx().coerceAtMost(h * 0.2f)
        if (w <= p * 4f || h <= p * 4f) return@drawBehind

        // 2.5D Bottom extrusion slab lip underneath the block face
        if (lip > 0.5f) {
            drawRect(color = lipColor, topLeft = Offset(p, h - p - lip), size = Size(w - p * 2, lip))
        }

        val faceBottom = h - lip

        // Sunlit top-left 3D bevel highlight inside border
        drawRect(color = bevelTopLeft, topLeft = Offset(p * 2, p * 2), size = Size(w - p * 4, p))
        drawRect(color = bevelTopLeft, topLeft = Offset(p * 2, p * 2), size = Size(p, (faceBottom - p * 4).coerceAtLeast(0f)))

        // Shaded bottom-right 3D bevel shadow inside border
        if (faceBottom > p * 4f) {
            drawRect(color = bevelBottomRight, topLeft = Offset(p * 2, faceBottom - p * 3), size = Size(w - p * 4, p))
            drawRect(color = bevelBottomRight, topLeft = Offset(w - p * 3, p * 2), size = Size(p, faceBottom - p * 4))
        }

        // Inner Minecraft slab groove frame
        drawRect(color = innerBorder, topLeft = Offset(p, p), size = Size(w - p * 2, p))
        drawRect(color = innerBorder, topLeft = Offset(p, faceBottom - p * 2), size = Size(w - p * 2, p))
        drawRect(color = innerBorder, topLeft = Offset(p, p), size = Size(p, (faceBottom - p * 2).coerceAtLeast(0f)))
        drawRect(color = innerBorder, topLeft = Offset(w - p * 2, p), size = Size(p, (faceBottom - p * 2).coerceAtLeast(0f)))

        // Crisp 90-degree dark obsidian outer frame
        drawRect(color = outerBorder, topLeft = Offset(0f, 0f), size = Size(w, p))
        drawRect(color = outerBorder, topLeft = Offset(0f, h - p), size = Size(w, p))
        drawRect(color = outerBorder, topLeft = Offset(0f, 0f), size = Size(p, h))
        drawRect(color = outerBorder, topLeft = Offset(w - p, 0f), size = Size(p, h))
    }

enum class PixelHudIconKind {
    HEART_FULL,
    HEART_EMPTY,
    GEM,
    COIN,
    CLOCK,
    PAUSE,
    SOUND_ON,
    SOUND_OFF,
    FLAME,
    RESET,
    HOME,
    STAR_FULL,
    STAR_EMPTY,
    NEXT,
    PLAY,
    DRAGON_CREST,
    REWARDS,
    SETTINGS,
    CHARACTERS,
    SKILLS,
    INVENTORY,
    QUESTS,
    SHOP,
    MAP,
    CLOSE_X,
    MODE_RANK,
    MODE_PVP,
    MODE_CHALLENGE,
    CREATE_ROOM,
    LOCK,
    RED_HEX_GEM,
    MAIL,
    DRAGON_PASS,
    STATS,
    CONTROLS,
    GRAPHICS,
    VIBRATION,
    NOTIFICATIONS,
    HUD_EDIT,
    EVENTS,
    DELETE,
    CHECK,
    SHIELD,
    POTION,
    NEWS,
    GIFT
}

@Composable
fun PixelHudIcon(
    kind: PixelHudIconKind,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val u = minOf(w, h) / 24f
        val strokeThin = (1.5f * u).coerceAtLeast(1f)
        val strokeMed = (2.0f * u).coerceAtLeast(1.25f)

        fun pt(gx: Float, gy: Float) = Offset(gx * u, gy * u)

        when (kind) {
            PixelHudIconKind.HEART_FULL -> {
                val heart = androidx.compose.ui.graphics.Path().apply {
                    moveTo(12f * u, 20.5f * u)
                    cubicTo(12f * u, 20.5f * u, 3f * u, 14.4f * u, 3f * u, 8.6f * u)
                    cubicTo(3f * u, 5.4f * u, 5.4f * u, 3.3f * u, 8.2f * u, 3.3f * u)
                    cubicTo(10.0f * u, 3.3f * u, 11.3f * u, 4.3f * u, 12f * u, 5.7f * u)
                    cubicTo(12.7f * u, 4.3f * u, 14.0f * u, 3.3f * u, 15.8f * u, 3.3f * u)
                    cubicTo(18.6f * u, 3.3f * u, 21f * u, 5.4f * u, 21f * u, 8.6f * u)
                    cubicTo(21f * u, 14.4f * u, 12f * u, 20.5f * u, 12f * u, 20.5f * u)
                    close()
                }
                drawPath(path = heart, color = tint)
                drawCircle(
                    color = Color(0x66FFFFFF),
                    radius = 1.6f * u,
                    center = pt(7.6f, 7.6f)
                )
            }
            PixelHudIconKind.HEART_EMPTY -> {
                val heart = androidx.compose.ui.graphics.Path().apply {
                    moveTo(12f * u, 20.2f * u)
                    cubicTo(12f * u, 20.2f * u, 3.3f * u, 14.2f * u, 3.3f * u, 8.6f * u)
                    cubicTo(3.3f * u, 5.6f * u, 5.6f * u, 3.6f * u, 8.2f * u, 3.6f * u)
                    cubicTo(10.0f * u, 3.6f * u, 11.3f * u, 4.6f * u, 12f * u, 5.9f * u)
                    cubicTo(12.7f * u, 4.6f * u, 14.0f * u, 3.6f * u, 15.8f * u, 3.6f * u)
                    cubicTo(18.4f * u, 3.6f * u, 20.7f * u, 5.6f * u, 20.7f * u, 8.6f * u)
                    cubicTo(20.7f * u, 14.2f * u, 12f * u, 20.2f * u, 12f * u, 20.2f * u)
                    close()
                }
                drawPath(
                    path = heart,
                    color = tint.copy(alpha = 0.5f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeMed,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
            }
            PixelHudIconKind.GEM -> {
                val gem = androidx.compose.ui.graphics.Path().apply {
                    moveTo(6.5f * u, 4f * u)
                    lineTo(17.5f * u, 4f * u)
                    lineTo(21.5f * u, 9.5f * u)
                    lineTo(12f * u, 20.5f * u)
                    lineTo(2.5f * u, 9.5f * u)
                    close()
                }
                drawPath(path = gem, color = tint)
                drawLine(color = Color(0x55FFFFFF), start = pt(3f, 9.5f), end = pt(21f, 9.5f), strokeWidth = 1.2f * u)
                drawLine(color = Color(0x55FFFFFF), start = pt(8.5f, 4.2f), end = pt(12f, 20f), strokeWidth = 1.1f * u)
                drawLine(color = Color(0x40000000), start = pt(15.5f, 4.2f), end = pt(12f, 20f), strokeWidth = 1.1f * u)
            }
            PixelHudIconKind.COIN -> {
                // Sleek gold coin medallion with recessed inner ring & emblem bar
                drawCircle(color = Color(0xFF8C5600), radius = 10f * u, center = pt(12f, 12.6f))
                drawCircle(color = tint, radius = 9.8f * u, center = pt(12f, 11.7f))
                drawCircle(
                    color = Color(0xFFFFF3B0),
                    radius = 7.4f * u,
                    center = pt(12f, 11.7f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.3f * u)
                )
                drawRoundRect(
                    color = Color(0xFFB36B00),
                    topLeft = pt(10.8f, 7.6f),
                    size = Size(2.4f * u, 8.2f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * u, 1f * u)
                )
            }
            PixelHudIconKind.RED_HEX_GEM -> {
                // Crisp faceted 6-sided crimson hexagon gem
                fun hexPath(r: Float, cyOffset: Float = 0f): androidx.compose.ui.graphics.Path {
                    return androidx.compose.ui.graphics.Path().apply {
                        for (i in 0 until 6) {
                            val angle = Math.toRadians((60.0 * i) - 90.0)
                            val px = 12f * u + r * kotlin.math.cos(angle).toFloat()
                            val py = (12f + cyOffset) * u + r * kotlin.math.sin(angle).toFloat()
                            if (i == 0) moveTo(px, py) else lineTo(px, py)
                        }
                        close()
                    }
                }
                drawPath(path = hexPath(10.3f * u, 0.5f), color = Color(0xFF54090D))
                drawPath(path = hexPath(9.8f * u), color = tint)
                // Upper-left bright ruby facet
                val upperFacet = androidx.compose.ui.graphics.Path().apply {
                    moveTo(12f * u, 2.2f * u)
                    lineTo(12f * u, 12f * u)
                    lineTo(3.6f * u, 7.2f * u)
                    close()
                }
                drawPath(path = upperFacet, color = Color(0xFFFF7A70))
                // Inner center hexagon facet
                drawPath(path = hexPath(5.0f * u), color = Color(0xFFFF4B44))
                drawPath(
                    path = hexPath(9.8f * u),
                    color = Color(0x66FFFFFF),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.0f * u)
                )
            }
            PixelHudIconKind.CLOCK -> {
                drawLine(color = tint, start = pt(10f, 2.5f), end = pt(14f, 2.5f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(
                    color = tint,
                    radius = 8.4f * u,
                    center = pt(12f, 13f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawLine(color = tint, start = pt(12f, 13f), end = pt(12f, 8.2f), strokeWidth = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(12f, 13f), end = pt(15.6f, 14.5f), strokeWidth = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            PixelHudIconKind.PAUSE -> {
                drawRoundRect(
                    color = tint,
                    topLeft = pt(6f, 4.5f),
                    size = Size(4.2f * u, 15f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.2f * u, 1.2f * u)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = pt(13.8f, 4.5f),
                    size = Size(4.2f * u, 15f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.2f * u, 1.2f * u)
                )
            }
            PixelHudIconKind.SOUND_ON -> {
                val speaker = androidx.compose.ui.graphics.Path().apply {
                    moveTo(3.5f * u, 9.2f * u)
                    lineTo(7.8f * u, 9.2f * u)
                    lineTo(13f * u, 4.6f * u)
                    lineTo(13f * u, 19.4f * u)
                    lineTo(7.8f * u, 14.8f * u)
                    lineTo(3.5f * u, 14.8f * u)
                    close()
                }
                drawPath(path = speaker, color = tint)
                drawArc(
                    color = tint,
                    startAngle = -50f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = pt(13.5f, 7.6f),
                    size = Size(4.8f * u, 8.8f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                )
                drawArc(
                    color = tint,
                    startAngle = -55f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = pt(15f, 4.8f),
                    size = Size(6.8f * u, 14.4f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                )
            }
            PixelHudIconKind.SOUND_OFF -> {
                val speaker = androidx.compose.ui.graphics.Path().apply {
                    moveTo(3.5f * u, 9.2f * u)
                    lineTo(7.8f * u, 9.2f * u)
                    lineTo(13f * u, 4.6f * u)
                    lineTo(13f * u, 19.4f * u)
                    lineTo(7.8f * u, 14.8f * u)
                    lineTo(3.5f * u, 14.8f * u)
                    close()
                }
                drawPath(path = speaker, color = tint.copy(alpha = 0.8f))
                drawLine(color = tint, start = pt(16f, 9f), end = pt(21f, 15f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(21f, 9f), end = pt(16f, 15f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            PixelHudIconKind.FLAME -> {
                val flame = androidx.compose.ui.graphics.Path().apply {
                    moveTo(12.5f * u, 2.2f * u)
                    cubicTo(12.5f * u, 2.2f * u, 18.8f * u, 7.5f * u, 18.8f * u, 13.6f * u)
                    cubicTo(18.8f * u, 17.8f * u, 15.8f * u, 21f * u, 12f * u, 21f * u)
                    cubicTo(8.2f * u, 21f * u, 5.2f * u, 17.8f * u, 5.2f * u, 13.8f * u)
                    cubicTo(5.2f * u, 10.6f * u, 7.3f * u, 7.8f * u, 8.8f * u, 6.5f * u)
                    cubicTo(8.5f * u, 8.8f * u, 9.8f * u, 9.8f * u, 10.8f * u, 9.2f * u)
                    cubicTo(11.4f * u, 6.8f * u, 12.5f * u, 2.2f * u, 12.5f * u, 2.2f * u)
                    close()
                }
                drawPath(path = flame, color = tint)
                val inner = androidx.compose.ui.graphics.Path().apply {
                    moveTo(12f * u, 11.4f * u)
                    cubicTo(14.3f * u, 13.5f * u, 14.6f * u, 18.4f * u, 12f * u, 18.4f * u)
                    cubicTo(9.4f * u, 18.4f * u, 9.7f * u, 13.5f * u, 12f * u, 11.4f * u)
                    close()
                }
                drawPath(path = inner, color = Color(0x88FFF3C4))
            }
            PixelHudIconKind.RESET -> {
                drawArc(
                    color = tint,
                    startAngle = -35f,
                    sweepAngle = 275f,
                    useCenter = false,
                    topLeft = pt(4.5f, 4.5f),
                    size = Size(15f * u, 15f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                )
                val arrow = androidx.compose.ui.graphics.Path().apply {
                    moveTo(19.5f * u, 4.5f * u)
                    lineTo(19.5f * u, 10.2f * u)
                    lineTo(13.8f * u, 10.2f * u)
                    close()
                }
                drawPath(path = arrow, color = tint)
            }
            PixelHudIconKind.HOME -> {
                val roof = androidx.compose.ui.graphics.Path().apply {
                    moveTo(12f * u, 3.2f * u)
                    lineTo(21f * u, 10.8f * u)
                    lineTo(18.6f * u, 10.8f * u)
                    lineTo(18.6f * u, 19.8f * u)
                    lineTo(14.2f * u, 19.8f * u)
                    lineTo(14.2f * u, 14f * u)
                    lineTo(9.8f * u, 14f * u)
                    lineTo(9.8f * u, 19.8f * u)
                    lineTo(5.4f * u, 19.8f * u)
                    lineTo(5.4f * u, 10.8f * u)
                    lineTo(3f * u, 10.8f * u)
                    close()
                }
                drawPath(path = roof, color = tint)
            }
            PixelHudIconKind.STAR_FULL -> {
                val star = androidx.compose.ui.graphics.Path().apply {
                    for (i in 0 until 10) {
                        val r = if (i % 2 == 0) 9.8f * u else 4.3f * u
                        val angle = Math.toRadians((36.0 * i) - 90.0)
                        val px = 12f * u + r * kotlin.math.cos(angle).toFloat()
                        val py = 12.4f * u + r * kotlin.math.sin(angle).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(path = star, color = tint)
            }
            PixelHudIconKind.STAR_EMPTY -> {
                val star = androidx.compose.ui.graphics.Path().apply {
                    for (i in 0 until 10) {
                        val r = if (i % 2 == 0) 9.2f * u else 4.1f * u
                        val angle = Math.toRadians((36.0 * i) - 90.0)
                        val px = 12f * u + r * kotlin.math.cos(angle).toFloat()
                        val py = 12.4f * u + r * kotlin.math.sin(angle).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(
                    path = star,
                    color = tint,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeThin,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
            }
            PixelHudIconKind.NEXT -> {
                val arrow = androidx.compose.ui.graphics.Path().apply {
                    moveTo(4.5f * u, 5.2f * u)
                    lineTo(14.5f * u, 12f * u)
                    lineTo(4.5f * u, 18.8f * u)
                    close()
                }
                drawPath(path = arrow, color = tint)
                drawRoundRect(
                    color = tint,
                    topLeft = pt(16.2f, 5.4f),
                    size = Size(3.2f * u, 13.2f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * u, 1f * u)
                )
            }
            PixelHudIconKind.PLAY -> {
                val play = androidx.compose.ui.graphics.Path().apply {
                    moveTo(6.2f * u, 4.3f * u)
                    lineTo(19.6f * u, 12f * u)
                    lineTo(6.2f * u, 19.7f * u)
                    close()
                }
                drawPath(path = play, color = tint)
            }
            PixelHudIconKind.DRAGON_CREST -> {
                // Sharp crowned dragon crest silhouette
                val crown = androidx.compose.ui.graphics.Path().apply {
                    moveTo(5.2f * u, 7.6f * u)
                    lineTo(6.8f * u, 2.8f * u)
                    lineTo(9.8f * u, 5.6f * u)
                    lineTo(12f * u, 2.2f * u)
                    lineTo(14.2f * u, 5.6f * u)
                    lineTo(17.2f * u, 2.8f * u)
                    lineTo(18.8f * u, 7.6f * u)
                    close()
                }
                drawPath(path = crown, color = DragonGold)
                val shield = androidx.compose.ui.graphics.Path().apply {
                    moveTo(4.6f * u, 8.6f * u)
                    lineTo(19.4f * u, 8.6f * u)
                    lineTo(18.2f * u, 16.4f * u)
                    lineTo(12f * u, 21.2f * u)
                    lineTo(5.8f * u, 16.4f * u)
                    close()
                }
                drawPath(path = shield, color = tint)
                // Bright fierce eyes
                drawRoundRect(
                    color = DragonGold,
                    topLeft = pt(7.4f, 11.6f),
                    size = Size(3.2f * u, 2.0f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.6f * u, 0.6f * u)
                )
                drawRoundRect(
                    color = DragonGold,
                    topLeft = pt(13.4f, 11.6f),
                    size = Size(3.2f * u, 2.0f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.6f * u, 0.6f * u)
                )
                drawLine(color = Color(0x66FFF4CC), start = pt(9f, 16.6f), end = pt(15f, 16.6f), strokeWidth = 1.4f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            PixelHudIconKind.REWARDS -> {
                // Sleek gift / luck royale emblem box
                drawRoundRect(
                    color = tint,
                    topLeft = pt(4f, 9f),
                    size = Size(16f * u, 11f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f * u, 1.5f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = pt(3f, 6.2f),
                    size = Size(18f * u, 3.4f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * u, 1f * u)
                )
                drawLine(color = tint, start = pt(12f, 6.2f), end = pt(12f, 20f), strokeWidth = strokeMed)
                drawArc(
                    color = tint,
                    startAngle = 150f,
                    sweepAngle = 210f,
                    useCenter = false,
                    topLeft = pt(7.2f, 2.8f),
                    size = Size(4.6f * u, 3.8f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin)
                )
                drawArc(
                    color = tint,
                    startAngle = 180f,
                    sweepAngle = 210f,
                    useCenter = false,
                    topLeft = pt(12.2f, 2.8f),
                    size = Size(4.6f * u, 3.8f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin)
                )
            }
            PixelHudIconKind.SETTINGS -> {
                // Sharp precision 8-tooth cogwheel
                val cx = 12f * u
                val cy = 12f * u
                for (i in 0 until 8) {
                    val angle = Math.toRadians(45.0 * i)
                    val tx = cx + 8.3f * u * kotlin.math.cos(angle).toFloat()
                    val ty = cy + 8.3f * u * kotlin.math.sin(angle).toFloat()
                    drawCircle(color = tint, radius = 2.1f * u, center = Offset(tx, ty))
                }
                drawCircle(
                    color = tint,
                    radius = 6.6f * u,
                    center = Offset(cx, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.2f * u)
                )
                drawCircle(color = tint, radius = 1.6f * u, center = Offset(cx, cy))
            }
            PixelHudIconKind.CHARACTERS -> {
                // Sleek warrior / hero bust & horned crest silhouette
                drawCircle(color = tint, radius = 4.2f * u, center = pt(12f, 7.6f))
                val shoulders = androidx.compose.ui.graphics.Path().apply {
                    moveTo(4.2f * u, 20.2f * u)
                    cubicTo(4.2f * u, 14.8f * u, 7.6f * u, 13.2f * u, 12f * u, 13.2f * u)
                    cubicTo(16.4f * u, 13.2f * u, 19.8f * u, 14.8f * u, 19.8f * u, 20.2f * u)
                    close()
                }
                drawPath(path = shoulders, color = tint)
            }
            PixelHudIconKind.SKILLS -> {
                val bolt = androidx.compose.ui.graphics.Path().apply {
                    moveTo(13.8f * u, 2.5f * u)
                    lineTo(5.6f * u, 13f * u)
                    lineTo(11.4f * u, 13f * u)
                    lineTo(9.8f * u, 21.5f * u)
                    lineTo(18.4f * u, 10.6f * u)
                    lineTo(12.6f * u, 10.6f * u)
                    close()
                }
                drawPath(path = bolt, color = tint)
            }
            PixelHudIconKind.INVENTORY -> {
                // Sleek vault / chest icon
                drawRoundRect(
                    color = tint,
                    topLeft = pt(3.5f, 5f),
                    size = Size(17f * u, 14.5f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * u, 2f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawLine(color = tint, start = pt(3.5f, 10.4f), end = pt(20.5f, 10.4f), strokeWidth = strokeMed)
                drawRoundRect(
                    color = tint,
                    topLeft = pt(10.2f, 8.8f),
                    size = Size(3.6f * u, 4.2f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * u, 1f * u)
                )
            }
            PixelHudIconKind.QUESTS -> {
                drawRoundRect(
                    color = tint,
                    topLeft = pt(5f, 3.2f),
                    size = Size(14f * u, 17.6f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * u, 2f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawLine(color = tint, start = pt(8.2f, 8.2f), end = pt(15.8f, 8.2f), strokeWidth = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(8.2f, 12.2f), end = pt(15.8f, 12.2f), strokeWidth = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(8.2f, 16.2f), end = pt(13.2f, 16.2f), strokeWidth = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            PixelHudIconKind.SHOP -> {
                // Clean tactical shopping cart icon
                val cart = androidx.compose.ui.graphics.Path().apply {
                    moveTo(2.5f * u, 5f * u)
                    lineTo(5.6f * u, 5f * u)
                    lineTo(8.2f * u, 15.2f * u)
                    lineTo(18.6f * u, 15.2f * u)
                    lineTo(20.8f * u, 7.6f * u)
                    lineTo(6.4f * u, 7.6f * u)
                }
                drawPath(
                    path = cart,
                    color = tint,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeMed,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                drawCircle(color = tint, radius = 1.8f * u, center = pt(9.4f, 19f))
                drawCircle(color = tint, radius = 1.8f * u, center = pt(17.4f, 19f))
            }
            PixelHudIconKind.MAP -> {
                // Crisp folded 3-panel map vector icon
                val mapOutline = androidx.compose.ui.graphics.Path().apply {
                    moveTo(3.2f * u, 5.6f * u)
                    lineTo(9.0f * u, 3.6f * u)
                    lineTo(15.0f * u, 5.8f * u)
                    lineTo(20.8f * u, 3.8f * u)
                    lineTo(20.8f * u, 18.4f * u)
                    lineTo(15.0f * u, 20.4f * u)
                    lineTo(9.0f * u, 18.2f * u)
                    lineTo(3.2f * u, 20.2f * u)
                    close()
                }
                drawPath(
                    path = mapOutline,
                    color = tint,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeMed,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                drawLine(color = tint, start = pt(9f, 3.8f), end = pt(9f, 18.2f), strokeWidth = strokeThin)
                drawLine(color = tint, start = pt(15f, 5.8f), end = pt(15f, 20.2f), strokeWidth = strokeThin)
            }
            PixelHudIconKind.CLOSE_X -> {
                drawLine(
                    color = tint,
                    start = pt(5.5f, 5.5f),
                    end = pt(18.5f, 18.5f),
                    strokeWidth = (2.4f * u).coerceAtLeast(1.5f),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = pt(18.5f, 5.5f),
                    end = pt(5.5f, 18.5f),
                    strokeWidth = (2.4f * u).coerceAtLeast(1.5f),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
            PixelHudIconKind.MODE_RANK -> {
                // Crisp Trophy / Rank emblem
                val cup = androidx.compose.ui.graphics.Path().apply {
                    moveTo(6.5f * u, 4f * u)
                    lineTo(17.5f * u, 4f * u)
                    lineTo(16.6f * u, 11.4f * u)
                    cubicTo(16.2f * u, 14.2f * u, 14.2f * u, 15.6f * u, 12f * u, 15.6f * u)
                    cubicTo(9.8f * u, 15.6f * u, 7.8f * u, 14.2f * u, 7.4f * u, 11.4f * u)
                    close()
                }
                drawPath(path = cup, color = tint)
                drawLine(color = tint, start = pt(12f, 15.2f), end = pt(12f, 19f), strokeWidth = strokeMed)
                drawLine(color = tint, start = pt(8f, 19.6f), end = pt(16f, 19.6f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawArc(
                    color = tint,
                    startAngle = 90f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = pt(3.2f, 5.4f),
                    size = Size(3.6f * u, 5.6f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin)
                )
                drawArc(
                    color = tint,
                    startAngle = -90f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = pt(17.2f, 5.4f),
                    size = Size(3.6f * u, 5.6f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin)
                )
            }
            PixelHudIconKind.MODE_PVP -> {
                // Crisp Crossed Blades
                drawLine(color = tint, start = pt(4.5f, 4.5f), end = pt(19.5f, 19.5f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(19.5f, 4.5f), end = pt(4.5f, 19.5f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(4.5f, 15.5f), end = pt(8.5f, 19.5f), strokeWidth = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(15.5f, 19.5f), end = pt(19.5f, 15.5f), strokeWidth = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            PixelHudIconKind.MODE_CHALLENGE -> {
                val banner = androidx.compose.ui.graphics.Path().apply {
                    moveTo(5f * u, 3.5f * u)
                    lineTo(19f * u, 3.5f * u)
                    lineTo(19f * u, 20.5f * u)
                    lineTo(12f * u, 16.5f * u)
                    lineTo(5f * u, 20.5f * u)
                    close()
                }
                drawPath(path = banner, color = tint)
                drawCircle(color = Color(0x660B0F17), radius = 2.6f * u, center = pt(12f, 10f))
            }
            PixelHudIconKind.CREATE_ROOM -> {
                // Sleek arched room door / squad portal icon
                val arch = androidx.compose.ui.graphics.Path().apply {
                    moveTo(5.5f * u, 20f * u)
                    lineTo(5.5f * u, 9.5f * u)
                    cubicTo(5.5f * u, 5.5f * u, 8.2f * u, 3.6f * u, 12f * u, 3.6f * u)
                    cubicTo(15.8f * u, 3.6f * u, 18.5f * u, 5.5f * u, 18.5f * u, 9.5f * u)
                    lineTo(18.5f * u, 20f * u)
                    close()
                }
                drawPath(
                    path = arch,
                    color = tint,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                )
                drawLine(color = tint, start = pt(12f, 8.5f), end = pt(12f, 15.5f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(8.5f, 12f), end = pt(15.5f, 12f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            PixelHudIconKind.LOCK -> {
                drawArc(
                    color = tint,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = pt(7.2f, 3.6f),
                    size = Size(9.6f * u, 9.6f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = pt(4.8f, 9.6f),
                    size = Size(14.4f * u, 11f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.2f * u, 2.2f * u)
                )
                drawCircle(color = Color(0xCC0D111A), radius = 1.6f * u, center = pt(12f, 14.8f))
            }
            PixelHudIconKind.MAIL -> {
                // Sleek sealed envelope icon
                drawRoundRect(
                    color = tint,
                    topLeft = pt(2.6f, 5.2f),
                    size = Size(18.8f * u, 13.6f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * u, 2f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                val flap = androidx.compose.ui.graphics.Path().apply {
                    moveTo(3.4f * u, 6.4f * u)
                    lineTo(12f * u, 13.0f * u)
                    lineTo(20.6f * u, 6.4f * u)
                }
                drawPath(
                    path = flap,
                    color = tint,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeMed,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
            }
            PixelHudIconKind.DRAGON_PASS -> {
                // Sleek Royal Pass Ticket / Ribbon Badge
                val ticket = androidx.compose.ui.graphics.Path().apply {
                    moveTo(3.4f * u, 6.2f * u)
                    lineTo(20.6f * u, 6.2f * u)
                    lineTo(20.6f * u, 10.2f * u)
                    cubicTo(18.8f * u, 10.6f * u, 18.8f * u, 13.4f * u, 20.6f * u, 13.8f * u)
                    lineTo(20.6f * u, 17.8f * u)
                    lineTo(3.4f * u, 17.8f * u)
                    lineTo(3.4f * u, 13.8f * u)
                    cubicTo(5.2f * u, 13.4f * u, 5.2f * u, 10.6f * u, 3.4f * u, 10.2f * u)
                    close()
                }
                drawPath(
                    path = ticket,
                    color = tint,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeMed,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                val diamond = androidx.compose.ui.graphics.Path().apply {
                    moveTo(12f * u, 8.6f * u)
                    lineTo(15.2f * u, 12f * u)
                    lineTo(12f * u, 15.4f * u)
                    lineTo(8.8f * u, 12f * u)
                    close()
                }
                drawPath(path = diamond, color = tint)
            }
            PixelHudIconKind.STATS -> {
                // Clean 3-bar ascending analytics chart
                drawRoundRect(
                    color = tint,
                    topLeft = pt(4f, 12.6f),
                    size = Size(3.8f * u, 7.4f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * u, 1f * u)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = pt(10.1f, 7.6f),
                    size = Size(3.8f * u, 12.4f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * u, 1f * u)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = pt(16.2f, 4f),
                    size = Size(3.8f * u, 16f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f * u, 1f * u)
                )
            }
            PixelHudIconKind.CONTROLS -> {
                drawRoundRect(
                    color = tint,
                    topLeft = pt(2.6f, 6.2f),
                    size = Size(18.8f * u, 11.6f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.4f * u, 2.4f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                // Left D-Pad cross
                drawLine(color = tint, start = pt(6f, 12f), end = pt(10.5f, 12f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(8.25f, 9.75f), end = pt(8.25f, 14.25f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                // Right face buttons
                drawCircle(color = tint, radius = 1.4f * u, center = pt(15.2f, 10.6f))
                drawCircle(color = tint, radius = 1.4f * u, center = pt(17.6f, 13.4f))
            }
            PixelHudIconKind.GRAPHICS -> {
                drawRoundRect(
                    color = tint,
                    topLeft = pt(3f, 4.2f),
                    size = Size(18f * u, 12.2f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f * u, 1.5f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawLine(color = tint, start = pt(8f, 19.6f), end = pt(16f, 19.6f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(12f, 16.4f), end = pt(12f, 19.6f), strokeWidth = strokeMed)
                val mountain = androidx.compose.ui.graphics.Path().apply {
                    moveTo(5.6f * u, 14f * u)
                    lineTo(10.2f * u, 8.8f * u)
                    lineTo(13.8f * u, 12.2f * u)
                    lineTo(16.2f * u, 9.8f * u)
                    lineTo(18.4f * u, 14f * u)
                    close()
                }
                drawPath(path = mountain, color = tint)
            }
            PixelHudIconKind.VIBRATION -> {
                drawRoundRect(
                    color = tint,
                    topLeft = pt(7.2f, 4.2f),
                    size = Size(9.6f * u, 15.6f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.6f * u, 1.6f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawLine(color = tint, start = pt(10.5f, 17f), end = pt(13.5f, 17f), strokeWidth = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawArc(
                    color = tint,
                    startAngle = 140f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = pt(2.6f, 7f),
                    size = Size(3.6f * u, 10f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                )
                drawArc(
                    color = tint,
                    startAngle = -40f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = pt(17.8f, 7f),
                    size = Size(3.6f * u, 10f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                )
            }
            PixelHudIconKind.NOTIFICATIONS -> {
                val bell = androidx.compose.ui.graphics.Path().apply {
                    moveTo(12f * u, 3.8f * u)
                    cubicTo(8.5f * u, 3.8f * u, 6.4f * u, 6.5f * u, 6.4f * u, 10.6f * u)
                    lineTo(6.4f * u, 14.6f * u)
                    lineTo(4.4f * u, 16.8f * u)
                    lineTo(19.6f * u, 16.8f * u)
                    lineTo(17.6f * u, 14.6f * u)
                    lineTo(17.6f * u, 10.6f * u)
                    cubicTo(17.6f * u, 6.5f * u, 15.5f * u, 3.8f * u, 12f * u, 3.8f * u)
                    close()
                }
                drawPath(path = bell, color = tint)
                drawCircle(color = tint, radius = 2.0f * u, center = pt(12f, 19.2f))
            }
            PixelHudIconKind.HUD_EDIT -> {
                drawRoundRect(
                    color = tint,
                    topLeft = pt(3.5f, 4.5f),
                    size = Size(17f * u, 15f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.2f * u, 1.2f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawRect(color = tint, topLeft = pt(5.8f, 12.6f), size = Size(4.6f * u, 4.4f * u))
                drawRect(color = tint, topLeft = pt(13.6f, 12.6f), size = Size(4.6f * u, 4.4f * u))
                drawLine(color = tint, start = pt(6f, 8f), end = pt(11.5f, 8f), strokeWidth = strokeThin)
            }
            PixelHudIconKind.EVENTS -> {
                drawRoundRect(
                    color = tint,
                    topLeft = pt(3.8f, 5.2f),
                    size = Size(16.4f * u, 14.8f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.2f * u, 1.2f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawLine(color = tint, start = pt(8f, 3.2f), end = pt(8f, 6.4f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(16f, 3.2f), end = pt(16f, 6.4f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(4.2f, 9.6f), end = pt(19.8f, 9.6f), strokeWidth = strokeThin)
                drawRect(color = tint, topLeft = pt(7.2f, 12.2f), size = Size(3.2f * u, 3.2f * u))
                drawRect(color = tint, topLeft = pt(13.6f, 12.2f), size = Size(3.2f * u, 3.2f * u))
            }
            PixelHudIconKind.DELETE -> {
                drawLine(color = tint, start = pt(5f, 6.5f), end = pt(19f, 6.5f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(9.2f, 4.2f), end = pt(14.8f, 4.2f), strokeWidth = strokeMed, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                val bin = androidx.compose.ui.graphics.Path().apply {
                    moveTo(6.8f * u, 7f * u)
                    lineTo(17.2f * u, 7f * u)
                    lineTo(16f * u, 19.6f * u)
                    lineTo(8f * u, 19.6f * u)
                    close()
                }
                drawPath(path = bin, color = tint, style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                drawLine(color = tint, start = pt(10.2f, 10f), end = pt(10.4f, 16.5f), strokeWidth = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color = tint, start = pt(13.8f, 10f), end = pt(13.6f, 16.5f), strokeWidth = strokeThin, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            PixelHudIconKind.CHECK -> {
                val check = androidx.compose.ui.graphics.Path().apply {
                    moveTo(4.5f * u, 12.4f * u)
                    lineTo(9.8f * u, 17.6f * u)
                    lineTo(19.5f * u, 6.8f * u)
                }
                drawPath(
                    path = check,
                    color = tint,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeMed * 1.25f,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
            }
            PixelHudIconKind.SHIELD -> {
                val shield = androidx.compose.ui.graphics.Path().apply {
                    moveTo(12f * u, 3.4f * u)
                    lineTo(19.4f * u, 6.4f * u)
                    lineTo(19.4f * u, 12.4f * u)
                    cubicTo(19.4f * u, 16.6f * u, 15.6f * u, 19.4f * u, 12f * u, 21f * u)
                    cubicTo(8.4f * u, 19.4f * u, 4.6f * u, 16.6f * u, 4.6f * u, 12.4f * u)
                    lineTo(4.6f * u, 6.4f * u)
                    close()
                }
                drawPath(path = shield, color = tint)
                drawLine(color = Color(0x66FFFFFF), start = pt(12f, 5.2f), end = pt(12f, 18.8f), strokeWidth = strokeThin)
            }
            PixelHudIconKind.POTION -> {
                drawRect(color = tint, topLeft = pt(9.5f, 3.6f), size = Size(5f * u, 2.4f * u))
                val flask = androidx.compose.ui.graphics.Path().apply {
                    moveTo(10f * u, 6f * u)
                    lineTo(14f * u, 6f * u)
                    lineTo(14f * u, 9.2f * u)
                    lineTo(18.6f * u, 14.8f * u)
                    lineTo(18.6f * u, 19.6f * u)
                    lineTo(5.4f * u, 19.6f * u)
                    lineTo(5.4f * u, 14.8f * u)
                    lineTo(10f * u, 9.2f * u)
                    close()
                }
                drawPath(path = flask, color = tint)
                drawRect(color = Color(0x55FFFFFF), topLeft = pt(7.4f, 14.8f), size = Size(9.2f * u, 3.2f * u))
            }
            PixelHudIconKind.NEWS -> {
                drawRoundRect(
                    color = tint,
                    topLeft = pt(3.8f, 4.4f),
                    size = Size(16.4f * u, 15.2f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.1f * u, 1.1f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawRect(color = tint, topLeft = pt(6.6f, 7.2f), size = Size(5.2f * u, 4.4f * u))
                drawLine(color = tint, start = pt(13.4f, 8.2f), end = pt(17.6f, 8.2f), strokeWidth = strokeThin)
                drawLine(color = tint, start = pt(13.4f, 11f), end = pt(17.6f, 11f), strokeWidth = strokeThin)
                drawLine(color = tint, start = pt(6.6f, 14.2f), end = pt(17.6f, 14.2f), strokeWidth = strokeThin)
                drawLine(color = tint, start = pt(6.6f, 16.8f), end = pt(14.5f, 16.8f), strokeWidth = strokeThin)
            }
            PixelHudIconKind.GIFT -> {
                drawRect(color = tint, topLeft = pt(4f, 8f), size = Size(16f * u, 3.6f * u))
                drawRect(
                    color = tint,
                    topLeft = pt(5.4f, 11.6f),
                    size = Size(13.2f * u, 8.6f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawLine(color = tint, start = pt(12f, 8f), end = pt(12f, 20.2f), strokeWidth = strokeMed)
                drawCircle(color = tint, radius = 2.1f * u, center = pt(9.2f, 6f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin))
                drawCircle(color = tint, radius = 2.1f * u, center = pt(14.8f, 6f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin))
            }
        }
    }
}

@Composable
private fun PixelGlyphIcon(
    kind: PixelIconKind,
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val grid = 16
        val cell = size.width / grid
        fun px(gx: Int, gy: Int, w: Int = 1, h: Int = 1, color: Color = primaryColor) {
            drawRect(
                color = color,
                topLeft = Offset(gx * cell, gy * cell),
                size = Size(w * cell, h * cell)
            )
        }

        when (kind) {
            PixelIconKind.LEFT -> {
                px(9, 2, 3, 2)
                px(7, 4, 3, 2)
                px(5, 6, 3, 2)
                px(4, 7, 2, 2, secondaryColor)
                px(5, 8, 3, 2)
                px(7, 10, 3, 2)
                px(9, 12, 3, 2)
            }
            PixelIconKind.RIGHT -> {
                px(4, 2, 3, 2)
                px(6, 4, 3, 2)
                px(8, 6, 3, 2)
                px(10, 7, 2, 2, secondaryColor)
                px(8, 8, 3, 2)
                px(6, 10, 3, 2)
                px(4, 12, 3, 2)
            }
            PixelIconKind.JUMP -> {
                px(7, 2, 2, 2, secondaryColor)
                px(5, 4, 6, 2)
                px(3, 6, 10, 2)
                px(6, 8, 4, 6)
                px(7, 8, 2, 6, secondaryColor)
            }
            PixelIconKind.FIRE -> {
                px(7, 1, 2, 3, secondaryColor)
                px(6, 4, 4, 2, secondaryColor)
                px(4, 6, 8, 3, DragonAmber)
                px(3, 9, 10, 4, DragonAmber)
                px(6, 8, 4, 4, primaryColor)
                px(4, 13, 8, 2, DragonCrimson)
            }
        }
    }
}
