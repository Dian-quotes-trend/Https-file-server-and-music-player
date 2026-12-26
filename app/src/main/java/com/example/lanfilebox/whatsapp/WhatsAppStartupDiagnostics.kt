package com.example.lanfilebox.whatsapp

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONObject

/**
 * Ordered startup breadcrumbs persisted synchronously (SharedPreferences.commit + fsync log)
 * so the exact failing stage survives hard native aborts (SIGABRT/SIGSEGV), OOMs, or exit(1).
 */
enum class StartupStage {
  IDLE,
  POST_INSTALL_HANDOFF,
  FGS_START_REQUESTED,
  FGS_ON_START_COMMAND,
  FGS_START_FOREGROUND_OK,
  BOOT_ENGINE_BEGIN,
  RUNTIME_INSPECT_OK,
  EXTRACT_ASSETS_OK,
  LOAD_LIBCPP_BEGIN,
  LOAD_LIBCPP_OK,
  LOAD_LIBNODE_BEGIN,
  LOAD_LIBNODE_OK,
  LOAD_BRIDGE_BEGIN,
  LOAD_BRIDGE_OK,
  JNI_START_NODE_BEGIN,
  JNI_START_NODE_RETURNED,
  HEALTH_CHECK_BEGIN,
  HEALTH_CHECK_OK,
  HEALTH_CHECK_TIMEOUT,
  FAILED,
  STOPPED,
}

enum class StartupCrashPhase(val label: String) {
  BEFORE_JNI("Before entering JNI"),
  INSIDE_JNI_OR_NODE_START("Inside JNI / node::Start"),
  TOOLKIT_INIT("Loading wa-toolkit (android-entry.js)"),
  HTTP_BIND("Binding local loopback API"),
  BAILEYS_START("Starting Baileys client"),
  HEALTH_CHECK("Waiting for /health response"),
  FOREGROUND_SERVICE("Foreground service lifecycle"),
  UNKNOWN("Unknown startup phase"),
}

