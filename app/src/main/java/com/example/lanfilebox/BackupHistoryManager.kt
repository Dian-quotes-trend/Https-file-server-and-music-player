package com.example.lanfilebox

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class BackupSnapshotEntry(
  val id: String,
  val fileName: String,
  val label: String,
  val createdAtMs: Long,
  val appVersion: String,
  val byteSize: Long,
  val includeSettings: Boolean,
  val includeWhatsAppAuth: Boolean,
  val includeWhatsAppStore: Boolean,
  val settingsGroups: Int,
  val authFileCount: Int,
  val storeFileCount: Int,
  val configFileCount: Int,
  val lastVerifiedAtMs: Long? = null,
  val verifiedOk: Boolean? = null,
  val isSafetySnapshot: Boolean = false,
)

data class BackupHistoryState(
  val snapshots: List<BackupSnapshotEntry> = emptyList(),
  val totalBytesUsed: Long = 0L,
  val maxSnapshots: Int = BackupHistoryManager.DEFAULT_MAX_SNAPSHOTS,
  val maxStorageMb: Int = BackupHistoryManager.DEFAULT_MAX_STORAGE_MB,
)

sealed class BackupSnapshotOutcome {
  data class Success(val entry: BackupSnapshotEntry, val message: String) : BackupSnapshotOutcome()
  data class Error(val message: String) : BackupSnapshotOutcome()
}

/**
 * Manages local versioned encrypted (.lfbbackup) snapshots for recovery, integrity verification,
 * retention pruning, and pre-restore safety checkpoints.
 */
object BackupHistoryManager {
  const val SNAPSHOT_DIR_NAME = "backup_snapshots"
  const val DEFAULT_MAX_SNAPSHOTS = 5
  const val DEFAULT_MAX_STORAGE_MB = 100
  val ALLOWED_MAX_SNAPSHOTS = listOf(3, 5, 10)
  val ALLOWED_MAX_STORAGE_MB = listOf(50, 100, 250)

  private const val PREFS_NAME = "lan_filebox_backup_history"
  private const val KEY_MAX_SNAPSHOTS = "max_snapshots"
  private const val KEY_MAX_STORAGE_MB = "max_storage_mb"
  private const val INDEX_FILE_NAME = "snapshots.json"
  private const val STREAM_BUF = 64 * 1024

  private val lock = Any()
  @Volatile private var initialized = false
  private val snapshotsList = mutableListOf<BackupSnapshotEntry>()
  private var maxSnapshots = DEFAULT_MAX_SNAPSHOTS
  private var maxStorageMb = DEFAULT_MAX_STORAGE_MB

  private val _state = MutableStateFlow(BackupHistoryState())
  val state: StateFlow<BackupHistoryState> = _state.asStateFlow()

  fun init(context: Context): BackupHistoryState {
    val appCtx = context.applicationContext
    synchronized(lock) {
      if (initialized) return _state.value
      loadLocked(appCtx)
      initialized = true
      return _state.value
    }
  }

  fun getState(context: Context): BackupHistoryState {
    if (!initialized) return init(context)
    return _state.value
  }

  fun updateRetentionConfig(
    context: Context,
    newMaxSnapshots: Int,
    newMaxStorageMb: Int,
  ): BackupHistoryState {
    val appCtx = context.applicationContext
    val safeCount = newMaxSnapshots.coerceIn(1, 20)
    val safeMb = newMaxStorageMb.coerceIn(10, 2048)
    synchronized(lock) {
      if (!initialized) loadLocked(appCtx)
      maxSnapshots = safeCount
      maxStorageMb = safeMb
      appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putInt(KEY_MAX_SNAPSHOTS, safeCount)
        .putInt(KEY_MAX_STORAGE_MB, safeMb)
        .apply()
      pruneLocked(appCtx)
      saveAndPublishLocked(appCtx)
      initialized = true
      return _state.value
    }
  }

