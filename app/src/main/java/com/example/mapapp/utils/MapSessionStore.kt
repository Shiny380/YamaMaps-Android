package com.example.mapapp.utils

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

private const val MAP_SESSION_DATASTORE_NAME = "map_session"

private val Context.mapSessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = MAP_SESSION_DATASTORE_NAME
)

class MapSessionStore(
    private val context: Context,
) {
    suspend fun loadSelectedOnlineStyleId(): String? {
        val preferences = context.mapSessionDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .first()
        return preferences[selectedOnlineStyleIdKey]
    }

    suspend fun saveSelectedOnlineStyleId(styleId: String?) {
        context.mapSessionDataStore.edit { preferences ->
            if (styleId.isNullOrBlank()) {
                preferences.remove(selectedOnlineStyleIdKey)
            } else {
                preferences[selectedOnlineStyleIdKey] = styleId
            }
        }
    }

    companion object {
        internal val selectedOnlineStyleIdKey =
            stringPreferencesKey("selected_online_style_id")
    }
}
