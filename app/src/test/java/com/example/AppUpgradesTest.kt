package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.hub.BrowserAdBlocker
import com.example.lanfilebox.hub.ClipboardHistoryStore
import com.example.lanfilebox.hub.FileFavoritesStore
import com.example.lanfilebox.hub.HubLayoutPrefs
import com.example.lanfilebox.whatsapp.WhatsAppEventItem
import com.example.lanfilebox.whatsapp.WhatsAppForegroundService
import com.example.lanfilebox.whatsapp.WhatsAppNotificationHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpgradesTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    WhatsAppNotificationHelper.resetForTest()
    BrowserAdBlocker.resetCount()
    HubLayoutPrefs.reset(context)
    ClipboardHistoryStore.clear(context)
  }

  @After
  fun tearDown() {
    WhatsAppNotificationHelper.resetForTest()
    BrowserAdBlocker.resetCount()
  }

  @Test
  fun whatsAppNotificationHelper_tracksUnreadDedupesAndSuppressesActiveChat() {
    val first =
      WhatsAppNotificationHelper.recordIncomingMessage(
        chatJid = "12345@s.whatsapp.net",
        chatTitle = "Alice",
        msgId = "m1",
        senderName = "Alice",
        text = "Hey!",
        timestampMs = 1_700_000_000_000L,
      )
    assertTrue(first)
    assertEquals(1, WhatsAppNotificationHelper.unreadCount.value)
    assertEquals(1, WhatsAppNotificationHelper.unreadChatCount.value)

    // Duplicate ID ignored
    val dup =
      WhatsAppNotificationHelper.recordIncomingMessage(
        chatJid = "12345@s.whatsapp.net",
        chatTitle = "Alice",
        msgId = "m1",
        senderName = "Alice",
        text = "Hey!",
        timestampMs = 1_700_000_001_000L,
      )
    assertFalse(dup)
    assertEquals(1, WhatsAppNotificationHelper.unreadCount.value)

    // fromMe event ignored
    val fromMeEvt =
      WhatsAppEventItem(
        seq = 1L,
        event = "message",
        dataJson = """{"id":"m2","chat":"12345@s.whatsapp.net","fromMe":true,"text":"Self"}""",
        receivedAtMs = 1_700_000_002_000L,
      )
    assertFalse(WhatsAppNotificationHelper.recordIncomingEvent(null, fromMeEvt))
    assertEquals(1, WhatsAppNotificationHelper.unreadCount.value)

    // Active chat suppression
    WhatsAppNotificationHelper.setActiveChat("12345@s.whatsapp.net")
    val suppressed =
      WhatsAppNotificationHelper.recordIncomingMessage(
        chatJid = "12345@s.whatsapp.net",
        chatTitle = "Alice",
        msgId = "m3",
        senderName = "Alice",
        text = "Suppressed",
        timestampMs = 1_700_000_003_000L,
      )
    assertFalse(suppressed)
    assertEquals(1, WhatsAppNotificationHelper.unreadCount.value)

    // Different chat still increments
    WhatsAppNotificationHelper.setActiveChat("other@s.whatsapp.net")
    val other =
      WhatsAppNotificationHelper.recordIncomingMessage(
        chatJid = "99999@s.whatsapp.net",
        chatTitle = "Bob",
        msgId = "m4",
        senderName = "Bob",
        text = "Hi",
        timestampMs = 1_700_000_004_000L,
      )
    assertTrue(other)
    assertEquals(2, WhatsAppNotificationHelper.unreadCount.value)
    assertEquals(2, WhatsAppNotificationHelper.unreadChatCount.value)

    // Clear single chat
    WhatsAppNotificationHelper.clearChat(null, "12345@s.whatsapp.net")
    assertEquals(1, WhatsAppNotificationHelper.unreadCount.value)
    assertEquals(1, WhatsAppNotificationHelper.unreadChatCount.value)
  }

  @Test
  fun whatsAppAdaptivePollInterval_adaptsToInteractiveScreenOffAndDoze() {
    assertEquals(
      10_000L,
      WhatsAppForegroundService.computeAdaptivePollIntervalMs(
        isInteractive = true,
        isPowerSaveMode = false,
        isDeviceIdleMode = false,
      ),
    )
    assertEquals(
      30_000L,
      WhatsAppForegroundService.computeAdaptivePollIntervalMs(
        isInteractive = false,
        isPowerSaveMode = false,
        isDeviceIdleMode = false,
      ),
    )
    assertEquals(
      45_000L,
      WhatsAppForegroundService.computeAdaptivePollIntervalMs(
        isInteractive = true,
        isPowerSaveMode = true,
        isDeviceIdleMode = false,
      ),
    )
    assertEquals(
      45_000L,
      WhatsAppForegroundService.computeAdaptivePollIntervalMs(
        isInteractive = false,
        isPowerSaveMode = false,
        isDeviceIdleMode = true,
      ),
    )
  }

  @Test
  fun browserAdBlocker_blocksAdDomainsAndAllowsLocalAndNormalSites() {
    assertTrue(BrowserAdBlocker.shouldBlockHost("pagead2.googlesyndication.com"))
    assertTrue(BrowserAdBlocker.shouldBlockHost("sub.doubleclick.net"))
    assertFalse(BrowserAdBlocker.shouldBlockHost("example.com"))
    assertFalse(BrowserAdBlocker.shouldBlockHost("127.0.0.1"))
    assertFalse(BrowserAdBlocker.shouldBlockHost("localhost"))
    assertFalse(BrowserAdBlocker.shouldBlockHost("::1"))

    assertNull(BrowserAdBlocker.interceptIfBlocked(enabled = true, url = "https://doubleclick.net/ad.js", isMainFrame = true))
    assertNull(BrowserAdBlocker.interceptIfBlocked(enabled = false, url = "https://doubleclick.net/ad.js", isMainFrame = false))
    assertNotNull(BrowserAdBlocker.interceptIfBlocked(enabled = true, url = "https://doubleclick.net/ad.js", isMainFrame = false))
    assertEquals(1, BrowserAdBlocker.blockedCount.value)
  }

  @Test
  fun hubLayoutPrefs_supportsPinToggleReorderAndReset() {
    val defaults = HubLayoutPrefs.getPinnedIds(context)
    assertTrue(HubLayoutPrefs.CARD_ALERTS in defaults)
    assertTrue(HubLayoutPrefs.CARD_BROWSE_FILES in defaults)

    val afterUnpin = HubLayoutPrefs.togglePinned(context, HubLayoutPrefs.CARD_ALERTS)
    assertFalse(HubLayoutPrefs.CARD_ALERTS in afterUnpin)

    val initialOrder = HubLayoutPrefs.getOrderedIds(context)
    assertEquals(HubLayoutPrefs.CARD_BROWSE_FILES, initialOrder[0])
    val moved = HubLayoutPrefs.moveCard(context, HubLayoutPrefs.CARD_BROWSE_FILES, 1)
    assertEquals(HubLayoutPrefs.CARD_BROWSE_FILES, moved[1])

    val (resetPins, resetOrder) = HubLayoutPrefs.reset(context)
    assertEquals(HubLayoutPrefs.DEFAULT_PINNED, resetPins)
    assertEquals(HubLayoutPrefs.DEFAULT_ORDER, resetOrder)
  }

  @Test
  fun fileFavoritesStore_scopesPerDriveAndOrdersRecentNewestFirst() {
    val favs1 = FileFavoritesStore.toggleFavorite(context, "internal", "/Photos/a.jpg")
    assertTrue("/Photos/a.jpg" in favs1)
    assertTrue(FileFavoritesStore.getFavorites(context, "sd1").isEmpty())

    FileFavoritesStore.recordRecent(context, "internal", "/Docs/one.pdf", nowMs = 100L)
    val recent = FileFavoritesStore.recordRecent(context, "internal", "/Docs/two.pdf", nowMs = 200L)
    assertEquals(listOf("/Docs/two.pdf", "/Docs/one.pdf"), recent)

    val reordered = FileFavoritesStore.recordRecent(context, "internal", "/Docs/one.pdf", nowMs = 300L)
    assertEquals(listOf("/Docs/one.pdf", "/Docs/two.pdf"), reordered)
  }

  @Test
  fun clipboardHistoryStore_dedupesCapsAndRemoves() {
    ClipboardHistoryStore.record(context, "alpha", nowMs = 1L)
    ClipboardHistoryStore.record(context, "beta", nowMs = 2L)
    val deduped = ClipboardHistoryStore.record(context, "alpha", nowMs = 3L)
    assertEquals(listOf("alpha", "beta"), deduped.map { it.text })

    val afterRemove = ClipboardHistoryStore.remove(context, "beta")
    assertEquals(listOf("alpha"), afterRemove.map { it.text })

    for (i in 1..25) {
      ClipboardHistoryStore.record(context, "item_$i", nowMs = i.toLong())
    }
    assertEquals(ClipboardHistoryStore.MAX_SNIPPETS, ClipboardHistoryStore.getHistory(context).size)
  }
}
