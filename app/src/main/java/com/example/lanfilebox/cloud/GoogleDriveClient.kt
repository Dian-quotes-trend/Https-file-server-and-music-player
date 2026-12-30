package com.example.lanfilebox.cloud

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.lanfilebox.StorageOperations
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class DriveFileEntry(
  val id: String,
  val name: String,
  val mimeType: String,
  val isFolder: Boolean,
  val sizeBytes: Long,
  val modifiedTimeIso: String,
  val modifiedDisplay: String,
  val parents: List<String> = emptyList(),
  val webViewLink: String? = null,
) {
  val isGoogleWorkspaceDoc: Boolean
    get() = mimeType.startsWith("application/vnd.google-apps.") && mimeType != GoogleDriveClient.MIME_FOLDER

  fun effectiveDownloadName(): String {
    val clean = StorageOperations.sanitizeEntryName(name).ifBlank { "drive_file" }
    val export = GoogleDriveClient.exportSpecForMime(mimeType) ?: return clean
    return if (clean.endsWith(export.extension, ignoreCase = true)) clean else clean + export.extension
  }

  fun toStorageFileEntry(): StorageOperations.FileEntry {
    val effectiveName = if (isFolder) name else effectiveDownloadName()
    val kind =
      if (isFolder) "folder"
      else StorageOperations.classifyKind(effectiveName, false)
    return StorageOperations.FileEntry(
      name = name,
      path = "${GoogleDriveClient.PATH_PREFIX}$id",
      isDirectory = isFolder,
      size = if (isFolder) 0L else sizeBytes,
      modified = modifiedDisplay,
      kind = kind,
      hasThumb = false,
    )
  }
}

data class DriveExportSpec(
  val mimeType: String,
  val extension: String,
)

/**
 * Pure HTTPS REST v3 client for Google Drive API (list, search, streaming upload, download, folder ops).
 */
object GoogleDriveClient {
  const val PATH_PREFIX = "/gdrive/"
  const val ROOT_FOLDER_ID = "root"
  const val MIME_FOLDER = "application/vnd.google-apps.folder"
  private const val FILES_ENDPOINT = "https://www.googleapis.com/drive/v3/files"
  private const val UPLOAD_ENDPOINT = "https://www.googleapis.com/upload/drive/v3/files"
  private const val FILE_FIELDS = "id,name,mimeType,size,modifiedTime,parents,webViewLink"
  private const val LIST_FIELDS = "nextPageToken,files($FILE_FIELDS)"
  private const val MULTIPART_THRESHOLD_BYTES = 1_024L * 1_024L
  private const val BUFFER_BYTES = 32 * 1024
  private const val CONNECT_TIMEOUT_MS = 15_000
  private const val READ_TIMEOUT_MS = 60_000

  private val VALID_DRIVE_ID = Regex("^[a-zA-Z0-9_\\-.]{1,256}$")

  fun isValidDriveId(id: String): Boolean = VALID_DRIVE_ID.matches(id)

  fun driveIdFromPath(path: String): String? {
    if (!path.startsWith(PATH_PREFIX)) return null
    val raw = path.removePrefix(PATH_PREFIX).trim()
    return raw.takeIf { isValidDriveId(it) }
  }

  fun escapeDriveQueryLiteral(value: String): String {
    return value
      .replace("\\", "\\\\")
      .replace("'", "\\'")
  }

