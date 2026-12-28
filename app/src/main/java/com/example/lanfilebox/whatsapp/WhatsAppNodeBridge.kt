package com.example.lanfilebox.whatsapp

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

data class NativeLibLocation(
  val libraryName: String,
  val found: Boolean,
  val source: String,
  val abi: String = "",
  val storedUncompressed: Boolean? = null,
) {
  fun describe(): String =
    when {
      !found -> "$libraryName=missing"
      source == "nativeLibraryDir" -> "$libraryName=nativeLibraryDir"
      storedUncompressed == true -> "$libraryName=$source (STORED)"
      storedUncompressed == false -> "$libraryName=$source (DEFLATED)"
      else -> "$libraryName=$source"
    }
}

data class RuntimeCheckResult(
  val available: Boolean,
  val hasLibNode: Boolean,
  val hasJniBridge: Boolean,
  val hasToolkitAssets: Boolean,
  val hasNodeModules: Boolean,
  val hasBundledNativeLibs: Boolean,
  val hasPrivateNativeLibs: Boolean,
  val detailMessage: String,
  val hasLibCppShared: Boolean = false,
  val libNodeLocation: String = "",
  val jniBridgeLocation: String = "",
  val libCppLocation: String = "",
  val nativeLibDiagnostics: String = "",
)

private data class BundledLibrariesReport(
  val libNode: NativeLibLocation,
  val jniBridge: NativeLibLocation,
  val libCppShared: NativeLibLocation,
  val hasBundledPair: Boolean,
  val resolvedAbi: String,
  val diagnosticsSummary: String,
)

/**
 * Checks honestly whether the embedded arm64-v8a Node.js 20+ runtime and JNI bridge
 * are installed (extracted in APK nativeLibraryDir, packaged inside base/split APK
 * zip entries when extractNativeLibs="false", or verified inside private
 * files/whatsapp/runtime/), extracts the bundled wa-toolkit JS source into private
 * app storage, and invokes nativeStartNode() only when the real runtime exists.
 */
object WhatsAppNodeBridge {
  private const val TAG = "WaNodeBridge"
  private const val ASSET_ROOT = "wa-toolkit"
  private const val NODE_LIB_NAME = "libnode.so"
  private const val BRIDGE_LIB_NAME = "libwa_node_bridge.so"
  private const val LIBCPP_LIB_NAME = "libc++_shared.so"
  private const val BRIDGE_LOAD_NAME = "wa_node_bridge"

  private val started = AtomicBoolean(false)
  private val nodeProcessLaunched = AtomicBoolean(false)
  @Volatile private var bridgeLoaded = false

  // Injectable override strictly for deterministic JVM/Robolectric unit tests.
  @Volatile internal var testSupportedAbisOverride: Array<String>? = null

  private data class ApkLibHit(
    val abi: String,
    val apkName: String,
    val entryName: String,
    val storedUncompressed: Boolean,
  )

