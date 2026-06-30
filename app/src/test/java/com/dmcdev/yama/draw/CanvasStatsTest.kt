package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
import org.junit.Test

class CanvasStatsTest {
    @Test
    fun calculateCanvasDrawingStats_returnsZeroCountsForEmptyDrawings() {
        val stats = calculateCanvasDrawingStats(emptyList())

        assertEquals(0, stats.totalDrawings)
        assertEquals(
            listOf(0, 0, 0, 0, 0),
            stats.typeCounts.map(CanvasDrawingTypeCount::count),
        )
    }

    @Test
    fun calculateCanvasDrawingStats_countsEachSupportedTypeInFixedOrder() {
        val stats = calculateCanvasDrawingStats(
            listOf(
                drawing(id = "1", featureType = DrawingFeatureType.POI),
                drawing(id = "2", featureType = DrawingFeatureType.LINE),
                drawing(id = "3", featureType = DrawingFeatureType.POLYGON),
                drawing(id = "4", featureType = DrawingFeatureType.RECTANGLE),
                drawing(id = "5", featureType = DrawingFeatureType.ELLIPSE),
            ),
        )

        assertEquals(5, stats.totalDrawings)
        assertEquals(
            listOf("Point", "Line", "Polygon", "Rectangle", "Ellipse"),
            stats.typeCounts.map { it.type.label },
        )
        assertEquals(
            listOf(1, 1, 1, 1, 1),
            stats.typeCounts.map(CanvasDrawingTypeCount::count),
        )
    }

    @Test
    fun calculateCanvasDrawingStats_countsOnlyRealFeatureTypes() {
        val stats = calculateCanvasDrawingStats(
            listOf(
                drawing(id = "1", featureType = DrawingFeatureType.LINE),
                drawing(id = "2", featureType = DrawingFeatureType.LINE),
                drawing(id = "3", featureType = DrawingFeatureType.POI),
            ),
        )

        assertEquals(3, stats.totalDrawings)
        assertEquals(
            listOf(1, 2, 0, 0, 0),
            stats.typeCounts.map(CanvasDrawingTypeCount::count),
        )
    }

    private fun drawing(
        id: String,
        featureType: DrawingFeatureType,
    ): MapDrawing = MapDrawing(
        id = id,
        featureType = featureType,
        points = listOf(
            GeoPoint(latitude = -36.0, longitude = 148.0),
            GeoPoint(latitude = -36.0001, longitude = 148.0001),
            GeoPoint(latitude = -36.0002, longitude = 148.0002),
        ),
    )
}
