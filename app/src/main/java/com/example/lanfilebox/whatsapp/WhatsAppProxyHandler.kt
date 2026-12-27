package com.example.lanfilebox.whatsapp

import android.content.Context
import com.example.QrCodeGenerator
import java.io.OutputStream
import java.net.URLEncoder
import org.json.JSONObject

/**
 * Strict, allowlisted same-origin proxy translating LAN FileBox Web UI /api/wa/
 * requests into authenticated loopback calls against wa-toolkit on 127.0.0.1.
 * The toolkit Bearer API key stays sealed in Android Keystore and is NEVER returned.
 */
object WhatsAppProxyHandler {

  fun handleApi(
    context: Context,
    method: String,
    path: String,
    queryParams: Map<String, String>,
    rawBodyJson: String,
  ): Pair<Int, String> {
    val sub = path.removePrefix("/api/wa")
    return when {
      // Engine lifecycle, self-installer & honest runtime diagnostics
      method == "GET" && sub == "/engine/info" -> {
        200 to WhatsAppEngineManager.buildEngineInfoJson(context).toString()
      }
      method == "POST" && sub == "/engine/install" -> {
        val ok = WhatsAppEngineManager.startInstallOrRepair(context, autoStart = true)
        (if (ok) 202 else 409) to JSONObject()
          .put("ok", ok)
          .put("message", if (ok) "WhatsApp engine setup started." else "Installation already in progress.")
          .put("engineManager", WhatsAppEngineManager.snapshot.value.toJson())
          .toString()
      }
      method == "POST" && sub == "/engine/cancel" -> {
        WhatsAppEngineManager.cancelActiveOperation(context)
        200 to JSONObject()
          .put("ok", true)
          .put("engineManager", WhatsAppEngineManager.snapshot.value.toJson())
          .toString()
      }
      method == "POST" && sub == "/engine/repair" -> {
        val ok = WhatsAppEngineManager.startInstallOrRepair(context, isRepair = true, autoStart = false)
        (if (ok) 202 else 409) to JSONObject()
          .put("ok", ok)
          .put("message", if (ok) "Repair started." else "Operation already in progress.")
          .put("engineManager", WhatsAppEngineManager.snapshot.value.toJson())
          .toString()
      }
      method == "POST" && sub == "/engine/check-updates" -> {
        val res = WhatsAppEngineManager.checkForUpdates(context)
        res.fold(
          onSuccess = { upd ->
            200 to JSONObject()
              .put("ok", true)
              .put("updateAvailable", upd != null)
              .put("engineManager", WhatsAppEngineManager.snapshot.value.toJson())
              .toString()
          },
          onFailure = { err ->
            503 to JSONObject()
              .put("ok", false)
              .put("error", JSONObject().put("code", "UPDATE_CHECK_FAILED").put("message", err.message ?: "Failed to check updates."))
              .toString()
          },
        )
      }
      method == "POST" && sub == "/engine/update" -> {
        val ok = WhatsAppEngineManager.startInstallOrRepair(context, isUpdate = true, autoStart = true)
        (if (ok) 202 else 409) to JSONObject()
          .put("ok", ok)
          .put("engineManager", WhatsAppEngineManager.snapshot.value.toJson())
          .toString()
      }
      method == "POST" && sub == "/engine/update/dismiss" -> {
        WhatsAppEngineManager.dismissUpdate()
        200 to JSONObject()
          .put("ok", true)
          .put("engineManager", WhatsAppEngineManager.snapshot.value.toJson())
          .toString()
      }
      method == "GET" && sub == "/engine/health" -> {
        val report = WhatsAppEngineManager.checkHealth(context)
        (if (report.ok) 200 else 503) to report.toJson().toString()
      }
      method == "POST" && sub == "/engine/start" -> {
        val (ok, msg) = WhatsAppEngineManager.startEngine(context)
        if (!ok) {
          503 to JSONObject()
            .put("ok", false)
            .put("error", JSONObject().put("code", WhatsAppEngineManager.snapshot.value.errorCode.ifBlank { "RUNTIME_MISSING" }).put("message", msg))
            .toString()
        } else {
          200 to JSONObject().put("ok", true).put("engineState", "starting").put("message", msg).toString()
        }
      }
      method == "POST" && sub == "/engine/stop" -> {
        WhatsAppEngineManager.stopEngine(context)
        200 to JSONObject().put("ok", true).put("engineState", "stopped").toString()
      }
      method == "POST" && sub == "/engine/restart" -> {
        val (ok, msg) = WhatsAppEngineManager.restartEngine(context)
        (if (ok) 200 else 503) to JSONObject().put("ok", ok).put("message", msg).toString()
      }
      method == "POST" && sub == "/engine/recover" -> {
        val (code, body) = WhatsAppApiClient.recoverEngine(context)
        code to body
      }
      method == "POST" && sub == "/engine/sse-reconnect" -> {
        WhatsAppApiClient.reconnectSse(context)
        200 to JSONObject().put("ok", true).put("message", "Live event stream reconnecting.").toString()
      }

      // Incremental event poll feed for legacy browsers (iPad 2 Safari compatible)
      method == "GET" && sub == "/events" -> {
        val since = queryParams["since"]?.toLongOrNull() ?: 0L
        200 to WhatsAppApiClient.readEventsSinceJson(since)
      }

      // Connection
      method == "GET" && sub == "/status" -> {
        val check = WhatsAppNodeBridge.inspectRuntime(context)
        if (!check.available) {
          return 200 to JSONObject()
            .put("ok", false)
            .put("runtimeAvailable", false)
            .put("state", "runtime_missing")
            .put("message", check.detailMessage)
            .put("contacts", JSONObject().put("total", 0).put("saved", 0))
            .toString()
        }
        WhatsAppApiClient.fetchStatus(context)
      }
      method == "GET" && sub == "/qr" -> {
        val (code, body) = WhatsAppApiClient.fetchQr(context)
        handleQrProxy(code, body)
      }
      method == "POST" && sub == "/pair" -> {
        val number = runCatching { JSONObject(rawBodyJson).optString("number", "") }.getOrDefault("")
        if (number.isBlank()) {
          400 to """{"error":{"code":"BAD_REQUEST","message":"Phone number is required."}}"""
        } else {
          WhatsAppApiClient.requestPairingCode(context, number)
        }
      }
      method == "POST" && sub == "/logout" -> {
        val confirm = runCatching { JSONObject(rawBodyJson).optBoolean("confirm", false) }.getOrDefault(false)
        if (!confirm) {
          400 to """{"error":{"code":"BAD_REQUEST","message":"Send {\"confirm\":true} to log out."}}"""
        } else {
          val res = WhatsAppApiClient.logout(context)
          WhatsAppForegroundService.stopService(context)
          res
        }
      }

      // Contacts
      method == "GET" && sub == "/contacts" -> {
        val search = queryParams["search"].orEmpty()
        val saved =
          when (queryParams["saved"]?.lowercase()) {
            "1", "true", "yes" -> true
            "0", "false", "no" -> false
            else -> null
          }
        val limit = (queryParams["limit"]?.toIntOrNull() ?: 100).coerceIn(1, 500)
        val offset = (queryParams["offset"]?.toIntOrNull() ?: 0).coerceAtLeast(0)
        WhatsAppApiClient.listContacts(context, search, saved, limit, offset)
      }
      method == "POST" && sub == "/contacts/sync" -> WhatsAppApiClient.syncContacts(context)
      method == "POST" && sub == "/contacts/check" -> WhatsAppApiClient.requestJson(context, "POST", "/v1/contacts/check", rawBodyJson.ifBlank { "{}" })
      method == "GET" && sub.startsWith("/contacts/") -> {
        val jid = sub.removePrefix("/contacts/").trim('/')
        val pic = queryParams["picture"]?.lowercase() in listOf("1", "true", "yes")
        WhatsAppApiClient.getContact(context, jid, pic)
      }

      // Chats & Messages
      method == "GET" && sub == "/chats" -> {
        val limit = (queryParams["limit"]?.toIntOrNull() ?: 100).coerceIn(1, 500)
        val offset = (queryParams["offset"]?.toIntOrNull() ?: 0).coerceAtLeast(0)
        WhatsAppApiClient.listChats(context, limit, offset)
      }
      method == "GET" && sub.startsWith("/chats/") && sub.endsWith("/messages") -> {
        val jid = sub.removePrefix("/chats/").removeSuffix("/messages").trim('/')
        val limit = (queryParams["limit"]?.toIntOrNull() ?: 50).coerceIn(1, 200)
        val before = queryParams["before"]
        WhatsAppApiClient.listMessages(context, jid, limit, before)
      }
      method == "POST" && sub.startsWith("/chats/") && sub.endsWith("/read") -> {
        val jid = sub.removePrefix("/chats/").removeSuffix("/read").trim('/')
        val enc = URLEncoder.encode(jid, "UTF-8")
        WhatsAppApiClient.requestJson(context, "POST", "/v1/chats/$enc/read", rawBodyJson.ifBlank { "{}" })
      }
      method == "POST" && sub.startsWith("/chats/") && sub.endsWith("/presence") -> {
        val jid = sub.removePrefix("/chats/").removeSuffix("/presence").trim('/')
        val enc = URLEncoder.encode(jid, "UTF-8")
        WhatsAppApiClient.requestJson(context, "POST", "/v1/chats/$enc/presence", rawBodyJson.ifBlank { "{}" })
      }
      method == "POST" && sub == "/messages" -> {
        WhatsAppApiClient.sendMessage(context, rawBodyJson.ifBlank { "{}" })
      }
      method == "POST" && sub.startsWith("/messages/") && sub.endsWith("/react") -> {
        val id = sub.removePrefix("/messages/").removeSuffix("/react").trim('/')
        WhatsAppApiClient.requestJson(context, "POST", "/v1/messages/${URLEncoder.encode(id, "UTF-8")}/react", rawBodyJson.ifBlank { "{}" })
      }
      method == "POST" && sub.startsWith("/messages/") && sub.endsWith("/edit") -> {
        val id = sub.removePrefix("/messages/").removeSuffix("/edit").trim('/')
        WhatsAppApiClient.requestJson(context, "POST", "/v1/messages/${URLEncoder.encode(id, "UTF-8")}/edit", rawBodyJson.ifBlank { "{}" })
      }
      method == "POST" && sub.startsWith("/messages/") && sub.endsWith("/download") -> {
        val id = sub.removePrefix("/messages/").removeSuffix("/download").trim('/')
        WhatsAppApiClient.requestJson(context, "POST", "/v1/messages/${URLEncoder.encode(id, "UTF-8")}/download", rawBodyJson.ifBlank { "{}" })
      }
      method == "DELETE" && sub.startsWith("/messages/") -> {
        val id = sub.removePrefix("/messages/").trim('/')
        val chat = queryParams["chat"].orEmpty()
        if (chat.isBlank()) {
          400 to """{"error":{"code":"BAD_REQUEST","message":"chat query parameter is required."}}"""
        } else {
          WhatsAppApiClient.deleteMessage(context, id, chat)
        }
      }

      // Statuses
      method == "GET" && sub == "/statuses" -> WhatsAppApiClient.listStatuses(context, queryParams["poster"])
      method == "POST" && sub == "/statuses" -> WhatsAppApiClient.postStatus(context, rawBodyJson.ifBlank { "{}" })
      method == "POST" && sub.startsWith("/statuses/") && sub.endsWith("/view") -> {
        val id = sub.removePrefix("/statuses/").removeSuffix("/view").trim('/')
        WhatsAppApiClient.requestJson(context, "POST", "/v1/statuses/${URLEncoder.encode(id, "UTF-8")}/view", rawBodyJson.ifBlank { "{}" })
      }
      method == "POST" && sub.startsWith("/statuses/") && sub.endsWith("/react") -> {
        val id = sub.removePrefix("/statuses/").removeSuffix("/react").trim('/')
        WhatsAppApiClient.requestJson(context, "POST", "/v1/statuses/${URLEncoder.encode(id, "UTF-8")}/react", rawBodyJson.ifBlank { "{}" })
      }
      method == "POST" && sub.startsWith("/statuses/") && sub.endsWith("/download") -> {
        val id = sub.removePrefix("/statuses/").removeSuffix("/download").trim('/')
        WhatsAppApiClient.requestJson(context, "POST", "/v1/statuses/${URLEncoder.encode(id, "UTF-8")}/download", rawBodyJson.ifBlank { "{}" })
      }
      method == "DELETE" && sub.startsWith("/statuses/") -> {
        val id = sub.removePrefix("/statuses/").trim('/')
        WhatsAppApiClient.deleteStatus(context, id)
      }

      else -> 404 to """{"error":{"code":"NOT_FOUND","message":"Unknown WhatsApp proxy endpoint."}}"""
    }
  }

