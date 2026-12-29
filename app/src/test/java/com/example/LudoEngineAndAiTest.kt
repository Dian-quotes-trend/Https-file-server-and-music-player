package com.example

import com.example.lanfilebox.hub.LudoAi
import com.example.lanfilebox.hub.LudoColor
import com.example.lanfilebox.hub.LudoControllerType
import com.example.lanfilebox.hub.LudoDifficulty
import com.example.lanfilebox.hub.LudoEngine
import com.example.lanfilebox.hub.LudoGameState
import com.example.lanfilebox.hub.LudoPhase
import com.example.lanfilebox.hub.LudoPlayerSetup
import com.example.lanfilebox.hub.LudoPosition
import com.example.lanfilebox.hub.LudoSoundEvent
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LudoEngineAndAiTest {

  private fun twoPlayerGame(
    p2Controller: LudoControllerType = LudoControllerType.HUMAN,
    diff: LudoDifficulty = LudoDifficulty.NORMAL,
  ): LudoGameState =
    LudoEngine.createGame(
      playerCount = 2,
      setups = listOf(LudoPlayerSetup("Alice", LudoControllerType.HUMAN), LudoPlayerSetup("Bob", p2Controller)),
      difficulty = diff,
    )

  private fun replaceToken(state: LudoGameState, id: String, pos: LudoPosition): LudoGameState =
    state.copy(tokens = state.tokens.map { if (it.id == id) it.copy(position = pos) else it })

  @Test
  fun createGame_assignsExpectedSeatsColorsAndYardTokens() {
    val g2 = twoPlayerGame()
    assertEquals(listOf(LudoColor.RED, LudoColor.YELLOW), g2.players.map { it.color })
    assertEquals(8, g2.tokens.size)
    assertTrue(g2.tokens.all { it.position is LudoPosition.Yard })

    val g3 = LudoEngine.createGame(3, List(3) { LudoPlayerSetup("P${it + 1}") })
    assertEquals(listOf(LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW), g3.players.map { it.color })
    assertEquals(12, g3.tokens.size)

    val g4 = LudoEngine.createGame(4, List(4) { LudoPlayerSetup("P${it + 1}") })
    assertEquals(listOf(LudoColor.RED, LudoColor.GREEN, LudoColor.YELLOW, LudoColor.BLUE), g4.players.map { it.color })
    assertEquals(16, g4.tokens.size)
  }

  @Test(expected = IllegalArgumentException::class)
  fun createGame_rejectsAllComputerSeats() {
    LudoEngine.createGame(
      2,
      listOf(LudoPlayerSetup("AI 1", LudoControllerType.COMPUTER), LudoPlayerSetup("AI 2", LudoControllerType.COMPUTER)),
    )
  }

  @Test
  fun trackGeometry_has52UniqueCoordsAndValidWrapsAndStarts() {
    assertEquals(52, LudoEngine.TRACK_COORDS.size)
    assertEquals(52, LudoEngine.TRACK_COORDS.distinct().size)
    assertEquals(0, LudoEngine.globalTrackIndex(LudoColor.RED, 0))
    assertEquals(51, LudoEngine.globalTrackIndex(LudoColor.RED, 51))
    assertEquals(0, LudoEngine.globalTrackIndex(LudoColor.RED, 52))
    assertEquals(13, LudoEngine.globalTrackIndex(LudoColor.GREEN, 0))
    assertEquals(12, LudoEngine.globalTrackIndex(LudoColor.GREEN, 51))
    assertEquals(26, LudoEngine.globalTrackIndex(LudoColor.YELLOW, 0))
    assertEquals(39, LudoEngine.globalTrackIndex(LudoColor.BLUE, 0))
    assertTrue(LudoEngine.isSafeGlobalCell(0))
    assertTrue(LudoEngine.isSafeGlobalCell(8))
    assertTrue(LudoEngine.isSafeGlobalCell(21))
    assertTrue(LudoEngine.isSafeGlobalCell(34))
    assertTrue(LudoEngine.isSafeGlobalCell(47))
    assertFalse(LudoEngine.isSafeGlobalCell(1))
  }

  @Test
  fun yardEntry_rejects1To5AndEntersOn6ConsumingTheSix() {
    val g = twoPlayerGame()
    for (roll in 1..5) {
      val r = LudoEngine.rollDie(g, { roll })
      assertTrue(r.accepted)
      assertEquals(LudoPhase.WAITING_FOR_ROLL, r.state.phase)
      assertEquals(1, r.state.activePlayerIndex) // turn advances
      assertTrue(r.state.tokens.all { it.position is LudoPosition.Yard })
    }
    val rolled6 = LudoEngine.rollDie(g, { 6 })
    assertTrue(rolled6.accepted)
    assertEquals(LudoPhase.AWAITING_TOKEN_SELECTION, rolled6.state.phase)
    assertEquals(4, rolled6.state.legalTokenIds.size)

    val moved = LudoEngine.applyMove(rolled6.state, "red_0")
    assertTrue(moved.accepted)
    assertEquals(LudoPosition.Track(0), moved.state.tokens.first { it.id == "red_0" }.position)
    assertEquals(0, moved.state.activePlayerIndex) // extra roll!
    assertEquals(LudoPhase.WAITING_FOR_ROLL, moved.state.phase)
    assertTrue(moved.soundEvents.contains(LudoSoundEvent.TOKEN_ENTER))
  }

  @Test
  fun thirdConsecutiveSix_forfeitsRollAndAdvancesTurn() {
    var s = twoPlayerGame()
    s = replaceToken(s, "red_0", LudoPosition.Track(0))
    val r1 = LudoEngine.rollDie(s, { 6 })
    val m1 = LudoEngine.applyMove(r1.state, "red_0")
    assertEquals(1, m1.state.consecutiveSixes)

    val r2 = LudoEngine.rollDie(m1.state, { 6 })
    val m2 = LudoEngine.applyMove(r2.state, "red_0")
    assertEquals(2, m2.state.consecutiveSixes)

    val r3 = LudoEngine.rollDie(m2.state, { 6 })
    assertTrue(r3.accepted)
    assertEquals(1, r3.state.activePlayerIndex)
    assertEquals(0, r3.state.consecutiveSixes)
    assertEquals(LudoPhase.WAITING_FOR_ROLL, r3.state.phase)
    assertTrue(r3.state.lastMove?.forfeitedThreeSixes == true)
  }

  @Test
  fun rollingSixWithNoLegalMove_grantsExtraRollWithoutHanging() {
    var s = twoPlayerGame()
    // Put all 4 red tokens in home lane step 4 (needs exact 1 to finish; roll 6 has no legal move).
    (0..3).forEach { i -> s = replaceToken(s, "red_$i", LudoPosition.HomeLane(4)) }
    val r = LudoEngine.rollDie(s, { 6 })
    assertTrue(r.accepted)
    assertEquals(0, r.state.activePlayerIndex)
    assertEquals(LudoPhase.WAITING_FOR_ROLL, r.state.phase)
    assertTrue(r.state.legalTokenIds.isEmpty())
    assertTrue(r.state.lastMessage.contains("extra roll", ignoreCase = true))
  }

  @Test
  fun exactRollRequiredToFinish_rejectsOvershootAndIgnoresFinishedTokens() {
    var s = twoPlayerGame()
    s = replaceToken(s, "red_0", LudoPosition.HomeLane(3)) // needs 2 to finish
    s = replaceToken(s, "red_1", LudoPosition.Finished)
    assertEquals(null, LudoEngine.computeDestination(LudoColor.RED, LudoPosition.HomeLane(3), 3))
    assertEquals(LudoPosition.Finished, LudoEngine.computeDestination(LudoColor.RED, LudoPosition.HomeLane(3), 2))
    assertEquals(null, LudoEngine.computeDestination(LudoColor.RED, LudoPosition.Finished, 1))
    assertTrue(LudoEngine.legalMoves(s, 3).isEmpty())
    assertEquals(listOf("red_0"), LudoEngine.legalMoves(s, 2))
  }

  @Test
  fun capture_returnsSingleUnprotectedOpponentToYardWithoutExtraRoll() {
    var s = twoPlayerGame()
    // Red at global 5, Yellow at global 7 (progress 33 for Yellow: (26 + 33) % 52 = 7).
    s = replaceToken(s, "red_0", LudoPosition.Track(5))
    s = replaceToken(s, "yellow_0", LudoPosition.Track(33))
    assertEquals(7, LudoEngine.globalTrackIndex(LudoColor.YELLOW, 33))
    assertFalse(LudoEngine.isSafeGlobalCell(7))

    val r = LudoEngine.rollDie(s, { 2 })
    val m = LudoEngine.applyMove(r.state, "red_0")
    assertTrue(m.accepted)
    assertEquals("yellow_0", m.capturedTokenId)
    assertEquals(LudoPosition.Yard, m.state.tokens.first { it.id == "yellow_0" }.position)
    assertEquals(1, m.state.activePlayerIndex) // No extra roll for capture!
    assertTrue(m.soundEvents.contains(LudoSoundEvent.CAPTURE))
  }

  @Test
  fun safeCell_preventsCapture() {
    var s = twoPlayerGame()
    // Safe star cell is global 8. Yellow progress to global 8: (26 + 34) % 52 = 8.
    s = replaceToken(s, "red_0", LudoPosition.Track(6))
    s = replaceToken(s, "yellow_0", LudoPosition.Track(34))
    assertEquals(8, LudoEngine.globalTrackIndex(LudoColor.YELLOW, 34))
    val r = LudoEngine.rollDie(s, { 2 })
    val m = LudoEngine.applyMove(r.state, "red_0")
    assertTrue(m.accepted)
    assertNull(m.capturedTokenId)
    assertEquals(LudoPosition.Track(34), m.state.tokens.first { it.id == "yellow_0" }.position)
  }

  @Test
  fun blockade_preventsLandingOnAndPassingThrough() {
    var s = twoPlayerGame()
    // Yellow blockade at global 7 ((26 + 33) % 52 = 7).
    s = replaceToken(s, "red_0", LudoPosition.Track(5))
    s = replaceToken(s, "yellow_0", LudoPosition.Track(33))
    s = replaceToken(s, "yellow_1", LudoPosition.Track(33))
    assertEquals(LudoColor.YELLOW, LudoEngine.blockadesByColor(s)[7])
    assertTrue("Cannot land on blockade", LudoEngine.legalMoves(s, 2).isEmpty())
    assertTrue("Cannot pass through blockade", LudoEngine.legalMoves(s, 4).isEmpty())
  }

  @Test
  fun victory_endsMatchAndBlocksFurtherRollsAndMoves() {
    var s = twoPlayerGame()
    (0..2).forEach { i -> s = replaceToken(s, "red_$i", LudoPosition.Finished) }
    s = replaceToken(s, "red_3", LudoPosition.HomeLane(4))
    val r = LudoEngine.rollDie(s, { 1 })
    val m = LudoEngine.applyMove(r.state, "red_3")
    assertTrue(m.accepted)
    assertEquals(LudoPhase.GAME_OVER, m.state.phase)
    assertEquals(LudoColor.RED, m.state.winner)
    assertTrue(m.soundEvents.contains(LudoSoundEvent.VICTORY))
    assertFalse(LudoEngine.rollDie(m.state, { 6 }).accepted)
    assertFalse(LudoEngine.applyMove(m.state, "red_3").accepted)
  }

  @Test
  fun invalidActions_rejectedWithoutCorruptingState() {
    val g = twoPlayerGame()
    assertFalse(LudoEngine.applyMove(g, "red_0").accepted)
    val rolled = LudoEngine.rollDie(g, { 6 }).state
    assertFalse(LudoEngine.rollDie(rolled, { 4 }).accepted)
    assertFalse(LudoEngine.applyMove(rolled, "yellow_0").accepted)
    assertEquals(LudoPhase.AWAITING_TOKEN_SELECTION, rolled.phase)
  }

  @Test
  fun aiDifficulties_alwaysChooseLegalMovesAndPreferFinishOrCapture() {
    var s = twoPlayerGame(p2Controller = LudoControllerType.COMPUTER, diff = LudoDifficulty.HARD)
    s = s.copy(activePlayerIndex = 1, currentDie = 2, phase = LudoPhase.AWAITING_TOKEN_SELECTION)
    s = replaceToken(s, "yellow_0", LudoPosition.HomeLane(3)) // finishes on 2!
    s = replaceToken(s, "yellow_1", LudoPosition.Track(4))
    val legal = LudoEngine.legalMoves(s, 2)
    s = s.copy(legalTokenIds = legal)

    LudoDifficulty.entries.forEach { diff ->
      val pick = LudoAi.chooseMoveSafe(s, diff, Random(42))
      assertNotNull(pick)
      assertTrue(pick in legal)
      if (diff != LudoDifficulty.EASY) {
        assertEquals("yellow_0", pick) // Normal & Hard must prioritize finishing!
      }
    }

    // Capture preference check on Normal & Hard
    var capState = twoPlayerGame(p2Controller = LudoControllerType.COMPUTER)
    capState = capState.copy(activePlayerIndex = 1, currentDie = 2, phase = LudoPhase.AWAITING_TOKEN_SELECTION)
    // Yellow at progress 4 (global 30), Red at progress 32 (global 32).
    capState = replaceToken(capState, "yellow_0", LudoPosition.Track(4))
    capState = replaceToken(capState, "yellow_1", LudoPosition.Track(10))
    capState = replaceToken(capState, "red_0", LudoPosition.Track(32))
    capState = capState.copy(legalTokenIds = LudoEngine.legalMoves(capState, 2))
    assertEquals("yellow_0", LudoAi.chooseMoveSafe(capState, LudoDifficulty.NORMAL, Random(1)))
    assertEquals("yellow_0", LudoAi.chooseMoveSafe(capState, LudoDifficulty.HARD, Random(1)))
  }

  @Test
  fun pauseAndResume_preservesPhaseDieAndLegalMoves() {
    val rolled = LudoEngine.rollDie(twoPlayerGame(), { 6 }).state
    assertEquals(LudoPhase.AWAITING_TOKEN_SELECTION, rolled.phase)
    val paused = LudoEngine.pauseGame(rolled)
    assertEquals(LudoPhase.PAUSED, paused.phase)
    assertFalse(LudoEngine.rollDie(paused, { 6 }).accepted)
    assertFalse(LudoEngine.applyMove(paused, "red_0").accepted)

    val resumed = LudoEngine.resumeGame(paused)
    assertEquals(LudoPhase.AWAITING_TOKEN_SELECTION, resumed.phase)
    assertEquals(6, resumed.currentDie)
    assertEquals(rolled.legalTokenIds, resumed.legalTokenIds)
    assertTrue(LudoEngine.applyMove(resumed, "red_0").accepted)
  }

  @Test
  fun isValidRestoredState_rejectsDuplicateOrMissingTokenSlots() {
    val g = twoPlayerGame()
    assertTrue(LudoEngine.isValidRestoredState(g))
    val badSlot = g.copy(tokens = g.tokens.map { if (it.id == "red_1") it.copy(slot = 0) else it })
    assertFalse(LudoEngine.isValidRestoredState(badSlot))
  }
}
