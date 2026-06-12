package com.dmcdev.yama.draw

import android.location.Location
import kotlin.math.cos
import kotlin.math.hypot

internal data class LineTrackingResult(
    val closestPoint: GeoPoint,
    val distanceToStartMeters: Double,
    val distanceToEndMeters: Double,
)

internal fun calculateLineTrackingResult(
    drawing: MapDrawing,
    location: Location,
): LineTrackingResult? = calculateLineTrackingResult(
    drawing = drawing,
    location = GeoPoint(
        latitude = location.latitude,
        longitude = location.longitude,
    ),
)

internal fun calculateLineTrackingResult(
    drawing: MapDrawing,
    location: GeoPoint,
): LineTrackingResult? {
    if (drawing.featureType != DrawingFeatureType.LINE) {
        return null
    }

    val points = drawing.points
    if (points.size < 2) {
        return null
    }

    val origin = points.first()
    val localPoints = points.map { point -> lineTrackingLocalPoint(origin, point) }
    val userLocalPoint = lineTrackingLocalPoint(origin, location)
    val segmentLengths = localPoints.zipWithNext().map { (start, end) ->
        hypot(end.xMeters - start.xMeters, end.yMeters - start.yMeters)
    }
    val cumulativeDistances = buildList(points.size) {
        add(0.0)
        segmentLengths.fold(0.0) { total, length ->
            val updatedTotal = total + length
            add(updatedTotal)
            updatedTotal
        }
    }
    val totalDistance = cumulativeDistances.last()

    return localPoints.zipWithNext().mapIndexedNotNull { index, (start, end) ->
        val projection = projectPointOntoSegment(
            point = userLocalPoint,
            segmentStart = start,
            segmentEnd = end,
        )
        val distanceToClosestPoint = hypot(
            userLocalPoint.xMeters - projection.point.xMeters,
            userLocalPoint.yMeters - projection.point.yMeters,
        )
        val distanceAlongLine = cumulativeDistances[index] + (segmentLengths[index] * projection.t)
        LineTrackingCandidate(
            distanceToClosestPointMeters = distanceToClosestPoint,
            result = LineTrackingResult(
                closestPoint = interpolateGeoPoint(
                    start = points[index],
                    end = points[index + 1],
                    t = projection.t,
                ),
                distanceToStartMeters = distanceToClosestPoint + distanceAlongLine,
                distanceToEndMeters = distanceToClosestPoint + (totalDistance - distanceAlongLine),
            ),
        )
    }.minByOrNull(LineTrackingCandidate::distanceToClosestPointMeters)?.result
}

private data class LineTrackingLocalPoint(
    val xMeters: Double,
    val yMeters: Double,
)

private data class LineTrackingCandidate(
    val distanceToClosestPointMeters: Double,
    val result: LineTrackingResult,
)

private data class SegmentProjection(
    val point: LineTrackingLocalPoint,
    val t: Double,
)

private fun lineTrackingLocalPoint(origin: GeoPoint, point: GeoPoint): LineTrackingLocalPoint {
    val avgLatitudeRadians = Math.toRadians((origin.latitude + point.latitude) / 2.0)
    return LineTrackingLocalPoint(
        xMeters = (point.longitude - origin.longitude) * 111_320.0 * cos(avgLatitudeRadians),
        yMeters = (point.latitude - origin.latitude) * 111_320.0,
    )
}

private fun projectPointOntoSegment(
    point: LineTrackingLocalPoint,
    segmentStart: LineTrackingLocalPoint,
    segmentEnd: LineTrackingLocalPoint,
): SegmentProjection {
    val dx = segmentEnd.xMeters - segmentStart.xMeters
    val dy = segmentEnd.yMeters - segmentStart.yMeters
    if (dx == 0.0 && dy == 0.0) {
        return SegmentProjection(point = segmentStart, t = 0.0)
    }

    val t = (
            ((point.xMeters - segmentStart.xMeters) * dx) +
                    ((point.yMeters - segmentStart.yMeters) * dy)
            ) / ((dx * dx) + (dy * dy))
    val clampedT = t.coerceIn(0.0, 1.0)
    return SegmentProjection(
        point = LineTrackingLocalPoint(
            xMeters = segmentStart.xMeters + (clampedT * dx),
            yMeters = segmentStart.yMeters + (clampedT * dy),
        ),
        t = clampedT,
    )
}

private fun interpolateGeoPoint(start: GeoPoint, end: GeoPoint, t: Double): GeoPoint = GeoPoint(
    latitude = start.latitude + ((end.latitude - start.latitude) * t),
    longitude = start.longitude + ((end.longitude - start.longitude) * t),
)
