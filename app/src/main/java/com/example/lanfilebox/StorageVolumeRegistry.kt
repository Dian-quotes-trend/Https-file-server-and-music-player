package com.example.lanfilebox

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.DeviceStats
import com.example.ServerPreferences
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class StorageVolumeType {
  INTERNAL,
  SD_CARD,
  USB_OTG,
}

data class StorageVolumeInfo(
  val id: String,
  val label: String,
  val type: StorageVolumeType,
  val rootDir: File,
  val mountState: String,
  val isRemovable: Boolean,
  val writable: Boolean,
  val totalBytes: Long,
  val freeBytes: Long,
  val usedBytes: Long,
  val usedPercent: Int,
)

object StorageVolumeRegistry {
  const val INTERNAL_ID = "internal"
  private const val TAG = "StorageVolumeRegistry"
  private val SKIPPED_STORAGE_NAMES =
    setOf("self", "emulated", "knox-emulated", "enc_emulated", "sdcard0", "runtime")

  private val _volumesState = MutableStateFlow<List<StorageVolumeInfo>>(emptyList())
  val volumesState: StateFlow<List<StorageVolumeInfo>> = _volumesState.asStateFlow()

  private val mainHandler = Handler(Looper.getMainLooper())
  private val lock = Any()
  @Volatile private var receiverRegistered = false
  @Volatile private var mediaReceiver: BroadcastReceiver? = null
  @Volatile private var testVolumesOverride: List<StorageVolumeInfo>? = null

  fun init(context: Context) {
    val appCtx = context.applicationContext
    registerHotPlugReceiver(appCtx)
    refresh(appCtx)
  }