data class StartupCrashReport(
  val detected: Boolean,
  val phase: StartupCrashPhase,
  val lastStage: StartupStage,
  val exitReason: String = "",
  val exitStatus: Int = -1,
  val exitDescription: String = "",
  val exitTimestampMs: Long = 0L,
  val tombstoneExcerpt: String = "",
  val jsTraceTail: String = "",
  val jsLastError: String = "",
  val javaError: String = "",
  val breadcrumbTail: String = "",
  val recordedAtMs: Long = 0L,
) {
  fun summaryLine(): String {
    val reasonPart =
      if (exitReason.isNotBlank()) {
        val statusLabel =
          if (exitStatus >= 0) " (status=$exitStatus${signalName(exitStatus)?.let { "/$it" }.orEmpty()})" else ""
        " • $exitReason$statusLabel"
      } else {
        ""
      }
    return "${phase.label} at ${lastStage.name}$reasonPart"
  }

  fun formatForUser(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    return buildString {
      appendLine("LAN FileBox WhatsApp Startup Diagnostics")
      appendLine("Phase: ${phase.label} (${phase.name})")
      appendLine("Last stage: ${lastStage.name}")
      if (recordedAtMs > 0L) appendLine("Recorded: ${fmt.format(Date(recordedAtMs))}")
      if (exitReason.isNotBlank()) {
        append("Process exit: $exitReason")
        if (exitStatus >= 0) {
          append(" (status=$exitStatus")
          signalName(exitStatus)?.let { append("/$it") }
          append(')')
        }
        appendLine()
      }
      if (exitTimestampMs > 0L) appendLine("Exit time: ${fmt.format(Date(exitTimestampMs))}")
      if (exitDescription.isNotBlank()) appendLine("Exit detail: $exitDescription")
      if (javaError.isNotBlank()) {
        appendLine("--- Error ---")
        appendLine(javaError.trim())
      }
      if (jsLastError.isNotBlank()) {
        appendLine("--- JS Fatal Error ---")
        appendLine(jsLastError.trim())
      }
      if (jsTraceTail.isNotBlank()) {
        appendLine("--- JS Entry Trace ---")
        appendLine(jsTraceTail.trim())
      }
      if (breadcrumbTail.isNotBlank()) {
        appendLine("--- Startup Breadcrumbs ---")
        appendLine(breadcrumbTail.trim())
      }
      if (tombstoneExcerpt.isNotBlank()) {
        appendLine("--- Exit / Tombstone Trace ---")
        appendLine(tombstoneExcerpt.trim())
      }
    }.trim()
  }

  fun toJson(): JSONObject =
    JSONObject()
      .put("detected", detected)
      .put("phase", phase.name)
      .put("phaseLabel", phase.label)
      .put("lastStage", lastStage.name)
      .put("exitReason", exitReason)
      .put("exitStatus", exitStatus)
      .put("exitDescription", exitDescription)
      .put("exitTimestampMs", exitTimestampMs)
      .put("tombstoneExcerpt", tombstoneExcerpt)
      .put("jsTraceTail", jsTraceTail)
      .put("jsLastError", jsLastError)
      .put("javaError", javaError)
      .put("breadcrumbTail", breadcrumbTail)
      .put("recordedAtMs", recordedAtMs)
      .put("summary", summaryLine())

  companion object {
    fun signalName(status: Int): String? =
      when (status) {
        4 -> "SIGILL"
        5 -> "SIGTRAP"
        6 -> "SIGABRT"
        7 -> "SIGBUS"
        8 -> "SIGFPE"
        9 -> "SIGKILL"
        11 -> "SIGSEGV"
        13 -> "SIGPIPE"
        15 -> "SIGTERM"
        else -> null
      }

    fun fromJson(obj: JSONObject?): StartupCrashReport? {
      obj ?: return null
      if (!obj.optBoolean("detected", false)) return null
      val phase =
        runCatching { StartupCrashPhase.valueOf(obj.optString("phase", StartupCrashPhase.UNKNOWN.name)) }
          .getOrDefault(StartupCrashPhase.UNKNOWN)
      val stage =
        runCatching { StartupStage.valueOf(obj.optString("lastStage", StartupStage.IDLE.name)) }
          .getOrDefault(StartupStage.IDLE)
      return StartupCrashReport(
        detected = true,
        phase = phase,
        lastStage = stage,
        exitReason = obj.optString("exitReason", ""),
        exitStatus = obj.optInt("exitStatus", -1),
        exitDescription = obj.optString("exitDescription", ""),
        exitTimestampMs = obj.optLong("exitTimestampMs", 0L),
        tombstoneExcerpt = obj.optString("tombstoneExcerpt", ""),
        jsTraceTail = obj.optString("jsTraceTail", ""),
        jsLastError = obj.optString("jsLastError", ""),
        javaError = obj.optString("javaError", ""),
        breadcrumbTail = obj.optString("breadcrumbTail", ""),
        recordedAtMs = obj.optLong("recordedAtMs", 0L),
      )
    }
  }
}

/**
 * Captures startup breadcrumbs, JS entry traces, handled errors, and Android 11+
 * ApplicationExitInfo (including native crash signals / tombstone excerpts) so crashes
 * during WhatsApp engine startup are diagnosable directly on the device without ADB.
 */
object WhatsAppStartupDiagnostics {
  private const val TAG = "WaStartupDiag"
  private const val PREFS_NAME = "lan_filebox_wa_startup_diag"
  private const val KEY_IN_PROGRESS = "startup_in_progress"
  private const val KEY_LAST_STAGE = "startup_last_stage"
  private const val KEY_ATTEMPT_AT_MS = "startup_attempt_at_ms"
  private const val KEY_ATTEMPT_PID = "startup_attempt_pid"
  private const val KEY_LAST_REPORT_JSON = "startup_last_report_json"
  private const val KEY_CRASH_LATCHED = "startup_crash_latched"

