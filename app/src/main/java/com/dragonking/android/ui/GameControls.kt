package com.dragonking.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.core.HudAbilitySlotSnapshot
import com.dragonking.android.entities.dragons.DragonAbilityIconKind
import com.dragonking.android.entities.dragons.DragonAbilityRegistry
import com.dragonking.android.entities.dragons.MAX_SPECIAL_ABILITY_SLOTS
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.ControlsSettingsState
import com.dragonking.android.settings.HudElementTransform
import com.dragonking.android.settings.JoystickMode
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.DragonIvory
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.McObsidian
import com.dragonking.android.ui.theme.McSlateBottom
import com.dragonking.android.ui.theme.McSlateInner
import com.dragonking.android.ui.theme.McSlateLip
import com.dragonking.android.ui.theme.McSlateTop
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderSubtle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal data class CircularButtonPalette(
    val highlightColor: Color,
    val midColor: Color,
    val deepColor: Color,
    val rimColor: Color,
    val activeRimColor: Color,
    val iconPrimary: Color,
    val iconAccent: Color
)

private val PaletteMove = CircularButtonPalette(
    highlightColor = Color(0xFF4B5670),
    midColor = Color(0xFF283042),
    deepColor = Color(0xFF131824),
    rimColor = Color(0xFF8C9AB8),
    activeRimColor = DragonGold,
    iconPrimary = DragonIvory,
    iconAccent = DragonGold
)

private val PaletteJump = CircularButtonPalette(
    highlightColor = Color(0xFF56CF57),
    midColor = Color(0xFF2B8833),
    deepColor = Color(0xFF134B1A),
    rimColor = Color(0xFF87EA80),
    activeRimColor = Color(0xFFFFF3B0),
    iconPrimary = DragonIvory,
    iconAccent = Color(0xFFB9FFB0)
)

private val PaletteFireBreath = CircularButtonPalette(
    highlightColor = Color(0xFFF05330),
    midColor = Color(0xFFBA211B),
    deepColor = Color(0xFF5E090B),
    rimColor = Color(0xFFFFA05C),
    activeRimColor = DragonGold,
    iconPrimary = DragonIvory,
    iconAccent = DragonGold
)

private val PaletteTailSwipe = CircularButtonPalette(
    highlightColor = Color(0xFFFFBE3D),
    midColor = Color(0xFFC8740D),
    deepColor = Color(0xFF663304),
    rimColor = Color(0xFFFFE285),
    activeRimColor = DragonIvory,
    iconPrimary = DragonIvory,
    iconAccent = Color(0xFFFFEC9E)
)

private val PaletteFireBlast = CircularButtonPalette(
    highlightColor = Color(0xFFFF6D2B),
    midColor = Color(0xFFC9172C),
    deepColor = Color(0xFF5A0514),
    rimColor = Color(0xFFFFD54F),
    activeRimColor = DragonIvory,
    iconPrimary = Color(0xFFFFF8E1),
    iconAccent = DragonGold
)

private val PaletteWingDash = CircularButtonPalette(
    highlightColor = Color(0xFF58C7FF),
    midColor = Color(0xFF1D78B8),
    deepColor = Color(0xFF0B3960),
    rimColor = Color(0xFF9BE2FF),
    activeRimColor = DragonIvory,
    iconPrimary = DragonIvory,
    iconAccent = Color(0xFFB5EDFF)
)

private val PaletteMagmaRoar = CircularButtonPalette(
    highlightColor = Color(0xFFE06DFF),
    midColor = Color(0xFF8C28B8),
    deepColor = Color(0xFF420E5E),
    rimColor = Color(0xFFF2AEFF),
    activeRimColor = DragonIvory,
    iconPrimary = DragonIvory,
    iconAccent = Color(0xFFFFCE80)
)

private val PaletteSkyNova = CircularButtonPalette(
    highlightColor = Color(0xFF4CEAD6),
    midColor = Color(0xFF168A8B),
    deepColor = Color(0xFF09444B),
    rimColor = Color(0xFFA7FFF3),
    activeRimColor = DragonGold,
    iconPrimary = DragonIvory,
    iconAccent = DragonGold
)

private val PaletteRun = CircularButtonPalette(
    highlightColor = Color(0xFF43B5C9),
    midColor = Color(0xFF1F6F82),
    deepColor = Color(0xFF0E3845),
    rimColor = Color(0xFF8BE9FD),
    activeRimColor = DragonGold,
    iconPrimary = DragonIvory,
    iconAccent = Color(0xFFFFE082)
)

private val PaletteRunActive = CircularButtonPalette(
    highlightColor = Color(0xFFFFE45E),
    midColor = Color(0xFFF59E0B),
    deepColor = Color(0xFF9A4D00),
    rimColor = DragonGold,
    activeRimColor = DragonIvory,
    iconPrimary = DragonIvory,
    iconAccent = Color(0xFFFFF8C5)
)

internal fun paletteForAbilityIcon(kind: DragonAbilityIconKind): CircularButtonPalette = when (kind) {
    DragonAbilityIconKind.FIRE_BREATH -> PaletteFireBreath
    DragonAbilityIconKind.TAIL_SWIPE -> PaletteTailSwipe
    DragonAbilityIconKind.FIRE_BLAST -> PaletteFireBlast
    DragonAbilityIconKind.WING_DASH -> PaletteWingDash
    DragonAbilityIconKind.MAGMA_ROAR -> PaletteMagmaRoar
    DragonAbilityIconKind.SKY_NOVA -> PaletteSkyNova
}

private enum class CircularIconKind {
    LEFT,
    RIGHT,
    RUN,
    JUMP,
    FIRE_BREATH,
    TAIL_SWIPE,
    FIRE_BLAST,
    WING_DASH,
    MAGMA_ROAR,
    SKY_NOVA
}

private fun DragonAbilityIconKind.toCircularIconKind(): CircularIconKind = when (this) {
    DragonAbilityIconKind.FIRE_BREATH -> CircularIconKind.FIRE_BREATH
    DragonAbilityIconKind.TAIL_SWIPE -> CircularIconKind.TAIL_SWIPE
    DragonAbilityIconKind.FIRE_BLAST -> CircularIconKind.FIRE_BLAST
    DragonAbilityIconKind.WING_DASH -> CircularIconKind.WING_DASH
    DragonAbilityIconKind.MAGMA_ROAR -> CircularIconKind.MAGMA_ROAR
    DragonAbilityIconKind.SKY_NOVA -> CircularIconKind.SKY_NOVA
}

