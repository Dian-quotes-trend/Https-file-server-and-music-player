package com.example.lanfilebox

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class NotificationActionMeta(
  val index: Int,
  val title: String,
  val supportsReply: Boolean,
  val replyLabel: String,
)

data class DeviceNotificationRecord(
  val key: String,
  val id: Int,
  val tag: String,
  val packageName: String,
  val appLabel: String,
  val title: String,
  val text: String,
  val bigText: String,
  val subText: String,
  val infoText: String,
  val summaryText: String,
  val category: String,
  val channelId: String,
  val priority: Int,
  val importance: String,
  val postTimeMs: Long,
  val timeLabel: String,
  val isOngoing: Boolean,
  val isClearable: Boolean,
  val isGroupSummary: Boolean,
  val groupKey: String,
  val number: Int,
  val tickerText: String,
  val actionTitles: List<String>,
  val extrasSummary: Map<String, String>,
  val actions: List<NotificationActionMeta> = emptyList(),
)

data class HostNotificationsSnapshot(
  val accessGranted: Boolean = false,
  val listenerConnected: Boolean = false,
  val items: List<DeviceNotificationRecord> = emptyList(),
  val lastUpdatedMs: Long = 0L,
  val lastMessage: String = "",
)

object HostNotificationManager {

  private val lock = Any()
  private var listenerRef: WeakReference<HostNotificationListenerService>? = null
  private var activeRecords: List<DeviceNotificationRecord> = emptyList()
  private var cachedActions: MutableMap<String, List<Notification.Action>> = HashMap()
  private var lastUpdatedMs: Long = 0L
  private var lastMessage: String = ""
  private var testOverrideAccess: Boolean? = null
  private var testActionHandler: ((key: String, actionIndex: Int, replyText: String?) -> Pair<Boolean, String>)? = null

  private val _state = MutableStateFlow(HostNotificationsSnapshot())
  val state: StateFlow<HostNotificationsSnapshot> = _state.asStateFlow()

  fun isAccessGranted(context: Context): Boolean {
    testOverrideAccess?.let { return it }
    return runCatching {
      val enabled = NotificationManagerCompat.getEnabledListenerPackages(context.applicationContext)
      enabled.contains(context.packageName)
    }.getOrDefault(false)
  }

  fun attachListener(service: HostNotificationListenerService) {
    synchronized(lock) {
      listenerRef = WeakReference(service)
    }
    syncFromListener(service)
  }

  fun detachListener(service: HostNotificationListenerService) {
    synchronized(lock) {
      if (listenerRef?.get() === service) {
        listenerRef = null
      }
      activeRecords = emptyList()
      cachedActions.clear()
      lastUpdatedMs = System.currentTimeMillis()
      _state.value =
        HostNotificationsSnapshot(
          accessGranted = isAccessGranted(service.applicationContext),
          listenerConnected = false,
          items = emptyList(),
          lastUpdatedMs = lastUpdatedMs,
          lastMessage = lastMessage,
        )
    }
  }

  fun syncFromListener(service: HostNotificationListenerService) {
    val appCtx = service.applicationContext
    val rawSbns = runCatching { service.activeNotifications }.getOrNull().orEmpty()
    val newActionMap = HashMap<String, List<Notification.Action>>(rawSbns.size)
    val extracted =
      rawSbns
        .map { sbn ->
          val pair = extractRecordWithActions(appCtx, sbn)
          newActionMap[pair.first.key] = pair.second
          pair.first
        }
        .sortedByDescending { it.postTimeMs }
    synchronized(lock) {
      activeRecords = extracted
      cachedActions = newActionMap
      lastUpdatedMs = System.currentTimeMillis()
      _state.value =
        HostNotificationsSnapshot(
          accessGranted = isAccessGranted(appCtx),
          listenerConnected = true,
          items = extracted,
          lastUpdatedMs = lastUpdatedMs,
          lastMessage = lastMessage,
        )
    }
  }

