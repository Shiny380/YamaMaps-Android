package com.dmcdev.yama.draw

import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingGeometrySerializationTest {
    @Test
    fun drawingCanvasGson_roundTripsParametricShapes() {
        val drawings = listOf(
            MapDrawing(
                id = "1",
                featureType = DrawingFeatureType.POI,
                geometry = SinglePointGeometry(
                    point = GeoPoint(latitude = -35.7, longitude = 148.3),
                ),
            ),
            MapDrawing(
                id = "2",
                featureType = DrawingFeatureType.RECTANGLE,
                geometry = RectangleGeometry(
                    center = GeoPoint(latitude = -35.75, longitude = 148.25),
                    halfWidthMeters = 250.0,
                    halfHeightMeters = 125.0,
                    rotationDegrees = 42.0,
                ),
            ),
            MapDrawing(
                id = "3",
                featureType = DrawingFeatureType.ELLIPSE,
                geometry = EllipseGeometry(
                    center = GeoPoint(latitude = -35.75, longitude = 148.25),
                    radiusXMeters = 400.0,
                    radiusYMeters = 250.0,
                    rotationDegrees = 18.0,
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
        assertTrue(restored[0].geometry is SinglePointGeometry)
        assertTrue(restored[1].geometry is RectangleGeometry)
        assertTrue(restored[2].geometry is EllipseGeometry)
    }
}
