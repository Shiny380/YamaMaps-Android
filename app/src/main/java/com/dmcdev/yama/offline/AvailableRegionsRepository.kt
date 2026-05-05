package com.dmcdev.yama.offline
import com.dmcdev.yama.*
import com.dmcdev.yama.R
import com.dmcdev.yama.BuildConfig


import android.util.Log
import com.dmcdev.yama.utils.AvailableRegionsCacheSnapshot
import com.dmcdev.yama.utils.AvailableRegionsCacheStore
import com.dmcdev.yama.utils.AvailableRegionsStore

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
