package com.example.lanfilebox.hub

import java.util.Locale

/**
 * Grouping for icons inside the mobile-style Apps launcher.
 */
enum class MobileAppCategory {
  CORE,
  WEB,
}

/**
 * User-selectable layout modes for the unified mobile Apps screen.
 */
enum class AppsLayoutMode(
  val storageKey: String,
  val label: String,
  val shortLabel: String,
) {
  GRID_3X3("grid_3x3", "3×3 Grid", "3×3"),
  GRID_4X4("grid_4x4", "4×4 Grid", "4×4"),
  LIST("list", "List View", "List");

  fun next(): AppsLayoutMode = when (this) {
    GRID_3X3 -> GRID_4X4
    GRID_4X4 -> LIST
    LIST -> GRID_3X3
  }

  companion object {
    val DEFAULT = GRID_4X4

    fun fromStorageKey(raw: String?): AppsLayoutMode {
      val clean = raw?.trim()?.lowercase(Locale.ROOT) ?: return DEFAULT
      return entries.firstOrNull { it.storageKey == clean } ?: DEFAULT
    }
  }
}

/**
 * Pure icon identifiers so [MobileAppsCatalog] stays JVM-testable with zero Compose dependencies.
 */
enum class MobileAppIconKey {
  PHONE,
  WHATSAPP,
  MESSAGES,
  FILES,
  MUSIC,
  BROWSER,
  HUB,
  WEB_UI,
  CHESS,
  LUDO,
  TOUCH,
  SETTINGS,
  GOOGLE,
  DRIVE,
  YOUTUBE,
  CHATGPT,
  GMAIL,
  MAPS,
  DOCS,
  PHOTOS,
  TRANSLATE,
  WIKIPEDIA,
  GITHUB,
  CALENDAR,
  X_SOCIAL,
  NEWS,
  SPOTIFY,
  GEMINI,
  CUSTOM_WEB,
}

/**
 * Type-safe launch action for an icon in the mobile Apps launcher.
 */
sealed interface MobileAppAction {
  data class OpenHubFeature(
    val featureKey: String,
    val browserUrl: String? = null,
  ) : MobileAppAction

  data object OpenMusicPlayer : MobileAppAction

  data object OpenWebUi : MobileAppAction

  data object OpenAndroidSettings : MobileAppAction
}

/**
 * Metadata describing a single launcher icon (core app or web app).
 */
data class MobileAppItem(
  val id: String,
  val label: String,
  val subtitle: String,
  val category: MobileAppCategory,
  val action: MobileAppAction,
  val iconKey: MobileAppIconKey,
  val badgeColorStart: Long,
  val badgeColorEnd: Long,
  val inDock: Boolean = false,
  val keywords: List<String> = emptyList(),
  val isCustom: Boolean = false,
)

/**
 * Android-Settings-style full-card categories wrapping the real LAN FileBox settings cards.
 */
