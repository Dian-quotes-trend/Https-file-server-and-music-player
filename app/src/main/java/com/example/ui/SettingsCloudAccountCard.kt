package com.example.ui

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AddToDrive
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.lanfilebox.cloud.CloudAccountViewModel
import com.example.lanfilebox.cloud.CloudAuthHelper
import com.example.lanfilebox.cloud.CloudLimits
import com.example.lanfilebox.cloud.CloudUiState
import com.example.lanfilebox.cloud.CloudUploadedFileDoc
import com.example.lanfilebox.cloud.DriveAuthState
import com.example.lanfilebox.cloud.DriveFileEntry
import com.example.lanfilebox.cloud.GoogleDriveAuthManager
import com.example.lanfilebox.cloud.SettingsBackupDoc
import com.example.lanfilebox.cloud.UserEntitlementDoc
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.example.lanfilebox.cloud.CloudRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun SettingsCloudAccountCard(
  onSettingsRestored: () -> Unit,
  onOpenBugReport: () -> Unit,
  onOpenProPlans: (() -> Unit)? = null,
  onToast: (String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var currentUser by remember { mutableStateOf(runCatching { Firebase.auth.currentUser }.getOrNull()) }
  var isSigningIn by remember { mutableStateOf(false) }
  var authError by remember { mutableStateOf<String?>(null) }

  DisposableEffect(Unit) {
    val auth = runCatching { Firebase.auth }.getOrNull()
    if (auth == null) {
      onDispose {}
    } else {
      val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        currentUser = firebaseAuth.currentUser
      }
      auth.addAuthStateListener(listener)
      onDispose { auth.removeAuthStateListener(listener) }
    }
  }

  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("settings_cloud_account_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector =
              if (currentUser != null) Icons.Outlined.CloudDone else Icons.Outlined.CloudUpload,
            contentDescription = stringResource(R.string.section_cloud_account),
            tint = if (currentUser != null) EmeraldOnline else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Column {
            Text(
              text = stringResource(R.string.section_cloud_account),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = stringResource(R.string.subtitle_cloud_account_optional),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color =
            (if (currentUser != null) EmeraldOnline else MaterialTheme.colorScheme.primary)
              .copy(alpha = 0.14f),
        ) {
          Text(
            text =
              if (currentUser != null) stringResource(R.string.badge_cloud_connected)
              else stringResource(R.string.badge_cloud_optional),
            style = MaterialTheme.typography.labelSmall,
            color = if (currentUser != null) EmeraldOnline else MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
          )
        }
      }

      if (currentUser == null) {
        SignedOutCloudSection(
          isSigningIn = isSigningIn,
          authError = authError,
          onSignInClick = {
            authError = null
            isSigningIn = true
            CloudAuthHelper.onGoogleSignInClicked(
              context = context,
              credentialManager = credentialManager,
              scope = scope,
              onAuthSuccess = {
                isSigningIn = false
                authError = null
                currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                scope.launch(Dispatchers.IO) {
                  runCatching { CloudRepository(context).uploadPublicDeviceMetric(context) }
                }
                onToast("Signed in to Google Cloud Account")
              },
              onAuthError = { msg ->
                isSigningIn = false
                authError = msg
                onToast(msg)
              },
              onAuthCancelled = {
                isSigningIn = false
              },
            )
          },
          onOpenBugReport = onOpenBugReport,
          onOpenProPlans = onOpenProPlans,
        )
      } else {
        val activeUser = currentUser!!
        key(activeUser.uid) {
          SignedInCloudSection(
            user = activeUser,
            credentialManager = credentialManager,
            onSettingsRestored = onSettingsRestored,
            onOpenBugReport = onOpenBugReport,
            onOpenProPlans = onOpenProPlans,
            onSignedOut = {
              currentUser = null
              onToast("Signed out of Cloud Account. Local server stays unaffected.")
            },
            onToast = onToast,
          )
        }
      }
    }
  }
}

