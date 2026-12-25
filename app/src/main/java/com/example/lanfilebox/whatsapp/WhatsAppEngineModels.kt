package com.example.lanfilebox.whatsapp

import org.json.JSONObject

/**
 * Persistent lifecycle & provisioning states for the self-installing local WhatsApp engine.
 */
enum class EngineInstallState {
  NOT_INSTALLED,
  CHECKING_DEVICE,
  DOWNLOADING_RUNTIME,
  DOWNLOADING_DEPENDENCIES,
  VERIFYING_DOWNLOADS,
  INSTALLING,
  VERIFYING_INSTALLATION,
  READY,
  STARTING,
  RUNNING,
  STOPPING,
  STOPPED,
  INSTALLATION_FAILED,
  RUNTIME_MISSING,
  UPDATE_AVAILABLE,
}

enum class ProvisionStepStatus {
  WAITING,
  ACTIVE,
  DONE,
  FAILED,
  SKIPPED,
}

data class ProvisionStep(
  val id: String,
  val label: String,
  val status: ProvisionStepStatus = ProvisionStepStatus.WAITING,
  val detail: String = "",
)

/**
 * Trusted versioned manifest describing a downloadable Node.js 20+ arm64-v8a runtime package
 * published through this project's GitHub Releases.
 */
data class RuntimeManifest(
  val runtimeVersion: String,
  val abi: String,
  val nodeVersion: String,
  val toolkitVersion: String,
  val downloadUrl: String,
  val archiveSizeBytes: Long,
  val sha256: String,
  val minAndroidSdk: Int,
  val dependenciesUrl: String = "",
  val dependenciesSizeBytes: Long = 0L,
  val dependenciesSha256: String = "",
  val releaseNotes: String = "",
) {
  fun nodeMajorVersion(): Int {
    val clean = nodeVersion.trim().removePrefix("v").removePrefix("V")
    return clean.substringBefore('.').toIntOrNull() ?: 0
  }

  fun toJson(): JSONObject =
    JSONObject()
      .put("runtimeVersion", runtimeVersion)
      .put("abi", abi)
      .put("nodeVersion", nodeVersion)
      .put("toolkitVersion", toolkitVersion)
      .put("downloadUrl", downloadUrl)
      .put("archiveSizeBytes", archiveSizeBytes)
      .put("sha256", sha256.lowercase())
      .put("minAndroidSdk", minAndroidSdk)
      .put("dependenciesUrl", dependenciesUrl)
      .put("dependenciesSizeBytes", dependenciesSizeBytes)
      .put("dependenciesSha256", dependenciesSha256.lowercase())
      .put("releaseNotes", releaseNotes)

  companion object {
    const val SUPPORTED_ABI = "arm64-v8a"
    const val MIN_NODE_MAJOR = 20

    fun parseAndValidate(jsonText: String): Result<RuntimeManifest> {
      return try {
        val obj = JSONObject(jsonText)
        val runtimeVersion = obj.optString("runtimeVersion", obj.optString("runtime_version", "")).trim()
        val abi = obj.optString("abi", "").trim()
        val nodeVersion = obj.optString("nodeVersion", obj.optString("node_version", "")).trim()
        val toolkitVersion = obj.optString("toolkitVersion", obj.optString("toolkit_version", "")).trim()
        val downloadUrl = obj.optString("downloadUrl", obj.optString("download_url", "")).trim()
        val archiveSize = obj.optLong("archiveSizeBytes", obj.optLong("archive_size", -1L))
        val sha256 = obj.optString("sha256", "").trim().lowercase()
        val minSdk = obj.optInt("minAndroidSdk", obj.optInt("min_android_sdk", 24))
        val depsUrl = obj.optString("dependenciesUrl", obj.optString("dependencies_url", "")).trim()
        val depsSize = obj.optLong("dependenciesSizeBytes", obj.optLong("dependencies_size", 0L))
        val depsSha = obj.optString("dependenciesSha256", obj.optString("dependencies_sha256", "")).trim().lowercase()
        val notes = obj.optString("releaseNotes", obj.optString("release_notes", "")).trim()

        if (runtimeVersion.isEmpty()) {
          return Result.failure(IllegalArgumentException("Manifest is missing runtimeVersion."))
        }
        if (abi != SUPPORTED_ABI) {
          return Result.failure(
            IllegalArgumentException("Manifest ABI '$abi' is unsupported. Only '$SUPPORTED_ABI' is supported.")
          )
        }
        val manifest =
          RuntimeManifest(
            runtimeVersion = runtimeVersion,
            abi = abi,
            nodeVersion = nodeVersion,
            toolkitVersion = toolkitVersion.ifBlank { "1.0.0" },
            downloadUrl = downloadUrl,
            archiveSizeBytes = archiveSize,
            sha256 = sha256,
            minAndroidSdk = minSdk,
            dependenciesUrl = depsUrl,
            dependenciesSizeBytes = depsSize.coerceAtLeast(0L),
            dependenciesSha256 = depsSha,
            releaseNotes = notes,
          )
        if (manifest.nodeMajorVersion() < MIN_NODE_MAJOR) {
          return Result.failure(
            IllegalArgumentException("Runtime Node.js version '$nodeVersion' is below required Node >= $MIN_NODE_MAJOR.")
          )
        }
        if (downloadUrl.isEmpty()) {
          return Result.failure(IllegalArgumentException("Manifest is missing downloadUrl."))
        }
        if (archiveSize <= 0L) {
          return Result.failure(IllegalArgumentException("Manifest archiveSizeBytes must be positive."))
        }
        if (!sha256.matches(Regex("^[0-9a-f]{64}$"))) {
          return Result.failure(IllegalArgumentException("Manifest sha256 must be a 64-character lowercase hex digest."))
        }
        if (depsUrl.isNotEmpty() && !depsSha.matches(Regex("^[0-9a-f]{64}$"))) {
          return Result.failure(IllegalArgumentException("Manifest dependenciesSha256 must be a valid 64-char hex digest."))
        }
        if (minSdk < 21 || minSdk > 40) {
          return Result.failure(IllegalArgumentException("Manifest minAndroidSdk '$minSdk' is invalid."))
        }
        Result.success(manifest)
      } catch (e: Exception) {
        Result.failure(IllegalArgumentException("Invalid runtime manifest JSON: ${e.message ?: "parse error"}"))
      }
    }
  }
}

