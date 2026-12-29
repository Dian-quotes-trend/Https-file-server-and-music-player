package com.example.lanfilebox

import android.content.Context
import android.os.Environment
import com.example.ServerPreferences
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class TrashedItem(
  val id: String,
  val driveId: String,
  val driveLabel: String,
  val volumeRootPath: String,
  val originalRelPath: String,
  val originalCanonicalPath: String,
  val trashRelName: String,
  val name: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val trashedAtMs: Long,
  val expiresAtMs: Long,
)

sealed interface RecycleBinSupport {
  data object Supported : RecycleBinSupport
  data class Unsupported(val reason: String) : RecycleBinSupport
}

data class RecycleBinUsage(
  val itemCount: Int,
  val totalBytes: Long,
  val perDriveBytes: Map<String, Long>,
)

sealed interface RecycleBinOpResult {
  data class Moved(val item: TrashedItem) : RecycleBinOpResult
  data class Restored(val item: TrashedItem, val restoredFile: File, val renamedOnConflict: Boolean) : RecycleBinOpResult
  data class Deleted(val item: TrashedItem) : RecycleBinOpResult
  data class Failure(val httpCode: Int, val reason: String) : RecycleBinOpResult
}

data class RecycleBinBatchResult(
  val ok: Boolean,
  val httpCode: Int,
  val succeededCount: Int,
  val failedCount: Int,
  val lastError: String,
)

data class RecycleBinEmptyResult(
  val removedCount: Int,
  val failedCount: Int,
  val freedBytes: Long,
  val errors: List<String>,
)

/**
 * Volume-local recoverable Recycle Bin manager.
 *
 * Stores trashed items in `<volumeRoot>/.lanfilebox_trash/` with JSON metadata so deletes on
 * supported writable direct-filesystem volumes can be restored or permanently purged.
 *
 * Safety invariants:
 * - Never silently permanently deletes an item if moving to trash fails.
 * - Revalidates canonical paths and volume identity before restore or permanent delete.
 * - Explicitly reports unsupported volumes (e.g. Android SAF external trees or detached/read-only).
 * - Blocks WhatsApp credentials, TLS private keys, app-private runtime dirs, and trash root itself.
 */
object RecycleBinManager {
  const val TRASH_DIR_NAME = ".lanfilebox_trash"
  private const val ITEMS_SUBDIR = "items"
  private const val INDEX_FILE_NAME = "index.json"
  private const val STREAM_BUFFER_BYTES = 32 * 1024
  private const val MS_PER_DAY = 24L * 60L * 60L * 1000L

  private val LOCK = Any()

  private val PROTECTED_DIR_NAMES =
    setOf(
      TRASH_DIR_NAME.lowercase(Locale.US),
      "wa-toolkit",
      "wa_auth",
      "wa_store",
      "wa_config",
      "wa_runtime",
      "backup_snapshots",
      "resumable_transfers",
      "shared_prefs",
      "databases",
      "no_backup",
      "code_cache",
      "lan_filebox_tls",
      ".android_secure",
    )

  private val PROTECTED_FILE_NAMES =
    setOf(
      "creds.json",
      "keystore.bks",
      "server_cert.pem",
      "server_key.pem",
      "trusted_devices.json",
      "privacy_audit_log.json",
    )

  private val PROTECTED_KEY_EXTENSIONS = setOf("p12", "pfx", "pem", "key", "bks", "jks")

  fun canUseRecycleBin(volume: StorageVolumeInfo?): RecycleBinSupport {
    if (volume == null) {
      return RecycleBinSupport.Unsupported("Storage drive is unavailable.")
    }
    if (volume.mountState == "detached" || volume.mountState == "attached") {
      return RecycleBinSupport.Unsupported("Drive '${volume.label}' is detached or not yet mounted.")
    }
    if (!volume.readable) {
      return RecycleBinSupport.Unsupported("Drive '${volume.label}' requires folder permission first.")
    }
    if (volume.accessSource == "saf" || !volume.treeUri.isNullOrBlank() && volume.accessSource != "file") {
      return RecycleBinSupport.Unsupported(
        "Android SAF external drives do not support atomic Recycle Bin moves; deletes on '${volume.label}' require direct permanent confirmation."
      )
    }
    if (volume.mountState == Environment.MEDIA_MOUNTED_READ_ONLY || !volume.writable) {
      return RecycleBinSupport.Unsupported("Drive '${volume.label}' is mounted read-only.")
    }
    val canonRoot = runCatching { volume.rootDir.canonicalFile }.getOrNull()
    if (canonRoot == null || !canonRoot.exists() || !canonRoot.isDirectory) {
      return RecycleBinSupport.Unsupported("Drive root for '${volume.label}' is unavailable.")
    }
    return RecycleBinSupport.Supported
  }

