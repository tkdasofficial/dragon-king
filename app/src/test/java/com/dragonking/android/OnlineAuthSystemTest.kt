package com.dragonking.android

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.dp
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.NoCredentialException
import com.dragonking.android.backend.AuthMetaInfo
import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.BackendResult
import com.dragonking.android.backend.BackendSyncCoordinator
import com.dragonking.android.backend.ConnectivityChecker
import com.dragonking.android.backend.EmailMasker
import com.dragonking.android.backend.GoogleCredentialHelper
import com.dragonking.android.backend.GoogleSignInCredentialResult
import com.dragonking.android.backend.GoogleUsernamePromptState
import com.dragonking.android.backend.HeavenOtpFlowState
import com.dragonking.android.backend.HeavenOtpStep
import com.dragonking.android.backend.SessionManager
import com.dragonking.android.backend.SupabaseClient
import com.dragonking.android.backend.SupabaseConfig
import com.dragonking.android.backend.SupabaseRuntimeConfig
import com.dragonking.android.core.StartupTimingConfig
import com.dragonking.android.progression.AuthProvider
import com.dragonking.android.progression.LocalPlayerAccount
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.settings.SettingsCategory
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.AuthSelectionScreen
import com.dragonking.android.ui.ConnectionLostBlockingOverlay
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.GoogleUsernamePromptDialog
import com.dragonking.android.ui.HeavenEmailOtpDialog
import com.dragonking.android.ui.LobbyPlaceholderSection
import com.dragonking.android.ui.LogoutConfirmationDialog
import com.dragonking.android.ui.MainLobbyOverlay
import com.dragonking.android.ui.SettingsWindowOverlay
import com.dragonking.android.ui.theme.DragonKingTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OnlineAuthSystemTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val zeroTimings = StartupTimingConfig(
        blackScreenMillis = 0L,
        heavenFadeInMillis = 0L,
        heavenHoldMillis = 0L,
        heavenFadeOutMillis = 0L,
        bannerMinShowcaseMillis = 0L
    )

    private val testCfg = SupabaseRuntimeConfig(
        url = "https://mockproj.supabase.co",
        anonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.mock_anon_key_value",
        googleWebClientId = "722400605431-qrjd1pbj3a44dfrjj19m5dnup0b15dme.apps.googleusercontent.com"
    )

    @After
    fun tearDown() {
        SupabaseConfig.setOverrideForTests(null)
    }

    private fun jsonResp(req: okhttp3.Request, status: Int, body: JSONObject): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(status)
            .message(if (status < 400) "OK" else "Error")
            .body(body.toString().toResponseBody("application/json".toMediaType()))
            .build()

    private fun readRequestBody(req: okhttp3.Request): JSONObject {
        val raw = req.body?.let { body ->
            val buf = Buffer()
            body.writeTo(buf)
            buf.readUtf8()
        }.orEmpty()
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
    }

    @Test
    fun `offline startup blocks auth and lobby entry until connectivity and health check recover`() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val onlineFlow = MutableStateFlow(false)
        val connectivity = object : ConnectivityChecker {
            override val isConnected: StateFlow<Boolean> = onlineFlow
            override fun isNetworkAvailableNow(): Boolean = onlineFlow.value
        }

        var healthHealthy = false
        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                if (path.endsWith("/auth/v1/health")) {
                    if (healthHealthy) jsonResp(req, 200, JSONObject().put("name", "GoTrue"))
                    else throw IOException("Backend unreachable")
                } else {
                    jsonResp(req, 404, JSONObject().put("error", "unexpected $path"))
                }
            })
            .build()

        val sessionManager = SessionManager(null)
        val coordinator = BackendSyncCoordinator(
            context = null,
            sessionManager = sessionManager,
            client = SupabaseClient(sessionManager = sessionManager, httpClient = okClient, ioDispatcher = dispatcher)
        )

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = true,
            useLevelLoadingScreen = true,
            startupTimingConfig = zeroTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = connectivity
        )
        advanceUntilIdle()

        assertEquals(GameScreenMode.STARTUP_BANNER, vm.screenMode.value)
        assertNotNull(vm.startupBannerState.value.errorMessage)
        assertTrue(vm.startupBannerState.value.errorMessage!!.contains("Dragon King servers"))

        // Network returns, but Supabase health fails -> still blocked
        onlineFlow.value = true
        vm.retryStartupBanner()
        advanceUntilIdle()
        assertEquals(GameScreenMode.STARTUP_BANNER, vm.screenMode.value)
        assertNotNull(vm.startupBannerState.value.errorMessage)

        // Supabase health succeeds -> advances to main loading and AUTH_SELECTION
        healthHealthy = true
        vm.retryStartupBanner()
        advanceUntilIdle()
        assertEquals(GameScreenMode.AUTH_SELECTION, vm.screenMode.value)
    }

    @Test
    fun `auto session restore refreshes expired token preserves tokens on IO error and clears only on 401`() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val onlineFlow = MutableStateFlow(true)
        val connectivity = object : ConnectivityChecker {
            override val isConnected: StateFlow<Boolean> = onlineFlow
            override fun isNetworkAvailableNow(): Boolean = onlineFlow.value
        }

        var refreshHttpStatus = 500
        var simulateIoOnRefresh = true
        var userHttpStatus = 200

        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val query = req.url.encodedQuery.orEmpty()
                when {
                    path.endsWith("/auth/v1/health") ->
                        jsonResp(req, 200, JSONObject().put("ok", true))
                    path.endsWith("/auth/v1/token") && query.contains("grant_type=refresh_token") -> {
                        if (simulateIoOnRefresh) throw IOException("Temporary socket drop")
                        if (refreshHttpStatus == 200) {
                            jsonResp(
                                req,
                                200,
                                JSONObject().apply {
                                    put("access_token", "fresh_jwt_abc")
                                    put("refresh_token", "fresh_refresh_abc")
                                    put("expires_in", 3600)
                                    put("expires_at", (System.currentTimeMillis() / 1000L) + 3600L)
                                    put(
                                        "user",
                                        JSONObject().apply {
                                            put("id", "heaven-user-1")
                                            put("email", "slayer@heaven.gg")
                                            put("email_confirmed_at", "2026-11-01T00:00:00Z")
                                        }
                                    )
                                }
                            )
                        } else {
                            jsonResp(req, refreshHttpStatus, JSONObject().put("error", "invalid_grant"))
                        }
                    }
                    path.endsWith("/auth/v1/user") ->
                        if (userHttpStatus == 200) {
                            jsonResp(
                                req,
                                200,
                                JSONObject().apply {
                                    put("id", "heaven-user-1")
                                    put("email", "slayer@heaven.gg")
                                }
                            )
                        } else {
                            jsonResp(req, userHttpStatus, JSONObject().put("error", "unauthorized"))
                        }
                    path.endsWith("/functions/v1/get-player-bootstrap") ->
                        jsonResp(
                            req,
                            200,
                            JSONObject().apply {
                                put(
                                    "profile",
                                    JSONObject().apply {
                                        put("username", "FlameSovereign")
                                        put("player_uid", "DK-FLAME01")
                                        put("account_type", "heaven")
                                        put("username_claimed", true)
                                    }
                                )
                                put("wallet", JSONObject().put("coins", 900).put("gems", 45))
                                put("xp", JSONObject().put("total_xp", 220))
                            }
                        )
                    else -> jsonResp(req, 404, JSONObject().put("error", "unhandled $path"))
                }
            })
            .build()

        val sessionManager = SessionManager(null)
        sessionManager.save(
            AuthSessionState(
                accessToken = "expired_jwt",
                refreshToken = "stored_refresh_token",
                userId = "heaven-user-1",
                email = "slayer@heaven.gg",
                accountType = "HEAVEN",
                expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) - 300L
            )
        )
        val coordinator = BackendSyncCoordinator(
            context = null,
            sessionManager = sessionManager,
            client = SupabaseClient(sessionManager = sessionManager, httpClient = okClient, ioDispatcher = dispatcher)
        )

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = true,
            useLevelLoadingScreen = true,
            startupTimingConfig = zeroTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = connectivity
        )
        advanceUntilIdle()

        // IOException during refresh keeps user on MAIN_LOADING with retry, DOES NOT wipe tokens
        assertEquals(GameScreenMode.STARTUP_MAIN_LOADING, vm.screenMode.value)
        assertNotNull(vm.mainLoadingState.value.errorMessage)
        assertTrue(sessionManager.current.isSignedIn)

        // When network recovers and refresh succeeds -> user enters HOME directly
        simulateIoOnRefresh = false
        refreshHttpStatus = 200
        vm.retryMainLoading()
        advanceUntilIdle()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertEquals("FlameSovereign", vm.guestAccount.value.username)

        // If runtime resume hits confirmed 401 on /user and refresh returns 401 -> wipe session and route to AUTH_SELECTION
        userHttpStatus = 401
        refreshHttpStatus = 401
        vm.onAppResume()
        advanceUntilIdle()
        assertFalse(sessionManager.current.isSignedIn)
        assertEquals(GameScreenMode.AUTH_SELECTION, vm.screenMode.value)
    }

    @Test
    fun `terms and privacy checkboxes gate all three auth actions in compose UI`() {
        var heavenCalls = 0
        var googleCalls = 0
        var guestCalls = 0

        composeRule.setContent {
            DragonKingTheme {
                AuthSelectionScreen(
                    onContinueAsGuest = { guestCalls++ },
                    authBusy = false,
                    onOpenHeavenOtp = { heavenCalls++ },
                    onGoogleSignIn = { googleCalls++ }
                )
            }
        }

        // Attempt all three without accepting checkboxes -> all blocked with warning banner
        composeRule.onNodeWithTag("auth_heaven_button").performClick()
        composeRule.onNodeWithTag("auth_google_button").performClick()
        composeRule.onNodeWithTag("auth_guest_button").performClick()
        assertEquals(0, heavenCalls)
        assertEquals(0, googleCalls)
        assertEquals(0, guestCalls)
        composeRule.onNodeWithTag("auth_policy_warning").assertIsDisplayed()

        // Check only Terms -> still blocked
        composeRule.onNodeWithTag("auth_terms_checkbox").performClick()
        composeRule.onNodeWithTag("auth_heaven_button").performClick()
        assertEquals(0, heavenCalls)

        // Check Privacy as well -> all three unlock cleanly
        composeRule.onNodeWithTag("auth_privacy_checkbox").performClick()
        composeRule.onNodeWithTag("auth_heaven_button").performClick()
        composeRule.onNodeWithTag("auth_google_button").performClick()
        composeRule.onNodeWithTag("auth_guest_button").performClick()
        assertEquals(1, heavenCalls)
        assertEquals(1, googleCalls)
        assertEquals(1, guestCalls)
    }

    @Test
    fun `heaven 8-digit OTP dialog handles digit typing backspace paste and resend cooldown`() {
        var currentState by mutableStateOf(
            HeavenOtpFlowState(
                visible = true,
                step = HeavenOtpStep.OTP_VERIFY,
                emailInput = "dragon@heaven.gg",
                resendCooldownSeconds = 42
            )
        )
        var resendCalls = 0
        var verifyCalls = 0

        composeRule.setContent {
            DragonKingTheme {
                HeavenEmailOtpDialog(
                    state = currentState,
                    onEmailChange = {},
                    onRequestOtp = {},
                    onOtpDigitChange = { index, input ->
                        val digits = input.filter { it.isDigit() }
                        if (digits.length >= 2) {
                            val next = currentState.otpDigits.toMutableList()
                            val start = if (digits.length >= 8) 0 else index
                            for (i in digits.indices) {
                                if (start + i in 0..7) next[start + i] = digits[i].toString()
                            }
                            currentState = currentState.copy(otpDigits = next)
                        } else {
                            val next = currentState.otpDigits.toMutableList()
                            next[index] = digits.take(1)
                            currentState = currentState.copy(otpDigits = next)
                        }
                    },
                    onPasteOtp = { raw, start ->
                        val digits = raw.filter { it.isDigit() }
                        val next = currentState.otpDigits.toMutableList()
                        val effectiveStart = if (digits.length >= 8) 0 else start
                        for (i in digits.indices) {
                            if (effectiveStart + i in 0..7) next[effectiveStart + i] = digits[i].toString()
                        }
                        currentState = currentState.copy(otpDigits = next)
                    },
                    onResendOtp = { resendCalls++ },
                    onVerifyOtp = { verifyCalls++ },
                    onBackToEmail = {},
                    onUsernameChange = {},
                    onSubmitUsername = {},
                    onDismiss = {}
                )
            }
        }

        // All 8 boxes exist & masked email is shown; cooldown shows "Resend in 42s"
        for (i in 0..7) {
            composeRule.onNodeWithTag("heaven_otp_box_$i").assertIsDisplayed()
        }
        composeRule.onNodeWithTag("heaven_otp_resend_button").assertTextContains("42s", substring = true)
        composeRule.onNodeWithTag("heaven_otp_resend_button").performClick()
        assertEquals(0, resendCalls)

        // Paste full 8-digit code into box 0 fills all 8 digits
        composeRule.onNodeWithTag("heaven_otp_box_0").performTextInput("12345678")
        composeRule.waitForIdle()
        assertEquals("12345678", currentState.otpCode)

        // Focusing empty box 3 and pressing Backspace clears box 2 cleanly
        composeRule.runOnIdle {
            currentState = currentState.copy(otpDigits = List(8) { if (it < 3) (it + 1).toString() else "" })
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("heaven_otp_box_3").performClick()
        composeRule.onNodeWithTag("heaven_otp_box_3").performKeyInput {
            pressKey(Key.Backspace)
        }
        composeRule.waitForIdle()
        assertEquals("12", currentState.otpCode)

        // Complete 8 digits & tap verify
        composeRule.runOnIdle {
            currentState = currentState.copy(otpDigits = listOf("8", "7", "6", "5", "4", "3", "2", "1"))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("heaven_otp_verify_button").performClick()
        assertEquals(1, verifyCalls)
    }

    @Test
    fun `heaven passwordless 3-step OTP handles rate limit username claim and returning user skip`() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val onlineFlow = MutableStateFlow(true)
        val connectivity = object : ConnectivityChecker {
            override val isConnected: StateFlow<Boolean> = onlineFlow
            override fun isNetworkAvailableNow(): Boolean = onlineFlow.value
        }

        var returnRateLimitOnFirstSend = true
        var usernameClaimedOnServer = false
        var claimedUsername = ""

        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val body = readRequestBody(req)
                when {
                    path.endsWith("/auth/v1/health") ->
                        jsonResp(req, 200, JSONObject().put("ok", true))
                    path.endsWith("/auth/v1/otp") -> {
                        if (returnRateLimitOnFirstSend) {
                            returnRateLimitOnFirstSend = false
                            jsonResp(req, 429, JSONObject().put("msg", "Rate limit exceeded"))
                        } else {
                            jsonResp(req, 200, JSONObject())
                        }
                    }
                    path.endsWith("/auth/v1/verify") ->
                        jsonResp(
                            req,
                            200,
                            JSONObject().apply {
                                put("access_token", "heaven_otp_jwt")
                                put("refresh_token", "heaven_otp_refresh")
                                put("expires_in", 3600)
                                put("expires_at", (System.currentTimeMillis() / 1000L) + 3600L)
                                put(
                                    "user",
                                    JSONObject().apply {
                                        put("id", "heaven-uuid-99")
                                        put("email", "king@heaven.gg")
                                        put("email_confirmed_at", "2026-12-01T12:00:00Z")
                                        put("app_metadata", JSONObject().put("providers", JSONArray(listOf("email"))))
                                    }
                                )
                            }
                        )
                    path.endsWith("/functions/v1/account-management") -> {
                        when (body.optString("action")) {
                            "CHECK_USERNAME" -> {
                                val candidate = body.optString("username")
                                if (candidate.equals("TakenName", ignoreCase = true)) {
                                    jsonResp(req, 200, JSONObject().put("available", false).put("message", "This username is already taken."))
                                } else {
                                    jsonResp(req, 200, JSONObject().put("available", true))
                                }
                            }
                            "CLAIM_USERNAME" -> {
                                usernameClaimedOnServer = true
                                claimedUsername = body.optString("username")
                                jsonResp(req, 200, JSONObject().put("ok", true).put("username", claimedUsername))
                            }
                            else -> jsonResp(req, 200, JSONObject().put("ok", true))
                        }
                    }
                    path.endsWith("/functions/v1/get-player-bootstrap") ->
                        jsonResp(
                            req,
                            200,
                            JSONObject().apply {
                                put(
                                    "profile",
                                    JSONObject().apply {
                                        put("username", if (usernameClaimedOnServer) claimedUsername else "HeroTemp")
                                        put("player_uid", "DK-HVN99")
                                        put("account_type", "heaven")
                                        put("username_claimed", usernameClaimedOnServer)
                                    }
                                )
                                put(
                                    "auth_meta",
                                    JSONObject().apply {
                                        put("is_anonymous", false)
                                        put("masked_email", "ki***@heaven.gg")
                                        put("email_verified", true)
                                        put("providers", JSONArray(listOf("heaven")))
                                    }
                                )
                                put("wallet", JSONObject().put("coins", 300).put("gems", 25))
                                put("xp", JSONObject().put("total_xp", 0))
                            }
                        )
                    path.endsWith("/auth/v1/logout") ->
                        jsonResp(req, 200, JSONObject())
                    else -> jsonResp(req, 404, JSONObject().put("error", "unhandled $path"))
                }
            })
            .build()

        val sessionManager = SessionManager(null)
        val coordinator = BackendSyncCoordinator(
            context = null,
            sessionManager = sessionManager,
            client = SupabaseClient(sessionManager = sessionManager, httpClient = okClient, ioDispatcher = dispatcher)
        )
        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = true,
            useLevelLoadingScreen = false,
            startupTimingConfig = zeroTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = connectivity
        )
        advanceUntilIdle()

        // Step 1: Open popup & submit email -> 429 rate limit handled cleanly
        vm.openHeavenOtpPopup(isUpgradeFromGuest = false)
        vm.updateHeavenEmailInput("king@heaven.gg")
        vm.submitHeavenEmailOtpRequest()
        advanceUntilIdle()
        assertEquals(HeavenOtpStep.EMAIL_ENTRY, vm.heavenOtpState.value.step)
        assertNotNull(vm.heavenOtpState.value.errorMessage)

        // Retry email send -> Step 2 (8-digit OTP) & 60s resend cooldown begins
        vm.submitHeavenEmailOtpRequest()
        testScheduler.runCurrent()
        assertEquals(HeavenOtpStep.OTP_VERIFY, vm.heavenOtpState.value.step)
        assertTrue(vm.heavenOtpState.value.resendCooldownSeconds in 1..60)

        // Step 2: Enter 8 digits -> Step 3 Username Creation (unclaimed first-time user)
        vm.pasteHeavenOtpCode("87654321")
        vm.submitHeavenOtpVerification()
        advanceUntilIdle()
        assertEquals(HeavenOtpStep.USERNAME_CREATION, vm.heavenOtpState.value.step)

        // Reject duplicate server username cleanly
        vm.updateHeavenUsernameInput("TakenName")
        vm.submitHeavenUsernameCreation()
        advanceUntilIdle()
        assertEquals(HeavenOtpStep.USERNAME_CREATION, vm.heavenOtpState.value.step)
        assertTrue(vm.heavenOtpState.value.errorMessage?.contains("taken", ignoreCase = true) == true)

        // Claim unique username -> enters HOME lobby with username & masked email
        vm.updateHeavenUsernameInput("AbyssSovereign7")
        vm.submitHeavenUsernameCreation()
        advanceUntilIdle()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertFalse(vm.heavenOtpState.value.visible)
        assertEquals("AbyssSovereign7", vm.guestAccount.value.username)
        assertEquals("ki***@heaven.gg", vm.guestAccount.value.maskedEmail)

        // Returning claimed user logs back in and skips Step 3 straight to HOME
        vm.logoutAccount()
        advanceUntilIdle()
        assertEquals(GameScreenMode.AUTH_SELECTION, vm.screenMode.value)

        vm.openHeavenOtpPopup(isUpgradeFromGuest = false)
        vm.updateHeavenEmailInput("king@heaven.gg")
        vm.submitHeavenEmailOtpRequest()
        testScheduler.runCurrent()
        vm.pasteHeavenOtpCode("11223344")
        vm.submitHeavenOtpVerification()
        advanceUntilIdle()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertFalse(vm.heavenOtpState.value.visible)
        assertEquals("AbyssSovereign7", vm.guestAccount.value.username)
    }

    @Test
    fun `google first-time username prompt claims unique username and returning user skips prompt`() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val onlineFlow = MutableStateFlow(true)
        val connectivity = object : ConnectivityChecker {
            override val isConnected: StateFlow<Boolean> = onlineFlow
            override fun isNetworkAvailableNow(): Boolean = onlineFlow.value
        }

        var claimedUsername = ""
        var claimed = false

        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val body = readRequestBody(req)
                when {
                    path.endsWith("/auth/v1/health") ->
                        jsonResp(req, 200, JSONObject().put("ok", true))
                    path.endsWith("/auth/v1/user") ->
                        jsonResp(
                            req,
                            200,
                            JSONObject().apply {
                                put("id", "google-user-1")
                                put("email", "dragon@gmail.com")
                                put("email_confirmed_at", "2026-12-01T00:00:00Z")
                                put("app_metadata", JSONObject().put("providers", JSONArray(listOf("google"))))
                            }
                        )
                    path.endsWith("/functions/v1/account-management") -> {
                        when (body.optString("action")) {
                            "CHECK_USERNAME" -> jsonResp(req, 200, JSONObject().put("available", true))
                            "CLAIM_USERNAME" -> {
                                claimed = true
                                claimedUsername = body.optString("username")
                                jsonResp(req, 200, JSONObject().put("ok", true).put("username", claimedUsername))
                            }
                            else -> jsonResp(req, 200, JSONObject().put("ok", true))
                        }
                    }
                    path.endsWith("/functions/v1/get-player-bootstrap") ->
                        jsonResp(
                            req,
                            200,
                            JSONObject().apply {
                                put(
                                    "profile",
                                    JSONObject().apply {
                                        put("username", if (claimed) claimedUsername else "Player")
                                        put("player_uid", "DK-GGL01")
                                        put("account_type", "google")
                                        put("username_claimed", claimed)
                                    }
                                )
                                put("wallet", JSONObject().put("coins", 500).put("gems", 50))
                                put("xp", JSONObject().put("total_xp", 0))
                            }
                        )
                    else -> jsonResp(req, 404, JSONObject().put("error", "unhandled $path"))
                }
            })
            .build()

        val sessionManager = SessionManager(null)
        sessionManager.save(
            AuthSessionState(
                accessToken = "google_jwt_1",
                refreshToken = "google_refresh_1",
                userId = "google-user-1",
                email = "dragon@gmail.com",
                accountType = "GOOGLE",
                expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + 3600L
            )
        )
        val coordinator = BackendSyncCoordinator(
            context = null,
            sessionManager = sessionManager,
            client = SupabaseClient(sessionManager = sessionManager, httpClient = okClient, ioDispatcher = dispatcher)
        )

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = true,
            useLevelLoadingScreen = false,
            startupTimingConfig = zeroTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = connectivity
        )
        advanceUntilIdle()

        // First-time Google user sees username-only prompt instead of skipping straight to HOME
        assertTrue(vm.googleUsernamePrompt.value.visible)
        assertEquals(GameScreenMode.AUTH_SELECTION, vm.screenMode.value)

        // Submit valid username -> transitions to HOME
        vm.updateGooglePromptUsername("WyrmBlade8")
        vm.submitGooglePromptUsername()
        advanceUntilIdle()

        assertFalse(vm.googleUsernamePrompt.value.visible)
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertEquals("WyrmBlade8", vm.guestAccount.value.username)

        // Subsequent startup with same claimed Google user goes directly to HOME without prompt
        val vmReturning = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = true,
            useLevelLoadingScreen = false,
            startupTimingConfig = zeroTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = connectivity
        )
        advanceUntilIdle()
        assertFalse(vmReturning.googleUsernamePrompt.value.visible)
        assertEquals(GameScreenMode.HOME, vmReturning.screenMode.value)
    }

    @Test
    fun `guest upgrade to heaven OTP and guest link with google preserve userId and coins and handle 409 conflict`() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val onlineFlow = MutableStateFlow(true)
        val connectivity = object : ConnectivityChecker {
            override val isConnected: StateFlow<Boolean> = onlineFlow
            override fun isNetworkAvailableNow(): Boolean = onlineFlow.value
        }

        val stableGuestUid = "guest-persistent-uuid"
        var upgradedType = "guest"
        var upgradedMaskedEmail = ""
        var conflictEmail = true

        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val query = req.url.encodedQuery.orEmpty()
                val body = readRequestBody(req)
                when {
                    path.endsWith("/auth/v1/health") ->
                        jsonResp(req, 200, JSONObject().put("ok", true))
                    path.endsWith("/auth/v1/user") && req.method == "PUT" -> {
                        if (conflictEmail) {
                            jsonResp(req, 422, JSONObject().put("msg", "A user with this email address has already been registered"))
                        } else {
                            jsonResp(req, 200, JSONObject().put("id", stableGuestUid))
                        }
                    }
                    path.endsWith("/auth/v1/user") && req.method == "GET" ->
                        jsonResp(
                            req,
                            200,
                            JSONObject().apply {
                                put("id", stableGuestUid)
                                put("is_anonymous", upgradedType == "guest")
                            }
                        )
                    path.endsWith("/auth/v1/verify") -> {
                        upgradedType = "heaven"
                        upgradedMaskedEmail = EmailMasker.mask(body.optString("email"))
                        jsonResp(
                            req,
                            200,
                            JSONObject().apply {
                                put("access_token", "upgraded_heaven_jwt")
                                put("refresh_token", "upgraded_heaven_refresh")
                                put("expires_in", 3600)
                                put("expires_at", (System.currentTimeMillis() / 1000L) + 3600L)
                                put(
                                    "user",
                                    JSONObject().apply {
                                        put("id", stableGuestUid)
                                        put("email", body.optString("email"))
                                        put("email_confirmed_at", "2026-12-01T13:00:00Z")
                                        put("app_metadata", JSONObject().put("providers", JSONArray(listOf("email"))))
                                    }
                                )
                            }
                        )
                    }
                    path.endsWith("/auth/v1/token") && query.contains("grant_type=refresh_token") ->
                        jsonResp(
                            req,
                            200,
                            JSONObject().apply {
                                put("access_token", "linked_google_jwt")
                                put("refresh_token", "linked_google_refresh")
                                put("expires_in", 3600)
                                put("expires_at", (System.currentTimeMillis() / 1000L) + 3600L)
                                put(
                                    "user",
                                    JSONObject().apply {
                                        put("id", stableGuestUid)
                                        put("email", "hero.google@gmail.com")
                                        put("app_metadata", JSONObject().put("providers", JSONArray(listOf("google"))))
                                    }
                                )
                            }
                        )
                    path.endsWith("/functions/v1/account-management") -> {
                        when (body.optString("action")) {
                            "PROMOTE_GUEST" ->
                                jsonResp(req, 200, JSONObject().put("ok", true))
                            "LINK_GUEST_GOOGLE" -> {
                                upgradedType = "google"
                                upgradedMaskedEmail = "he***@gmail.com"
                                jsonResp(
                                    req,
                                    200,
                                    JSONObject().apply {
                                        put("ok", true)
                                        put(
                                            "auth_meta",
                                            JSONObject().apply {
                                                put("is_anonymous", false)
                                                put("masked_email", "he***@gmail.com")
                                                put("providers", JSONArray(listOf("heaven", "google")))
                                            }
                                        )
                                    }
                                )
                            }
                            else -> jsonResp(req, 200, JSONObject().put("ok", true))
                        }
                    }
                    path.endsWith("/functions/v1/get-player-bootstrap") ->
                        jsonResp(
                            req,
                            200,
                            JSONObject().apply {
                                put(
                                    "profile",
                                    JSONObject().apply {
                                        put("username", "GuestVeteran")
                                        put("player_uid", "DK-VET777")
                                        put("account_type", upgradedType)
                                        put("username_claimed", true)
                                    }
                                )
                                put(
                                    "auth_meta",
                                    JSONObject().apply {
                                        put("is_anonymous", upgradedType == "guest")
                                        put("masked_email", upgradedMaskedEmail)
                                        put("email_verified", upgradedType != "guest")
                                        put("providers", JSONArray(listOf(upgradedType)))
                                    }
                                )
                                put("wallet", JSONObject().put("coins", 2400).put("gems", 180))
                                put("xp", JSONObject().put("total_xp", 0))
                            }
                        )
                    else -> jsonResp(req, 404, JSONObject().put("error", "unhandled $path"))
                }
            })
            .build()

        val sessionManager = SessionManager(null)
        sessionManager.save(
            AuthSessionState(
                accessToken = "guest_jwt_init",
                refreshToken = "guest_refresh_init",
                userId = stableGuestUid,
                accountType = "GUEST",
                expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + 3600L
            )
        )
        val client = SupabaseClient(sessionManager = sessionManager, httpClient = okClient, ioDispatcher = dispatcher)
        val coordinator = BackendSyncCoordinator(context = null, sessionManager = sessionManager, client = client)

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = true,
            useLevelLoadingScreen = false,
            startupTimingConfig = zeroTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = connectivity
        )
        advanceUntilIdle()
        assertEquals(2400, vm.progressionState.value.wallet.coins)
        assertEquals(AuthProvider.GUEST, vm.guestAccount.value.authProvider)

        // Existing-email conflict preserves Guest session and balance cleanly
        vm.openHeavenOtpPopup(isUpgradeFromGuest = true)
        vm.updateHeavenEmailInput("already.taken@heaven.gg")
        vm.submitHeavenEmailOtpRequest()
        advanceUntilIdle()
        assertTrue(vm.heavenOtpState.value.errorMessage?.contains("Guest progress has been preserved", ignoreCase = true) == true)
        assertEquals(AuthProvider.GUEST, vm.guestAccount.value.authProvider)
        assertEquals(2400, vm.progressionState.value.wallet.coins)

        // Upgrade with unused email -> preserves user_id, coins, gems
        conflictEmail = false
        vm.updateHeavenEmailInput("veteran@heaven.gg")
        vm.submitHeavenEmailOtpRequest()
        testScheduler.runCurrent()
        vm.pasteHeavenOtpCode("12345678")
        vm.submitHeavenOtpVerification()
        advanceUntilIdle()
        assertEquals(stableGuestUid, sessionManager.current.userId)
        assertEquals(AuthProvider.EMAIL, vm.guestAccount.value.authProvider)
        assertEquals("ve***@heaven.gg", vm.guestAccount.value.maskedEmail)
        assertEquals(2400, vm.progressionState.value.wallet.coins)

        // Link Guest -> Google API preserves user_id and upgrades provider cleanly
        val googleRes = client.linkGuestWithGoogleIdToken("mock-id-token", "mock-nonce")
        assertTrue(googleRes is BackendResult.Success)
        assertEquals(stableGuestUid, (googleRes as BackendResult.Success).data.userId)
        assertEquals("GOOGLE", googleRes.data.accountType)
    }

    @Test
    @Config(qualifiers = "w800dp-h480dp-land")
    fun `settings account tab masks email shows expandable metadata and never exposes tokens or secrets`() {
        val secretAccess = "secret_jwt_should_never_render_999"
        val secretRefresh = "secret_refresh_should_never_render_888"

        composeRule.setContent {
            DragonKingTheme {
                SettingsWindowOverlay(
                    settings = GameSettings(),
                    activeCategory = SettingsCategory.ACCOUNT,
                    onSelectCategory = {},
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
                        playerId = "DK-778899",
                        username = "KnightCinder",
                        accountCreated = true,
                        authProvider = AuthProvider.EMAIL,
                        maskedEmail = "kn***@heaven.gg",
                        createdAtIso = "2026-11-28T09:30:00Z",
                        lastLoginAtIso = "2026-12-01T14:20:00Z"
                    ),
                    authSession = AuthSessionState(
                        accessToken = secretAccess,
                        refreshToken = secretRefresh,
                        userId = "12345678-abcd-efgh-ijkl-987654321000",
                        email = "knight@heaven.gg",
                        maskedEmail = "kn***@heaven.gg",
                        accountType = "HEAVEN",
                        expiresAtEpochSeconds = 9999999999L
                    ),
                    authMetaInfo = AuthMetaInfo(
                        isAnonymous = false,
                        maskedEmail = "kn***@heaven.gg",
                        emailVerified = true,
                        providers = listOf("heaven"),
                        createdAtIso = "2026-11-28T09:30:00Z",
                        lastSignInAtIso = "2026-12-01T14:20:00Z",
                        accountStatus = "Online"
                    )
                )
            }
        }

        composeRule.onNodeWithTag("settings_page_account").assertIsDisplayed()
        composeRule.onNodeWithTag("account_value_username").assertTextContains("KnightCinder")
        composeRule.onNodeWithTag("account_value_masked_email").assertTextContains("kn***@heaven.gg")
        composeRule.onAllNodesWithText(secretAccess, substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText(secretRefresh, substring = true).assertCountEquals(0)

        composeRule.onNodeWithTag("settings_account_advanced_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("account_advanced_panel").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText(secretAccess, substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText(secretRefresh, substring = true).assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land")
    fun `lobby omits logout button and settings left rail bottom logout opens confirmation and signs out`() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        var logoutHttpCalls = 0
        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                if (path.endsWith("/auth/v1/logout")) {
                    logoutHttpCalls++
                    jsonResp(req, 200, JSONObject())
                } else {
                    jsonResp(req, 200, JSONObject())
                }
            })
            .build()

        val sessionManager = SessionManager(null)
        sessionManager.save(
            AuthSessionState(
                accessToken = "lobby_jwt",
                refreshToken = "lobby_refresh",
                userId = "user-lobby-1",
                accountType = "HEAVEN",
                expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + 3600L
            )
        )
        val coordinator = BackendSyncCoordinator(
            context = null,
            sessionManager = sessionManager,
            client = SupabaseClient(sessionManager = sessionManager, httpClient = okClient, ioDispatcher = dispatcher)
        )
        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = false,
            useLevelLoadingScreen = false,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = object : ConnectivityChecker {
                override val isConnected = MutableStateFlow(true)
                override fun isNetworkAvailableNow() = true
            }
        )

        var showSettings by mutableStateOf(false)
        var logoutRequested = false
        composeRule.setContent {
            DragonKingTheme {
                if (!showSettings) {
                    MainLobbyOverlay(
                        selectedLevelNumber = 1,
                        stageName = "Emerald Foothills",
                        bestStars = 3,
                        soundEnabled = true,
                        playerName = "LobbyHero",
                        accountLevel = 3,
                        walletCoins = 500,
                        walletGems = 20,
                        activePlaceholder = null as LobbyPlaceholderSection?,
                        onSelectPlaceholder = {},
                        onDismissPlaceholder = {},
                        onToggleSound = {},
                        onOpenProfile = {},
                        onOpenModeSelection = {},
                        onStartGame = {}
                    )
                } else {
                    SettingsWindowOverlay(
                        settings = GameSettings(),
                        activeCategory = SettingsCategory.CONTROLS,
                        onSelectCategory = {},
                        onClose = { showSettings = false },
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
                        onSwitchOrSignOut = { logoutRequested = true }
                    )
                }
            }
        }

        // Lobby must NOT display any logout button
        composeRule.onNodeWithTag("home_lobby_screen").assertIsDisplayed()
        composeRule.onAllNodesWithTag("lobby_logout_button").assertCountEquals(0)

        // Open Settings and verify Logout button is pinned at the bottom of the left-side menu
        showSettings = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_left_logout_button").assertIsDisplayed()
        val controlsBounds = composeRule.onNodeWithTag(SettingsCategory.CONTROLS.tag).getUnclippedBoundsInRoot()
        val logoutBounds = composeRule.onNodeWithTag("settings_left_logout_button").getUnclippedBoundsInRoot()
        assertTrue(logoutBounds.top > controlsBounds.bottom)
        assertTrue(logoutBounds.left <= controlsBounds.left + 2.dp)

        composeRule.onNodeWithTag("settings_left_logout_button").performClick()
        composeRule.onNodeWithTag("logout_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Are you sure you want to log out of Dragon King?").assertIsDisplayed()
        composeRule.onNodeWithTag("logout_confirm_button").performClick()
        assertTrue(logoutRequested)

        vm.logoutAccount()
        advanceUntilIdle()
        assertEquals(1, logoutHttpCalls)
        assertFalse(sessionManager.current.isSignedIn)
        assertEquals(GameScreenMode.AUTH_SELECTION, vm.screenMode.value)
    }

    @Test
    fun `heaven auth popup refuses back press and closes only when close button is tapped`() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val sessionManager = SessionManager(null)
        val coordinator = BackendSyncCoordinator(
            context = null,
            sessionManager = sessionManager,
            client = SupabaseClient(
                sessionManager = sessionManager,
                httpClient = OkHttpClient.Builder().addInterceptor { chain ->
                    jsonResp(chain.request(), 200, JSONObject())
                }.build(),
                ioDispatcher = dispatcher
            )
        )
        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = false,
            useLevelLoadingScreen = false,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = object : ConnectivityChecker {
                override val isConnected = MutableStateFlow(true)
                override fun isNetworkAvailableNow() = true
            }
        )

        var dialogState by mutableStateOf(
            HeavenOtpFlowState(
                visible = true,
                step = HeavenOtpStep.EMAIL_ENTRY,
                isBusy = true
            )
        )
        var dismissCount = 0
        var backDispatcher: OnBackPressedDispatcher? = null

        composeRule.setContent {
            DragonKingTheme {
                backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
                if (dialogState.visible) {
                    HeavenEmailOtpDialog(
                        state = dialogState,
                        onEmailChange = {},
                        onRequestOtp = {},
                        onOtpDigitChange = { _, _ -> },
                        onPasteOtp = { _, _ -> },
                        onResendOtp = {},
                        onVerifyOtp = {},
                        onBackToEmail = {},
                        onUsernameChange = {},
                        onSubmitUsername = {},
                        onDismiss = {
                            dismissCount++
                            dialogState = dialogState.copy(visible = false)
                        }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("heaven_otp_dialog").assertIsDisplayed()
        // System Back press must NOT close the HEAVEN Auth pop-up
        composeRule.runOnIdle {
            backDispatcher?.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(0, dismissCount)
        composeRule.onNodeWithTag("heaven_otp_dialog").assertIsDisplayed()

        // Tapping [×] button ALWAYS closes the HEAVEN pop-up, even when isBusy = true
        composeRule.onNodeWithTag("heaven_otp_close_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissCount)
        composeRule.onAllNodesWithTag("heaven_otp_dialog").assertCountEquals(0)

        // Verify ViewModel closeHeavenOtpPopup closes cleanly even while busy/in-flight
        vm.openHeavenOtpPopup(isUpgradeFromGuest = false)
        assertTrue(vm.heavenOtpState.value.visible)
        vm.updateHeavenEmailInput("player@heaven.gg")
        vm.submitHeavenEmailOtpRequest()
        vm.closeHeavenOtpPopup()
        assertFalse(vm.heavenOtpState.value.visible)
        advanceUntilIdle()
        assertFalse(vm.heavenOtpState.value.visible)
    }

    @Test
    fun `google credential error mapper produces clear developer console 28444 and cancel diagnostics`() {
        val devError = GoogleCredentialHelper.mapCredentialException(
            ex = GetCredentialCustomException(
                type = "android.credentials.GetCredentialException.TYPE_UNKNOWN",
                errorMessage = "[28444] Developer console is not set up correctly."
            ),
            packageName = "com.heaven.dragonking",
            signingSha1 = "7C:99:A2:C2:8B:85:A0:9C:08:91:35:BF:91:6A:9E:4B:76:BF:BA:1E",
            webClientId = "722400605431-qrjd1pbj3a44dfrjj19m5dnup0b15dme.apps.googleusercontent.com"
        )
        assertTrue(devError is GoogleSignInCredentialResult.Failed)
        val devMsg = (devError as GoogleSignInCredentialResult.Failed).message
        assertTrue(devMsg.contains("28444"))
        assertTrue(devMsg.contains("com.heaven.dragonking"))
        assertTrue(devMsg.contains("7C:99:A2:C2:8B:85:A0:9C:08:91:35:BF:91:6A:9E:4B:76:BF:BA:1E"))
        assertTrue(devMsg.contains("722400605431"))

        val cancelled = GoogleCredentialHelper.mapCredentialException(
            ex = GetCredentialCancellationException("User cancelled selector"),
            packageName = "com.heaven.dragonking",
            signingSha1 = null,
            webClientId = "722400605431-qrjd1pbj3a44dfrjj19m5dnup0b15dme.apps.googleusercontent.com"
        )
        assertTrue(cancelled is GoogleSignInCredentialResult.Cancelled)

        val noCred = GoogleCredentialHelper.mapCredentialException(
            ex = NoCredentialException("No credentials available"),
            packageName = "com.heaven.dragonking",
            signingSha1 = null,
            webClientId = "722400605431-qrjd1pbj3a44dfrjj19m5dnup0b15dme.apps.googleusercontent.com"
        )
        assertTrue(noCred is GoogleSignInCredentialResult.Failed)
    }

    @Test
    fun `logout dialog renders exact prompt and connection lost overlay blocks and recovers`() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val onlineFlow = MutableStateFlow(true)
        val connectivity = object : ConnectivityChecker {
            override val isConnected: StateFlow<Boolean> = onlineFlow
            override fun isNetworkAvailableNow(): Boolean = onlineFlow.value
        }

        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path.endsWith("/auth/v1/health") ->
                        if (onlineFlow.value) jsonResp(req, 200, JSONObject().put("ok", true))
                        else throw IOException("Disconnected")
                    path.endsWith("/auth/v1/user") ->
                        jsonResp(req, 200, JSONObject().put("id", "play-user-1").put("email", "hero@heaven.gg"))
                    path.endsWith("/functions/v1/get-player-bootstrap") ->
                        jsonResp(
                            req,
                            200,
                            JSONObject().apply {
                                put(
                                    "profile",
                                    JSONObject().apply {
                                        put("username", "ArenaHero")
                                        put("player_uid", "DK-ARENA1")
                                        put("account_type", "heaven")
                                        put("username_claimed", true)
                                    }
                                )
                                put("wallet", JSONObject().put("coins", 100).put("gems", 10))
                                put("xp", JSONObject().put("total_xp", 0))
                            }
                        )
                    else -> jsonResp(req, 200, JSONObject())
                }
            })
            .build()

        val sessionManager = SessionManager(null)
        sessionManager.save(
            AuthSessionState(
                accessToken = "play_jwt",
                refreshToken = "play_refresh",
                userId = "play-user-1",
                email = "hero@heaven.gg",
                accountType = "HEAVEN",
                expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + 3600L
            )
        )
        val coordinator = BackendSyncCoordinator(
            context = null,
            sessionManager = sessionManager,
            client = SupabaseClient(sessionManager = sessionManager, httpClient = okClient, ioDispatcher = dispatcher)
        )
        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = false,
            useLevelLoadingScreen = false,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = connectivity
        )

        // Start gameplay, then drop internet -> pauses gameplay & triggers blocking Connection Lost state
        vm.startGame()
        advanceUntilIdle()
        assertEquals(GameScreenMode.PLAYING, vm.screenMode.value)

        onlineFlow.value = false
        advanceUntilIdle()
        assertTrue(vm.isPaused.value)
        assertNotNull(vm.connectionLostState.value)

        // Recover internet & tap Retry -> clears Connection Lost overlay
        onlineFlow.value = true
        vm.retryActiveConnection()
        advanceUntilIdle()
        assertNull(vm.connectionLostState.value)

        // Verify LogoutConfirmationDialog copy in Compose UI
        var confirmedLogout = false
        composeRule.setContent {
            DragonKingTheme {
                LogoutConfirmationDialog(
                    onConfirm = { confirmedLogout = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("logout_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Are you sure you want to log out of Dragon King?").assertIsDisplayed()
        composeRule.onNodeWithTag("logout_confirm_button").performClick()
        assertTrue(confirmedLogout)
    }

    @Test
    fun `connection lost overlay and google username prompt render properly`() {
        var retried = false
        composeRule.setContent {
            DragonKingTheme {
                ConnectionLostBlockingOverlay(
                    message = "Unable to connect to Dragon King servers. Please check your internet connection and try again.",
                    retrying = false,
                    onRetry = { retried = true }
                )
            }
        }
        composeRule.onNodeWithTag("connection_lost_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("connection_lost_retry_button").performClick()
        assertTrue(retried)
    }

    @Test
    fun `google username prompt renders only username input and continue action`() {
        var submitted = false
        composeRule.setContent {
            DragonKingTheme {
                GoogleUsernamePromptDialog(
                    state = GoogleUsernamePromptState(visible = true, usernameInput = "Dragon99"),
                    onUsernameChange = {},
                    onSubmit = { submitted = true },
                    onCancelSignOut = {}
                )
            }
        }
        composeRule.onNodeWithTag("google_username_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("google_username_input").assertIsDisplayed()
        composeRule.onNodeWithTag("google_username_submit").performClick()
        assertTrue(submitted)
    }

    @Test
    fun `validateOrRefreshSession prioritizes verified google and heaven identities over stale is_anonymous`() = runTest {
        SupabaseConfig.setOverrideForTests(testCfg)
        val dispatcher = StandardTestDispatcher(testScheduler)
        var userPayload = JSONObject().apply {
            put("id", "promoted-guest-1")
            put("email", "hero.google@gmail.com")
            put("email_confirmed_at", "2026-12-01T10:00:00Z")
            put("is_anonymous", true)
            put("app_metadata", JSONObject().put("providers", JSONArray(listOf("anonymous", "google"))))
            put(
                "identities",
                JSONArray().put(
                    JSONObject().put("provider", "google")
                )
            )
        }
        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                if (req.url.encodedPath.endsWith("/auth/v1/user")) {
                    jsonResp(req, 200, userPayload)
                } else {
                    jsonResp(req, 200, JSONObject())
                }
            })
            .build()

        val sessionManager = SessionManager(null)
        sessionManager.save(
            AuthSessionState(
                accessToken = "jwt_active",
                refreshToken = "refresh_active",
                userId = "promoted-guest-1",
                accountType = "GUEST",
                expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + 3600L
            )
        )
        val client = SupabaseClient(sessionManager = sessionManager, httpClient = okClient, ioDispatcher = dispatcher)

        val googleRes = client.validateOrRefreshSession()
        assertTrue(googleRes is BackendResult.Success)
        val googleSession = (googleRes as BackendResult.Success).data
        assertEquals("GOOGLE", googleSession.accountType)
        assertTrue(googleSession.linkedProviders.contains("google"))
        assertEquals("he***@gmail.com", googleSession.maskedEmail)

        // Confirmed email identity also takes priority over stale is_anonymous
        userPayload = JSONObject().apply {
            put("id", "promoted-guest-1")
            put("email", "knight@heaven.gg")
            put("email_confirmed_at", "2026-12-01T10:00:00Z")
            put("is_anonymous", true)
            put("app_metadata", JSONObject().put("providers", JSONArray(listOf("email"))))
        }
        val heavenRes = client.validateOrRefreshSession()
        assertTrue(heavenRes is BackendResult.Success)
        val heavenSession = (heavenRes as BackendResult.Success).data
        assertEquals("HEAVEN", heavenSession.accountType)
        assertTrue(heavenSession.linkedProviders.contains("heaven"))
        assertEquals("kn***@heaven.gg", heavenSession.maskedEmail)
    }
}
