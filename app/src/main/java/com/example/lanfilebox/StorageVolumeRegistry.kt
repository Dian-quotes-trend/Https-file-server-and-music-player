package com.example.lanfilebox

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.DocumentsContract
import android.system.Os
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
  val readable: Boolean = true,
  val accessHint: String = "",
  val treeUri: String? = null,
  val hasSafGrant: Boolean = false,
  val accessSource: String = "file",
) {
  val freePercent: Int
    get() = if (totalBytes > 0L) ((freeBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
}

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
                action == Intent.ACTION_MEDIA_MOUNTED ||
                action == Intent.ACTION_MEDIA_CHECKING ||
                action == Intent.ACTION_MEDIA_SCANNER_FINISHED
            ) {
              // Some OEMs finish mounting FAT32/exFAT partitions 0.6s-4s after attach.
              mainHandler.postDelayed({ refresh(appCtx) }, 600L)
              mainHandler.postDelayed({ refresh(appCtx) }, 1_800L)
              mainHandler.postDelayed({ refresh(appCtx) }, 4_000L)
            } else if (
              action == UsbManager.ACTION_USB_DEVICE_DETACHED ||
                action == Intent.ACTION_MEDIA_REMOVED ||
                action == Intent.ACTION_MEDIA_UNMOUNTED ||
                action == Intent.ACTION_MEDIA_EJECT ||
                action == Intent.ACTION_MEDIA_BAD_REMOVAL
            ) {
              mainHandler.postDelayed({ refresh(appCtx) }, 600L)
            }
          }
        }
      runCatching {
        val mediaFilter = IntentFilter().apply {
          addAction(Intent.ACTION_MEDIA_MOUNTED)
          addAction(Intent.ACTION_MEDIA_CHECKING)
          addAction(Intent.ACTION_MEDIA_SCANNER_FINISHED)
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

  /**
   * Immediately refreshes volumes and schedules short follow-up probes to catch slow OEM mounts.
   */
  fun reprobeDrives(context: Context, configuredInternalRoot: File? = null): List<StorageVolumeInfo> {
    val appCtx = context.applicationContext
    val immediate = refresh(appCtx, configuredInternalRoot)
    mainHandler.postDelayed({ refresh(appCtx, configuredInternalRoot) }, 600L)
    mainHandler.postDelayed({ refresh(appCtx, configuredInternalRoot) }, 1_800L)
    return immediate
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

    val allFilesGranted = hasAllFilesAccess(appCtx)
    val safGrants = SafDriveManager.getValidGrants(appCtx)
    val matchedGrantUris = HashSet<String>()

    fun matchGrant(driveId: String, uuid: String?, dirName: String?): SafDriveGrant? {
      val cleanUuid = uuid?.trim().orEmpty()
      val cleanDir = dirName?.trim().orEmpty()
      return safGrants.firstOrNull { g ->
        g.driveId.equals(driveId, ignoreCase = true) ||
          (cleanUuid.isNotEmpty() && g.uuid.equals(cleanUuid, ignoreCase = true)) ||
          (cleanDir.isNotEmpty() && g.uuid.equals(cleanDir, ignoreCase = true))
      }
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
      val uuid = runCatching { vol.uuid }.getOrNull()
      val rawDesc = runCatching { vol.getDescription(appCtx) }.getOrNull().orEmpty().trim()
      val dir = extractVolumeDirectory(vol) ?: probeVolumeDirByUuid(uuid)
      val canon = dir?.let { safeCanonicalPath(it) }
      if (canon != null && !seenCanonical.add(canon)) continue

      val volType = classifyVolumeType(rawDesc, dir?.name ?: uuid.orEmpty(), vol.isRemovable)
      val label =
        rawDesc.ifBlank {
          val suffix = dir?.name ?: uuid ?: "external"
          if (volType == StorageVolumeType.USB_OTG) "USB Drive ($suffix)" else "SD Card ($suffix)"
        }
      val id = buildStableDriveId(volType, uuid, dir?.name ?: label)
      val fileReadable = dir != null && isDirReadable(dir)
      val matchedGrant = matchGrant(id, uuid, dir?.name)
      if (matchedGrant != null) {
        matchedGrantUris.add(matchedGrant.treeUri)
      }
      val readable = fileReadable || matchedGrant != null
      val accessSource = if (fileReadable) "file" else if (matchedGrant != null) "saf" else "file"
      val hint =
        when {
          readable -> ""
          dir == null -> "Tap 'Grant Drive Access' and select this drive in Android Files to read/write it."
          else -> "Tap 'Grant Drive Access' and select this drive in Android Files to read/write it."
        }
      val resolvedDir = dir?.canonicalFile ?: File("/storage", uuid ?: "external")
      detected.add(
        buildVolumeInfo(
          id = uniqueDriveId(id, detected),
          label = label,
          type = volType,
          dir = resolvedDir,
          mountState = state,
          isRemovable = vol.isRemovable,
          readable = readable,
          accessHint = hint,
          treeUri = matchedGrant?.treeUri,
          hasSafGrant = matchedGrant != null,
          accessSource = accessSource,
          safWritable = matchedGrant?.writable == true,
          context = appCtx,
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
      if (!root.exists() || !root.isDirectory) continue
      val fileReadable = isDirReadable(root)
      val volType = classifyVolumeType("", root.name, isRemovable = true)
      val label =
        if (volType == StorageVolumeType.USB_OTG) "USB Drive (${root.name})" else "SD Card (${root.name})"
      val id = buildStableDriveId(volType, null, root.name)
      val matchedGrant = matchGrant(id, null, root.name)
      if (matchedGrant != null) {
        matchedGrantUris.add(matchedGrant.treeUri)
      }
      val readable = fileReadable || matchedGrant != null
      val accessSource = if (fileReadable) "file" else if (matchedGrant != null) "saf" else "file"
      val hint =
        if (readable) "" else "Tap 'Grant Drive Access' and select this drive in Android Files to read/write it."
      detected.add(
        buildVolumeInfo(
          id = uniqueDriveId(id, detected),
          label = label,
          type = volType,
          dir = root.canonicalFile,
          mountState = Environment.MEDIA_MOUNTED,
          isRemovable = true,
          readable = readable,
          accessHint = hint,
          treeUri = matchedGrant?.treeUri,
          hasSafGrant = matchedGrant != null,
          accessSource = accessSource,
          safWritable = matchedGrant?.writable == true,
          context = appCtx,
        ),
      )
    }

    // 4. Safe fallback scan of /storage and /mnt/media_rw for mounted removable partitions.
    for (scanBase in listOf(File("/storage"), File("/mnt/media_rw"))) {
      val isMediaRw = scanBase.path.startsWith("/mnt/media_rw")
      val children = runCatching { scanBase.listFiles() }.getOrNull().orEmpty()
      for (child in children) {
        val name = child.name
        if (name in SKIPPED_STORAGE_NAMES || name.startsWith(".")) continue
        if (!child.exists() || !child.isDirectory) continue
        val fileReadable = isDirReadable(child)
        val volType = classifyVolumeType("", name, isRemovable = true)
        val id = buildStableDriveId(volType, null, name)
        val matchedGrant = matchGrant(id, null, name)
        if (isMediaRw && !fileReadable && matchedGrant == null) continue
        val canon = safeCanonicalPath(child) ?: continue
        if (!seenCanonical.add(canon)) continue
        if (matchedGrant != null) {
          matchedGrantUris.add(matchedGrant.treeUri)
        }
        val readable = fileReadable || matchedGrant != null
        val accessSource = if (fileReadable) "file" else if (matchedGrant != null) "saf" else "file"
        val label =
          if (volType == StorageVolumeType.USB_OTG) "USB Drive ($name)" else "Removable ($name)"
        val hint =
          if (readable) "" else "Tap 'Grant Drive Access' and select this drive in Android Files to read/write it."
        detected.add(
          buildVolumeInfo(
            id = uniqueDriveId(id, detected),
            label = label,
            type = volType,
            dir = child.canonicalFile,
            mountState = Environment.MEDIA_MOUNTED,
            isRemovable = true,
            readable = readable,
            accessHint = hint,
            treeUri = matchedGrant?.treeUri,
            hasSafGrant = matchedGrant != null,
            accessSource = accessSource,
            safWritable = matchedGrant?.writable == true,
            context = appCtx,
          ),
        )
      }
    }

    // 4.5 Surface any persisted SAF grants not matched to a raw StorageManager/filesystem entry.
    for (grant in safGrants) {
      if (grant.treeUri in matchedGrantUris) continue
      val volType = classifyVolumeType(grant.label, grant.uuid.ifBlank { grant.driveId }, isRemovable = true)
      val id = uniqueDriveId(grant.driveId.ifBlank { buildStableDriveId(volType, grant.uuid.ifBlank { null }, grant.label) }, detected)
      val reachable =
        runCatching { SafDriveManager.isTreeUriReachable(appCtx, Uri.parse(grant.treeUri)) }
          .getOrDefault(false)
      val (safTotal, safFree) =
        if (reachable) querySafStatVfs(appCtx, Uri.parse(grant.treeUri)) else (0L to 0L)
      val safUsed = (safTotal - safFree).coerceAtLeast(0L)
      val safUsedPct =
        if (safTotal > 0L) ((safUsed * 100L) / safTotal).toInt().coerceIn(0, 100) else 0
      detected.add(
        StorageVolumeInfo(
          id = id,
          label = grant.label.ifBlank { if (grant.uuid.isNotBlank()) "USB Drive (${grant.uuid})" else "External Drive" },
          type = volType,
          rootDir = File("/storage", grant.uuid.ifBlank { id }),
          mountState = if (reachable) Environment.MEDIA_MOUNTED else "detached",
          isRemovable = true,
          writable = reachable && grant.writable,
          totalBytes = safTotal,
          freeBytes = safFree,
          usedBytes = safUsed,
          usedPercent = safUsedPct,
          readable = reachable,
          accessHint =
            if (reachable) ""
            else "Drive unplugged — reconnect USB/SD to auto-restore access",
          treeUri = grant.treeUri,
          hasSafGrant = true,
          accessSource = "saf",
        ),
      )
    }

    // 5. Honest UsbManager check: if a USB Mass Storage device is plugged in but no file path mounted yet, surface it.
    val attachedUsb = detectAttachedUsbMassStorageNames(appCtx)
    val hasAnyUsb = detected.any { it.type == StorageVolumeType.USB_OTG }
    if (attachedUsb.isNotEmpty() && !hasAnyUsb) {
      for (usbName in attachedUsb) {
        val id = uniqueDriveId(buildStableDriveId(StorageVolumeType.USB_OTG, null, usbName), detected)
        detected.add(
          StorageVolumeInfo(
            id = id,
            label = usbName,
            type = StorageVolumeType.USB_OTG,
            rootDir = File("/storage", "usb-pending"),
            mountState = "attached",
            isRemovable = true,
            writable = false,
            totalBytes = 0L,
            freeBytes = 0L,
            usedBytes = 0L,
            usedPercent = 0,
            readable = false,
            accessHint =
              if (!allFilesGranted) {
                "Tap 'Grant Drive Access' to pick it in Android Files, or wait a moment for mounting."
              } else {
                "Tap 'Grant Drive Access' to pick it in Android Files, or wait a few seconds for mounting."
              },
          ),
        )
      }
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
    if (match != null && match.readable) return match
    // Retry once in case a drive was just attached or All Files Access was just granted.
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
      .put("allFilesAccessGranted", hasAllFilesAccess(context))
      .put("usbMassStorageCount", detectAttachedUsbMassStorageNames(context).size)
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
      .put("readable", v.readable)
      .put("writable", v.writable)
      .put("hasSafGrant", v.hasSafGrant)
      .put("accessSource", v.accessSource)
      .put("accessHint", v.accessHint)
      .put("totalBytes", v.totalBytes)
      .put("freeBytes", v.freeBytes)
      .put("usedBytes", v.usedBytes)
      .put("usedPercent", v.usedPercent)
      .put("freePercent", v.freePercent)
      .put("totalLabel", DeviceStats.formatBytes(v.totalBytes))
      .put("freeLabel", DeviceStats.formatBytes(v.freeBytes))
      .put("usedLabel", DeviceStats.formatBytes(v.usedBytes))
  }

  private fun hasAllFilesAccess(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
    } else {
      true
    }
  }

  private fun isDirReadable(dir: File): Boolean {
    if (!dir.exists() || !dir.isDirectory) return false
    if (runCatching { dir.listFiles() != null }.getOrDefault(false)) return true
    return runCatching { dir.canRead() }.getOrDefault(false)
  }

  private fun probeVolumeDirByUuid(uuid: String?): File? {
    val clean = uuid?.trim().orEmpty()
    if (clean.isEmpty()) return null
    val candidates = listOf(File("/storage", clean), File("/mnt/media_rw", clean), File("/mnt/usb", clean))
    return candidates.firstOrNull { it.exists() && it.isDirectory }
  }

  private fun detectAttachedUsbMassStorageNames(context: Context): List<String> {
    return runCatching {
      val usb = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
      val out = ArrayList<String>()
      for (device in usb.deviceList.values) {
        if (isMassStorageDevice(device)) {
          val name =
            listOfNotNull(
              runCatching { device.productName }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() },
              runCatching { device.manufacturerName }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() },
            ).joinToString(" ").ifBlank { "USB Storage (${device.deviceId})" }
          out.add(name)
        }
      }
      out
    }.getOrDefault(emptyList())
  }

  private fun isMassStorageDevice(device: UsbDevice): Boolean {
    if (device.deviceClass == UsbConstants.USB_CLASS_MASS_STORAGE) return true
    val count = runCatching { device.interfaceCount }.getOrDefault(0)
    for (i in 0 until count) {
      val iface = runCatching { device.getInterface(i) }.getOrNull() ?: continue
      if (iface.interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE) return true
    }
    return false
  }

  private fun buildVolumeInfo(
    id: String,
    label: String,
    type: StorageVolumeType,
    dir: File,
    mountState: String,
    isRemovable: Boolean,
    readable: Boolean = true,
    accessHint: String = "",
    treeUri: String? = null,
    hasSafGrant: Boolean = false,
    accessSource: String = "file",
    safWritable: Boolean = false,
    context: Context? = null,
  ): StorageVolumeInfo {
    var total = 0L
    var free = 0L
    runCatching {
      val stat = StatFs(dir.absolutePath)
      total = stat.totalBytes.coerceAtLeast(0L)
      free = stat.availableBytes.coerceAtLeast(0L)
    }
    if (total <= 0L && context != null && hasSafGrant && !treeUri.isNullOrBlank()) {
      val (safTotal, safFree) = querySafStatVfs(context, Uri.parse(treeUri))
      if (safTotal > 0L) {
        total = safTotal
        free = safFree
      }
    }
    val used = (total - free).coerceAtLeast(0L)
    val pct = if (total > 0L) ((used * 100L) / total).toInt().coerceIn(0, 100) else 0
    val fileWritable =
      readable && mountState != Environment.MEDIA_MOUNTED_READ_ONLY && dir.exists() && dir.canWrite()
    val writable = fileWritable || (hasSafGrant && safWritable)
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
      readable = readable,
      accessHint = accessHint,
      treeUri = treeUri,
      hasSafGrant = hasSafGrant,
      accessSource = accessSource,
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

  private fun querySafStatVfs(context: Context, treeUri: Uri): Pair<Long, Long> {
    return runCatching {
      val docId = DocumentsContract.getTreeDocumentId(treeUri)
      val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
      context.contentResolver.openFileDescriptor(docUri, "r")?.use { pfd ->
        val vfs = Os.fstatvfs(pfd.fileDescriptor)
        val total = (vfs.f_blocks * vfs.f_frsize).coerceAtLeast(0L)
        val avail = (vfs.f_bavail * vfs.f_frsize).coerceAtLeast(0L)
        total to avail
      } ?: (0L to 0L)
    }.getOrDefault(0L to 0L)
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