internal fun defaultRedDragonAbilitySlots(): List<HudAbilitySlotSnapshot> =
    DragonAbilityRegistry.RED_DRAGON_PROFILE.unlockedAbilities.map { def ->
        HudAbilitySlotSnapshot(
            abilityId = def.id,
            slotIndex = def.slotIndex,
            name = def.name,
            iconKind = def.iconKind,
            cooldownTotal = def.cooldownSeconds,
            cooldownRemaining = 0f,
            isActive = false
        )
    }

internal fun abilitySlotDiameterDp(slotIndex: Int): Dp = when (slotIndex) {
    0 -> 62.dp
    1, 2 -> 56.dp
    else -> 52.dp
}

internal fun abilitySlotBaseOffsetsDp(slotIndex: Int): Pair<Dp, Dp> = when (slotIndex) {
    0 -> (-76).dp to (-4).dp
    1 -> (-64).dp to (-74).dp
    2 -> (-4).dp to (-78).dp
    3 -> (-144).dp to (-12).dp
    4 -> (-130).dp to (-78).dp
    5 -> (-64).dp to (-140).dp
    else -> (-76).dp to (-4).dp
}

/**
 * Full 3D third-person mobile HUD controls:
 * - Left Side: Bottom-left 360-degree analog virtual joystick (`joystick_pad`) + continuous/hold Run toggle button (`run_button`).
 * - Right Side: Empty space camera rotation drag zone (`camera_drag_zone`) behind responsive Jump (`jump_button`)
 *   and dynamic Attack 1..3+ ability slots (`ability_slot_1..6`), supporting full multi-touch without camera bleed.
 */
@Composable
fun GameTouchControls(
    onLeftChanged: (Boolean) -> Unit,
    onRightChanged: (Boolean) -> Unit,
    onJumpChanged: (Boolean) -> Unit,
    onFireChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    controlsSettings: ControlsSettingsState = ControlsSettingsState(),
    enabled: Boolean = true,
    abilitySlots: List<HudAbilitySlotSnapshot> = remember { defaultRedDragonAbilitySlots() },
    onAbilityChanged: (Int, Boolean) -> Unit = { slotIndex, pressed ->
        if (slotIndex == 0) onFireChanged(pressed)
    },
    onMoveVectorChanged: (Float, Float) -> Unit = { _, _ -> },
    isRunActive: Boolean = false,
    onRunHeldChanged: (Boolean) -> Unit = {},
    onRunToggle: () -> Unit = {},
    onCameraRotate: (Float, Float) -> Unit = { _, _ -> }
) {
    val hud = controlsSettings.hudLayout
    val controlOpacity = controlsSettings.clampedOpacity
    val density = LocalDensity.current
    val activeAbilities = remember(abilitySlots) {
        abilitySlots
            .asSequence()
            .filter { it.slotIndex in 0 until MAX_SPECIAL_ABILITY_SLOTS }
            .sortedBy { it.slotIndex }
            .distinctBy { it.slotIndex }
            .toList()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val areaWPx = with(density) { maxWidth.toPx() }
        val areaHPx = with(density) { maxHeight.toPx() }
        val moveT = hud.moveControl.clamped()

        // Right half empty-space camera drag zone (placed behind buttons in z-order so buttons never rotate camera)
        CameraRotationDragZone(
            enabled = enabled,
            onCameraRotate = onCameraRotate,
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .fillMaxHeight()
                .align(Alignment.CenterEnd)
        )

        // Bottom-left 360-degree analog virtual joystick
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
            TacticalJoystickControl(
                mode = controlsSettings.joystickMode,
                controlOpacity = controlOpacity,
                enabled = enabled,
                onLeftChanged = onLeftChanged,
                onRightChanged = onRightChanged,
                onMoveVectorChanged = onMoveVectorChanged
            )
        }

        // Left-side Run toggle/hold button positioned cleanly above the virtual joystick in higher Z-order (>= 48dp target)
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = 26.dp, y = (-148f * moveT.scale).dp)
                .graphicsLayer {
                    translationX = areaWPx * moveT.offsetXFraction
                    translationY = areaHPx * moveT.offsetYFraction
                    scaleX = moveT.scale
                    scaleY = moveT.scale
                    alpha = moveT.alpha
                }
        ) {
            TactileRunToggleButton(
                diameter = 52.dp,
                isRunActive = isRunActive,
                controlOpacity = controlOpacity,
                enabled = enabled,
                onRunHeldChanged = onRunHeldChanged,
                onRunToggle = onRunToggle
            )
        }

        // Dynamic Special Ability Circular Buttons (only unlocked slots rendered; unused hidden)
        for (slot in activeAbilities) {
            val slotIndex = slot.slotIndex
            val slotNumber = slotIndex + 1
            val slotT = hud.abilitySlot(slotIndex).clamped()
            val (baseX, baseY) = abilitySlotBaseOffsetsDp(slotIndex)
            val baseXPx = with(density) { baseX.toPx() }
            val baseYPx = with(density) { baseY.toPx() }
            val diameter = abilitySlotDiameterDp(slotIndex)
            val buttonTag = if (slotIndex == 0) "fire_button" else "ability_button_$slotNumber"

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .graphicsLayer {
                        translationX = baseXPx + (areaWPx * slotT.offsetXFraction)
                        translationY = baseYPx + (areaHPx * slotT.offsetYFraction)
                        scaleX = slotT.scale
                        scaleY = slotT.scale
                        alpha = slotT.alpha
                    }
                    .testTag("ability_slot_$slotNumber")
            ) {
                TactileCircleActionButton(
                    diameter = diameter,
                    kind = slot.iconKind.toCircularIconKind(),
                    palette = paletteForAbilityIcon(slot.iconKind),
                    controlOpacity = controlOpacity,
                    contentDesc = slot.name,
                    tag = buttonTag,
                    enabled = enabled,
                    isActiveEffect = slot.isActive,
                    cooldownTotal = slot.cooldownTotal,
                    cooldownRemaining = slot.cooldownRemaining,
                    cooldownTestTag = "ability_cooldown_$slotNumber",
                    onPressedChange = { pressed -> onAbilityChanged(slotIndex, pressed) }
                )
            }
        }

        // Circular Jump Button (always available and independent of ability cooldowns)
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
            TactileCircleActionButton(
                diameter = 64.dp,
                kind = CircularIconKind.JUMP,
                palette = PaletteJump,
                controlOpacity = controlOpacity,
                contentDesc = "Jump",
                tag = "jump_button",
                enabled = enabled,
                onPressedChange = onJumpChanged
            )
        }
    }
}

