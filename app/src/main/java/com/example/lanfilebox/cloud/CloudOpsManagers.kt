package com.example.lanfilebox.cloud

import android.content.Context
import android.util.Log
import com.example.lanfilebox.TelemetryAndReportManager
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live Admin global broadcast notice listener & local dismiss cache.
 * Reads `/app_config/broadcast` (publicly readable under Firestore rules; Admin-only writable).
 */
object BroadcastNoticeManager {
  private const val TAG = "BroadcastNoticeMgr"
  private const val PREFS_NAME = "lan_filebox_broadcast_cache"
  private const val KEY_ACTIVE = "active"
  private const val KEY_TITLE = "title"
  private const val KEY_MESSAGE = "message"
  private const val KEY_SEVERITY = "severity"
  private const val KEY_ACTION_LABEL = "action_label"
  private const val KEY_UPDATED_SEC = "updated_sec"
  private const val KEY_DISMISSED_KEY = "dismissed_version_key"

  private val _notice = MutableStateFlow<BroadcastNoticeDoc?>(null)
  val notice: StateFlow<BroadcastNoticeDoc?> = _notice.asStateFlow()

  private val _dismissedVersionKey = MutableStateFlow<String?>(null)
  val dismissedVersionKey: StateFlow<String?> = _dismissedVersionKey.asStateFlow()

  @Volatile private var listener: ListenerRegistration? = null
  @Volatile private var initialized = false

  fun init(context: Context) {
    val appCtx = context.applicationContext
    loadCache(appCtx)
    if (initialized && listener != null) return
    initialized = true
    runCatching {
      val db = CloudRepository.resolveNamedFirestore(appCtx)
      listener?.remove()
      listener = db.collection("app_config")
        .document("broadcast")
        .addSnapshotListener { snap, err ->
          if (err != null) {
            Log.w(TAG, "Broadcast notice listener error: ${err.message}")
            return@addSnapshotListener
          }
          if (snap == null || !snap.exists()) {
            _notice.value = null
            saveCache(appCtx, null)
            return@addSnapshotListener
          }
          val doc = snap.toObject(
            BroadcastNoticeDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
          val activeDoc = doc?.takeIf { it.active && (it.title.isNotBlank() || it.message.isNotBlank()) }
          _notice.value = activeDoc
          saveCache(appCtx, activeDoc)
        }
    }.onFailure {
      initialized = false
      Log.w(TAG, "Failed to attach broadcast notice listener", it)
    }
  }

  fun dismissCurrent(context: Context) {
    val key = _notice.value?.versionKey() ?: return
    _dismissedVersionKey.value = key
    context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_DISMISSED_KEY, key)
      .apply()
  }

  fun updateImmediate(context: Context, doc: BroadcastNoticeDoc?) {
    val activeDoc = doc?.takeIf { it.active && (it.title.isNotBlank() || it.message.isNotBlank()) }
    _notice.value = activeDoc
    saveCache(context.applicationContext, activeDoc)
  }

  private fun loadCache(context: Context) {
    val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    _dismissedVersionKey.value = sp.getString(KEY_DISMISSED_KEY, null)
    if (!sp.getBoolean(KEY_ACTIVE, false)) {
      _notice.value = null
      return
    }
    val title = sp.getString(KEY_TITLE, "").orEmpty()
    val message = sp.getString(KEY_MESSAGE, "").orEmpty()
    if (title.isBlank() && message.isBlank()) {
      _notice.value = null
      return
    }
    val sec = sp.getLong(KEY_UPDATED_SEC, 0L)
    _notice.value = BroadcastNoticeDoc(
      id = "broadcast",
      title = title,
      message = message,
      severity = sp.getString(KEY_SEVERITY, "info").orEmpty().ifBlank { "info" },
      active = true,
      actionLabel = sp.getString(KEY_ACTION_LABEL, null),
      updatedAt = if (sec > 0L) Timestamp(sec, 0) else null,
    )
  }

