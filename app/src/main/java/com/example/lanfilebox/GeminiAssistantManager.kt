package com.example.lanfilebox

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.DeviceStatsProvider
import com.example.ServerPreferences
import com.example.ServerRuntimeBus
import com.example.configureAppCheck
import com.example.ensureFirebaseAppInitialized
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
  private const val PRIMARY_TIMEOUT_MS = 25_000L
  private const val FALLBACK_TIMEOUT_MS = 35_000L
  private const val CONFIRMATION_TTL_MS = 5L * 60L * 1000L
  private const val MAX_TEXT_EXCERPT_CHARS = 4_000
  private const val MAX_IMAGE_DIM_PX = 768
  private const val MAX_CONTEXT_ITEMS = 40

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
      "reply" to Schema.string(description = "Brief natural-language response for the user in their browser"),
      "tool" to Schema.enumeration(
        values = listOf(
          "none",
          "list_files",
          "search_files",
          "get_stats",
          "launch_app",
          "dismiss_notification",
          "set_volume",
          "toggle_torch",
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
      "query" to Schema.string(description = "Search query or target label"),
      "packageName" to Schema.string(description = "Android app package name to launch"),
      "notificationKey" to Schema.string(description = "Active notification key"),
      "actionIndex" to Schema.integer(description = "Notification reply action index"),
      "replyText" to Schema.string(description = "Reply message body for reply_notification"),
      "stream" to Schema.string(description = "Audio stream: media, ring, or alarm"),
      "percent" to Schema.integer(description = "Volume percentage 0..100"),
      "torchOn" to Schema.boolean(description = "Desired torch state"),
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
      "accessibilityAction",
    ),
  )

  private val systemPromptText = """
    You are the optional LAN FileBox host assistant running on an Android phone controlled from a web browser on the local network.
    Respond concisely and pick AT MOST ONE tool from the schema to fulfill the user's request.
    Use 'delete_file' only when the user explicitly requests deleting a file/folder.
    Use 'move_file' only when the user explicitly requests moving a file/folder to another folder or drive.
    Use 'reply_notification' only when the user explicitly requests replying to a notification.
    'delete_file', 'move_file', and 'reply_notification' are automatically held for human-in-the-loop confirmation before execution.
    Never invent file paths, drive IDs, notification keys, or package names that are not provided in the user prompt or host context.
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
      modelName = "gemini-4-hydrogen",
      generationConfig = plannerConfig(ThinkingLevel.LOW),
      systemInstruction = content { text(systemPromptText) },
    )
  }

  private val fallbackPlannerModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.5-flash-lite",
      generationConfig = plannerConfig(ThinkingLevel.MINIMAL),
      systemInstruction = content { text(systemPromptText) },
    )
  }

  private val primaryTextModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-4-hydrogen",
      generationConfig = textConfig(ThinkingLevel.LOW),
    )
  }

  private val fallbackTextModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.5-flash-lite",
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
      return 503 to errorJson("Firebase AI is not initialized in this build. Rebuild with google-services.json and restart LAN FileBox.")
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
      502 to errorJson(e.localizedMessage ?: "Gemini chat failed. Check App Check & network.")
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
      return 503 to errorJson("Firebase AI is not initialized in this build. Rebuild with google-services.json and restart LAN FileBox.")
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
        return 502 to errorJson(e.localizedMessage ?: "Gemini request failed. Check App Check & network.")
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

    val assistantReply = plan.optString("reply", "").trim()
    val tool = plan.optString("tool", "none").trim()
    val toolPath = plan.optString("path", "").trim()
    val toolQuery = plan.optString("query", "").trim()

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
        val targetDir = resolveSafe(dirPath)
        if (targetDir == null || !targetDir.exists() || !targetDir.isDirectory) {
          return 404 to errorJson("Folder not found: $dirPath")
        }
        val payload = JSONObject(StorageOperations.listDirectoryPayloadJson(activeRootDir, targetDir, "", driveId = sourceDriveId))
        val count = payload.optJSONArray("items")?.length() ?: 0
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "list_files")
        resp.put("reply", assistantReply.ifEmpty { "Found $count items in $dirPath." })
        resp.put("result", payload)
        200 to resp.toString()
      }
      "search_files" -> {
        val dirPath = toolPath.ifEmpty { currentPath.ifEmpty { "/" } }
        val targetDir = resolveSafe(dirPath) ?: activeRootDir
        val payload = JSONObject(StorageOperations.listDirectoryPayloadJson(activeRootDir, targetDir, toolQuery, driveId = sourceDriveId))
        val count = payload.optJSONArray("items")?.length() ?: 0
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "search_files")
        resp.put("reply", assistantReply.ifEmpty { "Search for '$toolQuery' matched $count item(s)." })
        resp.put("result", payload)
        200 to resp.toString()
      }
      "get_stats" -> {
        val statsObj = JSONObject(statsProvider.toStatsJson(rootDir = rootDir, runtime = ServerRuntimeBus.state.value, prefs = prefs))
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "get_stats")
        resp.put(
          "reply",
          assistantReply.ifEmpty {
            "Battery ${statsObj.optInt("batteryPercent")}% | Storage ${statsObj.optInt("usedPercent")}% used | RAM ${statsObj.optInt("ramUsedPercent")}% used."
          },
        )
        resp.put("result", statsObj)
        200 to resp.toString()
      }
      "list_drives" -> {
        val drivesJson = JSONObject(StorageVolumeRegistry.toDrivesJson(context, rootDir))
        val arr = drivesJson.optJSONArray("drives") ?: JSONArray()
        val summary = buildString {
          if (arr.length() == 0) {
            append("No storage drives detected.")
          } else {
            append("Detected ${arr.length()} drive(s): ")
            for (i in 0 until arr.length()) {
              val d = arr.optJSONObject(i) ?: continue
              if (i > 0) append(" | ")
              append(d.optString("label"))
              append(" [").append(d.optString("id")).append("] ")
              if (!d.optBoolean("readable", true)) {
                val stateLabel = if (d.optString("mountState") == "attached") "Mounting" else "Access Needed"
                append("(").append(stateLabel).append(")")
                val hint = d.optString("accessHint").trim()
                if (hint.isNotEmpty()) append(" — ").append(hint)
              } else {
                append(d.optString("freeLabel")).append(" free")
                if (!d.optBoolean("writable", true)) append(" (read-only)")
              }
            }
          }
        }
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "list_drives")
        resp.put("reply", assistantReply.ifEmpty { summary })
        resp.put("result", drivesJson)
        200 to resp.toString()
      }
      "launch_app" -> {
        val pkg = plan.optString("packageName", "").trim()
        val (code, raw) = HostAppsManager.launchApp(context, pkg)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val resp = JSONObject()
        resp.put("ok", code in 200..299)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "launch_app")
        resp.put("reply", if (code in 200..299) assistantReply.ifEmpty { resultObj.optString("message", "Launched app.") } else resultObj.optString("error", "Could not launch app."))
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "dismiss_notification" -> {
        val key = plan.optString("notificationKey", "").trim()
        val (code, raw) = HostNotificationManager.dismissByKey(context, key)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val resp = JSONObject()
        resp.put("ok", code in 200..299)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "dismiss_notification")
        resp.put("reply", if (code in 200..299) assistantReply.ifEmpty { "Dismissed notification." } else resultObj.optString("error", "Unable to dismiss notification."))
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "set_volume" -> {
        val stream = plan.optString("stream", "media").ifBlank { "media" }
        val pct = if (plan.has("percent") && !plan.isNull("percent")) plan.optInt("percent", 50).coerceIn(0, 100) else 50
        val (code, raw) = HostUtilitiesManager.adjustStreamVolume(context, stream, delta = null, percent = pct)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val resp = JSONObject()
        resp.put("ok", code in 200..299)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "set_volume")
        resp.put("reply", if (code in 200..299) assistantReply.ifEmpty { "Set $stream volume to $pct%." } else resultObj.optString("lastError", "Volume change failed."))
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "toggle_torch" -> {
        val desired = if (plan.has("torchOn") && !plan.isNull("torchOn")) plan.optBoolean("torchOn") else null
        val (code, raw) = HostUtilitiesManager.toggleTorch(context, desired)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val resp = JSONObject()
        resp.put("ok", code in 200..299)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "toggle_torch")
        resp.put("reply", if (code in 200..299) assistantReply.ifEmpty { resultObj.optString("lastMessage", "Toggled flashlight.") } else resultObj.optString("lastError", "Flashlight unavailable."))
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "summarize_text_file" -> {
        summarizeTextFile(toolPath, resolveSafe, cleanPrompt)
      }
      "inspect_image" -> {
        inspectImageFile(toolPath, resolveSafe, cleanPrompt)
      }
      "accessibility_action" -> {
        val action = plan.optString("accessibilityAction", toolQuery).trim()
        val (code, raw) = HostAccessibilityManager.performAction(context, action, toolQuery)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val resp = JSONObject()
        resp.put("ok", code in 200..299)
        resp.put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
        resp.put("tool", "accessibility_action")
        resp.put(
          "reply",
          if (code in 200..299) assistantReply.ifEmpty { resultObj.optString("message", "Executed '$action'.") }
          else resultObj.optString("reason", "Accessibility bridge unavailable."),
        )
        if (!resultObj.optString("requiredSetup").isNullOrEmpty()) {
          resp.put("requiredSetup", resultObj.optString("requiredSetup"))
        }
        resp.put("result", resultObj)
        code to resp.toString()
      }
      "delete_file" -> {
        if (toolPath.isEmpty()) return 400 to errorJson("Assistant did not specify a valid path to delete.")
        val target = resolveSafe(toolPath)
        if (target == null || !target.exists()) {
          return 404 to errorJson("File or folder not found: $toolPath")
        }
        val tokenObj = createPendingConfirmation(
          tool = "delete_file",
          summary = "Delete '${StorageOperations.toRelativeWebPath(activeRootDir, target)}' from '$sourceDriveId'?",
          args = mapOf("path" to toolPath, "sourceDrive" to sourceDriveId),
        )
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "delete_file")
        resp.put("requiresConfirmation", true)
        resp.put("confirmationToken", tokenObj.token)
        resp.put("confirmationSummary", tokenObj.summary)
        resp.put("reply", assistantReply.ifEmpty { "Please confirm before deleting '$toolPath'." })
        200 to resp.toString()
      }
      "move_file" -> {
        if (toolPath.isEmpty()) return 400 to errorJson("Assistant did not specify a valid path to move.")
        val destDrive = plan.optString("destDrive", sourceDriveId).trim().ifBlank { sourceDriveId }
        val destDir = plan.optString("destDir", "").trim()
        if (destDir.isEmpty()) {
          return 400 to errorJson("Assistant did not specify a destination folder to move into.")
        }
        val srcVol = StorageVolumeRegistry.getVolume(sourceDriveId, context, rootDir)
          ?: return 404 to errorJson("Source drive '$sourceDriveId' is not mounted.")
        if (!srcVol.readable) {
          return 403 to errorJson(srcVol.accessHint.ifBlank { "Grant All Files Access to read '${srcVol.label}'." })
        }
        val dstVol = StorageVolumeRegistry.getVolume(destDrive, context, rootDir)
          ?: return 404 to errorJson("Destination drive '$destDrive' is not mounted.")
        if (!dstVol.readable) {
          return 403 to errorJson(dstVol.accessHint.ifBlank { "Grant All Files Access to write '${dstVol.label}'." })
        }
        val srcTarget = StorageVolumeRegistry.resolveSafeTarget(srcVol, toolPath)
        if (srcTarget == null || !srcTarget.exists()) {
          return 404 to errorJson("File or folder not found on '${srcVol.label}': $toolPath")
        }
        val dstTarget = StorageVolumeRegistry.resolveSafeTarget(dstVol, destDir)
        if (dstTarget == null || !dstTarget.exists() || !dstTarget.isDirectory) {
          return 404 to errorJson("Destination folder not found on '${dstVol.label}': $destDir")
        }
        val tokenObj = createPendingConfirmation(
          tool = "move_file",
          summary = "Move '${StorageOperations.toRelativeWebPath(srcVol.rootDir, srcTarget)}' (${srcVol.label}) to '$destDir' (${dstVol.label})?",
          args = mapOf(
            "path" to toolPath,
            "sourceDrive" to srcVol.id,
            "destDrive" to dstVol.id,
            "destDir" to destDir,
          ),
        )
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("capabilityTier", CapabilityTier.STANDARD.name)
        resp.put("tool", "move_file")
        resp.put("requiresConfirmation", true)
        resp.put("confirmationToken", tokenObj.token)
        resp.put("confirmationSummary", tokenObj.summary)
        resp.put("reply", assistantReply.ifEmpty { "Please confirm before moving '$toolPath' to '$destDir'." })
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
        resp.put("reply", assistantReply.ifEmpty { "Please confirm before sending that reply." })
        200 to resp.toString()
      }
      else -> {
        val resp = JSONObject()
        resp.put("ok", true)
        resp.put("tool", "none")
        resp.put("reply", assistantReply.ifEmpty { "Unsupported tool request." })
        200 to resp.toString()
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
        val (effectiveRoot, target) =
          if (srcDrive.equals(StorageVolumeRegistry.INTERNAL_ID, ignoreCase = true)) {
            rootDir to resolveSafe(path)
          } else {
            val srcVol = StorageVolumeRegistry.getVolume(srcDrive, context, rootDir)
              ?: return 404 to errorJson("Source drive '$srcDrive' is no longer mounted.")
            if (!srcVol.readable) {
              return 403 to errorJson(srcVol.accessHint.ifBlank { "Grant All Files Access to delete from '${srcVol.label}'." })
            }
            srcVol.rootDir to StorageVolumeRegistry.resolveSafeTarget(srcVol, path)
          }
        val (code, raw) = StorageOperations.deleteTarget(effectiveRoot, target)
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
        val destDirFile = StorageVolumeRegistry.resolveSafeTarget(dstVol, destDirRel)
        val (code, raw) = StorageOperations.moveTargets(
          sourceRootDir = srcVol.rootDir,
          destRootDir = dstVol.rootDir,
          resolveSourceSafe = { rel -> StorageVolumeRegistry.resolveSafeTarget(srcVol, rel) },
          destDir = destDirFile,
          paths = listOf(path),
          sourceDriveId = srcVol.id,
          destDriveId = dstVol.id,
        )
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val obj = JSONObject()
        obj.put("ok", code in 200..299)
        obj.put("confirmed", true)
        obj.put("tool", "move_file")
        obj.put(
          "reply",
          if (code in 200..299) "Moved '$path' to '$destDirRel' (${dstVol.label})."
          else resultObj.optString("error", "Move failed."),
        )
        obj.put("result", resultObj)
        code to obj.toString()
      }
      "reply_notification" -> {
        val key = pending.args["key"].orEmpty()
        val actionIndex = pending.args["actionIndex"]?.toIntOrNull() ?: 0
        val replyText = pending.args["replyText"].orEmpty()
        val (code, raw) = HostNotificationManager.triggerAction(context, key, actionIndex, replyText)
        val resultObj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        val obj = JSONObject()
        obj.put("ok", code in 200..299)
        obj.put("confirmed", true)
        obj.put("tool", "reply_notification")
        obj.put(
          "reply",
          if (code in 200..299) "Sent notification reply."
          else resultObj.optString("error", "Reply failed."),
        )
        obj.put("result", resultObj)
        code to obj.toString()
      }
      else -> 400 to errorJson("Unsupported pending tool '${pending.tool}'.")
    }
  }

  private fun summarizeTextFile(
    relPath: String,
    resolveSafe: (String) -> File?,
    userPrompt: String,
  ): Pair<Int, String> {
    if (relPath.isEmpty()) return 400 to errorJson("Specify a text file path to summarize.")
    val file = resolveSafe(relPath)
    if (file == null || !file.exists() || !file.isFile) {
      return 404 to errorJson("Text file not found: $relPath")
    }
    val excerpt =
      runCatching {
        file.bufferedReader(Charsets.UTF_8).use { reader ->
          val buf = CharArray(MAX_TEXT_EXCERPT_CHARS)
          val n = reader.read(buf)
          if (n > 0) String(buf, 0, n) else ""
        }
      }.getOrElse {
        return 500 to errorJson("Could not read text excerpt from $relPath.")
      }
    if (excerpt.isBlank()) {
      return 200 to JSONObject()
        .put("ok", true)
        .put("tool", "summarize_text_file")
        .put("reply", "'${file.name}' is empty.")
        .toString()
    }
    val prompt = "Summarize this bounded excerpt (first ${excerpt.length} chars) of '${file.name}' concisely for a web browser screen. User request: $userPrompt\n\n$excerpt"
    return runTextInference("summarize_text_file", prompt)
  }

  private fun inspectImageFile(
    relPath: String,
    resolveSafe: (String) -> File?,
    userPrompt: String,
  ): Pair<Int, String> {
    if (relPath.isEmpty()) return 400 to errorJson("Specify an image file path to inspect.")
    val file = resolveSafe(relPath)
    if (file == null || !file.exists() || !file.isFile) {
      return 404 to errorJson("Image file not found: $relPath")
    }
    val bitmap = decodeBoundedBitmap(file, MAX_IMAGE_DIM_PX)
      ?: return 400 to errorJson("Could not decode image file: ${file.name}")

    return try {
      val prompt = content {
        text("Inspect this downscaled image thumbnail ('${file.name}') and answer concisely: $userPrompt")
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
      502 to errorJson(e.localizedMessage ?: "Failed to inspect image.")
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
      502 to errorJson(e.localizedMessage ?: "Gemini request failed.")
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
    val dir = resolveSafe(currentPath)?.takeIf { it.exists() && it.isDirectory } ?: activeRootDir
    val filesArr = runCatching {
      val arr = JSONObject(StorageOperations.listDirectoryPayloadJson(activeRootDir, dir, "", driveId = sourceDriveId)).optJSONArray("items")
      arr ?: JSONArray()
    }.getOrDefault(JSONArray())
    val fileNames = ArrayList<String>()
    val limit = minOf(filesArr.length(), MAX_CONTEXT_ITEMS)
    for (i in 0 until limit) {
      val row = filesArr.optJSONObject(i) ?: continue
      val typeTag = if (row.optBoolean("isDir")) "DIR" else "FILE"
      fileNames.add("[$typeTag] ${row.optString("path")} (${row.optString("sizeLabel")})")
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

    return buildString {
      append("Host context:\n")
      append("- Active drive: ").append(sourceDriveId).append('\n')
      append("- Current folder: ").append(currentPath.ifEmpty { "/" }).append('\n')
      append("- Battery: ").append(stats.batteryPercent).append("% charging=").append(stats.isCharging).append('\n')
      append("- Storage used: ").append(stats.usedPercent).append("% RAM used: ").append(stats.ramUsedPercent).append("%\n")
      append("- Accessibility enabled: ").append(HostAccessibilityManager.isServiceEnabledInSettings(context)).append('\n')
      append("- Detected storage drives:\n")
      driveLines.forEach { append("  ").append(it).append('\n') }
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