  fun createSnapshot(
    context: Context,
    password: String,
    options: BackupOptions,
    label: String? = null,
    isSafetySnapshot: Boolean = false,
  ): BackupSnapshotOutcome {
    val appCtx = context.applicationContext
    val dir = snapshotsDir(appCtx)
    val snapshotId = "snap_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    val fileName = "$snapshotId.${AppBackupManager.FILE_EXTENSION}"
    val finalFile = File(dir, fileName)
    val tempFile = File(dir, "$fileName.tmp")

    val exportOutcome =
      try {
        BufferedOutputStream(tempFile.outputStream(), STREAM_BUF).use { out ->
          AppBackupManager.exportToStream(appCtx, out, password, options)
        }
      } catch (e: Exception) {
        tempFile.delete()
        return BackupSnapshotOutcome.Error(e.localizedMessage ?: "Failed to write encrypted snapshot.")
      }

    when (exportOutcome) {
      is BackupOutcome.Error -> {
        tempFile.delete()
        return BackupSnapshotOutcome.Error(exportOutcome.message)
      }
      is BackupOutcome.Success -> {
        if (!tempFile.renameTo(finalFile)) {
          runCatching {
            tempFile.copyTo(finalFile, overwrite = true)
          }.onFailure { err ->
            tempFile.delete()
            return BackupSnapshotOutcome.Error(err.localizedMessage ?: "Failed to store snapshot file.")
          }
          tempFile.delete()
        }
        val summary = exportOutcome.summary
        val entry =
          BackupSnapshotEntry(
            id = snapshotId,
            fileName = fileName,
            label =
              label?.trim()?.takeIf { it.isNotBlank() }
                ?: if (isSafetySnapshot) "Pre-restore safety checkpoint" else "Encrypted snapshot",
            createdAtMs = summary.createdAtMs,
            appVersion = summary.appVersion,
            byteSize = finalFile.length(),
            includeSettings = summary.includedSettings,
            includeWhatsAppAuth = summary.includedWhatsAppAuth,
            includeWhatsAppStore = summary.includedWhatsAppStore,
            settingsGroups = summary.settingsGroupsRestoredOrSaved,
            authFileCount = summary.authFileCount,
            storeFileCount = summary.storeFileCount,
            configFileCount = summary.configFileCount,
            lastVerifiedAtMs = summary.createdAtMs,
            verifiedOk = true,
            isSafetySnapshot = isSafetySnapshot,
          )
        synchronized(lock) {
          if (!initialized) loadLocked(appCtx)
          snapshotsList.add(0, entry)
          snapshotsList.sortByDescending { it.createdAtMs }
          pruneLocked(appCtx)
          saveAndPublishLocked(appCtx)
          initialized = true
        }
        return BackupSnapshotOutcome.Success(
          entry = entry,
          message = "Snapshot saved (${AppBackupManager.formatByteSize(entry.byteSize)}).",
        )
      }
    }
  }

  fun verifySnapshot(
    context: Context,
    snapshotId: String,
    password: String,
  ): BackupInspectOutcome {
    val appCtx = context.applicationContext
    val file = resolveSnapshotFile(appCtx, snapshotId)
      ?: return BackupInspectOutcome.Error("Snapshot file is missing on disk.")

    val inspectOutcome =
      try {
        BufferedInputStream(file.inputStream(), STREAM_BUF).use { input ->
          AppBackupManager.inspectStream(appCtx, input, password)
        }
      } catch (e: Exception) {
        BackupInspectOutcome.Error(e.localizedMessage ?: "Failed to read snapshot archive.")
      }

    synchronized(lock) {
      if (!initialized) loadLocked(appCtx)
      val idx = snapshotsList.indexOfFirst { it.id == snapshotId }
      if (idx >= 0) {
        val current = snapshotsList[idx]
        snapshotsList[idx] =
          current.copy(
            lastVerifiedAtMs = System.currentTimeMillis(),
            verifiedOk = inspectOutcome is BackupInspectOutcome.Success,
          )
        saveAndPublishLocked(appCtx)
      }
    }
    return inspectOutcome
  }

  fun restoreSnapshot(
    context: Context,
    snapshotId: String,
    password: String,
    saveSafetySnapshotBeforeRestore: Boolean = true,
    onBeforeWhatsAppRestore: () -> Unit = {},
  ): BackupOutcome {
    val appCtx = context.applicationContext
    val file = resolveSnapshotFile(appCtx, snapshotId)
      ?: return BackupOutcome.Error("Snapshot file no longer exists.")

    // Verify archive integrity first before modifying any live data or creating a safety snapshot
    val inspectOutcome = verifySnapshot(appCtx, snapshotId, password)
    if (inspectOutcome is BackupInspectOutcome.Error) {
      return BackupOutcome.Error(inspectOutcome.message)
    }

    // Stage a copy before safety-snapshot pruning can evict the oldest slot (which may be snapshotId)
    val workDir = File(appCtx.cacheDir, "lfb_backup_work").apply { mkdirs() }
    val stagedCopy = File.createTempFile("lfb_snap_restore_", ".${AppBackupManager.FILE_EXTENSION}", workDir)
    return try {
      BufferedInputStream(file.inputStream(), STREAM_BUF).use { input ->
        BufferedOutputStream(stagedCopy.outputStream(), STREAM_BUF).use { out ->
          input.copyTo(out, STREAM_BUF)
        }
      }
      if (saveSafetySnapshotBeforeRestore) {
        createSafetySnapshot(appCtx, password)
      }
      BufferedInputStream(stagedCopy.inputStream(), STREAM_BUF).use { input ->
        AppBackupManager.importFromStream(
          context = appCtx,
          input = input,
          password = password,
          onBeforeWhatsAppRestore = onBeforeWhatsAppRestore,
        )
      }
    } catch (e: Exception) {
      BackupOutcome.Error(e.localizedMessage ?: "Failed to restore snapshot.")
    } finally {
      stagedCopy.delete()
    }
  }

