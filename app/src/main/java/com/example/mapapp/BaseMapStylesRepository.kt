package com.example.mapapp

import android.util.Log
import com.example.mapapp.utils.BaseMapStylesCacheSnapshot
import com.example.mapapp.utils.BaseMapStylesCacheStore
import com.example.mapapp.utils.BaseMapStylesStore

private const val LOG_TAG = "BaseMapStylesRepo"

class BaseMapStylesRepository(
    private val store: BaseMapStylesCacheStore,
    private val fetchBaseMapStylesJson: suspend () -> String,
) {
    suspend fun loadCachedStyles(): List<MapStyle> {
        return store.loadSnapshot()?.let { snapshot ->
            BaseMapStylesStore.parseStyles(snapshot.rawJson)
        }.orEmpty()
    }

    suspend fun refreshStyles(): List<MapStyle> {
        val rawJson = fetchBaseMapStylesJson()
        val parsedStyles = BaseMapStylesStore.parseStyles(rawJson)
            ?: throw IllegalStateException("Failed to parse base map styles response")
        val nextHash = BaseMapStylesStore.hashPayload(rawJson)
        val currentSnapshot = store.loadSnapshot()
        if (currentSnapshot?.contentHash != nextHash) {
            store.saveSnapshot(
                BaseMapStylesCacheSnapshot(
                    rawJson = rawJson,
                    contentHash = nextHash,
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
            )
        } else {
            Log.d(LOG_TAG, "Base map styles unchanged; skipping cache write")
        }
        return parsedStyles
    }
}
