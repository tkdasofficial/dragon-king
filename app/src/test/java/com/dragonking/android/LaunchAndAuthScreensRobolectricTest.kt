package com.dragonking.android

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.dragonking.android.core.MainLoadingUiState
import com.dragonking.android.core.StartupBannerUiState
import com.dragonking.android.core.StartupLoadingStep
import com.dragonking.android.ui.AuthSelectionScreen
import com.dragonking.android.ui.DragonKingBannerScreen
import com.dragonking.android.ui.MainGameLoadingScreen
import com.dragonking.android.ui.theme.DragonKingTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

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

    @Test
    fun `auth screen renders 5 stacked frontend elements equal icon buttons independent checkboxes and working guest sign-in`() {
        var guestClicks = 0

        composeRule.setContent {
            DragonKingTheme {
                AuthSelectionScreen(
                    onContinueAsGuest = { guestClicks++ }
                )
            }
        }

        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth_selection_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_dragon_background").assertExists()
        composeRule.onNodeWithTag("auth_heaven_button").assertIsDisplayed().assertTextEquals("HEAVEN")
        composeRule.onNodeWithTag("auth_google_button").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_guest_button").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_terms_checkbox").assertIsOff()
        composeRule.onNodeWithTag("auth_privacy_checkbox").assertIsOff()
        composeRule.onNodeWithTag("auth_help_support_button").assertIsDisplayed()

        // No redundant Dragon King branding text on the Auth screen
        assertEquals(0, composeRule.onAllNodesWithText("DRAGON KING", ignoreCase = true).fetchSemanticsNodes().size)

        // Verify Google & Guest buttons have exact equal dimensions and are smaller than HEAVEN button
        val heavenBounds = composeRule.onNodeWithTag("auth_heaven_button").getUnclippedBoundsInRoot()
        val googleBounds = composeRule.onNodeWithTag("auth_google_button").getUnclippedBoundsInRoot()
        val guestBounds = composeRule.onNodeWithTag("auth_guest_button").getUnclippedBoundsInRoot()

        val googleW = googleBounds.right.value - googleBounds.left.value
        val googleH = googleBounds.bottom.value - googleBounds.top.value
        val guestW = guestBounds.right.value - guestBounds.left.value
        val guestH = guestBounds.bottom.value - guestBounds.top.value
        val heavenW = heavenBounds.right.value - heavenBounds.left.value
        val heavenH = heavenBounds.bottom.value - heavenBounds.top.value

        assertTrue(abs(googleW - guestW) < 1f)
        assertTrue(abs(googleH - guestH) < 1f)
        assertTrue(heavenW > googleW && heavenH >= googleH)

        // Checkboxes toggle independently
        composeRule.onNodeWithTag("auth_terms_checkbox").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_terms_checkbox").assertIsOn()
        composeRule.onNodeWithTag("auth_privacy_checkbox").assertIsOff()

        composeRule.onNodeWithTag("auth_privacy_checkbox").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_terms_checkbox").assertIsOn()
        composeRule.onNodeWithTag("auth_privacy_checkbox").assertIsOn()

        // Guest icon button preserves existing Guest Sign-In flow
        composeRule.onNodeWithTag("auth_guest_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, guestClicks)
    }
}
