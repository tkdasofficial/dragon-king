package com.dragonking.android

import com.dragonking.android.backup.BackupPreferencesRepository
import com.dragonking.android.backup.BackupPreferencesState
import com.dragonking.android.backup.BackupStorageStatus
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
import com.dragonking.android.progression.UsernameValidationResult
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.PlayerProfileStats
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupAndGuestAuthTest {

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
    fun `brand logos adaptive launcher icons black cold start theme XML and zero-permission manifest are valid`() {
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

        // Offline zero-permission check
        assertFalse(manifestText.contains("android.permission.INTERNET"))
        assertFalse(manifestText.contains("android.permission.ACCESS_NETWORK_STATE"))
        assertFalse(manifestText.contains("android.permission.RECORD_AUDIO"))
        assertFalse(manifestText.contains("android.permission.MODIFY_AUDIO_SETTINGS"))
        assertFalse(manifestText.contains("android.permission.BLUETOOTH"))
        assertFalse(manifestText.contains("android.permission.READ_EXTERNAL_STORAGE"))
        assertFalse(manifestText.contains("android.permission.WRITE_EXTERNAL_STORAGE"))
        assertFalse(manifestText.contains("android.permission.MANAGE_EXTERNAL_STORAGE"))

        val v31Text = v31ThemeXml.readText()
        assertTrue(v31Text.contains("windowSplashScreenBackground"))
        assertTrue(v31Text.contains("@android:color/black"))

        val stringsText = stringsXml.readText()
        assertTrue(stringsText.contains("HEAVEN"))
        assertTrue(stringsText.contains("LOCAL SAVE"))
        assertTrue(stringsText.contains("EXPORT BACKUP ZIP"))
        assertTrue(stringsText.contains("IMPORT / RESTORE ZIP"))

        val loadingDragonFile = File(resRoot, "drawable-nodpi/loading_dragon.png")
        assertTrue(loadingDragonFile.exists() && loadingDragonFile.length() > 10_000L)
    }

    @Test
    fun `local username validator enforces strict alphanumeric rules and cryptographic UUID generation`() {
        assertEquals(UsernameValidationResult.Valid, GuestAccountValidator.validateUsername("Dragon77"))
        assertEquals(UsernameValidationResult.Valid, GuestAccountValidator.validateUsername("abc"))
        assertEquals(UsernameValidationResult.Valid, GuestAccountValidator.validateUsername("A1B2C3D4E5F6G7H8"))

        assertTrue(GuestAccountValidator.validateUsername("") is UsernameValidationResult.Invalid)
        assertTrue(GuestAccountValidator.validateUsername("   ") is UsernameValidationResult.Invalid)
        assertTrue(GuestAccountValidator.validateUsername("Dragon King") is UsernameValidationResult.Invalid)
        assertTrue(GuestAccountValidator.validateUsername("Dragon77") is UsernameValidationResult.Valid)
        assertTrue(GuestAccountValidator.validateUsername("dragon_77") is UsernameValidationResult.Invalid)
        assertTrue(GuestAccountValidator.validateUsername("dragon-77") is UsernameValidationResult.Invalid)
        assertTrue(GuestAccountValidator.validateUsername("dragon.77") is UsernameValidationResult.Invalid)
        assertTrue(GuestAccountValidator.validateUsername("Dragon!") is UsernameValidationResult.Invalid)
        assertTrue(GuestAccountValidator.validateUsername("Dragón") is UsernameValidationResult.Invalid)
        assertTrue(GuestAccountValidator.validateUsername("🐉King") is UsernameValidationResult.Invalid)
        assertTrue(GuestAccountValidator.validateUsername("ab") is UsernameValidationResult.Invalid)
        assertTrue(GuestAccountValidator.validateUsername("A1234567890123456") is UsernameValidationResult.Invalid)

        val uuid1 = GuestAccountValidator.generateStablePlayerId()
        val uuid2 = GuestAccountValidator.generateStablePlayerId()
        assertEquals(uuid1, UUID.fromString(uuid1).toString())
        assertEquals(uuid2, UUID.fromString(uuid2).toString())
        assertFalse(uuid1 == uuid2)
    }

    @Test
    fun `first-time launch traverses all 4 startup stages and routes to backup setup with UUID local profile`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val playerRepo = PlayerDataRepository(context = null)
        val settingsRepo = SettingsRepository(context = null)
        val backupPrefsRepo = BackupPreferencesRepository(context = null)

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = playerRepo,
            settingsRepository = settingsRepo,
            backupPreferencesRepository = backupPrefsRepo,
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
                GameScreenMode.BACKUP_STORAGE_SETUP
            ),
            observedModes
        )
        assertFalse(observedModes.contains(GameScreenMode.HOME))
        assertFalse(observedModes.contains(GameScreenMode.PLAYING))
        assertTrue(vm.guestAccount.value.accountCreated)
        assertEquals("DragonHero", vm.guestAccount.value.username)
        assertEquals(AuthProvider.LOCAL, vm.guestAccount.value.authProvider)
        assertEquals(
            vm.guestAccount.value.playerId,
            UUID.fromString(vm.guestAccount.value.playerId).toString()
        )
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

        // Continuing without folder marks backupSetupCompleted and enters HOME lobby
        vm.continueWithoutBackupFolder()
        advanceUntilIdle()
        assertEquals(GameScreenMode.HOME, vm.screenMode.value)
        assertTrue(vm.backupUiState.value.preferences.backupSetupCompleted)
    }

    @Test
    fun `returning local player after setup enters HOME lobby directly without online auth`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val playerRepo = PlayerDataRepository(context = null)
        val settingsRepo = SettingsRepository(context = null)
        val backupPrefsRepo = BackupPreferencesRepository(context = null)

        val fixedUuid = "8f43f35d-7d1e-4b3a-a47d-123456789abc"
        playerRepo.saveBundle(
            PersistedPlayerBundle(
                progression = PlayerProgressionState(
                    wallet = PlayerWallet(coins = 740, gems = 35)
                ),
                profileStats = PlayerProfileStats(
                    playerId = fixedUuid,
                    accountLevel = 4,
                    currentXp = 60,
                    nextLevelXp = 250
                ),
                bestStarsByLevel = mapOf("level-1" to 3),
                unlockedLevelIds = setOf("level-1", "level-2"),
                account = LocalPlayerAccount(
                    playerId = fixedUuid,
                    username = "ReturningKing7",
                    accountCreated = true,
                    authProvider = AuthProvider.LOCAL,
                    createdAtEpochMillis = 1764400000000L
                )
            )
        )
        backupPrefsRepo.update {
            BackupPreferencesState(
                backupSetupCompleted = true,
                storageStatus = BackupStorageStatus.NOT_CONFIGURED
            )
        }

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = playerRepo,
            settingsRepository = settingsRepo,
            backupPreferencesRepository = backupPrefsRepo,
            startWithStartupFlow = true,
            useLevelLoadingScreen = true,
            startupTimingConfig = virtualTimings,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher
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
        assertEquals(fixedUuid, vm.guestAccount.value.playerId)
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
            backupPreferencesRepository = BackupPreferencesRepository(context = null),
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

        assertEquals(GameScreenMode.BACKUP_STORAGE_SETUP, vm.screenMode.value)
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
            backupPreferencesRepository = BackupPreferencesRepository(context = null),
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
                seenEventsTabToday = true,
                dragonPassXp = 250,
                dragonPassCurrentTier = 3,
                dragonPassHasPremium = true,
                dragonPassClaimedKeys = setOf("1:free", "1:premium"),
                royalePityCount = 7,
                claimedAchievementIds = setOf("ach_first_flight")
            ),
            profileStats = PlayerProfileStats(
                playerId = "8f43f35d-7d1e-4b3a-a47d-123456789abc",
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
                playerId = "8f43f35d-7d1e-4b3a-a47d-123456789abc",
                username = "DragonLocal88",
                age = 24,
                accountCreated = true,
                authProvider = AuthProvider.LOCAL,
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
