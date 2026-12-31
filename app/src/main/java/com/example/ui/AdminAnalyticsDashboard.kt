package com.example.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.cloud.AdminAnalyticsSummary
import com.example.lanfilebox.cloud.BillingConfig
import com.example.lanfilebox.cloud.PlanTierSummary
import com.example.lanfilebox.cloud.SubscriberAnalyticsRow
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import java.util.Locale

private val SkyTrial = Color(0xFF38BDF8)
private val VioletQuarterly = Color(0xFFA78BFA)
private val SlateMuted = Color(0xFF64748B)

@Composable
fun AdminAnalyticsDashboard(
  analytics: AdminAnalyticsSummary,
  billingConfig: BillingConfig,
  modifier: Modifier = Modifier,
) {
  val scrollState = rememberScrollState()
  var rosterFilter by remember { mutableStateOf("paid") } // paid | trial | converted | expired | all

  val filteredRoster = remember(analytics.subscriberRoster, rosterFilter) {
    when (rosterFilter) {
      "paid" -> analytics.subscriberRoster.filter { it.isPaid }
      "trial" -> analytics.subscriberRoster.filter { it.isTrial }
      "converted" -> analytics.subscriberRoster.filter { it.convertedFromTrial }
      "expired" -> analytics.subscriberRoster.filter { it.isExpired }
      else -> analytics.subscriberRoster
    }
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .mouseDragToScroll(scrollState)
      .verticalScroll(scrollState)
      .testTag("admin_analytics_dashboard"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 1. Hero Ring Chart + Active Subscriber & Trial Conversion Callouts
    SubscriberHealthHeroCard(analytics = analytics, currency = billingConfig.currency)

    // 2. Trial Conversion Funnel
    TrialConversionFunnelCard(analytics = analytics)

    // 3. Plan Tier & Revenue Mix
    PlanTierRevenueCard(analytics = analytics, billingConfig = billingConfig)

    // 4. AI Verification & Acquisition Source Breakdown
    AiPipelineAndSourcesCard(analytics = analytics)

    // 5. Top Regions & Engagement Snapshot
    RegionsAndEngagementCard(analytics = analytics)

    // 6. Active Pro & Trial Subscriber Roster
    SubscriberRosterCard(
      roster = filteredRoster,
      totalRosterCount = analytics.subscriberRoster.size,
      selectedFilter = rosterFilter,
      onFilterChange = { rosterFilter = it },
    )
  }
}

@Composable
private fun SubscriberHealthHeroCard(
  analytics: AdminAnalyticsSummary,
  currency: String,
) {
  val totalAccounts = (
    analytics.activePaidSubscribers +
      analytics.activeTrialSubscribers +
      analytics.expiredPaidCount +
      analytics.expiredTrialCount +
      analytics.freeUsersCount
    ).coerceAtLeast(1)

  val paidShare by animateFloatAsState(
    targetValue = analytics.activePaidSubscribers.toFloat() / totalAccounts.toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessLow),
    label = "paidShare",
  )
  val trialShare by animateFloatAsState(
    targetValue = analytics.activeTrialSubscribers.toFloat() / totalAccounts.toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessLow),
    label = "trialShare",
  )
  val expiredShare by animateFloatAsState(
    targetValue = (analytics.expiredPaidCount + analytics.expiredTrialCount).toFloat() / totalAccounts.toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessLow),
    label = "expiredShare",
  )

  val cardBg = Brush.linearGradient(
    colors = listOf(
      MaterialTheme.colorScheme.surfaceContainerHigh,
      MaterialTheme.colorScheme.surfaceContainerLow,
    ),
  )

  Surface(
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth().testTag("admin_analytics_hero_card"),
  ) {
    Column(
      modifier = Modifier
        .background(cardBg)
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(
            imageVector = Icons.Outlined.TrendingUp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "Subscriber & Conversion Pulse",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
        }
        if (analytics.expiringSoonCount > 0) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = AmberAccent.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.4f)),
          ) {
            Text(
              text = "${analytics.expiringSoonCount} expiring <=72h",
              style = MaterialTheme.typography.labelSmall,
              color = AmberAccent,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Animated Donut Ring
        Box(
          modifier = Modifier.size(106.dp),
          contentAlignment = Alignment.Center,
        ) {
          val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
          Canvas(modifier = Modifier.size(96.dp)) {
            val strokeWidth = 11.dp.toPx()
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

            drawArc(
              color = trackColor,
              startAngle = 0f,
              sweepAngle = 360f,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            var startAngle = -90f
            val paidSweep = (paidShare * 360f).coerceIn(0f, 360f)
            if (paidSweep > 0.5f) {
              drawArc(
                color = EmeraldOnline,
                startAngle = startAngle,
                sweepAngle = paidSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
              )
              startAngle += paidSweep
            }

            val trialSweep = (trialShare * 360f).coerceIn(0f, 360f - (startAngle + 90f))
            if (trialSweep > 0.5f) {
              drawArc(
                color = SkyTrial,
                startAngle = startAngle,
                sweepAngle = trialSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
              )
              startAngle += trialSweep
            }

            val expSweep = (expiredShare * 360f).coerceIn(0f, 360f - (startAngle + 90f))
            if (expSweep > 0.5f) {
              drawArc(
                color = AmberAccent.copy(alpha = 0.75f),
                startAngle = startAngle,
                sweepAngle = expSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
              )
            }
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = analytics.totalActiveUnlocked.toString(),
              style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
              fontWeight = FontWeight.ExtraBold,
              color = EmeraldOnline,
            )
            Text(
              text = "Active Pro+Trial",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Key Metric Grid beside Ring
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile(
              label = "Active Paid Pro",
              value = analytics.activePaidSubscribers.toString(),
              sub = "${formatPercent(analytics.overallPaidConversionPercent)} of accounts",
              accent = EmeraldOnline,
              modifier = Modifier.weight(1f).testTag("admin_kpi_active_pro"),
            )
            MetricTile(
              label = "Trial -> Paid",
              value = formatPercent(analytics.trialConversionRatePercent),
              sub = "${analytics.convertedFromTrialCount}/${analytics.totalTrialsStarted} trials",
              accent = SkyTrial,
              modifier = Modifier.weight(1f).testTag("admin_kpi_trial_conversion"),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile(
              label = "Active Trials",
              value = analytics.activeTrialSubscribers.toString(),
              sub = "${analytics.expiredUnconvertedTrialsCount} expired",
              accent = AmberAccent,
              modifier = Modifier.weight(1f),
            )
            MetricTile(
              label = "Est. MRR ($currency)",
              value = "%,d".format(Locale.US, analytics.estimatedMrrUgx),
              sub = "Total %,d".format(Locale.US, analytics.totalApprovedRevenueUgx),
              accent = VioletQuarterly,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // Legend Row
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        RingLegendDot("Paid Pro (${analytics.activePaidSubscribers})", EmeraldOnline)
        RingLegendDot("7d Trial (${analytics.activeTrialSubscribers})", SkyTrial)
        RingLegendDot("Expired (${analytics.expiredPaidCount + analytics.expiredTrialCount})", AmberAccent)
        RingLegendDot("Free (${analytics.freeUsersCount})", SlateMuted)
      }
    }
  }
}

@Composable
private fun MetricTile(
  label: String,
  value: String,
  sub: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = accent.copy(alpha = 0.11f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
      verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
        fontWeight = FontWeight.Bold,
        color = accent,
        maxLines = 1,
      )
      Text(
        text = sub,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun RingLegendDot(label: String, color: Color) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
  }
}

@Composable
private fun TrialConversionFunnelCard(analytics: AdminAnalyticsSummary) {
  val baseCount = analytics.totalDevices.coerceAtLeast(analytics.totalSignedInUsers).coerceAtLeast(1)
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("admin_analytics_funnel_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Outlined.AutoGraph, contentDescription = null, tint = SkyTrial, modifier = Modifier.size(18.dp))
          Text("Trial & Paid Conversion Funnel", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Text(
          text = "Direct Paid: ${analytics.directPaidCount}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
          color = EmeraldOnline,
        )
      }

      FunnelBarRow(
        label = "Registered Devices",
        count = analytics.totalDevices,
        fraction = analytics.totalDevices.toFloat() / baseCount.toFloat(),
        ratioLabel = "100%",
        color = MaterialTheme.colorScheme.primary,
      )
      FunnelBarRow(
        label = "Signed-In Google Accounts",
        count = analytics.totalSignedInUsers,
        fraction = analytics.totalSignedInUsers.toFloat() / baseCount.toFloat(),
        ratioLabel = "${formatPercent(analytics.signInRatePercent)} sign-in",
        color = VioletQuarterly,
      )
      FunnelBarRow(
        label = "7-Day Trials Started",
        count = analytics.totalTrialsStarted,
        fraction = analytics.totalTrialsStarted.toFloat() / baseCount.toFloat(),
        ratioLabel = if (analytics.totalSignedInUsers > 0) {
          "${formatPercent(analytics.totalTrialsStarted * 100.0 / analytics.totalSignedInUsers)} of accounts"
        } else {
          "0.0%"
        },
        color = SkyTrial,
      )
      FunnelBarRow(
        label = "Trials Converted to Paid Pro",
        count = analytics.convertedFromTrialCount,
        fraction = if (analytics.totalTrialsStarted > 0) {
          analytics.convertedFromTrialCount.toFloat() / analytics.totalTrialsStarted.toFloat()
        } else {
          0f
        },
        ratioLabel = "${formatPercent(analytics.trialConversionRatePercent)} trial conv.",
        color = EmeraldOnline,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Active trials: ${analytics.activeTrialSubscribers} • Unconverted expired: ${analytics.expiredUnconvertedTrialsCount}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "Paid conv: ${formatPercent(analytics.overallPaidConversionPercent)}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
          color = EmeraldOnline,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun FunnelBarRow(
  label: String,
  count: Int,
  fraction: Float,
  ratioLabel: String,
  color: Color,
) {
  val animatedFraction by animateFloatAsState(
    targetValue = fraction.coerceIn(0f, 1f),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "funnel_$label",
  )
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
      Text(
        text = "$count ($ratioLabel)",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = color,
        fontWeight = FontWeight.Bold,
      )
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(8.dp)
        .clip(RoundedCornerShape(999.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
      if (animatedFraction > 0f) {
        Box(
          modifier = Modifier
            .fillMaxWidth(animatedFraction.coerceAtLeast(0.03f))
            .height(8.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(color),
        )
      }
    }
  }
}

@Composable
private fun PlanTierRevenueCard(
  analytics: AdminAnalyticsSummary,
  billingConfig: BillingConfig,
) {
  val maxTierCount = (analytics.tierBreakdown.maxOfOrNull { it.activeCount } ?: 1).coerceAtLeast(1)
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("admin_analytics_tiers_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(18.dp))
          Text("Active Tiers & Revenue", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Text(
          text = "${billingConfig.currency} ${"%,d".format(Locale.US, analytics.totalApprovedRevenueUgx)}",
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
          fontWeight = FontWeight.Bold,
          color = EmeraldOnline,
        )
      }

      analytics.tierBreakdown.forEach { row ->
        PlanTierRowItem(row = row, maxCount = maxTierCount, currency = billingConfig.currency)
      }
    }
  }
}

@Composable
private fun PlanTierRowItem(
  row: PlanTierSummary,
  maxCount: Int,
  currency: String,
) {
  val accent = when (row.tier) {
    "monthly" -> AmberAccent
    "quarterly" -> VioletQuarterly
    "lifetime" -> EmeraldOnline
    else -> SkyTrial
  }
  val fillRatio by animateFloatAsState(
    targetValue = row.activeCount.toFloat() / maxCount.toFloat(),
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "tier_${row.tier}",
  )
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
        Text(row.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
      }
      Text(
        text = if (row.tier == "trial") {
          "${row.activeCount} active"
        } else {
          "${row.activeCount} active • ${row.approvedSubmissions} paid ($currency ${"%,d".format(Locale.US, row.revenueUgx)})"
        },
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(6.dp)
        .clip(RoundedCornerShape(999.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
      if (fillRatio > 0f) {
        Box(
          modifier = Modifier
            .fillMaxWidth(fillRatio.coerceAtLeast(0.03f))
            .height(6.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(accent),
        )
      }
    }
  }
}

@Composable
private fun AiPipelineAndSourcesCard(analytics: AdminAnalyticsSummary) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("admin_analytics_ai_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.Bolt, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(18.dp))
        Text("Mobile Money AI & Grant Sources", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricTile(
          label = "AI Auto-Approve",
          value = formatPercent(analytics.aiAutoApprovalRatePercent),
          sub = "${analytics.aiAutoApprovedCount}/${analytics.totalSubmissions} proofs",
          accent = EmeraldOnline,
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = "Avg AI Conf.",
          value = formatPercent(analytics.averageAiConfidencePercent),
          sub = "${analytics.pendingReviewCount} pending • ${analytics.rejectedCount} rej",
          accent = AmberAccent,
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SourceChip("AI Verified: ${analytics.sourceAiVerifiedCount}", EmeraldOnline)
        SourceChip("Admin Approved: ${analytics.sourceAdminApprovedCount}", VioletQuarterly)
        SourceChip("Admin Manual: ${analytics.sourceAdminManualCount}", AmberAccent)
        SourceChip("7d Trial: ${analytics.sourceTrialCount}", SkyTrial)
      }
    }
  }
}

@Composable
private fun SourceChip(label: String, color: Color) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = color.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
      color = color,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    )
  }
}

@Composable
private fun RegionsAndEngagementCard(analytics: AdminAnalyticsSummary) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("admin_analytics_regions_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Outlined.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
          Text("Engagement & Top Regions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Text(
          text = "Opens ${analytics.totalOpens} • Servers ${analytics.totalServerStarts}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (analytics.topCountries.isEmpty()) {
        Text(
          text = "No device telemetry regions recorded yet.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        analytics.topCountries.forEach { country ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = country.countryName,
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "${country.deviceCount} devices • ${country.activeProCount} Pro • ${country.activeTrialCount} Trial",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SubscriberRosterCard(
  roster: List<SubscriberAnalyticsRow>,
  totalRosterCount: Int,
  selectedFilter: String,
  onFilterChange: (String) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("admin_analytics_roster_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(18.dp))
          Text("Subscriber Roster", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Text(
          text = "${roster.size} of $totalRosterCount",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        listOf(
          "paid" to "Active Pro",
          "trial" to "Active Trials",
          "converted" to "Trial Converted",
          "expired" to "Expired",
          "all" to "All",
        ).forEach { (key, title) ->
          FilterChip(
            selected = selectedFilter == key,
            onClick = { onFilterChange(key) },
            label = { Text(title) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("admin_roster_filter_$key"),
          )
        }
      }

      if (roster.isEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
          Text(
            text = "No subscriber accounts match this filter yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        roster.take(30).forEach { row ->
          SubscriberRosterItem(row)
        }
      }
    }
  }
}

@Composable
private fun SubscriberRosterItem(row: SubscriberAnalyticsRow) {
  val badgeColor = when {
    row.isPaid -> EmeraldOnline
    row.isTrial -> SkyTrial
    row.isExpired -> AmberAccent
    else -> SlateMuted
  }
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.25f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = row.email ?: row.label,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val expiryText = when {
          row.tier == "lifetime" && row.isActive -> "Lifetime access"
          row.isActive && row.daysRemaining != null -> "${row.daysRemaining}d left"
          row.isExpired -> "Expired"
          else -> "Inactive"
        }
        val trialTag = if (row.convertedFromTrial) " • Converted from Trial" else ""
        val regionTag = row.countryName?.let { " • $it" }.orEmpty()
        Text(
          text = "${row.source} • $expiryText$trialTag$regionTag",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(Modifier.width(8.dp))
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = badgeColor.copy(alpha = 0.16f),
      ) {
        Text(
          text = row.tier.uppercase(Locale.US),
          style = MaterialTheme.typography.labelSmall,
          color = badgeColor,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }
  }
}

private fun formatPercent(value: Double): String {
  return String.format(Locale.US, "%.1f%%", value.coerceIn(0.0, 100.0))
}
