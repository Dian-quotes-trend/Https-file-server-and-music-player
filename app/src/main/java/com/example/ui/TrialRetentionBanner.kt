package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.cloud.BillingConfig
import com.example.lanfilebox.cloud.ProEntitlementManager.TrialRetentionPrompt
import com.example.lanfilebox.cloud.SubscriptionPlan
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline

@Composable
fun TrialRetentionBanner(
  prompt: TrialRetentionPrompt,
  billingConfig: BillingConfig,
  onUpgradeNow: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent = if (prompt is TrialRetentionPrompt.ExpiringSoon) AmberAccent else EmeraldOnline
  val monthlyPrice = billingConfig.priceLabelFor(SubscriptionPlan.MONTHLY)
  val title = when (prompt) {
    is TrialRetentionPrompt.ExpiringSoon ->
      if (prompt.hoursRemaining <= 1) "Your 7-Day Trial ends in <1 hour"
      else "Your 7-Day Trial ends in ${prompt.hoursRemaining}h"
    is TrialRetentionPrompt.ExpiredRecently ->
      "Your 7-Day Pro Trial has ended"
  }
  val body = when (prompt) {
    is TrialRetentionPrompt.ExpiringSoon ->
      "Upgrade from $monthlyPrice/mo to keep Music Player, File Viewer, Browser & unlimited calls uninterrupted."
    is TrialRetentionPrompt.ExpiredRecently ->
      "Unlock Music Player, File Viewer, Browser & unlimited calls anytime from $monthlyPrice/mo via Mobile Money."
  }
  val ctaLabel = if (prompt is TrialRetentionPrompt.ExpiringSoon) "Upgrade Now" else "Renew Pro"

  val gradient = Brush.horizontalGradient(
    colors = listOf(
      accent.copy(alpha = 0.16f),
      MaterialTheme.colorScheme.surfaceContainerHigh,
    ),
  )

  Surface(
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    tonalElevation = 2.dp,
    modifier = modifier.fillMaxWidth().testTag("trial_retention_banner"),
  ) {
    Column(
      modifier = Modifier.background(gradient).padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = if (prompt is TrialRetentionPrompt.ExpiringSoon) Icons.Outlined.Schedule else Icons.Outlined.WorkspacePremium,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
        text = body,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = onUpgradeNow,
          colors = ButtonDefaults.buttonColors(containerColor = accent),
          modifier = Modifier.heightIn(min = 48.dp).testTag("trial_nudge_upgrade_btn"),
        ) {
          Icon(Icons.Outlined.WorkspacePremium, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(5.dp))
          Text(ctaLabel, fontWeight = FontWeight.Bold)
        }
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.heightIn(min = 48.dp).testTag("trial_nudge_dismiss_btn"),
        ) {
          Text("Later")
        }
      }
    }
  }
}
