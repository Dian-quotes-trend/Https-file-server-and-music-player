package com.example.lanfilebox.cloud

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Credential Manager helpers strictly scoped for optional Settings Cloud Account sign-in.
 */
object CloudAuthHelper {
  private const val TAG = "CloudAuth"

  fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
  ) {
    if (Firebase.auth.currentUser != null) {
      onAuthSuccess()
      return
    }
    val activity = context.findActivity() ?: run {
      onUnauthenticated()
      return
    }
    val clientId =
      try {
        context.getString(R.string.default_web_client_id)
      } catch (_: Exception) {
        onUnauthenticated()
        return
      }
    val googleIdOption =
      GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
    scope.launch {
      try {
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
          Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
          onAuthSuccess()
        } else {
          onUnauthenticated()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        onUnauthenticated()
      }
    }
  }

  fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit = {},
  ) {
    val activity =
      context.findActivity()
        ?: run {
          onAuthError("Unable to launch Google Sign-In without an Activity context.")
          return
        }
    val clientId =
      try {
        context.getString(R.string.default_web_client_id)
      } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return
      }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()

    scope.launch {
      try {
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
          Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
          onAuthSuccess()
        } else {
          onAuthError("Unexpected credential type returned by Google Sign-In.")
        }
      } catch (e: GetCredentialCancellationException) {
        Log.w(TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
        onAuthCancelled()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Google Sign-In failed", e)
        onAuthError(e.localizedMessage ?: "Google Sign-In failed.")
      }
    }
  }

  fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
  ) {
    GoogleDriveAuthManager.disconnect()
    scope.launch {
      withContext(NonCancellable) {
        try {
          credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
          Log.w(TAG, "Failed to clear credential state: ${e.message}")
        } finally {
          GoogleDriveAuthManager.disconnect()
          Firebase.auth.signOut()
          onSignOutComplete()
        }
      }
    }
  }
}

/**
 * Per-UID scoped ViewModel instantiated ONLY while the user is signed in inside Settings.
 */
