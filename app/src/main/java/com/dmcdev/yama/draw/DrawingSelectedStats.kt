package com.dmcdev.yama.draw

import com.dmcdev.yama.elevation.DEFAULT_MAX_ELEVATION_PROFILE_SAMPLES
import com.dmcdev.yama.elevation.ElevationProfile
import com.dmcdev.yama.elevation.ElevationProfileSample
import com.dmcdev.yama.elevation.downsampleElevationProfileSamples
import java.util.Locale
import kotlin.math.max

internal data class DrawingStatItem(
    val label: String,
    val value: String,
    val copyText: String? = null,
)

internal data class DrawingLineElevationStats(
    val totalDistanceMeters: Double,
    val totalAscentMeters: Double,
    val totalDescentMeters: Double,
)

internal enum class DrawingLineElevationFailureReason {
    MissingMap,
    MissingRasterDemSource,
    MajorityQueryFailure,
    NoData,
}

internal data class DrawingLineElevationProfileResult(
    val stats: DrawingLineElevationStats,
    val profile: ElevationProfile?,
    val partialFailureCount: Int,
    val totalSampleCount: Int,
    val failureReason: DrawingLineElevationFailureReason?,
)

internal data class DrawingLineElevationSamplingConfig(
    val minimumSpacingMeters: Double = 10.0,
    val targetSampleCount: Int = 10_000,
    val maxProfileSamples: Int = DEFAULT_MAX_ELEVATION_PROFILE_SAMPLES,
)

internal data class LineElevationSamplePoint(
    val distanceMeters: Double,
    val point: GeoPoint,
)

internal fun buildDrawingBasicStats(drawing: MapDrawing): List<DrawingStatItem> = buildList {
    add(DrawingStatItem(label = "Type", value = drawing.featureType.statsLabel))
    drawing.pointCountStat()?.let(::add)
    drawing.measurementStat()?.let(::add)
    drawing.poiElevationStat()?.let(::add)
    drawing.poiCoordinatesStat()?.let(::add)
}

internal fun sampleLineElevationPoints(
    drawing: MapDrawing,
    samplingConfig: DrawingLineElevationSamplingConfig = DrawingLineElevationSamplingConfig(),
): List<LineElevationSamplePoint> {
    require(samplingConfig.targetSampleCount > 0) { "targetSampleCount must be greater than 0." }
    require(samplingConfig.minimumSpacingMeters > 0.0) {
        "minimumSpacingMeters must be greater than 0."
    }

    if (drawing.featureType != DrawingFeatureType.LINE) {
        return emptyList()
    }

    val points = drawing.points
    if (points.size < 2) {
        return emptyList()
    }

    val segmentLengths =
        points.zipWithNext().map { (start, end) -> segmentDistanceMeters(start, end) }
    val totalDistanceMeters = segmentLengths.sum()
    if (totalDistanceMeters <= 0.0) {
        return listOf(
            LineElevationSamplePoint(distanceMeters = 0.0, point = points.first()),
            LineElevationSamplePoint(distanceMeters = 0.0, point = points.last()),
        )
    }

    val spacingMeters = max(
        samplingConfig.minimumSpacingMeters,
        totalDistanceMeters / samplingConfig.targetSampleCount.toDouble(),
    )
    val targetDistances = buildSampleDistanceList(
        totalDistanceMeters = totalDistanceMeters,
        spacingMeters = spacingMeters,
    )

    val samples = ArrayList<LineElevationSamplePoint>(targetDistances.size)
    var segmentIndex = 0
    var distanceAtSegmentStart = 0.0
    targetDistances.forEach { targetDistance ->
        while (
            segmentIndex < segmentLengths.lastIndex &&
            distanceAtSegmentStart + segmentLengths[segmentIndex] < targetDistance
        ) {
            distanceAtSegmentStart += segmentLengths[segmentIndex]
            segmentIndex += 1
        }

        val segmentStart = points[segmentIndex]
        val segmentEnd = points[segmentIndex + 1]
        val segmentLength = segmentLengths[segmentIndex]
        val distanceIntoSegment = (targetDistance - distanceAtSegmentStart).coerceAtLeast(0.0)
        val interpolationFraction = if (segmentLength <= 0.0) {
            0.0
        } else {
            (distanceIntoSegment / segmentLength).coerceIn(0.0, 1.0)
        }
        samples += LineElevationSamplePoint(
            distanceMeters = targetDistance,
            point = interpolateGeoPoint(
                start = segmentStart,
                end = segmentEnd,
                fraction = interpolationFraction,
            ),
        )
    }

    return samples
}

