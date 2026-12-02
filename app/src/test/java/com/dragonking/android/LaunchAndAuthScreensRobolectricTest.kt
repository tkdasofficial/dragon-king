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

    @Config(qualifiers = "w800dp-h400dp-land")
    @Test
    fun `auth screen renders corner branding floating white-blue stack equal guest-more buttons and independent checkboxes`() {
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
        composeRule.onNodeWithTag("auth_version_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_brand_wordmark").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_heaven_button").assertIsDisplayed().assertTextEquals("Sign in with HEAVEN")
        composeRule.onNodeWithTag("auth_google_button").assertIsDisplayed().assertTextEquals("Sign in with Google")
        composeRule.onNodeWithTag("auth_guest_button").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_help_support_button").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_terms_checkbox").assertIsOff()
        composeRule.onNodeWithTag("auth_privacy_checkbox").assertIsOff()

        // Verify HEAVEN and Google are full-width and equal, while Guest and More are equal half-width side-by-side
        val heavenBounds = composeRule.onNodeWithTag("auth_heaven_button").getUnclippedBoundsInRoot()
        val googleBounds = composeRule.onNodeWithTag("auth_google_button").getUnclippedBoundsInRoot()
        val guestBounds = composeRule.onNodeWithTag("auth_guest_button").getUnclippedBoundsInRoot()
        val moreBounds = composeRule.onNodeWithTag("auth_help_support_button").getUnclippedBoundsInRoot()
        val termsBounds = composeRule.onNodeWithTag("auth_terms_row").getUnclippedBoundsInRoot()

        val heavenW = heavenBounds.right.value - heavenBounds.left.value
        val googleW = googleBounds.right.value - googleBounds.left.value
        val guestW = guestBounds.right.value - guestBounds.left.value
        val guestH = guestBounds.bottom.value - guestBounds.top.value
        val moreW = moreBounds.right.value - moreBounds.left.value
        val moreH = moreBounds.bottom.value - moreBounds.top.value

        assertTrue(abs(heavenW - googleW) < 1f)
        assertTrue(abs(guestW - moreW) < 1f)
        assertTrue(abs(guestH - moreH) < 1f)
        assertTrue(heavenW > guestW)
        // Bottom-left checkboxes do not overlap the centered button stack
        assertTrue(termsBounds.right.value <= guestBounds.left.value + 1f)

        // Clicking Guest before accepting BOTH Terms & Privacy triggers warning without continuing
        composeRule.onNodeWithTag("auth_guest_button").performClick()
        composeRule.waitForIdle()
        assertEquals(0, guestClicks)
        composeRule.onNodeWithTag("auth_policy_warning").assertIsDisplayed()

        // Checkboxes toggle independently
        composeRule.onNodeWithTag("auth_terms_checkbox").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_terms_checkbox").assertIsOn()
        composeRule.onNodeWithTag("auth_privacy_checkbox").assertIsOff()

        // Still blocked with only one checkbox checked
        composeRule.onNodeWithTag("auth_guest_button").performClick()
        composeRule.waitForIdle()
        assertEquals(0, guestClicks)

        composeRule.onNodeWithTag("auth_privacy_checkbox").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_terms_checkbox").assertIsOn()
        composeRule.onNodeWithTag("auth_privacy_checkbox").assertIsOn()

        // More button opens Help & Support dialog
        composeRule.onNodeWithTag("auth_help_support_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_frontend_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_frontend_dialog_close").performClick()
        composeRule.waitForIdle()

        // Guest button triggers online Guest Sign-In once policies are accepted
        composeRule.onNodeWithTag("auth_guest_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, guestClicks)
    }
}
