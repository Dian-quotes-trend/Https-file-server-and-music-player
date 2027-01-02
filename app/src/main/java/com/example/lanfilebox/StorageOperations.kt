package com.example.lanfilebox

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StorageOperations {

  private const val MAX_SEARCH_RESULTS = 500
  private const val STREAM_BUFFER_SIZE = 32 * 1024
  private const val PUSHBACK_BUFFER_SIZE = STREAM_BUFFER_SIZE + 512

  data class FileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val modified: String,
    val kind: String = if (isDirectory) "folder" else classifyKind(name, false),
    val hasThumb: Boolean = !isDirectory && (kind == "image" || kind == "video" || kind == "audio"),
  )

  enum class TransferConflictAction { SKIP, OVERWRITE, CANCEL }

  data class TransferConflictPrompt(
    val fileName: String,
    val sourcePath: String,
    val destPath: String,
    val isDirectory: Boolean,
    val sourceSizeBytes: Long,
    val destSizeBytes: Long,
    val sourceModifiedMs: Long,
    val destModifiedMs: Long,
    val isIdentical: Boolean,
  )

  data class TransferProgressUpdate(
    val isCopy: Boolean,
    val currentFileName: String,
    val currentSourcePath: String,
    val currentDestPath: String,
    val currentItemIndex: Int,
    val totalItems: Int,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val percent: Int,
  )

  data class TransferFailureItem(
    val name: String,
    val sourcePath: String,
    val destPath: String,
    val reason: String,
  )

  data class DetailedTransferResult(
    val isCopy: Boolean,
    val ok: Boolean,
    val cancelled: Boolean,
    val succeededCount: Int,
    val overwrittenCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val bytesTransferred: Long,
    val destLabel: String,
    val destPath: String,
    val failures: List<TransferFailureItem>,
    val summaryMessage: String,
  )

  fun toRelativeWebPath(rootDir: File, target: File): String {
    val rootPath = rootDir.canonicalFile.path
    val targetPath = target.canonicalFile.path
    if (targetPath == rootPath) return "/"
    val rel = targetPath.removePrefix(rootPath).replace(File.separatorChar, '/')
    return if (rel.startsWith("/")) rel else "/$rel"
  }

  fun toFileEntry(rootDir: File, file: File): FileEntry {
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    return FileEntry(
      name = file.name,
      path = toRelativeWebPath(rootDir, file),
      isDirectory = file.isDirectory,
      size = if (file.isDirectory) 0L else file.length(),
      modified = dateFormat.format(Date(file.lastModified())),
    )
  }

  fun listItemsJson(
    rootDir: File,
    targetDir: File,
    query: String,
    dirsOnly: Boolean = false,
  ): String {
    val items = listEntries(rootDir, targetDir, query, dirsOnly)
    return buildItemsJsonArray(items)
  }

  fun listDirectoryPayloadJson(
    rootDir: File,
    targetDir: File,
    query: String,
    dirsOnly: Boolean = false,
    driveId: String = StorageVolumeRegistry.INTERNAL_ID,
  ): String {
    val webPath = toRelativeWebPath(rootDir, targetDir)
    val itemsJson = listItemsJson(rootDir, targetDir, query, dirsOnly)
    return """{"drive":"${escapeJson(driveId)}","path":"${escapeJson(webPath)}","items":$itemsJson}"""
  }

  fun searchRecursivePayloadJson(
    rootDir: File,
    targetDir: File,
    query: String,
    driveId: String = StorageVolumeRegistry.INTERNAL_ID,
    dirsOnly: Boolean = false,
    maxResults: Int = MAX_SEARCH_RESULTS,
  ): String {
    if (!targetDir.exists() || !targetDir.isDirectory) {
      return """{"ok":false,"drive":"${escapeJson(driveId)}","path":"/","items":[],"error":"Folder not found"}"""
    }
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val results = ArrayList<FileEntry>()
    val lowerQuery = query.trim().lowercase(Locale.US)
    searchRecursive(rootDir, targetDir, lowerQuery, dateFormat, results, 0, dirsOnly)
    val trimmed = if (results.size > maxResults) results.subList(0, maxResults) else results
    val webPath = toRelativeWebPath(rootDir, targetDir)
    val itemsJson = buildItemsJsonArray(trimmed)
    return """{"ok":true,"drive":"${escapeJson(driveId)}","path":"${escapeJson(webPath)}","count":${trimmed.size},"items":$itemsJson}"""
  }

  fun listGalleryPayloadJson(
    rootDir: File,
    startDir: File,
    kindFilter: String,
    driveId: String = StorageVolumeRegistry.INTERNAL_ID,
    maxResults: Int = 300,
  ): String {
    if (!startDir.exists() || !startDir.isDirectory) {
      return """{"ok":false,"drive":"${escapeJson(driveId)}","path":"/","kind":"${escapeJson(kindFilter)}","items":[],"error":"Folder not found"}"""
    }
    val normKind = kindFilter.trim().lowercase(Locale.US)
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val collected = ArrayList<Pair<Long, FileEntry>>()

    fun matchesFilter(kind: String): Boolean {
      return when (normKind) {
        "image", "images", "photos" -> kind == "image"
        "video", "videos" -> kind == "video"
        "audio", "music" -> kind == "audio"
        else -> kind == "image" || kind == "video" || kind == "audio"
      }
    }

    fun walk(dir: File, depth: Int) {
      if (depth > 8 || collected.size >= maxResults) return
      val children = dir.listFiles() ?: return
      for (file in children) {
        if (collected.size >= maxResults) return
        val name = file.name
        if (name == ".android_secure" || name.startsWith(".")) continue
        if (file.isDirectory) {
          walk(file, depth + 1)
        } else if (file.isFile) {
          val kind = classifyKind(name, false)
          if (matchesFilter(kind)) {
            val modMs = file.lastModified()
            collected.add(
              modMs to
                FileEntry(
                  name = name,
                  path = toRelativeWebPath(rootDir, file),
                  isDirectory = false,
                  size = file.length(),
                  modified = dateFormat.format(Date(modMs)),
                ),
            )
          }
        }
      }
    }

    walk(startDir, 0)
    collected.sortByDescending { it.first }
    val items = collected.map { it.second }
    val webPath = toRelativeWebPath(rootDir, startDir)
    val itemsJson = buildItemsJsonArray(items)
    return """{"ok":true,"drive":"${escapeJson(driveId)}","path":"${escapeJson(webPath)}","kind":"${escapeJson(normKind)}","count":${items.size},"items":$itemsJson}"""
  }

  fun listEntries(
    rootDir: File,
    directory: File,
    query: String,
    dirsOnly: Boolean = false,
  ): List<FileEntry> {
    if (!directory.exists() || !directory.isDirectory) return emptyList()
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val results = ArrayList<FileEntry>()
    val cleanQuery = query.trim()

    if (cleanQuery.isEmpty()) {
      val children = directory.listFiles() ?: return emptyList()
      for (file in children) {
        if (file.name == ".android_secure" || file.name == RecycleBinManager.TRASH_DIR_NAME) continue
        if (dirsOnly && !file.isDirectory) continue
        results.add(
          FileEntry(
            name = file.name,
            path = toRelativeWebPath(rootDir, file),
            isDirectory = file.isDirectory,
            size = if (file.isDirectory) 0L else file.length(),
            modified = dateFormat.format(Date(file.lastModified())),
          )
        )
      }
    } else {
      val lowerQuery = cleanQuery.lowercase(Locale.US)
      searchRecursive(rootDir, directory, lowerQuery, dateFormat, results, 0, dirsOnly)
    }

    results.sortWith(
      Comparator { a, b ->
        if (a.isDirectory != b.isDirectory) {
          if (a.isDirectory) -1 else 1
        } else {
          a.name.lowercase(Locale.US).compareTo(b.name.lowercase(Locale.US))
        }
      }
    )
    return results
  }

  private fun searchRecursive(
    rootDir: File,
    dir: File,
    lowerQuery: String,
    dateFormat: SimpleDateFormat,
    out: MutableList<FileEntry>,
    depth: Int,
    dirsOnly: Boolean = false,
  ) {
    if (out.size >= MAX_SEARCH_RESULTS || depth > 12) return
    val children = dir.listFiles() ?: return
    for (file in children) {
      if (out.size >= MAX_SEARCH_RESULTS) return
      if (file.name == ".android_secure" || file.name == RecycleBinManager.TRASH_DIR_NAME) continue
      if ((!dirsOnly || file.isDirectory) && file.name.lowercase(Locale.US).contains(lowerQuery)) {
        out.add(
          FileEntry(
            name = file.name,
            path = toRelativeWebPath(rootDir, file),
            isDirectory = file.isDirectory,
            size = if (file.isDirectory) 0L else file.length(),
            modified = dateFormat.format(Date(file.lastModified())),
          )
        )
      }
      if (file.isDirectory) {
        searchRecursive(rootDir, file, lowerQuery, dateFormat, out, depth + 1, dirsOnly)
      }
    }
  }

  fun deleteTarget(rootDir: File, target: File?): Pair<Int, String> {
    if (target == null) {
      return 403 to """{"ok":false,"error":"Path outside allowed root directory"}"""
    }
    if (target.canonicalFile == rootDir.canonicalFile) {
      return 400 to """{"ok":false,"error":"Cannot delete root directory"}"""
    }
    if (!target.exists()) {
      return 404 to """{"ok":false,"error":"File or folder not found"}"""
    }
    val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
    return if (deleted) {
      200 to """{"ok":true}"""
    } else {
      403 to """{"ok":false,"error":"Permission denied. Grant All Files Access in LAN FileBox."}"""
    }
  }

  fun batchDelete(
    rootDir: File,
    resolveSafe: (String) -> File?,
    paths: List<String>,
  ): Pair<Int, String> {
    val cleanPaths = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (cleanPaths.isEmpty()) {
      return 400 to """{"ok":false,"error":"No items selected for deletion","deleted":0,"failed":0}"""
    }
    val canonicalRoot = rootDir.canonicalFile
    var deletedCount = 0
    var failedCount = 0
    var lastError = ""
    for (rel in cleanPaths) {
      val target = resolveSafe(rel)
      if (target == null) {
        failedCount++
        lastError = "Path outside allowed root directory"
        continue
      }
      if (target.canonicalFile == canonicalRoot) {
        failedCount++
        lastError = "Cannot delete root directory"
        continue
      }
      if (!target.exists()) {
        failedCount++
        lastError = "One or more selected items were not found"
        continue
      }
      val ok = if (target.isDirectory) target.deleteRecursively() else target.delete()
      if (ok) {
        deletedCount++
      } else {
        failedCount++
        lastError = "Permission denied deleting ${target.name}"
      }
    }
    return if (deletedCount > 0) {
      200 to
        """{"ok":true,"deleted":$deletedCount,"failed":$failedCount,"error":"${escapeJson(lastError)}"}"""
    } else {
      val code = if (lastError.contains("outside")) 403 else 400
      code to
        """{"ok":false,"deleted":0,"failed":$failedCount,"error":"${escapeJson(lastError.ifEmpty { "Unable to delete selected items" })}"}"""
    }
  }

  fun sanitizeEntryName(rawName: String): String {
    val trimmed = rawName.trim().replace("\u0000", "")
    if (
      trimmed.isEmpty() ||
        trimmed == "." ||
        trimmed == ".." ||
        trimmed.contains('/') ||
        trimmed.contains('\\')
    ) {
      return ""
    }
    return trimmed
  }

  fun createFolder(rootDir: File, parentDir: File?, folderName: String): Pair<Int, String> {
    if (parentDir == null) {
      return 403 to """{"ok":false,"error":"Path outside allowed root directory"}"""
    }
    val cleanName = sanitizeEntryName(folderName)
    if (cleanName.isEmpty()) {
      return 400 to """{"ok":false,"error":"Enter a valid folder name without slashes."}"""
    }
    if (!parentDir.exists() && !parentDir.mkdirs()) {
      return 403 to """{"ok":false,"error":"Cannot access parent folder. Grant All Files Access."}"""
    }
    if (!parentDir.isDirectory) {
      return 400 to """{"ok":false,"error":"Target parent is not a folder."}"""
    }
    val newFolder = File(parentDir, cleanName)
    if (newFolder.exists()) {
      return 409 to """{"ok":false,"error":"A file or folder named '${escapeJson(cleanName)}' already exists."}"""
    }
    return if (newFolder.mkdir()) {
      val webPath = toRelativeWebPath(rootDir, newFolder)
      200 to """{"ok":true,"name":"${escapeJson(cleanName)}","path":"${escapeJson(webPath)}"}"""
    } else {
      403 to """{"ok":false,"error":"Permission denied creating folder. Grant All Files Access."}"""
    }
  }

  fun renameTarget(rootDir: File, target: File?, newName: String): Pair<Int, String> {
    if (target == null) {
      return 403 to """{"ok":false,"error":"Path outside allowed root directory"}"""
    }
    if (target.canonicalFile == rootDir.canonicalFile) {
      return 400 to """{"ok":false,"error":"Cannot rename root directory"}"""
    }
    if (!target.exists()) {
      return 404 to """{"ok":false,"error":"File or folder not found"}"""
    }
    val cleanName = sanitizeEntryName(newName)
    if (cleanName.isEmpty()) {
      return 400 to """{"ok":false,"error":"Enter a valid name without slashes."}"""
    }
    val parent = target.parentFile
      ?: return 400 to """{"ok":false,"error":"Invalid parent folder"}"""
    val dest = File(parent, cleanName)
    if (dest.canonicalFile == target.canonicalFile) {
      val webPath = toRelativeWebPath(rootDir, dest)
      return 200 to """{"ok":true,"name":"${escapeJson(cleanName)}","path":"${escapeJson(webPath)}"}"""
    }
    if (dest.exists()) {
      return 409 to """{"ok":false,"error":"'${escapeJson(cleanName)}' already exists."}"""
    }
    return if (target.renameTo(dest)) {
      val webPath = toRelativeWebPath(rootDir, dest)
      200 to """{"ok":true,"name":"${escapeJson(cleanName)}","path":"${escapeJson(webPath)}"}"""
    } else {
      403 to """{"ok":false,"error":"Rename denied. Grant All Files Access in LAN FileBox."}"""
    }
  }

  const val MAX_TEXT_EDITOR_BYTES = 2 * 1024 * 1024

  /**
   * Safely reads a UTF-8 text file inside [rootDir] for the browser text editor.
   * Rejects directories, oversized files, and binary payloads containing NUL bytes.
   */
  fun readTextFile(
    rootDir: File,
    target: File?,
    maxBytes: Int = MAX_TEXT_EDITOR_BYTES,
  ): Pair<Int, String> {
    if (target == null) {
      return 403 to """{"ok":false,"error":"Path outside allowed root directory."}"""
    }
    val canonicalRoot = runCatching { rootDir.canonicalFile.path }.getOrNull()
      ?: return 403 to """{"ok":false,"error":"Unable to resolve root directory."}"""
    val canonicalTarget = runCatching { target.canonicalFile }.getOrNull()
      ?: return 403 to """{"ok":false,"error":"Unable to resolve file path."}"""
    if (canonicalTarget.path != canonicalRoot && !canonicalTarget.path.startsWith(canonicalRoot + File.separator)) {
      return 403 to """{"ok":false,"error":"Path outside allowed root directory."}"""
    }
    if (!canonicalTarget.exists()) {
      return 404 to """{"ok":false,"error":"File not found."}"""
    }
    if (canonicalTarget.isDirectory) {
      return 400 to """{"ok":false,"error":"Cannot open a folder in the text editor."}"""
    }
    val length = canonicalTarget.length()
    if (length > maxBytes.toLong()) {
      return 413 to """{"ok":false,"error":"File is too large for browser editing (limit is ${maxBytes / (1024 * 1024)} MB)."}"""
    }
    val bytes = try {
      canonicalTarget.readBytes()
    } catch (_: IOException) {
      return 403 to """{"ok":false,"error":"Permission denied reading file. Grant All Files Access."}"""
    }
    val sampleLen = minOf(bytes.size, 8192)
    for (i in 0 until sampleLen) {
      if (bytes[i].toInt() == 0) {
        return 415 to """{"ok":false,"error":"This looks like a binary file and cannot be edited as text."}"""
      }
    }
    val content = String(bytes, StandardCharsets.UTF_8)
    val webPath = toRelativeWebPath(rootDir, canonicalTarget)
    val modified = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(canonicalTarget.lastModified()))
    return 200 to (
      """{"ok":true,"name":"${escapeJson(canonicalTarget.name)}","path":"${escapeJson(webPath)}",""" +
        """"size":${bytes.size},"modified":"${escapeJson(modified)}","content":"${escapeJson(content)}"}"""
      )
  }

  /**
   * Safely creates a new UTF-8 text file or updates an existing one inside [rootDir].
   * Enforces filename sanitization, canonical boundary containment, size limit, and atomic temp-file replacement.
   */
  fun writeTextFile(
    rootDir: File,
    parentDir: File?,
    fileName: String,
    content: String,
    createOnly: Boolean,
    maxBytes: Int = MAX_TEXT_EDITOR_BYTES,
  ): Pair<Int, String> {
    if (parentDir == null) {
      return 403 to """{"ok":false,"error":"Path outside allowed root directory."}"""
    }
    val cleanName = sanitizeEntryName(fileName)
    if (cleanName.isEmpty()) {
      return 400 to """{"ok":false,"error":"Enter a valid file name without slashes."}"""
    }
    val bytes = content.toByteArray(StandardCharsets.UTF_8)
    if (bytes.size > maxBytes) {
      return 413 to """{"ok":false,"error":"File content exceeds the ${maxBytes / (1024 * 1024)} MB browser editor limit."}"""
    }
    val canonicalRoot = runCatching { rootDir.canonicalFile.path }.getOrNull()
      ?: return 403 to """{"ok":false,"error":"Unable to resolve root directory."}"""
    val canonicalParent = runCatching { parentDir.canonicalFile }.getOrNull()
      ?: return 403 to """{"ok":false,"error":"Unable to resolve target folder."}"""
    if (canonicalParent.path != canonicalRoot && !canonicalParent.path.startsWith(canonicalRoot + File.separator)) {
      return 403 to """{"ok":false,"error":"Path outside allowed root directory."}"""
    }
    if (!canonicalParent.exists() && !canonicalParent.mkdirs()) {
      return 403 to """{"ok":false,"error":"Cannot access target folder. Grant All Files Access."}"""
    }
    if (!canonicalParent.isDirectory) {
      return 400 to """{"ok":false,"error":"Target parent is not a folder."}"""
    }
    val dest = File(canonicalParent, cleanName)
    val canonicalDest = runCatching { dest.canonicalFile }.getOrNull()
      ?: return 403 to """{"ok":false,"error":"Unable to resolve destination path."}"""
    if (!canonicalDest.path.startsWith(canonicalRoot + File.separator)) {
      return 403 to """{"ok":false,"error":"Destination path escapes allowed root directory."}"""
    }
    if (dest.isDirectory) {
      return 409 to """{"ok":false,"error":"A folder named '${escapeJson(cleanName)}' already exists."}"""
    }
    val existedBefore = dest.exists()
    if (createOnly && existedBefore) {
      return 409 to """{"ok":false,"error":"A file named '${escapeJson(cleanName)}' already exists."}"""
    }
    var tmpFile: File? = null
    try {
      tmpFile = File.createTempFile(".lfb_edit_", ".tmp", canonicalParent)
      FileOutputStream(tmpFile).use { fos ->
        fos.write(bytes)
        fos.flush()
      }
      val moved = if (dest.exists()) {
        val renamed = tmpFile.renameTo(dest)
        if (!renamed) {
          // Fallback for filesystems (e.g. FAT32/exFAT OTG) that refuse atomic rename over an existing file
          FileOutputStream(dest, false).use { fos ->
            fos.write(bytes)
            fos.flush()
          }
          tmpFile.delete()
          true
        } else {
          true
        }
      } else {
        val renamed = tmpFile.renameTo(dest)
        if (!renamed) {
          FileOutputStream(dest, false).use { fos ->
            fos.write(bytes)
            fos.flush()
          }
          tmpFile.delete()
          true
        } else {
          true
        }
      }
      if (!moved) {
        return 403 to """{"ok":false,"error":"Unable to save file. Grant All Files Access."}"""
      }
    } catch (_: IOException) {
      return 403 to """{"ok":false,"error":"Permission denied saving file. Grant All Files Access."}"""
    } finally {
      if (tmpFile != null && tmpFile.exists()) {
        runCatching { tmpFile.delete() }
      }
    }
    val webPath = toRelativeWebPath(rootDir, dest)
    val modified = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(dest.lastModified()))
    return 200 to (
      """{"ok":true,"name":"${escapeJson(cleanName)}","path":"${escapeJson(webPath)}",""" +
        """"size":${bytes.size},"modified":"${escapeJson(modified)}","created":${!existedBefore}}"""
      )
  }

  fun moveTargets(
    sourceRootDir: File,
    destRootDir: File,
    resolveSourceSafe: (String) -> File?,
    destDir: File?,
    paths: List<String>,
    sourceDriveId: String = StorageVolumeRegistry.INTERNAL_ID,
    destDriveId: String = StorageVolumeRegistry.INTERNAL_ID,
  ): Pair<Int, String> =
    transferTargets(
      sourceRootDir = sourceRootDir,
      destRootDir = destRootDir,
      resolveSourceSafe = resolveSourceSafe,
      destDir = destDir,
      paths = paths,
      sourceDriveId = sourceDriveId,
      destDriveId = destDriveId,
      deleteSource = true,
    )

  fun copyTargets(
    sourceRootDir: File,
    destRootDir: File,
    resolveSourceSafe: (String) -> File?,
    destDir: File?,
    paths: List<String>,
    sourceDriveId: String = StorageVolumeRegistry.INTERNAL_ID,
    destDriveId: String = StorageVolumeRegistry.INTERNAL_ID,
  ): Pair<Int, String> =
    transferTargets(
      sourceRootDir = sourceRootDir,
      destRootDir = destRootDir,
      resolveSourceSafe = resolveSourceSafe,
      destDir = destDir,
      paths = paths,
      sourceDriveId = sourceDriveId,
      destDriveId = destDriveId,
      deleteSource = false,
    )

  private fun transferTargets(
    sourceRootDir: File,
    destRootDir: File,
    resolveSourceSafe: (String) -> File?,
    destDir: File?,
    paths: List<String>,
    sourceDriveId: String,
    destDriveId: String,
    deleteSource: Boolean,
  ): Pair<Int, String> {
    val verb = if (deleteSource) "move" else "copy"
    val verbCap = if (deleteSource) "Move" else "Copy"
    val countKey = if (deleteSource) "moved" else "copied"
    val cleanPaths = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (cleanPaths.isEmpty()) {
      return 400 to """{"ok":false,"error":"No files or folders selected to $verb.","$countKey":0,"failed":0,"items":[]}"""
    }
    if (destDir == null) {
      return 403 to """{"ok":false,"error":"Destination path is outside allowed storage root.","$countKey":0,"failed":${cleanPaths.size},"items":[]}"""
    }
    if (!destDir.exists() || !destDir.isDirectory) {
      return 404 to """{"ok":false,"error":"Destination folder does not exist.","$countKey":0,"failed":${cleanPaths.size},"items":[]}"""
    }
    if (!destDir.canWrite()) {
      return 403 to """{"ok":false,"error":"Destination drive or folder is read-only.","$countKey":0,"failed":${cleanPaths.size},"items":[]}"""
    }

    val srcCanonRoot = sourceRootDir.canonicalFile
    val dstCanonRoot = destRootDir.canonicalFile
    val dstCanonDir = destDir.canonicalFile
    val sameDrive = srcCanonRoot.path == dstCanonRoot.path

    var doneCount = 0
    var failedCount = 0
    var skippedCount = 0
    var lastError = ""
    var lastCode = 400
    val itemsSb = StringBuilder("[")

    for ((idx, rel) in cleanPaths.withIndex()) {
      if (idx > 0) itemsSb.append(',')
      val source = resolveSourceSafe(rel)
      var itemOk = false
      var itemErr = ""
      var dstWebPath = ""

      if (source == null) {
        failedCount++
        itemErr = "Source path outside allowed storage root."
        lastCode = 403
      } else if (!source.exists()) {
        failedCount++
        itemErr = "Source item not found: $rel"
        lastCode = 404
      } else if (source.canonicalFile == srcCanonRoot) {
        failedCount++
        itemErr = "Cannot $verb a drive root folder."
        lastCode = 400
      } else {
        val srcCanon = source.canonicalFile
        val isSelfOrChild =
          sameDrive &&
            source.isDirectory &&
            (dstCanonDir.path == srcCanon.path ||
              dstCanonDir.path.startsWith(srcCanon.path + File.separator))
        val targetDest = File(dstCanonDir, source.name)
        val dstCanon = targetDest.canonicalFile

        if (isSelfOrChild) {
          failedCount++
          itemErr = "Cannot $verb folder '${source.name}' into itself or a subfolder."
          lastCode = 400
        } else if (sameDrive && dstCanon.path == srcCanon.path) {
          if (deleteSource) {
            skippedCount++
            itemOk = true
            dstWebPath = toRelativeWebPath(dstCanonRoot, targetDest)
          } else {
            failedCount++
            itemErr = "'${source.name}' is already in this folder. Choose a different folder to copy."
            lastCode = 409
          }
        } else if (targetDest.exists()) {
          failedCount++
          itemErr = "'${source.name}' already exists in destination folder."
          lastCode = 409
        } else {
          val ok =
            try {
              if (deleteSource) {
                if (sameDrive && source.renameTo(targetDest)) {
                  true
                } else {
                  copyVerifyAndDelete(source, targetDest)
                }
              } else {
                if (source.isDirectory) {
                  copyDirVerified(source, targetDest)
                } else {
                  copyFileVerified(source, targetDest)
                }
                true
              }
            } catch (e: IOException) {
              runCatching {
                if (targetDest.exists()) {
                  if (targetDest.isDirectory) targetDest.deleteRecursively() else targetDest.delete()
                }
              }
              itemErr = e.message?.takeIf { it.isNotBlank() } ?: "Failed to $verb '${source.name}'."
              lastCode = 500
              false
            }
          if (ok) {
            doneCount++
            itemOk = true
            dstWebPath = toRelativeWebPath(dstCanonRoot, targetDest)
          } else {
            failedCount++
            if (itemErr.isEmpty()) {
              itemErr = "$verbCap permission denied or transfer verification failed for '${source.name}'."
              lastCode = 403
            }
          }
        }
      }

      if (itemErr.isNotEmpty()) lastError = itemErr
      itemsSb.append(
        """{"src":"${escapeJson(rel)}","dst":"${escapeJson(dstWebPath)}","ok":$itemOk,"error":"${escapeJson(itemErr)}"}""",
      )
    }
    itemsSb.append(']')

    val destWeb = toRelativeWebPath(dstCanonRoot, dstCanonDir)
    val allSkippedOk = doneCount == 0 && skippedCount > 0 && failedCount == 0
    val overallOk = doneCount > 0 || allSkippedOk
    val httpCode = if (overallOk) 200 else lastCode
    val payload =
      """{"ok":$overallOk,"sourceDrive":"${escapeJson(sourceDriveId)}","destDrive":"${escapeJson(destDriveId)}","destDir":"${escapeJson(destWeb)}","$countKey":$doneCount,"skipped":$skippedCount,"failed":$failedCount,"error":"${escapeJson(lastError)}","items":$itemsSb}"""
    return httpCode to payload
  }

  fun transferTargetsDetailed(
    sourceRootDir: File,
    destRootDir: File,
    resolveSourceSafe: (String) -> File?,
    destDir: File?,
    paths: List<String>,
    sourceDriveId: String = StorageVolumeRegistry.INTERNAL_ID,
    destDriveId: String = StorageVolumeRegistry.INTERNAL_ID,
    sourceLabel: String = sourceDriveId,
    destLabel: String = destDriveId,
    isCopy: Boolean,
    onProgress: (TransferProgressUpdate) -> Unit = {},
    resolveConflict: (TransferConflictPrompt) -> TransferConflictAction = { TransferConflictAction.SKIP },
  ): DetailedTransferResult {
    val deleteSource = !isCopy
    val verb = if (isCopy) "copy" else "move"
    val verbCap = if (isCopy) "Copy" else "Move"
    val cleanPaths = paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val dstCanonRoot = runCatching { destRootDir.canonicalFile }.getOrElse { destRootDir }
    val destRelPath =
      if (destDir != null) {
        runCatching { toRelativeWebPath(dstCanonRoot, destDir) }.getOrDefault("/")
      } else {
        "/"
      }

    if (cleanPaths.isEmpty()) {
      return DetailedTransferResult(
        isCopy = isCopy,
        ok = false,
        cancelled = false,
        succeededCount = 0,
        overwrittenCount = 0,
        skippedCount = 0,
        failedCount = 1,
        bytesTransferred = 0L,
        destLabel = destLabel,
        destPath = destRelPath,
        failures = listOf(TransferFailureItem("", "", "$destLabel:$destRelPath", "No files or folders selected to $verb.")),
        summaryMessage = "No files or folders selected to $verb.",
      )
    }
    if (destDir == null) {
      return DetailedTransferResult(
        isCopy = isCopy,
        ok = false,
        cancelled = false,
        succeededCount = 0,
        overwrittenCount = 0,
        skippedCount = 0,
        failedCount = cleanPaths.size,
        bytesTransferred = 0L,
        destLabel = destLabel,
        destPath = destRelPath,
        failures = cleanPaths.map { rel ->
          TransferFailureItem(
            name = rel.substringAfterLast('/').ifBlank { rel },
            sourcePath = "$sourceLabel:$rel",
            destPath = "$destLabel:$destRelPath",
            reason = "Destination path is outside allowed storage root.",
          )
        },
        summaryMessage = "$verbCap failed: destination path is outside allowed storage root.",
      )
    }
    if (!destDir.exists() || !destDir.isDirectory) {
      return DetailedTransferResult(
        isCopy = isCopy,
        ok = false,
        cancelled = false,
        succeededCount = 0,
        overwrittenCount = 0,
        skippedCount = 0,
        failedCount = cleanPaths.size,
        bytesTransferred = 0L,
        destLabel = destLabel,
        destPath = destRelPath,
        failures = cleanPaths.map { rel ->
          TransferFailureItem(
            name = rel.substringAfterLast('/').ifBlank { rel },
            sourcePath = "$sourceLabel:$rel",
            destPath = "$destLabel:$destRelPath",
            reason = "Destination folder does not exist.",
          )
        },
        summaryMessage = "$verbCap failed: destination folder does not exist.",
      )
    }
    if (!destDir.canWrite()) {
      return DetailedTransferResult(
        isCopy = isCopy,
        ok = false,
        cancelled = false,
        succeededCount = 0,
        overwrittenCount = 0,
        skippedCount = 0,
        failedCount = cleanPaths.size,
        bytesTransferred = 0L,
        destLabel = destLabel,
        destPath = destRelPath,
        failures = cleanPaths.map { rel ->
          TransferFailureItem(
            name = rel.substringAfterLast('/').ifBlank { rel },
            sourcePath = "$sourceLabel:$rel",
            destPath = "$destLabel:$destRelPath",
            reason = "Destination drive or folder is read-only.",
          )
        },
        summaryMessage = "$verbCap failed: destination drive or folder is read-only.",
      )
    }

    val srcCanonRoot = sourceRootDir.canonicalFile
    val dstCanonDir = destDir.canonicalFile
    val sameDrive = srcCanonRoot.path == dstCanonRoot.path

    val itemSizes = cleanPaths.map { rel ->
      val f = resolveSourceSafe(rel)
      if (f != null && f.exists()) computeFileTreeBytes(f) else 0L
    }
    val totalBytes = itemSizes.sum().coerceAtLeast(0L)
    val totalItems = cleanPaths.size

    var bytesTransferred = 0L
    var lastEmitMs = 0L
    var succeededCount = 0
    var overwrittenCount = 0
    var skippedCount = 0
    var cancelled = false
    val failures = ArrayList<TransferFailureItem>()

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
        TransferProgressUpdate(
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

    for ((idx, rel) in cleanPaths.withIndex()) {
      val itemNum = idx + 1
      val fallbackName = rel.substringAfterLast('/').ifBlank { rel }
      val source = resolveSourceSafe(rel)
      val itemSize = itemSizes[idx]
      val srcDisplay = "$sourceLabel:$rel"
      val dstTargetRel =
        if (destRelPath == "/") "/$fallbackName"
        else "$destRelPath/$fallbackName"
      val dstDisplay = "$destLabel:$dstTargetRel"

      emitProgress(itemNum, fallbackName, srcDisplay, dstDisplay, bytesTransferred, force = true)

      if (source == null) {
        failures.add(TransferFailureItem(fallbackName, srcDisplay, dstDisplay, "Source path is outside allowed storage root."))
        continue
      }
      if (!source.exists()) {
        failures.add(TransferFailureItem(fallbackName, srcDisplay, dstDisplay, "Source item no longer exists."))
        continue
      }
      if (source.canonicalFile == srcCanonRoot) {
        failures.add(TransferFailureItem(source.name, srcDisplay, dstDisplay, "Cannot $verb a drive root folder."))
        continue
      }

      val srcCanon = source.canonicalFile
      val isSelfOrChild =
        sameDrive &&
          source.isDirectory &&
          (dstCanonDir.path == srcCanon.path ||
            dstCanonDir.path.startsWith(srcCanon.path + File.separator))
      if (isSelfOrChild) {
        failures.add(TransferFailureItem(source.name, srcDisplay, dstDisplay, "Cannot $verb folder '${source.name}' into itself or a subfolder."))
        continue
      }

      val targetDest = File(dstCanonDir, source.name)
      val dstCanon = targetDest.canonicalFile

      if (sameDrive && dstCanon.path == srcCanon.path) {
        skippedCount++
        bytesTransferred += itemSize
        emitProgress(itemNum, source.name, srcDisplay, dstDisplay, bytesTransferred, force = true)
        continue
      }

      var shouldOverwrite = false
      if (targetDest.exists()) {
        val identical =
          !source.isDirectory && !targetDest.isDirectory && areFilesIdentical(source, targetDest)
        val prompt =
          TransferConflictPrompt(
            fileName = source.name,
            sourcePath = srcDisplay,
            destPath = dstDisplay,
            isDirectory = source.isDirectory || targetDest.isDirectory,
            sourceSizeBytes = if (source.isDirectory) itemSize else source.length(),
            destSizeBytes = if (targetDest.isDirectory) 0L else targetDest.length(),
            sourceModifiedMs = source.lastModified(),
            destModifiedMs = targetDest.lastModified(),
            isIdentical = identical,
          )
        when (resolveConflict(prompt)) {
          TransferConflictAction.SKIP -> {
            skippedCount++
            bytesTransferred += itemSize
            emitProgress(itemNum, source.name, srcDisplay, dstDisplay, bytesTransferred, force = true)
            continue
          }
          TransferConflictAction.CANCEL -> {
            cancelled = true
            break
          }
          TransferConflictAction.OVERWRITE -> {
            if (source.isDirectory != targetDest.isDirectory) {
              val mismatchMsg =
                if (targetDest.isDirectory) "Cannot overwrite folder '${targetDest.name}' with a file."
                else "Cannot overwrite file '${targetDest.name}' with a folder."
              failures.add(TransferFailureItem(source.name, srcDisplay, dstDisplay, mismatchMsg))
              continue
            }
            shouldOverwrite = true
          }
        }
      }

      val baseBytesBeforeItem = bytesTransferred
      try {
        if (deleteSource) {
          if (sameDrive && !shouldOverwrite && source.renameTo(targetDest)) {
            bytesTransferred = baseBytesBeforeItem + itemSize
          } else if (sameDrive && shouldOverwrite && !source.isDirectory) {
            val backupTemp = File(dstCanonDir, ".lfb_bak_${System.nanoTime()}_${targetDest.name}")
            if (targetDest.renameTo(backupTemp)) {
              if (source.renameTo(targetDest)) {
                backupTemp.delete()
                bytesTransferred = baseBytesBeforeItem + itemSize
              } else {
                backupTemp.renameTo(targetDest)
                copyVerifyAndDeleteWithProgress(
                  source = source,
                  dest = targetDest,
                  srcBaseRel = rel,
                  dstBaseRel = dstTargetRel,
                  sourceLabel = sourceLabel,
                  destLabel = destLabel,
                  overwriteExisting = true,
                ) { delta ->
                  bytesTransferred += delta
                  emitProgress(itemNum, source.name, srcDisplay, dstDisplay, bytesTransferred)
                }
              }
            } else {
              copyVerifyAndDeleteWithProgress(
                source = source,
                dest = targetDest,
                srcBaseRel = rel,
                dstBaseRel = dstTargetRel,
                sourceLabel = sourceLabel,
                destLabel = destLabel,
                overwriteExisting = true,
              ) { delta ->
                bytesTransferred += delta
                emitProgress(itemNum, source.name, srcDisplay, dstDisplay, bytesTransferred)
              }
            }
          } else {
            copyVerifyAndDeleteWithProgress(
              source = source,
              dest = targetDest,
              srcBaseRel = rel,
              dstBaseRel = dstTargetRel,
              sourceLabel = sourceLabel,
              destLabel = destLabel,
              overwriteExisting = shouldOverwrite,
            ) { childName, childSrc, childDst, delta ->
              bytesTransferred += delta
              emitProgress(itemNum, childName, childSrc, childDst, bytesTransferred)
            }
          }
        } else {
          if (source.isDirectory) {
            copyDirVerifiedWithProgress(
              srcDir = source,
              dstDir = targetDest,
              srcBaseRel = rel,
              dstBaseRel = dstTargetRel,
              sourceLabel = sourceLabel,
              destLabel = destLabel,
              overwriteExisting = shouldOverwrite,
            ) { childName, childSrc, childDst, delta ->
              bytesTransferred += delta
              emitProgress(itemNum, childName, childSrc, childDst, bytesTransferred)
            }
          } else {
            copyFileVerifiedWithProgress(
              srcFile = source,
              dstFile = targetDest,
              overwriteExisting = shouldOverwrite,
            ) { delta ->
              bytesTransferred += delta
              emitProgress(itemNum, source.name, srcDisplay, dstDisplay, bytesTransferred)
            }
          }
        }
        succeededCount++
        if (shouldOverwrite) overwrittenCount++
        emitProgress(itemNum, source.name, srcDisplay, dstDisplay, bytesTransferred, force = true)
      } catch (e: IOException) {
        val reason = e.message?.takeIf { it.isNotBlank() } ?: "$verbCap failed for '${source.name}'."
        failures.add(TransferFailureItem(source.name, srcDisplay, dstDisplay, reason))
      } catch (e: SecurityException) {
        val reason = e.message?.takeIf { it.isNotBlank() } ?: "Permission denied while accessing '${source.name}'."
        failures.add(TransferFailureItem(source.name, srcDisplay, dstDisplay, reason))
      }
    }

    if (!cancelled && failures.isEmpty()) {
      emitProgress(totalItems, cleanPaths.last().substringAfterLast('/'), "$sourceLabel:${cleanPaths.last()}", "$destLabel:$destRelPath", totalBytes, force = true)
    }

    val summary =
      buildDetailedTransferSummary(
        isCopy = isCopy,
        cancelled = cancelled,
        succeededCount = succeededCount,
        overwrittenCount = overwrittenCount,
        skippedCount = skippedCount,
        failures = failures,
        destLabel = destLabel,
        destPath = destRelPath,
      )
    return DetailedTransferResult(
      isCopy = isCopy,
      ok = failures.isEmpty() && !cancelled,
      cancelled = cancelled,
      succeededCount = succeededCount,
      overwrittenCount = overwrittenCount,
      skippedCount = skippedCount,
      failedCount = failures.size,
      bytesTransferred = bytesTransferred,
      destLabel = destLabel,
      destPath = destRelPath,
      failures = failures,
      summaryMessage = summary,
    )
  }

  fun buildDetailedTransferSummary(
    isCopy: Boolean,
    cancelled: Boolean,
    succeededCount: Int,
    overwrittenCount: Int,
    skippedCount: Int,
    failures: List<TransferFailureItem>,
    destLabel: String,
    destPath: String,
  ): String {
    val pastVerb = if (isCopy) "Copied" else "Moved"
    val verbCap = if (isCopy) "Copy" else "Move"
    val destDisp = "$destLabel:$destPath"
    if (cancelled) {
      return "$verbCap cancelled ($succeededCount completed, $skippedCount skipped before cancel)."
    }
    if (failures.isNotEmpty() && succeededCount == 0 && skippedCount == 0) {
      val reason = failures.first().reason
      return if (failures.size == 1) {
        "$verbCap failed for '${failures.first().name}': $reason"
      } else {
        "$verbCap failed for ${failures.size} item(s): $reason"
      }
    }
    val parts = ArrayList<String>()
    if (succeededCount > 0) {
      val extra = if (overwrittenCount > 0) " ($overwrittenCount overwritten)" else ""
      parts.add("$pastVerb $succeededCount item(s)$extra to $destDisp")
    }
    if (skippedCount > 0) {
      parts.add("$skippedCount skipped")
    }
    if (failures.isNotEmpty()) {
      parts.add("${failures.size} failed: ${failures.first().reason}")
    }
    return if (parts.isEmpty()) "Nothing changed in $destDisp." else parts.joinToString(" • ")
  }

  fun computeFileTreeBytes(file: File): Long {
    if (!file.exists()) return 0L
    if (!file.isDirectory) return file.length().coerceAtLeast(0L)
    var sum = 0L
    val stack = ArrayDeque<File>()
    stack.addLast(file)
    while (stack.isNotEmpty()) {
      val cur = stack.removeLast()
      val kids = cur.listFiles() ?: continue
      for (k in kids) {
        if (k.isDirectory) stack.addLast(k)
        else sum += k.length().coerceAtLeast(0L)
      }
    }
    return sum
  }

  fun areFilesIdentical(src: File, dst: File): Boolean {
    if (!src.isFile || !dst.isFile) return false
    val len = src.length()
    if (len != dst.length()) return false
    if (len <= 4L * 1024L * 1024L) {
      val bufA = ByteArray(STREAM_BUFFER_SIZE)
      val bufB = ByteArray(STREAM_BUFFER_SIZE)
      return runCatching {
        src.inputStream().use { inA ->
          dst.inputStream().use { inB ->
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
        }
      }.getOrDefault(false)
    }
    return kotlin.math.abs(src.lastModified() - dst.lastModified()) <= 2000L
  }

  private fun copyVerifyAndDeleteWithProgress(
    source: File,
    dest: File,
    srcBaseRel: String,
    dstBaseRel: String,
    sourceLabel: String,
    destLabel: String,
    overwriteExisting: Boolean,
    onByteProgress: (childName: String, srcDisp: String, dstDisp: String, deltaBytes: Long) -> Unit,
  ) {
    if (source.isDirectory) {
      copyDirVerifiedWithProgress(
        srcDir = source,
        dstDir = dest,
        srcBaseRel = srcBaseRel,
        dstBaseRel = dstBaseRel,
        sourceLabel = sourceLabel,
        destLabel = destLabel,
        overwriteExisting = overwriteExisting,
        onByteProgress = onByteProgress,
      )
      if (!source.deleteRecursively()) {
        throw IOException("Copied '${source.name}' to destination, but could not remove original.")
      }
    } else {
      val srcDisp = "$sourceLabel:$srcBaseRel"
      val dstDisp = "$destLabel:$dstBaseRel"
      copyFileVerifiedWithProgress(source, dest, overwriteExisting) { delta ->
        onByteProgress(source.name, srcDisp, dstDisp, delta)
      }
      if (!source.delete()) {
        throw IOException("Copied '${source.name}' to destination, but could not remove original.")
      }
    }
  }

  private fun copyVerifyAndDeleteWithProgress(
    source: File,
    dest: File,
    srcBaseRel: String,
    dstBaseRel: String,
    sourceLabel: String,
    destLabel: String,
    overwriteExisting: Boolean,
    onDeltaBytes: (Long) -> Unit,
  ) {
    copyVerifyAndDeleteWithProgress(
      source = source,
      dest = dest,
      srcBaseRel = srcBaseRel,
      dstBaseRel = dstBaseRel,
      sourceLabel = sourceLabel,
      destLabel = destLabel,
      overwriteExisting = overwriteExisting,
      onByteProgress = { _, _, _, delta -> onDeltaBytes(delta) },
    )
  }

  private fun copyDirVerifiedWithProgress(
    srcDir: File,
    dstDir: File,
    srcBaseRel: String,
    dstBaseRel: String,
    sourceLabel: String,
    destLabel: String,
    overwriteExisting: Boolean,
    onByteProgress: (childName: String, srcDisp: String, dstDisp: String, deltaBytes: Long) -> Unit,
  ) {
    if (!dstDir.exists() && !dstDir.mkdirs()) {
      throw IOException("Could not create folder '${dstDir.name}' on destination drive.")
    }
    if (dstDir.exists() && !dstDir.isDirectory) {
      throw IOException("Cannot overwrite file '${dstDir.name}' with a folder.")
    }
    val children = srcDir.listFiles() ?: throw IOException("Could not read folder '${srcDir.name}'.")
    for (child in children) {
      val dstChild = File(dstDir, child.name)
      val childSrcRel = if (srcBaseRel == "/") "/${child.name}" else "$srcBaseRel/${child.name}"
      val childDstRel = if (dstBaseRel == "/") "/${child.name}" else "$dstBaseRel/${child.name}"
      if (child.isDirectory) {
        copyDirVerifiedWithProgress(
          srcDir = child,
          dstDir = dstChild,
          srcBaseRel = childSrcRel,
          dstBaseRel = childDstRel,
          sourceLabel = sourceLabel,
          destLabel = destLabel,
          overwriteExisting = overwriteExisting,
          onByteProgress = onByteProgress,
        )
      } else {
        if (dstChild.exists() && !overwriteExisting) {
          throw IOException("'${child.name}' already exists in '${dstDir.name}'.")
        }
        val cSrc = "$sourceLabel:$childSrcRel"
        val cDst = "$destLabel:$childDstRel"
        copyFileVerifiedWithProgress(child, dstChild, overwriteExisting) { delta ->
          onByteProgress(child.name, cSrc, cDst, delta)
        }
      }
    }
  }

  private fun copyVerifyAndDelete(source: File, dest: File): Boolean {
    if (source.isDirectory) {
      copyDirVerified(source, dest)
      if (!source.deleteRecursively()) {
        throw IOException("Copied '${source.name}' to destination, but could not remove original.")
      }
      return true
    } else {
      copyFileVerified(source, dest)
      if (!source.delete()) {
        throw IOException("Copied '${source.name}' to destination, but could not remove original.")
      }
      return true
    }
  }

  private fun copyDirVerified(srcDir: File, dstDir: File) {
    if (!dstDir.exists() && !dstDir.mkdirs()) {
      throw IOException("Could not create folder '${dstDir.name}' on destination drive.")
    }
    val children = srcDir.listFiles() ?: throw IOException("Could not read folder '${srcDir.name}'.")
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
    copyFileVerifiedWithProgress(srcFile, dstFile, overwriteExisting = false) {}
  }

  private fun copyFileVerifiedWithProgress(
    srcFile: File,
    dstFile: File,
    overwriteExisting: Boolean,
    onDeltaBytes: (Long) -> Unit,
  ) {
    val expectedLen = srcFile.length()
    val parentDir = dstFile.parentFile ?: throw IOException("Invalid destination folder for '${dstFile.name}'.")
    val stageFile =
      if (overwriteExisting && dstFile.exists()) {
        File(parentDir, ".lfb_over_${System.nanoTime()}_${dstFile.name}")
      } else {
        dstFile
      }
    var copied = 0L
    val buf = ByteArray(STREAM_BUFFER_SIZE)
    try {
      srcFile.inputStream().use { input ->
        FileOutputStream(stageFile).use { output ->
          while (true) {
            val read = input.read(buf)
            if (read == -1) break
            output.write(buf, 0, read)
            copied += read.toLong()
            onDeltaBytes(read.toLong())
          }
          output.fd.sync()
        }
      }
    } catch (e: IOException) {
      runCatching { stageFile.delete() }
      throw e
    }
    if (!stageFile.exists() || copied != expectedLen || stageFile.length() != expectedLen) {
      runCatching { stageFile.delete() }
      throw IOException("Integrity check failed while transferring '${srcFile.name}'. Source preserved.")
    }
    if (stageFile != dstFile) {
      if (dstFile.exists() && !dstFile.delete()) {
        runCatching { stageFile.delete() }
        throw IOException("Could not overwrite existing '${dstFile.name}' on destination.")
      }
      if (!stageFile.renameTo(dstFile)) {
        runCatching { stageFile.delete() }
        throw IOException("Could not finalize overwrite for '${dstFile.name}'.")
      }
    }
  }

  private data class SubtitleCandidate(
    val name: String,
    val path: String,
    val ext: String,
    val matched: Boolean,
    val score: Int,
  )

  fun findSubtitlesPayloadJson(rootDir: File, videoFile: File?): String {
    if (videoFile == null || !videoFile.exists() || !videoFile.isFile) {
      return """{"ok":false,"error":"Video not found","autoMatch":"","autoMatchName":"","candidates":[]}"""
    }
    val parentDir = videoFile.parentFile ?: rootDir
    val videoWebPath = toRelativeWebPath(rootDir, videoFile)
    val videoStem = videoFile.name.substringBeforeLast('.').lowercase(Locale.US)
    val children = parentDir.listFiles() ?: emptyArray()
    val candidates = ArrayList<SubtitleCandidate>()

    for (child in children) {
      if (!child.isFile) continue
      val ext = child.name.substringAfterLast('.', "").lowercase(Locale.US)
      if (ext != "srt" && ext != "vtt") continue
      val subStem = child.name.substringBeforeLast('.').lowercase(Locale.US)
      val exactMatch = videoStem.isNotEmpty() && subStem == videoStem
      val langMatch =
        !exactMatch &&
          videoStem.isNotEmpty() &&
          subStem.startsWith(videoStem) &&
          subStem.length > videoStem.length &&
          (subStem[videoStem.length] == '.' ||
            subStem[videoStem.length] == '_' ||
            subStem[videoStem.length] == '-' ||
            subStem[videoStem.length] == ' ')
      val score =
        when {
          exactMatch -> 100 + if (ext == "vtt") 5 else 0
          langMatch -> 60 + if (ext == "vtt") 5 else 0
          else -> 10
        }
      candidates.add(
        SubtitleCandidate(
          name = child.name,
          path = toRelativeWebPath(rootDir, child),
          ext = ext,
          matched = (exactMatch || langMatch),
          score = score,
        )
      )
    }

    candidates.sortWith(
      Comparator { a, b ->
        if (a.score != b.score) {
          b.score.compareTo(a.score)
        } else {
          a.name.lowercase(Locale.US).compareTo(b.name.lowercase(Locale.US))
        }
      }
    )

    val best = candidates.firstOrNull { it.matched }
    val sb = StringBuilder(256)
    sb.append("""{"ok":true,"videoPath":"${escapeJson(videoWebPath)}"""")
    sb.append(""","autoMatch":"${escapeJson(best?.path.orEmpty())}"""")
    sb.append(""","autoMatchName":"${escapeJson(best?.name.orEmpty())}"""")
    sb.append(""","candidates":[""")
    candidates.forEachIndexed { idx, c ->
      if (idx > 0) sb.append(',')
      sb.append("""{"name":"${escapeJson(c.name)}","path":"${escapeJson(c.path)}","ext":"${escapeJson(c.ext)}","matched":${c.matched}}""")
    }
    sb.append("]}")
    return sb.toString()
  }

  fun streamFolderAsZip(targetDir: File, out: OutputStream) {
    val canonicalBase = targetDir.canonicalFile
    val basePrefix =
      if (canonicalBase.path.endsWith(File.separator)) canonicalBase.path
      else canonicalBase.path + File.separator
    val zos = java.util.zip.ZipOutputStream(out)
    val buf = ByteArray(STREAM_BUFFER_SIZE)
    var entriesAdded = 0
    val maxEntries = 3000

    fun walk(dir: File, depth: Int) {
      if (depth > 16 || entriesAdded >= maxEntries) return
      val children = dir.listFiles() ?: return
      val sorted = children.sortedBy { it.name.lowercase(Locale.US) }
      for (child in sorted) {
        if (entriesAdded >= maxEntries) return
        if (child.name == ".android_secure" || child.name == RecycleBinManager.TRASH_DIR_NAME) continue
        val canonicalChild = runCatching { child.canonicalFile }.getOrNull() ?: continue
        if (
          canonicalChild.path != canonicalBase.path &&
            !canonicalChild.path.startsWith(basePrefix)
        ) {
          continue
        }
        val rel =
          canonicalChild.path.removePrefix(basePrefix).replace(File.separatorChar, '/')
        if (rel.isEmpty()) continue
        if (child.isDirectory) {
          val dirKids = child.listFiles()
          if (dirKids == null || dirKids.isEmpty()) {
            zos.putNextEntry(java.util.zip.ZipEntry("$rel/"))
            zos.closeEntry()
            entriesAdded++
          } else {
            walk(child, depth + 1)
          }
        } else if (child.isFile) {
          val entry =
            java.util.zip.ZipEntry(rel).apply {
              time = child.lastModified().coerceAtLeast(0L)
            }
          zos.putNextEntry(entry)
          java.io.FileInputStream(child).use { fis ->
            while (true) {
              val read = fis.read(buf)
              if (read <= 0) break
              zos.write(buf, 0, read)
            }
          }
          zos.closeEntry()
          entriesAdded++
        }
      }
    }

    walk(canonicalBase, 0)
    if (entriesAdded == 0) {
      val rootFolderName = canonicalBase.name.ifBlank { "folder" }
      zos.putNextEntry(java.util.zip.ZipEntry("$rootFolderName/"))
      zos.closeEntry()
    }
    zos.finish()
    zos.flush()
  }

  fun streamBatchZip(
    rootDir: File,
    resolveSafe: (String) -> File?,
    paths: List<String>,
    out: OutputStream,
  ) {
    val canonicalRoot = rootDir.canonicalFile
    val rootPrefix =
      if (canonicalRoot.path.endsWith(File.separator)) canonicalRoot.path
      else canonicalRoot.path + File.separator
    val zos = java.util.zip.ZipOutputStream(out)
    val buf = ByteArray(STREAM_BUFFER_SIZE)
    val addedEntries = HashSet<String>()
    var entriesAdded = 0
    val maxEntries = 3000

    fun toEntryRelPath(file: File): String {
      val c = file.canonicalFile
      val raw =
        if (c.path == canonicalRoot.path) file.name.ifBlank { "LANFileBox" }
        else c.path.removePrefix(rootPrefix).replace(File.separatorChar, '/').trimStart('/')
      return raw.ifEmpty { file.name.ifBlank { "item" } }
    }

    fun writeFileEntry(file: File) {
      if (entriesAdded >= maxEntries || !file.isFile) return
      val rel = toEntryRelPath(file)
      if (!addedEntries.add(rel)) return
      val entry =
        java.util.zip.ZipEntry(rel).apply {
          time = file.lastModified().coerceAtLeast(0L)
        }
      zos.putNextEntry(entry)
      java.io.FileInputStream(file).use { fis ->
        while (true) {
          val read = fis.read(buf)
          if (read <= 0) break
          zos.write(buf, 0, read)
        }
      }
      zos.closeEntry()
      entriesAdded++
    }

    fun walkDir(dir: File, depth: Int) {
      if (depth > 16 || entriesAdded >= maxEntries) return
      val children = dir.listFiles()?.sortedBy { it.name.lowercase(Locale.US) } ?: return
      if (children.isEmpty()) {
        val relDir = toEntryRelPath(dir).trimEnd('/') + "/"
        if (relDir != "/" && addedEntries.add(relDir)) {
          zos.putNextEntry(java.util.zip.ZipEntry(relDir))
          zos.closeEntry()
          entriesAdded++
        }
        return
      }
      for (child in children) {
        if (entriesAdded >= maxEntries) return
        if (child.name == ".android_secure") continue
        val canonicalChild = runCatching { child.canonicalFile }.getOrNull() ?: continue
        if (canonicalChild.path != canonicalRoot.path && !canonicalChild.path.startsWith(rootPrefix)) {
          continue
        }
        if (child.isDirectory) {
          walkDir(child, depth + 1)
        } else if (child.isFile) {
          writeFileEntry(child)
        }
      }
    }

    for (rawPath in paths.map { it.trim() }.filter { it.isNotEmpty() }.distinct()) {
      if (entriesAdded >= maxEntries) break
      val target = resolveSafe(rawPath) ?: continue
      if (!target.exists()) continue
      if (target.isDirectory) {
        walkDir(target, 0)
      } else if (target.isFile) {
        writeFileEntry(target)
      }
    }

    if (entriesAdded == 0) {
      zos.putNextEntry(java.util.zip.ZipEntry("LANFileBox_Selected/"))
      zos.closeEntry()
    }
    zos.finish()
    zos.flush()
  }

  fun handleMultipartUpload(
    rootDir: File,
    initialTargetDir: File,
    resolveSafe: (String) -> File?,
    stagingDir: File,
    rawBodyStream: BufferedInputStream,
    contentTypeHeader: String,
    contentLength: Long,
    onProgress: ((fileName: String, bytesTransferred: Long, totalBytes: Long) -> Unit)? = null,
  ): Pair<Int, String> {
    val boundary =
      extractBoundary(contentTypeHeader)
        ?: return 400 to """{"ok":false,"error":"Missing multipart boundary"}"""

    if (!stagingDir.exists()) stagingDir.mkdirs()

    val boundedInput: InputStream =
      if (contentLength >= 0L) LimitedInputStream(rawBodyStream, contentLength) else rawBodyStream
    val input = PushbackInputStream(boundedInput, PUSHBACK_BUFFER_SIZE)

    val delimiterBytes = ("--$boundary").toByteArray(StandardCharsets.US_ASCII)
    val crlfDelimiterBytes = ("\r\n--$boundary").toByteArray(StandardCharsets.US_ASCII)

    skipUntilBoundary(input, delimiterBytes)

    var targetDir = initialTargetDir
    val uploadedFiles = ArrayList<String>()
    val pendingTempFiles = ArrayList<Pair<File, String>>()
    var totalUploadBytesRead = 0L

    try {
      while (true) {
        val b1 = input.read()
        val b2 = input.read()
        if (b1 == -1 || b2 == -1) break
        if (b1 == '-'.code && b2 == '-'.code) break
        if (b1 != '\r'.code || b2 != '\n'.code) {
          if (b1 != '\n'.code && b2 != '\n'.code) {
            while (true) {
              val c = input.read()
              if (c == -1 || c == '\n'.code) break
            }
          }
        }

        val partHeaders = LinkedHashMap<String, String>()
        while (true) {
          val line = readLineCrlf(input) ?: break
          if (line.isEmpty()) break
          val colon = line.indexOf(':')
          if (colon > 0) {
            partHeaders[line.substring(0, colon).trim().lowercase(Locale.US)] =
              line.substring(colon + 1).trim()
          }
        }

        val disposition = partHeaders["content-disposition"] ?: ""
        val fieldName = extractHeaderParam(disposition, "name")
        val rawFileName = extractHeaderParam(disposition, "filename")

        if (rawFileName != null) {
          val cleanName = sanitizeUploadFilename(rawFileName)
          if (cleanName.isNotEmpty()) {
            onProgress?.invoke(cleanName, totalUploadBytesRead, contentLength.coerceAtLeast(0L))
            val tempFile = File.createTempFile("lanbox_upload_", ".part", stagingDir)
            try {
              FileOutputStream(tempFile).use { fos ->
                val partWritten =
                  streamPartBodyUntilBoundary(input, crlfDelimiterBytes, fos) { chunkBytes ->
                    totalUploadBytesRead += chunkBytes
                    onProgress?.invoke(cleanName, totalUploadBytesRead, contentLength.coerceAtLeast(0L))
                  }
                totalUploadBytesRead += partWritten.coerceAtLeast(0L) * 0L
              }
              pendingTempFiles.add(Pair(tempFile, cleanName))
            } catch (e: Exception) {
              tempFile.delete()
              throw e
            }
          } else {
            streamPartBodyUntilBoundary(input, crlfDelimiterBytes, NullOutputStream)
          }
        } else {
          val valueBytes = ByteArrayOutputStream()
          streamPartBodyUntilBoundary(input, crlfDelimiterBytes, valueBytes)
          if (fieldName == "path") {
            val newPath = valueBytes.toString(StandardCharsets.UTF_8.name()).trim()
            if (newPath.isNotEmpty()) {
              val resolved = resolveSafe(newPath)
              if (resolved == null) {
                return 403 to """{"ok":false,"error":"Target path escapes root directory"}"""
              }
              targetDir = resolved
            }
          }
        }
      }

      if (!targetDir.exists() && !targetDir.mkdirs()) {
        return 403 to
          """{"ok":false,"error":"Cannot write to ${escapeJson(targetDir.name)}. Grant All Files Access in LAN FileBox."}"""
      }

      for ((tempFile, cleanName) in pendingTempFiles) {
        val destFile = File(targetDir, cleanName)
        try {
          if (destFile.exists()) {
            destFile.delete()
          }
          if (tempFile.renameTo(destFile)) {
            uploadedFiles.add(cleanName)
          } else {
            tempFile.copyTo(destFile, overwrite = true)
            tempFile.delete()
            uploadedFiles.add(cleanName)
          }
        } catch (e: IOException) {
          val msg = e.message.orEmpty()
          if (
            msg.contains("Operation not permitted", ignoreCase = true) ||
              msg.contains("Permission denied", ignoreCase = true) ||
              msg.contains("EPERM", ignoreCase = true) ||
              msg.contains("EACCES", ignoreCase = true)
          ) {
            return 403 to
              """{"ok":false,"error":"Write denied for '${escapeJson(cleanName)}'. Grant All Files Access in LAN FileBox."}"""
          }
          return 500 to """{"ok":false,"error":"${escapeJson(msg.ifEmpty { "Upload failed" })}"}"""
        }
      }

      val jsonNames = uploadedFiles.joinToString(",") { "\"${escapeJson(it)}\"" }
      return 200 to """{"ok":true,"uploaded":${uploadedFiles.size},"files":[$jsonNames]}"""
    } catch (e: Exception) {
      return 500 to
        """{"ok":false,"error":"${escapeJson(e.message ?: "Upload processing error")}"}"""
    } finally {
      for ((tempFile, _) in pendingTempFiles) {
        if (tempFile.exists()) tempFile.delete()
      }
    }
  }

  fun classifyKind(name: String, isDirectory: Boolean): String {
    if (isDirectory) return "folder"
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return when (ext) {
      "jpg", "jpeg", "png", "gif", "bmp", "webp" -> "image"
      "mp4", "m4v", "mov", "mkv", "webm", "3gp" -> "video"
      "mp3", "m4a", "aac", "wav", "ogg", "flac", "opus", "wma", "amr", "mid", "midi", "3ga", "weba" -> "audio"
      "pdf" -> "pdf"
      "zip", "rar", "7z", "tar", "gz", "jar", "apk", "aab" -> "archive"
      "txt", "log", "md", "csv", "json", "xml", "kt", "kts", "java", "py", "js", "mjs", "ts", "tsx", "jsx",
      "html", "htm", "xhtml", "css", "scss", "yml", "yaml", "ini", "toml", "sql", "conf", "cfg", "env",
      "sh", "bat", "properties", "gradle", "svg", "srt", "vtt", "ass", "ssa", "sub", "lrc", "sbv", "ttml" -> "code"
      "doc", "docx", "xls", "xlsx", "ppt", "pptx", "rtf" -> "doc"
      else -> "file"
    }
  }

  private fun buildItemsJsonArray(items: List<FileEntry>): String {
    val sb = StringBuilder(items.size * 128 + 4)
    sb.append('[')
    items.forEachIndexed { idx, item ->
      if (idx > 0) sb.append(',')
      sb.append("{\"name\":\"").append(escapeJson(item.name)).append('"')
      sb.append(",\"path\":\"").append(escapeJson(item.path)).append('"')
      sb.append(",\"isDirectory\":").append(item.isDirectory)
      sb.append(",\"size\":").append(item.size)
      sb.append(",\"modified\":\"").append(escapeJson(item.modified)).append('"')
      sb.append(",\"kind\":\"").append(escapeJson(item.kind)).append('"')
      sb.append(",\"hasThumb\":").append(item.hasThumb).append('}')
    }
    sb.append(']')
    return sb.toString()
  }

  private fun skipUntilBoundary(input: InputStream, boundary: ByteArray) {
    val window = ByteArray(boundary.size)
    var matched = 0
    while (true) {
      val b = input.read()
      if (b == -1) return
      if (b.toByte() == boundary[matched]) {
        window[matched] = b.toByte()
        matched++
        if (matched == boundary.size) return
      } else if (matched > 0) {
        var shift = 1
        var resetDone = false
        while (shift < matched) {
          var ok = true
          for (i in 0 until (matched - shift)) {
            if (window[i + shift] != boundary[i]) {
              ok = false
              break
            }
          }
          if (ok && boundary[matched - shift] == b.toByte()) {
            val newLen = matched - shift + 1
            System.arraycopy(window, shift, window, 0, matched - shift)
            window[newLen - 1] = b.toByte()
            matched = newLen
            resetDone = true
            break
          }
          shift++
        }
        if (!resetDone) {
          matched =
            if (b.toByte() == boundary[0]) {
              window[0] = b.toByte()
              1
            } else {
              0
            }
        }
      }
    }
  }

  private fun streamPartBodyUntilBoundary(
    input: PushbackInputStream,
    crlfBoundary: ByteArray,
    out: OutputStream,
    onChunkWritten: ((Long) -> Unit)? = null,
  ): Long {
    val bLen = crlfBoundary.size
    val buf = ByteArray(STREAM_BUFFER_SIZE + bLen)
    var valid = 0
    var totalWritten = 0L
    var sinceReport = 0L

    while (true) {
      val toRead = buf.size - valid
      val n = input.read(buf, valid, toRead)
      if (n == -1) {
        if (valid > 0) {
          out.write(buf, 0, valid)
          totalWritten += valid.toLong()
          onChunkWritten?.invoke(valid.toLong())
        }
        return totalWritten
      }
      valid += n

      val matchIdx = indexOfBytes(buf, valid, crlfBoundary)
      if (matchIdx >= 0) {
        if (matchIdx > 0) {
          out.write(buf, 0, matchIdx)
          totalWritten += matchIdx.toLong()
          onChunkWritten?.invoke(matchIdx.toLong())
        }
        val afterMatch = matchIdx + bLen
        val leftover = valid - afterMatch
        if (leftover > 0) input.unread(buf, afterMatch, leftover)
        return totalWritten
      }

      val safeWrite = valid - (bLen - 1)
      if (safeWrite > 0) {
        out.write(buf, 0, safeWrite)
        totalWritten += safeWrite.toLong()
        sinceReport += safeWrite.toLong()
        if (sinceReport >= 64 * 1024L) {
          onChunkWritten?.invoke(sinceReport)
          sinceReport = 0L
        }
        System.arraycopy(buf, safeWrite, buf, 0, valid - safeWrite)
        valid -= safeWrite
      }
    }
  }

  private fun indexOfBytes(haystack: ByteArray, haystackLen: Int, needle: ByteArray): Int {
    if (needle.isEmpty() || haystackLen < needle.size) return -1
    val maxStart = haystackLen - needle.size
    val first = needle[0]
    var i = 0
    while (i <= maxStart) {
      if (haystack[i] == first) {
        var matched = true
        var j = 1
        while (j < needle.size) {
          if (haystack[i + j] != needle[j]) {
            matched = false
            break
          }
          j++
        }
        if (matched) return i
      }
      i++
    }
    return -1
  }

  private fun readLineCrlf(input: InputStream): String? {
    val baos = ByteArrayOutputStream(128)
    var sawAny = false
    while (true) {
      val b = input.read()
      if (b == -1) {
        return if (!sawAny) null else baos.toString(StandardCharsets.UTF_8.name())
      }
      sawAny = true
      if (b == '\n'.code) break
      if (b != '\r'.code) baos.write(b)
    }
    return baos.toString(StandardCharsets.UTF_8.name())
  }

  private fun extractBoundary(contentType: String): String? {
    for (part in contentType.split(';')) {
      val trimmed = part.trim()
      if (trimmed.startsWith("boundary=", ignoreCase = true)) {
        return trimmed.substring(9).trim().trim('"')
      }
    }
    return null
  }

  private fun extractHeaderParam(header: String, paramName: String): String? {
    for (part in header.split(';')) {
      val trimmed = part.trim()
      val prefix = "$paramName="
      if (trimmed.startsWith(prefix, ignoreCase = true)) {
        return trimmed.substring(prefix.length).trim().trim('"')
      }
    }
    return null
  }

  private fun sanitizeUploadFilename(raw: String): String {
    val base = raw.replace('\\', '/').substringAfterLast('/').trim()
    if (base.isEmpty() || base == "." || base == "..") return ""
    return base.replace("\u0000", "")
  }

  internal fun escapeJson(value: String): String {
    val sb = StringBuilder(value.length + 8)
    for (ch in value) {
      when (ch) {
        '\\' -> sb.append("\\\\")
        '"' -> sb.append("\\\"")
        '\b' -> sb.append("\\b")
        '\u000C' -> sb.append("\\f")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> {
          if (ch.code < 0x20) {
            sb.append(String.format(Locale.US, "\\u%04x", ch.code))
          } else {
            sb.append(ch)
          }
        }
      }
    }
    return sb.toString()
  }

  private class LimitedInputStream(
    source: InputStream,
    private var remaining: Long,
  ) : FilterInputStream(source) {
    override fun read(): Int {
      if (remaining <= 0L) return -1
      val r = super.read()
      if (r != -1) remaining--
      return r
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
      if (remaining <= 0L) return -1
      val toRead = minOf(len.toLong(), remaining).toInt()
      val r = super.read(b, off, toRead)
      if (r > 0) remaining -= r
      return r
    }
  }

  private object NullOutputStream : OutputStream() {
    override fun write(b: Int) {}
    override fun write(b: ByteArray, off: Int, len: Int) {}
  }
}
