package com.dmcdev.yama.utils

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dmcdev.yama.offline.MapRegionProvider
import com.dmcdev.yama.offline.parseMapRegionProviders
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest

private const val AVAILABLE_REGIONS_DATASTORE_NAME = "available_regions_cache"
private const val LOG_TAG = "AvailableRegionsStore"

private val Context.availableRegionsDataStore by preferencesDataStore(
    name = AVAILABLE_REGIONS_DATASTORE_NAME
)

data class AvailableRegionsCacheSnapshot(
    val rawJson: String,
    val contentHash: String,
    val updatedAtEpochMs: Long,
)

interface AvailableRegionsCacheStore {
    suspend fun loadSnapshot(): AvailableRegionsCacheSnapshot?

    suspend fun saveSnapshot(snapshot: AvailableRegionsCacheSnapshot)
}

class AvailableRegionsStore(
    private val context: Context,
) : AvailableRegionsCacheStore {
    override suspend fun loadSnapshot(): AvailableRegionsCacheSnapshot? {
        val preferences = context.availableRegionsDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    Log.w(LOG_TAG, "Failed to read cached available regions.", exception)
                    emit(androidx.datastore.preferences.core.emptyPreferences())
                } else {
                    throw exception
                }
            }
            .first()
        val rawJson = preferences[availableRegionsJsonKey] ?: return null
        val contentHash = preferences[availableRegionsHashKey] ?: hashPayload(rawJson)
        val updatedAtEpochMs = preferences[availableRegionsUpdatedAtKey] ?: 0L
        return AvailableRegionsCacheSnapshot(
            rawJson = rawJson,
            contentHash = contentHash,
            updatedAtEpochMs = updatedAtEpochMs,
        )
    }

    override suspend fun saveSnapshot(snapshot: AvailableRegionsCacheSnapshot) {
        context.availableRegionsDataStore.edit { preferences ->
            preferences[availableRegionsJsonKey] = snapshot.rawJson
            preferences[availableRegionsHashKey] = snapshot.contentHash
            preferences[availableRegionsUpdatedAtKey] = snapshot.updatedAtEpochMs
        }
    }

    companion object {
        private val availableRegionsJsonKey = stringPreferencesKey("available_regions_json")
        private val availableRegionsHashKey = stringPreferencesKey("available_regions_hash")
        private val availableRegionsUpdatedAtKey =
            longPreferencesKey("available_regions_updated_at_ms")

        internal fun parseProviders(rawJson: String): List<MapRegionProvider>? {
            return runCatching {
                parseMapRegionProviders(JSONObject(rawJson)).takeIf { it.isNotEmpty() }
            }.getOrElse {
                runCatching {
                    Log.w(LOG_TAG, "Failed to decode cached available regions; ignoring data.", it)
                }
                null
            }
        }

        internal fun hashPayload(rawJson: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(rawJson.toByteArray())
            return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
        }
    }
}
