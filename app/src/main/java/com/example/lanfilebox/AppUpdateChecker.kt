package com.example.lanfilebox

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.lanfilebox.whatsapp.WhatsAppArchiveVerifier
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray

data class AvailableAppUpdate(
  val tagName: String,
  val versionName: String,
  val versionCode: Int?,
  val downloadUrl: String,
  val releasePageUrl: String,
  val releaseNotes: String,
  val publishedAt: String,
  val apkSizeBytes: Long?,
  val signingSha1: String?,
  val isDirectApk: Boolean,
  val compatibility: UpgradeCompatibilityResult?,
)

sealed interface AppUpdateCheckState {
  data object Idle : AppUpdateCheckState
  data object Checking : AppUpdateCheckState
  data class UpToDate(val checkedAtMs: Long) : AppUpdateCheckState
  data class UpdateAvailable(
    val update: AvailableAppUpdate,
    val checkedAtMs: Long,
    val dismissed: Boolean = false,
  ) : AppUpdateCheckState
  data class Error(val message: String, val checkedAtMs: Long) : AppUpdateCheckState
}

/**
 * Checks GitHub Releases for newer LAN FileBox Android APK releases (ignoring `wa-runtime-*`
 * WhatsApp engine tags), validates URLs against the repository allowlist, compares versionCode /
 * semver and optional signing SHA-1 fingerprints, and caches results locally for 6 hours.
 */
object AppUpdateChecker {
  private const val TAG = "AppUpdateChecker"
  private const val PREFS_NAME = "lan_filebox_update_check"
  private const val KEY_LAST_CHECK_MS = "last_check_ms"
  private const val KEY_DISMISSED_TAG = "dismissed_tag"
  private const val KEY_CACHED_TAG = "cached_tag"
  private const val KEY_CACHED_VER_NAME = "cached_ver_name"
  private const val KEY_CACHED_VER_CODE = "cached_ver_code"
  private const val KEY_CACHED_DL_URL = "cached_dl_url"
  private const val KEY_CACHED_PAGE_URL = "cached_page_url"
  private const val KEY_CACHED_NOTES = "cached_notes"
  private const val KEY_CACHED_PUBLISHED = "cached_published"
  private const val KEY_CACHED_SIZE = "cached_size"
  private const val KEY_CACHED_SHA1 = "cached_sha1"
  private const val KEY_CACHED_IS_APK = "cached_is_apk"

  const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours
  private const val CONNECT_TIMEOUT_MS = 8_000
  private const val READ_TIMEOUT_MS = 10_000
  private const val MAX_RESPONSE_BYTES = 256 * 1024

  val RELEASES_API_URL =
    "https://api.github.com/repos/${WhatsAppArchiveVerifier.REPO_SLUG}/releases?per_page=15"

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow<AppUpdateCheckState>(AppUpdateCheckState.Idle)
  val state: StateFlow<AppUpdateCheckState> = _state.asStateFlow()

  @Volatile private var cacheLoaded = false

  fun loadCachedState(context: Context) {
    val appCtx = context.applicationContext ?: context
    if (cacheLoaded) return
    synchronized(this) {
      if (cacheLoaded) return
      val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val lastMs = sp.getLong(KEY_LAST_CHECK_MS, 0L)
      val tag = sp.getString(KEY_CACHED_TAG, "").orEmpty()
      val dlUrl = sp.getString(KEY_CACHED_DL_URL, "").orEmpty()
      val pageUrl = sp.getString(KEY_CACHED_PAGE_URL, "").orEmpty()
      val dismissedTag = sp.getString(KEY_DISMISSED_TAG, null)
      if (tag.isNotBlank() && dlUrl.isNotBlank() && isTrustedAppReleaseUrl(dlUrl)) {
        val verName = sp.getString(KEY_CACHED_VER_NAME, "").orEmpty()
        val rawCode = sp.getInt(KEY_CACHED_VER_CODE, -1)
        val verCode = rawCode.takeIf { it > 0 }
        val sha1 = sp.getString(KEY_CACHED_SHA1, null)?.takeIf { it.isNotBlank() }
        val sizeRaw = sp.getLong(KEY_CACHED_SIZE, -1L)
        val isNewer = isRemoteNewer(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME, verCode, verName)
        if (isNewer) {
          val currentSha1 = AppUpgradeManager.status.value.signingSha1.ifBlank {
            AppUpgradeManager.readInstalledSigningSha1(appCtx)
          }
          val compat =
            if (verCode != null) {
              AppUpgradeManager.evaluateUpgradeCompatibility(
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME,
                currentSha1 = currentSha1,
                targetVersionCode = verCode,
                targetVersionName = verName,
                targetSha1 = sha1,
              )
            } else {
              null
            }
          _state.value = AppUpdateCheckState.UpdateAvailable(
            update = AvailableAppUpdate(
              tagName = tag,
              versionName = verName,
              versionCode = verCode,
              downloadUrl = dlUrl,
              releasePageUrl = pageUrl.ifBlank { dlUrl },
              releaseNotes = sp.getString(KEY_CACHED_NOTES, "").orEmpty(),
              publishedAt = sp.getString(KEY_CACHED_PUBLISHED, "").orEmpty(),
              apkSizeBytes = sizeRaw.takeIf { it > 0L },
              signingSha1 = sha1,
              isDirectApk = sp.getBoolean(KEY_CACHED_IS_APK, false),
              compatibility = compat,
            ),
            checkedAtMs = lastMs,
            dismissed = tag == dismissedTag,
          )
        } else if (lastMs > 0L) {
          clearCachedUpdate(appCtx)
          _state.value = AppUpdateCheckState.UpToDate(lastMs)
        }
      } else if (lastMs > 0L) {
        _state.value = AppUpdateCheckState.UpToDate(lastMs)
      }
      cacheLoaded = true
    }
  }

