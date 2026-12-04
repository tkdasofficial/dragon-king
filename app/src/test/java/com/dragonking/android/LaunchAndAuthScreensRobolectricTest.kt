package com.dragonking.android

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.dragonking.android.backup.BackupPreferencesState
import com.dragonking.android.backup.BackupRestorePayload
import com.dragonking.android.backup.BackupRestorePreview
import com.dragonking.android.backup.BackupUiState
import com.dragonking.android.backup.PendingFolderBackupDecision
import com.dragonking.android.core.MainLoadingUiState
import com.dragonking.android.core.StartupBannerUiState
import com.dragonking.android.core.StartupLoadingStep
import com.dragonking.android.progression.PersistedPlayerBundle
import com.dragonking.android.settings.GameSettings
import com.dragonking.android.ui.BackupStorageSetupScreen
import com.dragonking.android.ui.DragonKingBannerScreen
import com.dragonking.android.ui.MainGameLoadingScreen
import com.dragonking.android.ui.theme.DragonKingTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LaunchAndAuthScreensRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `post-brand launch loading screens show clean integer 0 to 100 progress without extra branding`() {
        var loadingState by mutableStateOf(
            MainLoadingUiState(
                progressFraction = 0.65f,
                percent = 65,
                step = StartupLoadingStep.TEXTURES
            )
        )
        var showMainLoading by mutableStateOf(false)

        composeRule.setContent {
            DragonKingTheme {
                if (!showMainLoading) {
                    DragonKingBannerScreen(
                        state = StartupBannerUiState(isInitializing = true),
                        onRetry = {}
                    )
                } else {
                    MainGameLoadingScreen(
                        state = loadingState,
                        onRetry = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("startup_banner_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("loading_dragon_artwork").assertExists()
        composeRule.onNodeWithTag("banner_loading_percent").assertTextEquals("0")
        assertEquals(0, composeRule.onAllNodesWithText("DRAGON KING", ignoreCase = true).fetchSemanticsNodes().size)

        showMainLoading = true
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("startup_main_loading_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("loading_dragon_artwork").assertExists()
        composeRule.onNodeWithTag("main_loading_percent").assertTextEquals("65")
        composeRule.onNodeWithTag("main_loading_progress_bar").assertExists()
        assertEquals(0, composeRule.onAllNodesWithText("DRAGON KING", ignoreCase = true).fetchSemanticsNodes().size)

        loadingState = MainLoadingUiState(progressFraction = 1f, percent = 100, step = StartupLoadingStep.READY, isComplete = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("main_loading_percent").assertTextEquals("100")
    }

    @Config(qualifiers = "w800dp-h400dp-land")
    @Test
    fun `backup storage setup screen renders offline prompt, create or select actions, and existing backup restore dialog`() {
        var createClicks = 0
        var selectClicks = 0
        var continueWithoutClicks = 0
        var restoreClicks = 0
        var linkKeepClicks = 0

        var backupState by mutableStateOf(
            BackupUiState(
                preferences = BackupPreferencesState()
            )
        )

        composeRule.setContent {
            DragonKingTheme {
                BackupStorageSetupScreen(
                    playerUsername = "DragonHero",
                    playerId = "12345678-aaaa-4bbb-8ccc-111122223333",
                    backupState = backupState,
                    onCreateAutomatically = { createClicks++ },
                    onSelectFolder = { selectClicks++ },
                    onContinueWithoutFolder = { continueWithoutClicks++ },
                    onConfirmRestoreFolder = { restoreClicks++ },
                    onConfirmLinkFolderWithoutOverwrite = { linkKeepClicks++ },
                    onDismissFolderDecision = {
                        backupState = backupState.copy(pendingFolderBackupDecision = null)
                    },
                    onClearFeedback = {}
                )
            }
        }

        composeRule.waitForIdle()

        composeRule.onNodeWithTag("backup_storage_setup_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_setup_create_auto_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("backup_setup_select_folder_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("backup_setup_skip_button").assertIsDisplayed().performClick()

        assertEquals(1, createClicks)
        assertEquals(1, selectClicks)
        assertEquals(1, continueWithoutClicks)

        val payload = BackupRestorePayload(
            bundle = PersistedPlayerBundle(progression = com.dragonking.android.progression.PlayerProgressionState()),
            settings = GameSettings(),
            createdAtEpochMillis = 1764400000000L,
            appVersion = "1.0"
        )
        val preview = BackupRestorePreview(
            username = "RestoredKing",
            playerId = "12345678-aaaa-4bbb-8ccc-111122223333",
            accountLevel = 5,
            coins = 800,
            gems = 25,
            stagesCleared = 2,
            unlockedStages = 3,
            royalePityCount = 0,
            dragonPassTier = 1,
            dragonPassXp = 0,
            hasPremiumPass = false,
            createdAtEpochMillis = 1764400000000L
        )
        backupState = backupState.copy(
            pendingFolderBackupDecision = PendingFolderBackupDecision(
                treeUri = "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FDragonKing",
                preview = preview,
                payload = payload
            )
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("backup_folder_restore_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_folder_link_keep_button").performClick()
        composeRule.onNodeWithTag("backup_folder_restore_button").performClick()
        assertEquals(1, linkKeepClicks)
        assertEquals(1, restoreClicks)
    }
}