  fun refreshSnapshot(context: Context): HostNotificationsSnapshot {
    val appCtx = context.applicationContext
    val service = synchronized(lock) { listenerRef?.get() }
    if (service != null) {
      syncFromListener(service)
    }
    synchronized(lock) {
      val snap =
        HostNotificationsSnapshot(
          accessGranted = isAccessGranted(appCtx),
          listenerConnected = service != null || testOverrideAccess == true,
          items = activeRecords,
          lastUpdatedMs = lastUpdatedMs,
          lastMessage = lastMessage,
        )
      _state.value = snap
      return snap
    }
  }

  fun getStatusJson(
    context: Context,
    query: String = "",
    pkgFilter: String = "",
    clearableOnly: Boolean = false,
  ): String {
    val snap = refreshSnapshot(context)
    val q = query.trim().lowercase(Locale.US)
    val pFilter = pkgFilter.trim().lowercase(Locale.US)
    val filtered =
      snap.items.filter { rec ->
        if (clearableOnly && !rec.isClearable) return@filter false
        if (pFilter.isNotEmpty() && !rec.packageName.equals(pFilter, ignoreCase = true) && !rec.appLabel.equals(pFilter, ignoreCase = true)) {
          return@filter false
        }
        if (q.isNotEmpty()) {
          val haystack =
            "${rec.appLabel} ${rec.packageName} ${rec.title} ${rec.text} ${rec.bigText} ${rec.subText} ${rec.category} ${rec.channelId}"
              .lowercase(Locale.US)
          if (!haystack.contains(q)) return@filter false
        }
        true
      }
    return toJson(
      snapshot = snap,
      filtered = filtered,
      ok = true,
      error = "",
    )
  }

  fun dismissByKey(context: Context, key: String): Pair<Int, String> {
    val appCtx = context.applicationContext
    val targetKey = key.trim()
    if (targetKey.isEmpty()) {
      val snap = refreshSnapshot(appCtx)
      return 400 to toJson(snap, snap.items, ok = false, error = "Notification key is required.")
    }
    if (!isAccessGranted(appCtx)) {
      val snap = refreshSnapshot(appCtx)
      return 403 to toJson(snap, snap.items, ok = false, error = "Notification access is not enabled on host.")
    }
    val service = synchronized(lock) { listenerRef?.get() }
    if (service != null) {
      val target = synchronized(lock) { activeRecords.firstOrNull { it.key == targetKey } }
      if (target != null && !target.isClearable) {
        val snap = refreshSnapshot(appCtx)
        return 400 to toJson(snap, snap.items, ok = false, error = "Ongoing notifications cannot be dismissed remotely.")
      }
      val cancelled = runCatching { service.cancelNotification(targetKey) }.isSuccess
      if (!cancelled) {
        val snap = refreshSnapshot(appCtx)
        return 500 to toJson(snap, snap.items, ok = false, error = "System refused to dismiss notification.")
      }
      synchronized(lock) {
        activeRecords = activeRecords.filterNot { it.key == targetKey }
        lastMessage = "Dismissed notification"
        lastUpdatedMs = System.currentTimeMillis()
      }
      val snap = refreshSnapshot(appCtx)
      return 200 to toJson(snap, snap.items, ok = true, error = "")
    }

    // In-memory fallback (unit tests or transient disconnect)
    synchronized(lock) {
      val match = activeRecords.firstOrNull { it.key == targetKey }
      if (match == null) {
        val snap =
          HostNotificationsSnapshot(
            accessGranted = isAccessGranted(appCtx),
            listenerConnected = testOverrideAccess == true,
            items = activeRecords,
            lastUpdatedMs = lastUpdatedMs,
            lastMessage = lastMessage,
          )
        _state.value = snap
        return 404 to toJson(snap, snap.items, ok = false, error = "Notification not found.")
      }
      if (!match.isClearable) {
        val snap = _state.value
        return 400 to toJson(snap, snap.items, ok = false, error = "Ongoing notifications cannot be dismissed remotely.")
      }
      activeRecords = activeRecords.filterNot { it.key == targetKey }
      lastMessage = "Dismissed notification"
      lastUpdatedMs = System.currentTimeMillis()
      val snap =
        HostNotificationsSnapshot(
          accessGranted = isAccessGranted(appCtx),
          listenerConnected = testOverrideAccess == true,
          items = activeRecords,
          lastUpdatedMs = lastUpdatedMs,
          lastMessage = lastMessage,
        )
      _state.value = snap
      return 200 to toJson(snap, snap.items, ok = true, error = "")
    }
  }

