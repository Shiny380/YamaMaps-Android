package com.dmcdev.yama.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingElevationCaptureControllerTest {
    @Test
    fun capture_usesBarometerAndFrozenDemCalibrationAfterStableStartup() {
        val clock = FakeClock()
        val source = FakeBarometricAltitudeSource()
        val controller = controller(source, clock)
        controller.startNewRecording()
        val first = stabilize(controller, source, clock)
        clock.advance(NANOS_PER_SECOND)
        source.sample = BarometricAltitudeSample(13.0, clock.nanos)

        val result = controller.capture(point(time = 3L))

        assertEquals(BarometricCalibrationSource.DEM, first.calibration?.source)
        assertTrue((result.point.elevationMeters ?: 100.0) > 100.0)
        assertEquals(RecordedElevationSource.BAROMETER, result.point.elevationSource)
        assertEquals(RecordingElevationStatus.BAROMETER_DEM, result.status)
    }

    @Test
    fun capture_retainsRawBarometerTelemetryWhileUsingFilteredAltitude() {
        val clock = FakeClock()
        val source = FakeBarometricAltitudeSource()
        val controller = controller(source, clock)
        controller.startNewRecording()
        stabilize(controller, source, clock)
        clock.advance(NANOS_PER_SECOND)
        source.sample = BarometricAltitudeSample(14.0, clock.nanos)
        controller.capture(point(time = 3L))
        clock.advance(NANOS_PER_SECOND)
        source.sample = BarometricAltitudeSample(15.0, clock.nanos)

        val result = controller.capture(point(time = 4L))

        assertEquals(15.0, result.point.barometerRelativeAltitudeMeters ?: 0.0, 0.0)
        assertTrue((result.point.barometerFilteredRelativeAltitudeMeters ?: 15.0) < 15.0)
        assertTrue((result.point.elevationMeters ?: 100.0) > 100.0)
    }

    @Test
    fun capture_rejectsObservedStationaryPressureSpikeAndRecovers() {
        val clock = FakeClock()
        val source = FakeBarometricAltitudeSource()
        val controller = controller(source, clock)
        controller.startNewRecording()
        stabilize(controller, source, clock, -0.98)

        clock.advance(NANOS_PER_SECOND)
        source.sample = BarometricAltitudeSample(-26.62, clock.nanos)
        val spike = controller.capture(point(time = 3L))
        clock.advance(NANOS_PER_SECOND)
        source.sample = BarometricAltitudeSample(1.38, clock.nanos)
        val recovered = controller.capture(point(time = 4L))

        assertEquals(-26.62, spike.point.barometerRelativeAltitudeMeters ?: 0.0, 0.0)
        assertEquals(-0.98, spike.point.barometerFilteredRelativeAltitudeMeters ?: 0.0, 0.0)
        assertTrue((recovered.point.barometerFilteredRelativeAltitudeMeters ?: -0.98) > -0.98)
    }

    @Test
    fun checkHealth_marksBarometerUnavailableWithoutSwitchingToGpsFallback() {
        val clock = FakeClock()
        val source = FakeBarometricAltitudeSource()
        val controller = controller(source, clock)
        controller.startNewRecording()
        stabilize(controller, source, clock)
        clock.advance(ElevationAlgorithmConfig.BAROMETER_MAX_SAMPLE_AGE_NANOS + 1L)

        assertEquals(RecordingElevationStatus.BAROMETER_UNAVAILABLE, controller.checkHealth())
        assertEquals(
            RecordedElevationSource.BAROMETER,
            controller.capture(point()).point.elevationSource
        )
    }

    @Test
    fun resume_requiresFreshStableBarometerSamplesBeforeRestoringBarometerOutput() {
        val clock = FakeClock()
        val source = FakeBarometricAltitudeSource()
        val controller = controller(source, clock)
        controller.startNewRecording()
        stabilize(controller, source, clock)
        controller.pause()

        source.sample = BarometricAltitudeSample(13.0, clock.nanos)
        clock.advance(NANOS_PER_SECOND)
        assertEquals(RecordingElevationStatus.WAITING_FOR_BAROMETER, controller.resume())

        val staleSample = controller.capture(point())
        assertEquals(RecordingElevationStatus.WAITING_FOR_BAROMETER, staleSample.status)
        assertNull(staleSample.point.elevationMeters)

        source.sample = BarometricAltitudeSample(13.0, clock.nanos)
        val unstableSample = controller.capture(point())
        assertEquals(RecordingElevationStatus.WAITING_FOR_BAROMETER, unstableSample.status)
        assertNull(unstableSample.point.elevationMeters)

        clock.advance(ElevationAlgorithmConfig.BAROMETER_STARTUP_STABILITY_DURATION_NANOS)
        source.sample = BarometricAltitudeSample(13.0, clock.nanos)
        val resumed = controller.capture(point())

        assertEquals(RecordingElevationStatus.BAROMETER_DEM, resumed.status)
        assertEquals(RecordedElevationSource.BAROMETER, resumed.point.elevationSource)
        assertTrue((resumed.point.elevationMeters ?: 100.0) > 100.0)
        assertEquals(2, source.startCount)
        assertEquals(1, source.stopCount)
    }

    @Test
    fun capture_omitsGpsElevationWhenFallbackSampleFailsQualityGate() {
        val controller = RecordingElevationCaptureController(
            barometricAltitudeSource = UnsupportedBarometricAltitudeSource,
            demElevationProvider = { null },
        )
        controller.startNewRecording()

        listOf(
            point().copy(rawGpsElevationMeters = null),
            point().copy(rawGpsElevationMeters = Double.NaN),
            point().copy(verticalAccuracyMeters = null),
            point().copy(verticalAccuracyMeters = Double.NaN),
            point().copy(verticalAccuracyMeters = 31.0),
        ).forEach { point ->
            val result = controller.capture(point)

            assertEquals(RecordingElevationStatus.GPS_FALLBACK_SENSOR_UNAVAILABLE, result.status)
            assertNull(result.point.elevationMeters)
            assertNull(result.point.elevationSource)
        }
    }

    @Test
    fun capture_usesGpsFallbackAtStartupTimeoutDespiteUnstableBarometerSamples() {
        val clock = FakeClock()
        val source = FakeBarometricAltitudeSource()
        val controller = controller(source, clock)
        controller.startNewRecording()
        source.sample = BarometricAltitudeSample(0.0, clock.nanos)
        controller.capture(point())
        clock.advance(NANOS_PER_SECOND)
        source.sample = BarometricAltitudeSample(10.0, clock.nanos)
        controller.capture(point(time = 2L))
        clock.advance(ElevationAlgorithmConfig.BAROMETER_STARTUP_TIMEOUT_NANOS - NANOS_PER_SECOND)
        source.sample = BarometricAltitudeSample(0.0, clock.nanos)

        val result = controller.capture(point(time = 3L))

        assertEquals(RecordedElevationSource.GPS_FALLBACK, result.point.elevationSource)
        assertEquals(RecordingElevationStatus.GPS_FALLBACK_STARTUP_TIMEOUT, result.status)
    }

    @Test
    fun capture_usesGpsFallbackAfterBarometerStartupTimeout() {
        val clock = FakeClock()
        val controller = controller(FakeBarometricAltitudeSource(), clock)
        controller.startNewRecording()
        clock.advance(ElevationAlgorithmConfig.BAROMETER_STARTUP_TIMEOUT_NANOS)

        val result = controller.capture(point())

        assertEquals(RecordedElevationSource.GPS_FALLBACK, result.point.elevationSource)
        assertEquals(100.0, result.point.elevationMeters ?: 0.0, 0.0)
    }

    private fun stabilize(
        controller: RecordingElevationCaptureController,
        source: FakeBarometricAltitudeSource,
        clock: FakeClock,
        relativeAltitudeMeters: Double = 10.0,
    ): ElevationCaptureResult {
        source.sample = BarometricAltitudeSample(relativeAltitudeMeters, clock.nanos)
        controller.capture(point())
        clock.advance(ElevationAlgorithmConfig.BAROMETER_STARTUP_STABILITY_DURATION_NANOS)
        source.sample = BarometricAltitudeSample(relativeAltitudeMeters, clock.nanos)
        return controller.capture(point(time = 2L))
    }

    private fun controller(source: FakeBarometricAltitudeSource, clock: FakeClock) =
        RecordingElevationCaptureController(
            barometricAltitudeSource = source,
            demElevationProvider = { RecordingDemElevationProvider { _, _ -> 100.0 } },
            elapsedRealtimeNanos = { clock.nanos },
        )

    private fun point(time: Long = 1L) = RecordedTrackPoint(
        latitude = -36.0,
        longitude = 148.0,
        timeEpochMillis = time,
        rawGpsElevationMeters = 100.0,
        verticalAccuracyMeters = 5.0,
    )

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000L
    }
}

private class FakeClock(var nanos: Long = 1_000L) {
    fun advance(deltaNanos: Long) {
        nanos += deltaNanos
    }
}

private class FakeBarometricAltitudeSource : BarometricAltitudeSource {
    override val availability = BarometricAltitudeAvailability.AVAILABLE
    var sample: BarometricAltitudeSample? = null
    var startCount = 0
    var stopCount = 0

    override fun start() {
        startCount += 1
    }

    override fun stop() {
        stopCount += 1
    }

    override fun latestSample(): BarometricAltitudeSample? = sample
}
