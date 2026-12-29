package com.example.lanfilebox

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

enum class CleanupStorageBackend {
  FILE,
  SAF,
}

data class CleanupDriveSummary(
  val driveId: String,
  val label: String,
  val type: StorageVolumeType,
  val readable: Boolean,
  val writable: Boolean,
  val backend: CleanupStorageBackend,
  val filesScanned: Int,
  val foldersScanned: Int,
  val skipReason: String = "",
)

data class DuplicateFileItem(
  val key: String,
  val driveId: String,
  val driveLabel: String,
  val driveType: StorageVolumeType,
  val name: String,
  val relPath: String,
  val absolutePath: String,
  val sizeBytes: Long,
  val lastModifiedMs: Long,
  val writable: Boolean,
  val backend: CleanupStorageBackend,
  val safTreeUri: String? = null,
  val safDocUri: String? = null,
  val isSuggestedKeep: Boolean = false,
)

data class DuplicateFileGroup(
  val groupId: String,
  val sha256: String,
  val sizeBytes: Long,
  val items: List<DuplicateFileItem>,
) {
  val totalGroupBytes: Long
    get() = sizeBytes * items.size

  val maxReclaimableBytes: Long
    get() = sizeBytes * (items.size - 1).coerceAtLeast(0)
}

data class EmptyFolderItem(
  val key: String,
  val driveId: String,
  val driveLabel: String,
  val driveType: StorageVolumeType,
  val name: String,
  val relPath: String,
  val absolutePath: String,
  val depth: Int,
  val containsEmptySubfolders: Boolean,
  val writable: Boolean,
  val backend: CleanupStorageBackend,
  val safTreeUri: String? = null,
  val safDocUri: String? = null,
)

data class StorageCleanupScanProgress(
  val currentDriveLabel: String,
  val phaseLabel: String,
  val filesScanned: Int,
  val foldersScanned: Int,
  val hashCandidatesDone: Int,
  val hashCandidatesTotal: Int,
)

data class StorageCleanupScanResult(
  val drives: List<CleanupDriveSummary>,
  val duplicateGroups: List<DuplicateFileGroup>,
  val emptyFolders: List<EmptyFolderItem>,
  val totalFilesScanned: Int,
  val totalFoldersScanned: Int,
  val truncated: Boolean,
  val scannedAtMs: Long,
) {
  val totalReclaimableDuplicateBytes: Long
    get() = duplicateGroups.sumOf { it.maxReclaimableBytes }

  val totalExtraDuplicateCount: Int
    get() = duplicateGroups.sumOf { (it.items.size - 1).coerceAtLeast(0) }
}

data class StorageCleanupExecutionResult(
  val deletedFilesCount: Int,
  val deletedFoldersCount: Int,
  val reclaimedBytes: Long,
  val failedCount: Int,
  val failures: List<String>,
)

object StorageCleanupAnalyzer {

  private const val MAX_DEPTH = 14
  private const val MAX_FILES_PER_DRIVE = 25_000
  private const val PARTIAL_HASH_BYTES = 4096
  private const val HASH_BUFFER_BYTES = 64 * 1024

  private data class ScannedFileCandidate(
    val driveId: String,
    val driveLabel: String,
    val driveType: StorageVolumeType,
    val name: String,
    val relPath: String,
    val file: File?,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val writable: Boolean,
    val backend: CleanupStorageBackend,
    val safTreeUri: String? = null,
    val safDocUri: Uri? = null,
  )

  private val COPY_NAME_REGEX =
    Regex("""(\(\d+\)|[-_\s](copy|duplicate))(\.[^.]+)?$""", RegexOption.IGNORE_CASE)

