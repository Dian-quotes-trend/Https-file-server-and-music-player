package com.example.lanfilebox.hub

import android.content.Intent
import android.net.Uri
import com.example.FsiScheduler
import java.net.URI
import java.util.Locale

/**
 * Type-safe commands routed from external deep links (`lanfilebox://...`),
 * Android App Actions (`actions.intent.OPEN_APP_FEATURE`), and launcher shortcuts.
 */
sealed interface AppIntentCommand {
  data class SetServerRunning(val running: Boolean) : AppIntentCommand
  data class OpenMainTab(val tabKey: String) : AppIntentCommand
  data object OpenMusicPlayer : AppIntentCommand
  data class OpenHubFeature(
    val featureKey: String,
    val browserUrl: String? = null,
  ) : AppIntentCommand
}

/**
 * Secure, pure parser for incoming `lanfilebox://` URIs and `OPEN_APP_FEATURE` extras.
 * Never allows destructive or privacy-bypassing actions (no auto-call/SMS, no file delete,
 * no PIN bypass) and restricts browser deep links strictly to http/https URLs.
 */
object AppIntentRouter {
  const val SCHEME = "lanfilebox"
  const val EXTRA_FEATURE = "feature"
  const val EXTRA_HUB_FEATURE = "extra_hub_feature"
  const val EXTRA_HUB_BROWSER_URL = "extra_hub_browser_url"
  const val EXTRA_WEB_APP_TITLE = "extra_web_app_title"
  const val EXTRA_WEB_APP_ACCENT = "extra_web_app_accent"
  const val EXTRA_WEB_APP_ID = "extra_web_app_id"
  const val EXTRA_COMMAND_HANDLED = "extra_app_intent_handled"

  const val FEATURE_HUB = "hub"
  const val FEATURE_APPS = "apps"
  const val FEATURE_FILES = "files"
  const val FEATURE_BROWSER = "browser"
  const val FEATURE_WEB_APP = "web_app"
  const val FEATURE_SETTINGS = "settings"
  const val FEATURE_PERMISSIONS = "permissions"
  const val FEATURE_LUDO = "ludo"
  const val FEATURE_CHESS = "chess"
  const val FEATURE_WHATSAPP = "whatsapp"
  const val FEATURE_MESSAGES = "messages"
  const val FEATURE_ALERTS = "alerts"
  const val FEATURE_QUICK_CONTROLS = "quick_controls"
  const val FEATURE_TOUCH = "touch"
  const val FEATURE_PHONE = "phone"
  const val FEATURE_ASSISTANT = "assistant"
  const val FEATURE_WIFI_DIRECT = "wifi_direct"

  fun parse(intent: Intent?): AppIntentCommand? {
    if (intent == null) return null
    if (intent.getBooleanExtra(EXTRA_COMMAND_HANDLED, false)) return null

    // 1. Check `lanfilebox://` deep links first
    intent.data?.let { uri ->
      parseUri(uri)?.let { return it }
    }

    // 2. Check `actions.intent.OPEN_APP_FEATURE` / explicit `feature` extra
    val rawFeature = intent.getStringExtra(EXTRA_FEATURE) ?: intent.getStringExtra(EXTRA_HUB_FEATURE)
    val rawUrl = sanitizeWebUrl(intent.getStringExtra(EXTRA_HUB_BROWSER_URL))
    if (!rawFeature.isNullOrBlank()) {
      return parseFeatureString(rawFeature, rawUrl)
    }

    return null
  }

  fun parseUri(uri: Uri?): AppIntentCommand? {
    if (uri == null) return null
    return parseUriString(uri.toString())
  }

