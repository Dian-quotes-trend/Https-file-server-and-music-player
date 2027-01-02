package com.example

import com.example.lanfilebox.hub.AndroidSettingsCategory
import com.example.lanfilebox.hub.AppIntentRouter
import com.example.lanfilebox.hub.MobileAppAction
import com.example.lanfilebox.hub.MobileAppCategory
import com.example.lanfilebox.hub.MobileAppsCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MobileAppsCatalogTest {

  @Test
  fun coreApps_includeAllTwelveRequestedFunctionsWithUniqueIds() {
    val expectedIds = setOf(
      "phone",
      "whatsapp",
      "messages",
      "files",
      "music",
      "browser",
      "hub",
      "web_ui",
      "chess",
      "ludo",
      "touch",
      "settings",
    )
    val actualIds = MobileAppsCatalog.coreApps.map { it.id }
    assertEquals("Core app IDs must be unique", actualIds.size, actualIds.toSet().size)
    assertEquals(expectedIds, actualIds.toSet())
    assertTrue(MobileAppsCatalog.coreApps.all { it.category == MobileAppCategory.CORE })

    val byId = MobileAppsCatalog.coreApps.associateBy { it.id }
    val messagesAction = byId["messages"]?.action as? MobileAppAction.OpenHubFeature
    assertEquals(AppIntentRouter.FEATURE_MESSAGES, messagesAction?.featureKey)
    val touchAction = byId["touch"]?.action as? MobileAppAction.OpenHubFeature
    assertEquals(AppIntentRouter.FEATURE_TOUCH, touchAction?.featureKey)
  }

  @Test
  fun webApps_includeEssentialsAndUseStrictHttpsUrls() {
    val webIds = MobileAppsCatalog.webApps.map { it.id }
    assertEquals("Web app IDs must be unique", webIds.size, webIds.toSet().size)
    assertTrue(webIds.containsAll(listOf("google", "drive", "youtube", "chatgpt", "gmail", "maps")))
    assertTrue(MobileAppsCatalog.webApps.size >= 12)

    MobileAppsCatalog.webApps.forEach { app ->
      assertEquals(MobileAppCategory.WEB, app.category)
      val action = app.action as? MobileAppAction.OpenHubFeature
      assertNotNull("${app.id} must open inside the Hub browser", action)
      assertEquals(AppIntentRouter.FEATURE_BROWSER, action!!.featureKey)
      val url = action.browserUrl
      assertNotNull("${app.id} must define a browser URL", url)
      assertTrue("${app.id} URL must be safe HTTPS: $url", MobileAppsCatalog.isSafeHttpsUrl(url!!))
      assertEquals(url, AppIntentRouter.sanitizeWebUrl(url))
    }
  }

  @Test
  fun dockApps_containsFiveCoreShortcuts() {
    assertEquals(
      listOf("phone", "messages", "browser", "music", "settings"),
      MobileAppsCatalog.dockApps.map { it.id },
    )
  }

  @Test
  fun settingsCategories_containsAllNineAndroidStyleCategories() {
    assertEquals(9, AndroidSettingsCategory.entries.size)
    val ids = AndroidSettingsCategory.entries.map { it.id }
    assertEquals(ids.size, ids.toSet().size)
    AndroidSettingsCategory.entries.forEach { cat ->
      assertTrue(cat.title.isNotBlank())
      assertTrue(cat.subtitle.isNotBlank())
      assertTrue(cat.keywords.isNotEmpty())
    }
  }

  @Test
  fun filtering_matchesLabelsSubtitlesAndKeywordsCaseInsensitively() {
    assertEquals(
      MobileAppsCatalog.allApps.size,
      MobileAppsCatalog.filterApps(MobileAppsCatalog.allApps, "   ").size,
    )
    assertTrue(
      MobileAppsCatalog.filterApps(MobileAppsCatalog.allApps, "OPENAI").any { it.id == "chatgpt" }
    )
    assertTrue(
      MobileAppsCatalog.filterApps(MobileAppsCatalog.coreApps, "touchpad").any { it.id == "touch" }
    )
    assertTrue(
      MobileAppsCatalog.filterApps(MobileAppsCatalog.allApps, "nonexistent_xyz_999").isEmpty()
    )

    assertEquals(
      AndroidSettingsCategory.entries.size,
      MobileAppsCatalog.filterSettingsCategories("").size,
    )
    assertTrue(
      MobileAppsCatalog.filterSettingsCategories("tls").contains(AndroidSettingsCategory.NETWORK_SERVER)
    )
    assertTrue(
      MobileAppsCatalog.filterSettingsCategories("chime").contains(AndroidSettingsCategory.AUDIO_SOUND)
    )
    assertTrue(
      MobileAppsCatalog.filterSettingsCategories("nonexistent_setting_xyz").isEmpty()
    )
  }

  @Test
  fun isSafeHttpsUrl_rejectsUnsafeSchemes() {
    assertTrue(MobileAppsCatalog.isSafeHttpsUrl("https://chatgpt.com"))
    assertFalse(MobileAppsCatalog.isSafeHttpsUrl("http://example.com"))
    assertFalse(MobileAppsCatalog.isSafeHttpsUrl("javascript:alert(1)"))
    assertFalse(MobileAppsCatalog.isSafeHttpsUrl("file:///etc/passwd"))
    assertFalse(MobileAppsCatalog.isSafeHttpsUrl(""))
  }

  @Test
  fun layoutMode_parsesSafelyAndCycles() {
    val defaultMode = com.example.lanfilebox.hub.AppsLayoutMode.DEFAULT
    assertEquals(com.example.lanfilebox.hub.AppsLayoutMode.GRID_4X4, defaultMode)
    assertEquals(
      com.example.lanfilebox.hub.AppsLayoutMode.GRID_3X3,
      com.example.lanfilebox.hub.AppsLayoutMode.fromStorageKey("grid_3x3"),
    )
    assertEquals(
      com.example.lanfilebox.hub.AppsLayoutMode.LIST,
      com.example.lanfilebox.hub.AppsLayoutMode.fromStorageKey("LIST"),
    )
    assertEquals(
      defaultMode,
      com.example.lanfilebox.hub.AppsLayoutMode.fromStorageKey("unknown_mode"),
    )
    assertEquals(
      com.example.lanfilebox.hub.AppsLayoutMode.GRID_4X4,
      com.example.lanfilebox.hub.AppsLayoutMode.GRID_3X3.next(),
    )
    assertEquals(
      com.example.lanfilebox.hub.AppsLayoutMode.LIST,
      com.example.lanfilebox.hub.AppsLayoutMode.GRID_4X4.next(),
    )
    assertEquals(
      com.example.lanfilebox.hub.AppsLayoutMode.GRID_3X3,
      com.example.lanfilebox.hub.AppsLayoutMode.LIST.next(),
    )
  }

  @Test
  fun orderNormalization_dropsUnknownDuplicatesAndAppendsMissingApps() {
    val defaults = MobileAppsCatalog.defaultOrderIds()
    assertEquals(28, defaults.size)

    val saved = listOf("chatgpt", "files", "chatgpt", "does_not_exist", "google")
    val normalized = MobileAppsCatalog.normalizeOrder(saved)
    assertEquals(defaults.size, normalized.size)
    assertEquals(defaults.toSet(), normalized.toSet())
    assertEquals(listOf("chatgpt", "files", "google"), normalized.take(3))
    assertEquals(normalized.size, normalized.toSet().size)

    val orderedApps = MobileAppsCatalog.orderedAllApps(saved)
    assertEquals(listOf("chatgpt", "files", "google"), orderedApps.take(3).map { it.id })
  }

  @Test
  fun moveItemAndOffset_respectsBoundsAndReordersAccurately() {
    val sample = listOf("phone", "files", "google", "chatgpt")

    assertEquals(listOf("google", "phone", "files", "chatgpt"), MobileAppsCatalog.moveItem(sample, 2, 0))
    assertEquals(sample, MobileAppsCatalog.moveItem(sample, -1, 2))
    assertEquals(sample, MobileAppsCatalog.moveItem(sample, 0, 99))
    assertEquals(sample, MobileAppsCatalog.moveItem(sample, 1, 1))

    // Move up/down by offset
    assertEquals(listOf("phone", "google", "files", "chatgpt"), MobileAppsCatalog.moveItemByOffset(sample, "google", -1))
    assertEquals(listOf("phone", "files", "chatgpt", "google"), MobileAppsCatalog.moveItemByOffset(sample, "google", 1))
    // Boundary clamps
    assertEquals(sample, MobileAppsCatalog.moveItemByOffset(sample, "phone", -1))
    assertEquals(sample, MobileAppsCatalog.moveItemByOffset(sample, "chatgpt", 1))
    assertEquals(sample, MobileAppsCatalog.moveItemByOffset(sample, "missing", 1))

    // CSV round-trip
    val csv = MobileAppsCatalog.encodeOrderCsv(sample)
    assertEquals(sample, MobileAppsCatalog.parseOrderCsv(csv))
    assertTrue(MobileAppsCatalog.parseOrderCsv("  ").isEmpty())
  }

  @Test
  fun settingsSearch_findsLayoutAndReorderKeywords() {
    val matches = MobileAppsCatalog.filterSettingsCategories("3x3")
    assertTrue(matches.contains(AndroidSettingsCategory.DISPLAY_THEME))
    assertTrue(matches.contains(AndroidSettingsCategory.APPS_SHORTCUTS))
  }

  @Test
  fun customWebApps_validateHttpsEncodeDecodeAndMergeOrder() {
    val custom = MobileAppsCatalog.buildCustomWebApp(
      id = "custom_1",
      label = "My NAS",
      url = "nas.local:8443/home",
      colorStart = 0xFF10B981,
      colorEnd = 0xFF059669,
    )
    assertNotNull(custom)
    assertTrue(custom!!.isCustom)
    assertEquals(com.example.lanfilebox.hub.MobileAppIconKey.CUSTOM_WEB, custom.iconKey)
    val customAction = custom.action as MobileAppAction.OpenHubFeature
    assertEquals("https://nas.local:8443/home", customAction.browserUrl)

    // Unsafe schemes must be rejected
    assertEquals(null, MobileAppsCatalog.buildCustomWebApp("bad_1", "Bad", "http://insecure.local"))
    assertEquals(null, MobileAppsCatalog.buildCustomWebApp("bad_2", "BadJS", "javascript:alert(1)"))

    val encoded = MobileAppsCatalog.encodeCustomWebAppsJson(listOf(custom))
    val decoded = MobileAppsCatalog.decodeCustomWebAppsJson(encoded)
    assertEquals(1, decoded.size)
    assertEquals("custom_1", decoded.first().id)
    assertEquals("My NAS", decoded.first().label)
    assertTrue(decoded.first().isCustom)

    val ordered = MobileAppsCatalog.orderedAllApps(listOf("custom_1", "files"), decoded)
    assertEquals("custom_1", ordered.first().id)
    assertEquals("files", ordered[1].id)
    assertEquals(29, ordered.size)
  }

  @Test
  fun dockResolution_capsAtFiveAppsAndFallsBackWhenEmpty() {
    val custom = MobileAppsCatalog.buildCustomWebApp("custom_dock", "Notion", "https://notion.so")!!
    val catalog = MobileAppsCatalog.combinedCatalog(listOf(custom))

    val resolved = MobileAppsCatalog.resolvedDockApps(
      listOf("files", "custom_dock", "files", "music", "browser", "whatsapp", "settings"),
      catalog,
    )
    assertEquals(MobileAppsCatalog.MAX_DOCK_APPS, resolved.size)
    assertEquals(listOf("files", "custom_dock", "music", "browser", "whatsapp"), resolved.map { it.id })

    val fallback = MobileAppsCatalog.resolvedDockApps(listOf("unknown_only"), catalog)
    assertEquals(MobileAppsCatalog.DEFAULT_DOCK_IDS, fallback.map { it.id })
  }
}

