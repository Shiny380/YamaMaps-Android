package com.dmcdev.yama.utils

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.IOException

private const val MAP_SESSION_DATASTORE_NAME = "map_session"

private val Context.mapSessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = MAP_SESSION_DATASTORE_NAME
)

class MapSessionStore(
    private val context: Context,
) {
    suspend fun loadSelectedOnlineStyleIdsByRegion(): Map<String, String> {
        val preferences = context.mapSessionDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .first()
        return decodeSelectedOnlineStyleIdsByRegion(
            preferences[selectedOnlineStyleIdsByRegionKey]
        )
    }

    suspend fun saveSelectedOnlineStyleIdsByRegion(styleIdsByRegion: Map<String, String>) {
        context.mapSessionDataStore.edit { preferences ->
            if (styleIdsByRegion.isEmpty()) {
                preferences.remove(selectedOnlineStyleIdsByRegionKey)
            } else {
                preferences[selectedOnlineStyleIdsByRegionKey] =
                    encodeSelectedOnlineStyleIdsByRegion(styleIdsByRegion)
            }
        }
    }

    companion object {
        internal val selectedOnlineStyleIdsByRegionKey =
            stringPreferencesKey("selected_online_style_ids_by_region")

        internal fun encodeSelectedOnlineStyleIdsByRegion(styleIdsByRegion: Map<String, String>): String {
            val jsonObject = JSONObject()
            styleIdsByRegion.forEach { (regionId, styleId) ->
                if (regionId.isNotBlank() && styleId.isNotBlank()) {
                    jsonObject.put(regionId, styleId)
                }
            }
            return jsonObject.toString()
        }

        internal fun decodeSelectedOnlineStyleIdsByRegion(rawJson: String?): Map<String, String> {
            if (rawJson.isNullOrBlank()) return emptyMap()

            val jsonObject = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyMap()
            return buildMap {
                jsonObject.keys().forEach { regionId ->
                    val styleId = jsonObject.optString(regionId).trim()
                    if (regionId.isNotBlank() && styleId.isNotEmpty()) {
                        put(regionId, styleId)
                    }
                }
            }
        }
    }
}