class CloudAccountViewModel(
  private val appContext: Context,
  private val userId: String,
  private val repository: CloudRepository = CloudRepository(appContext),
) : ViewModel() {

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  private val _statusBanner = MutableStateFlow<String?>(null)
  val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

  val driveAuthState: StateFlow<DriveAuthState> = GoogleDriveAuthManager.authState

  private val _driveFilesState =
    MutableStateFlow<CloudUiState<List<DriveFileEntry>>>(CloudUiState.Loading)
  val driveFilesState: StateFlow<CloudUiState<List<DriveFileEntry>>> = _driveFilesState.asStateFlow()

  private val _isDriveTransferring = MutableStateFlow(false)
  val isDriveTransferring: StateFlow<Boolean> = _isDriveTransferring.asStateFlow()

  init {
    val user = Firebase.auth.currentUser
    if (user != null && user.uid == userId) {
      viewModelScope.launch {
        repository.ensureSignedInProfile(user)
      }
      connectGoogleDrive(forceRefresh = false)
    }
  }

  val entitlementState: StateFlow<CloudUiState<UserEntitlementDoc>> =
    repository
      .observeEntitlement(userId)
      .map<UserEntitlementDoc, CloudUiState<UserEntitlementDoc>> { CloudUiState.Success(it) }
      .catch { error ->
        val firestoreError = unwrapFirestoreError(error)
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        emit(CloudUiState.Error(rootError.localizedMessage ?: "Failed to load plan tier."))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CloudUiState.Loading,
      )

  val backupsState: StateFlow<CloudUiState<List<SettingsBackupDoc>>> =
    repository
      .observeSettingsBackups(userId)
      .map<List<SettingsBackupDoc>, CloudUiState<List<SettingsBackupDoc>>> {
        CloudUiState.Success(it)
      }
      .catch { error ->
        val firestoreError = unwrapFirestoreError(error)
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        emit(CloudUiState.Error(rootError.localizedMessage ?: "Failed to load cloud backups."))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CloudUiState.Loading,
      )

  val cloudFilesState: StateFlow<CloudUiState<List<CloudUploadedFileDoc>>> =
    repository
      .observeCloudFiles(userId)
      .map<List<CloudUploadedFileDoc>, CloudUiState<List<CloudUploadedFileDoc>>> {
        CloudUiState.Success(it)
      }
      .catch { error ->
        val firestoreError = unwrapFirestoreError(error)
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        emit(CloudUiState.Error(rootError.localizedMessage ?: "Failed to load uploaded files."))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CloudUiState.Loading,
      )

  fun clearStatusBanner() {
    _statusBanner.value = null
  }

  fun backupSettingsToCloud(note: String, onMessage: (String) -> Unit) {
    if (_isBusy.value) return
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.uploadSettingsBackup(appContext, note)
      _isBusy.value = false
      res.onSuccess {
        val msg = "Settings backed up to your Google Cloud account."
        _statusBanner.value = msg
        onMessage(msg)
      }.onFailure { err ->
        val msg = err.localizedMessage ?: "Failed to back up settings."
        _statusBanner.value = msg
        onMessage(msg)
      }
    }
  }

  fun restoreSettingsBackup(
    backup: SettingsBackupDoc,
    onSettingsRestored: () -> Unit,
    onMessage: (String) -> Unit,
  ) {
    val res = repository.restoreSettingsBackup(appContext, backup)
    res.onSuccess { count ->
      onSettingsRestored()
      val msg = "Restored $count settings from ${backup.deviceName}."
      _statusBanner.value = msg
      onMessage(msg)
    }.onFailure { err ->
      val msg = err.localizedMessage ?: "Failed to restore settings backup."
      _statusBanner.value = msg
      onMessage(msg)
    }
  }

  fun deleteSettingsBackup(backupId: String, onMessage: (String) -> Unit) {
    viewModelScope.launch {
      val res = repository.deleteSettingsBackup(backupId)
      res.onSuccess {
        val msg = "Cloud backup deleted."
        _statusBanner.value = msg
        onMessage(msg)
      }.onFailure { err ->
        val msg = err.localizedMessage ?: "Failed to delete backup."
        _statusBanner.value = msg
        onMessage(msg)
      }
    }
  }

  fun uploadSmallFile(uri: Uri, note: String, onMessage: (String) -> Unit) {
    if (_isBusy.value) return
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.uploadSmallFileFromUri(appContext, uri, note)
      _isBusy.value = false
      res.onSuccess { name ->
        val msg = "Uploaded '$name' to cloud storage."
        _statusBanner.value = msg
        onMessage(msg)
      }.onFailure { err ->
        val msg = err.localizedMessage ?: "File upload failed."
        _statusBanner.value = msg
        onMessage(msg)
      }
    }
  }

  fun downloadCloudFile(file: CloudUploadedFileDoc, onMessage: (String) -> Unit) {
    val res = repository.downloadCloudFileToDownloads(appContext, file)
    res.onSuccess { location ->
      val msg = "Saved '${file.fileName}' to $location"
      _statusBanner.value = msg
      onMessage(msg)
    }.onFailure { err ->
      val msg = err.localizedMessage ?: "Failed to save file locally."
      _statusBanner.value = msg
      onMessage(msg)
    }
  }

  fun deleteCloudFile(fileId: String, onMessage: (String) -> Unit) {
    viewModelScope.launch {
      val res = repository.deleteCloudFile(fileId)
      res.onSuccess {
        val msg = "Cloud file deleted."
        _statusBanner.value = msg
        onMessage(msg)
      }.onFailure { err ->
        val msg = err.localizedMessage ?: "Failed to delete file."
        _statusBanner.value = msg
        onMessage(msg)
      }
    }
  }

  fun connectGoogleDrive(forceRefresh: Boolean = false) {
    val emailHint = Firebase.auth.currentUser?.email
    viewModelScope.launch {
      val state =
        GoogleDriveAuthManager.connectSilentlyOrPrepareResolution(
          context = appContext,
          emailHint = emailHint,
          forceRefresh = forceRefresh,
        )
      if (state is DriveAuthState.Connected) {
        refreshDriveFiles()
      }
    }
  }

  fun onDriveConsentResult(resultCode: Int, data: Intent?, onMessage: (String) -> Unit) {
    val emailHint = Firebase.auth.currentUser?.email
    val next = GoogleDriveAuthManager.handleResolutionResult(appContext, resultCode, data, emailHint)
    when (next) {
      is DriveAuthState.Connected -> {
        onMessage("Google Drive connected.")
        refreshDriveFiles()
      }
      is DriveAuthState.Error -> onMessage(next.message)
      else -> Unit
    }
  }

  fun refreshDriveFiles() {
    val emailHint = Firebase.auth.currentUser?.email
    viewModelScope.launch {
      _driveFilesState.value = CloudUiState.Loading
      val res =
        GoogleDriveAuthManager.executeWithFreshToken(appContext, emailHint) { token ->
          GoogleDriveClient.listFiles(
            accessToken = token,
            folderId = GoogleDriveClient.ROOT_FOLDER_ID,
            pageSize = 30,
          )
        }
      _driveFilesState.value =
        res.fold(
          onSuccess = { CloudUiState.Success(it) },
          onFailure = { err ->
            CloudUiState.Error(err.localizedMessage ?: "Failed to load Google Drive files.")
          },
        )
    }
  }

  fun uploadFileToGoogleDrive(uri: Uri, onMessage: (String) -> Unit) {
    if (_isDriveTransferring.value) return
    val emailHint = Firebase.auth.currentUser?.email
    viewModelScope.launch {
      _isDriveTransferring.value = true
      val res =
        GoogleDriveAuthManager.executeWithFreshToken(appContext, emailHint) { token ->
          GoogleDriveClient.uploadUri(
            context = appContext,
            accessToken = token,
            uri = uri,
            parentFolderId = GoogleDriveClient.ROOT_FOLDER_ID,
          )
        }
      _isDriveTransferring.value = false
      res.onSuccess { uploaded ->
        val msg = "Uploaded '${uploaded.name}' to Google Drive."
        _statusBanner.value = msg
        onMessage(msg)
        refreshDriveFiles()
      }.onFailure { err ->
        val msg = err.localizedMessage ?: "Google Drive upload failed."
        _statusBanner.value = msg
        onMessage(msg)
      }
    }
  }

  fun downloadFromGoogleDrive(entry: DriveFileEntry, onMessage: (String) -> Unit) {
    if (_isDriveTransferring.value) return
    val emailHint = Firebase.auth.currentUser?.email
    viewModelScope.launch {
      _isDriveTransferring.value = true
      val res =
        GoogleDriveAuthManager.executeWithFreshToken(appContext, emailHint) { token ->
          GoogleDriveClient.downloadToDownloads(appContext, token, entry)
        }
      _isDriveTransferring.value = false
      res.onSuccess { savedAt ->
        val msg = "Saved '${entry.effectiveDownloadName()}' to $savedAt"
        _statusBanner.value = msg
        onMessage(msg)
      }.onFailure { err ->
        val msg = err.localizedMessage ?: "Google Drive download failed."
        _statusBanner.value = msg
        onMessage(msg)
      }
    }
  }

  fun trashDriveFile(entry: DriveFileEntry, onMessage: (String) -> Unit) {
    if (_isDriveTransferring.value) return
    val emailHint = Firebase.auth.currentUser?.email
    viewModelScope.launch {
      _isDriveTransferring.value = true
      val res =
        GoogleDriveAuthManager.executeWithFreshToken(appContext, emailHint) { token ->
          GoogleDriveClient.trashFile(token, entry.id)
        }
      _isDriveTransferring.value = false
      res.onSuccess {
        val msg = "Moved '${entry.name}' to Google Drive Trash."
        _statusBanner.value = msg
        onMessage(msg)
        refreshDriveFiles()
      }.onFailure { err ->
        val msg = err.localizedMessage ?: "Could not delete file from Google Drive."
        _statusBanner.value = msg
        onMessage(msg)
      }
    }
  }

  fun signOut(credentialManager: CredentialManager, onSignOutComplete: () -> Unit) {
    CloudAuthHelper.signOut(credentialManager, viewModelScope, onSignOutComplete)
  }
}
