package com.dmcdev.yama.record

import kotlin.math.abs

internal fun selectBarometricCalibration(
    demElevationMeters: Double?,
    gpsElevationMeters: Double?,
    gpsVerticalAccuracyMeters: Double?,
    firstBarometerRelativeMeters: Double,
): BarometricCalibration? {
    val validDem = demElevationMeters?.takeIf(Double::isFinite)
    val validGps = gpsElevationMeters?.takeIf(Double::isFinite)
    val gpsIsAccurate = gpsVerticalAccuracyMeters?.let {
        it.isFinite() && it <= ElevationAlgorithmConfig.GPS_CALIBRATION_MAX_VERTICAL_ACCURACY_METERS
    } == true
    val selected = when {
        validDem != null && validGps != null && gpsIsAccurate &&
                abs(validGps - validDem) >
                ElevationAlgorithmConfig.DEM_GPS_CALIBRATION_OVERRIDE_DIFFERENCE_METERS ->
            BarometricCalibrationSource.GPS to validGps

        validDem != null -> BarometricCalibrationSource.DEM to validDem
        validGps != null && gpsIsAccurate -> BarometricCalibrationSource.GPS to validGps
        else -> return null
    }
    return BarometricCalibration(
        source = selected.first,
        absoluteBaselineMeters = selected.second,
        firstBarometerRelativeMeters = firstBarometerRelativeMeters,
    )
}

internal fun BarometricCalibration.deriveElevationMeters(
    barometerRelativeAltitudeMeters: Double,
): Double = absoluteBaselineMeters +
        (barometerRelativeAltitudeMeters - firstBarometerRelativeMeters)

