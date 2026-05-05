package com.dmcdev.yama
import com.dmcdev.yama.offline.*
import com.dmcdev.yama.settings.*
import com.dmcdev.yama.feedback.*
import com.dmcdev.yama.files.*


import android.util.Log
import com.dmcdev.yama.utils.BaseMapStylesCacheSnapshot
import com.dmcdev.yama.utils.BaseMapStylesCacheStore
import com.dmcdev.yama.utils.BaseMapStylesStore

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
