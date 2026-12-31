package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.SignInActivity
import com.example.lanfilebox.cloud.BillingConfigManager
import com.example.lanfilebox.cloud.CloudAuthHelper
import com.example.lanfilebox.cloud.CloudRepository
import com.example.lanfilebox.cloud.MobileMoneyReceiptRules
import com.example.lanfilebox.cloud.MobileMoneyVerifier
import com.example.lanfilebox.cloud.PaymentSubmissionDoc
import com.example.lanfilebox.cloud.PreparedReceiptImages
import com.example.lanfilebox.cloud.ProEntitlementManager
import com.example.lanfilebox.cloud.ProFeature
import com.example.lanfilebox.cloud.ProStatusSnapshot
import com.example.lanfilebox.cloud.ReceiptDecisionStatus
import com.example.lanfilebox.cloud.SubscriptionPlan
import com.example.lanfilebox.cloud.SubscriptionRepository
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object PaywallPromptSession {
  @Volatile var autoPromptAttempted: Boolean = false
}

@Composable
fun ProUpgradeDialog(
  onOpenCloudSettings: () -> Unit,
  onDismiss: () -> Unit,
  highlightedFeature: ProFeature? = null,
  onOpenAdminConsole: (() -> Unit)? = null,
  isIntroPresentation: Boolean = false,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val subRepo = remember(context) { SubscriptionRepository(context) }

  val statusFlow = remember(context) { ProEntitlementManager.observeStatus(context) }
  val proStatus by statusFlow.collectAsStateWithLifecycle(initialValue = ProStatusSnapshot())
  val billingConfig by BillingConfigManager.config.collectAsStateWithLifecycle()

  LaunchedEffect(Unit) {
    BillingConfigManager.init(context)
  }

  var selectedPlan by remember { mutableStateOf(SubscriptionPlan.MONTHLY) }
  var trialClaimed by remember { mutableStateOf(false) }
  var isBusyTrial by remember { mutableStateOf(false) }
  var isSigningIn by remember { mutableStateOf(false) }
  var isVerifying by remember { mutableStateOf(false) }
  var preparedReceipt by remember { mutableStateOf<PreparedReceiptImages?>(null) }
  var statusBanner by remember { mutableStateOf<Pair<String, String>?>(null) } // (kind: ok|pending|error, msg)
  var userSubmissions by remember { mutableStateOf<List<PaymentSubmissionDoc>>(emptyList()) }

  val activeUid = proStatus.userUid
  LaunchedEffect(activeUid) {
    if (!activeUid.isNullOrBlank()) {
      trialClaimed = subRepo.checkTrialClaimed(context, activeUid)
      subRepo.observeUserPaymentSubmissions(activeUid).collect { list ->
        userSubmissions = list.take(5)
      }
    } else {
      trialClaimed = false
      userSubmissions = emptyList()
    }
  }

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri: Uri? ->
    if (uri != null) {
      statusBanner = null
      scope.launch {
        val prep = withContext(Dispatchers.IO) {
          MobileMoneyVerifier.prepareImagesFromUri(context, uri)
        }
        prep.onSuccess { preparedReceipt = it }
          .onFailure { err ->
            statusBanner = "error" to (err.localizedMessage ?: "Failed to load screenshot.")
          }
      }
    }
  }

  fun startGoogleSignIn(afterSignIn: () -> Unit = {}) {
    isSigningIn = true
    CloudAuthHelper.onGoogleSignInClicked(
      context = context,
      credentialManager = credentialManager,
      scope = scope,
      onAuthSuccess = {
        isSigningIn = false
        scope.launch(Dispatchers.IO) {
          runCatching {
            Firebase.auth.currentUser?.let { CloudRepository(context).ensureSignedInProfile(it) }
            CloudRepository(context).uploadPublicDeviceMetric(context)
          }
        }
        afterSignIn()
      },
      onAuthError = { msg ->
        isSigningIn = false
        statusBanner = "error" to msg
      },
      onAuthCancelled = { isSigningIn = false },
    )
  }

  fun claimTrialNow() {
    val user = Firebase.auth.currentUser
    if (user == null) {
      startGoogleSignIn { claimTrialNow() }
      return
    }
    if (isBusyTrial) return
    isBusyTrial = true
    statusBanner = null
    scope.launch {
      val res = withContext(Dispatchers.IO) {
        subRepo.claimFreeTrial(context, user)
      }
      isBusyTrial = false
      res.onSuccess {
        trialClaimed = true
        statusBanner = "ok" to "7-day free trial activated! All Pro tools are unlocked."
        scope.launch(Dispatchers.IO) {
          runCatching { CloudRepository(context).uploadPublicDeviceMetric(context) }
        }
      }.onFailure { err ->
        statusBanner = "error" to (err.localizedMessage ?: "Could not start 7-day trial.")
      }
    }
  }

  fun verifyReceiptNow() {
    val user = Firebase.auth.currentUser
    if (user == null) {
      startGoogleSignIn { statusBanner = "pending" to "Signed in! Tap Verify Payment with AI again." }
      return
    }
    val receipt = preparedReceipt ?: run {
      statusBanner = "error" to "Upload a Mobile Money payment screenshot first."
      return
    }
    if (isVerifying) return
    isVerifying = true
    statusBanner = null
    scope.launch {
      val aiRes = withContext(Dispatchers.IO) {
        MobileMoneyVerifier.analyzeReceipt(context, receipt.analysisBitmap, selectedPlan, billingConfig)
      }
      val extracted = aiRes.getOrElse { err ->
        isVerifying = false
        statusBanner = "error" to (err.localizedMessage ?: "AI verification failed.")
        return@launch
      }

      val normTx = MobileMoneyReceiptRules.normalizeTransactionId(extracted.transactionId)
      val usedTx = withContext(Dispatchers.IO) { subRepo.isTransactionUsed(normTx) }
      val decision = MobileMoneyReceiptRules.evaluateDecision(
        extracted = extracted,
        plan = selectedPlan,
        alreadyUsedTransaction = usedTx,
        billingConfig = billingConfig,
      )

      if (decision.status == ReceiptDecisionStatus.AUTO_APPROVE || decision.status == ReceiptDecisionStatus.PENDING_ADMIN_REVIEW) {
        val saveRes = withContext(Dispatchers.IO) {
          subRepo.submitPaymentAndApply(
            context = context,
            user = user,
            plan = selectedPlan,
            extracted = extracted,
            decision = decision,
            thumbnailBase64 = receipt.thumbnailBase64,
            billingConfig = billingConfig,
          )
        }
        saveRes.onSuccess {
          if (decision.status == ReceiptDecisionStatus.AUTO_APPROVE) {
            statusBanner = "ok" to "Verified & Unlocked! ${selectedPlan.displayName} is now active. ${decision.reason}"
            preparedReceipt = null
            scope.launch(Dispatchers.IO) {
              runCatching { CloudRepository(context).uploadPublicDeviceMetric(context) }
            }
          } else {
            statusBanner = "pending" to "${decision.reason} Admin will confirm and activate shortly."
            preparedReceipt = null
          }
        }.onFailure { err ->
          statusBanner = "error" to (err.localizedMessage ?: "Could not save verified payment.")
        }
      } else {
        statusBanner = "error" to decision.reason
      }
      isVerifying = false
    }
  }

  val accent = if (proStatus.isPro) EmeraldOnline else AmberAccent
  val daysLeft = proStatus.daysRemaining()

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("pro_upgrade_dialog"),
    title = {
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
            imageVector = Icons.Outlined.WorkspacePremium,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(24.dp),
          )
          Column {
            Text(
              text = if (isIntroPresentation && !proStatus.isPro) "Welcome to LAN FileBox Pro" else "LAN FileBox Pro",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = when {
                proStatus.isPro && daysLeft != null -> "${proStatus.planName} • $daysLeft days left"
                proStatus.isPro -> "${proStatus.planName} • Active"
                proStatus.isExpired -> "${proStatus.planName} • Renew below"
                isIntroPresentation -> "Try all Pro tools free for 7 days • See benefits below"
                else -> "Free Tier • Upgrade to unlock all tools"
              },
              style = MaterialTheme.typography.labelSmall,
              color = accent,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
        if (proStatus.isAdmin && onOpenAdminConsole != null) {
          IconButton(
            onClick = {
              onDismiss()
              onOpenAdminConsole()
            },
            modifier = Modifier.testTag("pro_dialog_open_admin_btn"),
          ) {
            Icon(
              Icons.Outlined.AdminPanelSettings,
              contentDescription = "Open Admin Console",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 500.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Highlighted locked feature banner if user clicked a disabled tool
        if (highlightedFeature != null && !proStatus.isPro) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = AmberAccent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Outlined.Lock, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(18.dp))
              Column {
                Text(
                  text = "${highlightedFeature.title} requires Pro",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = highlightedFeature.proSummary,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        // Status Feedback Banner
        statusBanner?.let { (kind, msg) ->
          val tint = when (kind) {
            "ok" -> EmeraldOnline
            "pending" -> AmberAccent
            else -> MaterialTheme.colorScheme.error
          }
          val icon = when (kind) {
            "ok" -> Icons.Outlined.CheckCircle
            "pending" -> Icons.Outlined.HourglassTop
            else -> Icons.Outlined.ErrorOutline
          }
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = tint.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("pro_status_banner"),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
              Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            }
          }
        }

        // 7-Day Free Trial CTA
        if (!proStatus.isPro && !trialClaimed) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text("Try Pro Free for 7 Days", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text(
                text = if (proStatus.isSignedIn) "One-time trial linked to your Google account and device."
                else "Sign in with Google first to start your one-time 7-day trial.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Button(
                onClick = { claimTrialNow() },
                enabled = !isBusyTrial && !isSigningIn,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pro_start_trial_btn"),
              ) {
                if (isBusyTrial || isSigningIn) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                  Spacer(Modifier.width(8.dp))
                } else {
                  Icon(
                    if (proStatus.isSignedIn) Icons.Outlined.AutoAwesome else Icons.AutoMirrored.Outlined.Login,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                }
                Text(
                  if (proStatus.isSignedIn) "Start 7-Day Free Trial" else "Sign In & Start 7-Day Trial",
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }

        // Uganda Mobile Money Pricing Plans
        Text("UGANDA MOBILE MONEY PLANS (UGX)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          SubscriptionPlan.PAID_PLANS.forEach { plan ->
            val selected = selectedPlan == plan
            val badgeText = billingConfig.badgeFor(plan)
            val priceText = billingConfig.priceLabelFor(plan)
            Surface(
              onClick = { selectedPlan = plan },
              shape = RoundedCornerShape(12.dp),
              color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("pro_plan_card_${plan.tier}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(plan.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    badgeText?.let { badge ->
                      Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = EmeraldOnline.copy(alpha = 0.16f),
                      ) {
                        Text(
                          badge,
                          style = MaterialTheme.typography.labelSmall,
                          color = EmeraldOnline,
                          fontWeight = FontWeight.Bold,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                      }
                    }
                  }
                  Text(
                    text = plan.durationDays?.let { "$it days access" } ?: "One-time • Never expires",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Text(
                  text = priceText,
                  style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                  fontWeight = FontWeight.Bold,
                  color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }

        // Payment Instructions Box
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Send ${billingConfig.priceLabelFor(selectedPlan)} via Mobile Money", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(billingConfig.countryNotice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column {
                Text(
                  text = billingConfig.recipientPhone,
                  style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                  fontWeight = FontWeight.ExtraBold,
                  color = MaterialTheme.colorScheme.primary,
                )
                Text("Name: ${billingConfig.recipientName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
              }
              OutlinedButton(
                onClick = {
                  val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                  cb?.setPrimaryClip(ClipData.newPlainText("Mobile Money Number", billingConfig.recipientPhone))
                  Toast.makeText(context, "Copied ${billingConfig.recipientPhone}", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("pro_copy_momo_btn"),
              ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy Mobile Money number", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Copy")
              }
            }

            Spacer(Modifier.height(4.dp))

            OutlinedButton(
              onClick = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
              },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pro_pick_receipt_btn"),
            ) {
              Icon(Icons.Outlined.UploadFile, contentDescription = "Upload payment screenshot", modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(if (preparedReceipt != null) "Change Screenshot" else "Upload Payment Screenshot")
            }

            preparedReceipt?.analysisBitmap?.let { bmp: Bitmap ->
              Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Selected payment screenshot preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(140.dp)
                  .clip(RoundedCornerShape(10.dp)),
              )
            }

            Button(
              onClick = { verifyReceiptNow() },
              enabled = preparedReceipt != null && !isVerifying && !isSigningIn,
              colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pro_verify_receipt_btn"),
            ) {
              if (isVerifying) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(8.dp))
                Text("Verifying with AI…")
              } else {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = "Verify payment with AI", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Verify Payment with AI", fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        // User's recent payment submissions
        if (userSubmissions.isNotEmpty()) {
          Text("YOUR RECENT SUBMISSIONS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
          userSubmissions.forEach { sub ->
            val badgeColor = when (sub.status) {
              "auto_approved", "approved" -> EmeraldOnline
              "pending_review" -> AmberAccent
              else -> MaterialTheme.colorScheme.error
            }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${sub.selectedPlan.replaceFirstChar { it.uppercase() }} • UGX ${"%,d".format(sub.amountUgx)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                  if (sub.transactionId.isNotBlank()) {
                    Text("TX: ${sub.transactionId}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                }
                Text(
                  text = sub.status.replace('_', ' ').uppercase(),
                  style = MaterialTheme.typography.labelSmall,
                  color = badgeColor,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Full Free vs Pro Benefits Matrix
        Text("WHAT PRO UNLOCKS (${ProFeature.entries.size} FEATURES)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ProFeature.entries.forEach { feature ->
          val unlocked = proStatus.hasFeature(feature)
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (feature == highlightedFeature) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth().testTag("pro_feature_row_${feature.name}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = if (unlocked) Icons.Outlined.CheckCircle else Icons.Outlined.Lock,
                contentDescription = null,
                tint = if (unlocked) EmeraldOnline else AmberAccent,
                modifier = Modifier.size(16.dp),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(feature.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text("Free: ${feature.freeSummary}  •  Pro: ${feature.proSummary}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (proStatus.isSignedIn) {
            onDismiss()
            onOpenCloudSettings()
          } else {
            SignInActivity.launch(context)
          }
        },
        modifier = Modifier.heightIn(min = 48.dp).testTag("pro_open_cloud_account_btn"),
      ) {
        Text(if (proStatus.isSignedIn) "Account & Sync" else "Sign In")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Close")
      }
    },
  )
}