  private fun saveCache(context: Context, doc: BroadcastNoticeDoc?) {
    val ed = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
    if (doc == null || !doc.active) {
      ed.putBoolean(KEY_ACTIVE, false)
        .remove(KEY_TITLE)
        .remove(KEY_MESSAGE)
        .remove(KEY_SEVERITY)
        .remove(KEY_ACTION_LABEL)
        .remove(KEY_UPDATED_SEC)
    } else {
      ed.putBoolean(KEY_ACTIVE, true)
        .putString(KEY_TITLE, doc.title)
        .putString(KEY_MESSAGE, doc.message)
        .putString(KEY_SEVERITY, doc.severity)
        .putString(KEY_ACTION_LABEL, doc.actionLabel)
        .putLong(KEY_UPDATED_SEC, doc.updatedAt?.seconds ?: 0L)
    }
    ed.apply()
  }
}

/**
 * Monitors `/device_bans/{installId}` for Admin abuse blocks and caches status locally.
 */
object DeviceBanManager {
  private const val TAG = "DeviceBanManager"
  private const val PREFS_NAME = "lan_filebox_ban_cache"
  private const val KEY_INSTALL_ID = "install_id"
  private const val KEY_BANNED = "banned"
  private const val KEY_REASON = "reason"

  private val _banState = MutableStateFlow<DeviceBanDoc?>(null)
  val banState: StateFlow<DeviceBanDoc?> = _banState.asStateFlow()

  @Volatile private var listener: ListenerRegistration? = null
  @Volatile private var listenedInstallId: String? = null
  @Volatile private var onBanDetectedCallback: ((DeviceBanDoc) -> Unit)? = null

  fun setOnBanDetectedListener(callback: ((DeviceBanDoc) -> Unit)?) {
    onBanDetectedCallback = callback
  }

  fun init(context: Context) {
    val appCtx = context.applicationContext
    val installId = PublicMetricPayloadBuilder.sanitizeId(
      TelemetryAndReportManager.getSnapshot(appCtx).installId,
      "install-unknown",
    )
    loadCache(appCtx, installId)
    if (listenedInstallId == installId && listener != null) return
    listenedInstallId = installId
    runCatching {
      val db = CloudRepository.resolveNamedFirestore(appCtx)
      listener?.remove()
      listener = db.collection("device_bans")
        .document(installId)
        .addSnapshotListener { snap, err ->
          if (err != null) {
            Log.w(TAG, "Device ban listener error: ${err.message}")
            return@addSnapshotListener
          }
          if (snap == null || !snap.exists()) {
            _banState.value = null
            saveCache(appCtx, installId, null)
            return@addSnapshotListener
          }
          val doc = snap.toObject(
            DeviceBanDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
          val activeBan = doc?.takeIf { it.banned }
          _banState.value = activeBan
          saveCache(appCtx, installId, activeBan)
          if (activeBan != null && !isCurrentUserVerifiedAdmin()) {
            onBanDetectedCallback?.invoke(activeBan)
          }
        }
    }.onFailure {
      listenedInstallId = null
      Log.w(TAG, "Failed to attach device ban listener", it)
    }
  }

  fun isCurrentDeviceBanned(context: Context): Boolean {
    if (isCurrentUserVerifiedAdmin()) return false
    val state = _banState.value
    if (state != null) return state.banned
    val appCtx = context.applicationContext
    val installId = PublicMetricPayloadBuilder.sanitizeId(
      TelemetryAndReportManager.getSnapshot(appCtx).installId,
      "install-unknown",
    )
    val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return sp.getString(KEY_INSTALL_ID, null) == installId && sp.getBoolean(KEY_BANNED, false)
  }

  private fun isCurrentUserVerifiedAdmin(): Boolean =
    runCatching { AdminConfig.isAdminUser(FirebaseAuth.getInstance().currentUser) }
      .getOrDefault(false)

  private fun loadCache(context: Context, installId: String) {
    val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    if (sp.getString(KEY_INSTALL_ID, null) == installId && sp.getBoolean(KEY_BANNED, false)) {
      _banState.value = DeviceBanDoc(
        id = installId,
        installId = installId,
        banned = true,
        reason = sp.getString(KEY_REASON, "").orEmpty(),
      )
    } else {
      _banState.value = null
    }
  }

  private fun saveCache(context: Context, installId: String, ban: DeviceBanDoc?) {
    val ed = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
    ed.putString(KEY_INSTALL_ID, installId)
    if (ban == null || !ban.banned) {
      ed.putBoolean(KEY_BANNED, false).remove(KEY_REASON)
    } else {
      ed.putBoolean(KEY_BANNED, true).putString(KEY_REASON, ban.reason)
    }
    ed.apply()
  }
}
