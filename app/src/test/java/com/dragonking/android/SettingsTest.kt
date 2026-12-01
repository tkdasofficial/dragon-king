package com.dragonking.android

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dragonking.android.core.GameConstants
import com.dragonking.android.core.GameEngine
import com.dragonking.android.core.InputState
import com.dragonking.android.core.TileType
import com.dragonking.android.graphics.CompatibilityMatrixTier
import com.dragonking.android.graphics.CompatibilityStatus
import com.dragonking.android.graphics.DeviceCapabilityDetector
import com.dragonking.android.graphics.DeviceTier
import com.dragonking.android.graphics.FramePerformanceMonitor
import com.dragonking.android.graphics.GraphicsBenchmarkResult
import com.dragonking.android.graphics.GraphicsBenchmarkRunner
import com.dragonking.android.graphics.GraphicsCompatibilityMatrix
import com.dragonking.android.graphics.PixelRenderer
import com.dragonking.android.graphics.RenderResolutionPlanner
import com.dragonking.android.graphics.ThermalState
import com.dragonking.android.settings.AdvancedGraphicsSettings
import com.dragonking.android.settings.AmbientOcclusionLevel
import com.dragonking.android.settings.AnisotropicFilteringLevel
import com.dragonking.android.settings.AntiAliasingMode
import com.dragonking.android.settings.BloomLevel
import com.dragonking.android.settings.ColorGradingLevel
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.CustomHudLayout
import com.dragonking.android.settings.EffectQualityTier
import com.dragonking.android.settings.EnvironmentalEffectsSettings
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.HudElementId
import com.dragonking.android.settings.HudElementTransform
import com.dragonking.android.settings.JoystickMode
import com.dragonking.android.settings.JumpInputMode
import com.dragonking.android.settings.LightingTier
import com.dragonking.android.settings.NotificationTypeId
import com.dragonking.android.settings.ParticleTier
import com.dragonking.android.settings.PostProcessingSettings
import com.dragonking.android.settings.ReflectionQuality
import com.dragonking.android.settings.RenderViewDistance
import com.dragonking.android.settings.SettingsCategory
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.settings.ShadowTier
import com.dragonking.android.settings.SoundChannelId
import com.dragonking.android.settings.SoundChannelState
import com.dragonking.android.settings.SoundSettingsState
import com.dragonking.android.settings.TargetFps
import com.dragonking.android.settings.TextureQualityTier
import com.dragonking.android.settings.VibrationEventId
import com.dragonking.android.settings.ViewDistance
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.world.LevelRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SettingsTest {

    @Test
    fun `settings categories follow exact order and default to controls`() {
        val vm = GameViewModel()
        assertEquals(
            listOf(
                SettingsCategory.CONTROLS,
                SettingsCategory.GRAPHICS,
                SettingsCategory.SOUND,
                SettingsCategory.VIBRATION,
                SettingsCategory.NOTIFICATIONS
            ),
            SettingsCategory.entries
        )
        assertEquals(SettingsCategory.CONTROLS, vm.activeSettingsCategory.value)
        assertFalse(vm.settingsOpen.value)

        vm.openSettings()
        assertTrue(vm.settingsOpen.value)
        assertEquals(SettingsCategory.CONTROLS, vm.activeSettingsCategory.value)

        vm.selectSettingsCategory(SettingsCategory.GRAPHICS)
        assertEquals(SettingsCategory.GRAPHICS, vm.activeSettingsCategory.value)
        vm.closeSettings()
        assertFalse(vm.settingsOpen.value)
    }

    @Test
    fun `controls settings, custom hud clamping, and reset controls work end to end`() {
        val vm = GameViewModel()

        vm.setControlMode(ControlMode.JOYSTICK)
        vm.setJoystickMode(JoystickMode.DYNAMIC)
        vm.setJumpInputMode(JumpInputMode.HOLD)
        vm.setViewDistance(ViewDistance.FAR)

        val customLayout = CustomHudLayout().updated(
            HudElementId.JUMP,
            HudElementTransform(offsetXFraction = -0.9f, offsetYFraction = 0.8f, scale = 2.5f, alpha = 0.05f)
        )
        vm.updateHudLayout(customLayout)

        val edited = vm.settings.value.controls
        assertEquals(ControlMode.JOYSTICK, edited.controlMode)
        assertEquals(JoystickMode.DYNAMIC, edited.joystickMode)
        assertEquals(JumpInputMode.HOLD, edited.jumpInputMode)
        assertEquals(ViewDistance.FAR, edited.viewDistance)
        assertEquals(ViewDistance.FAR, vm.renderer.viewDistance)

        val clampedJump = edited.hudLayout.jumpButton
        assertEquals(-0.45f, clampedJump.offsetXFraction, 0.0001f)
        assertEquals(0.25f, clampedJump.offsetYFraction, 0.0001f)
        assertEquals(1.45f, clampedJump.scale, 0.0001f)
        assertEquals(0.25f, clampedJump.alpha, 0.0001f)

        vm.resetControls()
        val reset = vm.settings.value.controls
        assertEquals(ControlMode.BUTTONS, reset.controlMode)
        assertEquals(JoystickMode.FIXED, reset.joystickMode)
        assertEquals(JumpInputMode.TAP, reset.jumpInputMode)
        assertEquals(ViewDistance.NORMAL, reset.viewDistance)
        assertEquals(CustomHudLayout(), reset.hudLayout)
        assertEquals(ViewDistance.NORMAL, vm.renderer.viewDistance)
    }

    @Test
    fun `graphics settings expose 7 exact presets, default to STANDARD at 60 FPS, and update renderer live`() {
        assertEquals(
            listOf(
                GraphicsQuality.SMOOTH,
                GraphicsQuality.STANDARD,
                GraphicsQuality.HD,
                GraphicsQuality.FULL_HD,
                GraphicsQuality.HDR,
                GraphicsQuality.ULTRA_HDR,
                GraphicsQuality.EXTREME
            ),
            GraphicsQuality.entries
        )

        val vm = GameViewModel()
        assertEquals(GraphicsQuality.STANDARD, vm.settings.value.graphics.quality)
        assertEquals(GraphicsQuality.STANDARD, vm.renderer.graphicsQuality)
        assertEquals(TargetFps.FPS_60, vm.settings.value.graphics.targetFps)
        assertTrue(vm.settings.value.graphics.shadowsEnabled)

        // Switching to SMOOTH disables default shadows and switches renderer quality live
        vm.setGraphicsQuality(GraphicsQuality.SMOOTH)
        assertEquals(GraphicsQuality.SMOOTH, vm.settings.value.graphics.quality)
        assertEquals(GraphicsQuality.SMOOTH, vm.renderer.graphicsQuality)
        assertFalse(vm.settings.value.graphics.shadowsEnabled)
        assertFalse(vm.renderer.shadowsEnabled)

        // Switching to HDR enables HDR pipeline & ultra textures
        vm.setGraphicsQuality(GraphicsQuality.HDR)
        assertEquals(GraphicsQuality.HDR, vm.settings.value.graphics.quality)
        assertTrue(vm.settings.value.graphics.effectiveUseHdrPipeline)
        assertTrue(vm.settings.value.graphics.shadowsEnabled)

        vm.setGraphicsQuality(GraphicsQuality.EXTREME)
        vm.setTargetFps(TargetFps.FPS_90)
        vm.setShadowsEnabled(false)
        assertEquals(GraphicsQuality.EXTREME, vm.settings.value.graphics.quality)
        assertEquals(GraphicsQuality.EXTREME, vm.renderer.graphicsQuality)
        assertEquals(TargetFps.FPS_90, vm.settings.value.graphics.targetFps)
        assertFalse(vm.settings.value.graphics.shadowsEnabled)
        assertFalse(vm.renderer.shadowsEnabled)
    }

    @Test
    fun `graphics quality profiles match reference resolutions and advanced tier defaults`() {
        val smooth = GraphicsQuality.SMOOTH.profile
        assertEquals(960, smooth.referenceWidth)
        assertEquals(540, smooth.referenceHeight)
        assertEquals(TextureQualityTier.LOW, smooth.textureQuality)
        assertEquals(LightingTier.LOW, smooth.lightingQuality)
        assertEquals(ShadowTier.NONE, smooth.shadowQuality)
        assertEquals(ParticleTier.LOW, smooth.particleQuality)
        assertFalse(smooth.useHdrPipeline)
        assertFalse(smooth.shadowsDefaultEnabled)
        assertTrue(smooth.useLowResTerrainTextures)

        val standard = GraphicsQuality.STANDARD.profile
        assertEquals(1280, standard.referenceWidth)
        assertEquals(720, standard.referenceHeight)
        assertEquals(TextureQualityTier.MEDIUM, standard.textureQuality)
        assertEquals(LightingTier.MEDIUM, standard.lightingQuality)
        assertEquals(ShadowTier.LOW, standard.shadowQuality)
        assertEquals(ParticleTier.MEDIUM, standard.particleQuality)
        assertFalse(standard.useHdrPipeline)
        assertTrue(standard.shadowsDefaultEnabled)
        assertFalse(standard.useLowResTerrainTextures)

        val hd = GraphicsQuality.HD.profile
        assertEquals(1600, hd.referenceWidth)
        assertEquals(900, hd.referenceHeight)
        assertEquals(TextureQualityTier.HIGH, hd.textureQuality)
        assertEquals(LightingTier.HIGH, hd.lightingQuality)
        assertEquals(ShadowTier.MEDIUM, hd.shadowQuality)
        assertEquals(ParticleTier.HIGH, hd.particleQuality)
        assertFalse(hd.useHdrPipeline)
        assertTrue(hd.shadowsDefaultEnabled)

        val fullHd = GraphicsQuality.FULL_HD.profile
        assertEquals(1920, fullHd.referenceWidth)
        assertEquals(1080, fullHd.referenceHeight)
        assertEquals(TextureQualityTier.HIGH, fullHd.textureQuality)
        assertEquals(LightingTier.HIGH, fullHd.lightingQuality)
        assertEquals(ShadowTier.HIGH, fullHd.shadowQuality)
        assertEquals(ParticleTier.HIGH, fullHd.particleQuality)
        assertEquals(AntiAliasingMode.MSAA, fullHd.defaultAdvanced.antiAliasing)
        assertEquals(AnisotropicFilteringLevel.X8, fullHd.defaultAdvanced.anisotropicFiltering)
        assertFalse(fullHd.useHdrPipeline)
        assertTrue(fullHd.shadowsDefaultEnabled)

        val hdr = GraphicsQuality.HDR.profile
        assertEquals(1920, hdr.referenceWidth)
        assertEquals(1080, hdr.referenceHeight)
        assertEquals(TextureQualityTier.ULTRA, hdr.textureQuality)
        assertEquals(LightingTier.ULTRA, hdr.lightingQuality)
        assertEquals(ShadowTier.HIGH, hdr.shadowQuality)
        assertEquals(ParticleTier.ULTRA, hdr.particleQuality)
        assertTrue(hdr.useHdrPipeline)

        val ultraHdr = GraphicsQuality.ULTRA_HDR.profile
        assertEquals(2560, ultraHdr.referenceWidth)
        assertEquals(1440, ultraHdr.referenceHeight)
        assertEquals(ShadowTier.ULTRA, ultraHdr.shadowQuality)
        assertEquals(AntiAliasingMode.TAA, ultraHdr.defaultAdvanced.antiAliasing)
        assertEquals(AnisotropicFilteringLevel.X16, ultraHdr.defaultAdvanced.anisotropicFiltering)
        assertTrue(ultraHdr.useHdrPipeline)

        val extreme = GraphicsQuality.EXTREME.profile
        assertEquals(3840, extreme.referenceWidth)
        assertEquals(2160, extreme.referenceHeight)
        assertEquals(ShadowTier.ULTRA, extreme.shadowQuality)
        assertTrue(extreme.useHdrPipeline)
    }

    @Test
    fun `graphics settings persist across restart, default to STANDARD when cleared, and never alter progression`() = runBlocking {
        // 1. Fresh/cleared preferences always default to STANDARD (1280x720)
        val fresh = SettingsRepository.decode(emptyPreferences())
        assertEquals(GraphicsQuality.STANDARD, fresh.graphics.quality)
        assertTrue(fresh.graphics.shadowsEnabled)

        // Unknown/corrupted values safely fall back to STANDARD
        val corruptedPrefs = mutablePreferencesOf(stringPreferencesKey("gfx_quality") to "CORRUPTED_TIER")
        assertEquals(GraphicsQuality.STANDARD, SettingsRepository.decode(corruptedPrefs).graphics.quality)
        assertNull(GraphicsQuality.fromStored("UNKNOWN"))

        // Legacy string migration compatibility
        assertEquals(GraphicsQuality.SMOOTH, GraphicsQuality.fromStored("LOW"))
        assertEquals(GraphicsQuality.STANDARD, GraphicsQuality.fromStored("MEDIUM"))
        assertEquals(GraphicsQuality.FULL_HD, GraphicsQuality.fromStored("HIGH"))

        // 2. Round-trip persistence for every GraphicsQuality mode
        for (quality in GraphicsQuality.entries) {
            val prefs = mutablePreferencesOf()
            val toSave = GameSettings(
                graphics = fresh.graphics.withPreset(quality)
            )
            SettingsRepository.encode(prefs, toSave)
            val restored = SettingsRepository.decode(prefs)
            assertEquals(quality, restored.graphics.quality)
            assertEquals(quality.profile.shadowsDefaultEnabled, restored.graphics.shadowsEnabled)
        }

        // 3. In-memory repository save -> loadInitial simulates restart cleanly
        val repo = SettingsRepository(context = null)
        assertEquals(GraphicsQuality.STANDARD, repo.loadInitial().graphics.quality)

        // 4. Changing graphics settings never modifies player account, coins, gems, or unlocked levels
        val vm = GameViewModel(settingsRepository = repo)
        vm.selectContinueAsGuest()
        vm.updateGuestUsernameInput("DragonTester")
        vm.updateGuestAgeInput("21")
        assertTrue(vm.submitGuestAccountCreation())
        assertTrue(vm.claimDailyLoginReward())
        assertTrue(vm.claimMailReward("mail_welcome_starter"))

        val accountBefore = vm.guestAccount.value
        val progressionBefore = vm.progressionState.value
        val profileBefore = vm.profileStats.value
        val levelsBefore = vm.unlockedLevelIds.value

        for (quality in GraphicsQuality.entries) {
            vm.setGraphicsQuality(quality)
        }
        assertEquals(accountBefore, vm.guestAccount.value)
        assertEquals(progressionBefore, vm.progressionState.value)
        assertEquals(profileBefore, vm.profileStats.value)
        assertEquals(levelsBefore, vm.unlockedLevelIds.value)
    }

    @Test
    fun `render resolution planner adapts across aspect ratios with zero distortion and graceful fallback`() {
        // Standard 16:9 screens produce exact preset reference dimensions with no letterboxing
        for (quality in GraphicsQuality.entries) {
            val spec = RenderResolutionPlanner.plan(quality, screenWidth = 1920, screenHeight = 1080)
            assertEquals(quality.referenceWidth, spec.internalWidth)
            assertEquals(quality.referenceHeight, spec.internalHeight)
            assertFalse(spec.isLetterboxed)
            assertFalse(spec.isFallbackActive)
            assertEquals(quality, spec.effectiveQuality)
        }

        // Wide 20:9 phone preserves internal height and expands width cleanly without stretching or cropping
        val wideSpec = RenderResolutionPlanner.plan(GraphicsQuality.STANDARD, screenWidth = 2400, screenHeight = 1080)
        assertEquals(720, wideSpec.internalHeight)
        assertEquals(1600, wideSpec.internalWidth)
        assertFalse(wideSpec.isLetterboxed)
        val wideInternalAspect = wideSpec.internalWidth.toFloat() / wideSpec.internalHeight.toFloat()
        val wideViewportAspect = wideSpec.viewportDrawWidth / wideSpec.viewportDrawHeight
        assertEquals(wideInternalAspect, wideViewportAspect, 0.005f)

        // 4:3 tablet preserves internal width and expands height cleanly without stretching
        val tabletSpec = RenderResolutionPlanner.plan(GraphicsQuality.HD, screenWidth = 2048, screenHeight = 1536)
        assertEquals(1600, tabletSpec.internalWidth)
        assertEquals(1200, tabletSpec.internalHeight)
        assertFalse(tabletSpec.isLetterboxed)

        // Portrait (9:16) and extreme super-ultrawide (32:9) letterbox/pillarbox without distortion
        val portraitSpec = RenderResolutionPlanner.plan(GraphicsQuality.STANDARD, screenWidth = 1080, screenHeight = 1920)
        assertTrue(portraitSpec.isLetterboxed)
        assertTrue(portraitSpec.viewportTop > 0f)
        assertEquals(
            portraitSpec.internalWidth.toFloat() / portraitSpec.internalHeight.toFloat(),
            portraitSpec.viewportDrawWidth / portraitSpec.viewportDrawHeight,
            0.005f
        )

        val superWideSpec = RenderResolutionPlanner.plan(GraphicsQuality.STANDARD, screenWidth = 3840, screenHeight = 1080)
        assertTrue(superWideSpec.isLetterboxed)
        assertTrue(superWideSpec.viewportLeft > 0f)
        assertEquals(
            superWideSpec.internalWidth.toFloat() / superWideSpec.internalHeight.toFloat(),
            superWideSpec.viewportDrawWidth / superWideSpec.viewportDrawHeight,
            0.005f
        )

        // Constrained device bitmap dimension & low heap fall back smoothly from FULL_HD
        val dimFallback = RenderResolutionPlanner.plan(
            requestedQuality = GraphicsQuality.FULL_HD,
            screenWidth = 1920,
            screenHeight = 1080,
            maxSupportedDimension = 1600
        )
        assertTrue(dimFallback.isFallbackActive)
        assertEquals(GraphicsQuality.HD, dimFallback.effectiveQuality)

        val lowHeapPixels = RenderResolutionPlanner.maxBufferPixelsForHeap(64L * 1024L * 1024L)
        assertTrue(lowHeapPixels <= 1_050_000)
        val memFallback = RenderResolutionPlanner.plan(
            requestedQuality = GraphicsQuality.FULL_HD,
            screenWidth = 1920,
            screenHeight = 1080,
            maxBufferPixels = lowHeapPixels
        )
        assertTrue(memFallback.isFallbackActive)
        assertTrue(
            memFallback.effectiveQuality == GraphicsQuality.STANDARD ||
                memFallback.effectiveQuality == GraphicsQuality.SMOOTH
        )
        assertTrue(abs(memFallback.internalWidth.toLong() * memFallback.internalHeight.toLong()) <= lowHeapPixels)
    }

    @Test
    fun `gameplay physics, combat, AI, and rendering buffer remain invariant across all graphics tiers`() {
        val renderer = PixelRenderer()
        renderer.updateVirtualWidth(1280, 720, allocateBitmap = false)

        val levels = listOf(LevelRegistry.LEVEL_1, LevelRegistry.LEVEL_2)
        for (level in levels) {
            val baselineEngine = GameEngine(level)
            for (step in 0 until 90) {
                val input = InputState(
                    moveRight = true,
                    jumpJustPressed = (step == 10 || step == 40),
                    jumpHeld = (step in 10..20 || step in 40..50),
                    fireHeld = (step in 25..35)
                )
                baselineEngine.stepFrame(GameConstants.FIXED_DT, input, renderer.virtualWidth, renderer.virtualHeight)
            }

            for (quality in GraphicsQuality.entries) {
                renderer.graphicsQuality = quality
                renderer.shadowsEnabled = quality.profile.shadowsDefaultEnabled
                val testEngine = GameEngine(level)
                for (step in 0 until 90) {
                    val input = InputState(
                        moveRight = true,
                        jumpJustPressed = (step == 10 || step == 40),
                        jumpHeld = (step in 10..20 || step in 40..50),
                        fireHeld = (step in 25..35)
                    )
                    testEngine.stepFrame(GameConstants.FIXED_DT, input, renderer.virtualWidth, renderer.virtualHeight)
                }

                assertEquals(baselineEngine.dragonX, testEngine.dragonX, 0.0001f)
                assertEquals(baselineEngine.dragonY, testEngine.dragonY, 0.0001f)
                assertEquals(baselineEngine.dragonVx, testEngine.dragonVx, 0.0001f)
                assertEquals(baselineEngine.dragonVy, testEngine.dragonVy, 0.0001f)
                assertEquals(baselineEngine.gemsCollected, testEngine.gemsCollected)
                assertEquals(baselineEngine.hp, testEngine.hp)
                assertEquals(baselineEngine.enemies.map { it.x to it.hp }, testEngine.enemies.map { it.x to it.hp })

                // Verify live software buffer rendering completes cleanly under each quality mode
                val pixels = renderer.renderToBuffer(
                    engine = testEngine,
                    targetWidth = 1280,
                    targetHeight = 720,
                    allocateBitmap = false
                )
                assertEquals(renderer.virtualWidth * renderer.virtualHeight, pixels.size)
            }
        }
    }

    @Test
    fun `sound settings compute effective gain and sync master toggle with viewmodel`() {
        val sound = SoundSettingsState(
            masterEnabled = true,
            masterVolume = 50,
            jumpSounds = SoundChannelState(enabled = true, volume = 80),
            uiSounds = SoundChannelState(enabled = false, volume = 100)
        )
        assertEquals(0.40f, sound.effectiveGain(SoundChannelId.JUMP_SOUNDS), 0.0001f)
        assertEquals(0f, sound.effectiveGain(SoundChannelId.UI_SOUNDS), 0.0001f)

        val muted = sound.copy(masterEnabled = false)
        assertEquals(0f, muted.effectiveGain(SoundChannelId.JUMP_SOUNDS), 0.0001f)

        val vm = GameViewModel()
        assertEquals(9, SoundChannelId.entries.size)
        vm.setMasterVolume(60)
        vm.setSoundChannelVolume(SoundChannelId.BACKGROUND_MUSIC, 50)
        vm.setSoundChannelEnabled(SoundChannelId.ENVIRONMENT_SOUNDS, false)
        assertEquals(0.30f, vm.settings.value.sound.effectiveGain(SoundChannelId.BACKGROUND_MUSIC), 0.0001f)
        assertEquals(0f, vm.settings.value.sound.effectiveGain(SoundChannelId.ENVIRONMENT_SOUNDS), 0.0001f)

        vm.toggleSound()
        assertFalse(vm.soundEnabled.value)
        assertFalse(vm.settings.value.sound.masterEnabled)
        vm.toggleSound()
        assertTrue(vm.soundEnabled.value)
        assertTrue(vm.settings.value.sound.masterEnabled)
    }

    @Test
    fun `vibration and notification toggles update cleanly across all items`() {
        val vm = GameViewModel()
        assertEquals(9, VibrationEventId.entries.size)
        assertEquals(5, NotificationTypeId.entries.size)

        vm.setVibrationIntensity(45)
        assertEquals(45, vm.settings.value.vibration.intensity)

        VibrationEventId.entries.forEach { ev ->
            vm.setVibrationEventEnabled(ev, false)
            assertFalse(vm.settings.value.vibration.isEventEnabled(ev))
            vm.setVibrationEventEnabled(ev, true)
            assertTrue(vm.settings.value.vibration.isEventEnabled(ev))
        }

        vm.setMasterVibrationEnabled(false)
        assertFalse(vm.settings.value.vibration.isEventEnabled(VibrationEventId.GAME_START))

        NotificationTypeId.entries.forEach { type ->
            vm.setNotificationTypeEnabled(type, false)
            assertFalse(vm.settings.value.notifications.rawToggle(type))
            vm.setNotificationTypeEnabled(type, true)
            assertTrue(vm.settings.value.notifications.rawToggle(type))
        }
        vm.setMasterNotificationsEnabled(false)
        assertFalse(vm.settings.value.notifications.masterEnabled)
    }

    @Test
    fun `hold to jump mode triggers mid-air double jump while holding button`() {
        val engine = GameEngine()
        for (r in 0..9) {
            for (c in 0..10) engine.grid[r][c] = TileType.EMPTY
        }
        repeat(5) { engine.stepFrame(GameConstants.FIXED_DT, InputState(), 340) }
        assertTrue(engine.onGround)

        // Holding jump without a second press triggers initial jump and then double jump at descent
        repeat(45) {
            engine.stepFrame(
                rawDeltaSeconds = GameConstants.FIXED_DT,
                input = InputState(jumpHeld = true, jumpJustPressed = (it == 0)),
                virtualWidth = 340,
                virtualHeight = 192,
                holdToJump = true
            )
        }
        assertEquals(0, engine.jumpsRemaining)
        assertTrue("Double jump wing boost should fire under Hold mode", engine.doubleJumpWingBoostTimer > 0f)
    }

    @Test
    fun `view distance adjusts vertical camera framing cleanly`() {
        val engineClose = GameEngine()
        repeat(10) {
            engineClose.stepFrame(
                GameConstants.FIXED_DT,
                InputState(),
                virtualWidth = 280,
                virtualHeight = ViewDistance.CLOSE.virtualHeight
            )
        }
        assertTrue("Close view should pan cameraY > 0 around ground dragon", engineClose.cameraY > 0f)

        val engineNormal = GameEngine()
        repeat(10) {
            engineNormal.stepFrame(
                GameConstants.FIXED_DT,
                InputState(),
                virtualWidth = 340,
                virtualHeight = ViewDistance.NORMAL.virtualHeight
            )
        }
        assertEquals(0f, engineNormal.cameraY, 0.001f)
    }

    @Test
    fun `advanced graphics A-K settings and performance toggles round-trip through DataStore`() = runBlocking {
        val customAdv = AdvancedGraphicsSettings(
            textureQuality = TextureQualityTier.ULTRA,
            shadowQuality = ShadowTier.HIGH,
            antiAliasing = AntiAliasingMode.TAA,
            anisotropicFiltering = AnisotropicFilteringLevel.X16,
            ambientOcclusion = AmbientOcclusionLevel.HIGH,
            lightingQuality = LightingTier.ULTRA,
            particleQuality = ParticleTier.HIGH,
            viewDistance = RenderViewDistance.ULTRA,
            reflectionQuality = ReflectionQuality.HIGH,
            postProcessing = PostProcessingSettings(
                bloom = BloomLevel.HIGH,
                motionBlur = true,
                depthOfField = true,
                colorGrading = ColorGradingLevel.HIGH
            ),
            environmentalEffects = EnvironmentalEffectsSettings(
                fogQuality = EffectQualityTier.HIGH,
                atmosphericEffects = EffectQualityTier.HIGH,
                weatherEffects = EffectQualityTier.LOW,
                environmentalParticles = EffectQualityTier.HIGH
            )
        )
        val original = GameSettings(
            graphics = GraphicsSettingsState(
                quality = GraphicsQuality.ULTRA_HDR,
                targetFps = TargetFps.FPS_90,
                shadowsEnabled = true,
                advanced = customAdv,
                dynamicResolutionEnabled = false,
                autoFpsFallbackEnabled = false,
                showPerformanceOverlay = true
            )
        )
        val prefs = mutablePreferencesOf()
        SettingsRepository.encode(prefs, original)
        val restored = SettingsRepository.decode(prefs)

        assertEquals(GraphicsQuality.ULTRA_HDR, restored.graphics.quality)
        assertEquals(TargetFps.FPS_90, restored.graphics.targetFps)
        assertEquals(customAdv, restored.graphics.advanced)
        assertFalse(restored.graphics.dynamicResolutionEnabled)
        assertFalse(restored.graphics.autoFpsFallbackEnabled)
        assertTrue(restored.graphics.showPerformanceOverlay)
    }

    @Test
    fun `device capability classifier and controlled benchmark classify tiers accurately`() {
        val lowEnd = DeviceCapabilityDetector.classify(
            gpuRenderer = "Adreno 506",
            gpuVendor = "Qualcomm",
            glVersion = "OpenGL ES 3.2",
            maxTextureSize = 2048,
            supportsRgbaF16 = false,
            cpuCores = 4,
            is64Bit = true,
            totalRamMb = 2048L,
            availableRamMb = 900L,
            lowRamDevice = true,
            maxHeapMb = 128L,
            androidApiLevel = 30,
            currentRefreshRateHz = 60f,
            maxRefreshRateHz = 60f,
            isPhysicalHdrDisplay = false,
            thermalStatus = ThermalState.NOMINAL
        )
        assertEquals(DeviceTier.LOW_END, lowEnd.deviceTier)
        assertEquals(GraphicsQuality.SMOOTH, lowEnd.recommendedPreset)
        assertEquals(TargetFps.FPS_30, lowEnd.recommendedFps)

        val flagshipNoBench = DeviceCapabilityDetector.classify(
            gpuRenderer = "Adreno (TM) 750",
            gpuVendor = "Qualcomm",
            glVersion = "OpenGL ES 3.2",
            maxTextureSize = 16384,
            supportsRgbaF16 = true,
            cpuCores = 8,
            is64Bit = true,
            totalRamMb = 12288L,
            availableRamMb = 7200L,
            lowRamDevice = false,
            maxHeapMb = 512L,
            androidApiLevel = 35,
            currentRefreshRateHz = 120f,
            maxRefreshRateHz = 120f,
            isPhysicalHdrDisplay = true,
            thermalStatus = ThermalState.NOMINAL
        )
        assertEquals(DeviceTier.FLAGSHIP, flagshipNoBench.deviceTier)
        assertEquals(GraphicsQuality.ULTRA_HDR, flagshipNoBench.recommendedPreset)
        assertTrue(flagshipNoBench.supports90HzPlus)

        // Controlled micro-benchmark completes and emits valid metrics
        var lastProgress = 0f
        val bench = GraphicsBenchmarkRunner.runControlledBenchmark(flagshipNoBench) { p ->
            lastProgress = p
        }
        assertEquals(1f, lastProgress, 0.01f)
        assertTrue(bench.avgFrameMs > 0f)
        assertTrue(bench.p95FrameMs >= bench.avgFrameMs)
        assertTrue(bench.score in 20..100)
    }

    @Test
    fun `7x3 compatibility matrix detects refresh rate caps, flagship benchmark gates, thermal warnings, and SDR HDR notices`() {
        val mid60Hz = DeviceCapabilityDetector.classify(
            gpuRenderer = "Mali-G57",
            gpuVendor = "ARM",
            glVersion = "OpenGL ES 3.2",
            maxTextureSize = 4096,
            supportsRgbaF16 = true,
            cpuCores = 8,
            is64Bit = true,
            totalRamMb = 4096L,
            availableRamMb = 2048L,
            lowRamDevice = false,
            maxHeapMb = 256L,
            androidApiLevel = 33,
            currentRefreshRateHz = 60f,
            maxRefreshRateHz = 60f,
            isPhysicalHdrDisplay = false,
            thermalStatus = ThermalState.NOMINAL
        )

        // Matrix tier mapping check
        assertEquals(CompatibilityMatrixTier.SUPPORTED, GraphicsCompatibilityMatrix.matrixEntry(GraphicsQuality.STANDARD, TargetFps.FPS_60))
        assertEquals(CompatibilityMatrixTier.HIGH_END_DEVICES, GraphicsCompatibilityMatrix.matrixEntry(GraphicsQuality.HDR, TargetFps.FPS_90))
        assertEquals(CompatibilityMatrixTier.FLAGSHIP_ONLY, GraphicsCompatibilityMatrix.matrixEntry(GraphicsQuality.ULTRA_HDR, TargetFps.FPS_90))
        assertEquals(CompatibilityMatrixTier.FLAGSHIP_BENCHMARK_REQUIRED, GraphicsCompatibilityMatrix.matrixEntry(GraphicsQuality.EXTREME, TargetFps.FPS_90))

        // 1. 90 FPS on 60Hz display triggers honest refresh-rate cap warning
        val fps90On60Hz = GraphicsCompatibilityMatrix.evaluate(
            GraphicsSettingsState(quality = GraphicsQuality.STANDARD, targetFps = TargetFps.FPS_90),
            mid60Hz
        )
        assertEquals(CompatibilityStatus.WARNING_REFRESH_RATE_LIMITED, fps90On60Hz.status)
        assertTrue(fps90On60Hz.requiresConfirmationWarning)
        assertEquals(TargetFps.FPS_60, fps90On60Hz.recommendedFps)

        // 2. HDR on SDR panel honestly reports software HDR tone-mapping without falsely claiming HDR10 hardware
        val hdrOnSdr = GraphicsCompatibilityMatrix.evaluate(
            GraphicsSettingsState().withPreset(GraphicsQuality.HDR).copy(targetFps = TargetFps.FPS_60),
            mid60Hz
        )
        assertEquals(CompatibilityStatus.SUPPORTED, hdrOnSdr.status)
        assertTrue(hdrOnSdr.headline.contains("Tone-Mapping", ignoreCase = true))

        // 3. Extreme + 90 FPS requires passing benchmark even on Flagship 120Hz hardware
        val flagship120 = DeviceCapabilityDetector.classify(
            gpuRenderer = "Adreno (TM) 750",
            gpuVendor = "Qualcomm",
            glVersion = "OpenGL ES 3.2",
            maxTextureSize = 16384,
            supportsRgbaF16 = true,
            cpuCores = 8,
            is64Bit = true,
            totalRamMb = 12288L,
            availableRamMb = 7200L,
            lowRamDevice = false,
            maxHeapMb = 512L,
            androidApiLevel = 35,
            currentRefreshRateHz = 120f,
            maxRefreshRateHz = 120f,
            isPhysicalHdrDisplay = true,
            thermalStatus = ThermalState.NOMINAL
        )
        val extremeUnbenchmarked = GraphicsCompatibilityMatrix.evaluate(
            GraphicsSettingsState().withPreset(GraphicsQuality.EXTREME).copy(targetFps = TargetFps.FPS_90),
            flagship120
        )
        assertEquals(CompatibilityStatus.FLAGSHIP_BENCHMARK_REQUIRED, extremeUnbenchmarked.status)
        assertTrue(extremeUnbenchmarked.requiresConfirmationWarning)

        val passingBench = GraphicsBenchmarkResult(
            avgFrameMs = 7.5f,
            p95FrameMs = 9.4f,
            estimatedSustainableFps = 96,
            passed60Fps = true,
            passed90Fps = true,
            score = 96
        )
        val extremeBenchmarked = GraphicsCompatibilityMatrix.evaluate(
            GraphicsSettingsState().withPreset(GraphicsQuality.EXTREME).copy(targetFps = TargetFps.FPS_90),
            flagship120.copy(benchmarkResult = passingBench)
        )
        assertEquals(CompatibilityStatus.SUPPORTED, extremeBenchmarked.status)
        assertFalse(extremeBenchmarked.requiresConfirmationWarning)

        // 4. Severe thermal throttling triggers warning
        val thermalWarn = GraphicsCompatibilityMatrix.evaluate(
            GraphicsSettingsState().withPreset(GraphicsQuality.HD).copy(targetFps = TargetFps.FPS_60),
            flagship120.copy(thermalStatus = ThermalState.SEVERE)
        )
        assertEquals(CompatibilityStatus.WARNING_THERMAL_OR_MEMORY, thermalWarn.status)
        assertTrue(thermalWarn.requiresConfirmationWarning)
    }

    @Test
    fun `dynamic resolution scaling and auto FPS fallback respond to sustained slow frames`() {
        val monitor = FramePerformanceMonitor()
        monitor.reset(1920, 1080)
        assertEquals(1.0f, monitor.dynamicScaleFactor, 0.0001f)

        val spec = RenderResolutionPlanner.plan(GraphicsQuality.FULL_HD, 1920, 1080)
        // Simulate 40 slow frames at 28ms when targeting 60 FPS (16.6ms)
        var fallback: TargetFps? = null
        repeat(40) {
            val res = monitor.recordFrame(
                frameDurationNs = 28_000_000L,
                targetFps = TargetFps.FPS_60,
                dynamicResolutionEnabled = true,
                autoFpsFallbackEnabled = true,
                renderSpec = spec
            )
            if (res != null) fallback = res
        }
        assertTrue(monitor.dynamicScaleFactor < 1.0f)
        assertTrue(monitor.latestTelemetry.isDynamicScalingActive)

        // Push down until minimum dynamic scale (0.60f) and verify Auto FPS Fallback triggers cleanly
        repeat(320) {
            val res = monitor.recordFrame(
                frameDurationNs = 28_000_000L,
                targetFps = TargetFps.FPS_60,
                dynamicResolutionEnabled = true,
                autoFpsFallbackEnabled = true,
                renderSpec = spec
            )
            if (res != null) fallback = res
        }
        assertEquals(FramePerformanceMonitor.MIN_DYNAMIC_SCALE, monitor.dynamicScaleFactor, 0.001f)
        assertEquals(TargetFps.FPS_30, fallback)
        assertNotNull(monitor.latestTelemetry.fallbackNotification)

        // Verify RenderResolutionPlanner applies dynamic scale factor proportionally without distortion
        val scaledSpec = RenderResolutionPlanner.plan(
            requestedQuality = GraphicsQuality.FULL_HD,
            screenWidth = 1920,
            screenHeight = 1080,
            dynamicScaleFactor = 0.75f,
            wantsHdrSurface = true,
            supportsHdrSurface = true
        )
        assertEquals(1440, scaledSpec.internalWidth)
        assertEquals(810, scaledSpec.internalHeight)
        assertTrue(scaledSpec.isDynamicScaled)
        assertTrue(scaledSpec.isHdrSurface)
    }

    @Test
    fun `90 FPS sub-step tap jump latches accurately and matches 30 and 60 FPS gameplay outcomes`() {
        val dt30 = 1f / 30f
        val dt60 = 1f / 60f
        val dt90 = 1f / 90f

        for (level in listOf(LevelRegistry.LEVEL_1, LevelRegistry.LEVEL_2)) {
            val eng30 = GameEngine(level)
            val eng60 = GameEngine(level)
            val eng90 = GameEngine(level)

            // 1.5 seconds of identical action across 30, 60, and 90 FPS step intervals
            val totalSeconds = 1.5f
            val steps30 = (totalSeconds / dt30).toInt()
            val steps60 = (totalSeconds / dt60).toInt()
            val steps90 = (totalSeconds / dt90).toInt()

            repeat(steps30) { i ->
                val t = i * dt30
                eng30.stepFrame(
                    rawDeltaSeconds = dt30,
                    input = InputState(
                        moveRight = true,
                        jumpJustPressed = (i == 15),
                        jumpHeld = (i in 15..22),
                        fireHeld = (t in 0.4f..0.7f)
                    ),
                    virtualWidth = 340
                )
            }
            repeat(steps60) { i ->
                val t = i * dt60
                eng60.stepFrame(
                    rawDeltaSeconds = dt60,
                    input = InputState(
                        moveRight = true,
                        jumpJustPressed = (i == 30),
                        jumpHeld = (i in 30..44),
                        fireHeld = (t in 0.4f..0.7f)
                    ),
                    virtualWidth = 340
                )
            }
            repeat(steps90) { i ->
                val t = i * dt90
                eng90.stepFrame(
                    rawDeltaSeconds = dt90,
                    input = InputState(
                        moveRight = true,
                        jumpJustPressed = (i == 45),
                        jumpHeld = (i in 45..66),
                        fireHeld = (t in 0.4f..0.7f)
                    ),
                    virtualWidth = 340
                )
            }

            // 90 FPS step (11.1ms < 16.67ms) MUST NOT drop jumpJustPressed
            assertTrue("90 FPS jump tap must advance dragon off start (x=${eng90.dragonX})", eng90.dragonX > 100f)
            assertEquals(eng60.dragonX, eng90.dragonX, 12f)
            assertEquals(eng60.dragonX, eng30.dragonX, 12f)
        }
    }

    @Test
    fun `viewmodel apply, reset to default, and apply recommended graphics behave cleanly`() {
        val vm = GameViewModel()
        val extreme = GraphicsSettingsState().withPreset(GraphicsQuality.EXTREME).copy(
            targetFps = TargetFps.FPS_90,
            showPerformanceOverlay = true
        )
        assertTrue(vm.applyGraphicsSettings(extreme))
        assertEquals(GraphicsQuality.EXTREME, vm.settings.value.graphics.quality)
        assertEquals(TargetFps.FPS_90, vm.settings.value.graphics.targetFps)
        assertTrue(vm.settings.value.graphics.showPerformanceOverlay)

        vm.resetGraphicsToDefault()
        assertEquals(GraphicsQuality.STANDARD, vm.settings.value.graphics.quality)
        assertEquals(TargetFps.FPS_60, vm.settings.value.graphics.targetFps)
        assertFalse(vm.settings.value.graphics.showPerformanceOverlay)

        vm.applyRecommendedGraphics()
        assertEquals(vm.deviceCapabilities.value.recommendedPreset, vm.settings.value.graphics.quality)
        assertEquals(vm.deviceCapabilities.value.recommendedFps, vm.settings.value.graphics.targetFps)
    }

    @Test
    fun `pre-v2 settings migrate autoFpsFallback to false and 90 FPS respects 60Hz display refresh rate`() {
        val legacyPrefs = mutablePreferencesOf(
            androidx.datastore.preferences.core.booleanPreferencesKey("gfx_auto_fps_fallback") to true,
            stringPreferencesKey("gfx_fps") to TargetFps.FPS_90.name
        )
        val migrated = SettingsRepository.decode(legacyPrefs)
        assertFalse(migrated.graphics.autoFpsFallbackEnabled)
        assertEquals(TargetFps.FPS_90, migrated.graphics.targetFps)

        val v2Enabled = GameSettings(
            graphics = migrated.graphics.copy(autoFpsFallbackEnabled = true)
        )
        val v2Prefs = mutablePreferencesOf()
        SettingsRepository.encode(v2Prefs, v2Enabled)
        val restoredV2 = SettingsRepository.decode(v2Prefs)
        assertTrue(restoredV2.graphics.autoFpsFallbackEnabled)

        val monitor = FramePerformanceMonitor()
        monitor.reset(1280, 720)
        val spec = RenderResolutionPlanner.plan(GraphicsQuality.STANDARD, 1280, 720)
        var fallback: TargetFps? = null
        repeat(120) {
            val res = monitor.recordFrame(
                frameDurationNs = 16_666_667L,
                targetFps = TargetFps.FPS_90,
                dynamicResolutionEnabled = true,
                autoFpsFallbackEnabled = true,
                renderSpec = spec,
                displayRefreshHz = 60f
            )
            if (res != null) fallback = res
        }
        assertEquals(1.0f, monitor.dynamicScaleFactor, 0.0001f)
        assertNull(fallback)
    }
}