  fun checkInBackgroundIfDue(context: Context, force: Boolean = false) {
    val appCtx = context.applicationContext ?: context
    loadCachedState(appCtx)
    if (_state.value is AppUpdateCheckState.Checking) return
    val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val lastMs = sp.getLong(KEY_LAST_CHECK_MS, 0L)
    val now = System.currentTimeMillis()
    if (!force && lastMs > 0L && (now - lastMs) < CHECK_INTERVAL_MS) {
      return
    }
    scope.launch { checkNow(appCtx, force = force) }
  }

  fun checkNow(context: Context, force: Boolean = true) {
    val appCtx = context.applicationContext ?: context
    loadCachedState(appCtx)
    val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val now = System.currentTimeMillis()
    if (!force) {
      val lastMs = sp.getLong(KEY_LAST_CHECK_MS, 0L)
      if (lastMs > 0L && (now - lastMs) < CHECK_INTERVAL_MS) return
    }
    if (!hasInternetConnection(appCtx)) {
      if (force) {
        _state.value = AppUpdateCheckState.Error("No internet connection to check for updates.", now)
      }
      return
    }
    _state.value = AppUpdateCheckState.Checking
    try {
      val jsonBody = fetchReleasesJson()
      val currentSha1 = AppUpgradeManager.status.value.signingSha1.ifBlank {
        AppUpgradeManager.readInstalledSigningSha1(appCtx)
      }
      val found =
        parseLatestAppRelease(
          jsonBody = jsonBody,
          currentVersionCode = BuildConfig.VERSION_CODE,
          currentVersionName = BuildConfig.VERSION_NAME,
          currentSha1 = currentSha1,
        )
      sp.edit().putLong(KEY_LAST_CHECK_MS, now).apply()
      if (found != null) {
        saveCachedUpdate(appCtx, found)
        val dismissedTag = sp.getString(KEY_DISMISSED_TAG, null)
        _state.value = AppUpdateCheckState.UpdateAvailable(
          update = found,
          checkedAtMs = now,
          dismissed = found.tagName == dismissedTag,
        )
      } else {
        clearCachedUpdate(appCtx)
        _state.value = AppUpdateCheckState.UpToDate(now)
      }
    } catch (e: Exception) {
      Log.w(TAG, "App update check failed: ${e.message}")
      if (force) {
        _state.value = AppUpdateCheckState.Error(
          e.localizedMessage?.take(120) ?: "Could not reach GitHub Releases.",
          now,
        )
      } else {
        // Restore cached state silently on automatic background failure.
        val cachedTag = sp.getString(KEY_CACHED_TAG, "").orEmpty()
        if (cachedTag.isBlank()) {
          _state.value = AppUpdateCheckState.Idle
        }
      }
    }
  }

