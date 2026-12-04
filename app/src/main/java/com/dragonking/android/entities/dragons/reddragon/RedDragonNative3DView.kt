package com.dragonking.android.entities.dragons.reddragon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.graphics.RenderResolutionPlanner
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.ShadowTier
import com.dragonking.android.settings.TextureQualityTier
import com.dragonking.android.settings.ViewDistance
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.roundToInt

/**
 * Populates a [RedDragonRenderSnapshot] for gameplay or lobby stage rendering
 * completely independently of PixelRenderer.
 */
object RedDragonSnapshotUpdater {
    fun fillGameplaySnapshot(
        target: RedDragonRenderSnapshot,
        engine: GameEngine,
        surfaceWidth: Int,
        surfaceHeight: Int,
        viewDistance: ViewDistance,
        graphicsSettings: GraphicsSettingsState,
        dynamicResolutionScale: Float
    ) {
        val safeW = surfaceWidth.coerceAtLeast(1)
        val safeH = surfaceHeight.coerceAtLeast(1)
        val adv = graphicsSettings.advanced
        val spec = RenderResolutionPlanner.plan(
            requestedQuality = graphicsSettings.quality,
            screenWidth = safeW,
            screenHeight = safeH,
            dynamicScaleFactor = dynamicResolutionScale,
            wantsHdrSurface = graphicsSettings.effectiveUseHdrPipeline,
            supportsHdrSurface = false
        )
        val targetVH = viewDistance.virtualHeight
        val vpW = spec.viewportDrawWidth.coerceAtLeast(1f)
        val vpH = spec.viewportDrawHeight.coerceAtLeast(1f)
        val scaleY = vpH / targetVH.toFloat()
        val scaleX = scaleY

        val shakeX = if (engine.screenShakeTimer > 0f) {
            (((engine.animTime * 90f).toInt() % 3) - 1) * 0.9f
        } else 0f
        val camX = engine.renderCameraX + shakeX
        val camY = engine.renderCameraY

        val drawDragonX = engine.renderDragonX
        val drawDragonY = engine.renderDragonY
        val dragonMidX = drawDragonX + GameConstants.DRAGON_WIDTH * 0.5f
        val dragonBottomY = drawDragonY + GameConstants.DRAGON_HEIGHT

        var groundDropVoxels = 0f
        if (!engine.onGround && graphicsSettings.shadowsEnabled && adv.shadowQuality >= ShadowTier.HIGH) {
            val ts = GameConstants.TILE_SIZE
            val col = (dragonMidX / ts).toInt().coerceIn(0, (engine.levelCols - 1).coerceAtLeast(0))
            val startRow = (dragonBottomY / ts).toInt().coerceIn(0, (engine.levelRows - 1).coerceAtLeast(0))
            var groundTopY = -1f
            for (r in startRow until engine.levelRows) {
                if (engine.grid[r][col].solid) {
                    groundTopY = (r * ts).toFloat()
                    break
                }
            }
            groundDropVoxels = if (groundTopY > dragonBottomY) {
                (groundTopY - dragonBottomY) / 1.24f
            } else {
                -1f
            }
        }

        target.mode = RedDragon3DRenderMode.GAMEPLAY
        target.pose.copyFrom(engine.dragonModel)
        target.surfaceWidth = safeW
        target.surfaceHeight = safeH
        target.viewportLeft = spec.viewportLeft
        target.viewportTop = spec.viewportTop
        target.viewportDrawWidth = vpW
        target.viewportDrawHeight = vpH
        target.virtualHeight = targetVH
        target.feetU = ((dragonMidX - camX) * scaleX) / vpW
        target.feetV = ((dragonBottomY - camY) * scaleY) / vpH
        target.facingRight = engine.facingRight
        target.isDead = engine.isDead
        target.invulnBlinkHidden = engine.invulnTimer > 0f && ((engine.animTime * 18f).toInt() % 2 == 0)
        target.onGround = engine.onGround
        target.groundShadowDropVoxels = groundDropVoxels
        target.groundShadowAlpha = 0.85f
        target.velocityX = engine.dragonVx
        target.velocityY = engine.dragonVy
        target.tailSwipeProgress = if (engine.tailSwipeTimer > 0f) {
            (1f - (engine.tailSwipeTimer / GameConstants.TAIL_SWIPE_DURATION)).coerceIn(0f, 1f)
        } else {
            -1f
        }
        target.animTime = engine.animTime
        target.hasEmberAura = false
        target.lightingTier = adv.lightingQuality
        target.shadowTier = if (graphicsSettings.shadowsEnabled) adv.shadowQuality else ShadowTier.NONE
        target.reflectionQuality = adv.reflectionQuality
        target.particleTier = adv.particleQuality
        target.motionBlur = adv.postProcessing.motionBlur
    }

