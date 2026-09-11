package com.dmcdev.yama.map.screen.route

import com.dmcdev.yama.record.RecordedTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapRouteDisplayCoordinatorTest {
    @Test
    fun recordedRouteGeometryCameraTarget_returnsNullForEmptyRoute() {
        assertNull(recordedRouteGeometryCameraTarget(emptyList()))
    }

    @Test
    fun recordedRouteGeometryCameraTarget_fitsMultipleRoutePoints() {
        val target = requireNotNull(
            recordedRouteGeometryCameraTarget(
                listOf(
                    RecordedTrackPoint(latitude = -35.0, longitude = 149.0, timeEpochMillis = 1),
                    RecordedTrackPoint(latitude = -35.2, longitude = 149.3, timeEpochMillis = 2),
                )
            )
        )

        assertTrue(target.shouldFitBounds)
        assertEquals(-35.0, target.focusPoint.latitude, 0.0)
        assertEquals(149.0, target.focusPoint.longitude, 0.0)
    }
}
