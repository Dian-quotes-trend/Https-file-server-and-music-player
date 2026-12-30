package com.example

import com.example.lanfilebox.hub.HubLayoutPrefs
import com.example.lanfilebox.hub.WifiDirectProtocol
import com.example.lanfilebox.hub.WifiDirectShareManager
import java.io.File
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
class WifiDirectModuleTest {

  @Test
  fun frameHeaderRoundTripValidatesMagicAndSanitizesFilename() {
    val header =
      WifiDirectProtocol.FrameHeader(
        command = WifiDirectProtocol.CMD_PUSH_FILE,
        transferId = "tx-123",
        fileName = "../../secret\\report.pdf",
        sizeBytes = 4096L,
        mimeType = "application/pdf",
        sha256 = "AABBCC",
        senderName = "Pixel 9",
        listenPort = 8988,
      )
    val encoded = WifiDirectProtocol.encodeHeaderLine(header)
    val decoded = WifiDirectProtocol.decodeHeaderLine(encoded)
    assertNotNull(decoded)
    assertEquals(WifiDirectProtocol.CMD_PUSH_FILE, decoded!!.command)
    assertEquals("tx-123", decoded.transferId)
    assertEquals("report.pdf", decoded.fileName)
    assertEquals(4096L, decoded.sizeBytes)
    assertEquals("aabbcc", decoded.sha256)
    assertEquals("Pixel 9", decoded.senderName)
    assertEquals(8988, decoded.listenPort)

    assertNull(WifiDirectProtocol.decodeHeaderLine("""{"magic":"WRONG","command":"HELLO"}"""))
    assertNull(WifiDirectProtocol.decodeHeaderLine("not json"))
  }

  @Test
  fun sanitizeFileNamePreventsTraversalAndPreservesExtension() {
    assertEquals("photo.jpg", WifiDirectProtocol.sanitizeFileName("../../DCIM/photo.jpg"))
    assertEquals("notes.txt", WifiDirectProtocol.sanitizeFileName("C:\\Users\\bob\\notes.txt"))
    assertEquals("wifi_direct_file", WifiDirectProtocol.sanitizeFileName(".."))
    assertEquals("wifi_direct_file", WifiDirectProtocol.sanitizeFileName("   "))

    val longName = "a".repeat(200) + ".mp4"
    val sanitizedLong = WifiDirectProtocol.sanitizeFileName(longName)
    assertTrue(sanitizedLong.length <= 160)
    assertTrue(sanitizedLong.endsWith(".mp4"))
  }

  @Test
  fun ackAndOffersListRoundTrip() {
    val ack = WifiDirectProtocol.TransferAck(ok = true, savedName = "demo.zip", verifiedSha256 = true)
    val decodedAck = WifiDirectProtocol.decodeAck(WifiDirectProtocol.encodeAck(ack))
    assertTrue(decodedAck.ok)
    assertEquals("demo.zip", decodedAck.savedName)
    assertTrue(decodedAck.verifiedSha256)

    val offers =
      listOf(
        WifiDirectProtocol.OfferedFileSummary("id-1", "album.zip", 1024L, "application/zip"),
        WifiDirectProtocol.OfferedFileSummary("id-2", "../evil.txt", 50L, "text/plain"),
      )
    val decodedOffers = WifiDirectProtocol.decodeOffersList(WifiDirectProtocol.encodeOffersList(offers))
    assertEquals(2, decodedOffers.size)
    assertEquals("album.zip", decodedOffers[0].fileName)
    assertEquals("evil.txt", decodedOffers[1].fileName)
  }

  @Test
  fun buildWifiQrPayloadEscapesSpecialCharacters() {
    val payload = WifiDirectProtocol.buildWifiQrPayload("DIRECT-AB:LAN;File", "pass\\12,34")
    assertEquals("WIFI:T:WPA;S:DIRECT-AB\\:LAN\\;File;P:pass\\\\12\\,34;;", payload)
  }

  @Test
  fun hubLayoutIncludesWifiDirectCardAndQueueManagesLocalFiles() {
    assertTrue(HubLayoutPrefs.DEFAULT_ORDER.contains(HubLayoutPrefs.CARD_WIFI_DIRECT))
    assertTrue(HubLayoutPrefs.DEFAULT_PINNED.contains(HubLayoutPrefs.CARD_WIFI_DIRECT))

    WifiDirectShareManager.clearSendQueue()
    val tmp = File.createTempFile("p2p_unit_test", ".txt")
    try {
      tmp.writeText("hello wifi direct")
      assertTrue(WifiDirectShareManager.queueLocalFile(tmp))
      val queued = WifiDirectShareManager.state.value.stagedSendQueue
      assertEquals(1, queued.size)
      assertEquals(tmp.name, queued.first().fileName)
      assertEquals(tmp.length(), queued.first().sizeBytes)

      // Duplicate queue attempt of same file path should not duplicate.
      assertTrue(WifiDirectShareManager.queueLocalFile(tmp))
      assertEquals(1, WifiDirectShareManager.state.value.stagedSendQueue.size)

      WifiDirectShareManager.removeQueuedFile(queued.first().id)
      assertFalse(WifiDirectShareManager.state.value.stagedSendQueue.any { it.id == queued.first().id })
    } finally {
      tmp.delete()
      WifiDirectShareManager.clearSendQueue()
    }
  }
}
