package com.example.lanfilebox

import android.content.Context
import com.example.ServerPreferences
import com.example.ServerRuntimeBus
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class TransferDirection {
  UPLOAD,
  DOWNLOAD,
}

enum class TransferStatus {
  QUEUED,
  RUNNING,
  PAUSED,
  COMPLETED,
  FAILED,
  CANCELLED,
}

data class ResumableTransferRecord(
  val id: String,
  val direction: TransferDirection,
  val fileName: String,
  val driveId: String,
  val targetRelDir: String,
  val finalRelPath: String,
  val partialFilePath: String,
  val totalBytes: Long,
  val bytesTransferred: Long,
  val expectedSha256: String = "",
  val actualSha256: String = "",
  val sourceFingerprint: String = "",
  val status: TransferStatus = TransferStatus.QUEUED,
  val speedBytesPerSec: Long = 0L,
  val failureReason: String = "",
  val clientLabel: String = "LAN Client",
  val createdAtMs: Long = 0L,
  val updatedAtMs: Long = 0L,
) {
  val progressPercent: Int
    get() =
      if (totalBytes > 0L) ((bytesTransferred * 100L) / totalBytes).toInt().coerceIn(0, 100)
      else if (status == TransferStatus.COMPLETED) 100 else 0

  val isTerminal: Boolean
    get() = status == TransferStatus.COMPLETED || status == TransferStatus.CANCELLED
}

sealed interface TransferOpResult {
  data class Success(val record: ResumableTransferRecord) : TransferOpResult
  data class Failure(val httpCode: Int, val reason: String, val record: ResumableTransferRecord? = null) : TransferOpResult
}

data class PartialCleanupResult(
  val removedPartsCount: Int,
  val freedBytes: Long,
  val prunedRecordsCount: Int,
)

/**
 * Persistent queue and chunked-transfer manager supporting large uploads/downloads across pauses,
 * reconnects, and process restarts.
 *
 * - Streams data with a bounded 64 KB buffer; never loads whole files into memory.
 * - Verifies chunk offsets and detects changed source files or corrupted `.part` state before resume.
 * - Verifies completed uploads via streamed SHA-256 checksum (always computed, verified if expectedSha256 is set).
 * - Automatically prunes abandoned `.part` staging files according to retention policy.
 */
