package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.lanfilebox.cloud.ProEntitlementManager
import com.example.lanfilebox.cloud.ProFeature
import com.example.lanfilebox.cloud.ProStatusSnapshot
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline

@Composable
fun ProUpgradeDialog(
  onOpenCloudSettings: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val statusFlow = remember(context) { ProEntitlementManager.observeStatus(context) }
  val proStatus by statusFlow.collectAsStateWithLifecycle(initialValue = ProStatusSnapshot())

  val accent = if (proStatus.isPro) EmeraldOnline else AmberAccent

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("pro_upgrade_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.WorkspacePremium,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(24.dp),
        )
        Column {
          Text(
            text = stringResource(R.string.title_pro_plans),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              if (proStatus.isPro) "Active Plan: ${proStatus.planName}"
              else "Current Plan: ${proStatus.planName}",
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = accent.copy(alpha = 0.1f),
          border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text =
              when {
                proStatus.isPro -> "Your Google account has server-verified LAN FileBox Pro entitlements unlocked."
                proStatus.isSignedIn -> "Signed in on Free Tier. Pro entitlements are synced read-only from your Firebase account once activated."
                else -> "Sign in with Google under Settings -> Cloud Account to sync existing Pro entitlements or compare plan tiers."
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp),
          )
        }

        LazyColumn(
          modifier = Modifier.fillMaxWidth().height(250.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(ProFeature.entries, key = { it.name }) { feature ->
            val unlocked = proStatus.hasFeature(feature)
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
              modifier = Modifier.fillMaxWidth().testTag("pro_feature_row_${feature.name}"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = if (unlocked) Icons.Outlined.CheckCircle else Icons.Outlined.LockOpen,
                    contentDescription = null,
                    tint = if (unlocked) EmeraldOnline else AmberAccent,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = feature.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
                Text(
                  text = "Free: ${feature.freeSummary}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = "Pro: ${feature.proSummary}",
                  style = MaterialTheme.typography.labelSmall,
                  color = EmeraldOnline,
                  fontWeight = FontWeight.Medium,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onDismiss()
          onOpenCloudSettings()
        },
        modifier = Modifier.heightIn(min = 48.dp).testTag("pro_open_cloud_account_btn"),
      ) {
        Icon(
          imageVector = Icons.Outlined.WorkspacePremium,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (proStatus.isSignedIn) "Account & Restore" else "Sign In to Sync")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
  )
}
