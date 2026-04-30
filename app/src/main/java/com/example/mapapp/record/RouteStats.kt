package com.example.mapapp.record

import com.example.mapapp.draw.formatMeasurementDistance
import kotlin.math.cos
import kotlin.math.sqrt

fun calculateRecordedRouteDistanceMeters(points: List<RecordedTrackPoint>): Double =
    points.zipWithNext().sumOf { (start, end) -> distanceMeters(start, end) }

fun formatSavedRouteDurationMillis(durationMillis: Long?): String =
    durationMillis?.let(::formatRecordedDurationMillis) ?: "--:--"

fun formatRecordedRouteDistance(points: List<RecordedTrackPoint>): String =
    formatMeasurementDistance(calculateRecordedRouteDistanceMeters(points))

private fun distanceMeters(first: RecordedTrackPoint, second: RecordedTrackPoint): Double {
    val latitudeMeters = (second.latitude - first.latitude) * 111_320.0
    val avgLatitudeRadians = Math.toRadians((first.latitude + second.latitude) / 2.0)
    val longitudeMeters =
        (second.longitude - first.longitude) * 111_320.0 * cos(avgLatitudeRadians)

    return sqrt(
        latitudeMeters * latitudeMeters + longitudeMeters * longitudeMeters
    )
}
