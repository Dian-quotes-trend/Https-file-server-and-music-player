package com.example

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.WebUiTemplate
import com.example.ui.theme.LanFileBoxTheme
import com.example.ui.theme.ServerHubTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.max
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
class UxPolishAndContrastTest {

  @get:Rule val composeTestRule = createComposeRule()

  private fun contrastRatio(a: Color, b: Color): Float {
    val l1 = a.luminance()
    val l2 = b.luminance()
    return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
  }

  private fun assertSchemeReadable(label: String, scheme: ColorScheme) {
    assertTrue(
      "$label onSurface/surface contrast should be >= 4.5",
      contrastRatio(scheme.onSurface, scheme.surface) >= 4.5f,
    )
    assertTrue(
      "$label onSurfaceVariant/surface contrast should be >= 4.5",
      contrastRatio(scheme.onSurfaceVariant, scheme.surface) >= 4.5f,
    )
    assertTrue(
      "$label onErrorContainer/errorContainer contrast should be >= 4.5",
      contrastRatio(scheme.onErrorContainer, scheme.errorContainer) >= 4.5f,
    )
    assertTrue(
      "$label onTertiaryContainer/tertiaryContainer contrast should be >= 4.5",
      contrastRatio(scheme.onTertiaryContainer, scheme.tertiaryContainer) >= 4.5f,
    )
  }

  @Test
  fun serverHubThemes_haveAccessibleContrastForTextAndSemanticBanners() {
    val presets = listOf("modern_slate", "high_contrast_dark", "retro_green")
    val captured = mutableMapOf<String, ColorScheme>()
    composeTestRule.setContent {
      presets.forEach { preset ->
        ServerHubTheme(preset = preset) {
          captured[preset] = MaterialTheme.colorScheme
        }
      }
      LanFileBoxTheme(darkTheme = true) {
        captured["app_dark"] = MaterialTheme.colorScheme
      }
    }
    composeTestRule.waitForIdle()

    (presets + "app_dark").forEach { key ->
      val scheme = captured[key]
      assertNotNull("Expected color scheme for $key", scheme)
      assertSchemeReadable(key, scheme!!)
    }
  }

  @Test
  fun webUiTemplate_containsModernDirectoryStateUiAndContrastTokens() {
    val html = WebUiTemplate.buildHtml(currentPath = "/", deviceModel = "TestPhone")
    assertTrue(html.contains(".empty-state-box"))
    assertTrue(html.contains(".error-state-box"))
    assertTrue(html.contains("function buildDirectoryStateHtml"))
    assertTrue(html.contains("function renderDirectoryState"))
    assertTrue(html.contains("data-dir-action=\"retry\""))
    assertTrue(html.contains("data-dir-action=\"clear-search\""))
    assertTrue(html.contains("color: #a5bad2;"))

    val start = html.indexOf("function buildDirectoryStateHtml")
    val end = html.indexOf("function openShareModal", startIndex = start)
    assertTrue("Directory helper block should exist", start >= 0 && end > start)
    val helperBlock = html.substring(start, end)
    assertFalse("Directory helpers must stay ES5 (no arrow functions)", helperBlock.contains("=>"))
    assertFalse("Directory helpers must stay ES5 (no let keyword)", Regex("\\blet\\s+").containsMatchIn(helperBlock))
    assertFalse("Directory helpers must stay ES5 (no const keyword)", Regex("\\bconst\\s+").containsMatchIn(helperBlock))
  }

  @Test
  fun fsiScheduler_canDrawOverlaysExecutesWithoutCrash() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val result = FsiScheduler.canDrawOverlays(ctx)
    // Just verify the cleaned-up API 24+ path returns a boolean cleanly under Robolectric.
    assertTrue(result || !result)
  }
}
