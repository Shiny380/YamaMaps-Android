package com.dmcdev.yama.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarometricElevationCalibrationTest {
    @Test
    fun selectBarometricCalibration_prefersDemWhenAccurateGpsIsWithinTwentyMeters() {
        val calibration = selectBarometricCalibration(
            demElevationMeters = 100.0,
            gpsElevationMeters = 115.0,
            gpsVerticalAccuracyMeters = 5.0,
            firstBarometerRelativeMeters = 3.0,
        )

        assertEquals(BarometricCalibrationSource.DEM, calibration?.source)
        assertEquals(102.0, requireNotNull(calibration).deriveElevationMeters(5.0), 0.0)
    }

    @Test
    fun selectBarometricCalibration_usesGpsWhenAccurateGpsDiffersFromDemByMoreThanTwentyMeters() {
        val calibration = selectBarometricCalibration(
            demElevationMeters = 100.0,
            gpsElevationMeters = 121.0,
            gpsVerticalAccuracyMeters = 5.0,
            firstBarometerRelativeMeters = 0.0,
        )

        assertEquals(BarometricCalibrationSource.GPS, calibration?.source)
        assertEquals(121.0, calibration?.absoluteBaselineMeters ?: 0.0, 0.0)
    }

    @Test
    fun selectBarometricCalibration_returnsNullWithoutValidAbsoluteSource() {
        assertNull(
            selectBarometricCalibration(
                demElevationMeters = null,
                gpsElevationMeters = 100.0,
                gpsVerticalAccuracyMeters = 5.1,
                firstBarometerRelativeMeters = 0.0,
            )
        )
    }
}