  /**
   * Returns true if [file] or any parent/descendant matches protected app credentials, TLS private keys,
   * WhatsApp session/runtime dirs, backup archives/snapshots, or the trash directory itself.
   */
  fun isProtectedPath(file: File, appDataDir: File? = null): Boolean {
    val canon = runCatching { file.canonicalFile }.getOrNull() ?: return true
    val lowerName = canon.name.lowercase(Locale.US)
    val ext = canon.extension.lowercase(Locale.US)
    if (lowerName in PROTECTED_DIR_NAMES || lowerName in PROTECTED_FILE_NAMES) return true
    if (ext in PROTECTED_KEY_EXTENSIONS && (lowerName.contains("tls") || lowerName.contains("server") || lowerName.contains("key") || lowerName.contains("cert"))) {
      return true
    }
    var cursor: File? = canon
    var depth = 0
    while (cursor != null && depth < 16) {
      val nameLower = cursor.name.lowercase(Locale.US)
      if (nameLower in PROTECTED_DIR_NAMES) return true
      if (nameLower.startsWith("restore_staging_")) return true
      cursor = cursor.parentFile
      depth++
    }
    if (appDataDir != null) {
      val canonData = runCatching { appDataDir.canonicalFile }.getOrNull()
      if (canonData != null) {
        val protectedSubdirs =
          listOf(
            File(canonData, "shared_prefs"),
            File(canonData, "databases"),
            File(canonData, "no_backup"),
            File(canonData, "files/wa-toolkit"),
            File(canonData, "files/wa_auth"),
            File(canonData, "files/wa_store"),
            File(canonData, "files/wa_config"),
            File(canonData, "files/backup_snapshots"),
          )
        for (sub in protectedSubdirs) {
          val subCanon = runCatching { sub.canonicalFile }.getOrNull() ?: continue
          if (canon.path == subCanon.path || canon.path.startsWith(subCanon.path + File.separator)) {
            return true
          }
        }
      }
    }
    return false
  }

  fun moveToTrash(
    volume: StorageVolumeInfo,
    relPath: String,
    retentionDays: Int = ServerPreferences.DEFAULT_RECYCLE_BIN_RETENTION_DAYS,
    nowMs: Long = System.currentTimeMillis(),
    appDataDir: File? = null,
  ): RecycleBinOpResult = synchronized(LOCK) {
    val support = canUseRecycleBin(volume)
    if (support is RecycleBinSupport.Unsupported) {
      return RecycleBinOpResult.Failure(409, support.reason)
    }

    val rootCanon = runCatching { volume.rootDir.canonicalFile }.getOrNull()
      ?: return RecycleBinOpResult.Failure(500, "Drive root is inaccessible.")
    val target = StorageVolumeRegistry.resolveSafeTarget(volume, relPath)
      ?: return RecycleBinOpResult.Failure(403, "Path outside allowed storage root.")
    if (target.canonicalFile == rootCanon) {
      return RecycleBinOpResult.Failure(400, "Cannot move drive root folder to Recycle Bin.")
    }
    if (!target.exists()) {
      return RecycleBinOpResult.Failure(404, "File or folder not found.")
    }
    if (isProtectedPath(target, appDataDir)) {
      return RecycleBinOpResult.Failure(403, "Protected security, backup, or WhatsApp data cannot be trashed.")
    }

    val trashDirs = ensureTrashLayout(rootCanon)
      ?: return RecycleBinOpResult.Failure(403, "Cannot initialize Recycle Bin folder on '${volume.label}'.")

    val id = UUID.randomUUID().toString().replace("-", "").take(16)
    val safeName = sanitizeTrashComponent(target.name)
    val trashRelName = "${id}_$safeName"
    val trashDest = File(trashDirs.itemsDir, trashRelName)
    val canonDest = runCatching { trashDest.canonicalFile }.getOrNull()
    val canonItems = runCatching { trashDirs.itemsDir.canonicalFile }.getOrNull()
    if (canonDest == null || canonItems == null || !canonDest.path.startsWith(canonItems.path + File.separator)) {
      return RecycleBinOpResult.Failure(403, "Unsafe Recycle Bin destination path.")
    }

    val originalSize = calculatePathBytes(target)
    val isDir = target.isDirectory
    val origRelPath = StorageOperations.toRelativeWebPath(rootCanon, target)
    val origCanonPath = target.canonicalFile.path

    val moved = moveFileOrDirSafely(source = target, dest = trashDest)
    if (!moved.first) {
      return RecycleBinOpResult.Failure(500, moved.second)
    }

    val days = retentionDays.coerceIn(1, 365)
    val item = TrashedItem(
      id = id,
      driveId = volume.id,
      driveLabel = volume.label,
      volumeRootPath = rootCanon.path,
      originalRelPath = origRelPath,
      originalCanonicalPath = origCanonPath,
      trashRelName = trashRelName,
      name = target.name,
      isDirectory = isDir,
      sizeBytes = originalSize,
      trashedAtMs = nowMs,
      expiresAtMs = nowMs + days * MS_PER_DAY,
    )

    val existing = readIndexLocked(trashDirs.indexFile).filterNot { it.id == item.id }.toMutableList()
    existing.add(0, item)
    if (!writeIndexLocked(trashDirs.indexFile, existing)) {
      // Roll back the move so metadata and disk stay consistent
      moveFileOrDirSafely(source = trashDest, dest = target)
      return RecycleBinOpResult.Failure(500, "Could not update Recycle Bin index; original file preserved.")
    }

    return RecycleBinOpResult.Moved(item)
  }

