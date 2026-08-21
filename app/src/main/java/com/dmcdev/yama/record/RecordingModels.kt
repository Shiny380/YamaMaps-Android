package com.dmcdev.yama.record

enum class RouteRecordingStatus {
    IDLE,
    RECORDING,
    PAUSED,
}

enum class RouteRecordingInterruptionReason {
    PERMISSION_LOST,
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

enum class RecordedElevationSource(val gpxValue: String) {
    GPS_FALLBACK("gps_fallback"),
    BAROMETER("barometer"),
    ;

    companion object {
        fun fromGpxValue(value: String?): RecordedElevationSource? =
            entries.firstOrNull { it.gpxValue == value }
    }
}

enum class BarometricCalibrationSource(val gpxValue: String) {
    DEM("dem"),
    GPS("gps"),
    ;

    companion object {
        fun fromGpxValue(value: String?): BarometricCalibrationSource? =
            entries.firstOrNull { it.gpxValue == value }
    }
}

data class BarometricCalibration(
    val source: BarometricCalibrationSource,
    val absoluteBaselineMeters: Double,
    val firstBarometerRelativeMeters: Double,
)

enum class RecordingElevationStatus {
    NOT_STARTED,
    WAITING_FOR_BAROMETER,
    BAROMETER_UNCALIBRATED,
    BAROMETER_DEM,
    BAROMETER_GPS,
    GPS_FALLBACK_SENSOR_UNAVAILABLE,
    GPS_FALLBACK_STARTUP_TIMEOUT,
    BAROMETER_UNAVAILABLE,
}

data class RecordedTrackPoint(
    val latitude: Double,
    val longitude: Double,
    val timeEpochMillis: Long,
    val elapsedRealtimeNanos: Long? = null,
    val elevationMeters: Double? = null,
    val rawGpsElevationMeters: Double? = null,
    val barometerRelativeAltitudeMeters: Double? = null,
    val barometerFilteredRelativeAltitudeMeters: Double? = null,
    val elevationSource: RecordedElevationSource? = null,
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
    val barometricCalibration: BarometricCalibration? = null,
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