enum class AndroidSettingsCategory(
  val id: String,
  val title: String,
  val subtitle: String,
  val iconBgColor: Long,
  val keywords: List<String>,
) {
  NETWORK_SERVER(
    id = "network_server",
    title = "Network & server",
    subtitle = "HTTP port, HTTPS/TLS, bind IP, trusted Wi-Fi & backups",
    iconBgColor = 0xFF2563EB,
    keywords = listOf("network", "server", "port", "http", "https", "tls", "ssl", "ip", "wifi", "wi-fi", "root", "folder", "backup", "restore"),
  ),
  CONNECTED_DEVICES(
    id = "connected_devices",
    title = "Connected devices & share",
    subtitle = "USB/SD drives, guest access, share links & Bluetooth",
    iconBgColor = 0xFF0D9488,
    keywords = listOf("drives", "usb", "sd", "otg", "storage", "guest", "share", "link", "bluetooth", "bt", "devices", "saf"),
  ),
  AUDIO_SOUND(
    id = "audio_sound",
    title = "Audio & sound effects",
    subtitle = "Transfer chimes, volume level & host audio player",
    iconBgColor = 0xFFD97706,
    keywords = listOf("audio", "sound", "chime", "effects", "volume", "music", "player", "mute", "upload sound", "download sound"),
  ),
  DISPLAY_THEME(
    id = "display_theme",
    title = "Display & personalization",
    subtitle = "Accent color, app grid layout, floating Hub bubble & dialer launch",
    iconBgColor = 0xFF7C3AED,
    keywords = listOf("display", "theme", "accent", "color", "layout", "grid", "3x3", "4x4", "list", "reorder", "arrange", "floating", "bubble", "dialer", "passcode", "secret code", "wallpaper"),
  ),
  APPS_SHORTCUTS(
    id = "apps_shortcuts",
    title = "Apps & shortcuts",
    subtitle = "Customize grid layout, reorder apps, quick launchers & AI",
    iconBgColor = 0xFF059669,
    keywords = listOf("apps", "shortcuts", "layout", "grid", "3x3", "4x4", "list", "reorder", "arrange", "order", "reset", "hub", "music", "whatsapp", "browser", "chess", "ludo", "gemini", "ai", "assistant"),
  ),
  SECURITY_PRIVACY(
    id = "security_privacy",
    title = "Security & privacy",
    subtitle = "LAN PIN lock, biometrics, IP blocklist & diagnostics",
    iconBgColor = 0xFFDC2626,
    keywords = listOf("security", "privacy", "pin", "lock", "biometric", "fingerprint", "block", "ip", "audit", "permissions", "telemetry", "diagnostics"),
  ),
  SYSTEM_POWER(
    id = "system_power",
    title = "System & power",
    subtitle = "Auto-start, wake locks, shake trigger & battery health",
    iconBgColor = 0xFF475569,
    keywords = listOf("system", "power", "boot", "battery", "wake", "lock", "shake", "alarm", "overlay", "accessibility", "permissions", "notifications"),
  ),
  ACCOUNT_PRO(
    id = "account_pro",
    title = "Account & Pro",
    subtitle = "Google sync, cloud backups, Pro plans & admin tools",
    iconBgColor = 0xFF0284C7,
    keywords = listOf("account", "google", "cloud", "sync", "pro", "plan", "subscription", "admin", "sign in"),
  ),
  ABOUT_UPDATES(
    id = "about_updates",
    title = "About & updates",
    subtitle = "App version, upgrade health, developer contact & guide",
    iconBgColor = 0xFF4F46E5,
    keywords = listOf("about", "update", "upgrade", "version", "sha-1", "signing", "release", "developer", "contact", "guide", "walkthrough", "github"),
  ),
}

/**
 * Single source of truth for the mobile-style Apps launcher and categorized Settings hub.
 */
