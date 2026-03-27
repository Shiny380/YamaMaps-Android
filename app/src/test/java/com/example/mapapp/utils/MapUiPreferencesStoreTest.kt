package com.example.mapapp.utils

import com.example.mapapp.ActionDockPosition
import com.example.mapapp.ui.theme.ActiveColorPreset
import org.junit.Assert.assertEquals
import org.junit.Test

class MapUiPreferencesStoreTest {

    @Test
    fun mapUiPreferencesFrom_returnsPersistedValues_whenValuesAreValid() {
        val result = MapUiPreferencesStore.mapUiPreferencesFrom(
            actionDockPositionName = ActionDockPosition.BOTTOM_LEFT.name,
            activeColorPresetName = ActiveColorPreset.TEAL.name,
        )

        assertEquals(ActionDockPosition.BOTTOM_LEFT, result.actionDockPosition)
        assertEquals(ActiveColorPreset.TEAL, result.activeColorPreset)
    }

    @Test
    fun mapUiPreferencesFrom_returnsDefaults_whenValuesAreMissingOrInvalid() {
        val result = MapUiPreferencesStore.mapUiPreferencesFrom(
            actionDockPositionName = "INVALID",
            activeColorPresetName = null,
        )

        assertEquals(ActionDockPosition.BOTTOM_RIGHT, result.actionDockPosition)
        assertEquals(ActiveColorPreset.SKY_BLUE, result.activeColorPreset)
    }
}
