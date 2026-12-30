package com.example.ui.hub

import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddToDrive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.lanfilebox.SafDriveManager
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.cloud.DriveAuthState
import com.example.lanfilebox.cloud.DriveConsentRequiredException
import com.example.lanfilebox.cloud.DriveFileEntry
import com.example.lanfilebox.cloud.GoogleDriveAuthManager
import com.example.lanfilebox.cloud.GoogleDriveClient
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val DRIVE_ID_GOOGLE_DRIVE = "google_drive"

data class DriveFolderBreadcrumb(
  val id: String,
  val label: String,
)

object GoogleDriveBrowserHelper {

  suspend fun listEntries(
    context: Context,
    emailHint: String?,
    folderId: String,
    query: String,
  ): Result<List<DriveFileEntry>> {
    return GoogleDriveAuthManager.executeWithFreshToken(context, emailHint) { token ->
      GoogleDriveClient.listFiles(
        accessToken = token,
        folderId = folderId,
        query = query,
        pageSize = 100,
      )
    }
  }

  suspend fun uploadMultipleUris(
    context: Context,
    emailHint: String?,
    uris: List<Uri>,
    parentFolderId: String,
  ): Pair<Int, String?> {
    var uploaded = 0
    var lastError: String? = null
    for (uri in uris) {
      val res =
        GoogleDriveAuthManager.executeWithFreshToken(context, emailHint) { token ->
          GoogleDriveClient.uploadUri(
            context = context,
            accessToken = token,
            uri = uri,
            parentFolderId = parentFolderId,
          )
        }
      if (res.isSuccess) {
        uploaded++
      } else {
        val err = res.exceptionOrNull()
        lastError =
          if (err is DriveConsentRequiredException) {
            "Google Drive permission required."
          } else {
            err?.localizedMessage ?: "Upload failed."
          }
      }
    }
    return uploaded to lastError
  }

  suspend fun uploadLocalOrSafFile(
    context: Context,
    emailHint: String?,
    entry: StorageOperations.FileEntry,
    localFile: File?,
    safTreeUri: Uri?,
    parentFolderId: String = GoogleDriveClient.ROOT_FOLDER_ID,
  ): Result<DriveFileEntry> {
    val fileToUpload: File =
      when {
        localFile != null && localFile.exists() && localFile.isFile -> localFile
        safTreeUri != null -> {
          val staged =
            withContext(Dispatchers.IO) {
              SafDriveManager.copySafDocToCacheFile(context, safTreeUri, entry.path)
            } ?: return Result.failure(IllegalStateException("Unable to read '${entry.name}' from external drive."))
          staged
        }
        else -> return Result.failure(IllegalStateException("Cannot access '${entry.name}' for upload."))
      }

    return GoogleDriveAuthManager.executeWithFreshToken(context, emailHint) { token ->
      GoogleDriveClient.uploadLocalFile(
        accessToken = token,
        file = fileToUpload,
        parentFolderId = parentFolderId,
      )
    }
  }

  suspend fun downloadForViewer(
    context: Context,
    emailHint: String?,
    entry: DriveFileEntry,
  ): Result<Pair<StorageOperations.FileEntry, File>> {
    return GoogleDriveAuthManager.executeWithFreshToken(context, emailHint) { token ->
      GoogleDriveClient.downloadToTempCache(context, token, entry).map { file ->
        val effectiveName = entry.effectiveDownloadName()
        val effectiveEntry =
          entry.toStorageFileEntry().copy(
            name = effectiveName,
            kind = StorageOperations.classifyKind(effectiveName, false),
            size = file.length(),
          )
        effectiveEntry to file
      }
    }
  }

  suspend fun downloadToDevice(
    context: Context,
    emailHint: String?,
    entry: DriveFileEntry,
  ): Result<String> {
    return GoogleDriveAuthManager.executeWithFreshToken(context, emailHint) { token ->
      GoogleDriveClient.downloadToDownloads(context, token, entry)
    }
  }

  suspend fun createFolder(
    context: Context,
    emailHint: String?,
    parentFolderId: String,
    folderName: String,
  ): Result<DriveFileEntry> {
    return GoogleDriveAuthManager.executeWithFreshToken(context, emailHint) { token ->
      GoogleDriveClient.createFolder(token, parentFolderId, folderName)
    }
  }

  suspend fun renameItem(
    context: Context,
    emailHint: String?,
    fileId: String,
    newName: String,
  ): Result<DriveFileEntry> {
    return GoogleDriveAuthManager.executeWithFreshToken(context, emailHint) { token ->
      GoogleDriveClient.renameFile(token, fileId, newName)
    }
  }

  suspend fun trashItems(
    context: Context,
    emailHint: String?,
    paths: List<String>,
  ): Pair<Int, String?> {
    var trashed = 0
    var lastError: String? = null
    for (p in paths) {
      val id = GoogleDriveClient.driveIdFromPath(p) ?: continue
      val res =
        GoogleDriveAuthManager.executeWithFreshToken(context, emailHint) { token ->
          GoogleDriveClient.trashFile(token, id)
        }
      if (res.isSuccess) {
        trashed++
      } else {
        lastError = res.exceptionOrNull()?.localizedMessage ?: "Delete failed."
      }
    }
    return trashed to lastError
  }
}

@Composable
fun GoogleDriveStatusBanner(
  driveAuthState: DriveAuthState,
  onConnectClick: () -> Unit,
  onConsentClick: (PendingIntent) -> Unit,
) {
  if (driveAuthState is DriveAuthState.Connected) return
  val isError = driveAuthState is DriveAuthState.Error
  val message =
    when (driveAuthState) {
      DriveAuthState.Connecting -> stringResource(R.string.badge_drive_connecting)
      is DriveAuthState.NeedsConsent -> stringResource(R.string.desc_google_drive_consent)
      is DriveAuthState.Error -> driveAuthState.message
      DriveAuthState.Disconnected -> stringResource(R.string.badge_drive_connecting)
      is DriveAuthState.Connected -> ""
    }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("hub_files_gdrive_status_banner"),
    color =
      if (isError) MaterialTheme.colorScheme.errorContainer
      else MaterialTheme.colorScheme.secondaryContainer,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color =
          if (isError) MaterialTheme.colorScheme.onErrorContainer
          else MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.weight(1f),
      )
      if (driveAuthState !is DriveAuthState.Connecting) {
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
          onClick = {
            if (driveAuthState is DriveAuthState.NeedsConsent) {
              onConsentClick(driveAuthState.pendingIntent)
            } else {
              onConnectClick()
            }
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("hub_files_gdrive_connect_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.AddToDrive,
            contentDescription = stringResource(R.string.action_connect_google_drive),
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.action_connect_google_drive))
        }
      }
    }
  }
}
