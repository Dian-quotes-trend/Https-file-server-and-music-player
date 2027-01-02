package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.example.lanfilebox.hub.MobileAppIconKey
import com.example.lanfilebox.hub.MobileAppItem
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders authentic, layered mobile-OS-style app icons without any web/globe corner badge.
 * Each app icon uses brand-authentic geometry, silhouettes, highlights, and depth.
 */
@Composable
fun RealAppIconBadge(
  item: MobileAppItem,
  iconSize: Dp,
  elevated: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val corner = (iconSize * 0.25f).coerceAtLeast(6.dp)
  val isLightTile = item.iconKey in setOf(
    MobileAppIconKey.GOOGLE,
    MobileAppIconKey.DRIVE,
    MobileAppIconKey.GMAIL,
    MobileAppIconKey.MAPS,
    MobileAppIconKey.PHOTOS,
    MobileAppIconKey.CALENDAR,
    MobileAppIconKey.WIKIPEDIA,
    MobileAppIconKey.NEWS,
  )
  val borderColor = if (isLightTile) {
    Color(0x220F172A)
  } else {
    Color.White.copy(alpha = 0.24f)
  }
  val bgBrush = remember(item.iconKey, item.badgeColorStart, item.badgeColorEnd) {
    realIconBackgroundBrush(item)
  }
  val todayDay = remember { Calendar.getInstance().get(Calendar.DAY_OF_MONTH).toString() }

  Box(
    modifier = modifier
      .size(iconSize)
      .semantics { contentDescription = item.label }
      .shadow(
        elevation = if (elevated) 14.dp else 5.dp,
        shape = RoundedCornerShape(corner),
        clip = false,
      )
      .clip(RoundedCornerShape(corner))
      .background(bgBrush)
      .border(
        width = if (iconSize >= 32.dp) 0.75.dp else 0.5.dp,
        color = borderColor,
        shape = RoundedCornerShape(corner),
      ),
    contentAlignment = Alignment.Center,
  ) {
    // Subtle top glossy sheen on dark/colored icons
    if (!isLightTile) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              0.0f to Color.White.copy(alpha = 0.22f),
              0.42f to Color.White.copy(alpha = 0.04f),
              0.5f to Color.Transparent,
              1.0f to Color.Black.copy(alpha = 0.14f),
            )
          )
      )
    }

    when (item.iconKey) {
      MobileAppIconKey.CALENDAR -> {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val w = size.width
          val h = size.height
          // Blue header band
          drawRect(
            color = Color(0xFF4285F4),
            topLeft = Offset.Zero,
            size = Size(w, h * 0.30f),
          )
          // Subtle inner divider shadow
          drawRect(
            color = Color(0xFF1A73E8),
            topLeft = Offset(0f, h * 0.28f),
            size = Size(w, h * 0.04f),
          )
          // Two binding rings
          drawCircle(Color.White, radius = w * 0.045f, center = Offset(w * 0.30f, h * 0.15f))
          drawCircle(Color.White, radius = w * 0.045f, center = Offset(w * 0.70f, h * 0.15f))
        }
        val numSize = (iconSize.value * 0.42f).sp
        Box(
          modifier = Modifier
            .fillMaxSize(),
          contentAlignment = BiasAlignment(0f, 0.38f),
        ) {
          Text(
            text = todayDay,
            color = Color(0xFF1E293B),
            fontSize = numSize,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
          )
        }
      }
      MobileAppIconKey.WIKIPEDIA -> {
        Text(
          text = "W",
          color = Color(0xFF1E293B),
          fontFamily = FontFamily.Serif,
          fontWeight = FontWeight.Bold,
          fontSize = (iconSize.value * 0.54f).sp,
          maxLines = 1,
        )
      }
      MobileAppIconKey.CUSTOM_WEB -> {
        val letters = remember(item.label) {
          val words = item.label.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
          when {
            words.size >= 2 -> "${words[0].first().uppercaseChar()}${words[1].first().uppercaseChar()}"
            words.size == 1 -> words[0].take(2).uppercase()
            else -> "W"
          }
        }
        Text(
          text = letters,
          color = Color.White,
          fontWeight = FontWeight.ExtraBold,
          fontSize = (iconSize.value * (if (letters.length > 1) 0.36f else 0.48f)).sp,
          maxLines = 1,
        )
      }
      else -> {
        Canvas(modifier = Modifier.fillMaxSize()) {
          when (item.iconKey) {
            MobileAppIconKey.PHONE -> drawPhoneIcon()
            MobileAppIconKey.WHATSAPP -> drawWhatsAppIcon()
            MobileAppIconKey.MESSAGES -> drawMessagesIcon()
            MobileAppIconKey.FILES -> drawFilesIcon()
            MobileAppIconKey.MUSIC -> drawMusicIcon()
            MobileAppIconKey.BROWSER -> drawBrowserIcon()
            MobileAppIconKey.HUB -> drawHubIcon()
            MobileAppIconKey.WEB_UI -> drawWebUiIcon()
            MobileAppIconKey.CHESS -> drawChessIcon()
            MobileAppIconKey.LUDO -> drawLudoIcon()
            MobileAppIconKey.TOUCH -> drawTouchIcon()
            MobileAppIconKey.SETTINGS -> drawSettingsIcon()
            MobileAppIconKey.GOOGLE -> drawGoogleGIcon()
            MobileAppIconKey.DRIVE -> drawDriveIcon()
            MobileAppIconKey.YOUTUBE -> drawYouTubeIcon()
            MobileAppIconKey.CHATGPT -> drawChatGptIcon()
            MobileAppIconKey.GMAIL -> drawGmailIcon()
            MobileAppIconKey.MAPS -> drawMapsPinIcon()
            MobileAppIconKey.DOCS -> drawDocsIcon()
            MobileAppIconKey.PHOTOS -> drawPhotosPinwheelIcon()
            MobileAppIconKey.TRANSLATE -> drawTranslateIcon()
            MobileAppIconKey.GITHUB -> drawGitHubIcon()
            MobileAppIconKey.X_SOCIAL -> drawXLogoIcon()
            MobileAppIconKey.NEWS -> drawNewsIcon()
            MobileAppIconKey.SPOTIFY -> drawSpotifyIcon()
            MobileAppIconKey.GEMINI -> drawGeminiStarIcon()
            MobileAppIconKey.CALENDAR, MobileAppIconKey.WIKIPEDIA, MobileAppIconKey.CUSTOM_WEB -> Unit
          }
        }
      }
    }
  }
}