  fun restoreUriWithSafety(
    context: Context,
    srcUri: Uri,
    password: String,
    saveSafetySnapshotBeforeRestore: Boolean = true,
    onBeforeWhatsAppRestore: () -> Unit = {},
  ): BackupOutcome {
    val appCtx = context.applicationContext
    val inspect = AppBackupManager.inspectUri(appCtx, srcUri, password)
    if (inspect is BackupInspectOutcome.Error) {
      return BackupOutcome.Error(inspect.message)
    }
    if (saveSafetySnapshotBeforeRestore) {
      createSafetySnapshot(appCtx, password)
    }
    return AppBackupManager.importFromUri(
      context = appCtx,
      srcUri = srcUri,
      password = password,
      onBeforeWhatsAppRestore = onBeforeWhatsAppRestore,
    )
  }

  fun exportSnapshotToUri(
    context: Context,
    snapshotId: String,
    destUri: Uri,
  ): Pair<Boolean, String> {
    val appCtx = context.applicationContext
    val file = resolveSnapshotFile(appCtx, snapshotId)
      ?: return false to "Snapshot file not found."
    return try {
      val out = appCtx.contentResolver.openOutputStream(destUri, "wt")
        ?: return false to "Could not open destination file."
      out.use { output ->
        BufferedInputStream(file.inputStream(), STREAM_BUF).use { input ->
          input.copyTo(output, STREAM_BUF)
        }
        output.flush()
      }
      true to "Exported encrypted snapshot (${AppBackupManager.formatByteSize(file.length())})."
    } catch (e: Exception) {
      false to (e.localizedMessage ?: "Failed to export snapshot.")
    }
  }

  fun deleteSnapshot(context: Context, snapshotId: String): Boolean {
    val appCtx = context.applicationContext
    synchronized(lock) {
      if (!initialized) loadLocked(appCtx)
      val idx = snapshotsList.indexOfFirst { it.id == snapshotId }
      if (idx < 0) return false
      val entry = snapshotsList.removeAt(idx)
      resolveSnapshotFileLocked(appCtx, entry.fileName)?.delete()
      saveAndPublishLocked(appCtx)
      return true
    }
  }

  internal fun getSnapshotFile(context: Context, snapshotId: String): File? {
    return resolveSnapshotFile(context.applicationContext, snapshotId)
  }

  internal fun resetForTest(context: Context) {
    val appCtx = context.applicationContext
    synchronized(lock) {
      snapshotsList.clear()
      maxSnapshots = DEFAULT_MAX_SNAPSHOTS
      maxStorageMb = DEFAULT_MAX_STORAGE_MB
      appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
      snapshotsDir(appCtx).deleteRecursively()
      _state.value = BackupHistoryState()
      initialized = false
    }
  }

  private fun createSafetySnapshot(appCtx: Context, password: String) {
    val safePass = if (password.length >= AppBackupManager.MIN_PASSWORD_LENGTH) password else return
    runCatching {
      createSnapshot(
        context = appCtx,
        password = safePass,
        options = BackupOptions(
          includeSettings = true,
          includeWhatsAppAuth = true,
          includeWhatsAppStore = true,
        ),
        label = "Pre-restore safety checkpoint",
        isSafetySnapshot = true,
      )
    }
  }

  private fun snapshotsDir(appCtx: Context): File {
    return File(appCtx.filesDir, SNAPSHOT_DIR_NAME).apply { mkdirs() }
  }

  private fun resolveSnapshotFile(appCtx: Context, snapshotId: String): File? {
    synchronized(lock) {
      if (!initialized) loadLocked(appCtx)
      val entry = snapshotsList.firstOrNull { it.id == snapshotId } ?: return null
      return resolveSnapshotFileLocked(appCtx, entry.fileName)?.takeIf { it.isFile }
    }
  }

  private fun resolveSnapshotFileLocked(appCtx: Context, fileName: String): File? {
    val base = snapshotsDir(appCtx).canonicalFile
    val candidate = File(base, fileName).canonicalFile
    return if (candidate.parentFile == base) candidate else null
  }

