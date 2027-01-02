package com.example

import com.example.lanfilebox.hub.AppIntentCommand
import com.example.lanfilebox.hub.AppIntentRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppIntentRouterTest {

  @Test
  fun parseUriString_routesSupportedLanFileBoxDeepLinks() {
    assertEquals(AppIntentCommand.SetServerRunning(true), AppIntentRouter.parseUriString("lanfilebox://server/start"))
    assertEquals(AppIntentCommand.SetServerRunning(false), AppIntentRouter.parseUriString("lanfilebox://server/stop"))
    assertEquals(AppIntentCommand.OpenMainTab(FsiScheduler.TAB_SETTINGS_SERVER), AppIntentRouter.parseUriString("lanfilebox://settings"))
    assertEquals(AppIntentCommand.OpenMainTab(FsiScheduler.TAB_CONTROLS_AUDIO), AppIntentRouter.parseUriString("lanfilebox://controls"))
    assertEquals(AppIntentCommand.OpenMusicPlayer, AppIntentRouter.parseUriString("lanfilebox://music"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_HUB), AppIntentRouter.parseUriString("lanfilebox://hub"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_HUB), AppIntentRouter.parseUriString("lanfilebox://fsi"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_HUB), AppIntentRouter.parseUriString("lanfilebox://launch_fsi"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_FILES), AppIntentRouter.parseUriString("lanfilebox://files"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_LUDO), AppIntentRouter.parseUriString("lanfilebox://games/ludo"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_CHESS), AppIntentRouter.parseUriString("lanfilebox://games/chess"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_WHATSAPP), AppIntentRouter.parseUriString("lanfilebox://whatsapp"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_MESSAGES), AppIntentRouter.parseUriString("lanfilebox://messages"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_ALERTS), AppIntentRouter.parseUriString("lanfilebox://alerts"))
    assertEquals(
      AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_QUICK_CONTROLS),
      AppIntentRouter.parseUriString("lanfilebox://quick_controls"),
    )
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_TOUCH), AppIntentRouter.parseUriString("lanfilebox://touch"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_PHONE), AppIntentRouter.parseUriString("lanfilebox://phone"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_ASSISTANT), AppIntentRouter.parseUriString("lanfilebox://assistant"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_WIFI_DIRECT), AppIntentRouter.parseUriString("lanfilebox://wifi_direct"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_WIFI_DIRECT), AppIntentRouter.parseUriString("lanfilebox://p2p"))
    assertEquals(
      AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_BROWSER, browserUrl = "https://example.com/docs"),
      AppIntentRouter.parseUriString("lanfilebox://browser?url=https%3A%2F%2Fexample.com%2Fdocs"),
    )
  }

  @Test
  fun parseFeatureString_normalizesNaturalLanguageAppActionsParameters() {
    assertEquals(AppIntentCommand.SetServerRunning(true), AppIntentRouter.parseFeatureString("Start Server"))
    assertEquals(AppIntentCommand.SetServerRunning(false), AppIntentRouter.parseFeatureString("turn off server"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_FILES), AppIntentRouter.parseFeatureString("File Manager"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_HUB), AppIntentRouter.parseFeatureString("Launch FSI"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_HUB), AppIntentRouter.parseFeatureString("open fsi"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_HUB), AppIntentRouter.parseFeatureString("FSI"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_HUB), AppIntentRouter.parseFeatureString("Full Screen Hub"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_LUDO), AppIntentRouter.parseFeatureString("Play Ludo!"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_CHESS), AppIntentRouter.parseFeatureString("play-chess"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_MESSAGES), AppIntentRouter.parseFeatureString("Messages"))
    assertEquals(AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_TOUCH), AppIntentRouter.parseFeatureString("Touchpad"))
    assertEquals(AppIntentCommand.OpenMusicPlayer, AppIntentRouter.parseFeatureString("Music Player"))
    assertEquals(
      AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_BROWSER, browserUrl = "http://192.168.1.5:8080"),
      AppIntentRouter.parseFeatureString("Web Browser", "http://192.168.1.5:8080"),
    )
    assertNull(AppIntentRouter.parseFeatureString("delete all files"))
    assertNull(AppIntentRouter.parseFeatureString("   "))
  }

  @Test
  fun sanitizeWebUrl_allowsOnlyHttpAndHttpsWithHost() {
    assertEquals("https://example.com/path?a=1", AppIntentRouter.sanitizeWebUrl("https://example.com/path?a=1"))
    assertEquals("http://localhost:8080", AppIntentRouter.sanitizeWebUrl(" http://localhost:8080 "))
    assertNull(AppIntentRouter.sanitizeWebUrl("javascript:alert(1)"))
    assertNull(AppIntentRouter.sanitizeWebUrl("file:///etc/passwd"))
    assertNull(AppIntentRouter.sanitizeWebUrl("content://com.example/secret"))
    assertNull(AppIntentRouter.sanitizeWebUrl("data:text/html,<script>alert(1)</script>"))
    assertNull(AppIntentRouter.sanitizeWebUrl("https://"))
    assertNull(AppIntentRouter.sanitizeWebUrl(""))

    // Browser deep link with unsafe URL opens browser home safely with null browserUrl.
    assertEquals(
      AppIntentCommand.OpenHubFeature(AppIntentRouter.FEATURE_BROWSER, browserUrl = null),
      AppIntentRouter.parseUriString("lanfilebox://browser?url=javascript%3Aalert(1)"),
    )
  }

  @Test
  fun parseUriString_rejectsUnknownSchemesAndRoutes() {
    assertNull(AppIntentRouter.parseUriString(null))
    assertNull(AppIntentRouter.parseUriString("https://example.com/files"))
    assertNull(AppIntentRouter.parseUriString("lanfilebox://delete/everything"))
    assertNull(AppIntentRouter.parseUriString("not a valid uri"))
  }
}
