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
    fun loadCachedRegions_returnsParsedRegion_whenSnapshotExists() = runBlocking {
        val snapshot = AvailableRegionsCacheSnapshot(
            rawJson = regionJson(name = "Cached Root"),
            contentHash = AvailableRegionsStore.hashPayload(regionJson(name = "Cached Root")),
            updatedAtEpochMs = 123L,
        )
        val repository = AvailableRegionsRepository(
            store = FakeAvailableRegionsStore(snapshot),
            fetchAvailableRegionsJson = { error("unused") },
        )

        val cachedRegion = repository.loadCachedRegions()

        assertNotNull(cachedRegion)
        assertEquals("Cached Root", cachedRegion?.name)
    }

    @Test
    fun refreshRegions_persistsSnapshot_whenPayloadChanged() = runBlocking {
        val store = FakeAvailableRegionsStore()
        val payload = regionJson(name = "Fresh Root")
        val repository = AvailableRegionsRepository(
            store = store,
            fetchAvailableRegionsJson = { payload },
        )

        val refreshedRegion = repository.refreshRegions()

        assertEquals("Fresh Root", refreshedRegion.region.name)
        assertTrue(refreshedRegion.changed)
        assertEquals(1, store.saveCount)
        assertEquals(payload, store.snapshot?.rawJson)
    }

    @Test
    fun refreshRegions_skipsWrite_whenPayloadUnchanged() = runBlocking {
        val payload = regionJson(name = "Stable Root")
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

        assertEquals("Stable Root", refreshedRegion.region.name)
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

    private fun regionJson(name: String) = """
        {
          "tile_id": "region-1",
          "name": "$name",
          "bounds": {
            "north": 1.0,
            "east": 2.0,
            "south": 0.0,
            "west": -1.0
          },
          "subRegions": []
        }
    """.trimIndent()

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
