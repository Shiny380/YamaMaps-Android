package com.dmcdev.yama.utils

import com.dmcdev.yama.map.featureTypel.ActionDockPosition
import com.dmcdev.yama.ui.theme.ActiveColorPreset
import org.junit.Assert.assertEquals
import org.junit.Test

class MapUiPreferencesStoreTest {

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
