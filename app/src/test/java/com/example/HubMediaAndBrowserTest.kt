package com.example

import com.example.lanfilebox.ThumbnailManager
import com.example.lanfilebox.WebUiTemplate
import com.example.lanfilebox.hub.BrowserUrlHelper
import com.example.lanfilebox.hub.BrowserUrlHelper.UrlResolution
import com.example.lanfilebox.hub.HubLocalMediaInterceptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HubMediaAndBrowserTest {

  @Test
  fun parseByteRange_handlesStandardOpenClosedAndSuffixRanges() {
    val closed = HubLocalMediaInterceptor.parseByteRange("bytes=0-1023", 5000L)
    assertEquals(HubLocalMediaInterceptor.ByteRange(0L, 1023L), closed)
    assertEquals(1024L, closed?.contentLength)

    val open = HubLocalMediaInterceptor.parseByteRange("bytes=1024-", 5000L)
    assertEquals(HubLocalMediaInterceptor.ByteRange(1024L, 4999L), open)
    assertEquals(3976L, open?.contentLength)

    val suffix = HubLocalMediaInterceptor.parseByteRange("bytes=-512", 5000L)
    assertEquals(HubLocalMediaInterceptor.ByteRange(4488L, 4999L), suffix)
    assertEquals(512L, suffix?.contentLength)

    val clamped = HubLocalMediaInterceptor.parseByteRange("bytes=4900-9999", 5000L)
    assertEquals(HubLocalMediaInterceptor.ByteRange(4900L, 4999L), clamped)
  }

  @Test
  fun parseByteRange_rejectsUnsatisfiableAndMalformedHeaders() {
    assertEquals(-1L, HubLocalMediaInterceptor.parseByteRange("bytes=5000-6000", 5000L)?.start)
    assertEquals(-1L, HubLocalMediaInterceptor.parseByteRange("bytes=300-100", 5000L)?.start)
    assertEquals(-1L, HubLocalMediaInterceptor.parseByteRange("bytes=-0", 5000L)?.start)

    assertNull(HubLocalMediaInterceptor.parseByteRange(null, 5000L))
    assertNull(HubLocalMediaInterceptor.parseByteRange("", 5000L))
    assertNull(HubLocalMediaInterceptor.parseByteRange("items=0-10", 5000L))
    assertNull(HubLocalMediaInterceptor.parseByteRange("bytes=abc-def", 5000L))
    assertNull(HubLocalMediaInterceptor.parseByteRange("bytes=0-10", 0L))
  }

  @Test
  fun guessMimeType_coversCommonVideoImageAndFallbackTypes() {
    assertEquals("video/mp4", HubLocalMediaInterceptor.guessMimeType("clip.MP4"))
    assertEquals("video/quicktime", HubLocalMediaInterceptor.guessMimeType("movie.mov"))
    assertEquals("video/webm", HubLocalMediaInterceptor.guessMimeType("demo.webm"))
    assertEquals("video/x-matroska", HubLocalMediaInterceptor.guessMimeType("show.mkv"))
    assertEquals("video/x-msvideo", HubLocalMediaInterceptor.guessMimeType("old.avi"))
    assertEquals("image/jpeg", HubLocalMediaInterceptor.guessMimeType("photo.jpg"))
    assertEquals("image/png", HubLocalMediaInterceptor.guessMimeType("icon.png"))
    assertEquals("image/webp", HubLocalMediaInterceptor.guessMimeType("banner.webp"))
    assertEquals("image/heic", HubLocalMediaInterceptor.guessMimeType("iphone.heic"))
    assertEquals("image/avif", HubLocalMediaInterceptor.guessMimeType("modern.avif"))
    assertEquals("application/octet-stream", HubLocalMediaInterceptor.guessMimeType("archive.bin"))
  }

  @Test
  fun thumbnailManager_classifiesNewImageAndVideoFormats() {
    assertEquals(ThumbnailManager.MediaThumbType.IMAGE, ThumbnailManager.classifyMediaType("photo.heic"))
    assertEquals(ThumbnailManager.MediaThumbType.IMAGE, ThumbnailManager.classifyMediaType("photo.heif"))
    assertEquals(ThumbnailManager.MediaThumbType.IMAGE, ThumbnailManager.classifyMediaType("photo.avif"))
    assertEquals(ThumbnailManager.MediaThumbType.VIDEO, ThumbnailManager.classifyMediaType("clip.avi"))
  }

  @Test
  fun browserUrlHelper_resolvesUrlsPrivateHostsAndSearchQueries() {
    assertEquals(UrlResolution.Empty, BrowserUrlHelper.resolveInput("   "))

    assertEquals(
      UrlResolution.Valid("https://example.com/docs"),
      BrowserUrlHelper.resolveInput("https://example.com/docs"),
    )
    assertEquals(
      UrlResolution.Valid("http://example.com"),
      BrowserUrlHelper.resolveInput("http://example.com"),
    )
    assertEquals(
      UrlResolution.Valid("https://wikipedia.org"),
      BrowserUrlHelper.resolveInput("wikipedia.org"),
    )
    assertEquals(
      UrlResolution.Valid("https://example.com:8080/page"),
      BrowserUrlHelper.resolveInput("example.com:8080/page"),
    )
    assertEquals(
      UrlResolution.Valid("http://localhost:8080"),
      BrowserUrlHelper.resolveInput("localhost:8080"),
    )
    assertEquals(
      UrlResolution.Valid("http://127.0.0.1:8080/files"),
      BrowserUrlHelper.resolveInput("127.0.0.1:8080/files"),
    )
    assertEquals(
      UrlResolution.Valid("http://192.168.1.5:8080"),
      BrowserUrlHelper.resolveInput("192.168.1.5:8080"),
    )
    assertEquals(
      UrlResolution.Valid("http://10.0.0.2:8080"),
      BrowserUrlHelper.resolveInput("10.0.0.2:8080"),
    )
    assertEquals(
      UrlResolution.Valid("http://172.16.0.5:8080"),
      BrowserUrlHelper.resolveInput("172.16.0.5:8080"),
    )
    assertEquals(
      UrlResolution.Valid("https://8.8.8.8"),
      BrowserUrlHelper.resolveInput("8.8.8.8"),
    )
    assertEquals(
      UrlResolution.Valid("https://duckduckgo.com/?q=android+kotlin+tutorial"),
      BrowserUrlHelper.resolveInput("android kotlin tutorial"),
    )
  }

  @Test
  fun browserUrlHelper_blocksUnsafeSchemesAndEnforcesNavigationRules() {
    val blockedInputs =
      listOf(
        "javascript:alert(1)",
        "file:///etc/passwd",
        "content://media/external/images/1",
        "data:text/html,<script>alert(1)</script>",
        "intent://scan/#Intent;end",
        "vbscript:msgbox(1)",
        "about:blank",
        "chrome://settings",
        "market://details?id=com.example",
        "https://",
      )
    for (input in blockedInputs) {
      assertTrue(
        "Expected blocked for $input",
        BrowserUrlHelper.resolveInput(input) is UrlResolution.Blocked,
      )
    }

    assertTrue(BrowserUrlHelper.isAllowedNavigationScheme("http"))
    assertTrue(BrowserUrlHelper.isAllowedNavigationScheme("https"))
    assertFalse(BrowserUrlHelper.isAllowedNavigationScheme("javascript"))
    assertFalse(BrowserUrlHelper.isAllowedNavigationScheme("file"))
    assertFalse(BrowserUrlHelper.isAllowedNavigationScheme("data"))

    assertTrue(BrowserUrlHelper.isExternalLaunchScheme("mailto"))
    assertTrue(BrowserUrlHelper.isExternalLaunchScheme("tel"))
    assertFalse(BrowserUrlHelper.isExternalLaunchScheme("intent"))

    assertTrue(BrowserUrlHelper.isSafeHttps("https://github.com"))
    assertFalse(BrowserUrlHelper.isSafeHttps("http://192.168.1.5:8080"))
  }

  @Test
  fun webUiTemplate_mediaViewerRemainsStrictlyEs5Compatible() {
    val html = WebUiTemplate.buildHtml(deviceModel = "Test")
    assertTrue(html.contains("function getVideoMime("))
    assertTrue(html.contains("data-preview-src="))
    assertTrue(html.contains("viewerMediaError"))
    assertTrue(html.contains("p[\"catch\"]"))

    val bindStart = html.indexOf("function getVideoMime(")
    val bindEnd = html.indexOf("for (i = 0; i < imgs.length; i++)", bindStart)
    assertTrue(bindStart >= 0 && bindEnd > bindStart)
    val bindSlice = html.substring(bindStart, bindEnd)
    assertFalse(bindSlice.contains("let "))
    assertFalse(bindSlice.contains("const "))
    assertFalse(bindSlice.contains("=>"))
    assertFalse(bindSlice.contains("fetch("))
    assertFalse(bindSlice.contains(".catch("))

    val viewerStart = html.indexOf("function openViewer(")
    val viewerEnd = html.indexOf("function closeViewer(", viewerStart)
    assertTrue(viewerStart >= 0 && viewerEnd > viewerStart)
    val viewerSlice = html.substring(viewerStart, viewerEnd)
    assertFalse(viewerSlice.contains("let "))
    assertFalse(viewerSlice.contains("const "))
    assertFalse(viewerSlice.contains("=>"))
    assertFalse(viewerSlice.contains("fetch("))
    assertFalse(viewerSlice.contains(".catch("))
  }
}
