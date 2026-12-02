package com.dragonking.android

import com.dragonking.android.backend.AuthSessionState
import com.dragonking.android.backend.BackendSyncCoordinator
import com.dragonking.android.backend.ConnectivityChecker
import com.dragonking.android.backend.SessionManager
import com.dragonking.android.backend.SupabaseClient
import com.dragonking.android.backend.SupabaseConfig
import com.dragonking.android.backend.SupabaseRuntimeConfig
import com.dragonking.android.core.LevelBiome
import com.dragonking.android.core.LevelLoadingStep
import com.dragonking.android.core.LoadingExecutionHooks
import com.dragonking.android.core.StartupLoadingStep
import com.dragonking.android.core.StartupTimingConfig
import com.dragonking.android.progression.AuthProvider
import com.dragonking.android.progression.GuestAccountValidator
import com.dragonking.android.progression.LocalPlayerAccount
import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.progression.PlayerProgressionState
import com.dragonking.android.progression.PlayerWallet
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.PlayerProfileStats
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupAndGuestAuthTest {

    @After
    fun resetSupabaseOverride() {
        SupabaseConfig.setOverrideForTests(null)
    }

    private fun jsonOk(req: okhttp3.Request, status: Int, body: JSONObject): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(status)
            .message(if (status < 400) "OK" else "Error")
            .body(body.toString().toResponseBody("application/json".toMediaType()))
            .build()

    private val zeroTimings = StartupTimingConfig(
        blackScreenMillis = 0L,
        heavenFadeInMillis = 0L,
        heavenHoldMillis = 0L,
        heavenFadeOutMillis = 0L,
        bannerMinShowcaseMillis = 0L
    )

    private val virtualTimings = StartupTimingConfig(
        blackScreenMillis = 50L,
        heavenFadeInMillis = 50L,
        heavenHoldMillis = 50L,
        heavenFadeOutMillis = 50L,
        bannerMinShowcaseMillis = 50L
    )

    private fun resolveResRoot(): File {
        val candidates = listOf(
            File("src/main/res"),
            File("app/src/main/res")
        )
        return candidates.first { it.exists() && it.isDirectory }
    }

    private fun resolveManifestFile(): File {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        )
        return candidates.first { it.exists() && it.isFile }
    }

    @Test
    fun `brand logos adaptive launcher icons and black cold start theme XML are valid and configured`() {
        val resRoot = resolveResRoot()
        val dbf = DocumentBuilderFactory.newInstance()

        val heavenXml = File(resRoot, "drawable/ic_heaven_logo.xml")
        val emblemXml = File(resRoot, "drawable/ic_dragon_king_emblem.xml")
        val fgXml = File(resRoot, "drawable/ic_launcher_foreground.xml")
        val bgXml = File(resRoot, "drawable/ic_launcher_background.xml")
        val v31ThemeXml = File(resRoot, "values-v31/themes.xml")
        val stringsXml = File(resRoot, "values/strings.xml")

        assertTrue(heavenXml.exists())
        assertTrue(emblemXml.exists())
        assertTrue(fgXml.exists())
        assertTrue(bgXml.exists())
        assertTrue(v31ThemeXml.exists())
        assertTrue(stringsXml.exists())

        val heavenDoc = dbf.newDocumentBuilder().parse(heavenXml)
        assertEquals("vector", heavenDoc.documentElement.tagName)
        val heavenPaths = heavenDoc.getElementsByTagName("path")
        assertTrue(heavenPaths.length >= 1)
        val heavenFill = heavenPaths.item(0).attributes.getNamedItem("android:fillColor")?.nodeValue
        assertEquals("#FFFFFFFF", heavenFill)

        val emblemDoc = dbf.newDocumentBuilder().parse(emblemXml)
        assertEquals("vector", emblemDoc.documentElement.tagName)
        val emblemPaths = emblemDoc.getElementsByTagName("path")
        assertTrue("Expected rich multi-layer vector paths in emblem", emblemPaths.length >= 10)
        for (i in 0 until emblemPaths.length) {
            val pathData = emblemPaths.item(i).attributes.getNamedItem("android:pathData")?.nodeValue ?: ""
            assertTrue("Path $i exceeded safe aapt2 length", pathData.length < 32768)
        }

        // Foreground & background launcher icons use Dragon King emblem colors, never HEAVEN logo
        val fgContent = fgXml.readText()
        assertFalse(fgContent.contains("ic_heaven_logo"))
        assertEquals("vector", dbf.newDocumentBuilder().parse(fgXml).documentElement.tagName)
        assertEquals("shape", dbf.newDocumentBuilder().parse(bgXml).documentElement.tagName)

        val mipmapDensities = listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
        for (density in mipmapDensities) {
            assertTrue(File(resRoot, "mipmap-$density/ic_launcher.png").length() > 100L)
            assertTrue(File(resRoot, "mipmap-$density/ic_launcher_round.png").length() > 100L)
        }
        assertTrue(File(resRoot, "mipmap-anydpi-v26/ic_launcher.xml").readText().contains("ic_launcher_foreground"))
        assertTrue(File(resRoot, "mipmap-anydpi-v26/ic_launcher_round.xml").readText().contains("ic_launcher_foreground"))

        val manifestText = resolveManifestFile().readText()
        assertTrue(manifestText.contains("@mipmap/ic_launcher"))
        assertTrue(manifestText.contains("@mipmap/ic_launcher_round"))

        val v31Text = v31ThemeXml.readText()
        assertTrue(v31Text.contains("windowSplashScreenBackground"))
        assertTrue(v31Text.contains("@android:color/black"))

        val googleXml = File(resRoot, "drawable/ic_google_logo.xml")
        val guestXml = File(resRoot, "drawable/ic_guest_user.xml")
        val helpXml = File(resRoot, "drawable/ic_help_support.xml")
        assertTrue(googleXml.exists())
        assertTrue(guestXml.exists())
        assertTrue(helpXml.exists())
        assertEquals("vector", dbf.newDocumentBuilder().parse(googleXml).documentElement.tagName)
        assertEquals("vector", dbf.newDocumentBuilder().parse(guestXml).documentElement.tagName)
        assertEquals("vector", dbf.newDocumentBuilder().parse(helpXml).documentElement.tagName)
        val googleText = googleXml.readText()
        assertTrue(googleText.contains("#4285F4"))
        assertTrue(googleText.contains("#34A853"))
        assertTrue(googleText.contains("#FBBC05"))
        assertTrue(googleText.contains("#EA4335"))

        val stringsText = stringsXml.readText()
        assertTrue(stringsText.contains("HEAVEN"))
        assertTrue(stringsText.contains("Terms of Service"))
        assertTrue(stringsText.contains("Privacy Policy"))
        assertTrue(stringsText.contains("Help &amp; Support"))
        assertTrue(stringsText.contains("Create Your Account"))

        val loadingDragonFile = File(resRoot, "drawable-nodpi/loading_dragon.png")
        val authBgFile = File(resRoot, "drawable-nodpi/dragon_king_auth_background.png")
        assertTrue(loadingDragonFile.exists() && loadingDragonFile.length() > 10_000L)
        assertTrue(authBgFile.exists() && authBgFile.length() > 10_000L)
    }

    @Test
    fun `guest username validator enforces strict alphanumeric rules and case-insensitive uniqueness`() {
        val existing = setOf("dragon99", "knight01")

        // Valid cases
        assertTrue(GuestAccountValidator.validateUsername("Dragon77", existing).isValid)
        assertTrue(GuestAccountValidator.validateUsername("abc", existing).isValid)
        assertTrue(GuestAccountValidator.validateUsername("A1B2C3D4E5F6G7H8", existing).isValid)

        // Disallowed formats
        assertFalse(GuestAccountValidator.validateUsername("", existing).isValid)
        assertFalse(GuestAccountValidator.validateUsername("   ", existing).isValid)
        assertFalse(GuestAccountValidator.validateUsername("Dragon King", existing).isValid)
        assertFalse(GuestAccountValidator.validateUsername(" Dragon77", existing).isValid)
        assertFalse(GuestAccountValidator.validateUsername("Dragon77 ", existing).isValid)
        assertFalse(GuestAccountValidator.validateUsername("dragon_77", existing).isValid)
        assertFalse(GuestAccountValidator.validateUsername("dragon-77", existing).isValid)
        assertFalse(GuestAccountValidator.validateUsername("dragon.77", existing).isValid)
        assertFalse(GuestAccountValidator.validateUsername("Dragon!", existing).isValid)
        assertFalse(GuestAccountValidator.validateUsername("Dragón", existing).isValid)
        assertFalse(GuestAccountValidator.validateUsername("🐉King", existing).isValid)

        // Length limits
        assertFalse(GuestAccountValidator.validateUsername("ab", existing).isValid)
        assertFalse(GuestAccountValidator.validateUsername("A1234567890123456", existing).isValid)

        // Case-insensitive uniqueness
        val duplicateCheck = GuestAccountValidator.validateUsername("DRAGON99", existing)
        assertFalse(duplicateCheck.isValid)
        assertTrue(duplicateCheck.errorOrNull?.contains("already taken", ignoreCase = true) == true)
    }

    @Test
    fun `guest age validator enforces integer range 5 to 120`() {
        assertTrue(GuestAccountValidator.validateAge("5").isValid)
        assertTrue(GuestAccountValidator.validateAge("18").isValid)
        assertTrue(GuestAccountValidator.validateAge("120").isValid)

        assertFalse(GuestAccountValidator.validateAge("").isValid)
        assertFalse(GuestAccountValidator.validateAge("0").isValid)
        assertFalse(GuestAccountValidator.validateAge("-4").isValid)
        assertFalse(GuestAccountValidator.validateAge("4").isValid)
        assertFalse(GuestAccountValidator.validateAge("121").isValid)
        assertFalse(GuestAccountValidator.validateAge("abc").isValid)
        assertFalse(GuestAccountValidator.validateAge("12.5").isValid)
        assertFalse(GuestAccountValidator.validateAge(" 18 ").isValid)
    }

    @Test
    fun `first-time launch traverses all 4 startup stages in order and routes to auth selection`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val playerRepo = PlayerDataRepository(context = null)
        val settingsRepo = SettingsRepository(context = null)

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = playerRepo,
            settingsRepository = settingsRepo,
            startWithStartupFlow = true,
            useLevelLoadingScreen = true,
            startupTimingConfig = virtualTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher
        )

        val observedModes = mutableListOf<GameScreenMode>()
        val observedPercents = mutableListOf<Int>()
        val observedSteps = mutableListOf<StartupLoadingStep>()
        val modeJob = launch(start = CoroutineStart.UNDISPATCHED) {
            vm.screenMode.collect {
                if (observedModes.lastOrNull() != it) observedModes.add(it)
            }
        }
        val loadJob = launch(start = CoroutineStart.UNDISPATCHED) {
            vm.mainLoadingState.collect {
                observedPercents.add(it.percent)
                if (observedSteps.lastOrNull() != it.step) observedSteps.add(it.step)
            }
        }

        advanceUntilIdle()
        modeJob.cancel()
        loadJob.cancel()

        assertEquals(
            listOf(
                GameScreenMode.STARTUP_BLACK,
                GameScreenMode.STARTUP_HEAVEN,
                GameScreenMode.STARTUP_BANNER,
                GameScreenMode.STARTUP_MAIN_LOADING,
                GameScreenMode.AUTH_SELECTION
            ),
            observedModes
        )
        assertFalse(observedModes.contains(GameScreenMode.HOME))
        assertFalse(observedModes.contains(GameScreenMode.PLAYING))
        assertEquals(100, vm.mainLoadingState.value.percent)
        assertTrue(vm.mainLoadingState.value.isComplete)
        assertTrue(observedSteps.contains(StartupLoadingStep.CATALOG))
        assertTrue(observedSteps.contains(StartupLoadingStep.SPRITES))
        assertTrue(observedSteps.contains(StartupLoadingStep.TEXTURES))
        assertTrue(observedSteps.contains(StartupLoadingStep.RENDERER))
        assertTrue(observedSteps.contains(StartupLoadingStep.AUDIO))
        assertTrue(observedSteps.contains(StartupLoadingStep.WORLD))
        assertEquals(StartupLoadingStep.READY, observedSteps.last())
        assertTrue(observedPercents.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun `online guest login enforces connectivity then bootstraps server account and enters lobby`() = runTest {
        SupabaseConfig.setOverrideForTests(
            SupabaseRuntimeConfig(
                url = "https://mockproj.supabase.co",
                anonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.mock_anon_key_value",
                googleWebClientId = "123456.apps.googleusercontent.com"
            )
        )
        val dispatcher = StandardTestDispatcher(testScheduler)
        val playerRepo = PlayerDataRepository(context = null)
        val settingsRepo = SettingsRepository(context = null)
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
                        jsonOk(req, 200, JSONObject().put("name", "GoTrue").put("version", "2.0"))
                    path.endsWith("/auth/v1/signup") ->
                        jsonOk(
                            req,
                            200,
                            JSONObject().apply {
                                put("access_token", "guest_jwt_token")
                                put("refresh_token", "guest_refresh_token")
                                put("expires_in", 3600)
                                put("expires_at", (System.currentTimeMillis() / 1000L) + 3600L)
                                put(
                                    "user",
                                    JSONObject().apply {
                                        put("id", "guest-user-1")
                                        put("is_anonymous", true)
                                        put("app_metadata", JSONObject().put("providers", JSONArray(listOf("anonymous"))))
                                    }
                                )
                            }
                        )
                    path.endsWith("/functions/v1/get-player-bootstrap") ->
                        jsonOk(
                            req,
                            200,
                            JSONObject().apply {
                                put(
                                    "profile",
                                    JSONObject().apply {
                                        put("username", "Guest9001")
                                        put("player_uid", "DK-GUEST9001")
                                        put("account_type", "guest")
                                        put("username_claimed", false)
                                        put("created_at", "2026-12-01T10:00:00Z")
                                    }
                                )
                                put("wallet", JSONObject().put("coins", 150).put("gems", 10))
                                put("xp", JSONObject().put("total_xp", 0))
                                put("level_progress", JSONArray().put(JSONObject().put("level_id", "level-1").put("unlocked", true).put("best_stars", 0)))
                            }
                        )
                    else -> jsonOk(req, 404, JSONObject().put("error", "unhandled $path"))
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
            playerDataRepository = playerRepo,
            settingsRepository = settingsRepo,
            startWithStartupFlow = true,
            useLevelLoadingScreen = true,
            startupTimingConfig = zeroTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = connectivity
        )
        advanceUntilIdle()
        assertEquals(GameScreenMode.AUTH_SELECTION, vm.screenMode.value)

        // Strict offline check: guest login must be blocked if internet drops
        onlineFlow.value = false
        vm.signInAsGuestOnline()
        advanceUntilIdle()
        assertEquals(GameScreenMode.AUTH_SELECTION, vm.screenMode.value)
        assertTrue(vm.authActionError.value?.contains("Dragon King servers", ignoreCase = true) == true)

        // Restore internet -> guest login succeeds via backend & hydrates profile
        onlineFlow.value = true
        vm.signInAsGuestOnline()
        advanceUntilIdle()

        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertTrue(vm.guestAccount.value.hasValidAccount)
        assertEquals("Guest9001", vm.guestAccount.value.username)
        assertEquals(AuthProvider.GUEST, vm.guestAccount.value.authProvider)
        assertEquals("DK-GUEST9001", vm.guestAccount.value.playerId)
        assertTrue(vm.authSessionState.value.isSignedIn)

        val persisted = playerRepo.loadInitialBundle()
        assertEquals("Guest9001", persisted.account.username)
        assertEquals(150, persisted.progression.wallet.coins)
    }

    @Test
    fun `returning guest with valid online session validates user hydrates bootstrap and enters lobby`() = runTest {
        SupabaseConfig.setOverrideForTests(
            SupabaseRuntimeConfig(
                url = "https://mockproj.supabase.co",
                anonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.mock_anon_key_value",
                googleWebClientId = "123456.apps.googleusercontent.com"
            )
        )
        val dispatcher = StandardTestDispatcher(testScheduler)
        val playerRepo = PlayerDataRepository(context = null)
        val settingsRepo = SettingsRepository(context = null)
        val onlineFlow = MutableStateFlow(true)
        val connectivity = object : ConnectivityChecker {
            override val isConnected: StateFlow<Boolean> = onlineFlow
            override fun isNetworkAvailableNow(): Boolean = onlineFlow.value
        }

        val sessionManager = SessionManager(null)
        sessionManager.save(
            AuthSessionState(
                accessToken = "valid_guest_jwt",
                refreshToken = "valid_guest_refresh",
                userId = "guest-returning-1",
                accountType = "GUEST",
                expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + 3600L
            )
        )

        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path.endsWith("/auth/v1/health") ->
                        jsonOk(req, 200, JSONObject().put("name", "GoTrue"))
                    path.endsWith("/auth/v1/user") ->
                        jsonOk(
                            req,
                            200,
                            JSONObject().apply {
                                put("id", "guest-returning-1")
                                put("is_anonymous", true)
                                put("app_metadata", JSONObject().put("providers", JSONArray(listOf("anonymous"))))
                            }
                        )
                    path.endsWith("/functions/v1/get-player-bootstrap") ->
                        jsonOk(
                            req,
                            200,
                            JSONObject().apply {
                                put(
                                    "profile",
                                    JSONObject().apply {
                                        put("username", "ReturningKing7")
                                        put("player_uid", "DK-ABCD1234")
                                        put("age", 21)
                                        put("account_type", "guest")
                                        put("username_claimed", true)
                                    }
                                )
                                put("wallet", JSONObject().put("coins", 740).put("gems", 35))
                                put("xp", JSONObject().put("total_xp", 360))
                                put(
                                    "level_progress",
                                    JSONArray()
                                        .put(JSONObject().put("level_id", "level-1").put("unlocked", true).put("best_stars", 3))
                                        .put(JSONObject().put("level_id", "level-2").put("unlocked", true).put("best_stars", 0))
                                )
                            }
                        )
                    else -> jsonOk(req, 404, JSONObject().put("error", "unhandled $path"))
                }
            })
            .build()

        val coordinator = BackendSyncCoordinator(
            context = null,
            sessionManager = sessionManager,
            client = SupabaseClient(sessionManager = sessionManager, httpClient = okClient, ioDispatcher = dispatcher)
        )

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = playerRepo,
            settingsRepository = settingsRepo,
            startWithStartupFlow = true,
            useLevelLoadingScreen = true,
            startupTimingConfig = virtualTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            backendSyncCoordinatorOverride = coordinator,
            connectivityCheckerOverride = connectivity
        )

        val observedModes = mutableListOf<GameScreenMode>()
        val modeJob = launch(start = CoroutineStart.UNDISPATCHED) {
            vm.screenMode.collect {
                if (observedModes.lastOrNull() != it) observedModes.add(it)
            }
        }
        advanceUntilIdle()
        modeJob.cancel()

        assertEquals(
            listOf(
                GameScreenMode.STARTUP_BLACK,
                GameScreenMode.STARTUP_HEAVEN,
                GameScreenMode.STARTUP_BANNER,
                GameScreenMode.STARTUP_MAIN_LOADING,
                GameScreenMode.HOME
            ),
            observedModes
        )
        assertEquals("ReturningKing7", vm.guestAccount.value.username)
        assertEquals("DK-ABCD1234", vm.guestAccount.value.playerId)
        assertEquals(4, vm.profileStats.value.accountLevel)
        assertEquals(740, vm.progressionState.value.wallet.coins)
        assertEquals(35, vm.progressionState.value.wallet.gems)
        assertEquals(setOf("level-1", "level-2"), vm.unlockedLevelIds.value)
        assertEquals(3, vm.bestStarsByLevel.value["level-1"])
    }

    @Test
    fun `main loading failure shows recoverable error without entering lobby and retries cleanly`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var failRendererWarmup = true
        val hooks = object : LoadingExecutionHooks {
            override fun onWarmRenderer() {
                if (failRendererWarmup) {
                    error("Simulated shader buffer fault")
                }
            }
        }

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = true,
            useLevelLoadingScreen = true,
            startupTimingConfig = zeroTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            loadingHooks = hooks
        )
        advanceUntilIdle()

        assertEquals(GameScreenMode.STARTUP_MAIN_LOADING, vm.screenMode.value)
        assertNotNull(vm.mainLoadingState.value.errorMessage)
        assertFalse(vm.mainLoadingState.value.isComplete)

        failRendererWarmup = false
        vm.retryMainLoading()
        advanceUntilIdle()

        assertEquals(GameScreenMode.AUTH_SELECTION, vm.screenMode.value)
        assertEquals(100, vm.mainLoadingState.value.percent)
        assertTrue(vm.mainLoadingState.value.isComplete)
    }

    @Test
    fun `reusable level loading screen handles level 1 start, level 2 transition, error retry, and cancel`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var failLevel2 = false
        val hooks = object : LoadingExecutionHooks {
            override fun onBeforeLevelStep(levelId: String, step: LevelLoadingStep) {
                if (failLevel2 && levelId == "level-2" && step == LevelLoadingStep.BUILD_MAP) {
                    error("Simulated Level 2 tile build failure")
                }
            }
        }

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = PlayerDataRepository(context = null),
            settingsRepository = SettingsRepository(context = null),
            startWithStartupFlow = false,
            useLevelLoadingScreen = true,
            startupTimingConfig = zeroTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
            loadingHooks = hooks
        )

        val l1Modes = mutableListOf<GameScreenMode>()
        val l1Percents = mutableListOf<Int>()
        val mJob = launch(start = CoroutineStart.UNDISPATCHED) {
            vm.screenMode.collect {
                if (l1Modes.lastOrNull() != it) l1Modes.add(it)
            }
        }
        val pJob = launch(start = CoroutineStart.UNDISPATCHED) {
            vm.levelLoadingState.collect { l1Percents.add(it.percent) }
        }

        vm.startGame()
        advanceUntilIdle()
        mJob.cancel()
        pJob.cancel()

        assertTrue(l1Modes.contains(GameScreenMode.LEVEL_LOADING))
        assertEquals(GameScreenMode.PLAYING, vm.screenMode.value)
        assertEquals("level-1", vm.engine.currentLevel.config.id)
        assertEquals(LevelBiome.EMERALD_FOOTHILLS, vm.levelLoadingState.value.biome)
        assertEquals(100, vm.levelLoadingState.value.percent)
        assertTrue(l1Percents.zipWithNext().all { (a, b) -> b >= a })

        // Simulate failing Level 2 transition, recovering via retry, and also testing cancel
        failLevel2 = true
        vm.playNextLevel()
        advanceUntilIdle()
        assertEquals(GameScreenMode.LEVEL_LOADING, vm.screenMode.value)
        assertEquals("level-2", vm.levelLoadingState.value.levelId)
        assertEquals(2, vm.levelLoadingState.value.levelNumber)
        assertEquals(LevelBiome.OBSIDIAN_CRAGS, vm.levelLoadingState.value.biome)
        assertNotNull(vm.levelLoadingState.value.errorMessage)

        failLevel2 = false
        vm.retryLevelLoading()
        advanceUntilIdle()
        assertEquals(GameScreenMode.PLAYING, vm.screenMode.value)
        assertEquals("level-2", vm.engine.currentLevel.config.id)
        assertEquals(100, vm.levelLoadingState.value.percent)

        // Cancel back to lobby during error
        failLevel2 = true
        vm.selectLevel("level-2")
        vm.startGame()
        advanceUntilIdle()
        assertEquals(GameScreenMode.LEVEL_LOADING, vm.screenMode.value)
        vm.cancelLevelLoadingToLobby()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
    }

    @Test
    fun `LocalDbMapper round-trips full PersistedPlayerBundle without data loss`() {
        val today = "2026-11-29"
        val original = PersistedPlayerBundle(
            progression = PlayerProgressionState(
                wallet = PlayerWallet(coins = 1280, gems = 75),
                equippedCharacterId = "red-dragon",
                ownedItemIds = setOf(
                    com.dragonking.android.progression.PlayerCatalog.CHAR_RED_DRAGON_ITEM_ID,
                    com.dragonking.android.progression.PlayerCatalog.COSMETIC_CLASSIC_SCALES,
                    com.dragonking.android.progression.PlayerCatalog.COSMETIC_EMBER_AURA
                ),
                equippedCosmeticId = com.dragonking.android.progression.PlayerCatalog.COSMETIC_EMBER_AURA,
                dailyDateKey = today,
                dailyLoginStreak = 5,
                dailyLoginLastClaimedDate = today,
                dailyMissionProgress = mapOf("mission_coins" to 42, "mission_clears" to 2),
                dailyMissionClaimed = setOf("mission_clears"),
                activityCoinsCollected = 420,
                activityEnemiesDefeated = 19,
                activityLevelClears = 4,
                readMailIds = setOf("mail_1"),
                claimedMailIds = setOf("mail_welcome_starter"),
                deletedMailIds = setOf("mail_old"),
                seenEventsTabToday = true
            ),
            profileStats = PlayerProfileStats(
                playerId = "DK-LOCAL99",
                accountLevel = 6,
                currentXp = 140,
                nextLevelXp = 400,
                totalPlayTimeSeconds = 321.5f,
                totalCoinsCollected = 1280,
                totalEnemiesDefeated = 44,
                totalCratesBurned = 15,
                totalBraziersLit = 9,
                totalLevelClears = 7
            ),
            bestStarsByLevel = mapOf("level-1" to 3, "level-2" to 2),
            unlockedLevelIds = setOf("level-1", "level-2"),
            account = LocalPlayerAccount(
                playerId = "DK-LOCAL99",
                username = "DragonLocal88",
                age = 24,
                accountCreated = true,
                authProvider = AuthProvider.GUEST,
                createdAtEpochMillis = 1764400000000L
            ),
            knownLocalUsernames = setOf("dragonlocal88", "altking")
        )

        val entities = com.dragonking.android.progression.localdb.LocalDbMapper.toEntities(original, nowMillis = 1764400001000L)
        val restored = com.dragonking.android.progression.localdb.LocalDbMapper.fromEntities(
            accountEntity = entities.account,
            progressionEntity = entities.progression,
            statsEntity = entities.stats,
            levelEntities = entities.levels,
            usernameEntities = entities.usernames,
            todayDateKey = today,
            normalizeForDate = PlayerDataRepository.Companion::normalizeForDate
        )

        assertEquals(original.account, restored.account)
        assertEquals(original.progression, restored.progression)
        assertEquals(original.profileStats, restored.profileStats)
        assertEquals(original.bestStarsByLevel, restored.bestStarsByLevel)
        assertEquals(original.unlockedLevelIds, restored.unlockedLevelIds)
        assertEquals(original.knownLocalUsernames, restored.knownLocalUsernames)
    }
}
