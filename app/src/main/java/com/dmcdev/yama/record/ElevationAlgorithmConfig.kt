package com.dmcdev.yama.record

internal data class ElevationFilterConfig(
    val medianWindowSize: Int,
    val timeConstantNanos: Long,
    val spikeDeviationFloorMeters: Double,
) {
    init {
        require(medianWindowSize > 0)
        require(timeConstantNanos > 0L)
        require(spikeDeviationFloorMeters > 0.0)
    }
}

internal object ElevationAlgorithmConfig {
    val GPS_FILTER = ElevationFilterConfig(
        medianWindowSize = 7,
        timeConstantNanos = 6_000_000_000L,
        spikeDeviationFloorMeters = 5.0,
    )
    val BAROMETER_FILTER = ElevationFilterConfig(
        medianWindowSize = 7,
        timeConstantNanos = 6_000_000_000L,
        spikeDeviationFloorMeters = 3.0,
    )

    const val GPS_MAX_VERTICAL_ACCURACY_METERS = 30.0
    const val GPS_GAIN_REVERSAL_METERS = 8.0
    const val GPS_CALIBRATION_MAX_VERTICAL_ACCURACY_METERS = 5.0
    const val DEM_GPS_CALIBRATION_OVERRIDE_DIFFERENCE_METERS = 20.0

    const val BAROMETER_STARTUP_STABILITY_DURATION_NANOS = 3_000_000_000L
    const val BAROMETER_MAX_STARTUP_VARIATION_METERS = 2.0
    const val BAROMETER_MAX_SAMPLE_AGE_NANOS = 5_000_000_000L
    const val BAROMETER_STARTUP_TIMEOUT_NANOS = 5_000_000_000L
    const val BAROMETER_GAIN_REVERSAL_METERS = 2.0
    const val NANOS_PER_MILLISECOND = 1_000_000L
}
