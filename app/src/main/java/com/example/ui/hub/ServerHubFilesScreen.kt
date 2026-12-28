package com.example.ui.hub

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ServerPreferences
import com.example.lanfilebox.ShareAccessManager
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.hub.BrowserPreferences
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class FilesCategoryFilter(val label: String) {
  ALL("All"),
  FOLDERS("Folders"),
  IMAGES("Images"),
  VIDEOS("Videos"),
  AUDIO("Audio"),
  DOCS("Docs"),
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
  data class ImagePreview(val entry: StorageOperations.FileEntry, val file: File) : FilesDialogState
  data class TextPreview(val entry: StorageOperations.FileEntry, val content: String) : FilesDialogState
  data class MoveOrCopy(val paths: List<String>, val isCopy: Boolean) : FilesDialogState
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
  onBackToHub: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val prefs = remember(context) { ServerPreferences(context) }

  var volumes by remember {
    mutableStateOf(
      runCatching { StorageVolumeRegistry.refresh(context, prefs.getRootDirectory()) }
        .getOrDefault(emptyList())
    )
  }
  var selectedDriveId by remember { mutableStateOf(StorageVolumeRegistry.INTERNAL_ID) }
  val activeVolume: StorageVolumeInfo? =
    volumes.firstOrNull { it.id == selectedDriveId } ?: volumes.firstOrNull()
  val rootDir: File =
    remember(activeVolume, prefs) {
      activeVolume?.rootDir ?: prefs.getRootDirectory()
    }

  var currentRelPath by remember { mutableStateOf(initialRelativePath.ifBlank { "/" }) }
  var searchQuery by remember { mutableStateOf("") }
  var categoryFilter by remember { mutableStateOf(FilesCategoryFilter.ALL) }
  var sortMode by remember { mutableStateOf(FilesSortMode.NAME) }
  var showSortMenu by remember { mutableStateOf(false) }

  var rawEntries by remember { mutableStateOf<List<StorageOperations.FileEntry>>(emptyList()) }
  var isLoading by remember { mutableStateOf(true) }
  var refreshNonce by remember { mutableIntStateOf(0) }
  var noticeBanner by remember { mutableStateOf<String?>(null) }

  var selectionMode by remember { mutableStateOf(false) }
  var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
  var activeDialog by remember { mutableStateOf<FilesDialogState?>(null) }
  var folderInput by remember { mutableStateOf("") }
  var renameInput by remember { mutableStateOf("") }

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
      currentRelPath != "/" -> {
        val parent = currentRelPath.trimEnd('/').substringBeforeLast('/', "")
        currentRelPath = if (parent.isEmpty()) "/" else parent
      }
      else -> onBackToHub()
    }
  }

  BackHandler { navigateUpOrBack() }

  val importLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isEmpty()) return@rememberLauncherForActivityResult
      val targetDir = resolveSafe(currentRelPath) ?: rootDir
      scope.launch {
        var imported = 0
        withContext(Dispatchers.IO) {
          for (uri in uris) {
            val displayName = resolveDocumentName(context, uri) ?: "import_${System.currentTimeMillis()}"
            val safeName = StorageOperations.sanitizeEntryName(displayName).ifBlank { "file_${System.currentTimeMillis()}" }
            val dest = BrowserPreferences.deduplicateDownloadFile(targetDir, safeName)
            runCatching {
              context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                  input.copyTo(output, bufferSize = 32 * 1024)
                  output.flush()
                }
              }
              imported++
            }
          }
        }
        noticeBanner = if (imported > 0) "Imported $imported file(s) to $currentRelPath" else "Could not import selected files."
        refreshNonce++
      }
    }

  LaunchedEffect(rootDir, currentRelPath, searchQuery, refreshNonce) {
    isLoading = true
    val loaded =
      withContext(Dispatchers.IO) {
        val dir = resolveSafe(currentRelPath) ?: rootDir
        if (!dir.exists() && currentRelPath == "/Downloads") {
          runCatching { dir.mkdirs() }
        }
        StorageOperations.listEntries(rootDir, dir, searchQuery, dirsOnly = false)
      }
    rawEntries = loaded
    isLoading = false
  }

  LaunchedEffect(noticeBanner) {
    if (noticeBanner != null) {
      kotlinx.coroutines.delay(3_200L)
      noticeBanner = null
    }
  }

  val displayedEntries =
    remember(rawEntries, categoryFilter, sortMode) {
      val filtered =
        rawEntries.filter { entry ->
          when (categoryFilter) {
            FilesCategoryFilter.ALL -> true
            FilesCategoryFilter.FOLDERS -> entry.isDirectory
            FilesCategoryFilter.IMAGES -> entry.kind == "image"
            FilesCategoryFilter.VIDEOS -> entry.kind == "video"
            FilesCategoryFilter.AUDIO -> entry.kind == "audio"
            FilesCategoryFilter.DOCS -> entry.kind == "document" || entry.kind == "text" || entry.kind == "archive" || entry.kind == "other"
          }
        }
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

  val pathSegments =
    remember(currentRelPath) {
      if (currentRelPath == "/") emptyList()
      else currentRelPath.trim('/').split('/').filter { it.isNotBlank() }
    }

  fun openEntry(entry: StorageOperations.FileEntry) {
    if (selectionMode) {
      selectedPaths =
        if (entry.path in selectedPaths) selectedPaths - entry.path
        else selectedPaths + entry.path
      if (selectedPaths.isEmpty()) selectionMode = false
      return
    }
    if (entry.isDirectory) {
      searchQuery = ""
      currentRelPath = entry.path
      return
    }
    val file = resolveSafe(entry.path) ?: return
    val ext = file.extension.lowercase(Locale.US)
    when {
      entry.kind == "image" -> {
        activeDialog = FilesDialogState.ImagePreview(entry, file)
      }
      ext in setOf("txt", "md", "json", "csv", "log", "xml", "yml", "yaml", "ini", "html", "htm", "js", "css", "kt", "java", "py", "sh") && file.length() <= 512 * 1024L -> {
        scope.launch {
          val text = withContext(Dispatchers.IO) { runCatching { file.readText() }.getOrDefault("Unable to read text file.") }
          activeDialog = FilesDialogState.TextPreview(entry, text)
        }
      }
      else -> {
        val shareUrl = buildLoopbackMediaUrl(activeLanBaseUrl, entry.path)
        runCatching {
          val mime =
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
              ?: when (entry.kind) {
                "video" -> "video/*"
                "audio" -> "audio/*"
                else -> "*/*"
              }
          val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(shareUrl), mime)
            addCategory(Intent.CATEGORY_BROWSABLE)
          }
          context.startActivity(intent)
        }.onFailure {
          activeDialog = FilesDialogState.Info(entry, file)
          noticeBanner = "No external viewer available. Use Share Link or Info."
        }
      }
    }
  }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("hub_files_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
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
                  text = "${activeVolume?.label ?: rootDir.name} • ${displayedEntries.size} items",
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
                IconButton(
                  onClick = {
                    activeDialog = FilesDialogState.MoveOrCopy(selectedPaths.toList(), isCopy = false)
                  },
                ) {
                  Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = "Move selected")
                }
                IconButton(
                  onClick = {
                    activeDialog = FilesDialogState.DeleteConfirm(
                      paths = selectedPaths.toList(),
                      summary = "Delete ${selectedPaths.size} selected item(s)?",
                    )
                  },
                  modifier = Modifier.testTag("hub_files_batch_delete"),
                ) {
                  Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                }
              } else {
                IconButton(
                  onClick = {
                    folderInput = ""
                    activeDialog = FilesDialogState.NewFolder
                  },
                  modifier = Modifier.testTag("hub_files_new_folder"),
                ) {
                  Icon(Icons.Outlined.CreateNewFolder, contentDescription = stringResource(R.string.files_new_folder))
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
                  onClick = { refreshNonce++ },
                  modifier = Modifier.testTag("hub_files_refresh"),
                ) {
                  Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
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

            // Drive switcher (shown if multiple storage roots exist)
            if (volumes.size > 1) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                volumes.forEach { vol ->
                  FilterChip(
                    selected = vol.id == activeVolume?.id,
                    onClick = {
                      selectedDriveId = vol.id
                      currentRelPath = "/"
                      searchQuery = ""
                    },
                    leadingIcon = { Icon(Icons.Outlined.Storage, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(vol.label) },
                    modifier = Modifier.heightIn(min = 48.dp),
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

            // Category filter strip
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .horizontalScroll(rememberScrollState())
                  .padding(horizontal = 12.dp, vertical = 2.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              FilesCategoryFilter.entries.forEach { cat ->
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
          when {
            isLoading -> {
              CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            displayedEntries.isEmpty() -> {
              Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.FolderOpen,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(48.dp),
                )
                Text(
                  text =
                    if (searchQuery.isNotBlank()) "No matches for \"$searchQuery\""
                    else stringResource(R.string.files_empty_folder),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            else -> {
              LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("hub_files_list"),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(displayedEntries, key = { it.path }) { entry ->
                  FileEntryRow(
                    entry = entry,
                    file = if (entry.kind == "image") resolveSafe(entry.path) else null,
                    selectionMode = selectionMode,
                    isSelected = entry.path in selectedPaths,
                    onClick = { openEntry(entry) },
                    onLongClick = {
                      selectionMode = true
                      selectedPaths = selectedPaths + entry.path
                    },
                    onRename = {
                      renameInput = entry.name
                      activeDialog = FilesDialogState.Rename(entry)
                    },
                    onCopy = { activeDialog = FilesDialogState.MoveOrCopy(listOf(entry.path), isCopy = true) },
                    onMove = { activeDialog = FilesDialogState.MoveOrCopy(listOf(entry.path), isCopy = false) },
                    onShareLink = {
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
                    },
                    onInfo = { activeDialog = FilesDialogState.Info(entry, resolveSafe(entry.path)) },
                    onDelete = {
                      activeDialog =
                        FilesDialogState.DeleteConfirm(
                          paths = listOf(entry.path),
                          summary = "Delete \"${entry.name}\"? This cannot be undone.",
                        )
                    },
                  )
                }
              }
            }
          }
        }
      }

      // Floating Import / Upload button
      if (!selectionMode) {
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
                val (code, _) = StorageOperations.createFolder(rootDir, resolveSafe(currentRelPath), name)
                noticeBanner = if (code in 200..299) "Created folder \"$name\"." else "Could not create folder."
                refreshNonce++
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
                val (code, _) = StorageOperations.renameTarget(rootDir, resolveSafe(dlg.entry.path), next)
                noticeBanner = if (code in 200..299) "Renamed to \"$next\"." else "Rename failed."
                refreshNonce++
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
      AlertDialog(
        onDismissRequest = { activeDialog = null },
        title = { Text("Confirm Delete") },
        text = { Text(dlg.summary) },
        confirmButton = {
          Button(
            onClick = {
              activeDialog = null
              scope.launch {
                val (code, _) =
                  withContext(Dispatchers.IO) {
                    if (dlg.paths.size == 1) {
                      StorageOperations.deleteTarget(rootDir, resolveSafe(dlg.paths.first()))
                    } else {
                      StorageOperations.batchDelete(rootDir, ::resolveSafe, dlg.paths)
                    }
                  }
                selectionMode = false
                selectedPaths = emptySet()
                noticeBanner = if (code in 200..299) "Deleted ${dlg.paths.size} item(s)." else "Delete failed."
                refreshNonce++
              }
            },
            modifier = Modifier.heightIn(min = 48.dp),
          ) { Text("Delete") }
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
      AlertDialog(
        onDismissRequest = { activeDialog = null },
        title = { Text("Share Link Created") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Anyone on your LAN can open \"${dlg.entry.name}\" for 60 minutes:", style = MaterialTheme.typography.bodySmall)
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
    is FilesDialogState.ImagePreview -> {
      var bmp by remember(dlg.file) { mutableStateOf<Bitmap?>(null) }
      LaunchedEffect(dlg.file) {
        bmp = withContext(Dispatchers.IO) { decodeSampledBitmap(dlg.file, maxDim = 1280) }
      }
      AlertDialog(
        onDismissRequest = { activeDialog = null },
        title = { Text(dlg.entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
          Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 420.dp),
            contentAlignment = Alignment.Center,
          ) {
            val loaded = bmp
            if (loaded != null) {
              Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = dlg.entry.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
              )
            } else {
              CircularProgressIndicator()
            }
          }
        },
        confirmButton = {
          TextButton(onClick = { activeDialog = null }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_close))
          }
        },
      )
    }
    is FilesDialogState.TextPreview -> {
      AlertDialog(
        onDismissRequest = { activeDialog = null },
        title = { Text(dlg.entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
          ) {
            Text(
              text = dlg.content,
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
              modifier = Modifier.verticalScroll(rememberScrollState()).padding(10.dp),
            )
          }
        },
        confirmButton = {
          TextButton(onClick = { activeDialog = null }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_close))
          }
        },
      )
    }
    is FilesDialogState.MoveOrCopy -> {
      var targetDest by remember { mutableStateOf(currentRelPath) }
      val foldersHere by remember(targetDest, rootDir) {
        mutableStateOf(
          StorageOperations.listEntries(rootDir, resolveSafe(targetDest) ?: rootDir, "", dirsOnly = true)
        )
      }
      AlertDialog(
        onDismissRequest = { activeDialog = null },
        title = { Text(if (dlg.isCopy) "Copy to Folder" else "Move to Folder") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Destination: $targetDest", style = MaterialTheme.typography.labelMedium)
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
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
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
              scope.launch {
                val destDir = resolveSafe(targetDest)
                val (code, _) =
                  withContext(Dispatchers.IO) {
                    val activeDrive = activeVolume?.id ?: StorageVolumeRegistry.INTERNAL_ID
                    if (dlg.isCopy) {
                      StorageOperations.copyTargets(
                        sourceRootDir = rootDir,
                        destRootDir = rootDir,
                        resolveSourceSafe = ::resolveSafe,
                        destDir = destDir,
                        paths = dlg.paths,
                        sourceDriveId = activeDrive,
                        destDriveId = activeDrive,
                      )
                    } else {
                      StorageOperations.moveTargets(
                        sourceRootDir = rootDir,
                        destRootDir = rootDir,
                        resolveSourceSafe = ::resolveSafe,
                        destDir = destDir,
                        paths = dlg.paths,
                        sourceDriveId = activeDrive,
                        destDriveId = activeDrive,
                      )
                    }
                  }
                selectionMode = false
                selectedPaths = emptySet()
                noticeBanner =
                  if (code in 200..299) {
                    "${if (dlg.isCopy) "Copied" else "Moved"} ${dlg.paths.size} item(s) to $targetDest"
                  } else {
                    "Operation failed."
                  }
                refreshNonce++
              }
            },
            modifier = Modifier.heightIn(min = 48.dp),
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileEntryRow(
  entry: StorageOperations.FileEntry,
  file: File?,
  selectionMode: Boolean,
  isSelected: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onRename: () -> Unit,
  onCopy: () -> Unit,
  onMove: () -> Unit,
  onShareLink: () -> Unit,
  onInfo: () -> Unit,
  onDelete: () -> Unit,
) {
  var menuOpen by remember { mutableStateOf(false) }
  var thumb by remember(file) { mutableStateOf<Bitmap?>(null) }

  LaunchedEffect(file) {
    if (file != null && entry.kind == "image") {
      thumb = withContext(Dispatchers.IO) { decodeSampledBitmap(file, maxDim = 96) }
    }
  }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color =
      if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
      else MaterialTheme.colorScheme.surfaceContainer,
    border =
      if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
      else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .combinedClickable(onClick = onClick, onLongClick = onLongClick),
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
        Image(
          bitmap = loadedThumb.asImageBitmap(),
          contentDescription = entry.name,
          contentScale = ContentScale.Crop,
          modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)),
        )
      } else {
        val (icon, tint) =
          when {
            entry.isDirectory -> Icons.Outlined.Folder to MaterialTheme.colorScheme.primary
            entry.kind == "image" -> Icons.Outlined.Image to Color(0xFF10B981)
            entry.kind == "video" -> Icons.Outlined.VideoFile to Color(0xFF8B5CF6)
            entry.kind == "audio" -> Icons.Outlined.AudioFile to Color(0xFFF59E0B)
            entry.kind == "document" || entry.kind == "text" -> Icons.Outlined.Description to Color(0xFF3B82F6)
            else -> Icons.AutoMirrored.Outlined.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
          }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = tint.copy(alpha = 0.14f),
          modifier = Modifier.size(42.dp),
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
        Box {
          IconButton(onClick = { menuOpen = true }) {
            Icon(Icons.Outlined.MoreVert, contentDescription = "More actions for ${entry.name}")
          }
          DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
              text = { Text("Share Link") },
              leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null) },
              onClick = { menuOpen = false; onShareLink() },
            )
            DropdownMenuItem(
              text = { Text("Rename") },
              leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
              onClick = { menuOpen = false; onRename() },
            )
            DropdownMenuItem(
              text = { Text("Copy") },
              leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
              onClick = { menuOpen = false; onCopy() },
            )
            DropdownMenuItem(
              text = { Text("Move") },
              leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, contentDescription = null) },
              onClick = { menuOpen = false; onMove() },
            )
            DropdownMenuItem(
              text = { Text("Info") },
              leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
              onClick = { menuOpen = false; onInfo() },
            )
            HorizontalDivider()
            DropdownMenuItem(
              text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
              leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
              onClick = { menuOpen = false; onDelete() },
            )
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

private fun buildLoopbackMediaUrl(baseUrl: String, relPath: String): String {
  val cleanBase = baseUrl.trimEnd('/')
  val encoded = relPath.split('/').joinToString("/") { Uri.encode(it) }
  return "$cleanBase/file?p=$encoded"
}

private fun decodeSampledBitmap(file: File, maxDim: Int): Bitmap? {
  return runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
      sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeFile(file.absolutePath, opts)
  }.getOrNull()
}
