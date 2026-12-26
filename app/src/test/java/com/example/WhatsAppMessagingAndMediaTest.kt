package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.whatsapp.WhatsAppApiClient
import com.example.lanfilebox.whatsapp.WhatsAppEventItem
import com.example.lanfilebox.whatsapp.WhatsAppJsonParser
import com.example.lanfilebox.whatsapp.WhatsAppViewModel
import com.example.lanfilebox.whatsapp.WhatsAppWebUiModule
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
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
class WhatsAppMessagingAndMediaTest {

  @After
  fun tearDown() {
    WhatsAppApiClient.resetForTest()
  }

  @Test
  fun jsonParser_parsesMediaMetadataReactionsTicksAndChatPreviews() {
    val chatsJson =
      """
      {
        "chats": [
          {
            "id": "256700111222@s.whatsapp.net",
            "unreadCount": 3,
            "lastMessageAt": 1700001000,
            "contact": { "name": "Alice", "phone": "256700111222" },
            "lastMessage": {
              "id": "m1",
              "fromMe": false,
              "type": "image",
              "text": "Beach",
              "timestamp": 1700001000,
              "viewOnce": true,
              "deleted": false
            }
          },
          {
            "id": "256700333444@s.whatsapp.net",
            "unread": 0,
            "lastMessage": {
              "id": "m2",
              "fromMe": true,
              "type": "document",
              "text": "invoice.pdf",
              "timestamp": 1700000900
            }
          }
        ]
      }
      """.trimIndent()
    val chats = WhatsAppJsonParser.parseChats(chatsJson)
    assertEquals(2, chats.size)
    assertEquals("Alice", chats[0].displayName)
    assertEquals(3, chats[0].unread)
    assertEquals("View once · Photo: Beach", chats[0].previewSnippet())
    assertEquals("invoice.pdf", chats[1].previewSnippet())

    val msgsJson =
      """
      {
        "messages": [
          {
            "id": "voice-1",
            "chat": "256700111222@s.whatsapp.net",
            "fromMe": true,
            "type": "voice",
            "text": "",
            "timestamp": 1700001001,
            "status": "read",
            "media": {
              "mimetype": "audio/ogg; codecs=opus",
              "size": 4096,
              "seconds": 14,
              "ptt": true,
              "path": "chat/voice 1.ogg",
              "url": "/v1/media/chat/voice%201.ogg"
            },
            "reactions": [
              { "emoji": "❤️", "from": "256700111222@s.whatsapp.net", "fromMe": false }
            ]
          },
          {
            "id": "loc-1",
            "chat": "256700111222@s.whatsapp.net",
            "fromMe": false,
            "type": "location",
            "timestamp": 1700001002,
            "location": { "latitude": 0.3476, "longitude": 32.5825, "name": "Kampala" }
          }
        ]
      }
      """.trimIndent()
    val msgs = WhatsAppJsonParser.parseMessages(msgsJson)
    assertEquals(2, msgs.size)
    assertTrue(msgs[0].hasMediaType)
    assertTrue(msgs[0].isPtt)
    assertEquals(14, msgs[0].durationSeconds)
    assertEquals("read", msgs[0].status)
    assertEquals("chat/voice 1.ogg", msgs[0].mediaPath)
    assertEquals(1, msgs[0].reactions.size)
    assertEquals("❤️", msgs[0].reactions[0].emoji)
    assertEquals("Kampala", msgs[1].locationName)
    assertEquals(0.3476, msgs[1].locationLat!!, 0.0001)
  }

