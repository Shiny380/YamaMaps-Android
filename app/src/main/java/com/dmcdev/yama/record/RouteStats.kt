package com.dmcdev.yama.record

import com.dmcdev.yama.draw.formatMeasurementDistance
import kotlin.math.max

data class RecordedRouteStats(
    val totalDistanceMeters: Double,
    val totalAscentMeters: Double,
    val totalDescentMeters: Double,
    val averagePaceMillisPerKm: Long?,
)

data class LiveRouteRecordingStats(
    val recordedDurationMillis: Long,
    val routeStats: RecordedRouteStats?,
)

data class RouteRecordingTotals(
    val totalDistanceMeters: Double = 0.0,
    val totalAscentMeters: Double = 0.0,
    val totalDescentMeters: Double = 0.0,
    internal val elevationGainAccumulator: ElevationGainAccumulator = ElevationGainAccumulator(),
)

fun calculateRecordedRouteStats(route: RecordedRoute): RecordedRouteStats =
    calculateRecordedRouteStats(
        points = route.points,
        recordedDurationMillis = route.derivedDurationMillis(),
    )

fun calculateRecordedRouteDistanceMeters(points: List<RecordedTrackPoint>): Double =
    calculateRouteRecordingTotals(points).totalDistanceMeters

internal fun calculateRouteRecordingTotals(
    points: List<RecordedTrackPoint>,
): RouteRecordingTotals =
    points.zipWithNext().fold(RouteRecordingTotals()) { totals, (start, end) ->
        totals.addSegment(start, end)
    }

internal fun RouteRecordingTotals.addSegment(
    start: RecordedTrackPoint,
    end: RecordedTrackPoint,
): RouteRecordingTotals {
    val distanceMeters = totalDistanceMeters + recordedTrackPointDistanceMeters(start, end)
    val source = start.elevationSource?.takeIf { it == end.elevationSource }
    if (source != null) {
        return addFilteredElevationSegment(
            start = start,
            end = end,
            source = source,
            totalDistanceMeters = distanceMeters,
        )
    }

    if (start.elevationSource != null || end.elevationSource != null) {
        return copy(
            totalDistanceMeters = distanceMeters,
            elevationGainAccumulator = ElevationGainAccumulator(),
        )
    }

    val elevationDelta = start.elevationMeters?.let { startElevation ->
        end.elevationMeters?.minus(startElevation)
    }
    return copy(
        totalDistanceMeters = distanceMeters,
        totalAscentMeters = totalAscentMeters + (elevationDelta?.coerceAtLeast(0.0) ?: 0.0),
        totalDescentMeters = totalDescentMeters + (elevationDelta?.let { -it }?.coerceAtLeast(0.0)
            ?: 0.0),
        elevationGainAccumulator = ElevationGainAccumulator(),
    )
}

private fun RouteRecordingTotals.addFilteredElevationSegment(
    start: RecordedTrackPoint,
    end: RecordedTrackPoint,
    source: RecordedElevationSource,
    totalDistanceMeters: Double,
): RouteRecordingTotals {
    val accumulator = elevationGainAccumulator.takeIf { it.source == source }
        ?: ElevationGainAccumulator(source = source).add(start.elevationMeters).accumulator
    val update = accumulator.add(end.elevationMeters)
    return copy(
        totalDistanceMeters = totalDistanceMeters,
        totalAscentMeters = totalAscentMeters + update.ascentMeters,
        totalDescentMeters = totalDescentMeters + update.descentMeters,
        elevationGainAccumulator = update.accumulator,
    )
}

fun calculateLiveRouteRecordingStats(
    hasPoints: Boolean,
    totals: RouteRecordingTotals,
    recordedDurationMillis: Long,
): LiveRouteRecordingStats = LiveRouteRecordingStats(
    recordedDurationMillis = recordedDurationMillis,
    routeStats = totals.takeIf { hasPoints }?.toRecordedRouteStats(
        recordedDurationMillis = recordedDurationMillis,
        minimumPaceDistanceMeters = RouteRecordingCapturePolicy.MINIMUM_LIVE_PACE_DISTANCE_METERS,
    ),
)

fun calculateRecordedRouteStats(
    points: List<RecordedTrackPoint>,
    recordedDurationMillis: Long?,
    minimumPaceDistanceMeters: Double = 0.0,
): RecordedRouteStats {
    return calculateRouteRecordingTotals(points).toRecordedRouteStats(
        recordedDurationMillis = recordedDurationMillis,
        minimumPaceDistanceMeters = minimumPaceDistanceMeters,
    )
}

fun formatSavedRouteDurationMillis(durationMillis: Long?): String =
    durationMillis?.let(::formatRecordedDurationMillis) ?: "--:--"

fun formatRecordedRouteDistanceMeters(distanceMeters: Double): String =
    formatMeasurementDistance(distanceMeters)

fun formatRecordedRouteElevationMeters(elevationMeters: Double): String =
    formatMeasurementDistance(elevationMeters)

fun formatAveragePaceMillisPerKm(averagePaceMillisPerKm: Long?): String =
    averagePaceMillisPerKm?.let(::formatRecordedDurationMillis) ?: "--:--"

private fun RouteRecordingTotals.toRecordedRouteStats(
    recordedDurationMillis: Long?,
    minimumPaceDistanceMeters: Double,
): RecordedRouteStats = RecordedRouteStats(
    totalDistanceMeters = totalDistanceMeters,
    totalAscentMeters = totalAscentMeters,
    totalDescentMeters = totalDescentMeters,
    averagePaceMillisPerKm = if (totalDistanceMeters >= minimumPaceDistanceMeters) {
        calculateAveragePaceMillisPerKm(
            totalDistanceMeters = totalDistanceMeters,
            recordedDurationMillis = recordedDurationMillis,
        )
    } else {
        null
    },
)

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
