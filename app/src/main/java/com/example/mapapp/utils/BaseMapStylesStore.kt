package com.example.mapapp.utils

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.mapapp.MapStyle
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import java.io.IOException
import java.security.MessageDigest

private const val BASE_MAP_STYLES_DATASTORE_NAME = "base_map_styles_cache"
private const val LOG_TAG = "BaseMapStylesStore"

private val Context.baseMapStylesDataStore by preferencesDataStore(
    name = BASE_MAP_STYLES_DATASTORE_NAME
)

data class BaseMapStylesCacheSnapshot(
    val rawJson: String,
    val contentHash: String,
    val updatedAtEpochMs: Long,
)

interface BaseMapStylesCacheStore {
    suspend fun loadSnapshot(): BaseMapStylesCacheSnapshot?

    suspend fun saveSnapshot(snapshot: BaseMapStylesCacheSnapshot)
}

class BaseMapStylesStore(
    private val context: Context,
) : BaseMapStylesCacheStore {
    override suspend fun loadSnapshot(): BaseMapStylesCacheSnapshot? {
        val preferences = context.baseMapStylesDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    Log.w(LOG_TAG, "Failed to read cached base map styles.", exception)
                    emit(androidx.datastore.preferences.core.emptyPreferences())
                } else {
                    throw exception
                }
            }
            .first()
        val rawJson = preferences[baseMapStylesJsonKey] ?: return null
        val contentHash = preferences[baseMapStylesHashKey] ?: hashPayload(rawJson)
        val updatedAtEpochMs = preferences[baseMapStylesUpdatedAtKey] ?: 0L
        return BaseMapStylesCacheSnapshot(
            rawJson = rawJson,
            contentHash = contentHash,
            updatedAtEpochMs = updatedAtEpochMs,
        )
    }

    override suspend fun saveSnapshot(snapshot: BaseMapStylesCacheSnapshot) {
        context.baseMapStylesDataStore.edit { preferences ->
            preferences[baseMapStylesJsonKey] = snapshot.rawJson
            preferences[baseMapStylesHashKey] = snapshot.contentHash
            preferences[baseMapStylesUpdatedAtKey] = snapshot.updatedAtEpochMs
        }
    }

    companion object {
        private val baseMapStylesJsonKey = stringPreferencesKey("base_map_styles_json")
        private val baseMapStylesHashKey = stringPreferencesKey("base_map_styles_hash")
        private val baseMapStylesUpdatedAtKey =
            longPreferencesKey("base_map_styles_updated_at_ms")

        internal fun parseStyles(rawJson: String): List<MapStyle>? {
            return runCatching {
                val jsonArray = JSONArray(rawJson)
                List(jsonArray.length()) { index ->
                    val jsonObject = jsonArray.getJSONObject(index)
                    MapStyle(
                        id = jsonObject.getString("id"),
                        label = jsonObject.getString("name"),
                    )
                }
            }.getOrElse {
                Log.w(LOG_TAG, "Failed to decode cached base map styles; ignoring data.", it)
                null
            }
        }

        internal fun hashPayload(rawJson: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(rawJson.toByteArray())
            return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
        }
    }
}
