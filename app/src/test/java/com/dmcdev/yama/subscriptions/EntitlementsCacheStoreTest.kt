package com.dmcdev.yama.subscriptions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Instant

class EntitlementsCacheStoreTest {

    @Test
    fun snapshotsRoundTripAndRemainIsolatedPerUser() {
        val snapshots = mapOf(
            "user-1" to UserEntitlements(
                isPro = true,
                expiresAt = Instant.parse("2030-08-01T12:00:00Z"),
                productId = "pro",
            ),
            "user-2" to UserEntitlements.Free,
        )

        val decoded = DataStoreEntitlementsCacheStore.decodeSnapshots(
            DataStoreEntitlementsCacheStore.encodeSnapshots(snapshots),
        )

        assertEquals(snapshots, decoded)
    }

    @Test
    fun malformedSnapshotsAreIgnored() {
        assertEquals(
            emptyMap<String, UserEntitlements>(),
            DataStoreEntitlementsCacheStore.decodeSnapshots("not-json")
        )
    }

    @Test
    fun cachedProRequiresFutureExpiry() {
        val entitlements = UserEntitlements(isPro = true, expiresAt = null, productId = "pro")

        assertFalse(entitlements.hasActivePro(at = Instant.parse("2026-08-01T00:00:00Z")))
    }
}
