package com.example.lanfilebox.whatsapp

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

data class RuntimeCheckResult(
  val available: Boolean,
  val hasLibNode: Boolean,
  val hasJniBridge: Boolean,
  val hasToolkitAssets: Boolean,
  val hasNodeModules: Boolean,
  val hasBundledNativeLibs: Boolean,
  val hasPrivateNativeLibs: Boolean,
  val detailMessage: String,
)

/**
 * Checks honestly whether the embedded arm64-v8a Node.js 20+ runtime and JNI bridge
 * are installed (either bundled in APK nativeLibraryDir or verified inside private
 * files/whatsapp/runtime/), extracts the bundled wa-toolkit JS source into private
 * app storage, and invokes nativeStartNode() only when the real runtime exists.
 */
object WhatsAppNodeBridge {
  private const val ASSET_ROOT = "wa-toolkit"
  private const val NODE_LIB_NAME = "libnode.so"
  private const val BRIDGE_LIB_NAME = "libwa_node_bridge.so"
  private const val BRIDGE_LOAD_NAME = "wa_node_bridge"

  private val started = AtomicBoolean(false)
  private val nodeProcessLaunched = AtomicBoolean(false)
  @Volatile private var bridgeLoaded = false

  fun inspectRuntime(context: Context): RuntimeCheckResult {
    val nativeDir = File(context.applicationInfo.nativeLibraryDir ?: "")
    val bundledLibNode = File(nativeDir, NODE_LIB_NAME).exists()
    val bundledBridge = File(nativeDir, BRIDGE_LIB_NAME).exists()
    val hasBundled = bundledLibNode && bundledBridge

    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    val privateLibNode = findLibraryInDir(layout.runtimeDir, NODE_LIB_NAME) != null
    val privateBridge = findLibraryInDir(layout.runtimeDir, BRIDGE_LIB_NAME) != null
    val hasPrivate = privateLibNode && privateBridge

    val hasLibNode = bundledLibNode || privateLibNode
    val hasBridge = bundledBridge || privateBridge

    val hasAssets =
      runCatching {
        val list = context.assets.list(ASSET_ROOT).orEmpty()
        (list.contains("android-entry.js") && list.contains("src")) ||
          File(layout.engineDir, "android-entry.js").exists()
      }.getOrDefault(false)
    val hasAssetModules =
      runCatching {
        context.assets.list("$ASSET_ROOT/node_modules")?.isNotEmpty() == true
      }.getOrDefault(false)
    val hasPrivateModules =
      File(layout.engineDir, "node_modules/@whiskeysockets/baileys").exists()
    val hasNodeModules = hasAssetModules || hasPrivateModules

    val isApi29Plus = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q
    val nativeReady = if (isApi29Plus) hasBundled else (hasLibNode && hasBridge)
    val available = nativeReady && hasAssets && hasNodeModules
    val message =
      when {
        hasBundled && hasAssets && hasNodeModules -> "Embedded Node.js runtime and wa-toolkit ready."
        hasPrivate && !hasBundled && isApi29Plus ->
          "Android 10+ requires libnode.so and libwa_node_bridge.so packaged inside the APK (W^X blocks loading downloaded .so files). Install a runtime-enabled APK release."
        hasPrivate && hasAssets && hasNodeModules ->
          "Runtime package installed in private storage."
        hasBundled && !hasNodeModules ->
          "Native Node.js runtime is packaged in this APK. Tap Install to download wa-toolkit JavaScript dependencies."
        !hasLibNode || !hasBridge ->
          if (isApi29Plus) {
            "This APK does not package the arm64-v8a Node.js runtime (libnode.so + libwa_node_bridge.so). Install a runtime-enabled APK built after publishing wa-runtime-*."
          } else {
            "Install the local WhatsApp runtime (libnode.so + JNI bridge) to enable WhatsApp connectivity on this device."
          }
        else -> "wa-toolkit engine assets are missing."
      }

    return RuntimeCheckResult(
      available = available,
      hasLibNode = hasLibNode,
      hasJniBridge = hasBridge,
      hasToolkitAssets = hasAssets,
      hasNodeModules = hasNodeModules,
      hasBundledNativeLibs = hasBundled,
      hasPrivateNativeLibs = hasPrivate,
      detailMessage = message,
    )
  }

