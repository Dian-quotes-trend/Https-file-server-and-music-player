package com.example.lanfilebox

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.lang.ref.WeakReference
import org.json.JSONObject

object HostAccessibilityManager {
  const val REQUIRED_SETUP =
    "Open Android Settings > Accessibility > Installed apps > LAN FileBox Remote Navigation Bridge and turn it ON."

  private val lock = Any()
  private var serviceRef: WeakReference<HostAccessibilityService>? = null
  @Volatile private var testEnabledOverride: Boolean? = null
  @Volatile private var testActionHandler: ((action: String, text: String) -> Pair<Int, String>)? = null

  fun attach(service: HostAccessibilityService) {
    synchronized(lock) {
      serviceRef = WeakReference(service)
    }
  }

  fun detach(service: HostAccessibilityService) {
    synchronized(lock) {
      if (serviceRef?.get() === service) {
        serviceRef = null
      }
    }
  }

  fun isServiceEnabledInSettings(context: Context): Boolean {
    testEnabledOverride?.let { return it }
    return runCatching {
      val expected = ComponentName(context.applicationContext, HostAccessibilityService::class.java)
      val enabledServices =
        Settings.Secure.getString(
          context.contentResolver,
          Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
      val splitter = TextUtils.SimpleStringSplitter(':')
      splitter.setString(enabledServices)
      while (splitter.hasNext()) {
        val raw = splitter.next()
        val cn = ComponentName.unflattenFromString(raw)
        if (cn != null && cn == expected) return true
      }
      false
    }.getOrDefault(false)
  }

  fun isBridgeReady(context: Context): Boolean {
    testEnabledOverride?.let { return it }
    val connected = synchronized(lock) { serviceRef?.get() != null }
    return connected && isServiceEnabledInSettings(context)
  }

  fun getActiveService(): HostAccessibilityService? = synchronized(lock) { serviceRef?.get() }

  fun getStatusJson(context: Context): String {
    val enabledInSettings = isServiceEnabledInSettings(context)
    val connected =
      testEnabledOverride ?: synchronized(lock) { serviceRef?.get() != null }
    val obj = JSONObject()
    obj.put("ok", true)
    obj.put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
    obj.put("accessibilityEnabled", enabledInSettings)
    obj.put("connected", connected)
    obj.put("ready", enabledInSettings && connected)
    if (!enabledInSettings || !connected) {
      obj.put("requiredSetup", REQUIRED_SETUP)
    }
    return obj.toString()
  }

  fun performAction(context: Context, rawAction: String, targetText: String = ""): Pair<Int, String> {
    val action = rawAction.trim().lowercase()
    if (action.isEmpty()) {
      return 400 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Action is required (back, home, recents, notifications, click).",
        requiredSetup = "",
      )
    }

    val handler = testActionHandler
    if (handler != null) {
      if (testEnabledOverride == false) {
        return 403 to CapabilityCatalog.elevatedUnavailableJson(
          reason = "Accessibility navigation bridge is disabled on the host device.",
          requiredSetup = REQUIRED_SETUP,
        )
      }
      return handler(action, targetText)
    }

    if (!isServiceEnabledInSettings(context)) {
      return 403 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Accessibility navigation bridge is disabled on the host device.",
        requiredSetup = REQUIRED_SETUP,
      )
    }

