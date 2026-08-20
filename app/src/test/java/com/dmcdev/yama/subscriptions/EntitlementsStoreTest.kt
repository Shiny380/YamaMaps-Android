package com.dmcdev.yama.subscriptions

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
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
    fun refreshNormalizesMissingExpiryToFree() = runBlocking {
        val store = EntitlementsStore(
            fetchCurrentUserEntitlements = {
                UserEntitlements(isPro = true, expiresAt = null, productId = "pro")
            },
        )

        assertEquals(false, store.refresh())
        assertEquals(UserEntitlements.Free, store.current)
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
    fun forcedRefreshWaitsForInFlightRefresh() = runBlocking {
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        var fetchCount = 0
        val pro = UserEntitlements(
            isPro = true,
            expiresAt = Instant.parse("2999-01-01T00:00:00Z"),
            productId = "pro",
        )
        val store = EntitlementsStore(
            fetchCurrentUserEntitlements = {
                fetchCount += 1
                if (fetchCount == 1) {
                    firstStarted.complete(Unit)
                    releaseFirst.await()
                    UserEntitlements.Free
                } else {
                    pro
                }
            },
        )

        coroutineScope {
            val first = async { store.refresh() }
            firstStarted.await()
            val second = async { store.refresh() }
            releaseFirst.complete(Unit)
            first.await()
            assertTrue(second.await())
        }

        assertEquals(2, fetchCount)
        assertEquals(pro, store.current)
    }

    @Test
    fun clearDuringRefreshDiscardsStaleResult() = runBlocking {
        val fetchStarted = CompletableDeferred<Unit>()
        val releaseFetch = CompletableDeferred<Unit>()
        val store = EntitlementsStore(
            fetchCurrentUserEntitlements = {
                fetchStarted.complete(Unit)
                releaseFetch.await()
                UserEntitlements(isPro = true, expiresAt = null, productId = "pro")
            },
        )

        coroutineScope {
            val refresh = async { store.refresh() }
            fetchStarted.await()
            store.clear()
            releaseFetch.complete(Unit)
            refresh.await()
        }

        assertEquals(UserEntitlements.Free, store.current)
        assertNull(store.lastFetchedAt)
        assertEquals(false, store.isLoading)
    }

    @Test
    fun failedRefreshCanRetryImmediately() = runBlocking {
        var fetchCount = 0
        val store = EntitlementsStore(
            fetchCurrentUserEntitlements = {
                fetchCount += 1
                if (fetchCount == 1) throw IllegalStateException("offline")
                UserEntitlements(
                    isPro = true,
                    expiresAt = Instant.parse("2999-01-01T00:00:00Z"),
                    productId = "pro",
                )
            },
        )

        store.refreshIfNeeded()
        assertNull(store.lastFetchedAt)
        assertTrue(store.refreshIfNeeded())
        assertEquals(2, fetchCount)
    }

    @Test
    fun cachedProSurvivesOfflineRefreshAfterRestart() = runBlocking {
        val pro = UserEntitlements(
            isPro = true,
            expiresAt = Instant.ofEpochMilli(1_001L),
            productId = "pro",
        )
        val cache = InMemoryEntitlementsCacheStore().apply {
            save(pro, userId = "user-1")
        }
        val store = EntitlementsStore(
            fetchCurrentUserEntitlements = { throw IOException("offline") },
            cacheStore = cache,
            now = { 1_000L },
        )

        store.restoreCachedEntitlements("user-1")
        assertEquals(pro, store.current)
        store.refresh()

        assertEquals(pro, store.current)
        assertEquals("offline", store.lastErrorMessage)
    }

    @Test
    fun successfulRefreshPersistsEntitlementsForActiveUser() = runBlocking {
        val pro = UserEntitlements(
            isPro = true,
            expiresAt = Instant.ofEpochMilli(1_001L),
            productId = "pro",
        )
        val cache = InMemoryEntitlementsCacheStore()
        val store = EntitlementsStore(
            fetchCurrentUserEntitlements = { pro },
            cacheStore = cache,
            now = { 1_000L },
        )

        store.restoreCachedEntitlements("user-1")
        store.refresh()

        assertEquals(pro, cache.load("user-1", Instant.ofEpochMilli(1_000L)))
        assertEquals(UserEntitlements.Free, cache.load("user-2", Instant.ofEpochMilli(1_000L)))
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

private class InMemoryEntitlementsCacheStore : EntitlementsCacheStore {
    private val snapshots = mutableMapOf<String, UserEntitlements>()

    override suspend fun load(userId: String, now: Instant): UserEntitlements =
        snapshots[normalizedEntitlementUserIdOrNull(userId)]?.takeIf { it.hasActivePro(at = now) }
            ?: UserEntitlements.Free

    override suspend fun save(entitlements: UserEntitlements, userId: String) {
        normalizedEntitlementUserIdOrNull(userId)?.let { snapshots[it] = entitlements }
    }
}
