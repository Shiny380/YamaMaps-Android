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
import com.dmcdev.yama.map.layer.MapLabelDisplayMode
import com.dmcdev.yama.offline.RegionDisplayPreferences
import com.dmcdev.yama.offline.RegionNameDisplayMode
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
    private val regionNameModeKey = stringPreferencesKey("region_name_mode")
    private val regionShowFlagsKey = stringPreferencesKey("region_show_flags")
    private val mapLabelDisplayModeKey = stringPreferencesKey("map_label_display_mode")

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

    fun regionDisplayPreferencesFlow(context: Context): Flow<RegionDisplayPreferences> {
        return context.mapUiPreferencesDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .map { preferences ->
                regionDisplayPreferencesFrom(
                    modeName = preferences[regionNameModeKey],
                    showFlagsName = preferences[regionShowFlagsKey],
                )
            }
    }

    fun mapLabelDisplayModeFlow(context: Context): Flow<MapLabelDisplayMode> =
        context.mapUiPreferencesDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .map { preferences -> mapLabelDisplayModeFrom(preferences[mapLabelDisplayModeKey]) }

    internal fun mapLabelDisplayModeFrom(modeName: String?): MapLabelDisplayMode =
        MapLabelDisplayMode.entries.firstOrNull { it.name == modeName }
            ?: MapLabelDisplayMode.NATIVE_ENGLISH

    suspend fun setMapLabelDisplayMode(context: Context, mode: MapLabelDisplayMode) {
        context.mapUiPreferencesDataStore.edit { it[mapLabelDisplayModeKey] = mode.name }
    }

    suspend fun setRegionNameMode(context: Context, mode: RegionNameDisplayMode) {
        context.mapUiPreferencesDataStore.edit { it[regionNameModeKey] = mode.name }
    }

    suspend fun setRegionShowFlags(context: Context, show: Boolean) {
        context.mapUiPreferencesDataStore.edit { it[regionShowFlagsKey] = show.toString() }
    }

    internal fun regionDisplayPreferencesFrom(
        modeName: String?,
        showFlagsName: String?
    ): RegionDisplayPreferences =
        RegionDisplayPreferences(
            nameMode = RegionNameDisplayMode.entries.firstOrNull { it.name == modeName }
                ?: RegionNameDisplayMode.NATIVE_ENGLISH,
            showFlags = showFlagsName?.toBooleanStrictOrNull() ?: true,
        )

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
