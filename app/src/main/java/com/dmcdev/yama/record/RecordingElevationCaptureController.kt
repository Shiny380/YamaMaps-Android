package com.dmcdev.yama.record

import android.os.SystemClock

fun interface RecordingDemElevationProvider {
    fun elevationMeters(latitude: Double, longitude: Double): Double?
}

data class ElevationCaptureResult(
    val point: RecordedTrackPoint,
    val status: RecordingElevationStatus,
    val calibration: BarometricCalibration? = null,
)

internal class RecordingElevationCaptureController(
    private val barometricAltitudeSource: BarometricAltitudeSource,
    private val demElevationProvider: () -> RecordingDemElevationProvider?,
    private val elapsedRealtimeNanos: () -> Long = SystemClock::elapsedRealtimeNanos,
    private val gpsElevationFilter: ElevationSignalFilter = ElevationSignalFilter(
        ElevationAlgorithmConfig.GPS_FILTER,
    ),
    private val barometerElevationFilter: ElevationSignalFilter = ElevationSignalFilter(
        ElevationAlgorithmConfig.BAROMETER_FILTER,
    ),
) {
    private var mode = ElevationCaptureMode.AWAITING_BAROMETER
    private var barometerStartedAtNanos: Long? = null
    private var barometerIsStable = false
    private var lastProcessedBarometerTimestampNanos: Long? = null
    private val barometerStabilizationSamples = ArrayDeque<BarometricAltitudeSample>()
    private var calibration: BarometricCalibration? = null
    private var status = RecordingElevationStatus.NOT_STARTED

    fun startNewRecording(): RecordingElevationStatus {
        gpsElevationFilter.reset()
        barometerElevationFilter.reset()
        calibration = null
        mode =
            if (barometricAltitudeSource.availability == BarometricAltitudeAvailability.AVAILABLE) {
                barometricAltitudeSource.start()
                beginBarometerStartup()
                ElevationCaptureMode.AWAITING_BAROMETER
            } else {
                ElevationCaptureMode.GPS_FALLBACK
            }
        status = if (mode == ElevationCaptureMode.GPS_FALLBACK) {
            RecordingElevationStatus.GPS_FALLBACK_SENSOR_UNAVAILABLE
        } else {
            RecordingElevationStatus.WAITING_FOR_BAROMETER
        }
        return status
    }

    fun resume(): RecordingElevationStatus {
        if (mode != ElevationCaptureMode.GPS_FALLBACK) {
            barometricAltitudeSource.start()
            beginBarometerStartup()
            mode = ElevationCaptureMode.AWAITING_BAROMETER
            status = RecordingElevationStatus.WAITING_FOR_BAROMETER
        }
        return status
    }

    fun pause() {
        if (mode != ElevationCaptureMode.GPS_FALLBACK) {
            barometricAltitudeSource.stop()
        }
    }

    fun stop() = pause()

    fun checkHealth(): RecordingElevationStatus {
        if (mode == ElevationCaptureMode.BAROMETER && freshBarometerSample() == null) {
            status = RecordingElevationStatus.BAROMETER_UNAVAILABLE
        }
        return status
    }

    fun capture(point: RecordedTrackPoint): ElevationCaptureResult = when (mode) {
        ElevationCaptureMode.GPS_FALLBACK -> ElevationCaptureResult(captureGps(point), status)
        ElevationCaptureMode.AWAITING_BAROMETER -> captureAwaitingBarometer(point)
        ElevationCaptureMode.BAROMETER -> captureBarometer(point)
    }

    private fun captureAwaitingBarometer(point: RecordedTrackPoint): ElevationCaptureResult {
        if (barometricAltitudeSource.availability == BarometricAltitudeAvailability.UNSUPPORTED) {
            mode = ElevationCaptureMode.GPS_FALLBACK
            status = RecordingElevationStatus.GPS_FALLBACK_SENSOR_UNAVAILABLE
            return ElevationCaptureResult(captureGps(point), status)
        }
        val sample = filteredFreshBarometerSample()
        if (sample != null) {
            mode = ElevationCaptureMode.BAROMETER
            return captureBarometer(point, sample)
        }
        if (barometerStartedAtNanos?.let {
                elapsedRealtimeNanos() - it >=
                        ElevationAlgorithmConfig.BAROMETER_STARTUP_TIMEOUT_NANOS
            } == true
        ) {
            mode = ElevationCaptureMode.GPS_FALLBACK
            status = RecordingElevationStatus.GPS_FALLBACK_STARTUP_TIMEOUT
            return ElevationCaptureResult(captureGps(point), status)
        }
        status = RecordingElevationStatus.WAITING_FOR_BAROMETER
        return ElevationCaptureResult(
            point.copy(elevationMeters = null, elevationSource = null),
            status
        )
    }

    private fun captureGps(point: RecordedTrackPoint): RecordedTrackPoint {
        val rawElevation = point.rawGpsElevationMeters
        val filteredElevation = if (rawElevation.isUsableGpsElevation() &&
            point.verticalAccuracyMeters.isUsableVerticalAccuracy()
        ) {
            gpsElevationFilter.apply(
                rawMeters = requireNotNull(rawElevation),
                elapsedRealtimeNanos = point.elapsedRealtimeNanos
                    ?: (point.timeEpochMillis * ElevationAlgorithmConfig.NANOS_PER_MILLISECOND),
            ).filteredMeters
        } else {
            gpsElevationFilter.currentFilteredMeters()
        }
        return point.copy(
            elevationMeters = filteredElevation,
            elevationSource = filteredElevation?.let { RecordedElevationSource.GPS_FALLBACK },
        )
    }

    private fun captureBarometer(
        point: RecordedTrackPoint,
        sample: FilteredBarometerSample? = filteredFreshBarometerSample(),
    ): ElevationCaptureResult {
        sample ?: return ElevationCaptureResult(
            point.copy(elevationMeters = null, elevationSource = RecordedElevationSource.BAROMETER),
            RecordingElevationStatus.BAROMETER_UNAVAILABLE.also { status = it },
        )
        val barometerPoint = point.copy(
            elevationMeters = calibration?.deriveElevationMeters(sample.filteredRelativeAltitudeMeters),
            barometerRelativeAltitudeMeters = sample.rawRelativeAltitudeMeters,
            barometerFilteredRelativeAltitudeMeters = sample.filteredRelativeAltitudeMeters,
            elevationSource = RecordedElevationSource.BAROMETER,
        )
        calibration?.let { frozenCalibration ->
            status = frozenCalibration.status()
            return ElevationCaptureResult(barometerPoint, status)
        }

        val newCalibration = selectBarometricCalibration(
            demElevationMeters = demElevationProvider()
                ?.elevationMeters(point.latitude, point.longitude),
            gpsElevationMeters = point.rawGpsElevationMeters,
            gpsVerticalAccuracyMeters = point.verticalAccuracyMeters,
            firstBarometerRelativeMeters = sample.filteredRelativeAltitudeMeters,
        ) ?: return ElevationCaptureResult(
            barometerPoint,
            RecordingElevationStatus.BAROMETER_UNCALIBRATED.also { status = it },
        )
        calibration = newCalibration
        status = newCalibration.status()
        return ElevationCaptureResult(
            point = barometerPoint.copy(
                elevationMeters = newCalibration.deriveElevationMeters(
                    sample.filteredRelativeAltitudeMeters
                )
            ),
            status = status,
            calibration = newCalibration,
        )
    }

    private fun filteredFreshBarometerSample(): FilteredBarometerSample? {
        val sample = freshBarometerSample() ?: return null
        if (!isBarometerStartupStable(sample)) return null
        if (sample.elapsedRealtimeNanos != lastProcessedBarometerTimestampNanos) {
            lastProcessedBarometerTimestampNanos = sample.elapsedRealtimeNanos
            barometerElevationFilter.apply(
                rawMeters = sample.relativeAltitudeMeters,
                elapsedRealtimeNanos = sample.elapsedRealtimeNanos,
            )
        }
        val filteredRelativeAltitude =
            barometerElevationFilter.currentFilteredMeters() ?: return null
        return FilteredBarometerSample(
            rawRelativeAltitudeMeters = sample.relativeAltitudeMeters,
            filteredRelativeAltitudeMeters = filteredRelativeAltitude,
        )
    }

    private fun isBarometerStartupStable(sample: BarometricAltitudeSample): Boolean {
        if (barometerIsStable) return true
        val previousSample = barometerStabilizationSamples.lastOrNull()
        if (previousSample != null && sample.elapsedRealtimeNanos - previousSample.elapsedRealtimeNanos >
            ElevationAlgorithmConfig.BAROMETER_MAX_SAMPLE_AGE_NANOS
        ) {
            beginBarometerStartup()
        }
        if (barometerStabilizationSamples.lastOrNull()?.elapsedRealtimeNanos == sample.elapsedRealtimeNanos) {
            return false
        }
        barometerStabilizationSamples.addLast(sample)
        val stableRangeMeters = barometerStabilizationSamples.maxOf { it.relativeAltitudeMeters } -
                barometerStabilizationSamples.minOf { it.relativeAltitudeMeters }
        if (stableRangeMeters > ElevationAlgorithmConfig.BAROMETER_MAX_STARTUP_VARIATION_METERS) {
            barometerStabilizationSamples.clear()
            barometerStabilizationSamples.addLast(sample)
            return false
        }
        val firstTimestampNanos = barometerStabilizationSamples.first().elapsedRealtimeNanos
        if (sample.elapsedRealtimeNanos - firstTimestampNanos <
            ElevationAlgorithmConfig.BAROMETER_STARTUP_STABILITY_DURATION_NANOS
        ) {
            return false
        }
        barometerIsStable = true
        barometerStabilizationSamples.clear()
        return true
    }

    private fun beginBarometerStartup() {
        barometerStartedAtNanos = elapsedRealtimeNanos()
        barometerIsStable = false
        lastProcessedBarometerTimestampNanos = null
        barometerStabilizationSamples.clear()
    }

    private fun BarometricCalibration.status(): RecordingElevationStatus = when (source) {
        BarometricCalibrationSource.DEM -> RecordingElevationStatus.BAROMETER_DEM
        BarometricCalibrationSource.GPS -> RecordingElevationStatus.BAROMETER_GPS
    }

    private fun freshBarometerSample(): BarometricAltitudeSample? {
        val startedAtNanos = barometerStartedAtNanos ?: return null
        return barometricAltitudeSource.latestSample()?.takeIf { sample ->
            sample.relativeAltitudeMeters.isFinite() &&
                    sample.elapsedRealtimeNanos >= startedAtNanos &&
                    elapsedRealtimeNanos() - sample.elapsedRealtimeNanos in
                    0L..ElevationAlgorithmConfig.BAROMETER_MAX_SAMPLE_AGE_NANOS
        }
    }

    private fun Double?.isUsableGpsElevation(): Boolean = this?.isFinite() == true

    private fun Double?.isUsableVerticalAccuracy(): Boolean =
        this != null && isFinite() && this <= ElevationAlgorithmConfig.GPS_MAX_VERTICAL_ACCURACY_METERS

    private data class FilteredBarometerSample(
        val rawRelativeAltitudeMeters: Double,
        val filteredRelativeAltitudeMeters: Double,
    )

    private enum class ElevationCaptureMode {
        AWAITING_BAROMETER,
        BAROMETER,
        GPS_FALLBACK,
    }
}
