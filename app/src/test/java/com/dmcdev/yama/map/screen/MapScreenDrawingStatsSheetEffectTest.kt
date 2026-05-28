package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.DrawMode
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapScreenDrawingStatsSheetEffectTest {
    @Test
    fun shouldLoadDrawingStatsLineElevation_returnsTrueForVisibleIdleLineSheet() {
        assertTrue(
            shouldLoadDrawingStatsLineElevation(
                openDrawingStatsSheet(lineDrawing())
            )
        )
    }

    @Test
    fun shouldLoadDrawingStatsLineElevation_returnsFalseForNonLineSheet() {
        assertFalse(
            shouldLoadDrawingStatsLineElevation(
                openDrawingStatsSheet(
                    MapDrawing(
                        id = 2L,
                        mode = DrawMode.POI,
                        points = listOf(GeoPoint(0.0, 0.0)),
                    )
                )
            )
        )
    }

    @Test
    fun shouldLoadDrawingStatsLineElevation_returnsFalseAfterLoadingStarted() {
        val lineSheet = openDrawingStatsSheet(lineDrawing()).copy(
            lineElevationState = DrawingStatsLineElevationState.Loading,
        )

        assertFalse(shouldLoadDrawingStatsLineElevation(lineSheet))
    }

    private fun lineDrawing() = MapDrawing(
        id = 1L,
        mode = DrawMode.LINE,
        points = listOf(
            GeoPoint(0.0, 0.0),
            GeoPoint(0.0, 0.001),
        ),
    )
}
