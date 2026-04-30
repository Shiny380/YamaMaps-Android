package com.example.mapapp

import com.example.mapapp.draw.RectangleCornerHandle
import com.example.mapapp.utils.verticesToBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.android.geometry.LatLng

class OfflineRegionSelectionGeometryTest {
    private val tolerance = 1e-9

    @Test
    fun setRectangleFromCorners_createsAxisAlignedRectangle() {
        val selection = RememberRegionSelection()

        selection.setRectangleFromCorners(
            firstCorner = LatLng(-36.0, 148.0),
            secondCorner = LatLng(-35.5, 148.5),
        )

        val rectangle = selection.currentRectangleGeometry()
        requireNotNull(rectangle)
        val bounds = selection.currentRectangleVertices().let(::verticesToBounds)

        assertEquals(0.0, rectangle.rotationDegrees, tolerance)
        assertEquals(-35.5, bounds.latitudeNorth, tolerance)
        assertEquals(148.5, bounds.longitudeEast, tolerance)
        assertEquals(-36.0, bounds.latitudeSouth, tolerance)
        assertEquals(148.0, bounds.longitudeWest, tolerance)
    }

    @Test
    fun updateRectangleCorner_preservesRectangleAndAxisAlignment() {
        val selection = RememberRegionSelection()
        selection.setRectangleFromCorners(
            firstCorner = LatLng(-36.0, 148.0),
            secondCorner = LatLng(-35.5, 148.5),
        )

        selection.updateRectangleCorner(
            corner = RectangleCornerHandle.NORTH_EAST,
            newCorner = LatLng(-35.25, 148.75),
        )

        val rectangle = selection.currentRectangleGeometry()
        requireNotNull(rectangle)
        val bounds = selection.currentRectangleVertices().let(::verticesToBounds)

        assertEquals(0.0, rectangle.rotationDegrees, tolerance)
        assertEquals(-35.25, bounds.latitudeNorth, tolerance)
        assertEquals(148.75, bounds.longitudeEast, tolerance)
        assertEquals(-36.0, bounds.latitudeSouth, tolerance)
        assertEquals(148.0, bounds.longitudeWest, tolerance)
    }

    @Test
    fun setVerticesAsRectangle_normalizesSkewedVerticesToBoundingRectangle() {
        val selection = RememberRegionSelection()

        selection.setVerticesAsRectangle(
            listOf(
                LatLng(-36.0, 148.1),
                LatLng(-35.9, 148.7),
                LatLng(-35.4, 148.5),
                LatLng(-35.6, 148.0),
            ),
        )

        val vertices = selection.currentRectangleVertices()
        val bounds = vertices.let(::verticesToBounds)

        assertEquals(4, vertices.size)
        assertEquals(-35.4, bounds.latitudeNorth, tolerance)
        assertEquals(148.7, bounds.longitudeEast, tolerance)
        assertEquals(-36.0, bounds.latitudeSouth, tolerance)
        assertEquals(148.0, bounds.longitudeWest, tolerance)
        assertTrue(vertices.any { it.latitude == bounds.latitudeSouth && it.longitude == bounds.longitudeWest })
        assertTrue(vertices.any { it.latitude == bounds.latitudeSouth && it.longitude == bounds.longitudeEast })
        assertTrue(vertices.any { it.latitude == bounds.latitudeNorth && it.longitude == bounds.longitudeEast })
        assertTrue(vertices.any { it.latitude == bounds.latitudeNorth && it.longitude == bounds.longitudeWest })
    }
}
