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

    @Test
    fun collapseProviderOnlyHistory_returnsRootOnlyForSyntheticProviderLevel() {
        val root = navRegion(id = "root", name = "Regions")
        val provider = navRegion(id = "__provider__yama_maps", name = "Yama Maps")

        assertEquals(
            listOf("Regions"),
            collapseProviderOnlyHistory(root.name, listOf(root, provider)),
        )
    }

    @Test
    fun collapseProviderOnlyHistory_keepsRealRegionPath() {
        val root = navRegion(id = "root", name = "Regions")
        val provider = navRegion(id = "__provider__yama_maps", name = "Yama Maps")
        val region = navRegion(id = "countries", name = "Countries")

        assertEquals(
            listOf("Regions", "Yama Maps", "Countries"),
            collapseProviderOnlyHistory(root.name, listOf(root, provider, region)),
        )
    }

    private fun navRegion(
        id: String = "region-1",
        name: String = "Region",
        available: Boolean = true,
        subRegions: List<NavRegion> = emptyList(),
    ) = NavRegion(
        id = id,
        name = name,
        bounds = LatLngBounds.from(1.0, 2.0, 0.0, -1.0),
        available = available,
        subRegions = subRegions,
    )
}
