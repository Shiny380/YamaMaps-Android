package com.example.mapapp.record

import org.junit.Assert.assertEquals
import org.junit.Test

class RouteStatsTest {
    @Test
    fun calculateRecordedRouteDistanceMeters_returnsZeroForEmptyAndSinglePoint() {
        assertEquals(0.0, calculateRecordedRouteDistanceMeters(emptyList()), 0.0)
        assertEquals(
            0.0,
            calculateRecordedRouteDistanceMeters(
                listOf(
                    RecordedTrackPoint(
                        latitude = -36.0,
                        longitude = 148.0,
                        timeEpochMillis = 1_710_000_000_000L,
                    ),
                ),
            ),
            0.0,
        )
    }

    @Test
    fun calculateRecordedRouteDistanceMeters_sumsConsecutiveSegments() {
        val points = listOf(
            RecordedTrackPoint(
                latitude = -36.0,
                longitude = 148.0,
                timeEpochMillis = 1_710_000_000_000L,
            ),
            RecordedTrackPoint(
                latitude = -36.0001,
                longitude = 148.0001,
                timeEpochMillis = 1_710_000_010_000L,
            ),
            RecordedTrackPoint(
                latitude = -36.0002,
                longitude = 148.0002,
                timeEpochMillis = 1_710_000_020_000L,
            ),
        )

        assertEquals(28.59, calculateRecordedRouteDistanceMeters(points), 0.2)
    }

    @Test
    fun formatSavedRouteDurationMillis_usesPlaceholderWhenMissing() {
        assertEquals("--:--", formatSavedRouteDurationMillis(null))
        assertEquals("02:05", formatSavedRouteDurationMillis(125_000L))
    }
}
