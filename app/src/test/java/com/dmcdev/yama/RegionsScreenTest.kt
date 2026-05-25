package com.dmcdev.yama

import org.junit.Assert.assertEquals
import org.junit.Test

class RegionsScreenTest {

    @Test
    fun resolveRegionsTab_returnsOnlineWhenKeyMissing() {
        assertEquals(RegionsTab.Online, resolveRegionsTab(null))
        assertEquals(RegionsTab.Online, resolveRegionsTab("missing"))
    }

    @Test
    fun resolveRegionsTab_returnsSavedTabWhenKeyValid() {
        assertEquals(
            RegionsTab.Offline,
            resolveRegionsTab(RegionsTab.Offline.name),
        )
    }
}
