package com.example.lanfilebox

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import android.util.Log
import com.example.DeviceStats
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class BackupSyncRule(
  val id: String,
  val label: String,
  val sourceDirPath: String,
  val destDirPath: String,
  val enabled: Boolean = true,
)

data class TrustedWifiSyncSummary(
  val timestampMs: Long = 0L,
  val syncedFiles: Int = 0,
  val skippedFiles: Int = 0,
  val errorCount: Int = 0,
  val bytesCopied: Long = 0L,
  val message: String = "",
  val ssid: String? = null,
)

data class TrustedWifiSyncState(
  val rules: List<BackupSyncRule> = emptyList(),
  val isSyncing: Boolean = false,
  val lastSummary: TrustedWifiSyncSummary? = null,
)

/**
 * Incremental folder backup manager triggered automatically when connected to a saved Trusted Wi-Fi
 * network (or manually on demand). Copies new/modified files while skipping identical files.
 */
object TrustedWifiSyncManager {
  private const val TAG = "TrustedWifiSyncManager"
  private const val PREFS_NAME = "lan_filebox_wifi_sync"
  private const val KEY_RULES_JSON = "rules_json"
  private const val KEY_LAST_SUMMARY_JSON = "last_summary_json"
  private const val KEY_LAST_AUTO_ATTEMPT_MS = "last_auto_attempt_ms"
  private const val AUTO_SYNC_COOLDOWN_MS = 15L * 60_000L
  private const val MAX_WALK_DEPTH = 16
  private const val COPY_BUFFER_BYTES = 64 * 1024

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val syncRunning = AtomicBoolean(false)
  private val _state = MutableStateFlow(TrustedWifiSyncState())
  val state: StateFlow<TrustedWifiSyncState> = _state.asStateFlow()

  fun init(context: Context): TrustedWifiSyncState {
    val appCtx = context.applicationContext
    val rules = loadRules(appCtx)
    val summary = loadLastSummary(appCtx)
    val next =
      _state.value.copy(
        rules = rules,
        lastSummary = summary,
      )
    _state.value = next
    return next
  }

  fun addRule(
    context: Context,
    label: String,
    sourceDirPath: String,
    destDirPath: String,
  ): Pair<BackupSyncRule?, String> {
    val appCtx = context.applicationContext
    val cleanLabel = label.trim().ifBlank { File(sourceDirPath.trim()).name.ifBlank { "Backup Rule" } }
    val cleanSrc = sourceDirPath.trim()
    val cleanDst = destDirPath.trim()
    if (cleanSrc.isEmpty() || cleanDst.isEmpty()) {
      return null to "Choose both a source folder and a destination folder."
    }
    val validationErr = validateFolderPair(cleanSrc, cleanDst)
    if (validationErr != null) {
      return null to validationErr
    }
    val existing = loadRules(appCtx)
    if (existing.any { it.sourceDirPath == cleanSrc && it.destDirPath == cleanDst }) {
      return null to "This backup folder pair already exists."
    }
    val rule =
      BackupSyncRule(
        id = UUID.randomUUID().toString().take(8),
        label = cleanLabel,
        sourceDirPath = cleanSrc,
        destDirPath = cleanDst,
        enabled = true,
      )
    val updated = existing + rule
    persistRules(appCtx, updated)
    _state.value = _state.value.copy(rules = updated)
    return rule to "Added backup rule '${rule.label}'."
  }

  fun setRuleEnabled(context: Context, ruleId: String, enabled: Boolean) {
    val appCtx = context.applicationContext
    val updated =
      loadRules(appCtx).map { r ->
        if (r.id == ruleId) r.copy(enabled = enabled) else r
      }
    persistRules(appCtx, updated)
    _state.value = _state.value.copy(rules = updated)
  }

  fun removeRule(context: Context, ruleId: String) {
    val appCtx = context.applicationContext
    val updated = loadRules(appCtx).filterNot { it.id == ruleId }
    persistRules(appCtx, updated)
    _state.value = _state.value.copy(rules = updated)
  }