    fun fillLobbySnapshot(
        target: RedDragonRenderSnapshot,
        dragonModel: RedDragonModel,
        surfaceWidth: Int,
        surfaceHeight: Int,
        dragonYawRad: Float,
        stageCenterXRatio: Float,
        animTime: Float,
        cosmeticAuraId: String?,
        graphicsSettings: GraphicsSettingsState,
        dynamicResolutionScale: Float
    ) {
        val safeW = surfaceWidth.coerceAtLeast(1)
        val safeH = surfaceHeight.coerceAtLeast(1)
        val adv = graphicsSettings.advanced
        val spec = RenderResolutionPlanner.plan(
            requestedQuality = graphicsSettings.quality,
            screenWidth = safeW,
            screenHeight = safeH,
            dynamicScaleFactor = dynamicResolutionScale,
            wantsHdrSurface = graphicsSettings.effectiveUseHdrPipeline,
            supportsHdrSurface = false
        )
        val clampedRatio = stageCenterXRatio.coerceIn(0.15f, 0.85f)

        target.mode = RedDragon3DRenderMode.LOBBY_HERO
        target.pose.copyFrom(dragonModel)
        target.surfaceWidth = safeW
        target.surfaceHeight = safeH
        target.viewportLeft = spec.viewportLeft
        target.viewportTop = spec.viewportTop
        target.viewportDrawWidth = spec.viewportDrawWidth.coerceAtLeast(1f)
        target.viewportDrawHeight = spec.viewportDrawHeight.coerceAtLeast(1f)
        target.virtualHeight = GameConstants.VIRTUAL_HEIGHT
        target.feetU = clampedRatio
        target.feetV = 146f / GameConstants.VIRTUAL_HEIGHT.toFloat()
        target.yawRad = dragonYawRad
        target.pitchRad = RedDragonGlRenderer.HERO_PITCH
        target.facingRight = true
        target.isDead = false
        target.invulnBlinkHidden = false
        target.onGround = true
        target.groundShadowDropVoxels = 0f
        target.groundShadowAlpha = 0.8f
        target.velocityX = 0f
        target.velocityY = 0f
        target.tailSwipeProgress = -1f
        target.animTime = animTime
        target.hasEmberAura = cosmeticAuraId == "cosmetic_ember_aura"
        target.lightingTier = adv.lightingQuality
        target.shadowTier = if (graphicsSettings.shadowsEnabled) adv.shadowQuality else ShadowTier.NONE
        target.reflectionQuality = adv.reflectionQuality
        target.particleTier = adv.particleQuality
        target.motionBlur = false
    }

    fun fillInventorySnapshot(
        target: RedDragonRenderSnapshot,
        dragonModel: RedDragonModel,
        surfaceWidth: Int,
        surfaceHeight: Int,
        dragonYawRad: Float,
        animTime: Float,
        cosmeticAuraId: String?,
        graphicsSettings: GraphicsSettingsState
    ) {
        val safeW = surfaceWidth.coerceAtLeast(1)
        val safeH = surfaceHeight.coerceAtLeast(1)
        val adv = graphicsSettings.advanced

        target.mode = RedDragon3DRenderMode.INVENTORY_EMBEDDED
        target.pose.copyFrom(dragonModel)
        target.surfaceWidth = safeW
        target.surfaceHeight = safeH
        target.viewportLeft = 0f
        target.viewportTop = 0f
        target.viewportDrawWidth = safeW.toFloat()
        target.viewportDrawHeight = safeH.toFloat()
        target.virtualHeight = GameConstants.VIRTUAL_HEIGHT
        target.feetU = 0.5f
        target.feetV = 0.80f
        target.yawRad = dragonYawRad
        target.pitchRad = RedDragonGlRenderer.HERO_PITCH
        target.facingRight = true
        target.isDead = false
        target.invulnBlinkHidden = false
        target.onGround = true
        target.groundShadowDropVoxels = 0f
        target.groundShadowAlpha = 0.8f
        target.velocityX = 0f
        target.velocityY = 0f
        target.tailSwipeProgress = -1f
        target.animTime = animTime
        target.hasEmberAura = cosmeticAuraId == "cosmetic_ember_aura"
        target.lightingTier = adv.lightingQuality
        target.shadowTier = if (graphicsSettings.shadowsEnabled) adv.shadowQuality else ShadowTier.NONE
        target.reflectionQuality = adv.reflectionQuality
        target.particleTier = adv.particleQuality
        target.motionBlur = false
    }
}

