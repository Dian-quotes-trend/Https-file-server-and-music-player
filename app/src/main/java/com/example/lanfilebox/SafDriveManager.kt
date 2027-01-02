package com.example.lanfilebox

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Point
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.util.Log
import android.webkit.MimeTypeMap
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

data class SafDriveGrant(
  val driveId: String,
  val uuid: String,
  val label: String,
  val treeUri: String,
  val writable: Boolean,
  val grantedAtMs: Long,
)

data class SafDocEntry(
  val docId: String,
  val docUri: Uri,
  val name: String,
  val relPath: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val lastModifiedMs: Long,
  val mimeType: String,
)

data class SafRangeStreamResult(
  val statusCode: Int,
  val reasonPhrase: String,
  val mimeType: String,
  val fileName: String,
  val totalLength: Long,
  val startByte: Long,
  val endByte: Long,
  val contentLength: Long,
  val stream: InputStream? = null,
)

object SafDriveManager {
  private const val TAG = "SafDriveManager"
  private const val PREFS_NAME = "lan_filebox_saf_drives"
  private const val KEY_GRANTS_JSON = "grants_json"
  private const val DIR_MIME = DocumentsContract.Document.MIME_TYPE_DIR
  private const val BUFFER_SIZE = 64 * 1024

  private val DOC_PROJECTION =
    arrayOf(
      DocumentsContract.Document.COLUMN_DOCUMENT_ID,
      DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      DocumentsContract.Document.COLUMN_MIME_TYPE,
      DocumentsContract.Document.COLUMN_SIZE,
      DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    )