internal fun buildDrawingLineElevationProfile(
    drawing: MapDrawing,
    queryElevationMeters: (GeoPoint) -> Double?,
    samplingConfig: DrawingLineElevationSamplingConfig = DrawingLineElevationSamplingConfig(),
): DrawingLineElevationProfileResult {
    require(samplingConfig.maxProfileSamples >= 2) { "maxProfileSamples must be at least 2." }

    val samplePoints = sampleLineElevationPoints(
        drawing = drawing,
        samplingConfig = samplingConfig,
    )
    val totalDistanceMeters =
        drawing.measurements.lineDistanceMeters ?: samplePoints.lastOrNull()?.distanceMeters ?: 0.0
    if (samplePoints.isEmpty()) {
        return failedLineElevationProfileResult(
            totalDistanceMeters = totalDistanceMeters,
            partialFailureCount = 0,
            totalSampleCount = 0,
            failureReason = DrawingLineElevationFailureReason.NoData,
        )
    }

    var failedSampleCount = 0
    val validSamples = buildList {
        samplePoints.forEach { samplePoint ->
            val elevationMeters = queryElevationMeters(samplePoint.point)
            if (elevationMeters == null) {
                failedSampleCount += 1
            } else {
                add(
                    ElevationProfileSample(
                        distanceMeters = samplePoint.distanceMeters,
                        elevationMeters = elevationMeters,
                    )
                )
            }
        }
    }

    val totalSampleCount = samplePoints.size
    val majorityFailure = failedSampleCount > totalSampleCount / 2
    if (majorityFailure) {
        return failedLineElevationProfileResult(
            totalDistanceMeters = totalDistanceMeters,
            partialFailureCount = failedSampleCount,
            totalSampleCount = totalSampleCount,
            failureReason = DrawingLineElevationFailureReason.MajorityQueryFailure,
        )
    }

    if (validSamples.size < 2) {
        return failedLineElevationProfileResult(
            totalDistanceMeters = totalDistanceMeters,
            partialFailureCount = failedSampleCount,
            totalSampleCount = totalSampleCount,
            failureReason = DrawingLineElevationFailureReason.NoData,
        )
    }

    val (totalAscentMeters, totalDescentMeters) = calculateElevationChangeMeters(validSamples)
    return DrawingLineElevationProfileResult(
        stats = DrawingLineElevationStats(
            totalDistanceMeters = totalDistanceMeters,
            totalAscentMeters = totalAscentMeters,
            totalDescentMeters = totalDescentMeters,
        ),
        profile = ElevationProfile(
            samples = downsampleElevationProfileSamples(
                samples = validSamples,
                maxSamples = samplingConfig.maxProfileSamples,
            ),
        ),
        partialFailureCount = failedSampleCount,
        totalSampleCount = totalSampleCount,
        failureReason = null,
    )
}

internal val DrawingFeatureType.statsLabel: String
    get() = when (this) {
        DrawingFeatureType.POI -> "POI"
        DrawingFeatureType.LINE -> "Line"
        DrawingFeatureType.POLYGON -> "Polygon"
        DrawingFeatureType.RECTANGLE -> "Rectangle"
        DrawingFeatureType.ELLIPSE -> "Ellipse"
    }

internal fun MapDrawing.pointCountStat(): DrawingStatItem? =
    when (featureType) {
        DrawingFeatureType.LINE,
        DrawingFeatureType.POLYGON -> DrawingStatItem(
            label = "Points",
            value = points.size.toString(),
        )

        DrawingFeatureType.POI,
        DrawingFeatureType.RECTANGLE,
        DrawingFeatureType.ELLIPSE -> null
    }

internal fun MapDrawing.measurementStat(): DrawingStatItem? = when (featureType) {
    DrawingFeatureType.POI -> null
    DrawingFeatureType.LINE -> measurements.lineDistanceMeters?.let { meters ->
        DrawingStatItem(
            label = "Distance",
            value = formatMeasurementDistance(meters),
        )
    }

    DrawingFeatureType.POLYGON,
    DrawingFeatureType.RECTANGLE,
    DrawingFeatureType.ELLIPSE -> measurements.perimeterMeters?.let { meters ->
        DrawingStatItem(
            label = "Perimeter",
            value = formatMeasurementDistance(meters),
        )
    }
}

internal fun MapDrawing.poiCoordinatesStat(): DrawingStatItem? {
    if (featureType != DrawingFeatureType.POI) {
        return null
    }

    val point = points.firstOrNull() ?: return null
    val coordinates = String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude)
    return DrawingStatItem(
        label = "Lat/Lng",
        value = coordinates,
        copyText = coordinates,
    )
}

internal fun MapDrawing.poiElevationStat(): DrawingStatItem? {
    if (featureType != DrawingFeatureType.POI) {
        return null
    }

    return DrawingStatItem(
        label = "Elevation",
        value = measurements.poiElevationMeters?.let(::formatMeasurementElevation) ?: "--",
    )
}

private fun failedLineElevationProfileResult(
    totalDistanceMeters: Double,
    partialFailureCount: Int,
    totalSampleCount: Int,
    failureReason: DrawingLineElevationFailureReason,
): DrawingLineElevationProfileResult = DrawingLineElevationProfileResult(
    stats = zeroLineElevationStats(totalDistanceMeters),
    profile = null,
    partialFailureCount = partialFailureCount,
    totalSampleCount = totalSampleCount,
    failureReason = failureReason,
)

private fun zeroLineElevationStats(
    totalDistanceMeters: Double,
): DrawingLineElevationStats = DrawingLineElevationStats(
    totalDistanceMeters = totalDistanceMeters,
    totalAscentMeters = 0.0,
    totalDescentMeters = 0.0,
)

private fun buildSampleDistanceList(
    totalDistanceMeters: Double,
    spacingMeters: Double,
): List<Double> {
    val distances = mutableListOf(0.0)
    var nextDistance = spacingMeters
    while (nextDistance < totalDistanceMeters) {
        distances += nextDistance
        nextDistance += spacingMeters
    }
    if (distances.last() != totalDistanceMeters) {
        distances += totalDistanceMeters
    }
    return distances
}

private fun interpolateGeoPoint(
    start: GeoPoint,
    end: GeoPoint,
    fraction: Double,
): GeoPoint = GeoPoint(
    latitude = start.latitude + ((end.latitude - start.latitude) * fraction),
    longitude = start.longitude + ((end.longitude - start.longitude) * fraction),
)

private fun calculateElevationChangeMeters(
    samples: List<ElevationProfileSample>,
): Pair<Double, Double> {
    var ascentMeters = 0.0
    var descentMeters = 0.0
    samples.zipWithNext().forEach { (start, end) ->
        val delta = end.elevationMeters - start.elevationMeters
        when {
            delta > 0.0 -> ascentMeters += delta
            delta < 0.0 -> descentMeters += -delta
        }
    }
    return ascentMeters to descentMeters
}