object MobileAppsCatalog {
  val coreApps: List<MobileAppItem> = listOf(
    MobileAppItem(
      id = "phone",
      label = "Phone",
      subtitle = "Dialer, calls & contacts",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenHubFeature(AppIntentRouter.FEATURE_PHONE),
      iconKey = MobileAppIconKey.PHONE,
      badgeColorStart = 0xFF10B981,
      badgeColorEnd = 0xFF059669,
      inDock = true,
      keywords = listOf("call", "dialer", "sim", "contacts", "history"),
    ),
    MobileAppItem(
      id = "whatsapp",
      label = "WhatsApp",
      subtitle = "Chats, voice & media",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenHubFeature(AppIntentRouter.FEATURE_WHATSAPP),
      iconKey = MobileAppIconKey.WHATSAPP,
      badgeColorStart = 0xFF22C55E,
      badgeColorEnd = 0xFF15803D,
      keywords = listOf("wa", "chat", "chats", "stories"),
    ),
    MobileAppItem(
      id = "messages",
      label = "Messages",
      subtitle = "SMS inbox & conversations",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenHubFeature(AppIntentRouter.FEATURE_MESSAGES),
      iconKey = MobileAppIconKey.MESSAGES,
      badgeColorStart = 0xFF3B82F6,
      badgeColorEnd = 0xFF1D4ED8,
      inDock = true,
      keywords = listOf("sms", "messages", "text", "conversations", "inbox"),
    ),
    MobileAppItem(
      id = "files",
      label = "Files",
      subtitle = "Internal, USB & SD drives",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenHubFeature(AppIntentRouter.FEATURE_FILES),
      iconKey = MobileAppIconKey.FILES,
      badgeColorStart = 0xFFF59E0B,
      badgeColorEnd = 0xFFD97706,
      keywords = listOf("storage", "folders", "manager", "usb", "sd", "downloads"),
    ),
    MobileAppItem(
      id = "music",
      label = "Music",
      subtitle = "Offline audio player",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenMusicPlayer,
      iconKey = MobileAppIconKey.MUSIC,
      badgeColorStart = 0xFFEC4899,
      badgeColorEnd = 0xFFBE185D,
      inDock = true,
      keywords = listOf("audio", "songs", "mp3", "player", "queue"),
    ),
    MobileAppItem(
      id = "browser",
      label = "Browser",
      subtitle = "Built-in web browser",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenHubFeature(AppIntentRouter.FEATURE_BROWSER),
      iconKey = MobileAppIconKey.BROWSER,
      badgeColorStart = 0xFF06B6D4,
      badgeColorEnd = 0xFF0E7490,
      inDock = true,
      keywords = listOf("web", "internet", "search", "tabs"),
    ),
    MobileAppItem(
      id = "hub",
      label = "Hub",
      subtitle = "Full-screen Server Hub",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenHubFeature(AppIntentRouter.FEATURE_HUB),
      iconKey = MobileAppIconKey.HUB,
      badgeColorStart = 0xFF6366F1,
      badgeColorEnd = 0xFF4338CA,
      keywords = listOf("server hub", "fsi", "dashboard", "lock screen"),
    ),
    MobileAppItem(
      id = "web_ui",
      label = "Web UI",
      subtitle = "Local ES5 web portal",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenWebUi,
      iconKey = MobileAppIconKey.WEB_UI,
      badgeColorStart = 0xFF0EA5E9,
      badgeColorEnd = 0xFF0369A1,
      keywords = listOf("local", "lan", "http", "portal", "server"),
    ),
    MobileAppItem(
      id = "chess",
      label = "Chess",
      subtitle = "Offline chess vs AI",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenHubFeature(AppIntentRouter.FEATURE_CHESS),
      iconKey = MobileAppIconKey.CHESS,
      badgeColorStart = 0xFF64748B,
      badgeColorEnd = 0xFF334155,
      keywords = listOf("game", "board", "offline"),
    ),
    MobileAppItem(
      id = "ludo",
      label = "Ludo",
      subtitle = "Offline Ludo game",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenHubFeature(AppIntentRouter.FEATURE_LUDO),
      iconKey = MobileAppIconKey.LUDO,
      badgeColorStart = 0xFFEF4444,
      badgeColorEnd = 0xFFB91C1C,
      keywords = listOf("game", "dice", "board", "offline"),
    ),
    MobileAppItem(
      id = "touch",
      label = "Touch",
      subtitle = "Touchpad, gestures & torch",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenHubFeature(AppIntentRouter.FEATURE_TOUCH),
      iconKey = MobileAppIconKey.TOUCH,
      badgeColorStart = 0xFF8B5CF6,
      badgeColorEnd = 0xFF6D28D9,
      keywords = listOf("touchpad", "touch", "gestures", "remote", "torch", "navigation"),
    ),
    MobileAppItem(
      id = "settings",
      label = "Settings",
      subtitle = "All app preferences",
      category = MobileAppCategory.CORE,
      action = MobileAppAction.OpenAndroidSettings,
      iconKey = MobileAppIconKey.SETTINGS,
      badgeColorStart = 0xFF475569,
      badgeColorEnd = 0xFF1E293B,
      inDock = true,
      keywords = listOf("preferences", "config", "system", "security", "network"),
    ),
  )

