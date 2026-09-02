package com.dmcdev.yama.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds

class NavRegionContentResolverTest {
    @Test
    fun resolve_returnsSmallestLeafContainingEveryPoint() {
        val resolver = NavRegionContentResolver(
            NavRegion(
                id = "root",
                name = "Root",
                bounds = null,
                subRegions = listOf(
                    region("large", north = -34.0, east = 150.0, south = -37.0, west = 147.0),
                    region("small", north = -35.0, east = 149.0, south = -36.0, west = 148.0),
                ),
            ),
        )

        assertEquals(
            "small",
            resolver.resolve(
                listOf(
                    NavRegionCoordinate(latitude = -35.2, longitude = 148.2),
                    NavRegionCoordinate(latitude = -35.8, longitude = 148.8),
                ),
            )?.regionId,
        )
    }

    @Test
    fun resolve_returnsNullForEqualAreaOrPartialMatches() {
        val resolver = NavRegionContentResolver(
            NavRegion(
                id = "root",
                name = "Root",
                bounds = null,
                subRegions = listOf(
                    region("one", north = 1.0, east = 1.0, south = -1.0, west = -1.0),
                    region("two", north = 1.0, east = 1.0, south = -1.0, west = -1.0),
                ),
            ),
        )

        assertNull(resolver.resolve(listOf(NavRegionCoordinate(0.0, 0.0))))
        assertNull(resolver.resolve(listOf(NavRegionCoordinate(4.0, 4.0))))
    }

    private fun region(
        id: String,
        north: Double,
        east: Double,
        south: Double,
        west: Double,
    ) = NavRegion(
        id = id,
        name = id,
        bounds = LatLngBounds.Builder()
            .include(LatLng(north, east))
            .include(LatLng(south, west))
            .build(),
    )
}
