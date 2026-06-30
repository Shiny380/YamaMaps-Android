package com.dmcdev.yama.utils

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dmcdev.yama.map.featureTypel.ActionDockPosition
import com.dmcdev.yama.map.featureTypel.MapUiPreferences
import com.dmcdev.yama.ui.theme.ActiveColorPreset
import com.dmcdev.yama.ui.theme.DefaultActiveColorPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private const val MAP_UI_PREFERENCES_DATASTORE_NAME = "map_ui_preferences"

private val Context.mapUiPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = MAP_UI_PREFERENCES_DATASTORE_NAME
)

object MapUiPreferencesStore {
    private val actionDockPositionKey = stringPreferencesKey("action_dock_position")
    private val activeColorPresetKey = stringPreferencesKey("active_color_preset")

    fun preferencesFlow(context: Context): Flow<MapUiPreferences> {
        return context.mapUiPreferencesDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { preferences ->
                mapUiPreferencesFrom(
                    actionDockPositionName = preferences[actionDockPositionKey],
                    activeColorPresetName = preferences[activeColorPresetKey],
                )
            }
    }

    suspend fun persistPreferences(context: Context, mapUiPreferences: MapUiPreferences) {
        context.mapUiPreferencesDataStore.edit { preferences ->
            preferences[actionDockPositionKey] = mapUiPreferences.actionDockPosition.name
            preferences[activeColorPresetKey] = mapUiPreferences.activeColorPreset.name
        }
    }

    internal fun mapUiPreferencesFrom(
        actionDockPositionName: String?,
        activeColorPresetName: String?,
    ): MapUiPreferences {
        val actionDockPosition =
            ActionDockPosition.entries.firstOrNull { it.name == actionDockPositionName }
                ?: ActionDockPosition.BOTTOM_RIGHT
        val activeColorPreset =
            ActiveColorPreset.entries.firstOrNull { it.name == activeColorPresetName }
                ?: DefaultActiveColorPreset

        return MapUiPreferences(
            actionDockPosition = actionDockPosition,
            activeColorPreset = activeColorPreset,
        )
    }
}
