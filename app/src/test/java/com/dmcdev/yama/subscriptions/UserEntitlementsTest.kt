package com.dmcdev.yama.subscriptions

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class UserEntitlementsTest {
    @Test
    fun hasActivePro_requiresExpiryStrictlyAfterCurrentTime() {
        val now = Instant.parse("2026-08-01T00:00:00Z")

        assertFalse(
            UserEntitlements(isPro = true, expiresAt = now, productId = "pro").hasActivePro(
                now
            )
        )
        assertTrue(
            UserEntitlements(
                isPro = true,
                expiresAt = now.plusMillis(1),
                productId = "pro",
            ).hasActivePro(now)
        )
    }
}
