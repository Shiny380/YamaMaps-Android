package com.dmcdev.yama.record

import kotlin.math.cos
import kotlin.math.sqrt

internal fun recordedTrackPointDistanceMeters(
    first: RecordedTrackPoint,
    second: RecordedTrackPoint,
): Double {
    val latitudeMeters = (second.latitude - first.latitude) * 111_320.0
    val avgLatitudeRadians = Math.toRadians((first.latitude + second.latitude) / 2.0)
    val longitudeMeters =
        (second.longitude - first.longitude) * 111_320.0 * cos(avgLatitudeRadians)

    return sqrt(
        latitudeMeters * latitudeMeters + longitudeMeters * longitudeMeters
    )
}
