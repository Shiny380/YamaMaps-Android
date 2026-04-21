package com.example.mapapp.draw

import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingGeometrySerializationTest {
    @Test
    fun drawingCanvasGson_roundTripsParametricShapes() {
        val drawings = listOf(
            MapDrawing(
                id = 1L,
                mode = DrawMode.RECTANGLE,
                geometry = RectangleGeometry(
                    minLatitude = -36.0,
                    maxLatitude = -35.5,
                    minLongitude = 148.0,
                    maxLongitude = 148.5,
                ),
            ),
            MapDrawing(
                id = 2L,
                mode = DrawMode.ELLIPSE,
                geometry = EllipseGeometry(
                    center = GeoPoint(latitude = -35.75, longitude = 148.25),
                    radiusLatitude = 0.25,
                    radiusLongitude = 0.4,
                ),
            ),
        )

        val gson = drawingCanvasGson()
        val serialized = gson.toJson(drawings)
        val restored: List<MapDrawing> = gson.fromJson(
            serialized,
            object : TypeToken<List<MapDrawing>>() {}.type,
        )

        assertEquals(drawings, restored)
        assertTrue(restored[0].geometry is RectangleGeometry)
        assertTrue(restored[1].geometry is EllipseGeometry)
    }
}
