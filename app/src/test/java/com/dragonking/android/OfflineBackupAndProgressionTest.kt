package com.dragonking.android

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.dragonking.android.backup.BackupDocumentStore
import com.dragonking.android.backup.BackupFolderNode
import com.dragonking.android.backup.BackupPathContract
import com.dragonking.android.backup.BackupPreferencesRepository
import com.dragonking.android.backup.BackupRestorePayload
import com.dragonking.android.backup.BackupStorageStatus
import com.dragonking.android.backup.ExternalFolderBackupManager
import com.dragonking.android.backup.FolderInspectionResult
import com.dragonking.android.backup.ZipBackupManager
import com.dragonking.android.backup.ZipImportResult
import com.dragonking.android.progression.AuthProvider
import com.dragonking.android.progression.LocalPlayerAccount
import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.progression.PlayerCatalog
import com.dragonking.android.progression.PlayerDataRepository
import com.dragonking.android.progression.PlayerProgressionState
import com.dragonking.android.progression.PlayerWallet
import com.dragonking.android.progression.localdb.DragonKingDatabase
import com.dragonking.android.settings.ControlMode
import com.dragonking.android.settings.ControlsSettingsState
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.settings.GraphicsQuality
import com.dragonking.android.settings.GraphicsSettingsState
import com.dragonking.android.settings.SettingsRepository
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.PlayerProfileStats
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineBackupAndProgressionTest {

    private class InMemoryBackupDocumentStore : BackupDocumentStore {
        val grants = mutableSetOf<String>()
        val topEntriesByTree = linkedMapOf<String, MutableList<Pair<String, Boolean>>>()
        val textFiles = linkedMapOf<Pair<String, String>, String>()
        val binaryFiles = linkedMapOf<Pair<String, String>, ByteArray>()

        override fun hasPersistedReadWriteGrant(treeUri: String): Boolean = treeUri in grants

        override fun takePersistableGrant(treeUri: String) {
            grants += treeUri
        }

        override fun getDisplayLabel(treeUri: String): String = "Documents/DragonKing"

        override fun listTopLevelEntries(treeUri: String): List<BackupFolderNode>? {
            if (treeUri !in grants) return null
            val entries = topEntriesByTree[treeUri].orEmpty()
            return entries.map { (name, isDir) ->
                object : BackupFolderNode {
                    override val name: String = name
                    override val isDirectory: Boolean = isDir
                    override val relativeChildren: List<BackupFolderNode> = emptyList()
                }
            }
        }

        override fun readTextFile(treeUri: String, relativePath: String): String? =
            textFiles[treeUri to relativePath]

        override fun readBytesFile(treeUri: String, relativePath: String): ByteArray? =
            binaryFiles[treeUri to relativePath]

        override fun writeTextFile(treeUri: String, relativePath: String, content: String): Boolean {
            if (treeUri !in grants) return false
            textFiles[treeUri to relativePath] = content
            return true
        }

        override fun writeBytesFile(
            treeUri: String,
            relativePath: String,
            mimeType: String,
            bytes: ByteArray
        ): Boolean {
            if (treeUri !in grants) return false
            binaryFiles[treeUri to relativePath] = bytes
            return true
        }
    }

    private fun samplePayload(
        playerId: String = "3fa85f64-5717-4562-b3fc-2c963f66afa6",
        username: String = "CinderHero9",
        coins: Int = 920,
        gems: Int = 140
    ): BackupRestorePayload {
        return BackupRestorePayload(
            bundle = PersistedPlayerBundle(
                progression = PlayerProgressionState(
                    wallet = PlayerWallet(coins = coins, gems = gems),
                    equippedCharacterId = "red-dragon",
                    ownedItemIds = setOf(
                        PlayerCatalog.CHAR_RED_DRAGON_ITEM_ID,
                        PlayerCatalog.COSMETIC_CLASSIC_SCALES,
                        PlayerCatalog.COSMETIC_EMBER_AURA
                    ),
                    equippedCosmeticId = PlayerCatalog.COSMETIC_EMBER_AURA,
                    dragonPassXp = 220,
                    dragonPassCurrentTier = 3,
                    dragonPassHasPremium = true,
                    dragonPassClaimedKeys = setOf("1:FREE", "1:PREMIUM", "2:FREE"),
                    royalePityCount = 4,
                    claimedAchievementIds = setOf("ach_first_flight")
                ),
                profileStats = PlayerProfileStats(
                    playerId = playerId,
                    accountLevel = 7,
                    currentXp = 180,
                    nextLevelXp = 450,
                    totalPlayTimeSeconds = 412f,
                    totalCoinsCollected = 1500,
                    totalEnemiesDefeated = 42,
                    totalCratesBurned = 19,
                    totalBraziersLit = 11,
                    totalLevelClears = 6
                ),
                bestStarsByLevel = mapOf("level-1" to 3, "level-2" to 2, "level-3" to 1),
                unlockedLevelIds = setOf("level-1", "level-2", "level-3"),
                account = LocalPlayerAccount(
                    playerId = playerId,
                    username = username,
                    age = 0,
                    accountCreated = true,
                    authProvider = AuthProvider.LOCAL,
                    createdAtEpochMillis = 1764400000000L,
                    lastLoginAtEpochMillis = 1764405000000L
                ),
                knownLocalUsernames = setOf(username.lowercase())
            ),
            settings = GameSettings(
                controls = ControlsSettingsState(controlMode = ControlMode.JOYSTICK, controlOpacity = 0.72f),
                graphics = GraphicsSettingsState().withPreset(GraphicsQuality.HD)
            ),
            createdAtEpochMillis = 1764405000000L,
            appVersion = "1.0"
        )
    }

    @Test
    fun `zip export and import round-trip preserves UUID playerId, LiveOps state, and GameSettings`() {
        val zipManager = ZipBackupManager()
        val original = samplePayload()

        val bytes = zipManager.exportToBytes(original)
        val result = zipManager.inspectAndParseZip(ByteArrayInputStream(bytes))

        assertTrue("Expected valid ZIP parse result, got $result", result is ZipImportResult.Success)
        val success = result as ZipImportResult.Success

        assertEquals(original.bundle.account.playerId, success.preview.playerId)
        assertEquals(original.bundle.account.username, success.preview.username)
        assertEquals(7, success.preview.accountLevel)
        assertEquals(3, success.preview.unlockedStageCount)

        val decoded = success.payload
        assertEquals(original.bundle.account, decoded.bundle.account)
        assertEquals(original.bundle.profileStats, decoded.bundle.profileStats)
        assertEquals(original.bundle.progression.wallet, decoded.bundle.progression.wallet)
        assertEquals(original.bundle.progression.dragonPassXp, decoded.bundle.progression.dragonPassXp)
        assertEquals(original.bundle.progression.dragonPassHasPremium, decoded.bundle.progression.dragonPassHasPremium)
        assertEquals(original.bundle.progression.royalePityCount, decoded.bundle.progression.royalePityCount)
        assertEquals(original.bundle.progression.claimedAchievementIds, decoded.bundle.progression.claimedAchievementIds)
        assertEquals(original.bundle.bestStarsByLevel, decoded.bundle.bestStarsByLevel)
        assertEquals(original.bundle.unlockedLevelIds, decoded.bundle.unlockedLevelIds)
        assertEquals(ControlMode.JOYSTICK, decoded.settings.controls.controlMode)
        assertEquals(GraphicsQuality.HD, decoded.settings.graphics.quality)
    }

    @Test
    fun `zip inspector atomically rejects ZipSlip, corrupted JSON, missing files, and wrong backup version`() {
        val zipManager = ZipBackupManager()

        // 1. ZipSlip path traversal entry
        val zipSlipBytes = ByteArrayOutputStream().use { out ->
            ZipOutputStream(out).use { zos ->
                zos.putNextEntry(ZipEntry("../../etc/passwd"))
                zos.write("bad".toByteArray())
                zos.closeEntry()
            }
            out.toByteArray()
        }
        val zipSlipRes = zipManager.inspectAndParseZip(ByteArrayInputStream(zipSlipBytes))
        assertTrue(zipSlipRes is ZipImportResult.Failure)

        // 2. Wrong backup_version
        val validMap = com.dragonking.android.backup.LocalBackupJsonCodec.encodeFiles(samplePayload()).toMutableMap()
        validMap[BackupPathContract.FILE_BACKUP_VERSION] = """{"backupVersion":99,"appVersion":"1.0","createdAtEpochMillis":1764405000000,"playerId":"3fa85f64-5717-4562-b3fc-2c963f66afa6"}"""
        val wrongVersionBytes = ByteArrayOutputStream().use { out ->
            ZipOutputStream(out).use { zos ->
                validMap.forEach { (name, body) ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(body.toByteArray())
                    zos.closeEntry()
                }
            }
            out.toByteArray()
        }
        val wrongVersionRes = zipManager.inspectAndParseZip(ByteArrayInputStream(wrongVersionBytes))
        assertTrue(wrongVersionRes is ZipImportResult.Failure)

        // 3. Missing required progression JSON
        val missingMap = com.dragonking.android.backup.LocalBackupJsonCodec.encodeFiles(samplePayload()).toMutableMap()
        missingMap.remove(BackupPathContract.FILE_GAME_PROGRESS)
        val missingBytes = ByteArrayOutputStream().use { out ->
            ZipOutputStream(out).use { zos ->
                missingMap.forEach { (name, body) ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(body.toByteArray())
                    zos.closeEntry()
                }
            }
            out.toByteArray()
        }
        val missingRes = zipManager.inspectAndParseZip(ByteArrayInputStream(missingBytes))
        assertTrue(missingRes is ZipImportResult.Failure)

        // 4. Corrupted JSON
        val corruptMap = com.dragonking.android.backup.LocalBackupJsonCodec.encodeFiles(samplePayload()).toMutableMap()
        corruptMap[BackupPathContract.FILE_GAME_SETTINGS] = "{corrupt"
        val corruptBytes = ByteArrayOutputStream().use { out ->
            ZipOutputStream(out).use { zos ->
                corruptMap.forEach { (name, body) ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(body.toByteArray())
                    zos.closeEntry()
                }
            }
            out.toByteArray()
        }
        val corruptRes = zipManager.inspectAndParseZip(ByteArrayInputStream(corruptBytes))
        assertTrue(corruptRes is ZipImportResult.Failure)
    }

    @Test
    fun `external folder manager inspects empty, valid existing, non-empty invalid folders and rotates rolling ZIPs`() {
        val store = InMemoryBackupDocumentStore()
        val manager = ExternalFolderBackupManager(store)
        val treeUri = "content://com.android.externalstorage.documents/tree/primary%3ADocuments"
        store.grants += treeUri

        // 1. Empty folder -> EmptyFolder
        assertEquals(FolderInspectionResult.EmptyFolder, manager.inspectFolder(treeUri))

        // 2. Non-empty unrelated folder -> InvalidNonEmptyFolder
        store.topEntriesByTree[treeUri] = mutableListOf("unrelated.txt" to false)
        assertTrue(manager.inspectFolder(treeUri) is FolderInspectionResult.InvalidNonEmptyFolder)

        // Reset top entries & sync first backup
        store.topEntriesByTree[treeUri] = mutableListOf(BackupPathContract.ROOT_DIR to true)
        val firstPayload = samplePayload(coins = 500, gems = 20)
        val firstSync = manager.initializeAndSyncFolder(treeUri, firstPayload)
        assertTrue(firstSync is com.dragonking.android.backup.BackupOperationResult.Success)
        assertNotNull(store.readTextFile(treeUri, BackupPathContract.FILE_BACKUP_VERSION))
        val firstLatestZip = store.readBytesFile(treeUri, BackupPathContract.FILE_LATEST_ZIP)
        assertNotNull(firstLatestZip)
        assertNull(store.readBytesFile(treeUri, BackupPathContract.FILE_PREVIOUS_ZIP))

        // 3. Inspecting folder now detects ExistingValidBackup
        val existingInspection = manager.inspectFolder(treeUri)
        assertTrue(existingInspection is FolderInspectionResult.ExistingValidBackup)
        assertEquals(500, (existingInspection as FolderInspectionResult.ExistingValidBackup).preview.coins)

        // 4. Second sync rotates first latest_backup.zip -> previous_backup.zip
        val secondPayload = samplePayload(coins = 999, gems = 80)
        val secondSync = manager.syncFolder(treeUri, secondPayload)
        assertTrue(secondSync is com.dragonking.android.backup.BackupOperationResult.Success)
        val previousZip = store.readBytesFile(treeUri, BackupPathContract.FILE_PREVIOUS_ZIP)
        val newLatestZip = store.readBytesFile(treeUri, BackupPathContract.FILE_LATEST_ZIP)
        assertArrayEquals(firstLatestZip, previousZip)
        assertNotNull(newLatestZip)
        assertFalse(firstLatestZip.contentEquals(newLatestZip))

        // 5. Revoked grant fails inspection & sync cleanly
        store.grants.remove(treeUri)
        assertFalse(manager.hasValidFolderAccess(treeUri))
        assertTrue(manager.syncFolder(treeUri, secondPayload) is com.dragonking.android.backup.BackupOperationResult.Error)
    }

    @Test
    fun `GameViewModel offline LiveOps, SecureRandom Luck Royale pity and refund, username save, and atomic ZIP restore work end-to-end`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = InMemoryBackupDocumentStore()
        val folderManager = ExternalFolderBackupManager(store)
        val playerRepo = PlayerDataRepository(context = null)
        val settingsRepo = SettingsRepository(context = null)
        val backupPrefsRepo = BackupPreferencesRepository(context = null)

        val vm = GameViewModel(
            appContext = null,
            playerDataRepository = playerRepo,
            settingsRepository = settingsRepo,
            backupPreferencesRepository = backupPrefsRepo,
            externalFolderBackupManagerOverride = folderManager,
            startWithStartupFlow = false,
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher
        )
        advanceUntilIdle()

        val initialUuid = vm.guestAccount.value.playerId
        assertTrue(initialUuid.isNotBlank())

        // Save valid vs invalid username
        assertFalse(vm.saveLocalUsername("bad name!"))
        assertTrue(vm.saveLocalUsername("SkyWyrm7"))
        advanceUntilIdle()
        assertEquals("SkyWyrm7", vm.guestAccount.value.username)

        // Claim mail to fund Store & Royale
        vm.claimAllMailRewards()
        advanceUntilIdle()

        // Grant enough coins/gems via restore preview for full Royale + Pass testing
        val fundedPayload = samplePayload(
            playerId = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee",
            username = "FundedHero",
            coins = 5000,
            gems = 500
        )
        val zipBytes = ZipBackupManager().exportToBytes(fundedPayload)
        vm.inspectBackupZip(ByteArrayInputStream(zipBytes))
        advanceUntilIdle()
        assertNotNull(vm.backupUiState.value.pendingZipRestore)

        vm.confirmRestoreFromZip()
        advanceUntilIdle()
        assertNull(vm.backupUiState.value.pendingZipRestore)
        // Restored UUID preserved verbatim!
        assertEquals("aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee", vm.guestAccount.value.playerId)
        assertEquals("FundedHero", vm.guestAccount.value.username)
        assertEquals(5000, vm.progressionState.value.wallet.coins)
        assertEquals(500, vm.progressionState.value.wallet.gems)

        // Purchase a store offer (Cinderheart Crest = 300 coins)
        vm.purchaseStoreOffer("offer_crimson_crown")
        advanceUntilIdle()
        assertTrue(PlayerCatalog.COSMETIC_CRIMSON_CROWN in vm.progressionState.value.ownedItemIds)
        assertEquals(4700, vm.progressionState.value.wallet.coins)

        // Luck Royale spins (2x 5-spins = 10 spins >= pityThreshold 10 -> guarantees grand prize SPIN)
        vm.spinLuckRoyale(5)
        vm.spinLuckRoyale(5)
        advanceUntilIdle()
        val outcome = vm.royaleLastOutcome.value
        assertNotNull(outcome)
        assertEquals(5, outcome!!.results.size)
        assertTrue(PlayerCatalog.SKIN_ABYSSAL_WYRM in vm.progressionState.value.ownedItemIds)

        // Claim Dragon Pass tier & Local Achievement
        vm.claimDragonPassTier(2, "PREMIUM")
        advanceUntilIdle()
        assertTrue("2:PREMIUM" in vm.progressionState.value.dragonPassClaimedKeys)

        val vorakAchBefore = vm.effectiveAchievements().first { it.id == "ach_vorak_slayer" }
        assertFalse(vorakAchBefore.unlocked)
        val firstFlightAch = vm.effectiveAchievements().first { it.id == "ach_first_flight" }
        assertTrue(firstFlightAch.unlocked)
        assertTrue(firstFlightAch.rewardClaimed)

        // Folder permission loss detected on evaluate
        val missingUri = "content://com.android.externalstorage.documents/tree/primary%3ALost"
        backupPrefsRepo.update {
            com.dragonking.android.backup.BackupPreferencesState(
                backupSetupCompleted = true,
                backupTreeUri = missingUri,
                storageStatus = BackupStorageStatus.CONFIGURED
            )
        }
        vm.onAppResume()
        advanceUntilIdle()
        assertEquals(BackupStorageStatus.PERMISSION_REQUIRED, vm.backupUiState.value.storageStatus)
    }

    @Test
    fun `Room MIGRATION_2_3 drops legacy sync tables and adds offline LiveOps columns cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v2_v3.db"
        context.deleteDatabase(dbName)

        // Create authentic v2 schema on disk
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS player_account (
                                id INTEGER NOT NULL PRIMARY KEY,
                                playerId TEXT NOT NULL,
                                username TEXT NOT NULL,
                                age INTEGER NOT NULL,
                                accountCreated INTEGER NOT NULL,
                                authProvider TEXT NOT NULL,
                                createdAtEpochMillis INTEGER NOT NULL,
                                updatedAtEpochMillis INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS player_progression (
                                id INTEGER NOT NULL PRIMARY KEY,
                                coins INTEGER NOT NULL,
                                gems INTEGER NOT NULL,
                                equippedCharacterId TEXT NOT NULL,
                                ownedItemIdsSerialized TEXT NOT NULL,
                                equippedCosmeticId TEXT,
                                characterLevelsSerialized TEXT NOT NULL,
                                dailyDateKey TEXT NOT NULL,
                                dailyLoginStreak INTEGER NOT NULL,
                                dailyLoginLastClaimedDate TEXT NOT NULL,
                                dailyMissionProgressSerialized TEXT NOT NULL,
                                dailyMissionClaimedSerialized TEXT NOT NULL,
                                activityCoinsCollected INTEGER NOT NULL,
                                activityEnemiesDefeated INTEGER NOT NULL,
                                activityLevelClears INTEGER NOT NULL,
                                readMailIdsSerialized TEXT NOT NULL,
                                claimedMailIdsSerialized TEXT NOT NULL,
                                deletedMailIdsSerialized TEXT NOT NULL,
                                seenEventsTabToday INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE TABLE IF NOT EXISTS pending_sync_ops (id TEXT NOT NULL PRIMARY KEY, endpoint TEXT NOT NULL, payloadJson TEXT NOT NULL, idempotencyKey TEXT NOT NULL, createdAtEpochMillis INTEGER NOT NULL, attemptCount INTEGER NOT NULL DEFAULT 0, lastAttemptEpochMillis INTEGER NOT NULL DEFAULT 0, lastError TEXT)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS backend_cache (cacheKey TEXT NOT NULL PRIMARY KEY, jsonPayload TEXT NOT NULL, updatedAtEpochMillis INTEGER NOT NULL)")
                        db.execSQL("INSERT INTO player_progression VALUES (1, 250, 15, 'red-dragon', 'char_red_dragon', NULL, '', '2026-12-01', 1, '', '', '', 0, 0, 0, '', '', '', 0)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val db = helper.writableDatabase
        DragonKingDatabase.MIGRATION_2_3.migrate(db)

        // Verify legacy online tables were removed
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('pending_sync_ops', 'backend_cache')").use { c ->
            assertEquals(0, c.count)
        }
        // Verify new LiveOps columns exist and existing row preserved
        db.query("SELECT coins, royalePityCount, dragonPassXp, dragonPassCurrentTier, dragonPassHasPremium, passClaimedKeysSerialized, claimedAchievementIdsSerialized FROM player_progression WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(250, c.getInt(0))
            assertEquals(0, c.getInt(1))
            assertEquals(0, c.getInt(2))
            assertEquals(1, c.getInt(3))
            assertEquals(0, c.getInt(4))
            assertEquals("", c.getString(5))
            assertEquals("", c.getString(6))
        }
        db.close()
        helper.close()
        context.deleteDatabase(dbName)
    }
}
