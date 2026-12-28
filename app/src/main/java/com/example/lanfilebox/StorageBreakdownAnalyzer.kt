package com.example.lanfilebox

import android.os.StatFs
import java.io.File
import java.util.ArrayDeque
import java.util.Locale

enum class StorageFileCategory(
  val id: String,
  val label: String,
) {
  VIDEO("video", "Video"),
  AUDIO("audio", "Audio"),
  DOCUMENTS("documents", "Documents"),
  OTHER("other", "Other"),
}

data class StorageCategoryUsage(
  val category: StorageFileCategory,
  val bytes: Long,
  val fileCount: Int,
  val percentOfScanned: Float,
)

data class StorageBreakdownSnapshot(
  val rootPath: String,
  val rootLabel: String,
  val categories: List<StorageCategoryUsage>,
  val totalScannedBytes: Long,
  val totalFileCount: Int,
  val volumeFreeBytes: Long,
  val volumeTotalBytes: Long,
  val truncated: Boolean,
  val scannedAtMs: Long,
)

object StorageBreakdownAnalyzer {

  private const val DEFAULT_MAX_DEPTH = 14
  private const val DEFAULT_MAX_FILES = 30_000

  private val EXTRA_VIDEO_EXTS = setOf("avi", "flv", "wmv", "m2ts", "mts", "vob", "ogv")
  private val EXTRA_AUDIO_EXTS = setOf("wma", "aiff", "aif", "alac", "mid", "midi", "amr", "mka")
  private val EXTRA_DOC_EXTS =
    setOf("epub", "odt", "ods", "odp", "pages", "numbers", "key", "tex", "toml", "ini", "conf", "properties", "tsv")

  fun classifyFileName(name: String): StorageFileCategory {
    val kind = StorageOperations.classifyKind(name, isDirectory = false)
    when (kind) {
      "video" -> return StorageFileCategory.VIDEO
      "audio" -> return StorageFileCategory.AUDIO
      "pdf", "doc", "code" -> return StorageFileCategory.DOCUMENTS
    }
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return when {
      ext in EXTRA_VIDEO_EXTS -> StorageFileCategory.VIDEO
      ext in EXTRA_AUDIO_EXTS -> StorageFileCategory.AUDIO
      ext in EXTRA_DOC_EXTS -> StorageFileCategory.DOCUMENTS
      else -> StorageFileCategory.OTHER
    }
  }

  fun analyze(
    rootDir: File,
    rootLabel: String = rootDir.name.ifBlank { "Storage" },
    maxDepth: Int = DEFAULT_MAX_DEPTH,
    maxFiles: Int = DEFAULT_MAX_FILES,
  ): StorageBreakdownSnapshot {
    val bytesByCategory = LongArray(StorageFileCategory.entries.size)
    val countByCategory = IntArray(StorageFileCategory.entries.size)
    var totalFiles = 0
    var truncated = false

    val startDir = runCatching { rootDir.canonicalFile }.getOrDefault(rootDir)
    if (startDir.exists() && startDir.isDirectory) {
      val visitedDirs = HashSet<String>()
      val queue = ArrayDeque<Pair<File, Int>>()
      visitedDirs.add(startDir.path)
      queue.add(startDir to 0)

      while (queue.isNotEmpty() && !truncated) {
        val (dir, depth) = queue.removeFirst()
        val children = dir.listFiles() ?: continue
        for (child in children) {
          val childName = child.name
          if (child.isDirectory) {
            if (childName == "." || childName == "..") continue
            if (depth < maxDepth) {
              val canonChild = runCatching { child.canonicalFile }.getOrNull() ?: continue
              if (visitedDirs.add(canonChild.path)) {
                queue.add(canonChild to (depth + 1))
              }
            } else {
              truncated = true
            }
          } else if (child.isFile) {
            if (totalFiles >= maxFiles) {
              truncated = true
              break
            }
            val category = classifyFileName(childName)
            val idx = category.ordinal
            val length = child.length().coerceAtLeast(0L)
            bytesByCategory[idx] += length
            countByCategory[idx] += 1
            totalFiles++
          }
        }
      }
    }

    val totalScanned = bytesByCategory.sum()
    val categories =
      StorageFileCategory.entries.map { cat ->
        val bytes = bytesByCategory[cat.ordinal]
        val count = countByCategory[cat.ordinal]
        val pct =
          if (totalScanned > 0L) ((bytes.toDouble() / totalScanned.toDouble()) * 100.0).toFloat()
          else 0f
        StorageCategoryUsage(
          category = cat,
          bytes = bytes,
          fileCount = count,
          percentOfScanned = pct,
        )
      }

    var freeBytes = 0L
    var totalVolumeBytes = 0L
    runCatching {
      if (startDir.exists()) {
        val stat = StatFs(startDir.absolutePath)
        totalVolumeBytes = stat.totalBytes.coerceAtLeast(0L)
        freeBytes = stat.availableBytes.coerceAtLeast(0L)
      }
    }

    return StorageBreakdownSnapshot(
      rootPath = startDir.absolutePath,
      rootLabel = rootLabel,
      categories = categories,
      totalScannedBytes = totalScanned,
      totalFileCount = totalFiles,
      volumeFreeBytes = freeBytes,
      volumeTotalBytes = totalVolumeBytes,
      truncated = truncated,
      scannedAtMs = System.currentTimeMillis(),
    )
  }
}
