package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.EmeraldOnline

@Composable
fun ProLockBadge(
  label: String = "PRO",
  unlocked: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val tint = if (unlocked) EmeraldOnline else AmberAccent
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = tint.copy(alpha = 0.16f),
    border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
    modifier = modifier,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
      Icon(
        imageVector = if (unlocked) Icons.Outlined.WorkspacePremium else Icons.Outlined.Lock,
        contentDescription = if (unlocked) "Pro unlocked" else "Pro feature locked",
        tint = tint,
        modifier = Modifier.size(11.dp),
      )
      Text(
        text = if (unlocked) "PRO" else label,
        style = MaterialTheme.typography.labelSmall,
        color = tint,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}