private fun realIconBackgroundBrush(item: MobileAppItem): Brush = when (item.iconKey) {
  MobileAppIconKey.GOOGLE,
  MobileAppIconKey.DRIVE,
  MobileAppIconKey.GMAIL,
  MobileAppIconKey.MAPS,
  MobileAppIconKey.PHOTOS,
  MobileAppIconKey.CALENDAR,
  MobileAppIconKey.NEWS -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9)))
  MobileAppIconKey.WIKIPEDIA -> Brush.verticalGradient(listOf(Color(0xFFFAFAFA), Color(0xFFE2E8F0)))
  MobileAppIconKey.PHONE -> Brush.linearGradient(listOf(Color(0xFF34D399), Color(0xFF059669)))
  MobileAppIconKey.WHATSAPP -> Brush.linearGradient(listOf(Color(0xFF25D366), Color(0xFF128C7E)))
  MobileAppIconKey.MESSAGES -> Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFF2563EB)))
  MobileAppIconKey.FILES -> Brush.linearGradient(listOf(Color(0xFFFBBF24), Color(0xFFEA580C)))
  MobileAppIconKey.MUSIC -> Brush.linearGradient(listOf(Color(0xFFF43F5E), Color(0xFF9333EA)))
  MobileAppIconKey.BROWSER -> Brush.linearGradient(listOf(Color(0xFF06B6D4), Color(0xFF1D4ED8)))
  MobileAppIconKey.HUB -> Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF0F172A)))
  MobileAppIconKey.WEB_UI -> Brush.linearGradient(listOf(Color(0xFF0EA5E9), Color(0xFF0F4C81)))
  MobileAppIconKey.CHESS -> Brush.linearGradient(listOf(Color(0xFF334155), Color(0xFF0F172A)))
  MobileAppIconKey.LUDO -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFC)))
  MobileAppIconKey.TOUCH -> Brush.linearGradient(listOf(Color(0xFFA855F7), Color(0xFF6D28D9)))
  MobileAppIconKey.SETTINGS -> Brush.linearGradient(listOf(Color(0xFF64748B), Color(0xFF1E293B)))
  MobileAppIconKey.YOUTUBE -> Brush.linearGradient(listOf(Color(0xFFFF1A1A), Color(0xFFB91C1C)))
  MobileAppIconKey.CHATGPT -> Brush.linearGradient(listOf(Color(0xFF10A37F), Color(0xFF0B6E55)))
  MobileAppIconKey.DOCS -> Brush.linearGradient(listOf(Color(0xFF4285F4), Color(0xFF1A56DB)))
  MobileAppIconKey.TRANSLATE -> Brush.linearGradient(listOf(Color(0xFF4285F4), Color(0xFF1E40AF)))
  MobileAppIconKey.GITHUB -> Brush.linearGradient(listOf(Color(0xFF24292F), Color(0xFF0D1117)))
  MobileAppIconKey.X_SOCIAL -> Brush.linearGradient(listOf(Color(0xFF18181B), Color(0xFF09090B)))
  MobileAppIconKey.SPOTIFY -> Brush.linearGradient(listOf(Color(0xFF18181B), Color(0xFF0F172A)))
  MobileAppIconKey.GEMINI -> Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF0F172A)))
  MobileAppIconKey.CUSTOM_WEB -> Brush.linearGradient(listOf(Color(item.badgeColorStart), Color(item.badgeColorEnd)))
}

