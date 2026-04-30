package com.example.mapapp

import org.junit.Assert.assertEquals
import org.junit.Test

class MapActivityPolicyTest {
    @Test
    fun recordModePersistsAsDefaultWhenLeavingMapScreen() {
        assertEquals(MapActivityState.DEFAULT, persistedMapActivityState(MapActivityState.RECORD))
    }

    @Test
    fun nonRecordingModesPersistUnchanged() {
        assertEquals(MapActivityState.DEFAULT, persistedMapActivityState(MapActivityState.DEFAULT))
        assertEquals(
            MapActivityState.CREATE_REGION,
            persistedMapActivityState(MapActivityState.CREATE_REGION),
        )
        assertEquals(MapActivityState.DRAW, persistedMapActivityState(MapActivityState.DRAW))
    }
}
