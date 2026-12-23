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
  val detailMessage: String,
)

/**
 * Checks honestly whether the embedded arm64-v8a Node.js 20+ runtime and JNI bridge
 * are compiled into this APK, extracts the bundled wa-toolkit JS source into private
 * app storage, and invokes nativeStartNode() only when the real runtime exists.
 */
object WhatsAppNodeBridge {
  private const val ASSET_ROOT = "wa-toolkit"
  private const val NODE_LIB_NAME = "libnode.so"
  private const val BRIDGE_LIB_NAME = "libwanodebridge.so"
  private const val BRIDGE_LOAD_NAME = "wa_node_bridge"

  private val started = AtomicBoolean(false)
  @Volatile private var bridgeLoaded = false

  fun inspectRuntime(context: Context): RuntimeCheckResult {
    val nativeDir = File(context.applicationInfo.nativeLibraryDir ?: "")
    val hasLibNode = File(nativeDir, NODE_LIB_NAME).exists()
    val hasBridge = File(nativeDir, BRIDGE_LIB_NAME).exists()
    val hasAssets =
      runCatching {
        val list = context.assets.list(ASSET_ROOT).orEmpty()
        list.contains("android-entry.js") && list.contains("src")
      }.getOrDefault(false)
    val hasNodeModules =
      runCatching {
        context.assets.list("$ASSET_ROOT/node_modules")?.isNotEmpty() == true
      }.getOrDefault(false)

    val available = hasLibNode && hasBridge && hasAssets && hasNodeModules
    val message =
      when {
        available -> "Embedded Node.js runtime and wa-toolkit ready."
        !hasLibNode || !hasBridge ->
          "Embedded Node.js 20+ arm64-v8a binary (libnode.so) and JNI bridge are not bundled in this build yet. See docs/WHATSAPP_RUNTIME_SETUP.md."
        !hasNodeModules ->
          "wa-toolkit JavaScript dependencies (node_modules) are not bundled yet. Run npm install --omit=dev --omit=optional inside app/src/main/assets/wa-toolkit."
        else -> "wa-toolkit engine assets are missing from the APK."
      }

    return RuntimeCheckResult(
      available = available,
      hasLibNode = hasLibNode,
      hasJniBridge = hasBridge,
      hasToolkitAssets = hasAssets,
      hasNodeModules = hasNodeModules,
      detailMessage = message,
    )
  }

  fun extractToolkitAssetsIfNeeded(context: Context): File {
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    val marker = File(layout.configDir, "engine_extracted_v1")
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

  fun launchIfAvailable(context: Context, port: Int, apiKey: String): Pair<Boolean, String> {
    val check = inspectRuntime(context)
    if (!check.available) {
      return false to check.detailMessage
    }
    if (!started.compareAndSet(false, true)) {
      return true to "Embedded Node.js engine already running."
    }
    return try {
      if (!bridgeLoaded) {
        System.loadLibrary("node")
        System.loadLibrary(BRIDGE_LOAD_NAME)
        bridgeLoaded = true
      }
      val entryScript = extractToolkitAssetsIfNeeded(context)
      val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
      val tmpDir = File(context.cacheDir, "wa_tmp").apply { mkdirs() }
      val worker =
        Thread(
          {
            try {
              nativeStartNode(
                entryScript = entryScript.absolutePath,
                dataDir = layout.rootDir.absolutePath,
                port = port,
                apiKey = apiKey,
                tmpDir = tmpDir.absolutePath,
              )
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