  suspend fun scanMountedDrives(
    volumes: List<StorageVolumeInfo>,
    context: Context? = null,
    onProgress: ((StorageCleanupScanProgress) -> Unit)? = null,
  ): StorageCleanupScanResult {
    val driveSummaries = ArrayList<CleanupDriveSummary>(volumes.size)
    val allFiles = ArrayList<ScannedFileCandidate>()
    val emptyFolders = ArrayList<EmptyFolderItem>()
    var totalFiles = 0
    var totalFolders = 0
    var anyTruncated = false

    for (vol in volumes) {
      coroutineContext.ensureActive()
      val useSaf = vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()
      val backend = if (useSaf) CleanupStorageBackend.SAF else CleanupStorageBackend.FILE

      if (!vol.readable) {
        driveSummaries.add(
          CleanupDriveSummary(
            driveId = vol.id,
            label = vol.label,
            type = vol.type,
            readable = false,
            writable = false,
            backend = backend,
            filesScanned = 0,
            foldersScanned = 0,
            skipReason = vol.accessHint.ifBlank { "Access permission required" },
          )
        )
        continue
      }

      if (useSaf && context != null) {
        val treeUri = runCatching { Uri.parse(vol.treeUri) }.getOrNull()
        if (treeUri == null) {
          driveSummaries.add(
            CleanupDriveSummary(
              driveId = vol.id,
              label = vol.label,
              type = vol.type,
              readable = false,
              writable = false,
              backend = CleanupStorageBackend.SAF,
              filesScanned = 0,
              foldersScanned = 0,
              skipReason = "Invalid SAF drive URI",
            )
          )
          continue
        }
        val res =
          scanSafDrive(
            context = context,
            vol = vol,
            treeUri = treeUri,
            outFiles = allFiles,
            outEmptyFolders = emptyFolders,
            onStep = { filesHere, foldersHere ->
              onProgress?.invoke(
                StorageCleanupScanProgress(
                  currentDriveLabel = vol.label,
                  phaseLabel = "Scanning ${vol.label}…",
                  filesScanned = totalFiles + filesHere,
                  foldersScanned = totalFolders + foldersHere,
                  hashCandidatesDone = 0,
                  hashCandidatesTotal = 0,
                )
              )
            },
          )
        totalFiles += res.filesScanned
        totalFolders += res.foldersScanned
        if (res.truncated) anyTruncated = true
        driveSummaries.add(
          CleanupDriveSummary(
            driveId = vol.id,
            label = vol.label,
            type = vol.type,
            readable = true,
            writable = vol.writable,
            backend = CleanupStorageBackend.SAF,
            filesScanned = res.filesScanned,
            foldersScanned = res.foldersScanned,
          )
        )
      } else {
        val res =
          scanFileDrive(
            vol = vol,
            outFiles = allFiles,
            outEmptyFolders = emptyFolders,
            onStep = { filesHere, foldersHere ->
              onProgress?.invoke(
                StorageCleanupScanProgress(
                  currentDriveLabel = vol.label,
                  phaseLabel = "Scanning ${vol.label}…",
                  filesScanned = totalFiles + filesHere,
                  foldersScanned = totalFolders + foldersHere,
                  hashCandidatesDone = 0,
                  hashCandidatesTotal = 0,
                )
              )
            },
          )
        totalFiles += res.filesScanned
        totalFolders += res.foldersScanned
        if (res.truncated) anyTruncated = true
        driveSummaries.add(
          CleanupDriveSummary(
            driveId = vol.id,
            label = vol.label,
            type = vol.type,
            readable = true,
            writable = vol.writable,
            backend = CleanupStorageBackend.FILE,
            filesScanned = res.filesScanned,
            foldersScanned = res.foldersScanned,
          )
        )
      }
    }

    // Group non-empty files by exact byte size
    val sizeGroups =
      allFiles
        .asSequence()
        .filter { it.sizeBytes > 0L }
        .groupBy { it.sizeBytes }
        .values
        .filter { it.size >= 2 }
        .toList()

    // Stage 2: quick partial fingerprint filter
    val partialCandidates = ArrayList<List<ScannedFileCandidate>>()
    for (group in sizeGroups) {
      coroutineContext.ensureActive()
      val byPartial =
        group
          .mapNotNull { cand ->
            val partial = computePartialFingerprint(cand, context) ?: return@mapNotNull null
            partial to cand
          }
          .groupBy({ it.first }, { it.second })
          .values
          .filter { it.size >= 2 }
      partialCandidates.addAll(byPartial)
    }

    val totalToHash = partialCandidates.sumOf { it.size }
    var hashedDone = 0
    val duplicateGroups = ArrayList<DuplicateFileGroup>()

    // Stage 3: full SHA-256 verification
    for (bucket in partialCandidates) {
      val bySha = LinkedHashMap<String, MutableList<ScannedFileCandidate>>()
      for (cand in bucket) {
        coroutineContext.ensureActive()
        hashedDone++
        if (hashedDone == 1 || hashedDone % 8 == 0 || hashedDone == totalToHash) {
          onProgress?.invoke(
            StorageCleanupScanProgress(
              currentDriveLabel = cand.driveLabel,
              phaseLabel = "Verifying duplicate checksums…",
              filesScanned = totalFiles,
              foldersScanned = totalFolders,
              hashCandidatesDone = hashedDone,
              hashCandidatesTotal = totalToHash,
            )
          )
        }
        val sha = computeFullSha256(cand, context) ?: continue
        bySha.getOrPut(sha) { ArrayList() }.add(cand)
      }

      for ((sha, matches) in bySha) {
        if (matches.size < 2) continue
        val sorted =
          matches.sortedWith(
            compareBy<ScannedFileCandidate> { COPY_NAME_REGEX.containsMatchIn(it.name) }
              .thenBy { if (it.driveType == StorageVolumeType.INTERNAL) 0 else 1 }
              .thenBy { if (it.lastModifiedMs > 0L) it.lastModifiedMs else Long.MAX_VALUE }
              .thenBy { it.relPath.length }
              .thenBy(String.CASE_INSENSITIVE_ORDER) { it.relPath }
          )
        val items =
          sorted.mapIndexed { idx, c ->
            DuplicateFileItem(
              key = "${c.driveId}:${c.relPath}",
              driveId = c.driveId,
              driveLabel = c.driveLabel,
              driveType = c.driveType,
              name = c.name,
              relPath = c.relPath,
              absolutePath = c.file?.absolutePath ?: c.relPath,
              sizeBytes = c.sizeBytes,
              lastModifiedMs = c.lastModifiedMs,
              writable = c.writable,
              backend = c.backend,
              safTreeUri = c.safTreeUri,
              safDocUri = c.safDocUri?.toString(),
              isSuggestedKeep = idx == 0,
            )
          }
        duplicateGroups.add(
          DuplicateFileGroup(
            groupId = "${sorted.first().sizeBytes}_$sha",
            sha256 = sha,
            sizeBytes = sorted.first().sizeBytes,
            items = items,
          )
        )
      }
    }

    duplicateGroups.sortByDescending { it.maxReclaimableBytes }
    emptyFolders.sortWith(
      compareByDescending<EmptyFolderItem> { it.depth }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.driveLabel }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.relPath }
    )

    return StorageCleanupScanResult(
      drives = driveSummaries,
      duplicateGroups = duplicateGroups,
      emptyFolders = emptyFolders,
      totalFilesScanned = totalFiles,
      totalFoldersScanned = totalFolders,
      truncated = anyTruncated,
      scannedAtMs = System.currentTimeMillis(),
    )
  }

  suspend fun executeCleanup(
    duplicateFilesToDelete: List<DuplicateFileItem>,
    emptyFoldersToDelete: List<EmptyFolderItem>,
    context: Context? = null,
  ): StorageCleanupExecutionResult {
    var deletedFiles = 0
    var deletedFolders = 0
    var reclaimedBytes = 0L
    val failures = ArrayList<String>()

    for (item in duplicateFilesToDelete) {
      coroutineContext.ensureActive()
      if (!item.writable) {
        failures.add("Read-only drive: ${item.driveLabel} (${item.name})")
        continue
      }
      val ok = deleteDuplicateItem(item, context)
      if (ok) {
        deletedFiles++
        reclaimedBytes += item.sizeBytes.coerceAtLeast(0L)
      } else {
        failures.add("Could not delete ${item.name} on ${item.driveLabel}")
      }
    }

    // Delete deepest folders first so nested empty folder trees clean up cleanly
    val orderedFolders =
      emptyFoldersToDelete.sortedWith(
        compareByDescending<EmptyFolderItem> { it.depth }
          .thenByDescending { it.relPath.length }
      )
    for (folder in orderedFolders) {
      coroutineContext.ensureActive()
      if (!folder.writable) {
        failures.add("Read-only drive: ${folder.driveLabel} (${folder.relPath})")
        continue
      }
      val ok = deleteEmptyFolderItem(folder, context)
      if (ok) {
        deletedFolders++
      } else {
        failures.add("Skipped non-empty or locked folder: ${folder.relPath}")
      }
    }

    return StorageCleanupExecutionResult(
      deletedFilesCount = deletedFiles,
      deletedFoldersCount = deletedFolders,
      reclaimedBytes = reclaimedBytes,
      failedCount = failures.size,
      failures = failures,
    )
  }

  private fun deleteDuplicateItem(item: DuplicateFileItem, context: Context?): Boolean {
    return when (item.backend) {
      CleanupStorageBackend.FILE -> {
        val f = File(item.absolutePath)
        if (RecycleBinManager.isProtectedPath(f, context?.applicationInfo?.dataDir?.let { File(it) })) {
          return false
        }
        if (!f.exists()) true
        else if (!f.isFile) false
        else runCatching { f.delete() && !f.exists() }.getOrDefault(false)
      }
      CleanupStorageBackend.SAF -> {
        val ctx = context ?: return false
        val docUri = item.safDocUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (docUri != null) {
          val direct = runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, docUri) }.getOrDefault(false)
          if (direct) return true
        }
        val treeUri = item.safTreeUri?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
        SafDriveManager.deleteTarget(ctx, treeUri, item.relPath).first in 200..299
      }
    }
  }

  private fun deleteEmptyFolderItem(folder: EmptyFolderItem, context: Context?): Boolean {
    return when (folder.backend) {
      CleanupStorageBackend.FILE -> {
        val dir = File(folder.absolutePath)
        if (!dir.exists()) true
        else if (!dir.isDirectory) false
        else deleteDirectoryOnlyIfEmpty(dir)
      }
      CleanupStorageBackend.SAF -> {
        val ctx = context ?: return false
        val treeUri = folder.safTreeUri?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
        val resolved = SafDriveManager.resolveDocument(ctx, treeUri, folder.relPath) ?: return true
        if (!resolved.isDirectory) return false
        val children = SafDriveManager.listChildren(ctx, treeUri, resolved.docId, folder.relPath)
        if (children.isNotEmpty()) return false
        runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, resolved.docUri) }.getOrDefault(false)
      }
    }
  }

  private fun deleteDirectoryOnlyIfEmpty(dir: File): Boolean {
    val children = dir.listFiles() ?: return false
    for (child in children) {
      if (child.isFile) return false
      if (child.isDirectory && !deleteDirectoryOnlyIfEmpty(child)) return false
    }
    return runCatching { dir.delete() && !dir.exists() }.getOrDefault(false)
  }

  private data class DriveScanStats(
    val filesScanned: Int,
    val foldersScanned: Int,
    val truncated: Boolean,
  )

  private suspend fun scanFileDrive(
    vol: StorageVolumeInfo,
    outFiles: MutableList<ScannedFileCandidate>,
    outEmptyFolders: MutableList<EmptyFolderItem>,
    onStep: (Int, Int) -> Unit,
  ): DriveScanStats {
    val startDir = runCatching { vol.rootDir.canonicalFile }.getOrDefault(vol.rootDir)
    if (!startDir.exists() || !startDir.isDirectory) {
      return DriveScanStats(0, 0, false)
    }

    val visited = HashSet<String>()
    var filesCount = 0
    var foldersCount = 0
    var truncated = false
    val startPath = startDir.path

    fun toRel(file: File): String {
      val path = runCatching { file.canonicalPath }.getOrDefault(file.path)
      if (path == startPath) return "/"
      val rel = path.removePrefix(startPath).replace('\\', '/')
      return if (rel.startsWith('/')) rel else "/$rel"
    }

    /** Returns true if this subtree contains at least 1 file. */
    suspend fun walk(dir: File, depth: Int): Boolean {
      coroutineContext.ensureActive()
      val canon = runCatching { dir.canonicalFile }.getOrNull() ?: return true
      if (!visited.add(canon.path)) return true
      if (depth > MAX_DEPTH) {
        truncated = true
        return true
      }

      val children = canon.listFiles()
      if (children == null) {
        // Unreadable protected subfolder: treat as non-empty so we never flag it for deletion
        return true
      }

      var hasAnyFile = false
      var hasSubfolders = false

      for (child in children) {
        val name = child.name
        if (name == "." || name == "..") continue
        if (RecycleBinManager.isProtectedPath(child)) {
          hasAnyFile = true
          continue
        }
        if (child.isDirectory) {
          hasSubfolders = true
          foldersCount++
          if (foldersCount % 25 == 0) {
            onStep(filesCount, foldersCount)
          }
          val subHasFiles = walk(child, depth + 1)
          if (subHasFiles) hasAnyFile = true
        } else if (child.isFile) {
          hasAnyFile = true
          if (filesCount >= MAX_FILES_PER_DRIVE) {
            truncated = true
          } else {
            filesCount++
            if (filesCount % 60 == 0) {
              onStep(filesCount, foldersCount)
            }
            val rel = toRel(child)
            outFiles.add(
              ScannedFileCandidate(
                driveId = vol.id,
                driveLabel = vol.label,
                driveType = vol.type,
                name = name,
                relPath = rel,
                file = child,
                sizeBytes = child.length().coerceAtLeast(0L),
                lastModifiedMs = child.lastModified(),
                writable = vol.writable,
                backend = CleanupStorageBackend.FILE,
              )
            )
          }
        }
      }

      if (depth > 0 && !hasAnyFile) {
        val rel = toRel(canon)
        outEmptyFolders.add(
          EmptyFolderItem(
            key = "${vol.id}:$rel",
            driveId = vol.id,
            driveLabel = vol.label,
            driveType = vol.type,
            name = canon.name,
            relPath = rel,
            absolutePath = canon.absolutePath,
            depth = depth,
            containsEmptySubfolders = hasSubfolders,
            writable = vol.writable,
            backend = CleanupStorageBackend.FILE,
          )
        )
      }
      return hasAnyFile
    }

    walk(startDir, 0)
    onStep(filesCount, foldersCount)
    return DriveScanStats(filesCount, foldersCount, truncated)
  }

  private suspend fun scanSafDrive(
    context: Context,
    vol: StorageVolumeInfo,
    treeUri: Uri,
    outFiles: MutableList<ScannedFileCandidate>,
    outEmptyFolders: MutableList<EmptyFolderItem>,
    onStep: (Int, Int) -> Unit,
  ): DriveScanStats {
    val rootEntry = SafDriveManager.resolveDocument(context, treeUri, "/") ?: return DriveScanStats(0, 0, false)
    var filesCount = 0
    var foldersCount = 0
    var truncated = false
    val treeStr = treeUri.toString()

    suspend fun walk(dir: SafDocEntry, depth: Int): Boolean {
      coroutineContext.ensureActive()
      if (depth > MAX_DEPTH) {
        truncated = true
        return true
      }
      val prefix = if (dir.relPath == "/") "" else dir.relPath
      val children = SafDriveManager.listChildren(context, treeUri, dir.docId, prefix)
      var hasAnyFile = false
      var hasSubfolders = false

      for (child in children) {
        if (child.name == RecycleBinManager.TRASH_DIR_NAME || child.name == "wa_auth" || child.name == "wa-toolkit") {
          hasAnyFile = true
          continue
        }
        if (child.isDirectory) {
          hasSubfolders = true
          foldersCount++
          if (foldersCount % 25 == 0) onStep(filesCount, foldersCount)
          val subHasFiles = walk(child, depth + 1)
          if (subHasFiles) hasAnyFile = true
        } else {
          hasAnyFile = true
          if (filesCount >= MAX_FILES_PER_DRIVE) {
            truncated = true
          } else {
            filesCount++
            if (filesCount % 60 == 0) onStep(filesCount, foldersCount)
            outFiles.add(
              ScannedFileCandidate(
                driveId = vol.id,
                driveLabel = vol.label,
                driveType = vol.type,
                name = child.name,
                relPath = child.relPath,
                file = null,
                sizeBytes = child.sizeBytes.coerceAtLeast(0L),
                lastModifiedMs = child.lastModifiedMs,
                writable = vol.writable,
                backend = CleanupStorageBackend.SAF,
                safTreeUri = treeStr,
                safDocUri = child.docUri,
              )
            )
          }
        }
      }

      if (depth > 0 && !hasAnyFile) {
        outEmptyFolders.add(
          EmptyFolderItem(
            key = "${vol.id}:${dir.relPath}",
            driveId = vol.id,
            driveLabel = vol.label,
            driveType = vol.type,
            name = dir.name,
            relPath = dir.relPath,
            absolutePath = dir.relPath,
            depth = depth,
            containsEmptySubfolders = hasSubfolders,
            writable = vol.writable,
            backend = CleanupStorageBackend.SAF,
            safTreeUri = treeStr,
            safDocUri = dir.docUri.toString(),
          )
        )
      }
      return hasAnyFile
    }

    walk(rootEntry, 0)
    onStep(filesCount, foldersCount)
    return DriveScanStats(filesCount, foldersCount, truncated)
  }

  private fun computePartialFingerprint(cand: ScannedFileCandidate, context: Context?): String? {
    return runCatching {
      val digest = MessageDigest.getInstance("SHA-256")
      val size = cand.sizeBytes
      when (cand.backend) {
        CleanupStorageBackend.FILE -> {
          val file = cand.file ?: return null
          if (!file.exists() || !file.isFile) return null
          if (size <= PARTIAL_HASH_BYTES * 2L) {
            FileInputStream(file).use { fis -> feedDigest(fis, digest) }
          } else {
            RandomAccessFile(file, "r").use { raf ->
              val head = ByteArray(PARTIAL_HASH_BYTES)
              val headLen = raf.read(head)
              if (headLen > 0) digest.update(head, 0, headLen)
              raf.seek((size - PARTIAL_HASH_BYTES).coerceAtLeast(0L))
              val tail = ByteArray(PARTIAL_HASH_BYTES)
              val tailLen = raf.read(tail)
              if (tailLen > 0) digest.update(tail, 0, tailLen)
            }
          }
        }
        CleanupStorageBackend.SAF -> {
          val ctx = context ?: return null
          val uri = cand.safDocUri ?: return null
          ctx.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(PARTIAL_HASH_BYTES)
            val n = stream.read(buf)
            if (n > 0) digest.update(buf, 0, n)
          } ?: return null
        }
      }
      "${size}_${digest.digest().toHexString()}"
    }.getOrNull()
  }

  private fun computeFullSha256(cand: ScannedFileCandidate, context: Context?): String? {
    return runCatching {
      val digest = MessageDigest.getInstance("SHA-256")
      when (cand.backend) {
        CleanupStorageBackend.FILE -> {
          val file = cand.file ?: return null
          FileInputStream(file).use { fis -> feedDigest(fis, digest) }
        }
        CleanupStorageBackend.SAF -> {
          val ctx = context ?: return null
          val uri = cand.safDocUri ?: return null
          ctx.contentResolver.openInputStream(uri)?.use { stream ->
            feedDigest(stream, digest)
          } ?: return null
        }
      }
      digest.digest().toHexString()
    }.getOrNull()
  }

  private fun feedDigest(input: InputStream, digest: MessageDigest) {
    val buf = ByteArray(HASH_BUFFER_BYTES)
    while (true) {
      val n = input.read(buf)
      if (n <= 0) break
      digest.update(buf, 0, n)
    }
  }

  private fun ByteArray.toHexString(): String {
    val chars = CharArray(size * 2)
    val hex = "0123456789abcdef"
    for (i in indices) {
      val b = this[i].toInt() and 0xFF
      chars[i * 2] = hex[b ushr 4]
      chars[i * 2 + 1] = hex[b and 0x0F]
    }
    return String(chars)
  }
}
