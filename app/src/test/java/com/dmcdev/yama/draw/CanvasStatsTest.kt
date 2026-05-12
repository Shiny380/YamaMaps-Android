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
                drawing(id = 1, mode = DrawMode.POI),
                drawing(id = 2, mode = DrawMode.LINE),
                drawing(id = 3, mode = DrawMode.POLYGON),
                drawing(id = 4, mode = DrawMode.RECTANGLE),
                drawing(id = 5, mode = DrawMode.ELLIPSE),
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
    fun calculateCanvasDrawingStats_excludesHandAndEraserFromTotals() {
        val stats = calculateCanvasDrawingStats(
            listOf(
                drawing(id = 1, mode = DrawMode.HAND),
                drawing(id = 2, mode = DrawMode.ERASER),
                drawing(id = 3, mode = DrawMode.LINE),
                drawing(id = 4, mode = DrawMode.LINE),
                drawing(id = 5, mode = DrawMode.POI),
            ),
        )

        assertEquals(3, stats.totalDrawings)
        assertEquals(
            listOf(1, 2, 0, 0, 0),
            stats.typeCounts.map(CanvasDrawingTypeCount::count),
        )
    }

    private fun drawing(
        id: Long,
        mode: DrawMode,
    ): MapDrawing = MapDrawing(
        id = id,
        mode = mode,
        points = listOf(
            GeoPoint(latitude = -36.0, longitude = 148.0),
            GeoPoint(latitude = -36.0001, longitude = 148.0001),
            GeoPoint(latitude = -36.0002, longitude = 148.0002),
        ),
    )
}
