package com.example.mapapp.record

import android.location.Location

fun Location.toRecordedTrackPoint(): RecordedTrackPoint = RecordedTrackPoint(
    latitude = latitude,
    longitude = longitude,
    timeEpochMillis = time,
    elevationMeters = takeIf(Location::hasAltitude)?.altitude,
    speedMetersPerSecond = takeIf(Location::hasSpeed)?.speed?.toDouble(),
    bearingDegrees = takeIf(Location::hasBearing)?.bearing?.toDouble(),
    horizontalAccuracyMeters = takeIf(Location::hasAccuracy)?.accuracy?.toDouble(),
    verticalAccuracyMeters = takeIf(Location::hasVerticalAccuracy)?.verticalAccuracyMeters?.toDouble(),
)
