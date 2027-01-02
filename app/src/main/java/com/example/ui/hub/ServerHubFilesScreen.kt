package com.example.ui.hub

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AddToDrive
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ServerPreferences
import androidx.compose.foundation.layout.aspectRatio
import com.example.DeviceStats
import com.example.QrCodeGenerator
import com.example.lanfilebox.ExternalDriveTelemetryManager
import com.example.lanfilebox.HostAudioManager
import com.example.lanfilebox.RecycleBinManager
import com.example.lanfilebox.RecycleBinOpResult
import com.example.lanfilebox.RecycleBinSupport
import com.example.lanfilebox.SafDriveManager
import com.example.lanfilebox.ShareAccessManager
import com.example.lanfilebox.StorageBreakdownAnalyzer
import com.example.lanfilebox.StorageBreakdownSnapshot
import com.example.lanfilebox.StorageFileCategory
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.StorageVolumeType
import com.example.lanfilebox.ThumbnailManager
import com.example.lanfilebox.cloud.DriveAuthState
import com.example.lanfilebox.cloud.DriveConsentRequiredException
import com.example.lanfilebox.cloud.DriveFileEntry
import com.example.lanfilebox.cloud.GoogleDriveAuthManager
import com.example.lanfilebox.cloud.GoogleDriveClient
import com.example.lanfilebox.cloud.ProFeature
import com.example.lanfilebox.hub.BrowserPreferences
import com.example.lanfilebox.hub.FileFavoritesStore
import com.example.lanfilebox.hub.WifiDirectShareManager
import com.example.SignInActivity
import com.example.ui.ExternalDriveTelemetryPanel
import com.example.ui.ProLockBadge
import com.example.ui.mouseBackForwardNavigation
import com.example.ui.mouseDragToScrollGrid
import com.example.ui.mouseDragToScrollLazy
import com.example.ui.onMouseSecondaryClick
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class PendingTransferConflict(
  val prompt: StorageOperations.TransferConflictPrompt,
  val latch: CountDownLatch,
  val choice: AtomicReference<StorageOperations.TransferConflictAction>,
  val applyAllChoice: AtomicReference<StorageOperations.TransferConflictAction?>,
)

private enum class FilesCategoryFilter(val label: String) {
  ALL("All"),
  FAVORITES("Favorites"),
  RECENT("Recent"),
  FOLDERS("Folders"),
  IMAGES("Images"),
  VIDEOS("Videos"),
  AUDIO("Audio"),
  DOCS("Docs"),
  OTHER("Other"),
}

private enum class FilesSortMode(val label: String) {
  NAME("Name"),
  NEWEST("Newest"),
  LARGEST("Largest"),
}

private sealed interface FilesDialogState {
  data object NewFolder : FilesDialogState
  data class Rename(val entry: StorageOperations.FileEntry) : FilesDialogState
  data class DeleteConfirm(val paths: List<String>, val summary: String) : FilesDialogState
  data class Info(val entry: StorageOperations.FileEntry, val file: File?) : FilesDialogState
  data class ShareLink(val entry: StorageOperations.FileEntry, val url: String, val token: String) : FilesDialogState
  data class MoveOrCopy(val paths: List<String>, val isCopy: Boolean) : FilesDialogState
}

private sealed interface FilesOverlayState {
  data class ImageViewer(val items: List<Pair<StorageOperations.FileEntry, File>>, val initialIndex: Int) : FilesOverlayState
  data class VideoPlayer(val items: List<Pair<StorageOperations.FileEntry, File>>, val initialIndex: Int) : FilesOverlayState
  data class AudioPlayer(val items: List<Pair<StorageOperations.FileEntry, File>>, val initialIndex: Int) : FilesOverlayState
  data class PdfViewer(val entry: StorageOperations.FileEntry, val file: File) : FilesOverlayState
  data class ZipViewer(val entry: StorageOperations.FileEntry, val file: File) : FilesOverlayState
  data class TextReader(
    val entry: StorageOperations.FileEntry,
    val content: String,
    val file: File? = null,
    val startInEditMode: Boolean = false,
  ) : FilesOverlayState
  data class HtmlViewer(
    val entry: StorageOperations.FileEntry,
    val file: File,
    val html: String,
  ) : FilesOverlayState
  data class Inspector(val entry: StorageOperations.FileEntry, val file: File) : FilesOverlayState
}