data class InstalledRuntimeRecord(
  val runtimeVersion: String,
  val nodeVersion: String,
  val toolkitVersion: String,
  val abi: String,
  val sha256: String,
  val installedAtMs: Long,
  val sourceMode: String, // "bundled_apk" | "downloaded_private"
) {
  fun toJson(): JSONObject =
    JSONObject()
      .put("runtimeVersion", runtimeVersion)
      .put("nodeVersion", nodeVersion)
      .put("toolkitVersion", toolkitVersion)
      .put("abi", abi)
      .put("sha256", sha256)
      .put("installedAtMs", installedAtMs)
      .put("sourceMode", sourceMode)

  companion object {
    fun fromJson(obj: JSONObject?): InstalledRuntimeRecord? {
      obj ?: return null
      val ver = obj.optString("runtimeVersion", "")
      if (ver.isBlank()) return null
      return InstalledRuntimeRecord(
        runtimeVersion = ver,
        nodeVersion = obj.optString("nodeVersion", ""),
        toolkitVersion = obj.optString("toolkitVersion", "1.0.0"),
        abi = obj.optString("abi", RuntimeManifest.SUPPORTED_ABI),
        sha256 = obj.optString("sha256", ""),
        installedAtMs = obj.optLong("installedAtMs", 0L),
        sourceMode = obj.optString("sourceMode", "downloaded_private"),
      )
    }
  }
}

data class EngineHealthReport(
  val ok: Boolean,
  val checkedAtMs: Long,
  val loopbackPort: Int,
  val runtimePresent: Boolean,
  val depsPresent: Boolean,
  val bridgePresent: Boolean,
  val apiResponsive: Boolean,
  val nodeVersion: String,
  val toolkitVersion: String,
  val uptimeMs: Long,
  val detail: String,
  val connectionState: String = "unknown",
  val pairingState: String = "not_ready",
  val waitingForLink: Boolean = false,
  val reconnectAttempt: Int = 0,
  val baileysLastError: String = "",
  val lastPhase: String = "",
  val initError: String = "",
  val lastDisconnectSummary: String = "",
  val versionSummary: String = "",
  val versionErrorsSummary: String = "",
  val baileysLoaded: Boolean? = null,
  val moduleExportsSummary: String = "",
  val recentDiagSummary: String = "",
  val jsLastError: String = "",
  val jsTraceTail: String = "",
  val crashSummary: String = "",
  val apiInfoSummary: String = "",
  val statusHttpCode: Int = 0,
  val baileysHealthy: Boolean = false,
  val diagnosticReport: String = "",
) {
  fun toJson(): JSONObject =
    JSONObject()
      .put("ok", ok)
      .put("checkedAtMs", checkedAtMs)
      .put("loopbackPort", loopbackPort)
      .put("runtimePresent", runtimePresent)
      .put("depsPresent", depsPresent)
      .put("bridgePresent", bridgePresent)
      .put("apiResponsive", apiResponsive)
      .put("baileysHealthy", baileysHealthy)
      .put("nodeVersion", nodeVersion)
      .put("toolkitVersion", toolkitVersion)
      .put("uptimeMs", uptimeMs)
      .put("detail", detail)
      .put("connectionState", connectionState)
      .put("pairingState", pairingState)
      .put("waitingForLink", waitingForLink)
      .put("reconnectAttempt", reconnectAttempt)
      .put("lastError", baileysLastError)
      .put("lastPhase", lastPhase)
      .put("initError", initError)
      .put("lastDisconnect", lastDisconnectSummary)
      .put("versionSummary", versionSummary)
      .put("versionErrors", versionErrorsSummary)
      .put("baileysLoaded", baileysLoaded ?: JSONObject.NULL)
      .put("moduleExports", moduleExportsSummary)
      .put("recentDiag", recentDiagSummary)
      .put("jsLastError", jsLastError)
      .put("crashSummary", crashSummary)
      .put("apiInfoSummary", apiInfoSummary)
      .put("statusHttpCode", statusHttpCode)
      .put("diagnosticReport", diagnosticReport)
}

