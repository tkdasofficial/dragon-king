package com.dragonking.android.core

import kotlin.math.hypot

/**
 * Centralized, thread-safe player input controller supporting 360-degree analog joystick input,
 * run hold/toggle state, queued right-side camera rotation deltas, separated touch and keyboard
 * sources, fast press/release edge queuing across 30/60/90 FPS, and clean reset on pause/exit.
 */
class InputController {
    private val lock = Any()

    @Volatile var touchLeft: Boolean = false
        private set
    @Volatile var touchRight: Boolean = false
        private set
    @Volatile var touchMoveX: Float = 0f
        private set
    @Volatile var touchMoveY: Float = 0f
        private set
    @Volatile var touchRunHeld: Boolean = false
        private set
    @Volatile var touchRunToggled: Boolean = false
        private set
    @Volatile var touchJump: Boolean = false
        private set
    @Volatile var touchFire: Boolean = false
        private set

    @Volatile var keyLeft: Boolean = false
        private set
    @Volatile var keyRight: Boolean = false
        private set
    @Volatile var keyForward: Boolean = false
        private set
    @Volatile var keyBackward: Boolean = false
        private set
    @Volatile var keyRun: Boolean = false
        private set
    @Volatile var keyJump: Boolean = false
        private set
    @Volatile var keyFire: Boolean = false
        private set

    private var touchAbilityMask: Int = 0
    private var keyAbilityMask: Int = 0
    private var prevCombinedJumpHeld: Boolean = false
    private var prevCombinedFireHeld: Boolean = false
    private var prevCombinedAbilityMask: Int = 0
    private var queuedJumpPress: Boolean = false
    private var queuedJumpRelease: Boolean = false
    private var queuedFirePress: Boolean = false
    private var queuedAbilityPressMask: Int = 0
    private var queuedCameraDeltaYawRad: Float = 0f
    private var queuedCameraDeltaPitchRad: Float = 0f

    fun setTouchMoveVector(x: Float, y: Float) {
        synchronized(lock) {
            val safeX = if (x.isFinite()) x else 0f
            val safeY = if (y.isFinite()) y else 0f
            val mag = hypot(safeX, safeY)
            if (mag > 1f) {
                touchMoveX = safeX / mag
                touchMoveY = safeY / mag
            } else {
                touchMoveX = safeX
                touchMoveY = safeY
            }
            touchLeft = touchMoveX < -0.25f
            touchRight = touchMoveX > 0.25f
        }
    }

    fun setTouchRunHeld(held: Boolean) {
        synchronized(lock) {
            touchRunHeld = held
        }
    }

    fun toggleTouchRun(): Boolean {
        synchronized(lock) {
            touchRunToggled = !touchRunToggled
            return touchRunToggled
        }
    }

    fun addCameraRotationDelta(deltaYawRad: Float, deltaPitchRad: Float) {
        synchronized(lock) {
            if (deltaYawRad.isFinite()) queuedCameraDeltaYawRad += deltaYawRad
            if (deltaPitchRad.isFinite()) queuedCameraDeltaPitchRad += deltaPitchRad
        }
    }

    fun setTouchLeft(pressed: Boolean) {
        synchronized(lock) {
            touchLeft = pressed
            touchMoveX = when {
                pressed && !touchRight -> -1f
                !pressed && touchRight -> 1f
                else -> 0f
            }
        }
    }

    fun setTouchRight(pressed: Boolean) {
        synchronized(lock) {
            touchRight = pressed
            touchMoveX = when {
                pressed && !touchLeft -> 1f
                !pressed && touchLeft -> -1f
                else -> 0f
            }
        }
    }

    fun setTouchJump(pressed: Boolean) {
        synchronized(lock) {
            touchJump = pressed
            syncJumpEdgeLocked()
        }
    }

    fun setTouchFire(pressed: Boolean) {
        setTouchAbility(0, pressed)
    }

    fun setTouchAbility(slotIndex: Int, pressed: Boolean) {
        if (slotIndex !in 0 until MAX_ABILITY_SLOTS) return
        synchronized(lock) {
            val bit = 1 shl slotIndex
            touchAbilityMask = if (pressed) {
                touchAbilityMask or bit
            } else {
                touchAbilityMask and bit.inv()
            }
            if (slotIndex == 0) {
                touchFire = pressed
                syncFireEdgeLocked()
            }
            syncAbilityEdgesLocked()
        }
    }

    fun setKeyLeft(pressed: Boolean) {
        synchronized(lock) {
            keyLeft = pressed
        }
    }

    fun setKeyRight(pressed: Boolean) {
        synchronized(lock) {
            keyRight = pressed
        }
    }

    fun setKeyForward(pressed: Boolean) {
        synchronized(lock) {
            keyForward = pressed
        }
    }

    fun setKeyBackward(pressed: Boolean) {
        synchronized(lock) {
            keyBackward = pressed
        }
    }

    fun setKeyRun(pressed: Boolean) {
        synchronized(lock) {
            keyRun = pressed
        }
    }

