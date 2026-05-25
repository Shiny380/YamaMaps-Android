package com.dmcdev.yama

import com.dmcdev.yama.offline.NavRegion
import org.junit.Assert.assertEquals
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds

class MapViewModelRegionClickTest {

    @Test
    fun unavailableRegionClickIsIgnored() {
        assertEquals(
            OnlineRegionClickAction.Ignore,
            resolveOnlineRegionClickAction(navRegion(available = false)),
        )
    }

    @Test
    fun parentRegionClickNavigatesToSubRegion() {
        assertEquals(
            OnlineRegionClickAction.NavigateToSubRegion,
            resolveOnlineRegionClickAction(
                navRegion(
                    id = "parent",
                    subRegions = listOf(navRegion(id = "child")),
                )
            ),
        )
    }

    @Test
    fun blankLeafRegionClickIsIgnored() {
        assertEquals(
            OnlineRegionClickAction.Ignore,
            resolveOnlineRegionClickAction(navRegion(id = "")),
        )
    }

    @Test
    fun availableLeafRegionClickOpensMap() {
        assertEquals(
            OnlineRegionClickAction.OpenLeafRegion,
            resolveOnlineRegionClickAction(navRegion(id = "leaf")),
        )
    }

    private fun navRegion(
        id: String = "region-1",
        available: Boolean = true,
        subRegions: List<NavRegion> = emptyList(),
    ) = NavRegion(
        id = id,
        name = "Region",
        bounds = LatLngBounds.from(1.0, 2.0, 0.0, -1.0),
        available = available,
        subRegions = subRegions,
    )
}
