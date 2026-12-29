package com.example.lanfilebox.hub

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import androidx.core.content.ContextCompat
import java.util.Locale

enum class WebPermissionOutcome {
  GRANT_IMMEDIATELY,
  REQUEST_ANDROID_PERMISSIONS,
  BUSY_DENIED_INCOMING,
  DENIED_INSECURE_ORIGIN,
  DENIED_UNSUPPORTED,
}

data class WebPermissionDecision(
  val outcome: WebPermissionOutcome,
  val androidPermissionsToRequest: List<String> = emptyList(),
  val alreadyGrantedResources: List<String> = emptyList(),
)

/**
 * Origin- and generation-bound lifecycle coordinator for WebView permission prompts,
 * geolocation callbacks, and single-shot file chooser callbacks.
 *
 * Guarantees:
 * - Never allows a second incoming request to overwrite or orphan an unresolved request.
 * - Rejects non-HTTPS origins immediately.
 * - Reviews camera, microphone, protected media, and MIDI independently rather than
 *   silently granting MIDI or protected media as a side effect of camera/audio prompts.
 * - Denies/clears stale requests cleanly on origin change, tab switch/close, WebView teardown,
 *   or renderer crash.
 */
class BrowserPermissionCoordinator {

  data class BoundPermissionRequest(
    val request: PermissionRequest,
    val originHost: String,
    val tabId: String,
    val webViewGeneration: Int,
  )

  data class BoundGeoRequest(
    val origin: String,
    val callback: GeolocationPermissions.Callback,
    val tabId: String,
    val webViewGeneration: Int,
  )

  var pendingPermission: BoundPermissionRequest? = null
    private set

  var pendingGeolocation: BoundGeoRequest? = null
    private set

  var pendingFileChooser: ValueCallback<Array<Uri>>? = null
    private set

  fun activePermissionCount(): Int = if (pendingPermission != null) 1 else 0
  fun activeFileChooserCount(): Int = if (pendingFileChooser != null) 1 else 0
  fun activeGeolocationCount(): Int = if (pendingGeolocation != null) 1 else 0

  fun isSecureWebOrigin(origin: Uri?): Boolean {
    return origin?.scheme?.equals("https", ignoreCase = true) == true &&
      !origin.host.isNullOrBlank()
  }

  fun isSecureWebOrigin(originUrl: String?): Boolean {
    val parsed = runCatching { Uri.parse(originUrl.orEmpty()) }.getOrNull() ?: return false
    return isSecureWebOrigin(parsed)
  }

  fun evaluateResources(
    context: Context,
    origin: Uri?,
    resources: Array<String>?,
    allowProtectedMedia: Boolean = false,
  ): WebPermissionDecision {
    if (!isSecureWebOrigin(origin)) {
      return WebPermissionDecision(WebPermissionOutcome.DENIED_INSECURE_ORIGIN)
    }
    val reqResources = resources?.toList().orEmpty()
    if (reqResources.isEmpty()) {
      return WebPermissionDecision(WebPermissionOutcome.DENIED_UNSUPPORTED)
    }

    val neededAndroid = ArrayList<String>()
    val alreadyGranted = ArrayList<String>()

    for (res in reqResources) {
      when (res) {
        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
          val hasCam =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
              PackageManager.PERMISSION_GRANTED
          if (hasCam) alreadyGranted.add(res) else neededAndroid.add(Manifest.permission.CAMERA)
        }
        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {
          val hasMic =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
              PackageManager.PERMISSION_GRANTED
          if (hasMic) alreadyGranted.add(res) else neededAndroid.add(Manifest.permission.RECORD_AUDIO)
        }
        PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> {
          // Never auto-grant DRM blindly alongside camera/mic unless explicit policy allows it.
          if (allowProtectedMedia) {
            alreadyGranted.add(res)
          }
        }
        PermissionRequest.RESOURCE_MIDI_SYSEX -> {
          // WebMIDI SysEx is unsupported in this host UI; never auto-grant silently.
        }
      }
    }

