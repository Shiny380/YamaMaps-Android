package com.dmcdev.yama.record

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val EARTH_RADIUS_METERS = 6_371_000.0

object RouteRecordingCapturePolicy {
    internal const val MAX_HORIZONTAL_ACCURACY_METERS = 100.0
    private const val MIN_POINT_INTERVAL_MILLIS = 1_000L
    private const val MIN_POINT_DISTANCE_METERS = 3.0
    internal const val MINIMUM_LIVE_PACE_DISTANCE_METERS = 50.0
    private const val MAX_POINT_AGE_MILLIS = 15_000L

    fun shouldRecordPoint(
        previousPoint: RecordedTrackPoint?,
        candidatePoint: RecordedTrackPoint,
        nowEpochMillis: Long,
    ): Boolean {
        if (!candidatePoint.latitude.isFinite() || !candidatePoint.longitude.isFinite()) {
            return false
        }
        if (candidatePoint.timeEpochMillis <= 0L) {
            return false
        }
        if (candidatePoint.timeEpochMillis < nowEpochMillis - MAX_POINT_AGE_MILLIS) {
            return false
        }
        val accuracy = candidatePoint.horizontalAccuracyMeters
        if (accuracy != null && (!accuracy.isFinite() || accuracy > MAX_HORIZONTAL_ACCURACY_METERS)) {
            return false
        }
        previousPoint ?: return true

        val timeDeltaMillis = candidatePoint.timeEpochMillis - previousPoint.timeEpochMillis
        if (timeDeltaMillis <= 0L) {
            return false
        }

        val distanceMeters = distanceMeters(previousPoint, candidatePoint)
        return !(distanceMeters < MIN_POINT_DISTANCE_METERS &&
                timeDeltaMillis < MIN_POINT_INTERVAL_MILLIS)
    }

    internal fun distanceMeters(
        start: RecordedTrackPoint,
        end: RecordedTrackPoint,
    ): Double {
        val dLat = Math.toRadians(end.latitude - start.latitude)
        val dLon = Math.toRadians(end.longitude - start.longitude)
        val startLat = Math.toRadians(start.latitude)
        val endLat = Math.toRadians(end.latitude)

        val a = sin(dLat / 2.0).pow(2.0) +
                cos(startLat) * cos(endLat) * sin(dLon / 2.0).pow(2.0)
        val c = 2.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_METERS * c
    }
}