  @Test
  fun liveEvents_emitIncomingMessageAndUpdateUnreadAndActiveThread() = runBlocking {
    val emittedDeferred = async(start = CoroutineStart.UNDISPATCHED) {
      withTimeout(2_000) {
        WhatsAppApiClient.liveEvents.first { it.event == "message" }
      }
    }
    val payload =
      """{"id":"in-1","chat":"256711000999@s.whatsapp.net","chatName":"Bob","fromMe":false,"type":"image","text":"Hello!","timestamp":1700002000}"""
    WhatsAppApiClient.recordSseEvent("message", payload)
    val ev = emittedDeferred.await()
    assertEquals("message", ev.event)
    assertTrue(ev.dataJson.contains("Hello!"))

    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    val vm = WhatsAppViewModel(app)
    vm.handleLiveEvent(WhatsAppEventItem(seq = 1L, event = "message", dataJson = payload, receivedAtMs = 1L))
    val afterBg = vm.uiState.value
    val bobChat = afterBg.chats.firstOrNull { WhatsAppJsonParser.jidsMatch(it.id, "256711000999@s.whatsapp.net") }
    assertNotNull("Background incoming message should appear in chat list", bobChat)
    assertEquals(1, bobChat!!.unread)
    assertEquals("Photo: Hello!", bobChat.previewSnippet())

    vm.handleLiveEvent(
      WhatsAppEventItem(
        seq = 2L,
        event = "message-status",
        dataJson = """{"id":"in-1","status":"read"}""",
        receivedAtMs = 2L,
      )
    )
    vm.handleLiveEvent(
      WhatsAppEventItem(
        seq = 3L,
        event = "reaction",
        dataJson = """{"messageId":"in-1","emoji":"👍","from":"256700000001@s.whatsapp.net","fromMe":true}""",
        receivedAtMs = 3L,
      )
    )
  }

  @Test
  fun fileServerEngine_mediaProxySupportsRange206And416AndDownloadAttachment() {
    val freePort = ServerSocket(0).use { it.localPort }
    val root = File.createTempFile("wa-media-srv", "").apply {
      delete()
      mkdirs()
    }
    val payload = "0123456789ABCDEF".toByteArray(StandardCharsets.UTF_8)
    val engine =
      FileServerEngine(
        rootDir = root,
        port = freePort,
        onRootHtml = { "<html></html>" },
        onListJson = { _, _ -> "[]" },
        onStatsJson = { "{}" },
        onDeletePost = { 404 to "{}" },
        onUploadPost = { _, _, _, _ -> 404 to "{}" },
        bindAddress = "127.0.0.1",
        onWhatsAppMediaStream = { relPath, out ->
          if (relPath == "test/clip.mp3") {
            out.write(payload)
            200 to "audio/mpeg"
          } else {
            404 to "text/plain"
          }
        },
      )
    try {
      engine.start()

      val rangeConn = (URL("http://127.0.0.1:$freePort/api/wa/media/test/clip.mp3").openConnection() as HttpURLConnection).apply {
        setRequestProperty("Range", "bytes=0-3")
        connectTimeout = 3_000
        readTimeout = 3_000
      }
      assertEquals(206, rangeConn.responseCode)
      assertEquals("bytes 0-3/16", rangeConn.getHeaderField("Content-Range"))
      assertEquals("bytes", rangeConn.getHeaderField("Accept-Ranges"))
      assertEquals("0123", rangeConn.inputStream.bufferedReader().use { it.readText() })
      rangeConn.disconnect()

      val oobConn = (URL("http://127.0.0.1:$freePort/api/wa/media/test/clip.mp3").openConnection() as HttpURLConnection).apply {
        setRequestProperty("Range", "bytes=40-50")
        connectTimeout = 3_000
        readTimeout = 3_000
      }
      assertEquals(416, oobConn.responseCode)
      assertEquals("bytes */16", oobConn.getHeaderField("Content-Range"))
      oobConn.disconnect()

      val dlConn = (URL("http://127.0.0.1:$freePort/api/wa/media/test/clip.mp3?download=1").openConnection() as HttpURLConnection).apply {
        connectTimeout = 3_000
        readTimeout = 3_000
      }
      assertEquals(200, dlConn.responseCode)
      assertTrue(dlConn.getHeaderField("Content-Disposition")?.contains("attachment") == true)
      assertEquals("0123456789ABCDEF", dlConn.inputStream.bufferedReader().use { it.readText() })
      dlConn.disconnect()
    } finally {
      engine.stop()
      root.deleteRecursively()
    }
  }

