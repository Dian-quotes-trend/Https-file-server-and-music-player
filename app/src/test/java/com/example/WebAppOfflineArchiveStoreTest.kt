package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.hub.WebAppOfflineArchiveStore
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
class WebAppOfflineArchiveStoreTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    WebAppOfflineArchiveStore.clearAllSnapshots(context)
    WebAppOfflineArchiveStore.setDesktopMode(context, "youtube", false)
  }

  @Test
  fun snapshots_saveListDeleteAndClearAll() {
    val ytFile = WebAppOfflineArchiveStore.archiveFileFor(context, "youtube")
    ytFile.writeText("fake-mht-youtube")
    WebAppOfflineArchiveStore.recordSavedMetadata(
      context,
      appId = "youtube",
      url = "https://m.youtube.com",
      savedAtMs = 1_000L,
      title = "YouTube",
    )

    val ghFile = WebAppOfflineArchiveStore.archiveFileFor(context, "github")
    ghFile.writeText("fake-mht-github-larger")
    WebAppOfflineArchiveStore.recordSavedMetadata(
      context,
      appId = "github",
      url = "https://github.com",
      savedAtMs = 2_000L,
      title = "GitHub",
    )

    val listed = WebAppOfflineArchiveStore.listSnapshots(context)
    assertEquals(2, listed.size)
    assertEquals("github", listed[0].appId) // sorted newest first
    assertEquals("GitHub", listed[0].title)
    assertTrue(listed[0].sizeBytes > 0L)
    assertEquals("youtube", listed[1].appId)

    assertTrue(WebAppOfflineArchiveStore.deleteSnapshot(context, "youtube"))
    assertNull(WebAppOfflineArchiveStore.getSavedSnapshot(context, "youtube"))
    assertNotNull(WebAppOfflineArchiveStore.getSavedSnapshot(context, "github"))

    assertEquals(1, WebAppOfflineArchiveStore.clearAllSnapshots(context))
    assertTrue(WebAppOfflineArchiveStore.listSnapshots(context).isEmpty())
  }

  @Test
  fun desktopModeAndUserAgent_persistPerApp() {
    assertFalse(WebAppOfflineArchiveStore.isDesktopMode(context, "youtube"))
    WebAppOfflineArchiveStore.setDesktopMode(context, "youtube", true)
    assertTrue(WebAppOfflineArchiveStore.isDesktopMode(context, "youtube"))
    assertFalse(WebAppOfflineArchiveStore.isDesktopMode(context, "gmail"))

    val desktopUa = WebAppOfflineArchiveStore.buildUserAgent("Mozilla/5.0 (Linux; Android 14; wv) Version/4.0 Chrome/120", true)
    assertTrue(desktopUa.contains("X11; Linux x86_64"))
    assertFalse(desktopUa.contains("Android"))

    val mobileUa = WebAppOfflineArchiveStore.buildUserAgent("Mozilla/5.0 (Linux; Android 14; wv) Version/4.0 Chrome/120", false)
    assertFalse(mobileUa.contains("; wv"))
    assertFalse(mobileUa.contains("Version/4.0 "))
  }

  @Test
  fun formatSize_handlesBytesKbAndMb() {
    assertEquals("512 B", WebAppOfflineArchiveStore.formatSize(512L))
    assertEquals("2 KB", WebAppOfflineArchiveStore.formatSize(2048L))
    assertEquals("1.5 MB", WebAppOfflineArchiveStore.formatSize(1572864L))
  }
}