  private fun locateBundledLibraries(context: Context): BundledLibrariesReport {
    val appInfo = context.applicationInfo
    val nativeDir = appInfo.nativeLibraryDir?.takeIf { it.isNotBlank() }?.let { File(it) }
    val supportedAbis =
      (testSupportedAbisOverride ?: Build.SUPPORTED_ABIS ?: emptyArray())
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val apkPaths =
      buildList {
        appInfo.sourceDir?.takeIf { it.isNotBlank() }?.let(::add)
        appInfo.splitSourceDirs?.forEach { splitPath ->
          if (!splitPath.isNullOrBlank()) add(splitPath)
        }
      }.distinct()

    val targetNames = listOf(NODE_LIB_NAME, BRIDGE_LIB_NAME, LIBCPP_LIB_NAME)
    val resolved = LinkedHashMap<String, NativeLibLocation>(targetNames.size)

    // 1. Check extracted files inside applicationInfo.nativeLibraryDir first.
    if (nativeDir != null) {
      for (name in targetNames) {
        val candidate = File(nativeDir, name)
        if (candidate.isFile) {
          resolved[name] =
            NativeLibLocation(
              libraryName = name,
              found = true,
              source = "nativeLibraryDir",
            )
        }
      }
    }

    // 2. For any library not extracted on disk (e.g. extractNativeLibs="false"),
    //    scan base APK sourceDir and splitSourceDirs in supported ABI priority order.
    val remaining = targetNames.filter { it !in resolved }
    if (remaining.isNotEmpty() && supportedAbis.isNotEmpty() && apkPaths.isNotEmpty()) {
      val supportedAbiSet = supportedAbis.toHashSet()
      val remainingSet = remaining.toHashSet()
      val hitsByLib = HashMap<String, MutableList<ApkLibHit>>()

      for (apkPath in apkPaths) {
        val apkFile = File(apkPath)
        if (!apkFile.isFile) continue
        runCatching {
          ZipFile(apkFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
              val entry = entries.nextElement()
              if (entry.isDirectory) continue
              val name = entry.name
              if (!name.startsWith("lib/")) continue
              val parts = name.split('/')
              if (parts.size != 3) continue
              val abi = parts[1]
              val libName = parts[2]
              if (abi !in supportedAbiSet || libName !in remainingSet) continue
              hitsByLib.getOrPut(libName) { mutableListOf() }.add(
                ApkLibHit(
                  abi = abi,
                  apkName = apkFile.name,
                  entryName = name,
                  storedUncompressed = entry.method == ZipEntry.STORED,
                )
              )
            }
          }
        }.onFailure { err ->
          Log.w(TAG, "Unable to inspect APK archive '$apkPath': ${err.message}")
        }
      }

      for (libName in remaining) {
        val hits = hitsByLib[libName].orEmpty()
        var chosen: ApkLibHit? = null
        for (abi in supportedAbis) {
          chosen = hits.firstOrNull { it.abi == abi }
          if (chosen != null) break
        }
        if (chosen != null) {
          resolved[libName] =
            NativeLibLocation(
              libraryName = libName,
              found = true,
              source = "apk:${chosen.apkName}!${chosen.entryName}",
              abi = chosen.abi,
              storedUncompressed = chosen.storedUncompressed,
            )
        }
      }
    }

    for (name in targetNames) {
      if (name !in resolved) {
        resolved[name] = NativeLibLocation(libraryName = name, found = false, source = "missing")
      }
    }

    val nodeLoc = resolved.getValue(NODE_LIB_NAME)
    val bridgeLoc = resolved.getValue(BRIDGE_LIB_NAME)
    val cppLoc = resolved.getValue(LIBCPP_LIB_NAME)
    val abiCompatible =
      nodeLoc.abi.isEmpty() || bridgeLoc.abi.isEmpty() || nodeLoc.abi == bridgeLoc.abi
    val hasBundledPair = nodeLoc.found && bridgeLoc.found && abiCompatible
    val resolvedAbi = nodeLoc.abi.ifEmpty { bridgeLoc.abi }
    val diagnostics =
      buildString {
        append(listOf(nodeLoc, bridgeLoc, cppLoc).joinToString(", ") { it.describe() })
        if (nodeLoc.found && bridgeLoc.found && !abiCompatible) {
          append(" [ABI_MISMATCH: node=${nodeLoc.abi}, bridge=${bridgeLoc.abi}]")
        }
      }

