package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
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
    fun `top-right extendable menu opens vertical tabs, kill-switch is in settings only, and overview shows monolith telemetry`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("JARVIS").assertIsDisplayed()
        composeRule.onNodeWithText("MT5 BRIDGE").assertIsDisplayed()
        composeRule.onNodeWithText("SIMULATION").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_menu_toggle_button").assertIsDisplayed()
        composeRule.onNodeWithTag("extendable_nav_menu").assertDoesNotExist()
        composeRule.onNodeWithTag("live_xauusd_ticker").assertIsDisplayed()
        // Kill switch was removed from the top header and moved into Settings
        composeRule.onNodeWithTag("panic_kill_switch_button").assertDoesNotExist()

        // Verify redesigned Overview cyber-glass sections & real-data Floating P/L surfaces
        composeRule.onNodeWithTag("overview_floating_pnl_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("overview_kpi_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_balance_card").assertExists()
        composeRule.onNodeWithTag("kpi_equity_floating_card").assertExists()
        composeRule.onNodeWithTag("kpi_free_margin_card").assertExists()
        composeRule.onNodeWithTag("kpi_positions_card").assertExists()
        composeRule.onNodeWithTag("kpi_drawdown_card").assertExists()

        // Verify XAUUSD live price feed card (defaults to 0.00 offline); Auto-Pilot lives in top-right menu bar
        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_live_price_feed_card"))
        composeRule.onNodeWithTag("overview_live_price_feed_card").assertIsDisplayed()
        composeRule.onNodeWithTag("jarvis_autopilot_card").assertDoesNotExist()

        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_connection_status_card"))
        composeRule.onNodeWithTag("overview_connection_status_card").assertExists()

        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_latest_signal_card"))
        composeRule.onNodeWithTag("overview_latest_signal_card").assertExists()
        composeRule.onNodeWithTag("execution_lifecycle_pill").assertExists()

        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_quick_actions_card"))
        composeRule.onNodeWithTag("arm_engine_button").assertExists()
        composeRule.onNodeWithTag("manual_scan_button").assertExists()
        composeRule.onNodeWithTag("auto_execution_switch").assertExists()

        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_decision_layer"))
        composeRule.onNodeWithTag("overview_decision_layer").assertExists()

        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_basket_status_card"))
        composeRule.onNodeWithTag("overview_basket_status_card").assertExists()
        composeRule.onNodeWithTag("overview_risk_protection_section", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("overview_trailing_floor_section", useUnmergedTree = true).assertExists()

        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_equity_curve_card"))
        composeRule.onNodeWithTag("overview_equity_curve_card").assertExists()

        // Open top-right extendable menu, verify Auto-Pilot switch is inside, and navigate across all tabs
        NavTab.entries.forEachIndexed { idx, tab ->
            composeRule.onNodeWithTag("nav_menu_toggle_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("extendable_nav_menu").assertIsDisplayed()
            if (idx == 0) {
                composeRule.onNodeWithTag("jarvis_autopilot_card").assertIsDisplayed()
                composeRule.onNodeWithTag("jarvis_autopilot_switch", useUnmergedTree = true).assertExists()
            }
            composeRule.onNodeWithTag("tab_${tab.name.lowercase()}").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 3_000) {
                runCatching {
                    composeRule.onNodeWithTag("extendable_nav_menu").assertDoesNotExist()
                    true
                }.getOrDefault(false)
            }
        }

        // Verify Voice Assistant + Audio Alerts & Haptic Feedback controls (last tab selected)
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                composeRule.onNodeWithTag("voice_assistant_lazy_list").assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("voice_assistant_lazy_list")
            .performScrollToNode(hasTestTag("alerts_haptics_master_card"))
        composeRule.onNodeWithTag("alerts_haptics_master_card", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("audio_alerts_switch").assertExists()
        composeRule.onNodeWithTag("haptic_feedback_switch").assertExists()
        composeRule.onNodeWithTag("voice_assistant_lazy_list")
            .performScrollToNode(hasTestTag("alert_rules_card"))
        composeRule.onNodeWithTag("test_alert_take_profit_button").assertExists().performClick()
        composeRule.onNodeWithTag("test_alert_margin_button").assertExists().performClick()
        composeRule.onNodeWithTag("test_alert_disarm_button").assertExists().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("voice_assistant_lazy_list")
            .performScrollToNode(hasTestTag("test_voice_greeting_button"))
        composeRule.onNodeWithTag("test_voice_greeting_button").assertExists()
        composeRule.onNodeWithTag("speak_daily_briefing_button").assertExists()

        // Open menu -> Settings, verify DEMO/LIVE profiles, alert summary, and relocated Panic Kill-Switch
        composeRule.onNodeWithTag("nav_menu_toggle_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_settings").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                composeRule.onNodeWithTag("settings_lazy_list").assertExists()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("panic_kill_switch_button"))
        composeRule.onNodeWithTag("panic_kill_switch_button").assertExists()
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("demo_account_profile_card"))
        composeRule.onNodeWithTag("enable_demo_auto_execution_button").assertExists()
        composeRule.onNodeWithTag("disarm_demo_button").assertExists()
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("live_account_profile_card"))
        composeRule.onNodeWithTag("enable_live_auto_execution_button").assertExists()
        composeRule.onNodeWithTag("disarm_live_button").assertExists()
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("settings_alerts_summary_card"))
        composeRule.onNodeWithTag("open_alerts_tab_button").assertExists()

        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("mode_simulation"))
        composeRule.onNodeWithTag("mode_simulation").assertExists()
        composeRule.onNodeWithTag("mode_mt5_bridge").assertExists()

        // Trigger Panic Kill-Switch from Settings tab
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("panic_kill_switch_button"))
        composeRule.onNodeWithTag("panic_kill_switch_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                composeRule.onNodeWithTag("confirm_emergency_close_button").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }

    @Test
    fun `one-tap Try Sim launches realistic live simulation mode with interactive controls and Exit Sim returns cleanly`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("MT5 BRIDGE").assertIsDisplayed()
        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_live_price_feed_card"))
        composeRule.onNodeWithTag("start_simulation_button", useUnmergedTree = true).assertExists().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithText("SIMULATION").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("stop_simulation_button", useUnmergedTree = true).assertExists()

        // Open Live Trading tab and verify interactive simulation controls appear
        composeRule.onNodeWithTag("nav_menu_toggle_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_live_trading").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 4_000) {
            runCatching {
                composeRule.onNodeWithTag("live_trading_lazy_list").assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("live_trading_lazy_list")
            .performScrollToNode(hasTestTag("interactive_xauusd_chart_card"))
        composeRule.onNodeWithTag("interactive_xauusd_chart_card").assertExists()
        composeRule.onNodeWithTag("chart_mode_line_button", useUnmergedTree = true)
            .assertExists()
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("chart_mode_candles_button", useUnmergedTree = true)
            .assertExists()
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("chart_toggle_ema9", useUnmergedTree = true)
            .assertExists()
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("chart_zoom_in_button", useUnmergedTree = true)
            .assertExists()
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("chart_reset_view_button", useUnmergedTree = true)
            .assertExists()
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithTag("live_trading_lazy_list")
            .performScrollToNode(hasTestTag("simulation_controls_card"))
        composeRule.onNodeWithTag("simulation_controls_card").assertExists()
        composeRule.onNodeWithTag("sim_impulse_up_button").assertExists().performClick()
        composeRule.waitForIdle()

        // Return to Overview and exit simulation back to MT5 BRIDGE
        composeRule.onNodeWithTag("nav_menu_toggle_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_overview").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 4_000) {
            runCatching {
                composeRule.onNodeWithTag("overview_lazy_list").assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_live_price_feed_card"))
        composeRule.onNodeWithTag("stop_simulation_button", useUnmergedTree = true).assertExists().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithText("MT5 BRIDGE").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun `narrow 320dp phone screen displays top-right menu trigger, floating pnl, kpis, ticker, and settings kill-switch without clipping`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("JARVIS").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_menu_toggle_button").assertIsDisplayed()
        composeRule.onNodeWithTag("live_xauusd_ticker").assertIsDisplayed()
        composeRule.onNodeWithTag("panic_kill_switch_button").assertDoesNotExist()
        composeRule.onNodeWithTag("overview_floating_pnl_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("overview_kpi_strip").assertExists()

        composeRule.onNodeWithTag("nav_menu_toggle_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_settings").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("extendable_nav_menu").assertDoesNotExist()
                composeRule.onNodeWithTag("settings_lazy_list").assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("panic_kill_switch_button"))
        composeRule.onNodeWithTag("panic_kill_switch_button").assertExists()
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("demo_account_profile_card"))
        composeRule.onNodeWithTag("enable_demo_auto_execution_button").assertExists()
        composeRule.onNodeWithTag("disarm_demo_button").assertExists()
    }

    @Test
    @Config(qualifiers = "w1024dp-h720dp-xxhdpi")
    fun `expanded tablet layout gives full width to monolith overview and opens vertical menu from top-right corner`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("JARVIS").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_menu_toggle_button").assertIsDisplayed()
        val tickerBounds = composeRule.onNodeWithTag("live_xauusd_ticker").fetchSemanticsNode().boundsInRoot
        val menuBtnBounds = composeRule.onNodeWithTag("nav_menu_toggle_button").fetchSemanticsNode().boundsInRoot
        assert(menuBtnBounds.left >= tickerBounds.right - 1f) {
            "Expected menu button on the right side of ticker (menuBtn.left=${menuBtnBounds.left}, ticker.right=${tickerBounds.right})"
        }
        composeRule.onNodeWithTag("extendable_nav_menu").assertDoesNotExist()
        composeRule.onNodeWithTag("panic_kill_switch_button").assertDoesNotExist()
        composeRule.onNodeWithTag("header_tf_m1").assertIsDisplayed()
        composeRule.onNodeWithTag("overview_floating_pnl_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("overview_kpi_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_latest_signal_card"))
        composeRule.onNodeWithTag("overview_latest_signal_card").assertExists()
        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_decision_layer"))
        composeRule.onNodeWithTag("overview_decision_layer").assertExists()
        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_connection_status_card"))
        composeRule.onNodeWithTag("overview_connection_status_card").assertExists()

        // Extend top-right menu, inspect top-to-bottom sections, and jump to Settings
        composeRule.onNodeWithTag("nav_menu_toggle_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("extendable_nav_menu").assertIsDisplayed()
        val menuPanelBounds = composeRule.onNodeWithTag("extendable_nav_menu").fetchSemanticsNode().boundsInRoot
        assert(menuPanelBounds.right >= menuBtnBounds.left) {
            "Expected extendable menu panel anchored on the right side (panel.right=${menuPanelBounds.right}, menuBtn.left=${menuBtnBounds.left})"
        }
        composeRule.onNodeWithTag("jarvis_autopilot_card").assertIsDisplayed()
        composeRule.onNodeWithText("Trading").assertIsDisplayed()
        composeRule.onNodeWithText("System").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tab_settings").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            runCatching {
                composeRule.onNodeWithTag("settings_lazy_list").assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("panic_kill_switch_button"))
        composeRule.onNodeWithTag("panic_kill_switch_button").assertExists()
    }

    @Test
    fun `MT5 server configuration screen opens from settings, renders socket status and credentials form, and validates port`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_menu_toggle_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_settings").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("extendable_nav_menu").assertDoesNotExist()
                composeRule.onNodeWithTag("settings_lazy_list").assertExists()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("settings_lazy_list")
            .performScrollToNode(hasTestTag("open_mt5_server_screen_button"))
        composeRule.onNodeWithTag("open_mt5_server_screen_button")
            .assertExists()
            .performScrollTo()
            .performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("mt5_server_lazy_list").assertExists()
                true
            }.getOrDefault(false)
        }

        // Real-time socket status & monitor card
        composeRule.onNodeWithTag("mt5_socket_status_card").assertExists()
        composeRule.onNodeWithTag("mt5_live_monitor_switch").assertExists()
        composeRule.onNodeWithTag("mt5_refresh_probe_button").assertExists()

        // Host, port, login, password, bearer token form
        composeRule.onNodeWithTag("mt5_server_lazy_list")
            .performScrollToNode(hasTestTag("mt5_server_form_card"))
        composeRule.onNodeWithTag("mt5_scheme_http_button").assertExists()
        composeRule.onNodeWithTag("mt5_scheme_https_button").assertExists()
        composeRule.onNodeWithTag("mt5_host_input").assertExists()
        composeRule.onNodeWithTag("mt5_port_input").assertExists()
        composeRule.onNodeWithTag("mt5_login_input").assertExists()
        composeRule.onNodeWithTag("mt5_password_input").assertExists()
        composeRule.onNodeWithTag("mt5_bearer_token_input").assertExists()

        // Action buttons
        composeRule.onNodeWithTag("mt5_save_and_test_button").assertExists()
        composeRule.onNodeWithTag("mt5_probe_socket_button").assertExists()
        composeRule.onNodeWithTag("mt5_verify_account_button").assertExists()

        // Inline port validation
        composeRule.onNodeWithTag("mt5_port_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("mt5_port_input").performTextInput("99999")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Port must be 1–65535").assertExists()
    }

    @Test
    fun `dashboard shows active positions, trailing floor visualizer, and risk gauges, and Tune Risk opens interactive presets and sliders`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_active_positions_card"))
        composeRule.onNodeWithTag("overview_active_positions_card").assertExists()

        composeRule.onNodeWithTag("overview_lazy_list")
            .performScrollToNode(hasTestTag("overview_basket_status_card"))
        composeRule.onNodeWithTag("trailing_floor_visualizer", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("risk_protection_gauge_row", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("overview_tune_risk_button", useUnmergedTree = true)
            .assertExists()
            .performScrollTo()
            .performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("risk_management_lazy_list").assertExists()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("risk_management_lazy_list")
            .performScrollToNode(hasTestTag("interactive_trailing_controls_card"))
        composeRule.onNodeWithTag("interactive_trailing_controls_card").assertExists()
        composeRule.onNodeWithTag("risk_preset_conservative")
            .assertExists()
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("PREVIEWING").assertExists()
        composeRule.onNodeWithTag("revert_thresholds_button").assertExists()
        composeRule.onNodeWithTag("slider_max_loss_inc").assertExists().performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("apply_live_thresholds_button")
            .assertExists()
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithText("SYNCED").assertExists()
                true
            }.getOrDefault(false)
        }
    }
}
