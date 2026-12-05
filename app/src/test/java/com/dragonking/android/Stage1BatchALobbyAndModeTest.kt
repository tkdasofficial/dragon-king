package com.dragonking.android

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.MainLobbyOverlay
import com.dragonking.android.ui.ModeSelectionPage
import com.dragonking.android.ui.theme.DragonKingTheme
import com.dragonking.android.world.LevelRegistry
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h400dp-land")
class Stage1BatchALobbyAndModeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun offlineLobbyAndCampaignLevelSelectionWorkCleanlyWithoutOnlineControls() {
        val vm = GameViewModel()
        composeRule.setContent {
            DragonKingTheme {
                val screenMode by vm.screenMode.collectAsState()
                val selectedLevelId by vm.selectedLevelId.collectAsState()
                val unlocked by vm.unlockedLevelIds.collectAsState()
                val stars by vm.bestStarsByLevel.collectAsState()
                val allLevels = LevelRegistry.all
                val idx = allLevels.indexOfFirst { it.config.id == selectedLevelId }.coerceAtLeast(0)
                val stageName = allLevels.getOrNull(idx)?.config?.name ?: LevelRegistry.SANDBOX_LEVEL_NAME

                when (screenMode) {
                    GameScreenMode.HOME -> MainLobbyOverlay(
                        selectedLevelNumber = idx + 1,
                        stageName = stageName,
                        bestStars = stars[selectedLevelId] ?: 0,
                        soundEnabled = true,
                        activePlaceholder = null,
                        onSelectPlaceholder = {},
                        onDismissPlaceholder = {},
                        onToggleSound = {},
                        onOpenProfile = {},
                        onOpenModeSelection = { vm.openModeSelection() },
                        onStartGame = {}
                    )
                    GameScreenMode.CAMPAIGN_LEVEL_SELECT -> ModeSelectionPage(
                        levels = allLevels,
                        unlockedLevelIds = unlocked,
                        selectedLevelId = selectedLevelId,
                        bestStarsByLevel = stars,
                        onSelectLevel = { vm.selectLevel(it) },
                        onClose = { vm.closeCampaignLevelSelection() }
                    )
                    else -> Unit
                }
            }
        }

        // Single-player lobby shows Level Selection & Start without Team Mode, Friends, World Requests, or Voice buttons
        composeRule.onNodeWithTag("lobby_level_select_button").assertIsDisplayed()
        composeRule.onNodeWithTag("lobby_start_button").assertIsDisplayed()
        composeRule.onAllNodesWithTag("lobby_team_mode_button").assertCountEquals(0)
        composeRule.onAllNodesWithTag("lobby_friends_button").assertCountEquals(0)
        composeRule.onAllNodesWithTag("lobby_world_requests_button").assertCountEquals(0)

        // Level Selection opens Campaign Level Selection showing Emerald Foothills (Level 1)
        composeRule.onNodeWithTag("lobby_level_select_button").performClick()
        assertEquals(GameScreenMode.CAMPAIGN_LEVEL_SELECT, vm.screenMode.value)
        composeRule.onNodeWithTag("mode_selection_page").assertIsDisplayed()
        assertEquals(1, LevelRegistry.all.size)
        assertEquals("Emerald Foothills", LevelRegistry.defaultLevel.config.name)
    }
}
