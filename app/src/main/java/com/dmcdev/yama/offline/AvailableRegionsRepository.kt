package com.dmcdev.yama.offline


import android.util.Log
import com.dmcdev.yama.utils.AvailableRegionsCacheSnapshot
import com.dmcdev.yama.utils.AvailableRegionsCacheStore
import com.dmcdev.yama.utils.AvailableRegionsStore

private const val LOG_TAG = "AvailableRegionsRepo"

data class RefreshAvailableRegionsResult(
    val region: NavRegion,
    val changed: Boolean,
)

class AvailableRegionsRepository(
    private val store: AvailableRegionsCacheStore,
    private val fetchAvailableRegionsJson: suspend () -> String,
) {
    suspend fun loadCachedRegions(): NavRegion? {
        return store.loadSnapshot()?.let { snapshot ->
            AvailableRegionsStore.parseRegion(snapshot.rawJson)
        }
    }

    suspend fun refreshRegions(): RefreshAvailableRegionsResult {
        val rawJson = fetchAvailableRegionsJson()
        val parsedRegion = AvailableRegionsStore.parseRegion(rawJson)
            ?: throw IllegalStateException("Failed to parse available regions response")
        val nextHash = AvailableRegionsStore.hashPayload(rawJson)
        val currentSnapshot = store.loadSnapshot()
        val changed = currentSnapshot?.contentHash != nextHash
        if (changed) {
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
        return RefreshAvailableRegionsResult(
            region = parsedRegion,
            changed = changed,
        )
    }
}