  val webApps: List<MobileAppItem> = listOf(
    webApp("google", "Google", "Search & discover", "https://www.google.com", MobileAppIconKey.GOOGLE, 0xFF4285F4, 0xFF2563EB, listOf("search", "web")),
    webApp("drive", "Drive", "Google Drive cloud", "https://drive.google.com", MobileAppIconKey.DRIVE, 0xFF0F9D58, 0xFF1D4ED8, listOf("cloud", "files", "storage")),
    webApp("youtube", "YouTube", "Videos & music", "https://m.youtube.com", MobileAppIconKey.YOUTUBE, 0xFFEF4444, 0xFF991B1B, listOf("video", "stream", "yt")),
    webApp("chatgpt", "ChatGPT", "OpenAI web app", "https://chatgpt.com", MobileAppIconKey.CHATGPT, 0xFF10A37F, 0xFF0F766E, listOf("ai", "openai", "chat")),
    webApp("gmail", "Gmail", "Google Mail", "https://mail.google.com", MobileAppIconKey.GMAIL, 0xFFEA4335, 0xFFB91C1C, listOf("email", "mail", "inbox")),
    webApp("maps", "Maps", "Google Maps", "https://maps.google.com", MobileAppIconKey.MAPS, 0xFF34A853, 0xFF0D9488, listOf("navigation", "location", "gps")),
    webApp("docs", "Docs", "Google Docs", "https://docs.google.com", MobileAppIconKey.DOCS, 0xFF3B82F6, 0xFF1E40AF, listOf("documents", "writer", "word")),
    webApp("photos", "Photos", "Google Photos", "https://photos.google.com", MobileAppIconKey.PHOTOS, 0xFFF59E0B, 0xFFDC2626, listOf("gallery", "images", "camera")),
    webApp("translate", "Translate", "Google Translate", "https://translate.google.com", MobileAppIconKey.TRANSLATE, 0xFF2563EB, 0xFF0891B2, listOf("language", "dictionary")),
    webApp("wikipedia", "Wikipedia", "Free encyclopedia", "https://en.m.wikipedia.org", MobileAppIconKey.WIKIPEDIA, 0xFF64748B, 0xFF334155, listOf("wiki", "encyclopedia", "knowledge")),
    webApp("github", "GitHub", "Code & releases", "https://github.com", MobileAppIconKey.GITHUB, 0xFF334155, 0xFF0F172A, listOf("git", "code", "repos", "releases")),
    webApp("calendar", "Calendar", "Google Calendar", "https://calendar.google.com", MobileAppIconKey.CALENDAR, 0xFF2563EB, 0xFF1D4ED8, listOf("events", "schedule", "agenda")),
    webApp("x", "X", "News & social feed", "https://x.com", MobileAppIconKey.X_SOCIAL, 0xFF1F2937, 0xFF090D16, listOf("twitter", "social", "posts")),
    webApp("news", "News", "Google News", "https://news.google.com", MobileAppIconKey.NEWS, 0xFF0EA5E9, 0xFF2563EB, listOf("headlines", "world", "articles")),
    webApp("spotify", "Spotify", "Music web player", "https://open.spotify.com", MobileAppIconKey.SPOTIFY, 0xFF22C55E, 0xFF15803D, listOf("music", "songs", "podcasts")),
    webApp("gemini", "Gemini", "Google Gemini web", "https://gemini.google.com", MobileAppIconKey.GEMINI, 0xFF6366F1, 0xFF8B5CF6, listOf("ai", "google", "assistant")),
  )

  val DEFAULT_DOCK_IDS: List<String> = listOf("phone", "messages", "browser", "music", "settings")
  const val MAX_DOCK_APPS = 5

  val CUSTOM_ACCENT_SWATCHES: List<Pair<Long, Long>> = listOf(
    0xFF2563EB to 0xFF1D4ED8,
    0xFF10B981 to 0xFF059669,
    0xFF8B5CF6 to 0xFF6D28D9,
    0xFFF43F5E to 0xFFBE185D,
    0xFFF59E0B to 0xFFD97706,
    0xFF06B6D4 to 0xFF0E7490,
  )

  val dockApps: List<MobileAppItem>
    get() = resolvedDockApps(DEFAULT_DOCK_IDS, allApps)

  val allApps: List<MobileAppItem>
    get() = coreApps + webApps

  fun combinedCatalog(customApps: List<MobileAppItem>): List<MobileAppItem> =
    coreApps + webApps + customApps

