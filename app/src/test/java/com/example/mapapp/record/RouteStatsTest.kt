package com.example.mapapp.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun calculateRecordedRouteStats_sumsAscentAndDescentFromElevationDeltas() {
        val stats = calculateRecordedRouteStats(
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_710_000_000_000L,
                    elevationMeters = 100.0,
                ),
                RecordedTrackPoint(
                    latitude = -36.0001,
                    longitude = 148.0001,
                    timeEpochMillis = 1_710_000_010_000L,
                    elevationMeters = 112.0,
                ),
                RecordedTrackPoint(
                    latitude = -36.0002,
                    longitude = 148.0002,
                    timeEpochMillis = 1_710_000_020_000L,
                    elevationMeters = 107.5,
                ),
                RecordedTrackPoint(
                    latitude = -36.0003,
                    longitude = 148.0003,
                    timeEpochMillis = 1_710_000_030_000L,
                    elevationMeters = 121.0,
                ),
            ),
            recordedDurationMillis = 900_000L,
        )

        assertEquals(25.5, stats.totalAscentMeters, 0.0)
        assertEquals(4.5, stats.totalDescentMeters, 0.0)
    }

    @Test
    fun calculateRecordedRouteStats_calculatesAveragePacePerKilometer() {
        val stats = calculateRecordedRouteStats(
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_710_000_000_000L,
                ),
                RecordedTrackPoint(
                    latitude = -35.99101688825,
                    longitude = 148.0,
                    timeEpochMillis = 1_710_000_300_000L,
                ),
            ),
            recordedDurationMillis = 300_000L,
        )

        assertEquals(299_999L, stats.averagePaceMillisPerKm)
    }

    @Test
    fun calculateRecordedRouteStats_skipsSegmentsWithMissingElevation() {
        val stats = calculateRecordedRouteStats(
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_710_000_000_000L,
                    elevationMeters = 100.0,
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
                    elevationMeters = 95.0,
                ),
            ),
            recordedDurationMillis = 120_000L,
        )

        assertEquals(0.0, stats.totalAscentMeters, 0.0)
        assertEquals(0.0, stats.totalDescentMeters, 0.0)
    }

    @Test
    fun calculateRecordedRouteStats_returnsNullAveragePaceWithoutDurationOrDistance() {
        val point = RecordedTrackPoint(
            latitude = -36.0,
            longitude = 148.0,
            timeEpochMillis = 1_710_000_000_000L,
            elevationMeters = 100.0,
        )

        assertNull(
            calculateRecordedRouteStats(
                points = listOf(point),
                recordedDurationMillis = 120_000L,
            ).averagePaceMillisPerKm
        )
        assertNull(
            calculateRecordedRouteStats(
                points = listOf(point, point.copy(elevationMeters = 101.0)),
                recordedDurationMillis = null,
            ).averagePaceMillisPerKm
        )
    }

    @Test
    fun formatAveragePaceMillisPerKm_usesPlaceholderWhenMissing() {
        assertEquals("--:--", formatAveragePaceMillisPerKm(null))
        assertEquals("05:30", formatAveragePaceMillisPerKm(330_000L))
    }
}
