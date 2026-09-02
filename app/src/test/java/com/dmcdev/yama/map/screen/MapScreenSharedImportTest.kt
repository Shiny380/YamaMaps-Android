package com.dmcdev.yama.map.screen

import com.dmcdev.yama.PlanRegionResolver
import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoJsonImportException
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.ImportedCanvasPayload
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.offline.NavRegionBoundsCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds

class MapScreenSharedImportTest {
    @Test
    fun resolvesStaleImportedCanvasRegionBeforeSaving() {
        val resolved = resolveImportedCanvasPayloadRegion(
            payload = payload(),
            planRegionResolver = PlanRegionResolver(
                exactRegionIds = emptyMap(),
                candidates = listOf(
                    NavRegionBoundsCandidate(
                        regionId = "new-region",
                        regionName = "New region",
                        bounds = LatLngBounds.from(-35.0, 150.0, -36.0, 149.0),
                    ),
                ),
            ),
        )

        assertEquals("new-region", resolved.regionId)
    }

    @Test
    fun rejectsImportedCanvasWithoutResolvableRegion() {
        try {
            resolveImportedCanvasPayloadRegion(
                payload = payload(),
                planRegionResolver = PlanRegionResolver(
                    exactRegionIds = emptyMap(),
                    candidates = emptyList(),
                ),
            )
            fail("Expected GeoJsonImportException")
        } catch (error: GeoJsonImportException) {
            assertEquals("Imported GeoJSON region not available in app.", error.message)
        }
    }

    private fun payload() = ImportedCanvasPayload(
        drawings = listOf(
            MapDrawing(
                id = "drawing-1",
                featureType = DrawingFeatureType.POI,
                points = listOf(GeoPoint(latitude = -35.1, longitude = 149.1)),
            ),
        ),
        canvasName = "Imported plan",
        regionId = "old-region",
        skippedFeatureCount = 0,
    )
}
