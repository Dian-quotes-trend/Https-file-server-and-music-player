package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.lanfilebox.AccentColorEngine
import com.example.lanfilebox.AccentPreset

@Composable
fun AccentColorSettingsCard(
  currentAccentHex: String?,
  onOpenPicker: () -> Unit,
  onQuickSelect: (String) -> Unit,
  onReset: () -> Unit,
) {
  val activeHex = AccentColorEngine.normalizeHex(currentAccentHex)
  val previewColor = Color(AccentColorEngine.toArgb(activeHex ?: AccentColorEngine.DEFAULT_ACCENT_HEX))

  OutlinedCard(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("accent_color_settings_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .background(previewColor)
              .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
          )
          Column {
            Text(
              text = "Accent Color & Web UI Theme",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text =
                if (activeHex != null) "$activeHex • Synced to Android & LAN Web UI"
                else "Default theme • Tap to personalize",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (activeHex != null) {
          TextButton(
            onClick = onReset,
            modifier = Modifier.heightIn(min = 48.dp).testTag("accent_color_reset_btn"),
          ) {
            Icon(Icons.Outlined.Refresh, contentDescription = "Reset accent color", modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Reset")
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AccentColorEngine.PRESETS.take(6).forEach { preset ->
          val isSelected = activeHex.equals(preset.hex, ignoreCase = true)
          AccentSwatchDot(
            preset = preset,
            selected = isSelected,
            onClick = { onQuickSelect(preset.hex) },
          )
        }
      }

      Button(
        onClick = onOpenPicker,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_accent_picker_btn"),
      ) {
        Icon(Icons.Outlined.ColorLens, contentDescription = "Customize accent color", modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Customize Color & Hex", fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

@Composable
private fun AccentSwatchDot(
  preset: AccentPreset,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val color = Color(AccentColorEngine.toArgb(preset.hex))
  val onColor = Color(AccentColorEngine.toArgb(AccentColorEngine.deriveTokens(preset.hex).onPrimaryHex))
  Box(
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .size(38.dp)
      .clip(CircleShape)
      .background(color)
      .border(
        width = if (selected) 2.5.dp else 1.dp,
        color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.25f),
        shape = CircleShape,
      )
      .clickable(onClick = onClick)
      .testTag("accent_swatch_${preset.id}"),
    contentAlignment = Alignment.Center,
  ) {
    if (selected) {
      Icon(
        imageVector = Icons.Outlined.Check,
        contentDescription = "${preset.name} selected",
        tint = onColor,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccentColorPickerDialog(
  initialAccentHex: String?,
  onApply: (String?) -> Unit,
  onDismiss: () -> Unit,
) {
  val initialNormalized = AccentColorEngine.normalizeHex(initialAccentHex) ?: AccentColorEngine.DEFAULT_ACCENT_HEX
  val initialRgb = remember(initialNormalized) { AccentColorEngine.parseRgb(initialNormalized)!! }
  val initialHsv = remember(initialNormalized) { AccentColorEngine.rgbToHsv(initialRgb) }

  var hue by remember { mutableFloatStateOf(initialHsv.h) }
  var saturation by remember { mutableFloatStateOf(initialHsv.s) }
  var value by remember { mutableFloatStateOf(initialHsv.v) }
  var hexInput by remember { mutableStateOf(initialNormalized) }
  var hexError by remember { mutableStateOf<String?>(null) }

  val currentHex = AccentColorEngine.hsvToHex(hue, saturation, value)
  val tokens = remember(currentHex) { AccentColorEngine.deriveTokens(currentHex) }
  val previewPrimary by animateColorAsState(Color(AccentColorEngine.toArgb(tokens.primaryHex)), label = "accentPrimary")
  val previewOnPrimary by animateColorAsState(Color(AccentColorEngine.toArgb(tokens.onPrimaryHex)), label = "accentOnPrimary")
  val previewContainer by animateColorAsState(Color(AccentColorEngine.toArgb(tokens.containerDarkHex)), label = "accentContainer")

  val hueGradient = remember {
    Brush.horizontalGradient(
      colors = listOf(
        Color.Red,
        Color.Yellow,
        Color.Green,
        Color.Cyan,
        Color.Blue,
        Color.Magenta,
        Color.Red,
      ),
    )
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("accent_color_picker_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Outlined.ColorLens, contentDescription = null, tint = previewPrimary)
        Column {
          Text("Accent Color", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
          Text(
            "Updates Android app & LAN Web UI",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Live Contrast Preview Card
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = previewContainer,
          border = BorderStroke(1.dp, previewPrimary.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Outlined.Web, contentDescription = null, tint = previewPrimary, modifier = Modifier.size(16.dp))
              Text(
                text = "Live Preview • ${tokens.primaryHex}",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = previewPrimary,
                fontWeight = FontWeight.Bold,
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = previewPrimary,
              ) {
                Text(
                  text = "Primary Button",
                  style = MaterialTheme.typography.labelMedium,
                  color = previewOnPrimary,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
              }
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = previewPrimary.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, previewPrimary.copy(alpha = 0.45f)),
              ) {
                Text(
                  text = "Web Badge",
                  style = MaterialTheme.typography.labelSmall,
                  color = previewPrimary,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
              }
            }
          }
        }

        Text(
          text = "CURATED PRESETS",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.Bold,
        )
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AccentColorEngine.PRESETS.forEach { preset ->
            val selected = currentHex.equals(preset.hex, ignoreCase = true)
            Surface(
              onClick = {
                val rgb = AccentColorEngine.parseRgb(preset.hex)!!
                val hsv = AccentColorEngine.rgbToHsv(rgb)
                hue = hsv.h
                saturation = hsv.s
                value = hsv.v
                hexInput = preset.hex
                hexError = null
              },
              shape = RoundedCornerShape(10.dp),
              color =
                if (selected) Color(AccentColorEngine.toArgb(preset.hex)).copy(alpha = 0.18f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Color(AccentColorEngine.toArgb(preset.hex)) else MaterialTheme.colorScheme.outlineVariant,
              ),
              modifier = Modifier.heightIn(min = 48.dp).testTag("accent_preset_chip_${preset.id}"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              ) {
                Box(
                  modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(AccentColorEngine.toArgb(preset.hex))),
                )
                Text(preset.name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
              }
            }
          }
        }

        Text(
          text = "CUSTOM COLOR SLIDERS",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.Bold,
        )

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("Hue (${hue.toInt()}°)", style = MaterialTheme.typography.labelSmall)
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(999.dp))
              .background(hueGradient.let { Brush.horizontalGradient(listOf(Color.Red.copy(0.28f), Color.Yellow.copy(0.28f), Color.Green.copy(0.28f), Color.Cyan.copy(0.28f), Color.Blue.copy(0.28f), Color.Magenta.copy(0.28f), Color.Red.copy(0.28f))) }),
          ) {
            Slider(
              value = hue,
              onValueChange = {
                hue = it
                hexInput = AccentColorEngine.hsvToHex(hue, saturation, value)
                hexError = null
              },
              valueRange = 0f..360f,
              colors = SliderDefaults.colors(
                thumbColor = previewPrimary,
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent,
              ),
              modifier = Modifier.testTag("accent_hue_slider"),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("Saturation (${(saturation * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
          Slider(
            value = saturation,
            onValueChange = {
              saturation = it
              hexInput = AccentColorEngine.hsvToHex(hue, saturation, value)
              hexError = null
            },
            valueRange = 0.15f..1f,
            colors = SliderDefaults.colors(thumbColor = previewPrimary, activeTrackColor = previewPrimary),
            modifier = Modifier.testTag("accent_sat_slider"),
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("Brightness (${(value * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
          Slider(
            value = value,
            onValueChange = {
              value = it
              hexInput = AccentColorEngine.hsvToHex(hue, saturation, value)
              hexError = null
            },
            valueRange = 0.45f..1f,
            colors = SliderDefaults.colors(thumbColor = previewPrimary, activeTrackColor = previewPrimary),
            modifier = Modifier.testTag("accent_val_slider"),
          )
        }

        OutlinedTextField(
          value = hexInput,
          onValueChange = { raw ->
            val filtered = raw.take(7)
            hexInput = filtered
            val normalized = AccentColorEngine.normalizeHex(filtered)
            if (normalized != null) {
              val rgb = AccentColorEngine.parseRgb(normalized)!!
              val hsv = AccentColorEngine.rgbToHsv(rgb)
              hue = hsv.h
              saturation = hsv.s
              value = hsv.v
              hexError = null
            } else {
              hexError = "Enter a 6-digit hex color like #22D3EE"
            }
          },
          label = { Text("Hex Color (#RRGGBB)") },
          singleLine = true,
          isError = hexError != null,
          supportingText = hexError?.let { err -> { Text(err) } },
          textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
          modifier = Modifier.fillMaxWidth().testTag("accent_hex_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val validated = AccentColorEngine.normalizeHex(hexInput) ?: currentHex
          onApply(validated)
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(containerColor = previewPrimary, contentColor = previewOnPrimary),
        modifier = Modifier.heightIn(min = 48.dp).testTag("accent_apply_btn"),
      ) {
        Text("Apply Accent", fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      Row {
        TextButton(
          onClick = {
            onApply(null)
            onDismiss()
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("accent_reset_dialog_btn"),
        ) {
          Text("Reset")
        }
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Cancel")
        }
      }
    },
  )
}
