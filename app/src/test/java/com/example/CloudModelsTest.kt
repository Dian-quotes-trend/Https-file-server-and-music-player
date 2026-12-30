package com.example

import com.example.lanfilebox.cloud.PublicMetricPayloadBuilder
import com.example.lanfilebox.cloud.UserEntitlementDoc
import org.junit.Assert.assertEquals
import org.junit.Test

class CloudModelsTest {

  @Test
  fun sanitizeIdReplacesInvalidCharsAndEnforcesBounds() {
    assertEquals("abc-123_XYZ", PublicMetricPayloadBuilder.sanitizeId("abc-123_XYZ", "fallback"))
    assertEquals("device-1-2", PublicMetricPayloadBuilder.sanitizeId("device 1/2", "fallback"))
    assertEquals("fallback", PublicMetricPayloadBuilder.sanitizeId("   ", "fallback"))
    val longRaw = "a".repeat(200)
    assertEquals(128, PublicMetricPayloadBuilder.sanitizeId(longRaw, "fallback").length)
  }

  @Test
  fun entitlementTierNormalizationHandlesUnknownValuesSafely() {
    assertEquals("free", UserEntitlementDoc(tier = "free").normalizedTier())
    assertEquals("pro", UserEntitlementDoc(tier = "PRO").normalizedTier())
    assertEquals("supporter", UserEntitlementDoc(tier = "Supporter").normalizedTier())
    assertEquals("free", UserEntitlementDoc(tier = "unexpected_future_tier").normalizedTier())
  }
}