private fun DrawScope.drawPhoneIcon() {
  val w = size.width
  val h = size.height
  val path = Path().apply {
    moveTo(w * 0.30f, h * 0.24f)
    cubicTo(w * 0.36f, h * 0.21f, w * 0.42f, h * 0.27f, w * 0.44f, h * 0.34f)
    lineTo(w * 0.40f, h * 0.42f)
    cubicTo(w * 0.43f, h * 0.50f, w * 0.50f, h * 0.57f, w * 0.58f, h * 0.60f)
    lineTo(w * 0.66f, h * 0.56f)
    cubicTo(w * 0.73f, h * 0.58f, w * 0.79f, h * 0.64f, w * 0.76f, h * 0.70f)
    cubicTo(w * 0.73f, h * 0.77f, w * 0.62f, h * 0.79f, w * 0.54f, h * 0.75f)
    cubicTo(w * 0.38f, h * 0.68f, w * 0.28f, h * 0.55f, w * 0.24f, h * 0.42f)
    cubicTo(w * 0.21f, h * 0.34f, w * 0.24f, h * 0.27f, w * 0.30f, h * 0.24f)
    close()
  }
  drawPath(path, Color.White)
}

private fun DrawScope.drawWhatsAppIcon() {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.48f
  val r = w * 0.29f
  // Speech bubble outer ring
  drawCircle(Color.White, radius = r, center = Offset(cx, cy), style = Stroke(width = w * 0.075f))
  val tail = Path().apply {
    moveTo(cx - r * 0.52f, cy + r * 0.72f)
    lineTo(cx - r * 0.92f, cy + r * 1.08f)
    lineTo(cx - r * 0.14f, cy + r * 0.88f)
    close()
  }
  drawPath(tail, Color.White)
  // Small handset inside bubble
  val handset = Path().apply {
    moveTo(w * 0.38f, h * 0.35f)
    cubicTo(w * 0.41f, h * 0.33f, w * 0.44f, h * 0.37f, w * 0.45f, h * 0.41f)
    lineTo(w * 0.43f, h * 0.45f)
    cubicTo(w * 0.45f, h * 0.49f, w * 0.49f, h * 0.53f, w * 0.53f, h * 0.55f)
    lineTo(w * 0.57f, h * 0.53f)
    cubicTo(w * 0.61f, h * 0.54f, w * 0.64f, h * 0.57f, w * 0.62f, h * 0.60f)
    cubicTo(w * 0.60f, h * 0.64f, w * 0.54f, h * 0.65f, w * 0.49f, h * 0.62f)
    cubicTo(w * 0.41f, h * 0.58f, w * 0.36f, h * 0.51f, w * 0.34f, h * 0.44f)
    cubicTo(w * 0.33f, h * 0.40f, w * 0.35f, h * 0.36f, w * 0.38f, h * 0.35f)
    close()
  }
  drawPath(handset, Color.White)
}

private fun DrawScope.drawMessagesIcon() {
  val w = size.width
  val h = size.height
  drawRoundRect(
    color = Color.White,
    topLeft = Offset(w * 0.19f, h * 0.24f),
    size = Size(w * 0.62f, h * 0.44f),
    cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
  )
  val tail = Path().apply {
    moveTo(w * 0.31f, h * 0.64f)
    lineTo(w * 0.24f, h * 0.78f)
    lineTo(w * 0.44f, h * 0.66f)
    close()
  }
  drawPath(tail, Color.White)
  val dotColor = Color(0xFF2563EB)
  val dr = w * 0.048f
  drawCircle(dotColor, dr, Offset(w * 0.36f, h * 0.46f))
  drawCircle(dotColor, dr, Offset(w * 0.50f, h * 0.46f))
  drawCircle(dotColor, dr, Offset(w * 0.64f, h * 0.46f))
}

private fun DrawScope.drawFilesIcon() {
  val w = size.width
  val h = size.height
  // Back tab folder layer
  val backPath = Path().apply {
    moveTo(w * 0.17f, h * 0.29f)
    lineTo(w * 0.42f, h * 0.29f)
    lineTo(w * 0.49f, h * 0.36f)
    lineTo(w * 0.83f, h * 0.36f)
    lineTo(w * 0.83f, h * 0.74f)
    lineTo(w * 0.17f, h * 0.74f)
    close()
  }
  drawPath(backPath, Color(0xFFFFF3C4))
  // Crisp white sheet peeking out
  drawRoundRect(
    color = Color.White.copy(alpha = 0.90f),
    topLeft = Offset(w * 0.23f, h * 0.35f),
    size = Size(w * 0.54f, h * 0.12f),
    cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
  )
  // Front folder body
  drawRoundRect(
    color = Color.White,
    topLeft = Offset(w * 0.17f, h * 0.41f),
    size = Size(w * 0.66f, h * 0.35f),
    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
  )
  drawRoundRect(
    color = Color(0xFFF59E0B).copy(alpha = 0.35f),
    topLeft = Offset(w * 0.29f, h * 0.55f),
    size = Size(w * 0.42f, h * 0.06f),
    cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
  )
}

