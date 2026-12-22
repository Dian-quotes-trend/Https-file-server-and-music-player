package com.example.lanfilebox

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.DeviceStats
import com.example.DeviceStatsProvider
import com.example.ServerPreferences
import com.example.ServerRuntimeBus
import com.example.configureAppCheck
import com.example.ensureFirebaseAppInitialized
import com.example.getFirebaseInitDiagnostic
import com.example.isAppCheckInstalled
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.io.File
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

object GeminiAssistantManager {
  private const val TAG = "GeminiAssistant"
  const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
  const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
  private const val PRIMARY_TIMEOUT_MS = 25_000L
  private const val FALLBACK_TIMEOUT_MS = 35_000L
  private const val CONFIRMATION_TTL_MS = 5L * 60L * 1000L
  private const val MAX_TEXT_EXCERPT_CHARS = 4_000
  private const val MAX_IMAGE_DIM_PX = 768
  private const val MAX_CONTEXT_ITEMS = 40
  private const val MAX_CONTEXT_APPS = 30

  private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
  private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
  private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
  )

  private val secureRandom = SecureRandom()

  data class PendingConfirmation(
    val token: String,
    val tool: String,
    val summary: String,
    val args: Map<String, String>,
    val createdAtMs: Long,
  )

  private val pendingTokens = ConcurrentHashMap<String, PendingConfirmation>()

  private val actionPlanSchema = Schema.obj(
    properties = mapOf(
      "reply" to Schema.string(description = "Direct answer ONLY when tool is 'none'. Leave empty when invoking a tool (the app displays the real executed result)."),
      "tool" to Schema.enumeration(
        values = listOf(
          "none",
          "list_files",
          "search_files",
          "get_stats",
          "launch_app",
          "list_apps",
          "dismiss_notification",
          "set_volume",
          "set_brightness",
          "set_ringer_mode",
          "toggle_torch",
          "ring_device",
          "vibrate_device",
          "speak_tts",
          "set_clipboard",
          "send_alert",
          "summarize_text_file",
          "inspect_image",
          "delete_file",
          "move_file",
          "list_drives",
          "reply_notification",
          "accessibility_action",
        ),
        description = "Local tool to invoke, or 'none' for a direct text reply",
      ),
      "path" to Schema.string(description = "Relative file or folder path inside shared root"),
      "destDrive" to Schema.string(description = "Destination drive ID for move_file (e.g. internal, usb-..., sd-...)"),
      "destDir" to Schema.string(description = "Destination folder path for move_file"),
      "query" to Schema.string(description = "Search query, alert text, clipboard text, or target label"),
      "packageName" to Schema.string(description = "Android app package name to launch (must match host context)"),
      "notificationKey" to Schema.string(description = "Active notification key"),
      "actionIndex" to Schema.integer(description = "Notification reply action index"),
      "replyText" to Schema.string(description = "Reply message body or speech text for speak_tts"),
      "stream" to Schema.string(description = "Audio stream: media, ring, or alarm"),
      "percent" to Schema.integer(description = "Volume or brightness percentage 0..100"),
      "torchOn" to Schema.boolean(description = "Desired torch state"),
      "ringOn" to Schema.boolean(description = "Desired find-phone ring state"),
      "autoBrightness" to Schema.boolean(description = "Desired auto-brightness toggle for set_brightness"),
      "ringerMode" to Schema.string(description = "Ringer mode: normal, vibrate, or silent"),
      "accessibilityAction" to Schema.string(description = "back, home, recents, notifications, or click"),
    ),
    optionalProperties = listOf(
      "path",
      "destDrive",
      "destDir",
      "query",
      "packageName",
      "notificationKey",
      "actionIndex",
      "replyText",
      "stream",
      "percent",
      "torchOn",
      "ringOn",
      "autoBrightness",
      "ringerMode",
      "accessibilityAction",
    ),
  )

  private val systemPromptText = """
    You are the optional LAN FileBox host intelligence assistant running on an Android phone controlled from a web browser on the local network.
    Respond concisely and pick AT MOST ONE tool from the schema to fulfill the user's request.
    You can control flashlight (toggle_torch), volume (set_volume), brightness/auto-brightness (set_brightness), ringer mode (set_ringer_mode), find-phone ring (ring_device), vibration (vibrate_device), spoken speech (speak_tts), clipboard (set_clipboard), on-screen alerts (send_alert), installed apps (list_apps / launch_app), drives (list_drives), files (list_files / search_files / summarize_text_file / inspect_image / move_file / delete_file), notifications (dismiss_notification / reply_notification), stats (get_stats), and Accessibility navigation (accessibility_action).
    Use 'delete_file' only when the user explicitly requests deleting a file/folder.
    Use 'move_file' only when the user explicitly requests moving a file/folder to another folder or drive.
    Use 'reply_notification' only when the user explicitly requests replying to a notification.
    'delete_file', 'move_file', and 'reply_notification' are automatically held for human-in-the-loop confirmation before execution.
    Never invent file paths, drive IDs, notification keys, or package names that are not provided in the user prompt or host context.
    When calling any tool other than 'none', leave 'reply' empty—never say 'Checking...' or claim the action already succeeded, because the app executes the tool and shows the real result directly.
  """.trimIndent()

  private fun plannerConfig(level: ThinkingLevel) = generationConfig {
    responseMimeType = "application/json"
    responseSchema = actionPlanSchema
    maxOutputTokens = 4096
    thinkingConfig = thinkingConfig {
      thinkingLevel = level
    }
  }

  private fun textConfig(level: ThinkingLevel) = generationConfig {
    maxOutputTokens = 2048
    thinkingConfig = thinkingConfig {
      thinkingLevel = level
    }
  }

  private val primaryPlannerModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL_NAME,
      generationConfig = plannerConfig(ThinkingLevel.LOW),
      systemInstruction = content { text(systemPromptText) },
    )
  }

  private val fallbackPlannerModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL_NAME,
      generationConfig = plannerConfig(ThinkingLevel.MINIMAL),
      systemInstruction = content { text(systemPromptText) },
    )
  }

  private val primaryTextModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL_NAME,
      generationConfig = textConfig(ThinkingLevel.LOW),
    )
  }

  private val fallbackTextModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL_NAME,
      generationConfig = textConfig(ThinkingLevel.MINIMAL),
    )
  }

  private fun ensureFirebaseReady(context: Context?): Boolean {
    if (context == null) return runCatching { FirebaseApp.getInstance(); true }.getOrDefault(false)
    val appCtx = context.applicationContext ?: context
    return try {
      if (!ensureFirebaseAppInitialized(appCtx)) {
        false
      } else if (!isAppCheckInstalled()) {
        // Fallback only if MainActivity hasn't launched yet (e.g. headless BootReceiver start).
        configureAppCheck(appCtx, null)
      } else {
        true
      }
    } catch (e: Exception) {
      Log.e(TAG, "ensureFirebaseReady failed", e)
      false
    }
  }

  private fun notInitializedError(context: Context?): Pair<Int, String> {
    val detail =
      if (context != null) {
        getFirebaseInitDiagnostic(context).errorDetail
      } else {
        ""
      }
    val msg =
      detail.ifBlank {
        "Firebase AI is not initialized in this build. Rebuild with app/google-services.json and restart LAN FileBox."
      }
    return 503 to errorJson(msg)
  }

  private fun formatGeminiError(e: Exception, fallback: String): String {
    val raw = e.localizedMessage?.trim().orEmpty()
    val lower = raw.lowercase(Locale.US)
    return when {
      "app check" in lower || "403" in lower ->
        "Firebase App Check rejected this request (${raw.ifBlank { "HTTP 403" }}). Open LAN FileBox on the phone and ensure the latest APK is installed."
      "unable to resolve host" in lower || "failed to connect" in lower || "network" in lower ->
        "Host phone could not reach Gemini over the internet. Check Wi-Fi or mobile data."
      raw.isNotEmpty() -> raw
      else -> fallback
    }
  }

  fun disabledResponse(): Pair<Int, String> {
    val obj = JSONObject()
    obj.put("ok", false)
    obj.put("geminiEnabled", false)
    obj.put("reason", "Gemini AI is disabled in host settings")
    obj.put("error", "Gemini AI is disabled in host settings")
    return 403 to obj.toString()
  }

  fun handleChat(
    prefs: ServerPreferences,
    message: String,
    historyJson: String = "[]",
    context: Context? = null,
  ): Pair<Int, String> {
    if (!prefs.isGeminiEnabled()) {
      // Strictly zero outbound calls when OFF.
      return disabledResponse()
    }
    if (!ensureFirebaseReady(context)) {
      return notInitializedError(context)
    }
    val cleanMessage = message.trim()
    if (cleanMessage.isEmpty()) {
      return 400 to errorJson("Enter a message to chat with Gemini.")
    }

    val historyLines = ArrayList<String>()
    runCatching {
      val arr = JSONArray(historyJson.ifBlank { "[]" })
      val start = (arr.length() - 16).coerceAtLeast(0)
      for (i in start until arr.length()) {
        val row = arr.optJSONObject(i) ?: continue
        val role = if (row.optString("role") == "model") "Assistant" else "User"
        val text = row.optString("text", "").trim().take(2_000)
        if (text.isNotEmpty()) {
          historyLines.add("$role: $text")
        }
      }
    }

    val prompt = buildString {
      append("You are Gemini, a helpful conversational assistant inside LAN FileBox on a web browser. ")
      append("Reply clearly and concisely in plain text suitable for any screen size. ")
      append("This is Chat mode only—do not claim you modified files or toggled phone settings; tell the user to switch to the Actions sub-tab for device commands.\n")
      if (historyLines.isNotEmpty()) {
        append("\nRecent conversation:\n")
        historyLines.forEach { append(it).append('\n') }
      }
      append("\nUser: ").append(cleanMessage.take(2_000)).append("\nAssistant:")
    }

    return try {
      val text = runBlocking {
        runWithFallback(primaryTextModel, fallbackTextModel) { model ->
          val buf = StringBuilder()
          model.generateContentStream(prompt).collect { chunk ->
            chunk.text?.let { buf.append(it) }
          }
          buf.toString()
        }
      }
      if (text.isBlank()) {
        502 to errorJson("Gemini returned an empty chat reply.")
      } else {
        val obj = JSONObject()
        obj.put("ok", true)
        obj.put("mode", "chat")
        obj.put("capabilityTier", CapabilityTier.STANDARD.name)
        obj.put("reply", text.trim())
        200 to obj.toString()
      }
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Gemini chat timed out", e)
      504 to errorJson("Gemini chat timed out. Please try again.")
    } catch (e: CancellationException) {
      500 to errorJson("Chat request was cancelled.")
    } catch (e: Exception) {
      Log.e(TAG, "Gemini chat failed", e)
      502 to errorJson(formatGeminiError(e, "Gemini chat failed. Check App Check & network."))
    }
  }

  fun handleCommand(
    context: Context,
    rootDir: File,
    statsProvider: DeviceStatsProvider,
    prefs: ServerPreferences,
    resolveSafe: (String) -> File?,
    prompt: String,
    currentPath: String = "/",
    sourceDriveId: String = StorageVolumeRegistry.INTERNAL_ID,
    activeRootDir: File = rootDir,
  ): Pair<Int, String> {
    if (!prefs.isGeminiEnabled()) {
      // Strictly zero outbound calls when OFF.
      return disabledResponse()
    }
    if (!ensureFirebaseReady(context)) {
      return notInitializedError(context)
    }

    val cleanPrompt = prompt.trim()
    if (cleanPrompt.isEmpty()) {
      return 400 to errorJson("Enter a command or question for the assistant.")
    }

    pruneExpiredTokens()

    val compactContext = buildCompactHostContext(context, rootDir, activeRootDir, statsProvider, resolveSafe, currentPath, sourceDriveId)
    val plannerInput = "$compactContext\n\nUser request:\n${cleanPrompt.take(1_500)}"

    val planJsonStr =
      try {
        runBlocking {
          runWithFallback(primaryPlannerModel, fallbackPlannerModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(plannerInput).collect { chunk ->
              chunk.text?.let { buf.append(it) }
            }
            buf.toString()
          }
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Assistant planning timed out", e)
        return 504 to errorJson("Gemini assistant timed out. Please try again.")
      } catch (e: CancellationException) {
        return 500 to errorJson("Assistant request was cancelled.")
      } catch (e: Exception) {
        Log.e(TAG, "Gemini planning failed", e)
        return 502 to errorJson(formatGeminiError(e, "Gemini request failed. Check App Check & network."))
      }

    if (planJsonStr.isBlank()) {
      return 502 to errorJson("Gemini returned an empty response.")
    }

    val plan =
      try {
        JSONObject(planJsonStr)
      } catch (e: Exception) {
        Log.e(TAG, "Malformed JSON plan from Gemini", e)
        return 502 to errorJson("Assistant returned an unexpected response format.")
      }

    return executeToolPlan(
      context = context,
      rootDir = rootDir,
      statsProvider = statsProvider,
      prefs = prefs,
      resolveSafe = resolveSafe,
      plan = plan,
      userPrompt = cleanPrompt,
      currentPath = currentPath,
      sourceDriveId = sourceDriveId,
      activeRootDir = activeRootDir,
    )
  }

  internal fun executeToolPlan(
    context: Context,
    rootDir: File,
    statsProvider: DeviceStatsProvider,
    prefs: ServerPreferences,
    resolveSafe: (String) -> File?,
    plan: JSONObject,
    userPrompt: String,
    currentPath: String = "/",
    sourceDriveId: String = StorageVolumeRegistry.INTERNAL_ID,
    activeRootDir: File = rootDir,
  ): Pair<Int, String> {
    val assistantReply = plan.optString("reply", "").trim()
    val tool = plan.optString("tool", "none").trim()
    val toolPath = plan.optString("path", "").trim()
    val toolQuery = plan.optString("query", "").trim()
    val srcVol = StorageVolumeRegistry.getVolume(sourceDriveId, context, rootDir)
    val srcSafUri = safTreeUriOrNull(srcVol)

    return when (tool) {
      "none", "" -> {
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "none")
        resp.put("reply", assistantReply.ifEmpty { "Ready." })
        200 to resp.toString()
      }
      "list_files" -> {
        val dirPath = toolPath.ifEmpty { currentPath.ifEmpty { "/" } }
        val payload =
          if (srcSafUri != null) {
            val entry = SafDriveManager.resolveDocument(context, srcSafUri, dirPath)
            if (entry == null || !entry.isDirectory) {
              return 404 to errorJson("Folder not found on '${srcVol?.label ?: sourceDriveId}': $dirPath")
            }
            JSONObject(
              SafDriveManager.listDirectoryPayloadJson(
                context = context,
                treeUri = srcSafUri,
                driveId = sourceDriveId,
                relPathRaw = dirPath,
                query = "",
              ),
            )
          } else {
            val targetDir = resolveSafe(dirPath)
            if (targetDir == null || !targetDir.exists() || !targetDir.isDirectory) {
              return 404 to errorJson("Folder not found: $dirPath")
            }
            JSONObject(StorageOperations.listDirectoryPayloadJson(activeRootDir, targetDir, "", driveId = sourceDriveId))
          }
        if (payload.has("ok") && !payload.optBoolean("ok", true)) {
          return 403 to errorJson(payload.optString("error", "Could not read folder '$dirPath'."))
        }
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "list_files")
        resp.put(
          "reply",
          formatFileListReply(
            dirPath = payload.optString("path", dirPath),
            driveLabel = srcVol?.label ?: sourceDriveId,
            query = "",
            payload = payload,
          ),
        )
        resp.put("result", payload)
        200 to resp.toString()
      }
      "search_files" -> {
        if (toolQuery.isEmpty()) {
          return 400 to errorJson("Specify a filename or search keyword to search for.")
        }
        val dirPath = toolPath.ifEmpty { currentPath.ifEmpty { "/" } }
        val payload =
          if (srcSafUri != null) {
            val raw =
              SafDriveManager.searchDirectoryPayloadJson(
                context = context,
                treeUri = srcSafUri,
                driveId = sourceDriveId,
                relPathRaw = dirPath,
                query = toolQuery,
              )
            val parsed = JSONObject(raw)
            if (!parsed.optBoolean("ok", true)) {
              val errMsg = parsed.optString("error", "Could not search '$dirPath'.")
              val code = if (errMsg.contains("not found", ignoreCase = true)) 404 else 400
              return code to errorJson(errMsg)
            }
            parsed
          } else {
            val targetDir =
              if (toolPath.isNotEmpty()) {
                val explicit = resolveSafe(toolPath)
                if (explicit == null || !explicit.exists() || !explicit.isDirectory) {
                  return 404 to errorJson("Search folder not found: $toolPath")
                }
                explicit
              } else {
                resolveSafe(dirPath)?.takeIf { it.exists() && it.isDirectory } ?: activeRootDir
              }
            JSONObject(StorageOperations.listDirectoryPayloadJson(activeRootDir, targetDir, toolQuery, driveId = sourceDriveId))
          }
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "search_files")
        resp.put(
          "reply",
          formatFileListReply(
            dirPath = payload.optString("path", dirPath),
            driveLabel = srcVol?.label ?: sourceDriveId,
            query = toolQuery,
            payload = payload,
          ),
        )
        resp.put("result", payload)
        200 to resp.toString()
      }
      "get_stats" -> {
        val statsObj = JSONObject(statsProvider.toStatsJson(rootDir = rootDir, runtime = ServerRuntimeBus.state.value, prefs = prefs))
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "get_stats")
        resp.put("reply", formatStatsReply(statsObj))
        resp.put("result", statsObj)
        200 to resp.toString()
      }
      "list_drives" -> {
        val drivesJson = JSONObject(StorageVolumeRegistry.toDrivesJson(context, rootDir))
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "list_drives")
        resp.put("reply", formatDrivesReply(drivesJson))
        resp.put("result", drivesJson)
        200 to resp.toString()
      }
      "launch_app" -> {
        val pkg = plan.optString("packageName", "").trim()
        val (code, raw) = HostAppsManager.launchApp(context, pkg)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "launch_app")
        resp.put(
          "reply",
          if (ok) {
            resultObj.optString("message").ifBlank {
              "Launched ${resultObj.optString("label", pkg).ifBlank { "app" }}."
            }
          } else {
            resultObj.optString("error").ifBlank { "Could not launch app '$pkg'." }
          },
        )
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "dismiss_notification" -> {
        val key = plan.optString("notificationKey", "").trim()
        val (code, raw) = HostNotificationManager.dismissByKey(context, key)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "dismiss_notification")
        resp.put(
          "reply",
          if (ok) resultObj.optString("lastMessage").ifBlank { "Dismissed notification." }
          else resultObj.optString("error").ifBlank { "Unable to dismiss notification." },
        )
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "list_apps" -> {
        var resultObj = runCatching {
          JSONObject(HostAppsManager.getInstalledAppsJson(context, query = toolQuery, includeSystem = false))
        }.getOrElse { JSONObject().put("raw", "{}") }
        var usedSystemFallback = false
        if (toolQuery.isNotEmpty() && resultObj.optInt("count", 0) == 0) {
          val withSys = runCatching {
            JSONObject(HostAppsManager.getInstalledAppsJson(context, query = toolQuery, includeSystem = true))
          }.getOrNull()
          if (withSys != null && withSys.optInt("count", 0) > 0) {
            resultObj = withSys
            usedSystemFallback = true
          }
        }
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "list_apps")
        resp.put("reply", formatAppsReply(resultObj, toolQuery, usedSystemFallback))
        resp.put("result", resultObj)
        200 to resp.toString()
      }
      "set_volume" -> {
        val stream = plan.optString("stream", "media").trim().ifBlank { "media" }
        val hasPercent = plan.has("percent") && !plan.isNull("percent")
        if (!hasPercent) {
          val statusObj = runCatching { JSONObject(HostUtilitiesManager.getStatusJson(context)) }.getOrDefault(JSONObject())
          val resp = JSONObject()
          resp.put("ok", true)
          resp.put("capabilityTier", CapabilityTier.STANDARD.name)
          resp.put("tool", "set_volume")
          resp.put(
            "reply",
            "Current volumes: Media ${statusObj.optInt("mediaVolumePercent")}% | Ring ${statusObj.optInt("ringVolumePercent")}% | Alarm ${statusObj.optInt("alarmVolumePercent")}% | Ringer: ${statusObj.optString("ringerMode", "normal")}.\nSpecify a target percentage (0–100) to change $stream volume.",
          )
          resp.put("result", statusObj)
          return 200 to resp.toString()
        }
        val pct = plan.optInt("percent", 50).coerceIn(0, 100)
        val (code, raw) = HostUtilitiesManager.adjustStreamVolume(context, stream, delta = null, percent = pct)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val actualPct =
          when (stream.lowercase(Locale.US)) {
            "ring", "ringtone" -> resultObj.optInt("ringVolumePercent", pct)
            "alarm" -> resultObj.optInt("alarmVolumePercent", pct)
            else -> resultObj.optInt("mediaVolumePercent", pct)
          }
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "set_volume")
        resp.put(
          "reply",
          if (ok) resultObj.optString("message").ifBlank { "Set $stream volume to $actualPct%." }
          else resultObj.optString("error").ifBlank { "Volume change failed." },
        )
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "set_brightness" -> {
        val pct = if (plan.has("percent") && !plan.isNull("percent")) plan.optInt("percent").coerceIn(0, 100) else null
        val auto = if (plan.has("autoBrightness") && !plan.isNull("autoBrightness")) plan.optBoolean("autoBrightness") else null
        if (pct == null && auto == null) {
          val statusObj = runCatching { JSONObject(HostDisplayManager.getStatusJson(context)) }.getOrDefault(JSONObject())
          val modeLabel = if (statusObj.optBoolean("autoBrightness")) "Auto" else "Manual"
          val resp = JSONObject()
          resp.put("ok", true)
          resp.put("capabilityTier", CapabilityTier.STANDARD.name)
          resp.put("tool", "set_brightness")
          resp.put(
            "reply",
            "Current display brightness: ${statusObj.optInt("brightnessPercent")}% ($modeLabel). Specify a percentage (0–100) or auto on/off to change it.",
          )
          resp.put("result", statusObj)
          return 200 to resp.toString()
        }
        val (code, raw) = HostDisplayManager.setBrightness(context, percent = pct, auto = auto)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "set_brightness")
        resp.put(
          "reply",
          if (ok) {
            val actualPct = resultObj.optInt("brightnessPercent", pct ?: 0)
            val modeLabel = if (resultObj.optBoolean("autoBrightness")) "Auto" else "Manual"
            "Display brightness is now $actualPct% ($modeLabel)."
          } else {
            resultObj.optString("error").ifBlank { "Could not update brightness. Grant Modify System Settings in Host Access." }
          },
        )
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "set_ringer_mode" -> {
        val mode = plan.optString("ringerMode", toolQuery).trim().lowercase(Locale.US).ifBlank { "normal" }
        val (code, raw) = HostUtilitiesManager.setRingerMode(context, mode)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "set_ringer_mode")
        resp.put(
          "reply",
          if (ok) {
            resultObj.optString("message").ifBlank {
              "Ringer mode is now ${resultObj.optString("ringerMode", mode)}."
            }
          } else {
            resultObj.optString("error").ifBlank { "Could not change ringer mode." }
          },
        )
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "toggle_torch" -> {
        val desired = if (plan.has("torchOn") && !plan.isNull("torchOn")) plan.optBoolean("torchOn") else null
        val (code, raw) = HostUtilitiesManager.toggleTorch(context, desired)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val msgText =
          resultObj.optString("message").ifBlank {
            if (resultObj.optBoolean("torchOn")) "Host flashlight turned ON." else "Host flashlight turned OFF."
          }
        val errText = resultObj.optString("error").ifBlank { "Flashlight unavailable." }
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "toggle_torch")
        resp.put("reply", if (ok) msgText else errText)
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "ring_device" -> {
        val desired = if (plan.has("ringOn") && !plan.isNull("ringOn")) plan.optBoolean("ringOn") else null
        val (code, raw) = HostUtilitiesManager.toggleRing(context, desired)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "ring_device")
        resp.put(
          "reply",
          if (ok) {
            resultObj.optString("message").ifBlank {
              if (resultObj.optBoolean("ringing")) "Ringing host device." else "Host ring alert stopped."
            }
          } else {
            resultObj.optString("error").ifBlank { "Could not toggle ring alert." }
          },
        )
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "vibrate_device" -> {
        val (code, raw) = HostUtilitiesManager.vibrate(context)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "vibrate_device")
        resp.put(
          "reply",
          if (ok) resultObj.optString("message").ifBlank { "Host device vibrated." }
          else resultObj.optString("error").ifBlank { "Vibration unavailable." },
        )
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "speak_tts" -> {
        val textToSpeak = plan.optString("replyText", toolQuery).trim()
        if (textToSpeak.isEmpty()) return 400 to errorJson("Specify text to speak aloud.")
        val (code, raw) = HostUtilitiesManager.speakText(context, textToSpeak, stopOnly = false)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "speak_tts")
        resp.put(
          "reply",
          if (ok) resultObj.optString("message").ifBlank { "Speaking: \"$textToSpeak\"" }
          else resultObj.optString("error").ifBlank { "Speech synthesis failed." },
        )
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "set_clipboard" -> {
        val clip = toolQuery.ifBlank { plan.optString("replyText", "").trim() }
        if (clip.isEmpty()) return 400 to errorJson("Specify text to copy to the host clipboard.")
        val (code, raw) = HostUtilitiesManager.setClipboard(context, clip)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val msg = resultObj.optString("message").ifBlank { "Copied to host clipboard." }
        val note = resultObj.optString("clipboardNote").trim()
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "set_clipboard")
        resp.put(
          "reply",
          if (ok) {
            if (note.isNotEmpty() && note.contains("delayed", ignoreCase = true)) "$msg ($note)" else msg
          } else {
            resultObj.optString("error").ifBlank { "Clipboard update failed." }
          },
        )
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "send_alert" -> {
        val msg = toolQuery.ifBlank { plan.optString("replyText", "").trim() }
        if (msg.isEmpty()) return 400 to errorJson("Specify an alert message to send to the host screen.")
        val (code, raw) = HostUtilitiesManager.sendHostAlert(context, title = "Gemini Assistant", message = msg)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val statusMsg = resultObj.optString("message").ifBlank { "Alert sent to host screen." }
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "send_alert")
        resp.put(
          "reply",
          if (ok) "$statusMsg: \"$msg\""
          else resultObj.optString("error").ifBlank { "Could not send alert." },
        )
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "summarize_text_file" -> {
        summarizeTextFile(context, toolPath, srcSafUri, resolveSafe, userPrompt)
      }
      "inspect_image" -> {
        inspectImageFile(context, toolPath, srcSafUri, resolveSafe, userPrompt)
      }
      "accessibility_action" -> {
        val action = plan.optString("accessibilityAction", toolQuery).trim()
        val (code, raw) = HostAccessibilityManager.performAction(context, action, toolQuery)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val resp = JSONObject()
        resp.put("ok", ok)
        resp.put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
        resp.put("tool", "accessibility_action")
        resp.put(
          "reply",
          if (ok) resultObj.optString("message").ifBlank { "Executed '$action'." }
          else resultObj.optString("reason").ifBlank { resultObj.optString("error", "Accessibility bridge unavailable.") },
        )
        if (!resultObj.optString("requiredSetup").isNullOrEmpty()) {
          resp.put("requiredSetup", resultObj.optString("requiredSetup"))
        }
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "delete_file" -> {
        if (toolPath.isEmpty()) return 400 to errorJson("Assistant did not specify a valid path to delete.")
        if (srcVol != null && !srcVol.readable) {
          return 403 to errorJson(srcVol.accessHint.ifBlank { "Grant drive access to delete from '${srcVol.label}'." })
        }
        if (srcVol != null && !srcVol.writable) {
          return 403 to errorJson("'${srcVol.label}' is read-only.")
        }
        val displayRel =
          if (srcSafUri != null) {
            val entry = SafDriveManager.resolveDocument(context, srcSafUri, toolPath)
              ?: return 404 to errorJson("File or folder not found on '${srcVol?.label ?: sourceDriveId}': $toolPath")
            if (entry.relPath == "/") return 400 to errorJson("Cannot delete drive root folder.")
            entry.relPath
          } else {
            val target = resolveSafe(toolPath)
              ?: return 403 to errorJson("Path outside allowed storage root: $toolPath")
            if (!target.exists()) {
              return 404 to errorJson("File or folder not found: $toolPath")
            }
            if (target.canonicalFile == activeRootDir.canonicalFile) {
              return 400 to errorJson("Cannot delete drive root folder.")
            }
            StorageOperations.toRelativeWebPath(activeRootDir, target)
          }
        val driveLabel = srcVol?.label ?: sourceDriveId
        val tokenObj = createPendingConfirmation(
          tool = "delete_file",
          summary = "Delete '$displayRel' from '$driveLabel'?",
          args = mapOf("path" to displayRel, "sourceDrive" to sourceDriveId),
        )
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "delete_file")
        resp.put("requiresConfirmation", true)
        resp.put("confirmationToken", tokenObj.token)
        resp.put("confirmationSummary", tokenObj.summary)
        resp.put("reply", "Confirmation required: ${tokenObj.summary}")
        200 to resp.toString()
      }
      "move_file" -> {
        if (toolPath.isEmpty()) return 400 to errorJson("Assistant did not specify a valid path to move.")
        val destDrive = plan.optString("destDrive", sourceDriveId).trim().ifBlank { sourceDriveId }
        val destDir = plan.optString("destDir", "").trim()
        if (destDir.isEmpty()) {
          return 400 to errorJson("Assistant did not specify a destination folder to move into.")
        }
        val resolvedSrcVol = srcVol
          ?: return 404 to errorJson("Source drive '$sourceDriveId' is not mounted.")
        if (!resolvedSrcVol.readable) {
          return 403 to errorJson(resolvedSrcVol.accessHint.ifBlank { "Grant drive access to read '${resolvedSrcVol.label}'." })
        }
        if (!resolvedSrcVol.writable) {
          return 403 to errorJson("Source drive '${resolvedSrcVol.label}' is read-only and cannot move files out.")
        }
        val dstVol = StorageVolumeRegistry.getVolume(destDrive, context, rootDir)
          ?: return 404 to errorJson("Destination drive '$destDrive' is not mounted.")
        if (!dstVol.readable) {
          return 403 to errorJson(dstVol.accessHint.ifBlank { "Grant drive access to write '${dstVol.label}'." })
        }
        if (!dstVol.writable) {
          return 403 to errorJson("Destination drive '${dstVol.label}' is read-only.")
        }

        val srcRel: String
        val srcIsDir: Boolean
        if (srcSafUri != null) {
          val entry = SafDriveManager.resolveDocument(context, srcSafUri, toolPath)
            ?: return 404 to errorJson("File or folder not found on '${resolvedSrcVol.label}': $toolPath")
          if (entry.relPath == "/") return 400 to errorJson("Cannot move a drive root folder.")
          srcRel = entry.relPath
          srcIsDir = entry.isDirectory
        } else {
          val srcTarget = StorageVolumeRegistry.resolveSafeTarget(resolvedSrcVol, toolPath)
            ?: return 403 to errorJson("Source path is outside '${resolvedSrcVol.label}'.")
          if (!srcTarget.exists()) {
            return 404 to errorJson("File or folder not found on '${resolvedSrcVol.label}': $toolPath")
          }
          if (srcTarget.canonicalFile == resolvedSrcVol.rootDir.canonicalFile) {
            return 400 to errorJson("Cannot move a drive root folder.")
          }
          srcRel = StorageOperations.toRelativeWebPath(resolvedSrcVol.rootDir, srcTarget)
          srcIsDir = srcTarget.isDirectory
        }

        val dstSafUri = safTreeUriOrNull(dstVol)
        val dstRel: String
        if (dstSafUri != null) {
          val dstEntry = SafDriveManager.resolveDocument(context, dstSafUri, destDir)
            ?: return 404 to errorJson("Destination folder not found on '${dstVol.label}': $destDir")
          if (!dstEntry.isDirectory) {
            return 400 to errorJson("Destination path is not a folder on '${dstVol.label}': $destDir")
          }
          dstRel = dstEntry.relPath
        } else {
          val dstTarget = StorageVolumeRegistry.resolveSafeTarget(dstVol, destDir)
            ?: return 403 to errorJson("Destination path is outside '${dstVol.label}'.")
          if (!dstTarget.exists() || !dstTarget.isDirectory) {
            return 404 to errorJson("Destination folder not found on '${dstVol.label}': $destDir")
          }
          dstRel = StorageOperations.toRelativeWebPath(dstVol.rootDir, dstTarget)
        }

        val sameDrive = resolvedSrcVol.id.equals(dstVol.id, ignoreCase = true)
        if (sameDrive) {
          if (srcIsDir && (dstRel == srcRel || dstRel.startsWith("$srcRel/"))) {
            return 400 to errorJson("Cannot move folder '$srcRel' into itself or a subfolder.")
          }
          val parentRel = srcRel.substringBeforeLast('/').ifBlank { "/" }
          if (parentRel.equals(dstRel, ignoreCase = true)) {
            return 400 to errorJson("'$srcRel' is already inside '$dstRel'.")
          }
        }

        val tokenObj = createPendingConfirmation(
          tool = "move_file",
          summary = "Move '$srcRel' (${resolvedSrcVol.label}) to '$dstRel' (${dstVol.label})?",
          args = mapOf(
            "path" to srcRel,
            "sourceDrive" to resolvedSrcVol.id,
            "destDrive" to dstVol.id,
            "destDir" to dstRel,
          ),
        )
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "move_file")
        resp.put("requiresConfirmation", true)
        resp.put("confirmationToken", tokenObj.token)
        resp.put("confirmationSummary", tokenObj.summary)
        resp.put("reply", "Confirmation required: ${tokenObj.summary}")
        200 to resp.toString()
      }
      "reply_notification" -> {
        val key = plan.optString("notificationKey", "").trim()
        val actionIndex = plan.optInt("actionIndex", 0).coerceAtLeast(0)
        val replyText = plan.optString("replyText", "").trim()
        if (key.isEmpty() || replyText.isEmpty()) {
          return 400 to errorJson("Notification key and reply text are required before confirming a reply.")
        }
        val tokenObj = createPendingConfirmation(
          tool = "reply_notification",
          summary = "Send notification reply: \"$replyText\"?",
          args = mapOf(
            "key" to key,
            "actionIndex" to actionIndex.toString(),
            "replyText" to replyText,
          ),
        )
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "reply_notification")
        resp.put("requiresConfirmation", true)
        resp.put("confirmationToken", tokenObj.token)
        resp.put("confirmationSummary", tokenObj.summary)
        resp.put("reply", "Confirmation required: ${tokenObj.summary}")
        200 to resp.toString()
      }
      else -> {
        val resp = JSONObject()
        resp.put("ok", false)
        resp.put("tool", "none")
        resp.put("reply", "Unsupported tool request: '$tool'.")
        400 to resp.toString()
      }
    }
  }

  fun confirmPendingAction(
    context: Context,
    rootDir: File,
    prefs: ServerPreferences,
    resolveSafe: (String) -> File?,
    token: String,
    approve: Boolean,
  ): Pair<Int, String> {
    if (!prefs.isGeminiEnabled()) {
      return disabledResponse()
    }
    val cleanToken = token.trim()
    if (cleanToken.isEmpty()) {
      return 400 to errorJson("Confirmation token is required.")
    }
    pruneExpiredTokens()
    val pending = pendingTokens.remove(cleanToken)
      ?: return 404 to errorJson("Confirmation token is invalid or expired.")

    if (!approve) {
      val obj = JSONObject()
      obj.put("ok", true)
      obj.put("cancelled", true)
      obj.put("tool", pending.tool)
      obj.put("reply", "Cancelled pending ${pending.tool} action.")
      return 200 to obj.toString()
    }

    return when (pending.tool) {
      "delete_file" -> {
        val path = pending.args["path"].orEmpty()
        val srcDrive = pending.args["sourceDrive"].orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
        val (code, raw) =
          if (srcDrive.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true)) {
            StorageOperations.deleteTarget(rootDir, resolveSafe(path))
          } else {
            val srcVol = StorageVolumeRegistry.getVolume(srcDrive, context, rootDir)
              ?: return 404 to errorJson("Source drive '$srcDrive' is no longer mounted.")
            if (!srcVol.readable) {
              return 403 to errorJson(srcVol.accessHint.ifBlank { "Grant drive access to delete from '${srcVol.label}'." })
            }
            val srcSafUri = safTreeUriOrNull(srcVol)
            if (srcSafUri != null) {
              SafDriveManager.deleteTarget(context, srcSafUri, path)
            } else {
              StorageOperations.deleteTarget(srcVol.rootDir, StorageVolumeRegistry.resolveSafeTarget(srcVol, path))
            }
          }
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val obj = JSONObject()
        obj.put("ok", code in 200..299)
        obj.put("confirmed", true)
        obj.put("tool", "delete_file")
        obj.put(
          "reply",
          if (code in 200..299) "Deleted '$path'."
          else resultObj.optString("error", "Delete failed."),
        )
        obj.put("result", resultObj)
        code to obj.toString()
      }
      "move_file" -> {
        val path = pending.args["path"].orEmpty()
        val srcDrive = pending.args["sourceDrive"].orEmpty().ifBlank { StorageVolumeRegistry.INTERNAL_ID }
        val dstDrive = pending.args["destDrive"].orEmpty().ifBlank { srcDrive }
        val destDirRel = pending.args["destDir"].orEmpty().ifBlank { "/" }
        val srcVol = StorageVolumeRegistry.getVolume(srcDrive, context, rootDir)
          ?: return 404 to errorJson("Source drive '$srcDrive' is no longer mounted.")
        val dstVol = StorageVolumeRegistry.getVolume(dstDrive, context, rootDir)
          ?: return 404 to errorJson("Destination drive '$dstDrive' is no longer mounted.")
        val srcSafUri = safTreeUriOrNull(srcVol)
        val dstSafUri = safTreeUriOrNull(dstVol)
        val (code, raw) =
          if (srcSafUri != null || dstSafUri != null) {
            SafDriveManager.transferTargets(
              context = context,
              srcVol = srcVol,
              dstVol = dstVol,
              destDirRel = destDirRel,
              paths = listOf(path),
              isCopy = false,
            )
          } else {
            val destDirFile = StorageVolumeRegistry.resolveSafeTarget(dstVol, destDirRel)
            StorageOperations.moveTargets(
              sourceRootDir = srcVol.rootDir,
              destRootDir = dstVol.rootDir,
              resolveSourceSafe = { rel -> StorageVolumeRegistry.resolveSafeTarget(srcVol, rel) },
              destDir = destDirFile,
              paths = listOf(path),
              sourceDriveId = srcVol.id,
              destDriveId = dstVol.id,
            )
          }
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299 && resultObj.optBoolean("ok", true)
        val obj = JSONObject()
        obj.put("ok", ok)
        obj.put("confirmed", true)
        obj.put("tool", "move_file")
        obj.put(
          "reply",
          if (ok) "Moved '$path' to '$destDirRel' (${dstVol.label})."
          else resultObj.optString("error", "Move failed."),
        )
        obj.put("result", resultObj)
        (if (ok) code else if (code in 200..299) 400 else code) to obj.toString()
      }
      "reply_notification" -> {
        val key = pending.args["key"].orEmpty()
        val actionIndex = pending.args["actionIndex"]?.toIntOrNull() ?: 0
        val replyText = pending.args["replyText"].orEmpty()
        val (code, raw) = HostNotificationManager.triggerAction(context, key, actionIndex, replyText)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val ok = code in 200..299
        val obj = JSONObject()
        obj.put("ok", ok)
        obj.put("confirmed", true)
        obj.put("tool", "reply_notification")
        obj.put(
          "reply",
          if (ok) resultObj.optString("lastMessage").ifBlank { "Sent notification reply." }
          else resultObj.optString("error", "Reply failed."),
        )
        obj.put("result", resultObj)
        code to obj.toString()
      }
      else -> 400 to errorJson("Unsupported pending tool '${pending.tool}'.")
    }
  }

  private fun summarizeTextFile(
    context: Context,
    relPath: String,
    srcSafUri: Uri?,
    resolveSafe: (String) -> File?,
    userPrompt: String,
  ): Pair<Int, String> {
    if (relPath.isEmpty()) return 400 to errorJson("Specify a text file path to summarize.")
    val fileName: String
    val excerpt =
      if (srcSafUri != null) {
        val entry = SafDriveManager.resolveDocument(context, srcSafUri, relPath)
        if (entry == null || entry.isDirectory) {
          return 404 to errorJson("Text file not found: $relPath")
        }
        fileName = entry.name
        runCatching {
          val stream = context.contentResolver.openInputStream(entry.docUri)
            ?: return 403 to errorJson("Could not open text file from drive: $relPath")
          stream.bufferedReader(Charsets.UTF_8).use { reader ->
            val buf = CharArray(MAX_TEXT_EXCERPT_CHARS)
            val n = reader.read(buf)
            if (n > 0) String(buf, 0, n) else ""
          }
        }.getOrElse {
          return 500 to errorJson("Could not read text excerpt from $relPath.")
        }
      } else {
        val file = resolveSafe(relPath)
        if (file == null || !file.exists() || !file.isFile) {
          return 404 to errorJson("Text file not found: $relPath")
        }
        fileName = file.name
        runCatching {
          file.bufferedReader(Charsets.UTF_8).use { reader ->
            val buf = CharArray(MAX_TEXT_EXCERPT_CHARS)
            val n = reader.read(buf)
            if (n > 0) String(buf, 0, n) else ""
          }
        }.getOrElse {
          return 500 to errorJson("Could not read text excerpt from $relPath.")
        }
      }
    if (excerpt.isBlank()) {
      return 200 to JSONObject()
        .put("ok", true)
        .put("tool", "summarize_text_file")
        .put("reply", "'$fileName' is empty.")
        .toString()
    }
    val prompt = "Summarize this bounded excerpt (first ${excerpt.length} chars) of '$fileName' concisely for a web browser screen. User request: $userPrompt\n\n$excerpt"
    return runTextInference("summarize_text_file", prompt)
  }

  private fun inspectImageFile(
    context: Context,
    relPath: String,
    srcSafUri: Uri?,
    resolveSafe: (String) -> File?,
    userPrompt: String,
  ): Pair<Int, String> {
    if (relPath.isEmpty()) return 400 to errorJson("Specify an image file path to inspect.")
    val fileName: String
    val bitmap: Bitmap? =
      if (srcSafUri != null) {
        val entry = SafDriveManager.resolveDocument(context, srcSafUri, relPath)
        if (entry == null || entry.isDirectory) {
          return 404 to errorJson("Image file not found: $relPath")
        }
        fileName = entry.name
        decodeBoundedBitmapFromSaf(context, entry.docUri, MAX_IMAGE_DIM_PX)
      } else {
        val file = resolveSafe(relPath)
        if (file == null || !file.exists() || !file.isFile) {
          return 404 to errorJson("Image file not found: $relPath")
        }
        fileName = file.name
        decodeBoundedBitmap(file, MAX_IMAGE_DIM_PX)
      }
    if (bitmap == null) {
      return 400 to errorJson("Could not decode image file: $fileName")
    }

    return try {
      val prompt = content {
        text("Inspect this downscaled image thumbnail ('$fileName') and answer concisely: $userPrompt")
        image(bitmap)
      }
      val summary = runBlocking {
        runWithFallback(primaryTextModel, fallbackTextModel) { model ->
          val buf = StringBuilder()
          model.generateContentStream(prompt).collect { chunk ->
            chunk.text?.let { buf.append(it) }
          }
          buf.toString()
        }
      }
      bitmap.recycle()
      if (summary.isBlank()) {
        502 to errorJson("Gemini returned an empty image analysis.")
      } else {
        val obj = JSONObject()
        obj.put("ok", true)
        obj.put("capabilityTier", CapabilityTier.STANDARD.name)
        obj.put("tool", "inspect_image")
        obj.put("reply", summary.trim())
        200 to obj.toString()
      }
    } catch (e: TimeoutCancellationException) {
      bitmap.recycle()
      504 to errorJson("Image inspection timed out.")
    } catch (e: Exception) {
      bitmap.recycle()
      Log.e(TAG, "Image inspection failed", e)
      502 to errorJson(formatGeminiError(e, "Failed to inspect image."))
    }
  }

  private fun runTextInference(tool: String, prompt: String): Pair<Int, String> {
    return try {
      val text = runBlocking {
        runWithFallback(primaryTextModel, fallbackTextModel) { model ->
          val buf = StringBuilder()
          model.generateContentStream(prompt).collect { chunk ->
            chunk.text?.let { buf.append(it) }
          }
          buf.toString()
        }
      }
      if (text.isBlank()) {
        502 to errorJson("Gemini returned an empty response.")
      } else {
        val obj = JSONObject()
        obj.put("ok", true)
        obj.put("capabilityTier", CapabilityTier.STANDARD.name)
        obj.put("tool", tool)
        obj.put("reply", text.trim())
        200 to obj.toString()
      }
    } catch (e: TimeoutCancellationException) {
      504 to errorJson("Gemini assistant timed out.")
    } catch (e: Exception) {
      Log.e(TAG, "Text inference failed", e)
      502 to errorJson(formatGeminiError(e, "Gemini request failed."))
    }
  }

  private fun decodeBoundedBitmap(file: File, maxDim: Int): Bitmap? {
    return runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(file.absolutePath, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
      var sample = 1
      while ((bounds.outWidth / sample) > maxDim || (bounds.outHeight / sample) > maxDim) {
        sample *= 2
      }
      val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
      }
      BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()
  }

  private fun decodeBoundedBitmapFromSaf(context: Context, docUri: Uri, maxDim: Int): Bitmap? {
    return runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(docUri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
      } ?: return null
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
      var sample = 1
      while ((bounds.outWidth / sample) > maxDim || (bounds.outHeight / sample) > maxDim) {
        sample *= 2
      }
      val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
      }
      context.contentResolver.openInputStream(docUri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, opts)
      }
    }.getOrNull()
  }

  private fun safTreeUriOrNull(vol: StorageVolumeInfo?): Uri? {
    return vol
      ?.takeIf { it.hasSafGrant && it.accessSource == "saf" && !it.treeUri.isNullOrBlank() }
      ?.treeUri
      ?.let { runCatching { Uri.parse(it) }.getOrNull() }
  }

  internal fun formatDrivesReply(drivesJson: JSONObject): String {
    val arr = drivesJson.optJSONArray("drives") ?: JSONArray()
    if (arr.length() == 0) {
      return "No storage drives detected."
    }
    return buildString {
      append("Detected ").append(arr.length()).append(" drive(s):")
      for (i in 0 until arr.length()) {
        val d = arr.optJSONObject(i) ?: continue
        append('\n').append("• ").append(d.optString("label", "Drive"))
          .append(" [").append(d.optString("id")).append("]: ")
        if (!d.optBoolean("readable", true)) {
          val stateLabel = if (d.optString("mountState") == "attached") "Mounting" else "Access Needed"
          append(stateLabel)
          val hint = d.optString("accessHint").trim()
          if (hint.isNotEmpty()) append(" — ").append(hint)
        } else {
          val freeLabel = d.optString("freeLabel").ifBlank { DeviceStats.formatBytes(d.optLong("freeBytes", 0L)) }
          val totalLabel = d.optString("totalLabel").ifBlank { DeviceStats.formatBytes(d.optLong("totalBytes", 0L)) }
          val usedPct = d.optInt("usedPercent", -1)
          append(freeLabel).append(" free of ").append(totalLabel)
          if (usedPct >= 0) append(" (").append(usedPct).append("% used)")
          if (!d.optBoolean("writable", true)) append(" [read-only]")
          else if (d.optString("accessSource") == "saf") append(" [SAF]")
        }
      }
    }
  }

  internal fun formatFileListReply(
    dirPath: String,
    driveLabel: String,
    query: String,
    payload: JSONObject,
    maxShown: Int = 25,
  ): String {
    val arr = payload.optJSONArray("items") ?: JSONArray()
    val total = arr.length()
    val cleanQuery = query.trim()
    if (total == 0) {
      return if (cleanQuery.isNotEmpty()) {
        "No files matching '$cleanQuery' found in $dirPath ($driveLabel)."
      } else {
        "Folder $dirPath ($driveLabel) is empty."
      }
    }
    return buildString {
      if (cleanQuery.isNotEmpty()) {
        append("Found ").append(total).append(" match(es) for '").append(cleanQuery)
          .append("' in ").append(dirPath).append(" (").append(driveLabel).append("):")
      } else {
        append("Contents of ").append(dirPath).append(" (").append(driveLabel)
          .append(") — ").append(total).append(" item(s):")
      }
      val limit = minOf(total, maxShown)
      for (i in 0 until limit) {
        val row = arr.optJSONObject(i) ?: continue
        val isDir = row.optBoolean("isDirectory", false)
        val display = if (cleanQuery.isNotEmpty()) {
          row.optString("path").ifBlank { row.optString("name") }
        } else {
          row.optString("name").ifBlank { row.optString("path") }
        }
        append('\n')
        if (isDir) {
          append("[DIR] ").append(display)
        } else {
          append("• ").append(display)
            .append(" (").append(DeviceStats.formatBytes(row.optLong("size", 0L))).append(')')
        }
      }
      if (total > maxShown) {
        append("\n… and ").append(total - maxShown).append(" more item(s).")
      }
    }
  }

  internal fun formatStatsReply(statsObj: JSONObject): String {
    val bat = statsObj.optInt("batteryPercent", -1)
    val charging = if (statsObj.optBoolean("isCharging")) "charging" else "not charging"
    val temp = statsObj.optString("batteryTempC", "")
    val usedBytes = statsObj.optLong("usedBytes", 0L)
    val freeBytes = statsObj.optLong("freeBytes", 0L)
    val totalBytes = statsObj.optLong("totalBytes", 0L)
    val usedPct = statsObj.optInt("usedPercent", 0)
    val ramUsed = statsObj.optLong("ramUsedBytes", 0L)
    val ramTotal = statsObj.optLong("ramTotalBytes", 0L)
    val ramPct = statsObj.optInt("ramUsedPercent", 0)
    val wifi = statsObj.optString("wifiSummary", "")
    val ip = statsObj.optString("primaryIp", "")
    val port = statsObj.optInt("port", 0)
    val uptime = statsObj.optString("serverUptimeLabel", "")
    val requests = statsObj.optLong("requestsHandled", 0L)
    val model = statsObj.optString("deviceModel", "Host device")
    return buildString {
      append("Host status (").append(model).append("):")
      if (bat >= 0) {
        append("\n• Battery: ").append(bat).append("% (").append(charging)
        if (temp.isNotBlank()) append(", ").append(temp).append("°C")
        append(')')
      }
      append("\n• Internal storage: ").append(DeviceStats.formatBytes(freeBytes)).append(" free of ")
        .append(DeviceStats.formatBytes(totalBytes)).append(" (")
        .append(DeviceStats.formatBytes(usedBytes)).append(" used, ").append(usedPct).append("%)")
      if (ramTotal > 0L) {
        append("\n• RAM: ").append(DeviceStats.formatBytes(ramUsed)).append(" / ")
          .append(DeviceStats.formatBytes(ramTotal)).append(" (").append(ramPct).append("% used)")
      }
      if (wifi.isNotBlank()) {
        append("\n• Network: ").append(wifi)
      }
      if (ip.isNotBlank() && port > 0) {
        append("\n• Server: http://").append(ip).append(':').append(port)
        if (uptime.isNotBlank()) append(" | uptime ").append(uptime)
        append(" | ").append(requests).append(" request(s)")
      }
    }
  }

  internal fun formatAppsReply(
    resultObj: JSONObject,
    query: String,
    includedSystem: Boolean = false,
    maxShown: Int = 25,
  ): String {
    val arr = resultObj.optJSONArray("apps") ?: JSONArray()
    val count = resultObj.optInt("count", arr.length())
    val cleanQuery = query.trim()
    if (arr.length() == 0) {
      return if (cleanQuery.isNotEmpty()) {
        "No installed apps matching '$cleanQuery' found."
      } else {
        "No launchable user apps found."
      }
    }
    return buildString {
      if (cleanQuery.isNotEmpty()) {
        append("Found ").append(count).append(" matching app(s) for '").append(cleanQuery).append("'")
        if (includedSystem) append(" (including system apps)")
        append(':')
      } else {
        append("Installed user apps (").append(count).append("):")
      }
      val limit = minOf(arr.length(), maxShown)
      for (i in 0 until limit) {
        val a = arr.optJSONObject(i) ?: continue
        append("\n• ").append(a.optString("label", "App"))
        val pkg = a.optString("packageName")
        if (pkg.isNotBlank()) append(" (").append(pkg).append(')')
      }
      if (count > maxShown) {
        append("\n… and ").append(count - maxShown).append(" more app(s).")
      }
    }
  }

  private fun buildCompactHostContext(
    context: Context,
    internalRootDir: File,
    activeRootDir: File,
    statsProvider: DeviceStatsProvider,
    resolveSafe: (String) -> File?,
    currentPath: String,
    sourceDriveId: String,
  ): String {
    val stats = statsProvider.getStats(internalRootDir)
    val srcVol = StorageVolumeRegistry.getVolume(sourceDriveId, context, internalRootDir)
    val srcSafUri = safTreeUriOrNull(srcVol)
    val filesArr = runCatching {
      val jsonStr =
        if (srcSafUri != null) {
          SafDriveManager.listDirectoryPayloadJson(
            context = context,
            treeUri = srcSafUri,
            driveId = sourceDriveId,
            relPathRaw = currentPath.ifEmpty { "/" },
            query = "",
          )
        } else {
          val dir = resolveSafe(currentPath)?.takeIf { it.exists() && it.isDirectory } ?: activeRootDir
          StorageOperations.listDirectoryPayloadJson(activeRootDir, dir, "", driveId = sourceDriveId)
        }
      JSONObject(jsonStr).optJSONArray("items") ?: JSONArray()
    }.getOrDefault(JSONArray())
    val fileNames = ArrayList<String>()
    val limit = minOf(filesArr.length(), MAX_CONTEXT_ITEMS)
    for (i in 0 until limit) {
      val row = filesArr.optJSONObject(i) ?: continue
      val isDir = row.optBoolean("isDirectory", false)
      val typeTag = if (isDir) "DIR" else "FILE"
      val sizeLabel = if (isDir) "folder" else DeviceStats.formatBytes(row.optLong("size", 0L))
      fileNames.add("[$typeTag] ${row.optString("path")} ($sizeLabel)")
    }

    val notifSnap = HostNotificationManager.state.value
    val notifLines = notifSnap.items.take(15).map { rec ->
      "key=${rec.key} app=${rec.appLabel} title=${rec.title.take(50)} text=${rec.text.take(80)} replyIdx=${rec.actions.firstOrNull { it.supportsReply }?.index ?: -1}"
    }

    val drives = StorageVolumeRegistry.refresh(context, internalRootDir)
    val driveLines = drives.map { d ->
      val status = when {
        !d.readable && d.mountState == "attached" -> "mounting hint=${d.accessHint}"
        !d.readable -> "access_needed hint=${d.accessHint}"
        else -> "free=${com.example.DeviceStats.formatBytes(d.freeBytes)} writable=${d.writable}"
      }
      "id=${d.id} label=${d.label} type=${d.type.name} readable=${d.readable} $status"
    }

    val utilJson = runCatching { JSONObject(HostUtilitiesManager.getStatusJson(context)) }.getOrDefault(JSONObject())
    val disp = runCatching { HostDisplayManager.getStatus(context) }.getOrNull()
    val appArr = runCatching {
      JSONObject(HostAppsManager.getInstalledAppsJson(context, query = "", includeSystem = false))
        .optJSONArray("apps") ?: JSONArray()
    }.getOrDefault(JSONArray())
    val appLines = ArrayList<String>()
    for (i in 0 until minOf(appArr.length(), MAX_CONTEXT_APPS)) {
      val a = appArr.optJSONObject(i) ?: continue
      appLines.add("${a.optString("label")}=${a.optString("packageName")}")
    }

    return buildString {
      append("Host context:\n")
      append("- Active drive: ").append(sourceDriveId).append('\n')
      append("- Current folder: ").append(currentPath.ifEmpty { "/" }).append('\n')
      append("- Battery: ").append(stats.batteryPercent).append("% charging=").append(stats.isCharging).append('\n')
      append("- Storage used: ").append(stats.usedPercent).append("% RAM used: ").append(stats.ramUsedPercent).append("%\n")
      append("- Torch on: ").append(utilJson.optBoolean("torchOn")).append(" | Ringing: ").append(utilJson.optBoolean("ringing")).append('\n')
      append("- Volumes: media=").append(utilJson.optInt("mediaVolumePercent")).append("% ring=").append(utilJson.optInt("ringVolumePercent")).append("% alarm=").append(utilJson.optInt("alarmVolumePercent")).append("% ringer=").append(utilJson.optString("ringerMode", "normal")).append('\n')
      if (disp != null) {
        append("- Display: brightness=").append(disp.brightnessPercent).append("% auto=").append(disp.autoBrightness).append(" writeSettings=").append(disp.writeSettingsGranted).append('\n')
      }
      append("- Accessibility enabled: ").append(HostAccessibilityManager.isServiceEnabledInSettings(context)).append('\n')
      append("- Detected storage drives:\n")
      driveLines.forEach { append("  ").append(it).append('\n') }
      append("- Launchable user apps (max ").append(MAX_CONTEXT_APPS).append("):\n")
      if (appLines.isEmpty()) append("  (none)\n")
      else append("  ").append(appLines.joinToString(", ")).append('\n')
      append("- Visible files (max ").append(MAX_CONTEXT_ITEMS).append("):\n")
      if (fileNames.isEmpty()) append("  (empty)\n")
      else fileNames.forEach { append("  ").append(it).append('\n') }
      append("- Active notifications (max 15):\n")
      if (notifLines.isEmpty()) append("  (none)\n")
      else notifLines.forEach { append("  ").append(it).append('\n') }
    }
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase(Locale.US)
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private suspend fun <T> runWithFallback(
    primary: GenerativeModel,
    fallback: GenerativeModel,
    block: suspend (GenerativeModel) -> T,
  ): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model hit transient error; falling back", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
  }

  fun createPendingConfirmation(
    tool: String,
    summary: String,
    args: Map<String, String>,
    nowMs: Long = System.currentTimeMillis(),
  ): PendingConfirmation {
    val bytes = ByteArray(16)
    secureRandom.nextBytes(bytes)
    val token = bytes.joinToString("") { "%02x".format(it) }
    val pending = PendingConfirmation(
      token = token,
      tool = tool,
      summary = summary,
      args = args,
      createdAtMs = nowMs,
    )
    pendingTokens[token] = pending
    return pending
  }

  fun pruneExpiredTokens(nowMs: Long = System.currentTimeMillis()) {
    val it = pendingTokens.entries.iterator()
    while (it.hasNext()) {
      val entry = it.next()
      if ((nowMs - entry.value.createdAtMs) > CONFIRMATION_TTL_MS) {
        it.remove()
      }
    }
  }

  fun clearPendingTokensForTest() {
    pendingTokens.clear()
  }

  private fun errorJson(message: String): String {
    val obj = JSONObject()
    obj.put("ok", false)
    obj.put("reason", message)
    obj.put("error", message)
    return obj.toString()
  }
}