  fun defaultOrderIds(customApps: List<MobileAppItem> = emptyList()): List<String> =
    combinedCatalog(customApps).map { it.id }

  /**
   * Reconciles a saved list of app IDs against the current catalog:
   * preserves valid user order, drops duplicates/unknown IDs, and appends new catalog apps at the end.
   */
  fun normalizeOrder(
    savedIds: List<String>,
    catalog: List<MobileAppItem> = allApps,
  ): List<String> {
    val validIds = catalog.map { it.id }.toSet()
    val seen = LinkedHashSet<String>()
    savedIds.forEach { raw ->
      val clean = raw.trim()
      if (clean in validIds) {
        seen.add(clean)
      }
    }
    catalog.forEach { item ->
      seen.add(item.id)
    }
    return seen.toList()
  }

  /**
   * Returns all catalog apps (core + web merged) sorted according to [savedIds].
   */
  fun orderedAllApps(
    savedIds: List<String>,
    customApps: List<MobileAppItem> = emptyList(),
  ): List<MobileAppItem> {
    val catalog = combinedCatalog(customApps)
    val byId = catalog.associateBy { it.id }
    return normalizeOrder(savedIds, catalog).mapNotNull { byId[it] }
  }

  fun normalizeDockIds(
    savedDockIds: List<String>,
    validIds: Set<String> = allApps.map { it.id }.toSet(),
  ): List<String> {
    val clean = LinkedHashSet<String>()
    savedDockIds.forEach { raw ->
      val id = raw.trim()
      if (id in validIds && clean.size < MAX_DOCK_APPS) {
        clean.add(id)
      }
    }
    if (clean.isEmpty()) {
      DEFAULT_DOCK_IDS.filter { it in validIds }.forEach {
        if (clean.size < MAX_DOCK_APPS) clean.add(it)
      }
    }
    return clean.toList()
  }

  fun resolvedDockApps(
    savedDockIds: List<String>,
    allCatalog: List<MobileAppItem> = allApps,
  ): List<MobileAppItem> {
    val byId = allCatalog.associateBy { it.id }
    val normalized = normalizeDockIds(savedDockIds, byId.keys)
    return normalized.mapNotNull { byId[it] }
  }

  fun normalizeUserHttpsUrl(rawInput: String): String? {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return null
    val withScheme =
      if (trimmed.contains("://")) trimmed
      else "https://$trimmed"
    return if (isSafeHttpsUrl(withScheme)) AppIntentRouter.sanitizeWebUrl(withScheme) else null
  }

  fun buildCustomWebApp(
    id: String,
    label: String,
    url: String,
    colorStart: Long = 0xFF2563EB,
    colorEnd: Long = 0xFF1D4ED8,
  ): MobileAppItem? {
    val cleanLabel = label.trim().take(28)
    val safeUrl = normalizeUserHttpsUrl(url) ?: return null
    val cleanId = id.trim().takeIf { it.isNotEmpty() } ?: return null
    val hostLabel = runCatching { java.net.URI(safeUrl).host.orEmpty().removePrefix("www.") }.getOrDefault("")
    val finalLabel = cleanLabel.ifBlank { hostLabel.substringBefore('.').replaceFirstChar { it.uppercase() }.ifBlank { "Web App" } }
    return MobileAppItem(
      id = cleanId,
      label = finalLabel,
      subtitle = hostLabel.ifBlank { "Custom web app" },
      category = MobileAppCategory.WEB,
      action = MobileAppAction.OpenHubFeature(AppIntentRouter.FEATURE_BROWSER, browserUrl = safeUrl),
      iconKey = MobileAppIconKey.CUSTOM_WEB,
      badgeColorStart = colorStart,
      badgeColorEnd = colorEnd,
      inDock = false,
      keywords = listOf("custom", "web", hostLabel, finalLabel.lowercase(Locale.ROOT)),
      isCustom = true,
    )
  }

  fun encodeCustomWebAppsJson(customApps: List<MobileAppItem>): String {
    val arr = org.json.JSONArray()
    customApps.filter { it.isCustom }.forEach { item ->
      val url = (item.action as? MobileAppAction.OpenHubFeature)?.browserUrl ?: return@forEach
      val obj = org.json.JSONObject().apply {
        put("id", item.id)
        put("label", item.label)
        put("url", url)
        put("colorStart", item.badgeColorStart)
        put("colorEnd", item.badgeColorEnd)
      }
      arr.put(obj)
    }
    return arr.toString()
  }