  private fun pruneLocked(appCtx: Context) {
    snapshotsList.sortByDescending { it.createdAtMs }
    while (snapshotsList.size > maxSnapshots && snapshotsList.size > 1) {
      val removed = snapshotsList.removeAt(snapshotsList.lastIndex)
      resolveSnapshotFileLocked(appCtx, removed.fileName)?.delete()
    }
    val maxBytes = maxStorageMb.toLong() * 1024L * 1024L
    while (snapshotsList.size > 1 && snapshotsList.sumOf { it.byteSize } > maxBytes) {
      val removed = snapshotsList.removeAt(snapshotsList.lastIndex)
      resolveSnapshotFileLocked(appCtx, removed.fileName)?.delete()
    }
  }

  private fun loadLocked(appCtx: Context) {
    snapshotsList.clear()
    val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    maxSnapshots = prefs.getInt(KEY_MAX_SNAPSHOTS, DEFAULT_MAX_SNAPSHOTS).coerceIn(1, 20)
    maxStorageMb = prefs.getInt(KEY_MAX_STORAGE_MB, DEFAULT_MAX_STORAGE_MB).coerceIn(10, 2048)

    val dir = snapshotsDir(appCtx)
    val indexFile = File(dir, INDEX_FILE_NAME)
    if (indexFile.isFile) {
      runCatching {
        val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val id = o.optString("id").trim()
          val fileName = o.optString("fileName").trim()
          if (id.isEmpty() || fileName.isEmpty()) continue
          val file = resolveSnapshotFileLocked(appCtx, fileName) ?: continue
          if (!file.isFile) continue
          snapshotsList.add(
            BackupSnapshotEntry(
              id = id,
              fileName = fileName,
              label = o.optString("label", "Encrypted snapshot"),
              createdAtMs = o.optLong("createdAtMs", file.lastModified()),
              appVersion = o.optString("appVersion", "unknown"),
              byteSize = file.length(),
              includeSettings = o.optBoolean("includeSettings", true),
              includeWhatsAppAuth = o.optBoolean("includeWhatsAppAuth", true),
              includeWhatsAppStore = o.optBoolean("includeWhatsAppStore", true),
              settingsGroups = o.optInt("settingsGroups", 0),
              authFileCount = o.optInt("authFileCount", 0),
              storeFileCount = o.optInt("storeFileCount", 0),
              configFileCount = o.optInt("configFileCount", 0),
              lastVerifiedAtMs = if (o.has("lastVerifiedAtMs")) o.optLong("lastVerifiedAtMs") else null,
              verifiedOk = if (o.has("verifiedOk")) o.optBoolean("verifiedOk") else null,
              isSafetySnapshot = o.optBoolean("isSafetySnapshot", false),
            ),
          )
        }
      }
    }
    snapshotsList.sortByDescending { it.createdAtMs }
    publishLocked()
  }

  private fun saveAndPublishLocked(appCtx: Context) {
    val dir = snapshotsDir(appCtx)
    runCatching {
      val arr = JSONArray()
      for (item in snapshotsList) {
        val obj = JSONObject().apply {
          put("id", item.id)
          put("fileName", item.fileName)
          put("label", item.label)
          put("createdAtMs", item.createdAtMs)
          put("appVersion", item.appVersion)
          put("byteSize", item.byteSize)
          put("includeSettings", item.includeSettings)
          put("includeWhatsAppAuth", item.includeWhatsAppAuth)
          put("includeWhatsAppStore", item.includeWhatsAppStore)
          put("settingsGroups", item.settingsGroups)
          put("authFileCount", item.authFileCount)
          put("storeFileCount", item.storeFileCount)
          put("configFileCount", item.configFileCount)
          item.lastVerifiedAtMs?.let { put("lastVerifiedAtMs", it) }
          item.verifiedOk?.let { put("verifiedOk", it) }
          put("isSafetySnapshot", item.isSafetySnapshot)
        }
        arr.put(obj)
      }
      val target = File(dir, INDEX_FILE_NAME)
      val tmp = File(dir, "$INDEX_FILE_NAME.tmp")
      tmp.writeText(arr.toString(), Charsets.UTF_8)
      if (!tmp.renameTo(target)) {
        target.writeText(arr.toString(), Charsets.UTF_8)
        tmp.delete()
      }
    }
    publishLocked()
  }

  private fun publishLocked() {
    val list = snapshotsList.toList()
    _state.value =
      BackupHistoryState(
        snapshots = list,
        totalBytesUsed = list.sumOf { it.byteSize },
        maxSnapshots = maxSnapshots,
        maxStorageMb = maxStorageMb,
      )
  }
}