    fun setKeyJump(pressed: Boolean) {
        synchronized(lock) {
            keyJump = pressed
            syncJumpEdgeLocked()
        }
    }

    fun setKeyFire(pressed: Boolean) {
        setKeyAbility(0, pressed)
    }

    fun setKeyAbility(slotIndex: Int, pressed: Boolean) {
        if (slotIndex !in 0 until MAX_ABILITY_SLOTS) return
        synchronized(lock) {
            val bit = 1 shl slotIndex
            keyAbilityMask = if (pressed) {
                keyAbilityMask or bit
            } else {
                keyAbilityMask and bit.inv()
            }
            if (slotIndex == 0) {
                keyFire = pressed
                syncFireEdgeLocked()
            }
            syncAbilityEdgesLocked()
        }
    }

    private fun syncJumpEdgeLocked() {
        val combined = touchJump || keyJump
        if (combined && !prevCombinedJumpHeld) {
            queuedJumpPress = true
        } else if (!combined && prevCombinedJumpHeld) {
            queuedJumpRelease = true
        }
        prevCombinedJumpHeld = combined
    }

    private fun syncFireEdgeLocked() {
        val combined = touchFire || keyFire
        if (combined && !prevCombinedFireHeld) {
            queuedFirePress = true
        }
        prevCombinedFireHeld = combined
    }

    private fun syncAbilityEdgesLocked() {
        val combined = touchAbilityMask or keyAbilityMask
        val risingEdges = combined and prevCombinedAbilityMask.inv()
        queuedAbilityPressMask = queuedAbilityPressMask or risingEdges
        prevCombinedAbilityMask = combined
    }

    /**
     * Atomically captures current held movement/run/camera/ability/jump state along with any
     * press/release transitions and camera deltas queued since the previous tick.
     */
    fun consumeFrameInput(): InputState = synchronized(lock) {
        val jumpHeld = touchJump || keyJump
        val fireHeld = touchFire || keyFire
        val abilityMask = (touchAbilityMask or keyAbilityMask) or (if (fireHeld) 1 else 0)
        val justPressed = queuedJumpPress || (jumpHeld && !prevCombinedJumpHeld)
        val justReleased = queuedJumpRelease || (!jumpHeld && prevCombinedJumpHeld)
        val fireJustPressed = queuedFirePress || (fireHeld && !prevCombinedFireHeld)
        val abilityJustPressed = queuedAbilityPressMask or
            (abilityMask and prevCombinedAbilityMask.inv()) or
            (if (fireJustPressed) 1 else 0)

        val keyVecX = (if (keyRight) 1f else 0f) - (if (keyLeft) 1f else 0f)
        val keyVecY = (if (keyForward) 1f else 0f) - (if (keyBackward) 1f else 0f)
        var combinedX = touchMoveX + keyVecX
        var combinedY = touchMoveY + keyVecY
        val mag = hypot(combinedX, combinedY)
        if (mag > 1f) {
            combinedX /= mag
            combinedY /= mag
        }

        val camYawDelta = queuedCameraDeltaYawRad
        val camPitchDelta = queuedCameraDeltaPitchRad

        queuedJumpPress = false
        queuedJumpRelease = false
        queuedFirePress = false
        queuedAbilityPressMask = 0
        queuedCameraDeltaYawRad = 0f
        queuedCameraDeltaPitchRad = 0f
        prevCombinedJumpHeld = jumpHeld
        prevCombinedFireHeld = fireHeld
        prevCombinedAbilityMask = abilityMask

        InputState(
            moveLeft = touchLeft || keyLeft,
            moveRight = touchRight || keyRight,
            moveX = combinedX,
            moveY = combinedY,
            runHeld = touchRunHeld || touchRunToggled || keyRun,
            cameraDeltaYawRad = camYawDelta,
            cameraDeltaPitchRad = camPitchDelta,
            jumpHeld = jumpHeld,
            jumpJustPressed = justPressed,
            jumpJustReleased = justReleased,
            fireHeld = fireHeld,
            fireJustPressed = fireJustPressed,
            abilityHeldMask = abilityMask,
            abilityJustPressedMask = abilityJustPressed
        )
    }

    fun clearAll() {
        synchronized(lock) {
            touchLeft = false
            touchRight = false
            touchMoveX = 0f
            touchMoveY = 0f
            touchRunHeld = false
            touchRunToggled = false
            touchJump = false
            touchFire = false
            touchAbilityMask = 0
            keyLeft = false
            keyRight = false
            keyForward = false
            keyBackward = false
            keyRun = false
            keyJump = false
            keyFire = false
            keyAbilityMask = 0
            prevCombinedJumpHeld = false
            prevCombinedFireHeld = false
            prevCombinedAbilityMask = 0
            queuedJumpPress = false
            queuedJumpRelease = false
            queuedFirePress = false
            queuedAbilityPressMask = 0
            queuedCameraDeltaYawRad = 0f
            queuedCameraDeltaPitchRad = 0f
        }
    }

    private companion object {
        const val MAX_ABILITY_SLOTS = 6
    }
}
