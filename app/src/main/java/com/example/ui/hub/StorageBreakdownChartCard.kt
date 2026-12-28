package com.example.ui.hub

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.DeviceStats
import com.example.R
import com.example.lanfilebox.StorageBreakdownSnapshot
import com.example.lanfilebox.StorageCategoryUsage
import com.example.lanfilebox.StorageFileCategory
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HubMagenta
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

enum class StorageChartMode {
  DONUT,
  BAR,
}

private data class ChartArcSlice(
  val category: StorageFileCategory,
  val startAngle: Float,
  val sweepAngle: Float,
  val color: Color,
  val usage: StorageCategoryUsage,
)

@Composable
private fun categoryColor(category: StorageFileCategory): Color {
  return when (category) {
    StorageFileCategory.VIDEO -> MaterialTheme.colorScheme.primary
    StorageFileCategory.AUDIO -> EmeraldOnline
    StorageFileCategory.DOCUMENTS -> AmberAccent
    StorageFileCategory.OTHER -> HubMagenta
  }
}

private fun categoryIcon(category: StorageFileCategory): ImageVector {
  return when (category) {
    StorageFileCategory.VIDEO -> Icons.Outlined.VideoFile
    StorageFileCategory.AUDIO -> Icons.Outlined.AudioFile
    StorageFileCategory.DOCUMENTS -> Icons.Outlined.Description
    StorageFileCategory.OTHER -> Icons.Outlined.Inventory2
  }
}

