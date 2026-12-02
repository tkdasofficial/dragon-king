package com.dragonking.android.core

/**
 * Centralized, thread-safe player input controller that separates touch and keyboard sources,
 * queues fast press/release edges between render frames (preventing dropped taps at 30 FPS
 * and same-frame jump-cut glitches at 90 FPS), and guarantees complete input clearing on pause,
 * overlay open, death, respawn, and level transitions.
 */
class InputController {
    private val lock = Any()

    @Volatile var touchLeft: Boolean = false
        private set
    @Volatile var touchRight: Boolean = false
        private set
    @Volatile var touchJump: Boolean = false
        private set
    @Volatile var touchFire: Boolean = false
        private set

    @Volatile var keyLeft: Boolean = false
        private set
    @Volatile var keyRight: Boolean = false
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

    fun setTouchLeft(pressed: Boolean) {
        synchronized(lock) {
            touchLeft = pressed
        }
    }

    fun setTouchRight(pressed: Boolean) {
        synchronized(lock) {
            touchRight = pressed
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
     * Atomically captures current held movement/ability/jump state along with any press/release
     * transitions queued since the previous tick.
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
        queuedJumpPress = false
        queuedJumpRelease = false
        queuedFirePress = false
        queuedAbilityPressMask = 0
        prevCombinedJumpHeld = jumpHeld
        prevCombinedFireHeld = fireHeld
        prevCombinedAbilityMask = abilityMask
        InputState(
            moveLeft = touchLeft || keyLeft,
            moveRight = touchRight || keyRight,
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
            touchJump = false
            touchFire = false
            touchAbilityMask = 0
            keyLeft = false
            keyRight = false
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
        }
    }

    private companion object {
        const val MAX_ABILITY_SLOTS = 6
    }
}
