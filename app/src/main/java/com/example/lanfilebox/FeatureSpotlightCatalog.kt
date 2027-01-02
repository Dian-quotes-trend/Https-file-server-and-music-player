package com.example.lanfilebox

import com.example.FsiScheduler
import com.example.lanfilebox.hub.AppIntentRouter
import java.util.Locale

enum class SpotlightCategory(val label: String) {
  ALL("All"),
  FILES_SYNC("Files & Sync"),
  HUB_TOOLS("Hub Tools"),
  SECURITY("Security"),
  CLOUD_PRO("Cloud & Pro"),
}

sealed interface SpotlightDestination {
  data class MainTab(
    val tabKey: String,
    val settingsFilter: String = "",
  ) : SpotlightDestination

  data class HubFeature(val featureKey: String) : SpotlightDestination

  data class Action(val actionId: String) : SpotlightDestination
}

data class SpotlightEntry(
  val id: String,
  val title: String,
  val subtitle: String,
  val category: SpotlightCategory,
  val keywords: List<String>,
  val destination: SpotlightDestination,
  val isProBadge: Boolean = false,
  val requiresGemini: Boolean = false,
)

object FeatureSpotlightCatalog {
  const val ACTION_UNIFIED_TRANSFERS = "unified_transfers"
  const val ACTION_PRO_UPGRADE = "pro_upgrade"
  const val ACTION_DIAGNOSTICS_VIEWER = "diagnostics_viewer"
  const val ACTION_PRIVACY_CENTER = "privacy_center"

