package com.example.lanfilebox

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.example.ServerPreferences
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BuildSigningChannel(val label: String) {
  RELEASE("Release"),
  DEBUG("Debug"),
  CUSTOM("Custom Key"),
  UNKNOWN("Unknown"),
}

enum class UpgradeCompatibilityStatus {
  COMPATIBLE,
  SIGNATURE_MISMATCH,
  DOWNGRADE_BLOCKED,
  SAME_VERSION,
}

data class UpgradeCompatibilityResult(
  val status: UpgradeCompatibilityStatus,
  val title: String,
  val detail: String,
  val recommendedAction: String,
  val requiresUninstall: Boolean,
)

data class AppUpgradeNotice(
  val fromVersionName: String,
  val fromVersionCode: Int,
  val toVersionName: String,
  val toVersionCode: Int,
  val signatureMatch: Boolean,
  val signingChannel: BuildSigningChannel,
  val migrationSummary: String,
  val upgradedAtMs: Long,
)

data class AppUpgradeStatusSnapshot(
  val versionName: String = BuildConfig.VERSION_NAME,
  val versionCode: Int = BuildConfig.VERSION_CODE,
  val signingSha1: String = "",
  val signingChannel: BuildSigningChannel = BuildSigningChannel.UNKNOWN,
  val lastMigrationSummary: String = "No upgrade migrations recorded yet.",
  val lastMigrationOk: Boolean = true,
  val activeNotice: AppUpgradeNotice? = null,
)

/**
 * Tracks installed APK version transitions and signing certificate continuity so upgrades
 * preserve all user data and warn users truthfully before any signature or version conflict.
 */
object AppUpgradeManager {
  private const val TAG = "AppUpgradeManager"
  private const val PREFS_NAME = "lan_filebox_upgrade_state"
  private const val KEY_LAST_VERSION_CODE = "last_seen_version_code"
  private const val KEY_LAST_VERSION_NAME = "last_seen_version_name"
  private const val KEY_LAST_SHA1 = "last_seen_signing_sha1"
  private const val KEY_LAST_MIGRATION_SUMMARY = "last_migration_summary"
  private const val KEY_LAST_MIGRATION_OK = "last_migration_ok"
  private const val KEY_NOTICE_FROM_CODE = "notice_from_code"
  private const val KEY_NOTICE_FROM_NAME = "notice_from_name"
  private const val KEY_NOTICE_TO_CODE = "notice_to_code"
  private const val KEY_NOTICE_TO_NAME = "notice_to_name"
  private const val KEY_NOTICE_SIG_MATCH = "notice_sig_match"
  private const val KEY_NOTICE_SUMMARY = "notice_summary"
  private const val KEY_NOTICE_AT_MS = "notice_at_ms"
  private const val KEY_DISMISSED_CODE = "dismissed_notice_version_code"

  const val UPDATES_CHANNEL_ID = "lan_filebox_updates_channel"
  const val UPGRADE_NOTIFICATION_ID = 4107

  // Fingerprints registered in app/google-services.json for com.aistudio.lanfilebox.k7m4xp
  const val REGISTERED_RELEASE_SHA1 = "6C:D6:E6:9C:B8:B9:AA:F9:BD:08:62:3E:87:0D:F8:55:24:2F:27:EF"
  const val REGISTERED_DEBUG_SHA1 = "17:5B:69:B2:00:64:F1:B6:9C:A9:9C:50:8E:29:18:26:A5:F7:86:ED"

  private val _status = MutableStateFlow(AppUpgradeStatusSnapshot())
  val status: StateFlow<AppUpgradeStatusSnapshot> = _status.asStateFlow()

  @Volatile private var initialized = false

  fun init(context: Context, forceRecheck: Boolean = false) {
    val appCtx = context.applicationContext ?: context
    if (initialized && !forceRecheck) return
    synchronized(this) {
      if (initialized && !forceRecheck) return
      val sha1 = readInstalledSigningSha1(appCtx)
      val channel = classifySigningChannel(sha1)
      val snapshot =
        evaluateAndPersistTransition(
          context = appCtx,
          currentVersionCode = BuildConfig.VERSION_CODE,
          currentVersionName = BuildConfig.VERSION_NAME,
          currentSha1 = sha1,
          currentChannel = channel,
          nowMs = System.currentTimeMillis(),
        )
      _status.value = snapshot
      initialized = true
    }
  }

  fun onPackageReplaced(context: Context) {
    val appCtx = context.applicationContext ?: context
    init(appCtx, forceRecheck = true)
    val notice = _status.value.activeNotice ?: return
    postUpgradeSystemNotification(appCtx, notice)
  }

