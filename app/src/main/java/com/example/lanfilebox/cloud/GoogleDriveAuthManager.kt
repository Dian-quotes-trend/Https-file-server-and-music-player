package com.example.lanfilebox.cloud

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface DriveAuthState {
  data object Disconnected : DriveAuthState

  data object Connecting : DriveAuthState

  data class NeedsConsent(
    val pendingIntent: PendingIntent,
    val accountEmail: String?,
  ) : DriveAuthState

  data class Connected(
    val accessToken: String,
    val accountEmail: String?,
    val connectedAtMs: Long,
  ) : DriveAuthState

  data class Error(val message: String) : DriveAuthState
}

/**
 * Manages in-memory Google Drive OAuth 2.0 access tokens via Play Services AuthorizationClient.
 * Tokens stay strictly in memory and are cleared immediately on sign-out.
 */
object GoogleDriveAuthManager {
  private const val TAG = "GoogleDriveAuth"
  const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive"
  private const val TOKEN_SOFT_TTL_MS = 45L * 60L * 1000L

  private val mutex = Mutex()
  private val _authState = MutableStateFlow<DriveAuthState>(DriveAuthState.Disconnected)
  val authState: StateFlow<DriveAuthState> = _authState.asStateFlow()

  @Volatile private var promptShownForUid: String? = null

  fun shouldAutoPromptConsent(uid: String): Boolean {
    if (promptShownForUid == uid) return false
    promptShownForUid = uid
    return true
  }

  fun disconnect() {
    promptShownForUid = null
    _authState.value = DriveAuthState.Disconnected
  }

  fun invalidateCachedToken() {
    if (_authState.value is DriveAuthState.Connected) {
      _authState.value = DriveAuthState.Disconnected
    }
  }

