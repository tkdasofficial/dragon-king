package com.dragonking.android

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dragonking.android.ui.GameScreenMode
import com.dragonking.android.ui.GameViewModel
import com.dragonking.android.ui.MainLobbyOverlay
import com.dragonking.android.ui.ModeSelectionHubPage
import com.dragonking.android.ui.ModeSelectionPage
import com.dragonking.android.ui.RandomPlayEntryPage
import com.dragonking.android.ui.TeamMode
import com.dragonking.android.ui.theme.DragonKingTheme
import com.dragonking.android.world.LevelRegistry
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun batchA_lobbySplitControls_andUpwardTeamPanelToggle_workWithoutCloseX() {
        val vm = GameViewModel()
        composeRule.setContent {
            DragonKingTheme {
                val screenMode by vm.screenMode.collectAsState()
                val teamMode by vm.teamMode.collectAsState()
                val teamExpanded by vm.teamPanelExpanded.collectAsState()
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
                        onStartGame = {},
                        selectedTeamMode = teamMode,
                        teamPanelExpanded = teamExpanded,
                        onToggleTeamPanel = { vm.toggleTeamPanel() },
                        onSelectTeamMode = { vm.selectTeamMode(it) }
                    )
                    GameScreenMode.MODE_SELECT -> ModeSelectionHubPage(
                        selectedLevelNumber = idx + 1,
                        unlockedCount = unlocked.size,
                        totalLevels = allLevels.size,
                        teamMode = teamMode,
                        onOpenLevelMode = { vm.openCampaignLevelSelection() },
                        onOpenRandomPlay = { vm.openRandomPlayEntry() },
                        onClose = { vm.closeModeSelection() }
                    )
                    GameScreenMode.CAMPAIGN_LEVEL_SELECT -> ModeSelectionPage(
                        levels = allLevels,
                        unlockedLevelIds = unlocked,
                        selectedLevelId = selectedLevelId,
                        bestStarsByLevel = stars,
                        onSelectLevel = { vm.selectLevel(it) },
                        onClose = { vm.closeCampaignLevelSelection() }
                    )
                    GameScreenMode.RANDOM_PLAY_ENTRY -> RandomPlayEntryPage(
                        teamMode = teamMode,
                        onClose = { vm.closeRandomPlayEntry() }
                    )
                    else -> Unit
                }
            }
        }

        // Feature 4: Split side-by-side controls at bottom-right
        val levelBtnBounds = composeRule.onNodeWithTag("lobby_level_select_button").getUnclippedBoundsInRoot()
        val teamBtnBounds = composeRule.onNodeWithTag("lobby_team_mode_button").getUnclippedBoundsInRoot()
        assertTrue("Team button must be square", abs((teamBtnBounds.right - teamBtnBounds.left).value - (teamBtnBounds.bottom - teamBtnBounds.top).value) <= 2f)
        assertTrue("Team button must sit to the right of Level button", teamBtnBounds.left >= levelBtnBounds.right)
        assertTrue("Side-by-side controls must share horizontal band", abs(levelBtnBounds.top.value - teamBtnBounds.top.value) <= 2f)
        assertFalse(vm.teamPanelExpanded.value)

        // Feature 5 & 6: Tapping Team Mode opens panel upward with 3 equal sections (SOLO, DUO, SQUAD) & no X button
        composeRule.onNodeWithTag("lobby_team_mode_button").performClick()
        assertTrue(vm.teamPanelExpanded.value)
        composeRule.onNodeWithTag("lobby_team_panel").assertIsDisplayed()
        val panelBounds = composeRule.onNodeWithTag("lobby_team_panel").getUnclippedBoundsInRoot()
        assertTrue("Team panel must open upward above Team Mode button", panelBounds.bottom <= teamBtnBounds.top)
        composeRule.onAllNodesWithContentDescription("Close").assertCountEquals(0)

        val soloBounds = composeRule.onNodeWithTag("team_mode_option_solo").getUnclippedBoundsInRoot()
        val duoBounds = composeRule.onNodeWithTag("team_mode_option_duo").getUnclippedBoundsInRoot()
        val squadBounds = composeRule.onNodeWithTag("team_mode_option_squad").getUnclippedBoundsInRoot()
        val soloH = (soloBounds.bottom - soloBounds.top).value
        val duoH = (duoBounds.bottom - duoBounds.top).value
        val squadH = (squadBounds.bottom - squadBounds.top).value
        assertTrue("3 team sections must have equal heights", abs(soloH - duoH) <= 2f && abs(duoH - squadH) <= 2f)

        composeRule.onNodeWithTag("team_mode_option_squad").performClick()
        assertEquals(TeamMode.SQUAD, vm.teamMode.value)
        composeRule.onNodeWithTag("team_mode_option_duo").performClick()
        assertEquals(TeamMode.DUO, vm.teamMode.value)

        // Tapping Team Mode again closes panel
        composeRule.onNodeWithTag("lobby_team_mode_button").performClick()
        assertFalse(vm.teamPanelExpanded.value)
        composeRule.onAllNodesWithTag("lobby_team_panel").assertCountEquals(0)

        // Features 1, 2, 3: Left button opens Mode Selection Screen with two large square cards
        composeRule.onNodeWithTag("lobby_level_select_button").performClick()
        assertEquals(GameScreenMode.MODE_SELECT, vm.screenMode.value)
        composeRule.onNodeWithTag("mode_selection_hub_page").assertIsDisplayed()

        val levelCardBounds = composeRule.onNodeWithTag("mode_card_level_mode").getUnclippedBoundsInRoot()
        val randomCardBounds = composeRule.onNodeWithTag("mode_card_random_play").getUnclippedBoundsInRoot()
        assertTrue("LEVEL MODE card must be square", abs((levelCardBounds.right - levelCardBounds.left).value - (levelCardBounds.bottom - levelCardBounds.top).value) <= 2f)
        assertTrue("RANDOM PLAY card must be square", abs((randomCardBounds.right - randomCardBounds.left).value - (randomCardBounds.bottom - randomCardBounds.top).value) <= 2f)

        // RANDOM PLAY opens PvP entry point (placeholder only)
        composeRule.onNodeWithTag("mode_card_random_play").performClick()
        assertEquals(GameScreenMode.RANDOM_PLAY_ENTRY, vm.screenMode.value)
        composeRule.onNodeWithTag("random_play_entry_page").assertIsDisplayed()
        composeRule.onNodeWithTag("random_play_close_button").performClick()
        assertEquals(GameScreenMode.MODE_SELECT, vm.screenMode.value)

        // LEVEL MODE opens redesigned horizontal hexagon Campaign Level Selection
        composeRule.onNodeWithTag("mode_card_level_mode").performClick()
        assertEquals(GameScreenMode.CAMPAIGN_LEVEL_SELECT, vm.screenMode.value)
        composeRule.onNodeWithTag("mode_selection_page").assertIsDisplayed()

        // Feature 7: Hexagons appear in ONE straight horizontal row, left-to-right, distinguishing unlocked vs locked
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
