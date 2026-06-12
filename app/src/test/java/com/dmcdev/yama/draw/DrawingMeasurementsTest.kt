package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI

class DrawingMeasurementsTest {
    private val toleranceMeters = 1e-6

    @Test
    fun lineMeasurement_sumsAllSegments() {
        val points = listOf(
            GeoPoint(latitude = -36.0, longitude = 148.0),
            GeoPoint(latitude = -36.0, longitude = 148.001),
            GeoPoint(latitude = -35.999, longitude = 148.001),
        )

        val drawing = MapDrawing(
            id = "1",
            featureType = DrawingFeatureType.LINE,
            points = points,
        )

        val expectedDistance =
            segmentDistanceMeters(points[0], points[1]) + segmentDistanceMeters(
                points[1],
                points[2]
            )

        assertEquals(
            expectedDistance,
            drawing.measurements.lineDistanceMeters ?: 0.0,
            toleranceMeters,
        )
    }

    @Test
    fun polygonMeasurement_closesTheLoop() {
        val points = listOf(
            GeoPoint(latitude = -36.0, longitude = 148.0),
            GeoPoint(latitude = -36.0, longitude = 148.001),
            GeoPoint(latitude = -35.999, longitude = 148.001),
        )

        val drawing = MapDrawing(
            id = "2",
            featureType = DrawingFeatureType.POLYGON,
            points = points,
        )

        val expectedPerimeter =
            segmentDistanceMeters(points[0], points[1]) +
                    segmentDistanceMeters(points[1], points[2]) +
                    segmentDistanceMeters(points[2], points[0])

        assertEquals(
            expectedPerimeter,
            drawing.measurements.perimeterMeters ?: 0.0,
            toleranceMeters,
        )
    }

    @Test
    fun rectangleMeasurement_usesStoredHalfDimensions() {
        val drawing = MapDrawing(
            id = "3",
            featureType = DrawingFeatureType.RECTANGLE,
            geometry = RectangleGeometry(
                center = GeoPoint(latitude = -35.75, longitude = 148.25),
                halfWidthMeters = 250.0,
                halfHeightMeters = 125.0,
                rotationDegrees = 42.0,
            ),
        )

        assertEquals(1500.0, drawing.measurements.perimeterMeters ?: 0.0, toleranceMeters)
    }

    @Test
    fun ellipseMeasurement_matchesCircleCircumferenceWhenRadiiMatch() {
        val radiusMeters = 250.0
        val drawing = MapDrawing(
            id = "4",
            featureType = DrawingFeatureType.ELLIPSE,
            geometry = EllipseGeometry(
                center = GeoPoint(latitude = -35.75, longitude = 148.25),
                radiusXMeters = radiusMeters,
                radiusYMeters = radiusMeters,
                rotationDegrees = 18.0,
            ),
        )

        assertEquals(
            2.0 * PI * radiusMeters,
            drawing.measurements.perimeterMeters ?: 0.0,
            toleranceMeters,
        )
    }

    @Test
    fun poiMeasurement_isEmpty() {
        val drawing = MapDrawing(
            id = "5",
            featureType = DrawingFeatureType.POI,
            geometry = SinglePointGeometry(
                point = GeoPoint(latitude = -35.75, longitude = 148.25),
            ),
        )

        assertNull(drawing.measurements.lineDistanceMeters)
        assertNull(drawing.measurements.perimeterMeters)
    }

    @Test
    fun formatMeasurementDistance_usesMetersAndKilometers() {
        assertEquals("250 m", formatMeasurementDistance(250.0))
        assertEquals("1.25 km", formatMeasurementDistance(1_250.0))
    }
}
