package com.dmcdev.yama.elevation

data class ElevationProfileSample(
    val distanceMeters: Double,
    val elevationMeters: Double,
)

data class ElevationProfile(
    val samples: List<ElevationProfileSample>,
)

internal const val DEFAULT_MAX_ELEVATION_PROFILE_SAMPLES = 200

internal fun downsampleElevationProfileSamples(
    samples: List<ElevationProfileSample>,
    maxSamples: Int,
): List<ElevationProfileSample> {
    require(maxSamples >= 2) { "maxSamples must be at least 2" }

    if (samples.size <= maxSamples) {
        return samples
    }

    val lastIndex = samples.lastIndex
    val step = lastIndex.toDouble() / (maxSamples - 1).toDouble()
    val selectedIndices = linkedSetOf(0, lastIndex)
    for (sampleIndex in 1 until maxSamples - 1) {
        selectedIndices += (sampleIndex * step).toInt()
    }
    return selectedIndices
        .sorted()
        .map(samples::get)
}
