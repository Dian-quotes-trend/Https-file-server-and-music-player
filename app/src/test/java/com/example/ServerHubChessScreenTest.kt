package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.hub.ChessBoardTheme
import com.example.lanfilebox.hub.ChessDifficulty
import com.example.lanfilebox.hub.ChessPreferences
import com.example.ui.hub.ServerHubChessScreen
import com.example.ui.theme.LanFileBoxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ServerHubChessScreenTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Before
  fun resetChessPrefs() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    ctx.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun offlineChessVsAi_allowsConsecutiveMovesAfterAiReplies() {
    composeTestRule.setContent {
      LanFileBoxTheme {
        ServerHubChessScreen(onBackToHub = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chess_status_text").assertTextContains("White to move")

    // Move 1: White e2 (row 6, col 4) -> e4 (row 4, col 4)
    composeTestRule.onNodeWithTag("chess_sq_6_4").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chess_sq_4_4").performScrollTo().performClick()

    // Wait for Black AI reply to finish (1. e4 ... recorded and turn back to White)
    composeTestRule.waitUntil(timeoutMillis = 8_000L) {
      composeTestRule.onAllNodesWithText("1. e4 ", substring = true).fetchSemanticsNodes().isNotEmpty() &&
        composeTestRule.onAllNodesWithText("White to move", substring = true).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chess_undo_button").assertIsEnabled()

    // Move 2: White g1 (row 7, col 6) -> f3 (row 5, col 5) must still work after AI reply
    composeTestRule.onNodeWithTag("chess_sq_7_6").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chess_sq_5_5").performScrollTo().performClick()

    // Wait for second AI reply
    composeTestRule.waitUntil(timeoutMillis = 8_000L) {
      composeTestRule.onAllNodesWithText("2. Nf3 ", substring = true).fetchSemanticsNodes().isNotEmpty() &&
        composeTestRule.onAllNodesWithText("White to move", substring = true).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chess_status_text").assertTextContains("White to move")
  }

  @Test
  fun chessSettingsSheet_changesDifficultyThemeAndCellCoordinates() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.setContent {
      LanFileBoxTheme {
        ServerHubChessScreen(onBackToHub = {})
      }
    }
    composeTestRule.waitForIdle()

    // Cell references (numbers 1-8 and letters a-h) should be visible by default
    composeTestRule.onNodeWithTag("chess_rank_8").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("chess_rank_1").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("chess_file_a").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("chess_file_h").performScrollTo().assertIsDisplayed()

    // Open Chess Settings sheet
    composeTestRule.onNodeWithTag("chess_settings_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chess_settings_sheet").assertIsDisplayed()

    // Select Grandmaster difficulty and Classic Wood board theme
    composeTestRule.onNodeWithTag("chess_setting_diff_grandmaster").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("chess_theme_wood").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("chess_toggle_coordinates").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // Close settings sheet
    composeTestRule.onNodeWithTag("chess_settings_done_button").performClick()
    composeTestRule.waitForIdle()

    // Difficulty chip reflects Grandmaster and coordinates are hidden
    composeTestRule.onNodeWithTag("chess_mode_ai").performScrollTo().assertTextContains("vs Grandmaster")
    assertTrue(composeTestRule.onAllNodesWithTag("chess_rank_8").fetchSemanticsNodes().isEmpty())
    assertTrue(composeTestRule.onAllNodesWithTag("chess_file_a").fetchSemanticsNodes().isEmpty())

    // Verify persisted in SharedPreferences
    val saved = ChessPreferences(ctx).load()
    assertEquals(ChessDifficulty.GRANDMASTER, saved.difficulty)
    assertEquals(ChessBoardTheme.CLASSIC_WOOD, saved.boardTheme)
    assertFalse(saved.showCoordinates)
  }
}
