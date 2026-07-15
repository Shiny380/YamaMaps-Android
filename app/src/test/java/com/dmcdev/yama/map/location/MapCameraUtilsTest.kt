package com.dmcdev.yama.map.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.android.geometry.LatLng

class MapCameraUtilsTest {
    @Test
    fun resolveGeometryCameraTarget_returnsNullForEmptyPoints() {
        assertNull(resolveGeometryCameraTarget(emptyList()))
    }

    @Test
    fun resolveGeometryCameraTarget_returnsFocusPointWithoutBoundsForSinglePoint() {
        val target = resolveGeometryCameraTarget(
            listOf(LatLng(-35.0, 149.0))
        )

        assertNotNull(target)
        assertEquals(LatLng(-35.0, 149.0), target?.focusPoint)
        assertNull(target?.bounds)
        assertEquals(false, target?.shouldFitBounds)
    }

    @Test
    fun resolveGeometryCameraTarget_returnsBoundsForDistinctPoints() {
        val target = resolveGeometryCameraTarget(
            listOf(
                LatLng(-35.0, 149.0),
                LatLng(-35.2, 149.3),
            )
        )

        val bounds = requireNotNull(target?.bounds)
        assertTrue(target?.shouldFitBounds == true)
        assertEquals(-35.0, bounds.latitudeNorth, 0.0)
        assertEquals(-35.2, bounds.latitudeSouth, 0.0)
        assertEquals(149.3, bounds.longitudeEast, 0.0)
        assertEquals(149.0, bounds.longitudeWest, 0.0)
    }

    @Test
    fun resolveGeometryCameraTarget_doesNotFitDegenerateBounds() {
        val target = resolveGeometryCameraTarget(
            listOf(
                LatLng(-35.0, 149.0),
                LatLng(-35.0, 149.0),
            )
        )

        assertNotNull(target?.bounds)
        assertEquals(false, target?.shouldFitBounds)
    }
}