@Composable
fun StorageBreakdownChartCard(
  snapshot: StorageBreakdownSnapshot?,
  isScanning: Boolean,
  onRescan: () -> Unit,
  modifier: Modifier = Modifier,
  onFilterCategory: ((StorageFileCategory) -> Unit)? = null,
) {
  var chartMode by remember { mutableStateOf(StorageChartMode.DONUT) }
  var selectedCategory by remember(snapshot?.rootPath) { mutableStateOf<StorageFileCategory?>(null) }

  val categories = snapshot?.categories.orEmpty()
  val selectedUsage = categories.firstOrNull { it.category == selectedCategory }
  val totalScanned = snapshot?.totalScannedBytes ?: 0L

  OutlinedCard(
    modifier = modifier.fillMaxWidth().testTag("storage_breakdown_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header row with title, chart mode switch, and rescan button
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.PieChart,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
          Column {
            Text(
              text = stringResource(R.string.storage_breakdown_title),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            val subtitleText =
              if (snapshot != null) {
                buildString {
                  append(snapshot.rootLabel)
                  append(" • ")
                  append(DeviceStats.formatBytes(snapshot.totalScannedBytes))
                  append(" (${snapshot.totalFileCount} files)")
                  if (snapshot.truncated) append("+")
                }
              } else {
                stringResource(R.string.storage_breakdown_scanning)
              }
            Text(
              text = subtitleText,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          SingleChoiceSegmentedButtonRow {
            SegmentedButton(
              selected = chartMode == StorageChartMode.DONUT,
              onClick = { chartMode = StorageChartMode.DONUT },
              shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
              icon = {
                Icon(
                  imageVector = Icons.Outlined.DonutLarge,
                  contentDescription = stringResource(R.string.storage_breakdown_donut),
                  modifier = Modifier.size(16.dp),
                )
              },
              label = { Text(stringResource(R.string.storage_breakdown_donut), maxLines = 1) },
              modifier = Modifier.testTag("storage_chart_mode_donut"),
            )
            SegmentedButton(
              selected = chartMode == StorageChartMode.BAR,
              onClick = { chartMode = StorageChartMode.BAR },
              shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
              icon = {
                Icon(
                  imageVector = Icons.Outlined.BarChart,
                  contentDescription = stringResource(R.string.storage_breakdown_bar),
                  modifier = Modifier.size(16.dp),
                )
              },
              label = { Text(stringResource(R.string.storage_breakdown_bar), maxLines = 1) },
              modifier = Modifier.testTag("storage_chart_mode_bar"),
            )
          }

          IconButton(
            onClick = onRescan,
            modifier = Modifier.testTag("storage_breakdown_refresh"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Refresh,
              contentDescription = stringResource(R.string.cd_storage_breakdown_refresh),
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      if (isScanning) {
        LinearProgressIndicator(
          modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
        )
      }

      when {
        snapshot == null && isScanning -> {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = stringResource(R.string.storage_breakdown_scanning),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        snapshot == null || totalScanned <= 0L -> {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.FolderOpen,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(34.dp),
            )
            Text(
              text = stringResource(R.string.storage_breakdown_empty),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        else -> {
          // Animated Chart Area (Donut or Bar)
          AnimatedContent(
            targetState = chartMode,
            label = "storage_chart_mode_transition",
          ) { mode ->
            when (mode) {
              StorageChartMode.DONUT -> {
                InteractiveDonutChart(
                  categories = categories,
                  totalScannedBytes = totalScanned,
                  totalFileCount = snapshot.totalFileCount,
                  selectedCategory = selectedCategory,
                  onSelectCategory = { cat ->
                    selectedCategory = if (selectedCategory == cat) null else cat
                  },
                )
              }
              StorageChartMode.BAR -> {
                InteractiveBarChart(
                  categories = categories,
                  selectedCategory = selectedCategory,
                  onSelectCategory = { cat ->
                    selectedCategory = if (selectedCategory == cat) null else cat
                  },
                )
              }
            }
          }

          // Interactive Tooltip / Selection Inspector Card
          AnimatedVisibility(
            visible = selectedUsage != null,
            enter = fadeIn(),
            exit = fadeOut(),
          ) {
            val activeUsage = selectedUsage ?: return@AnimatedVisibility
            val accent = categoryColor(activeUsage.category)
            Surface(
              modifier = Modifier.fillMaxWidth().testTag("storage_tooltip_card"),
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Surface(
                  shape = CircleShape,
                  color = accent.copy(alpha = 0.16f),
                  modifier = Modifier.size(36.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = categoryIcon(activeUsage.category),
                      contentDescription = activeUsage.category.label,
                      tint = accent,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text =
                      "${activeUsage.category.label} • ${String.format(Locale.US, "%.1f%%", activeUsage.percentOfScanned)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text =
                      "${DeviceStats.formatBytes(activeUsage.bytes)} across ${activeUsage.fileCount} file(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (onFilterCategory != null && activeUsage.fileCount > 0) {
                  FilledTonalButton(
                    onClick = { onFilterCategory(activeUsage.category) },
                    modifier =
                      Modifier.minimumInteractiveComponentSize()
                        .testTag("storage_tooltip_filter_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.FilterList,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.storage_breakdown_filter_action))
                  }
                }
              }
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

          // Interactive Legend Grid (2x2)
          val rows = categories.chunked(2)
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { pair ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                pair.forEach { usage ->
                  LegendCategoryChip(
                    usage = usage,
                    color = categoryColor(usage.category),
                    isSelected = selectedCategory == usage.category,
                    onClick = {
                      selectedCategory =
                        if (selectedCategory == usage.category) null else usage.category
                    },
                    modifier = Modifier.weight(1f),
                  )
                }
                if (pair.size == 1) {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }

          if (snapshot.volumeTotalBytes > 0L) {
            Text(
              text =
                "Volume free: ${DeviceStats.formatBytes(snapshot.volumeFreeBytes)} of ${DeviceStats.formatBytes(snapshot.volumeTotalBytes)} • Tap a slice, bar, or category to inspect",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun InteractiveDonutChart(
  categories: List<StorageCategoryUsage>,
  totalScannedBytes: Long,
  totalFileCount: Int,
  selectedCategory: StorageFileCategory?,
  onSelectCategory: (StorageFileCategory) -> Unit,
) {
  val nonZero = remember(categories) { categories.filter { it.bytes > 0L } }
  val colors = nonZero.map { categoryColor(it.category) }
  val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

  val slices = remember(nonZero, colors, totalScannedBytes) {
    val result = ArrayList<ChartArcSlice>(nonZero.size)
    var cursor = -90f
    val gap = if (nonZero.size > 1) 2.5f else 0f
    val totalSweepAvailable = (360f - gap * nonZero.size).coerceAtLeast(1f)
    nonZero.forEachIndexed { idx, usage ->
      val rawSweep =
        if (totalScannedBytes > 0L) {
          ((usage.bytes.toDouble() / totalScannedBytes.toDouble()) * totalSweepAvailable).toFloat()
        } else 0f
      val sweep = rawSweep.coerceAtLeast(4f)
      result.add(
        ChartArcSlice(
          category = usage.category,
          startAngle = cursor,
          sweepAngle = sweep,
          color = colors[idx],
          usage = usage,
        )
      )
      cursor += sweep + gap
    }
    result
  }

  val activeUsage = categories.firstOrNull { it.category == selectedCategory }
  val chartDescription = stringResource(R.string.cd_storage_breakdown_chart)

  Box(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.size(196.dp)
          .semantics { contentDescription = chartDescription }
          .testTag("storage_chart_canvas")
          .pointerInput(slices) {
            detectTapGestures { tapOffset ->
              val cx = size.width / 2f
              val cy = size.height / 2f
              val dx = tapOffset.x - cx
              val dy = tapOffset.y - cy
              val dist = hypot(dx, dy)
              val outerRadius = (minOf(size.width, size.height) / 2f)
              val innerRadius = outerRadius * 0.42f
              if (dist in innerRadius..outerRadius) {
                var angleDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
                if (angleDeg < -90f) angleDeg += 360f
                val hit =
                  slices.firstOrNull { s ->
                    val end = s.startAngle + s.sweepAngle
                    angleDeg >= s.startAngle && angleDeg <= end
                  }
                if (hit != null) {
                  onSelectCategory(hit.category)
                }
              }
            }
          },
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.size(196.dp)) {
        val baseStroke = 28.dp.toPx()
        val selectedExtra = 7.dp.toPx()
        val inset = baseStroke / 2f + selectedExtra
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val topLeft = Offset(inset, inset)

        drawArc(
          color = trackColor,
          startAngle = 0f,
          sweepAngle = 360f,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = baseStroke),
        )

        slices.forEach { slice ->
          val isSelected = selectedCategory == slice.category
          val dimmed = selectedCategory != null && !isSelected
          val strokeWidth = if (isSelected) baseStroke + selectedExtra else baseStroke
          val color = if (dimmed) slice.color.copy(alpha = 0.35f) else slice.color
          drawArc(
            color = color,
            startAngle = slice.startAngle,
            sweepAngle = slice.sweepAngle,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
          )
        }
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 28.dp),
      ) {
        if (activeUsage != null) {
          Text(
            text = activeUsage.category.label.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            color = categoryColor(activeUsage.category),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
          Text(
            text = DeviceStats.formatBytes(activeUsage.bytes),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
          Text(
            text = "${String.format(Locale.US, "%.1f%%", activeUsage.percentOfScanned)} • ${activeUsage.fileCount}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        } else {
          Text(
            text = "TOTAL",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
          )
          Text(
            text = DeviceStats.formatBytes(totalScannedBytes),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
          Text(
            text = "$totalFileCount files",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun InteractiveBarChart(
  categories: List<StorageCategoryUsage>,
  selectedCategory: StorageFileCategory?,
  onSelectCategory: (StorageFileCategory) -> Unit,
) {
  val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
  val maxPercent = remember(categories) {
    categories.maxOfOrNull { it.percentOfScanned }?.coerceAtLeast(1f) ?: 100f
  }
  val chartDescription = stringResource(R.string.cd_storage_breakdown_chart)

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .semantics { contentDescription = chartDescription }
        .testTag("storage_chart_canvas"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    categories.forEach { usage ->
      val barColor = categoryColor(usage.category)
      val isSelected = selectedCategory == usage.category
      val dimmed = selectedCategory != null && !isSelected
      val targetFraction =
        if (usage.bytes > 0L) (usage.percentOfScanned / maxPercent).coerceIn(0.03f, 1f) else 0f
      val animatedFraction by
        animateFloatAsState(
          targetValue = targetFraction,
          animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
          label = "bar_fraction_${usage.category.id}",
        )

      Surface(
        shape = RoundedCornerShape(12.dp),
        color =
          if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh
          else Color.Transparent,
        border =
          if (isSelected) BorderStroke(1.dp, barColor.copy(alpha = 0.65f))
          else null,
        modifier =
          Modifier.fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onSelectCategory(usage.category) }
            .testTag("storage_bar_${usage.category.id}"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Box(
                modifier = Modifier.size(10.dp).clip(CircleShape).background(barColor),
              )
              Text(
                text = usage.category.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              )
              Text(
                text = "(${usage.fileCount})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              text =
                "${DeviceStats.formatBytes(usage.bytes)} • ${String.format(Locale.US, "%.1f%%", usage.percentOfScanned)}",
              style = MaterialTheme.typography.labelMedium,
              color = if (isSelected) barColor else MaterialTheme.colorScheme.onSurfaceVariant,
              fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            )
          }
          Canvas(modifier = Modifier.fillMaxWidth().height(12.dp)) {
            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            drawRoundRect(
              color = trackColor,
              size = size,
              cornerRadius = radius,
            )
            if (animatedFraction > 0f) {
              drawRoundRect(
                color = if (dimmed) barColor.copy(alpha = 0.35f) else barColor,
                size = Size(width = size.width * animatedFraction, height = size.height),
                cornerRadius = radius,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LegendCategoryChip(
  usage: StorageCategoryUsage,
  color: Color,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .testTag("storage_legend_${usage.category.id}"),
    shape = RoundedCornerShape(12.dp),
    color =
      if (isSelected) color.copy(alpha = 0.14f)
      else MaterialTheme.colorScheme.surfaceContainer,
    border =
      BorderStroke(
        width = if (isSelected) 1.5.dp else 1.dp,
        color = if (isSelected) color else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier.size(10.dp).clip(CircleShape).background(color),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = usage.category.label,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            "${DeviceStats.formatBytes(usage.bytes)} • ${String.format(Locale.US, "%.0f%%", usage.percentOfScanned)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