  fun batchMoveToTrash(
    volume: StorageVolumeInfo,
    paths: List<String>,
    retentionDays: Int = ServerPreferences.DEFAULT_RECYCLE_BIN_RETENTION_DAYS,
    nowMs: Long = System.currentTimeMillis(),
    appDataDir: File? = null,
  ): RecycleBinBatchResult {
    val cleanPaths = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (cleanPaths.isEmpty()) {
      return RecycleBinBatchResult(ok = false, httpCode = 400, succeededCount = 0, failedCount = 0, lastError = "No items selected.")
    }
    var okCount = 0
    var failCount = 0
    var lastErr = ""
    var lastCode = 400
    for (rel in cleanPaths) {
      when (val res = moveToTrash(volume, rel, retentionDays, nowMs, appDataDir)) {
        is RecycleBinOpResult.Moved -> okCount++
        is RecycleBinOpResult.Failure -> {
          failCount++
          lastErr = res.reason
          lastCode = res.httpCode
        }
        else -> failCount++
      }
    }
    return RecycleBinBatchResult(
      ok = okCount > 0,
      httpCode = if (okCount > 0) 200 else lastCode,
      succeededCount = okCount,
      failedCount = failCount,
      lastError = lastErr,
    )
  }

  fun listTrashItems(volumes: List<StorageVolumeInfo>): List<TrashedItem> = synchronized(LOCK) {
    val out = ArrayList<TrashedItem>()
    val seenIds = HashSet<String>()
    for (vol in volumes) {
      if (vol.accessSource != "file" && !vol.treeUri.isNullOrBlank()) continue
      if (vol.mountState == "detached" || !vol.readable) continue
      val rootCanon = runCatching { vol.rootDir.canonicalFile }.getOrNull() ?: continue
      val trashDir = File(rootCanon, TRASH_DIR_NAME)
      val indexFile = File(trashDir, INDEX_FILE_NAME)
      if (!indexFile.isFile) continue
      val itemsDir = File(trashDir, ITEMS_SUBDIR)
      val loaded = readIndexLocked(indexFile)
      for (item in loaded) {
        if (!seenIds.add(item.id)) continue
        val payload = resolveConfinedTrashPayload(itemsDir, item.trashRelName)
        if (payload != null && payload.exists()) {
          out.add(item.copy(driveId = vol.id, driveLabel = vol.label, volumeRootPath = rootCanon.path))
        }
      }
    }
    out.sortByDescending { it.trashedAtMs }
    out
  }