  fun clearDismissible(context: Context): Pair<Int, String> {
    val appCtx = context.applicationContext
    if (!isAccessGranted(appCtx)) {
      val snap = refreshSnapshot(appCtx)
      return 403 to toJson(snap, snap.items, ok = false, error = "Notification access is not enabled on host.")
    }
    val service = synchronized(lock) { listenerRef?.get() }
    var removedCount = 0
    if (service != null) {
      val clearableKeys = synchronized(lock) { activeRecords.filter { it.isClearable }.map { it.key } }
      for (k in clearableKeys) {
        if (runCatching { service.cancelNotification(k) }.isSuccess) {
          removedCount++
        }
      }
      synchronized(lock) {
        activeRecords = activeRecords.filterNot { it.isClearable }
        lastMessage = if (removedCount > 0) "Cleared $removedCount notifications" else "No clearable notifications"
        lastUpdatedMs = System.currentTimeMillis()
      }
      val snap = refreshSnapshot(appCtx)
      return 200 to toJson(snap, snap.items, ok = true, error = "")
    }

    synchronized(lock) {
      val before = activeRecords.size
      activeRecords = activeRecords.filterNot { it.isClearable }
      removedCount = before - activeRecords.size
      lastMessage = if (removedCount > 0) "Cleared $removedCount notifications" else "No clearable notifications"
      lastUpdatedMs = System.currentTimeMillis()
      val snap =
        HostNotificationsSnapshot(
          accessGranted = isAccessGranted(appCtx),
          listenerConnected = testOverrideAccess == true,
          items = activeRecords,
          lastUpdatedMs = lastUpdatedMs,
          lastMessage = lastMessage,
        )
      _state.value = snap
      return 200 to toJson(snap, snap.items, ok = true, error = "")
    }
  }

