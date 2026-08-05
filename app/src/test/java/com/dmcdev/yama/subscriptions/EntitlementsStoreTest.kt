package com.dmcdev.yama.subscriptions

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class EntitlementsStoreTest {

    @Test
    fun refreshLoadsCurrentEntitlementsAndTimestamp() = runBlocking {
        val expected = UserEntitlements(
            isPro = true,
            expiresAt = Instant.parse("2026-08-01T00:00:00Z"),
            productId = "pro",
        )
        val store = EntitlementsStore(
            fetchCurrentUserEntitlements = { expected },
            refreshIntervalMs = 300_000L,
            now = { 999L },
        )

        val didChange = store.refresh()

        assertTrue(didChange)
        assertEquals(expected, store.current)
        assertEquals(999L, store.lastFetchedAt)
        assertNull(store.lastErrorMessage)
    }

    @Test
    fun refreshIfNeededSkipsFreshSnapshotAndRefreshesAfterInterval() = runBlocking {
        var currentTime = 100L
        var fetchCount = 0
        val store = EntitlementsStore(
            fetchCurrentUserEntitlements = {
                fetchCount += 1
                UserEntitlements.Free
            },
            refreshIntervalMs = 300L,
            now = { currentTime },
        )

        store.refreshIfNeeded()
        store.refreshIfNeeded()
        assertEquals(1, fetchCount)

        currentTime = 500L
        store.refreshIfNeeded()
        assertEquals(2, fetchCount)
    }

    @Test
    fun clearResetsStateToFree() = runBlocking {
        val store = EntitlementsStore(
            fetchCurrentUserEntitlements = {
                UserEntitlements(
                    isPro = true,
                    expiresAt = null,
                    productId = "pro",
                )
            }
        )

        store.refresh()
        store.clear()

        assertEquals(UserEntitlements.Free, store.current)
        assertNull(store.lastFetchedAt)
        assertNull(store.lastErrorMessage)
        assertEquals(false, store.isLoading)
    }
}