  fun calculateUsage(volumes: List<StorageVolumeInfo>): RecycleBinUsage {
    val items = listTrashItems(volumes)
    val perDrive = LinkedHashMap<String, Long>()
    var total = 0L
    for (item in items) {
      total += item.sizeBytes.coerceAtLeast(0L)
      perDrive[item.driveId] = (perDrive[item.driveId] ?: 0L) + item.sizeBytes.coerceAtLeast(0L)
    }
    return RecycleBinUsage(
      itemCount = items.size,
      totalBytes = total,
      perDriveBytes = perDrive,
    )
  }

  fun restoreItem(
    itemId: String,
    volumes: List<StorageVolumeInfo>,
    renameOnConflict: Boolean = true,
  ): RecycleBinOpResult = synchronized(LOCK) {
    val located = findItemOnMountedVolumesLocked(itemId, volumes)
      ?: return RecycleBinOpResult.Failure(404, "Item not found in Recycle Bin or its storage drive is unavailable.")
    val (volume, rootCanon, item, dirs) = located

    val support = canUseRecycleBin(volume)
    if (support is RecycleBinSupport.Unsupported) {
      return RecycleBinOpResult.Failure(409, support.reason)
    }
    if (rootCanon.path != item.volumeRootPath && !volume.id.equals(item.driveId, ignoreCase = true)) {
      return RecycleBinOpResult.Failure(409, "Original storage volume does not match this trash item.")
    }

    val payload = resolveConfinedTrashPayload(dirs.itemsDir, item.trashRelName)
      ?: return RecycleBinOpResult.Failure(403, "Invalid trash item reference.")
    if (!payload.exists()) {
      return RecycleBinOpResult.Failure(404, "Trashed data payload no longer exists.")
    }

    val resolvedTarget = StorageVolumeRegistry.resolveSafeTarget(volume, item.originalRelPath)
      ?: return RecycleBinOpResult.Failure(403, "Original restore path is outside allowed volume root.")
    if (isProtectedPath(resolvedTarget)) {
      return RecycleBinOpResult.Failure(403, "Refusing to restore into protected system/security path.")
    }

    val parentDir = resolvedTarget.parentFile ?: rootCanon
    if (!parentDir.exists() && !parentDir.mkdirs()) {
      return RecycleBinOpResult.Failure(403, "Cannot recreate original parent folder for restore.")
    }
    val parentCanon = runCatching { parentDir.canonicalFile }.getOrNull()
      ?: return RecycleBinOpResult.Failure(403, "Invalid restore parent directory.")
    if (parentCanon.path != rootCanon.path && !parentCanon.path.startsWith(rootCanon.path + File.separator)) {
      return RecycleBinOpResult.Failure(403, "Restore target escapes storage volume.")
    }

    var finalDest = File(parentCanon, resolvedTarget.name)
    var conflictRenamed = false
    if (finalDest.exists()) {
      if (!renameOnConflict) {
        return RecycleBinOpResult.Failure(409, "'${resolvedTarget.name}' already exists at original location.")
      }
      finalDest = deduplicateRestoreDest(parentCanon, resolvedTarget.name, item.isDirectory)
      conflictRenamed = true
    }

    val moved = moveFileOrDirSafely(source = payload, dest = finalDest)
    if (!moved.first) {
      return RecycleBinOpResult.Failure(500, moved.second)
    }

    val remaining = readIndexLocked(dirs.indexFile).filterNot { it.id == item.id }
    writeIndexLocked(dirs.indexFile, remaining)
    return RecycleBinOpResult.Restored(item = item, restoredFile = finalDest, renamedOnConflict = conflictRenamed)
  }

  fun permanentlyDeleteItem(
    itemId: String,
    volumes: List<StorageVolumeInfo>,
  ): RecycleBinOpResult = synchronized(LOCK) {
    val located = findItemOnMountedVolumesLocked(itemId, volumes)
      ?: return RecycleBinOpResult.Failure(404, "Trash item not found or volume unavailable.")
    val (volume, _, item, dirs) = located
    val support = canUseRecycleBin(volume)
    if (support is RecycleBinSupport.Unsupported) {
      return RecycleBinOpResult.Failure(409, support.reason)
    }

    val payload = resolveConfinedTrashPayload(dirs.itemsDir, item.trashRelName)
      ?: return RecycleBinOpResult.Failure(403, "Invalid trash item path.")

    val deletedOk = if (!payload.exists()) true else if (payload.isDirectory) payload.deleteRecursively() else payload.delete()
    if (!deletedOk || payload.exists()) {
      return RecycleBinOpResult.Failure(500, "Could not permanently remove '${item.name}'.")
    }

    val remaining = readIndexLocked(dirs.indexFile).filterNot { it.id == item.id }
    writeIndexLocked(dirs.indexFile, remaining)
    return RecycleBinOpResult.Deleted(item)
  }