private fun DrawScope.drawMusicIcon() {
  val w = size.width
  val h = size.height
  val strokeW = w * 0.085f
  // Beam connecting two notes
  val beam = Path().apply {
    moveTo(w * 0.37f, h * 0.29f)
    lineTo(w * 0.72f, h * 0.21f)
    lineTo(w * 0.72f, h * 0.33f)
    lineTo(w * 0.37f, h * 0.41f)
    close()
  }
  drawPath(beam, Color.White)
  drawLine(Color.White, Offset(w * 0.41f, h * 0.33f), Offset(w * 0.41f, h * 0.68f), strokeWidth = strokeW, cap = StrokeCap.Round)
  drawLine(Color.White, Offset(w * 0.68f, h * 0.25f), Offset(w * 0.68f, h * 0.62f), strokeWidth = strokeW, cap = StrokeCap.Round)
  rotate(-18f, pivot = Offset(w * 0.34f, h * 0.68f)) {
    drawOval(Color.White, topLeft = Offset(w * 0.22f, h * 0.60f), size = Size(w * 0.24f, h * 0.17f))
  }
  rotate(-18f, pivot = Offset(w * 0.61f, h * 0.62f)) {
    drawOval(Color.White, topLeft = Offset(w * 0.49f, h * 0.54f), size = Size(w * 0.24f, h * 0.17f))
  }
}

private fun DrawScope.drawBrowserIcon() {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.50f
  drawCircle(Color.White.copy(alpha = 0.22f), radius = w * 0.35f, center = Offset(cx, cy))
  drawCircle(Color.White, radius = w * 0.31f, center = Offset(cx, cy), style = Stroke(width = w * 0.055f))
  // Compass diamond needle
  val north = Path().apply {
    moveTo(cx + w * 0.16f, cy - h * 0.16f)
    lineTo(cx - w * 0.05f, cy - w * 0.05f)
    lineTo(cx + w * 0.05f, cy + w * 0.05f)
    close()
  }
  val south = Path().apply {
    moveTo(cx - w * 0.16f, cy + h * 0.16f)
    lineTo(cx - w * 0.05f, cy - w * 0.05f)
    lineTo(cx + w * 0.05f, cy + w * 0.05f)
    close()
  }
  drawPath(north, Color(0xFFFB7185))
  drawPath(south, Color.White)
  drawCircle(Color(0xFF0F172A), radius = w * 0.032f, center = Offset(cx, cy))
}

private fun DrawScope.drawHubIcon() {
  val w = size.width
  val h = size.height
  // Two crisp stacked server blades
  listOf(0.24f, 0.54f).forEachIndexed { idx, top ->
    drawRoundRect(
      color = Color.White,
      topLeft = Offset(w * 0.19f, h * top),
      size = Size(w * 0.62f, h * 0.22f),
      cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
    )
    drawCircle(
      color = if (idx == 0) Color(0xFF22C55E) else Color(0xFF38BDF8),
      radius = w * 0.045f,
      center = Offset(w * 0.30f, h * (top + 0.11f)),
    )
    drawRoundRect(
      color = Color(0xFF4F46E5).copy(alpha = 0.45f),
      topLeft = Offset(w * 0.42f, h * (top + 0.085f)),
      size = Size(w * 0.30f, h * 0.05f),
      cornerRadius = CornerRadius(w * 0.025f, w * 0.025f),
    )
  }
}

private fun DrawScope.drawWebUiIcon() {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.50f
  val r = w * 0.30f
  val st = Stroke(width = w * 0.052f)
  drawCircle(Color.White, radius = r, center = Offset(cx, cy), style = st)
  drawOval(Color.White, topLeft = Offset(cx - r * 0.48f, cy - r), size = Size(r * 0.96f, r * 2f), style = st)
  drawLine(Color.White, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = w * 0.05f)
  drawLine(Color.White, Offset(cx - r * 0.85f, cy - r * 0.45f), Offset(cx + r * 0.85f, cy - r * 0.45f), strokeWidth = w * 0.036f)
  drawLine(Color.White, Offset(cx - r * 0.85f, cy + r * 0.45f), Offset(cx + r * 0.85f, cy + r * 0.45f), strokeWidth = w * 0.036f)
}