/**
 * Pure native Android transparent [TextureView] driven by [EGL14] + [GLES20] via [RedDragonGlRenderer].
 * Supports alpha compositing above Compose/PixelRenderer world backgrounds and beneath Compose/world foregrounds,
 * clean lifecycle pause/resume, and safe fallback when EGL is unavailable (e.g. headless Robolectric tests).
 */
class RedDragonTextureView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private val snapshotLock = ReentrantLock()
    private val frameReadyCondition = snapshotLock.newCondition()
    private val pendingSnapshot = RedDragonRenderSnapshot()
    private val glRenderSnapshot = RedDragonRenderSnapshot()

    private var glThread: GlRenderThread? = null
    private var activeSurfaceTexture: SurfaceTexture? = null
    private var currentWidth: Int = 0
    private var currentHeight: Int = 0
    private var frameDirty: Boolean = false
    private var isPaused: Boolean = false

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    fun submitFrame(fill: (RedDragonRenderSnapshot) -> Unit) {
        snapshotLock.withLock {
            fill(pendingSnapshot)
            if (currentWidth > 0 && currentHeight > 0) {
                pendingSnapshot.surfaceWidth = currentWidth
                pendingSnapshot.surfaceHeight = currentHeight
            }
            frameDirty = true
            frameReadyCondition.signalAll()
        }
    }

    fun setPaused(paused: Boolean) {
        snapshotLock.withLock {
            if (isPaused != paused) {
                isPaused = paused
                if (!paused) {
                    frameDirty = true
                }
                frameReadyCondition.signalAll()
            }
        }
    }

    fun release() {
        stopGlThread()
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        stopGlThread()
        snapshotLock.withLock {
            activeSurfaceTexture = surface
            currentWidth = width.coerceAtLeast(1)
            currentHeight = height.coerceAtLeast(1)
            pendingSnapshot.surfaceWidth = currentWidth
            pendingSnapshot.surfaceHeight = currentHeight
            frameDirty = true
            glThread = GlRenderThread(surface).also { it.start() }
            frameReadyCondition.signalAll()
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        snapshotLock.withLock {
            currentWidth = width.coerceAtLeast(1)
            currentHeight = height.coerceAtLeast(1)
            pendingSnapshot.surfaceWidth = currentWidth
            pendingSnapshot.surfaceHeight = currentHeight
            frameDirty = true
            frameReadyCondition.signalAll()
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        stopGlThread()
        snapshotLock.withLock {
            if (activeSurfaceTexture === surface) {
                activeSurfaceTexture = null
            }
        }
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private fun stopGlThread() {
        val thread = snapshotLock.withLock {
            val t = glThread
            glThread = null
            t?.requestExit()
            frameReadyCondition.signalAll()
            t
        }
        if (thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(450L) }
        }
    }

    private inner class GlRenderThread(
        private val surfaceTexture: SurfaceTexture
    ) : Thread("RedDragonGLThread") {
        @Volatile
        private var shouldExit = false

        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        private val renderer = RedDragonGlRenderer()

        fun requestExit() {
            shouldExit = true
        }

        override fun run() {
            if (!initEgl()) {
                cleanupEgl()
                return
            }
            try {
                while (!shouldExit) {
                    snapshotLock.withLock {
                        while (!shouldExit && (isPaused || !frameDirty)) {
                            frameReadyCondition.await(250L, TimeUnit.MILLISECONDS)
                        }
                        if (shouldExit) return
                        glRenderSnapshot.copyFrom(pendingSnapshot)
                        frameDirty = false
                    }

                    if (EGL14.eglGetCurrentContext() != eglContext ||
                        EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW) != eglSurface
                    ) {
                        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                            continue
                        }
                    }

                    if (!renderer.isInitialized()) {
                        if (!renderer.onSurfaceCreated()) continue
                    }

                    renderer.drawFrame(glRenderSnapshot)
                    EGL14.eglSwapBuffers(eglDisplay, eglSurface)
                }
            } catch (_: InterruptedException) {
                // Normal shutdown
            } finally {
                cleanupEgl()
            }
        }

        private fun initEgl(): Boolean {
            return runCatching {
                val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
                if (dpy == EGL14.EGL_NO_DISPLAY) return false
                val version = IntArray(2)
                if (!EGL14.eglInitialize(dpy, version, 0, version, 1)) return false
                eglDisplay = dpy

                val cfg = chooseConfig(dpy) ?: return false
                val ctxAttribs = intArrayOf(
                    EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                    EGL14.EGL_NONE
                )
                val ctx = EGL14.eglCreateContext(dpy, cfg, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
                if (ctx == null || ctx == EGL14.EGL_NO_CONTEXT) return false
                eglContext = ctx

                val surfAttribs = intArrayOf(EGL14.EGL_NONE)
                val surf = EGL14.eglCreateWindowSurface(dpy, cfg, surfaceTexture, surfAttribs, 0)
                if (surf == null || surf == EGL14.EGL_NO_SURFACE) return false
                eglSurface = surf

                if (!EGL14.eglMakeCurrent(dpy, surf, surf, ctx)) return false
                renderer.onSurfaceCreated()
            }.getOrDefault(false)
        }

        private fun chooseConfig(dpy: EGLDisplay): EGLConfig? {
            val depthOptions = intArrayOf(24, 16)
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            for (depth in depthOptions) {
                val attribs = intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, depth,
                    EGL14.EGL_NONE
                )
                if (EGL14.eglChooseConfig(dpy, attribs, 0, configs, 0, 1, numConfigs, 0) &&
                    numConfigs[0] > 0 && configs[0] != null
                ) {
                    return configs[0]
                }
            }
            return null
        }

        private fun cleanupEgl() {
            runCatching {
                if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    if (eglSurface != EGL14.EGL_NO_SURFACE && eglContext != EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
                    }
                    renderer.release()
                    EGL14.eglMakeCurrent(
                        eglDisplay,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_CONTEXT
                    )
                    if (eglSurface != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglDestroySurface(eglDisplay, eglSurface)
                    }
                    if (eglContext != EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglDestroyContext(eglDisplay, eglContext)
                    }
                    EGL14.eglTerminate(eglDisplay)
                }
            }
            eglSurface = EGL14.EGL_NO_SURFACE
            eglContext = EGL14.EGL_NO_CONTEXT
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
    }
}

