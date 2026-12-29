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
    val vmStore = androidx.lifecycle.ViewModelStore()
    val vm = androidx.lifecycle.ViewModelProvider(vmStore, androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app))[WhatsAppViewModel::class.java]
    try {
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
    } finally {
      vmStore.clear()
    }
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
    val vmStore = androidx.lifecycle.ViewModelStore()
    val vm = androidx.lifecycle.ViewModelProvider(vmStore, androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app))[WhatsAppViewModel::class.java]
    try {
      vm.setReplyingTo(parsed[0])
      assertEquals("orig-1", vm.uiState.value.replyingTo?.id)
      vm.closeChat()
      assertEquals(null, vm.uiState.value.replyingTo)
    } finally {
      vmStore.clear()
    }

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

  @Test
  fun liveSync_handlesSseReconnectAndResetsStaleWebSeqCursor() = runBlocking {
    val reconnectDeferred = async(start = CoroutineStart.UNDISPATCHED) {
      withTimeout(2_000) {
        WhatsAppApiClient.liveEvents.first { it.event == "sse-reconnected" }
      }
    }
    WhatsAppApiClient.recordSseEvent("sse-reconnected", "{}")
    val ev = reconnectDeferred.await()
    assertEquals("sse-reconnected", ev.event)

    val js = WhatsAppWebUiModule.JS
    assertTrue("Web UI must detect server restart when latestSeq < wmdLastSeq", js.contains("d.latestSeq < wmdLastSeq"))
    assertTrue("Web UI must handle sse-reconnected event", js.contains("sse-reconnected"))
    assertTrue("Web UI must cache-bust live polling requests", js.contains("&_t="))
  }

  @Test
  fun parseStatuses_sanitizesNullSenderNameAndParsesPhoneAndMediaMeta() {
    val json =
      """
      {
        "statuses": [
          {
            "id": "st-null-1",
            "poster": "256700123456@s.whatsapp.net",
            "fromName": null,
            "posterName": "null",
            "fromMe": false,
            "type": "image",
            "text": "Sunset",
            "timestamp": 1700003000,
            "media": { "size": 204800, "mimetype": "image/jpeg" }
          },
          {
            "id": "st-lid-2",
            "poster": "123456789@lid",
            "fromName": "123456789@lid",
            "posterPhone": "256777888999",
            "fromMe": false,
            "type": "sticker",
            "timestamp": 1700003010
          },
          {
            "id": "st-me-3",
            "poster": "256700000001@s.whatsapp.net",
            "fromMe": true,
            "type": "video",
            "timestamp": 1700003020
          }
        ]
      }
      """.trimIndent()
    val parsed = WhatsAppJsonParser.parseStatuses(json)
    assertEquals(3, parsed.size)
    assertEquals("+256700123456", parsed[0].posterName)
    assertEquals("256700123456", parsed[0].posterPhone)
    assertFalse(parsed[0].posterName.equals("null", ignoreCase = true))
    assertTrue(parsed[0].hasMediaType)
    assertEquals(204800L, parsed[0].mediaSizeBytes)
    assertEquals("+256777888999", parsed[1].posterName)
    assertTrue(parsed[1].hasMediaType)
    assertEquals("My Status", parsed[2].posterName)
    assertTrue(parsed[2].hasMediaType)
  }

  @Test
  fun offlineStore_persistsAndServesChatsMessagesContactsStatuses_andRejectsPathTraversal() {
    val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
    val store = com.example.lanfilebox.whatsapp.WhatsAppOfflineStore
    store.clearAll(ctx)

    store.saveChats(
      ctx,
      """{"total":1,"chats":[{"id":"256700111222@s.whatsapp.net","unread":2,"lastMessageAt":1700005000,"contact":{"name":"Alice","phone":"256700111222"}}]}""",
    )
    store.saveMessages(
      ctx,
      "256700111222@s.whatsapp.net",
      """{"messages":[{"id":"m-off-1","chat":"256700111222@s.whatsapp.net","fromMe":false,"type":"text","text":"Offline readable","timestamp":1700005000}]}""",
    )
    store.saveContacts(
      ctx,
      """{"total":1,"contacts":[{"jid":"256700111222@s.whatsapp.net","name":"Alice","phone":"256700111222","saved":true}]}""",
    )
    store.saveStatuses(
      ctx,
      """{"statuses":[{"id":"st-off-1","poster":"256700111222@s.whatsapp.net","fromName":"Alice","fromMe":false,"type":"text","text":"Hi","timestamp":1700005000}]}""",
    )

    val chatsOffline = store.loadChatsJson(ctx)!!
    assertTrue(chatsOffline.contains("\"offline\":true"))
    assertTrue(chatsOffline.contains("Alice"))

    val msgsOffline = store.loadMessagesJson(ctx, "256700111222@s.whatsapp.net")!!
    assertTrue(msgsOffline.contains("\"offline\":true"))
    assertTrue(msgsOffline.contains("Offline readable"))

    val contactsOffline = store.loadContactsJson(ctx, search = "ali", savedOnly = true)!!
    assertTrue(contactsOffline.contains("\"offline\":true"))
    assertTrue(contactsOffline.contains("Alice"))

    val statusesOffline = store.loadStatusesJson(ctx)!!
    assertTrue(statusesOffline.contains("\"offline\":true"))
    assertTrue(statusesOffline.contains("st-off-1"))

    // Safe media resolver confines to layout.mediaDir and decodes encoded filenames while blocking encoded traversal
    val layout = com.example.lanfilebox.whatsapp.WhatsAppKeystoreManager.ensureStorageLayout(ctx)
    val safeMedia = File(layout.mediaDir, "chat/photo.jpg").apply {
      parentFile?.mkdirs()
      writeBytes(byteArrayOf(1, 2, 3))
    }
    val spacedMedia = File(layout.mediaDir, "chat/photo 1.jpg").apply {
      parentFile?.mkdirs()
      writeBytes(byteArrayOf(4, 5, 6))
    }
    assertNotNull(store.resolveOfflineMediaFile(ctx, "chat/photo.jpg"))
    assertNotNull(store.resolveOfflineMediaFile(ctx, "chat/photo%201.jpg"))
    assertEquals(null, store.resolveOfflineMediaFile(ctx, "../auth/creds.json"))
    assertEquals(null, store.resolveOfflineMediaFile(ctx, "chat/../../secret.txt"))
    assertEquals(null, store.resolveOfflineMediaFile(ctx, "chat/%2e%2e/auth/creds.json"))
    assertEquals(null, store.resolveOfflineMediaFile(ctx, "chat/%2e%2e%2fsecret.txt"))
    assertEquals(null, store.resolveOfflineMediaFile(ctx, "chat/sub%2f..%2fsecret.txt"))
    safeMedia.delete()
    spacedMedia.delete()

    // Fallback when engine port is offline
    val closedPort = ServerSocket(0).use { it.localPort }
    com.example.lanfilebox.whatsapp.WhatsAppKeystoreManager.testPortOverride = closedPort
    try {
      val (cCode, cBody) = WhatsAppApiClient.listChats(ctx)
      assertEquals(200, cCode)
      assertTrue(cBody.contains("\"offline\":true"))
      val (mCode, mBody) = WhatsAppApiClient.listMessages(ctx, "256700111222@s.whatsapp.net")
      assertEquals(200, mCode)
      assertTrue(mBody.contains("Offline readable"))
    } finally {
      com.example.lanfilebox.whatsapp.WhatsAppKeystoreManager.testPortOverride = null
      store.clearAll(ctx)
    }
  }

  @Test
  fun waToolkitDefaults_disableAutoDownloadAndBumpExtractionMarker() {
    val configJs = File("src/main/assets/wa-toolkit/src/config.js").readText()
    assertTrue(configJs.contains("autoDownloadMedia: bool(env('AUTO_DOWNLOAD_MEDIA'), false)"))
    assertTrue(configJs.contains("autoDownloadStatus: bool(env('AUTO_DOWNLOAD_STATUS'), false)"))

    val entryJs = File("src/main/assets/wa-toolkit/android-entry.js").readText()
    assertTrue(entryJs.contains("process.env.AUTO_DOWNLOAD_MEDIA = 'false'"))
    assertTrue(entryJs.contains("process.env.AUTO_DOWNLOAD_STATUS = 'false'"))
    assertTrue(entryJs.contains("/__android/recover"))
    assertTrue("android-entry.js must run anti-idle restart loop", entryJs.contains("JS_ANTI_IDLE_START"))
    assertTrue("android-entry.js must resume idle/stopped wa even when paused was false", entryJs.contains("wa.stopped || wa.state === 'idle'"))
    assertTrue("android-entry.js must schedule retry when boot start throws", entryJs.contains("scheduleAutoRecover('boot_start_error')"))

    val clientJs = File("src/main/assets/wa-toolkit/src/client.js").readText()
    val resetCount = Regex("this\\._retried405Count\\s*=\\s*0").findAll(clientJs).count()
    assertTrue("client.js must initialize and reset _retried405Count in constructor/start/recover/logout", resetCount >= 4)
    assertTrue("client.js must widen FRESH_APPEND_S to 1800", clientJs.contains("FRESH_APPEND_S = 1800"))
    assertTrue("client.js must emit live append messages within 24h", clientJs.contains("LIVE_APPEND_EMIT_S = 24 * 3600"))
    assertTrue("client.js must use tighter watchdog interval", clientJs.contains("WATCHDOG_INTERVAL_MS = 25_000"))
    assertTrue("client.js must track _syncDiag telemetry", clientJs.contains("this._syncDiag"))
    assertTrue("client.js must expose syncDiag in status()", clientJs.contains("syncDiag:"))
    assertTrue("client.js must resolve broadened poster alt fields", clientJs.contains("participantAlt") && clientJs.contains("remoteJidAlt"))

    val messagesJs = File("src/main/assets/wa-toolkit/src/messages.js").readText()
    assertTrue("messages.js must unwrap deviceSentMessage", messagesJs.contains("deviceSentMessage"))
    assertTrue("messages.js must unwrap associatedChildMessage", messagesJs.contains("associatedChildMessage"))

    val serverJs = File("src/main/assets/wa-toolkit/src/server.js").readText()
    assertTrue("server.js must forward contacts-updated over SSE", serverJs.contains("'contacts-updated'"))
    assertTrue("server.js must disable Nagle buffering for SSE", serverJs.contains("setNoDelay"))

    val storeJs = File("src/main/assets/wa-toolkit/src/store.js").readText()
    assertTrue("store.js tsOf must normalize ms timestamps", storeJs.contains("1e12"))

    val bridgeKt = File("src/main/java/com/example/lanfilebox/whatsapp/WhatsAppNodeBridge.kt").readText()
    assertTrue("Extraction marker must be bumped to v13", bridgeKt.contains("engine_extracted_v13"))

    val fgsKt = File("src/main/java/com/example/lanfilebox/whatsapp/WhatsAppForegroundService.kt").readText()
    assertTrue("FGS must only pause Node engine when userRequestedStop", fgsKt.contains("shutdownEngine(pauseNode = userRequestedStop)"))
    assertTrue("FGS must hold WakeLock/WifiLock while running", fgsKt.contains("acquireKeepAliveLocks()"))

    val apiKt = File("src/main/java/com/example/lanfilebox/whatsapp/WhatsAppApiClient.kt").readText()
    assertTrue("WhatsAppApiClient must use DROP_OLDEST overflow for live events", apiKt.contains("BufferOverflow.DROP_OLDEST"))
  }

  @Test
  fun groupStatusesBySender_pinsMineMergesIdentityOrdersAscAndCountsUnviewed() {
    val statuses = listOf(
      com.example.lanfilebox.whatsapp.WaStatusItem(
        id = "bob-2",
        poster = "256700222333@s.whatsapp.net",
        posterName = "Bob",
        posterPhone = "+256700222333",
        fromMe = false,
        type = "text",
        text = "Later",
        timestamp = 1700003000L,
      ),
      com.example.lanfilebox.whatsapp.WaStatusItem(
        id = "bob-1",
        poster = "999999@lid",
        posterName = "Bob",
        posterPhone = "+256700222333",
        fromMe = false,
        type = "image",
        text = "Earlier",
        timestamp = 1700002000L,
      ),
      com.example.lanfilebox.whatsapp.WaStatusItem(
        id = "me-1",
        poster = "me@s.whatsapp.net",
        posterName = "Me",
        posterPhone = "",
        fromMe = true,
        type = "text",
        text = "My update",
        timestamp = 1700001000L,
      ),
      com.example.lanfilebox.whatsapp.WaStatusItem(
        id = "carol-1",
        poster = "256700444555@s.whatsapp.net",
        posterName = "Carol",
        posterPhone = "+256700444555",
        fromMe = false,
        type = "text",
        text = "Viewed already",
        timestamp = 1700004000L,
      ),
    )

    val groups = com.example.lanfilebox.whatsapp.WhatsAppJsonParser.groupStatusesBySender(
      statuses = statuses,
      viewedIds = setOf("bob-1", "carol-1"),
    )
    assertEquals(3, groups.size)
    // My Status pinned first
    assertTrue(groups[0].isMine)
    assertEquals("My Status", groups[0].displayName)
    // Unviewed group (Bob) comes before already-viewed newer group (Carol)
    assertEquals("Bob", groups[1].displayName)
    assertEquals(2, groups[1].items.size)
    assertEquals("bob-1", groups[1].items[0].id)
    assertEquals("bob-2", groups[1].items[1].id)
    assertEquals(1, groups[1].unviewedCount)
    assertTrue(groups[1].hasUnviewed)
    // Carol is viewed so sorted last despite newer timestamp
    assertEquals("Carol", groups[2].displayName)
    assertEquals(0, groups[2].unviewedCount)
    assertFalse(groups[2].hasUnviewed)
  }

  @Test
  fun webUi_statusSenderMediaAndOfflineBadge_stayStrictlyEs5Css2() {
    val html = WhatsAppWebUiModule.HTML
    assertTrue(html.contains("Disabled (on-demand only)"))
    assertTrue(html.contains("wmdLiveDiagBox"))
    assertTrue(html.contains("wmdReconnectSseBtn"))

    val css = WhatsAppWebUiModule.CSS
    assertFalse("CSS3 flex forbidden", css.contains("display:flex") || css.contains("display: flex"))
    assertFalse("CSS3 grid forbidden", css.contains("display:grid") || css.contains("display: grid"))
    assertFalse("CSS custom var forbidden", css.contains("var(--"))

    val js = WhatsAppWebUiModule.JS
    assertTrue(js.contains("Offline cache"))
    assertTrue(js.contains("showing last synced chats."))
    assertTrue(js.contains("showing last synced messages."))
    assertTrue(js.contains("posterPhone"))
    assertTrue(js.contains("video_note"))
    assertTrue(js.contains("sticker"))
    assertTrue(js.contains("syncDiag"))
    assertTrue(js.contains("sse-reconnect"))
    assertTrue(js.contains("reloadStatuses = true"))
    assertFalse("ES6 let found", Regex("\\blet\\s+").containsMatchIn(js))
    assertFalse("ES6 const found", Regex("\\bconst\\s+").containsMatchIn(js))
    assertFalse("ES6 arrow function found", js.contains("=>"))
    assertFalse("ES6 template literal found", js.contains("`"))
    assertFalse("fetch() forbidden in ES5 Web UI", js.contains("fetch("))
  }
}
