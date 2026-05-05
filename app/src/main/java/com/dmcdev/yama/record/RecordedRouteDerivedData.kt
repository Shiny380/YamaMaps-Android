package com.dmcdev.yama.record

import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds

fun RecordedRoute.derivedStartTimeEpochMillis(): Long? =
    deriveRecordedRouteStartTimeEpochMillis(points)

fun RecordedRoute.derivedDurationMillis(
    allowZeroDuration: Boolean = false,
): Long? = deriveRecordedRouteDurationMillis(
    points = points,
    allowZeroDuration = allowZeroDuration,
)

fun RecordedRoute.derivedBounds(): LatLngBounds? = deriveRecordedRouteBounds(points)

fun deriveRecordedRouteStartTimeEpochMillis(points: List<RecordedTrackPoint>): Long? =
    points.firstOrNull(::hasValidTrackTime)?.timeEpochMillis

fun deriveRecordedRouteDurationMillis(
    points: List<RecordedTrackPoint>,
    allowZeroDuration: Boolean = false,
): Long? {
    val validTimes = points.map(RecordedTrackPoint::timeEpochMillis).filter(::isValidTrackTime)
    if (validTimes.size < 2) {
        return null
    }
    val durationMillis = validTimes.max() - validTimes.min()
    if (durationMillis < 0L) {
        return null
    }
    if (durationMillis == 0L && !allowZeroDuration) {
        return null
    }
    return durationMillis
}

fun deriveRecordedRouteBounds(points: List<RecordedTrackPoint>): LatLngBounds? {
    if (points.isEmpty() || points.any { !it.latitude.isFinite() || !it.longitude.isFinite() }) {
        return null
    }
    val vertices = points.map { point -> LatLng(point.latitude, point.longitude) }
    return LatLngBounds.from(
        latNorth = vertices.maxOf { it.latitude },
        lonEast = vertices.maxOf { it.longitude },
        latSouth = vertices.minOf { it.latitude },
        lonWest = vertices.minOf { it.longitude },
    )
}

private fun hasValidTrackTime(point: RecordedTrackPoint): Boolean =
    isValidTrackTime(point.timeEpochMillis)

private fun isValidTrackTime(timeEpochMillis: Long): Boolean = timeEpochMillis > 0L
