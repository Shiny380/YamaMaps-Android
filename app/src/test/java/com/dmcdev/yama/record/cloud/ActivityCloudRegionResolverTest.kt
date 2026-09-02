package com.dmcdev.yama.record.cloud

import com.dmcdev.yama.offline.NavRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds

class ActivityCloudRegionResolverTest {
    private val region = NavRegion(
        id = "ridge",
        name = "Ridge",
        bounds = LatLngBounds.from(-35.0, 149.0, -37.0, 147.0),
    )

    @Test
    fun centroid_mapsCloudActivityToContainingRegion() {
        val metadata = resolveCloudActivityRegion(
            ActivityCloudSummary(
                "id",
                "Run",
                1,
                1,
                centroid = listOf(148.0, -36.0),
                createdAt = "",
                updatedAt = ""
            ),
            region,
        )

        assertEquals("ridge", metadata?.regionId)
    }

    @Test
    fun centroid_mapsCloudActivityToSmallestContainingLeaf() {
        val metadata = resolveCloudActivityRegion(
            ActivityCloudSummary(
                "id",
                "Run",
                1,
                1,
                centroid = listOf(148.0, -36.0),
                createdAt = "",
                updatedAt = "",
            ),
            NavRegion(
                id = "root",
                name = "Root",
                bounds = null,
                subRegions = listOf(
                    region,
                    NavRegion(
                        id = "small-ridge",
                        name = "Small Ridge",
                        bounds = LatLngBounds.from(-35.5, 148.5, -36.5, 147.5),
                    ),
                ),
            ),
        )

        assertEquals("small-ridge", metadata?.regionId)
    }

    @Test
    fun bboxCenter_mapsCloudActivityWhenCentroidMissing() {
        val metadata = resolveCloudActivityRegion(
            ActivityCloudSummary(
                "id",
                "Run",
                1,
                1,
                bbox = listOf(147.5, -36.5, 148.5, -35.5),
                createdAt = "",
                updatedAt = ""
            ),
            region,
        )

        assertEquals("Ridge", metadata?.regionName)
    }

    @Test
    fun noLocation_leavesCloudActivityUngrouped() {
        assertNull(
            resolveCloudActivityRegion(
                ActivityCloudSummary(
                    "id",
                    "Run",
                    1,
                    1,
                    createdAt = "",
                    updatedAt = ""
                ), region
            )
        )
    }
}