@Composable
private fun SignedOutCloudSection(
  isSigningIn: Boolean,
  authError: String?,
  onSignInClick: () -> Unit,
  onOpenBugReport: () -> Unit,
  onOpenProPlans: (() -> Unit)? = null,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      text = stringResource(R.string.desc_cloud_account_signed_out),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (!authError.isNullOrBlank()) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().testTag("cloud_auth_error_banner"),
      ) {
        Text(
          text = authError,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.padding(10.dp),
        )
      }
    }

    Button(
      onClick = onSignInClick,
      enabled = !isSigningIn,
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cloud_google_sign_in_button"),
    ) {
      if (isSigningIn) {
        CircularProgressIndicator(
          modifier = Modifier.size(18.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.onPrimary,
        )
      } else {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.Login,
          contentDescription = stringResource(R.string.action_google_sign_in),
          modifier = Modifier.size(18.dp),
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Text(stringResource(R.string.action_google_sign_in), fontWeight = FontWeight.SemiBold)
    }

    Surface(
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.title_open_telemetry_bucket),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = stringResource(R.string.desc_open_telemetry_bucket),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        OutlinedButton(
          onClick = onOpenBugReport,
          modifier = Modifier.heightIn(min = 48.dp).testTag("cloud_card_report_bug_btn"),
        ) {
          Icon(
            imageVector = Icons.Outlined.BugReport,
            contentDescription = stringResource(R.string.action_report_bug),
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(stringResource(R.string.action_bug_short))
        }
      }
    }

    if (onOpenProPlans != null) {
      OutlinedButton(
        onClick = onOpenProPlans,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cloud_view_pro_plans_btn"),
      ) {
        Icon(
          imageVector = Icons.Outlined.WorkspacePremium,
          contentDescription = stringResource(R.string.action_view_pro_plans),
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.action_view_pro_plans))
      }
    }
  }
}

