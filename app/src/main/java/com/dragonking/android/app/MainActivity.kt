package com.dragonking.android.app

import android.content.ComponentCallbacks2
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.ui.GameScreen
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.theme.DragonKingTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.abs

private data class DisplayPerfHintState(
    val targetFps: TargetFps,
    val useHdrPipeline: Boolean,
    val supports90HzPlus: Boolean,
    val isPhysicalHdrDisplay: Boolean
)

class MainActivity : ComponentActivity() {
    private val gameViewModel by lazy { GameViewModel(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        setContent {
            DragonKingTheme {
                val gfxHintFlow = remember(gameViewModel) {
                    gameViewModel.settings
                        .map { it.graphics.targetFps to it.graphics.effectiveUseHdrPipeline }
                        .distinctUntilChanged()
                }
                val capsHintFlow = remember(gameViewModel) {
                    gameViewModel.deviceCapabilities
                        .map { it.supports90HzPlus to it.isPhysicalHdrDisplay }
                        .distinctUntilChanged()
                }
                val (targetFps, useHdrPipeline) = gfxHintFlow.collectAsState(
                    initial = gameViewModel.settings.value.graphics.let {
                        it.targetFps to it.effectiveUseHdrPipeline
                    }
                ).value
                val (supports90HzPlus, isPhysicalHdr) = capsHintFlow.collectAsState(
                    initial = gameViewModel.deviceCapabilities.value.let {
                        it.supports90HzPlus to it.isPhysicalHdrDisplay
                    }
                ).value
                val hintState = DisplayPerfHintState(
                    targetFps = targetFps,
                    useHdrPipeline = useHdrPipeline,
                    supports90HzPlus = supports90HzPlus,
                    isPhysicalHdrDisplay = isPhysicalHdr
                )
                LaunchedEffect(hintState) {
                    applyDisplayPerformanceHints(
                        targetFps = hintState.targetFps,
                        useHdrPipeline = hintState.useHdrPipeline
                    )
                }
                GameScreen(gameViewModel = gameViewModel)
            }
        }

        window.decorView.post {
            hideSystemBars()
        }
    }

    override fun onResume() {
        super.onResume()
        gameViewModel.onAppResume()
    }

    override fun onPause() {
        gameViewModel.onAppPause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        } else {
            gameViewModel.onWindowFocusLost()
        }
    }

    override fun onDestroy() {
        gameViewModel.release()
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        gameViewModel.trimGraphicsMemory(level)
    }

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        @Suppress("DEPRECATION")
        super.onLowMemory()
        @Suppress("DEPRECATION")
        gameViewModel.trimGraphicsMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
    }

    private fun applyDisplayPerformanceHints(
        targetFps: TargetFps,
        useHdrPipeline: Boolean
    ) {
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display ?: (getSystemService(DISPLAY_SERVICE) as? DisplayManager)?.getDisplay(Display.DEFAULT_DISPLAY)
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            if (activeDisplay != null) {
                val modes = activeDisplay.supportedModes
                val currentMode = activeDisplay.mode
                val sameSizeModes = modes.filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }.ifEmpty { modes.toList() }

                val desiredHz = when (targetFps) {
                    TargetFps.FPS_30 -> 60f
                    TargetFps.FPS_60 -> 60f
                    TargetFps.FPS_90 -> 90f
                }

                val bestMode = if (targetFps == TargetFps.FPS_90) {
                    sameSizeModes
                        .filter { it.refreshRate >= 85f }
                        .minByOrNull { abs(it.refreshRate - 90f) }
                        ?: sameSizeModes.minByOrNull { abs(it.refreshRate - 60f) }
                } else {
                    sameSizeModes.minByOrNull { abs(it.refreshRate - desiredHz) }
                }

                val attrs = window.attributes
                var changed = false
                if (bestMode != null && attrs.preferredDisplayModeId != bestMode.modeId) {
                    attrs.preferredDisplayModeId = bestMode.modeId
                    changed = true
                }
                val hintRate = if (targetFps == TargetFps.FPS_90 && sameSizeModes.any { it.refreshRate >= 85f }) {
                    bestMode?.refreshRate ?: 90f
                } else if (targetFps == TargetFps.FPS_30) {
                    // Keep display compositor at 60Hz while app paces 30 FPS to avoid 30Hz panel judder
                    bestMode?.refreshRate ?: 60f
                } else {
                    bestMode?.refreshRate ?: 60f
                }
                if (attrs.preferredRefreshRate != hintRate) {
                    attrs.preferredRefreshRate = hintRate
                    changed = true
                }
                if (changed) {
                    window.attributes = attrs
                    gameViewModel.refreshDisplayCapabilities()
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val panelSupportsHdr = resources.configuration.isScreenHdr
                val desiredColorMode = if (useHdrPipeline && panelSupportsHdr) {
                    ActivityInfo.COLOR_MODE_HDR
                } else {
                    ActivityInfo.COLOR_MODE_DEFAULT
                }
                if (window.colorMode != desiredColorMode) {
                    window.colorMode = desiredColorMode
                }
            }
        }
    }

    private fun hideSystemBars() {
        runCatching {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

