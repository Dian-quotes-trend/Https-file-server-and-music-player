package com.example.ui.hub

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import android.webkit.WebChromeClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.ServerPreferences
import com.example.lanfilebox.hub.BrowserPreferences
import java.io.File
import java.util.Locale

data class FsiFileChooserRequest(
  val allowMultiple: Boolean = false,
  val acceptTypes: List<String> = emptyList(),
  val title: String = "Select File",
) {
  companion object {
    fun fromWebViewParams(params: WebChromeClient.FileChooserParams?): FsiFileChooserRequest {
      val multi = params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
      val accepts =
        params?.acceptTypes
          ?.flatMap { raw -> raw.split(',') }
          ?.map { it.trim().lowercase(Locale.US) }
          ?.filter { it.isNotEmpty() && it != "*/*" }
          .orEmpty()
      val label =
        when {
          !params?.title.isNullOrBlank() -> params?.title.toString()
          multi -> "Select Files (FSI)"
          else -> "Select File (FSI)"
        }
      return FsiFileChooserRequest(
        allowMultiple = multi,
        acceptTypes = accepts,
        title = label,
      )
    }
  }
}

fun fileToFsiShareableUri(context: Context, file: File): Uri {
  val authority = "${context.packageName}.fileprovider"
  return runCatching { FileProvider.getUriForFile(context, authority, file) }
    .getOrElse { Uri.fromFile(file) }
}

private fun fileMatchesAcceptTypes(file: File, acceptTypes: List<String>): Boolean {
  if (acceptTypes.isEmpty()) return true
  val ext = file.extension.lowercase(Locale.US)
  val mime =
    runCatching { MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) }
      .getOrNull()
      ?.lowercase(Locale.US)
      .orEmpty()
  return acceptTypes.any { rule ->
    when {
      rule == "*/*" -> true
      rule.startsWith(".") -> ".$ext" == rule
      rule.endsWith("/*") -> mime.startsWith(rule.removeSuffix("*")) || fallbackPrefixMatches(rule, ext)
      else -> mime == rule || fallbackExactMimeMatches(rule, ext)
    }
  }
}

private fun fallbackPrefixMatches(rule: String, ext: String): Boolean =
  when (rule) {
    "image/*" -> ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "svg")
    "video/*" -> ext in setOf("mp4", "m4v", "mov", "mkv", "webm", "3gp", "avi", "flv")
    "audio/*" -> ext in setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac", "wma", "amr")
    "text/*" -> ext in setOf("txt", "md", "csv", "log", "html", "htm", "json", "xml", "srt", "vtt", "ass", "ssa", "sub", "js", "css")
    else -> false
  }

private fun fallbackExactMimeMatches(rule: String, ext: String): Boolean =
  when (rule) {
    "application/x-subrip", "text/srt" -> ext == "srt"
    "text/vtt" -> ext == "vtt"
    "application/zip", "application/x-zip-compressed" -> ext == "zip"
    "application/pdf" -> ext == "pdf"
    else -> false
  }

/**
 * In-FSI file selector dialog so WebView uploads and media pickers never leave FSI or open
 * the external device file manager. Supports single/multi-select, quick folder shortcuts,
 * live search, and optional MIME/extension filtering.
 */
