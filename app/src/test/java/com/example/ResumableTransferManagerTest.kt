package com.example

import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.PartialCleanupResult
import com.example.lanfilebox.ResumableTransferManager
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeType
import com.example.lanfilebox.TransferOpResult
import com.example.lanfilebox.TransferStatus
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ResumableTransferManagerTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private fun volume(root: File): StorageVolumeInfo {
    return StorageVolumeInfo(
      id = "internal",
      label = "Internal",
      type = StorageVolumeType.INTERNAL,
      rootDir = root,
      mountState = "mounted",
      isRemovable = false,
      writable = true,
      totalBytes = 10_000_000L,
      freeBytes = 5_000_000L,
      usedBytes = 5_000_000L,
      usedPercent = 50,
    )
  }

  private fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
  }

  @Test
  fun upload_pauseReloadFromDisk_resumeAndVerifySha256() {
    val stateDir = tempFolder.newFolder("xfer_state")
    val driveRoot = tempFolder.newFolder("drive_root")
    val vol = volume(driveRoot)

    val payload = ByteArray(256 * 1024) { (it % 251).toByte() }
    val expectedSha = sha256Hex(payload)
    val fp = "${payload.size}:123456"

    val mgr1 = ResumableTransferManager(stateDir)
    val initRes =
      mgr1.initUpload(
        volume = vol,
        targetRelDir = "/Uploads",
        rawFileName = "archive.bin",
        totalBytes = payload.size.toLong(),
        expectedSha256 = expectedSha,
        sourceFingerprint = fp,
      ) as TransferOpResult.Success
    val transferId = initRes.record.id

    val firstHalf = payload.copyOfRange(0, 100_000)
    val chunk1 =
      mgr1.appendUploadChunk(
        transferId = transferId,
        offset = 0L,
        chunkStream = ByteArrayInputStream(firstHalf),
        chunkLength = firstHalf.size.toLong(),
        sourceFingerprint = fp,
      )
    assertTrue(chunk1 is TransferOpResult.Success)
    assertTrue(mgr1.pauseTransfer(transferId) is TransferOpResult.Success)

    // Simulated process restart: create a new ResumableTransferManager reading same stateDir
    val mgr2 = ResumableTransferManager(stateDir)
    val reloaded = mgr2.getTransfer(transferId)!!
    assertEquals(100_000L, reloaded.bytesTransferred)
    assertEquals(TransferStatus.PAUSED, reloaded.status)

    // Attempting to push chunk while PAUSED is rejected safely
    val blockedWhilePaused =
      mgr2.appendUploadChunk(
        transferId = transferId,
        offset = 100_000L,
        chunkStream = ByteArrayInputStream(byteArrayOf(1, 2)),
        chunkLength = 2L,
      )
    assertTrue(blockedWhilePaused is TransferOpResult.Failure)

    // Resume and send second half
    val resumed = mgr2.resumeTransfer(transferId, sourceFingerprint = fp)
    assertTrue(resumed is TransferOpResult.Success)
    val secondHalf = payload.copyOfRange(100_000, payload.size)
    val chunk2 =
      mgr2.appendUploadChunk(
        transferId = transferId,
        offset = 100_000L,
        chunkStream = ByteArrayInputStream(secondHalf),
        chunkLength = secondHalf.size.toLong(),
        sourceFingerprint = fp,
      )
    assertTrue(chunk2 is TransferOpResult.Success)

    val completed = mgr2.finalizeUpload(transferId, vol) as TransferOpResult.Success
    assertEquals(TransferStatus.COMPLETED, completed.record.status)
    assertEquals(expectedSha, completed.record.actualSha256)

    val finalFile = File(driveRoot, "Uploads/archive.bin")
    assertTrue(finalFile.isFile)
    assertArrayEquals(payload, finalFile.readBytes())
  }

  @Test
  fun rejectsSourceChange_shaMismatch_andCorruptedPartialBeforeResume() {
    val stateDir = tempFolder.newFolder("xfer_err_state")
    val driveRoot = tempFolder.newFolder("drive_err_root")
    val vol = volume(driveRoot)
    val mgr = ResumableTransferManager(stateDir)

    val data = "Resumable validation payload bytes!".toByteArray()
    val wrongSha = "0".repeat(64)
    val init =
      mgr.initUpload(
        volume = vol,
        targetRelDir = "/",
        rawFileName = "verify.bin",
        totalBytes = data.size.toLong(),
        expectedSha256 = wrongSha,
        sourceFingerprint = "fp_v1",
      ) as TransferOpResult.Success

    // Mismatched offset is rejected cleanly
    val badOffset =
      mgr.appendUploadChunk(init.record.id, offset = 5L, chunkStream = ByteArrayInputStream(data), chunkLength = data.size.toLong())
    assertTrue(badOffset is TransferOpResult.Failure)

    // Changed source fingerprint marks transfer FAILED and blocks stale continuation
    val changedFp =
      mgr.appendUploadChunk(
        init.record.id,
        offset = 0L,
        chunkStream = ByteArrayInputStream(data),
        chunkLength = data.size.toLong(),
        sourceFingerprint = "fp_v2_modified",
      )
    assertTrue(changedFp is TransferOpResult.Failure)
    assertEquals(TransferStatus.FAILED, mgr.getTransfer(init.record.id)!!.status)

    // Retry clears failure and completes upload, then SHA mismatch prevents publishing final file
    mgr.retryTransfer(init.record.id)
    val okChunk = mgr.appendUploadChunk(init.record.id, offset = 0L, chunkStream = ByteArrayInputStream(data), chunkLength = data.size.toLong())
    assertTrue(okChunk is TransferOpResult.Success)
    val shaFail = mgr.finalizeUpload(init.record.id, vol)
    assertTrue(shaFail is TransferOpResult.Failure)
    assertEquals(422, (shaFail as TransferOpResult.Failure).httpCode)
    assertFalse("Mismatched checksum must NOT move unverified file to target", File(driveRoot, "verify.bin").exists())

    // Corrupted partial on disk is caught on resumeTransfer
    val init2 =
      mgr.initUpload(vol, "/", "corrupt.bin", totalBytes = 100L) as TransferOpResult.Success
    mgr.appendUploadChunk(init2.record.id, 0L, ByteArrayInputStream(ByteArray(20)), 20L)
    mgr.pauseTransfer(init2.record.id)
    // Simulate truncation on disk
    File(init2.record.partialFilePath).writeBytes(ByteArray(5))
    val resumeCorrupt = mgr.resumeTransfer(init2.record.id)
    assertTrue(resumeCorrupt is TransferOpResult.Failure)
    assertEquals(TransferStatus.FAILED, mgr.getTransfer(init2.record.id)!!.status)
  }

  @Test
  fun cleanupAbandonedPartials_prunesExpiredAndOrphanedFiles() {
    val stateDir = tempFolder.newFolder("xfer_cleanup_state")
    val driveRoot = tempFolder.newFolder("drive_cleanup_root")
    val vol = volume(driveRoot)
    val mgr = ResumableTransferManager(stateDir, maxRetentionMs = 1_000L)

    val t0 = 10_000L
    val oldXfer = mgr.initUpload(vol, "/", "old.bin", totalBytes = 50L, nowMs = t0) as TransferOpResult.Success
    mgr.appendUploadChunk(oldXfer.record.id, 0L, ByteArrayInputStream(ByteArray(25)), 25L, nowMs = t0)
    val orphanPart = File(stateDir, "parts/orphan.part").apply {
      writeBytes(ByteArray(128))
      setLastModified(t0)
    }

    val cleaned: PartialCleanupResult = mgr.cleanupAbandonedPartials(nowMs = t0 + 5_000L)
    assertTrue(cleaned.removedPartsCount >= 2)
    assertTrue(cleaned.freedBytes >= 153L)
    assertFalse(orphanPart.exists())
    assertFalse(File(oldXfer.record.partialFilePath).exists())
  }

  @Test
  fun downloadEndpoint_supportsByteRangeAndIfRange_whilePreservingSimple200Downloads() {
    val root = tempFolder.newFolder("dl_range_root")
    val sample = File(root, "movie.bin").apply { writeBytes("0123456789ABCDEF".toByteArray()) }
    val freePort = ServerSocket(0).use { it.localPort }
    val engine =
      FileServerEngine(
        rootDir = root,
        port = freePort,
        onRootHtml = { "<html></html>" },
        onListJson = { p, q -> StorageOperations.listDirectoryPayloadJson(root, root, q) },
        onStatsJson = { "{}" },
        onDeletePost = { 200 to """{"ok":true}""" },
        onUploadPost = { _, _, _, _ -> 200 to """{"ok":true}""" },
      )
    engine.start()
    try {
      // 1. Simple download without Range returns 200 OK full bytes + ETag
      val connFull = (URL("http://127.0.0.1:$freePort/download?path=/movie.bin").openConnection() as HttpURLConnection)
      assertEquals(200, connFull.responseCode)
      val etag = connFull.getHeaderField("ETag")
      assertFalse(etag.isNullOrBlank())
      assertEquals("0123456789ABCDEF", connFull.inputStream.bufferedReader().readText())
      connFull.disconnect()

      // 2. Resumed download with Range + matching If-Range returns 206 Partial Content
      val connRange = (URL("http://127.0.0.1:$freePort/download?path=/movie.bin").openConnection() as HttpURLConnection)
      connRange.setRequestProperty("Range", "bytes=10-")
      connRange.setRequestProperty("If-Range", etag)
      assertEquals(206, connRange.responseCode)
      assertEquals("ABCDEF", connRange.inputStream.bufferedReader().readText())
      connRange.disconnect()

      // 3. Stale If-Range triggers full 200 re-download safely instead of corrupt splicing
      val connStale = (URL("http://127.0.0.1:$freePort/download?path=/movie.bin").openConnection() as HttpURLConnection)
      connStale.setRequestProperty("Range", "bytes=10-")
      connStale.setRequestProperty("If-Range", "\"stale-etag\"")
      assertEquals(200, connStale.responseCode)
      assertEquals("0123456789ABCDEF", connStale.inputStream.bufferedReader().readText())
      connStale.disconnect()
    } finally {
      engine.stop()
    }
  }
}