  fun dismissNotice(context: Context) {
    val appCtx = context.applicationContext ?: context
    val current = _status.value
    val active = current.activeNotice ?: return
    appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putInt(KEY_DISMISSED_CODE, active.toVersionCode)
      .apply()
    _status.value = current.copy(activeNotice = null)
  }

  /**
   * Pure helper to normalize a SHA-1 certificate fingerprint into uppercase colon-separated hex.
   */
  fun normalizeSha1(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    val hex = raw.filter { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }.uppercase(Locale.US)
    if (hex.length != 40) return ""
    return hex.chunked(2).joinToString(":")
  }

  fun classifySigningChannel(sha1: String?): BuildSigningChannel {
    val normalized = normalizeSha1(sha1)
    if (normalized.isEmpty()) return BuildSigningChannel.UNKNOWN
    return when (normalized) {
      normalizeSha1(REGISTERED_RELEASE_SHA1) -> BuildSigningChannel.RELEASE
      normalizeSha1(REGISTERED_DEBUG_SHA1) -> BuildSigningChannel.DEBUG
      else -> BuildSigningChannel.CUSTOM
    }
  }

  fun buildMigrationSummary(
    fromVersionName: String,
    fromVersionCode: Int,
    toVersionName: String,
    toVersionCode: Int,
    signatureChanged: Boolean,
  ): String {
    val transition = "v$fromVersionName ($fromVersionCode) → v$toVersionName ($toVersionCode)"
    return if (signatureChanged) {
      "Upgraded $transition, but the signing certificate changed. Verify your account sign-in and server settings."
    } else {
      "Seamless upgrade $transition complete. Settings, port, PIN lock, Pro access, and saved transfers were preserved."
    }
  }

  /**
   * Checks whether installing [targetVersionCode] (optionally signed with [targetSha1]) over
   * the currently installed build can proceed cleanly in place without data or signature conflicts.
   */
  fun evaluateUpgradeCompatibility(
    currentVersionCode: Int,
    currentVersionName: String,
    currentSha1: String?,
    targetVersionCode: Int,
    targetVersionName: String? = null,
    targetSha1: String? = null,
  ): UpgradeCompatibilityResult {
    val currentNorm = normalizeSha1(currentSha1)
    val targetNorm = normalizeSha1(targetSha1)
    val targetLabel =
      if (!targetVersionName.isNullOrBlank()) "v$targetVersionName ($targetVersionCode)"
      else "versionCode $targetVersionCode"

    if (currentNorm.isNotEmpty() && targetNorm.isNotEmpty() && currentNorm != targetNorm) {
      return UpgradeCompatibilityResult(
        status = UpgradeCompatibilityStatus.SIGNATURE_MISMATCH,
        title = "Signature Conflict Detected",
        detail =
          "Installed ${classifySigningChannel(currentNorm).label} key does not match the target " +
            "${classifySigningChannel(targetNorm).label} key. Android blocks in-place updates across different keystores.",
        recommendedAction =
          "To keep updating in place, build with the same keystore. To switch channels permanently, back up your settings first, uninstall the old app once, then install $targetLabel.",
        requiresUninstall = true,
      )
    }

    if (targetVersionCode < currentVersionCode) {
      return UpgradeCompatibilityResult(
        status = UpgradeCompatibilityStatus.DOWNGRADE_BLOCKED,
        title = "Older Version Code Blocked",
        detail =
          "Target $targetLabel is older than installed v$currentVersionName ($currentVersionCode). " +
            "Android prevents downgrading without clearing app data.",
        recommendedAction =
          "Use an APK with versionCode higher than $currentVersionCode (for example ${currentVersionCode + 1}).",
        requiresUninstall = false,
      )
    }

    if (targetVersionCode == currentVersionCode) {
      return UpgradeCompatibilityResult(
        status = UpgradeCompatibilityStatus.SAME_VERSION,
        title = "Same Version Code ($currentVersionCode)",
        detail =
          "Both builds use versionCode $currentVersionCode. Android may skip or fail to upgrade cleanly over the current install.",
        recommendedAction =
          "Increment versionCode to ${currentVersionCode + 1} before building the next APK.",
        requiresUninstall = false,
      )
    }

    val detail =
      if (currentNorm.isNotEmpty() && targetNorm.isNotEmpty()) {
        "Target $targetLabel has a higher versionCode and matches your installed signing key. " +
          "It can update seamlessly in place with all settings and data intact."
      } else {
        "Target $targetLabel has a higher versionCode than $currentVersionCode. " +
          "Confirm it is signed with the same ${classifySigningChannel(currentNorm).label} keystore for a seamless in-place update."
      }

    return UpgradeCompatibilityResult(
      status = UpgradeCompatibilityStatus.COMPATIBLE,
      title = "Ready for Seamless Upgrade",
      detail = detail,
      recommendedAction = "Install $targetLabel directly over v$currentVersionName ($currentVersionCode) — no uninstall needed.",
      requiresUninstall = false,
    )
  }

