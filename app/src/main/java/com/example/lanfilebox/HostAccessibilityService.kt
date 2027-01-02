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
      "scroll_up" -> performScroll(service, forward = false)
      "scroll_down" -> performScroll(service, forward = true)
      "swipe" -> performGestureSwipe(service, targetText.trim().lowercase())
      "tap" -> performGestureTap(service, targetText.trim())
      "type" -> performTypeText(service, targetText)
      "enter" -> performImeEnter(service)
      else -> 400 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Unsupported accessibility action '$action'. Use back, home, recents, notifications, click, scroll_up, scroll_down, swipe, tap, type, or enter.",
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

  private fun performScroll(service: HostAccessibilityService, forward: Boolean): Pair<Int, String> {
    val root = runCatching { service.rootInActiveWindow }.getOrNull()
    val scrolledNode = if (root != null) {
      findAndScrollNode(root, forward)
    } else {
      false
    }
    if (scrolledNode) {
      val obj = JSONObject()
        .put("ok", true)
        .put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
        .put("action", if (forward) "scroll_down" else "scroll_up")
        .put("message", if (forward) "Scrolled down on active screen." else "Scrolled up on active screen.")
      return 200 to obj.toString()
    }
    return performGestureSwipe(service, if (forward) "up" else "down")
  }

  private fun findAndScrollNode(root: AccessibilityNodeInfo, forward: Boolean): Boolean {
    val actionId = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
    val queue = ArrayDeque<AccessibilityNodeInfo>()
    queue.add(root)
    var visited = 0
    while (queue.isNotEmpty() && visited < 200) {
      val node = queue.removeFirst()
      visited++
      if (node.isScrollable) {
        if (runCatching { node.performAction(actionId) }.getOrDefault(false)) {
          return true
        }
      }
      for (i in 0 until node.childCount) {
        node.getChild(i)?.let { queue.add(it) }
      }
    }
    return false
  }

  private fun performGestureSwipe(service: HostAccessibilityService, direction: String): Pair<Int, String> {
    val dm = service.resources.displayMetrics
    val w = dm.widthPixels.toFloat().coerceAtLeast(100f)
    val h = dm.heightPixels.toFloat().coerceAtLeast(100f)
    val (sx, sy, ex, ey) = when (direction) {
      "up" -> listOf(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.28f)
      "down" -> listOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.72f)
      "left" -> listOf(w * 0.80f, h * 0.5f, w * 0.20f, h * 0.5f)
      "right" -> listOf(w * 0.20f, h * 0.5f, w * 0.80f, h * 0.5f)
      else -> {
        val parts = direction.split(",")
        val dx = parts.getOrNull(0)?.trim()?.toFloatOrNull()?.coerceIn(-1f, 1f) ?: 0f
        val dy = parts.getOrNull(1)?.trim()?.toFloatOrNull()?.coerceIn(-1f, 1f) ?: 0f
        if (dx == 0f && dy == 0f) {
          return 400 to CapabilityCatalog.elevatedUnavailableJson(
            reason = "Provide swipe direction (up, down, left, right) or normalized dx,dy.",
            requiredSetup = "",
          )
        }
        val cx = w * 0.5f
        val cy = h * 0.5f
        listOf(cx, cy, (cx + dx * w * 0.4f).coerceIn(20f, w - 20f), (cy + dy * h * 0.4f).coerceIn(20f, h - 20f))
      }
    }
    val path = android.graphics.Path().apply {
      moveTo(sx, sy)
      lineTo(ex, ey)
    }
    val gesture = android.accessibilityservice.GestureDescription.Builder()
      .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0L, 260L))
      .build()
    val ok = runCatching { service.dispatchGesture(gesture, null, null) }.getOrDefault(false)
    return if (ok) {
      200 to JSONObject()
        .put("ok", true)
        .put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
        .put("action", "swipe")
        .put("message", "Dispatched swipe ($direction) on host screen.")
        .toString()
    } else {
      500 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Android declined swipe gesture. Re-enable Accessibility bridge so gesture control applies.",
        requiredSetup = REQUIRED_SETUP,
      )
    }
  }

  private fun performGestureTap(service: HostAccessibilityService, coords: String): Pair<Int, String> {
    val parts = coords.split(",")
    val pctX = parts.getOrNull(0)?.trim()?.toFloatOrNull()?.coerceIn(0f, 100f)
    val pctY = parts.getOrNull(1)?.trim()?.toFloatOrNull()?.coerceIn(0f, 100f)
    if (pctX == null || pctY == null) {
      return 400 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Provide normalized tap coordinates as 'pctX,pctY' (0-100).",
        requiredSetup = "",
      )
    }
    val dm = service.resources.displayMetrics
    val x = (pctX / 100f) * dm.widthPixels.toFloat().coerceAtLeast(100f)
    val y = (pctY / 100f) * dm.heightPixels.toFloat().coerceAtLeast(100f)
    val path = android.graphics.Path().apply {
      moveTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f))
      lineTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f))
    }
    val gesture = android.accessibilityservice.GestureDescription.Builder()
      .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0L, 60L))
      .build()
    val ok = runCatching { service.dispatchGesture(gesture, null, null) }.getOrDefault(false)
    return if (ok) {
      200 to JSONObject()
        .put("ok", true)
        .put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
        .put("action", "tap")
        .put("message", "Dispatched tap at (${pctX.toInt()}%, ${pctY.toInt()}%).")
        .toString()
    } else {
      500 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Android declined tap gesture. Re-enable Accessibility bridge so gesture control applies.",
        requiredSetup = REQUIRED_SETUP,
      )
    }
  }

  private fun performTypeText(service: HostAccessibilityService, text: String): Pair<Int, String> {
    if (text.isEmpty()) {
      return 400 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Enter text to type into the focused field.",
        requiredSetup = "",
      )
    }
    val root = runCatching { service.rootInActiveWindow }.getOrNull()
      ?: return 503 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "No active window available to receive text.",
        requiredSetup = REQUIRED_SETUP,
      )
    val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
      ?: findFirstEditable(root)
    if (target == null) {
      return 404 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "No focused text input found. Tap an input field or use Copy.",
        requiredSetup = "",
      )
    }
    val existing = target.text?.toString().orEmpty()
    val args = android.os.Bundle().apply {
      putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, existing + text)
    }
    val ok = runCatching { target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)
    return if (ok) {
      200 to JSONObject()
        .put("ok", true)
        .put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
        .put("action", "type")
        .put("message", "Sent ${text.length} chars to active text field.")
        .toString()
    } else {
      500 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Android declined text entry on that field. Use Copy instead.",
        requiredSetup = "",
      )
    }
  }

  private fun findFirstEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    val queue = ArrayDeque<AccessibilityNodeInfo>()
    queue.add(root)
    var visited = 0
    while (queue.isNotEmpty() && visited < 200) {
      val node = queue.removeFirst()
      visited++
      if (node.isEditable && node.isFocused) return node
      for (i in 0 until node.childCount) {
        node.getChild(i)?.let { queue.add(it) }
      }
    }
    return null
  }

  private fun performImeEnter(service: HostAccessibilityService): Pair<Int, String> {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
      return 400 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Remote Enter key requires Android 11 or newer.",
        requiredSetup = "",
      )
    }
    val root = runCatching { service.rootInActiveWindow }.getOrNull()
    val target = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
      ?: return 404 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "No focused text input found for Enter key.",
        requiredSetup = "",
      )
    val ok = runCatching {
      target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
    }.getOrDefault(false)
    return if (ok) {
      200 to JSONObject()
        .put("ok", true)
        .put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
        .put("action", "enter")
        .put("message", "Pressed Enter / Submit on focused field.")
        .toString()
    } else {
      500 to CapabilityCatalog.elevatedUnavailableJson(
        reason = "Focused field declined IME Enter action.",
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