class ResumableTransferManager(
  private val stateDir: File,
  private val maxRetentionMs: Long = DEFAULT_PARTIAL_RETENTION_MS,
) {
  private val lock = Any()
  private val partsDir = File(stateDir, PARTS_SUBDIR).apply { mkdirs() }
  private val queueFile = File(stateDir, QUEUE_FILE_NAME)
  private val records = LinkedHashMap<String, ResumableTransferRecord>()
  private val _transfersState = MutableStateFlow<List<ResumableTransferRecord>>(emptyList())
  val transfersState: StateFlow<List<ResumableTransferRecord>> = _transfersState.asStateFlow()

  init {
    stateDir.mkdirs()
    partsDir.mkdirs()
    loadFromDiskLocked()
  }

  fun listTransfers(): List<ResumableTransferRecord> = synchronized(lock) {
    records.values.sortedByDescending { it.updatedAtMs }
  }

  fun getTransfer(id: String): ResumableTransferRecord? = synchronized(lock) {
    records[id]
  }

  fun initUpload(
    volume: StorageVolumeInfo,
    targetRelDir: String,
    rawFileName: String,
    totalBytes: Long,
    expectedSha256: String = "",
    sourceFingerprint: String = "",
    clientLabel: String = "LAN Client",
    nowMs: Long = System.currentTimeMillis(),
  ): TransferOpResult = synchronized(lock) {
    if (volume.mountState == "detached" || !volume.readable) {
      return TransferOpResult.Failure(409, "Drive '${volume.label}' is unavailable.")
    }
    if (!volume.writable) {
      return TransferOpResult.Failure(403, "Drive '${volume.label}' is read-only.")
    }
    if (volume.accessSource != "file") {
      return TransferOpResult.Failure(
        409,
        "Chunked resumable staging requires a mounted local/OTG filesystem volume; use standard /api/upload for SAF.",
      )
    }
    val safeName = StorageOperations.sanitizeEntryName(rawFileName)
    if (safeName.isEmpty()) {
      return TransferOpResult.Failure(400, "Invalid file name for resumable upload.")
    }
    val targetDir = StorageVolumeRegistry.resolveSafeTarget(volume, targetRelDir)
      ?: return TransferOpResult.Failure(403, "Target folder is outside allowed storage root.")
    if (RecycleBinManager.isProtectedPath(File(targetDir, safeName))) {
      return TransferOpResult.Failure(403, "Cannot overwrite protected security or WhatsApp files.")
    }
    if (!targetDir.exists() && !targetDir.mkdirs()) {
      return TransferOpResult.Failure(403, "Cannot create target folder.")
    }

    val cleanFingerprint = sourceFingerprint.trim()
    val cleanSha = expectedSha256.trim().lowercase()
    val normDir = StorageOperations.toRelativeWebPath(volume.rootDir, targetDir)

    // Reuse existing matching unfinished session if sourceFingerprint & size match cleanly
    if (cleanFingerprint.isNotEmpty()) {
      val existing =
        records.values.firstOrNull { rec ->
          rec.direction == TransferDirection.UPLOAD &&
            !rec.isTerminal &&
            rec.driveId == volume.id &&
            rec.targetRelDir == normDir &&
            rec.fileName == safeName &&
            rec.sourceFingerprint == cleanFingerprint &&
            rec.totalBytes == totalBytes.coerceAtLeast(0L)
        }
      if (existing != null) {
        val partFile = File(existing.partialFilePath)
        if (partFile.isFile && partFile.length() == existing.bytesTransferred) {
          return TransferOpResult.Success(existing)
        }
      }
    }

    val id = "xfer_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    val partFile = File(partsDir, "$id.part")
    runCatching {
      if (partFile.exists()) partFile.delete()
      partFile.createNewFile()
    }.onFailure { err ->
      return TransferOpResult.Failure(500, err.message ?: "Could not allocate partial transfer file.")
    }

    val rec =
      ResumableTransferRecord(
        id = id,
        direction = TransferDirection.UPLOAD,
        fileName = safeName,
        driveId = volume.id,
        targetRelDir = normDir,
        finalRelPath = if (normDir == "/") "/$safeName" else "$normDir/$safeName",
        partialFilePath = partFile.absolutePath,
        totalBytes = totalBytes.coerceAtLeast(0L),
        bytesTransferred = 0L,
        expectedSha256 = cleanSha,
        sourceFingerprint = cleanFingerprint,
        status = TransferStatus.QUEUED,
        clientLabel = clientLabel.ifBlank { "LAN Client" },
        createdAtMs = nowMs,
        updatedAtMs = nowMs,
      )
    putAndPersistLocked(rec)
    return TransferOpResult.Success(rec)
  }

  fun appendUploadChunk(
    transferId: String,
    offset: Long,
    chunkStream: InputStream,
    chunkLength: Long,
    sourceFingerprint: String? = null,
    nowMs: Long = System.currentTimeMillis(),
  ): TransferOpResult {
    val startRec: ResumableTransferRecord
    synchronized(lock) {
      val rec = records[transferId]
        ?: return TransferOpResult.Failure(404, "Resumable transfer session not found.")
      when (rec.status) {
        TransferStatus.PAUSED ->
          return TransferOpResult.Failure(409, "Transfer is paused; resume before sending chunks.", rec)
        TransferStatus.CANCELLED ->
          return TransferOpResult.Failure(409, "Transfer was cancelled.", rec)
        TransferStatus.COMPLETED ->
          return TransferOpResult.Failure(409, "Transfer is already completed.", rec)
        TransferStatus.FAILED ->
          return TransferOpResult.Failure(409, "Transfer failed (${rec.failureReason}). Retry or resume first.", rec)
        TransferStatus.QUEUED, TransferStatus.RUNNING -> Unit
      }
      if (!sourceFingerprint.isNullOrBlank() && rec.sourceFingerprint.isNotEmpty() && sourceFingerprint.trim() != rec.sourceFingerprint) {
        val failed =
          rec.copy(
            status = TransferStatus.FAILED,
            failureReason = "Source file changed since transfer started; restart transfer.",
            updatedAtMs = nowMs,
          )
        putAndPersistLocked(failed)
        return TransferOpResult.Failure(409, failed.failureReason, failed)
      }
      if (offset != rec.bytesTransferred) {
        return TransferOpResult.Failure(
          409,
          "Chunk offset mismatch: expected ${rec.bytesTransferred}, got $offset.",
          rec,
        )
      }
      val partFile = File(rec.partialFilePath)
      if (!partFile.exists() || partFile.length() != rec.bytesTransferred) {
        val failed =
          rec.copy(
            status = TransferStatus.FAILED,
            failureReason = "Partial data missing or corrupted on disk; restart transfer.",
            updatedAtMs = nowMs,
          )
        putAndPersistLocked(failed)
        return TransferOpResult.Failure(409, failed.failureReason, failed)
      }
      if (rec.totalBytes > 0L && offset + chunkLength > rec.totalBytes) {
        return TransferOpResult.Failure(
          400,
          "Chunk exceeds declared total size (${rec.totalBytes} bytes).",
          rec,
        )
      }
      startRec = rec.copy(status = TransferStatus.RUNNING, failureReason = "", updatedAtMs = nowMs)
      putAndPersistLocked(startRec)
    }

    ServerRuntimeBus.startTransfer(startRec.id, "upload", startRec.fileName, startRec.clientLabel, startRec.totalBytes)
    val t0 = System.currentTimeMillis()
    var writtenThisChunk = 0L
    try {
      val partFile = File(startRec.partialFilePath)
      FileOutputStream(partFile, true).use { fos ->
        val buf = ByteArray(STREAM_BUFFER_BYTES)
        var remaining = chunkLength.coerceAtLeast(0L)
        while (remaining > 0L) {
          val maxRead = minOf(buf.size.toLong(), remaining).toInt()
          val n = chunkStream.read(buf, 0, maxRead)
          if (n <= 0) break
          fos.write(buf, 0, n)
          writtenThisChunk += n
          remaining -= n
          ServerRuntimeBus.updateTransfer(
            startRec.id,
            startRec.bytesTransferred + writtenThisChunk,
            startRec.totalBytes.takeIf { it > 0L },
            startRec.fileName,
          )
        }
        fos.fd.sync()
      }
      if (chunkLength > 0L && writtenThisChunk != chunkLength) {
        synchronized(lock) {
          val cur = records[transferId] ?: startRec
          val failed =
            cur.copy(
              bytesTransferred = File(cur.partialFilePath).length(),
              status = TransferStatus.PAUSED,
              failureReason = "Chunk stream ended early at ${startRec.bytesTransferred + writtenThisChunk} bytes; resume supported.",
              updatedAtMs = System.currentTimeMillis(),
            )
          putAndPersistLocked(failed)
          return TransferOpResult.Failure(400, failed.failureReason, failed)
        }
      }
      val doneAt = System.currentTimeMillis()
      val elapsedMs = (doneAt - t0).coerceAtLeast(50L)
      val speed = (writtenThisChunk * 1000L) / elapsedMs
      synchronized(lock) {
        val cur = records[transferId] ?: startRec
        val newOffset = cur.bytesTransferred + writtenThisChunk
        val updated =
          cur.copy(
            bytesTransferred = newOffset,
            speedBytesPerSec = speed,
            updatedAtMs = nowMs,
          )
        putAndPersistLocked(updated)
        return TransferOpResult.Success(updated)
      }
    } catch (e: IOException) {
      val now = System.currentTimeMillis()
      synchronized(lock) {
        val cur = records[transferId] ?: startRec
        val onDisk = runCatching { File(cur.partialFilePath).length() }.getOrDefault(cur.bytesTransferred)
        val paused =
          cur.copy(
            bytesTransferred = onDisk,
            status = TransferStatus.PAUSED,
            failureReason = e.message?.takeIf { it.isNotBlank() } ?: "Connection interrupted during chunk upload.",
            updatedAtMs = now,
          )
        putAndPersistLocked(paused)
        return TransferOpResult.Failure(500, paused.failureReason, paused)
      }
    } finally {
      ServerRuntimeBus.finishTransfer(startRec.id)
    }
  }

  fun finalizeUpload(
    transferId: String,
    volume: StorageVolumeInfo,
    nowMs: Long = System.currentTimeMillis(),
  ): TransferOpResult = synchronized(lock) {
    val rec = records[transferId]
      ?: return TransferOpResult.Failure(404, "Transfer not found.")
    if (rec.status == TransferStatus.PAUSED || rec.status == TransferStatus.CANCELLED) {
      return TransferOpResult.Failure(409, "Cannot finalize transfer in ${rec.status.name} state.", rec)
    }
    if (rec.status == TransferStatus.COMPLETED) {
      return TransferOpResult.Success(rec)
    }
    val partFile = File(rec.partialFilePath)
    if (!partFile.isFile) {
      val failed = rec.copy(status = TransferStatus.FAILED, failureReason = "Partial upload file is missing.", updatedAtMs = nowMs)
      putAndPersistLocked(failed)
      return TransferOpResult.Failure(404, failed.failureReason, failed)
    }
    val actualLen = partFile.length()
    if (actualLen != rec.bytesTransferred || (rec.totalBytes > 0L && actualLen != rec.totalBytes)) {
      val failed =
        rec.copy(
          status = TransferStatus.FAILED,
          failureReason = "Incomplete upload: expected ${rec.totalBytes} bytes, received $actualLen bytes.",
          updatedAtMs = nowMs,
        )
      putAndPersistLocked(failed)
      return TransferOpResult.Failure(400, failed.failureReason, failed)
    }

    val sha256 = computeFileSha256(partFile)
    if (sha256 == null) {
      val failed = rec.copy(status = TransferStatus.FAILED, failureReason = "Could not compute SHA-256 checksum.", updatedAtMs = nowMs)
      putAndPersistLocked(failed)
      return TransferOpResult.Failure(500, failed.failureReason, failed)
    }
    if (rec.expectedSha256.isNotEmpty() && !sha256.equals(rec.expectedSha256, ignoreCase = true)) {
      val failed =
        rec.copy(
          actualSha256 = sha256,
          status = TransferStatus.FAILED,
          failureReason = "SHA-256 verification failed: expected ${rec.expectedSha256.take(12)}…, got ${sha256.take(12)}…",
          updatedAtMs = nowMs,
        )
      putAndPersistLocked(failed)
      return TransferOpResult.Failure(422, failed.failureReason, failed)
    }

    val destDir = StorageVolumeRegistry.resolveSafeTarget(volume, rec.targetRelDir)
      ?: return TransferOpResult.Failure(403, "Target directory is outside allowed root.", rec)
    if (!destDir.exists() && !destDir.mkdirs()) {
      return TransferOpResult.Failure(403, "Cannot create target directory.", rec)
    }
    val finalDest = deduplicateDestFile(destDir, rec.fileName)
    val finalCanon = runCatching { finalDest.canonicalFile }.getOrNull()
    val rootCanon = runCatching { volume.rootDir.canonicalFile }.getOrNull()
    if (finalCanon == null || rootCanon == null || (!finalCanon.path.startsWith(rootCanon.path + File.separator))) {
      return TransferOpResult.Failure(403, "Destination escapes volume root.", rec)
    }

    val moved = movePartToFinal(partFile, finalDest)
    if (!moved) {
      val failed =
        rec.copy(
          actualSha256 = sha256,
          status = TransferStatus.FAILED,
          failureReason = "Could not move verified upload into '${rec.targetRelDir}'.",
          updatedAtMs = nowMs,
        )
      putAndPersistLocked(failed)
      return TransferOpResult.Failure(500, failed.failureReason, failed)
    }

    val finalWebPath = StorageOperations.toRelativeWebPath(volume.rootDir, finalDest)
    val completed =
      rec.copy(
        finalRelPath = finalWebPath,
        actualSha256 = sha256,
        totalBytes = actualLen,
        bytesTransferred = actualLen,
        status = TransferStatus.COMPLETED,
        failureReason = "",
        updatedAtMs = nowMs,
      )
    putAndPersistLocked(completed)
    com.example.lanfilebox.AudioFeedbackManager.onFileUploadComplete(null)
    return TransferOpResult.Success(completed)
  }

  fun recordDownloadCheckpoint(
    transferId: String? = null,
    fileName: String,
    driveId: String,
    relPath: String,
    totalBytes: Long,
    bytesTransferred: Long,
    sourceFingerprint: String,
    clientLabel: String,
    status: TransferStatus,
    failureReason: String = "",
    nowMs: Long = System.currentTimeMillis(),
  ): ResumableTransferRecord = synchronized(lock) {
    val id = transferId?.takeIf { it.isNotBlank() } ?: "dl_${UUID.randomUUID().toString().replace("-", "").take(14)}"
    val prev = records[id]
    val rec =
      ResumableTransferRecord(
        id = id,
        direction = TransferDirection.DOWNLOAD,
        fileName = fileName,
        driveId = driveId,
        targetRelDir = relPath.substringBeforeLast('/', "").ifBlank { "/" },
        finalRelPath = relPath,
        partialFilePath = "",
        totalBytes = totalBytes.coerceAtLeast(0L),
        bytesTransferred = bytesTransferred.coerceAtLeast(0L),
        sourceFingerprint = sourceFingerprint,
        status = status,
        speedBytesPerSec = prev?.speedBytesPerSec ?: 0L,
        failureReason = failureReason,
        clientLabel = clientLabel.ifBlank { "LAN Client" },
        createdAtMs = prev?.createdAtMs ?: nowMs,
        updatedAtMs = nowMs,
      )
    putAndPersistLocked(rec)
    rec
  }

  fun pauseTransfer(transferId: String, nowMs: Long = System.currentTimeMillis()): TransferOpResult = synchronized(lock) {
    val rec = records[transferId] ?: return TransferOpResult.Failure(404, "Transfer not found.")
    if (rec.isTerminal) {
      return TransferOpResult.Failure(409, "Cannot pause a ${rec.status.name.lowercase()} transfer.", rec)
    }
    val updated = rec.copy(status = TransferStatus.PAUSED, updatedAtMs = nowMs)
    putAndPersistLocked(updated)
    return TransferOpResult.Success(updated)
  }

  fun resumeTransfer(
    transferId: String,
    sourceFingerprint: String? = null,
    nowMs: Long = System.currentTimeMillis(),
  ): TransferOpResult = synchronized(lock) {
    val rec = records[transferId] ?: return TransferOpResult.Failure(404, "Transfer not found.")
    if (rec.status == TransferStatus.COMPLETED || rec.status == TransferStatus.CANCELLED) {
      return TransferOpResult.Failure(409, "Transfer is already ${rec.status.name.lowercase()}.", rec)
    }
    if (!sourceFingerprint.isNullOrBlank() && rec.sourceFingerprint.isNotEmpty() && sourceFingerprint.trim() != rec.sourceFingerprint) {
      val failed =
        rec.copy(
          status = TransferStatus.FAILED,
          failureReason = "Source file changed since pause; please retry from start.",
          updatedAtMs = nowMs,
        )
      putAndPersistLocked(failed)
      return TransferOpResult.Failure(409, failed.failureReason, failed)
    }
    if (rec.direction == TransferDirection.UPLOAD) {
      val part = File(rec.partialFilePath)
      if (!part.isFile || part.length() != rec.bytesTransferred) {
        val failed =
          rec.copy(
            status = TransferStatus.FAILED,
            failureReason = "Partial upload file missing or corrupted (${runCatching { part.length() }.getOrDefault(-1L)} vs ${rec.bytesTransferred} bytes).",
            updatedAtMs = nowMs,
          )
        putAndPersistLocked(failed)
        return TransferOpResult.Failure(409, failed.failureReason, failed)
      }
    }
    val resumed = rec.copy(status = TransferStatus.RUNNING, failureReason = "", updatedAtMs = nowMs)
    putAndPersistLocked(resumed)
    return TransferOpResult.Success(resumed)
  }

  fun retryTransfer(transferId: String, nowMs: Long = System.currentTimeMillis()): TransferOpResult = synchronized(lock) {
    val rec = records[transferId] ?: return TransferOpResult.Failure(404, "Transfer not found.")
    if (rec.status == TransferStatus.COMPLETED) {
      return TransferOpResult.Failure(409, "Transfer already completed.", rec)
    }
    if (rec.direction == TransferDirection.UPLOAD) {
      val part = File(rec.partialFilePath)
      if (!part.isFile || part.length() != rec.bytesTransferred || rec.failureReason.contains("changed", ignoreCase = true)) {
        runCatching {
          if (part.exists()) part.delete()
          part.createNewFile()
        }
        val reset =
          rec.copy(
            bytesTransferred = 0L,
            actualSha256 = "",
            status = TransferStatus.QUEUED,
            failureReason = "",
            updatedAtMs = nowMs,
          )
        putAndPersistLocked(reset)
        return TransferOpResult.Success(reset)
      }
    }
    val retried = rec.copy(status = TransferStatus.QUEUED, failureReason = "", updatedAtMs = nowMs)
    putAndPersistLocked(retried)
    return TransferOpResult.Success(retried)
  }

  fun cancelTransfer(transferId: String, nowMs: Long = System.currentTimeMillis()): TransferOpResult = synchronized(lock) {
    val rec = records[transferId] ?: return TransferOpResult.Failure(404, "Transfer not found.")
    if (rec.partialFilePath.isNotBlank()) {
      runCatching { File(rec.partialFilePath).delete() }
    }
    val cancelled = rec.copy(status = TransferStatus.CANCELLED, failureReason = "Cancelled by user", updatedAtMs = nowMs)
    putAndPersistLocked(cancelled)
    return TransferOpResult.Success(cancelled)
  }

  fun cleanupAbandonedPartials(nowMs: Long = System.currentTimeMillis()): PartialCleanupResult = synchronized(lock) {
    var removedParts = 0
    var freed = 0L
    var prunedRecords = 0

    val activePartPaths = HashSet<String>()
    val iter = records.entries.iterator()
    while (iter.hasNext()) {
      val entry = iter.next()
      val rec = entry.value
      val ageMs = (nowMs - rec.updatedAtMs).coerceAtLeast(0L)
      val expired = ageMs >= maxRetentionMs
      if (rec.isTerminal && expired) {
        if (rec.partialFilePath.isNotBlank()) {
          val f = File(rec.partialFilePath)
          if (f.exists()) {
            freed += f.length().coerceAtLeast(0L)
            if (f.delete()) removedParts++
          }
        }
        iter.remove()
        prunedRecords++
      } else if ((rec.status == TransferStatus.PAUSED || rec.status == TransferStatus.FAILED || rec.status == TransferStatus.QUEUED || rec.status == TransferStatus.RUNNING) && expired) {
        if (rec.partialFilePath.isNotBlank()) {
          val f = File(rec.partialFilePath)
          if (f.exists()) {
            freed += f.length().coerceAtLeast(0L)
            if (f.delete()) removedParts++
          }
        }
        iter.remove()
        prunedRecords++
      } else if (rec.partialFilePath.isNotBlank()) {
        activePartPaths.add(runCatching { File(rec.partialFilePath).canonicalPath }.getOrDefault(rec.partialFilePath))
      }
    }

    // Remove any orphaned .part files in partsDir older than maxRetentionMs or not referenced
    val diskParts = partsDir.listFiles().orEmpty()
    for (f in diskParts) {
      val canon = runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
      val orphaned = canon !in activePartPaths
      val stale = (nowMs - f.lastModified()).coerceAtLeast(0L) >= maxRetentionMs
      if (f.isFile && (orphaned || stale)) {
        freed += f.length().coerceAtLeast(0L)
        if (f.delete()) removedParts++
      }
    }

    persistLocked()
    PartialCleanupResult(removedPartsCount = removedParts, freedBytes = freed, prunedRecordsCount = prunedRecords)
  }

  fun toTransfersJson(): String {
    val list = listTransfers()
    val arr = JSONArray()
    for (rec in list) {
      arr.put(recordToJson(rec))
    }
    return JSONObject()
      .put("ok", true)
      .put("chunkSizeBytes", DEFAULT_CHUNK_SIZE_BYTES)
      .put("count", list.size)
      .put("transfers", arr)
      .toString()
  }

  fun recordToJson(rec: ResumableTransferRecord): JSONObject {
    return JSONObject()
      .put("id", rec.id)
      .put("direction", rec.direction.name)
      .put("fileName", rec.fileName)
      .put("driveId", rec.driveId)
      .put("targetRelDir", rec.targetRelDir)
      .put("finalRelPath", rec.finalRelPath)
      .put("totalBytes", rec.totalBytes)
      .put("bytesTransferred", rec.bytesTransferred)
      .put("progressPercent", rec.progressPercent)
      .put("speedBytesPerSec", rec.speedBytesPerSec)
      .put("expectedSha256", rec.expectedSha256)
      .put("actualSha256", rec.actualSha256)
      .put("sourceFingerprint", rec.sourceFingerprint)
      .put("status", rec.status.name)
      .put("failureReason", rec.failureReason)
      .put("clientLabel", rec.clientLabel)
      .put("createdAtMs", rec.createdAtMs)
      .put("updatedAtMs", rec.updatedAtMs)
  }

  private fun putAndPersistLocked(rec: ResumableTransferRecord) {
    records[rec.id] = rec
    if (records.size > MAX_RECORDS) {
      val toDrop =
        records.values
          .filter { it.isTerminal }
          .sortedBy { it.updatedAtMs }
          .take(records.size - MAX_RECORDS)
      for (drop in toDrop) {
        records.remove(drop.id)
      }
    }
    persistLocked()
  }

  private fun loadFromDiskLocked() {
    records.clear()
    if (!queueFile.isFile) {
      _transfersState.value = emptyList()
      return
    }
    runCatching {
      val arr = JSONArray(queueFile.readText(StandardCharsets.UTF_8))
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val id = obj.optString("id").trim()
        if (id.isEmpty()) continue
        val dir = runCatching { TransferDirection.valueOf(obj.optString("direction", "UPLOAD")) }.getOrDefault(TransferDirection.UPLOAD)
        val rawStatus = runCatching { TransferStatus.valueOf(obj.optString("status", "PAUSED")) }.getOrDefault(TransferStatus.PAUSED)
        // If process died while RUNNING, transition safely to PAUSED so user/client can resume cleanly.
        val recoveredStatus = if (rawStatus == TransferStatus.RUNNING) TransferStatus.PAUSED else rawStatus
        records[id] =
          ResumableTransferRecord(
            id = id,
            direction = dir,
            fileName = obj.optString("fileName", "transfer"),
            driveId = obj.optString("driveId", StorageVolumeRegistry.INTERNAL_ID),
            targetRelDir = obj.optString("targetRelDir", "/"),
            finalRelPath = obj.optString("finalRelPath", "/"),
            partialFilePath = obj.optString("partialFilePath", ""),
            totalBytes = obj.optLong("totalBytes", 0L).coerceAtLeast(0L),
            bytesTransferred = obj.optLong("bytesTransferred", 0L).coerceAtLeast(0L),
            expectedSha256 = obj.optString("expectedSha256", ""),
            actualSha256 = obj.optString("actualSha256", ""),
            sourceFingerprint = obj.optString("sourceFingerprint", ""),
            status = recoveredStatus,
            speedBytesPerSec = obj.optLong("speedBytesPerSec", 0L).coerceAtLeast(0L),
            failureReason = obj.optString("failureReason", ""),
            clientLabel = obj.optString("clientLabel", "LAN Client"),
            createdAtMs = obj.optLong("createdAtMs", 0L),
            updatedAtMs = obj.optLong("updatedAtMs", 0L),
          )
      }
    }
    _transfersState.value = records.values.sortedByDescending { it.updatedAtMs }
  }

  private fun persistLocked() {
    val snapshot = records.values.sortedByDescending { it.updatedAtMs }
    _transfersState.value = snapshot
    runCatching {
      val arr = JSONArray()
      for (rec in snapshot) {
        arr.put(
          recordToJson(rec)
            .put("partialFilePath", rec.partialFilePath),
        )
      }
      val temp = File(stateDir, "$QUEUE_FILE_NAME.tmp")
      FileOutputStream(temp).use { fos ->
        fos.write(arr.toString(2).toByteArray(StandardCharsets.UTF_8))
        fos.fd.sync()
      }
      if (queueFile.exists()) queueFile.delete()
      if (!temp.renameTo(queueFile)) {
        queueFile.writeText(arr.toString(2), StandardCharsets.UTF_8)
        temp.delete()
      }
    }
  }

  private fun deduplicateDestFile(dir: File, cleanName: String): File {
    val initial = File(dir, cleanName)
    if (!initial.exists()) return initial
    val dot = cleanName.lastIndexOf('.')
    val stem = if (dot > 0) cleanName.substring(0, dot) else cleanName
    val ext = if (dot > 0) cleanName.substring(dot) else ""
    var idx = 1
    while (idx < 10_000) {
      val cand = File(dir, "$stem ($idx)$ext")
      if (!cand.exists()) return cand
      idx++
    }
    return File(dir, "${stem}_${System.currentTimeMillis()}$ext")
  }

  private fun movePartToFinal(partFile: File, finalDest: File): Boolean {
    if (runCatching { partFile.renameTo(finalDest) }.getOrDefault(false)) {
      return true
    }
    val expectedLen = partFile.length()
    var copied = 0L
    val buf = ByteArray(STREAM_BUFFER_BYTES)
    return try {
      FileInputStream(partFile).use { input ->
        FileOutputStream(finalDest).use { output ->
          while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            output.write(buf, 0, n)
            copied += n
          }
          output.fd.sync()
        }
      }
      if (copied == expectedLen && finalDest.length() == expectedLen) {
        partFile.delete()
        true
      } else {
        finalDest.delete()
        false
      }
    } catch (_: IOException) {
      runCatching { finalDest.delete() }
      false
    }
  }

  companion object {
    private const val DIR_NAME = "resumable_transfers"
    private const val PARTS_SUBDIR = "parts"
    private const val QUEUE_FILE_NAME = "queue.json"
    private const val STREAM_BUFFER_BYTES = 64 * 1024
    private const val MAX_RECORDS = 60
    const val DEFAULT_CHUNK_SIZE_BYTES = 512 * 1024
    const val DEFAULT_PARTIAL_RETENTION_MS = 48L * 60L * 60L * 1000L

    @Volatile private var sharedInstance: ResumableTransferManager? = null

    fun getInstance(context: Context): ResumableTransferManager {
      val existing = sharedInstance
      if (existing != null) return existing
      return synchronized(ResumableTransferManager::class.java) {
        sharedInstance ?: ResumableTransferManager(
          File(context.applicationContext.filesDir, DIR_NAME),
        ).also { sharedInstance = it }
      }
    }

    fun computeFileSha256(file: File): String? {
      if (!file.isFile) return null
      return runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(STREAM_BUFFER_BYTES)
        FileInputStream(file).use { fis ->
          while (true) {
            val n = fis.read(buf)
            if (n <= 0) break
            digest.update(buf, 0, n)
          }
        }
        val bytes = digest.digest()
        val hex = CharArray(bytes.size * 2)
        val chars = "0123456789abcdef"
        for (i in bytes.indices) {
          val v = bytes[i].toInt() and 0xFF
          hex[i * 2] = chars[v ushr 4]
          hex[i * 2 + 1] = chars[v and 0x0F]
        }
        String(hex)
      }.getOrNull()
    }
  }
}