  /**
   * Called by [TrustedWifiMonitor.checkNow] when Wi-Fi state is evaluated.
   * Respects cooldown and Doze/low-battery guards for background auto-sync.
   */
  fun onTrustedWifiEvaluated(
    context: Context,
    onTrustedWifi: Boolean,
    ssid: String?,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    if (!onTrustedWifi) return
    val appCtx = context.applicationContext
    val rules = loadRules(appCtx).filter { it.enabled }
    if (rules.isEmpty()) return
    val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val lastAttempt = prefs.getLong(KEY_LAST_AUTO_ATTEMPT_MS, 0L)
    if (lastAttempt > 0L && (nowMs - lastAttempt) in 0L until AUTO_SYNC_COOLDOWN_MS) {
      return
    }
    if (shouldDeferForBattery(appCtx)) {
      Log.i(TAG, "Deferring automatic trusted Wi-Fi backup sync due to low battery / Power Save mode")
      return
    }
    prefs.edit().putLong(KEY_LAST_AUTO_ATTEMPT_MS, nowMs).apply()
    scope.launch {
      runSyncBlocking(appCtx, ssid = ssid, force = false, nowMs = nowMs)
    }
  }

  fun triggerManualSyncAsync(context: Context, ssid: String?) {
    val appCtx = context.applicationContext
    scope.launch {
      runSyncBlocking(appCtx, ssid = ssid, force = true)
    }
  }

  fun runSyncBlocking(
    context: Context,
    ssid: String? = null,
    force: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
  ): TrustedWifiSyncSummary {
    val appCtx = context.applicationContext
    val allRules = loadRules(appCtx)
    val enabledRules = allRules.filter { it.enabled }
    if (enabledRules.isEmpty()) {
      val emptyMsg =
        if (allRules.isEmpty()) "No backup folder rules configured."
        else "All backup folder rules are paused."
      val sum = TrustedWifiSyncSummary(timestampMs = nowMs, message = emptyMsg, ssid = ssid)
      persistLastSummary(appCtx, sum)
      _state.value = _state.value.copy(rules = allRules, isSyncing = false, lastSummary = sum)
      return sum
    }

    if (!syncRunning.compareAndSet(false, true)) {
      return _state.value.lastSummary
        ?: TrustedWifiSyncSummary(timestampMs = nowMs, message = "Backup sync already running.", ssid = ssid)
    }

    _state.value = _state.value.copy(rules = allRules, isSyncing = true)
    var totalSynced = 0
    var totalSkipped = 0
    var totalErrors = 0
    var totalBytes = 0L

    try {
      for (rule in enabledRules) {
        if (!force && shouldDeferForBattery(appCtx)) {
          totalErrors++
          continue
        }
        val res = executeRule(appCtx, rule)
        totalSynced += res.syncedFiles
        totalSkipped += res.skippedFiles
        totalErrors += res.errorCount
        totalBytes += res.bytesCopied
      }
    } finally {
      syncRunning.set(false)
    }

    val statusText =
      buildString {
        if (totalSynced > 0) {
          append("Backed up $totalSynced file(s) (${DeviceStats.formatBytes(totalBytes)})")
        } else {
          append("All $totalSkipped file(s) up to date")
        }
        if (totalErrors > 0) {
          append(" • $totalErrors issue(s)")
        }
        if (!ssid.isNullOrBlank()) {
          append(" on $ssid")
        }
      }
    val summary =
      TrustedWifiSyncSummary(
        timestampMs = nowMs,
        syncedFiles = totalSynced,
        skippedFiles = totalSkipped,
        errorCount = totalErrors,
        bytesCopied = totalBytes,
        message = statusText,
        ssid = ssid,
      )
    persistLastSummary(appCtx, summary)
    _state.value =
      _state.value.copy(
        rules = loadRules(appCtx),
        isSyncing = false,
        lastSummary = summary,
      )
    return summary
  }

  private fun executeRule(context: Context, rule: BackupSyncRule): TrustedWifiSyncSummary {
    if (rule.destDirPath.startsWith("content://") || rule.destDirPath.startsWith("saf://")) {
      val uriStr =
        if (rule.destDirPath.startsWith("saf://")) rule.destDirPath.removePrefix("saf://")
        else rule.destDirPath
      val treeUri = runCatching { Uri.parse(uriStr) }.getOrNull()
      val srcDir = File(rule.sourceDirPath)
      if (treeUri == null || !srcDir.exists() || !srcDir.isDirectory) {
        return TrustedWifiSyncSummary(errorCount = 1)
      }
      return syncLocalDirToSafTree(context, srcDir, treeUri, rule.label)
    }
    val srcDir = File(rule.sourceDirPath)
    val dstDir = File(rule.destDirPath)
    return syncFolderPair(srcDir, dstDir)
  }