  fun triggerAction(
    context: Context,
    key: String,
    actionIndex: Int,
    replyText: String? = null,
  ): Pair<Int, String> {
    val appCtx = context.applicationContext
    val targetKey = key.trim()
    if (targetKey.isEmpty()) {
      val snap = refreshSnapshot(appCtx)
      return 400 to toJson(snap, snap.items, ok = false, error = "Notification key is required.")
    }
    if (actionIndex < 0) {
      val snap = refreshSnapshot(appCtx)
      return 400 to toJson(snap, snap.items, ok = false, error = "Invalid action index.")
    }
    if (!isAccessGranted(appCtx)) {
      val snap = refreshSnapshot(appCtx)
      return 403 to toJson(snap, snap.items, ok = false, error = "Notification access is not enabled on host.")
    }

    val testHandler = synchronized(lock) { testActionHandler }
    if (testHandler != null) {
      val rec = synchronized(lock) { activeRecords.firstOrNull { it.key == targetKey } }
      if (rec == null) {
        val snap = refreshSnapshot(appCtx)
        return 404 to toJson(snap, snap.items, ok = false, error = "Notification not found.")
      }
      val actMeta = rec.actions.firstOrNull { it.index == actionIndex }
      if (actMeta != null && actMeta.supportsReply && replyText.isNullOrBlank()) {
        val snap = refreshSnapshot(appCtx)
        return 400 to toJson(snap, snap.items, ok = false, error = "Reply text cannot be empty.")
      }
      val (success, msg) = testHandler.invoke(targetKey, actionIndex, replyText?.trim())
      synchronized(lock) {
        if (msg.isNotBlank()) lastMessage = msg
        lastUpdatedMs = System.currentTimeMillis()
      }
      val snap = refreshSnapshot(appCtx)
      return (if (success) 200 else 500) to toJson(
        snap,
        snap.items,
        ok = success,
        error = if (success) "" else msg.ifBlank { "Action failed." },
      )
    }

    val action = synchronized(lock) {
      cachedActions[targetKey]?.getOrNull(actionIndex)
    } ?: run {
      val snap = refreshSnapshot(appCtx)
      return 404 to toJson(snap, snap.items, ok = false, error = "Notification action is no longer available.")
    }

    val pi = action.actionIntent ?: run {
      val snap = refreshSnapshot(appCtx)
      return 400 to toJson(snap, snap.items, ok = false, error = "Action has no executable intent.")
    }

    val remoteInputs = action.remoteInputs
    val hasRemoteInput = remoteInputs != null && remoteInputs.isNotEmpty()
    if (hasRemoteInput) {
      val cleanReply = replyText?.trim().orEmpty()
      if (cleanReply.isEmpty()) {
        val snap = refreshSnapshot(appCtx)
        return 400 to toJson(snap, snap.items, ok = false, error = "Reply text cannot be empty.")
      }
      val result = runCatching {
        val fillIntent = Intent()
        val bundle = Bundle()
        for (ri in remoteInputs) {
          bundle.putCharSequence(ri.resultKey, cleanReply)
        }
        RemoteInput.addResultsToIntent(remoteInputs, fillIntent, bundle)
        pi.send(appCtx, 0, fillIntent)
      }
      if (result.isFailure) {
        val snap = refreshSnapshot(appCtx)
        return 500 to toJson(
          snap,
          snap.items,
          ok = false,
          error = result.exceptionOrNull()?.message ?: "Failed to send quick reply.",
        )
      }
      synchronized(lock) {
        lastMessage = "Sent reply via ${action.title ?: "notification"}"
        lastUpdatedMs = System.currentTimeMillis()
      }
    } else {
      val result = runCatching { pi.send() }
      if (result.isFailure) {
        val snap = refreshSnapshot(appCtx)
        return 500 to toJson(
          snap,
          snap.items,
          ok = false,
          error = result.exceptionOrNull()?.message ?: "Failed to trigger notification action.",
        )
      }
      synchronized(lock) {
        lastMessage = "Triggered ${action.title ?: "action"}"
        lastUpdatedMs = System.currentTimeMillis()
      }
    }

    val snap = refreshSnapshot(appCtx)
    return 200 to toJson(snap, snap.items, ok = true, error = "")
  }

  fun setTestActionHandler(
    handler: ((key: String, actionIndex: Int, replyText: String?) -> Pair<Boolean, String>)?,
  ) {
    synchronized(lock) {
      testActionHandler = handler
    }
  }

  fun setTestNotifications(
    context: Context,
    records: List<DeviceNotificationRecord>,
    accessGranted: Boolean = true,
  ) {
    synchronized(lock) {
      testOverrideAccess = accessGranted
      activeRecords = records.sortedByDescending { it.postTimeMs }
      lastUpdatedMs = System.currentTimeMillis()
      lastMessage = ""
      _state.value =
        HostNotificationsSnapshot(
          accessGranted = accessGranted,
          listenerConnected = accessGranted,
          items = activeRecords,
          lastUpdatedMs = lastUpdatedMs,
          lastMessage = lastMessage,
        )
    }
  }

  fun resetForTest(context: Context) {
    synchronized(lock) {
      testOverrideAccess = null
      testActionHandler = null
      listenerRef = null
      activeRecords = emptyList()
      cachedActions.clear()
      lastUpdatedMs = 0L
      lastMessage = ""
      _state.value = HostNotificationsSnapshot()
    }
  }

