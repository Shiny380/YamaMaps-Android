package com.dmcdev.yama

import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.offline.NavRegionBoundsCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds

class MapRegionTargetResolverTest {
    @Test
    fun keepsExactRegionBeforeUsingBoundsFallback() {
        val regionId = resolvePlanRegionId(
            exactRegionId = "old-region",
            points = listOf(GeoPoint(latitude = -35.1, longitude = 149.1)),
            candidates = listOf(
                region(
                    "new-region",
                    north = -35.0,
                    east = 150.0,
                    south = -36.0,
                    west = 149.0
                )
            ),
        )

        assertEquals("old-region", regionId)
    }

    @Test
    fun resolverSnapshotCanonicalizesExactRegionId() {
        val resolver = PlanRegionResolver(
            exactRegionIds = mapOf("region-1" to "region-1"),
            candidates = emptyList(),
        )

        assertEquals(
            "region-1",
            resolver.resolve(storedRegionId = " region-1 ", drawings = emptyList()),
        )
    }

    @Test
    fun resolverSnapshotFallsBackForMissingExactRegion() {
        val resolver = PlanRegionResolver(
            exactRegionIds = mapOf("region-1" to "region-1"),
            candidates = listOf(
                region("region-2", north = -35.0, east = 150.0, south = -36.0, west = 149.0),
            ),
        )

        assertEquals(
            "region-2",
            resolver.resolve(
                storedRegionId = "old-region",
                drawings = listOf(
                    MapDrawing(
                        id = "drawing-1",
                        featureType = DrawingFeatureType.POI,
                        points = listOf(GeoPoint(latitude = -35.1, longitude = 149.1)),
                    ),
                ),
            ),
        )
    }

    @Test
    fun resolvesOnlyContainingRegion() {
        val regionId = resolvePlanRegionId(
            exactRegionId = null,
            points = listOf(
                GeoPoint(latitude = -35.1, longitude = 149.1),
                GeoPoint(latitude = -35.2, longitude = 149.2),
            ),
            candidates = listOf(
                region("region-1", north = -35.0, east = 150.0, south = -36.0, west = 149.0),
                region("region-2", north = -34.0, east = 148.0, south = -37.0, west = 147.0),
            ),
        )

        assertEquals("region-1", regionId)
    }

    @Test
    fun resolvesAcrossAntiMeridianBounds() {
        val regionId = resolvePlanRegionId(
            exactRegionId = null,
            points = listOf(
                GeoPoint(latitude = 1.0, longitude = 175.0),
                GeoPoint(latitude = -1.0, longitude = -175.0),
            ),
            candidates = listOf(
                NavRegionBoundsCandidate(
                    regionId = "wrapped",
                    regionName = "wrapped",
                    bounds = LatLngBounds.Builder()
                        .include(LatLng(10.0, 170.0))
                        .include(LatLng(-10.0, -170.0))
                        .build(),
                ),
            ),
        )

        assertEquals("wrapped", regionId)
    }

    @Test
    fun resolvesMostSpecificContainingRegion() {
        val regionId = resolvePlanRegionId(
            exactRegionId = null,
            points = listOf(GeoPoint(latitude = -35.1, longitude = 149.1)),
            candidates = listOf(
                region("parent", north = -34.0, east = 150.0, south = -36.0, west = 148.0),
                region("child", north = -35.0, east = 149.5, south = -35.5, west = 149.0),
            ),
        )

        assertEquals("child", regionId)
    }

    @Test
    fun rejectsAmbiguousEmptyAndOutOfBoundsPlans() {
        val bounds = LatLngBounds.from(2.0, 2.0, 0.0, 0.0)
        val candidates = listOf(
            NavRegionBoundsCandidate("one", "one", bounds),
            NavRegionBoundsCandidate("two", "two", bounds),
        )

        assertNull(resolvePlanRegionId(null, listOf(GeoPoint(1.0, 1.0)), candidates))
        assertNull(resolvePlanRegionId(null, emptyList(), candidates))
        assertNull(
            resolvePlanRegionId(
                exactRegionId = null,
                points = listOf(GeoPoint(3.0, 1.0)),
                candidates = listOf(
                    region(
                        "region",
                        north = 2.0,
                        east = 2.0,
                        south = 0.0,
                        west = 0.0
                    )
                ),
            )
        )
    }

    private fun region(
        id: String,
        north: Double,
        east: Double,
        south: Double,
        west: Double,
    ) = NavRegionBoundsCandidate(
        regionId = id,
        regionName = id,
        bounds = LatLngBounds.from(north, east, south, west),
    )
}