  fun emptyBin(volumes: List<StorageVolumeInfo>): RecycleBinEmptyResult = synchronized(LOCK) {
    val items = listTrashItems(volumes)
    var removed = 0
    var failed = 0
    var freed = 0L
    val errors = ArrayList<String>()
    for (item in items) {
      when (val res = permanentlyDeleteItem(item.id, volumes)) {
        is RecycleBinOpResult.Deleted -> {
          removed++
          freed += item.sizeBytes.coerceAtLeast(0L)
        }
        is RecycleBinOpResult.Failure -> {
          failed++
          errors.add("${item.name}: ${res.reason}")
        }
        else -> failed++
      }
    }
    RecycleBinEmptyResult(removedCount = removed, failedCount = failed, freedBytes = freed, errors = errors)
  }

  fun purgeExpired(
    volumes: List<StorageVolumeInfo>,
    nowMs: Long = System.currentTimeMillis(),
  ): RecycleBinEmptyResult = synchronized(LOCK) {
    val items = listTrashItems(volumes)
    var removed = 0
    var failed = 0
    var freed = 0L
    val errors = ArrayList<String>()
    for (item in items) {
      if (item.expiresAtMs in 1L..nowMs) {
        when (val res = permanentlyDeleteItem(item.id, volumes)) {
          is RecycleBinOpResult.Deleted -> {
            removed++
            freed += item.sizeBytes.coerceAtLeast(0L)
          }
          is RecycleBinOpResult.Failure -> {
            failed++
            errors.add("${item.name}: ${res.reason}")
          }
          else -> failed++
        }
      }
    }
    RecycleBinEmptyResult(removedCount = removed, failedCount = failed, freedBytes = freed, errors = errors)
  }

  fun toTrashListJson(
    volumes: List<StorageVolumeInfo>,
    activeDriveId: String = StorageVolumeRegistry.INTERNAL_ID,
    enabled: Boolean = true,
    retentionDays: Int = ServerPreferences.DEFAULT_RECYCLE_BIN_RETENTION_DAYS,
    nowMs: Long = System.currentTimeMillis(),
  ): String {
    val activeVol = volumes.firstOrNull { it.id.equals(activeDriveId, ignoreCase = true) } ?: volumes.firstOrNull()
    val support = canUseRecycleBin(activeVol)
    val items = listTrashItems(volumes)
    val usage = calculateUsage(volumes)
    val arr = JSONArray()
    for (item in items) {
      val remainingDays = (((item.expiresAtMs - nowMs).coerceAtLeast(0L) + MS_PER_DAY - 1L) / MS_PER_DAY).toInt()
      arr.put(
        JSONObject()
          .put("id", item.id)
          .put("driveId", item.driveId)
          .put("driveLabel", item.driveLabel)
          .put("originalRelPath", item.originalRelPath)
          .put("name", item.name)
          .put("isDirectory", item.isDirectory)
          .put("sizeBytes", item.sizeBytes)
          .put("trashedAtMs", item.trashedAtMs)
          .put("expiresAtMs", item.expiresAtMs)
          .put("remainingDays", remainingDays),
      )
    }
    return JSONObject()
      .put("ok", true)
      .put("enabled", enabled)
      .put("retentionDays", retentionDays)
      .put("activeDriveSupported", support is RecycleBinSupport.Supported)
      .put("activeDriveReason", (support as? RecycleBinSupport.Unsupported)?.reason ?: "")
      .put("itemCount", usage.itemCount)
      .put("totalBytes", usage.totalBytes)
      .put("items", arr)
      .toString()
  }

  private data class TrashDirs(val rootDir: File, val itemsDir: File, val indexFile: File)
  private data class LocatedTrashItem(
    val volume: StorageVolumeInfo,
    val rootCanon: File,
    val item: TrashedItem,
    val dirs: TrashDirs,
  )

