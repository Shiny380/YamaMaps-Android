package com.dmcdev.yama.subscriptions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GoogleSubscriptionQueueStoreTest {
    @Test
    fun queueState_roundTripsUserScopedPendingAndSyncedHashes() {
        val pending = PendingGoogleSubscription(
            token = "purchase-token",
            tokenHash = googlePurchaseTokenHash("purchase-token"),
            userId = "user-a",
            createdAt = Instant.parse("2026-01-01T00:00:00Z"),
            attemptCount = 2,
            nextRetryAt = Instant.parse("2026-01-01T00:02:00Z"),
            lastFailure = GoogleSubscriptionFailureCategory.NETWORK,
        )

        val decoded = EncryptedGoogleSubscriptionQueueStore.decode(
            EncryptedGoogleSubscriptionQueueStore.encode(
                QueueState(
                    pending = mapOf("user-a" to listOf(pending)),
                    synced = mapOf("user-b" to setOf("a".repeat(64))),
                )
            )
        )

        assertEquals(listOf(pending), decoded.pending["user-a"])
        assertEquals(setOf("a".repeat(64)), decoded.synced["user-b"])
        assertFalse(decoded.pending.containsKey("user-b"))
    }

    @Test
    fun queueState_dropsTokenWhenHashDoesNotMatch() {
        val decoded = EncryptedGoogleSubscriptionQueueStore.decode(
            """{"pending":{"user-a":[{"token":"token","token_hash":"${"0".repeat(64)}","created_at":"2026-01-01T00:00:00Z","attempt_count":0,"next_retry_at":"2026-01-01T00:00:00Z"}]}}}"""
        )

        assertTrue(decoded.pending.isEmpty())
    }

    @Test
    fun nextRetryAt_usesCappedDelaysAndTerminalNeverRetries() {
        val now = Instant.parse("2026-01-01T00:00:00Z")

        assertEquals(
            now.plusSeconds(30),
            nextRetryAt(GoogleSubscriptionFailureCategory.NETWORK, 1, now)
        )
        assertEquals(
            now.plusSeconds(21_600),
            nextRetryAt(GoogleSubscriptionFailureCategory.SERVER, 99, now)
        )
        assertEquals(Instant.MAX, nextRetryAt(GoogleSubscriptionFailureCategory.FORBIDDEN, 1, now))
    }
}