  @Test
  fun webUi_hasPairTabEngineControlsMediaPlayersAndStaysEs5Css2() {
    val html = WhatsAppWebUiModule.HTML
    assertTrue(html.contains("wmdNavPair"))
    assertTrue(html.contains("wmdPagePair"))
    assertTrue(html.contains("wmdMediaModal"))
    assertTrue(html.contains("wmdSetNavEngine"))

    val js = WhatsAppWebUiModule.JS
    assertTrue(js.contains("wmdRenderPairSteps(d);"))
    assertTrue(js.contains("<audio"))
    assertTrue(js.contains("<video"))
    assertTrue(js.contains("function wmdOpenLightbox("))
    assertFalse("ES6 let found", Regex("\\blet\\s+").containsMatchIn(js))
    assertFalse("ES6 const found", Regex("\\bconst\\s+").containsMatchIn(js))
    assertFalse("ES6 arrow function found", js.contains("=>"))
    assertFalse("ES6 template literal found", js.contains("`"))

    val css = WhatsAppWebUiModule.CSS
    assertFalse("CSS3 display:flex found", Regex("display\\s*:\\s*flex").containsMatchIn(css))
    assertFalse("CSS3 display:grid found", Regex("display\\s*:\\s*grid").containsMatchIn(css))
    assertFalse("CSS custom property found", css.contains("var(--"))
  }

  @Test
  fun webUi_supportsMobileTabletDesktopTvAndWhatsAppBubblesAndSafeErrors() {
    val html = WhatsAppWebUiModule.HTML
    assertTrue(html.contains("wmdMobBotNav"))
    assertTrue(html.contains("wmdChatBackBtn"))
    assertTrue(html.contains("wmdAttachImgBtn"))
    assertTrue(html.contains("wmdPairTabNumberInput"))
    assertTrue(html.contains("wmdKpiChatsCard"))

    val css = WhatsAppWebUiModule.CSS
    assertTrue(css.contains("@media (max-width: 768px)"))
    assertTrue(css.contains("@media (min-width: 1400px)"))
    assertTrue(css.contains("wmd-mob-thread-open"))
    assertTrue(css.contains("#efeae2"))
    assertTrue(css.contains("#d9fdd3"))
    assertTrue(css.contains("#53bdeb"))
    assertTrue(css.contains("wmd-bubble-in"))
    assertTrue(css.contains("wmd-bubble-out"))

    val js = WhatsAppWebUiModule.JS
    assertTrue(js.contains("function wmdText("))
    assertTrue(js.contains("function wmdSafeErr("))
    assertTrue(js.contains("function wmdToast("))
    assertTrue(js.contains("function wmdEngineAction("))
    assertTrue(js.contains("function wmdHandleKeyDown("))
    assertTrue(js.contains("461"))
    assertTrue(js.contains("10009"))
    assertTrue(js.contains("wmdBindKpi("))
    assertTrue(js.contains("wmdSendSelectedImage("))
    assertTrue(js.contains("im.onerror"))
  }

  @Test
  fun replyFlowAndMultiMediaAttachments_workInParserViewModelAndWebUi() {
    val body =
      """
      {
        "messages": [
          {
            "id": "orig-1",
            "chat": "256700111222@s.whatsapp.net",
            "fromMe": false,
            "type": "voice",
            "text": "",
            "timestamp": 1700001000
          },
          {
            "id": "reply-1",
            "chat": "256700111222@s.whatsapp.net",
            "fromMe": true,
            "type": "text",
            "text": "Got it!",
            "timestamp": 1700001005,
            "quoted": { "id": "orig-1", "from": "256700111222@s.whatsapp.net" }
          }
        ]
      }
      """.trimIndent()
    val parsed = WhatsAppJsonParser.parseMessages(body)
    assertEquals(2, parsed.size)
    assertEquals("Voice message", parsed[0].replyPreviewText())
    assertEquals("orig-1", parsed[1].quotedId)
    assertEquals("256700111222@s.whatsapp.net", parsed[1].quotedFrom)

    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    val vm = WhatsAppViewModel(app)
    vm.setReplyingTo(parsed[0])
    assertEquals("orig-1", vm.uiState.value.replyingTo?.id)
    vm.closeChat()
    assertEquals(null, vm.uiState.value.replyingTo)

    val html = WhatsAppWebUiModule.HTML
    assertTrue(html.contains("wmdReplyBar"))
    assertTrue(html.contains("wmdReplyCancelBtn"))
    assertTrue(html.contains("video/*"))
    assertTrue(html.contains("audio/*"))

    val js = WhatsAppWebUiModule.JS
    assertTrue(js.contains("function wmdSetReply("))
    assertTrue(js.contains("function wmdClearReply("))
    assertTrue(js.contains("function wmdInferMediaType("))
    assertTrue(js.contains("data-wa-reply-msg"))
    assertTrue(js.contains("data-wa-jump-msg"))
    assertTrue(js.contains("payload.quoted"))
  }