private fun DrawScope.drawChessIcon() {
  val w = size.width
  val h = size.height
  // Subtle diagonal checkered squares in background
  val sq = w * 0.25f
  for (r in 0..3) {
    for (c in 0..3) {
      if ((r + c) % 2 == 0) {
        drawRect(Color.White.copy(alpha = 0.08f), Offset(c * sq, r * sq), Size(sq, sq))
      }
    }
  }
  // Bold King silhouette with crown cross
  val crossW = w * 0.065f
  drawRoundRect(Color.White, Offset(w * 0.50f - crossW / 2f, h * 0.14f), Size(crossW, h * 0.18f), CornerRadius(crossW / 2f))
  drawRoundRect(Color.White, Offset(w * 0.41f, h * 0.195f), Size(w * 0.18f, crossW), CornerRadius(crossW / 2f))
  val crown = Path().apply {
    moveTo(w * 0.30f, h * 0.42f)
    cubicTo(w * 0.26f, h * 0.32f, w * 0.42f, h * 0.28f, w * 0.50f, h * 0.35f)
    cubicTo(w * 0.58f, h * 0.28f, w * 0.74f, h * 0.32f, w * 0.70f, h * 0.42f)
    lineTo(w * 0.64f, h * 0.58f)
    lineTo(w * 0.36f, h * 0.58f)
    close()
  }
  drawPath(crown, Color.White)
  drawRoundRect(Color.White, Offset(w * 0.31f, h * 0.60f), Size(w * 0.38f, h * 0.085f), CornerRadius(w * 0.04f))
  drawRoundRect(Color.White, Offset(w * 0.24f, h * 0.705f), Size(w * 0.52f, h * 0.115f), CornerRadius(w * 0.055f))
}

private fun DrawScope.drawLudoIcon() {
  val w = size.width
  val h = size.height
  val halfW = w * 0.5f
  val halfH = h * 0.5f
  // Authentic 4-quadrant Ludo board
  drawRect(Color(0xFFEF4444), Offset.Zero, Size(halfW, halfH))
  drawRect(Color(0xFF22C55E), Offset(halfW, 0f), Size(halfW, halfH))
  drawRect(Color(0xFF3B82F6), Offset(0f, halfH), Size(halfW, halfH))
  drawRect(Color(0xFFFACC15), Offset(halfW, halfH), Size(halfW, halfH))
  // White cross paths
  drawRect(Color.White.copy(alpha = 0.85f), Offset(w * 0.43f, 0f), Size(w * 0.14f, h))
  drawRect(Color.White.copy(alpha = 0.85f), Offset(0f, h * 0.43f), Size(w, h * 0.14f))
  // Tilted white die centered
  rotate(-12f, pivot = Offset(w * 0.5f, h * 0.5f)) {
    drawRoundRect(
      color = Color.White,
      topLeft = Offset(w * 0.29f, h * 0.29f),
      size = Size(w * 0.42f, h * 0.42f),
      cornerRadius = CornerRadius(w * 0.09f),
    )
    drawRoundRect(
      color = Color(0x330F172A),
      topLeft = Offset(w * 0.29f, h * 0.29f),
      size = Size(w * 0.42f, h * 0.42f),
      cornerRadius = CornerRadius(w * 0.09f),
      style = Stroke(width = w * 0.025f),
    )
    val pr = w * 0.042f
    drawCircle(Color(0xFF0F172A), pr, Offset(w * 0.40f, h * 0.40f))
    drawCircle(Color(0xFF0F172A), pr, Offset(w * 0.50f, h * 0.50f))
    drawCircle(Color(0xFF0F172A), pr, Offset(w * 0.60f, h * 0.60f))
    drawCircle(Color(0xFFEF4444), pr, Offset(w * 0.60f, h * 0.40f))
    drawCircle(Color(0xFFEF4444), pr, Offset(w * 0.40f, h * 0.60f))
  }
}

private fun DrawScope.drawTouchIcon() {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.50f
  drawCircle(Color.White.copy(alpha = 0.24f), w * 0.34f, Offset(cx, cy), style = Stroke(w * 0.055f))
  drawCircle(Color.White.copy(alpha = 0.48f), w * 0.22f, Offset(cx, cy), style = Stroke(w * 0.06f))
  drawCircle(Color.White, w * 0.11f, Offset(cx, cy))
  // Four sleek directional control dots
  val d = w * 0.30f
  val dr = w * 0.036f
  drawCircle(Color.White.copy(alpha = 0.8f), dr, Offset(cx, cy - d))
  drawCircle(Color.White.copy(alpha = 0.8f), dr, Offset(cx, cy + d))
  drawCircle(Color.White.copy(alpha = 0.8f), dr, Offset(cx - d, cy))
  drawCircle(Color.White.copy(alpha = 0.8f), dr, Offset(cx + d, cy))
}

private fun DrawScope.drawSettingsIcon() {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.50f
  // Precision 8-tooth gear
  for (i in 0 until 8) {
    rotate(i * 45f, pivot = Offset(cx, cy)) {
      drawRoundRect(
        color = Color.White,
        topLeft = Offset(cx - w * 0.085f, cy - h * 0.33f),
        size = Size(w * 0.17f, h * 0.20f),
        cornerRadius = CornerRadius(w * 0.035f),
      )
    }
  }
  drawCircle(Color.White, radius = w * 0.245f, center = Offset(cx, cy))
  drawCircle(Color(0xFF334155), radius = w * 0.115f, center = Offset(cx, cy))
  drawCircle(Color(0xFF94A3B8), radius = w * 0.06f, center = Offset(cx, cy))
}