    val service = synchronized(lock) { serviceRef?.get() }
      ?: return 503 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Accessibility service is enabled in Settings but not connected yet.",
        requiredSetup = "Toggle LAN FileBox Remote Navigation Bridge OFF and back ON in Android Accessibility settings.",
      )

    return when (action) {
      "back" -> dispatchGlobal(service, AccessibilityService.GLOBAL_ACTION_BACK, "back", "Pressed Back on host.")
      "home" -> dispatchGlobal(service, AccessibilityService.GLOBAL_ACTION_HOME, "home", "Pressed Home on host.")
      "recents" -> dispatchGlobal(service, AccessibilityService.GLOBAL_ACTION_RECENTS, "recents", "Opened Recents on host.")
      "notifications" -> dispatchGlobal(
        service,
        AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
        "notifications",
        "Opened notification shade on host.",
      )
      "click" -> performNodeClick(service, targetText.trim())
      else -> 400 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Unsupported accessibility action '$action'. Use back, home, recents, notifications, or click.",
        requiredSetup = "",
      )
    }
  }

  private fun dispatchGlobal(
    service: HostAccessibilityService,
    globalAction: Int,
    actionName: String,
    successMessage: String,
  ): Pair<Int, String> {
    val ok = runCatching { service.performGlobalAction(globalAction) }.getOrDefault(false)
    return if (ok) {
      val obj = JSONObject()
      obj.put("ok", true)
      obj.put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
      obj.put("action", actionName)
      obj.put("message", successMessage)
      200 to obj.toString()
    } else {
      500 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Android declined global action '$actionName'.",
        requiredSetup = REQUIRED_SETUP,
      )
    }
  }

  private fun performNodeClick(service: HostAccessibilityService, targetText: String): Pair<Int, String> {
    if (targetText.isEmpty()) {
      return 400 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Provide 'text' matching a visible button or label to click.",
        requiredSetup = "",
      )
    }
    val root = runCatching { service.rootInActiveWindow }.getOrNull()
      ?: return 503 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "No active window available for accessibility click.",
        requiredSetup = REQUIRED_SETUP,
      )
    val clicked = findAndClickNode(root, targetText.lowercase())
    return if (clicked) {
      val obj = JSONObject()
      obj.put("ok", true)
      obj.put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
      obj.put("action", "click")
      obj.put("text", targetText)
      obj.put("message", "Clicked '$targetText' on host screen.")
      200 to obj.toString()
    } else {
      404 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "No clickable element matching '$targetText' found on the active host screen.",
        requiredSetup = "",
      )
    }
  }

  private fun findAndClickNode(root: AccessibilityNodeInfo, needleLower: String): Boolean {
    val queue = ArrayDeque<AccessibilityNodeInfo>()
    queue.add(root)
    var visited = 0
    while (queue.isNotEmpty() && visited < 250) {
      val node = queue.removeFirst()
      visited++
      val text = node.text?.toString()?.lowercase().orEmpty()
      val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
      if ((text.contains(needleLower) || desc.contains(needleLower))) {
        var clickableNode: AccessibilityNodeInfo? = node
        var depth = 0
        while (clickableNode != null && depth < 4) {
          if (clickableNode.isClickable) {
            if (runCatching { clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)) {
              return true
            }
          }
          clickableNode = clickableNode.parent
          depth++
        }
      }
      for (i in 0 until node.childCount) {
        node.getChild(i)?.let { queue.add(it) }
      }
    }
    return false
  }

  fun setTestState(
    enabled: Boolean?,
    handler: ((action: String, text: String) -> Pair<Int, String>)? = null,
  ) {
    testEnabledOverride = enabled
    testActionHandler = handler
  }

  fun resetForTest() {
    testEnabledOverride = null
    testActionHandler = null
    synchronized(lock) { serviceRef = null }
  }
}

class HostAccessibilityService : AccessibilityService() {
  override fun onServiceConnected() {
    super.onServiceConnected()
    HostAccessibilityManager.attach(this)
    com.example.lanfilebox.hub.FloatingHubBubbleManager.sync(this)
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    // Intentionally minimal — no keystroke or content logging.
  }

  override fun onInterrupt() {
    // No ongoing feedback to interrupt.
  }

  override fun onUnbind(intent: android.content.Intent?): Boolean {
    HostAccessibilityManager.detach(this)
    com.example.lanfilebox.hub.FloatingHubBubbleManager.onAccessibilityDetached(this)
    return super.onUnbind(intent)
  }

  override fun onDestroy() {
    HostAccessibilityManager.detach(this)
    com.example.lanfilebox.hub.FloatingHubBubbleManager.onAccessibilityDetached(this)
    super.onDestroy()
  }
}
