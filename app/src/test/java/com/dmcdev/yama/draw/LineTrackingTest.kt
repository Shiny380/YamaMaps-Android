package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.cos

class LineTrackingTest {
    private val toleranceMeters = 0.5
    private val origin = GeoPoint(latitude = 0.0, longitude = 0.0)

    @Test
    fun calculateLineTrackingResult_findsClosestPointInMiddleOfSegment() {
        val drawing = lineDrawing(
            origin,
            offsetPoint(origin, eastMeters = 100.0),
        )
        val location = offsetPoint(origin, eastMeters = 50.0, northMeters = 30.0)

        val result = calculateLineTrackingResult(drawing, location)

        assertEquals(80.0, result?.distanceToStartMeters ?: 0.0, toleranceMeters)
        assertEquals(80.0, result?.distanceToEndMeters ?: 0.0, toleranceMeters)
        assertEquals(
            50.0,
            segmentDistanceMeters(origin, result?.closestPoint ?: origin),
            toleranceMeters
        )
    }

    @Test
    fun calculateLineTrackingResult_snapsToStartVertex() {
        val drawing = lineDrawing(
            origin,
            offsetPoint(origin, eastMeters = 100.0),
        )
        val location = offsetPoint(origin, eastMeters = -20.0)

        val result = calculateLineTrackingResult(drawing, location)

        assertEquals(20.0, result?.distanceToStartMeters ?: 0.0, toleranceMeters)
        assertEquals(120.0, result?.distanceToEndMeters ?: 0.0, toleranceMeters)
        assertEquals(
            0.0,
            segmentDistanceMeters(origin, result?.closestPoint ?: origin),
            toleranceMeters
        )
    }

    @Test
    fun calculateLineTrackingResult_snapsToEndVertex() {
        val end = offsetPoint(origin, eastMeters = 100.0)
        val drawing = lineDrawing(origin, end)
        val location = offsetPoint(origin, eastMeters = 125.0)

        val result = calculateLineTrackingResult(drawing, location)

        assertEquals(125.0, result?.distanceToStartMeters ?: 0.0, toleranceMeters)
        assertEquals(25.0, result?.distanceToEndMeters ?: 0.0, toleranceMeters)
        assertEquals(0.0, segmentDistanceMeters(end, result?.closestPoint ?: end), toleranceMeters)
    }

    @Test
    fun calculateLineTrackingResult_usesCumulativeDistanceAcrossSegments() {
        val elbow = offsetPoint(origin, eastMeters = 100.0)
        val end = offsetPoint(elbow, northMeters = 100.0)
        val drawing = lineDrawing(origin, elbow, end)
        val location = offsetPoint(origin, eastMeters = 130.0, northMeters = 40.0)

        val result = calculateLineTrackingResult(drawing, location)

        assertEquals(170.0, result?.distanceToStartMeters ?: 0.0, toleranceMeters)
        assertEquals(90.0, result?.distanceToEndMeters ?: 0.0, toleranceMeters)
        assertEquals(
            30.0,
            segmentDistanceMeters(location, result?.closestPoint ?: origin),
            toleranceMeters
        )
    }

    @Test
    fun calculateLineTrackingResult_returnsNullForInvalidLine() {
        val drawing = MapDrawing(
            id = "1",
            featureType = DrawingFeatureType.LINE,
            points = listOf(origin),
        )

        assertNull(calculateLineTrackingResult(drawing, origin))
    }

    private fun lineDrawing(vararg points: GeoPoint) = MapDrawing(
        id = "1",
        featureType = DrawingFeatureType.LINE,
        points = points.toList(),
    )

    private fun offsetPoint(
        base: GeoPoint,
        eastMeters: Double = 0.0,
        northMeters: Double = 0.0,
    ) = GeoPoint(
        latitude = base.latitude + (northMeters / 111_320.0),
        longitude = base.longitude + (
                eastMeters / (111_320.0 * cos(Math.toRadians(base.latitude)))
                ),
    )
}
