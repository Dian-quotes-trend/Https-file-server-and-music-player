package com.example

import com.example.lanfilebox.hub.DialerPasscodeUtils
import com.example.lanfilebox.hub.FloatingHubGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingHubAndPasscodeTest {

  @Test
  fun computeSnap_snapsToLeftEdgeWhenCenterIsLeftOfMidline() {
    val result =
      FloatingHubGeometry.computeSnap(
        currentX = 120,
        currentY = 600,
        bubbleSizePx = 150,
        screenWidthPx = 1080,
        screenHeightPx = 2400,
        edgeMarginPx = 24,
        minY = 120,
        maxY = 2000,
      )
    assertEquals(FloatingHubGeometry.EDGE_LEFT, result.edge)
    assertEquals(24, result.targetX)
    assertEquals(600, result.clampedY)
    assertEquals(600f / 2400f, result.yFraction, 0.0001f)
  }

  @Test
  fun computeSnap_snapsToRightEdgeAndClampsVerticalBounds() {
    val resultTop =
      FloatingHubGeometry.computeSnap(
        currentX = 600,
        currentY = -50,
        bubbleSizePx = 150,
        screenWidthPx = 1080,
        screenHeightPx = 2400,
        edgeMarginPx = 24,
        minY = 120,
        maxY = 2000,
      )
    assertEquals(FloatingHubGeometry.EDGE_RIGHT, resultTop.edge)
    assertEquals(1080 - 150 - 24, resultTop.targetX)
    assertEquals(120, resultTop.clampedY)
    assertEquals(FloatingHubGeometry.MIN_Y_FRACTION, resultTop.yFraction, 0.0001f)

    val resultBottom =
      FloatingHubGeometry.computeSnap(
        currentX = 700,
        currentY = 2800,
        bubbleSizePx = 150,
        screenWidthPx = 1080,
        screenHeightPx = 2400,
        edgeMarginPx = 24,
        minY = 120,
        maxY = 2200,
      )
    assertEquals(FloatingHubGeometry.EDGE_RIGHT, resultBottom.edge)
    assertEquals(2200, resultBottom.clampedY)
    assertEquals(FloatingHubGeometry.MAX_Y_FRACTION, resultBottom.yFraction, 0.0001f)
  }

  @Test
  fun resolveRestoredY_andNormalizeEdge_clampSafeDefaults() {
    assertEquals(FloatingHubGeometry.EDGE_LEFT, FloatingHubGeometry.normalizeEdge("left"))
    assertEquals(FloatingHubGeometry.EDGE_RIGHT, FloatingHubGeometry.normalizeEdge("unknown"))
    assertEquals(FloatingHubGeometry.EDGE_RIGHT, FloatingHubGeometry.normalizeEdge(null))

    val restoredLow =
      FloatingHubGeometry.resolveRestoredY(
        yFraction = 0.0f,
        screenHeightPx = 2000,
        minY = 100,
        maxY = 1800,
      )
    assertEquals(200, restoredLow)

    val restoredHigh =
      FloatingHubGeometry.resolveRestoredY(
        yFraction = 1.5f,
        screenHeightPx = 2000,
        minY = 100,
        maxY = 1800,
      )
    assertEquals(1760, restoredHigh)
  }

  @Test
  fun isTapGesture_respectsTouchSlopRadius() {
    assertTrue(FloatingHubGeometry.isTapGesture(3f, 4f, 5f))
    assertTrue(FloatingHubGeometry.isTapGesture(0f, 0f, 12f))
    assertFalse(FloatingHubGeometry.isTapGesture(10f, 10f, 12f))
  }

  @Test
  fun dialerPasscodeUtils_validatesAndNormalizesPasscodes() {
    assertTrue(DialerPasscodeUtils.isValidPasscode("1234"))
    assertTrue(DialerPasscodeUtils.isValidPasscode("12 34-5678"))
    assertTrue(DialerPasscodeUtils.isValidPasscode("123456789012"))

    assertFalse(DialerPasscodeUtils.isValidPasscode(""))
    assertFalse(DialerPasscodeUtils.isValidPasscode("123"))
    assertFalse(DialerPasscodeUtils.isValidPasscode("1234567890123"))
    assertFalse(DialerPasscodeUtils.isValidPasscode("12ab"))
    assertFalse(DialerPasscodeUtils.isValidPasscode("*#*#5263#*#*"))

    assertEquals("123456", DialerPasscodeUtils.normalizeDigits(" 12-34 56 "))
    assertEquals("", DialerPasscodeUtils.normalizeDigits(null))
  }

  @Test
  fun dialerPasscodeUtils_extractPlainDigitsFromHandle_rejectsMmiAndPreservesNumbers() {
    assertEquals("526388", DialerPasscodeUtils.extractPlainDigitsFromHandle("526-388"))
    assertEquals("1234567", DialerPasscodeUtils.extractPlainDigitsFromHandle(" 123 4567 "))
    assertEquals("", DialerPasscodeUtils.extractPlainDigitsFromHandle("*#*#5263#*#*"))
    assertEquals("", DialerPasscodeUtils.extractPlainDigitsFromHandle("*123#"))
    assertEquals("", DialerPasscodeUtils.extractPlainDigitsFromHandle(null))
  }

  @Test
  fun dialerPasscodeUtils_blocksEmergencyNumbersAndValidatesTriggerNumbers() {
    assertTrue(DialerPasscodeUtils.isEmergencyNumber("911"))
    assertTrue(DialerPasscodeUtils.isEmergencyNumber("112"))
    assertTrue(DialerPasscodeUtils.isEmergencyNumber("999"))
    assertFalse(DialerPasscodeUtils.isEmergencyNumber("526388"))

    assertFalse(DialerPasscodeUtils.isValidTriggerNumber("911"))
    assertFalse(DialerPasscodeUtils.isValidTriggerNumber("112"))
    assertFalse(DialerPasscodeUtils.isValidTriggerNumber("12"))
    assertFalse(DialerPasscodeUtils.isValidTriggerNumber("1234567890123456"))
    assertFalse(DialerPasscodeUtils.isValidTriggerNumber("12+3456"))
    assertFalse(DialerPasscodeUtils.isValidPasscode("911"))

    assertTrue(DialerPasscodeUtils.isValidTriggerNumber("0700 123 456"))
    assertTrue(DialerPasscodeUtils.isValidTriggerNumber("+256700123456"))
    assertTrue(DialerPasscodeUtils.isValidTriggerNumber("555-1234"))
    assertTrue(DialerPasscodeUtils.isValidTriggerNumber("(555) 123-4567"))
  }

  @Test
  fun dialerPasscodeUtils_matchesTriggerNumber_supportsLocalAndCountryCodeNormalization() {
    assertTrue(DialerPasscodeUtils.matchesTriggerNumber("0700123456", "0700123456"))
    assertTrue(DialerPasscodeUtils.matchesTriggerNumber("256700123456", "0700123456"))
    assertTrue(DialerPasscodeUtils.matchesTriggerNumber("0700123456", "+256 700 123 456"))
    assertTrue(DialerPasscodeUtils.matchesTriggerNumber("700123456", "0700123456"))

    assertFalse(DialerPasscodeUtils.matchesTriggerNumber("911", "911"))
    assertFalse(DialerPasscodeUtils.matchesTriggerNumber("0700123457", "0700123456"))
    assertFalse(DialerPasscodeUtils.matchesTriggerNumber("", "0700123456"))
    assertFalse(DialerPasscodeUtils.matchesTriggerNumber("0700123456", ""))
  }

  @Test
  fun evaluateSpring_startsAtZeroEndsAtOne_andProducesControlledOvershoot() {
    assertEquals(0f, FloatingHubGeometry.evaluateSpring(-0.1f), 0.0001f)
    assertEquals(0f, FloatingHubGeometry.evaluateSpring(0f), 0.0001f)
    assertEquals(1f, FloatingHubGeometry.evaluateSpring(1f), 0.0001f)
    assertEquals(1f, FloatingHubGeometry.evaluateSpring(1.2f), 0.0001f)

    val expandPeak =
      (1..99).maxOf { step ->
        FloatingHubGeometry.evaluateSpring(
          progress = step / 100f,
          dampingRatio = FloatingHubGeometry.EXPAND_DAMPING_RATIO,
        )
      }
    assertTrue("Expand spring should gently overshoot (> 1.0), got $expandPeak", expandPeak > 1.02f)
    assertTrue("Expand spring overshoot should stay controlled (< 1.15), got $expandPeak", expandPeak < 1.15f)

    val collapsePeak =
      (1..99).maxOf { step ->
        FloatingHubGeometry.evaluateSpring(
          progress = step / 100f,
          dampingRatio = FloatingHubGeometry.COLLAPSE_DAMPING_RATIO,
        )
      }
    assertTrue("Collapse spring should settle cleanly without harsh bounce, got $collapsePeak", collapsePeak < 1.02f)
    assertTrue("Collapse spring should reach close to 1.0, got $collapsePeak", collapsePeak >= 0.99f)
  }

  @Test
  fun evaluateSpring_handlesCriticallyAndOverdampedRatios() {
    val criticalMid = FloatingHubGeometry.evaluateSpring(0.5f, dampingRatio = 1.0f)
    assertTrue(criticalMid > 0.9f && criticalMid <= 1.0f)

    val overdampedMid = FloatingHubGeometry.evaluateSpring(0.5f, dampingRatio = 1.4f)
    assertTrue(overdampedMid > 0.5f && overdampedMid <= 1.0f)
  }

  @Test
  fun computeEdgeTuckPx_andLerp_behaveProperly() {
    val leftTuck = FloatingHubGeometry.computeEdgeTuckPx(FloatingHubGeometry.EDGE_LEFT, 100, 0.18f)
    val rightTuck = FloatingHubGeometry.computeEdgeTuckPx(FloatingHubGeometry.EDGE_RIGHT, 100, 0.18f)
    val unknownTuck = FloatingHubGeometry.computeEdgeTuckPx(null, 100, 0.18f)
    assertEquals(-18f, leftTuck, 0.001f)
    assertEquals(18f, rightTuck, 0.001f)
    assertEquals(18f, unknownTuck, 0.001f)
    assertEquals(0f, FloatingHubGeometry.computeEdgeTuckPx(FloatingHubGeometry.EDGE_LEFT, 0, 0.18f), 0.001f)
    assertEquals(0f, FloatingHubGeometry.computeEdgeTuckPx(FloatingHubGeometry.EDGE_LEFT, 100, 0f), 0.001f)

    assertEquals(2f, FloatingHubGeometry.lerp(2f, 10f, 0f), 0.001f)
    assertEquals(6f, FloatingHubGeometry.lerp(2f, 10f, 0.5f), 0.001f)
    assertEquals(10f, FloatingHubGeometry.lerp(2f, 10f, 1f), 0.001f)
  }

  @Test
  fun evaluateTapPulseScale_dipsThenReboundsToBaseScale() {
    assertEquals(FloatingHubGeometry.EXPANDED_SCALE, FloatingHubGeometry.evaluateTapPulseScale(0f), 0.0001f)
    assertEquals(FloatingHubGeometry.EXPANDED_SCALE, FloatingHubGeometry.evaluateTapPulseScale(1f), 0.0001f)
    val dipped = FloatingHubGeometry.evaluateTapPulseScale(0.25f)
    assertEquals(FloatingHubGeometry.TAP_DIP_SCALE, dipped, 0.001f)
    val rebounded =
      (30..95).maxOf { step -> FloatingHubGeometry.evaluateTapPulseScale(step / 100f) }
    assertTrue("Tap pulse should spring back above base scale slightly, got $rebounded", rebounded > 1.0f)
  }
}
