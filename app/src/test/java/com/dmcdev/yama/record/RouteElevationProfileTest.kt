package com.dmcdev.yama.record

import com.dmcdev.yama.elevation.ElevationProfileSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteElevationProfileTest {
    @Test
    fun deriveRecordedRouteElevationProfile_returnsProfileForFullElevationData() {
        val profile = deriveRecordedRouteElevationProfile(
            points = listOf(
                point(latitude = -36.0, longitude = 148.0, elevationMeters = 100.0),
                point(latitude = -36.0001, longitude = 148.0001, elevationMeters = 112.0),
                point(latitude = -36.0002, longitude = 148.0002, elevationMeters = 107.5),
            ),
        )

        assertNotNull(profile)
        assertEquals(3, profile!!.samples.size)
        assertEquals(0.0, profile.samples.first().distanceMeters, 0.0)
        assertEquals(100.0, profile.samples.first().elevationMeters, 0.0)
        assertEquals(107.5, profile.samples.last().elevationMeters, 0.0)
    }

    @Test
    fun deriveRecordedRouteElevationProfile_skipsMissingElevationButKeepsRouteDistance() {
        val profile = deriveRecordedRouteElevationProfile(
            points = listOf(
                point(latitude = -36.0, longitude = 148.0, elevationMeters = 100.0),
                point(latitude = -36.0001, longitude = 148.0001, elevationMeters = null),
                point(latitude = -36.0002, longitude = 148.0002, elevationMeters = 110.0),
            ),
        )

        assertNotNull(profile)
        assertEquals(2, profile!!.samples.size)
        assertEquals(0.0, profile.samples.first().distanceMeters, 0.0)
        assertEquals(28.59, profile.samples.last().distanceMeters, 0.2)
        assertEquals(110.0, profile.samples.last().elevationMeters, 0.0)
    }

    @Test
    fun deriveRecordedRouteElevationProfile_returnsNullWithFewerThanTwoValidElevationPoints() {
        assertNull(
            deriveRecordedRouteElevationProfile(
                points = listOf(
                    point(latitude = -36.0, longitude = 148.0, elevationMeters = null),
                    point(latitude = -36.0001, longitude = 148.0001, elevationMeters = 110.0),
                ),
            )
        )
    }

    @Test
    fun deriveRecordedRouteElevationProfile_keepsDistanceMonotonic() {
        val profile = deriveRecordedRouteElevationProfile(
            points = listOf(
                point(latitude = -36.0, longitude = 148.0, elevationMeters = 100.0),
                point(latitude = -36.0001, longitude = 148.0001, elevationMeters = 105.0),
                point(latitude = -36.0002, longitude = 148.0002, elevationMeters = null),
                point(latitude = -36.0003, longitude = 148.0003, elevationMeters = 115.0),
            ),
        )

        val distances = requireNotNull(profile).samples.map(ElevationProfileSample::distanceMeters)
        assertTrue(distances.zipWithNext().all { (start, end) -> end > start })
    }

    @Test
    fun deriveRecordedRouteElevationProfile_downsamplesWithEndpointsAndOrderPreserved() {
        val profile = deriveRecordedRouteElevationProfile(
            points = List(8) { index ->
                point(
                    latitude = -36.0 + (index * 0.0001),
                    longitude = 148.0 + (index * 0.0001),
                    elevationMeters = 100.0 + index,
                )
            },
            maxSamples = 4,
        )

        val samples = requireNotNull(profile).samples
        assertEquals(4, samples.size)
        assertEquals(100.0, samples.first().elevationMeters, 0.0)
        assertEquals(107.0, samples.last().elevationMeters, 0.0)
        assertTrue(samples.zipWithNext().all { (start, end) ->
            end.distanceMeters > start.distanceMeters &&
                    end.elevationMeters > start.elevationMeters
        })
    }

    private fun point(
        latitude: Double,
        longitude: Double,
        elevationMeters: Double?,
    ): RecordedTrackPoint = RecordedTrackPoint(
        latitude = latitude,
        longitude = longitude,
        timeEpochMillis = 1_710_000_000_000L,
        elevationMeters = elevationMeters,
    )
}