    return when {
      neededAndroid.isNotEmpty() ->
        WebPermissionDecision(
          outcome = WebPermissionOutcome.REQUEST_ANDROID_PERMISSIONS,
          androidPermissionsToRequest = neededAndroid.distinct(),
          alreadyGrantedResources = alreadyGranted,
        )
      alreadyGranted.isNotEmpty() ->
        WebPermissionDecision(
          outcome = WebPermissionOutcome.GRANT_IMMEDIATELY,
          alreadyGrantedResources = alreadyGranted,
        )
      else -> WebPermissionDecision(WebPermissionOutcome.DENIED_UNSUPPORTED)
    }
  }

  fun onPermissionRequest(
    context: Context,
    request: PermissionRequest,
    tabId: String,
    webViewGeneration: Int,
    allowProtectedMedia: Boolean = false,
  ): WebPermissionDecision {
    val existing = pendingPermission
    if (existing != null) {
      // Do not overwrite an active unresolved request; deny the competing incoming one safely.
      runCatching { request.deny() }
      return WebPermissionDecision(WebPermissionOutcome.BUSY_DENIED_INCOMING)
    }

    val decision = evaluateResources(context, request.origin, request.resources, allowProtectedMedia)
    when (decision.outcome) {
      WebPermissionOutcome.GRANT_IMMEDIATELY -> {
        runCatching { request.grant(decision.alreadyGrantedResources.toTypedArray()) }
      }
      WebPermissionOutcome.REQUEST_ANDROID_PERMISSIONS -> {
        val originHost = request.origin?.host?.lowercase(Locale.US).orEmpty()
        pendingPermission =
          BoundPermissionRequest(
            request = request,
            originHost = originHost,
            tabId = tabId,
            webViewGeneration = webViewGeneration,
          )
      }
      WebPermissionOutcome.DENIED_INSECURE_ORIGIN,
      WebPermissionOutcome.DENIED_UNSUPPORTED,
      WebPermissionOutcome.BUSY_DENIED_INCOMING -> {
        runCatching { request.deny() }
      }
    }
    return decision
  }

  fun completePendingPermission(
    context: Context,
    grantResults: Map<String, Boolean>,
    currentTabId: String,
    currentWebViewGeneration: Int,
    currentPageUrl: String?,
  ): Boolean {
    val bound = pendingPermission ?: return false
    pendingPermission = null

    val currentHost = BrowserSiteCompatibilityPolicy.extractRawHost(currentPageUrl).orEmpty()
    val stillValidContext =
      bound.tabId == currentTabId &&
        bound.webViewGeneration == currentWebViewGeneration &&
        isSecureWebOrigin(bound.request.origin) &&
        (currentHost.isEmpty() || currentHost == bound.originHost)

    if (!stillValidContext) {
      runCatching { bound.request.deny() }
      return false
    }

    val grantedResources = ArrayList<String>()
    for (resource in bound.request.resources) {
      when (resource) {
        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
          val ok =
            grantResults[Manifest.permission.CAMERA] == true ||
              ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
              PackageManager.PERMISSION_GRANTED
          if (ok) grantedResources.add(resource)
        }
        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {
          val ok =
            grantResults[Manifest.permission.RECORD_AUDIO] == true ||
              ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
              PackageManager.PERMISSION_GRANTED
          if (ok) grantedResources.add(resource)
        }
      }
    }

    return if (grantedResources.isNotEmpty()) {
      runCatching { bound.request.grant(grantedResources.toTypedArray()) }.isSuccess
    } else {
      runCatching { bound.request.deny() }
      false
    }
  }

  fun cancelMatchingRequest(request: PermissionRequest?) {
    val bound = pendingPermission ?: return
    if (request == null || bound.request === request) {
      pendingPermission = null
      runCatching { bound.request.deny() }
    }
  }

  fun onGeolocationPrompt(
    context: Context,
    origin: String?,
    callback: GeolocationPermissions.Callback?,
    tabId: String,
    webViewGeneration: Int,
  ): Boolean {
    if (origin.isNullOrBlank() || callback == null) return false
    if (!isSecureWebOrigin(origin)) {
      runCatching { callback.invoke(origin, false, false) }
      return false
    }
    if (pendingGeolocation != null) {
      runCatching { callback.invoke(origin, false, false) }
      return false
    }
    val hasLoc =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (!hasLoc) {
      runCatching { callback.invoke(origin, false, false) }
      return false
    }
    pendingGeolocation =
      BoundGeoRequest(
        origin = origin,
        callback = callback,
        tabId = tabId,
        webViewGeneration = webViewGeneration,
      )
    return true
  }

  fun resolvePendingGeolocation(
    allow: Boolean,
    currentTabId: String,
    currentWebViewGeneration: Int,
  ) {
    val bound = pendingGeolocation ?: return
    pendingGeolocation = null
    val valid = bound.tabId == currentTabId && bound.webViewGeneration == currentWebViewGeneration
    runCatching { bound.callback.invoke(bound.origin, allow && valid, false) }
  }

  fun registerFileChooser(callback: ValueCallback<Array<Uri>>?): Boolean {
    if (callback == null) return false
    if (pendingFileChooser != null) {
      // Do not clobber an unresolved chooser; fail closed on the duplicate request.
      runCatching { callback.onReceiveValue(null) }
      return false
    }
    pendingFileChooser = callback
    return true
  }

  fun completeFileChooser(uris: Array<Uri>?) {
    val cb = pendingFileChooser ?: return
    pendingFileChooser = null
    runCatching { cb.onReceiveValue(uris) }
  }

  fun onOriginNavigated(newUrl: String?) {
    val newHost = BrowserSiteCompatibilityPolicy.extractRawHost(newUrl).orEmpty()
    val boundPerm = pendingPermission
    if (boundPerm != null && newHost.isNotEmpty() && newHost != boundPerm.originHost) {
      pendingPermission = null
      runCatching { boundPerm.request.deny() }
    }
    val boundGeo = pendingGeolocation
    if (boundGeo != null) {
      val geoHost = BrowserSiteCompatibilityPolicy.extractRawHost(boundGeo.origin).orEmpty()
      if (newHost.isNotEmpty() && newHost != geoHost) {
        pendingGeolocation = null
        runCatching { boundGeo.callback.invoke(boundGeo.origin, false, false) }
      }
    }
  }

  fun cancelAll() {
    val boundPerm = pendingPermission
    pendingPermission = null
    if (boundPerm != null) {
      runCatching { boundPerm.request.deny() }
    }
    val boundGeo = pendingGeolocation
    pendingGeolocation = null
    if (boundGeo != null) {
      runCatching { boundGeo.callback.invoke(boundGeo.origin, false, false) }
    }
    val chooser = pendingFileChooser
    pendingFileChooser = null
    if (chooser != null) {
      runCatching { chooser.onReceiveValue(null) }
    }
  }
}