  private const val STARTUP_LOG_NAME = "wa-startup.log"
  private const val JS_TRACE_LOG_NAME = "wa-entry-trace.log"
  private const val JS_LAST_ERROR_NAME = "wa-last-error.json"
  private const val MAX_LOG_BYTES = 64 * 1024
  private const val MAX_TAIL_CHARS = 1800
  private const val MAX_TOMBSTONE_CHARS = 2400

  private val ioLock = Any()

  @Volatile internal var testExitInfoOverride: (() -> ExitInfoSummary?)? = null
  @Volatile internal var testCurrentPidOverride: Int? = null

  private fun currentPid(): Int = testCurrentPidOverride ?: android.os.Process.myPid()

  internal data class ExitInfoSummary(
    val reason: String,
    val status: Int,
    val description: String,
    val timestampMs: Long,
    val tombstoneExcerpt: String,
  )

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private fun logsDir(context: Context): File =
    WhatsAppKeystoreManager.ensureStorageLayout(context).logsDir

  fun startupLogFile(context: Context): File = File(logsDir(context), STARTUP_LOG_NAME)

  fun jsTraceLogFile(context: Context): File = File(logsDir(context), JS_TRACE_LOG_NAME)

  fun jsLastErrorFile(context: Context): File = File(logsDir(context), JS_LAST_ERROR_NAME)

  fun resetForTest(context: Context) {
    testExitInfoOverride = null
    testCurrentPidOverride = null
    prefs(context).edit().clear().commit()
    runCatching { startupLogFile(context).delete() }
    runCatching { jsTraceLogFile(context).delete() }
    runCatching { jsLastErrorFile(context).delete() }
  }

  fun beginAttempt(context: Context, trigger: String) {
    val now = System.currentTimeMillis()
    val pid = currentPid()
    val stage = StartupStage.POST_INSTALL_HANDOFF
    synchronized(ioLock) {
      runCatching {
        val dir = logsDir(context)
        dir.mkdirs()
        // Rotate previous JS logs cleanly so traces reflect this attempt unambiguously.
        File(dir, JS_TRACE_LOG_NAME).writeText("", StandardCharsets.UTF_8)
        File(dir, JS_LAST_ERROR_NAME).delete()
        val logFile = File(dir, STARTUP_LOG_NAME)
        if (logFile.exists() && logFile.length() > MAX_LOG_BYTES) {
          logFile.writeText("", StandardCharsets.UTF_8)
        }
        appendBreadcrumbLocked(logFile, "=== BEGIN ATTEMPT ($trigger, pid=$pid) ===", now)
      }
      prefs(context).edit()
        .putBoolean(KEY_IN_PROGRESS, true)
        .putBoolean(KEY_CRASH_LATCHED, false)
        .putString(KEY_LAST_STAGE, stage.name)
        .putLong(KEY_ATTEMPT_AT_MS, now)
        .putInt(KEY_ATTEMPT_PID, pid)
        .commit()
    }
    Log.i(TAG, "Startup attempt started ($trigger, pid=$pid)")
  }

  fun markStage(context: Context, stage: StartupStage, detail: String = "") {
    val now = System.currentTimeMillis()
    synchronized(ioLock) {
      runCatching {
        val logFile = startupLogFile(context)
        val line = if (detail.isBlank()) stage.name else "${stage.name}: $detail"
        appendBreadcrumbLocked(logFile, line, now)
      }
      val stillInProgress =
        stage != StartupStage.HEALTH_CHECK_OK &&
          stage != StartupStage.FAILED &&
          stage != StartupStage.STOPPED
      prefs(context).edit()
        .putBoolean(KEY_IN_PROGRESS, stillInProgress)
        .putString(KEY_LAST_STAGE, stage.name)
        .commit()
    }
    Log.i(TAG, if (detail.isBlank()) "Stage: ${stage.name}" else "Stage: ${stage.name} ($detail)")
  }

  fun markHealthy(context: Context) {
    markStage(context, StartupStage.HEALTH_CHECK_OK, "Loopback /health responded OK")
  }

  fun markStopped(context: Context) {
    markStage(context, StartupStage.STOPPED, "Service stopped cleanly")
  }

