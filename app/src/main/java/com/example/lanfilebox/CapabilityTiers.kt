package com.example.lanfilebox

import org.json.JSONArray
import org.json.JSONObject

enum class CapabilityTier {
  STANDARD,
  ELEVATED_OPTIONAL,
  UNSUPPORTED_API,
}

object CapabilityCatalog {
  fun elevatedUnavailableJson(
    reason: String,
    requiredSetup: String,
    extra: JSONObject.() -> Unit = {},
  ): String {
    val obj = JSONObject()
    obj.put("ok", false)
    obj.put("capabilityTier", CapabilityTier.ELEVATED_OPTIONAL.name)
    obj.put("reason", reason)
    obj.put("requiredSetup", requiredSetup)
    obj.put("error", reason)
    obj.extra()
    return obj.toString()
  }

  fun unsupportedJson(reason: String, requiredSetup: String = "Blocked by Android OS or carrier policy."): String {
    val obj = JSONObject()
    obj.put("ok", false)
    obj.put("capabilityTier", CapabilityTier.UNSUPPORTED_API.name)
    obj.put("reason", reason)
    obj.put("requiredSetup", requiredSetup)
    obj.put("error", reason)
    return obj.toString()
  }

  fun buildCatalogArray(
    allFilesGranted: Boolean,
    notificationAccessGranted: Boolean,
    accessibilityEnabled: Boolean,
    geminiEnabled: Boolean,
    cameraGranted: Boolean,
    dndGranted: Boolean,
    smsGranted: Boolean,
    locationGranted: Boolean,
    writeSettingsGranted: Boolean,
  ): JSONArray {
    val arr = JSONArray()
    fun addEntry(
      id: String,
      label: String,
      tier: CapabilityTier,
      available: Boolean,
      note: String,
      requiredSetup: String = "",
    ) {
      val o = JSONObject()
      o.put("id", id)
      o.put("label", label)
      o.put("tier", tier.name)
      o.put("available", available)
      o.put("note", note)
      if (requiredSetup.isNotEmpty()) o.put("requiredSetup", requiredSetup)
      arr.put(o)
    }

    addEntry(
      "files",
      "Files & Range Streaming",
      CapabilityTier.STANDARD,
      allFilesGranted,
      if (allFilesGranted) "Full shared storage read/write/stream active." else "Limited to Private App Storage.",
      if (allFilesGranted) "" else "Grant All Files Access in Host Settings.",
    )
    addEntry(
      "telemetry",
      "Battery, Storage & RAM Telemetry",
      CapabilityTier.STANDARD,
      true,
      "Live host stats available over LAN.",
    )
    addEntry(
      "notifications",
      "Notifications Feed & Reply",
      CapabilityTier.STANDARD,
      notificationAccessGranted,
      if (notificationAccessGranted) "Notification listener connected." else "Notification access toggle needed.",
      if (notificationAccessGranted) "" else "Enable Notification Listener in Host Settings.",
    )
    addEntry(
      "apps",
      "Apps List & Remote Launch",
      CapabilityTier.STANDARD,
      true,
      "Queries launchable apps without QUERY_ALL_PACKAGES.",
    )
    addEntry(
      "controls",
      "Volume, Torch & Media Controls",
      CapabilityTier.STANDARD,
      true,
      if (dndGranted) "Full volume & Silent/DND control ready." else "Media/Torch ready; DND needed for Silent ringer.",
      if (dndGranted) "" else "Grant Do Not Disturb Access for Silent mode.",
    )
    addEntry(
      "camera_snapshot",
      "Remote Camera Snapshot",
      CapabilityTier.STANDARD,
      cameraGranted,
      if (cameraGranted) "Camera permission granted." else "Grant Camera permission for snapshots.",
      if (cameraGranted) "" else "Allow Camera in Host Settings.",
    )
    addEntry(
      "sms",
      "SMS Inbox & Send",
      CapabilityTier.STANDARD,
      smsGranted,
      if (smsGranted) "SMS permissions granted." else "SMS permissions not granted.",
      if (smsGranted) "" else "Allow SMS permissions in Host Settings.",
    )
    addEntry(
      "location",
      "GPS Location Finder",
      CapabilityTier.STANDARD,
      locationGranted,
      if (locationGranted) "Location permission granted." else "Location permission not granted.",
      if (locationGranted) "" else "Allow Location in Host Settings.",
    )
    addEntry(
      "display",
      "Display Brightness & Rotate",
      CapabilityTier.STANDARD,
      writeSettingsGranted,
      if (writeSettingsGranted) "Modify System Settings enabled." else "Modify System Settings needed.",
      if (writeSettingsGranted) "" else "Enable Modify System Settings in Host Settings.",
    )
    addEntry(
      "gemini_ai",
      "Gemini AI Assistant (Firebase AI Logic)",
      CapabilityTier.STANDARD,
      geminiEnabled,
      if (geminiEnabled) "Enabled in host settings (keyless App Check)." else "Disabled in host settings (zero outbound calls).",
      if (geminiEnabled) "" else "Toggle 'Enable Gemini AI Assistant' ON in Host Settings.",
    )
    addEntry(
      "accessibility",
      "Remote UI Navigation (Back/Home/Recents/Click)",
      CapabilityTier.ELEVATED_OPTIONAL,
      accessibilityEnabled,
      if (accessibilityEnabled) "Accessibility bridge connected." else "Optional elevated service is currently OFF.",
      if (accessibilityEnabled) "" else "Enable LAN FileBox Remote Navigation Bridge in Android Accessibility settings.",
    )
    addEntry(
      "call_audio_routing",
      "Silent Cellular Call Audio Routing",
      CapabilityTier.UNSUPPORTED_API,
      false,
      "Blocked by Android OS and carrier telephony restrictions; call audio stays on host.",
      "Unsupported by Android OS.",
    )
    addEntry(
      "background_clipboard_read",
      "Silent Background Clipboard Read (Android 10+)",
      CapabilityTier.UNSUPPORTED_API,
      false,
      "Android 10+ blocks clipboard reads unless LAN FileBox is in the foreground.",
      "Open LAN FileBox on the host device to refresh clipboard.",
    )
    return arr
  }
}