    return BundledLibrariesReport(
      libNode = nodeLoc,
      jniBridge = bridgeLoc,
      libCppShared = cppLoc,
      hasBundledPair = hasBundledPair,
      resolvedAbi = resolvedAbi,
      diagnosticsSummary = diagnostics,
    )
  }

  fun inspectRuntime(context: Context): RuntimeCheckResult {
    val bundled = locateBundledLibraries(context)
    val bundledLibNode = bundled.libNode.found
    val bundledBridge = bundled.jniBridge.found
    val hasBundled = bundled.hasBundledPair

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

    val isApi29Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val nativeReady = if (isApi29Plus) hasBundled else (hasLibNode && hasBridge)
    val available = nativeReady && hasAssets && hasNodeModules
    val diag = bundled.diagnosticsSummary
    val message =
      when {
        hasBundled && hasAssets && hasNodeModules ->
          "Embedded Node.js runtime and wa-toolkit ready. ($diag)"
        hasPrivate && !hasBundled && isApi29Plus ->
          "Android 10+ requires libnode.so and libwa_node_bridge.so packaged inside the APK (W^X blocks loading downloaded .so files). Install a runtime-enabled APK release. ($diag)"
        hasPrivate && hasAssets && hasNodeModules ->
          "Runtime package installed in private storage."
        hasBundled && !hasNodeModules ->
          "Native Node.js runtime is packaged in this APK. Tap Install to download wa-toolkit JavaScript dependencies. ($diag)"
        bundledLibNode && bundledBridge && !hasBundled ->
          "Packaged libnode.so and libwa_node_bridge.so use mismatched ABIs. ($diag)"
        !hasLibNode || !hasBridge ->
          if (isApi29Plus) {
            "This APK does not package the arm64-v8a Node.js runtime (libnode.so + libwa_node_bridge.so). Install a runtime-enabled APK built after publishing wa-runtime-*. ($diag)"
          } else {
            "Install the local WhatsApp runtime (libnode.so + JNI bridge) to enable WhatsApp connectivity on this device. ($diag)"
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
      hasLibCppShared = bundled.libCppShared.found,
      libNodeLocation = bundled.libNode.describe(),
      jniBridgeLocation = bundled.jniBridge.describe(),
      libCppLocation = bundled.libCppShared.describe(),
      nativeLibDiagnostics = diag,
    )
  }

  private fun findLibraryInDir(dir: File, fileName: String): File? {
    if (!dir.exists()) return null
    return dir.walkTopDown().firstOrNull { it.isFile && it.name == fileName }
  }

  fun extractToolkitAssetsIfNeeded(context: Context): File {
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    val marker = File(layout.configDir, "engine_extracted_v13")
    val entryFile = File(layout.engineDir, "android-entry.js")
    val configFile = File(layout.engineDir, "src/config.js")
    if (!marker.exists() || !entryFile.exists() || !configFile.exists()) {
      copyAssetFolder(context, ASSET_ROOT, layout.engineDir)
      marker.writeText("ok")
    }
    return entryFile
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

  // Injectable override strictly for deterministic JVM/Robolectric unit tests.
  @Volatile internal var testNativeStartOverride: ((entryScript: String, dataDir: String, port: Int, apiKey: String, tmpDir: String) -> Int)? = null

  fun resetForTest() {
    started.set(false)
    nodeProcessLaunched.set(false)
    bridgeLoaded = false
    testSupportedAbisOverride = null
    testNativeStartOverride = null
  }

  fun launchIfAvailable(context: Context, port: Int, apiKey: String): Pair<Boolean, String> {
    val appCtx = context.applicationContext
    val check = inspectRuntime(appCtx)
    if (!check.available) {
      WhatsAppStartupDiagnostics.recordHandledFailure(appCtx, StartupStage.RUNTIME_INSPECT_OK, check.detailMessage)
      return false to check.detailMessage
    }
    WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.RUNTIME_INSPECT_OK, check.nativeLibDiagnostics)

    // node::Start() in libnode.so (V8/libuv) can only execute once per OS process.
    // On restart after pause, resume the already-running loopback engine instead.
    if (nodeProcessLaunched.get()) {
      var (code, _) = WhatsAppApiClient.resumeEngine(appCtx)
      if (code !in 200..299) {
        val (recCode, _) = WhatsAppApiClient.recoverEngine(appCtx)
        code = recCode
      }
      return if (code in 200..299) {
        WhatsAppStartupDiagnostics.markHealthy(appCtx)
        true to "Resumed local WhatsApp engine on 127.0.0.1:$port"
      } else {
        val originalJsErr = WhatsAppStartupDiagnostics.readJsLastErrorSummary(appCtx)
        val msg =
          if (originalJsErr.isNotBlank()) {
            "Embedded Node.js runtime was already started in this session and could not be resumed (HTTP $code). Force-stop and reopen the app to restart. Original JS error: $originalJsErr"
          } else {
            "Embedded Node.js runtime was already started in this session and could not be resumed (HTTP $code). Force-stop and reopen the app to restart."
          }
        WhatsAppStartupDiagnostics.recordHandledFailure(appCtx, StartupStage.JNI_START_NODE_RETURNED, msg)
        false to msg
      }
    }
    if (!started.compareAndSet(false, true)) {
      return true to "Embedded Node.js engine already running."
    }
    if (!check.hasBundledNativeLibs) {
      started.set(false)
      val msg = "Native libraries must be packaged inside the APK native library directory (lib/arm64-v8a/) to load safely via System.loadLibrary(). (${check.nativeLibDiagnostics})"
      WhatsAppStartupDiagnostics.recordHandledFailure(appCtx, StartupStage.RUNTIME_INSPECT_OK, msg)
      return false to msg
    }

    var currentStage = StartupStage.EXTRACT_ASSETS_OK
    return try {
      val entryScript = extractToolkitAssetsIfNeeded(appCtx)
      WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.EXTRACT_ASSETS_OK, entryScript.name)

      if (!bridgeLoaded) {
        val bundled = locateBundledLibraries(appCtx)
        Log.i(TAG, "Loading bundled WhatsApp native libs: ${bundled.diagnosticsSummary}")
        val libCppAbiOk =
          bundled.libCppShared.abi.isEmpty() ||
            bundled.resolvedAbi.isEmpty() ||
            bundled.libCppShared.abi == bundled.resolvedAbi
        if (bundled.libCppShared.found && libCppAbiOk) {
          currentStage = StartupStage.LOAD_LIBCPP_BEGIN
          WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.LOAD_LIBCPP_BEGIN, bundled.libCppShared.describe())
          System.loadLibrary("c++_shared")
          currentStage = StartupStage.LOAD_LIBCPP_OK
          WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.LOAD_LIBCPP_OK)
        }
        currentStage = StartupStage.LOAD_LIBNODE_BEGIN
        WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.LOAD_LIBNODE_BEGIN, bundled.libNode.describe())
        System.loadLibrary("node")
        currentStage = StartupStage.LOAD_LIBNODE_OK
        WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.LOAD_LIBNODE_OK)

        currentStage = StartupStage.LOAD_BRIDGE_BEGIN
        WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.LOAD_BRIDGE_BEGIN, bundled.jniBridge.describe())
        System.loadLibrary(BRIDGE_LOAD_NAME)
        currentStage = StartupStage.LOAD_BRIDGE_OK
        WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.LOAD_BRIDGE_OK)
        bridgeLoaded = true
      }

      val layout = WhatsAppKeystoreManager.ensureStorageLayout(appCtx)
      val tmpDir = File(appCtx.cacheDir, "wa_tmp").apply { mkdirs() }
      nodeProcessLaunched.set(true)
      val runnable =
        Runnable {
          try {
            WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.JNI_START_NODE_BEGIN, "port=$port")
            val exitCode =
              testNativeStartOverride?.invoke(
                entryScript.absolutePath,
                layout.rootDir.absolutePath,
                port,
                apiKey,
                tmpDir.absolutePath,
              ) ?: nativeStartNode(
                entryScript = entryScript.absolutePath,
                dataDir = layout.rootDir.absolutePath,
                port = port,
                apiKey = apiKey,
                tmpDir = tmpDir.absolutePath,
              )
            WhatsAppStartupDiagnostics.markStage(appCtx, StartupStage.JNI_START_NODE_RETURNED, "exitCode=$exitCode")
            if (exitCode != 0) {
              val jsErr = WhatsAppStartupDiagnostics.readJsLastErrorSummary(appCtx)
              val msg =
                if (jsErr.isNotBlank()) {
                  "Embedded Node.js exited with code $exitCode: $jsErr"
                } else {
                  "Embedded Node.js exited with code $exitCode."
                }
              Log.e(TAG, msg)
              WhatsAppStartupDiagnostics.recordHandledFailure(appCtx, StartupStage.JNI_START_NODE_RETURNED, msg)
              WhatsAppApiClient.updateEngineState {
                it.copy(engineState = "error", lastError = msg)
              }
              WhatsAppEngineManager.refreshCrashReportFromService(appCtx)
              WhatsAppEngineManager.syncRuntimeStatusFromService("error", msg)
            } else {
              WhatsAppStartupDiagnostics.markStopped(appCtx)
            }
          } catch (t: Throwable) {
            nodeProcessLaunched.set(false)
            val msg = "Embedded Node.js runtime threw ${t.javaClass.simpleName}: ${t.message ?: "no detail"}"
            Log.e(TAG, msg, t)
            WhatsAppStartupDiagnostics.recordHandledFailure(appCtx, StartupStage.JNI_START_NODE_BEGIN, msg, t)
            WhatsAppApiClient.updateEngineState {
              it.copy(engineState = "error", lastError = msg)
            }
            WhatsAppEngineManager.refreshCrashReportFromService(appCtx)
            WhatsAppEngineManager.syncRuntimeStatusFromService("error", msg)
          } finally {
            started.set(false)
          }
        }
      // Allocate a 4 MB stack for V8/TurboFan + Baileys ESM compilation inside ART.
      val worker = Thread(null, runnable, "wa-node-runtime", 4L * 1024L * 1024L)
      worker.isDaemon = true
      worker.start()
      true to "Embedded Node.js engine starting on 127.0.0.1:$port"
    } catch (t: Throwable) {
      started.set(false)
      nodeProcessLaunched.set(false)
      val msg = "Failed at ${currentStage.name}: ${t.javaClass.simpleName}: ${t.message ?: "unknown error"}"
      Log.e(TAG, msg, t)
      WhatsAppStartupDiagnostics.recordHandledFailure(appCtx, currentStage, msg, t)
      false to msg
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