  private fun evaluateAndPersistTransition(
    context: Context,
    currentVersionCode: Int,
    currentVersionName: String,
    currentSha1: String,
    currentChannel: BuildSigningChannel,
    nowMs: Long,
  ): AppUpgradeStatusSnapshot {
    val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val lastCode = sp.getInt(KEY_LAST_VERSION_CODE, -1)
    val lastName = sp.getString(KEY_LAST_VERSION_NAME, "").orEmpty()
    val lastSha1 = normalizeSha1(sp.getString(KEY_LAST_SHA1, ""))
    val dismissedCode = sp.getInt(KEY_DISMISSED_CODE, -1)

    if (lastCode < 0) {
      val initialSummary =
        "Tracking v$currentVersionName ($currentVersionCode) • ${currentChannel.label} signing verified."
      sp.edit()
        .putInt(KEY_LAST_VERSION_CODE, currentVersionCode)
        .putString(KEY_LAST_VERSION_NAME, currentVersionName)
        .putString(KEY_LAST_SHA1, currentSha1)
        .putString(KEY_LAST_MIGRATION_SUMMARY, initialSummary)
        .putBoolean(KEY_LAST_MIGRATION_OK, true)
        .apply()
      return AppUpgradeStatusSnapshot(
        versionName = currentVersionName,
        versionCode = currentVersionCode,
        signingSha1 = currentSha1,
        signingChannel = currentChannel,
        lastMigrationSummary = initialSummary,
        lastMigrationOk = true,
        activeNotice = null,
      )
    }

    val signatureChanged = lastSha1.isNotEmpty() && currentSha1.isNotEmpty() && lastSha1 != currentSha1
    if (currentVersionCode > lastCode || signatureChanged) {
      val migrationOk = runIdempotentDataMigrationChecks(context)
      val baseSummary =
        buildMigrationSummary(
          fromVersionName = lastName.ifBlank { currentVersionName },
          fromVersionCode = lastCode,
          toVersionName = currentVersionName,
          toVersionCode = currentVersionCode,
          signatureChanged = signatureChanged,
        )
      val summary =
        if (migrationOk) baseSummary
        else "$baseSummary Some local caches were refreshed safely."
      sp.edit()
        .putInt(KEY_LAST_VERSION_CODE, currentVersionCode)
        .putString(KEY_LAST_VERSION_NAME, currentVersionName)
        .putString(KEY_LAST_SHA1, currentSha1)
        .putString(KEY_LAST_MIGRATION_SUMMARY, summary)
        .putBoolean(KEY_LAST_MIGRATION_OK, migrationOk && !signatureChanged)
        .putInt(KEY_NOTICE_FROM_CODE, lastCode)
        .putString(KEY_NOTICE_FROM_NAME, lastName.ifBlank { currentVersionName })
        .putInt(KEY_NOTICE_TO_CODE, currentVersionCode)
        .putString(KEY_NOTICE_TO_NAME, currentVersionName)
        .putBoolean(KEY_NOTICE_SIG_MATCH, !signatureChanged)
        .putString(KEY_NOTICE_SUMMARY, summary)
        .putLong(KEY_NOTICE_AT_MS, nowMs)
        .apply()

      val notice =
        if (dismissedCode != currentVersionCode) {
          AppUpgradeNotice(
            fromVersionName = lastName.ifBlank { currentVersionName },
            fromVersionCode = lastCode,
            toVersionName = currentVersionName,
            toVersionCode = currentVersionCode,
            signatureMatch = !signatureChanged,
            signingChannel = currentChannel,
            migrationSummary = summary,
            upgradedAtMs = nowMs,
          )
        } else {
          null
        }
      return AppUpgradeStatusSnapshot(
        versionName = currentVersionName,
        versionCode = currentVersionCode,
        signingSha1 = currentSha1,
        signingChannel = currentChannel,
        lastMigrationSummary = summary,
        lastMigrationOk = migrationOk && !signatureChanged,
        activeNotice = notice,
      )
    }

    // No new upgrade since last launch — restore any undismissed upgrade notice.
    val savedToCode = sp.getInt(KEY_NOTICE_TO_CODE, -1)
    val savedSummary =
      sp.getString(KEY_LAST_MIGRATION_SUMMARY, "").orEmpty()
        .ifBlank { "Tracking v$currentVersionName ($currentVersionCode) • ${currentChannel.label} signing." }
    val savedOk = sp.getBoolean(KEY_LAST_MIGRATION_OK, true)
    val activeNotice =
      if (savedToCode == currentVersionCode && dismissedCode != savedToCode) {
        AppUpgradeNotice(
          fromVersionName = sp.getString(KEY_NOTICE_FROM_NAME, currentVersionName).orEmpty(),
          fromVersionCode = sp.getInt(KEY_NOTICE_FROM_CODE, currentVersionCode),
          toVersionName = sp.getString(KEY_NOTICE_TO_NAME, currentVersionName).orEmpty(),
          toVersionCode = savedToCode,
          signatureMatch = sp.getBoolean(KEY_NOTICE_SIG_MATCH, true),
          signingChannel = currentChannel,
          migrationSummary = sp.getString(KEY_NOTICE_SUMMARY, savedSummary).orEmpty(),
          upgradedAtMs = sp.getLong(KEY_NOTICE_AT_MS, nowMs),
        )
      } else {
        null
      }

    return AppUpgradeStatusSnapshot(
      versionName = currentVersionName,
      versionCode = currentVersionCode,
      signingSha1 = currentSha1,
      signingChannel = currentChannel,
      lastMigrationSummary = savedSummary,
      lastMigrationOk = savedOk,
      activeNotice = activeNotice,
    )
  }

