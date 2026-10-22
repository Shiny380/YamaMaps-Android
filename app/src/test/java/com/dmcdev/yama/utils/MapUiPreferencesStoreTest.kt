package com.dmcdev.yama.utils

import com.dmcdev.yama.map.featureTypel.ActionDockPosition
import com.dmcdev.yama.map.layer.MapLabelDisplayMode
import com.dmcdev.yama.offline.RegionNameDisplayMode
import com.dmcdev.yama.ui.theme.ActiveColorPreset
import org.junit.Assert.assertEquals
import org.junit.Test

class MapUiPreferencesStoreTest {

    @Test
    fun mapLabelDisplayModeDefaultsAndRestoresValues() {
        assertEquals(MapLabelDisplayMode.NATIVE_ENGLISH, MapUiPreferencesStore.mapLabelDisplayModeFrom(null))
        assertEquals(MapLabelDisplayMode.NATIVE_ENGLISH, MapUiPreferencesStore.mapLabelDisplayModeFrom("INVALID"))
        assertEquals(MapLabelDisplayMode.ENGLISH_NATIVE, MapUiPreferencesStore.mapLabelDisplayModeFrom("ENGLISH_NATIVE"))
        assertEquals(MapLabelDisplayMode.NATIVE_ONLY, MapUiPreferencesStore.mapLabelDisplayModeFrom("NATIVE_ONLY"))
        assertEquals(MapLabelDisplayMode.ENGLISH_ONLY, MapUiPreferencesStore.mapLabelDisplayModeFrom("ENGLISH_ONLY"))
    }

    @Test
    fun regionDisplayPreferencesFromDefaultsAndInvalidValues() {
        val defaults = MapUiPreferencesStore.regionDisplayPreferencesFrom(null, null)
        assertEquals(RegionNameDisplayMode.NATIVE_ENGLISH, defaults.nameMode)
        assertEquals(true, defaults.showFlags)
        val invalid = MapUiPreferencesStore.regionDisplayPreferencesFrom("UNKNOWN", "nonsense")
        assertEquals(defaults, invalid)
    }

    @Test
    fun regionDisplayPreferencesFromUsesStoredValues() {
        val stored = MapUiPreferencesStore.regionDisplayPreferencesFrom("ENGLISH_NATIVE", "false")
        assertEquals(RegionNameDisplayMode.ENGLISH_NATIVE, stored.nameMode)
        assertEquals(false, stored.showFlags)
    }

    @Test
    fun mapUiPreferencesFrom_returnsPersistedValues_whenValuesAreValid() {
        val result = MapUiPreferencesStore.mapUiPreferencesFrom(
            actionDockPositionName = ActionDockPosition.BOTTOM_LEFT.name,
            activeColorPresetName = ActiveColorPreset.DEFAULT.name,
        )

        assertEquals(ActionDockPosition.BOTTOM_LEFT, result.actionDockPosition)
        assertEquals(ActiveColorPreset.DEFAULT, result.activeColorPreset)
    }

    @Test
    fun mapUiPreferencesFrom_returnsDefaults_whenValuesAreMissingOrInvalid() {
        val result = MapUiPreferencesStore.mapUiPreferencesFrom(
            actionDockPositionName = "INVALID",
            activeColorPresetName = null,
        )

        assertEquals(ActionDockPosition.BOTTOM_RIGHT, result.actionDockPosition)
        assertEquals(ActiveColorPreset.DEFAULT, result.activeColorPreset)
    }
}
