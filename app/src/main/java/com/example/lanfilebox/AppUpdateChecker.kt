package com.example.lanfilebox

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.lanfilebox.whatsapp.WhatsAppArchiveVerifier
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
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
  val apkSha256: String? = null,
  val zipSha256: String? = null,
  val isZipBundle: Boolean = false,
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

sealed interface AppUpdateDownloadState {
  data object Idle : AppUpdateDownloadState
  data class Downloading(
    val tagName: String,
    val bytesRead: Long,
    val totalBytes: Long,
    val phaseLabel: String,
  ) : AppUpdateDownloadState
  data class Verifying(val tagName: String, val phaseLabel: String) : AppUpdateDownloadState
  data class ReadyToInstall(
    val tagName: String,
    val apkPath: String,
    val apkSha256: String,
    val versionName: String,
    val versionCode: Int?,
    val compatibility: UpgradeCompatibilityResult?,
  ) : AppUpdateDownloadState
  data class NeedsInstallPermission(
    val tagName: String,
    val apkPath: String,
    val apkSha256: String,
    val versionName: String,
    val versionCode: Int?,
    val compatibility: UpgradeCompatibilityResult?,
  ) : AppUpdateDownloadState
  data class Error(val tagName: String, val message: String) : AppUpdateDownloadState
}

private data class SelectedReleaseAsset(
  val url: String,
  val sizeBytes: Long?,
  val isZipBundle: Boolean,
)