  /**
   * Pure-JVM URI parser so unit tests can verify routing and URL sanitization without Android shadows.
   */
  fun parseUriString(rawUri: String?): AppIntentCommand? {
    if (rawUri.isNullOrBlank()) return null
    val parsed = runCatching { URI(rawUri.trim()) }.getOrNull() ?: return null
    if (!SCHEME.equals(parsed.scheme, ignoreCase = true)) return null

    val rawHost = parsed.host ?: parsed.rawAuthority?.substringAfterLast('@')?.substringBefore(':')
    val host = rawHost?.lowercase(Locale.ROOT).orEmpty()
    val path = parsed.path?.trim('/')?.lowercase(Locale.ROOT).orEmpty()
    val route =
      when {
        host.isNotEmpty() && path.isNotEmpty() -> "$host/$path"
        host.isNotEmpty() -> host
        else -> path
      }

    val queryParams = parseQueryParams(parsed.rawQuery)
    val safeUrl = sanitizeWebUrl(queryParams["url"])

    return when (route) {
      "server/start", "start_server", "start" -> AppIntentCommand.SetServerRunning(running = true)
      "server/stop", "stop_server", "stop" -> AppIntentCommand.SetServerRunning(running = false)
      "server", "overview" -> AppIntentCommand.OpenMainTab(FsiScheduler.TAB_OVERVIEW)
      "settings" -> AppIntentCommand.OpenMainTab(FsiScheduler.TAB_SETTINGS_SERVER)
      "controls", "audio" -> AppIntentCommand.OpenMainTab(FsiScheduler.TAB_CONTROLS_AUDIO)
      "music", "play_music" -> AppIntentCommand.OpenMusicPlayer
      "hub", "home", "fsi", "launch_fsi", "open_fsi", "server_hub", "fullscreen", "full_screen" -> AppIntentCommand.OpenHubFeature(FEATURE_HUB)
      "files", "file_manager", "browse_files" -> AppIntentCommand.OpenHubFeature(FEATURE_FILES)
      "browser", "web", "web_browser" -> AppIntentCommand.OpenHubFeature(FEATURE_BROWSER, browserUrl = safeUrl)
      "games/ludo", "ludo" -> AppIntentCommand.OpenHubFeature(FEATURE_LUDO)
      "games/chess", "chess" -> AppIntentCommand.OpenHubFeature(FEATURE_CHESS)
      "whatsapp", "wa" -> AppIntentCommand.OpenHubFeature(FEATURE_WHATSAPP)
      "messages", "messaging", "text_messages" -> AppIntentCommand.OpenHubFeature(FEATURE_MESSAGES)
      "alerts", "notifications", "clipboard" -> AppIntentCommand.OpenHubFeature(FEATURE_ALERTS)
      "quick_controls", "quickcontrols" -> AppIntentCommand.OpenHubFeature(FEATURE_QUICK_CONTROLS)
      "touch", "touchpad", "remote_touch" -> AppIntentCommand.OpenHubFeature(FEATURE_TOUCH)
      "phone", "dialer", "sms" -> AppIntentCommand.OpenHubFeature(FEATURE_PHONE)
      "assistant", "ai", "ai_assistant" -> AppIntentCommand.OpenHubFeature(FEATURE_ASSISTANT)
      "wifi_direct", "wifidirect", "p2p", "direct_share" -> AppIntentCommand.OpenHubFeature(FEATURE_WIFI_DIRECT)
      else -> null
    }
  }