/**
 * Offscreen native OpenGL ES 2.0 portrait generator (via EGL PBuffer) for 3D Red Dragon thumbnails
 * in Characters & Inventory cards without any dependency on PixelRenderer.
 * Safely degrades to a 1x1 transparent bitmap if running on a headless JVM without an EGL driver.
 */
object RedDragonOffscreenPortraitRenderer {
    private const val MAX_CACHED_PORTRAITS = 8
    private val cacheLock = ReentrantLock()
    private val portraitCache = LinkedHashMap<Long, Bitmap>(MAX_CACHED_PORTRAITS, 0.75f, true)

    fun clearCache() {
        cacheLock.withLock {
            for (bmp in portraitCache.values) {
                if (!bmp.isRecycled) bmp.recycle()
            }
            portraitCache.clear()
        }
    }

    fun renderPortraitBitmap(
        yawRad: Float,
        graphicsSettings: GraphicsSettingsState
    ): Bitmap {
        val texTier = graphicsSettings.advanced.textureQuality
        val quantYaw = (yawRad * 100f).roundToInt().toLong()
        val cacheKey = (quantYaw shl 8) or texTier.ordinal.toLong()
        cacheLock.withLock {
            val existing = portraitCache[cacheKey]
            if (existing != null && !existing.isRecycled) {
                return existing
            } else if (existing != null) {
                portraitCache.remove(cacheKey)
            }
        }

        val (w, h) = when (texTier) {
            TextureQualityTier.LOW -> 128 to 101
            TextureQualityTier.MEDIUM -> 192 to 152
            TextureQualityTier.HIGH -> 256 to 202
            TextureQualityTier.ULTRA -> 384 to 304
        }

        val rendered = runCatching {
            renderViaEglPbuffer(w, h, yawRad, graphicsSettings)
        }.getOrNull()

        if (rendered != null && !rendered.isRecycled) {
            cacheLock.withLock {
                portraitCache[cacheKey] = rendered
                if (portraitCache.size > MAX_CACHED_PORTRAITS) {
                    val iter = portraitCache.entries.iterator()
                    if (iter.hasNext()) {
                        val oldest = iter.next().value
                        iter.remove()
                        if (!oldest.isRecycled && oldest !== rendered) {
                            oldest.recycle()
                        }
                    }
                }
            }
            return rendered
        }

        return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    private fun renderViaEglPbuffer(
        width: Int,
        height: Int,
        yawRad: Float,
        graphicsSettings: GraphicsSettingsState
    ): Bitmap? {
        val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (dpy == EGL14.EGL_NO_DISPLAY) return null
        val version = IntArray(2)
        if (!EGL14.eglInitialize(dpy, version, 0, version, 1)) return null

        var surf: EGLSurface = EGL14.EGL_NO_SURFACE
        var ctx: EGLContext = EGL14.EGL_NO_CONTEXT
        val renderer = RedDragonGlRenderer()
        try {
            val attribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, 16,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(dpy, attribs, 0, configs, 0, 1, numConfigs, 0) ||
                numConfigs[0] <= 0
            ) {
                return null
            }
            val cfg = configs[0] ?: return null

            val pbufAttribs = intArrayOf(
                EGL14.EGL_WIDTH, width,
                EGL14.EGL_HEIGHT, height,
                EGL14.EGL_NONE
            )
            surf = EGL14.eglCreatePbufferSurface(dpy, cfg, pbufAttribs, 0)
            if (surf == EGL14.EGL_NO_SURFACE) return null

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            ctx = EGL14.eglCreateContext(dpy, cfg, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (ctx == EGL14.EGL_NO_CONTEXT) return null

            if (!EGL14.eglMakeCurrent(dpy, surf, surf, ctx)) return null
            if (!renderer.onSurfaceCreated()) return null

            val model = RedDragonModel().apply {
                step(dt = 0.016f, walking = false, mouthOpen = false, attacking = false)
            }
            val snapshot = RedDragonRenderSnapshot()
            RedDragonSnapshotUpdater.fillInventorySnapshot(
                target = snapshot,
                dragonModel = model,
                surfaceWidth = width,
                surfaceHeight = height,
                dragonYawRad = yawRad,
                animTime = 0f,
                cosmeticAuraId = null,
                graphicsSettings = graphicsSettings
            )
            snapshot.feetV = 0.84f
            snapshot.reflectionQuality = com.dragonking.android.settings.ReflectionQuality.OFF

            renderer.drawFrame(snapshot)
            GLES20.glFinish()

            val pixelBuf = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuf)
            pixelBuf.position(0)

            val argb = IntArray(width * height)
            for (y in 0 until height) {
                val dstRow = (height - 1 - y) * width
                for (x in 0 until width) {
                    val r = pixelBuf.get().toInt() and 0xFF
                    val g = pixelBuf.get().toInt() and 0xFF
                    val b = pixelBuf.get().toInt() and 0xFF
                    val a = pixelBuf.get().toInt() and 0xFF
                    if (a == 0) {
                        argb[dstRow + x] = 0
                    } else if (a == 255) {
                        argb[dstRow + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    } else {
                        // Recover non-premultiplied RGB for Android ARGB_8888 Bitmap.setPixels
                        val nr = ((r * 255) / a).coerceIn(0, 255)
                        val ng = ((g * 255) / a).coerceIn(0, 255)
                        val nb = ((b * 255) / a).coerceIn(0, 255)
                        argb[dstRow + x] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
                    }
                }
            }
            return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(argb, 0, width, 0, 0, width, height)
            }
        } finally {
            runCatching {
                renderer.release()
                EGL14.eglMakeCurrent(
                    dpy,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
                if (surf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, surf)
                if (ctx != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(dpy, ctx)
                EGL14.eglTerminate(dpy)
            }
        }
    }
}

/**
 * Pure native OpenGL ES 3D Red Dragon stage view for full-screen Lobby / Profile / Characters / Gameplay.
 */
@Composable
fun RedDragonNative3DStageView(
    isLobbyMode: Boolean,
    stageCenterXRatio: Float,
    dragonYawRad: Float,
    cosmeticAuraId: String?,
    engine: GameEngine,
    viewDistance: ViewDistance,
    graphicsSettings: GraphicsSettingsState,
    dynamicResolutionScale: Float,
    frameTickState: LongState,
    modifier: Modifier = Modifier,
    dragonYawProvider: (() -> Float)? = null
) {
    var viewW by remember { mutableIntStateOf(1) }
    var viewH by remember { mutableIntStateOf(1) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var textureViewRef by remember { androidx.compose.runtime.mutableStateOf<RedDragonTextureView?>(null) }

    DisposableEffect(lifecycleOwner, textureViewRef) {
        val tv = textureViewRef
        if (tv == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> tv.setPaused(true)
                    Lifecycle.Event.ON_RESUME -> tv.setPaused(false)
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            textureViewRef?.release()
            textureViewRef = null
        }
    }

    AndroidView(
        factory = { ctx ->
            RedDragonTextureView(ctx).also { tv ->
                textureViewRef = tv
            }
        },
        update = { tv ->
            @Suppress("UNUSED_VARIABLE")
            val tickRead = frameTickState.longValue
            tv.submitFrame { snapshot ->
                if (isLobbyMode) {
                    RedDragonSnapshotUpdater.fillLobbySnapshot(
                        target = snapshot,
                        dragonModel = engine.dragonModel,
                        surfaceWidth = viewW,
                        surfaceHeight = viewH,
                        dragonYawRad = dragonYawProvider?.invoke() ?: dragonYawRad,
                        stageCenterXRatio = stageCenterXRatio,
                        animTime = engine.animTime,
                        cosmeticAuraId = cosmeticAuraId,
                        graphicsSettings = graphicsSettings,
                        dynamicResolutionScale = dynamicResolutionScale
                    )
                } else {
                    RedDragonSnapshotUpdater.fillGameplaySnapshot(
                        target = snapshot,
                        engine = engine,
                        surfaceWidth = viewW,
                        surfaceHeight = viewH,
                        viewDistance = viewDistance,
                        graphicsSettings = graphicsSettings,
                        dynamicResolutionScale = dynamicResolutionScale
                    )
                }
            }
        },
        onRelease = { tv ->
            tv.release()
            if (textureViewRef === tv) textureViewRef = null
        },
        modifier = modifier
            .onSizeChanged { size ->
                viewW = size.width.coerceAtLeast(1)
                viewH = size.height.coerceAtLeast(1)
            }
            .testTag("red_dragon_3d_view")
    )
}

/**
 * Pure native OpenGL ES 3D Red Dragon preview view for embedded panels (e.g., Inventory right pane).
 */
@Composable
fun RedDragonNative3DEmbeddedView(
    dragonModel: RedDragonModel,
    dragonYawRad: Float,
    animTime: Float,
    cosmeticAppearanceId: String?,
    graphicsSettings: GraphicsSettingsState,
    modifier: Modifier = Modifier,
    frameTickState: LongState? = null,
    dragonYawProvider: (() -> Float)? = null,
    animTimeProvider: (() -> Float)? = null
) {
    var viewW by remember { mutableIntStateOf(1) }
    var viewH by remember { mutableIntStateOf(1) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var textureViewRef by remember { androidx.compose.runtime.mutableStateOf<RedDragonTextureView?>(null) }

    DisposableEffect(lifecycleOwner, textureViewRef) {
        val tv = textureViewRef
        if (tv == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> tv.setPaused(true)
                    Lifecycle.Event.ON_RESUME -> tv.setPaused(false)
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            textureViewRef?.release()
            textureViewRef = null
        }
    }

    AndroidView(
        factory = { ctx ->
            RedDragonTextureView(ctx).also { tv ->
                textureViewRef = tv
            }
        },
        update = { tv ->
            @Suppress("UNUSED_VARIABLE")
            val tickRead = frameTickState?.longValue ?: 0L
            tv.submitFrame { snapshot ->
                RedDragonSnapshotUpdater.fillInventorySnapshot(
                    target = snapshot,
                    dragonModel = dragonModel,
                    surfaceWidth = viewW,
                    surfaceHeight = viewH,
                    dragonYawRad = dragonYawProvider?.invoke() ?: dragonYawRad,
                    animTime = animTimeProvider?.invoke() ?: animTime,
                    cosmeticAuraId = cosmeticAppearanceId,
                    graphicsSettings = graphicsSettings
                )
            }
        },
        onRelease = { tv ->
            tv.release()
            if (textureViewRef === tv) textureViewRef = null
        },
        modifier = modifier
            .onSizeChanged { size ->
                viewW = size.width.coerceAtLeast(1)
                viewH = size.height.coerceAtLeast(1)
            }
            .testTag("red_dragon_inventory_3d_view")
    )
}