  /**
   * Incremental one-way mirror copy from [sourceDir] into [destDir].
   * Skips files whose length and timestamp match, and uses atomic `.tmp` writes.
   */
  fun syncFolderPair(sourceDir: File, destDir: File): TrustedWifiSyncSummary {
    if (!sourceDir.exists() || !sourceDir.isDirectory) {
      return TrustedWifiSyncSummary(errorCount = 1, message = "Source missing: ${sourceDir.path}")
    }
    val validation = validateFolderPair(sourceDir.absolutePath, destDir.absolutePath)
    if (validation != null) {
      return TrustedWifiSyncSummary(errorCount = 1, message = validation)
    }
    if (!destDir.exists() && !destDir.mkdirs()) {
      return TrustedWifiSyncSummary(errorCount = 1, message = "Cannot create destination: ${destDir.path}")
    }

    var synced = 0
    var skipped = 0
    var errors = 0
    var copiedBytes = 0L
    val buf = ByteArray(COPY_BUFFER_BYTES)

    fun walkDir(src: File, srcCanonPath: String, dst: File, depth: Int) {
      if (depth > MAX_WALK_DEPTH) return
      val children = runCatching { src.listFiles() }.getOrNull() ?: return
      for (child in children) {
        if (child.name.startsWith(".")) continue
        val childCanon = runCatching { child.canonicalFile }.getOrNull() ?: continue
        // Skip symlinks pointing outside the source directory tree
        if (childCanon.parentFile?.path != srcCanonPath) continue
        if (child.isDirectory) {
          val subDst = File(dst, child.name)
          if (!subDst.exists() && !subDst.mkdirs()) {
            errors++
            continue
          }
          walkDir(child, childCanon.path, subDst, depth + 1)
        } else if (child.isFile) {
          val target = File(dst, child.name)
          val upToDate =
            target.exists() &&
              target.isFile &&
              target.length() == child.length() &&
              child.lastModified() <= target.lastModified() + 2_000L
          if (upToDate) {
            skipped++
            continue
          }
          val tmp = File(dst, ".${child.name}.tmp_${System.nanoTime()}")
          val copied =
            runCatching {
              FileInputStream(child).use { inp ->
                FileOutputStream(tmp).use { out ->
                  var n: Int
                  while (inp.read(buf).also { n = it } > 0) {
                    out.write(buf, 0, n)
                  }
                  out.flush()
                }
              }
              if (target.exists() && !target.delete()) {
                error("Could not overwrite destination file")
              }
              if (!tmp.renameTo(target)) {
                error("Rename failed")
              }
              runCatching { target.setLastModified(child.lastModified()) }
              true
            }.getOrElse {
              tmp.delete()
              false
            }
          if (copied) {
            synced++
            copiedBytes += child.length().coerceAtLeast(0L)
          } else {
            errors++
          }
        }
      }
    }

    val rootCanon = runCatching { sourceDir.canonicalPath }.getOrNull() ?: sourceDir.absolutePath
    walkDir(sourceDir, rootCanon, destDir, 0)
    return TrustedWifiSyncSummary(
      syncedFiles = synced,
      skippedFiles = skipped,
      errorCount = errors,
      bytesCopied = copiedBytes,
    )
  }

  private fun syncLocalDirToSafTree(
    context: Context,
    srcDir: File,
    treeUri: Uri,
    ruleFolderName: String,
  ): TrustedWifiSyncSummary {
    val cleanSub = ruleFolderName.replace(Regex("[^a-zA-Z0-9._ -]"), "_").trim().ifBlank { "LANFileBoxBackup" }
    val baseRel = "/$cleanSub"
    val baseEntry = SafDriveManager.ensureDirectoryPath(context, treeUri, baseRel)
      ?: return TrustedWifiSyncSummary(errorCount = 1)
    var synced = 0
    var skipped = 0
    var errors = 0
    var copiedBytes = 0L

    fun walkSaf(src: File, relDir: String, depth: Int) {
      if (depth > MAX_WALK_DEPTH) return
      val dirEntry = SafDriveManager.ensureDirectoryPath(context, treeUri, relDir)
      if (dirEntry == null) {
        errors++
        return
      }
      val existingNames =
        SafDriveManager.listChildren(context, treeUri, dirEntry.docId, relDir)
          .associateBy { it.name }
      for (child in src.listFiles().orEmpty()) {
        if (child.name.startsWith(".")) continue
        if (child.isDirectory) {
          walkSaf(child, "$relDir/${child.name}", depth + 1)
        } else if (child.isFile) {
          val match = existingNames[child.name]
          if (match != null && !match.isDirectory && match.sizeBytes == child.length()) {
            skipped++
            continue
          }
          val ok =
            runCatching {
              FileInputStream(child).use { fis ->
                SafDriveManager.writeFileFromStream(context, treeUri, relDir, child.name, fis) != null
              }
            }.getOrDefault(false)
          if (ok) {
            synced++
            copiedBytes += child.length().coerceAtLeast(0L)
          } else {
            errors++
          }
        }
      }
    }

    if (baseEntry.isDirectory) {
      walkSaf(srcDir, baseRel, 0)
    }
    return TrustedWifiSyncSummary(
      syncedFiles = synced,
      skippedFiles = skipped,
      errorCount = errors,
      bytesCopied = copiedBytes,
    )
  }

