package com.dmcdev.yama.record.cloud

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ActivityEntitlementApiTest {
    private val now = Instant.parse("2026-07-01T00:00:00Z")

    @Test
    fun parseActivityEntitlementIsActive_requiresFutureExpiry() {
        assertTrue(
            parseActivityEntitlementIsActive(
                body = """{"is_pro":true,"expires_at":"2026-08-01T00:00:00Z"}""",
                now = now,
            ),
        )
        assertFalse(
            parseActivityEntitlementIsActive(
                body = """{"is_pro":true,"expires_at":"2026-06-01T00:00:00Z"}""",
                now = now,
            ),
        )
        assertFalse(
            parseActivityEntitlementIsActive(
                body = """{"is_pro":true,"expires_at":null}""",
                now = now,
            ),
        )
        assertFalse(
            parseActivityEntitlementIsActive(
                body = """{"is_pro":true,"expires_at":"invalid"}""",
                now = now,
            ),
        )
    }
}