/**
 * Native mobile-app Browse Files screen opened from the Server Hub.
 * Mirrors all Web UI file browser capabilities: drive switching, breadcrumbs, recursive search,
 * category filters, sorting, multi-select batch actions, new folder, zero-permission import,
 * inline image & text preview, rename, copy/move, delete, and temporary /s/<token> share links.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ServerHubFilesScreen(
  activeLanBaseUrl: String,
  initialRelativePath: String = "/",
  initialShowBreakdown: Boolean = false,
  isPro: Boolean = true,
  onRequirePro: ((ProFeature) -> Unit)? = null,
  onOpenWifiDirect: (() -> Unit)? = null,
  onBackToHub: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val prefs = remember(context) { ServerPreferences(context) }

  var signedInUser by remember {
    mutableStateOf(runCatching { Firebase.auth.currentUser }.getOrNull())
  }
  DisposableEffect(Unit) {
    val auth = runCatching { Firebase.auth }.getOrNull()
    if (auth == null) {
      onDispose {}
    } else {
      val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        signedInUser = firebaseAuth.currentUser
      }
      auth.addAuthStateListener(listener)
      onDispose { auth.removeAuthStateListener(listener) }
    }
  }
  val driveAuthState by GoogleDriveAuthManager.authState.collectAsStateWithLifecycle()

  var volumes by remember {
    mutableStateOf(
      runCatching { StorageVolumeRegistry.refresh(context, prefs.getRootDirectory()) }
        .getOrDefault(emptyList())
    )
  }
  var selectedDriveId by remember { mutableStateOf(StorageVolumeRegistry.INTERNAL_ID) }
  val isGoogleDriveMode = signedInUser != null && selectedDriveId == DRIVE_ID_GOOGLE_DRIVE
  val activeVolume: StorageVolumeInfo? =
    volumes.firstOrNull { it.id == selectedDriveId } ?: volumes.firstOrNull()
  val driveBenchmarks by ExternalDriveTelemetryManager.benchmarks.collectAsStateWithLifecycle()
  val driveHistory by ExternalDriveTelemetryManager.benchmarkHistory.collectAsStateWithLifecycle()
  val driveTemperatures by ExternalDriveTelemetryManager.temperatures.collectAsStateWithLifecycle()

  LaunchedEffect(activeVolume?.id, activeVolume?.readable) {
    val vol = activeVolume
    if (vol != null && vol.type != StorageVolumeType.INTERNAL && vol.readable) {
      withContext(Dispatchers.IO) {
        ExternalDriveTelemetryManager.ensureLoaded(context)
        ExternalDriveTelemetryManager.readDriveTemperature(context, vol)
      }
    }
  }
  val rootDir: File =
    remember(activeVolume, prefs) {
      activeVolume?.rootDir ?: prefs.getRootDirectory()
    }
  val safTreeUri: Uri? =
    remember(activeVolume, isGoogleDriveMode) {
      if (isGoogleDriveMode) null
      else {
        activeVolume
          ?.takeIf { it.hasSafGrant && it.accessSource == "saf" && !it.treeUri.isNullOrBlank() }
          ?.treeUri
          ?.let { Uri.parse(it) }
      }
    }
  val isDetachedVolume = !isGoogleDriveMode && activeVolume?.mountState == "detached"
  val isVolumeReadable =
    if (isGoogleDriveMode) driveAuthState is DriveAuthState.Connected
    else !isDetachedVolume && (activeVolume?.readable ?: true)
  val isVolumeWritable =
    if (isGoogleDriveMode) driveAuthState is DriveAuthState.Connected
    else !isDetachedVolume && isVolumeReadable && (activeVolume?.writable ?: true)

  var currentRelPath by remember { mutableStateOf(initialRelativePath.ifBlank { "/" }) }
  var driveFolderStack by remember {
    mutableStateOf(
      listOf(DriveFolderBreadcrumb(GoogleDriveClient.ROOT_FOLDER_ID, "My Drive")),
    )
  }
  val currentDriveFolderId = driveFolderStack.lastOrNull()?.id ?: GoogleDriveClient.ROOT_FOLDER_ID
  var driveEntriesMap by remember { mutableStateOf<Map<String, DriveFileEntry>>(emptyMap()) }
  var searchQuery by remember { mutableStateOf("") }
  var categoryFilter by remember { mutableStateOf(FilesCategoryFilter.ALL) }
  var sortMode by remember { mutableStateOf(FilesSortMode.NAME) }
  var isGridView by remember { mutableStateOf(false) }
  var showSortMenu by remember { mutableStateOf(false) }
  var showBreakdown by remember(initialShowBreakdown) { mutableStateOf(initialShowBreakdown) }
  var breakdownSnapshot by remember { mutableStateOf<StorageBreakdownSnapshot?>(null) }
  var isBreakdownScanning by remember { mutableStateOf(false) }
  var breakdownNonce by remember { mutableIntStateOf(0) }

  var rawEntries by remember { mutableStateOf<List<StorageOperations.FileEntry>>(emptyList()) }
  var favoritePaths by remember(context, selectedDriveId) {
    mutableStateOf(FileFavoritesStore.getFavorites(context, selectedDriveId))
  }
  var recentPaths by remember(context, selectedDriveId) {
    mutableStateOf(FileFavoritesStore.getRecentPaths(context, selectedDriveId))
  }
  var isLoading by remember { mutableStateOf(true) }
  var loadError by remember { mutableStateOf<String?>(null) }
  var refreshNonce by remember { mutableIntStateOf(0) }
  var noticeBanner by remember { mutableStateOf<String?>(null) }
  var isTransferring by remember { mutableStateOf(false) }
  var transferMessage by remember { mutableStateOf("") }
  var activeTransferProgress by remember { mutableStateOf<StorageOperations.TransferProgressUpdate?>(null) }
  var pendingConflict by remember { mutableStateOf<PendingTransferConflict?>(null) }
  var activeTransferResult by remember { mutableStateOf<StorageOperations.DetailedTransferResult?>(null) }

  var selectionMode by remember { mutableStateOf(false) }
  var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
  var activeDialog by remember { mutableStateOf<FilesDialogState?>(null) }
  var activeOverlay by remember { mutableStateOf<FilesOverlayState?>(null) }
  var showCleanupWizard by remember { mutableStateOf(false) }
  var showRecycleBin by remember { mutableStateOf(false) }
  var recycleBinEnabled by remember { mutableStateOf(prefs.isRecycleBinEnabled()) }
  var trashItemCount by remember { mutableIntStateOf(0) }
  var folderInput by remember { mutableStateOf("") }
  var renameInput by remember { mutableStateOf("") }

  val driveConsentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
      val next =
        GoogleDriveAuthManager.handleResolutionResult(
          context = context,
          resultCode = result.resultCode,
          data = result.data,
          emailHint = signedInUser?.email,
        )
      when (next) {
        is DriveAuthState.Connected -> {
          noticeBanner = "Google Drive connected."
          refreshNonce++
        }
        is DriveAuthState.Error -> {
          noticeBanner = next.message
        }
        else -> Unit
      }
    }

  LaunchedEffect(signedInUser?.uid) {
    val user = signedInUser
    if (user == null) {
      if (selectedDriveId == DRIVE_ID_GOOGLE_DRIVE) {
        selectedDriveId = StorageVolumeRegistry.INTERNAL_ID
        currentRelPath = "/"
        driveFolderStack = listOf(DriveFolderBreadcrumb(GoogleDriveClient.ROOT_FOLDER_ID, "My Drive"))
        driveEntriesMap = emptyMap()
      }
    } else if (driveAuthState is DriveAuthState.Disconnected) {
      GoogleDriveAuthManager.connectSilentlyOrPrepareResolution(context, user.email)
    }
  }

  LaunchedEffect(isGoogleDriveMode, driveAuthState, signedInUser?.uid) {
    val user = signedInUser
    val dState = driveAuthState
    if (
      isGoogleDriveMode &&
        user != null &&
        dState is DriveAuthState.NeedsConsent &&
        GoogleDriveAuthManager.shouldAutoPromptConsent(user.uid)
    ) {
      runCatching {
        driveConsentLauncher.launch(IntentSenderRequest.Builder(dState.pendingIntent).build())
      }
    }
  }

  fun resolveSafe(relPath: String): File? {
    val clean = relPath.trim().ifBlank { "/" }.removePrefix("/").replace('\\', '/')
    val canonRoot = runCatching { rootDir.canonicalFile }.getOrNull() ?: return null
    val candidate = if (clean.isEmpty()) canonRoot else File(canonRoot, clean)
    val canonTarget = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
    return if (canonTarget.path == canonRoot.path || canonTarget.path.startsWith(canonRoot.path + File.separator)) {
      canonTarget
    } else {
      null
    }
  }

  fun navigateUpOrBack() {
    when {
      selectionMode -> {
        selectionMode = false
        selectedPaths = emptySet()
      }
      searchQuery.isNotBlank() -> {
        searchQuery = ""
      }
      isGoogleDriveMode && driveFolderStack.size > 1 -> {
        driveFolderStack = driveFolderStack.dropLast(1)
      }
      !isGoogleDriveMode && currentRelPath != "/" -> {
        val parent = currentRelPath.trimEnd('/').substringBeforeLast('/', "")
        currentRelPath = if (parent.isEmpty()) "/" else parent
      }
      else -> onBackToHub()
    }
  }

  BackHandler { navigateUpOrBack() }

  val safGrantLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val uri = result.data?.data ?: return@rememberLauncherForActivityResult
      val flags = result.data?.flags ?: 0
      val saved = SafDriveManager.saveGrant(context, uri, activeVolume, flags)
      if (saved != null) {
        volumes =
          runCatching { StorageVolumeRegistry.refresh(context, prefs.getRootDirectory()) }
            .getOrDefault(volumes)
        selectedDriveId = saved.driveId
        currentRelPath = "/"
        noticeBanner = "Access granted for \"${saved.label}\"."
        refreshNonce++
      } else {
        noticeBanner = "Could not persist access for selected folder."
      }
    }

  val importLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isEmpty()) return@rememberLauncherForActivityResult
      if (isGoogleDriveMode) {
        isTransferring = true
        transferMessage = "Uploading ${uris.size} file(s) to Google Drive…"
        scope.launch {
          val (uploaded, lastErr) =
            GoogleDriveBrowserHelper.uploadMultipleUris(
              context = context,
              emailHint = signedInUser?.email,
              uris = uris,
              parentFolderId = currentDriveFolderId,
            )
          isTransferring = false
          noticeBanner =
            if (uploaded > 0) "Uploaded $uploaded file(s) to Google Drive."
            else lastErr ?: "Could not upload selected file(s) to Google Drive."
          refreshNonce++
        }
        return@rememberLauncherForActivityResult
      }
      if (!isVolumeWritable) {
        noticeBanner = "Selected drive is read-only or detached."
        return@rememberLauncherForActivityResult
      }
      val activeSafUri = safTreeUri
      val targetDir = resolveSafe(currentRelPath) ?: rootDir
      scope.launch {
        var imported = 0
        withContext(Dispatchers.IO) {
          for (uri in uris) {
            val displayName = resolveDocumentName(context, uri) ?: "import_${System.currentTimeMillis()}"
            val safeName = StorageOperations.sanitizeEntryName(displayName).ifBlank { "file_${System.currentTimeMillis()}" }
            runCatching {
              context.contentResolver.openInputStream(uri)?.use { input ->
                if (activeSafUri != null) {
                  if (SafDriveManager.writeFileFromStream(context, activeSafUri, currentRelPath, safeName, input) != null) {
                    imported++
                  }
                } else {
                  val dest = BrowserPreferences.deduplicateDownloadFile(targetDir, safeName)
                  FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                    output.flush()
                  }
                  imported++
                }
              }
            }
          }
        }
        noticeBanner = if (imported > 0) "Imported $imported file(s) to $currentRelPath" else "Could not import selected files."
        refreshNonce++
      }
    }

  LaunchedEffect(
    isGoogleDriveMode,
    currentDriveFolderId,
    driveAuthState,
    rootDir,
    safTreeUri,
    isVolumeReadable,
    currentRelPath,
    searchQuery,
    refreshNonce,
    categoryFilter,
    favoritePaths,
    recentPaths,
  ) {
    if (isGoogleDriveMode) {
      val dState = driveAuthState
      if (dState is DriveAuthState.Connecting) {
        isLoading = true
        loadError = null
        return@LaunchedEffect
      }
      if (dState !is DriveAuthState.Connected) {
        rawEntries = emptyList()
        driveEntriesMap = emptyMap()
        loadError = null
        isLoading = false
        return@LaunchedEffect
      }
      isLoading = true
      loadError = null
      val driveResult =
        GoogleDriveBrowserHelper.listEntries(
          context = context,
          emailHint = signedInUser?.email,
          folderId = currentDriveFolderId,
          query = searchQuery,
        )
      driveResult
        .onSuccess { items ->
          driveEntriesMap = items.associateBy { "${GoogleDriveClient.PATH_PREFIX}${it.id}" }
          rawEntries = items.map { it.toStorageFileEntry() }
          loadError = null
        }
        .onFailure { err ->
          rawEntries = emptyList()
          driveEntriesMap = emptyMap()
          loadError =
            if (err is DriveConsentRequiredException) null
            else err.localizedMessage ?: "Could not load Google Drive files."
        }
      isLoading = false
      return@LaunchedEffect
    }

    isLoading = true
    loadError = null
    val result =
      if (!isVolumeReadable) {
        Result.success(emptyList())
      } else {
        withContext(Dispatchers.IO) {
          runCatching {
            val activeSafUri = safTreeUri
            if (activeSafUri != null) {
              when (categoryFilter) {
                FilesCategoryFilter.FAVORITES ->
                  favoritePaths.mapNotNull { rel -> SafDriveManager.resolveFileEntry(context, activeSafUri, rel) }
                FilesCategoryFilter.RECENT ->
                  recentPaths.mapNotNull { rel ->
                    SafDriveManager.resolveFileEntry(context, activeSafUri, rel)?.takeIf { !it.isDirectory }
                  }
                else ->
                  SafDriveManager.listFileEntries(
                    context = context,
                    treeUri = activeSafUri,
                    relPathRaw = currentRelPath,
                    query = searchQuery,
                    dirsOnly = false,
                  )
              }
            } else {
              when (categoryFilter) {
                FilesCategoryFilter.FAVORITES ->
                  favoritePaths.mapNotNull { rel ->
                    val f = resolveSafe(rel) ?: return@mapNotNull null
                    if (!f.exists()) return@mapNotNull null
                    StorageOperations.toFileEntry(rootDir, f)
                  }
                FilesCategoryFilter.RECENT ->
                  recentPaths.mapNotNull { rel ->
                    val f = resolveSafe(rel) ?: return@mapNotNull null
                    if (!f.exists() || f.isDirectory) return@mapNotNull null
                    StorageOperations.toFileEntry(rootDir, f)
                  }
                else -> {
                  val dir = resolveSafe(currentRelPath) ?: rootDir
                  if (!dir.exists() && currentRelPath == "/Downloads") {
                    runCatching { dir.mkdirs() }
                  }
                  StorageOperations.listEntries(rootDir, dir, searchQuery, dirsOnly = false)
                }
              }
            }
          }
        }
      }
    result
      .onSuccess { loaded ->
        rawEntries = loaded
        loadError = null
      }
      .onFailure { err ->
        rawEntries = emptyList()
        loadError = err.message?.takeIf { it.isNotBlank() } ?: "Could not read files from this storage location."
      }
    trashItemCount =
      withContext(Dispatchers.IO) {
        RecycleBinManager.purgeExpired(volumes)
        RecycleBinManager.listTrashItems(volumes).size
      }
    isLoading = false
  }

  LaunchedEffect(noticeBanner) {
    if (noticeBanner != null) {
      kotlinx.coroutines.delay(3_200L)
      noticeBanner = null
    }
  }

  LaunchedEffect(showBreakdown, rootDir, safTreeUri, isVolumeReadable, currentRelPath, refreshNonce, breakdownNonce) {
    if (!showBreakdown || !isVolumeReadable) return@LaunchedEffect
    isBreakdownScanning = true
    val label =
      if (currentRelPath == "/") (activeVolume?.label ?: rootDir.name.ifBlank { "Storage" })
      else "${activeVolume?.label ?: rootDir.name}$currentRelPath"
    val activeSafUri = safTreeUri
    val scanned =
      withContext(Dispatchers.IO) {
        if (activeSafUri != null) {
          SafDriveManager.analyzeBreakdown(
            context = context,
            treeUri = activeSafUri,
            relPathRaw = currentRelPath,
            rootLabel = label,
            volumeFreeBytes = activeVolume?.freeBytes ?: 0L,
            volumeTotalBytes = activeVolume?.totalBytes ?: 0L,
          )
        } else {
          val targetDir = resolveSafe(currentRelPath) ?: rootDir
          StorageBreakdownAnalyzer.analyze(rootDir = targetDir, rootLabel = label)
        }
      }
    breakdownSnapshot = scanned
    isBreakdownScanning = false
  }

  val displayedEntries =
    remember(rawEntries, categoryFilter, sortMode, searchQuery) {
      val q = searchQuery.trim().lowercase(Locale.US)
      val filtered =
        rawEntries.filter { entry ->
          if (q.isNotEmpty() && !entry.name.lowercase(Locale.US).contains(q)) return@filter false
          when (categoryFilter) {
            FilesCategoryFilter.ALL,
            FilesCategoryFilter.FAVORITES,
            FilesCategoryFilter.RECENT -> true
            FilesCategoryFilter.FOLDERS -> entry.isDirectory
            FilesCategoryFilter.IMAGES -> entry.kind == "image"
            FilesCategoryFilter.VIDEOS -> entry.kind == "video"
            FilesCategoryFilter.AUDIO -> entry.kind == "audio"
            FilesCategoryFilter.DOCS ->
              entry.kind == "pdf" ||
                entry.kind == "doc" ||
                entry.kind == "code" ||
                entry.kind == "document" ||
                entry.kind == "text"
            FilesCategoryFilter.OTHER ->
              !entry.isDirectory &&
                (entry.kind == "image" ||
                  entry.kind == "archive" ||
                  entry.kind == "apk" ||
                  entry.kind == "file" ||
                  entry.kind == "other")
          }
        }
      if (categoryFilter == FilesCategoryFilter.RECENT) {
        filtered
      } else {
        when (sortMode) {
          FilesSortMode.NAME ->
            filtered.sortedWith(
              compareByDescending<StorageOperations.FileEntry> { it.isDirectory }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            )
          FilesSortMode.NEWEST ->
            filtered.sortedWith(
              compareByDescending<StorageOperations.FileEntry> { it.isDirectory }
                .thenByDescending { it.modified }
            )
          FilesSortMode.LARGEST ->
            filtered.sortedWith(
              compareByDescending<StorageOperations.FileEntry> { it.isDirectory }
                .thenByDescending { it.size }
            )
        }
      }
    }

  val pathSegments =
    remember(currentRelPath) {
      if (currentRelPath == "/") emptyList()
      else currentRelPath.trim('/').split('/').filter { it.isNotBlank() }
    }

  fun createShareLinkFor(entry: StorageOperations.FileEntry) {
    val share =
      ShareAccessManager.createShare(
        context = context,
        driveId = activeVolume?.id ?: StorageVolumeRegistry.INTERNAL_ID,
        relPath = entry.path,
        isDirectory = entry.isDirectory,
        expiresInMinutes = 60,
        maxUses = 0,
      )
    val base = activeLanBaseUrl.trimEnd('/')
    activeDialog =
      FilesDialogState.ShareLink(
        entry = entry,
        url = "$base/s/${share.token}",
        token = share.token,
      )
  }

  var draggedEntry by remember { mutableStateOf<StorageOperations.FileEntry?>(null) }
  var dragPointerInRoot by remember { mutableStateOf(Offset.Zero) }
  var dragMoveDistancePx by remember { mutableStateOf(0f) }
  var hoveredFolderPath by remember { mutableStateOf<String?>(null) }
  var rootBoxCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
  val folderBoundsMap = remember { mutableStateMapOf<String, Rect>() }

  LaunchedEffect(currentRelPath, selectedDriveId, isGridView) {
    folderBoundsMap.clear()
    draggedEntry = null
    hoveredFolderPath = null
  }

  fun runBrowseTransferWithProgress(
    isCopy: Boolean,
    paths: List<String>,
    srcVol: StorageVolumeInfo,
    dstVol: StorageVolumeInfo,
    destRel: String,
    clearSelectionAfter: Boolean = false,
  ) {
    if (paths.isEmpty()) return
    isTransferring = true
    transferMessage = "${if (isCopy) "Copying" else "Moving"} ${paths.size} item(s) to ${dstVol.label}..."
    val firstRel = paths.first()
    activeTransferProgress =
      StorageOperations.TransferProgressUpdate(
        isCopy = isCopy,
        currentFileName = firstRel.substringAfterLast('/').ifBlank { firstRel },
        currentSourcePath = "${srcVol.label}:$firstRel",
        currentDestPath = "${dstVol.label}:$destRel",
        currentItemIndex = 1,
        totalItems = paths.size,
        bytesTransferred = 0L,
        totalBytes = 0L,
        percent = 0,
      )
    val mainHandler = Handler(Looper.getMainLooper())
    val applyAllRef = AtomicReference<StorageOperations.TransferConflictAction?>(null)

    scope.launch {
      val result =
        withContext(Dispatchers.IO) {
          val srcIsSaf = srcVol.hasSafGrant && srcVol.accessSource == "saf"
          val dstIsSaf = dstVol.hasSafGrant && dstVol.accessSource == "saf"
          val progressCb: (StorageOperations.TransferProgressUpdate) -> Unit = { update ->
            mainHandler.post { activeTransferProgress = update }
          }
          val conflictCb: (StorageOperations.TransferConflictPrompt) -> StorageOperations.TransferConflictAction =
            cb@{ prompt ->
              applyAllRef.get()?.let { return@cb it }
              val latch = CountDownLatch(1)
              val choiceRef = AtomicReference(StorageOperations.TransferConflictAction.SKIP)
              val holder =
                PendingTransferConflict(
                  prompt = prompt,
                  latch = latch,
                  choice = choiceRef,
                  applyAllChoice = applyAllRef,
                )
              mainHandler.post { pendingConflict = holder }
              try {
                latch.await()
              } catch (_: InterruptedException) {
                choiceRef.set(StorageOperations.TransferConflictAction.CANCEL)
              }
              mainHandler.post { pendingConflict = null }
              choiceRef.get()
            }

          if (srcIsSaf || dstIsSaf) {
            SafDriveManager.transferTargetsDetailed(
              context = context,
              srcVol = srcVol,
              dstVol = dstVol,
              destDirRel = destRel,
              paths = paths,
              isCopy = isCopy,
              onProgress = progressCb,
              resolveConflict = conflictCb,
            )
          } else {
            val destDir = StorageVolumeRegistry.resolveSafeTarget(dstVol, destRel)
            StorageOperations.transferTargetsDetailed(
              sourceRootDir = srcVol.rootDir,
              destRootDir = dstVol.rootDir,
              resolveSourceSafe = { p -> StorageVolumeRegistry.resolveSafeTarget(srcVol, p) },
              destDir = destDir,
              paths = paths,
              sourceDriveId = srcVol.id,
              destDriveId = dstVol.id,
              sourceLabel = srcVol.label,
              destLabel = dstVol.label,
              isCopy = isCopy,
              onProgress = progressCb,
              resolveConflict = conflictCb,
            )
          }
        }
      isTransferring = false
      activeTransferProgress = null
      pendingConflict = null
      if (clearSelectionAfter) {
        selectionMode = false
        selectedPaths = emptySet()
      }
      noticeBanner = result.summaryMessage
      activeTransferResult = result
      refreshNonce++
    }
  }

  fun moveEntryToFolder(entry: StorageOperations.FileEntry, targetFolderPath: String) {
    if (targetFolderPath == entry.path || targetFolderPath.startsWith(entry.path.trimEnd('/') + "/")) {
      noticeBanner = "Cannot move \"${entry.name}\" into itself."
      return
    }
    val vol = activeVolume ?: return
    if (!isVolumeWritable || isGoogleDriveMode) return
    runBrowseTransferWithProgress(
      isCopy = false,
      paths = listOf(entry.path),
      srcVol = vol,
      dstVol = vol,
      destRel = targetFolderPath,
      clearSelectionAfter = false,
    )
  }

  fun deleteSingleEntryNow(entry: StorageOperations.FileEntry) {
    if (isGoogleDriveMode) {
      scope.launch {
        isTransferring = true
        transferMessage = "Moving \"${entry.name}\" to Google Drive Trash…"
        val (trashed, lastErr) =
          GoogleDriveBrowserHelper.trashItems(
            context = context,
            emailHint = signedInUser?.email,
            paths = listOf(entry.path),
          )
        isTransferring = false
        noticeBanner =
          if (trashed > 0) "Moved \"${entry.name}\" to Google Drive Trash."
          else lastErr ?: "Could not delete \"${entry.name}\" from Google Drive."
        refreshNonce++
      }
      return
    }
    if (!isVolumeWritable) {
      noticeBanner = "Drive is read-only or detached."
      return
    }
    val activeSafUri = safTreeUri
    val currentVol = activeVolume
    val canTrashHere = recycleBinEnabled && activeSafUri == null && currentVol != null && RecycleBinManager.canUseRecycleBin(currentVol) is RecycleBinSupport.Supported
    scope.launch {
      if (canTrashHere) {
        val res = withContext(Dispatchers.IO) {
          RecycleBinManager.moveToTrash(
            volume = currentVol!!,
            relPath = entry.path,
            retentionDays = prefs.getRecycleBinRetentionDays(),
            appDataDir = context.applicationInfo?.dataDir?.let { File(it) },
          )
        }
        noticeBanner = when (res) {
          is RecycleBinOpResult.Moved -> "Moved \"${entry.name}\" to Recycle Bin."
          is RecycleBinOpResult.Failure -> res.reason
          else -> "Could not move item to Recycle Bin."
        }
      } else {
        val (code, _) =
          withContext(Dispatchers.IO) {
            if (activeSafUri != null) {
              SafDriveManager.deleteTarget(context, activeSafUri, entry.path)
            } else {
              StorageOperations.deleteTarget(rootDir, resolveSafe(entry.path))
            }
          }
        noticeBanner = if (code in 200..299) "Deleted \"${entry.name}\"." else "Delete failed."
      }
      refreshNonce++
    }
  }

  fun downloadDriveEntryToDevice(entry: StorageOperations.FileEntry) {
    val driveEntry = driveEntriesMap[entry.path] ?: return
    if (driveEntry.isFolder) return
    isTransferring = true
    transferMessage = "Downloading \"${driveEntry.name}\" from Google Drive…"
    scope.launch {
      val res =
        GoogleDriveBrowserHelper.downloadToDevice(
          context = context,
          emailHint = signedInUser?.email,
          entry = driveEntry,
        )
      isTransferring = false
      noticeBanner =
        res.fold(
          onSuccess = { loc -> "Saved '${driveEntry.effectiveDownloadName()}' to $loc" },
          onFailure = { err -> err.localizedMessage ?: "Google Drive download failed." },
        )
    }
  }

  fun uploadLocalEntryToGoogleDrive(entry: StorageOperations.FileEntry) {
    if (entry.isDirectory) return
    val emailHint = signedInUser?.email
    isTransferring = true
    transferMessage = "Uploading \"${entry.name}\" to Google Drive…"
    scope.launch {
      val res =
        GoogleDriveBrowserHelper.uploadLocalOrSafFile(
          context = context,
          emailHint = emailHint,
          entry = entry,
          localFile = if (safTreeUri == null) resolveSafe(entry.path) else null,
          safTreeUri = safTreeUri,
        )
      isTransferring = false
      res.onSuccess { uploaded ->
        noticeBanner = "Uploaded '${uploaded.name}' to Google Drive."
      }.onFailure { err ->
        if (err is DriveConsentRequiredException) {
          noticeBanner = "Authorize Google Drive in Settings or switch to Google Drive tab."
          runCatching {
            driveConsentLauncher.launch(IntentSenderRequest.Builder(err.pendingIntent).build())
          }
        } else {
          noticeBanner = err.localizedMessage ?: "Could not upload '${entry.name}' to Google Drive."
        }
      }
    }
  }

  fun sendEntryViaWifiDirect(entry: StorageOperations.FileEntry) {
    if (entry.isDirectory) return
    val currentSaf = safTreeUri
    if (currentSaf == null) {
      val local = resolveSafe(entry.path)
      if (local != null && WifiDirectShareManager.queueLocalFile(local)) {
        if (onOpenWifiDirect != null) {
          onOpenWifiDirect()
        } else {
          noticeBanner = "Queued '${entry.name}' for Wi-Fi Direct."
        }
      } else {
        noticeBanner = "Cannot read '${entry.name}' for Wi-Fi Direct."
      }
      return
    }
    scope.launch {
      isTransferring = true
      transferMessage = "Preparing '${entry.name}' for Wi-Fi Direct…"
      val staged =
        withContext(Dispatchers.IO) {
          SafDriveManager.copySafDocToCacheFile(context, currentSaf, entry.path)
        }
      isTransferring = false
      if (staged != null && WifiDirectShareManager.queueLocalFile(staged)) {
        if (onOpenWifiDirect != null) {
          onOpenWifiDirect()
        } else {
          noticeBanner = "Queued '${entry.name}' for Wi-Fi Direct."
        }
      } else {
        noticeBanner = "Cannot prepare '${entry.name}' for Wi-Fi Direct."
      }
    }
  }

  fun openFileViewerWithFile(entry: StorageOperations.FileEntry, file: File, playlistItems: List<Pair<StorageOperations.FileEntry, File>>? = null) {
    val ext = file.extension.lowercase(Locale.US)
    when {
      entry.kind == "image" -> {
        val items = playlistItems ?: listOf(entry to file)
        val idx = items.indexOfFirst { it.first.path == entry.path }.coerceAtLeast(0)
        if (items.isNotEmpty()) activeOverlay = FilesOverlayState.ImageViewer(items, idx)
      }
      entry.kind == "video" -> {
        val items = playlistItems ?: listOf(entry to file)
        val idx = items.indexOfFirst { it.first.path == entry.path }.coerceAtLeast(0)
        if (items.isNotEmpty()) activeOverlay = FilesOverlayState.VideoPlayer(items, idx)
      }
      entry.kind == "audio" || ext in setOf("mp3", "m4a", "aac", "wav", "ogg", "flac", "opus", "wma", "amr", "mid", "midi", "3ga", "weba") -> {
        val items = playlistItems ?: listOf(entry to file)
        val idx = items.indexOfFirst { it.first.path == entry.path }.coerceAtLeast(0)
        if (items.isNotEmpty()) activeOverlay = FilesOverlayState.AudioPlayer(items, idx)
      }
      ext == "pdf" -> {
        activeOverlay = FilesOverlayState.PdfViewer(entry, file)
      }
      ext in setOf("zip", "jar", "apk", "aab") -> {
        activeOverlay = FilesOverlayState.ZipViewer(entry, file)
      }
      ext in setOf("html", "htm", "xhtml") && file.length() <= 4L * 1024L * 1024L -> {
        scope.launch {
          val html = withContext(Dispatchers.IO) { runCatching { file.readText() }.getOrDefault("<p>Unable to read HTML file.</p>") }
          activeOverlay = FilesOverlayState.HtmlViewer(entry, file, html)
        }
      }
      ext in setOf(
        "txt", "md", "json", "csv", "log", "xml", "yml", "yaml", "ini", "toml",
        "js", "mjs", "ts", "tsx", "jsx", "css", "scss", "kt", "kts", "java", "py",
        "sh", "bat", "srt", "vtt", "ass", "ssa", "sub", "lrc", "sbv", "ttml",
        "properties", "gradle", "sql", "conf", "cfg", "env", "svg", "c", "cpp", "h", "rs", "go", "rb", "php",
      ) && file.length() <= 4L * 1024L * 1024L -> {
        scope.launch {
          val text = withContext(Dispatchers.IO) { runCatching { file.readText() }.getOrDefault("Unable to read text file.") }
          activeOverlay = FilesOverlayState.TextReader(entry, text, file = file, startInEditMode = false)
        }
      }
      else -> {
        activeOverlay = FilesOverlayState.Inspector(entry, file)
      }
    }
  }

  fun openEntry(entry: StorageOperations.FileEntry) {
    if (selectionMode) {
      selectedPaths =
        if (entry.path in selectedPaths) selectedPaths - entry.path
        else selectedPaths + entry.path
      if (selectedPaths.isEmpty()) selectionMode = false
      return
    }
    if (isGoogleDriveMode) {
      if (entry.isDirectory) {
        val folderId = GoogleDriveClient.driveIdFromPath(entry.path) ?: return
        searchQuery = ""
        if (categoryFilter == FilesCategoryFilter.FAVORITES || categoryFilter == FilesCategoryFilter.RECENT) {
          categoryFilter = FilesCategoryFilter.ALL
        }
        driveFolderStack = driveFolderStack + DriveFolderBreadcrumb(folderId, entry.name)
        return
      }
      if (!isPro) {
        noticeBanner = "Viewing files requires LAN FileBox Pro. You can still browse folders on Free."
        onRequirePro?.invoke(ProFeature.FILE_VIEWER)
        return
      }
      val driveEntry = driveEntriesMap[entry.path] ?: return
      isTransferring = true
      transferMessage = "Downloading \"${driveEntry.name}\" from Google Drive…"
      scope.launch {
        val res =
          GoogleDriveBrowserHelper.downloadForViewer(
            context = context,
            emailHint = signedInUser?.email,
            entry = driveEntry,
          )
        isTransferring = false
        res
          .onSuccess { (previewEntry, cachedFile) ->
            openFileViewerWithFile(previewEntry, cachedFile, listOf(previewEntry to cachedFile))
          }
          .onFailure { err ->
            noticeBanner = err.localizedMessage ?: "Unable to open \"${driveEntry.name}\" from Google Drive."
          }
      }
      return
    }
    if (entry.isDirectory) {
      searchQuery = ""
      if (categoryFilter == FilesCategoryFilter.FAVORITES || categoryFilter == FilesCategoryFilter.RECENT) {
        categoryFilter = FilesCategoryFilter.ALL
      }
      currentRelPath = entry.path
      return
    }
    if (!isPro) {
      noticeBanner = "Viewing files requires LAN FileBox Pro. You can still browse folders on Free."
      onRequirePro?.invoke(ProFeature.FILE_VIEWER)
      return
    }
    val driveId = activeVolume?.id ?: StorageVolumeRegistry.INTERNAL_ID
    recentPaths = FileFavoritesStore.recordRecent(context, driveId, entry.path)

    val activeSafUri = safTreeUri
    if (activeSafUri != null) {
      noticeBanner = "Loading ${entry.name}…"
      scope.launch {
        val stagedFile =
          withContext(Dispatchers.IO) {
            SafDriveManager.copySafDocToCacheFile(context, activeSafUri, entry.path)
          }
        if (stagedFile == null) {
          noticeBanner = "Unable to open \"${entry.name}\" from external drive."
          return@launch
        }
        val playlist =
          if (entry.kind == "image" || entry.kind == "audio") {
            withContext(Dispatchers.IO) {
              val siblings = displayedEntries.filter { it.kind == entry.kind }.take(12)
              val staged =
                siblings.mapNotNull { sib ->
                  if (sib.path == entry.path) entry to stagedFile
                  else if (sib.size <= 24L * 1024L * 1024L) {
                    SafDriveManager.copySafDocToCacheFile(context, activeSafUri, sib.path)?.let { sib to it }
                  } else null
                }
              staged.ifEmpty { listOf(entry to stagedFile) }
            }
          } else {
            listOf(entry to stagedFile)
          }
        noticeBanner = null
        openFileViewerWithFile(entry, stagedFile, playlist)
      }
      return
    }

    val file = resolveSafe(entry.path) ?: return
    val playlist =
      if (entry.kind == "image" || entry.kind == "video" || entry.kind == "audio") {
        displayedEntries.filter { it.kind == entry.kind }.mapNotNull { e -> resolveSafe(e.path)?.let { e to it } }
      } else {
        null
      }
    openFileViewerWithFile(entry, file, playlist)
  }

  Surface(
    modifier =
      Modifier.fillMaxSize()
        .mouseBackForwardNavigation(onBack = { navigateUpOrBack() })
        .testTag("hub_files_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .onGloballyPositioned { rootBoxCoords = it }
          .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Top App Bar
        Surface(
          modifier = Modifier.fillMaxWidth(),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          tonalElevation = 2.dp,
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = { navigateUpOrBack() },
                modifier = Modifier.testTag("hub_files_back"),
              ) {
                Icon(
                  imageVector = if (selectionMode) Icons.Outlined.Close else Icons.AutoMirrored.Outlined.ArrowBack,
                  contentDescription = "Back",
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text =
                    if (selectionMode) "${selectedPaths.size} selected"
                    else stringResource(R.string.files_title),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text =
                    if (isGoogleDriveMode) "${stringResource(R.string.drive_label_google_drive)} • ${displayedEntries.size} items"
                    else "${activeVolume?.label ?: rootDir.name} • ${displayedEntries.size} items",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
              if (selectionMode) {
                IconButton(
                  onClick = {
                    selectedPaths = displayedEntries.map { it.path }.toSet()
                  },
                  modifier = Modifier.testTag("hub_files_select_all"),
                ) {
                  Icon(Icons.Outlined.SelectAll, contentDescription = "Select all")
                }
                if (!isGoogleDriveMode) {
                  IconButton(
                    onClick = {
                      if (isVolumeWritable) {
                        activeDialog = FilesDialogState.MoveOrCopy(selectedPaths.toList(), isCopy = false)
                      } else {
                        noticeBanner = "Drive is read-only; use Copy instead."
                      }
                    },
                  ) {
                    Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = "Move selected")
                  }
                }
                IconButton(
                  onClick = {
                    if (isVolumeWritable) {
                      activeDialog = FilesDialogState.DeleteConfirm(
                        paths = selectedPaths.toList(),
                        summary =
                          if (isGoogleDriveMode) "Move ${selectedPaths.size} selected item(s) to Google Drive Trash?"
                          else "Delete ${selectedPaths.size} selected item(s)?",
                      )
                    } else {
                      noticeBanner = "Drive is read-only; delete is disabled."
                    }
                  },
                  modifier = Modifier.testTag("hub_files_batch_delete"),
                ) {
                  Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                }
              } else {
                if (!isGoogleDriveMode) {
                  IconButton(
                    onClick = { showRecycleBin = true },
                    modifier = Modifier.testTag("hub_files_recycle_bin_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.RestoreFromTrash,
                      contentDescription = stringResource(R.string.cd_hub_files_recycle_bin),
                      tint = if (trashItemCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                  }
                  IconButton(
                    onClick = { showCleanupWizard = true },
                    modifier = Modifier.testTag("hub_files_cleanup_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.CleaningServices,
                      contentDescription = stringResource(R.string.cleanup_wizard_title),
                    )
                  }
                  IconButton(
                    onClick = { showBreakdown = !showBreakdown },
                    modifier = Modifier.testTag("hub_files_breakdown_toggle"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.PieChart,
                      contentDescription = stringResource(R.string.storage_breakdown_title),
                      tint =
                        if (showBreakdown) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
                IconButton(
                  onClick = { isGridView = !isGridView },
                  modifier = Modifier.testTag("hub_files_view_toggle"),
                ) {
                  Icon(
                    imageVector = if (isGridView) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                    contentDescription = if (isGridView) stringResource(R.string.files_list_view) else stringResource(R.string.files_grid_view),
                  )
                }
                if (isVolumeWritable) {
                  IconButton(
                    onClick = {
                      folderInput = ""
                      activeDialog = FilesDialogState.NewFolder
                    },
                    modifier = Modifier.testTag("hub_files_new_folder"),
                  ) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = stringResource(R.string.files_new_folder))
                  }
                }
                Box {
                  IconButton(
                    onClick = { showSortMenu = true },
                    modifier = Modifier.testTag("hub_files_sort_button"),
                  ) {
                    Icon(Icons.Outlined.Sort, contentDescription = "Sort files")
                  }
                  DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                  ) {
                    FilesSortMode.entries.forEach { mode ->
                      DropdownMenuItem(
                        text = { Text("${if (sortMode == mode) "✓ " else ""}${mode.label}") },
                        onClick = {
                          sortMode = mode
                          showSortMenu = false
                        },
                      )
                    }
                  }
                }
                IconButton(
                  onClick = { SignInActivity.launch(context) },
                  modifier = Modifier.testTag("hub_files_account_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.AccountCircle,
                    contentDescription = "Google Sign-In & Account",
                  )
                }
                IconButton(
                  onClick = {
                    volumes =
                      runCatching { StorageVolumeRegistry.reprobeDrives(context, prefs.getRootDirectory()) }
                        .getOrDefault(volumes)
                    refreshNonce++
                  },
                  modifier = Modifier.testTag("hub_files_refresh"),
                ) {
                  Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                }
              }
            }

            if (!isPro) {
              Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).testTag("hub_files_free_browse_banner"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = "Free mode: Browse folders only • Upgrade to view files",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  TextButton(
                    onClick = { onRequirePro?.invoke(ProFeature.FILE_VIEWER) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("hub_files_upgrade_btn"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  ) {
                    ProLockBadge(label = "PRO")
                  }
                }
              }
            }

            // Search bar
            OutlinedTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              placeholder = { Text(stringResource(R.string.files_search_placeholder)) },
              leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
              trailingIcon =
                if (searchQuery.isNotEmpty()) {
                  {
                    IconButton(onClick = { searchQuery = "" }) {
                      Icon(Icons.Outlined.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                    }
                  }
                } else null,
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).testTag("hub_files_search_input"),
            )

            // Drive switcher (shown if multiple storage roots exist OR user is signed in for Google Drive)
            if (volumes.size > 1 || signedInUser != null) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                volumes.forEach { vol ->
                  FilterChip(
                    selected = !isGoogleDriveMode && vol.id == activeVolume?.id,
                    onClick = {
                      selectedDriveId = vol.id
                      currentRelPath = "/"
                      searchQuery = ""
                      selectionMode = false
                      selectedPaths = emptySet()
                    },
                    leadingIcon = { Icon(Icons.Outlined.Storage, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = {
                      val chipLabel =
                        if (vol.type != StorageVolumeType.INTERNAL && vol.totalBytes > 0L) {
                          "${vol.label} (${vol.freePercent}% free)"
                        } else {
                          vol.label
                        }
                      Text(chipLabel)
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                  )
                }
                if (signedInUser != null) {
                  FilterChip(
                    selected = isGoogleDriveMode,
                    onClick = {
                      selectedDriveId = DRIVE_ID_GOOGLE_DRIVE
                      searchQuery = ""
                      showBreakdown = false
                      if (categoryFilter == FilesCategoryFilter.FAVORITES || categoryFilter == FilesCategoryFilter.RECENT) {
                        categoryFilter = FilesCategoryFilter.ALL
                      }
                      selectionMode = false
                      selectedPaths = emptySet()
                      refreshNonce++
                    },
                    leadingIcon = {
                      Icon(
                        imageVector =
                          if (driveAuthState is DriveAuthState.Connected) Icons.Outlined.CloudDone
                          else Icons.Outlined.AddToDrive,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                      )
                    },
                    label = { Text(stringResource(R.string.drive_label_google_drive)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("hub_files_google_drive_chip"),
                  )
                }
              }
            }

            // Breadcrumbs
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .horizontalScroll(rememberScrollState())
                  .padding(horizontal = 12.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              if (isGoogleDriveMode) {
                driveFolderStack.forEachIndexed { idx, crumb ->
                  if (idx > 0) {
                    Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                  FilterChip(
                    selected = idx == driveFolderStack.lastIndex,
                    onClick = {
                      driveFolderStack = driveFolderStack.take(idx + 1)
                      searchQuery = ""
                    },
                    label = { Text(crumb.label, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp),
                  )
                }
              } else {
                FilterChip(
                  selected = currentRelPath == "/",
                  onClick = {
                    currentRelPath = "/"
                    searchQuery = ""
                  },
                  label = { Text("Home") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
                pathSegments.forEachIndexed { idx, segment ->
                  Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                  val segPath = "/" + pathSegments.take(idx + 1).joinToString("/")
                  FilterChip(
                    selected = idx == pathSegments.lastIndex,
                    onClick = {
                      currentRelPath = segPath
                      searchQuery = ""
                    },
                    label = { Text(segment, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp),
                  )
                }
              }
            }

            // Category filter strip (includes local tools when browsing local drives)
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .horizontalScroll(rememberScrollState())
                  .padding(horizontal = 12.dp, vertical = 2.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (!isGoogleDriveMode) {
                FilterChip(
                  selected = showRecycleBin,
                  onClick = { showRecycleBin = true },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Outlined.RestoreFromTrash,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  label = {
                    Text(
                      if (trashItemCount > 0) "${stringResource(R.string.recycle_bin_title)} ($trashItemCount)"
                      else stringResource(R.string.recycle_bin_title),
                    )
                  },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_files_recycle_bin_chip"),
                )
                FilterChip(
                  selected = showCleanupWizard,
                  onClick = { showCleanupWizard = true },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Outlined.CleaningServices,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  label = { Text(stringResource(R.string.cleanup_action_open)) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_files_cleanup_chip"),
                )
                FilterChip(
                  selected = showBreakdown,
                  onClick = { showBreakdown = !showBreakdown },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Outlined.PieChart,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  },
                  label = { Text(stringResource(R.string.storage_breakdown_title)) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_files_breakdown_chip"),
                )
              }
              FilesCategoryFilter.entries
                .filter { cat ->
                  if (isGoogleDriveMode) {
                    cat != FilesCategoryFilter.FAVORITES && cat != FilesCategoryFilter.RECENT
                  } else {
                    true
                  }
                }
                .forEach { cat ->
                  FilterChip(
                    selected = categoryFilter == cat,
                    onClick = { categoryFilter = cat },
                    label = { Text(cat.label) },
                    modifier = Modifier.heightIn(min = 48.dp),
                  )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
          }
        }

        // Expandable interactive Storage Breakdown visualization
        AnimatedVisibility(visible = showBreakdown && !isGoogleDriveMode) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
          ) {
            StorageBreakdownChartCard(
              snapshot = breakdownSnapshot,
              isScanning = isBreakdownScanning,
              onRescan = { breakdownNonce++ },
              onFilterCategory = { category ->
                categoryFilter =
                  when (category) {
                    StorageFileCategory.VIDEO -> FilesCategoryFilter.VIDEOS
                    StorageFileCategory.AUDIO -> FilesCategoryFilter.AUDIO
                    StorageFileCategory.DOCUMENTS -> FilesCategoryFilter.DOCS
                    StorageFileCategory.OTHER -> FilesCategoryFilter.OTHER
                  }
                showBreakdown = false
                noticeBanner = "Showing ${category.label} files in $currentRelPath"
              },
            )
          }
        }

        // Google Drive status banner OR local Drive permission / read-only / detached banner
        if (isGoogleDriveMode) {
          GoogleDriveStatusBanner(
            driveAuthState = driveAuthState,
            onConnectClick = {
              scope.launch {
                GoogleDriveAuthManager.connectSilentlyOrPrepareResolution(
                  context = context,
                  emailHint = signedInUser?.email,
                  forceRefresh = true,
                )
                refreshNonce++
              }
            },
            onConsentClick = { pending ->
              runCatching {
                driveConsentLauncher.launch(IntentSenderRequest.Builder(pending).build())
              }.onFailure { err ->
                noticeBanner = err.localizedMessage ?: "Unable to launch Google Drive consent."
              }
            },
          )
        }
        if (!isGoogleDriveMode && activeVolume != null && activeVolume.type != StorageVolumeType.INTERNAL && activeVolume.readable) {
          Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            ExternalDriveTelemetryPanel(
              volume = activeVolume,
              temperature = driveTemperatures[activeVolume.id],
              benchmark = driveBenchmarks[activeVolume.id],
              compact = true,
              history = driveHistory[activeVolume.id].orEmpty(),
              onClearHistory = {
                ExternalDriveTelemetryManager.clearHistory(context, activeVolume.id)
              },
              onRunBenchmark = {
                scope.launch {
                  ExternalDriveTelemetryManager.runBenchmark(context, activeVolume)
                }
              },
            )
          }
        }
        if (!isGoogleDriveMode && (isDetachedVolume || !isVolumeReadable || !isVolumeWritable)) {
          val bannerText =
            when {
              isDetachedVolume -> stringResource(R.string.saf_drive_detached)
              !isVolumeReadable ->
                activeVolume?.accessHint?.ifBlank { "Grant folder permission to browse this external drive." }
                  ?: "Grant folder permission to browse this external drive."
              else -> stringResource(R.string.saf_drive_readonly)
            }
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("hub_files_drive_status_banner"),
            color =
              if (isDetachedVolume || !isVolumeReadable) MaterialTheme.colorScheme.errorContainer
              else MaterialTheme.colorScheme.secondaryContainer,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = bannerText,
                style = MaterialTheme.typography.bodySmall,
                color =
                  if (isDetachedVolume || !isVolumeReadable) MaterialTheme.colorScheme.onErrorContainer
                  else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
              )
              if (!isDetachedVolume && !isVolumeReadable) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                  onClick = {
                    val intent = SafDriveManager.buildOpenTreeIntent(context, activeVolume)
                    safGrantLauncher.launch(intent)
                  },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_files_grant_saf_button"),
                ) {
                  Text("Grant Access")
                }
              }
            }
          }
        }

        // Inline status notice
        AnimatedVisibility(visible = noticeBanner != null) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer,
          ) {
            Text(
              text = noticeBanner.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
          }
        }

        // Main file list
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          if (isLoading && displayedEntries.isNotEmpty()) {
            LinearProgressIndicator(
              modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
              color = MaterialTheme.colorScheme.primary,
              trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
          }
          when {
            isLoading && displayedEntries.isEmpty() -> {
              Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                CircularProgressIndicator(
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(36.dp),
                )
                Text(
                  text = "Loading folder…",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            loadError != null -> {
              Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier.align(Alignment.Center).padding(24.dp).fillMaxWidth().testTag("hub_files_error_state"),
              ) {
                Column(
                  modifier = Modifier.padding(22.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                    modifier = Modifier.size(48.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp),
                      )
                    }
                  }
                  Text(
                    text = "Unable to load this folder",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                  )
                  Text(
                    text = loadError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                  )
                  OutlinedButton(
                    onClick = { refreshNonce++ },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("hub_files_retry_button"),
                  ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry")
                  }
                }
              }
            }
            displayedEntries.isEmpty() -> {
              val isSearching = searchQuery.isNotBlank()
              Column(
                modifier = Modifier.align(Alignment.Center).padding(28.dp).testTag("hub_files_empty_state"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.surfaceContainerHigh,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.size(64.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = if (isSearching) Icons.Outlined.SearchOff else Icons.Outlined.FolderOpen,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(28.dp),
                    )
                  }
                }
                Text(
                  text =
                    if (isSearching) "No matches for \"$searchQuery\""
                    else stringResource(R.string.files_empty_folder),
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurface,
                  textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Text(
                  text =
                    if (isSearching) "Try a shorter keyword or clear your search filter."
                    else "Import files or create a folder to get started here.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                OutlinedButton(
                  onClick = { if (isSearching) searchQuery = "" else refreshNonce++ },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("hub_files_empty_action_button"),
                ) {
                  Icon(
                    imageVector = if (isSearching) Icons.Outlined.Close else Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(if (isSearching) "Clear Search" else "Refresh")
                }
              }
            }
            isGridView -> {
              val gridState = rememberLazyGridState()
              LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 112.dp),
                modifier =
                  Modifier.fillMaxSize()
                    .mouseDragToScrollGrid(gridState, enabled = draggedEntry == null)
                    .testTag("hub_files_grid"),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 92.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                gridItems(displayedEntries, key = { it.path }) { entry ->
                  val mediaFile =
                    if (!isGoogleDriveMode && safTreeUri == null && (entry.kind == "image" || entry.kind == "video" || entry.kind == "audio")) resolveSafe(entry.path)
                    else null
                  FileEntryGridCard(
                    entry = entry,
                    file = mediaFile,
                    safTreeUri = safTreeUri,
                    cacheDir = context.cacheDir,
                    selectionMode = selectionMode,
                    isSelected = entry.path in selectedPaths,
                    isFavorite = entry.path in favoritePaths,
                    isWritable = isVolumeWritable,
                    isCloudDrive = isGoogleDriveMode,
                    enableDragMove = !selectionMode && isVolumeWritable && !isGoogleDriveMode,
                    isDragSource = draggedEntry?.path == entry.path,
                    isDropTargetHovered = entry.isDirectory && hoveredFolderPath == entry.path,
                    onFolderBoundsChanged = { rect -> folderBoundsMap[entry.path] = rect },
                    onDragMoveStart = { rootPt ->
                      draggedEntry = entry
                      dragPointerInRoot = rootPt
                      dragMoveDistancePx = 0f
                      hoveredFolderPath = null
                    },
                    onDragMoveUpdate = { rootPt ->
                      dragMoveDistancePx += (rootPt - dragPointerInRoot).getDistance()
                      dragPointerInRoot = rootPt
                      val target =
                        displayedEntries.firstOrNull { candidate ->
                          candidate.isDirectory &&
                            candidate.path != entry.path &&
                            folderBoundsMap[candidate.path]?.contains(rootPt) == true
                        }
                      hoveredFolderPath = target?.path
                    },
                    onDragMoveEnd = {
                      val activeDragged = draggedEntry
                      val target = hoveredFolderPath
                      val movedEnough = dragMoveDistancePx > 18f
                      draggedEntry = null
                      hoveredFolderPath = null
                      dragMoveDistancePx = 0f
                      if (activeDragged != null && target != null) {
                        moveEntryToFolder(activeDragged, target)
                      } else if (activeDragged != null && !movedEnough) {
                        selectionMode = true
                        selectedPaths = selectedPaths + activeDragged.path
                      }
                    },
                    onClick = { openEntry(entry) },
                    onLongClick = {
                      selectionMode = true
                      selectedPaths = selectedPaths + entry.path
                    },
                    onToggleFavorite = {
                      val driveId = activeVolume?.id ?: StorageVolumeRegistry.INTERNAL_ID
                      val wasFav = entry.path in favoritePaths
                      favoritePaths = FileFavoritesStore.toggleFavorite(context, driveId, entry.path)
                      noticeBanner = if (wasFav) "Removed from Favorites." else "Added to Favorites."
                    },
                    onRename = { renameInput = entry.name; activeDialog = FilesDialogState.Rename(entry) },
                    onCopy = { activeDialog = FilesDialogState.MoveOrCopy(listOf(entry.path), isCopy = true) },
                    onMove = { activeDialog = FilesDialogState.MoveOrCopy(listOf(entry.path), isCopy = false) },
                    onShareLink = { createShareLinkFor(entry) },
                    onDownloadToDevice =
                      if (isGoogleDriveMode && !entry.isDirectory) {
                        { downloadDriveEntryToDevice(entry) }
                      } else null,
                    onUploadToDrive =
                      if (!isGoogleDriveMode && signedInUser != null && !entry.isDirectory) {
                        { uploadLocalEntryToGoogleDrive(entry) }
                      } else null,
                    onSendWifiDirect =
                      if (!isGoogleDriveMode && !entry.isDirectory) {
                        { sendEntryViaWifiDirect(entry) }
                      } else null,
                    onInfo = { activeDialog = FilesDialogState.Info(entry, if (!isGoogleDriveMode && safTreeUri == null) resolveSafe(entry.path) else null) },
                    onDelete = {
                      activeDialog = FilesDialogState.DeleteConfirm(
                        paths = listOf(entry.path),
                        summary =
                          if (isGoogleDriveMode) "Move \"${entry.name}\" to Google Drive Trash?"
                          else "Delete \"${entry.name}\"? This cannot be undone.",
                      )
                    },
                  )
                }
              }
            }
            else -> {
              val listState = rememberLazyListState()
              LazyColumn(
                state = listState,
                modifier =
                  Modifier.fillMaxSize()
                    .mouseDragToScrollLazy(listState, enabled = draggedEntry == null)
                    .testTag("hub_files_list"),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(displayedEntries, key = { it.path }) { entry ->
                  val mediaFile =
                    if (!isGoogleDriveMode && safTreeUri == null && (entry.kind == "image" || entry.kind == "video" || entry.kind == "audio")) resolveSafe(entry.path)
                    else null
                  FileEntryRow(
                    entry = entry,
                    file = mediaFile,
                    safTreeUri = safTreeUri,
                    cacheDir = context.cacheDir,
                    selectionMode = selectionMode,
                    isSelected = entry.path in selectedPaths,
                    isFavorite = entry.path in favoritePaths,
                    isWritable = isVolumeWritable,
                    isCloudDrive = isGoogleDriveMode,
                    enableDragMove = !selectionMode && isVolumeWritable && !isGoogleDriveMode,
                    isDragSource = draggedEntry?.path == entry.path,
                    isDropTargetHovered = entry.isDirectory && hoveredFolderPath == entry.path,
                    onFolderBoundsChanged = { rect -> folderBoundsMap[entry.path] = rect },
                    onDragMoveStart = { rootPt ->
                      draggedEntry = entry
                      dragPointerInRoot = rootPt
                      dragMoveDistancePx = 0f
                      hoveredFolderPath = null
                    },
                    onDragMoveUpdate = { rootPt ->
                      dragMoveDistancePx += (rootPt - dragPointerInRoot).getDistance()
                      dragPointerInRoot = rootPt
                      val target =
                        displayedEntries.firstOrNull { candidate ->
                          candidate.isDirectory &&
                            candidate.path != entry.path &&
                            folderBoundsMap[candidate.path]?.contains(rootPt) == true
                        }
                      hoveredFolderPath = target?.path
                    },
                    onDragMoveEnd = {
                      val activeDragged = draggedEntry
                      val target = hoveredFolderPath
                      val movedEnough = dragMoveDistancePx > 18f
                      draggedEntry = null
                      hoveredFolderPath = null
                      dragMoveDistancePx = 0f
                      if (activeDragged != null && target != null) {
                        moveEntryToFolder(activeDragged, target)
                      } else if (activeDragged != null && !movedEnough) {
                        selectionMode = true
                        selectedPaths = selectedPaths + activeDragged.path
                      }
                    },
                    onClick = { openEntry(entry) },
                    onLongClick = {
                      selectionMode = true
                      selectedPaths = selectedPaths + entry.path
                    },
                    onToggleFavorite = {
                      val driveId = activeVolume?.id ?: StorageVolumeRegistry.INTERNAL_ID
                      val wasFav = entry.path in favoritePaths
                      favoritePaths = FileFavoritesStore.toggleFavorite(context, driveId, entry.path)
                      noticeBanner = if (wasFav) "Removed from Favorites." else "Added to Favorites."
                    },
                    onRename = { renameInput = entry.name; activeDialog = FilesDialogState.Rename(entry) },
                    onCopy = { activeDialog = FilesDialogState.MoveOrCopy(listOf(entry.path), isCopy = true) },
                    onMove = { activeDialog = FilesDialogState.MoveOrCopy(listOf(entry.path), isCopy = false) },
                    onShareLink = { createShareLinkFor(entry) },
                    onDownloadToDevice =
                      if (isGoogleDriveMode && !entry.isDirectory) {
                        { downloadDriveEntryToDevice(entry) }
                      } else null,
                    onUploadToDrive =
                      if (!isGoogleDriveMode && signedInUser != null && !entry.isDirectory) {
                        { uploadLocalEntryToGoogleDrive(entry) }
                      } else null,
                    onSendWifiDirect =
                      if (!isGoogleDriveMode && !entry.isDirectory) {
                        { sendEntryViaWifiDirect(entry) }
                      } else null,
                    onInfo = { activeDialog = FilesDialogState.Info(entry, if (!isGoogleDriveMode && safTreeUri == null) resolveSafe(entry.path) else null) },
                    onDelete = {
                      activeDialog = FilesDialogState.DeleteConfirm(
                        paths = listOf(entry.path),
                        summary =
                          if (isGoogleDriveMode) "Move \"${entry.name}\" to Google Drive Trash?"
                          else "Delete \"${entry.name}\"? This cannot be undone.",
                      )
                    },
                  )
                }
              }
            }
          }
        }
      }

      // Transient floating drag badge while holding and dragging a file onto a folder
      val activeDraggedFile = draggedEntry
      if (activeDraggedFile != null) {
        val rootOrigin = rootBoxCoords?.positionInRoot() ?: Offset.Zero
        val localPt = dragPointerInRoot - rootOrigin
        val hoveredName =
          hoveredFolderPath?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color =
            if (hoveredName != null) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.inverseSurface,
          shadowElevation = 8.dp,
          modifier =
            Modifier.offset {
              IntOffset(
                x = (localPt.x - 90f).roundToInt().coerceAtLeast(12),
                y = (localPt.y - 110f).roundToInt().coerceAtLeast(12),
              )
            }
              .zIndex(10f)
              .padding(horizontal = 4.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
              contentDescription = null,
              tint =
                if (hoveredName != null) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.inverseOnSurface,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text =
                if (hoveredName != null) "Move to $hoveredName"
                else activeDraggedFile.name,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color =
                if (hoveredName != null) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.inverseOnSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      // Floating Import / Upload button
      if (!selectionMode && isVolumeWritable) {
        FloatingActionButton(
          onClick = { importLauncher.launch(arrayOf("*/*")) },
          modifier =
            Modifier.align(Alignment.BottomEnd)
              .navigationBarsPadding()
              .padding(16.dp)
              .testTag("hub_files_import_fab"),
        ) {
          Icon(
            imageVector = Icons.Outlined.UploadFile,
            contentDescription = stringResource(R.string.files_upload_import),
          )
        }
      }
    }
  }

  // Action dialogs
  if (showCleanupWizard) {
    StorageCleanupWizardDialog(
      volumes = volumes,
      onDismiss = { showCleanupWizard = false },
      onCleanupCompleted = { res ->
        volumes =
          runCatching { StorageVolumeRegistry.refresh(context, prefs.getRootDirectory()) }
            .getOrDefault(volumes)
        refreshNonce++
        breakdownNonce++
        noticeBanner =
          "Cleaned ${res.deletedFilesCount} duplicate(s) and ${res.deletedFoldersCount} empty folder(s) (${DeviceStats.formatBytes(res.reclaimedBytes)})"
      },
    )
  }

  if (showRecycleBin) {
    RecycleBinSheet(
      volumes = volumes,
      activeVolume = activeVolume,
      onChanged = { msg ->
        recycleBinEnabled = prefs.isRecycleBinEnabled()
        noticeBanner = msg
        refreshNonce++
      },
      onDismiss = {
        recycleBinEnabled = prefs.isRecycleBinEnabled()
        showRecycleBin = false
        refreshNonce++
      },
    )
  }

  when (val dlg = activeDialog) {
    FilesDialogState.NewFolder -> {
      AlertDialog(
        onDismissRequest = { activeDialog = null },
        title = { Text(stringResource(R.string.files_new_folder)) },
        text = {
          OutlinedTextField(
            value = folderInput,
            onValueChange = { folderInput = it },
            placeholder = { Text("Folder name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("hub_files_new_folder_input"),
          )
        },
        confirmButton = {
          Button(
            onClick = {
              val name = folderInput.trim()
              activeDialog = null
              if (name.isNotEmpty()) {
                if (isGoogleDriveMode) {
                  scope.launch {
                    val res =
                      GoogleDriveBrowserHelper.createFolder(
                        context = context,
                        emailHint = signedInUser?.email,
                        parentFolderId = currentDriveFolderId,
                        folderName = name,
                      )
                    noticeBanner =
                      res.fold(
                        onSuccess = { created -> "Created Drive folder \"${created.name}\"." },
                        onFailure = { err -> err.localizedMessage ?: "Could not create folder." },
                      )
                    refreshNonce++
                  }
                } else {
                  val activeSafUri = safTreeUri
                  scope.launch {
                    val (code, _) =
                      withContext(Dispatchers.IO) {
                        if (activeSafUri != null) {
                          SafDriveManager.createFolder(context, activeSafUri, currentRelPath, name)
                        } else {
                          StorageOperations.createFolder(rootDir, resolveSafe(currentRelPath), name)
                        }
                      }
                    noticeBanner = if (code in 200..299) "Created folder \"$name\"." else "Could not create folder."
                    refreshNonce++
                  }
                }
              }
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) { Text("Create") }
        },
        dismissButton = {
          TextButton(onClick = { activeDialog = null }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Cancel")
          }
        },
      )
    }
    is FilesDialogState.Rename -> {
      AlertDialog(
        onDismissRequest = { activeDialog = null },
        title = { Text("Rename") },
        text = {
          OutlinedTextField(
            value = renameInput,
            onValueChange = { renameInput = it },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        },
        confirmButton = {
          Button(
            onClick = {
              val next = renameInput.trim()
              activeDialog = null
              if (next.isNotEmpty() && next != dlg.entry.name) {
                if (isGoogleDriveMode) {
                  val fileId = GoogleDriveClient.driveIdFromPath(dlg.entry.path)
                  if (fileId != null) {
                    scope.launch {
                      val res =
                        GoogleDriveBrowserHelper.renameItem(
                          context = context,
                          emailHint = signedInUser?.email,
                          fileId = fileId,
                          newName = next,
                        )
                      noticeBanner =
                        res.fold(
                          onSuccess = { renamed -> "Renamed to \"${renamed.name}\"." },
                          onFailure = { err -> err.localizedMessage ?: "Rename failed." },
                        )
                      refreshNonce++
                    }
                  }
                } else {
                  val activeSafUri = safTreeUri
                  scope.launch {
                    val (code, _) =
                      withContext(Dispatchers.IO) {
                        if (activeSafUri != null) {
                          SafDriveManager.renameTarget(context, activeSafUri, dlg.entry.path, next)
                        } else {
                          StorageOperations.renameTarget(rootDir, resolveSafe(dlg.entry.path), next)
                        }
                      }
                    noticeBanner = if (code in 200..299) "Renamed to \"$next\"." else "Rename failed."
                    refreshNonce++
                  }
                }
              }
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) { Text("Rename") }
        },
        dismissButton = {
          TextButton(onClick = { activeDialog = null }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Cancel")
          }
        },
      )
    }
    is FilesDialogState.DeleteConfirm -> {
      val currentVol = activeVolume
      val binSupport = remember(currentVol) { RecycleBinManager.canUseRecycleBin(currentVol) }
      val binSupportedHere = !isGoogleDriveMode && binSupport is RecycleBinSupport.Supported
      val willMoveToTrash = !isGoogleDriveMode && recycleBinEnabled && binSupportedHere
      AlertDialog(
        onDismissRequest = { activeDialog = null },
        title = {
          Text(
            when {
              isGoogleDriveMode -> "Move to Google Drive Trash?"
              willMoveToTrash -> "Move to Recycle Bin?"
              else -> "Confirm Permanent Delete"
            },
          )
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              if (willMoveToTrash) {
                "Move ${dlg.paths.size} item(s) to Recycle Bin? You can restore them for ${prefs.getRecycleBinRetentionDays()} days."
              } else {
                dlg.summary
              },
            )
            if (binSupportedHere) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "Move to Recycle Bin (recoverable)",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Switch(
                  checked = recycleBinEnabled,
                  onCheckedChange = { checked ->
                    recycleBinEnabled = checked
                    prefs.setRecycleBinEnabled(checked)
                  },
                  modifier = Modifier.testTag("delete_confirm_recycle_bin_toggle"),
                )
              }
            } else if (!isGoogleDriveMode && binSupport is RecycleBinSupport.Unsupported) {
              Text(
                text = binSupport.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        },
        confirmButton = {
          Button(
            onClick = {
              activeDialog = null
              if (isGoogleDriveMode) {
                scope.launch {
                  isTransferring = true
                  transferMessage = "Moving ${dlg.paths.size} item(s) to Google Drive Trash…"
                  val (trashed, lastErr) =
                    GoogleDriveBrowserHelper.trashItems(
                      context = context,
                      emailHint = signedInUser?.email,
                      paths = dlg.paths,
                    )
                  isTransferring = false
                  selectionMode = false
                  selectedPaths = emptySet()
                  noticeBanner =
                    if (trashed > 0) "Moved $trashed item(s) to Google Drive Trash."
                    else lastErr ?: "Could not move item(s) to Google Drive Trash."
                  refreshNonce++
                }
                return@Button
              }
              val activeSafUri = safTreeUri
              val appData = context.applicationInfo?.dataDir?.let { File(it) }
              scope.launch {
                val (ok, msg) =
                  withContext(Dispatchers.IO) {
                    if (willMoveToTrash && currentVol != null) {
                      if (dlg.paths.size == 1) {
                        when (
                          val res =
                            RecycleBinManager.moveToTrash(
                              volume = currentVol,
                              relPath = dlg.paths.first(),
                              retentionDays = prefs.getRecycleBinRetentionDays(),
                              appDataDir = appData,
                            )
                        ) {
                          is RecycleBinOpResult.Moved -> true to "Moved \"${res.item.name}\" to Recycle Bin."
                          is RecycleBinOpResult.Failure -> false to res.reason
                          else -> false to "Could not move item to Recycle Bin."
                        }
                      } else {
                        val batch =
                          RecycleBinManager.batchMoveToTrash(
                            volume = currentVol,
                            paths = dlg.paths,
                            retentionDays = prefs.getRecycleBinRetentionDays(),
                            appDataDir = appData,
                          )
                        batch.ok to
                          if (batch.ok) "Moved ${batch.succeededCount} item(s) to Recycle Bin."
                          else batch.lastError.ifBlank { "Could not move items to Recycle Bin." }
                      }
                    } else {
                      val (code, _) =
                        if (activeSafUri != null) {
                          if (dlg.paths.size == 1) {
                            SafDriveManager.deleteTarget(context, activeSafUri, dlg.paths.first())
                          } else {
                            SafDriveManager.batchDelete(context, activeSafUri, dlg.paths)
                          }
                        } else {
                          if (dlg.paths.size == 1) {
                            StorageOperations.deleteTarget(rootDir, resolveSafe(dlg.paths.first()))
                          } else {
                            StorageOperations.batchDelete(rootDir, ::resolveSafe, dlg.paths)
                          }
                        }
                      (code in 200..299) to if (code in 200..299) "Deleted ${dlg.paths.size} item(s)." else "Delete failed."
                    }
                  }
                selectionMode = false
                selectedPaths = emptySet()
                noticeBanner = msg
                refreshNonce++
              }
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("delete_confirm_button"),
          ) { Text(if (isGoogleDriveMode) "Move to Trash" else if (willMoveToTrash) "Move to Bin" else "Delete") }
        },
        dismissButton = {
          TextButton(onClick = { activeDialog = null }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Cancel")
          }
        },
      )
    }
    is FilesDialogState.Info -> {
      AlertDialog(
        onDismissRequest = { activeDialog = null },
        title = { Text(dlg.entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Path: ${dlg.entry.path}", style = MaterialTheme.typography.bodySmall)
            Text("Type: ${dlg.entry.kind}", style = MaterialTheme.typography.bodySmall)
            if (!dlg.entry.isDirectory) {
              Text("Size: ${BrowserPreferences.formatBytes(dlg.entry.size)}", style = MaterialTheme.typography.bodySmall)
            }
            Text("Modified: ${dlg.entry.modified}", style = MaterialTheme.typography.bodySmall)
          }
        },
        confirmButton = {
          TextButton(onClick = { activeDialog = null }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_close))
          }
        },
      )
    }
    is FilesDialogState.ShareLink -> {
      val qrBitmap =
        remember(dlg.url) {
          runCatching {
            QrCodeGenerator.renderBitmap(
              dlg.url,
              targetPixelSize = 480,
              quietZoneModules = QrCodeGenerator.DEFAULT_QUIET_ZONE_MODULES,
            )
          }.getOrNull()
        }
      AlertDialog(
        onDismissRequest = { activeDialog = null },
        title = { Text("Share Link Created") },
        text = {
          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text("Anyone on your LAN can open \"${dlg.entry.name}\" for 60 minutes:", style = MaterialTheme.typography.bodySmall)
            if (qrBitmap != null) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                modifier = Modifier.size(180.dp).padding(4.dp),
              ) {
                Image(
                  bitmap = qrBitmap.asImageBitmap(),
                  contentDescription = "QR code for share link",
                  modifier = Modifier.fillMaxSize().padding(6.dp),
                )
              }
            }
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
              Text(
                text = dlg.url,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.padding(10.dp),
              )
            }
          }
        },
        confirmButton = {
          Button(
            onClick = {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cm.setPrimaryClip(ClipData.newPlainText("Share Link", dlg.url))
              noticeBanner = "Share link copied."
              activeDialog = null
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) { Text("Copy Link") }
        },
        dismissButton = {
          TextButton(onClick = { activeDialog = null }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_close))
          }
        },
      )
    }
    is FilesDialogState.MoveOrCopy -> {
      val writableVolumes = remember(volumes, activeVolume) {
        volumes.filter { it.readable && it.writable && it.mountState != "detached" }
          .ifEmpty { listOfNotNull(activeVolume) }
      }
      var targetVolId by remember { mutableStateOf(activeVolume?.id ?: writableVolumes.firstOrNull()?.id ?: StorageVolumeRegistry.INTERNAL_ID) }
      val destVolume = writableVolumes.firstOrNull { it.id == targetVolId } ?: activeVolume
      var targetDest by remember { mutableStateOf(currentRelPath) }
      var foldersHere by remember { mutableStateOf<List<StorageOperations.FileEntry>>(emptyList()) }

      LaunchedEffect(targetDest, destVolume) {
        foldersHere =
          withContext(Dispatchers.IO) {
            val vol = destVolume ?: return@withContext emptyList()
            val dstSafUri =
              if (vol.hasSafGrant && vol.accessSource == "saf" && !vol.treeUri.isNullOrBlank()) {
                Uri.parse(vol.treeUri)
              } else {
                null
              }
            if (dstSafUri != null) {
              SafDriveManager.listFileEntries(context, dstSafUri, targetDest, "", dirsOnly = true)
            } else {
              StorageOperations.listEntries(
                vol.rootDir,
                StorageVolumeRegistry.resolveSafeTarget(vol, targetDest) ?: vol.rootDir,
                "",
                dirsOnly = true,
              )
            }
          }
      }

      AlertDialog(
        onDismissRequest = { activeDialog = null },
        title = { Text(if (dlg.isCopy) "Copy to Folder" else "Move to Folder") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (writableVolumes.size > 1) {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                writableVolumes.forEach { vol ->
                  FilterChip(
                    selected = vol.id == destVolume?.id,
                    onClick = {
                      targetVolId = vol.id
                      targetDest = "/"
                    },
                    label = { Text(vol.label, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp),
                  )
                }
              }
            }
            Text("Destination: ${destVolume?.label ?: "Storage"} • $targetDest", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { targetDest = "/" },
                modifier = Modifier.heightIn(min = 48.dp),
              ) { Text("Root /") }
              if (targetDest != "/") {
                OutlinedButton(
                  onClick = {
                    val parent = targetDest.trimEnd('/').substringBeforeLast('/', "")
                    targetDest = if (parent.isEmpty()) "/" else parent
                  },
                  modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Up") }
              }
            }
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
              items(foldersHere, key = { it.path }) { folder ->
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .clickable { targetDest = folder.path }
                      .padding(horizontal = 8.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        },
        confirmButton = {
          Button(
            onClick = {
              activeDialog = null
              val srcVol = activeVolume
              val dstVol = destVolume
              if (srcVol == null || dstVol == null) return@Button
              runBrowseTransferWithProgress(
                isCopy = dlg.isCopy,
                paths = dlg.paths,
                srcVol = srcVol,
                dstVol = dstVol,
                destRel = targetDest,
                clearSelectionAfter = true,
              )
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_transfer_button"),
          ) { Text(if (dlg.isCopy) "Copy Here" else "Move Here") }
        },
        dismissButton = {
          TextButton(onClick = { activeDialog = null }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Cancel")
          }
        },
      )
    }
    null -> Unit
  }

  val conflictHolder = pendingConflict
  if (conflictHolder != null) {
    val prompt = conflictHolder.prompt
    var applyAllChecked by remember(prompt) { mutableStateOf(false) }
    Dialog(
      onDismissRequest = {},
      properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().testTag("transfer_conflict_dialog"),
      ) {
        Column(
          modifier = Modifier.padding(22.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.WarningAmber,
              contentDescription = null,
              tint =
                if (prompt.isIdentical) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  when {
                    prompt.isIdentical -> "Identical File Found"
                    prompt.isDirectory -> "Folder Already Exists"
                    else -> "File Already Exists"
                  },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text =
                  when {
                    prompt.isIdentical ->
                      "A file with the exact same name and content is already at this destination."
                    prompt.isDirectory ->
                      "A folder with this name already exists in the destination folder."
                    else ->
                      "A different file with this name already exists in the destination folder."
                  },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = prompt.fileName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text =
                    if (prompt.isDirectory) "Source folder"
                    else "Source (${BrowserPreferences.formatBytes(prompt.sourceSizeBytes)})",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = prompt.sourcePath,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text =
                    if (prompt.isDirectory) "Existing destination folder"
                    else "Existing destination (${BrowserPreferences.formatBytes(prompt.destSizeBytes)})",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.tertiary,
                )
                Text(
                  text = prompt.destPath,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          Row(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { applyAllChecked = !applyAllChecked }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Checkbox(
              checked = applyAllChecked,
              onCheckedChange = null,
            )
            Text(
              text = "Apply to all remaining conflicts",
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.Medium,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
          ) {
            TextButton(
              onClick = {
                conflictHolder.applyAllChoice.set(null)
                conflictHolder.choice.set(StorageOperations.TransferConflictAction.CANCEL)
                conflictHolder.latch.countDown()
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("conflict_cancel_button"),
            ) {
              Text("Cancel")
            }
            OutlinedButton(
              onClick = {
                if (applyAllChecked) {
                  conflictHolder.applyAllChoice.set(StorageOperations.TransferConflictAction.SKIP)
                }
                conflictHolder.choice.set(StorageOperations.TransferConflictAction.SKIP)
                conflictHolder.latch.countDown()
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("conflict_skip_button"),
            ) {
              Text("Skip")
            }
            Button(
              onClick = {
                if (applyAllChecked) {
                  conflictHolder.applyAllChoice.set(StorageOperations.TransferConflictAction.OVERWRITE)
                }
                conflictHolder.choice.set(StorageOperations.TransferConflictAction.OVERWRITE)
                conflictHolder.latch.countDown()
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("conflict_overwrite_button"),
            ) {
              Text("Overwrite")
            }
          }
        }
      }
    }
  } else if (isTransferring) {
    val progress = activeTransferProgress
    Dialog(
      onDismissRequest = {},
      properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().testTag("transfer_progress_dialog"),
      ) {
        if (progress != null) {
          Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (progress.isCopy) "Copying Files…" else "Moving Files…",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "Item ${progress.currentItemIndex} of ${progress.totalItems}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
              ) {
                Text(
                  text = "${progress.percent}%",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
              }
            }

            LinearProgressIndicator(
              progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
              color = MaterialTheme.colorScheme.primary,
            )

            if (progress.totalBytes > 0L) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = BrowserPreferences.formatBytes(progress.bytesTransferred),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = BrowserPreferences.formatBytes(progress.totalBytes),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceContainer,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "Current file",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = progress.currentFileName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "Source",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = progress.currentSourcePath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = "Destination",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.secondary,
                  )
                  Text(
                    text = progress.currentDestPath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        } else {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(46.dp))
            Text(
              text = transferMessage,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center,
            )
            LinearProgressIndicator(
              modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }
  }

  val resultSummary = activeTransferResult
  if (resultSummary != null) {
    AlertDialog(
      onDismissRequest = { activeTransferResult = null },
      icon = {
        Icon(
          imageVector =
            when {
              resultSummary.ok -> Icons.Outlined.CheckCircle
              resultSummary.cancelled -> Icons.Outlined.WarningAmber
              else -> Icons.Outlined.ErrorOutline
            },
          contentDescription = null,
          tint =
            when {
              resultSummary.ok -> MaterialTheme.colorScheme.primary
              resultSummary.cancelled -> MaterialTheme.colorScheme.tertiary
              else -> MaterialTheme.colorScheme.error
            },
          modifier = Modifier.size(32.dp),
        )
      },
      title = {
        Text(
          text =
            when {
              resultSummary.ok && resultSummary.isCopy -> "Copy Complete"
              resultSummary.ok -> "Move Complete"
              resultSummary.cancelled && resultSummary.isCopy -> "Copy Cancelled"
              resultSummary.cancelled -> "Move Cancelled"
              resultSummary.succeededCount > 0 -> "Completed with Errors"
              resultSummary.isCopy -> "Copy Failed"
              else -> "Move Failed"
            },
          fontWeight = FontWeight.Bold,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = resultSummary.summaryMessage,
            style = MaterialTheme.typography.bodyMedium,
          )
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              val verbCountLabel =
                if (resultSummary.overwrittenCount > 0) {
                  "${resultSummary.succeededCount} succeeded (${resultSummary.overwrittenCount} overwritten)"
                } else {
                  "${resultSummary.succeededCount} succeeded"
                }
              Text(
                text = "Transferred: $verbCountLabel",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
              )
              if (resultSummary.skippedCount > 0) {
                Text(
                  text = "Skipped: ${resultSummary.skippedCount} item(s)",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (resultSummary.failedCount > 0) {
                Text(
                  text = "Failed: ${resultSummary.failedCount} item(s)",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.error,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              if (resultSummary.bytesTransferred > 0L) {
                Text(
                  text = "Size: ${BrowserPreferences.formatBytes(resultSummary.bytesTransferred)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(
                text = "Destination: ${resultSummary.destLabel}:${resultSummary.destPath}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          if (resultSummary.failures.isNotEmpty()) {
            Text(
              text = "Failure Details",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.error,
            )
            LazyColumn(
              modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              items(resultSummary.failures) { fail ->
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    if (fail.name.isNotBlank()) {
                      Text(
                        text = fail.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Text(
                      text = fail.reason,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.error,
                    )
                    if (fail.sourcePath.isNotBlank() || fail.destPath.isNotBlank()) {
                      Text(
                        text = "${fail.sourcePath} -> ${fail.destPath}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = { activeTransferResult = null },
          modifier = Modifier.heightIn(min = 48.dp).testTag("transfer_result_done_button"),
        ) {
          Text("Done")
        }
      },
    )
  }

  // Full-screen in-app viewers (never opens external apps)
  when (val ov = activeOverlay) {
    is FilesOverlayState.VideoPlayer -> {
      InAppVideoPlayerOverlay(
        playlist = ov.items,
        initialIndex = ov.initialIndex,
        onShareLink = { createShareLinkFor(it) },
        onDelete = { deleteSingleEntryNow(it) },
        onClose = { activeOverlay = null },
      )
    }
    is FilesOverlayState.AudioPlayer -> {
      InAppAudioPlayerOverlay(
        playlist = ov.items,
        initialIndex = ov.initialIndex,
        onShareLink = { createShareLinkFor(it) },
        onDelete = { deleteSingleEntryNow(it) },
        onPlayInBackground = { entry, file ->
          HostAudioManager.playTargetOrAuto(context, rootDir, file, file.parentFile)
          noticeBanner = "Playing \"${entry.name}\" in background."
        },
        onClose = { activeOverlay = null },
      )
    }
    is FilesOverlayState.ImageViewer -> {
      InAppImageViewerOverlay(
        images = ov.items,
        initialIndex = ov.initialIndex,
        onShareLink = { createShareLinkFor(it) },
        onDelete = { entry ->
          deleteSingleEntryNow(entry)
          val remaining = ov.items.filterNot { it.first.path == entry.path }
          activeOverlay = if (remaining.isEmpty()) null else ov.copy(items = remaining, initialIndex = ov.initialIndex.coerceAtMost(remaining.lastIndex))
        },
        onClose = { activeOverlay = null },
      )
    }
    is FilesOverlayState.PdfViewer -> {
      InAppPdfViewerOverlay(
        entry = ov.entry,
        file = ov.file,
        onShareLink = { createShareLinkFor(it) },
        onDelete = { deleteSingleEntryNow(it) },
        onClose = { activeOverlay = null },
      )
    }
    is FilesOverlayState.ZipViewer -> {
      InAppZipViewerOverlay(
        entry = ov.entry,
        file = ov.file,
        onShareLink = { createShareLinkFor(it) },
        onDelete = { deleteSingleEntryNow(it) },
        onExtracted = { msg ->
          noticeBanner = msg
          refreshNonce++
          breakdownNonce++
        },
        onClose = { activeOverlay = null },
      )
    }
    is FilesOverlayState.HtmlViewer -> {
      InAppHtmlViewerOverlay(
        entry = ov.entry,
        file = ov.file,
        initialHtml = ov.html,
        onEditSource = { e, f, html ->
          activeOverlay = FilesOverlayState.TextReader(e, html, file = f, startInEditMode = true)
        },
        onShareLink = { createShareLinkFor(it) },
        onDelete = { deleteSingleEntryNow(it) },
        onClose = { activeOverlay = null },
      )
    }
    is FilesOverlayState.TextReader -> {
      InAppTextReaderOverlay(
        entry = ov.entry,
        content = ov.content,
        file = ov.file,
        startInEditMode = ov.startInEditMode,
        onSave = { e, f, updated ->
          scope.launch {
            val saved =
              withContext(Dispatchers.IO) {
                runCatching { f.writeText(updated, Charsets.UTF_8) }.isSuccess
              }
            noticeBanner = if (saved) "Saved \"${e.name}\"." else "Could not save \"${e.name}\"."
            refreshNonce++
            breakdownNonce++
          }
        },
        onOpenAsHtml = { e, f, html ->
          activeOverlay = FilesOverlayState.HtmlViewer(e, f, html)
        },
        onShareLink = { createShareLinkFor(it) },
        onDelete = { deleteSingleEntryNow(it) },
        onClose = { activeOverlay = null },
      )
    }
    is FilesOverlayState.Inspector -> {
      InAppFileInspectorOverlay(
        entry = ov.entry,
        file = ov.file,
        onShareLink = { createShareLinkFor(it) },
        onDelete = { deleteSingleEntryNow(it) },
        onClose = { activeOverlay = null },
      )
    }
    null -> Unit
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileEntryGridCard(
  entry: StorageOperations.FileEntry,
  file: File?,
  safTreeUri: Uri? = null,
  cacheDir: File,
  selectionMode: Boolean,
  isSelected: Boolean,
  isFavorite: Boolean,
  isWritable: Boolean = true,
  isCloudDrive: Boolean = false,
  enableDragMove: Boolean = false,
  isDragSource: Boolean = false,
  isDropTargetHovered: Boolean = false,
  onFolderBoundsChanged: ((Rect) -> Unit)? = null,
  onDragMoveStart: ((Offset) -> Unit)? = null,
  onDragMoveUpdate: ((Offset) -> Unit)? = null,
  onDragMoveEnd: (() -> Unit)? = null,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onToggleFavorite: () -> Unit,
  onRename: () -> Unit,
  onCopy: () -> Unit,
  onMove: () -> Unit,
  onShareLink: () -> Unit,
  onDownloadToDevice: (() -> Unit)? = null,
  onUploadToDrive: (() -> Unit)? = null,
  onSendWifiDirect: (() -> Unit)? = null,
  onInfo: () -> Unit,
  onDelete: () -> Unit,
) {
  val context = LocalContext.current
  var menuOpen by remember { mutableStateOf(false) }
  var thumb by remember(file, safTreeUri, entry.path) { mutableStateOf<Bitmap?>(null) }
  var itemCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

  LaunchedEffect(file, safTreeUri, entry.path) {
    if (file != null && (entry.kind == "image" || entry.kind == "video" || entry.kind == "audio")) {
      thumb = withContext(Dispatchers.IO) { loadCachedMediaThumb(file, cacheDir) }
    } else if (safTreeUri != null && (entry.kind == "image" || entry.kind == "video")) {
      thumb = withContext(Dispatchers.IO) { loadSafMediaThumb(context, safTreeUri, entry.path) }
    }
  }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color =
      when {
        isDropTargetHovered -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        isDragSource -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.surfaceContainer
      },
    border =
      when {
        isDropTargetHovered -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        isSelected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
      },
    modifier =
      Modifier.fillMaxWidth()
        .onGloballyPositioned { coords ->
          itemCoords = coords
          if (entry.isDirectory) {
            onFolderBoundsChanged?.invoke(coords.boundsInRoot())
          }
        }
        .clip(RoundedCornerShape(14.dp))
        .onMouseSecondaryClick { menuOpen = true }
        .let { base ->
          if (enableDragMove) {
            base.pointerInput(entry.path, enableDragMove) {
              detectDragGesturesAfterLongPress(
                onDragStart = { startOffset ->
                  val rootPt = itemCoords?.localToRoot(startOffset) ?: Offset.Zero
                  onDragMoveStart?.invoke(rootPt)
                },
                onDrag = { change, _ ->
                  change.consume()
                  val rootPt = itemCoords?.localToRoot(change.position) ?: Offset.Zero
                  onDragMoveUpdate?.invoke(rootPt)
                },
                onDragEnd = { onDragMoveEnd?.invoke() },
                onDragCancel = { onDragMoveEnd?.invoke() },
              )
            }
          } else {
            base
          }
        }
        .combinedClickable(
          onClick = onClick,
          onLongClick = if (!enableDragMove) onLongClick else null,
        ),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(1.1f).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
      ) {
        val loadedThumb = thumb
        if (loadedThumb != null) {
          Image(
            bitmap = loadedThumb.asImageBitmap(),
            contentDescription = entry.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          val (icon, tint) = iconForEntry(entry)
          Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(38.dp))
        }
        if (entry.kind == "video") {
          Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f), modifier = Modifier.size(32.dp)) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.Filled.PlayArrow, contentDescription = "Video", tint = Color.White, modifier = Modifier.size(20.dp))
            }
          }
        }
        if (selectionMode) {
          Icon(
            imageVector = if (isSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
            contentDescription = null,
            tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp).background(Color.Black.copy(alpha = 0.35f), CircleShape),
          )
        } else {
          Box(modifier = Modifier.align(Alignment.TopEnd)) {
            IconButton(onClick = { menuOpen = true }) {
              Icon(Icons.Outlined.MoreVert, contentDescription = "More actions", tint = if (loadedThumb != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.background(if (loadedThumb != null) Color.Black.copy(alpha = 0.4f) else Color.Transparent, CircleShape).padding(2.dp).size(18.dp))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
              if (onDownloadToDevice != null) {
                DropdownMenuItem(text = { Text("Download to Device") }, onClick = { menuOpen = false; onDownloadToDevice() })
              }
              if (onUploadToDrive != null) {
                DropdownMenuItem(text = { Text("Upload to Google Drive") }, onClick = { menuOpen = false; onUploadToDrive() })
              }
              if (onSendWifiDirect != null) {
                DropdownMenuItem(text = { Text("Send via Wi-Fi Direct") }, onClick = { menuOpen = false; onSendWifiDirect() })
              }
              if (!isCloudDrive) {
                DropdownMenuItem(text = { Text(if (isFavorite) "Remove Favorite" else "Add to Favorites") }, onClick = { menuOpen = false; onToggleFavorite() })
                DropdownMenuItem(text = { Text("Share Link") }, onClick = { menuOpen = false; onShareLink() })
              }
              if (isWritable) {
                DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; onRename() })
              }
              if (!isCloudDrive) {
                DropdownMenuItem(text = { Text("Copy") }, onClick = { menuOpen = false; onCopy() })
                if (isWritable) {
                  DropdownMenuItem(text = { Text("Move") }, onClick = { menuOpen = false; onMove() })
                }
              }
              DropdownMenuItem(text = { Text("Info") }, onClick = { menuOpen = false; onInfo() })
              if (isWritable) {
                HorizontalDivider()
                DropdownMenuItem(
                  text = { Text(if (isCloudDrive) "Move to Trash" else "Delete", color = MaterialTheme.colorScheme.error) },
                  onClick = { menuOpen = false; onDelete() },
                )
              }
            }
          }
        }
        if (isFavorite && !selectionMode) {
          Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = "Favorite",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(16.dp),
          )
        }
      }
      Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
        Text(entry.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
          text = if (entry.isDirectory) "Folder" else BrowserPreferences.formatBytes(entry.size),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileEntryRow(
  entry: StorageOperations.FileEntry,
  file: File?,
  safTreeUri: Uri? = null,
  cacheDir: File,
  selectionMode: Boolean,
  isSelected: Boolean,
  isFavorite: Boolean,
  isWritable: Boolean = true,
  isCloudDrive: Boolean = false,
  enableDragMove: Boolean = false,
  isDragSource: Boolean = false,
  isDropTargetHovered: Boolean = false,
  onFolderBoundsChanged: ((Rect) -> Unit)? = null,
  onDragMoveStart: ((Offset) -> Unit)? = null,
  onDragMoveUpdate: ((Offset) -> Unit)? = null,
  onDragMoveEnd: (() -> Unit)? = null,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onToggleFavorite: () -> Unit,
  onRename: () -> Unit,
  onCopy: () -> Unit,
  onMove: () -> Unit,
  onShareLink: () -> Unit,
  onDownloadToDevice: (() -> Unit)? = null,
  onUploadToDrive: (() -> Unit)? = null,
  onSendWifiDirect: (() -> Unit)? = null,
  onInfo: () -> Unit,
  onDelete: () -> Unit,
) {
  val context = LocalContext.current
  var menuOpen by remember { mutableStateOf(false) }
  var thumb by remember(file, safTreeUri, entry.path) { mutableStateOf<Bitmap?>(null) }
  var itemCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

  LaunchedEffect(file, safTreeUri, entry.path) {
    if (file != null && (entry.kind == "image" || entry.kind == "video" || entry.kind == "audio")) {
      thumb = withContext(Dispatchers.IO) { loadCachedMediaThumb(file, cacheDir) }
    } else if (safTreeUri != null && (entry.kind == "image" || entry.kind == "video")) {
      thumb = withContext(Dispatchers.IO) { loadSafMediaThumb(context, safTreeUri, entry.path) }
    }
  }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color =
      when {
        isDropTargetHovered -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        isDragSource -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.surfaceContainer
      },
    border =
      when {
        isDropTargetHovered -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        isSelected -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
      },
    modifier =
      Modifier.fillMaxWidth()
        .onGloballyPositioned { coords ->
          itemCoords = coords
          if (entry.isDirectory) {
            onFolderBoundsChanged?.invoke(coords.boundsInRoot())
          }
        }
        .clip(RoundedCornerShape(14.dp))
        .onMouseSecondaryClick { menuOpen = true }
        .let { base ->
          if (enableDragMove) {
            base.pointerInput(entry.path, enableDragMove) {
              detectDragGesturesAfterLongPress(
                onDragStart = { startOffset ->
                  val rootPt = itemCoords?.localToRoot(startOffset) ?: Offset.Zero
                  onDragMoveStart?.invoke(rootPt)
                },
                onDrag = { change, _ ->
                  change.consume()
                  val rootPt = itemCoords?.localToRoot(change.position) ?: Offset.Zero
                  onDragMoveUpdate?.invoke(rootPt)
                },
                onDragEnd = { onDragMoveEnd?.invoke() },
                onDragCancel = { onDragMoveEnd?.invoke() },
              )
            }
          } else {
            base
          }
        }
        .combinedClickable(
          onClick = onClick,
          onLongClick = if (!enableDragMove) onLongClick else null,
        ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (selectionMode) {
        Icon(
          imageVector = if (isSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
          contentDescription = null,
          tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      val loadedThumb = thumb
      if (loadedThumb != null) {
        Box(modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
          Image(
            bitmap = loadedThumb.asImageBitmap(),
            contentDescription = entry.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          if (entry.kind == "video") {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.58f), modifier = Modifier.size(22.dp)) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
              }
            }
          }
        }
      } else {
        val (icon, tint) = iconForEntry(entry)
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = tint.copy(alpha = 0.14f),
          modifier = Modifier.size(46.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
          }
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = entry.name,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            if (entry.isDirectory) "Folder • ${entry.modified}"
            else "${BrowserPreferences.formatBytes(entry.size)} • ${entry.modified}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (!selectionMode) {
        if (isFavorite) {
          Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = "Favorite",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
        }
        Box {
          IconButton(onClick = { menuOpen = true }) {
            Icon(Icons.Outlined.MoreVert, contentDescription = "More actions for ${entry.name}")
          }
          DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (onDownloadToDevice != null) {
              DropdownMenuItem(
                text = { Text("Download to Device") },
                leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                onClick = { menuOpen = false; onDownloadToDevice() },
              )
            }
            if (onUploadToDrive != null) {
              DropdownMenuItem(
                text = { Text("Upload to Google Drive") },
                leadingIcon = { Icon(Icons.Outlined.AddToDrive, contentDescription = null) },
                onClick = { menuOpen = false; onUploadToDrive() },
              )
            }
            if (onSendWifiDirect != null) {
              DropdownMenuItem(
                text = { Text("Send via Wi-Fi Direct") },
                leadingIcon = { Icon(Icons.Outlined.WifiTethering, contentDescription = null) },
                onClick = { menuOpen = false; onSendWifiDirect() },
              )
            }
            if (!isCloudDrive) {
              DropdownMenuItem(
                text = { Text(if (isFavorite) "Remove Favorite" else "Add to Favorites") },
                leadingIcon = { Icon(if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder, contentDescription = null) },
                onClick = { menuOpen = false; onToggleFavorite() },
              )
              DropdownMenuItem(
                text = { Text("Share Link") },
                leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null) },
                onClick = { menuOpen = false; onShareLink() },
              )
            }
            if (isWritable) {
              DropdownMenuItem(
                text = { Text("Rename") },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = { menuOpen = false; onRename() },
              )
            }
            if (!isCloudDrive) {
              DropdownMenuItem(
                text = { Text("Copy") },
                leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                onClick = { menuOpen = false; onCopy() },
              )
              if (isWritable) {
                DropdownMenuItem(
                  text = { Text("Move") },
                  leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null) },
                  onClick = { menuOpen = false; onMove() },
                )
              }
            }
            DropdownMenuItem(
              text = { Text("Info") },
              leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
              onClick = { menuOpen = false; onInfo() },
            )
            if (isWritable) {
              HorizontalDivider()
              DropdownMenuItem(
                text = { Text(if (isCloudDrive) "Move to Trash" else "Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = { menuOpen = false; onDelete() },
              )
            }
          }
        }
      }
    }
  }
}

private fun resolveDocumentName(context: Context, uri: Uri): String? {
  return runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
      if (c.moveToFirst()) c.getString(0) else null
    }
  }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
}

@Composable
private fun iconForEntry(entry: StorageOperations.FileEntry) =
  when {
    entry.isDirectory -> Icons.Outlined.Folder to MaterialTheme.colorScheme.primary
    entry.kind == "image" -> Icons.Outlined.Image to Color(0xFF10B981)
    entry.kind == "video" -> Icons.Outlined.VideoFile to Color(0xFF8B5CF6)
    entry.kind == "audio" -> Icons.Outlined.AudioFile to Color(0xFFF59E0B)
    entry.name.endsWith(".pdf", ignoreCase = true) -> Icons.Outlined.PictureAsPdf to Color(0xFFEF4444)
    entry.name.endsWith(".zip", ignoreCase = true) || entry.name.endsWith(".apk", ignoreCase = true) -> Icons.Outlined.FolderZip to Color(0xFFF97316)
    entry.kind == "document" || entry.kind == "text" -> Icons.Outlined.Description to Color(0xFF3B82F6)
    else -> Icons.AutoMirrored.Outlined.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
  }

private fun loadCachedMediaThumb(file: File, cacheDir: File): Bitmap? {
  val bytes = ThumbnailManager.getThumbnailBytes(file, cacheDir)
  if (bytes != null && bytes.isNotEmpty()) {
    return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
  }
  return null
}

private fun loadSafMediaThumb(context: Context, treeUri: Uri, relPath: String): Bitmap? {
  val bytes = SafDriveManager.getThumbnailBytes(context, treeUri, relPath)
  if (bytes != null && bytes.isNotEmpty()) {
    return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
  }
  return null
}