  private fun findLibraryInDir(dir: File, fileName: String): File? {
    if (!dir.exists()) return null
    return dir.walkTopDown().firstOrNull { it.isFile && it.name == fileName }
  }

  fun extractToolkitAssetsIfNeeded(context: Context): File {
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    val marker = File(layout.configDir, "engine_extracted_v2")
    if (!marker.exists() || !File(layout.engineDir, "android-entry.js").exists()) {
      copyAssetFolder(context, ASSET_ROOT, layout.engineDir)
      marker.writeText("ok")
    }
    return File(layout.engineDir, "android-entry.js")
  }

  private fun copyAssetFolder(context: Context, assetPath: String, destDir: File) {
    val children = context.assets.list(assetPath).orEmpty()
    if (children.isEmpty()) {
      destDir.parentFile?.mkdirs()
      context.assets.open(assetPath).use { input ->
        FileOutputStream(destDir).use { output ->
          input.copyTo(output)
        }
      }
      return
    }
    destDir.mkdirs()
    for (child in children) {
      copyAssetFolder(context, "$assetPath/$child", File(destDir, child))
    }
  }

  fun isEngineThreadActive(): Boolean = started.get()

  fun isNodeProcessLaunched(): Boolean = nodeProcessLaunched.get()

  fun launchIfAvailable(context: Context, port: Int, apiKey: String): Pair<Boolean, String> {
    val check = inspectRuntime(context)
    if (!check.available) {
      return false to check.detailMessage
    }
    // node::Start() in libnode.so (V8/libuv) can only execute once per OS process.
    // On restart after pause, resume the already-running loopback engine instead.
    if (nodeProcessLaunched.get()) {
      val (code, _) = WhatsAppApiClient.resumeEngine(context)
      return if (code in 200..299) {
        true to "Resumed local WhatsApp engine on 127.0.0.1:$port"
      } else {
        false to "Embedded Node.js runtime was already started in this session and could not be resumed (HTTP $code). Force-stop and reopen the app to restart."
      }
    }
    if (!started.compareAndSet(false, true)) {
      return true to "Embedded Node.js engine already running."
    }
    if (!check.hasBundledNativeLibs) {
      started.set(false)
      return false to "Native libraries must be packaged inside the APK native library directory (lib/arm64-v8a/) to load safely via System.loadLibrary()."
    }
    return try {
      if (!bridgeLoaded) {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir ?: "")
        if (File(nativeDir, "libc++_shared.so").exists()) {
          System.loadLibrary("c++_shared")
        }
        System.loadLibrary("node")
        System.loadLibrary(BRIDGE_LOAD_NAME)
        bridgeLoaded = true
      }
      val entryScript = extractToolkitAssetsIfNeeded(context)
      val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
      val tmpDir = File(context.cacheDir, "wa_tmp").apply { mkdirs() }
      nodeProcessLaunched.set(true)
      val worker =
        Thread(
          {
            var exitCode = -1
            try {
              exitCode =
                nativeStartNode(
                  entryScript = entryScript.absolutePath,
                  dataDir = layout.rootDir.absolutePath,
                  port = port,
                  apiKey = apiKey,
                  tmpDir = tmpDir.absolutePath,
                )
              if (exitCode != 0) {
                android.util.Log.e("WaNodeBridge", "Embedded Node.js exited with non-zero code $exitCode")
                WhatsAppApiClient.updateEngineState {
                  it.copy(
                    engineState = "error",
                    lastError = "Embedded Node.js exited with code $exitCode.",
                  )
                }
                WhatsAppEngineManager.syncRuntimeStatusFromService(
                  "error",
                  "Embedded Node.js exited with code $exitCode.",
                )
              }
            } finally {
              started.set(false)
            }
          },
          "wa-node-runtime",
        )
      worker.isDaemon = true
      worker.start()
      true to "Embedded Node.js engine starting on 127.0.0.1:$port"
    } catch (t: Throwable) {
      started.set(false)
      nodeProcessLaunched.set(false)
      false to "Failed to start embedded Node.js runtime: ${t.message ?: t.javaClass.simpleName}"
    }
  }

  private external fun nativeStartNode(
    entryScript: String,
    dataDir: String,
    port: Int,
    apiKey: String,
    tmpDir: String,
  ): Int
}
