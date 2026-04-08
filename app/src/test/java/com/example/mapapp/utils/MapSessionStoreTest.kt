package com.example.mapapp.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class MapSessionStoreTest {

    @Test
    fun selectedOnlineStyleIdKey_hasExpectedName() {
        assertEquals(
            "selected_online_style_id",
            MapSessionStore.selectedOnlineStyleIdKey.name,
        )
    }
}