@Composable
private fun SignedInCloudSection(
  user: FirebaseUser,
  credentialManager: CredentialManager,
  onSettingsRestored: () -> Unit,
  onOpenBugReport: () -> Unit,
  onOpenProPlans: (() -> Unit)? = null,
  onSignedOut: () -> Unit,
  onToast: (String) -> Unit,
) {
  val context = LocalContext.current
  val appCtx = context.applicationContext
  val cloudVm: CloudAccountViewModel =
    viewModel(
      key = user.uid,
      factory = viewModelFactory { initializer { CloudAccountViewModel(appCtx, user.uid) } },
    )

  val entitlementState by cloudVm.entitlementState.collectAsStateWithLifecycle()
  val backupsState by cloudVm.backupsState.collectAsStateWithLifecycle()
  val filesState by cloudVm.cloudFilesState.collectAsStateWithLifecycle()
  val driveAuthState by cloudVm.driveAuthState.collectAsStateWithLifecycle()
  val driveFilesState by cloudVm.driveFilesState.collectAsStateWithLifecycle()
  val isDriveTransferring by cloudVm.isDriveTransferring.collectAsStateWithLifecycle()
  val isBusy by cloudVm.isBusy.collectAsStateWithLifecycle()

  var backupNote by remember { mutableStateOf("") }
  var fileNote by remember { mutableStateOf("") }

  val driveConsentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
      cloudVm.onDriveConsentResult(result.resultCode, result.data, onToast)
    }

  LaunchedEffect(user.uid, driveAuthState) {
    when (val dState = driveAuthState) {
      DriveAuthState.Disconnected -> cloudVm.connectGoogleDrive(forceRefresh = false)
      is DriveAuthState.NeedsConsent -> {
        if (GoogleDriveAuthManager.shouldAutoPromptConsent(user.uid)) {
          runCatching {
            driveConsentLauncher.launch(IntentSenderRequest.Builder(dState.pendingIntent).build())
          }.onFailure { err ->
            onToast(err.localizedMessage ?: "Unable to open Google Drive permission dialog.")
          }
        }
      }
      else -> Unit
    }
  }

  val driveUploadLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        cloudVm.uploadFileToGoogleDrive(uri = uri, onMessage = onToast)
      }
    }

  val filePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        cloudVm.uploadSmallFile(uri = uri, note = fileNote, onMessage = onToast)
        fileNote = ""
      }
    }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // 1. Account header & Sign Out
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth().testTag("cloud_signed_in_profile_box"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = user.displayName?.takeIf { it.isNotBlank() } ?: "Google Account",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!user.email.isNullOrBlank()) {
            Text(
              text = user.email!!,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        OutlinedButton(
          onClick = { cloudVm.signOut(credentialManager, onSignedOut) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("cloud_sign_out_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.Logout,
            contentDescription = stringResource(R.string.action_sign_out),
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.action_sign_out))
        }
      }
    }

    // 2. Plan & Monetization Readiness (read-only server entitlement)
    EntitlementStatusBox(entitlementState, onOpenProPlans = onOpenProPlans)

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

    // 3. Cloud Settings Backups
    Text(
      text = stringResource(R.string.section_cloud_settings_backup),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    OutlinedTextField(
      value = backupNote,
      onValueChange = { if (it.length <= CloudLimits.MAX_NOTE_CHARS) backupNote = it },
      label = { Text(stringResource(R.string.hint_cloud_backup_note)) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("cloud_backup_note_input"),
    )
    Button(
      onClick = {
        cloudVm.backupSettingsToCloud(note = backupNote, onMessage = onToast)
        backupNote = ""
      },
      enabled = !isBusy,
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cloud_backup_settings_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.Backup,
        contentDescription = stringResource(R.string.action_backup_settings_cloud),
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(stringResource(R.string.action_backup_settings_cloud), fontWeight = FontWeight.SemiBold)
    }

    when (val state = backupsState) {
      CloudUiState.Loading -> {
        Text(
          text = "Loading saved cloud settings…",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      is CloudUiState.Error -> {
        Text(
          text = state.message,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
      is CloudUiState.Success -> {
        if (state.data.isEmpty()) {
          Text(
            text = stringResource(R.string.empty_cloud_backups),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          state.data.take(5).forEach { backup ->
            CloudBackupRow(
              backup = backup,
              onRestore = {
                cloudVm.restoreSettingsBackup(
                  backup = backup,
                  onSettingsRestored = onSettingsRestored,
                  onMessage = onToast,
                )
              },
              onDelete = { cloudVm.deleteSettingsBackup(backup.id, onToast) },
            )
          }
        }
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

    // 3. Google Drive Automatic Sync & File Transfers
    GoogleDriveSettingsSection(
      driveAuthState = driveAuthState,
      driveFilesState = driveFilesState,
      isTransferring = isDriveTransferring,
      onConnectOrConsent = {
        when (val dState = driveAuthState) {
          is DriveAuthState.NeedsConsent -> {
            runCatching {
              driveConsentLauncher.launch(IntentSenderRequest.Builder(dState.pendingIntent).build())
            }.onFailure { err ->
              onToast(err.localizedMessage ?: "Unable to launch Google Drive authorization.")
            }
          }
          else -> cloudVm.connectGoogleDrive(forceRefresh = true)
        }
      },
      onRefresh = { cloudVm.refreshDriveFiles() },
      onUploadClick = { driveUploadLauncher.launch(arrayOf("*/*")) },
      onDownloadFile = { entry -> cloudVm.downloadFromGoogleDrive(entry, onToast) },
      onTrashFile = { entry -> cloudVm.trashDriveFile(entry, onToast) },
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

    // 5. Small File Cloud Upload (<= 512 KB Firestore cache)
    Text(
      text = stringResource(R.string.section_cloud_small_files),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    Text(
      text = stringResource(R.string.desc_cloud_small_files),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
      value = fileNote,
      onValueChange = { if (it.length <= CloudLimits.MAX_NOTE_CHARS) fileNote = it },
      label = { Text(stringResource(R.string.hint_cloud_file_note)) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("cloud_file_note_input"),
    )
    OutlinedButton(
      onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
      enabled = !isBusy,
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cloud_upload_file_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.CloudUpload,
        contentDescription = stringResource(R.string.action_upload_small_file),
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(stringResource(R.string.action_upload_small_file), fontWeight = FontWeight.SemiBold)
    }

    when (val state = filesState) {
      CloudUiState.Loading -> {
        Text(
          text = "Loading uploaded files…",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      is CloudUiState.Error -> {
        Text(
          text = state.message,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
      is CloudUiState.Success -> {
        if (state.data.isEmpty()) {
          Text(
            text = stringResource(R.string.empty_cloud_files),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          state.data.take(8).forEach { file ->
            CloudFileRow(
              file = file,
              formattedSize = Formatter.formatShortFileSize(context, file.sizeBytes),
              onDownload = { cloudVm.downloadCloudFile(file, onToast) },
              onDelete = { cloudVm.deleteCloudFile(file.id, onToast) },
            )
          }
        }
      }
    }

    OutlinedButton(
      onClick = onOpenBugReport,
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cloud_signed_in_bug_report_btn"),
    ) {
      Icon(
        imageVector = Icons.Outlined.BugReport,
        contentDescription = stringResource(R.string.action_report_bug),
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(stringResource(R.string.action_report_bug))
    }
  }
}

@Composable
private fun EntitlementStatusBox(
  state: CloudUiState<UserEntitlementDoc>,
  onOpenProPlans: (() -> Unit)? = null,
) {
  val doc = (state as? CloudUiState.Success)?.data ?: UserEntitlementDoc()
  val isPro = doc.active && doc.proFeaturesUnlocked
  val accent = if (isPro) EmeraldOnline else AmberAccent

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = accent.copy(alpha = 0.1f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag("cloud_entitlement_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.WorkspacePremium,
        contentDescription = stringResource(R.string.label_plan_status),
        tint = accent,
        modifier = Modifier.size(22.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = if (isPro) doc.planName else stringResource(R.string.plan_free_title),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            when (state) {
              CloudUiState.Loading -> "Checking subscription entitlement…"
              is CloudUiState.Error -> "Plan status unavailable offline"
              is CloudUiState.Success ->
                if (isPro) stringResource(R.string.plan_pro_desc)
                else stringResource(R.string.plan_free_desc)
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (onOpenProPlans != null) {
        TextButton(
          onClick = onOpenProPlans,
          modifier = Modifier.heightIn(min = 48.dp).testTag("cloud_entitlement_plans_btn"),
        ) {
          Text(stringResource(R.string.action_view_pro_plans), maxLines = 1)
        }
      }
    }
  }
}

@Composable
private fun CloudBackupRow(
  backup: SettingsBackupDoc,
  onRestore: () -> Unit,
  onDelete: () -> Unit,
) {
  val stamp =
    backup.updatedAt?.toDate()?.let {
      SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(it.time))
    } ?: "Pending sync"

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = backup.deviceName.ifBlank { "Device" },
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            buildString {
              append(stamp)
              append(" • v").append(backup.appVersion)
              if (!backup.note.isNullOrBlank()) {
                append(" • ").append(backup.note)
              }
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      OutlinedButton(
        onClick = onRestore,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Restore,
          contentDescription = stringResource(R.string.action_restore_short),
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(stringResource(R.string.action_restore_short))
      }
      IconButton(onClick = onDelete) {
        Icon(
          imageVector = Icons.Outlined.DeleteOutline,
          contentDescription = stringResource(R.string.action_delete_cloud_item),
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun CloudFileRow(
  file: CloudUploadedFileDoc,
  formattedSize: String,
  onDownload: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Description,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = file.fileName,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            buildString {
              append(formattedSize)
              if (!file.note.isNullOrBlank()) {
                append(" • ").append(file.note)
              }
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      IconButton(onClick = onDownload) {
        Icon(
          imageVector = Icons.Outlined.Download,
          contentDescription = stringResource(R.string.action_download_cloud_file),
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
      IconButton(onClick = onDelete) {
        Icon(
          imageVector = Icons.Outlined.DeleteOutline,
          contentDescription = stringResource(R.string.action_delete_cloud_item),
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun GoogleDriveSettingsSection(
  driveAuthState: DriveAuthState,
  driveFilesState: CloudUiState<List<DriveFileEntry>>,
  isTransferring: Boolean,
  onConnectOrConsent: () -> Unit,
  onRefresh: () -> Unit,
  onUploadClick: () -> Unit,
  onDownloadFile: (DriveFileEntry) -> Unit,
  onTrashFile: (DriveFileEntry) -> Unit,
) {
  val context = LocalContext.current
  val isConnected = driveAuthState is DriveAuthState.Connected
  val isConnecting = driveAuthState is DriveAuthState.Connecting
  val badgeColor =
    when (driveAuthState) {
      is DriveAuthState.Connected -> EmeraldOnline
      is DriveAuthState.Error -> MaterialTheme.colorScheme.error
      else -> AmberAccent
    }
  val badgeText =
    when (driveAuthState) {
      is DriveAuthState.Connected -> stringResource(R.string.badge_drive_connected)
      DriveAuthState.Connecting -> stringResource(R.string.badge_drive_connecting)
      is DriveAuthState.NeedsConsent -> stringResource(R.string.badge_drive_needs_permission)
      is DriveAuthState.Error -> "Action Needed"
      DriveAuthState.Disconnected -> "Not Connected"
    }

  Column(
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxWidth().testTag("cloud_google_drive_section"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Outlined.AddToDrive,
          contentDescription = stringResource(R.string.section_google_drive),
          tint = badgeColor,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = stringResource(R.string.section_google_drive),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = badgeColor.copy(alpha = 0.14f),
        ) {
          Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall,
            color = badgeColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        if (isConnected) {
          IconButton(
            onClick = onRefresh,
            modifier = Modifier.testTag("cloud_drive_refresh_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Refresh,
              contentDescription = stringResource(R.string.action_refresh_google_drive),
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }

    Text(
      text =
        when (driveAuthState) {
          is DriveAuthState.Connected ->
            stringResource(R.string.desc_google_drive_connected) +
              (driveAuthState.accountEmail?.let { " ($it)" } ?: "")
          is DriveAuthState.Error -> driveAuthState.message
          else -> stringResource(R.string.desc_google_drive_consent)
        },
      style = MaterialTheme.typography.bodySmall,
      color =
        if (driveAuthState is DriveAuthState.Error) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (!isConnected) {
      Button(
        onClick = onConnectOrConsent,
        enabled = !isConnecting,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cloud_drive_connect_button"),
      ) {
        if (isConnecting) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Icon(
            imageVector = Icons.Outlined.AddToDrive,
            contentDescription = stringResource(R.string.action_connect_google_drive),
            modifier = Modifier.size(18.dp),
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            if (isConnecting) stringResource(R.string.badge_drive_connecting)
            else stringResource(R.string.action_connect_google_drive),
          fontWeight = FontWeight.SemiBold,
        )
      }
    } else {
      Button(
        onClick = onUploadClick,
        enabled = !isTransferring,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cloud_drive_upload_button"),
      ) {
        if (isTransferring) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Icon(
            imageVector = Icons.Outlined.CloudUpload,
            contentDescription = stringResource(R.string.action_upload_google_drive),
            modifier = Modifier.size(18.dp),
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.action_upload_google_drive), fontWeight = FontWeight.SemiBold)
      }

      when (driveFilesState) {
        CloudUiState.Loading -> {
          Text(
            text = "Loading Google Drive files…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        is CloudUiState.Error -> {
          Text(
            text = driveFilesState.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
        is CloudUiState.Success -> {
          if (driveFilesState.data.isEmpty()) {
            Text(
              text = stringResource(R.string.empty_google_drive),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            driveFilesState.data.take(8).forEach { entry ->
              DriveFileRow(
                entry = entry,
                formattedSize =
                  if (entry.isFolder) "Folder"
                  else if (entry.sizeBytes > 0L) Formatter.formatShortFileSize(context, entry.sizeBytes)
                  else "Google Doc",
                isTransferring = isTransferring,
                onDownload = { onDownloadFile(entry) },
                onTrash = { onTrashFile(entry) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DriveFileRow(
  entry: DriveFileEntry,
  formattedSize: String,
  isTransferring: Boolean,
  onDownload: () -> Unit,
  onTrash: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = if (entry.isFolder) Icons.Outlined.Folder else Icons.Outlined.Description,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = entry.name,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            buildString {
              append(formattedSize)
              if (entry.modifiedDisplay.isNotBlank()) {
                append(" • ").append(entry.modifiedDisplay)
              }
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (!entry.isFolder) {
        IconButton(
          onClick = onDownload,
          enabled = !isTransferring,
        ) {
          Icon(
            imageVector = Icons.Outlined.Download,
            contentDescription = stringResource(R.string.action_download_google_drive),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      IconButton(
        onClick = onTrash,
        enabled = !isTransferring,
      ) {
        Icon(
          imageVector = Icons.Outlined.DeleteOutline,
          contentDescription = stringResource(R.string.action_trash_google_drive),
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