  fun dismissUpdate(context: Context, tagName: String) {
    val appCtx = context.applicationContext ?: context
    appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_DISMISSED_TAG, tagName)
      .apply()
    val cur = _state.value
    if (cur is AppUpdateCheckState.UpdateAvailable && cur.update.tagName == tagName) {
      _state.value = cur.copy(dismissed = true)
    }
  }

  fun openDownload(context: Context, update: AvailableAppUpdate): Boolean {
    val targetUrl =
      when {
        isTrustedAppReleaseUrl(update.downloadUrl) -> update.downloadUrl
        isTrustedAppReleaseUrl(update.releasePageUrl) -> update.releasePageUrl
        else -> return false
      }
    return runCatching {
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  fun isTrustedAppReleaseUrl(rawUrl: String?): Boolean {
    if (rawUrl.isNullOrBlank()) return false
    return WhatsAppArchiveVerifier.isTrustedReleaseUrl(rawUrl, allowLoopbackForTest = false)
  }

  /**
   * Parses the GitHub Releases JSON array, ignores drafts, prereleases, and `wa-runtime-*`
   * engine releases, and returns the newest LAN FileBox APK release if it is newer than the
   * currently installed app.
   */
  fun parseLatestAppRelease(
    jsonBody: String,
    currentVersionCode: Int,
    currentVersionName: String,
    currentSha1: String?,
  ): AvailableAppUpdate? {
    val array = JSONArray(jsonBody)
    for (i in 0 until array.length()) {
      val obj = array.optJSONObject(i) ?: continue
      if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) continue
      val tag = obj.optString("tag_name", "").trim()
      if (tag.isEmpty()) continue
      // Skip WhatsApp runtime engine releases published in the same repository.
      if (tag.lowercase(Locale.US).startsWith("wa-runtime-")) continue

      val body = obj.optString("body", "").trim()
      val versionName = extractVersionName(tag)
      if (versionName.isEmpty()) continue
      val versionCode = extractVersionCode(tag, body)
      val remoteSha1 = extractSha1(body)
      val htmlUrl = obj.optString("html_url", "").trim()
      val (apkUrl, apkSize) = selectBestApkAsset(obj.optJSONArray("assets"))

      val chosenUrl = apkUrl ?: htmlUrl
      if (!isTrustedAppReleaseUrl(chosenUrl)) continue

      if (!isRemoteNewer(currentVersionCode, currentVersionName, versionCode, versionName)) {
        return null
      }

      val compat =
        if (versionCode != null) {
          AppUpgradeManager.evaluateUpgradeCompatibility(
            currentVersionCode = currentVersionCode,
            currentVersionName = currentVersionName,
            currentSha1 = currentSha1,
            targetVersionCode = versionCode,
            targetVersionName = versionName,
            targetSha1 = remoteSha1,
          )
        } else {
          null
        }

      return AvailableAppUpdate(
        tagName = tag,
        versionName = versionName,
        versionCode = versionCode,
        downloadUrl = chosenUrl,
        releasePageUrl = if (isTrustedAppReleaseUrl(htmlUrl)) htmlUrl else chosenUrl,
        releaseNotes = summarizeReleaseNotes(body),
        publishedAt = obj.optString("published_at", "").take(10),
        apkSizeBytes = apkSize,
        signingSha1 = remoteSha1,
        isDirectApk = apkUrl != null,
        compatibility = compat,
      )
    }
    return null
  }

  private fun selectBestApkAsset(assets: JSONArray?): Pair<String?, Long?> {
    if (assets == null) return null to null
    var fallbackUrl: String? = null
    var fallbackSize: Long? = null
    for (i in 0 until assets.length()) {
      val asset = assets.optJSONObject(i) ?: continue
      val name = asset.optString("name", "").lowercase(Locale.US)
      if (!name.endsWith(".apk")) continue
      val url = asset.optString("browser_download_url", "").trim()
      if (!isTrustedAppReleaseUrl(url)) continue
      val size = asset.optLong("size", -1L).takeIf { it > 0L }
      if (name.contains("release")) {
        return url to size
      }
      if (fallbackUrl == null) {
        fallbackUrl = url
        fallbackSize = size
      }
    }
    return fallbackUrl to fallbackSize
  }

  fun isRemoteNewer(
    currentVersionCode: Int,
    currentVersionName: String,
    remoteVersionCode: Int?,
    remoteVersionName: String,
  ): Boolean {
    if (remoteVersionCode != null && remoteVersionCode > 0) {
      return remoteVersionCode > currentVersionCode
    }
    return compareSemver(currentVersionName, remoteVersionName) < 0
  }

  fun extractVersionName(tag: String): String {
    val cleaned = tag.trim()
      .removePrefix("app-")
      .removePrefix("lan-filebox-")
      .removePrefix("release-")
      .removePrefix("v")
      .removePrefix("V")
    val match = Regex("""\d+(?:\.\d+)+""").find(cleaned)
    return match?.value ?: ""
  }

  fun extractVersionCode(tag: String, body: String): Int? {
    val tagMatch = Regex("""(?i)(?:code[-_ ]?|build[-_ ]?|\+)(\d{1,7})""").find(tag)
    if (tagMatch != null) return tagMatch.groupValues[1].toIntOrNull()
    val bodyMatch = Regex("""(?i)version\s*code\s*[:=#]?\s*(\d{1,7})""").find(body)
    return bodyMatch?.groupValues?.get(1)?.toIntOrNull()
  }

  fun extractSha1(body: String): String? {
    val labeled =
      Regex("""(?i)sha[-_ ]?1\s*[:=]\s*([0-9a-fA-F: ]{40,65})""").find(body)
        ?: return null
    val norm = AppUpgradeManager.normalizeSha1(labeled.groupValues[1])
    return norm.takeIf { it.isNotEmpty() }
  }

  fun compareSemver(current: String, target: String): Int {
    val curParts = current.split(".").mapNotNull { it.trim().toIntOrNull() }
    val tgtParts = target.split(".").mapNotNull { it.trim().toIntOrNull() }
    val maxLen = maxOf(curParts.size, tgtParts.size)
    for (i in 0 until maxLen) {
      val a = curParts.getOrElse(i) { 0 }
      val b = tgtParts.getOrElse(i) { 0 }
      if (a != b) return a.compareTo(b)
    }
    return 0
  }

  private fun summarizeReleaseNotes(body: String): String {
    if (body.isBlank()) return "A newer version of LAN FileBox is ready to download."
    val lines =
      body.lineSequence()
        .map { it.trim() }
        .filter {
          it.isNotBlank() &&
            !it.startsWith("#") &&
            !it.lowercase(Locale.US).startsWith("sha-1") &&
            !it.lowercase(Locale.US).startsWith("versioncode")
        }
        .take(3)
        .joinToString(" ")
    val normalized = lines.ifBlank { body.replace(Regex("""\s+"""), " ").trim() }
    return if (normalized.length > 180) normalized.take(177) + "…" else normalized
  }

  private fun fetchReleasesJson(): String {
    val conn = (URL(RELEASES_API_URL).openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = CONNECT_TIMEOUT_MS
      readTimeout = READ_TIMEOUT_MS
      setRequestProperty("Accept", "application/vnd.github+json")
      setRequestProperty("User-Agent", "LANFileBox-Android/${BuildConfig.VERSION_NAME}")
    }
    try {
      val code = conn.responseCode
      if (code !in 200..299) {
        throw IllegalStateException("GitHub Releases returned HTTP $code")
      }
      val bytes = conn.inputStream.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (true) {
          val n = input.read(buf)
          if (n <= 0) break
          total += n
          if (total > MAX_RESPONSE_BYTES) break
          out.write(buf, 0, n)
        }
        out.toByteArray()
      }
      return String(bytes, Charsets.UTF_8)
    } finally {
      conn.disconnect()
    }
  }

  private fun hasInternetConnection(context: Context): Boolean {
    return runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
      val net = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(net) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
  }

  private fun saveCachedUpdate(context: Context, update: AvailableAppUpdate) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
      .putString(KEY_CACHED_TAG, update.tagName)
      .putString(KEY_CACHED_VER_NAME, update.versionName)
      .putInt(KEY_CACHED_VER_CODE, update.versionCode ?: -1)
      .putString(KEY_CACHED_DL_URL, update.downloadUrl)
      .putString(KEY_CACHED_PAGE_URL, update.releasePageUrl)
      .putString(KEY_CACHED_NOTES, update.releaseNotes)
      .putString(KEY_CACHED_PUBLISHED, update.publishedAt)
      .putLong(KEY_CACHED_SIZE, update.apkSizeBytes ?: -1L)
      .putString(KEY_CACHED_SHA1, update.signingSha1)
      .putBoolean(KEY_CACHED_IS_APK, update.isDirectApk)
      .apply()
  }

  private fun clearCachedUpdate(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
      .remove(KEY_CACHED_TAG)
      .remove(KEY_CACHED_VER_NAME)
      .remove(KEY_CACHED_VER_CODE)
      .remove(KEY_CACHED_DL_URL)
      .remove(KEY_CACHED_PAGE_URL)
      .remove(KEY_CACHED_NOTES)
      .remove(KEY_CACHED_PUBLISHED)
      .remove(KEY_CACHED_SIZE)
      .remove(KEY_CACHED_SHA1)
      .remove(KEY_CACHED_IS_APK)
      .apply()
  }
}
