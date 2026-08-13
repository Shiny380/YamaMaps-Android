package com.dmcdev.yama.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteRecordingCapturePolicyTest {
    @Test
    fun capturePolicyKeepsValidPointsAndDropsBadOnes() {
        val previous = RecordedTrackPoint(
            latitude = -36.0,
            longitude = 148.0,
            timeEpochMillis = 1_000L,
            horizontalAccuracyMeters = 5.0,
        )

        assertTrue(
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = previous,
                candidatePoint = RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0002,
                    timeEpochMillis = 3_000L,
                    horizontalAccuracyMeters = 8.0,
                ),
                nowEpochMillis = 5_000L,
            )
        )
        assertFalse(
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = previous,
                candidatePoint = RecordedTrackPoint(
                    latitude = Double.NaN,
                    longitude = 148.1,
                    timeEpochMillis = 3_000L,
                ),
                nowEpochMillis = 5_000L,
            )
        )
        assertFalse(
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = previous,
                candidatePoint = RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_200L,
                    horizontalAccuracyMeters = 4.0,
                ),
                nowEpochMillis = 5_000L,
            )
        )
        assertFalse(
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = previous,
                candidatePoint = RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0002,
                    timeEpochMillis = 3_000L,
                    horizontalAccuracyMeters = 120.0,
                ),
                nowEpochMillis = 5_000L,
            )
        )
    }

    @Test
    fun capturePolicyAcceptsAccuracyUpTo100Meters() {
        assertTrue(
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = null,
                candidatePoint = RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_000L,
                    horizontalAccuracyMeters = 75.0,
                ),
                nowEpochMillis = 2_000L,
            )
        )
        assertTrue(
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = null,
                candidatePoint = RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_000L,
                    horizontalAccuracyMeters = 100.0,
                ),
                nowEpochMillis = 2_000L,
            )
        )
        assertFalse(
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = null,
                candidatePoint = RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_000L,
                    horizontalAccuracyMeters = 100.1,
                ),
                nowEpochMillis = 2_000L,
            )
        )
    }

    @Test
    fun capturePolicyRejectsStaleAndDuplicateishPoints() {
        val previous = RecordedTrackPoint(
            latitude = -36.0,
            longitude = 148.0,
            timeEpochMillis = 2_000L,
            horizontalAccuracyMeters = 3.0,
        )

        assertFalse(
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = previous,
                candidatePoint = previous.copy(timeEpochMillis = 2_000L),
                nowEpochMillis = 3_000L,
            )
        )
        assertFalse(
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = previous,
                candidatePoint = previous.copy(
                    longitude = 148.000001,
                    timeEpochMillis = 2_500L,
                ),
                nowEpochMillis = 3_000L,
            )
        )
        assertTrue(
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = previous,
                candidatePoint = previous.copy(
                    longitude = 148.000001,
                    timeEpochMillis = 3_500L,
                ),
                nowEpochMillis = 4_000L,
            )
        )
    }

    @Test
    fun capturePolicyRejectsStalePointTimestamp() {
        assertFalse(
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = null,
                candidatePoint = RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_000L,
                ),
                nowEpochMillis = 20_000L,
            )
        )
    }

    @Test
    fun distanceMetersIsStableForNearbyPoints() {
        val start = RecordedTrackPoint(
            latitude = -36.0,
            longitude = 148.0,
            timeEpochMillis = 1_000L,
        )
        val end = RecordedTrackPoint(
            latitude = -36.0,
            longitude = 148.0002,
            timeEpochMillis = 2_000L,
        )

        assertEquals(17.99, RouteRecordingCapturePolicy.distanceMeters(start, end), 0.2)
    }
}