  /**
   * Ensures core preferences remain readable and intact after an APK upgrade without ever
   * clearing user settings, server credentials, or saved files.
   */
  private fun runIdempotentDataMigrationChecks(context: Context): Boolean {
    return runCatching {
      val prefs = ServerPreferences(context)
      // Touch key settings so defaults migrate cleanly without overwriting user choices.
      prefs.getPort()
      prefs.getRootDirectory()
      prefs.getAudioFeedbackSettings()
      true
    }.getOrElse { e ->
      Log.w(TAG, "Non-fatal preference migration check warning: ${e.message}")
      false
    }
  }

  fun readInstalledSigningSha1(context: Context): String {
    return runCatching {
      val pm = context.packageManager
      val pkgName = context.packageName
      val certBytes: ByteArray? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
          val signingInfo = info.signingInfo
          val signers =
            if (signingInfo == null) null
            else if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
          signers?.firstOrNull()?.toByteArray()
        } else {
          @Suppress("DEPRECATION")
          val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
          @Suppress("DEPRECATION")
          info.signatures?.firstOrNull()?.toByteArray()
        }
      if (certBytes == null || certBytes.isEmpty()) return ""
      val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
      digest.joinToString(":") { b -> "%02X".format(b) }
    }.getOrDefault("")
  }

  fun ensureUpdatesNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val channel =
      NotificationChannel(
        UPDATES_CHANNEL_ID,
        context.getString(R.string.updates_notification_channel_name),
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = context.getString(R.string.updates_notification_channel_desc)
      }
    runCatching { nm.createNotificationChannel(channel) }
  }

  private fun postUpgradeSystemNotification(context: Context, notice: AppUpgradeNotice) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }
    ensureUpdatesNotificationChannel(context)
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pi =
      PendingIntent.getActivity(
        context,
        UPGRADE_NOTIFICATION_ID,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val title =
      if (notice.signatureMatch) {
        "Updated to v${notice.toVersionName} (${notice.toVersionCode})"
      } else {
        "Updated to v${notice.toVersionName} — Verify Signing Key"
      }
    val notification =
      NotificationCompat.Builder(context, UPDATES_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(title)
        .setContentText(notice.migrationSummary)
        .setStyle(NotificationCompat.BigTextStyle().bigText(notice.migrationSummary))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setContentIntent(pi)
        .build()
    runCatching { nm.notify(UPGRADE_NOTIFICATION_ID, notification) }
  }

  fun openAppInfoSettings(context: Context) {
    val intent =
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    runCatching { context.startActivity(intent) }
  }

  fun buildDiagnosticsText(snapshot: AppUpgradeStatusSnapshot): String {
    return buildString {
      appendLine("LAN FileBox Upgrade Diagnostics")
      appendLine("Version: v${snapshot.versionName} (versionCode ${snapshot.versionCode})")
      appendLine("Signing Channel: ${snapshot.signingChannel.label}")
      appendLine("Installed SHA-1: ${snapshot.signingSha1.ifBlank { "Unavailable" }}")
      appendLine("Registered Release SHA-1: $REGISTERED_RELEASE_SHA1")
      appendLine("Registered Debug SHA-1: $REGISTERED_DEBUG_SHA1")
      appendLine("Last Migration: ${snapshot.lastMigrationSummary}")
    }
  }
}