  @Test
  fun mobileOptimization_coversSmallViewportsKeyboardViewportQrRetryAndChatErrorRetry() {
    val css = WhatsAppWebUiModule.CSS
    assertTrue(css.contains("@media (max-width: 412px)"))
    assertTrue(css.contains("@media (max-width: 380px)"))
    assertTrue(css.contains("@media (max-width: 360px)"))
    assertTrue(css.contains("env(safe-area-inset-top)"))
    assertTrue(css.contains("env(safe-area-inset-bottom)"))
    assertTrue(css.contains("#waFullscreenOverlay.wmd-thread-active .wmd-mob-topbar"))
    assertTrue(css.contains("#waFullscreenOverlay.wmd-thread-active .wmd-mob-botnav"))
    assertTrue(css.contains("@keyframes wmdSlideIn"))
    assertTrue(css.contains("#wmdMobStatus"))
    assertTrue(css.contains("max-width: 88%"))
    assertTrue(css.contains(".wmd-msg-actions { white-space: normal; }"))
    assertTrue(css.contains(".wmd-qr-img"))
    assertFalse("CSS3 display:flex found", Regex("display\\s*:\\s*flex").containsMatchIn(css))
    assertFalse("CSS3 display:grid found", Regex("display\\s*:\\s*grid").containsMatchIn(css))
    assertFalse("CSS custom property found", css.contains("var(--"))

    val html = WhatsAppWebUiModule.HTML
    assertTrue(html.contains("enterkeyhint=\"send\""))
    assertTrue(html.contains("enterkeyhint=\"search\""))
    assertTrue(html.contains("aria-label=\"Back to chats\""))
    assertTrue(html.contains("aria-label=\"Exit to LAN FileBox\""))
    assertTrue(html.contains("aria-label=\"Close media preview\""))

    val js = WhatsAppWebUiModule.JS
    assertTrue(js.contains("window.visualViewport"))
    assertTrue(js.contains("function wmdSyncThreadActiveChrome()"))
    assertTrue(js.contains("function wmdIsArray("))
    assertTrue(js.contains("function wmdRenderQrRetry("))
    assertTrue(js.contains("data-wa-qr-retry"))
    assertTrue(js.contains("wmdChatsRetryBtn"))
    assertTrue(js.contains("wmdThreadRetryBtn"))
    assertTrue(js.contains("wmdContactsRetryBtn"))
    assertTrue(js.contains("wmdStatusesRetryBtn"))
    assertTrue(js.contains("function wmdSafeCount("))
    assertTrue(js.contains("class=\"wmd-qr-img\""))
    assertFalse("Must never render raw QR payload", js.contains("escapeHtml(d.qr)"))
  }

  @Test
  fun fileServerEngine_waProxyRejectsOversizedBodyWith413AndRemapsUpstream401To502() {
    val freePort = ServerSocket(0).use { it.localPort }
    val root = File.createTempFile("wa-proxy-guard", "").apply {
      delete()
      mkdirs()
    }
    val engine =
      FileServerEngine(
        rootDir = root,
        port = freePort,
        onRootHtml = { "<html></html>" },
        onListJson = { _, _ -> "[]" },
        onStatsJson = { "{}" },
        onDeletePost = { 404 to "{}" },
        onUploadPost = { _, _, _, _ -> 404 to "{}" },
        bindAddress = "127.0.0.1",
        onWhatsAppApi = { method, path, _, _ ->
          if (method == "GET" && path == "/api/wa/status") {
            401 to """{"error":{"code":"UNAUTHORIZED","message":"Bad loopback key"}}"""
          } else {
            200 to """{"ok":true}"""
          }
        },
      )
    try {
      engine.start()

      // 1. Oversized POST (> 28 MB) rejected cleanly with 413 instead of silently truncating
      java.net.Socket("127.0.0.1", freePort).use { sock ->
        sock.soTimeout = 3_000
        val out = sock.getOutputStream()
        val req =
          "POST /api/wa/messages HTTP/1.1\r\n" +
            "Host: 127.0.0.1:$freePort\r\n" +
            "Content-Type: application/json\r\n" +
            "Content-Length: ${30L * 1024L * 1024L}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(req.toByteArray(StandardCharsets.US_ASCII))
        out.flush()
        val resp = sock.getInputStream().bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        assertTrue("Expected 413 status line, got: $resp", resp.startsWith("HTTP/1.1 413 "))
        assertTrue("Expected BODY_TOO_LARGE code, got: $resp", resp.contains("BODY_TOO_LARGE"))
      }

      // 2. Upstream loopback 401 remapped to 502 so LAN FileBox UI does not reload-loop
      val conn = (URL("http://127.0.0.1:$freePort/api/wa/status").openConnection() as HttpURLConnection).apply {
        connectTimeout = 3_000
        readTimeout = 3_000
      }
      assertEquals(502, conn.responseCode)
      val errBody = conn.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
      assertTrue("Expected original error message preserved, got: $errBody", errBody.contains("Bad loopback key"))
      conn.disconnect()
    } finally {
      engine.stop()
      root.deleteRecursively()
    }
  }