/**
 * Checks GitHub Releases for newer LAN FileBox Android APK / compressed APK-ZIP releases
 * (ignoring `wa-runtime-*` WhatsApp engine tags), validates URLs against the repository allowlist,
 * verifies SHA-256 & package signing certificates, and triggers one-tap system APK installation.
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
  private const val KEY_CACHED_APK_SHA256 = "cached_apk_sha256"
  private const val KEY_CACHED_ZIP_SHA256 = "cached_zip_sha256"
  private const val KEY_CACHED_IS_APK = "cached_is_apk"
  private const val KEY_CACHED_IS_ZIP = "cached_is_zip"

  const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours
  private const val CONNECT_TIMEOUT_MS = 8_000
  private const val READ_TIMEOUT_MS = 20_000
  private const val MAX_RESPONSE_BYTES = 256 * 1024
  private const val MAX_DOWNLOAD_BYTES = 180L * 1024L * 1024L
  private const val MAX_REDIRECT_HOPS = 6

  val RELEASES_API_URL =
    "https://api.github.com/repos/${WhatsAppArchiveVerifier.REPO_SLUG}/releases?per_page=15"

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow<AppUpdateCheckState>(AppUpdateCheckState.Idle)
  val state: StateFlow<AppUpdateCheckState> = _state.asStateFlow()

  private val _downloadState = MutableStateFlow<AppUpdateDownloadState>(AppUpdateDownloadState.Idle)
  val downloadState: StateFlow<AppUpdateDownloadState> = _downloadState.asStateFlow()

  @Volatile private var cacheLoaded = false
  @Volatile private var activeDownloadJob: Job? = null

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
        val apkSha256 = sp.getString(KEY_CACHED_APK_SHA256, null)?.takeIf { it.isNotBlank() }
        val zipSha256 = sp.getString(KEY_CACHED_ZIP_SHA256, null)?.takeIf { it.isNotBlank() }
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
              apkSha256 = apkSha256,
              zipSha256 = zipSha256,
              isZipBundle = sp.getBoolean(KEY_CACHED_IS_ZIP, false),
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

  fun cancelDownload() {
    activeDownloadJob?.cancel()
    activeDownloadJob = null
    _downloadState.value = AppUpdateDownloadState.Idle
  }

  /**
   * Downloads the verified GitHub Release asset (direct `.apk` or `LAN-FileBox.zip`), safely
   * extracts if zipped, checks SHA-256 (against release metadata when present) plus package name
   * and signing compatibility, then prompts the Android system package installer.
   */
  fun startOneTapUpdate(context: Context, update: AvailableAppUpdate) {
    val appCtx = context.applicationContext ?: context
    if (!update.isDirectApk) {
      openDownload(appCtx, update)
      return
    }
    if (!isTrustedAppReleaseUrl(update.downloadUrl)) {
      _downloadState.value = AppUpdateDownloadState.Error(
        tagName = update.tagName,
        message = "Blocked untrusted release URL.",
      )
      return
    }

    // If we already verified and staged this exact tag, jump straight to install permission check.
    val currentDl = _downloadState.value
    if (
      currentDl is AppUpdateDownloadState.ReadyToInstall &&
        currentDl.tagName == update.tagName &&
        File(currentDl.apkPath).exists()
    ) {
      launchInstallerOrRequestPermission(appCtx, currentDl.tagName, File(currentDl.apkPath), currentDl.apkSha256, currentDl.versionName, currentDl.versionCode, currentDl.compatibility)
      return
    }
    if (
      currentDl is AppUpdateDownloadState.NeedsInstallPermission &&
        currentDl.tagName == update.tagName &&
        File(currentDl.apkPath).exists()
    ) {
      launchInstallerOrRequestPermission(appCtx, currentDl.tagName, File(currentDl.apkPath), currentDl.apkSha256, currentDl.versionName, currentDl.versionCode, currentDl.compatibility)
      return
    }

    if (!hasInternetConnection(appCtx)) {
      _downloadState.value = AppUpdateDownloadState.Error(
        tagName = update.tagName,
        message = "No internet connection to download update.",
      )
      return
    }

    activeDownloadJob?.cancel()
    activeDownloadJob = scope.launch {
      val updatesRoot = File(appCtx.cacheDir, "app-updates")
      val stagingDir = File(updatesRoot, "staging")
      runCatching {
        if (stagingDir.exists()) stagingDir.deleteRecursively()
        updatesRoot.mkdirs()
        stagingDir.mkdirs()

        val rawFile = File(stagingDir, if (update.isZipBundle) "release.zip" else "app-update.apk")
        _downloadState.value = AppUpdateDownloadState.Downloading(
          tagName = update.tagName,
          bytesRead = 0L,
          totalBytes = update.apkSizeBytes ?: -1L,
          phaseLabel = if (update.isZipBundle) "Downloading release ZIP…" else "Downloading APK…",
        )
        downloadTrustedFile(
          url = update.downloadUrl,
          destFile = rawFile,
          expectedSize = update.apkSizeBytes ?: -1L,
          isCancelled = { !isActive },
        ) { read, total ->
          _downloadState.value = AppUpdateDownloadState.Downloading(
            tagName = update.tagName,
            bytesRead = read,
            totalBytes = total,
            phaseLabel = if (update.isZipBundle) "Downloading release ZIP…" else "Downloading APK…",
          )
        }

        _downloadState.value = AppUpdateDownloadState.Verifying(
          tagName = update.tagName,
          phaseLabel = if (update.isZipBundle) "Verifying & extracting APK…" else "Verifying SHA-256 & signature…",
        )

        val expectedZipSha = update.zipSha256
        if (update.isZipBundle && !expectedZipSha.isNullOrBlank()) {
          if (!WhatsAppArchiveVerifier.verifyChecksum(rawFile, expectedZipSha)) {
            throw SecurityException("Release ZIP SHA-256 mismatch. Download may be corrupted.")
          }
        }

        val apkCandidate: File =
          if (update.isZipBundle) {
            val extractDir = File(stagingDir, "unzipped")
            val extractRes =
              WhatsAppArchiveVerifier.extractZipSafely(
                zipFile = rawFile,
                destDir = extractDir,
                maxTotalBytes = MAX_DOWNLOAD_BYTES,
                isCancelled = { !isActive },
              )
            if (extractRes.isFailure) {
              throw extractRes.exceptionOrNull() ?: IllegalStateException("ZIP extraction failed.")
            }
            val foundApk =
              extractDir.walkTopDown()
                .filter { it.isFile && it.name.lowercase(Locale.US).endsWith(".apk") }
                .sortedByDescending { it.length() }
                .firstOrNull()
                ?: throw IllegalStateException("No APK file was found inside the release ZIP.")
            foundApk
          } else {
            rawFile
          }

        val expectedApkSha = update.apkSha256
        if (!expectedApkSha.isNullOrBlank()) {
          if (!WhatsAppArchiveVerifier.verifyChecksum(apkCandidate, expectedApkSha)) {
            throw SecurityException("APK SHA-256 checksum mismatch. Aborted for your safety.")
          }
        }
        val actualApkSha = WhatsAppArchiveVerifier.sha256Hex(apkCandidate)

        val archiveMeta = readArchivePackageInfo(appCtx, apkCandidate)
          ?: throw IllegalStateException("Downloaded APK is unreadable or damaged.")
        if (archiveMeta.packageName != appCtx.packageName) {
          throw SecurityException("Package ID mismatch (${archiveMeta.packageName}). Refused install.")
        }

        val currentSha1 = AppUpgradeManager.status.value.signingSha1.ifBlank {
          AppUpgradeManager.readInstalledSigningSha1(appCtx)
        }
        val compat =
          AppUpgradeManager.evaluateUpgradeCompatibility(
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME,
            currentSha1 = currentSha1,
            targetVersionCode = archiveMeta.versionCode,
            targetVersionName = archiveMeta.versionName,
            targetSha1 = archiveMeta.signingSha1.ifBlank { update.signingSha1 },
          )

        if (compat.status == UpgradeCompatibilityStatus.DOWNGRADE_BLOCKED) {
          throw IllegalStateException(compat.detail)
        }

        // Move verified APK to clean cached location for FileProvider
        updatesRoot.listFiles()?.forEach { old ->
          if (old.isFile && old.name.endsWith(".apk")) old.delete()
        }
        val finalApk = File(updatesRoot, "lan-filebox-${update.versionName}.apk")
        apkCandidate.copyTo(finalApk, overwrite = true)
        stagingDir.deleteRecursively()

        launchInstallerOrRequestPermission(
          context = appCtx,
          tagName = update.tagName,
          apkFile = finalApk,
          apkSha256 = actualApkSha,
          versionName = archiveMeta.versionName.ifBlank { update.versionName },
          versionCode = archiveMeta.versionCode.takeIf { it > 0 } ?: update.versionCode,
          compatibility = compat,
        )
      }.onFailure { err ->
        stagingDir.deleteRecursively()
        if (err is CancellationException) {
          _downloadState.value = AppUpdateDownloadState.Idle
        } else {
          Log.w(TAG, "One-tap APK update failed: ${err.message}", err)
          _downloadState.value = AppUpdateDownloadState.Error(
            tagName = update.tagName,
            message = err.localizedMessage?.take(140) ?: "Failed to verify update package.",
          )
        }
      }
    }
  }

  fun launchInstallerOrRequestPermission(
    context: Context,
    tagName: String,
    apkFile: File,
    apkSha256: String,
    versionName: String,
    versionCode: Int?,
    compatibility: UpgradeCompatibilityResult?,
  ) {
    val appCtx = context.applicationContext ?: context
    if (!apkFile.exists()) {
      _downloadState.value = AppUpdateDownloadState.Error(tagName, "Staged APK file is missing. Tap Retry.")
      return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appCtx.packageManager.canRequestPackageInstalls()) {
      _downloadState.value = AppUpdateDownloadState.NeedsInstallPermission(
        tagName = tagName,
        apkPath = apkFile.absolutePath,
        apkSha256 = apkSha256,
        versionName = versionName,
        versionCode = versionCode,
        compatibility = compatibility,
      )
      return
    }
    _downloadState.value = AppUpdateDownloadState.ReadyToInstall(
      tagName = tagName,
      apkPath = apkFile.absolutePath,
      apkSha256 = apkSha256,
      versionName = versionName,
      versionCode = versionCode,
      compatibility = compatibility,
    )
    installDownloadedApk(appCtx, apkFile)
  }

  fun openInstallUnknownAppsSettings(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    return runCatching {
      val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  fun refreshInstallPermissionIfPending(context: Context) {
    val appCtx = context.applicationContext ?: context
    val cur = _downloadState.value
    if (cur is AppUpdateDownloadState.NeedsInstallPermission &&
      (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || appCtx.packageManager.canRequestPackageInstalls())
    ) {
      val file = File(cur.apkPath)
      if (file.exists()) {
        _downloadState.value = AppUpdateDownloadState.ReadyToInstall(
          tagName = cur.tagName,
          apkPath = cur.apkPath,
          apkSha256 = cur.apkSha256,
          versionName = cur.versionName,
          versionCode = cur.versionCode,
          compatibility = cur.compatibility,
        )
      }
    }
  }

  fun installDownloadedApk(context: Context, apkFile: File): Boolean {
    if (!apkFile.exists()) return false
    return runCatching {
      val contentUri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
      val intent =
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(contentUri, "application/vnd.android.package-archive")
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      context.startActivity(intent)
      true
    }.onFailure { e ->
      Log.w(TAG, "Unable to open APK installer: ${e.message}")
    }.getOrDefault(false)
  }

  private fun downloadTrustedFile(
    url: String,
    destFile: File,
    expectedSize: Long,
    isCancelled: () -> Boolean,
    onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
  ) {
    var currentUrl = url
    var conn: HttpURLConnection? = null
    try {
      for (hop in 0..MAX_REDIRECT_HOPS) {
        if (!isTrustedAppReleaseUrl(currentUrl)) {
          throw SecurityException("Blocked redirect to untrusted domain.")
        }
        val opened = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          instanceFollowRedirects = false
          requestMethod = "GET"
          connectTimeout = CONNECT_TIMEOUT_MS
          readTimeout = READ_TIMEOUT_MS
          setRequestProperty("User-Agent", "LANFileBox-Android/${BuildConfig.VERSION_NAME}")
        }
        val code = opened.responseCode
        if (code in 300..399) {
          val location = opened.getHeaderField("Location")?.trim().orEmpty()
          opened.disconnect()
          if (location.isEmpty()) {
            throw IllegalStateException("Redirect without target location (HTTP $code)")
          }
          currentUrl = URL(URL(currentUrl), location).toString()
          continue
        }
        conn = opened
        if (code !in 200..299) {
          throw IllegalStateException("Download returned HTTP $code")
        }
        break
      }
      val activeConn = conn ?: throw IllegalStateException("Too many HTTP redirects while downloading release.")
      val headerTotal = activeConn.contentLengthLong.takeIf { it > 0L } ?: expectedSize
      if (headerTotal > MAX_DOWNLOAD_BYTES) {
        throw SecurityException("Release asset exceeds safe size limit.")
      }
      var written = 0L
      var lastEmitMs = 0L
      val buf = ByteArray(16 * 1024)
      activeConn.inputStream.use { input ->
        FileOutputStream(destFile).use { out ->
          while (true) {
            if (isCancelled()) {
              throw CancellationException("Download cancelled")
            }
            val n = input.read(buf)
            if (n <= 0) break
            written += n
            if (written > MAX_DOWNLOAD_BYTES) {
              throw SecurityException("Release asset exceeds safe 180 MB cap.")
            }
            out.write(buf, 0, n)
            val now = System.currentTimeMillis()
            if (now - lastEmitMs >= 150L) {
              lastEmitMs = now
              onProgress(written, headerTotal)
            }
          }
        }
      }
      onProgress(written, headerTotal.takeIf { it > 0L } ?: written)
    } finally {
      conn?.disconnect()
    }
  }

  private data class ArchivePackageMeta(
    val packageName: String,
    val versionCode: Int,
    val versionName: String,
    val signingSha1: String,
  )

  private fun readArchivePackageInfo(context: Context, apkFile: File): ArchivePackageMeta? {
    return runCatching {
      val pm = context.packageManager
      val flags =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
        else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
      val info = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return null
      val vCode =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode.toInt()
        else @Suppress("DEPRECATION") info.versionCode
      val certBytes: ByteArray? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val sInfo = info.signingInfo
          val signers =
            if (sInfo == null) null
            else if (sInfo.hasMultipleSigners()) sInfo.apkContentsSigners
            else sInfo.signingCertificateHistory
          signers?.firstOrNull()?.toByteArray()
        } else {
          @Suppress("DEPRECATION")
          info.signatures?.firstOrNull()?.toByteArray()
        }
      val sha1 =
        if (certBytes != null && certBytes.isNotEmpty()) {
          MessageDigest.getInstance("SHA-1").digest(certBytes).joinToString(":") { b -> "%02X".format(b) }
        } else {
          ""
        }
      ArchivePackageMeta(
        packageName = info.packageName.orEmpty(),
        versionCode = vCode,
        versionName = info.versionName.orEmpty(),
        signingSha1 = sha1,
      )
    }.getOrNull()
  }

  fun isTrustedAppReleaseUrl(rawUrl: String?): Boolean {
    if (rawUrl.isNullOrBlank()) return false
    return WhatsAppArchiveVerifier.isTrustedReleaseUrl(rawUrl, allowLoopbackForTest = false)
  }

  /**
   * Parses the GitHub Releases JSON array, ignores drafts, prereleases, and `wa-runtime-*`
   * engine releases, and returns the newest LAN FileBox APK / compressed-APK-ZIP release if it
   * is newer than the currently installed app.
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
      if (tag.lowercase(Locale.US).startsWith("wa-runtime-")) continue

      val body = obj.optString("body", "").trim()
      val versionName = extractVersionName(tag).ifEmpty { extractBodyVersionName(body) }
      val versionCode = extractVersionCode(tag, body)
      if (versionName.isEmpty() && versionCode == null) continue
      val resolvedVersionName = versionName.ifEmpty { "build-$versionCode" }
      val remoteSha1 = extractSha1(body)
      val apkSha256 = extractApkSha256(body)
      val zipSha256 = extractZipSha256(body)
      val htmlUrl = obj.optString("html_url", "").trim()
      val selectedAsset = selectBestApkAsset(obj.optJSONArray("assets"))

      val chosenUrl = selectedAsset?.url ?: htmlUrl
      if (!isTrustedAppReleaseUrl(chosenUrl)) continue

      if (!isRemoteNewer(currentVersionCode, currentVersionName, versionCode, resolvedVersionName)) {
        return null
      }

      val compat =
        if (versionCode != null) {
          AppUpgradeManager.evaluateUpgradeCompatibility(
            currentVersionCode = currentVersionCode,
            currentVersionName = currentVersionName,
            currentSha1 = currentSha1,
            targetVersionCode = versionCode,
            targetVersionName = resolvedVersionName,
            targetSha1 = remoteSha1,
          )
        } else {
          null
        }

      return AvailableAppUpdate(
        tagName = tag,
        versionName = resolvedVersionName,
        versionCode = versionCode,
        downloadUrl = chosenUrl,
        releasePageUrl = if (isTrustedAppReleaseUrl(htmlUrl)) htmlUrl else chosenUrl,
        releaseNotes = summarizeReleaseNotes(body),
        publishedAt = obj.optString("published_at", "").take(10),
        apkSizeBytes = selectedAsset?.sizeBytes,
        signingSha1 = remoteSha1,
        isDirectApk = selectedAsset != null,
        compatibility = compat,
        apkSha256 = apkSha256,
        zipSha256 = zipSha256,
        isZipBundle = selectedAsset?.isZipBundle == true,
      )
    }
    return null
  }

  private fun selectBestApkAsset(assets: JSONArray?): SelectedReleaseAsset? {
    if (assets == null) return null
    var fallbackApk: SelectedReleaseAsset? = null
    var preferredZip: SelectedReleaseAsset? = null
    var fallbackZip: SelectedReleaseAsset? = null
    for (i in 0 until assets.length()) {
      val asset = assets.optJSONObject(i) ?: continue
      val name = asset.optString("name", "").lowercase(Locale.US)
      val url = asset.optString("browser_download_url", "").trim()
      if (!isTrustedAppReleaseUrl(url)) continue
      val size = asset.optLong("size", -1L).takeIf { it > 0L }
      when {
        name.endsWith(".apk") -> {
          if (name.contains("release")) {
            return SelectedReleaseAsset(url, size, isZipBundle = false)
          }
          if (fallbackApk == null) {
            fallbackApk = SelectedReleaseAsset(url, size, isZipBundle = false)
          }
        }
        name.endsWith(".zip") && !name.startsWith("wa-") -> {
          if (name.contains("lan-filebox") || name.contains("apk")) {
            preferredZip = preferredZip ?: SelectedReleaseAsset(url, size, isZipBundle = true)
          } else if (fallbackZip == null) {
            fallbackZip = SelectedReleaseAsset(url, size, isZipBundle = true)
          }
        }
      }
    }
    return fallbackApk ?: preferredZip ?: fallbackZip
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

  fun extractBodyVersionName(body: String): String {
    val match =
      Regex("""(?i)app\s*version\s*\*{0,2}\s*[:=#]\s*\*{0,2}\s*v?(\d+(?:\.\d+)+)""").find(body)
    return match?.groupValues?.get(1)?.trim().orEmpty()
  }

  fun extractVersionCode(tag: String, body: String): Int? {
    val tagMatch = Regex("""(?i)(?:code[-_ ]?|build[-_ ]?|\+)(\d{1,7})""").find(tag)
    if (tagMatch != null) return tagMatch.groupValues[1].toIntOrNull()
    val bodyMatch =
      Regex("""(?i)version\s*code\s*\*{0,2}\s*[:=#]?\s*\*{0,2}\s*(\d{1,7})""").find(body)
    return bodyMatch?.groupValues?.get(1)?.toIntOrNull()
  }

  fun extractSha1(body: String): String? {
    val labeled =
      Regex("""(?i)sha[-_ ]?1\s*\*{0,2}\s*[:=]\s*\*{0,2}\s*([0-9a-fA-F: ]{40,65})""").find(body)
        ?: return null
    val norm = AppUpgradeManager.normalizeSha1(labeled.groupValues[1])
    return norm.takeIf { it.isNotEmpty() }
  }

  fun extractApkSha256(body: String): String? {
    val innerApk =
      Regex("""(?i)sha[-_ ]?256\s+of\s+apk(?:\s+inside\s+zip)?\s*\*{0,2}\s*[:=]\s*\*{0,2}\s*`?([0-9a-fA-F]{64})`?""").find(body)
    if (innerApk != null) return innerApk.groupValues[1].lowercase(Locale.US)
    val apkSha =
      Regex("""(?i)apk\s*sha[-_ ]?256\s*\*{0,2}\s*[:=]\s*\*{0,2}\s*`?([0-9a-fA-F]{64})`?""").find(body)
    if (apkSha != null) return apkSha.groupValues[1].lowercase(Locale.US)
    return null
  }

  fun extractZipSha256(body: String): String? {
    val match =
      Regex("""(?i)zip\s*sha[-_ ]?256\s*\*{0,2}\s*[:=]\s*\*{0,2}\s*`?([0-9a-fA-F]{64})`?""").find(body)
    return match?.groupValues?.get(1)?.lowercase(Locale.US)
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
        .filter { line ->
          val low = line.lowercase(Locale.US)
          line.isNotBlank() &&
            !line.startsWith("#") &&
            !low.contains("sha-1") &&
            !low.contains("sha-256") &&
            !low.contains("source commit") &&
            !low.contains("version code") &&
            !low.contains("zip size") &&
            !low.startsWith("- **version")
        }
        .take(3)
        .joinToString(" ")
        .replace("**", "")
    val normalized = lines.ifBlank { "Verified GitHub Release ready for one-tap update." }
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
      .putString(KEY_CACHED_APK_SHA256, update.apkSha256)
      .putString(KEY_CACHED_ZIP_SHA256, update.zipSha256)
      .putBoolean(KEY_CACHED_IS_APK, update.isDirectApk)
      .putBoolean(KEY_CACHED_IS_ZIP, update.isZipBundle)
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
      .remove(KEY_CACHED_APK_SHA256)
      .remove(KEY_CACHED_ZIP_SHA256)
      .remove(KEY_CACHED_IS_APK)
      .remove(KEY_CACHED_IS_ZIP)
      .apply()
  }
}