private fun DrawScope.drawGoogleGIcon() {
  val w = size.width
  val h = size.height
  val sw = w * 0.155f
  val inset = w * 0.24f
  val topLeft = Offset(inset, inset)
  val arcSize = Size(w - inset * 2f, h - inset * 2f)
  val st = Stroke(width = sw, cap = StrokeCap.Butt)
  // Blue arc (right/bottom)
  drawArc(Color(0xFF4285F4), -12f, 62f, false, topLeft, arcSize, style = st)
  // Green arc (bottom)
  drawArc(Color(0xFF34A853), 50f, 95f, false, topLeft, arcSize, style = st)
  // Yellow arc (left)
  drawArc(Color(0xFFFBBC05), 145f, 80f, false, topLeft, arcSize, style = st)
  // Red arc (top)
  drawArc(Color(0xFFEA4335), 225f, 98f, false, topLeft, arcSize, style = st)
  // Blue horizontal crossbar
  drawRect(
    color = Color(0xFF4285F4),
    topLeft = Offset(w * 0.50f, h * 0.50f - sw * 0.48f),
    size = Size(w * 0.31f, sw * 0.96f),
  )
}

private fun DrawScope.drawDriveIcon() {
  val w = size.width
  val h = size.height
  // Blue bottom bar
  val blue = Path().apply {
    moveTo(w * 0.28f, h * 0.62f)
    lineTo(w * 0.80f, h * 0.62f)
    lineTo(w * 0.72f, h * 0.77f)
    lineTo(w * 0.20f, h * 0.77f)
    close()
  }
  drawPath(blue, Color(0xFF2684FC))
  // Green left slant
  val green = Path().apply {
    moveTo(w * 0.42f, h * 0.21f)
    lineTo(w * 0.50f, h * 0.35f)
    lineTo(w * 0.29f, h * 0.77f)
    lineTo(w * 0.19f, h * 0.62f)
    close()
  }
  drawPath(green, Color(0xFF00AC47))
  // Yellow right slant
  val yellow = Path().apply {
    moveTo(w * 0.42f, h * 0.21f)
    lineTo(w * 0.58f, h * 0.21f)
    lineTo(w * 0.81f, h * 0.62f)
    lineTo(w * 0.65f, h * 0.62f)
    close()
  }
  drawPath(yellow, Color(0xFFFFBA00))
}

private fun DrawScope.drawYouTubeIcon() {
  val w = size.width
  val h = size.height
  // Crisp white rounded play badge
  drawRoundRect(
    color = Color.White,
    topLeft = Offset(w * 0.16f, h * 0.27f),
    size = Size(w * 0.68f, h * 0.46f),
    cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
  )
  val play = Path().apply {
    moveTo(w * 0.43f, h * 0.39f)
    lineTo(w * 0.62f, h * 0.50f)
    lineTo(w * 0.43f, h * 0.61f)
    close()
  }
  drawPath(play, Color(0xFFDC2626))
}

private fun DrawScope.drawChatGptIcon() {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.50f
  val st = Stroke(width = w * 0.062f, cap = StrokeCap.Round, join = StrokeJoin.Round)
  // Six interlocking petal loops inspired by ChatGPT blossom mark
  for (i in 0 until 6) {
    rotate(i * 60f, pivot = Offset(cx, cy)) {
      drawRoundRect(
        color = Color.White,
        topLeft = Offset(cx - w * 0.11f, cy - h * 0.28f),
        size = Size(w * 0.22f, h * 0.30f),
        cornerRadius = CornerRadius(w * 0.11f, w * 0.11f),
        style = st,
      )
    }
  }
}

