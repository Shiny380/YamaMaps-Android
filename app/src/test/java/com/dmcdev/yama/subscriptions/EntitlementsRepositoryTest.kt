package com.dmcdev.yama.subscriptions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class EntitlementsRepositoryTest {

    @Test
    fun parseUserEntitlementsPayload_readsObjectPayload() {
        val entitlements = parseUserEntitlementsPayload(
            """
            {
              "is_pro": true,
              "expires_at": "2026-08-01T00:00:00Z",
              "product_id": "  pro  "
            }
            """.trimIndent()
        )

        assertEquals(true, entitlements.isPro)
        assertEquals(Instant.parse("2026-08-01T00:00:00Z"), entitlements.expiresAt)
        assertEquals("pro", entitlements.productId)
    }

    @Test
    fun parseUserEntitlementsPayload_readsFirstArrayRow() {
        val entitlements = parseUserEntitlementsPayload(
            """
            [
              {
                "is_pro": false,
                "expires_at": null,
                "product_id": ""
              }
            ]
            """.trimIndent()
        )

        assertEquals(UserEntitlements.Free, entitlements)
    }

    @Test
    fun parseUserEntitlementsPayload_defaultsToFreeForEmptyPayload() {
        val entitlements = parseUserEntitlementsPayload("null")

        assertEquals(false, entitlements.isPro)
        assertNull(entitlements.expiresAt)
        assertNull(entitlements.productId)
    }
}