  fun recordHandledFailure(
    context: Context,
    stage: StartupStage,
    detail: String,
    throwable: Throwable? = null,
  ): StartupCrashReport {
    val now = System.currentTimeMillis()
    val javaTrace =
      if (throwable != null) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        sw.toString().take(MAX_TAIL_CHARS)
      } else {
        detail.take(MAX_TAIL_CHARS)
      }
    val jsTrace = readTail(jsTraceLogFile(context), MAX_TAIL_CHARS)
    val jsErr = readJsLastErrorSummary(context)
    val phase = classifyPhase(stage, jsTrace)
    val report =
      StartupCrashReport(
        detected = true,
        phase = phase,
        lastStage = stage,
        jsTraceTail = jsTrace,
        jsLastError = jsErr,
        javaError = javaTrace,
        breadcrumbTail = readTail(startupLogFile(context), MAX_TAIL_CHARS),
        recordedAtMs = now,
      )
    synchronized(ioLock) {
      runCatching {
        appendBreadcrumbLocked(startupLogFile(context), "FAILED at ${stage.name}: $detail", now)
      }
      prefs(context).edit()
        .putBoolean(KEY_IN_PROGRESS, false)
        .putBoolean(KEY_CRASH_LATCHED, true)
        .putString(KEY_LAST_STAGE, stage.name)
        .putString(KEY_LAST_REPORT_JSON, report.toJson().toString())
        .commit()
    }
    Log.e(TAG, "Handled startup failure: ${report.summaryLine()} | $detail", throwable)
    return report
  }

  /**
   * Checks whether a previous startup attempt died abruptly (native crash, SIGABRT, SIGSEGV,
   * process.exit(1), or uncaught fatal exception). Clears the in-progress flag immediately so
   * reopening the app never loops or forces a manual force-stop.
   */
  fun inspectPreviousRun(context: Context): StartupCrashReport? {
    val p = prefs(context)
    val inProgress = p.getBoolean(KEY_IN_PROGRESS, false)
    if (!inProgress) {
      return getLastCrashReport(context)
    }

    // Do NOT falsely flag a crash when the current OS process is actively mid-startup
    // (e.g., Web UI polling /api/wa/engine/info or Activity resuming while Node boots).
    val attemptPid = p.getInt(KEY_ATTEMPT_PID, -1)
    if (attemptPid > 0 && attemptPid == currentPid()) {
      return getLastCrashReport(context)
    }

    val lastStage =
      runCatching { StartupStage.valueOf(p.getString(KEY_LAST_STAGE, StartupStage.IDLE.name).orEmpty()) }
        .getOrDefault(StartupStage.IDLE)
    val attemptAtMs = p.getLong(KEY_ATTEMPT_AT_MS, 0L)
    val jsTrace = readTail(jsTraceLogFile(context), MAX_TAIL_CHARS)
    val jsErr = readJsLastErrorSummary(context)
    val exitInfo = testExitInfoOverride?.invoke() ?: readLatestExitInfo(context, attemptAtMs)
    val phase = classifyPhase(lastStage, jsTrace)
    val now = System.currentTimeMillis()
    val report =
      StartupCrashReport(
        detected = true,
        phase = phase,
        lastStage = lastStage,
        exitReason = exitInfo?.reason.orEmpty(),
        exitStatus = exitInfo?.status ?: -1,
        exitDescription = exitInfo?.description.orEmpty(),
        exitTimestampMs = exitInfo?.timestampMs ?: 0L,
        tombstoneExcerpt = exitInfo?.tombstoneExcerpt.orEmpty(),
        jsTraceTail = jsTrace,
        jsLastError = jsErr,
        javaError = "",
        breadcrumbTail = readTail(startupLogFile(context), MAX_TAIL_CHARS),
        recordedAtMs = now,
      )

    synchronized(ioLock) {
      runCatching {
        appendBreadcrumbLocked(
          startupLogFile(context),
          "RECOVERED abrupt termination: ${report.summaryLine()}",
          now,
        )
      }
      p.edit()
        .putBoolean(KEY_IN_PROGRESS, false)
        .putBoolean(KEY_CRASH_LATCHED, true)
        .putString(KEY_LAST_REPORT_JSON, report.toJson().toString())
        .commit()
    }
    Log.e(TAG, "Recovered abrupt WhatsApp startup termination: ${report.summaryLine()}")
    return report
  }

  fun getLastCrashReport(context: Context): StartupCrashReport? {
    val raw = prefs(context).getString(KEY_LAST_REPORT_JSON, "").orEmpty()
    if (raw.isBlank()) return null
    return runCatching { StartupCrashReport.fromJson(JSONObject(raw)) }.getOrNull()
  }

  fun isCrashLatched(context: Context): Boolean =
    prefs(context).getBoolean(KEY_CRASH_LATCHED, false)

  fun clearCrashReport(context: Context) {
    prefs(context).edit()
      .putBoolean(KEY_CRASH_LATCHED, false)
      .remove(KEY_LAST_REPORT_JSON)
      .apply()
  }

  fun readJsLastErrorSummary(context: Context): String {
    val file = jsLastErrorFile(context)
    if (!file.isFile) return ""
    return runCatching {
      val raw = file.readText(StandardCharsets.UTF_8).trim()
      if (raw.isBlank()) return@runCatching ""
      val obj = JSONObject(raw)
      val stage = obj.optString("stage", "")
      val msg = obj.optString("message", "")
      val stack = obj.optString("stack", "")
      buildString {
        if (stage.isNotBlank()) append("[$stage] ")
        if (msg.isNotBlank()) appendLine(msg)
        if (stack.isNotBlank()) append(stack)
      }.trim().take(MAX_TAIL_CHARS)
    }.getOrDefault("")
  }

  internal fun classifyPhase(lastStage: StartupStage, jsTrace: String): StartupCrashPhase {
    if (jsTrace.contains("JS_WA_START_BEGIN")) return StartupCrashPhase.BAILEYS_START
    if (jsTrace.contains("JS_LISTEN_OK")) return StartupCrashPhase.HEALTH_CHECK
    if (jsTrace.contains("JS_LISTEN_BEGIN")) return StartupCrashPhase.HTTP_BIND
    if (jsTrace.contains("JS_ENTRY_LOADED") ||
      jsTrace.contains("JS_REQUIRE_") ||
      jsTrace.contains("JS_CONFIG_BUILT") ||
      jsTrace.contains("JS_CREATE_SERVER_OK")
    ) {
      return StartupCrashPhase.TOOLKIT_INIT
    }
    return when (lastStage) {
      StartupStage.FGS_START_REQUESTED,
      StartupStage.FGS_ON_START_COMMAND,
      StartupStage.FGS_START_FOREGROUND_OK -> StartupCrashPhase.FOREGROUND_SERVICE
      StartupStage.POST_INSTALL_HANDOFF,
      StartupStage.BOOT_ENGINE_BEGIN,
      StartupStage.RUNTIME_INSPECT_OK,
      StartupStage.EXTRACT_ASSETS_OK,
      StartupStage.LOAD_LIBCPP_BEGIN,
      StartupStage.LOAD_LIBCPP_OK,
      StartupStage.LOAD_LIBNODE_BEGIN,
      StartupStage.LOAD_LIBNODE_OK,
      StartupStage.LOAD_BRIDGE_BEGIN,
      StartupStage.LOAD_BRIDGE_OK -> StartupCrashPhase.BEFORE_JNI
      StartupStage.JNI_START_NODE_BEGIN,
      StartupStage.JNI_START_NODE_RETURNED -> StartupCrashPhase.INSIDE_JNI_OR_NODE_START
      StartupStage.HEALTH_CHECK_BEGIN,
      StartupStage.HEALTH_CHECK_TIMEOUT -> StartupCrashPhase.HEALTH_CHECK
      else -> StartupCrashPhase.UNKNOWN
    }
  }

  private fun readLatestExitInfo(context: Context, minTimestampMs: Long): ExitInfoSummary? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    return runCatching {
      val am = context.getSystemService(ActivityManager::class.java) ?: return null
      val list = am.getHistoricalProcessExitReasons(context.packageName, 0, 8)
      val relevant =
        list.filter { info ->
          val isPackageUpdated =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
              info.reason == ApplicationExitInfo.REASON_PACKAGE_UPDATED
          info.reason != ApplicationExitInfo.REASON_USER_REQUESTED && !isPackageUpdated
        }
      val match =
        relevant.firstOrNull { info ->
          info.timestamp >= (minTimestampMs - 5_000L)
        } ?: relevant.firstOrNull() ?: return null
      val excerpt =
        runCatching {
          match.traceInputStream?.use { stream ->
            val buf = ByteArray(16 * 1024)
            val n = stream.read(buf)
            if (n <= 0) "" else extractReadableTraceExcerpt(buf, n)
          }.orEmpty()
        }.getOrDefault("")
      ExitInfoSummary(
        reason = exitReasonName(match.reason),
        status = match.status,
        description = match.description.orEmpty().take(500),
        timestampMs = match.timestamp,
        tombstoneExcerpt = excerpt,
      )
    }.getOrNull()
  }

  private fun exitReasonName(reason: Int): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return "UNKNOWN($reason)"
    return when (reason) {
      ApplicationExitInfo.REASON_ANR -> "REASON_ANR"
      ApplicationExitInfo.REASON_CRASH -> "REASON_CRASH"
      ApplicationExitInfo.REASON_CRASH_NATIVE -> "REASON_CRASH_NATIVE"
      ApplicationExitInfo.REASON_EXIT_SELF -> "REASON_EXIT_SELF"
      ApplicationExitInfo.REASON_LOW_MEMORY -> "REASON_LOW_MEMORY"
      ApplicationExitInfo.REASON_SIGNALED -> "REASON_SIGNALED"
      ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "REASON_INITIALIZATION_FAILURE"
      ApplicationExitInfo.REASON_USER_REQUESTED -> "REASON_USER_REQUESTED"
      ApplicationExitInfo.REASON_USER_STOPPED -> "REASON_USER_STOPPED"
      ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "REASON_EXCESSIVE_RESOURCE_USAGE"
      ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "REASON_DEPENDENCY_DIED"
      ApplicationExitInfo.REASON_OTHER -> "REASON_OTHER"
      else -> "REASON_$reason"
    }
  }

  internal fun extractReadableTraceExcerpt(bytes: ByteArray, length: Int): String {
    val sb = StringBuilder()
    val token = StringBuilder()
    val limit = length.coerceAtMost(bytes.size)
    for (i in 0 until limit) {
      val b = bytes[i].toInt() and 0xFF
      if (b in 0x20..0x7E || b == '\n'.code || b == '\t'.code) {
        token.append(b.toChar())
      } else {
        if (token.length >= 6) {
          if (sb.isNotEmpty()) sb.append('\n')
          sb.append(token.toString().trim())
          if (sb.length >= MAX_TOMBSTONE_CHARS) break
        }
        token.setLength(0)
      }
    }
    if (sb.length < MAX_TOMBSTONE_CHARS && token.length >= 6) {
      if (sb.isNotEmpty()) sb.append('\n')
      sb.append(token.toString().trim())
    }
    return sb.toString().take(MAX_TOMBSTONE_CHARS)
  }

  private fun appendBreadcrumbLocked(file: File, message: String, timestampMs: Long) {
    file.parentFile?.mkdirs()
    val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(timestampMs))
    val line = "[$ts] $message\n"
    FileOutputStream(file, true).use { fos ->
      fos.write(line.toByteArray(StandardCharsets.UTF_8))
      fos.flush()
      runCatching { fos.fd.sync() }
    }
  }

  private fun readTail(file: File, maxChars: Int): String {
    if (!file.isFile) return ""
    return runCatching {
      val text = file.readText(StandardCharsets.UTF_8)
      if (text.length <= maxChars) text.trim() else text.takeLast(maxChars).trim()
    }.getOrDefault("")
  }
}