  @Suppress("DEPRECATION")
  private fun extractRecordWithActions(
    context: Context,
    sbn: StatusBarNotification,
  ): Pair<DeviceNotificationRecord, List<Notification.Action>> {
    val n = sbn.notification
    val extras = n.extras ?: Bundle.EMPTY
    val pkg = sbn.packageName.orEmpty()
    val appLabel = resolveAppLabel(context, pkg)
    val title =
      sequenceOf(
        extras.getCharSequence(Notification.EXTRA_TITLE_BIG),
        extras.getCharSequence(Notification.EXTRA_TITLE),
      ).firstOrNull { !it.isNullOrBlank() }?.toString().orEmpty()
    val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
    val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
    val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
    val infoText = extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString().orEmpty()
    val summaryText = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString().orEmpty()
    val channelId =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) n.channelId.orEmpty() else ""
    val isOngoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0 || sbn.isOngoing
    val isGroupSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0
    val isClearable = sbn.isClearable && !isOngoing
    val priority = n.priority
    val importance =
      when {
        priority >= Notification.PRIORITY_MAX -> "Max"
        priority >= Notification.PRIORITY_HIGH -> "High"
        priority == Notification.PRIORITY_DEFAULT -> "Default"
        priority == Notification.PRIORITY_LOW -> "Low"
        else -> "Min"
      }
    val rawActions = ArrayList<Notification.Action>()
    val actionMetas = ArrayList<NotificationActionMeta>()
    val actionTitles = ArrayList<String>()
    n.actions?.forEach { act ->
      if (act == null) return@forEach
      val label = act.title?.toString()?.trim().orEmpty()
      if (label.isEmpty()) return@forEach
      val idx = rawActions.size
      val remoteInputs = act.remoteInputs
      val supportsReply = remoteInputs != null && remoteInputs.isNotEmpty()
      val replyLabel =
        if (supportsReply) {
          remoteInputs.firstOrNull()?.label?.toString()?.trim().orEmpty().ifBlank { "Reply..." }
        } else {
          ""
        }
      rawActions.add(act)
      actionTitles.add(label)
      actionMetas.add(
        NotificationActionMeta(
          index = idx,
          title = label,
          supportsReply = supportsReply,
          replyLabel = replyLabel,
        ),
      )
    }
    val extrasSummary = LinkedHashMap<String, String>()
    runCatching {
      for (k in extras.keySet().sorted()) {
        if (extrasSummary.size >= 18) break
        val v = extras.get(k) ?: continue
        val rendered =
          when (v) {
            is CharSequence -> v.toString().take(160)
            is Number, is Boolean -> v.toString()
            is Array<*> -> v.joinToString(", ") { it?.toString().orEmpty() }.take(160)
            else -> continue
          }
        if (rendered.isNotBlank()) {
          extrasSummary[k] = rendered
        }
      }
    }
    val stamp = SimpleDateFormat("HH:mm:ss • MMM dd", Locale.US).format(Date(sbn.postTime))
    return DeviceNotificationRecord(
      key = sbn.key.orEmpty().ifBlank { "$pkg|${sbn.id}|${sbn.tag.orEmpty()}" },
      id = sbn.id,
      tag = sbn.tag.orEmpty(),
      packageName = pkg,
      appLabel = appLabel,
      title = title,
      text = text,
      bigText = bigText,
      subText = subText,
      infoText = infoText,
      summaryText = summaryText,
      category = n.category.orEmpty(),
      channelId = channelId,
      priority = priority,
      importance = importance,
      postTimeMs = sbn.postTime,
      timeLabel = stamp,
      isOngoing = isOngoing,
      isClearable = isClearable,
      isGroupSummary = isGroupSummary,
      groupKey = sbn.groupKey.orEmpty(),
      number = n.number,
      tickerText = n.tickerText?.toString().orEmpty(),
      actionTitles = actionTitles,
      extrasSummary = extrasSummary,
      actions = actionMetas,
    ) to rawActions
  }

  private fun resolveAppLabel(context: Context, packageName: String): String {
    if (packageName.isBlank()) return "System"
    return runCatching {
      val pm = context.packageManager
      val appInfo = pm.getApplicationInfo(packageName, 0)
      pm.getApplicationLabel(appInfo).toString().ifBlank { packageName }
    }.getOrDefault(packageName)
  }

  private fun toJson(
    snapshot: HostNotificationsSnapshot,
    filtered: List<DeviceNotificationRecord>,
    ok: Boolean,
    error: String,
  ): String {
    val obj = JSONObject()
    obj.put("ok", ok)
    obj.put("accessGranted", snapshot.accessGranted)
    obj.put("listenerConnected", snapshot.listenerConnected)
    obj.put("totalCount", snapshot.items.size)
    obj.put("clearableCount", snapshot.items.count { it.isClearable })
    obj.put("lastUpdatedMs", snapshot.lastUpdatedMs)
    obj.put("lastMessage", snapshot.lastMessage)
    obj.put("error", error)

    val appsMap = linkedMapOf<String, Pair<String, Int>>()
    for (rec in snapshot.items) {
      if (rec.packageName.isNotBlank()) {
        val prev = appsMap[rec.packageName]
        appsMap[rec.packageName] =
          if (prev == null) rec.appLabel to 1 else prev.first to (prev.second + 1)
      }
    }
    val appsArr = JSONArray()
    for ((pkg, pair) in appsMap) {
      val aObj = JSONObject()
      aObj.put("packageName", pkg)
      aObj.put("appLabel", pair.first)
      aObj.put("count", pair.second)
      appsArr.put(aObj)
    }
    obj.put("apps", appsArr)

    val arr = JSONArray()
    for (r in filtered) {
      val rObj = JSONObject()
      rObj.put("key", r.key)
      rObj.put("id", r.id)
      rObj.put("tag", r.tag)
      rObj.put("packageName", r.packageName)
      rObj.put("appLabel", r.appLabel)
      rObj.put("title", r.title)
      rObj.put("text", r.text)
      rObj.put("bigText", r.bigText)
      rObj.put("subText", r.subText)
      rObj.put("infoText", r.infoText)
      rObj.put("summaryText", r.summaryText)
      rObj.put("category", r.category)
      rObj.put("channelId", r.channelId)
      rObj.put("priority", r.priority)
      rObj.put("importance", r.importance)
      rObj.put("postTimeMs", r.postTimeMs)
      rObj.put("timeLabel", r.timeLabel)
      rObj.put("isOngoing", r.isOngoing)
      rObj.put("isClearable", r.isClearable)
      rObj.put("isGroupSummary", r.isGroupSummary)
      rObj.put("groupKey", r.groupKey)
      rObj.put("number", r.number)
      rObj.put("tickerText", r.tickerText)

      val actArr = JSONArray()
      for (t in r.actionTitles) actArr.put(t)
      rObj.put("actionTitles", actArr)

      val actionMetaArr = JSONArray()
      val effectiveActions =
        if (r.actions.isNotEmpty()) {
          r.actions
        } else {
          r.actionTitles.mapIndexed { idx, label ->
            NotificationActionMeta(index = idx, title = label, supportsReply = false, replyLabel = "")
          }
        }
      for (meta in effectiveActions) {
        val mObj = JSONObject()
        mObj.put("index", meta.index)
        mObj.put("title", meta.title)
        mObj.put("supportsReply", meta.supportsReply)
        mObj.put("replyLabel", meta.replyLabel)
        actionMetaArr.put(mObj)
      }
      rObj.put("actions", actionMetaArr)

      val extObj = JSONObject()
      for ((k, v) in r.extrasSummary) extObj.put(k, v)
      rObj.put("extrasSummary", extObj)
      arr.put(rObj)
    }
    obj.put("items", arr)
    return obj.toString()
  }
}

class HostNotificationListenerService : NotificationListenerService() {

  override fun onListenerConnected() {
    super.onListenerConnected()
    HostNotificationManager.attachListener(this)
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    HostNotificationManager.syncFromListener(this)
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {
    HostNotificationManager.syncFromListener(this)
  }

  override fun onListenerDisconnected() {
    HostNotificationManager.detachListener(this)
    super.onListenerDisconnected()
  }
}