  internal fun validateFolderPair(sourceDirPath: String, destDirPath: String): String? {
    if (destDirPath.startsWith("content://") || destDirPath.startsWith("saf://")) return null
    val srcCanon = runCatching { File(sourceDirPath).canonicalPath }.getOrNull() ?: sourceDirPath
    val dstCanon = runCatching { File(destDirPath).canonicalPath }.getOrNull() ?: destDirPath
    if (srcCanon == dstCanon) {
      return "Source and destination folders must be different."
    }
    if (dstCanon.startsWith("$srcCanon${File.separator}") || srcCanon.startsWith("$dstCanon${File.separator}")) {
      return "Destination folder cannot be inside or wrap the source folder."
    }
    return null
  }

  private fun shouldDeferForBattery(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    if (runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)) {
      return true
    }
    val intent = runCatching {
      context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull() ?: return false
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging =
      status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
    if (charging || level < 0) return false
    val pct = (level * 100) / scale
    return pct < 15
  }

  private fun loadRules(context: Context): List<BackupSyncRule> {
    val raw =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_RULES_JSON, null)
        ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val id = o.optString("id", "").trim()
          val src = o.optString("sourceDirPath", "").trim()
          val dst = o.optString("destDirPath", "").trim()
          if (id.isEmpty() || src.isEmpty() || dst.isEmpty()) continue
          add(
            BackupSyncRule(
              id = id,
              label = o.optString("label", File(src).name).ifBlank { "Backup" },
              sourceDirPath = src,
              destDirPath = dst,
              enabled = o.optBoolean("enabled", true),
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun persistRules(context: Context, rules: List<BackupSyncRule>) {
    val arr = JSONArray()
    for (r in rules) {
      arr.put(
        JSONObject()
          .put("id", r.id)
          .put("label", r.label)
          .put("sourceDirPath", r.sourceDirPath)
          .put("destDirPath", r.destDirPath)
          .put("enabled", r.enabled)
      )
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_RULES_JSON, arr.toString())
      .apply()
  }

  private fun loadLastSummary(context: Context): TrustedWifiSyncSummary? {
    val raw =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_LAST_SUMMARY_JSON, null)
        ?: return null
    return runCatching {
      val o = JSONObject(raw)
      TrustedWifiSyncSummary(
        timestampMs = o.optLong("timestampMs", 0L),
        syncedFiles = o.optInt("syncedFiles", 0),
        skippedFiles = o.optInt("skippedFiles", 0),
        errorCount = o.optInt("errorCount", 0),
        bytesCopied = o.optLong("bytesCopied", 0L),
        message = o.optString("message", ""),
        ssid = o.optString("ssid", "").takeIf { it.isNotBlank() },
      )
    }.getOrNull()
  }

  private fun persistLastSummary(context: Context, sum: TrustedWifiSyncSummary) {
    val obj =
      JSONObject()
        .put("timestampMs", sum.timestampMs)
        .put("syncedFiles", sum.syncedFiles)
        .put("skippedFiles", sum.skippedFiles)
        .put("errorCount", sum.errorCount)
        .put("bytesCopied", sum.bytesCopied)
        .put("message", sum.message)
        .put("ssid", sum.ssid.orEmpty())
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_LAST_SUMMARY_JSON, obj.toString())
      .apply()
  }

  fun resetForTest(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    _state.value = TrustedWifiSyncState()
  }
}
