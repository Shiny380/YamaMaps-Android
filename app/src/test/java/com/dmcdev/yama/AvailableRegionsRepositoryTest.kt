package com.dmcdev.yama

import com.dmcdev.yama.offline.AvailableRegionsRepository
import com.dmcdev.yama.utils.AvailableRegionsCacheSnapshot
import com.dmcdev.yama.utils.AvailableRegionsCacheStore
import com.dmcdev.yama.utils.AvailableRegionsStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvailableRegionsRepositoryTest {

    @Test
    fun loadCachedRegions_returnsParsedProviders_whenSnapshotExists() = runBlocking {
        val snapshot = AvailableRegionsCacheSnapshot(
            rawJson = providersJson(providerName = "Cached Provider"),
            contentHash = AvailableRegionsStore.hashPayload(
                providersJson(providerName = "Cached Provider")
            ),
            updatedAtEpochMs = 123L,
        )
        val repository = AvailableRegionsRepository(
            store = FakeAvailableRegionsStore(snapshot),
            fetchAvailableRegionsJson = { error("unused") },
        )

        val cachedProviders = repository.loadCachedRegions()

        assertNotNull(cachedProviders)
        assertEquals(1, cachedProviders?.size)
        assertEquals("Cached Provider", cachedProviders?.singleOrNull()?.name)
        assertEquals("Root", cachedProviders?.singleOrNull()?.navRegions?.singleOrNull()?.name)
    }

    @Test
    fun loadCachedRegions_parsesProAccessFlag() = runBlocking {
        val rawJson = providersJson(access = "pro")
        val snapshot = AvailableRegionsCacheSnapshot(
            rawJson = rawJson,
            contentHash = AvailableRegionsStore.hashPayload(rawJson),
            updatedAtEpochMs = 123L,
        )
        val repository = AvailableRegionsRepository(
            store = FakeAvailableRegionsStore(snapshot),
            fetchAvailableRegionsJson = { error("unused") },
        )

        val cachedProviders = repository.loadCachedRegions()
        val cachedRegion = cachedProviders?.singleOrNull()?.navRegions?.singleOrNull()

        assertNotNull(cachedRegion)
        assertEquals(com.dmcdev.yama.subscriptions.EntitlementAccessLevel.PRO, cachedRegion?.access)
    }

    @Test
    fun loadCachedRegions_parsesExplicitUnavailableFlag() = runBlocking {
        val rawJson =
            providersJson(regionName = "Coming Soon", available = false, includeBounds = false)
        val snapshot = AvailableRegionsCacheSnapshot(
            rawJson = rawJson,
            contentHash = AvailableRegionsStore.hashPayload(rawJson),
            updatedAtEpochMs = 123L,
        )
        val repository = AvailableRegionsRepository(
            store = FakeAvailableRegionsStore(snapshot),
            fetchAvailableRegionsJson = { error("unused") },
        )

        val cachedProviders = repository.loadCachedRegions()
        val cachedRegion = cachedProviders?.singleOrNull()?.navRegions?.singleOrNull()

        assertNotNull(cachedProviders)
        assertEquals("Coming Soon", cachedRegion?.name)
        assertEquals(false, cachedRegion?.available)
        assertEquals(null, cachedRegion?.bounds)
    }

    @Test
    fun refreshRegions_persistsSnapshot_whenPayloadChanged() = runBlocking {
        val store = FakeAvailableRegionsStore()
        val payload = providersJson(providerName = "Fresh Provider")
        val repository = AvailableRegionsRepository(
            store = store,
            fetchAvailableRegionsJson = { payload },
        )

        val refreshedRegion = repository.refreshRegions()

        assertEquals("Fresh Provider", refreshedRegion.providers.single().name)
        assertTrue(refreshedRegion.changed)
        assertEquals(1, store.saveCount)
        assertEquals(payload, store.snapshot?.rawJson)
    }

    @Test
    fun refreshRegions_skipsWrite_whenPayloadUnchanged() = runBlocking {
        val payload = providersJson(providerName = "Stable Provider")
        val snapshot = AvailableRegionsCacheSnapshot(
            rawJson = payload,
            contentHash = AvailableRegionsStore.hashPayload(payload),
            updatedAtEpochMs = 456L,
        )
        val store = FakeAvailableRegionsStore(snapshot)
        val repository = AvailableRegionsRepository(
            store = store,
            fetchAvailableRegionsJson = { payload },
        )

        val refreshedRegion = repository.refreshRegions()

        assertEquals("Stable Provider", refreshedRegion.providers.single().name)
        assertTrue(!refreshedRegion.changed)
        assertEquals(0, store.saveCount)
        assertEquals(456L, store.snapshot?.updatedAtEpochMs)
    }

    @Test
    fun refreshRegions_throwsAndDoesNotPersist_whenPayloadIsInvalid() = runBlocking {
        val store = FakeAvailableRegionsStore()
        val repository = AvailableRegionsRepository(
            store = store,
            fetchAvailableRegionsJson = { """{"invalid":true}""" },
        )

        val result = runCatching { repository.refreshRegions() }

        assertTrue(result.isFailure)
        assertNull(store.snapshot)
        assertEquals(0, store.saveCount)
    }

    private fun providersJson(
        providerName: String = "Yama Maps",
        regionName: String = "Root",
        available: Boolean? = null,
        includeBounds: Boolean = true,
        access: String? = null,
    ): String {
        val availableLine = available?.let {
            """                "available": $it,
"""
        }.orEmpty()
        val accessLine = access?.let {
            """                "access": "$it",
"""
        }.orEmpty()
        val boundsBlock = if (includeBounds) {
            """
                  "bounds": {
                    "north": 1.0,
                    "east": 2.0,
                    "south": 0.0,
                    "west": -1.0
                  },
"""
        } else {
            ""
        }
        return """
        {
          "yama_maps": {
            "name": "$providerName",
            "nav_regions": [
              {
                "tile_id": "region-1",
                "name": "$regionName",
$availableLine$accessLine$boundsBlock                "subRegions": []
              }
            ]
          }
        }
    """.trimIndent()
    }

    private class FakeAvailableRegionsStore(
        initialSnapshot: AvailableRegionsCacheSnapshot? = null,
    ) : AvailableRegionsCacheStore {
        var snapshot: AvailableRegionsCacheSnapshot? = initialSnapshot
        var saveCount: Int = 0

        override suspend fun loadSnapshot(): AvailableRegionsCacheSnapshot? = snapshot

        override suspend fun saveSnapshot(snapshot: AvailableRegionsCacheSnapshot) {
            this.snapshot = snapshot
            saveCount += 1
        }
    }
}
