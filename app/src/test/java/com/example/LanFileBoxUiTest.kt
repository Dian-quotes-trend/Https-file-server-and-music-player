package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LanFileBoxUiTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  private fun scrollAndAssertVisible(listTag: String, nodeTag: String) {
    composeTestRule.onNodeWithTag(listTag).performScrollToNode(hasTestTag(nodeTag))
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(nodeTag).performScrollTo()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(nodeTag).assertIsDisplayed()
  }

  @Test
  fun `overview tab renders hero vitals services quick actions and production badge`() {
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("top_bar_title").assertIsDisplayed().assertTextEquals("Overview")
    composeTestRule.onNodeWithTag("production_version_badge").assertIsDisplayed()

    scrollAndAssertVisible("overview_lazy_list", "overview_hero_card")
    composeTestRule.onNodeWithTag("server_toggle_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_local_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("copy_url_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("qr_toggle_button").assertIsDisplayed()

    scrollAndAssertVisible("overview_lazy_list", "device_telemetry_card")
    scrollAndAssertVisible("overview_lazy_list", "vital_card_battery")
    scrollAndAssertVisible("overview_lazy_list", "vital_card_temperature")
    scrollAndAssertVisible("overview_lazy_list", "vital_card_cpu")
    scrollAndAssertVisible("overview_lazy_list", "vital_card_memory")
    scrollAndAssertVisible("overview_lazy_list", "vital_card_storage")
    scrollAndAssertVisible("overview_lazy_list", "vital_card_network")

    scrollAndAssertVisible("overview_lazy_list", "service_http_card")
    scrollAndAssertVisible("overview_lazy_list", "service_audio_card")
    scrollAndAssertVisible("overview_lazy_list", "service_logs_card")
    composeTestRule.onNodeWithTag("service_logs_card").performClick()
    composeTestRule.waitForIdle()

    scrollAndAssertVisible("overview_lazy_list", "quick_action_controls")
    scrollAndAssertVisible("overview_lazy_list", "quick_action_browser")
    scrollAndAssertVisible("overview_lazy_list", "quick_action_audio")
    scrollAndAssertVisible("overview_lazy_list", "quick_action_config")
    scrollAndAssertVisible("overview_lazy_list", "quick_action_permissions")
    scrollAndAssertVisible("overview_lazy_list", "quick_action_guide")
    scrollAndAssertVisible("overview_lazy_list", "overview_screen_awake_switch")
    scrollAndAssertVisible("overview_lazy_list", "brand_footer")
  }

  @Test
  fun `bottom navigation switches across overview controls and settings sub tabs cleanly`() {
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("nav_tab_controls").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("top_bar_title").assertTextEquals("Controls")
    scrollAndAssertVisible("controls_lazy_list", "host_audio_card")
    scrollAndAssertVisible("controls_lazy_list", "audio_play_button")
    scrollAndAssertVisible("controls_lazy_list", "audio_shuffle_chip")
    scrollAndAssertVisible("controls_lazy_list", "audio_repeat_chip")

    composeTestRule.onNodeWithTag("controls_subtab_hardware").performClick()
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("controls_lazy_list", "host_utilities_card")
    scrollAndAssertVisible("controls_lazy_list", "media_vol_up_button")
    scrollAndAssertVisible("controls_lazy_list", "ring_vol_down_button")
    scrollAndAssertVisible("controls_lazy_list", "ringer_normal_chip")
    scrollAndAssertVisible("controls_lazy_list", "ringer_vibrate_chip")
    scrollAndAssertVisible("controls_lazy_list", "ringer_silent_chip")

    composeTestRule.onNodeWithTag("controls_subtab_status").performClick()
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("controls_lazy_list", "host_capabilities_card")

    composeTestRule.onNodeWithTag("nav_tab_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("top_bar_title").assertTextEquals("Settings")
    scrollAndAssertVisible("settings_lazy_list", "port_input")
    scrollAndAssertVisible("settings_lazy_list", "apply_port_button")
    scrollAndAssertVisible("settings_lazy_list", "boot_switch")
    scrollAndAssertVisible("settings_lazy_list", "wake_lock_switch")
    scrollAndAssertVisible("settings_lazy_list", "wifi_lock_switch")
    scrollAndAssertVisible("settings_lazy_list", "screen_awake_switch")
    scrollAndAssertVisible("settings_lazy_list", "storage_drives_card")
    scrollAndAssertVisible("settings_lazy_list", "refresh_drives_button")
    scrollAndAssertVisible("settings_lazy_list", "gemini_assistant_settings_card")
    scrollAndAssertVisible("settings_lazy_list", "gemini_enabled_switch")
    composeTestRule.onNodeWithTag("gemini_enabled_switch").assertIsOff()

    composeTestRule.onNodeWithTag("settings_subtab_security").performClick()
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("settings_lazy_list", "lan_security_battery_card")
    scrollAndAssertVisible("settings_lazy_list", "pin_lock_switch")
    scrollAndAssertVisible("settings_lazy_list", "pin_code_input")
    scrollAndAssertVisible("settings_lazy_list", "save_pin_button")
    scrollAndAssertVisible("settings_lazy_list", "low_bat_chip_0")
    scrollAndAssertVisible("settings_lazy_list", "low_bat_chip_15")

    composeTestRule.onNodeWithTag("settings_subtab_permissions").performClick()
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("settings_lazy_list", "boot_diagnostics_card")
    scrollAndAssertVisible("settings_lazy_list", "storage_permission_button")
    scrollAndAssertVisible("settings_lazy_list", "camera_permission_button")
    scrollAndAssertVisible("settings_lazy_list", "dnd_permission_button")
    scrollAndAssertVisible("settings_lazy_list", "notification_listener_button")
    scrollAndAssertVisible("settings_lazy_list", "sms_permission_button")
    scrollAndAssertVisible("settings_lazy_list", "location_permission_button")
    scrollAndAssertVisible("settings_lazy_list", "write_settings_button")
    scrollAndAssertVisible("settings_lazy_list", "accessibility_bridge_button")

    composeTestRule.onNodeWithTag("settings_subtab_about").performClick()
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("settings_lazy_list", "about_release_card")
    scrollAndAssertVisible("settings_lazy_list", "setup_guide_card")
    composeTestRule.onNodeWithTag("setup_guide_card").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("nav_tab_overview").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("top_bar_title").assertTextEquals("Overview")
    scrollAndAssertVisible("overview_lazy_list", "overview_hero_card")
  }

  @Test
  fun `quick action shortcuts and system back navigate cleanly across tabs`() {
    composeTestRule.waitForIdle()

    scrollAndAssertVisible("overview_lazy_list", "quick_action_controls")
    composeTestRule.onNodeWithTag("quick_action_controls").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("top_bar_title").assertTextEquals("Controls")
    scrollAndAssertVisible("controls_lazy_list", "host_utilities_card")

    composeTestRule.activityRule.scenario.onActivity { activity ->
      activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("top_bar_title").assertTextEquals("Overview")

    scrollAndAssertVisible("overview_lazy_list", "quick_action_config")
    composeTestRule.onNodeWithTag("quick_action_config").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("top_bar_title").assertTextEquals("Settings")
    scrollAndAssertVisible("settings_lazy_list", "port_input")

    composeTestRule.activityRule.scenario.onActivity { activity ->
      activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("overview_lazy_list", "quick_action_audio")
    composeTestRule.onNodeWithTag("quick_action_audio").performClick()
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("controls_lazy_list", "host_audio_card")

    composeTestRule.activityRule.scenario.onActivity { activity ->
      activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("overview_lazy_list", "quick_action_guide")
    composeTestRule.onNodeWithTag("quick_action_guide").performClick()
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("settings_lazy_list", "setup_guide_card")
  }

  @Test
  fun `phone and bluetooth tab renders dual sim dialer calls contacts and bluetooth sub tabs`() {
    assertEquals(4, BuildConfig.VERSION_CODE)
    assertEquals("4.0", BuildConfig.VERSION_NAME)

    composeTestRule.waitForIdle()
    com.example.lanfilebox.HostPhoneManager.recordRecentCallForTest(
      composeTestRule.activity.applicationContext,
      "*100#",
      "SIM 1",
    )

    composeTestRule.onNodeWithTag("nav_tab_phone_bt").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("top_bar_title").assertTextEquals("Phone & Bluetooth")

    scrollAndAssertVisible("phone_bt_lazy_list", "host_phone_card")
    scrollAndAssertVisible("phone_bt_lazy_list", "sim_selector_row")
    scrollAndAssertVisible("phone_bt_lazy_list", "phone_dial_input")
    scrollAndAssertVisible("phone_bt_lazy_list", "phone_ussd_preset_button")
    composeTestRule.onNodeWithTag("phone_ussd_preset_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("phone_subtab_calls").performClick()
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("phone_bt_lazy_list", "host_today_calls_card")
    scrollAndAssertVisible("phone_bt_lazy_list", "grant_call_log_button")
    scrollAndAssertVisible("phone_bt_lazy_list", "host_recent_calls_card")
    scrollAndAssertVisible("phone_bt_lazy_list", "redial_button_0")
    scrollAndAssertVisible("phone_bt_lazy_list", "clear_call_history_button")
    composeTestRule.onNodeWithTag("clear_call_history_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("phone_subtab_contacts").performClick()
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("phone_bt_lazy_list", "host_contacts_card")
    scrollAndAssertVisible("phone_bt_lazy_list", "grant_contacts_button")
    scrollAndAssertVisible("phone_bt_lazy_list", "add_contact_toggle_button")
    composeTestRule.onNodeWithTag("add_contact_toggle_button").performClick()
    composeTestRule.waitForIdle()

    scrollAndAssertVisible("phone_bt_lazy_list", "contact_name_input")
    composeTestRule.onNodeWithTag("contact_name_input").performTextInput("Alice")
    scrollAndAssertVisible("phone_bt_lazy_list", "contact_number_input")
    composeTestRule.onNodeWithTag("contact_number_input").performTextInput("+256700111222")
    scrollAndAssertVisible("phone_bt_lazy_list", "save_contact_button")
    composeTestRule.onNodeWithTag("save_contact_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("phone_subtab_bt").performClick()
    composeTestRule.waitForIdle()
    scrollAndAssertVisible("phone_bt_lazy_list", "host_bluetooth_card")
    scrollAndAssertVisible("phone_bt_lazy_list", "bt_enable_button")
    scrollAndAssertVisible("phone_bt_lazy_list", "bt_scan_button")
    scrollAndAssertVisible("phone_bt_lazy_list", "bt_settings_button")
  }
}
