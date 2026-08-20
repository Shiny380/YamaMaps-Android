package com.dmcdev.yama.subscriptions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

class GoogleSubscriptionSyncRepositoryTest {
    private val now = Instant.parse("2026-07-01T00:00:00Z")

    @Test
    fun parseGoogleSubscriptionSyncResponse_acceptsFutureGooglePro() {
        val response = parseGoogleSubscriptionSyncResponse(
            """{"provider":"google","product_id":"pro","is_pro":true,"expires_at":"2026-08-01T00:00:00Z"}""",
            now,
        )

        assertEquals(true, response.entitlements.isPro)
        assertEquals("pro", response.entitlements.productId)
    }

    @Test
    fun parseGoogleSubscriptionSyncResponse_rejectsWrongProviderAndExpiredPro() {
        assertInvalid("""{"provider":"apple","product_id":"pro","is_pro":true,"expires_at":"2026-08-01T00:00:00Z"}""")
        assertInvalid("""{"provider":"google","product_id":"other","is_pro":true,"expires_at":"2026-08-01T00:00:00Z"}""")
        assertInvalid("""{"provider":"google","product_id":"pro","is_pro":true,"expires_at":"2026-06-01T00:00:00Z"}""")
        assertInvalid("""{"provider":"google","product_id":"pro","is_pro":"true","expires_at":"2026-08-01T00:00:00Z"}""")
    }

    @Test
    fun parseGoogleSubscriptionSyncResponse_mapsInactiveResponseToFree() {
        val response = parseGoogleSubscriptionSyncResponse(
            """{"provider":"google","product_id":"pro","is_pro":false,"expires_at":null}""",
            now,
        )

        assertFalse(response.entitlements.isPro)
    }

    private fun assertInvalid(payload: String) {
        try {
            parseGoogleSubscriptionSyncResponse(payload, now)
            fail("Expected invalid response")
        } catch (_: GoogleSubscriptionSyncException.InvalidResponse) {
        }
    }
}
