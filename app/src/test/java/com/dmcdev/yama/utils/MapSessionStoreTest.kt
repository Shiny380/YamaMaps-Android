package com.dmcdev.yama.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class MapSessionStoreTest {

    @Test
    fun selectedOnlineStyleIdsByRegionKey_hasExpectedName() {
        assertEquals(
            "selected_online_style_ids_by_region",
            MapSessionStore.selectedOnlineStyleIdsByRegionKey.name,
        )
    }
}