@Composable
internal fun HudMovePreviewBadge(
    controlMode: ControlMode,
    controlOpacity: Float = 0.85f
) {
    if (controlMode == ControlMode.BUTTONS) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            TactileCircleButtonVisual(
                diameter = 62.dp,
                kind = CircularIconKind.LEFT,
                palette = PaletteMove,
                pressed = false,
                controlOpacity = controlOpacity,
                modifier = Modifier.testTag("hud_preview_left")
            )
            TactileCircleButtonVisual(
                diameter = 62.dp,
                kind = CircularIconKind.RIGHT,
                palette = PaletteMove,
                pressed = false,
                controlOpacity = controlOpacity,
                modifier = Modifier.testTag("hud_preview_right")
            )
        }
    } else {
        JoystickVisualBase(
            knobOffsetPx = Offset.Zero,
            active = false,
            controlOpacity = controlOpacity,
            modifier = Modifier.size(118.dp)
        )
    }
}

@Composable
internal fun HudSingleMovePreviewBadge(
    isLeft: Boolean,
    controlOpacity: Float = 0.85f,
    modifier: Modifier = Modifier
) {
    TactileCircleButtonVisual(
        diameter = 62.dp,
        kind = if (isLeft) CircularIconKind.LEFT else CircularIconKind.RIGHT,
        palette = PaletteMove,
        pressed = false,
        controlOpacity = controlOpacity,
        modifier = modifier
    )
}

@Composable
internal fun HudFirePreviewBadge(controlOpacity: Float = 0.85f) {
    TactileCircleButtonVisual(
        diameter = 62.dp,
        kind = CircularIconKind.FIRE_BREATH,
        palette = PaletteFireBreath,
        pressed = false,
        controlOpacity = controlOpacity
    )
}

@Composable
internal fun HudJumpPreviewBadge(controlOpacity: Float = 0.85f) {
    TactileCircleButtonVisual(
        diameter = 64.dp,
        kind = CircularIconKind.JUMP,
        palette = PaletteJump,
        pressed = false,
        controlOpacity = controlOpacity
    )
}

/**
 * In HUD Edit Mode, Special Ability slots display ONLY their slot number ("1".."6") —
 * never ability or attack names.
 */
@Composable
internal fun HudAbilityEditBadge(
    slotNumber: Int,
    diameter: Dp = abilitySlotDiameterDp((slotNumber - 1).coerceIn(0, MAX_SPECIAL_ABILITY_SLOTS - 1)),
    controlOpacity: Float = 0.85f,
    modifier: Modifier = Modifier
) {
    val slotIndex = (slotNumber - 1).coerceIn(0, MAX_SPECIAL_ABILITY_SLOTS - 1)
    val palette = when (slotIndex) {
        0 -> PaletteFireBreath
        1 -> PaletteTailSwipe
        2 -> PaletteFireBlast
        3 -> PaletteWingDash
        4 -> PaletteMagmaRoar
        else -> PaletteSkyNova
    }
    TactileCircleButtonFrame(
        diameter = diameter,
        palette = palette,
        pressed = false,
        controlOpacity = controlOpacity,
        modifier = modifier
    ) {
        Text(
            text = slotNumber.toString(),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp
            ),
            color = DragonIvory.copy(alpha = maxOf(0.85f, controlOpacity)),
            modifier = Modifier.testTag("hud_editor_slot_number_$slotNumber")
        )
    }
}

@Composable
private fun CameraRotationDragZone(
    enabled: Boolean,
    onCameraRotate: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnCameraRotate by rememberUpdatedState(onCameraRotate)
    val densityScale = density.density.coerceAtLeast(1f)

    Box(
        modifier = modifier
            .testTag("camera_drag_zone")
            .semantics { contentDescription = "Camera Rotation Area" }
            .pointerInput(densityScale) {
                awaitPointerEventScope {
                    var activePointerId: PointerId? = null
                    var lastX = 0f
                    var lastY = 0f

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (!currentEnabled) {
                                activePointerId = null
                                continue
                            }
                            if (activePointerId == null) {
                                val down = event.changes.firstOrNull { change ->
                                    change.pressed && change.changedToDown() && !change.isConsumed
                                }
                                if (down != null) {
                                    activePointerId = down.id
                                    lastX = down.position.x
                                    lastY = down.position.y
                                    down.consume()
                                }
                            } else {
                                val tracked = event.changes.firstOrNull { it.id == activePointerId }
                                if (tracked == null || !tracked.pressed || tracked.isConsumed) {
                                    activePointerId = null
                                } else {
                                    val dx = tracked.position.x - lastX
                                    val dy = tracked.position.y - lastY
                                    lastX = tracked.position.x
                                    lastY = tracked.position.y
                                    if (dx != 0f || dy != 0f) {
                                        val dpDx = dx / densityScale
                                        val dpDy = dy / densityScale
                                        val dYaw = -dpDx * 0.0085f
                                        val dPitch = dpDy * 0.0062f
                                        currentOnCameraRotate(dYaw, dPitch)
                                    }
                                    tracked.consume()
                                }
                            }
                        }
                    } finally {
                        activePointerId = null
                    }
                }
            }
    )
}

@Composable
private fun TactileRunToggleButton(
    diameter: Dp,
    isRunActive: Boolean,
    controlOpacity: Float,
    enabled: Boolean,
    onRunHeldChanged: (Boolean) -> Unit,
    onRunToggle: () -> Unit
) {
    val density = LocalDensity.current
    val touchSlopPx = remember(density) { with(density) { 36.dp.toPx() } }
    var pressed by remember { mutableStateOf(false) }
    var pressStartMs by remember { mutableLongStateOf(0L) }
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnRunHeld by rememberUpdatedState(onRunHeldChanged)
    val currentOnRunToggle by rememberUpdatedState(onRunToggle)

    fun releaseRun(wasTap: Boolean) {
        if (pressed) {
            pressed = false
            currentOnRunHeld(false)
            if (wasTap && currentEnabled) {
                currentOnRunToggle()
            }
        }
    }

    LaunchedEffect(enabled) {
        if (!enabled) releaseRun(wasTap = false)
    }
    DisposableEffect(Unit) {
        onDispose { releaseRun(wasTap = false) }
    }

    TactileCircleButtonVisual(
        diameter = diameter,
        kind = CircularIconKind.RUN,
        palette = if (isRunActive || pressed) PaletteRunActive else PaletteRun,
        pressed = pressed,
        isActiveEffect = isRunActive,
        controlOpacity = controlOpacity,
        modifier = Modifier
            .testTag("run_button")
            .semantics { contentDescription = "Toggle Run" }
            .pointerInput(touchSlopPx) {
                awaitPointerEventScope {
                    var activePointerId: PointerId? = null
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (!currentEnabled) {
                                activePointerId = null
                                releaseRun(wasTap = false)
                                continue
                            }
                            if (activePointerId == null) {
                                val down = event.changes.firstOrNull { change ->
                                    change.pressed &&
                                        (change.changedToDownIgnoreConsumed() || event.type == PointerEventType.Press) &&
                                        change.position.x in 0f..size.width.toFloat() &&
                                        change.position.y in 0f..size.height.toFloat()
                                }
                                if (down != null) {
                                    activePointerId = down.id
                                    pressStartMs = System.currentTimeMillis()
                                    pressed = true
                                    currentOnRunHeld(true)
                                    down.consume()
                                }
                            } else {
                                val tracked = event.changes.firstOrNull { it.id == activePointerId }
                                if (tracked == null || !tracked.pressed) {
                                    val elapsedMs = (System.currentTimeMillis() - pressStartMs).coerceAtLeast(0L)
                                    val inside = tracked != null &&
                                        tracked.position.x in -touchSlopPx..(size.width + touchSlopPx) &&
                                        tracked.position.y in -touchSlopPx..(size.height + touchSlopPx)
                                    activePointerId = null
                                    releaseRun(wasTap = inside && elapsedMs < 1500L)
                                    tracked?.consume()
                                } else {
                                    tracked.consume()
                                }
                            }
                        }
                    } finally {
                        activePointerId = null
                        releaseRun(wasTap = false)
                    }
                }
            }
    )
}

