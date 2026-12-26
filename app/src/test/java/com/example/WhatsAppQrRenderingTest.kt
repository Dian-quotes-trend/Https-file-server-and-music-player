package com.example

import android.graphics.Color
import com.example.lanfilebox.WebUiTemplate
import com.example.lanfilebox.whatsapp.WhatsAppProxyHandler
import com.example.lanfilebox.whatsapp.WhatsAppViewModel
import com.example.lanfilebox.whatsapp.WhatsAppWebUiModule
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhatsAppQrRenderingTest {

  private fun sampleWhatsAppQr(length: Int = 237): String {
    val prefix = "2@ABCDEF1234567890+/=,"
    val sb = StringBuilder(prefix)
    while (sb.length < length) {
      sb.append("k9Xm2Pq7Rt5Vw8Yz")
    }
    return sb.substring(0, length)
  }

  @Test
  fun qrCodeGenerator_supportsWhatsAppMultiBlockVersionsAndQuietZone() {
    val shortUrl = "http://192.168.1.50:8080"
    assertEquals(2, QrCodeGenerator.versionForPayload(shortUrl))
    assertEquals(25, QrCodeGenerator.generate(shortUrl).size)

    // Realistic WhatsApp QR payload (~237 chars -> Version 10, 57x57, 4 RS blocks, 16-bit length, version info)
    val waPayload = sampleWhatsAppQr(237)
    val version = QrCodeGenerator.versionForPayload(waPayload)
    assertEquals(10, version)
    val matrix = QrCodeGenerator.generate(waPayload)
    assertEquals(57, matrix.size)

    // Verify all 3 finder patterns (top-left, top-right, bottom-left centers dark, outer border dark)
    val s = matrix.size
    assertTrue(matrix.modules[0][0] && matrix.modules[3][3] && matrix.modules[6][6])
    assertTrue(matrix.modules[0][s - 1] && matrix.modules[3][s - 4] && matrix.modules[6][s - 7])
    assertTrue(matrix.modules[s - 1][0] && matrix.modules[s - 4][3] && matrix.modules[s - 7][6])
    // Verify timing patterns & dark module
    for (i in 8 until s - 8) {
      assertEquals(i % 2 == 0, matrix.modules[6][i])
      assertEquals(i % 2 == 0, matrix.modules[i][6])
    }
    assertTrue(matrix.modules[s - 8][8])

    // Verify top-right and bottom-left version info strips match (ISO/IEC 18004 V7+)
    for (i in 0 until 18) {
      val a = s - 11 + (i % 3)
      val b = i / 3
      assertEquals(matrix.modules[a][b], matrix.modules[b][a])
    }

    // Verify rendered Bitmap has pure white quiet zone around all 4 edges
    val bmp = QrCodeGenerator.renderBitmap(waPayload, targetPixelSize = 520, quietZoneModules = 4)
    try {
      assertTrue(bmp.width >= 65 && bmp.width == bmp.height)
      assertEquals(Color.WHITE, bmp.getPixel(0, 0))
      assertEquals(Color.WHITE, bmp.getPixel(bmp.width - 1, 0))
      assertEquals(Color.WHITE, bmp.getPixel(0, bmp.height - 1))
      assertEquals(Color.WHITE, bmp.getPixel(bmp.width - 1, bmp.height - 1))
    } finally {
      bmp.recycle()
    }

    // Verify PNG data URL output
    val dataUrl = QrCodeGenerator.renderPngDataUrl(waPayload, targetPixelSize = 390)
    assertTrue(dataUrl.startsWith("data:image/png;base64,"))
    assertTrue(dataUrl.length > 200)
  }

  @Test(expected = IllegalArgumentException::class)
  fun qrCodeGenerator_rejectsOversizedPayloadInsteadOfSilentTruncation() {
    QrCodeGenerator.generate("A".repeat(QrCodeGenerator.MAX_PAYLOAD_BYTES + 1))
  }

  @Test
  fun viewModel_extractQrPayload_acceptsOnlyNonBlankStrings() {
    assertEquals("2@live-qr-payload", WhatsAppViewModel.extractQrPayload("""{"qr":"2@live-qr-payload"}"""))
    assertNull(WhatsAppViewModel.extractQrPayload("""{"qr":""}"""))
    assertNull(WhatsAppViewModel.extractQrPayload("""{"qr":null}"""))
    assertNull(WhatsAppViewModel.extractQrPayload("""{"qr":{"nested":true}}"""))
    assertNull(WhatsAppViewModel.extractQrPayload("""{"qr":12345}"""))
    assertNull(WhatsAppViewModel.extractQrPayload("""{"other":"value"}"""))
    assertNull(WhatsAppViewModel.extractQrPayload("not-json"))
  }

  @Test
  fun viewModel_normalizeApiError_neverReturnsObjectObject() {
    assertEquals(
      "No QR code is waiting.",
      WhatsAppViewModel.normalizeApiError(
        """{"error":{"code":"NO_QR","message":"No QR code is waiting."}}""",
        "fallback",
      ),
    )
    assertEquals(
      "NOT_PAIRABLE",
      WhatsAppViewModel.normalizeApiError("""{"error":{"code":"NOT_PAIRABLE"}}""", "fallback"),
    )
    assertEquals(
      "Plain string error",
      WhatsAppViewModel.normalizeApiError("""{"error":"Plain string error"}""", "fallback"),
    )
    assertEquals(
      "Top level message",
      WhatsAppViewModel.normalizeApiError("""{"message":"Top level message"}""", "fallback"),
    )
    assertEquals(
      "fallback",
      WhatsAppViewModel.normalizeApiError("""{"error":{"message":"[object Object]"}}""", "fallback"),
    )
    assertEquals("fallback", WhatsAppViewModel.normalizeApiError("", "fallback"))
  }

  @Test
  fun proxyHandler_handleQrProxy_rendersPngDataUrlAndHidesRawQrPayload() {
    val waPayload = sampleWhatsAppQr(237)
    val (okCode, okBody) = WhatsAppProxyHandler.handleQrProxy(200, JSONObject().put("qr", waPayload).toString())
    assertEquals(200, okCode)
    val okJson = JSONObject(okBody)
    assertTrue(okJson.getBoolean("hasQr"))
    assertTrue(okJson.getString("dataUrl").startsWith("data:image/png;base64,"))
    assertFalse("Raw QR string should not be exposed in web proxy response", okBody.contains(waPayload))

    val (nfCode, nfBody) =
      WhatsAppProxyHandler.handleQrProxy(404, """{"error":{"code":"NO_QR","message":"No QR code is waiting."}}""")
    assertEquals(404, nfCode)
    val nfJson = JSONObject(nfBody)
    assertEquals("No QR code is waiting.", nfJson.getJSONObject("error").getString("message"))
    assertFalse(nfBody.contains("[object Object]"))

    val (badCode, badBody) = WhatsAppProxyHandler.handleQrProxy(200, """{"qr":{"bad":1}}""")
    assertEquals(404, badCode)
    assertTrue(badBody.contains("NO_QR"))
  }

  @Test
  fun webUi_extractErrorText_handlesObjects_andQrLifecycleClearsOnCloseAndOpen() {
    val html = WebUiTemplate.buildHtml(currentPath = "/", initialItemsJson = "[]", pinLockEnabled = false, geminiEnabled = false)
    assertTrue(html.contains("typeof parsed.error === \"object\""))
    assertTrue(html.contains("parsed.error.message"))

    val js = WhatsAppWebUiModule.JS
    assertTrue(js.contains("function wmdFetchQr()"))
    assertTrue(js.contains("function wmdClearQrBox("))
    assertTrue(js.contains("ev === \"open\""))
    assertTrue(js.contains("ev === \"close\""))
    assertTrue(js.contains("ev === \"logged-out\""))
    assertFalse("ES6 let found", Regex("\\blet\\s+").containsMatchIn(js))
    assertFalse("ES6 const found", Regex("\\bconst\\s+").containsMatchIn(js))
    assertFalse("ES6 arrow function found", js.contains("=>"))
    assertFalse("ES6 template literal found", js.contains("`"))
    assertFalse("Web UI must not render raw QR payload text", js.contains("escapeHtml(d.qr)"))

    // Ensure native Pair tab never prints uiState.qrText
    val screenSrc =
      File("src/main/java/com/example/ui/WhatsAppTabScreen.kt").readText() +
        "\n" +
        File("src/main/java/com/example/ui/WhatsAppPairUi.kt").readText()
    assertTrue(screenSrc.contains("wa_qr_image"))
    assertFalse("Native Pair tab must not render raw qrText", screenSrc.contains("uiState.qrText"))
  }
}
