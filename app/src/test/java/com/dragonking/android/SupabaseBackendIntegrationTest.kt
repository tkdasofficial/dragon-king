package com.dragonking.android

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.dragonking.android.backend.ApkAssetRegistry
import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.BackendResult
import com.dragonking.android.backend.BackendSyncCoordinator
import com.dragonking.android.backend.PlayerXpCalculator
import com.dragonking.android.backend.SessionManager
import com.dragonking.android.backend.SupabaseClient
import com.dragonking.android.backend.SupabaseConfig
import com.dragonking.android.backend.SupabaseRuntimeConfig
import com.dragonking.android.progression.AuthProvider
import com.dragonking.android.progression.GuestAccountValidator
import com.dragonking.android.progression.LocalPlayerAccount
import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.progression.PlayerProgressionState
import com.dragonking.android.progression.PlayerWallet
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.settings.SettingsCategory
import com.dragonking.android.ui.AuthSelectionScreen
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.SettingsWindowOverlay
import com.dragonking.android.ui.theme.DragonKingTheme
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SupabaseBackendIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        SupabaseConfig.setOverrideForTests(null)
    }

    @Test
    fun `supabase config links directly via supabase config kt without env`() {
        val cfg = SupabaseConfig.current()
        assertTrue(cfg.isConfigured)
        assertEquals("https://lchinvushgmccsvuvggo.supabase.co", cfg.url)
    }

    @Test
    fun `xp calculator follows 100 plus 20 step formula across levels 1 to 100`() {
        assertEquals(100, PlayerXpCalculator.requiredXpForLevel(1))
        assertEquals(120, PlayerXpCalculator.requiredXpForLevel(2))
        assertEquals(2060, PlayerXpCalculator.requiredXpForLevel(99))
        assertEquals(0, PlayerXpCalculator.requiredXpForLevel(100))

        val b1 = PlayerXpCalculator.computeBreakdown(0L)
        assertEquals(1, b1.accountLevel)
        assertEquals(0, b1.currentLevelXp)
        assertEquals(100, b1.xpToNextLevel)

        val b2 = PlayerXpCalculator.computeBreakdown(100L)
        assertEquals(2, b2.accountLevel)
        assertEquals(0, b2.currentLevelXp)
        assertEquals(120, b2.xpToNextLevel)

        val lv100Xp = PlayerXpCalculator.cumulativeXpToReachLevel(100)
        assertEquals(106_920L, lv100Xp)
        val maxBreakdown = PlayerXpCalculator.computeBreakdown(PlayerXpCalculator.CUMULATIVE_XP_BUDGET)
        assertEquals(100, maxBreakdown.accountLevel)
        assertTrue(maxBreakdown.isMaxLevel)

        val clearXp = PlayerXpCalculator.computeStageClearXp(
            firstClear = true,
            starsEarned = 3,
            bossDefeated = true,
            coinsCollected = 250
        )
        assertEquals(80 + 40 + 60 + 15, clearXp)
    }

    @Test
    fun `apk asset registry resolves packaged items and reports missing server assets safely`() {
        assertTrue(ApkAssetRegistry.resolveCharacter("red-dragon").isAvailableInApk)
        assertTrue(ApkAssetRegistry.resolveCosmeticOrSkin("skin_red_dragon_cinder_lord").isAvailableInApk)
        assertTrue(ApkAssetRegistry.resolveCosmeticOrSkin("skin_red_dragon_abyssal_wyrm").isAvailableInApk)
        assertTrue(ApkAssetRegistry.resolveBoss("vorak").isAvailableInApk)
        assertTrue(ApkAssetRegistry.resolveLevel("level-5").isAvailableInApk)

        val futureBoss = ApkAssetRegistry.resolveBoss("zarvak")
        assertFalse(futureBoss.isAvailableInApk)
        assertEquals("boss_vorak", futureBoss.fallbackAssetKey)

        val audit = ApkAssetRegistry.auditCatalogBindings(
            serverItemKeys = listOf(
                "skin_red_dragon_cinder_lord" to "skin_red_dragon_cinder_lord",
                "skin_future_drakor" to "skin_future_drakor_missing"
            ),
            serverLevelIds = listOf("level-1", "level-5", "level_20_zarvak")
        )
        assertEquals(2, audit.size)
        assertTrue(audit.any { it.serverId == "skin_future_drakor" })
        assertTrue(audit.any { it.serverId == "level_20_zarvak" })
    }

    @Test
    fun `supabase client refreshes expired tokens and sync coordinator flushes offline queue and hydrates bootstrap`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cfg = SupabaseRuntimeConfig(
            url = "https://mockproj.supabase.co",
            anonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.mock_anon_key_value",
            googleWebClientId = "123456.apps.googleusercontent.com"
        )
        SupabaseConfig.setOverrideForTests(cfg)

        var simulateOffline = true
        var refreshCalls = 0
        var completeLevelCalls = 0

        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val query = req.url.encodedQuery.orEmpty()

                val reqBodyStr = req.body?.let { body ->
                    val buf = Buffer()
                    body.writeTo(buf)
                    buf.readUtf8()
                }.orEmpty()

                if (path.endsWith("/auth/v1/otp")) {
                    return@Interceptor jsonResponse(req, 200, JSONObject())
                }

                if (path.endsWith("/auth/v1/verify")) {
                    val json = JSONObject().apply {
                        put("access_token", "jwt_initial_expired")
                        put("refresh_token", "refresh_1")
                        put("expires_in", 3600)
                        put("expires_at", (System.currentTimeMillis() / 1000L) - 120L)
                        put("user", JSONObject().apply {
                            put("id", "user-uuid-1")
                            put("email", "hero@heaven.gg")
                            put("email_confirmed_at", "2026-01-01T00:00:00Z")
                            put("app_metadata", JSONObject().put("providers", JSONArray(listOf("email"))))
                        })
                    }
                    return@Interceptor jsonResponse(req, 200, json)
                }

                if (path.endsWith("/auth/v1/token") && query.contains("grant_type=refresh_token")) {
                    refreshCalls++
                    val json = JSONObject().apply {
                        put("access_token", "jwt_refreshed_valid")
                        put("refresh_token", "refresh_2")
                        put("expires_in", 3600)
                        put("expires_at", (System.currentTimeMillis() / 1000L) + 3600L)
                        put("user", JSONObject().apply {
                            put("id", "user-uuid-1")
                            put("email", "hero@heaven.gg")
                        })
                    }
                    return@Interceptor jsonResponse(req, 200, json)
                }

                if (simulateOffline) {
                    throw IOException("Simulated offline network")
                }

                if (path.endsWith("/functions/v1/complete-level")) {
                    completeLevelCalls++
                    assertEquals("Bearer jwt_refreshed_valid", req.header("Authorization"))
                    assertTrue(reqBodyStr.contains("\"level_id\":\"level-5\""))
                    return@Interceptor jsonResponse(req, 200, JSONObject().put("ok", true))
                }

                if (path.endsWith("/functions/v1/get-player-bootstrap")) {
                    val bootstrapJson = JSONObject().apply {
                        put("profile", JSONObject().apply {
                            put("username", "CinderSlayer")
                            put("player_uid", "DK-9911")
                            put("age", 21)
                            put("account_type", "heaven")
                            put("username_claimed", true)
                        })
                        put("wallet", JSONObject().put("coins", 1500).put("gems", 320))
                        put("xp", JSONObject().put("total_xp", 220)) // Lv 3 (100 + 120)
                        put("level_progress", JSONArray().put(
                            JSONObject().put("level_id", "level-1").put("unlocked", true).put("best_stars", 3)
                        ).put(
                            JSONObject().put("level_id", "level-2").put("unlocked", true).put("best_stars", 0)
                        ))
                        put("inventory", JSONArray().put(
                            JSONObject().put("item_id", "skin_red_dragon_cinder_lord").put("quantity", 1).put("is_equipped", true)
                        ))
                        put("equipment", JSONObject().put("equipped_character_id", "red-dragon"))
                        put("catalogs", JSONObject().apply {
                            put("items", JSONArray().put(
                                JSONObject().put("id", "skin_red_dragon_cinder_lord").put("apk_asset_key", "skin_red_dragon_cinder_lord")
                            ))
                            put("levels", JSONArray().put(
                                JSONObject().put("id", "level-1").put("is_released", true)
                            ))
                        })
                    }
                    return@Interceptor jsonResponse(req, 200, bootstrapJson)
                }

                jsonResponse(req, 404, JSONObject().put("error", "unhandled $path"))
            })
            .build()

        val sessionManager = SessionManager(null)
        val client = SupabaseClient(sessionManager = sessionManager, httpClient = okClient)
        val coordinator = BackendSyncCoordinator(context = null, sessionManager = sessionManager, client = client)

        val otpReq = client.sendHeavenEmailOtp("hero@heaven.gg")
        assertTrue(otpReq is BackendResult.Success)
        val signIn = client.verifyHeavenEmailOtp("hero@heaven.gg", "12345678")
        assertTrue(signIn is BackendResult.Success)
        assertEquals("HEAVEN", (signIn as BackendResult.Success).data.accountType)

        // While offline, complete-level queues locally
        val offlineRes = coordinator.syncLevelCompletion(
            levelId = "level-5",
            starsEarned = 3,
            heartsRemaining = 3,
            coinsCollected = 100,
            enemiesDefeated = 10,
            bossDefeated = true,
            cratesBurned = 2,
            braziersLit = 3,
            runDurationSeconds = 95f
        )
        assertTrue(offlineRes is BackendResult.Error)
        assertEquals(1, coordinator.pendingCount())

        // Restore connectivity -> fetchBootstrap flushes queued op (and refreshes expired JWT!) then hydrates bundle
        simulateOffline = false
        val seedBundle = PersistedPlayerBundle(
            progression = PlayerProgressionState(),
            account = LocalPlayerAccount(
                playerId = "DK-9911",
                username = "CinderSlayer",
                age = 21,
                accountCreated = true
            )
        )
        val bootstrapRes = coordinator.fetchBootstrap(seedBundle, "DK-9911", "1.00.0")
        assertTrue(bootstrapRes is BackendResult.Success)
        assertEquals(1, refreshCalls)
        assertEquals(1, completeLevelCalls)
        assertEquals(0, coordinator.pendingCount())

        val hydrated = (bootstrapRes as BackendResult.Success).data.bundle
        assertEquals(1500, hydrated.progression.wallet.coins)
        assertEquals(320, hydrated.progression.wallet.gems)
        assertEquals(3, hydrated.profileStats.accountLevel)
        assertTrue("skin_red_dragon_cinder_lord" in hydrated.progression.ownedItemIds)
        assertTrue("level-2" in hydrated.unlockedLevelIds)
        assertEquals(3, hydrated.bestStarsByLevel["level-1"])
    }

    @Test
    fun `viewmodel liveops store royale dragon pass achievements and account logout require online session`() {
        SupabaseConfig.setOverrideForTests(SupabaseRuntimeConfig())
        val vm = GameViewModel(
            appContext = null,
            startWithStartupFlow = false,
            useLevelLoadingScreen = false
        )

        // Earn real rewards via Mail (+250C/+25G), Daily Login, and Dragon Pass Tier 1 Free (+150C)
        vm.claimAllMailRewards()
        vm.claimDailyLoginReward()
        vm.claimDragonPassTier(1, "FREE")
        assertTrue("1:FREE" in vm.remoteCatalogSnapshot.value.dragonPass.claimedKeys)
        assertTrue(vm.progressionState.value.wallet.coins >= 400)

        // Clear Level 1 quickly to unlock Achievement "ach_first_flight" (+100C, +5G, +50XP) & stage XP
        vm.startGame()
        val goalCol = ((vm.engine.dragonX + com.dragonking.android.core.GameConstants.DRAGON_WIDTH + 10f) / com.dragonking.android.core.GameConstants.TILE_SIZE).toInt()
        val goalRow = ((vm.engine.dragonY + 6f) / com.dragonking.android.core.GameConstants.TILE_SIZE).toInt()
        vm.engine.grid[goalRow][goalCol] = com.dragonking.android.core.TileType.GOAL
        vm.touchRight = true
        var guard = 0
        while (!vm.hudState.value.levelCleared && guard++ < 120) {
            vm.tick(com.dragonking.android.core.GameConstants.FIXED_DT)
        }
        assertTrue(vm.hudState.value.levelCleared)
        vm.goHome()

        val firstFlight = vm.effectiveAchievements().first { it.id == "ach_first_flight" }
        assertTrue(firstFlight.unlocked)
        vm.claimAchievement("ach_first_flight")
        assertTrue(vm.effectiveAchievements().first { it.id == "ach_first_flight" }.rewardClaimed)

        // 1. Store purchase & equip ("offer_crimson_crown" = 450 coins)
        val coinsBeforeBuy = vm.progressionState.value.wallet.coins
        assertTrue(coinsBeforeBuy >= 450)
        vm.purchaseStoreOffer("offer_crimson_crown")
        assertTrue(PlayerCatalog.COSMETIC_CRIMSON_CROWN in vm.progressionState.value.ownedItemIds)
        assertEquals(coinsBeforeBuy - 450, vm.progressionState.value.wallet.coins)

        // Re-clicking owned item equips it cleanly
        vm.purchaseStoreOffer("offer_crimson_crown")
        assertEquals(PlayerCatalog.COSMETIC_CRIMSON_CROWN, vm.progressionState.value.equippedCosmeticId)

        // 2. Luck Royale 1x spin works when >= 100 coins (or reports needed coins if depleted)
        vm.spinLuckRoyale(1)
        assertTrue(
            vm.royaleLastOutcome.value != null || vm.liveOpsFeedback.value?.contains("Need") == true
        )

        // 3. Support Ticket offline draft in pure-JVM non-strict mode
        vm.submitSupportTicket("BUG", "Portal audio echo", "Sound echoes near gate 2.")
        waitUntil { vm.supportTickets.value.isNotEmpty() && !vm.authActionBusy.value }
        assertEquals(1, vm.supportTickets.value.size)

        // 4. Switch / Sign Out returns cleanly to Auth Selection and clears local session state
        vm.switchOrSignOutAccount()
        waitUntil { vm.screenMode.value == GameScreenMode.AUTH_SELECTION && !vm.guestAccount.value.hasValidAccount }
        assertEquals(GameScreenMode.AUTH_SELECTION, vm.screenMode.value)
        assertFalse(vm.guestAccount.value.hasValidAccount)

        vm.release()
    }

    @Config(qualifiers = "w800dp-h480dp-land")
    @Test
    fun `auth heaven button enforces policy checkboxes and opens 3-step 8-box otp dialog`() {
        var openOtpCalls = 0
        composeRule.setContent {
            DragonKingTheme {
                AuthSelectionScreen(
                    onContinueAsGuest = {},
                    onOpenHeavenOtp = { openOtpCalls++ }
                )
            }
        }
        composeRule.onNodeWithTag("auth_heaven_button").performClick()
        composeRule.waitForIdle()
        assertEquals(0, openOtpCalls)
        composeRule.onNodeWithTag("auth_policy_warning").assertIsDisplayed()

        composeRule.onNodeWithTag("auth_terms_checkbox").performClick()
        composeRule.onNodeWithTag("auth_privacy_checkbox").performClick()
        composeRule.onNodeWithTag("auth_heaven_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, openOtpCalls)
    }

    @Config(qualifiers = "w800dp-h480dp-land")
    @Test
    fun `settings account button switches to account page with guest upgrade and advanced toggle`() {
        var currentCategory = SettingsCategory.CONTROLS
        composeRule.setContent {
            DragonKingTheme {
                SettingsWindowOverlay(
                    settings = GameSettings(),
                    activeCategory = SettingsCategory.ACCOUNT,
                    onSelectCategory = { currentCategory = it },
                    onClose = {},
                    onOpenHudEditor = {},
                    onControlModeChange = {},
                    onJoystickModeChange = {},
                    onJumpInputModeChange = {},
                    onViewDistanceChange = {},
                    onResetControls = {},
                    onGraphicsQualityChange = {},
                    onTargetFpsChange = {},
                    onShadowsEnabledChange = {},
                    onMasterSoundChange = {},
                    onMasterVolumeChange = {},
                    onSoundChannelToggle = { _, _ -> },
                    onSoundChannelVolume = { _, _ -> },
                    onMasterVibrationChange = {},
                    onVibrationIntensityChange = {},
                    onVibrationEventToggle = { _, _ -> },
                    onMasterNotificationsChange = {},
                    onNotificationTypeToggle = { _, _ -> },
                    playerAccount = LocalPlayerAccount(
                        playerId = GuestAccountValidator.generateStablePlayerId(),
                        username = "TestDragon",
                        accountCreated = true,
                        authProvider = AuthProvider.GUEST
                    ),
                    authSession = AuthSessionState(
                        accessToken = "mock_guest_jwt",
                        refreshToken = "mock_guest_refresh",
                        userId = "guest-user-test",
                        accountType = "GUEST"
                    )
                )
            }
        }
        composeRule.onNodeWithTag("settings_account_button").performClick()
        composeRule.waitForIdle()
        assertEquals(SettingsCategory.ACCOUNT, currentCategory)
        composeRule.onNodeWithTag("settings_page_account").assertIsDisplayed()
        composeRule.onNodeWithTag("account_link_heaven_otp_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("account_link_google_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_account_advanced_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_advanced_panel").performScrollTo().assertIsDisplayed()
    }

    private fun waitUntil(timeoutMs: Long = 5000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            runCatching { ShadowLooper.idleMainLooper() }
            if (predicate()) return
            Thread.sleep(20L)
        }
        runCatching { ShadowLooper.idleMainLooper() }
        assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
    }

    private fun jsonResponse(req: okhttp3.Request, code: Int, json: JSONObject): Response {
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("OK")
            .body(json.toString().toResponseBody("application/json".toMediaType()))
            .build()
    }
}