  /**
   * Maps natural-language or canonical feature values (e.g. from `OPEN_APP_FEATURE`)
   * to a safe [AppIntentCommand]. Returns null for unknown commands.
   */
  fun parseFeatureString(rawFeature: String?, optionalBrowserUrl: String? = null): AppIntentCommand? {
    if (rawFeature.isNullOrBlank()) return null
    val normalized =
      rawFeature
        .trim()
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
    val safeUrl = sanitizeWebUrl(optionalBrowserUrl)

    return when (normalized) {
      "start_server", "server_start", "turn_on_server", "enable_server" ->
        AppIntentCommand.SetServerRunning(running = true)
      "stop_server", "server_stop", "turn_off_server", "disable_server" ->
        AppIntentCommand.SetServerRunning(running = false)
      "hub", "server_hub", "home", "fsi", "launch_fsi", "open_fsi", "start_fsi", "show_fsi",
      "open_hub", "launch_hub", "fullscreen", "full_screen", "full_screen_hub", "full_screen_interface" ->
        AppIntentCommand.OpenHubFeature(FEATURE_HUB)
      "files", "file_manager", "browse_files", "storage", "downloads" ->
        AppIntentCommand.OpenHubFeature(FEATURE_FILES)
      "browser", "web_browser", "web" ->
        AppIntentCommand.OpenHubFeature(FEATURE_BROWSER, browserUrl = safeUrl)
      "ludo", "play_ludo", "ludo_game" ->
        AppIntentCommand.OpenHubFeature(FEATURE_LUDO)
      "chess", "play_chess", "chess_game" ->
        AppIntentCommand.OpenHubFeature(FEATURE_CHESS)
      "music", "play_music", "music_player", "player" ->
        AppIntentCommand.OpenMusicPlayer
      "whatsapp", "chats" ->
        AppIntentCommand.OpenHubFeature(FEATURE_WHATSAPP)
      "messages", "messaging", "text_messages" ->
        AppIntentCommand.OpenHubFeature(FEATURE_MESSAGES)
      "alerts", "notifications", "clipboard" ->
        AppIntentCommand.OpenHubFeature(FEATURE_ALERTS)
      "quick_controls", "controls_panel", "toggles" ->
        AppIntentCommand.OpenHubFeature(FEATURE_QUICK_CONTROLS)
      "touch", "touchpad", "remote_touch" ->
        AppIntentCommand.OpenHubFeature(FEATURE_TOUCH)
      "phone", "dialer", "sms" ->
        AppIntentCommand.OpenHubFeature(FEATURE_PHONE)
      "assistant", "ai_assistant", "ai" ->
        AppIntentCommand.OpenHubFeature(FEATURE_ASSISTANT)
      "wifi_direct", "wifidirect", "p2p", "p2p_share", "direct_share" ->
        AppIntentCommand.OpenHubFeature(FEATURE_WIFI_DIRECT)
      "controls", "audio", "audio_controls" ->
        AppIntentCommand.OpenMainTab(FsiScheduler.TAB_CONTROLS_AUDIO)
      "settings", "server_settings" ->
        AppIntentCommand.OpenMainTab(FsiScheduler.TAB_SETTINGS_SERVER)
      "overview", "server", "status" ->
        AppIntentCommand.OpenMainTab(FsiScheduler.TAB_OVERVIEW)
      else -> null
    }
  }

  /**
   * Accepts strictly http:// or https:// URLs with a non-blank host.
   * Rejects file://, content://, javascript:, data:, and malformed inputs.
   */
  fun sanitizeWebUrl(rawUrl: String?): String? {
    val trimmed = rawUrl?.trim()?.takeIf { it.isNotEmpty() && it.length <= 2048 } ?: return null
    val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
    val scheme = parsed.scheme?.lowercase(Locale.ROOT) ?: return null
    if (scheme != "http" && scheme != "https") return null
    val host = parsed.host?.trim()
    if (host.isNullOrEmpty()) return null
    return trimmed
  }

  private fun parseQueryParams(rawQuery: String?): Map<String, String> {
    if (rawQuery.isNullOrBlank()) return emptyMap()
    val result = mutableMapOf<String, String>()
    rawQuery.split('&').forEach { pair ->
      val idx = pair.indexOf('=')
      if (idx > 0) {
        val key = decodeQueryComponent(pair.substring(0, idx)).lowercase(Locale.ROOT)
        val value = decodeQueryComponent(pair.substring(idx + 1))
        if (key.isNotEmpty() && value.isNotEmpty()) {
          result[key] = value
        }
      }
    }
    return result
  }

  private fun decodeQueryComponent(value: String): String =
    runCatching { java.net.URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