private fun DrawScope.drawGmailIcon() {
  val w = size.width
  val h = size.height
  val sw = w * 0.115f
  // Green right bar
  drawLine(Color(0xFF34A853), Offset(w * 0.76f, h * 0.31f), Offset(w * 0.76f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
  // Blue left bar
  drawLine(Color(0xFF4285F4), Offset(w * 0.24f, h * 0.31f), Offset(w * 0.24f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
  // Yellow top-right accent
  drawLine(Color(0xFFFBBC05), Offset(w * 0.76f, h * 0.31f), Offset(w * 0.50f, h * 0.53f), strokeWidth = sw, cap = StrokeCap.Round)
  // Red V centerpiece
  val redM = Path().apply {
    moveTo(w * 0.24f, h * 0.31f)
    lineTo(w * 0.50f, h * 0.53f)
    lineTo(w * 0.74f, h * 0.33f)
  }
  drawPath(redM, Color(0xFFEA4335), style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawMapsPinIcon() {
  val w = size.width
  val h = size.height
  val pin = Path().apply {
    moveTo(w * 0.50f, h * 0.81f)
    cubicTo(w * 0.34f, h * 0.62f, w * 0.24f, h * 0.51f, w * 0.24f, h * 0.39f)
    cubicTo(w * 0.24f, h * 0.24f, w * 0.36f, h * 0.16f, w * 0.50f, h * 0.16f)
    cubicTo(w * 0.64f, h * 0.16f, w * 0.76f, h * 0.24f, w * 0.76f, h * 0.39f)
    cubicTo(w * 0.76f, h * 0.51f, w * 0.66f, h * 0.62f, w * 0.50f, h * 0.81f)
    close()
  }
  drawPath(
    pin,
    Brush.verticalGradient(listOf(Color(0xFFEA4335), Color(0xFFFBBC05), Color(0xFF34A853))),
  )
  // Blue upper-left cap accent
  drawCircle(Color(0xFF4285F4), radius = w * 0.16f, center = Offset(w * 0.50f, h * 0.39f))
  drawCircle(Color.White, radius = w * 0.115f, center = Offset(w * 0.50f, h * 0.39f))
}

private fun DrawScope.drawDocsIcon() {
  val w = size.width
  val h = size.height
  val doc = Path().apply {
    moveTo(w * 0.25f, h * 0.17f)
    lineTo(w * 0.61f, h * 0.17f)
    lineTo(w * 0.76f, h * 0.32f)
    lineTo(w * 0.76f, h * 0.83f)
    lineTo(w * 0.25f, h * 0.83f)
    close()
  }
  drawPath(doc, Color.White)
  val fold = Path().apply {
    moveTo(w * 0.61f, h * 0.17f)
    lineTo(w * 0.61f, h * 0.32f)
    lineTo(w * 0.76f, h * 0.32f)
    close()
  }
  drawPath(fold, Color(0xFFBFDBFE))
  val lineColor = Color(0xFF2563EB)
  drawRoundRect(lineColor, Offset(w * 0.34f, h * 0.44f), Size(w * 0.32f, h * 0.055f), CornerRadius(w * 0.025f))
  drawRoundRect(lineColor, Offset(w * 0.34f, h * 0.56f), Size(w * 0.32f, h * 0.055f), CornerRadius(w * 0.025f))
  drawRoundRect(lineColor, Offset(w * 0.34f, h * 0.68f), Size(w * 0.21f, h * 0.055f), CornerRadius(w * 0.025f))
}

private fun DrawScope.drawPhotosPinwheelIcon() {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.50f
  val colors = listOf(Color(0xFFEA4335), Color(0xFF4285F4), Color(0xFF34A853), Color(0xFFFBBC05))
  colors.forEachIndexed { idx, col ->
    rotate(idx * 90f, pivot = Offset(cx, cy)) {
      drawArc(
        color = col,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(cx - w * 0.31f, cy - h * 0.155f),
        size = Size(w * 0.31f, h * 0.31f),
      )
    }
  }
}

private fun DrawScope.drawTranslateIcon() {
  val w = size.width
  val h = size.height
  // Folded back card
  drawRoundRect(Color.White.copy(alpha = 0.28f), Offset(w * 0.38f, h * 0.36f), Size(w * 0.42f, h * 0.44f), CornerRadius(w * 0.08f))
  // Crisp front white card
  drawRoundRect(Color.White, Offset(w * 0.19f, h * 0.20f), Size(w * 0.46f, h * 0.46f), CornerRadius(w * 0.09f))
  // Stylized bold 'A'
  val aStroke = Stroke(width = w * 0.065f, cap = StrokeCap.Round, join = StrokeJoin.Round)
  val aPath = Path().apply {
    moveTo(w * 0.31f, h * 0.55f)
    lineTo(w * 0.42f, h * 0.30f)
    lineTo(w * 0.53f, h * 0.55f)
  }
  drawPath(aPath, Color(0xFF2563EB), style = aStroke)
  drawLine(Color(0xFF2563EB), Offset(w * 0.35f, h * 0.47f), Offset(w * 0.49f, h * 0.47f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
  // Stylized '文' cross marks on right card
  drawLine(Color.White, Offset(w * 0.59f, h * 0.50f), Offset(w * 0.72f, h * 0.50f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
  drawLine(Color.White, Offset(w * 0.655f, h * 0.45f), Offset(w * 0.655f, h * 0.50f), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
  drawLine(Color.White, Offset(w * 0.61f, h * 0.66f), Offset(w * 0.70f, h * 0.53f), strokeWidth = w * 0.048f, cap = StrokeCap.Round)
  drawLine(Color.White, Offset(w * 0.62f, h * 0.56f), Offset(w * 0.71f, h * 0.66f), strokeWidth = w * 0.048f, cap = StrokeCap.Round)
}

private fun DrawScope.drawGitHubIcon() {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.54f
  // White circle backing silhouette
  drawCircle(Color.White, radius = w * 0.32f, center = Offset(cx, cy - h * 0.04f))
  // Cutout Octocat head + ears silhouette in dark obsidian
  val dark = Color(0xFF161B22)
  drawOval(dark, topLeft = Offset(cx - w * 0.19f, cy - h * 0.14f), size = Size(w * 0.38f, h * 0.25f))
  val leftEar = Path().apply {
    moveTo(cx - w * 0.18f, cy - h * 0.06f)
    lineTo(cx - w * 0.17f, cy - h * 0.21f)
    lineTo(cx - w * 0.06f, cy - h * 0.13f)
    close()
  }
  val rightEar = Path().apply {
    moveTo(cx + w * 0.18f, cy - h * 0.06f)
    lineTo(cx + w * 0.17f, cy - h * 0.21f)
    lineTo(cx + w * 0.06f, cy - h * 0.13f)
    close()
  }
  drawPath(leftEar, dark)
  drawPath(rightEar, dark)
  // Body stem
  drawRoundRect(dark, Offset(cx - w * 0.09f, cy + h * 0.08f), Size(w * 0.18f, h * 0.21f), CornerRadius(w * 0.05f))
  // Two subtle eyes
  drawCircle(Color.White, w * 0.032f, Offset(cx - w * 0.075f, cy - h * 0.01f))
  drawCircle(Color.White, w * 0.032f, Offset(cx + w * 0.075f, cy - h * 0.01f))
}

private fun DrawScope.drawXLogoIcon() {
  val w = size.width
  val h = size.height
  // Clean bold X mark
  val bar1 = Path().apply {
    moveTo(w * 0.25f, h * 0.23f)
    lineTo(w * 0.37f, h * 0.23f)
    lineTo(w * 0.75f, h * 0.77f)
    lineTo(w * 0.63f, h * 0.77f)
    close()
  }
  drawPath(bar1, Color.White)
  drawLine(
    color = Color.White,
    start = Offset(w * 0.71f, h * 0.24f),
    end = Offset(w * 0.28f, h * 0.76f),
    strokeWidth = w * 0.085f,
    cap = StrokeCap.Round,
  )
}

private fun DrawScope.drawNewsIcon() {
  val w = size.width
  val h = size.height
  // Blue newspaper header
  drawRoundRect(Color(0xFF0284C7), Offset(w * 0.19f, h * 0.22f), Size(w * 0.62f, h * 0.56f), CornerRadius(w * 0.09f))
  drawRoundRect(Color.White, Offset(w * 0.24f, h * 0.27f), Size(w * 0.52f, h * 0.16f), CornerRadius(w * 0.04f))
  drawRoundRect(Color(0xFFBAE6FD), Offset(w * 0.24f, h * 0.48f), Size(w * 0.24f, h * 0.24f), CornerRadius(w * 0.04f))
  drawRoundRect(Color.White, Offset(w * 0.53f, h * 0.50f), Size(w * 0.23f, h * 0.055f), CornerRadius(w * 0.025f))
  drawRoundRect(Color.White, Offset(w * 0.53f, h * 0.60f), Size(w * 0.23f, h * 0.055f), CornerRadius(w * 0.025f))
  drawRoundRect(Color.White, Offset(w * 0.53f, h * 0.69f), Size(w * 0.15f, h * 0.04f), CornerRadius(w * 0.02f))
}

private fun DrawScope.drawSpotifyIcon() {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.50f
  drawCircle(Color(0xFF1DB954), radius = w * 0.34f, center = Offset(cx, cy))
  val dark = Color(0xFF0F172A)
  listOf(
    Triple(0.39f, 0.24f, 0.068f),
    Triple(0.50f, 0.20f, 0.058f),
    Triple(0.60f, 0.16f, 0.048f),
  ).forEach { (yFrac, halfSpan, thickness) ->
    val p = Path().apply {
      moveTo(cx - w * halfSpan, h * yFrac)
      quadraticTo(cx + w * 0.02f, h * (yFrac - 0.07f), cx + w * halfSpan, h * (yFrac + 0.03f))
    }
    drawPath(p, dark, style = Stroke(width = w * thickness, cap = StrokeCap.Round))
  }
}

private fun DrawScope.drawGeminiStarIcon() {
  val w = size.width
  val h = size.height
  val cx = w * 0.50f
  val cy = h * 0.50f
  val star = Path().apply {
    moveTo(cx, h * 0.16f)
    quadraticTo(cx, cy, w * 0.84f, cy)
    quadraticTo(cx, cy, cx, h * 0.84f)
    quadraticTo(cx, cy, w * 0.16f, cy)
    quadraticTo(cx, cy, cx, h * 0.16f)
    close()
  }
  drawPath(
    star,
    Brush.linearGradient(
      colors = listOf(Color(0xFF60A5FA), Color(0xFFA78BFA), Color(0xFFF472B6)),
      start = Offset(w * 0.2f, h * 0.2f),
      end = Offset(w * 0.8f, h * 0.8f),
    ),
  )
  // Small companion sparkle
  val sx = w * 0.74f
  val sy = h * 0.28f
  val r = w * 0.075f
  val smallStar = Path().apply {
    moveTo(sx, sy - r)
    quadraticTo(sx, sy, sx + r, sy)
    quadraticTo(sx, sy, sx, sy + r)
    quadraticTo(sx, sy, sx - r, sy)
    quadraticTo(sx, sy, sx, sy - r)
    close()
  }
  drawPath(smallStar, Color(0xFFE0E7FF))
}