  fun decodeCustomWebAppsJson(raw: String?): List<MobileAppItem> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = org.json.JSONArray(raw)
      buildList {
        val seenIds = HashSet<String>()
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val id = obj.optString("id", "").trim()
          if (id.isEmpty() || !seenIds.add(id)) continue
          val label = obj.optString("label", "")
          val url = obj.optString("url", "")
          val cStart = obj.optLong("colorStart", 0xFF2563EB)
          val cEnd = obj.optLong("colorEnd", 0xFF1D4ED8)
          buildCustomWebApp(id, label, url, cStart, cEnd)?.let { add(it) }
        }
      }
    }.getOrDefault(emptyList())
  }

  /**
   * Safely moves an item from [fromIndex] to [toIndex]. Returns the original list if indices are invalid or equal.
   */
  fun moveItem(ids: List<String>, fromIndex: Int, toIndex: Int): List<String> {
    if (ids.size < 2) return ids
    if (fromIndex !in ids.indices || toIndex !in ids.indices || fromIndex == toIndex) return ids
    val mutable = ids.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    return mutable.toList()
  }

  /**
   * Safely shifts the item matching [itemId] by [delta] positions (e.g. -1 for up/earlier, +1 for down/later).
   */
  fun moveItemByOffset(ids: List<String>, itemId: String, delta: Int): List<String> {
    val currentIndex = ids.indexOf(itemId)
    if (currentIndex < 0 || delta == 0) return ids
    val targetIndex = (currentIndex + delta).coerceIn(0, ids.lastIndex)
    return moveItem(ids, currentIndex, targetIndex)
  }

  fun parseOrderCsv(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
  }

  fun encodeOrderCsv(ids: List<String>): String =
    ids.joinToString(",")

  fun filterApps(items: List<MobileAppItem>, query: String): List<MobileAppItem> {
    val trimmed = query.trim().lowercase(Locale.ROOT)
    if (trimmed.isEmpty()) return items
    return items.filter { item ->
      item.label.lowercase(Locale.ROOT).contains(trimmed) ||
        item.subtitle.lowercase(Locale.ROOT).contains(trimmed) ||
        item.keywords.any { it.lowercase(Locale.ROOT).contains(trimmed) }
    }
  }

  fun filterSettingsCategories(query: String): List<AndroidSettingsCategory> {
    val trimmed = query.trim().lowercase(Locale.ROOT)
    if (trimmed.isEmpty()) return AndroidSettingsCategory.entries
    return AndroidSettingsCategory.entries.filter { cat ->
      cat.title.lowercase(Locale.ROOT).contains(trimmed) ||
        cat.subtitle.lowercase(Locale.ROOT).contains(trimmed) ||
        cat.keywords.any { it.lowercase(Locale.ROOT).contains(trimmed) }
    }
  }

  fun isSafeHttpsUrl(rawUrl: String): Boolean {
    val sanitized = AppIntentRouter.sanitizeWebUrl(rawUrl) ?: return false
    return sanitized.lowercase(Locale.ROOT).startsWith("https://")
  }

  private fun webApp(
    id: String,
    label: String,
    subtitle: String,
    url: String,
    iconKey: MobileAppIconKey,
    colorStart: Long,
    colorEnd: Long,
    keywords: List<String>,
  ): MobileAppItem {
    val safeUrl = AppIntentRouter.sanitizeWebUrl(url) ?: "https://www.google.com"
    return MobileAppItem(
      id = id,
      label = label,
      subtitle = subtitle,
      category = MobileAppCategory.WEB,
      action = MobileAppAction.OpenHubFeature(AppIntentRouter.FEATURE_BROWSER, browserUrl = safeUrl),
      iconKey = iconKey,
      badgeColorStart = colorStart,
      badgeColorEnd = colorEnd,
      inDock = false,
      keywords = keywords,
    )
  }
}
