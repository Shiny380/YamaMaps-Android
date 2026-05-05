package com.dmcdev.yama.record

import com.dmcdev.yama.draw.formatMeasurementDistance
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sqrt

data class RecordedRouteStats(
    val totalDistanceMeters: Double,
    val totalAscentMeters: Double,
    val totalDescentMeters: Double,
    val averagePaceMillisPerKm: Long?,
)

fun calculateRecordedRouteStats(route: RecordedRoute): RecordedRouteStats =
    calculateRecordedRouteStats(
        points = route.points,
        recordedDurationMillis = route.derivedDurationMillis(),
    )

fun calculateRecordedRouteDistanceMeters(points: List<RecordedTrackPoint>): Double =
    points.zipWithNext().sumOf { (start, end) -> distanceMeters(start, end) }

fun calculateRecordedRouteStats(
    points: List<RecordedTrackPoint>,
    recordedDurationMillis: Long?,
): RecordedRouteStats {
    val totalDistanceMeters = calculateRecordedRouteDistanceMeters(points)
    val (totalAscentMeters, totalDescentMeters) = calculateElevationChangeMeters(points)
    val averagePaceMillisPerKm = calculateAveragePaceMillisPerKm(
        totalDistanceMeters = totalDistanceMeters,
        recordedDurationMillis = recordedDurationMillis,
    )
    return RecordedRouteStats(
        totalDistanceMeters = totalDistanceMeters,
        totalAscentMeters = totalAscentMeters,
        totalDescentMeters = totalDescentMeters,
        averagePaceMillisPerKm = averagePaceMillisPerKm,
    )
}

fun formatSavedRouteDurationMillis(durationMillis: Long?): String =
    durationMillis?.let(::formatRecordedDurationMillis) ?: "--:--"

fun formatRecordedRouteDistance(points: List<RecordedTrackPoint>): String =
    formatMeasurementDistance(calculateRecordedRouteDistanceMeters(points))

fun formatRecordedRouteElevationMeters(elevationMeters: Double): String =
    formatMeasurementDistance(elevationMeters)

fun formatAveragePaceMillisPerKm(averagePaceMillisPerKm: Long?): String =
    averagePaceMillisPerKm?.let(::formatRecordedDurationMillis) ?: "--:--"

private fun calculateElevationChangeMeters(points: List<RecordedTrackPoint>): Pair<Double, Double> {
    var ascentMeters = 0.0
    var descentMeters = 0.0
    points.zipWithNext().forEach { (start, end) ->
        val startElevation = start.elevationMeters ?: return@forEach
        val endElevation = end.elevationMeters ?: return@forEach
        val delta = endElevation - startElevation
        when {
            delta > 0.0 -> ascentMeters += delta
            delta < 0.0 -> descentMeters += -delta
        }
    }
    return ascentMeters to descentMeters
}

private fun calculateAveragePaceMillisPerKm(
    totalDistanceMeters: Double,
    recordedDurationMillis: Long?,
): Long? {
    val durationMillis = recordedDurationMillis ?: return null
    if (totalDistanceMeters <= 0.0) return null
    val distanceKilometers = totalDistanceMeters / 1_000.0
    val paceMillisPerKm = durationMillis / distanceKilometers
    return max(0L, paceMillisPerKm.toLong())
}

private fun distanceMeters(first: RecordedTrackPoint, second: RecordedTrackPoint): Double {
    val latitudeMeters = (second.latitude - first.latitude) * 111_320.0
    val avgLatitudeRadians = Math.toRadians((first.latitude + second.latitude) / 2.0)
    val longitudeMeters =
        (second.longitude - first.longitude) * 111_320.0 * cos(avgLatitudeRadians)

    return sqrt(
        latitudeMeters * latitudeMeters + longitudeMeters * longitudeMeters
    )
}