  private fun findItemOnMountedVolumesLocked(
    itemId: String,
    volumes: List<StorageVolumeInfo>,
  ): LocatedTrashItem? {
    for (vol in volumes) {
      if (vol.mountState == "detached" || !vol.readable) continue
      val rootCanon = runCatching { vol.rootDir.canonicalFile }.getOrNull() ?: continue
      val trashDir = File(rootCanon, TRASH_DIR_NAME)
      val itemsDir = File(trashDir, ITEMS_SUBDIR)
      val indexFile = File(trashDir, INDEX_FILE_NAME)
      if (!indexFile.isFile) continue
      val match = readIndexLocked(indexFile).firstOrNull { it.id == itemId }
      if (match != null) {
        return LocatedTrashItem(vol, rootCanon, match, TrashDirs(trashDir, itemsDir, indexFile))
      }
    }
    return null
  }

  private fun ensureTrashLayout(rootCanon: File): TrashDirs? {
    val trashRoot = File(rootCanon, TRASH_DIR_NAME)
    val itemsDir = File(trashRoot, ITEMS_SUBDIR)
    val indexFile = File(trashRoot, INDEX_FILE_NAME)
    if (!itemsDir.exists() && !itemsDir.mkdirs()) return null
    val noMedia = File(trashRoot, ".nomedia")
    if (!noMedia.exists()) {
      runCatching { noMedia.createNewFile() }
    }
    return TrashDirs(trashRoot, itemsDir, indexFile)
  }

  private fun resolveConfinedTrashPayload(itemsDir: File, trashRelName: String): File? {
    if (trashRelName.isBlank() || trashRelName.contains('/') || trashRelName.contains('\\') || trashRelName == "." || trashRelName == "..") {
      return null
    }
    val canonItems = runCatching { itemsDir.canonicalFile }.getOrNull() ?: return null
    val candidate = File(canonItems, trashRelName)
    val canonPayload = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
    return if (canonPayload.path.startsWith(canonItems.path + File.separator)) canonPayload else null
  }

  private fun moveFileOrDirSafely(source: File, dest: File): Pair<Boolean, String> {
    if (dest.exists()) {
      return false to "Destination '${dest.name}' already exists."
    }
    if (runCatching { source.renameTo(dest) }.getOrDefault(false)) {
      return true to ""
    }
    return try {
      if (source.isDirectory) {
        copyDirVerified(source, dest)
        if (!source.deleteRecursively() && source.exists()) {
          // Do NOT leave duplicate partial or lose track: clean up copy and report failure cleanly.
          runCatching { dest.deleteRecursively() }
          return false to "Moved copy succeeded, but original folder could not be removed; original preserved."
        }
      } else {
        copyFileVerified(source, dest)
        if (!source.delete() && source.exists()) {
          runCatching { dest.delete() }
          return false to "Moved copy succeeded, but original file could not be removed; original preserved."
        }
      }
      true to ""
    } catch (e: Exception) {
      runCatching {
        if (dest.exists()) {
          if (dest.isDirectory) dest.deleteRecursively() else dest.delete()
        }
      }
      false to (e.message?.takeIf { it.isNotBlank() } ?: "Could not safely move '${source.name}'. Original preserved.")
    }
  }

  private fun copyDirVerified(srcDir: File, dstDir: File) {
    if (!dstDir.exists() && !dstDir.mkdirs()) {
      throw IOException("Cannot create folder '${dstDir.name}' in trash.")
    }
    val children = srcDir.listFiles() ?: throw IOException("Cannot read folder '${srcDir.name}'.")
    for (child in children) {
      val dstChild = File(dstDir, child.name)
      if (child.isDirectory) {
        copyDirVerified(child, dstChild)
      } else {
        copyFileVerified(child, dstChild)
      }
    }
  }