@Composable
private fun TacticalJoystickControl(
    mode: JoystickMode,
    controlOpacity: Float,
    enabled: Boolean,
    onLeftChanged: (Boolean) -> Unit,
    onRightChanged: (Boolean) -> Unit,
    onMoveVectorChanged: (Float, Float) -> Unit = { _, _ -> }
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
    val deadzonePx = baseRadiusPx * 0.14f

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
    val currentOnMoveVectorChanged by rememberUpdatedState(onMoveVectorChanged)

    fun releaseJoystick() {
        active = false
        knobDx = 0f
        knobDy = 0f
        anchorX = 0f
        anchorY = 0f
        currentOnMoveVectorChanged(0f, 0f)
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
                    "Dynamic 360 Movement Joystick"
                } else {
                    "Fixed 360 Movement Joystick"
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

                        val clampedDist = hypot(clampedDx, clampedDy)
                        val vecX: Float
                        val vecY: Float
                        if (clampedDist <= deadzonePx || maxTravelPx <= deadzonePx) {
                            vecX = 0f
                            vecY = 0f
                        } else {
                            vecX = (clampedDx / maxTravelPx).coerceIn(-1f, 1f)
                            vecY = (-clampedDy / maxTravelPx).coerceIn(-1f, 1f)
                        }
                        currentOnMoveVectorChanged(vecX, vecY)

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
            controlOpacity = controlOpacity,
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
    controlOpacity: Float = 0.85f,
    modifier: Modifier = Modifier
) {
    JoystickVisualBase(
        knobOffsetProvider = { knobOffsetPx },
        activeProvider = { active },
        controlOpacity = controlOpacity,
        modifier = modifier
    )
}

@Composable
private fun JoystickVisualBase(
    knobOffsetProvider: () -> Offset,
    activeProvider: () -> Boolean,
    controlOpacity: Float = 0.85f,
    modifier: Modifier = Modifier
) {
    val bgAlpha = controlOpacity.coerceIn(0.25f, 1f)
    val iconAlpha = maxOf(0.75f, bgAlpha)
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
                color = Color(0xFF0E121B).copy(alpha = 0.72f * bgAlpha),
                radius = r,
                center = center
            )
            drawCircle(
                color = (if (active) UiBorderGold else UiBorderSubtle).copy(alpha = iconAlpha),
                radius = r,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawCircle(
                color = Color(0xFFFFFFFF).copy(alpha = 0.22f * bgAlpha),
                radius = r * 0.62f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            drawLine(
                color = (if (knobOffsetPx.x < -6f) DragonGold else Color(0xFFADB8CE)).copy(alpha = iconAlpha),
                start = Offset(center.x - r * 0.82f, center.y),
                end = Offset(center.x - r * 0.68f, center.y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = (if (knobOffsetPx.x > 6f) DragonGold else Color(0xFFADB8CE)).copy(alpha = iconAlpha),
                start = Offset(center.x + r * 0.68f, center.y),
                end = Offset(center.x + r * 0.82f, center.y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )

            val knobCenter = Offset(center.x + knobOffsetPx.x, center.y + knobOffsetPx.y)
            val knobR = r * 0.40f
            drawCircle(
                color = Color(0xFF000000).copy(alpha = 0.48f * bgAlpha),
                radius = knobR,
                center = Offset(knobCenter.x, knobCenter.y + 2.dp.toPx())
            )
            drawCircle(
                color = (if (active) Color(0xFF455068) else Color(0xFF2B3242)).copy(alpha = (0.85f * bgAlpha).coerceIn(0.35f, 1f)),
                radius = knobR,
                center = knobCenter
            )
            drawCircle(
                color = (if (active) DragonGold else McSlateTop).copy(alpha = iconAlpha),
                radius = knobR,
                center = knobCenter,
                style = Stroke(width = 1.8.dp.toPx())
            )
            drawCircle(
                color = (if (active) DragonGold else DragonIvory).copy(alpha = iconAlpha * 0.85f),
                radius = knobR * 0.28f,
                center = knobCenter
            )
        }
    }
}

@Composable
private fun HorizontalCircularPad(
    enabled: Boolean,
    controlOpacity: Float,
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
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        TactileCircleButtonVisual(
            diameter = 62.dp,
            kind = CircularIconKind.LEFT,
            palette = PaletteMove,
            pressed = leftActive,
            controlOpacity = controlOpacity,
            modifier = Modifier
                .testTag("dpad_left")
                .semantics { contentDescription = "Move Left" }
        )
        TactileCircleButtonVisual(
            diameter = 62.dp,
            kind = CircularIconKind.RIGHT,
            palette = PaletteMove,
            pressed = rightActive,
            controlOpacity = controlOpacity,
            modifier = Modifier
                .testTag("dpad_right")
                .semantics { contentDescription = "Move Right" }
        )
    }
}

@Composable
private fun TactileCircleActionButton(
    diameter: Dp,
    kind: CircularIconKind,
    palette: CircularButtonPalette,
    controlOpacity: Float,
    contentDesc: String,
    tag: String,
    enabled: Boolean,
    isActiveEffect: Boolean = false,
    cooldownTotal: Float = 0f,
    cooldownRemaining: Float = 0f,
    cooldownTestTag: String? = null,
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

    val cooldownFraction = if (cooldownTotal > 0f && cooldownRemaining > 0f) {
        (cooldownRemaining / cooldownTotal).coerceIn(0f, 1f)
    } else {
        0f
    }

    TactileCircleButtonVisual(
        diameter = diameter,
        kind = kind,
        palette = palette,
        pressed = pressed,
        isActiveEffect = isActiveEffect,
        controlOpacity = controlOpacity,
        cooldownFraction = cooldownFraction,
        cooldownRemaining = cooldownRemaining,
        cooldownTestTag = cooldownTestTag,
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
private fun TactileCircleButtonVisual(
    diameter: Dp,
    kind: CircularIconKind,
    palette: CircularButtonPalette,
    pressed: Boolean,
    controlOpacity: Float,
    modifier: Modifier = Modifier,
    isActiveEffect: Boolean = false,
    cooldownFraction: Float = 0f,
    cooldownRemaining: Float = 0f,
    cooldownTestTag: String? = null
) {
    val iconAlpha = maxOf(0.78f, controlOpacity.coerceIn(0.25f, 1f))
    val onCooldown = cooldownRemaining > 0.01f
    val dimmedIconAlpha = if (onCooldown) iconAlpha * 0.48f else iconAlpha

    TactileCircleButtonFrame(
        diameter = diameter,
        palette = palette,
        pressed = pressed,
        isActiveEffect = isActiveEffect,
        controlOpacity = controlOpacity,
        cooldownFraction = cooldownFraction,
        modifier = modifier
    ) {
        CircularActionVectorIcon(
            kind = kind,
            primaryColor = palette.iconPrimary.copy(alpha = dimmedIconAlpha),
            accentColor = palette.iconAccent.copy(alpha = dimmedIconAlpha),
            modifier = Modifier.size(diameter * 0.50f)
        )

        if (onCooldown) {
            val formatted = if (cooldownRemaining >= 9.95f) {
                String.format(Locale.US, "%.0f", cooldownRemaining)
            } else {
                String.format(Locale.US, "%.1f", cooldownRemaining)
            }
            Text(
                text = formatted,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp
                ),
                color = DragonIvory,
                modifier = if (cooldownTestTag != null) Modifier.testTag(cooldownTestTag) else Modifier
            )
        }
    }
}

@Composable
internal fun TactileCircleButtonFrame(
    diameter: Dp,
    palette: CircularButtonPalette,
    pressed: Boolean,
    controlOpacity: Float,
    modifier: Modifier = Modifier,
    isActiveEffect: Boolean = false,
    cooldownFraction: Float = 0f,
    content: @Composable () -> Unit
) {
    val bgAlpha = controlOpacity.coerceIn(0.25f, 1f)
    val scale = if (pressed) 0.93f else 1.0f
    val lit = pressed || isActiveEffect

    Box(
        modifier = modifier
            .size(diameter)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = if (pressed) 2.5f else 0f
            }
            .clip(CircleShape)
            .drawWithCache {
                val r = minOf(size.width, size.height) * 0.48f
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val center = Offset(cx, cy)
                val highlightCenter = Offset(cx - r * 0.28f, cy - r * 0.30f)
                val faceBrush = Brush.radialGradient(
                    colors = listOf(
                        palette.highlightColor.copy(alpha = bgAlpha),
                        palette.midColor.copy(alpha = bgAlpha),
                        palette.deepColor.copy(alpha = (bgAlpha * 0.96f).coerceIn(0.25f, 1f))
                    ),
                    center = highlightCenter,
                    radius = r * 1.45f
                )
                val shadowColor = Color(0xFF04060B).copy(alpha = 0.58f * bgAlpha)
                val outerObsidian = McObsidian.copy(alpha = (0.90f * bgAlpha).coerceIn(0.35f, 1f))
                val innerBevelHighlight = Color.White.copy(alpha = 0.28f * bgAlpha)
                val innerBevelShadow = Color.Black.copy(alpha = 0.36f * bgAlpha)
                val rimStrokePx = 1.6.dp.toPx()
                val arcInset = r * 0.14f
                val arcSize = Size((r - arcInset) * 2f, (r - arcInset) * 2f)
                val arcTopLeft = Offset(cx - r + arcInset, cy - r + arcInset)

                onDrawBehind {
                    // Ambient drop shadow underneath spherical disc
                    drawCircle(
                        color = shadowColor,
                        radius = r,
                        center = Offset(cx, cy + 2.2.dp.toPx())
                    )
                    // Dark metallic obsidian casing
                    drawCircle(
                        color = outerObsidian,
                        radius = r,
                        center = center
                    )
                    // 3D spherical face gradient
                    drawCircle(
                        brush = faceBrush,
                        radius = r * 0.91f,
                        center = center
                    )
                    // Upper specular bevel gloss arc
                    drawArc(
                        color = innerBevelHighlight,
                        startAngle = -148f,
                        sweepAngle = 116f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Lower shaded inner bevel arc
                    drawArc(
                        color = innerBevelShadow,
                        startAngle = 28f,
                        sweepAngle = 124f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Precision outer rim accent
                    val rimAlpha = maxOf(0.58f, bgAlpha)
                    drawCircle(
                        color = (if (lit) palette.activeRimColor else palette.rimColor).copy(alpha = rimAlpha),
                        radius = r * 0.92f,
                        center = center,
                        style = Stroke(width = if (lit) rimStrokePx * 1.45f else rimStrokePx)
                    )
                }
            }
            .drawBehind {
                if (cooldownFraction > 0.005f) {
                    val r = minOf(size.width, size.height) * 0.44f
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val pieTopLeft = Offset(cx - r, cy - r)
                    val pieSize = Size(r * 2f, r * 2f)
                    // Clockwise radial cooldown sweep
                    drawArc(
                        color = Color(0xB3070A12),
                        startAngle = -90f,
                        sweepAngle = 360f * cooldownFraction,
                        useCenter = true,
                        topLeft = pieTopLeft,
                        size = pieSize
                    )
                    // Ready-progress rim ring
                    drawArc(
                        color = palette.rimColor.copy(alpha = 0.85f),
                        startAngle = -90f,
                        sweepAngle = 360f * (1f - cooldownFraction),
                        useCenter = false,
                        topLeft = pieTopLeft,
                        size = pieSize,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun CircularActionVectorIcon(
    kind: CircularIconKind,
    primaryColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val u = minOf(w, h) / 24f
        val stroke = (2.2f * u).coerceAtLeast(1.4f)

        when (kind) {
            CircularIconKind.LEFT -> {
                val chevron = Path().apply {
                    moveTo(15.5f * u, 4.5f * u)
                    lineTo(6.8f * u, 12f * u)
                    lineTo(15.5f * u, 19.5f * u)
                    lineTo(13.2f * u, 12f * u)
                    close()
                }
                drawPath(path = chevron, color = primaryColor)
                drawLine(
                    color = accentColor,
                    start = Offset(17.8f * u, 7.6f * u),
                    end = Offset(13.6f * u, 12f * u),
                    strokeWidth = stroke * 0.9f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accentColor,
                    start = Offset(17.8f * u, 16.4f * u),
                    end = Offset(13.6f * u, 12f * u),
                    strokeWidth = stroke * 0.9f,
                    cap = StrokeCap.Round
                )
            }
            CircularIconKind.RIGHT -> {
                val chevron = Path().apply {
                    moveTo(8.5f * u, 4.5f * u)
                    lineTo(17.2f * u, 12f * u)
                    lineTo(8.5f * u, 19.5f * u)
                    lineTo(10.8f * u, 12f * u)
                    close()
                }
                drawPath(path = chevron, color = primaryColor)
                drawLine(
                    color = accentColor,
                    start = Offset(6.2f * u, 7.6f * u),
                    end = Offset(10.4f * u, 12f * u),
                    strokeWidth = stroke * 0.9f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accentColor,
                    start = Offset(6.2f * u, 16.4f * u),
                    end = Offset(10.4f * u, 12f * u),
                    strokeWidth = stroke * 0.9f,
                    cap = StrokeCap.Round
                )
            }
            CircularIconKind.RUN -> {
                // Crisp sprinting double-chevron + motion streaks icon
                val lead = Path().apply {
                    moveTo(11.6f * u, 4.4f * u)
                    lineTo(19.6f * u, 12f * u)
                    lineTo(11.6f * u, 19.6f * u)
                    lineTo(14.0f * u, 12f * u)
                    close()
                }
                drawPath(path = lead, color = primaryColor)
                val trail = Path().apply {
                    moveTo(5.6f * u, 6.4f * u)
                    lineTo(11.4f * u, 12f * u)
                    lineTo(5.6f * u, 17.6f * u)
                    lineTo(7.4f * u, 12f * u)
                    close()
                }
                drawPath(path = trail, color = accentColor)
                drawLine(
                    color = accentColor,
                    start = Offset(2.6f * u, 9.6f * u),
                    end = Offset(5.4f * u, 9.6f * u),
                    strokeWidth = stroke * 0.85f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accentColor,
                    start = Offset(2.6f * u, 14.4f * u),
                    end = Offset(5.4f * u, 14.4f * u),
                    strokeWidth = stroke * 0.85f,
                    cap = StrokeCap.Round
                )
            }
            CircularIconKind.JUMP -> {
                val wingArrow = Path().apply {
                    moveTo(12f * u, 3.2f * u)
                    lineTo(20.2f * u, 11.4f * u)
                    lineTo(15.6f * u, 11.4f * u)
                    lineTo(15.6f * u, 19.8f * u)
                    lineTo(8.4f * u, 19.8f * u)
                    lineTo(8.4f * u, 11.4f * u)
                    lineTo(3.8f * u, 11.4f * u)
                    close()
                }
                drawPath(path = wingArrow, color = primaryColor)
                drawLine(
                    color = accentColor,
                    start = Offset(6.2f * u, 16.5f * u),
                    end = Offset(12f * u, 11.2f * u),
                    strokeWidth = stroke * 0.85f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accentColor,
                    start = Offset(17.8f * u, 16.5f * u),
                    end = Offset(12f * u, 11.2f * u),
                    strokeWidth = stroke * 0.85f,
                    cap = StrokeCap.Round
                )
            }
            CircularIconKind.FIRE_BREATH -> {
                val outerFlame = Path().apply {
                    moveTo(12.6f * u, 2.2f * u)
                    cubicTo(12.6f * u, 2.2f * u, 19.2f * u, 7.6f * u, 19.2f * u, 13.8f * u)
                    cubicTo(19.2f * u, 18.0f * u, 16.0f * u, 21.4f * u, 12f * u, 21.4f * u)
                    cubicTo(8.0f * u, 21.4f * u, 4.8f * u, 18.0f * u, 4.8f * u, 13.6f * u)
                    cubicTo(4.8f * u, 9.8f * u, 7.6f * u, 7.2f * u, 9.1f * u, 6.2f * u)
                    cubicTo(8.7f * u, 8.6f * u, 10.2f * u, 9.8f * u, 10.2f * u, 9.8f * u)
                    cubicTo(10.2f * u, 6.6f * u, 12.6f * u, 2.2f * u, 12.6f * u, 2.2f * u)
                    close()
                }
                drawPath(path = outerFlame, color = accentColor)
                val innerFlame = Path().apply {
                    moveTo(12f * u, 9.6f * u)
                    cubicTo(12f * u, 9.6f * u, 15.6f * u, 12.8f * u, 15.6f * u, 15.8f * u)
                    cubicTo(15.6f * u, 18.2f * u, 14.0f * u, 19.8f * u, 12f * u, 19.8f * u)
                    cubicTo(10.0f * u, 19.8f * u, 8.4f * u, 18.2f * u, 8.4f * u, 15.8f * u)
                    cubicTo(8.4f * u, 13.2f * u, 12f * u, 9.6f * u, 12f * u, 9.6f * u)
                    close()
                }
                drawPath(path = innerFlame, color = primaryColor)
            }
            CircularIconKind.TAIL_SWIPE -> {
                // 360-degree coiled circular sweep arc + spiked dragon tail tip
                drawArc(
                    color = accentColor,
                    startAngle = -65f,
                    sweepAngle = 285f,
                    useCenter = false,
                    topLeft = Offset(3.4f * u, 3.4f * u),
                    size = Size(17.2f * u, 17.2f * u),
                    style = Stroke(width = stroke * 1.15f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = primaryColor,
                    startAngle = 15f,
                    sweepAngle = 175f,
                    useCenter = false,
                    topLeft = Offset(6.6f * u, 6.6f * u),
                    size = Size(10.8f * u, 10.8f * u),
                    style = Stroke(width = stroke * 0.75f, cap = StrokeCap.Round)
                )
                val bladeTip = Path().apply {
                    moveTo(15.2f * u, 2.4f * u)
                    lineTo(20.6f * u, 6.0f * u)
                    lineTo(15.0f * u, 8.4f * u)
                    close()
                }
                drawPath(path = bladeTip, color = primaryColor)
                drawCircle(color = accentColor, radius = 2.0f * u, center = Offset(12f * u, 12f * u))
            }
            CircularIconKind.FIRE_BLAST -> {
                // Concentrated blazing core + intense forward-and-radial blast rays
                drawCircle(color = accentColor, radius = 6.2f * u, center = Offset(10.8f * u, 12f * u))
                drawCircle(color = primaryColor, radius = 3.4f * u, center = Offset(10.8f * u, 12f * u))
                val blastBeam = Path().apply {
                    moveTo(11.5f * u, 8.0f * u)
                    lineTo(22.0f * u, 4.8f * u)
                    lineTo(18.5f * u, 12f * u)
                    lineTo(22.0f * u, 19.2f * u)
                    lineTo(11.5f * u, 16.0f * u)
                    close()
                }
                drawPath(path = blastBeam, color = primaryColor)
                drawLine(
                    color = accentColor,
                    start = Offset(2.8f * u, 7.6f * u),
                    end = Offset(6.2f * u, 9.6f * u),
                    strokeWidth = stroke * 0.85f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accentColor,
                    start = Offset(2.2f * u, 12f * u),
                    end = Offset(5.6f * u, 12f * u),
                    strokeWidth = stroke * 0.85f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accentColor,
                    start = Offset(2.8f * u, 16.4f * u),
                    end = Offset(6.2f * u, 14.4f * u),
                    strokeWidth = stroke * 0.85f,
                    cap = StrokeCap.Round
                )
            }
            CircularIconKind.WING_DASH -> {
                val wing = Path().apply {
                    moveTo(4f * u, 16.5f * u)
                    lineTo(10.5f * u, 5.2f * u)
                    lineTo(19.8f * u, 7.5f * u)
                    lineTo(14.5f * u, 12.2f * u)
                    lineTo(18.5f * u, 16.5f * u)
                    close()
                }
                drawPath(path = wing, color = primaryColor)
                drawLine(color = accentColor, start = Offset(3.5f * u, 19f * u), end = Offset(14f * u, 19f * u), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            CircularIconKind.MAGMA_ROAR -> {
                drawCircle(color = primaryColor, radius = 3.2f * u, center = Offset(12f * u, 12f * u))
                drawCircle(color = accentColor, radius = 6.5f * u, center = Offset(12f * u, 12f * u), style = Stroke(width = stroke * 0.85f))
                drawCircle(color = primaryColor, radius = 9.8f * u, center = Offset(12f * u, 12f * u), style = Stroke(width = stroke * 0.7f))
            }
            CircularIconKind.SKY_NOVA -> {
                val cx = 12f * u
                val cy = 12f * u
                for (i in 0 until 8) {
                    val ang = Math.toRadians(i * 45.0)
                    val len = if (i % 2 == 0) 9.8f * u else 6.4f * u
                    drawLine(
                        color = if (i % 2 == 0) primaryColor else accentColor,
                        start = Offset(cx, cy),
                        end = Offset(cx + cos(ang).toFloat() * len, cy + sin(ang).toFloat() * len),
                        strokeWidth = stroke * 0.9f,
                        cap = StrokeCap.Round
                    )
                }
                drawCircle(color = primaryColor, radius = 3.2f * u, center = Offset(cx, cy))
            }
        }
    }
}

/**
 * 2.5D Minecraft-style stone/wood/emerald beveled slab border modifier (used by UI chrome).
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
    GIFT,
    ACCOUNT,
    LOGOUT,
    TEAM_SOLO,
    TEAM_DUO,
    TEAM_SQUAD,
    FRIENDS,
    GLOBE_WORLD,
    PLUS,
    MIC_ON,
    MIC_OFF,
    TEAM_AUDIO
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
            PixelHudIconKind.ACCOUNT -> {
                drawCircle(
                    color = tint,
                    radius = 8.8f * u,
                    center = pt(12f, 12f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                drawCircle(color = tint, radius = 3.0f * u, center = pt(12f, 9.2f))
                val bust = androidx.compose.ui.graphics.Path().apply {
                    moveTo(6.8f * u, 17.6f * u)
                    cubicTo(7.8f * u, 14.3f * u, 9.7f * u, 13.4f * u, 12f * u, 13.4f * u)
                    cubicTo(14.3f * u, 13.4f * u, 16.2f * u, 14.3f * u, 17.2f * u, 17.6f * u)
                }
                drawPath(
                    path = bust,
                    color = tint,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeMed,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                )
            }
            PixelHudIconKind.LOGOUT -> {
                // Door frame on left
                val door = androidx.compose.ui.graphics.Path().apply {
                    moveTo(13.2f * u, 4.2f * u)
                    lineTo(5.6f * u, 4.2f * u)
                    lineTo(5.6f * u, 19.8f * u)
                    lineTo(13.2f * u, 19.8f * u)
                }
                drawPath(
                    path = door,
                    color = tint,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeMed,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                // Exit arrow pointing right
                drawLine(
                    color = tint,
                    start = pt(10.2f, 12f),
                    end = pt(20.2f, 12f),
                    strokeWidth = strokeMed,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                val arrowHead = androidx.compose.ui.graphics.Path().apply {
                    moveTo(16.2f * u, 8.2f * u)
                    lineTo(20.4f * u, 12f * u)
                    lineTo(16.2f * u, 15.8f * u)
                }
                drawPath(
                    path = arrowHead,
                    color = tint,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeMed,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
            }
            PixelHudIconKind.TEAM_SOLO -> {
                drawCircle(color = tint, radius = 3.8f * u, center = pt(12f, 7.2f))
                val shoulders = androidx.compose.ui.graphics.Path().apply {
                    moveTo(5.2f * u, 19.8f * u)
                    cubicTo(5.2f * u, 14.4f * u, 8.2f * u, 12.8f * u, 12f * u, 12.8f * u)
                    cubicTo(15.8f * u, 12.8f * u, 18.8f * u, 14.4f * u, 18.8f * u, 19.8f * u)
                    close()
                }
                drawPath(path = shoulders, color = tint)
            }
            PixelHudIconKind.TEAM_DUO -> {
                drawCircle(color = tint.copy(alpha = 0.8f), radius = 2.8f * u, center = pt(15.8f, 8.2f))
                val rightBust = androidx.compose.ui.graphics.Path().apply {
                    moveTo(11.4f * u, 19.4f * u)
                    cubicTo(11.6f * u, 15.2f * u, 13.4f * u, 13.6f * u, 15.8f * u, 13.6f * u)
                    cubicTo(18.6f * u, 13.6f * u, 20.6f * u, 15.2f * u, 20.6f * u, 19.4f * u)
                    close()
                }
                drawPath(path = rightBust, color = tint.copy(alpha = 0.8f))
                drawCircle(color = tint, radius = 3.2f * u, center = pt(8.4f, 7.4f))
                val leftBust = androidx.compose.ui.graphics.Path().apply {
                    moveTo(3.2f * u, 19.8f * u)
                    cubicTo(3.2f * u, 14.8f * u, 5.4f * u, 13.0f * u, 8.4f * u, 13.0f * u)
                    cubicTo(11.4f * u, 13.0f * u, 13.6f * u, 14.8f * u, 13.6f * u, 19.8f * u)
                    close()
                }
                drawPath(path = leftBust, color = tint)
            }
            PixelHudIconKind.TEAM_SQUAD -> {
                // Back left & right silhouettes
                drawCircle(color = tint.copy(alpha = 0.72f), radius = 2.3f * u, center = pt(6.2f, 8.8f))
                val leftSide = androidx.compose.ui.graphics.Path().apply {
                    moveTo(2.4f * u, 19.0f * u)
                    cubicTo(2.4f * u, 15.2f * u, 4.0f * u, 13.8f * u, 6.2f * u, 13.8f * u)
                    cubicTo(8.2f * u, 13.8f * u, 9.6f * u, 15.0f * u, 9.8f * u, 19.0f * u)
                    close()
                }
                drawPath(path = leftSide, color = tint.copy(alpha = 0.72f))

                drawCircle(color = tint.copy(alpha = 0.72f), radius = 2.3f * u, center = pt(17.8f, 8.8f))
                val rightSide = androidx.compose.ui.graphics.Path().apply {
                    moveTo(14.2f * u, 19.0f * u)
                    cubicTo(14.4f * u, 15.0f * u, 15.8f * u, 13.8f * u, 17.8f * u, 13.8f * u)
                    cubicTo(20.0f * u, 13.8f * u, 21.6f * u, 15.2f * u, 21.6f * u, 19.0f * u)
                    close()
                }
                drawPath(path = rightSide, color = tint.copy(alpha = 0.72f))

                // Center leader silhouette
                drawCircle(color = tint, radius = 3.1f * u, center = pt(12f, 6.8f))
                val centerBust = androidx.compose.ui.graphics.Path().apply {
                    moveTo(7.0f * u, 20.0f * u)
                    cubicTo(7.2f * u, 14.6f * u, 9.4f * u, 12.8f * u, 12.0f * u, 12.8f * u)
                    cubicTo(14.6f * u, 12.8f * u, 16.8f * u, 14.6f * u, 17.0f * u, 20.0f * u)
                    close()
                }
                drawPath(path = centerBust, color = tint)
            }
            PixelHudIconKind.FRIENDS -> {
                drawCircle(color = tint.copy(alpha = 0.78f), radius = 2.6f * u, center = pt(16.2f, 8.0f))
                val secondaryBust = androidx.compose.ui.graphics.Path().apply {
                    moveTo(12.2f * u, 18.8f * u)
                    cubicTo(12.4f * u, 14.9f * u, 14.0f * u, 13.4f * u, 16.2f * u, 13.4f * u)
                    cubicTo(18.8f * u, 13.4f * u, 20.8f * u, 14.9f * u, 20.8f * u, 18.8f * u)
                    close()
                }
                drawPath(path = secondaryBust, color = tint.copy(alpha = 0.78f))
                drawCircle(color = tint, radius = 3.3f * u, center = pt(8.6f, 7.6f))
                val primaryBust = androidx.compose.ui.graphics.Path().apply {
                    moveTo(3.2f * u, 19.4f * u)
                    cubicTo(3.2f * u, 14.6f * u, 5.6f * u, 12.8f * u, 8.6f * u, 12.8f * u)
                    cubicTo(11.6f * u, 12.8f * u, 14.0f * u, 14.6f * u, 14.0f * u, 19.4f * u)
                    close()
                }
                drawPath(path = primaryBust, color = tint)
            }
            PixelHudIconKind.GLOBE_WORLD -> {
                val center = pt(12f, 12f)
                val r = 9.0f * u
                drawCircle(
                    color = tint,
                    radius = r,
                    center = center,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeMed)
                )
                // Horizontal equator + parallels
                drawLine(color = tint, start = pt(3.2f, 12f), end = pt(20.8f, 12f), strokeWidth = strokeThin)
                drawLine(color = tint, start = pt(4.8f, 7.6f), end = pt(19.2f, 7.6f), strokeWidth = strokeThin * 0.9f)
                drawLine(color = tint, start = pt(4.8f, 16.4f), end = pt(19.2f, 16.4f), strokeWidth = strokeThin * 0.9f)
                // Central vertical axis + curved meridians
                drawLine(color = tint, start = pt(12f, 3.2f), end = pt(12f, 20.8f), strokeWidth = strokeThin)
                drawArc(
                    color = tint,
                    startAngle = -90f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = pt(7.4f, 3.2f),
                    size = Size(9.2f * u, 17.6f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin)
                )
                drawArc(
                    color = tint,
                    startAngle = 90f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = pt(7.4f, 3.2f),
                    size = Size(9.2f * u, 17.6f * u),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeThin)
                )
            }
            PixelHudIconKind.PLUS -> {
                drawLine(
                    color = tint,
                    start = pt(12f, 5.2f),
                    end = pt(12f, 18.8f),
                    strokeWidth = strokeMed * 1.2f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = pt(5.2f, 12f),
                    end = pt(18.8f, 12f),
                    strokeWidth = strokeMed * 1.2f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
            PixelHudIconKind.MIC_ON,
            PixelHudIconKind.MIC_OFF -> {
                val dimmed = if (kind == PixelHudIconKind.MIC_OFF) tint.copy(alpha = 0.72f) else tint
                drawRoundRect(
                    color = dimmed,
                    topLeft = pt(9f, 3.2f),
                    size = Size(6f * u, 9.6f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * u, 3f * u)
                )
                drawArc(
                    color = dimmed,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = pt(6.5f, 7.2f),
                    size = Size(11f * u, 8.8f * u),
                    style = Stroke(width = strokeThin, cap = StrokeCap.Round)
                )
                drawLine(
                    color = dimmed,
                    start = pt(12f, 16f),
                    end = pt(12f, 20.5f),
                    strokeWidth = strokeThin,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = dimmed,
                    start = pt(8.5f, 20.5f),
                    end = pt(15.5f, 20.5f),
                    strokeWidth = strokeThin,
                    cap = StrokeCap.Round
                )
                if (kind == PixelHudIconKind.MIC_OFF) {
                    drawLine(
                        color = DragonCrimson,
                        start = pt(4.2f, 19.6f),
                        end = pt(19.8f, 4.2f),
                        strokeWidth = strokeMed * 1.15f,
                        cap = StrokeCap.Round
                    )
                }
            }
            PixelHudIconKind.TEAM_AUDIO -> {
                drawArc(
                    color = tint,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = pt(4.5f, 4.5f),
                    size = Size(15f * u, 13f * u),
                    style = Stroke(width = strokeMed, cap = StrokeCap.Round)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = pt(3.2f, 11.2f),
                    size = Size(4.2f * u, 7.6f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f * u, 1.5f * u)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = pt(16.6f, 11.2f),
                    size = Size(4.2f * u, 7.6f * u),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f * u, 1.5f * u)
                )
            }
        }
    }
}


