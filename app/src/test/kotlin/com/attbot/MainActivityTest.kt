package com.attbot

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * End-to-end launch smoke test on the JVM: the real [MainActivity] (Hilt injection including
 * Room + DataStore, splash hand-off, edge-to-edge, [AttBotApp] with `hiltViewModel()`) starts on
 * onboarding on a fresh install, saves, and lands on the Room-backed Home screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainActivityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun freshInstallShowsOnboardingAndSavesIntoRealHome() {
        waitForText("Let's set up your semester")
        composeRule.onNodeWithText("AttBot").assertIsDisplayed()
        composeRule.onNodeWithText("Start tracking").performScrollTo().performClick()

        waitForText("Present")
        composeRule.onNodeWithText("Semester 1").assertExists()
        composeRule.onNodeWithText("No classes yet").assertExists()
        composeRule.onNodeWithText("Sample preview").assertDoesNotExist()
    }
}