  private fun registerHotPlugReceiver(appCtx: Context) {
    synchronized(lock) {
      if (receiverRegistered) return
      val receiver =
        object : BroadcastReceiver() {
          override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action.orEmpty()
            Log.i(TAG, "Storage broadcast received: $action")
            refresh(appCtx)
            if (
              action == UsbManager.ACTION_USB_DEVICE_ATTACHED ||
                action == Intent.ACTION_MEDIA_MOUNTED
            ) {
              // Some OEMs finish mounting FAT32/exFAT partitions 1-3s after attach.
              mainHandler.postDelayed({ refresh(appCtx) }, 1_200L)
              mainHandler.postDelayed({ refresh(appCtx) }, 3_000L)
            }
          }
        }
      runCatching {
        val mediaFilter = IntentFilter().apply {
          addAction(Intent.ACTION_MEDIA_MOUNTED)
          addAction(Intent.ACTION_MEDIA_UNMOUNTED)
          addAction(Intent.ACTION_MEDIA_EJECT)
          addAction(Intent.ACTION_MEDIA_REMOVED)
          addAction(Intent.ACTION_MEDIA_BAD_REMOVAL)
          addDataScheme("file")
        }
        ContextCompat.registerReceiver(
          appCtx,
          receiver,
          mediaFilter,
          ContextCompat.RECEIVER_EXPORTED,
        )
        val usbFilter = IntentFilter().apply {
          addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
          addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
          appCtx,
          receiver,
          usbFilter,
          ContextCompat.RECEIVER_EXPORTED,
        )
        mediaReceiver = receiver
        receiverRegistered = true
      }.onFailure { err ->
        Log.w(TAG, "Failed to register storage hot-plug receiver", err)
      }
    }
  }

  fun refresh(context: Context, configuredInternalRoot: File? = null): List<StorageVolumeInfo> {
    testVolumesOverride?.let { override ->
      _volumesState.value = override
      return override
    }
    val appCtx = context.applicationContext
    val internalRoot = configuredInternalRoot ?: ServerPreferences(appCtx).getRootDirectory()
    val detected = ArrayList<StorageVolumeInfo>()
    val seenCanonical = LinkedHashSet<String>()

    // 1. Always register the configured internal root as "internal".
    val internalCanon = safeCanonicalPath(internalRoot)
    if (internalCanon != null) {
      seenCanonical.add(internalCanon)
      detected.add(
        buildVolumeInfo(
          id = INTERNAL_ID,
          label = "Internal Storage",
          type = StorageVolumeType.INTERNAL,
          dir = internalRoot.canonicalFile,
          mountState = Environment.MEDIA_MOUNTED,
          isRemovable = false,
        ),
      )
    }

    // 2. Discover via StorageManager.storageVolumes (API 24+).
    val sm = appCtx.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
    val vols = runCatching { sm?.storageVolumes.orEmpty() }.getOrDefault(emptyList())
    for (vol in vols) {
      if (vol.isPrimary) continue
      val state = runCatching { vol.state }.getOrDefault("")
      if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) {
        continue
      }
      val dir = extractVolumeDirectory(vol) ?: continue
      val canon = safeCanonicalPath(dir) ?: continue
      if (!seenCanonical.add(canon)) continue
      if (!dir.exists() || !dir.isDirectory || !dir.canRead()) continue

      val rawDesc = runCatching { vol.getDescription(appCtx) }.getOrNull().orEmpty().trim()
      val volType = classifyVolumeType(rawDesc, dir.name, vol.isRemovable)
      val label =
        rawDesc.ifBlank {
          if (volType == StorageVolumeType.USB_OTG) "USB Drive (${dir.name})" else "SD Card (${dir.name})"
        }
      val id = buildStableDriveId(volType, runCatching { vol.uuid }.getOrNull(), dir.name)
      detected.add(
        buildVolumeInfo(
          id = uniqueDriveId(id, detected),
          label = label,
          type = volType,
          dir = dir.canonicalFile,
          mountState = state,
          isRemovable = vol.isRemovable,
        ),
      )
    }

    // 3. Fallback via getExternalFilesDirs(null) parent derivation (handles some OEM SD/OTG mounts).
    val primaryExtCanon = runCatching { Environment.getExternalStorageDirectory().canonicalPath }.getOrNull()
    val appExtDirs = runCatching { appCtx.getExternalFilesDirs(null) }.getOrNull().orEmpty()
    for ((idx, extFile) in appExtDirs.withIndex()) {
      // Index 0 is always primary internal storage; never re-list it as a removable drive.
      if (idx == 0) continue
      val root = deriveVolumeRootFromAppDir(extFile) ?: continue
      val canon = safeCanonicalPath(root) ?: continue
      if (primaryExtCanon != null && canon == primaryExtCanon) continue
      if (runCatching { Environment.isExternalStorageEmulated(root) }.getOrDefault(false)) continue
      if (!seenCanonical.add(canon)) continue
      if (!root.exists() || !root.isDirectory || !root.canRead()) continue
      val volType = classifyVolumeType("", root.name, isRemovable = true)
      val label =
        if (volType == StorageVolumeType.USB_OTG) "USB Drive (${root.name})" else "SD Card (${root.name})"
      val id = buildStableDriveId(volType, null, root.name)
      detected.add(
        buildVolumeInfo(
          id = uniqueDriveId(id, detected),
          label = label,
          type = volType,
          dir = root.canonicalFile,
          mountState = Environment.MEDIA_MOUNTED,
          isRemovable = true,
        ),
      )
    }

    // 4. Safe fallback scan of /storage for mounted removable partitions (e.g., OTG disks on some phones).
    val storageRoot = File("/storage")
    val children = runCatching { storageRoot.listFiles() }.getOrNull().orEmpty()
    for (child in children) {
      val name = child.name
      if (name in SKIPPED_STORAGE_NAMES || name.startsWith(".")) continue
      if (!child.exists() || !child.isDirectory || !child.canRead()) continue
      val canon = safeCanonicalPath(child) ?: continue
      if (!seenCanonical.add(canon)) continue
      val volType = classifyVolumeType("", name, isRemovable = true)
      val label =
        if (volType == StorageVolumeType.USB_OTG) "USB Drive ($name)" else "Removable ($name)"
      val id = buildStableDriveId(volType, null, name)
      detected.add(
        buildVolumeInfo(
          id = uniqueDriveId(id, detected),
          label = label,
          type = volType,
          dir = child.canonicalFile,
          mountState = Environment.MEDIA_MOUNTED,
          isRemovable = true,
        ),
      )
    }

    _volumesState.value = detected
    return detected
  }

  fun getVolume(
    driveIdRaw: String?,
    context: Context,
    internalRootDir: File? = null,
  ): StorageVolumeInfo? {
    val cleanId = driveIdRaw?.trim()?.lowercase(Locale.US).orEmpty()
    val effectiveId = cleanId.ifEmpty { INTERNAL_ID }
    val current = _volumesState.value.ifEmpty { refresh(context, internalRootDir) }
    val match = current.firstOrNull { it.id.equals(effectiveId, ignoreCase = true) }
    if (match != null) return match
    // Retry once in case a drive was just attached.
    return refresh(context, internalRootDir).firstOrNull { it.id.equals(effectiveId, ignoreCase = true) }
  }

  fun resolveSafeTarget(volume: StorageVolumeInfo, relPath: String): File? {
    val canonicalRoot = runCatching { volume.rootDir.canonicalFile }.getOrNull() ?: return null
    val cleaned = relPath.trim().replace('\\', '/').removePrefix("/")
    val candidate = if (cleaned.isEmpty()) canonicalRoot else File(canonicalRoot, cleaned)
    val canonicalTarget = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
    val rootPath = canonicalRoot.path
    val targetPath = canonicalTarget.path
    return if (targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)) {
      canonicalTarget
    } else {
      null
    }
  }

  fun toDrivesJson(context: Context, internalRootDir: File? = null): String {
    val list = refresh(context, internalRootDir)
    val arr = JSONArray()
    for (v in list) {
      arr.put(toVolumeJson(v))
    }
    return JSONObject()
      .put("ok", true)
      .put("defaultDrive", INTERNAL_ID)
      .put("drives", arr)
      .toString()
  }

  fun toVolumeJson(v: StorageVolumeInfo): JSONObject {
    return JSONObject()
      .put("id", v.id)
      .put("label", v.label)
      .put("type", v.type.name)
      .put("mountState", v.mountState)
      .put("isRemovable", v.isRemovable)
      .put("writable", v.writable)
      .put("totalBytes", v.totalBytes)
      .put("freeBytes", v.freeBytes)
      .put("usedBytes", v.usedBytes)
      .put("usedPercent", v.usedPercent)
      .put("totalLabel", DeviceStats.formatBytes(v.totalBytes))
      .put("freeLabel", DeviceStats.formatBytes(v.freeBytes))
      .put("usedLabel", DeviceStats.formatBytes(v.usedBytes))
  }

  private fun buildVolumeInfo(
    id: String,
    label: String,
    type: StorageVolumeType,
    dir: File,
    mountState: String,
    isRemovable: Boolean,
  ): StorageVolumeInfo {
    var total = 0L
    var free = 0L
    runCatching {
      val stat = StatFs(dir.absolutePath)
      total = stat.totalBytes.coerceAtLeast(0L)
      free = stat.availableBytes.coerceAtLeast(0L)
    }
    val used = (total - free).coerceAtLeast(0L)
    val pct = if (total > 0L) ((used * 100L) / total).toInt().coerceIn(0, 100) else 0
    val writable =
      mountState != Environment.MEDIA_MOUNTED_READ_ONLY && dir.exists() && dir.canWrite()
    return StorageVolumeInfo(
      id = id,
      label = label,
      type = type,
      rootDir = dir,
      mountState = mountState,
      isRemovable = isRemovable,
      writable = writable,
      totalBytes = total,
      freeBytes = free,
      usedBytes = used,
      usedPercent = pct,
    )
  }

  private fun extractVolumeDirectory(volume: StorageVolume): File? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      return runCatching { volume.directory }.getOrNull()
    }
    return runCatching {
      val method = volume.javaClass.getMethod("getPath")
      val path = method.invoke(volume) as? String
      if (!path.isNullOrBlank()) File(path) else null
    }.getOrNull()
  }

  private fun deriveVolumeRootFromAppDir(appFilesDir: File?): File? {
    if (appFilesDir == null) return null
    val norm = appFilesDir.absolutePath.replace('\\', '/')
    val marker = "/Android/data/"
    val idx = norm.indexOf(marker)
    if (idx <= 0) return null
    return File(norm.substring(0, idx))
  }

  private fun classifyVolumeType(desc: String, dirName: String, isRemovable: Boolean): StorageVolumeType {
    if (!isRemovable) return StorageVolumeType.INTERNAL
    val combined = "$desc $dirName".lowercase(Locale.US)
    return if (
      combined.contains("usb") ||
        combined.contains("otg") ||
        combined.contains("flash") ||
        combined.contains("mass") ||
        combined.contains("disk") ||
        combined.contains("thumb")
    ) {
      StorageVolumeType.USB_OTG
    } else {
      StorageVolumeType.SD_CARD
    }
  }

  private fun buildStableDriveId(type: StorageVolumeType, uuid: String?, dirName: String): String {
    val prefix = if (type == StorageVolumeType.USB_OTG) "usb" else "sd"
    val raw = (uuid?.takeIf { it.isNotBlank() } ?: dirName).lowercase(Locale.US)
    val slug = raw.replace(Regex("[^a-z0-9]+"), "-").trim('-').take(24).ifEmpty { "vol" }
    return "$prefix-$slug"
  }

  private fun uniqueDriveId(base: String, existing: List<StorageVolumeInfo>): String {
    if (existing.none { it.id == base }) return base
    var idx = 2
    while (existing.any { it.id == "$base-$idx" }) {
      idx++
    }
    return "$base-$idx"
  }

  private fun safeCanonicalPath(file: File): String? {
    return runCatching { file.canonicalFile.path }.getOrNull()
  }

  fun setTestVolumes(volumes: List<StorageVolumeInfo>?) {
    testVolumesOverride = volumes
    if (volumes != null) {
      _volumesState.value = volumes
    }
  }

  fun resetForTest() {
    testVolumesOverride = null
    _volumesState.value = emptyList()
  }
}