  val ALL_ENTRIES: List<SpotlightEntry> =
    listOf(
      SpotlightEntry(
        id = "hub_files",
        title = "Browse Files & External Drives",
        subtitle = "Internal, USB OTG, SD Card, Drive & Speed Test",
        category = SpotlightCategory.FILES_SYNC,
        keywords = listOf("files", "usb", "otg", "sd", "card", "storage", "benchmark", "temperature", "drive"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_FILES),
      ),
      SpotlightEntry(
        id = "hub_wifi_direct",
        title = "Wi-Fi Direct P2P Share",
        subtitle = "Peer-to-peer transfer with no router or AP",
        category = SpotlightCategory.FILES_SYNC,
        keywords = listOf("wifi", "direct", "p2p", "peer", "share", "nearby", "hotspot"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_WIFI_DIRECT),
      ),
      SpotlightEntry(
        id = "action_transfers",
        title = "Unified Transfer Center",
        subtitle = "LAN HTTP, Resumable Queue, P2P & Downloads",
        category = SpotlightCategory.FILES_SYNC,
        keywords = listOf("transfer", "queue", "pause", "resume", "upload", "download", "progress", "eta"),
        destination = SpotlightDestination.Action(ACTION_UNIFIED_TRANSFERS),
      ),
      SpotlightEntry(
        id = "settings_cloud_drive",
        title = "Google Drive & Cloud Backup",
        subtitle = "Sign in, auto-sync Drive files & settings snapshots",
        category = SpotlightCategory.CLOUD_PRO,
        keywords = listOf("google", "drive", "cloud", "backup", "restore", "account", "sync"),
        destination = SpotlightDestination.MainTab(FsiScheduler.TAB_SETTINGS_SERVER, "cloud"),
      ),
      SpotlightEntry(
        id = "action_pro_plans",
        title = "LAN FileBox Pro Plans",
        subtitle = "Compare Free vs Pro features and entitlement status",
        category = SpotlightCategory.CLOUD_PRO,
        keywords = listOf("pro", "premium", "upgrade", "plan", "billing", "monetization", "entitlement"),
        destination = SpotlightDestination.Action(ACTION_PRO_UPGRADE),
        isProBadge = true,
      ),
      SpotlightEntry(
        id = "action_diagnostics",
        title = "Usage Analytics & Bug Log",
        subtitle = "7-day opens chart, crash trace & bug report history",
        category = SpotlightCategory.CLOUD_PRO,
        keywords = listOf("analytics", "usage", "bug", "crash", "telemetry", "diagnostics", "log", "metrics"),
        destination = SpotlightDestination.Action(ACTION_DIAGNOSTICS_VIEWER),
      ),
      SpotlightEntry(
        id = "settings_server",
        title = "Server Port, Bind IP & Root",
        subtitle = "Configure HTTP/LAN port, interface IP & shared root",
        category = SpotlightCategory.FILES_SYNC,
        keywords = listOf("port", "ip", "bind", "root", "folder", "http", "server", "config"),
        destination = SpotlightDestination.MainTab(FsiScheduler.TAB_SETTINGS_SERVER, "server"),
      ),
      SpotlightEntry(
        id = "settings_trusted_wifi",
        title = "Trusted Wi-Fi & Folder Auto-Backup",
        subtitle = "Auto-start LAN server & sync folders on saved SSIDs",
        category = SpotlightCategory.FILES_SYNC,
        keywords = listOf("trusted", "wifi", "ssid", "auto", "backup", "folder", "sync", "rule"),
        destination = SpotlightDestination.MainTab(FsiScheduler.TAB_SETTINGS_SERVER, "wifi"),
        isProBadge = true,
      ),
      SpotlightEntry(
        id = "settings_tls",
        title = "HTTPS / TLS & Certificates",
        subtitle = "Self-signed or custom X.509 cert & TLS ports",
        category = SpotlightCategory.SECURITY,
        keywords = listOf("https", "tls", "ssl", "certificate", "pem", "security", "encrypt"),
        destination = SpotlightDestination.MainTab(FsiScheduler.TAB_SETTINGS_SECURITY),
        isProBadge = true,
      ),
      SpotlightEntry(
        id = "settings_pin_shares",
        title = "LAN PIN, Guest Mode & Share Links",
        subtitle = "Access PIN, blocklist, trusted devices & expiring links",
        category = SpotlightCategory.SECURITY,
        keywords = listOf("pin", "guest", "share", "link", "block", "ip", "biometric", "lock"),
        destination = SpotlightDestination.MainTab(FsiScheduler.TAB_SETTINGS_SECURITY),
      ),
      SpotlightEntry(
        id = "action_privacy",
        title = "Privacy & Permissions Center",
        subtitle = "Capability kill switches & redacted exposure audit",
        category = SpotlightCategory.SECURITY,
        keywords = listOf("privacy", "permissions", "audit", "kill", "exposure", "capability"),
        destination = SpotlightDestination.Action(ACTION_PRIVACY_CENTER),
      ),
      SpotlightEntry(
        id = "settings_floating_hub",
        title = "Floating Hub Bubble & Dialer Passcode",
        subtitle = "Shazam-style overlay bubble, secret code & lock screen",
        category = SpotlightCategory.HUB_TOOLS,
        keywords = listOf("floating", "bubble", "overlay", "dialer", "passcode", "secret", "lock", "accessibility"),
        destination = SpotlightDestination.MainTab(FsiScheduler.TAB_SETTINGS_SERVER, "floating"),
      ),
      SpotlightEntry(
        id = "hub_quick_controls",
        title = "Host Audio & Hardware Controls",
        subtitle = "Torch, ringer, volume sliders, media & brightness",
        category = SpotlightCategory.HUB_TOOLS,
        keywords = listOf("audio", "music", "torch", "flashlight", "volume", "ringer", "brightness", "hardware"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_QUICK_CONTROLS),
      ),
      SpotlightEntry(
        id = "hub_touch",
        title = "Touchpad & Remote Gestures",
        subtitle = "Interactive touch surface, host navigation & torch",
        category = SpotlightCategory.HUB_TOOLS,
        keywords = listOf("touch", "touchpad", "gestures", "remote", "navigation", "torch"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_TOUCH),
      ),
      SpotlightEntry(
        id = "hub_phone",
        title = "Remote Phone Dialer & SMS",
        subtitle = "Dialer, call logs, contacts & SMS inbox",
        category = SpotlightCategory.HUB_TOOLS,
        keywords = listOf("phone", "dial", "call", "contacts", "sms", "text"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_PHONE),
      ),
      SpotlightEntry(
        id = "hub_messages",
        title = "Messages & SMS Inbox",
        subtitle = "Conversations, threaded SMS chat & composer",
        category = SpotlightCategory.HUB_TOOLS,
        keywords = listOf("messages", "sms", "inbox", "text", "conversations"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_MESSAGES),
      ),
      SpotlightEntry(
        id = "hub_whatsapp",
        title = "WhatsApp Host Bridge",
        subtitle = "Pair, sync chats, stories & media",
        category = SpotlightCategory.HUB_TOOLS,
        keywords = listOf("whatsapp", "chat", "stories", "qr", "pair", "messages"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_WHATSAPP),
      ),
      SpotlightEntry(
        id = "hub_alerts",
        title = "Notifications & Clipboard Alerts",
        subtitle = "Host notification feed & quick clipboard sync",
        category = SpotlightCategory.HUB_TOOLS,
        keywords = listOf("notifications", "alerts", "clipboard", "reply"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_ALERTS),
      ),
      SpotlightEntry(
        id = "hub_browser",
        title = "Hub Web Browser & Downloads",
        subtitle = "Built-in browser with local media interceptor",
        category = SpotlightCategory.HUB_TOOLS,
        keywords = listOf("browser", "web", "url", "downloads", "bookmark"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_BROWSER),
      ),
      SpotlightEntry(
        id = "hub_assistant",
        title = "Gemini AI Assistant",
        subtitle = "Local file summaries & natural language actions",
        category = SpotlightCategory.HUB_TOOLS,
        keywords = listOf("ai", "gemini", "assistant", "chat", "summary"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_ASSISTANT),
        requiresGemini = true,
      ),
      SpotlightEntry(
        id = "hub_chess",
        title = "Play Chess",
        subtitle = "Local AI & LAN/pass-and-play chess board",
        category = SpotlightCategory.HUB_TOOLS,
        keywords = listOf("chess", "game", "board"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_CHESS),
      ),
      SpotlightEntry(
        id = "hub_ludo",
        title = "Play Ludo",
        subtitle = "4-player classic Ludo board game",
        category = SpotlightCategory.HUB_TOOLS,
        keywords = listOf("ludo", "game", "dice", "board"),
        destination = SpotlightDestination.HubFeature(AppIntentRouter.FEATURE_LUDO),
      ),
      SpotlightEntry(
        id = "settings_audio_feedback",
        title = "Audio Feedback & Sound Effects",
        subtitle = "Subtle chimes for uploads, downloads, and connection alerts",
        category = SpotlightCategory.FILES_SYNC,
        keywords = listOf("audio", "sound", "effects", "chime", "upload", "download", "connection", "alert", "bell", "volume"),
        destination = SpotlightDestination.MainTab(FsiScheduler.TAB_SETTINGS_SERVER),
      ),
    )

  fun search(
    query: String,
    category: SpotlightCategory = SpotlightCategory.ALL,
    includeGemini: Boolean = true,
  ): List<SpotlightEntry> {
    val cleanQuery = query.trim().lowercase(Locale.US)
    val base =
      ALL_ENTRIES.filter { entry ->
        (includeGemini || !entry.requiresGemini) &&
          (category == SpotlightCategory.ALL || entry.category == category)
      }
    if (cleanQuery.isEmpty()) return base

    val tokens = cleanQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return base
      .mapNotNull { entry ->
        val titleLower = entry.title.lowercase(Locale.US)
        val subLower = entry.subtitle.lowercase(Locale.US)
        val kwLower = entry.keywords.joinToString(" ").lowercase(Locale.US)
        val allText = "$titleLower $subLower $kwLower"
        if (!tokens.all { allText.contains(it) }) return@mapNotNull null

        val score =
          when {
            titleLower.startsWith(cleanQuery) -> 100
            titleLower.contains(cleanQuery) -> 80
            entry.keywords.any { it == cleanQuery } -> 70
            entry.keywords.any { it.startsWith(cleanQuery) } -> 60
            else -> 40
          }
        entry to score
      }
      .sortedByDescending { it.second }
      .map { it.first }
  }
}
