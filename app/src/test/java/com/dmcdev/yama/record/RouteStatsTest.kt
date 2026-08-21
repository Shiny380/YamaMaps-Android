package com.dmcdev.yama.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds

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
    fun calculateLiveRouteRecordingStats_keepsDurationWithoutRouteStatsBeforeFirstPoint() {
        val liveStats = calculateLiveRouteRecordingStats(
            hasPoints = false,
            totals = RouteRecordingTotals(),
            recordedDurationMillis = 1_000L,
        )

        assertEquals(1_000L, liveStats.recordedDurationMillis)
        assertNull(liveStats.routeStats)
    }

    @Test
    fun calculateLiveRouteRecordingStats_buildsAllRouteStatsTogether() {
        val points = listOf(
            RecordedTrackPoint(latitude = -36.0, longitude = 148.0, timeEpochMillis = 1L),
            RecordedTrackPoint(latitude = -35.99101688825, longitude = 148.0, timeEpochMillis = 2L),
        )
        val liveStats = calculateLiveRouteRecordingStats(
            hasPoints = true,
            totals = calculateRouteRecordingTotals(points),
            recordedDurationMillis = 300_000L,
        )

        assertEquals(300_000L, liveStats.recordedDurationMillis)
        val routeStats = requireNotNull(liveStats.routeStats)
        assertTrue(
            routeStats.totalDistanceMeters >=
                    RouteRecordingCapturePolicy.MINIMUM_LIVE_PACE_DISTANCE_METERS
        )
        assertNotNull(routeStats.averagePaceMillisPerKm)
    }

    @Test
    fun calculateRecordedRouteStats_hidesPaceBelowMinimumDistance() {
        val stats = calculateRecordedRouteStats(
            points = listOf(
                RecordedTrackPoint(latitude = -36.0, longitude = 148.0, timeEpochMillis = 1L),
                RecordedTrackPoint(latitude = -36.0001, longitude = 148.0, timeEpochMillis = 2L),
            ),
            recordedDurationMillis = 60_000L,
            minimumPaceDistanceMeters = RouteRecordingCapturePolicy.MINIMUM_LIVE_PACE_DISTANCE_METERS,
        )

        assertTrue(stats.totalDistanceMeters < RouteRecordingCapturePolicy.MINIMUM_LIVE_PACE_DISTANCE_METERS)
        assertNull(stats.averagePaceMillisPerKm)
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
    fun calculateRecordedRouteStats_accumulatesGpsFallbackChangesAboveEightMeters() {
        fun gpsPoint(time: Long, elevation: Double) = RecordedTrackPoint(
            latitude = -36.0,
            longitude = 148.0 + time / 1_000_000.0,
            timeEpochMillis = time,
            elevationMeters = elevation,
            elevationSource = RecordedElevationSource.GPS_FALLBACK,
        )

        val stats = calculateRecordedRouteStats(
            points = listOf(
                gpsPoint(1L, 100.0),
                gpsPoint(2L, 108.0),
                gpsPoint(3L, 112.0),
                gpsPoint(4L, 104.0),
                gpsPoint(5L, 96.0),
            ),
            recordedDurationMillis = 60_000L,
        )

        assertEquals(12.0, stats.totalAscentMeters, 0.0)
        assertEquals(16.0, stats.totalDescentMeters, 0.0)
    }

    @Test
    fun calculateRecordedRouteStats_accumulatesBarometerChangesAtTwoMeters() {
        fun barometerPoint(time: Long, elevation: Double) = RecordedTrackPoint(
            latitude = -36.0,
            longitude = 148.0 + time / 1_000_000.0,
            timeEpochMillis = time,
            elevationMeters = elevation,
            elevationSource = RecordedElevationSource.BAROMETER,
        )

        val stats = calculateRecordedRouteStats(
            points = listOf(
                barometerPoint(1L, 100.0),
                barometerPoint(2L, 102.0),
                barometerPoint(3L, 104.0),
                barometerPoint(4L, 100.0),
            ),
            recordedDurationMillis = 60_000L,
        )

        assertEquals(4.0, stats.totalAscentMeters, 0.0)
        assertEquals(4.0, stats.totalDescentMeters, 0.0)
    }

    @Test
    fun calculateRecordedRouteStats_countsBarometerDeltaAcrossMissingElevation() {
        fun barometerPoint(time: Long, elevation: Double?) = RecordedTrackPoint(
            latitude = -36.0,
            longitude = 148.0 + time / 1_000_000.0,
            timeEpochMillis = time,
            elevationMeters = elevation,
            elevationSource = RecordedElevationSource.BAROMETER,
        )

        val stats = calculateRecordedRouteStats(
            points = listOf(
                barometerPoint(1L, 100.0),
                barometerPoint(2L, 104.0),
                barometerPoint(3L, null),
                barometerPoint(4L, 108.0),
                barometerPoint(5L, 109.0),
            ),
            recordedDurationMillis = 60_000L,
        )

        assertEquals(9.0, stats.totalAscentMeters, 0.0)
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
    fun calculateRecordedRouteStats_routeOverload_derivesDurationFromPointTimes() {
        val stats = calculateRecordedRouteStats(
            RecordedRoute(
                name = "Import",
                exportedAtEpochMillis = 1_710_000_500_000L,
                recordedDurationMillis = 12_345L,
                points = listOf(
                    RecordedTrackPoint(
                        latitude = -36.0,
                        longitude = 148.0,
                        timeEpochMillis = 1_710_000_300_000L,
                    ),
                    RecordedTrackPoint(
                        latitude = -35.99101688825,
                        longitude = 148.0,
                        timeEpochMillis = 1_710_000_000_000L,
                    ),
                ),
            ),
        )

        assertEquals(299_999L, stats.averagePaceMillisPerKm)
    }

    @Test
    fun derivedDurationMillis_returnsNullWithoutTwoValidTimes() {
        val route = RecordedRoute(
            name = "Import",
            exportedAtEpochMillis = 1_710_000_500_000L,
            recordedDurationMillis = null,
            points = listOf(
                RecordedTrackPoint(latitude = -36.0, longitude = 148.0, timeEpochMillis = 0L),
                RecordedTrackPoint(latitude = -35.9, longitude = 148.0, timeEpochMillis = -5L),
                RecordedTrackPoint(
                    latitude = -35.8,
                    longitude = 148.0,
                    timeEpochMillis = 1_710_000_000_000L,
                ),
            ),
        )

        assertNull(route.derivedDurationMillis())
    }

    @Test
    fun derivedDurationMillis_normalizesZeroUnlessAllowed() {
        val route = RecordedRoute(
            name = "Import",
            exportedAtEpochMillis = 1_710_000_500_000L,
            recordedDurationMillis = null,
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_710_000_000_000L,
                ),
                RecordedTrackPoint(
                    latitude = -35.9,
                    longitude = 148.1,
                    timeEpochMillis = 1_710_000_000_000L,
                ),
            ),
        )

        assertNull(route.derivedDurationMillis())
        assertEquals(0L, route.derivedDurationMillis(allowZeroDuration = true))
    }

    @Test
    fun derivedStartTimeEpochMillis_usesFirstValidPointTime() {
        val route = RecordedRoute(
            name = "Import",
            exportedAtEpochMillis = 1_710_000_500_000L,
            recordedDurationMillis = null,
            points = listOf(
                RecordedTrackPoint(latitude = -36.0, longitude = 148.0, timeEpochMillis = 0L),
                RecordedTrackPoint(
                    latitude = -35.9,
                    longitude = 148.1,
                    timeEpochMillis = 1_710_000_100_000L,
                ),
                RecordedTrackPoint(
                    latitude = -35.8,
                    longitude = 148.2,
                    timeEpochMillis = 1_710_000_050_000L,
                ),
            ),
        )

        assertEquals(1_710_000_100_000L, route.derivedStartTimeEpochMillis())
    }

    @Test
    fun deriveRecordedRouteBounds_returnsExtentForRoutePoints() {
        val bounds = deriveRecordedRouteBounds(
            listOf(
                RecordedTrackPoint(latitude = -36.4, longitude = 148.2, timeEpochMillis = 1L),
                RecordedTrackPoint(latitude = -35.8, longitude = 147.9, timeEpochMillis = 2L),
                RecordedTrackPoint(latitude = -36.1, longitude = 148.7, timeEpochMillis = 3L),
            ),
        )

        assertNotNull(bounds)
        assertEquals(
            LatLngBounds.from(-35.8, 148.7, -36.4, 147.9),
            bounds,
        )
    }

    @Test
    fun formatAveragePaceMillisPerKm_usesPlaceholderWhenMissing() {
        assertEquals("--:--", formatAveragePaceMillisPerKm(null))
        assertEquals("05:30", formatAveragePaceMillisPerKm(330_000L))
    }
}
