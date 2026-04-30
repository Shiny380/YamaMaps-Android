package com.example.mapapp.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds

class MapMathBoundsTest {

    @Test
    fun isCoordinateInsideBounds_returnsTrue_whenCoordinateInside() {
        val bounds = LatLngBounds.from(20.0, 20.0, 10.0, 10.0)

        assertTrue(isCoordinateInsideBounds(15.0, 15.0, bounds))
    }

    @Test
    fun isCoordinateInsideBounds_returnsFalse_whenLatitudeOutside() {
        val bounds = LatLngBounds.from(20.0, 20.0, 10.0, 10.0)

        assertFalse(isCoordinateInsideBounds(9.0, 15.0, bounds))
    }

    @Test
    fun isCoordinateInsideBounds_returnsFalse_whenLongitudeOutside() {
        val bounds = LatLngBounds.from(20.0, 20.0, 10.0, 10.0)

        assertFalse(isCoordinateInsideBounds(15.0, 21.0, bounds))
    }

    @Test
    fun isCoordinateInsideBounds_returnsTrue_whenCoordinateOnBoundary() {
        val bounds = LatLngBounds.from(20.0, 20.0, 10.0, 10.0)

        assertTrue(isCoordinateInsideBounds(10.0, 10.0, bounds))
        assertTrue(isCoordinateInsideBounds(20.0, 20.0, bounds))
    }

    @Test
    fun isCoordinateInsideBounds_supportsAntiMeridianBounds() {
        val antiMeridianBounds = LatLngBounds.Builder()
            .include(LatLng(10.0, 170.0))
            .include(LatLng(-10.0, -170.0))
            .build()

        assertTrue(isCoordinateInsideBounds(0.0, 175.0, antiMeridianBounds))
        assertTrue(isCoordinateInsideBounds(0.0, -175.0, antiMeridianBounds))
        assertFalse(isCoordinateInsideBounds(0.0, -160.0, antiMeridianBounds))
    }
}
