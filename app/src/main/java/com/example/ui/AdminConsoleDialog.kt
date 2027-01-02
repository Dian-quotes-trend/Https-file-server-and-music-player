package com.example.ui

import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.lanfilebox.cloud.AdminAccountEntitlement
import com.example.lanfilebox.cloud.AdminAnalyticsEngine
import com.example.lanfilebox.cloud.AdminConfig
import com.example.lanfilebox.cloud.AdminDeviceMetricDoc
import com.example.lanfilebox.cloud.BillingConfig
import com.example.lanfilebox.cloud.BillingConfigManager
import com.example.lanfilebox.cloud.DeviceEnvironmentFilter
import com.example.lanfilebox.cloud.PaymentSubmissionDoc
import com.example.lanfilebox.cloud.ProEntitlementManager
import com.example.lanfilebox.cloud.PublicBugReportDoc
import com.example.lanfilebox.cloud.SubscriptionPlan
import com.example.lanfilebox.cloud.SubscriptionRepository
import com.example.lanfilebox.cloud.TrialClaimDoc
import com.example.lanfilebox.cloud.UserProfileDoc
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AdminConsoleDialog(
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val user = remember { runCatching { Firebase.auth.currentUser }.getOrNull() }
  val isAdmin = AdminConfig.isAdminUser(user)
  val subRepo = remember(context) { SubscriptionRepository(context) }
  val liveBilling by BillingConfigManager.config.collectAsStateWithLifecycle()

  var selectedTab by remember { mutableIntStateOf(0) } // 0=Analytics, 1=Devices, 2=Proofs, 3=Bugs, 4=Billing
  var searchQuery by remember { mutableStateOf("") }
  var deviceFilter by remember { mutableStateOf("all") } // all | active7d | signed_in | pro
  var showEmulatorDevices by remember { mutableStateOf(false) }
  var devices by remember { mutableStateOf<List<AdminDeviceMetricDoc>>(emptyList()) }
  var users by remember { mutableStateOf<List<UserProfileDoc>>(emptyList()) }
  var entitlements by remember { mutableStateOf<List<AdminAccountEntitlement>>(emptyList()) }
  var trialClaims by remember { mutableStateOf<List<TrialClaimDoc>>(emptyList()) }
  var submissions by remember { mutableStateOf<List<PaymentSubmissionDoc>>(emptyList()) }
  var bugReports by remember { mutableStateOf<List<PublicBugReportDoc>>(emptyList()) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  var billPhone by remember { mutableStateOf(liveBilling.recipientPhone) }
  var billName by remember { mutableStateOf(liveBilling.recipientName) }
  var billNotice by remember { mutableStateOf(liveBilling.countryNotice) }
  var billMonthly by remember { mutableStateOf(liveBilling.monthlyPriceUgx.toString()) }
  var billQuarterly by remember { mutableStateOf(liveBilling.quarterlyPriceUgx.toString()) }
  var billLifetime by remember { mutableStateOf(liveBilling.lifetimePriceUgx.toString()) }
  var billSaving by remember { mutableStateOf(false) }
  var billLoadedOnce by remember { mutableStateOf(false) }

  LaunchedEffect(liveBilling) {
    if (!billLoadedOnce) {
      billPhone = liveBilling.recipientPhone
      billName = liveBilling.recipientName
      billNotice = liveBilling.countryNotice
      billMonthly = liveBilling.monthlyPriceUgx.toString()
      billQuarterly = liveBilling.quarterlyPriceUgx.toString()
      billLifetime = liveBilling.lifetimePriceUgx.toString()
      billLoadedOnce = true
    }
  }

  LaunchedEffect(isAdmin) {
    BillingConfigManager.init(context)
    if (!isAdmin) return@LaunchedEffect
    launch {
      runCatching {
        subRepo.observeAllDeviceMetrics().collect { devices = it }
      }.onFailure { errorMsg = it.localizedMessage }
    }
    launch {
      runCatching {
        subRepo.observeAllUsers().collect { users = it }
      }
    }
    launch {
      runCatching {
        subRepo.observeAllEntitlements().collect { entitlements = it }
      }.onFailure { if (errorMsg == null) errorMsg = it.localizedMessage }
    }
    launch {
      runCatching {
        subRepo.observeAllTrialClaims().collect { trialClaims = it }
      }.onFailure { if (errorMsg == null) errorMsg = it.localizedMessage }
    }
    launch {
      runCatching {
        subRepo.observeAllPaymentSubmissions().collect { submissions = it }
      }
    }
    launch {
      runCatching {
        subRepo.observeAllBugReports().collect { bugReports = it }
      }.onFailure { if (errorMsg == null) errorMsg = it.localizedMessage }
    }
  }

  val analytics = remember(devices, users, entitlements, trialClaims, submissions, liveBilling, showEmulatorDevices) {
    AdminAnalyticsEngine.compute(
      devices = devices,
      users = users,
      entitlements = entitlements,
      trialClaims = trialClaims,
      submissions = submissions,
      billingConfig = liveBilling,
      includeEmulators = showEmulatorDevices,
    )
  }

  val entByUid = remember(entitlements) { entitlements.associateBy({ it.userId }, { it.doc }) }
  val pendingCount = analytics.pendingReviewCount
  val openBugCount = remember(bugReports) { bugReports.count { !it.status.equals("resolved", ignoreCase = true) } }

  val visibleDevices = remember(devices, showEmulatorDevices) {
    if (showEmulatorDevices) devices
    else devices.filterNot { DeviceEnvironmentFilter.isEmulatorOrBuildMetric(it) }
  }

  val filteredDevices = remember(visibleDevices, searchQuery, deviceFilter) {
    val q = searchQuery.trim().lowercase(Locale.US)
    visibleDevices.filter { d ->
      val filterOk = when (deviceFilter) {
        "active7d" -> d.opensLast7Days > 0L || d.activeDaysLast7Days > 0L
        "signed_in" -> d.signedIn
        "pro" -> d.planTier != "free"
        else -> true
      }
      val searchOk = q.isEmpty() ||
        d.deviceName.lowercase(Locale.US).contains(q) ||
        d.countryName.lowercase(Locale.US).contains(q) ||
        d.linkedEmail.orEmpty().lowercase(Locale.US).contains(q) ||
        d.installId.lowercase(Locale.US).contains(q)
      filterOk && searchOk
    }
  }

  val orderedSubmissions = remember(submissions) {
    submissions.sortedWith(
      compareBy<PaymentSubmissionDoc> {
        when (it.status) {
          "pending_review" -> 0
          "auto_approved" -> 1
          "approved" -> 2
          else -> 3
        }
      }.thenByDescending { it.createdAt?.seconds ?: 0L },
    )
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier
        .fillMaxWidth(0.94f)
        .widthIn(max = 640.dp)
        .heightIn(max = 760.dp)
        .testTag("admin_console_dialog"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column {
              Text("Admin Cloud Console", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
              Text(
                text = AdminConfig.ADMIN_DISPLAY_EMAIL,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
          TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Close")
          }
        }

        if (!isAdmin) {
          Text(
            "Access denied. Sign in with verified Google account ${AdminConfig.ADMIN_DISPLAY_EMAIL} to open Admin controls.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
          )
        } else {
          errorMsg?.let { err ->
            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 2)
          }

          // Top KPI Strip (2x2)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminKpiCard("Devices / 7d", "${analytics.totalDevices} / ${analytics.active7dDevices}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            AdminKpiCard("Active Pro", analytics.activePaidSubscribers.toString(), EmeraldOnline, Modifier.weight(1f))
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminKpiCard(
              "Trial Conv.",
              String.format(Locale.US, "%.1f%% (%d/%d)", analytics.trialConversionRatePercent, analytics.convertedFromTrialCount, analytics.totalTrialsStarted),
              AmberAccent,
              Modifier.weight(1f),
            )
            AdminKpiCard("UGX Rev", "%,d".format(Locale.US, analytics.totalApprovedRevenueUgx), EmeraldOnline, Modifier.weight(1f))
          }

          ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            Tab(
              selected = selectedTab == 0,
              onClick = { selectedTab = 0 },
              text = { Text("Analytics", maxLines = 1) },
              icon = { Icon(Icons.Outlined.Analytics, contentDescription = null, modifier = Modifier.size(16.dp)) },
              modifier = Modifier.testTag("admin_tab_analytics"),
            )
            Tab(
              selected = selectedTab == 1,
              onClick = { selectedTab = 1 },
              text = { Text("Devices", maxLines = 1) },
              icon = { Icon(Icons.Outlined.Devices, contentDescription = null, modifier = Modifier.size(16.dp)) },
              modifier = Modifier.testTag("admin_tab_devices"),
            )
            Tab(
              selected = selectedTab == 2,
              onClick = { selectedTab = 2 },
              text = { Text(if (pendingCount > 0) "Proofs ($pendingCount)" else "Proofs", maxLines = 1) },
              icon = { Icon(Icons.Outlined.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp)) },
              modifier = Modifier.testTag("admin_tab_proofs"),
            )
            Tab(
              selected = selectedTab == 3,
              onClick = { selectedTab = 3 },
              text = { Text(if (openBugCount > 0) "Bugs ($openBugCount)" else "Bugs", maxLines = 1) },
              icon = { Icon(Icons.Outlined.BugReport, contentDescription = null, modifier = Modifier.size(16.dp)) },
              modifier = Modifier.testTag("admin_tab_bugs"),
            )
            Tab(
              selected = selectedTab == 4,
              onClick = { selectedTab = 4 },
              text = { Text("Billing", maxLines = 1) },
              icon = { Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(16.dp)) },
              modifier = Modifier.testTag("admin_tab_billing"),
            )
          }

          if (selectedTab == 0) {
            AdminAnalyticsDashboard(
              analytics = analytics,
              billingConfig = liveBilling,
              modifier = Modifier.weight(1f),
            )
          } else if (selectedTab == 1) {
            OutlinedTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              placeholder = { Text("Search device, email, country…") },
              leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("admin_search_input"),
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf("all" to "All", "active7d" to "Active 7d", "signed_in" to "Signed In", "pro" to "Pro/Trial").forEach { (id, lbl) ->
                FilterChip(
                  selected = deviceFilter == id,
                  onClick = { deviceFilter = id },
                  label = { Text(lbl) },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
              if (analytics.filteredEmulatorDevicesCount > 0) {
                FilterChip(
                  selected = !showEmulatorDevices,
                  onClick = { showEmulatorDevices = !showEmulatorDevices },
                  label = {
                    Text(
                      if (showEmulatorDevices) "Showing Emus (${analytics.filteredEmulatorDevicesCount})"
                      else "Emus Hidden (${analytics.filteredEmulatorDevicesCount})",
                    )
                  },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("admin_filter_emulators_chip"),
                )
              }
            }
            val devicesListState = rememberLazyListState()
            LazyColumn(
              state = devicesListState,
              modifier = Modifier.weight(1f).fillMaxWidth().mouseDragToScrollLazy(devicesListState),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(filteredDevices, key = { it.id.ifBlank { it.installId } }) { dev ->
                val targetUid = dev.linkedUserId?.takeIf { it.isNotBlank() }
                  ?: users.firstOrNull { !it.email.isNullOrBlank() && it.email.equals(dev.linkedEmail, ignoreCase = true) }?.userId
                val liveTier = targetUid?.let { uid ->
                  entByUid[uid]?.let { entDoc ->
                    ProEntitlementManager.fromEntitlement(isSignedIn = true, doc = entDoc).tier
                  }
                } ?: dev.planTier
                AdminDeviceRow(
                  device = dev.copy(planTier = liveTier),
                  onGrant = { plan ->
                    if (targetUid == null) {
                      Toast.makeText(context, "User must sign in with Google before activating a plan.", Toast.LENGTH_SHORT).show()
                    } else {
                      scope.launch {
                        val res = withContext(Dispatchers.IO) {
                          subRepo.adminGrantPlan(targetUid = targetUid, plan = plan, installIdToSync = dev.installId)
                        }
                        res.onSuccess { Toast.makeText(context, "Activated ${plan.displayName}", Toast.LENGTH_SHORT).show() }
                          .onFailure { Toast.makeText(context, it.localizedMessage ?: "Failed", Toast.LENGTH_SHORT).show() }
                      }
                    }
                  },
                  onRevoke = {
                    if (targetUid != null) {
                      scope.launch {
                        val res = withContext(Dispatchers.IO) {
                          subRepo.adminRevokePlan(targetUid = targetUid, installIdToSync = dev.installId)
                        }
                        res.onSuccess { Toast.makeText(context, "Revoked to Free Tier", Toast.LENGTH_SHORT).show() }
                          .onFailure { Toast.makeText(context, it.localizedMessage ?: "Failed", Toast.LENGTH_SHORT).show() }
                      }
                    }
                  },
                )
              }
            }
          } else if (selectedTab == 2) {
            val submissionsListState = rememberLazyListState()
            LazyColumn(
              state = submissionsListState,
              modifier = Modifier.weight(1f).fillMaxWidth().mouseDragToScrollLazy(submissionsListState),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(orderedSubmissions, key = { it.id }) { sub ->
                AdminSubmissionRow(
                  sub = sub,
                  onApprove = {
                    scope.launch {
                      val res = withContext(Dispatchers.IO) {
                        subRepo.adminReviewSubmission(sub, approve = true, note = "Verified by Admin")
                      }
                      res.onSuccess { Toast.makeText(context, "Approved & unlocked ${sub.selectedPlan}", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, it.localizedMessage ?: "Failed", Toast.LENGTH_SHORT).show() }
                    }
                  },
                  onReject = {
                    scope.launch {
                      val res = withContext(Dispatchers.IO) {
                        subRepo.adminReviewSubmission(sub, approve = false, note = "Proof did not match Mobile Money statement")
                      }
                      res.onSuccess { Toast.makeText(context, "Marked rejected", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, it.localizedMessage ?: "Failed", Toast.LENGTH_SHORT).show() }
                    }
                  },
                )
              }
            }
          } else if (selectedTab == 3) {
            AdminBugReportsTab(
              reports = bugReports,
              onSetResolved = { report, resolved ->
                scope.launch {
                  val res = withContext(Dispatchers.IO) {
                    subRepo.adminSetBugReportStatus(reportId = report.id, resolved = resolved)
                  }
                  res.onSuccess {
                    Toast.makeText(
                      context,
                      if (resolved) "Marked bug report resolved" else "Reopened bug report",
                      Toast.LENGTH_SHORT,
                    ).show()
                  }.onFailure {
                    Toast.makeText(context, it.localizedMessage ?: "Failed to update report", Toast.LENGTH_SHORT).show()
                  }
                }
              },
              modifier = Modifier.weight(1f),
            )
          } else {
            val billingScrollState = rememberScrollState()
            Column(
              modifier = Modifier.weight(1f).fillMaxWidth().mouseDragToScroll(billingScrollState).verticalScroll(billingScrollState),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Changes sync live to every user's upgrade screen and AI receipt verification.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              OutlinedTextField(
                value = billPhone,
                onValueChange = { billPhone = it },
                label = { Text("Payment Phone Number") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth().testTag("admin_billing_phone_input"),
              )
              OutlinedTextField(
                value = billName,
                onValueChange = { billName = it },
                label = { Text("Recipient Full Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_billing_name_input"),
              )
              OutlinedTextField(
                value = billNotice,
                onValueChange = { billNotice = it },
                label = { Text("Country / Network Notice") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_billing_notice_input"),
              )
              OutlinedTextField(
                value = billMonthly,
                onValueChange = { billMonthly = it.filter { ch -> ch.isDigit() } },
                label = { Text("Monthly Price (UGX)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("admin_billing_monthly_input"),
              )
              OutlinedTextField(
                value = billQuarterly,
                onValueChange = { billQuarterly = it.filter { ch -> ch.isDigit() } },
                label = { Text("3 Months Price (UGX)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("admin_billing_quarterly_input"),
              )
              OutlinedTextField(
                value = billLifetime,
                onValueChange = { billLifetime = it.filter { ch -> ch.isDigit() } },
                label = { Text("Lifetime Price (UGX)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("admin_billing_lifetime_input"),
              )
              Button(
                onClick = {
                  val m = billMonthly.toLongOrNull() ?: 0L
                  val q = billQuarterly.toLongOrNull() ?: 0L
                  val l = billLifetime.toLongOrNull() ?: 0L
                  val candidate = BillingConfig(
                    recipientPhone = billPhone.trim(),
                    recipientName = billName.trim(),
                    countryNotice = billNotice.trim(),
                    monthlyPriceUgx = m,
                    quarterlyPriceUgx = q,
                    lifetimePriceUgx = l,
                  )
                  val err = candidate.validate()
                  if (err != null) {
                    errorMsg = err
                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                    return@Button
                  }
                  errorMsg = null
                  billSaving = true
                  scope.launch {
                    val res = withContext(Dispatchers.IO) {
                      subRepo.adminSaveBillingConfig(context, candidate)
                    }
                    billSaving = false
                    res.onSuccess {
                      Toast.makeText(context, "Saved billing settings live!", Toast.LENGTH_SHORT).show()
                    }.onFailure { ex ->
                      val msg = ex.localizedMessage ?: "Failed to save billing settings."
                      errorMsg = msg
                      Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                  }
                },
                enabled = !billSaving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_billing_save_btn"),
              ) {
                Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (billSaving) "Saving…" else "Save Billing Settings", fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AdminKpiCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = accent.copy(alpha = 0.12f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
        fontWeight = FontWeight.Bold,
        color = accent,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun AdminDeviceRow(
  device: AdminDeviceMetricDoc,
  onGrant: (SubscriptionPlan) -> Unit,
  onRevoke: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(device.deviceName.ifBlank { device.deviceModel }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(
            text = "${device.countryName.ifBlank { device.countryCode }} • Android ${device.androidVersion} • v${device.appVersion}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (!device.linkedEmail.isNullOrBlank()) {
            Text(device.linkedEmail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          } else {
            Text("Guest (not signed in)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = (if (device.planTier == "free") Color(0xFF64748B) else EmeraldOnline).copy(alpha = 0.16f),
        ) {
          Text(
            text = device.planTier.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            color = if (device.planTier == "free") Color(0xFF94A3B8) else EmeraldOnline,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }
      Text(
        text = "Opens: ${device.totalOpens} (${device.opensLast7Days} last 7d) • Last active: ${device.lastActiveDate.ifBlank { "—" }}",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!device.linkedUserId.isNullOrBlank()) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedButton(onClick = { onGrant(SubscriptionPlan.TRIAL) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Trial 7d") }
          OutlinedButton(onClick = { onGrant(SubscriptionPlan.MONTHLY) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("+1 Mo") }
          OutlinedButton(onClick = { onGrant(SubscriptionPlan.QUARTERLY) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("+3 Mo") }
          Button(onClick = { onGrant(SubscriptionPlan.LIFETIME) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Lifetime") }
          if (device.planTier != "free") {
            TextButton(onClick = onRevoke, modifier = Modifier.heightIn(min = 48.dp)) {
              Text("Revoke", color = MaterialTheme.colorScheme.error)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AdminSubmissionRow(
  sub: PaymentSubmissionDoc,
  onApprove: () -> Unit,
  onReject: () -> Unit,
) {
  val thumbBitmap = remember(sub.receiptThumbBase64) {
    sub.receiptThumbBase64?.takeIf { it.isNotBlank() }?.let { b64 ->
      runCatching {
        val bytes = Base64.decode(b64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
      }.getOrNull()
    }
  }
  val statusColor = when (sub.status) {
    "auto_approved", "approved" -> EmeraldOnline
    "pending_review" -> AmberAccent
    else -> MaterialTheme.colorScheme.error
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = sub.userEmail.ifBlank { sub.userDisplayName.ifBlank { sub.userId.take(10) } },
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = sub.status.replace('_', ' ').uppercase(Locale.US),
          style = MaterialTheme.typography.labelSmall,
          color = statusColor,
          fontWeight = FontWeight.Bold,
        )
      }
      Text(
        text = "Plan: ${sub.selectedPlan.uppercase()} • Sent: UGX ${"%,d".format(Locale.US, sub.amountUgx)} / ${"%,d".format(Locale.US, sub.expectedAmountUgx)} • ${(sub.confidenceScore * 100).toInt()}% conf",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
      )
      Text(
        text = "Recipient: ${sub.recipientName} (${sub.recipientPhone}) • Network: ${sub.network}\nTX ID: ${sub.transactionId.ifBlank { "Missing" }}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (sub.aiSummary.isNotBlank()) {
        Text("AI: ${sub.aiSummary}", style = MaterialTheme.typography.bodySmall)
      }
      thumbBitmap?.let { bmp ->
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = "Receipt proof thumbnail",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(8.dp)),
        )
      }
      if (sub.status == "pending_review" || sub.status == "auto_approved") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (sub.status == "pending_review") {
            Button(
              onClick = onApprove,
              colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline),
              modifier = Modifier.heightIn(min = 48.dp).testTag("admin_approve_sub_${sub.id}"),
            ) {
              Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Approve")
            }
          }
          OutlinedButton(
            onClick = onReject,
            modifier = Modifier.heightIn(min = 48.dp).testTag("admin_reject_sub_${sub.id}"),
          ) {
            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(4.dp))
            Text("Reject", color = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }
}