  /**
   * Build the best Intent to prompt the user for persistent folder access to a removable drive.
   * On Android 10+ (API 29+), uses [android.os.storage.StorageVolume.createOpenDocumentTreeIntent]
   * when a matching volume exists so the picker opens straight on that USB OTG or SD card.
   */
  fun buildOpenTreeIntent(context: Context, volume: StorageVolumeInfo? = null): Intent {
    val flags =
      Intent.FLAG_GRANT_READ_URI_PERMISSION or
        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION

    if (volume != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
      val sysVol =
        runCatching { sm?.storageVolumes.orEmpty() }.getOrDefault(emptyList()).firstOrNull { sv ->
          if (sv.isPrimary) return@firstOrNull false
          val uuid = runCatching { sv.uuid }.getOrNull()?.lowercase(Locale.US).orEmpty()
          val desc = runCatching { sv.getDescription(context) }.getOrNull().orEmpty()
          val volIdLower = volume.id.lowercase(Locale.US)
          (uuid.isNotEmpty() && volIdLower.contains(uuid)) ||
            (desc.isNotBlank() && desc.equals(volume.label, ignoreCase = true)) ||
            (volume.rootDir.name.isNotBlank() && uuid.isNotEmpty() && uuid == volume.rootDir.name.lowercase(Locale.US))
        }
      val targeted = sysVol?.let { runCatching { it.createOpenDocumentTreeIntent() }.getOrNull() }
      if (targeted != null) {
        targeted.addFlags(flags)
        return targeted
      }
    }

    return Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
      addFlags(flags)
      putExtra("android.content.extra.SHOW_ADVANCED", true)
      if (volume != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val candidateUuid = extractUuidFromVolume(volume)
        if (!candidateUuid.isNullOrBlank()) {
          runCatching {
            val initialUri =
              DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "$candidateUuid:",
              )
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
          }
        }
      }
    }
  }

  /**
   * Take persistable read/write permission on the selected tree URI and save its grant metadata.
   */
  fun saveGrant(
    context: Context,
    treeUri: Uri,
    suggestedVolume: StorageVolumeInfo? = null,
    intentFlags: Int =
      Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
  ): SafDriveGrant? {
    val appCtx = context.applicationContext
    val cr = appCtx.contentResolver
    val wantWrite = (intentFlags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0
    val takeFlags =
      if (wantWrite) {
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
      } else {
        Intent.FLAG_GRANT_READ_URI_PERMISSION
      }

    val tookWrite =
      runCatching {
        cr.takePersistableUriPermission(treeUri, takeFlags)
        wantWrite
      }.getOrElse {
        // Retry read-only if the provider refused write persistence.
        runCatching {
          cr.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
          false
        }.getOrElse { err ->
          Log.w(TAG, "Failed to persist SAF permission for $treeUri", err)
          return null
        }
      }

    val rootDocId =
      runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
    val uuid = parseUuidFromTreeDocId(rootDocId)
    val docLabel =
      runCatching {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        cr.query(docUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
          ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
      }.getOrNull()?.trim().orEmpty()

    val isUsb =
      suggestedVolume?.type == StorageVolumeType.USB_OTG ||
        docLabel.contains("usb", ignoreCase = true) ||
        docLabel.contains("otg", ignoreCase = true) ||
        docLabel.contains("flash", ignoreCase = true) ||
        uuid.isNotBlank()
    val label =
      suggestedVolume?.label?.takeIf { it.isNotBlank() }
        ?: docLabel.takeIf { it.isNotBlank() && it != rootDocId }
        ?: if (uuid.isNotBlank()) "USB Drive ($uuid)" else "External Drive"

    val driveId =
      suggestedVolume?.id?.takeIf { it.isNotBlank() && it != StorageVolumeRegistry.INTERNAL_ID }
        ?: buildSafDriveId(isUsb = isUsb, uuid = uuid, fallback = label)

    val writable =
      tookWrite ||
        cr.persistedUriPermissions.any { it.uri == treeUri && it.isWritePermission }

    val grant =
      SafDriveGrant(
        driveId = driveId,
        uuid = uuid,
        label = label,
        treeUri = treeUri.toString(),
        writable = writable,
        grantedAtMs = System.currentTimeMillis(),
      )

    val updated = loadRawGrants(appCtx).filterNot {
      it.treeUri == grant.treeUri ||
        it.driveId.equals(grant.driveId, ignoreCase = true) ||
        (grant.uuid.isNotBlank() && it.uuid.equals(grant.uuid, ignoreCase = true))
    } + grant
    persistGrants(appCtx, updated)
    return grant
  }

  /**
   * Return all saved SAF grants whose URI permission is still actively held by the OS.
   */
  fun getValidGrants(context: Context): List<SafDriveGrant> {
    val appCtx = context.applicationContext
    val persisted =
      runCatching { appCtx.contentResolver.persistedUriPermissions }.getOrDefault(emptyList())
    val byUri = persisted.associateBy { it.uri.toString() }
    val raw = loadRawGrants(appCtx)
    val valid = ArrayList<SafDriveGrant>()
    var changed = false

    for (g in raw) {
      val perm = byUri[g.treeUri]
      if (perm != null && perm.isReadPermission) {
        val synced = if (g.writable != perm.isWritePermission) g.copy(writable = perm.isWritePermission) else g
        if (synced != g) changed = true
        valid.add(synced)
      } else {
        changed = true
      }
    }
    if (changed) {
      persistGrants(appCtx, valid)
    }
    return valid
  }

  fun findGrantForVolume(
    context: Context,
    driveId: String,
    uuid: String? = null,
  ): SafDriveGrant? {
    val grants = getValidGrants(context)
    val cleanUuid = uuid?.trim().orEmpty()
    return grants.firstOrNull { g ->
      g.driveId.equals(driveId, ignoreCase = true) ||
        (cleanUuid.isNotEmpty() && g.uuid.equals(cleanUuid, ignoreCase = true))
    }
  }

  /**
   * Verify whether a persisted SAF tree URI is currently backed by a mounted, reachable provider.
   * Returns false when the removable USB/SD drive is physically detached without revoking the grant.
   */
  fun isTreeUriReachable(context: Context, treeUri: Uri): Boolean {
    return runCatching {
      val cr = context.applicationContext.contentResolver
      val rootDocId = DocumentsContract.getTreeDocumentId(treeUri) ?: return@runCatching false
      val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
      cr.query(
        rootUri,
        arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
        null,
        null,
        null,
      )?.use { cursor ->
        cursor.moveToFirst()
      } ?: false
    }.getOrDefault(false)
  }

  fun revokeGrant(context: Context, driveId: String) {
    val appCtx = context.applicationContext
    val remaining = ArrayList<SafDriveGrant>()
    for (g in loadRawGrants(appCtx)) {
      if (g.driveId.equals(driveId, ignoreCase = true)) {
        runCatching {
          val uri = Uri.parse(g.treeUri)
          appCtx.contentResolver.releasePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
          )
        }
      } else {
        remaining.add(g)
      }
    }
    persistGrants(appCtx, remaining)
  }

  /**
   * Resolve a relative POSIX path ("/" or "/Movies/clip.mp4") inside a SAF tree URI.
   * Rejects any ".." traversal attempts.
   */
  fun resolveDocument(context: Context, treeUri: Uri, relPathRaw: String): SafDocEntry? {
    val segments = sanitizeSegments(relPathRaw) ?: return null
    val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
    val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
    var current =
      queryDocumentMeta(context, rootUri, rootDocId, relPath = "/")
        ?: SafDocEntry(
          docId = rootDocId,
          docUri = rootUri,
          name = "",
          relPath = "/",
          isDirectory = true,
          sizeBytes = 0L,
          lastModifiedMs = 0L,
          mimeType = DIR_MIME,
        )

    var pathSoFar = ""
    for (seg in segments) {
      if (!current.isDirectory) return null
      val children = listChildren(context, treeUri, current.docId, pathSoFar)
      val next = children.firstOrNull { it.name == seg }
        ?: children.firstOrNull { it.name.equals(seg, ignoreCase = true) }
        ?: return null
      current = next
      pathSoFar = next.relPath
    }
    return current
  }

  fun listDirectoryPayloadJson(
    context: Context,
    treeUri: Uri,
    driveId: String,
    relPathRaw: String,
    query: String = "",
    dirsOnly: Boolean = false,
  ): String {
    val cleanRel = normalizeRelPath(relPathRaw)
    val dirEntry = resolveDocument(context, treeUri, cleanRel) ?: resolveDocument(context, treeUri, "/")
    if (dirEntry == null || !dirEntry.isDirectory) {
      return JSONObject()
        .put("ok", false)
        .put("drive", driveId)
        .put("path", "/")
        .put("items", JSONArray())
        .put("error", "Drive folder is unreadable. Re-grant access in the app.")
        .toString()
    }

    val effectiveRel = dirEntry.relPath
    val q = query.trim().lowercase(Locale.US)
    val items =
      listChildren(context, treeUri, dirEntry.docId, if (effectiveRel == "/") "" else effectiveRel)
        .filter { entry ->
          (!dirsOnly || entry.isDirectory) &&
            (q.isEmpty() || entry.name.lowercase(Locale.US).contains(q))
        }
        .sortedWith(compareByDescending<SafDocEntry> { it.isDirectory }.thenBy { it.name.lowercase(Locale.US) })

    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val arr = JSONArray()
    for (entry in items) {
      val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.US)
      val modLabel =
        if (entry.lastModifiedMs > 0L) dateFormat.format(Date(entry.lastModifiedMs)) else "-"
      val kind = if (entry.isDirectory) "folder" else classifyKind(entry.name, entry.mimeType)
      val obj =
        JSONObject()
          .put("name", entry.name)
          .put("path", entry.relPath)
          .put("isDirectory", entry.isDirectory)
          .put("size", if (entry.isDirectory) 0L else entry.sizeBytes)
          .put("modified", modLabel)
          .put("ext", if (entry.isDirectory) "" else ext)
          .put("mime", entry.mimeType)
          .put("kind", kind)
          .put("hasThumb", !entry.isDirectory && (kind == "image" || kind == "video"))
      arr.put(obj)
    }

    val parentPath =
      if (effectiveRel == "/") "/"
      else effectiveRel.substringBeforeLast('/').ifBlank { "/" }

    return JSONObject()
      .put("ok", true)
      .put("drive", driveId)
      .put("path", effectiveRel)
      .put("parent", parentPath)
      .put("count", arr.length())
      .put("accessSource", "saf")
      .put("items", arr)
      .toString()
  }

  fun searchDirectoryPayloadJson(
    context: Context,
    treeUri: Uri,
    driveId: String,
    relPathRaw: String,
    query: String,
    maxDepth: Int = 6,
    maxResults: Int = 200,
  ): String {
    val cleanRel = normalizeRelPath(relPathRaw)
    val startDir = resolveDocument(context, treeUri, cleanRel)
      ?: return JSONObject()
        .put("ok", false)
        .put("drive", driveId)
        .put("path", cleanRel)
        .put("items", JSONArray())
        .put("error", "Folder not found on drive: $cleanRel")
        .toString()
    if (!startDir.isDirectory) {
      return JSONObject()
        .put("ok", false)
        .put("drive", driveId)
        .put("path", cleanRel)
        .put("items", JSONArray())
        .put("error", "Path is not a folder: $cleanRel")
        .toString()
    }

    val q = query.trim().lowercase(Locale.US)
    val matches = ArrayList<SafDocEntry>()

    fun walk(dir: SafDocEntry, depth: Int) {
      if (depth > maxDepth || matches.size >= maxResults) return
      val prefix = if (dir.relPath == "/") "" else dir.relPath
      val children = listChildren(context, treeUri, dir.docId, prefix)
      for (child in children) {
        if (matches.size >= maxResults) return
        if (q.isEmpty() || child.name.lowercase(Locale.US).contains(q)) {
          matches.add(child)
        }
        if (child.isDirectory && depth < maxDepth) {
          walk(child, depth + 1)
        }
      }
    }

    walk(startDir, 0)
    matches.sortWith(compareByDescending<SafDocEntry> { it.isDirectory }.thenBy { it.relPath.lowercase(Locale.US) })

    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val arr = JSONArray()
    for (entry in matches) {
      val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.US)
      val modLabel =
        if (entry.lastModifiedMs > 0L) dateFormat.format(Date(entry.lastModifiedMs)) else "-"
      val kind = if (entry.isDirectory) "folder" else classifyKind(entry.name, entry.mimeType)
      arr.put(
        JSONObject()
          .put("name", entry.name)
          .put("path", entry.relPath)
          .put("isDirectory", entry.isDirectory)
          .put("size", if (entry.isDirectory) 0L else entry.sizeBytes)
          .put("modified", modLabel)
          .put("ext", if (entry.isDirectory) "" else ext)
          .put("mime", entry.mimeType)
          .put("kind", kind)
          .put("hasThumb", !entry.isDirectory && (kind == "image" || kind == "video")),
      )
    }

    return JSONObject()
      .put("ok", true)
      .put("drive", driveId)
      .put("path", startDir.relPath)
      .put("count", arr.length())
      .put("accessSource", "saf")
      .put("items", arr)
      .toString()
  }

  fun toFileEntry(entry: SafDocEntry): StorageOperations.FileEntry {
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val modLabel =
      if (entry.lastModifiedMs > 0L) dateFormat.format(Date(entry.lastModifiedMs)) else "-"
    val kind = if (entry.isDirectory) "folder" else classifyKind(entry.name, entry.mimeType)
    return StorageOperations.FileEntry(
      name = entry.name,
      path = entry.relPath,
      isDirectory = entry.isDirectory,
      size = if (entry.isDirectory) 0L else entry.sizeBytes,
      modified = modLabel,
      kind = kind,
      hasThumb = !entry.isDirectory && (kind == "image" || kind == "video"),
    )
  }

  fun resolveFileEntry(
    context: Context,
    treeUri: Uri,
    relPathRaw: String,
  ): StorageOperations.FileEntry? {
    val doc = resolveDocument(context, treeUri, relPathRaw) ?: return null
    return toFileEntry(doc)
  }

  fun listFileEntries(
    context: Context,
    treeUri: Uri,
    relPathRaw: String,
    query: String = "",
    dirsOnly: Boolean = false,
    maxDepth: Int = 5,
    maxResults: Int = 250,
  ): List<StorageOperations.FileEntry> {
    val cleanRel = normalizeRelPath(relPathRaw)
    val startDir = resolveDocument(context, treeUri, cleanRel) ?: return emptyList()
    if (!startDir.isDirectory) return emptyList()
    val q = query.trim().lowercase(Locale.US)
    if (q.isEmpty()) {
      val prefix = if (startDir.relPath == "/") "" else startDir.relPath
      return listChildren(context, treeUri, startDir.docId, prefix)
        .filter { !dirsOnly || it.isDirectory }
        .sortedWith(compareByDescending<SafDocEntry> { it.isDirectory }.thenBy { it.name.lowercase(Locale.US) })
        .map { toFileEntry(it) }
    }
    val matches = ArrayList<SafDocEntry>()
    fun walk(dir: SafDocEntry, depth: Int) {
      if (depth > maxDepth || matches.size >= maxResults) return
      val prefix = if (dir.relPath == "/") "" else dir.relPath
      val children = listChildren(context, treeUri, dir.docId, prefix)
      for (child in children) {
        if (matches.size >= maxResults) return
        if ((!dirsOnly || child.isDirectory) && child.name.lowercase(Locale.US).contains(q)) {
          matches.add(child)
        }
        if (child.isDirectory && depth < maxDepth) {
          walk(child, depth + 1)
        }
      }
    }
    walk(startDir, 0)
    matches.sortWith(compareByDescending<SafDocEntry> { it.isDirectory }.thenBy { it.relPath.lowercase(Locale.US) })
    return matches.map { toFileEntry(it) }
  }

  fun copySafDocToCacheFile(
    context: Context,
    treeUri: Uri,
    relPath: String,
    maxBytes: Long = 256L * 1024L * 1024L,
  ): File? {
    val doc = resolveDocument(context, treeUri, relPath) ?: return null
    if (doc.isDirectory) return null
    if (maxBytes > 0L && doc.sizeBytes > maxBytes) return null
    val cacheRoot = File(context.cacheDir, "saf_preview_cache").apply { mkdirs() }
    val safeName = sanitizeFileName(doc.name).ifBlank { "preview.bin" }
    val key = "${treeUri.toString().hashCode()}_${relPath.hashCode()}_${doc.lastModifiedMs}_${doc.sizeBytes}_$safeName"
    val target = File(cacheRoot, key.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
    if (target.exists() && target.length() == doc.sizeBytes && doc.sizeBytes > 0L) {
      return target
    }
    return runCatching {
      context.contentResolver.openInputStream(doc.docUri)?.use { input ->
        FileOutputStream(target).use { output ->
          val buf = ByteArray(BUFFER_SIZE)
          var total = 0L
          var n: Int
          while (input.read(buf).also { n = it } > 0) {
            total += n
            if (maxBytes > 0L && total > maxBytes) {
              throw IllegalStateException("File too large for cache staging")
            }
            output.write(buf, 0, n)
          }
          output.flush()
        }
      } ?: return null
      target
    }.onFailure {
      target.delete()
    }.getOrNull()
  }

  fun analyzeBreakdown(
    context: Context,
    treeUri: Uri,
    relPathRaw: String = "/",
    rootLabel: String = "External Drive",
    volumeFreeBytes: Long = 0L,
    volumeTotalBytes: Long = 0L,
    maxDepth: Int = 8,
    maxFiles: Int = 10_000,
  ): StorageBreakdownSnapshot {
    val bytesByCategory = LongArray(StorageFileCategory.entries.size)
    val countByCategory = IntArray(StorageFileCategory.entries.size)
    var totalFiles = 0
    var truncated = false

    val cleanRel = normalizeRelPath(relPathRaw)
    val startDir = resolveDocument(context, treeUri, cleanRel)
    if (startDir != null && startDir.isDirectory) {
      val queue = java.util.ArrayDeque<Pair<SafDocEntry, Int>>()
      queue.add(startDir to 0)
      while (queue.isNotEmpty() && !truncated) {
        val (dir, depth) = queue.removeFirst()
        val prefix = if (dir.relPath == "/") "" else dir.relPath
        val children = listChildren(context, treeUri, dir.docId, prefix)
        for (child in children) {
          if (child.isDirectory) {
            if (depth < maxDepth) {
              queue.add(child to (depth + 1))
            } else {
              truncated = true
            }
          } else {
            if (totalFiles >= maxFiles) {
              truncated = true
              break
            }
            val cat = StorageBreakdownAnalyzer.classifyFileName(child.name)
            bytesByCategory[cat.ordinal] += child.sizeBytes.coerceAtLeast(0L)
            countByCategory[cat.ordinal] += 1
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

    return StorageBreakdownSnapshot(
      rootPath = cleanRel,
      rootLabel = rootLabel,
      categories = categories,
      totalScannedBytes = totalScanned,
      totalFileCount = totalFiles,
      volumeFreeBytes = volumeFreeBytes,
      volumeTotalBytes = volumeTotalBytes,
      truncated = truncated,
      scannedAtMs = System.currentTimeMillis(),
    )
  }

  fun galleryEntriesPayloadJson(
    context: Context,
    treeUri: Uri,
    driveId: String,
    kindFilter: String,
    maxDepth: Int = 5,
    maxResults: Int = 250,
  ): String {
    val startDir = resolveDocument(context, treeUri, "/")
      ?: return JSONObject()
        .put("ok", false)
        .put("drive", driveId)
        .put("path", "/")
        .put("items", JSONArray())
        .put("error", "Drive is unreadable.")
        .toString()
    val normKind = kindFilter.trim().lowercase(Locale.US)
    val matches = ArrayList<SafDocEntry>()

    fun matchesFilter(kind: String): Boolean {
      return when (normKind) {
        "image", "images", "photos" -> kind == "image"
        "video", "videos" -> kind == "video"
        "audio", "music" -> kind == "audio"
        else -> kind == "image" || kind == "video" || kind == "audio"
      }
    }

    fun walk(dir: SafDocEntry, depth: Int) {
      if (depth > maxDepth || matches.size >= maxResults) return
      val prefix = if (dir.relPath == "/") "" else dir.relPath
      val children = listChildren(context, treeUri, dir.docId, prefix)
      for (child in children) {
        if (matches.size >= maxResults) return
        if (child.isDirectory) {
          if (depth < maxDepth) walk(child, depth + 1)
        } else {
          val kind = classifyKind(child.name, child.mimeType)
          if (matchesFilter(kind)) {
            matches.add(child)
          }
        }
      }
    }

    walk(startDir, 0)
    matches.sortByDescending { it.lastModifiedMs }
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val arr = JSONArray()
    for (entry in matches) {
      val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.US)
      val modLabel =
        if (entry.lastModifiedMs > 0L) dateFormat.format(Date(entry.lastModifiedMs)) else "-"
      val kind = classifyKind(entry.name, entry.mimeType)
      arr.put(
        JSONObject()
          .put("name", entry.name)
          .put("path", entry.relPath)
          .put("isDirectory", false)
          .put("size", entry.sizeBytes)
          .put("modified", modLabel)
          .put("ext", ext)
          .put("mime", entry.mimeType)
          .put("kind", kind)
          .put("hasThumb", kind == "image" || kind == "video"),
      )
    }
    return JSONObject()
      .put("ok", true)
      .put("drive", driveId)
      .put("path", "/")
      .put("kind", normKind)
      .put("count", arr.length())
      .put("accessSource", "saf")
      .put("items", arr)
      .toString()
  }

  fun getThumbnailBytes(
    context: Context,
    treeUri: Uri,
    relPath: String,
  ): ByteArray? {
    val doc = resolveDocument(context, treeUri, relPath) ?: return null
    if (doc.isDirectory) return null
    val docThumb = runCatching {
      DocumentsContract.getDocumentThumbnail(
        context.contentResolver,
        doc.docUri,
        Point(256, 256),
        null,
      )
    }.getOrNull()
    if (docThumb != null) {
      return runCatching {
        val baos = ByteArrayOutputStream()
        docThumb.compress(Bitmap.CompressFormat.JPEG, 78, baos)
        docThumb.recycle()
        baos.toByteArray()
      }.getOrNull()
    }
    val kind = classifyKind(doc.name, doc.mimeType)
    if (kind == "image" && doc.sizeBytes in 1L..(15L * 1024L * 1024L)) {
      return runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(doc.docUri)?.use { input ->
          BitmapFactory.decodeStream(input, null, boundsOpts)
        }
        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        var sample = 1
        while (maxDim / sample > 512) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = context.contentResolver.openInputStream(doc.docUri)?.use { input ->
          BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: return@runCatching null
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 78, baos)
        bmp.recycle()
        baos.toByteArray()
      }.getOrNull()
    }
    return null
  }

  fun openDocumentRangeResponse(
    context: Context,
    treeUri: Uri,
    relPath: String,
    rangeHeader: String?,
  ): SafRangeStreamResult {
    val doc = resolveDocument(context, treeUri, relPath)
    if (doc == null || doc.isDirectory) {
      return SafRangeStreamResult(
        statusCode = 404,
        reasonPhrase = "Not Found",
        mimeType = "text/plain",
        fileName = "",
        totalLength = 0L,
        startByte = 0L,
        endByte = 0L,
        contentLength = 0L,
      )
    }
    val pfd = runCatching { context.contentResolver.openFileDescriptor(doc.docUri, "r") }.getOrNull()
      ?: return SafRangeStreamResult(
        statusCode = 403,
        reasonPhrase = "Forbidden",
        mimeType = "text/plain",
        fileName = doc.name,
        totalLength = 0L,
        startByte = 0L,
        endByte = 0L,
        contentLength = 0L,
      )

    val statSize = pfd.statSize
    val totalLen = if (statSize >= 0L) statSize else doc.sizeBytes.coerceAtLeast(0L)
    val mime =
      doc.mimeType.takeIf { it.isNotBlank() && it != "application/octet-stream" }
        ?: guessMime(doc.name)
    val parsedRange = parseByteRange(rangeHeader, totalLen)
    if (parsedRange == null && !rangeHeader.isNullOrBlank()) {
      runCatching { pfd.close() }
      return SafRangeStreamResult(
        statusCode = 416,
        reasonPhrase = "Range Not Satisfiable",
        mimeType = "text/plain",
        fileName = doc.name,
        totalLength = totalLen,
        startByte = 0L,
        endByte = 0L,
        contentLength = 0L,
      )
    }
    val isPartial = parsedRange != null
    val startByte = parsedRange?.first ?: 0L
    val endByte = parsedRange?.second ?: (totalLen - 1L).coerceAtLeast(0L)
    val contentLen = if (totalLen == 0L) 0L else (endByte - startByte + 1L).coerceAtLeast(0L)
    if (contentLen <= 0L) {
      runCatching { pfd.close() }
      return SafRangeStreamResult(
        statusCode = if (isPartial) 206 else 200,
        reasonPhrase = if (isPartial) "Partial Content" else "OK",
        mimeType = mime,
        fileName = doc.name,
        totalLength = totalLen,
        startByte = startByte,
        endByte = endByte,
        contentLength = 0L,
        stream = java.io.ByteArrayInputStream(ByteArray(0)),
      )
    }

    val fis = FileInputStream(pfd.fileDescriptor)
    if (startByte > 0L) {
      runCatching { fis.channel.position(startByte) }.onFailure {
        var left = startByte
        while (left > 0L) {
          val s = fis.skip(left)
          if (s <= 0L) break
          left -= s
        }
      }
    }
    val wrapped = object : InputStream() {
      private var remaining = contentLen
      override fun read(): Int {
        if (remaining <= 0L) return -1
        val b = fis.read()
        if (b >= 0) remaining--
        return b
      }

      override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (remaining <= 0L) return -1
        val toRead = minOf(len.toLong(), remaining).toInt()
        val n = fis.read(b, off, toRead)
        if (n > 0) remaining -= n.toLong()
        return n
      }

      override fun available(): Int = minOf(fis.available().toLong(), remaining).toInt()

      override fun close() {
        runCatching { fis.close() }
        runCatching { pfd.close() }
      }
    }
    return SafRangeStreamResult(
      statusCode = if (isPartial) 206 else 200,
      reasonPhrase = if (isPartial) "Partial Content" else "OK",
      mimeType = mime,
      fileName = doc.name,
      totalLength = totalLen,
      startByte = startByte,
      endByte = endByte,
      contentLength = contentLen,
      stream = wrapped,
    )
  }

  fun getFileMeta(context: Context, treeUri: Uri, relPath: String): Pair<String, Long>? {
    val doc = resolveDocument(context, treeUri, relPath) ?: return null
    if (doc.isDirectory) return null
    val mime =
      doc.mimeType.takeIf { it.isNotBlank() && it != "application/octet-stream" }
        ?: guessMime(doc.name)
    val len =
      if (doc.sizeBytes > 0L) doc.sizeBytes
      else {
        runCatching {
          context.contentResolver.openFileDescriptor(doc.docUri, "r")?.use { it.statSize.coerceAtLeast(0L) }
        }.getOrNull() ?: 0L
      }
    return mime to len
  }

  fun streamFileWithRange(
    context: Context,
    treeUri: Uri,
    relPath: String,
    rangeHeader: String?,
    forceDownload: Boolean,
    out: OutputStream,
  ): Pair<Int, Long> {
    val doc = resolveDocument(context, treeUri, relPath)
    if (doc == null || doc.isDirectory) {
      val body = "File not found".toByteArray(Charsets.UTF_8)
      writeSimpleHeaders(out, 404, "Not Found", "text/plain; charset=utf-8", body.size.toLong())
      out.write(body)
      out.flush()
      return 404 to body.size.toLong()
    }

    val pfd: ParcelFileDescriptor =
      runCatching { context.contentResolver.openFileDescriptor(doc.docUri, "r") }.getOrNull()
        ?: run {
          val body = "Unable to open file from drive".toByteArray(Charsets.UTF_8)
          writeSimpleHeaders(out, 403, "Forbidden", "text/plain; charset=utf-8", body.size.toLong())
          out.write(body)
          out.flush()
          return 403 to body.size.toLong()
        }

    pfd.use { descriptor ->
      val statSize = descriptor.statSize
      val totalLen = if (statSize >= 0L) statSize else doc.sizeBytes.coerceAtLeast(0L)
      val mime =
        doc.mimeType.takeIf { it.isNotBlank() && it != "application/octet-stream" }
          ?: guessMime(doc.name)
      val safeName = doc.name.replace("\"", "_")
      val disp = if (forceDownload) "attachment; filename=\"$safeName\"" else "inline; filename=\"$safeName\""

      val parsedRange = parseByteRange(rangeHeader, totalLen)
      val statusCode: Int
      val statusText: String
      val startByte: Long
      val endByte: Long

      if (parsedRange == null && !rangeHeader.isNullOrBlank()) {
        val headers =
          listOf(
            "Content-Range: bytes */$totalLen",
            "Content-Length: 0",
            "Accept-Ranges: bytes",
            "Connection: close",
          )
        writeHeaders(out, 416, "Range Not Satisfiable", headers)
        out.flush()
        return 416 to 0L
      } else if (parsedRange != null) {
        statusCode = 206
        statusText = "Partial Content"
        startByte = parsedRange.first
        endByte = parsedRange.second
      } else {
        statusCode = 200
        statusText = "OK"
        startByte = 0L
        endByte = (totalLen - 1L).coerceAtLeast(-1L)
      }

      val contentLength = if (totalLen == 0L) 0L else (endByte - startByte + 1L).coerceAtLeast(0L)
      val headers = ArrayList<String>(6)
      headers.add("Content-Type: $mime")
      headers.add("Content-Disposition: $disp")
      headers.add("Accept-Ranges: bytes")
      if (statusCode == 206) {
        headers.add("Content-Range: bytes $startByte-$endByte/$totalLen")
      }
      headers.add("Content-Length: $contentLength")
      headers.add("Connection: close")
      writeHeaders(out, statusCode, statusText, headers)

      if (contentLength == 0L) {
        out.flush()
        return statusCode to 0L
      }

      FileInputStream(descriptor.fileDescriptor).use { fis ->
        if (startByte > 0L) {
          runCatching { fis.channel.position(startByte) }.onFailure {
            var remainingSkip = startByte
            while (remainingSkip > 0L) {
              val skipped = fis.skip(remainingSkip)
              if (skipped <= 0L) break
              remainingSkip -= skipped
            }
          }
        }
        val buf = ByteArray(BUFFER_SIZE)
        var remaining = contentLength
        var sent = 0L
        while (remaining > 0L) {
          val toRead = minOf(buf.size.toLong(), remaining).toInt()
          val n = fis.read(buf, 0, toRead)
          if (n <= 0) break
          out.write(buf, 0, n)
          remaining -= n.toLong()
          sent += n.toLong()
        }
        out.flush()
        return statusCode to sent
      }
    }
  }

  fun streamFolderAsZip(
    context: Context,
    treeUri: Uri,
    dirRel: String,
    out: OutputStream,
  ): Boolean {
    val root = resolveDocument(context, treeUri, dirRel) ?: return false
    if (!root.isDirectory) return false
    ZipOutputStream(BufferedOutputStream(out)).use { zos ->
      appendFolderToZip(context, treeUri, root.docId, "", zos)
      zos.finish()
    }
    return true
  }

  fun streamBatchZip(
    context: Context,
    treeUri: Uri,
    paths: List<String>,
    out: OutputStream,
  ): Boolean {
    val buf = ByteArray(BUFFER_SIZE)
    ZipOutputStream(BufferedOutputStream(out)).use { zos ->
      val seenNames = HashSet<String>()
      for (rawPath in paths) {
        val entry = resolveDocument(context, treeUri, rawPath) ?: continue
        if (entry.relPath == "/") {
          appendFolderToZip(context, treeUri, entry.docId, "", zos)
          continue
        }
        val baseName = makeUniqueName(sanitizeFileName(entry.name).ifBlank { "item" }, seenNames)
        seenNames.add(baseName)
        if (entry.isDirectory) {
          appendFolderToZip(context, treeUri, entry.docId, baseName, zos)
        } else {
          zos.putNextEntry(ZipEntry(baseName))
          runCatching {
            context.contentResolver.openInputStream(entry.docUri)?.use { input ->
              var n: Int
              while (input.read(buf).also { n = it } > 0) {
                zos.write(buf, 0, n)
              }
            }
          }
          zos.closeEntry()
        }
      }
      zos.finish()
    }
    return true
  }

  fun batchDelete(
    context: Context,
    treeUri: Uri,
    paths: List<String>,
  ): Pair<Int, String> {
    if (paths.isEmpty()) {
      return 400 to """{"ok":false,"error":"No items selected to delete.","deleted":0,"failed":0}"""
    }
    var deletedCount = 0
    var failCount = 0
    for (rawPath in paths) {
      val (code, _) = deleteTarget(context, treeUri, rawPath)
      if (code in 200..299) deletedCount++ else failCount++
    }
    val allOk = failCount == 0 && deletedCount > 0
    val httpCode = if (deletedCount > 0) 200 else 400
    return httpCode to
      JSONObject()
        .put("ok", allOk)
        .put("deleted", deletedCount)
        .put("failed", failCount)
        .toString()
  }

  private fun appendFolderToZip(
    context: Context,
    treeUri: Uri,
    parentDocId: String,
    prefix: String,
    zos: ZipOutputStream,
  ) {
    val children = listChildren(context, treeUri, parentDocId, "")
    val buf = ByteArray(BUFFER_SIZE)
    for (child in children) {
      val entryName = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
      if (child.isDirectory) {
        appendFolderToZip(context, treeUri, child.docId, entryName, zos)
      } else {
        zos.putNextEntry(ZipEntry(entryName))
        runCatching {
          context.contentResolver.openInputStream(child.docUri)?.use { input ->
            var n: Int
            while (input.read(buf).also { n = it } > 0) {
              zos.write(buf, 0, n)
            }
          }
        }
        zos.closeEntry()
      }
    }
  }

  fun createFolder(
    context: Context,
    treeUri: Uri,
    parentRel: String,
    folderNameRaw: String,
  ): Pair<Int, String> {
    val name = sanitizeFileName(folderNameRaw)
    if (name.isEmpty()) {
      return 400 to """{"ok":false,"error":"Invalid folder name."}"""
    }
    val parent = resolveDocument(context, treeUri, parentRel)
      ?: return 404 to """{"ok":false,"error":"Parent folder not found."}"""
    if (!parent.isDirectory) {
      return 400 to """{"ok":false,"error":"Parent path is not a folder."}"""
    }
    val existing = listChildren(context, treeUri, parent.docId, parent.relPath.removeSuffix("/"))
    if (existing.any { it.name.equals(name, ignoreCase = true) }) {
      return 409 to """{"ok":false,"error":"A file or folder with that name already exists."}"""
    }
    val created =
      runCatching {
        DocumentsContract.createDocument(context.contentResolver, parent.docUri, DIR_MIME, name)
      }.getOrNull()
    return if (created != null) {
      val newRel = joinRel(parent.relPath, name)
      200 to """{"ok":true,"path":"${StorageOperations.escapeJson(newRel)}","name":"${StorageOperations.escapeJson(name)}"}"""
    } else {
      403 to """{"ok":false,"error":"Unable to create folder. Ensure write permission was granted."}"""
    }
  }

  fun renameTarget(
    context: Context,
    treeUri: Uri,
    targetRel: String,
    newNameRaw: String,
  ): Pair<Int, String> {
    val cleanName = sanitizeFileName(newNameRaw)
    if (cleanName.isEmpty()) {
      return 400 to """{"ok":false,"error":"Invalid new name."}"""
    }
    val entry = resolveDocument(context, treeUri, targetRel)
      ?: return 404 to """{"ok":false,"error":"Item not found."}"""
    if (entry.relPath == "/") {
      return 400 to """{"ok":false,"error":"Cannot rename drive root."}"""
    }
    val renamed =
      runCatching {
        DocumentsContract.renameDocument(context.contentResolver, entry.docUri, cleanName)
      }.getOrNull()
    return if (renamed != null) {
      200 to """{"ok":true,"name":"${StorageOperations.escapeJson(cleanName)}"}"""
    } else {
      403 to """{"ok":false,"error":"Unable to rename item on this drive."}"""
    }
  }

  fun deleteTarget(
    context: Context,
    treeUri: Uri,
    targetRel: String,
  ): Pair<Int, String> {
    val entry = resolveDocument(context, treeUri, targetRel)
      ?: return 404 to """{"ok":false,"error":"Item not found."}"""
    if (entry.relPath == "/") {
      return 403 to """{"ok":false,"error":"Cannot delete drive root."}"""
    }
    val deleted =
      runCatching { DocumentsContract.deleteDocument(context.contentResolver, entry.docUri) }
        .getOrDefault(false)
    return if (deleted) {
      200 to """{"ok":true,"deleted":"${StorageOperations.escapeJson(entry.relPath)}"}"""
    } else {
      403 to """{"ok":false,"error":"Unable to delete item from this drive."}"""
    }
  }

  fun ensureDirectoryPath(context: Context, treeUri: Uri, relDir: String): SafDocEntry? {
    val segments = sanitizeSegments(relDir) ?: return null
    var current = resolveDocument(context, treeUri, "/") ?: return null
    var pathSoFar = ""
    for (seg in segments) {
      val children = listChildren(context, treeUri, current.docId, pathSoFar)
      val existing = children.firstOrNull { it.isDirectory && it.name.equals(seg, ignoreCase = true) }
      current =
        if (existing != null) {
          existing
        } else {
          val createdUri =
            runCatching {
              DocumentsContract.createDocument(context.contentResolver, current.docUri, DIR_MIME, seg)
            }.getOrNull() ?: return null
          val createdDocId =
            runCatching { DocumentsContract.getDocumentId(createdUri) }.getOrNull() ?: return null
          val nextRel = if (pathSoFar.isEmpty()) "/$seg" else "$pathSoFar/$seg"
          SafDocEntry(
            docId = createdDocId,
            docUri = createdUri,
            name = seg,
            relPath = nextRel,
            isDirectory = true,
            sizeBytes = 0L,
            lastModifiedMs = System.currentTimeMillis(),
            mimeType = DIR_MIME,
          )
        }
      pathSoFar = current.relPath
    }
    return current
  }

  fun writeFileFromStream(
    context: Context,
    treeUri: Uri,
    destDirRel: String,
    fileNameRaw: String,
    input: InputStream,
  ): SafDocEntry? {
    val cleanName = sanitizeFileName(fileNameRaw)
    if (cleanName.isEmpty()) return null
    val parent = ensureDirectoryPath(context, treeUri, destDirRel) ?: return null
    val mime = guessMime(cleanName)
    val existing = listChildren(context, treeUri, parent.docId, parent.relPath.removeSuffix("/"))
    val finalName = makeUniqueName(cleanName, existing.map { it.name }.toSet())
    val createdUri =
      runCatching {
        DocumentsContract.createDocument(context.contentResolver, parent.docUri, mime, finalName)
      }.getOrNull() ?: return null

    val wroteOk =
      runCatching {
        context.contentResolver.openOutputStream(createdUri, "w")?.use { out ->
          val buf = ByteArray(BUFFER_SIZE)
          var n: Int
          while (input.read(buf).also { n = it } > 0) {
            out.write(buf, 0, n)
          }
          out.flush()
          true
        } ?: false
      }.getOrDefault(false)

    if (!wroteOk) {
      runCatching { DocumentsContract.deleteDocument(context.contentResolver, createdUri) }
      return null
    }
    val docId = runCatching { DocumentsContract.getDocumentId(createdUri) }.getOrNull() ?: return null
    return SafDocEntry(
      docId = docId,
      docUri = createdUri,
      name = finalName,
      relPath = joinRel(parent.relPath, finalName),
      isDirectory = false,
      sizeBytes = 0L,
      lastModifiedMs = System.currentTimeMillis(),
      mimeType = mime,
    )
  }

  fun handleMultipartUpload(
    context: Context,
    treeUri: Uri,
    initialTargetRel: String,
    stagingDir: File,
    rawBodyStream: BufferedInputStream,
    contentTypeHeader: String,
    contentLength: Long,
  ): Pair<Int, String> {
    val tempRoot = File(stagingDir, "saf_upload_${System.nanoTime()}").apply { mkdirs() }
    return try {
      val (code, json) =
        StorageOperations.handleMultipartUpload(
          rootDir = tempRoot,
          initialTargetDir = tempRoot,
          resolveSafe = { rel ->
            val clean = rel.trim().replace('\\', '/').removePrefix("/")
            val target = if (clean.isEmpty()) tempRoot else File(tempRoot, clean)
            val canon = runCatching { target.canonicalFile }.getOrNull() ?: return@handleMultipartUpload null
            if (canon.path == tempRoot.canonicalPath || canon.path.startsWith(tempRoot.canonicalPath + File.separator)) {
              canon
            } else {
              null
            }
          },
          stagingDir = stagingDir,
          rawBodyStream = rawBodyStream,
          contentTypeHeader = contentTypeHeader,
          contentLength = contentLength,
        )
      if (code !in 200..299) {
        return code to json
      }
      var copiedCount = 0
      tempRoot.walkTopDown().filter { it.isFile }.forEach { stagedFile ->
        val relSub = stagedFile.parentFile?.relativeToOrNull(tempRoot)?.path?.replace('\\', '/').orEmpty()
        val destDir =
          if (relSub.isEmpty() || relSub == ".") initialTargetRel
          else joinRel(initialTargetRel, relSub)
        FileInputStream(stagedFile).use { fis ->
          if (writeFileFromStream(context, treeUri, destDir, stagedFile.name, fis) != null) {
            copiedCount++
          }
        }
      }
      if (copiedCount > 0) {
        200 to """{"ok":true,"uploaded":$copiedCount}"""
      } else {
        403 to """{"ok":false,"error":"Failed to write uploaded file(s) to removable drive."}"""
      }
    } finally {
      tempRoot.deleteRecursively()
    }
  }

  /**
   * Move or copy one or more paths across any combination of direct-File drives and SAF-granted drives.
   */
  fun transferTargets(
    context: Context,
    srcVol: StorageVolumeInfo,
    dstVol: StorageVolumeInfo,
    destDirRel: String,
    paths: List<String>,
    isCopy: Boolean,
  ): Pair<Int, String> {
    val countKey = if (isCopy) "copied" else "moved"
    val srcSaf = if (srcVol.hasSafGrant && srcVol.accessSource == "saf") srcVol.treeUri?.let { Uri.parse(it) } else null
    val dstSaf = if (dstVol.hasSafGrant && dstVol.accessSource == "saf") dstVol.treeUri?.let { Uri.parse(it) } else null

    val cleanDestDir = normalizeRelPath(destDirRel)
    val sameDrive = srcVol.id.equals(dstVol.id, ignoreCase = true)
    val items = JSONArray()
    var okCount = 0
    var failCount = 0
    var firstError = ""

    for (rawPath in paths) {
      val cleanRel = normalizeRelPath(rawPath)
      val parentRel =
        if (cleanRel == "/") "/"
        else cleanRel.substringBeforeLast('/').ifBlank { "/" }
      val validationError =
        when {
          sanitizeSegments(rawPath) == null -> "Invalid source path."
          sanitizeSegments(destDirRel) == null -> "Invalid destination folder."
          cleanRel == "/" -> "Cannot ${if (isCopy) "copy" else "move"} drive root."
          sameDrive && (cleanDestDir == cleanRel || cleanDestDir.startsWith("$cleanRel/")) ->
            "Cannot ${if (isCopy) "copy" else "move"} a folder into itself."
          sameDrive && parentRel.equals(cleanDestDir, ignoreCase = true) ->
            "Item is already in this folder."
          else -> null
        }

      if (validationError != null) {
        failCount++
        if (firstError.isEmpty()) firstError = validationError
        items.put(
          JSONObject()
            .put("path", cleanRel)
            .put("ok", false)
            .put("error", validationError),
        )
        continue
      }

      val ok =
        when {
          srcSaf == null && dstSaf != null ->
            copyOrMoveFileToSaf(context, srcVol, cleanRel, dstSaf, cleanDestDir, isCopy)
          srcSaf != null && dstSaf == null ->
            copyOrMoveSafToFile(context, srcSaf, cleanRel, dstVol, cleanDestDir, isCopy)
          srcSaf != null && dstSaf != null ->
            copyOrMoveSafToSaf(context, srcSaf, cleanRel, dstSaf, cleanDestDir, isCopy)
          else -> false
        }
      if (ok) okCount++ else failCount++
      if (!ok && firstError.isEmpty()) firstError = "Transfer failed or drive permission denied."
      items.put(
        JSONObject()
          .put("path", cleanRel)
          .put("ok", ok)
          .put("error", if (ok) "" else "Transfer failed or drive permission denied."),
      )
    }

    val allOk = failCount == 0 && okCount > 0
    val httpCode = if (okCount > 0) 200 else 400
    val resp =
      JSONObject()
        .put("ok", allOk)
        .put(countKey, okCount)
        .put("failed", failCount)
        .put("sourceDrive", srcVol.id)
        .put("destDrive", dstVol.id)
        .put("destDir", cleanDestDir)
        .put("items", items)
    if (!allOk && firstError.isNotEmpty()) {
      resp.put("error", firstError)
    }
    return httpCode to resp.toString()
  }

  private fun copyOrMoveFileToSaf(
    context: Context,
    srcVol: StorageVolumeInfo,
    srcRel: String,
    dstTree: Uri,
    dstDirRel: String,
    isCopy: Boolean,
  ): Boolean {
    val srcFile = StorageVolumeRegistry.resolveSafeTarget(srcVol, srcRel) ?: return false
    if (!srcFile.exists()) return false
    val ok = copyLocalFileTreeToSaf(context, srcFile, dstTree, dstDirRel)
    if (ok && !isCopy) {
      srcFile.deleteRecursively()
    }
    return ok
  }

  private fun copyLocalFileTreeToSaf(
    context: Context,
    src: File,
    dstTree: Uri,
    dstDirRel: String,
  ): Boolean {
    return if (src.isDirectory) {
      val subDir = joinRel(dstDirRel, src.name)
      if (ensureDirectoryPath(context, dstTree, subDir) == null) return false
      src.listFiles().orEmpty().all { child -> copyLocalFileTreeToSaf(context, child, dstTree, subDir) }
    } else {
      FileInputStream(src).use { fis ->
        writeFileFromStream(context, dstTree, dstDirRel, src.name, fis) != null
      }
    }
  }

  private fun copyOrMoveSafToFile(
    context: Context,
    srcTree: Uri,
    srcRel: String,
    dstVol: StorageVolumeInfo,
    dstDirRel: String,
    isCopy: Boolean,
  ): Boolean {
    val srcEntry = resolveDocument(context, srcTree, srcRel) ?: return false
    val dstDir = StorageVolumeRegistry.resolveSafeTarget(dstVol, dstDirRel) ?: return false
    if (!dstDir.exists() && !dstDir.mkdirs()) return false
    val ok = copySafEntryToLocal(context, srcTree, srcEntry, dstDir)
    if (ok && !isCopy) {
      runCatching { DocumentsContract.deleteDocument(context.contentResolver, srcEntry.docUri) }
    }
    return ok
  }

  private fun copySafEntryToLocal(
    context: Context,
    srcTree: Uri,
    entry: SafDocEntry,
    dstDir: File,
  ): Boolean {
    return if (entry.isDirectory) {
      val targetDir = File(dstDir, sanitizeFileName(entry.name))
      if (!targetDir.exists() && !targetDir.mkdirs()) return false
      listChildren(context, srcTree, entry.docId, "").all { child ->
        copySafEntryToLocal(context, srcTree, child, targetDir)
      }
    } else {
      val existingNames = dstDir.list()?.toSet().orEmpty()
      val finalName = makeUniqueName(sanitizeFileName(entry.name).ifBlank { "file" }, existingNames)
      val outFile = File(dstDir, finalName)
      runCatching {
        context.contentResolver.openInputStream(entry.docUri)?.use { input ->
          FileOutputStream(outFile).use { output ->
            input.copyTo(output, BUFFER_SIZE)
          }
          true
        } ?: false
      }.getOrDefault(false)
    }
  }

  private fun copyOrMoveSafToSaf(
    context: Context,
    srcTree: Uri,
    srcRel: String,
    dstTree: Uri,
    dstDirRel: String,
    isCopy: Boolean,
  ): Boolean {
    val srcEntry = resolveDocument(context, srcTree, srcRel) ?: return false
    val ok = copySafEntryToSaf(context, srcTree, srcEntry, dstTree, dstDirRel)
    if (ok && !isCopy) {
      runCatching { DocumentsContract.deleteDocument(context.contentResolver, srcEntry.docUri) }
    }
    return ok
  }

  private fun copySafEntryToSaf(
    context: Context,
    srcTree: Uri,
    entry: SafDocEntry,
    dstTree: Uri,
    dstDirRel: String,
  ): Boolean {
    return if (entry.isDirectory) {
      val subDir = joinRel(dstDirRel, entry.name)
      if (ensureDirectoryPath(context, dstTree, subDir) == null) return false
      listChildren(context, srcTree, entry.docId, "").all { child ->
        copySafEntryToSaf(context, srcTree, child, dstTree, subDir)
      }
    } else {
      runCatching {
        context.contentResolver.openInputStream(entry.docUri)?.use { input ->
          writeFileFromStream(context, dstTree, dstDirRel, entry.name, input) != null
        } ?: false
      }.getOrDefault(false)
    }
  }

  /**
   * Move or copy one or more paths across SAF and/or direct-File drives with byte progress,
   * identical/collision conflict prompts, and structured failure reasons.
   */
  fun transferTargetsDetailed(
    context: Context,
    srcVol: StorageVolumeInfo,
    dstVol: StorageVolumeInfo,
    destDirRel: String,
    paths: List<String>,
    isCopy: Boolean,
    onProgress: (StorageOperations.TransferProgressUpdate) -> Unit = {},
    resolveConflict: (StorageOperations.TransferConflictPrompt) -> StorageOperations.TransferConflictAction = {
      StorageOperations.TransferConflictAction.SKIP
    },
  ): StorageOperations.DetailedTransferResult {
    val srcSaf = if (srcVol.hasSafGrant && srcVol.accessSource == "saf") srcVol.treeUri?.let { Uri.parse(it) } else null
    val dstSaf = if (dstVol.hasSafGrant && dstVol.accessSource == "saf") dstVol.treeUri?.let { Uri.parse(it) } else null

    if (srcSaf == null && dstSaf == null) {
      val dstDir = StorageVolumeRegistry.resolveSafeTarget(dstVol, destDirRel)
      return StorageOperations.transferTargetsDetailed(
        sourceRootDir = srcVol.rootDir,
        destRootDir = dstVol.rootDir,
        resolveSourceSafe = { rel -> StorageVolumeRegistry.resolveSafeTarget(srcVol, rel) },
        destDir = dstDir,
        paths = paths,
        sourceDriveId = srcVol.id,
        destDriveId = dstVol.id,
        sourceLabel = srcVol.label,
        destLabel = dstVol.label,
        isCopy = isCopy,
        onProgress = onProgress,
        resolveConflict = resolveConflict,
      )
    }

    val verb = if (isCopy) "copy" else "move"
    val verbCap = if (isCopy) "Copy" else "Move"
    val cleanPaths = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val cleanDestDir = normalizeRelPath(destDirRel)
    val sameDrive = srcVol.id.equals(dstVol.id, ignoreCase = true)

    if (cleanPaths.isEmpty()) {
      return StorageOperations.DetailedTransferResult(
        isCopy = isCopy,
        ok = false,
        cancelled = false,
        succeededCount = 0,
        overwrittenCount = 0,
        skippedCount = 0,
        failedCount = 1,
        bytesTransferred = 0L,
        destLabel = dstVol.label,
        destPath = cleanDestDir,
        failures = listOf(StorageOperations.TransferFailureItem("", "", "${dstVol.label}:$cleanDestDir", "No files or folders selected to $verb.")),
        summaryMessage = "No files or folders selected to $verb.",
      )
    }

    if (sanitizeSegments(destDirRel) == null) {
      return StorageOperations.DetailedTransferResult(
        isCopy = isCopy,
        ok = false,
        cancelled = false,
        succeededCount = 0,
        overwrittenCount = 0,
        skippedCount = 0,
        failedCount = cleanPaths.size,
        bytesTransferred = 0L,
        destLabel = dstVol.label,
        destPath = cleanDestDir,
        failures = cleanPaths.map { rel ->
          StorageOperations.TransferFailureItem(
            name = rel.substringAfterLast('/').ifBlank { rel },
            sourcePath = "${srcVol.label}:$rel",
            destPath = "${dstVol.label}:$cleanDestDir",
            reason = "Invalid destination folder path.",
          )
        },
        summaryMessage = "$verbCap failed: invalid destination folder path.",
      )
    }

    val dstSafRootDoc =
      if (dstSaf != null) {
        ensureDirectoryPath(context, dstSaf, cleanDestDir)
          ?: return StorageOperations.DetailedTransferResult(
            isCopy = isCopy,
            ok = false,
            cancelled = false,
            succeededCount = 0,
            overwrittenCount = 0,
            skippedCount = 0,
            failedCount = cleanPaths.size,
            bytesTransferred = 0L,
            destLabel = dstVol.label,
            destPath = cleanDestDir,
            failures = cleanPaths.map { rel ->
              StorageOperations.TransferFailureItem(
                name = rel.substringAfterLast('/').ifBlank { rel },
                sourcePath = "${srcVol.label}:$rel",
                destPath = "${dstVol.label}:$cleanDestDir",
                reason = "Destination folder on '${dstVol.label}' is read-only or permission expired.",
              )
            },
            summaryMessage = "$verbCap failed: destination folder on '${dstVol.label}' is read-only or inaccessible.",
          )
      } else {
        null
      }

    val dstLocalDir =
      if (dstSaf == null) {
        val dir = StorageVolumeRegistry.resolveSafeTarget(dstVol, cleanDestDir)
        if (dir == null || (!dir.exists() && !dir.mkdirs()) || !dir.isDirectory || !dir.canWrite()) {
          val reason =
            when {
              dir == null -> "Destination path is outside allowed storage root."
              !dir.exists() || !dir.isDirectory -> "Destination folder does not exist."
              else -> "Destination drive '${dstVol.label}' is read-only."
            }
          return StorageOperations.DetailedTransferResult(
            isCopy = isCopy,
            ok = false,
            cancelled = false,
            succeededCount = 0,
            overwrittenCount = 0,
            skippedCount = 0,
            failedCount = cleanPaths.size,
            bytesTransferred = 0L,
            destLabel = dstVol.label,
            destPath = cleanDestDir,
            failures = cleanPaths.map { rel ->
              StorageOperations.TransferFailureItem(
                name = rel.substringAfterLast('/').ifBlank { rel },
                sourcePath = "${srcVol.label}:$rel",
                destPath = "${dstVol.label}:$cleanDestDir",
                reason = reason,
              )
            },
            summaryMessage = "$verbCap failed: $reason",
          )
        }
        dir
      } else {
        null
      }

    val normalizedItems = cleanPaths.map { raw -> raw to normalizeRelPath(raw) }
    val itemSizes =
      normalizedItems.map { (raw, cleanRel) ->
        if (sanitizeSegments(raw) == null || cleanRel == "/") 0L
        else if (srcSaf != null) {
          val entry = resolveDocument(context, srcSaf, cleanRel)
          if (entry != null) computeSafTreeBytes(context, srcSaf, entry) else 0L
        } else {
          val f = StorageVolumeRegistry.resolveSafeTarget(srcVol, cleanRel)
          if (f != null && f.exists()) StorageOperations.computeFileTreeBytes(f) else 0L
        }
      }
    val totalBytes = itemSizes.sum().coerceAtLeast(0L)
    val totalItems = normalizedItems.size

    var bytesTransferred = 0L
    var lastEmitMs = 0L
    var succeededCount = 0
    var overwrittenCount = 0
    var skippedCount = 0
    var cancelled = false
    val failures = ArrayList<StorageOperations.TransferFailureItem>()

    fun emitProgress(
      itemIndex: Int,
      fileName: String,
      srcDisp: String,
      dstDisp: String,
      currentBytes: Long,
      force: Boolean = false,
    ) {
      val now = System.currentTimeMillis()
      if (!force && (now - lastEmitMs) < 60L) return
      lastEmitMs = now
      val pct =
        if (totalBytes > 0L) {
          ((currentBytes.coerceAtMost(totalBytes) * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
          ((itemIndex * 100) / totalItems.coerceAtLeast(1)).coerceIn(0, 100)
        }
      onProgress(
        StorageOperations.TransferProgressUpdate(
          isCopy = isCopy,
          currentFileName = fileName,
          currentSourcePath = srcDisp,
          currentDestPath = dstDisp,
          currentItemIndex = itemIndex.coerceIn(1, totalItems),
          totalItems = totalItems,
          bytesTransferred = currentBytes.coerceAtMost(totalBytes),
          totalBytes = totalBytes,
          percent = pct,
        ),
      )
    }

    for ((idx, pair) in normalizedItems.withIndex()) {
      val (rawPath, cleanRel) = pair
      val itemNum = idx + 1
      val fallbackName = cleanRel.substringAfterLast('/').ifBlank { rawPath }
      val itemSize = itemSizes[idx]
      val srcDisplay = "${srcVol.label}:$cleanRel"
      val dstItemRel = joinRel(cleanDestDir, fallbackName)
      val dstDisplay = "${dstVol.label}:$dstItemRel"

      emitProgress(itemNum, fallbackName, srcDisplay, dstDisplay, bytesTransferred, force = true)

      val parentRel =
        if (cleanRel == "/") "/"
        else cleanRel.substringBeforeLast('/').ifBlank { "/" }
      val validationError =
        when {
          sanitizeSegments(rawPath) == null -> "Invalid source path."
          cleanRel == "/" -> "Cannot $verb drive root folder."
          sameDrive && (cleanDestDir == cleanRel || cleanDestDir.startsWith("$cleanRel/")) ->
            "Cannot $verb folder '$fallbackName' into itself or a subfolder."
          sameDrive && parentRel.equals(cleanDestDir, ignoreCase = true) ->
            "__SAME_FOLDER__"
          else -> null
        }

      if (validationError == "__SAME_FOLDER__") {
        skippedCount++
        bytesTransferred += itemSize
        emitProgress(itemNum, fallbackName, srcDisplay, dstDisplay, bytesTransferred, force = true)
        continue
      }
      if (validationError != null) {
        failures.add(StorageOperations.TransferFailureItem(fallbackName, srcDisplay, dstDisplay, validationError))
        continue
      }

      try {
        when {
          srcSaf == null && dstSaf != null && dstSafRootDoc != null -> {
            val srcFile = StorageVolumeRegistry.resolveSafeTarget(srcVol, cleanRel)
              ?: throw java.io.IOException("Source path outside allowed storage root.")
            if (!srcFile.exists()) {
              throw java.io.IOException("Source item '$fallbackName' no longer exists.")
            }
            val cleanName = sanitizeFileName(srcFile.name).ifBlank { "file" }
            val existingChildren = listChildren(context, dstSaf, dstSafRootDoc.docId, cleanDestDir)
            val existing = existingChildren.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
            var shouldOverwrite = false
            if (existing != null) {
              val identical =
                !srcFile.isDirectory &&
                  !existing.isDirectory &&
                  areStreamsIdentical(
                    lenA = srcFile.length(),
                    lenB = existing.sizeBytes,
                    openA = { FileInputStream(srcFile) },
                    openB = { context.contentResolver.openInputStream(existing.docUri) },
                    modA = srcFile.lastModified(),
                    modB = existing.lastModifiedMs,
                  )
              val prompt =
                StorageOperations.TransferConflictPrompt(
                  fileName = cleanName,
                  sourcePath = srcDisplay,
                  destPath = "${dstVol.label}:${joinRel(cleanDestDir, cleanName)}",
                  isDirectory = srcFile.isDirectory || existing.isDirectory,
                  sourceSizeBytes = if (srcFile.isDirectory) itemSize else srcFile.length(),
                  destSizeBytes = existing.sizeBytes,
                  sourceModifiedMs = srcFile.lastModified(),
                  destModifiedMs = existing.lastModifiedMs,
                  isIdentical = identical,
                )
              when (resolveConflict(prompt)) {
                StorageOperations.TransferConflictAction.SKIP -> {
                  skippedCount++
                  bytesTransferred += itemSize
                  emitProgress(itemNum, cleanName, srcDisplay, dstDisplay, bytesTransferred, force = true)
                  continue
                }
                StorageOperations.TransferConflictAction.CANCEL -> {
                  cancelled = true
                  break
                }
                StorageOperations.TransferConflictAction.OVERWRITE -> {
                  if (srcFile.isDirectory != existing.isDirectory) {
                    val msg =
                      if (existing.isDirectory) "Cannot overwrite folder '${existing.name}' with a file."
                      else "Cannot overwrite file '${existing.name}' with a folder."
                    throw java.io.IOException(msg)
                  }
                  shouldOverwrite = true
                }
              }
            }

            copyLocalTreeToSafDetailed(
              context = context,
              src = srcFile,
              dstTree = dstSaf,
              dstParentDoc = dstSafRootDoc,
              dstDirRel = cleanDestDir,
              srcBaseRel = cleanRel,
              srcLabel = srcVol.label,
              dstLabel = dstVol.label,
              overwriteExisting = shouldOverwrite,
            ) { childName, childSrc, childDst, delta ->
              bytesTransferred += delta
              emitProgress(itemNum, childName, childSrc, childDst, bytesTransferred)
            }
            if (!isCopy && !srcFile.deleteRecursively()) {
              throw java.io.IOException("Copied '${srcFile.name}' to '${dstVol.label}', but could not delete original.")
            }
            succeededCount++
            if (shouldOverwrite) overwrittenCount++
            emitProgress(itemNum, cleanName, srcDisplay, dstDisplay, bytesTransferred, force = true)
          }

          srcSaf != null && dstSaf == null && dstLocalDir != null -> {
            val srcEntry = resolveDocument(context, srcSaf, cleanRel)
              ?: throw java.io.IOException("Source item '$fallbackName' no longer exists on '${srcVol.label}'.")
            val cleanName = sanitizeFileName(srcEntry.name).ifBlank { "file" }
            val targetLocal = File(dstLocalDir, cleanName)
            var shouldOverwrite = false
            if (targetLocal.exists()) {
              val identical =
                !srcEntry.isDirectory &&
                  !targetLocal.isDirectory &&
                  areStreamsIdentical(
                    lenA = srcEntry.sizeBytes,
                    lenB = targetLocal.length(),
                    openA = { context.contentResolver.openInputStream(srcEntry.docUri) },
                    openB = { FileInputStream(targetLocal) },
                    modA = srcEntry.lastModifiedMs,
                    modB = targetLocal.lastModified(),
                  )
              val prompt =
                StorageOperations.TransferConflictPrompt(
                  fileName = cleanName,
                  sourcePath = srcDisplay,
                  destPath = "${dstVol.label}:${joinRel(cleanDestDir, cleanName)}",
                  isDirectory = srcEntry.isDirectory || targetLocal.isDirectory,
                  sourceSizeBytes = if (srcEntry.isDirectory) itemSize else srcEntry.sizeBytes,
                  destSizeBytes = if (targetLocal.isDirectory) 0L else targetLocal.length(),
                  sourceModifiedMs = srcEntry.lastModifiedMs,
                  destModifiedMs = targetLocal.lastModified(),
                  isIdentical = identical,
                )
              when (resolveConflict(prompt)) {
                StorageOperations.TransferConflictAction.SKIP -> {
                  skippedCount++
                  bytesTransferred += itemSize
                  emitProgress(itemNum, cleanName, srcDisplay, dstDisplay, bytesTransferred, force = true)
                  continue
                }
                StorageOperations.TransferConflictAction.CANCEL -> {
                  cancelled = true
                  break
                }
                StorageOperations.TransferConflictAction.OVERWRITE -> {
                  if (srcEntry.isDirectory != targetLocal.isDirectory) {
                    val msg =
                      if (targetLocal.isDirectory) "Cannot overwrite folder '${targetLocal.name}' with a file."
                      else "Cannot overwrite file '${targetLocal.name}' with a folder."
                    throw java.io.IOException(msg)
                  }
                  shouldOverwrite = true
                }
              }
            }

            copySafEntryToLocalDetailed(
              context = context,
              srcTree = srcSaf,
              entry = srcEntry,
              dstDir = dstLocalDir,
              srcBaseRel = cleanRel,
              dstBaseRel = cleanDestDir,
              srcLabel = srcVol.label,
              dstLabel = dstVol.label,
              overwriteExisting = shouldOverwrite,
            ) { childName, childSrc, childDst, delta ->
              bytesTransferred += delta
              emitProgress(itemNum, childName, childSrc, childDst, bytesTransferred)
            }
            if (!isCopy) {
              val deleted = runCatching { DocumentsContract.deleteDocument(context.contentResolver, srcEntry.docUri) }.getOrDefault(false)
              if (!deleted) {
                throw java.io.IOException("Copied '${srcEntry.name}', but could not delete original from '${srcVol.label}'.")
              }
            }
            succeededCount++
            if (shouldOverwrite) overwrittenCount++
            emitProgress(itemNum, cleanName, srcDisplay, dstDisplay, bytesTransferred, force = true)
          }

          srcSaf != null && dstSaf != null && dstSafRootDoc != null -> {
            val srcEntry = resolveDocument(context, srcSaf, cleanRel)
              ?: throw java.io.IOException("Source item '$fallbackName' no longer exists on '${srcVol.label}'.")
            val cleanName = sanitizeFileName(srcEntry.name).ifBlank { "file" }
            val existingChildren = listChildren(context, dstSaf, dstSafRootDoc.docId, cleanDestDir)
            val existing = existingChildren.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
            var shouldOverwrite = false
            if (existing != null) {
              val identical =
                !srcEntry.isDirectory &&
                  !existing.isDirectory &&
                  areStreamsIdentical(
                    lenA = srcEntry.sizeBytes,
                    lenB = existing.sizeBytes,
                    openA = { context.contentResolver.openInputStream(srcEntry.docUri) },
                    openB = { context.contentResolver.openInputStream(existing.docUri) },
                    modA = srcEntry.lastModifiedMs,
                    modB = existing.lastModifiedMs,
                  )
              val prompt =
                StorageOperations.TransferConflictPrompt(
                  fileName = cleanName,
                  sourcePath = srcDisplay,
                  destPath = "${dstVol.label}:${joinRel(cleanDestDir, cleanName)}",
                  isDirectory = srcEntry.isDirectory || existing.isDirectory,
                  sourceSizeBytes = if (srcEntry.isDirectory) itemSize else srcEntry.sizeBytes,
                  destSizeBytes = existing.sizeBytes,
                  sourceModifiedMs = srcEntry.lastModifiedMs,
                  destModifiedMs = existing.lastModifiedMs,
                  isIdentical = identical,
                )
              when (resolveConflict(prompt)) {
                StorageOperations.TransferConflictAction.SKIP -> {
                  skippedCount++
                  bytesTransferred += itemSize
                  emitProgress(itemNum, cleanName, srcDisplay, dstDisplay, bytesTransferred, force = true)
                  continue
                }
                StorageOperations.TransferConflictAction.CANCEL -> {
                  cancelled = true
                  break
                }
                StorageOperations.TransferConflictAction.OVERWRITE -> {
                  if (srcEntry.isDirectory != existing.isDirectory) {
                    val msg =
                      if (existing.isDirectory) "Cannot overwrite folder '${existing.name}' with a file."
                      else "Cannot overwrite file '${existing.name}' with a folder."
                    throw java.io.IOException(msg)
                  }
                  shouldOverwrite = true
                }
              }
            }

            copySafEntryToSafDetailed(
              context = context,
              srcTree = srcSaf,
              entry = srcEntry,
              dstTree = dstSaf,
              dstParentDoc = dstSafRootDoc,
              dstDirRel = cleanDestDir,
              srcBaseRel = cleanRel,
              srcLabel = srcVol.label,
              dstLabel = dstVol.label,
              overwriteExisting = shouldOverwrite,
            ) { childName, childSrc, childDst, delta ->
              bytesTransferred += delta
              emitProgress(itemNum, childName, childSrc, childDst, bytesTransferred)
            }
            if (!isCopy) {
              val deleted = runCatching { DocumentsContract.deleteDocument(context.contentResolver, srcEntry.docUri) }.getOrDefault(false)
              if (!deleted) {
                throw java.io.IOException("Copied '${srcEntry.name}', but could not delete original from '${srcVol.label}'.")
              }
            }
            succeededCount++
            if (shouldOverwrite) overwrittenCount++
            emitProgress(itemNum, cleanName, srcDisplay, dstDisplay, bytesTransferred, force = true)
          }

          else -> throw java.io.IOException("Unsupported drive transfer combination.")
        }
      } catch (e: java.io.IOException) {
        failures.add(
          StorageOperations.TransferFailureItem(
            name = fallbackName,
            sourcePath = srcDisplay,
            destPath = dstDisplay,
            reason = e.message?.takeIf { it.isNotBlank() } ?: "$verbCap failed for '$fallbackName'.",
          ),
        )
      } catch (e: SecurityException) {
        failures.add(
          StorageOperations.TransferFailureItem(
            name = fallbackName,
            sourcePath = srcDisplay,
            destPath = dstDisplay,
            reason = e.message?.takeIf { it.isNotBlank() } ?: "Storage permission denied while accessing '$fallbackName'.",
          ),
        )
      }
    }

    if (!cancelled && failures.isEmpty()) {
      val lastRel = normalizedItems.last().second
      val lastName = lastRel.substringAfterLast('/').ifBlank { lastRel }
      emitProgress(totalItems, lastName, "${srcVol.label}:$lastRel", "${dstVol.label}:$cleanDestDir", totalBytes, force = true)
    }

    val summary =
      StorageOperations.buildDetailedTransferSummary(
        isCopy = isCopy,
        cancelled = cancelled,
        succeededCount = succeededCount,
        overwrittenCount = overwrittenCount,
        skippedCount = skippedCount,
        failures = failures,
        destLabel = dstVol.label,
        destPath = cleanDestDir,
      )
    return StorageOperations.DetailedTransferResult(
      isCopy = isCopy,
      ok = failures.isEmpty() && !cancelled,
      cancelled = cancelled,
      succeededCount = succeededCount,
      overwrittenCount = overwrittenCount,
      skippedCount = skippedCount,
      failedCount = failures.size,
      bytesTransferred = bytesTransferred,
      destLabel = dstVol.label,
      destPath = cleanDestDir,
      failures = failures,
      summaryMessage = summary,
    )
  }

  private fun computeSafTreeBytes(
    context: Context,
    treeUri: Uri,
    entry: SafDocEntry,
  ): Long {
    if (!entry.isDirectory) return entry.sizeBytes.coerceAtLeast(0L)
    var total = 0L
    val stack = ArrayDeque<SafDocEntry>()
    stack.addLast(entry)
    while (stack.isNotEmpty()) {
      val cur = stack.removeLast()
      for (child in listChildren(context, treeUri, cur.docId, "")) {
        if (child.isDirectory) stack.addLast(child)
        else total += child.sizeBytes.coerceAtLeast(0L)
      }
    }
    return total
  }

  private fun areStreamsIdentical(
    lenA: Long,
    lenB: Long,
    openA: () -> InputStream?,
    openB: () -> InputStream?,
    modA: Long,
    modB: Long,
  ): Boolean {
    if (lenA != lenB) return false
    if (lenA <= 4L * 1024L * 1024L) {
      val bufA = ByteArray(32 * 1024)
      val bufB = ByteArray(32 * 1024)
      return runCatching {
        openA()?.use { inA ->
          openB()?.use { inB ->
            while (true) {
              val nA = inA.read(bufA)
              val nB = inB.read(bufB)
              if (nA != nB) return@use false
              if (nA <= 0) return@use true
              for (i in 0 until nA) {
                if (bufA[i] != bufB[i]) return@use false
              }
            }
            false
          }
        } ?: false
      }.getOrDefault(false)
    }
    return modA > 0L && modB > 0L && kotlin.math.abs(modA - modB) <= 2000L
  }

  private fun writeFileToSafExact(
    context: Context,
    treeUri: Uri,
    parentDoc: SafDocEntry,
    parentRel: String,
    fileNameRaw: String,
    input: InputStream,
    expectedLength: Long,
    overwriteExisting: Boolean,
    onDelta: (Long) -> Unit,
  ) {
    val cleanName = sanitizeFileName(fileNameRaw)
    if (cleanName.isEmpty()) throw java.io.IOException("Invalid file name '$fileNameRaw'.")
    val existing = listChildren(context, treeUri, parentDoc.docId, parentRel)
      .firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
    if (existing != null) {
      if (!overwriteExisting) {
        throw java.io.IOException("'$cleanName' already exists in destination folder.")
      }
      if (existing.isDirectory) {
        throw java.io.IOException("Cannot overwrite folder '${existing.name}' with a file.")
      }
      val deleted = runCatching { DocumentsContract.deleteDocument(context.contentResolver, existing.docUri) }.getOrDefault(false)
      if (!deleted) {
        throw java.io.IOException("Could not overwrite existing '$cleanName' on destination drive.")
      }
    }
    val mime = guessMime(cleanName)
    val createdUri =
      runCatching {
        DocumentsContract.createDocument(context.contentResolver, parentDoc.docUri, mime, cleanName)
      }.getOrNull() ?: throw java.io.IOException("Could not create '$cleanName' on destination drive.")

    var copied = 0L
    try {
      val out = context.contentResolver.openOutputStream(createdUri, "w")
        ?: throw java.io.IOException("Could not open write stream for '$cleanName'.")
      out.use { output ->
        val buf = ByteArray(BUFFER_SIZE)
        while (true) {
          val n = input.read(buf)
          if (n <= 0) break
          output.write(buf, 0, n)
          copied += n.toLong()
          onDelta(n.toLong())
        }
        output.flush()
      }
      if (expectedLength >= 0L && copied != expectedLength) {
        throw java.io.IOException("Incomplete write for '$cleanName' ($copied of $expectedLength bytes).")
      }
    } catch (t: Throwable) {
      runCatching { DocumentsContract.deleteDocument(context.contentResolver, createdUri) }
      if (t is java.io.IOException) throw t
      if (t is SecurityException) throw t
      throw java.io.IOException(t.message ?: "Failed writing '$cleanName' to destination drive.", t)
    }
  }

  private fun copyLocalTreeToSafDetailed(
    context: Context,
    src: File,
    dstTree: Uri,
    dstParentDoc: SafDocEntry,
    dstDirRel: String,
    srcBaseRel: String,
    srcLabel: String,
    dstLabel: String,
    overwriteExisting: Boolean,
    onProgress: (childName: String, srcDisp: String, dstDisp: String, deltaBytes: Long) -> Unit,
  ) {
    if (src.isDirectory) {
      val cleanName = sanitizeFileName(src.name).ifBlank { "folder" }
      val subRel = joinRel(dstDirRel, cleanName)
      val subDoc = ensureDirectoryPath(context, dstTree, subRel)
        ?: throw java.io.IOException("Could not create folder '$cleanName' on destination drive.")
      val children = src.listFiles() ?: throw java.io.IOException("Could not read folder '${src.name}'.")
      for (child in children) {
        val childSrcRel = joinRel(srcBaseRel, child.name)
        copyLocalTreeToSafDetailed(
          context = context,
          src = child,
          dstTree = dstTree,
          dstParentDoc = subDoc,
          dstDirRel = subRel,
          srcBaseRel = childSrcRel,
          srcLabel = srcLabel,
          dstLabel = dstLabel,
          overwriteExisting = overwriteExisting,
          onProgress = onProgress,
        )
      }
    } else {
      val cleanName = sanitizeFileName(src.name).ifBlank { "file" }
      val srcDisp = "$srcLabel:$srcBaseRel"
      val dstDisp = "$dstLabel:${joinRel(dstDirRel, cleanName)}"
      FileInputStream(src).use { fis ->
        writeFileToSafExact(
          context = context,
          treeUri = dstTree,
          parentDoc = dstParentDoc,
          parentRel = dstDirRel,
          fileNameRaw = cleanName,
          input = fis,
          expectedLength = src.length(),
          overwriteExisting = overwriteExisting,
        ) { delta ->
          onProgress(cleanName, srcDisp, dstDisp, delta)
        }
      }
    }
  }

  private fun copySafEntryToLocalDetailed(
    context: Context,
    srcTree: Uri,
    entry: SafDocEntry,
    dstDir: File,
    srcBaseRel: String,
    dstBaseRel: String,
    srcLabel: String,
    dstLabel: String,
    overwriteExisting: Boolean,
    onProgress: (childName: String, srcDisp: String, dstDisp: String, deltaBytes: Long) -> Unit,
  ) {
    val cleanName = sanitizeFileName(entry.name).ifBlank { "file" }
    if (entry.isDirectory) {
      val targetDir = File(dstDir, cleanName)
      if (!targetDir.exists() && !targetDir.mkdirs()) {
        throw java.io.IOException("Could not create folder '$cleanName' on destination drive.")
      }
      if (targetDir.exists() && !targetDir.isDirectory) {
        throw java.io.IOException("Cannot overwrite file '$cleanName' with a folder.")
      }
      val nextDstRel = joinRel(dstBaseRel, cleanName)
      for (child in listChildren(context, srcTree, entry.docId, "")) {
        copySafEntryToLocalDetailed(
          context = context,
          srcTree = srcTree,
          entry = child,
          dstDir = targetDir,
          srcBaseRel = joinRel(srcBaseRel, child.name),
          dstBaseRel = nextDstRel,
          srcLabel = srcLabel,
          dstLabel = dstLabel,
          overwriteExisting = overwriteExisting,
          onProgress = onProgress,
        )
      }
    } else {
      val outFile = File(dstDir, cleanName)
      if (outFile.exists()) {
        if (!overwriteExisting) {
          throw java.io.IOException("'$cleanName' already exists in destination folder.")
        }
        if (outFile.isDirectory) {
          throw java.io.IOException("Cannot overwrite folder '$cleanName' with a file.")
        }
      }
      val stageFile =
        if (overwriteExisting && outFile.exists()) {
          File(dstDir, ".lfb_over_${System.nanoTime()}_$cleanName")
        } else {
          outFile
        }
      val srcDisp = "$srcLabel:$srcBaseRel"
      val dstDisp = "$dstLabel:${joinRel(dstBaseRel, cleanName)}"
      var copied = 0L
      try {
        val input = context.contentResolver.openInputStream(entry.docUri)
          ?: throw java.io.IOException("Could not open '$cleanName' from source drive.")
        input.use { inStream ->
          FileOutputStream(stageFile).use { output ->
            val buf = ByteArray(BUFFER_SIZE)
            while (true) {
              val n = inStream.read(buf)
              if (n <= 0) break
              output.write(buf, 0, n)
              copied += n.toLong()
              onProgress(cleanName, srcDisp, dstDisp, n.toLong())
            }
            output.fd.sync()
          }
        }
        if (entry.sizeBytes > 0L && copied != entry.sizeBytes) {
          throw java.io.IOException("Integrity check failed for '$cleanName' ($copied of ${entry.sizeBytes} bytes).")
        }
        if (stageFile != outFile) {
          if (outFile.exists() && !outFile.delete()) {
            throw java.io.IOException("Could not overwrite existing '$cleanName'.")
          }
          if (!stageFile.renameTo(outFile)) {
            throw java.io.IOException("Could not finalize overwrite for '$cleanName'.")
          }
        }
      } catch (t: Throwable) {
        runCatching { stageFile.delete() }
        if (t is java.io.IOException) throw t
        if (t is SecurityException) throw t
        throw java.io.IOException(t.message ?: "Failed copying '$cleanName'.", t)
      }
    }
  }

  private fun copySafEntryToSafDetailed(
    context: Context,
    srcTree: Uri,
    entry: SafDocEntry,
    dstTree: Uri,
    dstParentDoc: SafDocEntry,
    dstDirRel: String,
    srcBaseRel: String,
    srcLabel: String,
    dstLabel: String,
    overwriteExisting: Boolean,
    onProgress: (childName: String, srcDisp: String, dstDisp: String, deltaBytes: Long) -> Unit,
  ) {
    val cleanName = sanitizeFileName(entry.name).ifBlank { "file" }
    if (entry.isDirectory) {
      val subRel = joinRel(dstDirRel, cleanName)
      val subDoc = ensureDirectoryPath(context, dstTree, subRel)
        ?: throw java.io.IOException("Could not create folder '$cleanName' on destination drive.")
      for (child in listChildren(context, srcTree, entry.docId, "")) {
        copySafEntryToSafDetailed(
          context = context,
          srcTree = srcTree,
          entry = child,
          dstTree = dstTree,
          dstParentDoc = subDoc,
          dstDirRel = subRel,
          srcBaseRel = joinRel(srcBaseRel, child.name),
          srcLabel = srcLabel,
          dstLabel = dstLabel,
          overwriteExisting = overwriteExisting,
          onProgress = onProgress,
        )
      }
    } else {
      val srcDisp = "$srcLabel:$srcBaseRel"
      val dstDisp = "$dstLabel:${joinRel(dstDirRel, cleanName)}"
      val input = context.contentResolver.openInputStream(entry.docUri)
        ?: throw java.io.IOException("Could not open '$cleanName' from source drive.")
      input.use { inStream ->
        writeFileToSafExact(
          context = context,
          treeUri = dstTree,
          parentDoc = dstParentDoc,
          parentRel = dstDirRel,
          fileNameRaw = cleanName,
          input = inStream,
          expectedLength = if (entry.sizeBytes > 0L) entry.sizeBytes else -1L,
          overwriteExisting = overwriteExisting,
        ) { delta ->
          onProgress(cleanName, srcDisp, dstDisp, delta)
        }
      }
    }
  }

  internal fun listChildren(
    context: Context,
    treeUri: Uri,
    parentDocId: String,
    parentRelPrefix: String,
  ): List<SafDocEntry> {
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val result = ArrayList<SafDocEntry>()
    runCatching {
      context.contentResolver.query(childrenUri, DOC_PROJECTION, null, null, null)?.use { c ->
        val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        while (c.moveToNext()) {
          val docId = if (idIdx >= 0) c.getString(idIdx).orEmpty() else continue
          val name = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else ""
          if (name.isEmpty()) continue
          val mime = if (mimeIdx >= 0) c.getString(mimeIdx).orEmpty() else ""
          val isDir = mime == DIR_MIME
          val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx).coerceAtLeast(0L) else 0L
          val mod = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
          val rel =
            if (parentRelPrefix.isEmpty() || parentRelPrefix == "/") "/$name"
            else "$parentRelPrefix/$name"
          result.add(
            SafDocEntry(
              docId = docId,
              docUri = docUri,
              name = name,
              relPath = rel,
              isDirectory = isDir,
              sizeBytes = size,
              lastModifiedMs = mod,
              mimeType = if (isDir) DIR_MIME else mime.ifBlank { guessMime(name) },
            )
          )
        }
      }
    }.onFailure { err ->
      Log.w(TAG, "Failed to list SAF children for $parentDocId", err)
    }
    return result
  }

  private fun queryDocumentMeta(
    context: Context,
    docUri: Uri,
    docId: String,
    relPath: String,
  ): SafDocEntry? {
    return runCatching {
      context.contentResolver.query(docUri, DOC_PROJECTION, null, null, null)?.use { c ->
        if (!c.moveToFirst()) return@use null
        val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        val name = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else ""
        val mime = if (mimeIdx >= 0) c.getString(mimeIdx).orEmpty() else DIR_MIME
        val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx).coerceAtLeast(0L) else 0L
        val mod = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L
        SafDocEntry(
          docId = docId,
          docUri = docUri,
          name = name,
          relPath = relPath,
          isDirectory = mime == DIR_MIME,
          sizeBytes = size,
          lastModifiedMs = mod,
          mimeType = mime,
        )
      }
    }.getOrNull()
  }

  private fun loadRawGrants(context: Context): List<SafDriveGrant> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_GRANTS_JSON, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val uri = o.optString("treeUri").trim()
          if (uri.isEmpty()) continue
          add(
            SafDriveGrant(
              driveId = o.optString("driveId"),
              uuid = o.optString("uuid"),
              label = o.optString("label", "External Drive"),
              treeUri = uri,
              writable = o.optBoolean("writable", false),
              grantedAtMs = o.optLong("grantedAtMs", 0L),
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun persistGrants(context: Context, grants: List<SafDriveGrant>) {
    val arr = JSONArray()
    for (g in grants) {
      arr.put(
        JSONObject()
          .put("driveId", g.driveId)
          .put("uuid", g.uuid)
          .put("label", g.label)
          .put("treeUri", g.treeUri)
          .put("writable", g.writable)
          .put("grantedAtMs", g.grantedAtMs)
      )
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_GRANTS_JSON, arr.toString())
      .apply()
  }

  private fun extractUuidFromVolume(volume: StorageVolumeInfo): String? {
    val name = volume.rootDir.name.trim()
    if (name.matches(Regex("^[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}$"))) return name
    val match = Regex("([0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})").find(volume.id)
    return match?.groupValues?.getOrNull(1)?.uppercase(Locale.US)
  }

  private fun parseUuidFromTreeDocId(docId: String): String {
    val colon = docId.indexOf(':')
    val prefix = if (colon > 0) docId.substring(0, colon) else ""
    return if (prefix.equals("primary", ignoreCase = true)) "" else prefix.uppercase(Locale.US)
  }

  private fun buildSafDriveId(isUsb: Boolean, uuid: String, fallback: String): String {
    val prefix = if (isUsb) "usb" else "sd"
    val raw = (uuid.ifBlank { fallback }).lowercase(Locale.US)
    val slug = raw.replace(Regex("[^a-z0-9]+"), "-").trim('-').take(24).ifEmpty { "saf" }
    return "$prefix-$slug"
  }

  private fun sanitizeSegments(raw: String): List<String>? {
    val clean = raw.trim().replace('\\', '/')
    if (clean.isEmpty() || clean == "/") return emptyList()
    val out = ArrayList<String>()
    for (part in clean.split('/')) {
      val seg = part.trim()
      if (seg.isEmpty() || seg == ".") continue
      if (seg == "..") return null
      out.add(seg)
    }
    return out
  }

  private fun normalizeRelPath(raw: String): String {
    val segs = sanitizeSegments(raw) ?: return "/"
    return if (segs.isEmpty()) "/" else "/" + segs.joinToString("/")
  }

  private fun joinRel(base: String, child: String): String {
    val b = normalizeRelPath(base)
    val c = child.trim().trim('/')
    return if (b == "/") "/$c" else "$b/$c"
  }

  private fun sanitizeFileName(raw: String): String {
    val trimmed = raw.trim().replace('/', '_').replace('\\', '_')
    return if (trimmed == "." || trimmed == "..") "" else trimmed
  }

  private fun makeUniqueName(desired: String, existing: Set<String>): String {
    if (existing.none { it.equals(desired, ignoreCase = true) }) return desired
    val dot = desired.lastIndexOf('.')
    val stem = if (dot > 0) desired.substring(0, dot) else desired
    val ext = if (dot > 0) desired.substring(dot) else ""
    var i = 1
    while (existing.any { it.equals("$stem ($i)$ext", ignoreCase = true) }) {
      i++
    }
    return "$stem ($i)$ext"
  }

  private fun classifyKind(name: String, mime: String): String {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return when {
      mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "avi", "m4v", "webm", "3gp") -> "video"
      mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "wav", "flac", "aac", "ogg", "opus") -> "audio"
      mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp") -> "image"
      ext == "pdf" -> "pdf"
      mime.startsWith("text/") || ext in setOf("txt", "md", "log", "csv", "json", "xml", "kt", "java", "py", "js", "html", "css", "yml", "yaml", "srt", "vtt") -> "code"
      ext in setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "rtf") -> "doc"
      ext == "apk" -> "apk"
      ext in setOf("zip", "rar", "7z", "tar", "gz") -> "archive"
      else -> "file"
    }
  }

  private fun guessMime(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return when (ext) {
      "mp4", "m4v" -> "video/mp4"
      "mov" -> "video/quicktime"
      "webm" -> "video/webm"
      "mkv" -> "video/x-matroska"
      "3gp" -> "video/3gpp"
      "avi" -> "video/x-msvideo"
      "mp3" -> "audio/mpeg"
      "m4a", "m4b", "aac" -> "audio/mp4"
      "wav" -> "audio/wav"
      "ogg", "oga" -> "audio/ogg"
      "opus" -> "audio/opus"
      "flac" -> "audio/flac"
      "jpg", "jpeg" -> "image/jpeg"
      "png" -> "image/png"
      "gif" -> "image/gif"
      "bmp" -> "image/bmp"
      "webp" -> "image/webp"
      "svg" -> "image/svg+xml"
      "avif" -> "image/avif"
      "heic", "heif" -> "image/heic"
      else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }
  }

  private fun parseByteRange(header: String?, totalLength: Long): Pair<Long, Long>? {
    if (header.isNullOrBlank() || totalLength <= 0L) return null
    val trimmed = header.trim()
    if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
    val spec = trimmed.substring(6).substringBefore(',').trim()
    val dash = spec.indexOf('-')
    if (dash < 0) return null
    val startStr = spec.substring(0, dash).trim()
    val endStr = spec.substring(dash + 1).trim()
    return when {
      startStr.isEmpty() && endStr.isNotEmpty() -> {
        val suffix = endStr.toLongOrNull() ?: return null
        if (suffix <= 0L) return null
        val start = (totalLength - suffix).coerceAtLeast(0L)
        start to (totalLength - 1L)
      }
      startStr.isNotEmpty() && endStr.isEmpty() -> {
        val start = startStr.toLongOrNull() ?: return null
        if (start < 0L || start >= totalLength) return null
        start to (totalLength - 1L)
      }
      startStr.isNotEmpty() && endStr.isNotEmpty() -> {
        val start = startStr.toLongOrNull() ?: return null
        val end = endStr.toLongOrNull() ?: return null
        if (start < 0L || start >= totalLength || end < start) return null
        start to minOf(end, totalLength - 1L)
      }
      else -> null
    }
  }

  private fun writeSimpleHeaders(
    out: OutputStream,
    code: Int,
    text: String,
    contentType: String,
    length: Long,
  ) {
    writeHeaders(
      out,
      code,
      text,
      listOf("Content-Type: $contentType", "Content-Length: $length", "Connection: close"),
    )
  }

  private fun writeHeaders(
    out: OutputStream,
    code: Int,
    text: String,
    headers: List<String>,
  ) {
    val sb = StringBuilder()
    sb.append("HTTP/1.1 ").append(code).append(' ').append(text).append("\r\n")
    for (h in headers) {
      sb.append(h).append("\r\n")
    }
    sb.append("\r\n")
    out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
  }
}