  private fun copyFileVerified(srcFile: File, dstFile: File) {
    val expectedLen = srcFile.length().coerceAtLeast(0L)
    var copied = 0L
    val buf = ByteArray(STREAM_BUFFER_BYTES)
    try {
      srcFile.inputStream().use { input ->
        FileOutputStream(dstFile).use { output ->
          while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            output.write(buf, 0, read)
            copied += read.toLong()
          }
          output.fd.sync()
        }
      }
    } catch (e: IOException) {
      runCatching { dstFile.delete() }
      throw e
    }
    if (!dstFile.exists() || copied != expectedLen || dstFile.length() != expectedLen) {
      runCatching { dstFile.delete() }
      throw IOException("Verification failed while moving '${srcFile.name}'. Original preserved.")
    }
  }

  private fun deduplicateRestoreDest(parentDir: File, name: String, isDir: Boolean): File {
    val dotIdx = if (isDir) -1 else name.lastIndexOf('.')
    val stem = if (dotIdx > 0) name.substring(0, dotIdx) else name
    val ext = if (dotIdx > 0) name.substring(dotIdx) else ""
    var idx = 1
    while (idx < 10_000) {
      val suffix = if (idx == 1) " (restored)" else " (restored $idx)"
      val cand = File(parentDir, "$stem$suffix$ext")
      if (!cand.exists()) return cand
      idx++
    }
    return File(parentDir, "${stem}_${System.currentTimeMillis()}$ext")
  }

  private fun calculatePathBytes(target: File): Long {
    if (!target.exists()) return 0L
    if (target.isFile) return target.length().coerceAtLeast(0L)
    var sum = 0L
    val stack = ArrayDeque<File>()
    stack.add(target)
    var count = 0
    while (stack.isNotEmpty() && count < 20_000) {
      val cur = stack.removeFirst()
      val kids = cur.listFiles() ?: continue
      for (k in kids) {
        count++
        if (k.isDirectory) stack.add(k)
        else if (k.isFile) sum += k.length().coerceAtLeast(0L)
      }
    }
    return sum
  }

  private fun sanitizeTrashComponent(name: String): String {
    val clean = name.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.')
    return clean.take(64).ifBlank { "item" }
  }

  private fun readIndexLocked(indexFile: File): List<TrashedItem> {
    if (!indexFile.isFile) return emptyList()
    return runCatching {
      val raw = indexFile.readText(StandardCharsets.UTF_8)
      val arr = JSONArray(raw)
      val list = ArrayList<TrashedItem>(arr.length())
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val id = obj.optString("id").trim()
        val relName = obj.optString("trashRelName").trim()
        val origRel = obj.optString("originalRelPath").trim()
        if (id.isEmpty() || relName.isEmpty() || origRel.isEmpty()) continue
        list.add(
          TrashedItem(
            id = id,
            driveId = obj.optString("driveId", StorageVolumeRegistry.INTERNAL_ID),
            driveLabel = obj.optString("driveLabel", "Storage"),
            volumeRootPath = obj.optString("volumeRootPath", ""),
            originalRelPath = origRel,
            originalCanonicalPath = obj.optString("originalCanonicalPath", ""),
            trashRelName = relName,
            name = obj.optString("name", relName),
            isDirectory = obj.optBoolean("isDirectory", false),
            sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
            trashedAtMs = obj.optLong("trashedAtMs", 0L),
            expiresAtMs = obj.optLong("expiresAtMs", 0L),
          )
        )
      }
      list
    }.getOrDefault(emptyList())
  }

  private fun writeIndexLocked(indexFile: File, items: List<TrashedItem>): Boolean {
    return runCatching {
      val arr = JSONArray()
      for (item in items) {
        arr.put(
          JSONObject()
            .put("id", item.id)
            .put("driveId", item.driveId)
            .put("driveLabel", item.driveLabel)
            .put("volumeRootPath", item.volumeRootPath)
            .put("originalRelPath", item.originalRelPath)
            .put("originalCanonicalPath", item.originalCanonicalPath)
            .put("trashRelName", item.trashRelName)
            .put("name", item.name)
            .put("isDirectory", item.isDirectory)
            .put("sizeBytes", item.sizeBytes)
            .put("trashedAtMs", item.trashedAtMs)
            .put("expiresAtMs", item.expiresAtMs),
        )
      }
      val temp = File(indexFile.parentFile, "${INDEX_FILE_NAME}.tmp")
      FileOutputStream(temp).use { fos ->
        fos.write(arr.toString(2).toByteArray(StandardCharsets.UTF_8))
        fos.fd.sync()
      }
      if (indexFile.exists() && !indexFile.delete()) {
        // Fallback overwrite if rename over existing fails
        indexFile.writeText(arr.toString(2), StandardCharsets.UTF_8)
        temp.delete()
      } else if (!temp.renameTo(indexFile)) {
        indexFile.writeText(arr.toString(2), StandardCharsets.UTF_8)
        temp.delete()
      }
      true
    }.getOrDefault(false)
  }
}
