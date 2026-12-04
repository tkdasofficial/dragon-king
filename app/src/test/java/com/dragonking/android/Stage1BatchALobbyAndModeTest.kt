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

                when (screenMode) {
                    GameScreenMode.HOME -> MainLobbyOverlay(
                        selectedLevelNumber = idx + 1,
                        stageName = allLevels[idx].config.name,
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

        // Level Selection opens Campaign Level Selection directly
        composeRule.onNodeWithTag("lobby_level_select_button").performClick()
        assertEquals(GameScreenMode.CAMPAIGN_LEVEL_SELECT, vm.screenMode.value)
        composeRule.onNodeWithTag("mode_selection_page").assertIsDisplayed()

        // Hexagons appear in ONE straight horizontal row, left-to-right, distinguishing unlocked vs locked
        val node1 = composeRule.onNodeWithTag("mode_level_node_level-1").getUnclippedBoundsInRoot()
        val node2 = composeRule.onNodeWithTag("mode_level_node_level-2").getUnclippedBoundsInRoot()
        val node3 = composeRule.onNodeWithTag("mode_level_node_level-3").getUnclippedBoundsInRoot()
        assertTrue("Levels must be ordered left to right", node1.right < node2.left && node2.right < node3.left)
        assertTrue(
            "All hexagons must align in one straight horizontal row",
            abs(node1.top.value - node2.top.value) <= 2f && abs(node2.top.value - node3.top.value) <= 2f
        )

        // Level 1 unlocked/selected, Level 2 locked with lock badge
        composeRule.onNodeWithTag("level_2_lock_icon", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("level_2_locked_label").assertIsDisplayed()
        composeRule.onNodeWithText("SELECTED").assertIsDisplayed()

        // Locked level cannot be selected
        composeRule.onNodeWithTag("mode_level_node_level-2").performClick()
        assertEquals("level-1", vm.selectedLevelId.value)
    }
}
