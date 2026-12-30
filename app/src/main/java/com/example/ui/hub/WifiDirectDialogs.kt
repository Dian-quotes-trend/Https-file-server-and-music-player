package com.example.ui.hub

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.DeviceStats
import com.example.QrCodeGenerator
import com.example.R
import com.example.lanfilebox.hub.WifiDirectProtocol
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WifiDirectQrDialog(
  ssid: String,
  passphrase: String,
  groupOwnerIp: String,
  onDismiss: () -> Unit,
) {
  val qrPayload = remember(ssid, passphrase) { WifiDirectProtocol.buildWifiQrPayload(ssid, passphrase) }
  val qrBitmap by
    produceState<Bitmap?>(initialValue = null, key1 = qrPayload) {
      value =
        withContext(Dispatchers.Default) {
          runCatching {
            QrCodeGenerator.renderBitmap(
              text = qrPayload,
              targetPixelSize = 640,
              quietZoneModules = QrCodeGenerator.DEFAULT_QUIET_ZONE_MODULES,
            )
          }.getOrNull()
        }
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth(0.92f)
          .clip(RoundedCornerShape(22.dp))
          .testTag("wifi_direct_qr_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
              imageVector = Icons.Outlined.QrCode2,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Wi-Fi Direct Group QR",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("wifi_direct_qr_close"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.cd_hub_close),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color.White,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(0.75f).aspectRatio(1f),
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
            val bmp = qrBitmap
            if (bmp != null) {
              Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Wi-Fi Direct network QR code for $ssid",
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
              )
            } else {
              CircularProgressIndicator(modifier = Modifier.size(32.dp))
            }
          }
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Network: $ssid",
              style = MaterialTheme.typography.bodySmall,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.SemiBold,
            )
            if (passphrase.isNotEmpty()) {
              Text(
                text = "Password: $passphrase",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
              )
            }
            if (groupOwnerIp.isNotBlank()) {
              Text(
                text = "Host IP: $groupOwnerIp • P2P Port ${WifiDirectProtocol.DEFAULT_P2P_PORT}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Button(
          onClick = onDismiss,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text("Done")
        }
      }
    }
  }
}

@Composable
fun WifiDirectSharedFilePickerDialog(
  rootDir: File,
  onSelectFile: (File) -> Unit,
  onDismiss: () -> Unit,
) {
  var currentDir by remember(rootDir) { mutableStateOf(rootDir) }
  val children =
    remember(currentDir) {
      (currentDir.listFiles()?.toList().orEmpty())
        .filter { !it.name.startsWith(".") }
        .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }
  val canGoUp =
    remember(currentDir, rootDir) {
      runCatching { currentDir.canonicalFile != rootDir.canonicalFile && currentDir.parentFile != null }
        .getOrDefault(false)
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth(0.92f)
          .heightIn(max = 540.dp)
          .clip(RoundedCornerShape(22.dp))
          .testTag("wifi_direct_shared_picker_dialog"),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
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
              imageVector = Icons.Outlined.WifiTethering,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Queue from Shared Folder",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(onClick = onDismiss) {
            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = stringResource(R.string.cd_hub_close),
            )
          }
        }

        if (canGoUp) {
          OutlinedButton(
            onClick = { currentDir.parentFile?.let { currentDir = it } },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp),
          ) {
            Text("Up (${currentDir.name})")
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider()

        if (children.isEmpty()) {
          Box(
            modifier = Modifier.fillMaxWidth().height(160.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "No files in this folder.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
          ) {
            items(children, key = { it.absolutePath }) { item ->
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                      if (item.isDirectory) {
                        currentDir = item
                      } else {
                        onSelectFile(item)
                      }
                    }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector =
                    if (item.isDirectory) Icons.Outlined.Folder
                    else Icons.AutoMirrored.Outlined.InsertDriveFile,
                  contentDescription = null,
                  tint =
                    if (item.isDirectory) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = if (item.isDirectory) "Folder" else DeviceStats.formatBytes(item.length()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
          }
        }
      }
    }
  }
}