  internal fun handleQrProxy(code: Int, body: String): Pair<Int, String> {
    if (code !in 200..299) {
      val msg =
        WhatsAppViewModel.normalizeApiError(
          body,
          if (code == 404) "No QR code is waiting." else "QR code unavailable (HTTP $code).",
        )
      val errCode =
        runCatching {
          val obj = JSONObject(body)
          val e = obj.optJSONObject("error")
          e?.optString("code").orEmpty().ifBlank { if (code == 404) "NO_QR" else "QR_UNAVAILABLE" }
        }.getOrDefault(if (code == 404) "NO_QR" else "QR_UNAVAILABLE")
      return code to JSONObject()
        .put("error", JSONObject().put("code", errCode).put("message", msg))
        .toString()
    }
    val qr = WhatsAppViewModel.extractQrPayload(body)
      ?: return 404 to JSONObject()
        .put("error", JSONObject().put("code", "NO_QR").put("message", "No QR code is waiting."))
        .toString()
    return runCatching {
      val dataUrl = QrCodeGenerator.renderPngDataUrl(qr, targetPixelSize = 512)
      200 to JSONObject()
        .put("hasQr", true)
        .put("dataUrl", dataUrl)
        .put("expiresInSeconds", (WhatsAppViewModel.QR_EXPIRY_MS / 1000L).toInt())
        .toString()
    }.getOrElse {
      500 to JSONObject()
        .put("error", JSONObject().put("code", "QR_RENDER_FAILED").put("message", "Could not render QR image."))
        .toString()
    }
  }

  fun streamMedia(context: Context, relPath: String, out: OutputStream): Pair<Int, String> {
    return WhatsAppApiClient.streamMediaTo(context, relPath, out)
  }
}
