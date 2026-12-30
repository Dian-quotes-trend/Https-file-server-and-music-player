package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.hub.HubLayoutPrefs
import com.example.lanfilebox.hub.LudoColor
import com.example.lanfilebox.hub.LudoControllerType
import com.example.lanfilebox.hub.LudoDifficulty
import com.example.lanfilebox.hub.LudoEngine
import com.example.lanfilebox.hub.LudoPersistence
import com.example.lanfilebox.hub.LudoPhase
import com.example.lanfilebox.hub.LudoPlayerSetup
import com.example.lanfilebox.hub.LudoPosition
import com.example.lanfilebox.hub.LudoRestoreResult
import com.example.lanfilebox.hub.LudoSoundEngine
import com.example.lanfilebox.hub.LudoSoundEvent
import com.example.ui.hub.ServerHubLudoScreen
import com.example.ui.theme.ServerHubTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LudoPersistenceAndUiTest {

  @get:Rule val composeRule = createComposeRule()
  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    LudoPersistence.clearSavedState(context)
    LudoPersistence.setSoundEnabled(context, true)
  }

  @Test
  fun persistence_roundTripsValidGameAndDetectsCorruptOrUnsupportedSchema() {
    var game =
      LudoEngine.createGame(
        playerCount = 3,
        setups =
          listOf(
            LudoPlayerSetup("Alice", LudoControllerType.HUMAN),
            LudoPlayerSetup("Bot 1", LudoControllerType.COMPUTER),
            LudoPlayerSetup("Cara", LudoControllerType.HUMAN),
          ),
        difficulty = LudoDifficulty.HARD,
      )
    game = game.copy(tokens = game.tokens.map { if (it.id == "red_0") it.copy(position = LudoPosition.Track(12)) else it })
    LudoPersistence.saveState(context, game)

    val restored = LudoPersistence.restoreState(context)
    assertTrue(restored is LudoRestoreResult.Restored)
    val loaded = (restored as LudoRestoreResult.Restored).state
    assertEquals(3, loaded.playerCount)
    assertEquals(LudoDifficulty.HARD, loaded.aiDifficulty)
    assertEquals(LudoControllerType.COMPUTER, loaded.players[1].controller)
    assertEquals(LudoPosition.Track(12), loaded.tokens.first { it.id == "red_0" }.position)

    val badVersion = LudoPersistence.deserializeAndValidate("""{"rulesVersion":99,"gameId":"x"}""")
    assertTrue(badVersion is LudoRestoreResult.Corrupted)

    val badJson = LudoPersistence.deserializeAndValidate("{not-json")
    assertTrue(badJson is LudoRestoreResult.Corrupted)
  }

  @Test
  fun soundEngine_persistsPreferenceAndSilencesWhenMuted() {
    LudoPersistence.setSoundEnabled(context, false)
    assertFalse(LudoPersistence.isSoundEnabled(context))

    val seen = mutableListOf<LudoSoundEvent>()
    val engine = LudoSoundEngine(enabled = false).apply { onEventDispatchedForTest = { seen += it } }
    engine.play(LudoSoundEvent.DICE_SETTLE)
    assertTrue(seen.isEmpty())

    engine.enabled = true
    engine.play(LudoSoundEvent.DICE_SETTLE)
    assertEquals(listOf(LudoSoundEvent.DICE_SETTLE), seen)
    engine.release()
  }

  @Test
  fun hubLayout_keepsChessAndAddsLudoAlongside() {
    assertTrue(HubLayoutPrefs.DEFAULT_ORDER.contains(HubLayoutPrefs.CARD_PLAY_CHESS))
    assertTrue(HubLayoutPrefs.DEFAULT_ORDER.contains(HubLayoutPrefs.CARD_PLAY_LUDO))
    val chessIdx = HubLayoutPrefs.DEFAULT_ORDER.indexOf(HubLayoutPrefs.CARD_PLAY_CHESS)
    val ludoIdx = HubLayoutPrefs.DEFAULT_ORDER.indexOf(HubLayoutPrefs.CARD_PLAY_LUDO)
    assertEquals(chessIdx + 1, ludoIdx)
  }

  @Test
  fun ludoScreen_quickStartsVsComputerAndRendersBoardAndRollButton() {
    val fakeSound = LudoSoundEngine(enabled = false)
    composeRule.setContent {
      ServerHubTheme {
        ServerHubLudoScreen(onBackToHub = {}, soundEngineOverride = fakeSound)
      }
    }
    composeRule.waitUntil(3_000L) {
      composeRule.onAllNodesWithTag("ludo_quick_vs_computer_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("ludo_quick_vs_computer_btn").assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("ludo_top_header").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_board_canvas").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_player_panel_red").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_player_panel_green").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_player_panel_blue").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_player_panel_yellow").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_die_face_red").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_die_face_yellow").assertIsDisplayed()
    // Each die has a visible action/state label; only the active player's label says ROLL.
    composeRule.onNodeWithTag("ludo_roll_label_red").assertIsDisplayed().assertTextEquals("ROLL")
    composeRule.onNodeWithTag("ludo_roll_label_green").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_roll_label_blue").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_roll_label_yellow").assertIsDisplayed()
    // Only active player's (Red) roll control is enabled; others stay visible but disabled.
    composeRule.onNodeWithTag("ludo_roll_btn_red").assertIsDisplayed().assertIsEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_green").assertIsDisplayed().assertIsNotEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_blue").assertIsDisplayed().assertIsNotEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_yellow").assertIsDisplayed().assertIsNotEnabled()
    fakeSound.release()
  }

  @Test
  fun setupScreen_hidesAiDifficultyWhenAllSeatsAreHumanAndStartsThreePlayerMatch() {
    val fakeSound = LudoSoundEngine(enabled = false)
    composeRule.setContent {
      ServerHubTheme {
        ServerHubLudoScreen(onBackToHub = {}, soundEngineOverride = fakeSound)
      }
    }
    composeRule.waitUntil(3_000L) {
      composeRule.onAllNodesWithTag("ludo_player_count_3").fetchSemanticsNodes().isNotEmpty()
    }
    // By default Seat 1 is Computer -> AI difficulty visible.
    composeRule.onNodeWithTag("ludo_ai_difficulty_section").performScrollTo().assertIsDisplayed()

    // Switch Seat 1 to Human -> all active seats are Human -> AI difficulty must hide.
    composeRule.onNodeWithTag("ludo_seat_1_human").performScrollTo().performClick()
    composeRule.waitUntil(2_000L) {
      composeRule.onAllNodesWithTag("ludo_ai_difficulty_section").fetchSemanticsNodes().isEmpty()
    }

    // Cannot turn the only Human seat (if we also test 3P) into Computer when it's the last Human:
    // Currently Seat 0 & Seat 1 are Human; select 3P (Seat 2 defaults to Computer -> difficulty returns).
    composeRule.onNodeWithTag("ludo_player_count_3").performScrollTo().performClick()
    composeRule.onNodeWithTag("ludo_ai_difficulty_section").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_start_game_btn").performScrollTo().performClick()

    composeRule.onNodeWithTag("ludo_player_panel_red").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_player_panel_green").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_player_panel_yellow").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_player_panel_blue").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_roll_btn_red").assertIsEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_green").assertIsNotEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_yellow").assertIsNotEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_blue").assertIsNotEnabled()
    fakeSound.release()
  }

  @Test
  fun gameplay_pauseMenuOpensResumesAndConfirmsRestart() {
    val fakeSound = LudoSoundEngine(enabled = false)
    composeRule.setContent {
      ServerHubTheme {
        ServerHubLudoScreen(onBackToHub = {}, soundEngineOverride = fakeSound)
      }
    }
    composeRule.waitUntil(3_000L) {
      composeRule.onAllNodesWithTag("ludo_quick_vs_computer_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("ludo_quick_vs_computer_btn").performClick()
    composeRule.onNodeWithTag("ludo_menu_btn").performClick()
    composeRule.onNodeWithTag("ludo_pause_menu_overlay").assertIsDisplayed()

    // Sound toggle inside menu persists preference.
    composeRule.onNodeWithTag("ludo_menu_sound_switch").performClick()
    assertFalse(LudoPersistence.isSoundEnabled(context))

    // Resume closes overlay and restores gameplay.
    composeRule.onNodeWithTag("ludo_resume_btn").performClick()
    composeRule.waitUntil(2_000L) {
      composeRule.onAllNodesWithTag("ludo_pause_menu_overlay").fetchSemanticsNodes().isEmpty()
    }

    // Re-open menu -> Restart requires confirmation -> confirming returns to Setup.
    composeRule.onNodeWithTag("ludo_pause_btn").performClick()
    composeRule.onNodeWithTag("ludo_restart_menu_btn").performClick()
    composeRule.onNodeWithTag("ludo_confirm_restart_btn").assertIsDisplayed().performClick()
    composeRule.waitUntil(2_000L) {
      composeRule.onAllNodesWithTag("ludo_quick_vs_computer_btn").fetchSemanticsNodes().isNotEmpty()
    }
    fakeSound.release()
  }

  @Test
  fun corruptSave_showsRecoveryCardAndStartFreshClearsCorruptData() {
    context.getSharedPreferences("lan_filebox_ludo_prefs", Context.MODE_PRIVATE)
      .edit()
      .putString("ludo_saved_state_json", "{corrupted_json")
      .commit()

    val fakeSound = LudoSoundEngine(enabled = false)
    composeRule.setContent {
      ServerHubTheme {
        ServerHubLudoScreen(onBackToHub = {}, soundEngineOverride = fakeSound)
      }
    }
    composeRule.waitUntil(3_000L) {
      composeRule.onAllNodesWithTag("ludo_corrupt_save_view").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("ludo_corrupt_reset_btn").assertIsDisplayed().performClick()
    composeRule.waitUntil(2_000L) {
      composeRule.onAllNodesWithTag("ludo_quick_vs_computer_btn").fetchSemanticsNodes().isNotEmpty()
    }
    assertTrue(LudoPersistence.restoreState(context) is LudoRestoreResult.Empty)
    fakeSound.release()
  }

  @Test
  fun victoryState_displaysGameOverOverlayAndBlocksFurtherRolls() {
    var wonState =
      LudoEngine.createGame(
        playerCount = 2,
        setups = listOf(LudoPlayerSetup("Alice", LudoControllerType.HUMAN), LudoPlayerSetup("Computer", LudoControllerType.COMPUTER)),
      )
    wonState =
      wonState.copy(
        tokens = wonState.tokens.map { if (it.owner == LudoColor.RED) it.copy(position = LudoPosition.Finished) else it },
        phase = LudoPhase.GAME_OVER,
        winner = LudoColor.RED,
        rankings = listOf(LudoColor.RED, LudoColor.YELLOW),
      )
    LudoPersistence.saveState(context, wonState)

    val fakeSound = LudoSoundEngine(enabled = false)
    composeRule.setContent {
      ServerHubTheme {
        ServerHubLudoScreen(onBackToHub = {}, soundEngineOverride = fakeSound)
      }
    }
    composeRule.waitUntil(3_000L) {
      composeRule.onAllNodesWithTag("ludo_game_over_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("ludo_roll_btn_red").assertIsNotEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_green").assertIsNotEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_blue").assertIsNotEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_yellow").assertIsNotEnabled()
    composeRule.onNodeWithTag("ludo_play_again_btn").assertIsEnabled().performClick()
    composeRule.waitUntil(2_000L) {
      composeRule.onAllNodesWithTag("ludo_game_over_card").fetchSemanticsNodes().isEmpty()
    }
    composeRule.onNodeWithTag("ludo_roll_btn_red").assertIsEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_yellow").assertIsNotEnabled()
    fakeSound.release()
  }

  @Test
  @org.robolectric.annotation.Config(qualifiers = "w860dp-h420dp-land")
  fun landscapeContainer_rendersBoardAndControlsSimultaneously() {
    val game =
      LudoEngine.createGame(
        playerCount = 4,
        setups =
          listOf(
            LudoPlayerSetup("Red", LudoControllerType.HUMAN),
            LudoPlayerSetup("Green", LudoControllerType.COMPUTER),
            LudoPlayerSetup("Yellow", LudoControllerType.HUMAN),
            LudoPlayerSetup("Blue", LudoControllerType.COMPUTER),
          ),
      )
    LudoPersistence.saveState(context, game)
    val fakeSound = LudoSoundEngine(enabled = false)
    composeRule.setContent {
      ServerHubTheme {
        ServerHubLudoScreen(onBackToHub = {}, soundEngineOverride = fakeSound)
      }
    }
    composeRule.waitUntil(3_000L) {
      composeRule.onAllNodesWithTag("ludo_board_canvas").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("ludo_board_canvas").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_player_panel_red").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_player_panel_green").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_player_panel_blue").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_player_panel_yellow").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_die_face_red").assertIsDisplayed()
    composeRule.onNodeWithTag("ludo_roll_btn_red").assertIsDisplayed().assertIsEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_green").assertIsDisplayed().assertIsNotEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_blue").assertIsDisplayed().assertIsNotEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_yellow").assertIsDisplayed().assertIsNotEnabled()
    fakeSound.release()
  }

  @Test
  fun diceRoll_gatesRepeatTapsDuringTumbleAndRecoversAfterSettle() {
    val fakeSound = LudoSoundEngine(enabled = false)
    composeRule.setContent {
      ServerHubTheme {
        ServerHubLudoScreen(onBackToHub = {}, soundEngineOverride = fakeSound)
      }
    }
    composeRule.waitUntil(3_000L) {
      composeRule.onAllNodesWithTag("ludo_quick_vs_computer_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithTag("ludo_quick_vs_computer_btn").performClick()
    composeRule.onNodeWithTag("ludo_roll_btn_red").assertIsEnabled().performClick()
    // Immediately after tap, repeat rolls are blocked while the 3D die tumbles.
    composeRule.onNodeWithTag("ludo_roll_btn_red").assertIsNotEnabled()
    composeRule.onNodeWithTag("ludo_roll_btn_yellow").assertIsNotEnabled()
    // After the 800ms tumble completes and state commits, die stays visible with settled value.
    composeRule.waitUntil(2_500L) {
      val state = LudoPersistence.restoreState(context)
      state is LudoRestoreResult.Restored && state.state.turnNumber >= 1 && state.state.lastMove != null
    }
    composeRule.onNodeWithTag("ludo_die_face_red").assertIsDisplayed()
    fakeSound.release()
  }
}
