package com.dmcdev.yama.utils

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dmcdev.yama.offline.PinnedOnlineRegion
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import org.json.JSONArray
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

    suspend fun loadPinnedOnlineRegions(): List<PinnedOnlineRegion> {
        val preferences = context.mapSessionDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .first()
        return decodePinnedOnlineRegions(preferences[pinnedOnlineRegionsKey])
    }

    suspend fun savePinnedOnlineRegions(pins: List<PinnedOnlineRegion>) {
        context.mapSessionDataStore.edit { preferences ->
            if (pins.isEmpty()) {
                preferences.remove(pinnedOnlineRegionsKey)
            } else {
                preferences[pinnedOnlineRegionsKey] = encodePinnedOnlineRegions(pins)
            }
        }
    }

    companion object {
        internal val pinnedOnlineRegionsKey = stringPreferencesKey("pinned_online_regions")

        internal fun encodePinnedOnlineRegions(pins: List<PinnedOnlineRegion>): String =
            JSONArray().apply {
                pins.forEach { pin ->
                    put(JSONObject().apply {
                        put("providerId", pin.providerId)
                        put("regionId", pin.regionId)
                        put("pathNames", JSONArray(pin.pathNames))
                    })
                }
            }.toString()

        internal fun decodePinnedOnlineRegions(raw: String?): List<PinnedOnlineRegion> {
            if (raw.isNullOrBlank()) return emptyList()
            val json = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            return buildList {
                for (index in 0 until json.length()) {
                    val item = json.optJSONObject(index) ?: continue
                    val providerId = item.optString("providerId").trim()
                    val pathArray = item.optJSONArray("pathNames") ?: continue
                    val path = (0 until pathArray.length()).map { pathArray.optString(it) }
                    if (providerId.isBlank() || path.isEmpty() || path.any { it.isBlank() }) continue
                    add(PinnedOnlineRegion(providerId, path, item.optString("regionId")))
                }
            }
        }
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