  fun exportSpecForMime(mimeType: String): DriveExportSpec? {
    return when (mimeType) {
      "application/vnd.google-apps.document" -> DriveExportSpec("application/pdf", ".pdf")
      "application/vnd.google-apps.spreadsheet" ->
        DriveExportSpec("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ".xlsx")
      "application/vnd.google-apps.presentation" -> DriveExportSpec("application/pdf", ".pdf")
      "application/vnd.google-apps.drawing" -> DriveExportSpec("image/png", ".png")
      "application/vnd.google-apps.script" -> DriveExportSpec("application/vnd.google-apps.script+json", ".json")
      else -> null
    }
  }

  fun formatIsoTimestamp(iso: String): String {
    if (iso.isBlank()) return ""
    val patterns =
      listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        "yyyy-MM-dd'T'HH:mm:ssX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
      )
    for (pattern in patterns) {
      val parsed =
        runCatching {
          SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
          }.parse(iso)
        }.getOrNull()
      if (parsed != null) {
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(parsed.time))
      }
    }
    return iso.take(16).replace('T', ' ')
  }

  fun parseDriveFileObject(obj: JSONObject): DriveFileEntry? {
    val id = obj.optString("id", "").trim()
    if (!isValidDriveId(id)) return null
    val name = obj.optString("name", "").trim().ifBlank { "Untitled" }
    val mime = obj.optString("mimeType", "application/octet-stream").trim()
    val isFolder = mime == MIME_FOLDER
    val sizeBytes = obj.optString("size", "").toLongOrNull() ?: obj.optLong("size", 0L)
    val modifiedIso = obj.optString("modifiedTime", "")
    val parentsArr = obj.optJSONArray("parents")
    val parents =
      buildList {
        if (parentsArr != null) {
          for (i in 0 until parentsArr.length()) {
            val pid = parentsArr.optString(i, "").trim()
            if (pid.isNotEmpty()) add(pid)
          }
        }
      }
    val link = obj.optString("webViewLink", "").takeIf { it.isNotBlank() }
    return DriveFileEntry(
      id = id,
      name = name,
      mimeType = mime,
      isFolder = isFolder,
      sizeBytes = sizeBytes.coerceAtLeast(0L),
      modifiedTimeIso = modifiedIso,
      modifiedDisplay = formatIsoTimestamp(modifiedIso),
      parents = parents,
      webViewLink = link,
    )
  }

  fun parseFilesListJson(jsonStr: String): Pair<List<DriveFileEntry>, String?> {
    val root = JSONObject(jsonStr)
    val nextPage = root.optString("nextPageToken", "").takeIf { it.isNotBlank() }
    val filesArr = root.optJSONArray("files") ?: JSONArray()
    val items = ArrayList<DriveFileEntry>(filesArr.length())
    for (i in 0 until filesArr.length()) {
      val itemObj = filesArr.optJSONObject(i) ?: continue
      parseDriveFileObject(itemObj)?.let { items.add(it) }
    }
    return items to nextPage
  }

  fun listFiles(
    accessToken: String,
    folderId: String = ROOT_FOLDER_ID,
    query: String = "",
    pageSize: Int = 100,
    pageToken: String? = null,
  ): Result<List<DriveFileEntry>> {
    return runCatching {
      require(isValidDriveId(folderId)) { "Invalid Google Drive folder ID." }
      val trimmedQuery = query.trim()
      val driveQuery =
        if (trimmedQuery.isNotEmpty()) {
          "name contains '${escapeDriveQueryLiteral(trimmedQuery)}' and trashed = false"
        } else {
          "'${escapeDriveQueryLiteral(folderId)}' in parents and trashed = false"
        }
      val urlBuilder =
        StringBuilder(FILES_ENDPOINT)
          .append("?q=").append(urlEncode(driveQuery))
          .append("&fields=").append(urlEncode(LIST_FIELDS))
          .append("&orderBy=").append(urlEncode("folder,name_natural"))
          .append("&pageSize=").append(pageSize.coerceIn(1, 200))
          .append("&supportsAllDrives=true&includeItemsFromAllDrives=true")
      if (!pageToken.isNullOrBlank()) {
        urlBuilder.append("&pageToken=").append(urlEncode(pageToken))
      }

      val body = executeJsonRequest(urlBuilder.toString(), "GET", accessToken, payloadJson = null)
      parseFilesListJson(body).first
    }
  }

  fun createFolder(
    accessToken: String,
    parentFolderId: String = ROOT_FOLDER_ID,
    folderName: String,
  ): Result<DriveFileEntry> {
    return runCatching {
      require(isValidDriveId(parentFolderId)) { "Invalid parent folder ID." }
      val cleanName =
        StorageOperations.sanitizeEntryName(folderName).ifBlank {
          throw IllegalArgumentException("Folder name cannot be empty.")
        }
      val metadata =
        JSONObject().apply {
          put("name", cleanName)
          put("mimeType", MIME_FOLDER)
          put("parents", JSONArray().put(parentFolderId))
        }
      val url = "$FILES_ENDPOINT?fields=${urlEncode(FILE_FIELDS)}&supportsAllDrives=true"
      val resp = executeJsonRequest(url, "POST", accessToken, metadata.toString())
      parseDriveFileObject(JSONObject(resp))
        ?: throw IllegalStateException("Unexpected response creating Drive folder.")
    }
  }

  fun renameFile(
    accessToken: String,
    fileId: String,
    newName: String,
  ): Result<DriveFileEntry> {
    return runCatching {
      require(isValidDriveId(fileId)) { "Invalid Drive item ID." }
      val cleanName =
        StorageOperations.sanitizeEntryName(newName).ifBlank {
          throw IllegalArgumentException("Name cannot be empty.")
        }
      val body = JSONObject().apply { put("name", cleanName) }.toString()
      val url = "$FILES_ENDPOINT/$fileId?fields=${urlEncode(FILE_FIELDS)}&supportsAllDrives=true"
      val resp = executeJsonRequest(url, "PATCH", accessToken, body)
      parseDriveFileObject(JSONObject(resp))
        ?: throw IllegalStateException("Unexpected response renaming Drive item.")
    }
  }

  fun trashFile(
    accessToken: String,
    fileId: String,
  ): Result<Unit> {
    return runCatching {
      require(isValidDriveId(fileId)) { "Invalid Drive item ID." }
      val body = JSONObject().apply { put("trashed", true) }.toString()
      val url = "$FILES_ENDPOINT/$fileId?fields=id,trashed&supportsAllDrives=true"
      executeJsonRequest(url, "PATCH", accessToken, body)
      Unit
    }
  }

  fun uploadUri(
    context: Context,
    accessToken: String,
    uri: Uri,
    parentFolderId: String = ROOT_FOLDER_ID,
  ): Result<DriveFileEntry> {
    return runCatching {
      val resolver = context.contentResolver
      var displayName = "upload_${System.currentTimeMillis()}"
      var contentLength = -1L

      resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
          val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
          if (nameIdx >= 0) {
            c.getString(nameIdx)?.trim()?.takeIf { it.isNotEmpty() }?.let { displayName = it }
          }
          if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
            contentLength = c.getLong(sizeIdx)
          }
        }
      }

      val cleanName =
        StorageOperations.sanitizeEntryName(displayName).ifBlank {
          "file_${System.currentTimeMillis()}"
        }
      val mimeType =
        resolver.getType(uri)?.trim()?.takeIf { it.isNotEmpty() }
          ?: guessMimeFromName(cleanName)

      resolver.openInputStream(uri)?.use { input ->
        uploadFileStream(
          accessToken = accessToken,
          parentFolderId = parentFolderId,
          fileName = cleanName,
          mimeType = mimeType,
          contentLength = contentLength,
          inputStream = input,
        ).getOrThrow()
      } ?: throw IllegalStateException("Unable to read selected file.")
    }
  }

  fun uploadLocalFile(
    accessToken: String,
    file: File,
    parentFolderId: String = ROOT_FOLDER_ID,
  ): Result<DriveFileEntry> {
    return runCatching {
      require(file.exists() && file.isFile && file.canRead()) {
        "Cannot read local file '${file.name}'."
      }
      val cleanName = StorageOperations.sanitizeEntryName(file.name).ifBlank { "file" }
      val mimeType = guessMimeFromName(cleanName)
      FileInputStream(file).use { input ->
        uploadFileStream(
          accessToken = accessToken,
          parentFolderId = parentFolderId,
          fileName = cleanName,
          mimeType = mimeType,
          contentLength = file.length(),
          inputStream = input,
        ).getOrThrow()
      }
    }
  }

  fun uploadFileStream(
    accessToken: String,
    parentFolderId: String = ROOT_FOLDER_ID,
    fileName: String,
    mimeType: String,
    contentLength: Long,
    inputStream: InputStream,
  ): Result<DriveFileEntry> {
    return runCatching {
      require(isValidDriveId(parentFolderId)) { "Invalid Google Drive destination folder." }
      val cleanName = StorageOperations.sanitizeEntryName(fileName).ifBlank { "upload" }
      val safeMime = mimeType.trim().ifBlank { "application/octet-stream" }.take(120)
      val metadataJson =
        JSONObject().apply {
          put("name", cleanName)
          put("parents", JSONArray().put(parentFolderId))
        }.toString()

      if (contentLength in 0L..MULTIPART_THRESHOLD_BYTES) {
        uploadMultipart(
          accessToken = accessToken,
          metadataJson = metadataJson,
          mimeType = safeMime,
          inputStream = inputStream,
        )
      } else {
        uploadResumable(
          accessToken = accessToken,
          metadataJson = metadataJson,
          mimeType = safeMime,
          contentLength = contentLength,
          inputStream = inputStream,
        )
      }
    }
  }

  private fun uploadMultipart(
    accessToken: String,
    metadataJson: String,
    mimeType: String,
    inputStream: InputStream,
  ): DriveFileEntry {
    val boundary = "lanfilebox_${UUID.randomUUID().toString().replace("-", "")}"
    val url = URL("$UPLOAD_ENDPOINT?uploadType=multipart&fields=${urlEncode(FILE_FIELDS)}&supportsAllDrives=true")
    val conn = (url.openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      connectTimeout = CONNECT_TIMEOUT_MS
      readTimeout = READ_TIMEOUT_MS
      doInput = true
      doOutput = true
      useCaches = false
      setRequestProperty("Authorization", "Bearer $accessToken")
      setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
    }
    try {
      BufferedOutputStream(conn.outputStream).use { out ->
        val header =
          "--$boundary\r\n" +
            "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
            metadataJson + "\r\n" +
            "--$boundary\r\n" +
            "Content-Type: $mimeType\r\n\r\n"
        out.write(header.toByteArray(StandardCharsets.UTF_8))
        val buf = ByteArray(BUFFER_BYTES)
        while (true) {
          val n = inputStream.read(buf)
          if (n <= 0) break
          out.write(buf, 0, n)
        }
        out.write("\r\n--$boundary--\r\n".toByteArray(StandardCharsets.UTF_8))
        out.flush()
      }
      val respText = readResponseOrThrow(conn)
      return parseDriveFileObject(JSONObject(respText))
        ?: throw IllegalStateException("Upload succeeded but Drive returned invalid metadata.")
    } finally {
      conn.disconnect()
    }
  }

  private fun uploadResumable(
    accessToken: String,
    metadataJson: String,
    mimeType: String,
    contentLength: Long,
    inputStream: InputStream,
  ): DriveFileEntry {
    val initUrl =
      URL("$UPLOAD_ENDPOINT?uploadType=resumable&fields=${urlEncode(FILE_FIELDS)}&supportsAllDrives=true")
    val initConn = (initUrl.openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      connectTimeout = CONNECT_TIMEOUT_MS
      readTimeout = READ_TIMEOUT_MS
      doInput = true
      doOutput = true
      useCaches = false
      setRequestProperty("Authorization", "Bearer $accessToken")
      setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      setRequestProperty("X-Upload-Content-Type", mimeType)
      if (contentLength >= 0L) {
        setRequestProperty("X-Upload-Content-Length", contentLength.toString())
      }
    }
    val sessionUri =
      try {
        BufferedOutputStream(initConn.outputStream).use { out ->
          out.write(metadataJson.toByteArray(StandardCharsets.UTF_8))
          out.flush()
        }
        readResponseOrThrow(initConn)
        initConn.getHeaderField("Location")
          ?.takeIf { it.startsWith("https://", ignoreCase = true) }
          ?: throw IllegalStateException("Google Drive did not return a valid resumable upload URL.")
      } finally {
        initConn.disconnect()
      }

    // Stream file bytes directly without buffering into RAM.
    val uploadConn = (URL(sessionUri).openConnection() as HttpURLConnection).apply {
      requestMethod = "PUT"
      connectTimeout = CONNECT_TIMEOUT_MS
      readTimeout = READ_TIMEOUT_MS * 3
      doInput = true
      doOutput = true
      useCaches = false
      setRequestProperty("Authorization", "Bearer $accessToken")
      setRequestProperty("Content-Type", mimeType)
      if (contentLength >= 0L) {
        setFixedLengthStreamingMode(contentLength)
      } else {
        setChunkedStreamingMode(64 * 1024)
      }
    }
    try {
      BufferedOutputStream(uploadConn.outputStream).use { out ->
        val buf = ByteArray(BUFFER_BYTES)
        while (true) {
          val n = inputStream.read(buf)
          if (n <= 0) break
          out.write(buf, 0, n)
        }
        out.flush()
      }
      val respText = readResponseOrThrow(uploadConn)
      return parseDriveFileObject(JSONObject(respText))
        ?: throw IllegalStateException("Upload completed but Drive returned invalid metadata.")
    } finally {
      uploadConn.disconnect()
    }
  }

  fun downloadFileStream(
    accessToken: String,
    entry: DriveFileEntry,
    outputStream: OutputStream,
  ): Result<Unit> {
    return runCatching {
      require(isValidDriveId(entry.id)) { "Invalid Google Drive file ID." }
      require(!entry.isFolder) { "Folders cannot be downloaded directly." }
      val exportSpec = exportSpecForMime(entry.mimeType)
      val downloadUrl =
        if (exportSpec != null) {
          "$FILES_ENDPOINT/${entry.id}/export?mimeType=${urlEncode(exportSpec.mimeType)}"
        } else {
          "$FILES_ENDPOINT/${entry.id}?alt=media&supportsAllDrives=true"
        }

      val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS * 2
        doInput = true
        setRequestProperty("Authorization", "Bearer $accessToken")
      }
      try {
        val code = conn.responseCode
        if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
          throw DriveUnauthorizedException("Google Drive session expired. Refreshing access...")
        }
        if (code !in 200..299) {
          val errBody = runCatching { conn.errorStream?.bufferedReader()?.readText() }.getOrNull()
          throw IllegalStateException(parseGoogleErrorMessage(code, errBody))
        }
        BufferedInputStream(conn.inputStream, BUFFER_BYTES).use { input ->
          val buf = ByteArray(BUFFER_BYTES)
          while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            outputStream.write(buf, 0, n)
          }
          outputStream.flush()
        }
      } finally {
        conn.disconnect()
      }
    }
  }

  fun downloadToDownloads(
    context: Context,
    accessToken: String,
    entry: DriveFileEntry,
  ): Result<String> {
    return runCatching {
      val cleanName = entry.effectiveDownloadName()
      val effectiveMime =
        exportSpecForMime(entry.mimeType)?.mimeType
          ?: entry.mimeType.takeIf { it.isNotBlank() && !it.startsWith("application/vnd.google-apps.") }
          ?: guessMimeFromName(cleanName)

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values =
          ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, cleanName)
            put(MediaStore.Downloads.MIME_TYPE, effectiveMime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/LANFileBox")
          }
        val resolver = context.contentResolver
        val outUri =
          resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Unable to create file in Downloads.")
        try {
          resolver.openOutputStream(outUri)?.use { out ->
            downloadFileStream(accessToken, entry, out).getOrThrow()
          } ?: throw IllegalStateException("Unable to write downloaded file.")
        } catch (e: Throwable) {
          runCatching { resolver.delete(outUri, null, null) }
          throw e
        }
        "Downloads/LANFileBox/$cleanName"
      } else {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        dir.mkdirs()
        var target = File(dir, cleanName)
        var suffix = 1
        while (target.exists() && suffix <= 999) {
          val base = cleanName.substringBeforeLast('.', cleanName)
          val ext = cleanName.substringAfterLast('.', "")
          val numbered = if (ext.isEmpty()) "${base}_$suffix" else "${base}_$suffix.$ext"
          target = File(dir, numbered)
          suffix++
        }
        try {
          FileOutputStream(target).use { out ->
            downloadFileStream(accessToken, entry, out).getOrThrow()
          }
        } catch (e: Throwable) {
          runCatching { target.delete() }
          throw e
        }
        target.absolutePath
      }
    }
  }

  fun downloadToTempCache(
    context: Context,
    accessToken: String,
    entry: DriveFileEntry,
  ): Result<File> {
    return runCatching {
      val cleanName = entry.effectiveDownloadName()
      val dir = File(context.cacheDir, "gdrive_preview").apply { mkdirs() }
      val target = File(dir, "${entry.id.take(24)}_$cleanName")
      try {
        FileOutputStream(target).use { out ->
          downloadFileStream(accessToken, entry, out).getOrThrow()
        }
      } catch (e: Throwable) {
        runCatching { target.delete() }
        throw e
      }
      target
    }
  }

  private fun executeJsonRequest(
    urlString: String,
    method: String,
    accessToken: String,
    payloadJson: String?,
  ): String {
    val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
      requestMethod = method
      connectTimeout = CONNECT_TIMEOUT_MS
      readTimeout = READ_TIMEOUT_MS
      doInput = true
      useCaches = false
      setRequestProperty("Authorization", "Bearer $accessToken")
      if (payloadJson != null) {
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      }
    }
    return try {
      if (payloadJson != null) {
        BufferedOutputStream(conn.outputStream).use { out ->
          out.write(payloadJson.toByteArray(StandardCharsets.UTF_8))
          out.flush()
        }
      }
      readResponseOrThrow(conn)
    } finally {
      conn.disconnect()
    }
  }

  private fun readResponseOrThrow(conn: HttpURLConnection): String {
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val text =
      stream?.use { input ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        while (true) {
          val n = input.read(buf)
          if (n <= 0) break
          out.write(buf, 0, n)
        }
        out.toString(StandardCharsets.UTF_8.name())
      }.orEmpty()

    if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
      throw DriveUnauthorizedException("Google Drive authorization expired (HTTP 401).")
    }
    if (code !in 200..299) {
      throw IllegalStateException(parseGoogleErrorMessage(code, text))
    }
    return text
  }

  private fun parseGoogleErrorMessage(statusCode: Int, rawBody: String?): String {
    val extracted =
      runCatching {
        if (rawBody.isNullOrBlank()) null
        else JSONObject(rawBody).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
      }.getOrNull()
    return extracted ?: "Google Drive request failed (HTTP $statusCode)."
  }

  private fun guessMimeFromName(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
    if (ext.isBlank()) return "application/octet-stream"
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
  }

  private fun urlEncode(value: String): String =
    URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
