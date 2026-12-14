package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.core.model.NavTab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisUiRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `all ten tabs render, panic kill-switch opens confirmation, and overview displays ticker, basket status, and equity curve`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("JARVIS").assertIsDisplayed()
        composeRule.onNodeWithText("SIMULATION").assertIsDisplayed()
        composeRule.onNodeWithTag("live_xauusd_ticker").assertIsDisplayed()
        composeRule.onNodeWithTag("panic_kill_switch_button").assertIsDisplayed()
        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_basket_status_card"))
        composeRule.onNodeWithTag("overview_basket_status_card").assertExists()
        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_equity_curve_card"))
        composeRule.onNodeWithTag("overview_equity_curve_card").assertExists()

        // Navigate across all 10 tabs including Voice Assistant
        NavTab.entries.forEach { tab ->
            composeRule.onNodeWithTag("tab_${tab.name.lowercase()}").performScrollTo().performClick()
            composeRule.waitForIdle()
        }

        // Verify Voice Assistant controls
        composeRule.onNodeWithTag("test_voice_greeting_button").assertExists()
        composeRule.onNodeWithTag("speak_daily_briefing_button").assertExists()

        // Verify Settings tab exposes independent DEMO ACCOUNT & LIVE ACCOUNT profiles and manual authorization controls
        composeRule.onNodeWithTag("tab_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_emergency_close_all_button").assertExists()
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("demo_account_profile_card"))
        composeRule.onNodeWithTag("enable_demo_auto_execution_button").assertExists()
        composeRule.onNodeWithTag("disarm_demo_button").assertExists()
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("live_account_profile_card"))
        composeRule.onNodeWithTag("enable_live_auto_execution_button").assertExists()
        composeRule.onNodeWithTag("disarm_live_button").assertExists()

        // Trigger global Panic Kill-Switch dialog from header
        composeRule.onNodeWithTag("panic_kill_switch_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_emergency_close_button").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun `narrow 320dp phone screen displays header, ticker, kill switch, and settings without clipping`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("JARVIS").assertIsDisplayed()
        composeRule.onNodeWithTag("live_xauusd_ticker").assertIsDisplayed()
        composeRule.onNodeWithTag("panic_kill_switch_button").assertIsDisplayed()

        composeRule.onNodeWithTag("tab_settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("demo_account_profile_card"))
        composeRule.onNodeWithTag("enable_demo_auto_execution_button").assertExists()
        composeRule.onNodeWithTag("disarm_demo_button").assertExists()
    }
}
