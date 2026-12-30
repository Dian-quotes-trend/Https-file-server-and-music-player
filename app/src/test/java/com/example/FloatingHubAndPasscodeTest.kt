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
}
