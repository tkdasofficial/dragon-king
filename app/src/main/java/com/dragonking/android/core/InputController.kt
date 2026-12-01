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

    private var prevCombinedJumpHeld: Boolean = false
    private var prevCombinedFireHeld: Boolean = false
    private var queuedJumpPress: Boolean = false
    private var queuedJumpRelease: Boolean = false
    private var queuedFirePress: Boolean = false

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
        synchronized(lock) {
            touchFire = pressed
            syncFireEdgeLocked()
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
        synchronized(lock) {
            keyFire = pressed
            syncFireEdgeLocked()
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

    /**
     * Atomically captures current held movement/fire/jump state along with any press/release
     * transitions queued since the previous tick.
     */
    fun consumeFrameInput(): InputState = synchronized(lock) {
        val jumpHeld = touchJump || keyJump
        val fireHeld = touchFire || keyFire
        val justPressed = queuedJumpPress || (jumpHeld && !prevCombinedJumpHeld)
        val justReleased = queuedJumpRelease || (!jumpHeld && prevCombinedJumpHeld)
        val fireJustPressed = queuedFirePress || (fireHeld && !prevCombinedFireHeld)
        queuedJumpPress = false
        queuedJumpRelease = false
        queuedFirePress = false
        prevCombinedJumpHeld = jumpHeld
        prevCombinedFireHeld = fireHeld
        InputState(
            moveLeft = touchLeft || keyLeft,
            moveRight = touchRight || keyRight,
            jumpHeld = jumpHeld,
            jumpJustPressed = justPressed,
            jumpJustReleased = justReleased,
            fireHeld = fireHeld,
            fireJustPressed = fireJustPressed
        )
    }

    fun clearAll() {
        synchronized(lock) {
            touchLeft = false
            touchRight = false
            touchJump = false
            touchFire = false
            keyLeft = false
            keyRight = false
            keyJump = false
            keyFire = false
            prevCombinedJumpHeld = false
            prevCombinedFireHeld = false
            queuedJumpPress = false
            queuedJumpRelease = false
            queuedFirePress = false
        }
    }
}
