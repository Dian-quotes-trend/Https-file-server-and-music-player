package com.example

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.lanfilebox.AccentColorBus
import com.example.lanfilebox.cloud.AdminConfig
import com.example.lanfilebox.cloud.CloudAuthHelper
import com.example.lanfilebox.cloud.CloudRepository
import com.example.lanfilebox.cloud.ProEntitlementManager
import com.example.lanfilebox.cloud.ProStatusSnapshot
import com.example.ui.AdminConsoleDialog
import com.example.ui.mouseBackForwardNavigation
import com.example.ui.mouseDragToScroll
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.ServerHubTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Dedicated full-screen Sign-In & Account screen launchable from ANY screen in the app
 * (Main app, lock-screen Server Hub, Music Player, Pro upgrade dialog, Browser, or Files).
 */
class SignInActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureLockScreenWindow()
    enableEdgeToEdge()
    val prefs = ServerPreferences(applicationContext)
    AccentColorBus.update(prefs.getAccentColorHex())
    setContent {
      val accentHex by AccentColorBus.accentHex.collectAsStateWithLifecycle()
      ServerHubTheme(
        preset = prefs.getHubThemePreset(),
        accentHex = accentHex,
      ) {
        SignInScreen(
          onClose = { finish() },
        )
      }
    }
  }

  @Suppress("DEPRECATION")
  private fun configureLockScreenWindow() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(true)
      setTurnScreenOn(true)
    } else {
      window.addFlags(
        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
          WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
      )
    }
  }

  companion object {
    fun launch(context: Context) {
      val intent = Intent(context, SignInActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (context !is android.app.Activity) {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      }
      context.startActivity(intent)
    }
  }
}

@Composable
fun SignInScreen(
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val statusFlow = remember(context) { ProEntitlementManager.observeStatus(context) }
  val proStatus by statusFlow.collectAsStateWithLifecycle(initialValue = ProStatusSnapshot())

  var isBusy by remember { mutableStateOf(false) }
  var statusMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) } // (isError, message)
  var showAdminConsole by remember { mutableStateOf(false) }

  val currentUser = remember(proStatus.userUid, proStatus.isSignedIn) {
    runCatching { Firebase.auth.currentUser }.getOrNull()
  }

  val scrollState = rememberScrollState()

  BackHandler { onClose() }

  Surface(
    modifier = Modifier
      .fillMaxSize()
      .mouseBackForwardNavigation(onBack = onClose)
      .testTag("sign_in_screen"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 560.dp)
          .fillMaxSize()
          .mouseDragToScroll(scrollState)
          .verticalScroll(scrollState)
          .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Top navigation row
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Start,
        ) {
          IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("sign_in_back_btn"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = "Back",
            )
          }
          Text(
            text = if (proStatus.isSignedIn) "Account" else "Sign In",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
        }

        // Brand emblem
        Surface(
          shape = CircleShape,
          color = if (proStatus.isSignedIn) EmeraldOnline.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
          border = BorderStroke(
            1.5.dp,
            if (proStatus.isSignedIn) EmeraldOnline.copy(alpha = 0.55f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
          ),
          modifier = Modifier.size(76.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (proStatus.isSignedIn) Icons.Outlined.VerifiedUser else Icons.Outlined.AccountCircle,
              contentDescription = if (proStatus.isSignedIn) "Signed in account" else "Sign in with Google",
              tint = if (proStatus.isSignedIn) EmeraldOnline else MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(40.dp),
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = if (proStatus.isSignedIn) {
              currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Signed-In User"
            } else {
              "Sign in to LAN FileBox"
            },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
          )
          Text(
            text = if (proStatus.isSignedIn) {
              proStatus.userEmail.orEmpty()
            } else {
              "Use your Google account to sync settings, unlock your 7-day Pro trial, and verify Mobile Money payments."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        statusMessage?.let { (isError, msg) ->
          val tint = if (isError) MaterialTheme.colorScheme.error else EmeraldOnline
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = tint.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("sign_in_status_banner"),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = if (isError) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        if (proStatus.isSignedIn) {
          // Account status card
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.WorkspacePremium,
                    contentDescription = null,
                    tint = if (proStatus.isPro) EmeraldOnline else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Text("Subscription Plan", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
                Text(
                  text = proStatus.planName,
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                  fontWeight = FontWeight.Bold,
                  color = if (proStatus.isPro) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (proStatus.isAdmin) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                      text = "Verified Admin (${AdminConfig.ADMIN_DISPLAY_EMAIL})",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
                Button(
                  onClick = { showAdminConsole = true },
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sign_in_open_admin_btn"),
                ) {
                  Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Open Admin Console", fontWeight = FontWeight.Bold)
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Button(
                  onClick = onClose,
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sign_in_done_btn"),
                ) {
                  Text("Continue")
                }
                OutlinedButton(
                  onClick = {
                    runCatching { Firebase.auth.signOut() }
                    statusMessage = false to "Signed out."
                  },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sign_in_signout_btn"),
                ) {
                  Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Sign Out")
                }
              }
            }
          }
        } else {
          // Primary Google Sign-In CTA
          Button(
            onClick = {
              isBusy = true
              statusMessage = null
              CloudAuthHelper.onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {
                  isBusy = false
                  statusMessage = false to "Signed in successfully!"
                  scope.launch(Dispatchers.IO) {
                    runCatching {
                      Firebase.auth.currentUser?.let { CloudRepository(context).ensureSignedInProfile(it) }
                      CloudRepository(context).uploadPublicDeviceMetric(context)
                    }
                  }
                },
                onAuthError = { msg ->
                  isBusy = false
                  statusMessage = true to msg
                },
                onAuthCancelled = {
                  isBusy = false
                },
              )
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("sign_in_google_btn"),
          ) {
            if (isBusy) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(Modifier.width(10.dp))
              Text("Signing in…", fontWeight = FontWeight.Bold)
            } else {
              Icon(Icons.AutoMirrored.Outlined.Login, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(Modifier.width(8.dp))
              Text("Continue with Google", fontWeight = FontWeight.Bold)
            }
          }

          // Clear sign-in benefits
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = "WHY SIGN IN",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
              SignInBenefitRow(Icons.Outlined.AutoAwesome, "7-Day Free Pro Trial", "Unlock every Pro tool on your device once signed in.")
              SignInBenefitRow(Icons.Outlined.CloudSync, "Settings & Accent Sync", "Back up preferences and restore on any Android device.")
              SignInBenefitRow(Icons.Outlined.ReceiptLong, "Mobile Money Verification", "Link receipts and subscriptions permanently to your account.")
              SignInBenefitRow(Icons.Outlined.AdminPanelSettings, "Admin Controls", "Full analytics, manual plan control, and billing settings for verified admin email.")
            }
          }
        }

        Spacer(Modifier.height(12.dp))
      }
    }
  }

  if (showAdminConsole) {
    AdminConsoleDialog(onDismiss = { showAdminConsole = false })
  }
}

@Composable
private fun SignInBenefitRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
) {
  Row(
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(20.dp).padding(top = 2.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}