  @Test
  fun lightThemeBotChatAndOverlaySideDrawer_preserveEs5Css2AndBackNavigation() {
    val css = WhatsAppWebUiModule.CSS
    assertFalse("Old dark slate #0f172a must be replaced with light theme", css.contains("#0f172a"))
    assertTrue(css.contains("#f0f2f5"))
    assertTrue(css.contains("#00a884"))
    assertTrue(css.contains(".wmd-drawer {"))
    assertTrue(css.contains("position: fixed;"))
    assertTrue(css.contains(".wmd-drawer-backdrop"))
    assertTrue(css.contains("z-index: 9750;"))
    assertTrue(css.contains("z-index: 9700;"))
    assertTrue(css.contains("#waFullscreenOverlay.wmd-drawer-open .wmd-drawer"))
    assertTrue(css.contains("#waFullscreenOverlay.wmd-drawer-open .wmd-drawer-backdrop"))
    assertTrue(css.contains(".wmd-composer-pill"))
    assertTrue(css.contains(".wmd-emoji-picker"))
    assertFalse("CSS3 display:flex found", Regex("display\\s*:\\s*flex").containsMatchIn(css))
    assertFalse("CSS3 display:grid found", Regex("display\\s*:\\s*grid").containsMatchIn(css))
    assertFalse("CSS custom property found", css.contains("var(--"))

    val html = WhatsAppWebUiModule.HTML
    assertTrue(html.contains("wmdMobMenuBtn"))
    assertTrue(html.contains("wmdThreadMenuBtn"))
    assertTrue(html.contains("wmdDrawerBackdrop"))
    assertTrue(html.contains("wmdDrawerCloseBtn"))
    assertTrue(html.contains("wmdDrawerNavDashboard"))
    assertTrue(html.contains("wmdDrawerNavPair"))
    assertTrue(html.contains("wmdDrawerNavMessages"))
    assertTrue(html.contains("wmdDrawerNavContacts"))
    assertTrue(html.contains("wmdDrawerNavStatuses"))
    assertTrue(html.contains("wmdDrawerNavSettings"))
    assertTrue(html.contains("wmdDrawerConnTitle"))
    assertTrue(html.contains("wmdDrawerExitBtn"))
    assertTrue(html.contains("wmdEmojiBtn"))
    assertTrue(html.contains("wmdEmojiPicker"))
    assertTrue(html.contains("W-MD Bot"))

    val js = WhatsAppWebUiModule.JS
    assertTrue(js.contains("function wmdOpenDrawer()"))
    assertTrue(js.contains("function wmdCloseDrawer("))
    assertTrue(js.contains("function wmdHandleBackPress("))
    assertTrue(js.contains("popstate"))
    assertTrue(js.contains("pushState"))
    assertTrue(js.contains("function wmdToggleEmojiPicker()"))
    assertTrue(js.contains("function wmdSyncConnBadges("))
    assertTrue(js.contains("wmdIsMobile() ? \"messages\" : \"dashboard\""))
    assertFalse("ES6 let found", Regex("\\blet\\s+").containsMatchIn(js))
    assertFalse("ES6 const found", Regex("\\bconst\\s+").containsMatchIn(js))
    assertFalse("ES6 arrow function found", js.contains("=>"))
    assertFalse("ES6 template literal found", js.contains("`"))
  }
}