data class EngineManagerSnapshot(
  val state: EngineInstallState = EngineInstallState.NOT_INSTALLED,
  val progressPercent: Int = 0,
  val currentOperation: String = "",
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = 0L,
  val steps: List<ProvisionStep> = defaultSteps(),
  val deviceAbi: String = "",
  val abiSupported: Boolean = false,
  val freeStorageBytes: Long = 0L,
  val installedRuntime: InstalledRuntimeRecord? = null,
  val availableUpdate: RuntimeManifest? = null,
  val updateDismissedVersion: String = "",
  val errorCode: String = "",
  val errorMessage: String = "",
  val lastHealth: EngineHealthReport? = null,
  val canCancel: Boolean = false,
  val canRetry: Boolean = false,
  val runtimeWxNotice: String = "",
  val lastCrashReport: StartupCrashReport? = null,
) {
  fun isProvisioning(): Boolean =
    state == EngineInstallState.CHECKING_DEVICE ||
      state == EngineInstallState.DOWNLOADING_RUNTIME ||
      state == EngineInstallState.DOWNLOADING_DEPENDENCIES ||
      state == EngineInstallState.VERIFYING_DOWNLOADS ||
      state == EngineInstallState.INSTALLING ||
      state == EngineInstallState.VERIFYING_INSTALLATION

  fun isInstalledAndReady(): Boolean =
    installedRuntime != null &&
      state in setOf(
        EngineInstallState.READY,
        EngineInstallState.STARTING,
        EngineInstallState.RUNNING,
        EngineInstallState.STOPPING,
        EngineInstallState.STOPPED,
        EngineInstallState.UPDATE_AVAILABLE,
      )

  fun toJson(): JSONObject {
    val stepsArr = org.json.JSONArray()
    for (s in steps) {
      stepsArr.put(
        JSONObject()
          .put("id", s.id)
          .put("label", s.label)
          .put("status", s.status.name)
          .put("detail", s.detail)
      )
    }
    return JSONObject()
      .put("state", state.name)
      .put("progressPercent", progressPercent)
      .put("currentOperation", currentOperation)
      .put("downloadedBytes", downloadedBytes)
      .put("totalBytes", totalBytes)
      .put("steps", stepsArr)
      .put("deviceAbi", deviceAbi)
      .put("abiSupported", abiSupported)
      .put("freeStorageBytes", freeStorageBytes)
      .put("installedVersion", installedRuntime?.runtimeVersion.orEmpty())
      .put("nodeVersion", installedRuntime?.nodeVersion.orEmpty())
      .put("toolkitVersion", installedRuntime?.toolkitVersion ?: "1.0.0")
      .put("installedSource", installedRuntime?.sourceMode.orEmpty())
      .put("updateAvailable", availableUpdate != null && availableUpdate.runtimeVersion != updateDismissedVersion)
      .put("updateVersion", availableUpdate?.runtimeVersion.orEmpty())
      .put("updateNodeVersion", availableUpdate?.nodeVersion.orEmpty())
      .put("updateNotes", availableUpdate?.releaseNotes.orEmpty())
      .put("errorCode", errorCode)
      .put("errorMessage", errorMessage)
      .put("canCancel", canCancel)
      .put("canRetry", canRetry)
      .put("runtimeWxNotice", runtimeWxNotice)
      .put("lastHealthOk", lastHealth?.ok ?: false)
      .put("lastHealthApiResponsive", lastHealth?.apiResponsive ?: false)
      .put("lastHealthBaileysHealthy", lastHealth?.baileysHealthy ?: false)
      .put("lastHealthConnectionState", lastHealth?.connectionState.orEmpty())
      .put("lastHealthBaileysError", lastHealth?.baileysLastError.orEmpty())
      .put("lastHealthDetail", lastHealth?.detail.orEmpty())
      .put("lastHealthDiagnosticReport", lastHealth?.diagnosticReport.orEmpty())
      .put("uptimeMs", lastHealth?.uptimeMs ?: 0L)
      .put("lastCrashReport", lastCrashReport?.toJson() ?: JSONObject.NULL)
  }

  companion object {
    fun defaultSteps(): List<ProvisionStep> =
      listOf(
        ProvisionStep("runtime", "Runtime package"),
        ProvisionStep("deps", "Toolkit dependencies"),
        ProvisionStep("bridge", "Native bridge"),
        ProvisionStep("verify", "Final verification"),
      )
  }
}
