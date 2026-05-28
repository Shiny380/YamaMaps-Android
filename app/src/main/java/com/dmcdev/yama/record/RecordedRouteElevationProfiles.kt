package com.dmcdev.yama.record

import com.dmcdev.yama.elevation.DEFAULT_MAX_ELEVATION_PROFILE_SAMPLES
import com.dmcdev.yama.elevation.ElevationProfile
import com.dmcdev.yama.elevation.ElevationProfileSample
import com.dmcdev.yama.elevation.downsampleElevationProfileSamples

fun deriveRecordedRouteElevationProfile(
    points: List<RecordedTrackPoint>,
    maxSamples: Int = DEFAULT_MAX_ELEVATION_PROFILE_SAMPLES,
): ElevationProfile? {
    require(maxSamples >= 2) { "maxSamples must be at least 2" }

    if (points.size < 2) {
        return null
    }

    var cumulativeDistanceMeters = 0.0
    var previousPoint: RecordedTrackPoint? = null
    val samples = buildList {
        points.forEach { point ->
            previousPoint?.let { previous ->
                cumulativeDistanceMeters += recordedTrackPointDistanceMeters(previous, point)
            }
            val elevationMeters = point.elevationMeters
            if (elevationMeters != null) {
                add(
                    ElevationProfileSample(
                        distanceMeters = cumulativeDistanceMeters,
                        elevationMeters = elevationMeters,
                    )
                )
            }
            previousPoint = point
        }
    }

    if (samples.size < 2) {
        return null
    }

    return ElevationProfile(
        samples = downsampleElevationProfileSamples(samples, maxSamples),
    )
}
