package com.example.ui.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.FolderDelete
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.DeviceStats
import com.example.R
import com.example.lanfilebox.DuplicateFileGroup
import com.example.lanfilebox.DuplicateFileItem
import com.example.lanfilebox.EmptyFolderItem
import com.example.lanfilebox.StorageCleanupAnalyzer
import com.example.lanfilebox.StorageCleanupExecutionResult
import com.example.lanfilebox.StorageCleanupScanProgress
import com.example.lanfilebox.StorageCleanupScanResult
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeRegistry
import com.example.lanfilebox.StorageVolumeType
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CleanupWizardStep {
  SCANNING,
  REVIEW,
  CONFIRM,
  SUMMARY,
}

private enum class CleanupReviewTab {
  DUPLICATES,
  EMPTY_FOLDERS,
}

@Composable
fun StorageCleanupWizardDialog(
  volumes: List<StorageVolumeInfo>,
  onDismiss: () -> Unit,
  onCleanupCompleted: (StorageCleanupExecutionResult) -> Unit = {},
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var activeVolumes by remember(volumes) {
    mutableStateOf(
      volumes.ifEmpty {
        runCatching { StorageVolumeRegistry.refresh(context) }.getOrDefault(emptyList())
      }
    )
  }
  var step by remember { mutableStateOf(CleanupWizardStep.SCANNING) }
  var reviewTab by remember { mutableStateOf(CleanupReviewTab.DUPLICATES) }
  var scanNonce by remember { mutableIntStateOf(0) }
  var progress by remember {
    mutableStateOf(
      StorageCleanupScanProgress(
        currentDriveLabel = "",
        phaseLabel = "Preparing mounted drives…",
        filesScanned = 0,
        foldersScanned = 0,
        hashCandidatesDone = 0,
        hashCandidatesTotal = 0,
      )
    )
  }
  var scanResult by remember { mutableStateOf<StorageCleanupScanResult?>(null) }
  var selectedDupKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
  var selectedFolderKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
  var isExecuting by remember { mutableStateOf(false) }
  var executionResult by remember { mutableStateOf<StorageCleanupExecutionResult?>(null) }

  fun applySmartKeepOldest(result: StorageCleanupScanResult): Set<String> {
    return buildSet {
      for (group in result.duplicateGroups) {
        val sortedByAge =
          group.items.sortedWith(
            compareBy<DuplicateFileItem> { if (it.lastModifiedMs > 0L) it.lastModifiedMs else Long.MAX_VALUE }
              .thenBy { !it.isSuggestedKeep }
          )
        val keepKey = sortedByAge.firstOrNull()?.key
        for (item in group.items) {
          if (item.writable && item.key != keepKey) {
            add(item.key)
          }
        }
      }
    }
  }

  fun applyKeepNewest(result: StorageCleanupScanResult): Set<String> {
    return buildSet {
      for (group in result.duplicateGroups) {
        val keepKey =
          group.items.maxByOrNull { it.lastModifiedMs }?.key ?: group.items.firstOrNull()?.key
        for (item in group.items) {
          if (item.writable && item.key != keepKey) {
            add(item.key)
          }
        }
      }
    }
  }

  LaunchedEffect(scanNonce) {
    step = CleanupWizardStep.SCANNING
    executionResult = null
    val latestVolumes =
      withContext(Dispatchers.IO) {
        runCatching { StorageVolumeRegistry.refresh(context) }.getOrDefault(activeVolumes)
      }
    if (latestVolumes.isNotEmpty()) {
      activeVolumes = latestVolumes
    }
    val result =
      withContext(Dispatchers.IO) {
        StorageCleanupAnalyzer.scanMountedDrives(
          volumes = activeVolumes,
          context = context,
          onProgress = { p -> progress = p },
        )
      }
    scanResult = result
    // Pre-select suggested extra duplicate copies (oldest copy kept) and all writable empty folders
    selectedDupKeys =
      buildSet {
        result.duplicateGroups.forEach { group ->
          group.items.forEach { item ->
            if (item.writable && !item.isSuggestedKeep) add(item.key)
          }
        }
      }
    selectedFolderKeys =
      buildSet {
        result.emptyFolders.forEach { folder ->
          if (folder.writable) add(folder.key)
        }
      }
    reviewTab =
      if (result.duplicateGroups.isEmpty() && result.emptyFolders.isNotEmpty()) {
        CleanupReviewTab.EMPTY_FOLDERS
      } else {
        CleanupReviewTab.DUPLICATES
      }
    step = CleanupWizardStep.REVIEW
  }

  val selectedDupItems =
    remember(scanResult, selectedDupKeys) {
      scanResult?.duplicateGroups
        ?.flatMap { it.items }
        ?.filter { it.key in selectedDupKeys }
        .orEmpty()
    }
  val selectedFolderItems =
    remember(scanResult, selectedFolderKeys) {
      scanResult?.emptyFolders
        ?.filter { it.key in selectedFolderKeys }
        .orEmpty()
    }
  val selectedReclaimBytes = remember(selectedDupItems) { selectedDupItems.sumOf { it.sizeBytes } }
  val allCopiesSelectedGroupCount =
    remember(scanResult, selectedDupKeys) {
      scanResult?.duplicateGroups?.count { group ->
        group.items.isNotEmpty() && group.items.all { it.key in selectedDupKeys }
      } ?: 0
    }

  fun handleBack() {
    when (step) {
      CleanupWizardStep.CONFIRM -> if (!isExecuting) step = CleanupWizardStep.REVIEW
      CleanupWizardStep.SUMMARY -> onDismiss()
      CleanupWizardStep.SCANNING, CleanupWizardStep.REVIEW -> onDismiss()
    }
  }

  Dialog(
    onDismissRequest = { if (!isExecuting) onDismiss() },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    BackHandler(enabled = !isExecuting) { handleBack() }

    Surface(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .testTag("cleanup_wizard_dialog"),
      color = MaterialTheme.colorScheme.background,
    ) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
          modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
        ) {
          // Wizard Header + Stepper
          Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp,
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = { handleBack() },
                  enabled = !isExecuting,
                  modifier = Modifier.testTag("cleanup_wizard_close"),
                ) {
                  Icon(
                    imageVector =
                      if (step == CleanupWizardStep.CONFIRM) Icons.AutoMirrored.Outlined.ArrowBack
                      else Icons.Outlined.Close,
                    contentDescription = "Close cleanup wizard",
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(R.string.cleanup_wizard_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text =
                      "${activeVolumes.count { it.readable }}/${activeVolumes.size} mounted drive(s) accessible",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Icon(
                  imageVector = Icons.Outlined.CleaningServices,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(end = 12.dp).size(22.dp),
                )
              }

              WizardStepperRow(
                currentStep = step,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

          // Step Body
          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (step) {
              CleanupWizardStep.SCANNING -> {
                ScanningStepContent(
                  volumes = activeVolumes,
                  progress = progress,
                  onCancel = onDismiss,
                )
              }

              CleanupWizardStep.REVIEW -> {
                val result = scanResult
                if (result != null) {
                  ReviewStepContent(
                    result = result,
                    reviewTab = reviewTab,
                    onSelectTab = { reviewTab = it },
                    selectedDupKeys = selectedDupKeys,
                    selectedFolderKeys = selectedFolderKeys,
                    selectedReclaimBytes = selectedReclaimBytes,
                    onToggleDupKey = { key ->
                      selectedDupKeys =
                        if (key in selectedDupKeys) selectedDupKeys - key else selectedDupKeys + key
                    },
                    onToggleFolderKey = { key ->
                      selectedFolderKeys =
                        if (key in selectedFolderKeys) selectedFolderKeys - key else selectedFolderKeys + key
                    },
                    onKeepOldest = { selectedDupKeys = applySmartKeepOldest(result) },
                    onKeepNewest = { selectedDupKeys = applyKeepNewest(result) },
                    onClearDupSelection = { selectedDupKeys = emptySet() },
                    onSelectAllFolders = {
                      selectedFolderKeys = result.emptyFolders.filter { it.writable }.map { it.key }.toSet()
                    },
                    onClearFolderSelection = { selectedFolderKeys = emptySet() },
                  )
                }
              }

              CleanupWizardStep.CONFIRM -> {
                ConfirmStepContent(
                  selectedFiles = selectedDupItems,
                  selectedFolders = selectedFolderItems,
                  reclaimBytes = selectedReclaimBytes,
                  allCopiesSelectedGroupCount = allCopiesSelectedGroupCount,
                  isExecuting = isExecuting,
                )
              }

              CleanupWizardStep.SUMMARY -> {
                val exec = executionResult
                if (exec != null) {
                  SummaryStepContent(
                    result = exec,
                    onRescan = { scanNonce++ },
                    onDone = onDismiss,
                  )
                }
              }
            }
          }

          // Bottom Wizard Action Bar
          if (step == CleanupWizardStep.REVIEW || step == CleanupWizardStep.CONFIRM) {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              tonalElevation = 3.dp,
            ) {
              Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  if (step == CleanupWizardStep.REVIEW) {
                    TextButton(
                      onClick = { scanNonce++ },
                      modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_wizard_rescan"),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(stringResource(R.string.cleanup_action_rescan))
                    }

                    val totalSelected = selectedDupItems.size + selectedFolderItems.size
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      if (reviewTab == CleanupReviewTab.DUPLICATES && (scanResult?.emptyFolders?.isNotEmpty() == true)) {
                        OutlinedButton(
                          onClick = { reviewTab = CleanupReviewTab.EMPTY_FOLDERS },
                          modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_next_empty_folders"),
                        ) {
                          Text("Empty (${scanResult?.emptyFolders?.size ?: 0})")
                        }
                      }
                      Button(
                        onClick = { step = CleanupWizardStep.CONFIRM },
                        enabled = totalSelected > 0,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_proceed_confirm"),
                      ) {
                        Text(
                          if (totalSelected > 0) "Clean ($totalSelected)"
                          else "Nothing Selected"
                        )
                      }
                    }
                  } else {
                    OutlinedButton(
                      onClick = { step = CleanupWizardStep.REVIEW },
                      enabled = !isExecuting,
                      modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_back_review"),
                    ) {
                      Text("Back to Review")
                    }
                    Button(
                      onClick = {
                        if (isExecuting) return@Button
                        isExecuting = true
                        scope.launch {
                          val outcome =
                            withContext(Dispatchers.IO) {
                              StorageCleanupAnalyzer.executeCleanup(
                                duplicateFilesToDelete = selectedDupItems,
                                emptyFoldersToDelete = selectedFolderItems,
                                context = context,
                              )
                            }
                          executionResult = outcome
                          isExecuting = false
                          step = CleanupWizardStep.SUMMARY
                          onCleanupCompleted(outcome)
                        }
                      },
                      enabled = !isExecuting,
                      colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                      modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_execute_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        if (isExecuting) "Cleaning…"
                        else stringResource(R.string.cleanup_action_clean_now)
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun WizardStepperRow(
  currentStep: CleanupWizardStep,
  modifier: Modifier = Modifier,
) {
  val stepIndex =
    when (currentStep) {
      CleanupWizardStep.SCANNING -> 0
      CleanupWizardStep.REVIEW -> 1
      CleanupWizardStep.CONFIRM, CleanupWizardStep.SUMMARY -> 2
    }
  val labels =
    listOf(
      stringResource(R.string.cleanup_step_scan),
      stringResource(R.string.cleanup_step_review),
      stringResource(R.string.cleanup_step_clean),
    )
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    labels.forEachIndexed { idx, label ->
      val done = idx < stepIndex || (currentStep == CleanupWizardStep.SUMMARY && idx == 2)
      val active = idx == stepIndex && currentStep != CleanupWizardStep.SUMMARY
      val badgeColor =
        when {
          done -> EmeraldOnline
          active -> MaterialTheme.colorScheme.primary
          else -> MaterialTheme.colorScheme.outlineVariant
        }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f),
      ) {
        Surface(
          shape = CircleShape,
          color = badgeColor.copy(alpha = if (done || active) 0.2f else 0.12f),
          border = BorderStroke(1.dp, badgeColor),
          modifier = Modifier.size(24.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            if (done) {
              Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = EmeraldOnline,
                modifier = Modifier.size(16.dp),
              )
            } else {
              Text(
                text = "${idx + 1}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = if (active || done) FontWeight.SemiBold else FontWeight.Normal,
          color =
            if (active || done) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun ScanningStepContent(
  volumes: List<StorageVolumeInfo>,
  progress: StorageCleanupScanProgress,
  onCancel: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    CircularProgressIndicator(modifier = Modifier.size(48.dp))
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = progress.phaseLabel,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "${progress.filesScanned} files • ${progress.foldersScanned} folders scanned",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (progress.hashCandidatesTotal > 0) {
      Spacer(modifier = Modifier.height(10.dp))
      LinearProgressIndicator(
        progress = {
          (progress.hashCandidatesDone.toFloat() / progress.hashCandidatesTotal.toFloat()).coerceIn(0f, 1f)
        },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "SHA-256 check ${progress.hashCandidatesDone} / ${progress.hashCandidatesTotal}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.height(18.dp))
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      volumes.forEach { vol ->
        DriveBadgeChip(label = vol.label, type = vol.type, readable = vol.readable)
      }
    }
    Spacer(modifier = Modifier.height(20.dp))
    OutlinedButton(
      onClick = onCancel,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_scan_cancel"),
    ) {
      Text(stringResource(R.string.action_cancel))
    }
  }
}

@Composable
private fun ReviewStepContent(
  result: StorageCleanupScanResult,
  reviewTab: CleanupReviewTab,
  onSelectTab: (CleanupReviewTab) -> Unit,
  selectedDupKeys: Set<String>,
  selectedFolderKeys: Set<String>,
  selectedReclaimBytes: Long,
  onToggleDupKey: (String) -> Unit,
  onToggleFolderKey: (String) -> Unit,
  onKeepOldest: () -> Unit,
  onKeepNewest: () -> Unit,
  onClearDupSelection: () -> Unit,
  onSelectAllFolders: () -> Unit,
  onClearFolderSelection: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    // Summary & Mounted Drives Strip
    Surface(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${DeviceStats.formatBytes(selectedReclaimBytes)} selected to reclaim",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text =
                "${selectedDupKeys.size} duplicate(s) • ${selectedFolderKeys.size} empty folder(s) • ${result.totalFilesScanned} files scanned",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          result.drives.forEach { d ->
            DriveBadgeChip(
              label =
                if (d.readable) "${d.label} (${d.filesScanned})"
                else "${d.label} (Locked)",
              type = d.type,
              readable = d.readable,
            )
          }
        }
      }
    }

    // Tab Switcher: Duplicates vs Empty Folders
    SingleChoiceSegmentedButtonRow(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
    ) {
      SegmentedButton(
        selected = reviewTab == CleanupReviewTab.DUPLICATES,
        onClick = { onSelectTab(CleanupReviewTab.DUPLICATES) },
        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
        icon = { Icon(Icons.Outlined.FileCopy, contentDescription = null, modifier = Modifier.size(16.dp)) },
        label = { Text("Duplicates (${result.duplicateGroups.size})", maxLines = 1) },
        modifier = Modifier.testTag("cleanup_tab_duplicates"),
      )
      SegmentedButton(
        selected = reviewTab == CleanupReviewTab.EMPTY_FOLDERS,
        onClick = { onSelectTab(CleanupReviewTab.EMPTY_FOLDERS) },
        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
        icon = { Icon(Icons.Outlined.FolderOff, contentDescription = null, modifier = Modifier.size(16.dp)) },
        label = { Text("Empty Folders (${result.emptyFolders.size})", maxLines = 1) },
        modifier = Modifier.testTag("cleanup_tab_empty_folders"),
      )
    }

    // Preset Action Pills
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 12.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (reviewTab == CleanupReviewTab.DUPLICATES) {
        OutlinedButton(
          onClick = onKeepOldest,
          enabled = result.duplicateGroups.isNotEmpty(),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_preset_keep_oldest"),
        ) {
          Text("Keep Oldest")
        }
        OutlinedButton(
          onClick = onKeepNewest,
          enabled = result.duplicateGroups.isNotEmpty(),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_preset_keep_newest"),
        ) {
          Text("Keep Newest")
        }
        TextButton(
          onClick = onClearDupSelection,
          enabled = selectedDupKeys.isNotEmpty(),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_clear_duplicates"),
        ) {
          Text("Clear")
        }
      } else {
        OutlinedButton(
          onClick = onSelectAllFolders,
          enabled = result.emptyFolders.any { it.writable },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_select_all_folders"),
        ) {
          Text("Select All Empty")
        }
        TextButton(
          onClick = onClearFolderSelection,
          enabled = selectedFolderKeys.isNotEmpty(),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_clear_folders"),
        ) {
          Text("Clear")
        }
      }
    }

    // Main List Area
    if (reviewTab == CleanupReviewTab.DUPLICATES) {
      if (result.duplicateGroups.isEmpty()) {
        CleanupEmptyState(
          message = stringResource(R.string.cleanup_empty_duplicates),
          tip = "All files across your accessible mounted drives have unique content.",
        )
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("cleanup_duplicates_list"),
          contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(result.duplicateGroups, key = { it.groupId }) { group ->
            DuplicateGroupCard(
              group = group,
              selectedKeys = selectedDupKeys,
              onToggleItem = onToggleDupKey,
            )
          }
        }
      }
    } else {
      if (result.emptyFolders.isEmpty()) {
        CleanupEmptyState(
          message = stringResource(R.string.cleanup_empty_folders),
          tip = "No empty directories were detected across your mounted drives.",
        )
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("cleanup_empty_folders_list"),
          contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(result.emptyFolders, key = { it.key }) { folder ->
            EmptyFolderRowCard(
              folder = folder,
              selected = folder.key in selectedFolderKeys,
              onToggle = { onToggleFolderKey(folder.key) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DuplicateGroupCard(
  group: DuplicateFileGroup,
  selectedKeys: Set<String>,
  onToggleItem: (String) -> Unit,
) {
  val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
  val allSelected = group.items.all { it.key in selectedKeys }
  val leadName = group.items.firstOrNull()?.name ?: "Duplicate set"

  OutlinedCard(
    modifier = Modifier.fillMaxWidth().testTag("cleanup_dup_group_${group.groupId.take(16)}"),
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.outlinedCardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (allSelected) AmberAccent
          else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = leadName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              "${group.items.size} copies • ${DeviceStats.formatBytes(group.sizeBytes)} each • Save up to ${DeviceStats.formatBytes(group.maxReclaimableBytes)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
          Text(
            text = group.sha256.take(8),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }

      if (allSelected) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = AmberAccent.copy(alpha = 0.14f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.WarningAmber,
              contentDescription = null,
              tint = AmberAccent,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "All copies selected — uncheck one if you want to keep a copy.",
              style = MaterialTheme.typography.labelSmall,
              color = AmberAccent,
            )
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

      group.items.forEach { item ->
        val checked = item.key in selectedKeys
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable(enabled = item.writable) { onToggleItem(item.key) }
              .padding(vertical = 4.dp, horizontal = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Checkbox(
            checked = checked,
            onCheckedChange = if (item.writable) { _ -> onToggleItem(item.key) } else null,
            enabled = item.writable,
            modifier = Modifier.minimumInteractiveComponentSize(),
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = item.driveLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
              )
              if (!checked && item.isSuggestedKeep) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = EmeraldOnline.copy(alpha = 0.16f),
                ) {
                  Text(
                    text = "Keep",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldOnline,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                  )
                }
              }
              if (!item.writable) {
                Icon(
                  imageVector = Icons.Outlined.Lock,
                  contentDescription = "Read-only drive",
                  tint = AmberAccent,
                  modifier = Modifier.size(14.dp),
                )
              }
            }
            Text(
              text = item.relPath,
              style = MaterialTheme.typography.bodySmall,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            if (item.lastModifiedMs > 0L) {
              Text(
                text = dateFmt.format(Date(item.lastModifiedMs)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyFolderRowCard(
  folder: EmptyFolderItem,
  selected: Boolean,
  onToggle: () -> Unit,
) {
  OutlinedCard(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 56.dp)
        .clip(RoundedCornerShape(14.dp))
        .clickable(enabled = folder.writable, onClick = onToggle),
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.outlinedCardColors(
      containerColor =
        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
          else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Checkbox(
        checked = selected,
        onCheckedChange = if (folder.writable) { _ -> onToggle() } else null,
        enabled = folder.writable,
        modifier = Modifier.minimumInteractiveComponentSize(),
      )
      Icon(
        imageVector = Icons.Outlined.FolderDelete,
        contentDescription = null,
        tint = if (folder.writable) MaterialTheme.colorScheme.primary else AmberAccent,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = folder.driveLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
          )
          if (folder.containsEmptySubfolders) {
            Text(
              text = "• Nested empty tree",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (!folder.writable) {
            Icon(
              imageVector = Icons.Outlined.Lock,
              contentDescription = "Read-only drive",
              tint = AmberAccent,
              modifier = Modifier.size(14.dp),
            )
          }
        }
        Text(
          text = folder.relPath,
          style = MaterialTheme.typography.bodySmall,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun ConfirmStepContent(
  selectedFiles: List<DuplicateFileItem>,
  selectedFolders: List<EmptyFolderItem>,
  reclaimBytes: Long,
  allCopiesSelectedGroupCount: Int,
  isExecuting: Boolean,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    OutlinedCard(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.outlinedCardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
      ),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Ready to Clean Storage",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "Estimated space to free: ${DeviceStats.formatBytes(reclaimBytes)}",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Text(
          text = "• ${selectedFiles.size} duplicate file(s) will be deleted",
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          text = "• ${selectedFolders.size} empty folder(s) will be removed",
          style = MaterialTheme.typography.bodyMedium,
        )
        val affectedDrives =
          (selectedFiles.map { it.driveLabel } + selectedFolders.map { it.driveLabel }).distinct()
        if (affectedDrives.isNotEmpty()) {
          Text(
            text = "• Drives affected: ${affectedDrives.joinToString(", ")}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    if (allCopiesSelectedGroupCount > 0) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = AmberAccent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.65f)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = AmberAccent,
          )
          Text(
            text =
              "Warning: In $allCopiesSelectedGroupCount duplicate group(s), ALL copies are marked for deletion. Go back if you intended to keep an original.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }

    if (isExecuting) {
      LinearProgressIndicator(
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
      )
      Text(
        text = "Deleting selected items safely…",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Text(
        text = "Deleted files and empty folders cannot be restored. Unchecked copies stay untouched.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun SummaryStepContent(
  result: StorageCleanupExecutionResult,
  onRescan: () -> Unit,
  onDone: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector =
        if (result.failedCount == 0) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
      contentDescription = null,
      tint = if (result.failedCount == 0) EmeraldOnline else AmberAccent,
      modifier = Modifier.size(56.dp),
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
      text =
        if (result.failedCount == 0) "Cleanup Complete"
        else "Cleanup Finished with Notices",
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Bold,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "Reclaimed ${DeviceStats.formatBytes(result.reclaimedBytes)}",
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.primary,
      fontWeight = FontWeight.SemiBold,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text =
        "Removed ${result.deletedFilesCount} duplicate file(s) and ${result.deletedFoldersCount} empty folder(s).",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (result.failures.isNotEmpty()) {
      Spacer(modifier = Modifier.height(12.dp))
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          result.failures.take(4).forEach { msg ->
            Text(
              text = "• $msg",
              style = MaterialTheme.typography.labelSmall,
              color = AmberAccent,
            )
          }
        }
      }
    }
    Spacer(modifier = Modifier.height(20.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      OutlinedButton(
        onClick = onRescan,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_summary_rescan"),
      ) {
        Text(stringResource(R.string.cleanup_action_rescan))
      }
      Button(
        onClick = onDone,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("cleanup_summary_done"),
      ) {
        Text(stringResource(R.string.walkthrough_done))
      }
    }
  }
}

@Composable
private fun CleanupEmptyState(
  message: String,
  tip: String,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(28.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = Icons.Outlined.CheckCircle,
      contentDescription = null,
      tint = EmeraldOnline,
      modifier = Modifier.size(48.dp),
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = message,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = tip,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun DriveBadgeChip(
  label: String,
  type: StorageVolumeType,
  readable: Boolean,
) {
  val icon =
    when (type) {
      StorageVolumeType.USB_OTG -> Icons.Outlined.Usb
      StorageVolumeType.SD_CARD -> Icons.Outlined.SdCard
      StorageVolumeType.INTERNAL -> Icons.Outlined.Storage
    }
  Surface(
    shape = RoundedCornerShape(999.dp),
    color =
      if (readable) MaterialTheme.colorScheme.surfaceContainerHighest
      else AmberAccent.copy(alpha = 0.14f),
    border =
      BorderStroke(
        width = 1.dp,
        color = if (readable) MaterialTheme.colorScheme.outlineVariant else AmberAccent,
      ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = type.name,
        tint = if (readable) MaterialTheme.colorScheme.primary else AmberAccent,
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}
