package com.dmcdev.yama.record

import org.junit.Assert.assertEquals
import org.junit.Test

class ElevationGainAccumulatorTest {
    @Test
    fun add_ignoresSubThresholdOscillation() {
        val stats = calculateRecordedRouteStats(
            points = barometerPoints(100.0, 101.0, 99.0, 101.0, 100.0),
            recordedDurationMillis = 60_000L,
        )

        assertEquals(0.0, stats.totalAscentMeters, 0.0)
        assertEquals(0.0, stats.totalDescentMeters, 0.0)
    }

    @Test
    fun add_commitsExcursionAndConfirmedReversal() {
        val stats = calculateRecordedRouteStats(
            points = barometerPoints(100.0, 104.0, 107.0, 106.0, 103.0),
            recordedDurationMillis = 60_000L,
        )

        assertEquals(7.0, stats.totalAscentMeters, 0.0)
        assertEquals(4.0, stats.totalDescentMeters, 0.0)
    }

    private fun barometerPoints(vararg elevations: Double): List<RecordedTrackPoint> =
        elevations.mapIndexed { index, elevation ->
            RecordedTrackPoint(
                latitude = -36.0,
                longitude = 148.0 + index,
                timeEpochMillis = index.toLong(),
                elevationMeters = elevation,
                elevationSource = RecordedElevationSource.BAROMETER,
            )
        }
}