  suspend fun connectSilentlyOrPrepareResolution(
    context: Context,
    emailHint: String?,
    forceRefresh: Boolean = false,
  ): DriveAuthState {
    return mutex.withLock {
      val current = _authState.value
      val now = System.currentTimeMillis()
      if (
        !forceRefresh &&
          current is DriveAuthState.Connected &&
          now - current.connectedAtMs < TOKEN_SOFT_TTL_MS &&
          (emailHint.isNullOrBlank() ||
            current.accountEmail.isNullOrBlank() ||
            current.accountEmail.equals(emailHint, ignoreCase = true))
      ) {
        return@withLock current
      }

      _authState.value = DriveAuthState.Connecting
      val appCtx = context.applicationContext
      val authClient = Identity.getAuthorizationClient(appCtx)

      fun buildRequest(includeAccountHint: Boolean): AuthorizationRequest {
        val builder =
          AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_SCOPE)))
        if (includeAccountHint && !emailHint.isNullOrBlank()) {
          builder.setAccount(Account(emailHint.trim(), "com.google"))
        }
        return builder.build()
      }

      try {
        val result =
          try {
            authClient.authorize(buildRequest(includeAccountHint = !emailHint.isNullOrBlank())).await()
          } catch (hintErr: ApiException) {
            if (!emailHint.isNullOrBlank()) {
              Log.w(TAG, "Retrying Drive authorization without account hint (code=${hintErr.statusCode})")
              authClient.authorize(buildRequest(includeAccountHint = false)).await()
            } else {
              throw hintErr
            }
          }

        val pendingIntent = result.pendingIntent
        val nextState =
          when {
            result.hasResolution() && pendingIntent != null ->
              DriveAuthState.NeedsConsent(
                pendingIntent = pendingIntent,
                accountEmail = emailHint,
              )
            !result.accessToken.isNullOrBlank() ->
              DriveAuthState.Connected(
                accessToken = result.accessToken!!,
                accountEmail = result.toGoogleSignInAccount()?.email ?: emailHint,
                connectedAtMs = System.currentTimeMillis(),
              )
            else ->
              DriveAuthState.Error("Google Drive authorization returned no access token.")
          }
        _authState.value = nextState
        nextState
      } catch (e: CancellationException) {
        if (_authState.value is DriveAuthState.Connecting) {
          _authState.value = DriveAuthState.Disconnected
        }
        throw e
      } catch (e: ApiException) {
        Log.e(TAG, "Drive authorization failed with statusCode=${e.statusCode}")
        val err =
          DriveAuthState.Error(
            "Unable to authorize Google Drive (code ${e.statusCode}). Tap Connect to retry.",
          )
        _authState.value = err
        err
      } catch (e: Exception) {
        Log.e(TAG, "Drive authorization failed: ${e.javaClass.simpleName}")
        val err =
          DriveAuthState.Error(
            e.localizedMessage ?: "Failed to connect to Google Drive.",
          )
        _authState.value = err
        err
      }
    }
  }

  fun handleResolutionResult(
    context: Context,
    resultCode: Int,
    data: Intent?,
    emailHint: String?,
  ): DriveAuthState {
    if (resultCode != Activity.RESULT_OK || data == null) {
      val cancelled =
        DriveAuthState.Error("Google Drive permission was not granted. Tap Connect Google Drive to try again.")
      _authState.value = cancelled
      return cancelled
    }
    return try {
      val authClient = Identity.getAuthorizationClient(context.applicationContext)
      val result = authClient.getAuthorizationResultFromIntent(data)
      val token = result.accessToken
      if (!token.isNullOrBlank()) {
        val connected =
          DriveAuthState.Connected(
            accessToken = token,
            accountEmail = result.toGoogleSignInAccount()?.email ?: emailHint,
            connectedAtMs = System.currentTimeMillis(),
          )
        _authState.value = connected
        connected
      } else {
        val err = DriveAuthState.Error("Google Drive consent completed without an access token.")
        _authState.value = err
        err
      }
    } catch (e: ApiException) {
      Log.e(TAG, "Drive consent intent failed with statusCode=${e.statusCode}")
      val err = DriveAuthState.Error("Google Drive authorization failed (code ${e.statusCode}).")
      _authState.value = err
      err
    } catch (e: Exception) {
      Log.e(TAG, "Drive consent parsing failed: ${e.javaClass.simpleName}")
      val err = DriveAuthState.Error(e.localizedMessage ?: "Google Drive authorization failed.")
      _authState.value = err
      err
    }
  }

  suspend fun <T> executeWithFreshToken(
    context: Context,
    emailHint: String?,
    block: suspend (accessToken: String) -> Result<T>,
  ): Result<T> {
    val firstState = connectSilentlyOrPrepareResolution(context, emailHint, forceRefresh = false)
    val token =
      when (firstState) {
        is DriveAuthState.Connected -> firstState.accessToken
        is DriveAuthState.NeedsConsent ->
          return Result.failure(DriveConsentRequiredException(firstState.pendingIntent))
        is DriveAuthState.Error ->
          return Result.failure(IllegalStateException(firstState.message))
        DriveAuthState.Connecting,
        DriveAuthState.Disconnected ->
          return Result.failure(IllegalStateException("Google Drive is not connected yet."))
      }

    val firstAttempt = withContext(Dispatchers.IO) { block(token) }
    val exception = firstAttempt.exceptionOrNull()
    if (exception is DriveUnauthorizedException) {
      invalidateCachedToken()
      val refreshed = connectSilentlyOrPrepareResolution(context, emailHint, forceRefresh = true)
      if (refreshed is DriveAuthState.Connected) {
        return withContext(Dispatchers.IO) { block(refreshed.accessToken) }
      }
      if (refreshed is DriveAuthState.NeedsConsent) {
        return Result.failure(DriveConsentRequiredException(refreshed.pendingIntent))
      }
    }
    return firstAttempt
  }
}

class DriveConsentRequiredException(
  val pendingIntent: PendingIntent,
) : IllegalStateException("Google Drive permission required.")

class DriveUnauthorizedException(
  message: String,
) : IllegalStateException(message)
