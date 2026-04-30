package com.example.mapapp

import android.util.Log
import com.example.mapapp.utils.AvailableRegionsCacheSnapshot
import com.example.mapapp.utils.AvailableRegionsCacheStore
import com.example.mapapp.utils.AvailableRegionsStore

private const val LOG_TAG = "AvailableRegionsRepo"

class AvailableRegionsRepository(
    private val store: AvailableRegionsCacheStore,
    private val fetchAvailableRegionsJson: suspend () -> String,
) {
    suspend fun loadCachedRegions(): NavRegion? {
        return store.loadSnapshot()?.let { snapshot ->
            AvailableRegionsStore.parseRegion(snapshot.rawJson)
        }
    }

    suspend fun refreshRegions(): NavRegion? {
        val rawJson = fetchAvailableRegionsJson()
        val parsedRegion = AvailableRegionsStore.parseRegion(rawJson)
            ?: throw IllegalStateException("Failed to parse available regions response")
        val nextHash = AvailableRegionsStore.hashPayload(rawJson)
        val currentSnapshot = store.loadSnapshot()
        if (currentSnapshot?.contentHash != nextHash) {
            store.saveSnapshot(
                AvailableRegionsCacheSnapshot(
                    rawJson = rawJson,
                    contentHash = nextHash,
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
            )
        } else {
            runCatching { Log.d(LOG_TAG, "Available regions unchanged; skipping cache write") }
        }
        return parsedRegion
    }
}