@Composable
fun InAppFsiFileSelectorDialog(
  request: FsiFileChooserRequest,
  initialDir: File? = null,
  onFilesSelected: (Array<Uri>) -> Unit,
  onCancel: () -> Unit,
) {
  val context = LocalContext.current
  val sharedRoot = remember(context) {
    runCatching { ServerPreferences(context).getRootDirectory() }
      .getOrElse { context.filesDir }
  }
  val extRoot = remember {
    runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
  }
  val shortcuts = remember(sharedRoot, extRoot) {
    buildList {
      add("FSI Root" to sharedRoot)
      val dl = File(sharedRoot, "Downloads")
      if (dl.exists() && dl.isDirectory) add("Downloads" to dl)
      extRoot?.let { er ->
        listOf("Download", "DCIM", "Pictures", "Movies", "Music", "Documents").forEach { name ->
          val d = File(er, name)
          if (d.exists() && d.isDirectory && d.canRead() && none { it.second.absolutePath == d.absolutePath }) {
            add(name to d)
          }
        }
      }
    }
  }

  var currentDir by remember(initialDir, sharedRoot) {
    mutableStateOf(
      initialDir?.takeIf { it.exists() && it.isDirectory && it.canRead() }
        ?: sharedRoot.takeIf { it.exists() && it.isDirectory && it.canRead() }
        ?: context.filesDir,
    )
  }
  var searchQuery by remember { mutableStateOf("") }
  var filterByAccept by remember(request.acceptTypes) { mutableStateOf(request.acceptTypes.isNotEmpty()) }
  var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

  val entries = remember(currentDir, searchQuery, filterByAccept, request.acceptTypes) {
    val raw = runCatching { currentDir.listFiles()?.toList().orEmpty() }.getOrDefault(emptyList())
    val filtered = raw.filter { f ->
      if (!f.canRead()) return@filter false
      if (f.name.startsWith(".")) return@filter false
      val matchesQuery = searchQuery.isBlank() || f.name.contains(searchQuery.trim(), ignoreCase = true)
      if (!matchesQuery) return@filter false
      if (f.isDirectory) true
      else if (filterByAccept) fileMatchesAcceptTypes(f, request.acceptTypes)
      else true
    }
    filtered.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase(Locale.US) }))
  }

  val canGoUp = currentDir.parentFile?.let { it.exists() && it.canRead() } == true

  Dialog(
    onDismissRequest = onCancel,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 600.dp).testTag("fsi_file_selector_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
      tonalElevation = 6.dp,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (canGoUp) {
            IconButton(
              onClick = { currentDir.parentFile?.let { currentDir = it; searchQuery = "" } },
              modifier = Modifier.testTag("fsi_file_selector_up"),
            ) {
              Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Parent folder")
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = request.title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = currentDir.absolutePath,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(onClick = onCancel, modifier = Modifier.testTag("fsi_file_selector_close")) {
            Icon(Icons.Outlined.Close, contentDescription = "Cancel file selection")
          }
        }

        // Quick folder shortcuts
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          shortcuts.forEach { (label, dir) ->
            FilterChip(
              selected = currentDir.absolutePath == dir.absolutePath,
              onClick = {
                currentDir = dir
                searchQuery = ""
              },
              label = { Text(label, maxLines = 1) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
          if (request.acceptTypes.isNotEmpty()) {
            FilterChip(
              selected = filterByAccept,
              onClick = { filterByAccept = !filterByAccept },
              label = {
                Text(
                  if (filterByAccept) "Filtered (${request.acceptTypes.first()})" else "All Files",
                  maxLines = 1,
                )
              },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }

        // Search input
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search files in this folder…") },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
          trailingIcon =
            if (searchQuery.isNotEmpty()) {
              {
                IconButton(onClick = { searchQuery = "" }) {
                  Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                }
              }
            } else null,
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // File list
        if (entries.isEmpty()) {
          Column(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Outlined.Folder,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(36.dp),
            )
            Text(
              text = if (filterByAccept) "No matching files here. Tap the filter chip to show all files." else "This folder is empty.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
          ) {
            items(entries, key = { it.absolutePath }) { f ->
              val isDir = f.isDirectory
              val isSelected = f.absolutePath in selectedPaths
              val ext = f.extension.lowercase(Locale.US)
              val icon =
                when {
                  isDir -> Icons.Outlined.Folder
                  ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp") -> Icons.Outlined.Image
                  ext in setOf("mp4", "m4v", "mov", "mkv", "webm", "3gp") -> Icons.Outlined.VideoFile
                  ext in setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac") -> Icons.Outlined.AudioFile
                  ext == "pdf" -> Icons.Outlined.PictureAsPdf
                  ext in setOf("zip", "rar", "7z", "tar", "gz") -> Icons.Outlined.FolderZip
                  ext in setOf("txt", "md", "srt", "vtt", "ass", "ssa", "json", "html", "htm", "csv", "log") -> Icons.Outlined.Description
                  else -> Icons.AutoMirrored.Outlined.InsertDriveFile
                }
              Surface(
                shape = RoundedCornerShape(12.dp),
                color =
                  if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                  else MaterialTheme.colorScheme.surfaceContainer,
                border =
                  if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                  else null,
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                      if (isDir) {
                        currentDir = f
                        searchQuery = ""
                      } else if (request.allowMultiple) {
                        selectedPaths =
                          if (isSelected) selectedPaths - f.absolutePath
                          else selectedPaths + f.absolutePath
                      } else {
                        val uri = fileToFsiShareableUri(context, f)
                        onFilesSelected(arrayOf(uri))
                      }
                    },
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = f.name,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = if (isDir) FontWeight.SemiBold else FontWeight.Normal,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (!isDir) {
                      Text(
                        text = BrowserPreferences.formatBytes(f.length()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  if (!isDir && request.allowMultiple) {
                    Icon(
                      imageVector = if (isSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                      contentDescription = if (isSelected) "Selected" else "Select",
                      tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
              }
            }
          }
        }

        // Footer
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.End,
        ) {
          TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Cancel")
          }
          if (request.allowMultiple) {
            Spacer(modifier = Modifier.width(8.dp))
            Button(
              onClick = {
                val uris =
                  selectedPaths
                    .mapNotNull { path -> File(path).takeIf { it.exists() && it.isFile } }
                    .map { fileToFsiShareableUri(context, it) }
                    .toTypedArray()
                onFilesSelected(uris)
              },
              enabled = selectedPaths.isNotEmpty(),
              modifier = Modifier.heightIn(min = 48.dp).testTag("fsi_file_selector_confirm"),
            ) {
              Text("Select (${selectedPaths.size})")
            }
          }
        }
      }
    }
  }
}
