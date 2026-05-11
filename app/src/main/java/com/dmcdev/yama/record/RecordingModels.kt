package com.dmcdev.yama.record

enum class RouteRecordingStatus {
    IDLE,
    RECORDING,
    PAUSED,
}

enum class RouteRecordingInterruptionReason {
    PERMISSION_LOST,
    NOTIFICATION_PERMISSION_REQUIRED,
    LOCATION_UNAVAILABLE,
    PROVIDER_INTERRUPTED,
    PROVIDER_CALLBACK_FAILED,
    LOCATION_REQUEST_FAILED,
}

data class RegionBoundsSnapshot(
    val north: Double,
    val east: Double,
    val south: Double,
    val west: Double,
)

data class RecordingRegionMetadata(
    val regionId: String?,
    val regionName: String?,
    val regionSlug: String?,
    val source: String,
    val mapOpenKey: String? = null,
    val bounds: RegionBoundsSnapshot? = null,
)

data class RecordedTrackPoint(
    val latitude: Double,
    val longitude: Double,
    val timeEpochMillis: Long,
    val elevationMeters: Double? = null,
    val speedMetersPerSecond: Double? = null,
    val bearingDegrees: Double? = null,
    val horizontalAccuracyMeters: Double? = null,
    val verticalAccuracyMeters: Double? = null,
)

data class RecordedRoute(
    val name: String,
    val exportedAtEpochMillis: Long,
    val recordedDurationMillis: Long?,
    val points: List<RecordedTrackPoint>,
    val regionMetadata: RecordingRegionMetadata? = null,
    val notes: String = "",
)

data class SavedRouteRecording(
    val id: String,
    val name: String,
    val savedAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val backingFile: java.io.File,
    val regionMetadata: RecordingRegionMetadata,
    val notes: String = "",
)
