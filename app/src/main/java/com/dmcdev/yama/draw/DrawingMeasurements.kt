package com.dmcdev.yama.draw

import java.util.Locale
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class DrawingMeasurements(
    val lineDistanceMeters: Double? = null,
    val perimeterMeters: Double? = null,
    val poiElevationMeters: Double? = null,
) {
    companion object {
        fun from(featureType: DrawingFeatureType, geometry: DrawingGeometry): DrawingMeasurements =
            when (featureType) {
                DrawingFeatureType.POI -> DrawingMeasurements()
                DrawingFeatureType.LINE -> DrawingMeasurements(
                    lineDistanceMeters = lineDistanceMeters(geometry.renderPoints()),
                )

                DrawingFeatureType.POLYGON -> DrawingMeasurements(
                    perimeterMeters = closedPerimeterMeters(geometry.renderPoints()),
                )

                DrawingFeatureType.RECTANGLE -> DrawingMeasurements(
                    perimeterMeters = (geometry as? RectangleGeometry)?.let { rectangle ->
                        4.0 * (rectangle.halfWidthMeters + rectangle.halfHeightMeters)
                    },
                )

                DrawingFeatureType.ELLIPSE -> DrawingMeasurements(
                    perimeterMeters = (geometry as? EllipseGeometry)?.let(::ellipsePerimeterMeters),
                )
            }
    }
}

fun MapDrawing.recalculateMeasurements(): MapDrawing =
    copy(measurements = DrawingMeasurements.from(featureType = featureType, geometry = geometry))

fun MapDrawing.withPoiElevationMeters(elevationMeters: Double?): MapDrawing =
    copy(measurements = measurements.copy(poiElevationMeters = elevationMeters))

fun MapDrawing.withUpdatedShape(
    featureType: DrawingFeatureType = this.featureType,
    geometry: DrawingGeometry = this.geometry,
    color: DrawingColor = this.color,
    refreshMeasurements: Boolean = true,
): MapDrawing {
    val updated = copy(
        featureType = featureType,
        geometry = geometry,
        color = color,
    )
    return if (refreshMeasurements) {
        updated.recalculateMeasurements()
    } else {
        updated
    }
}

internal fun formatMeasurementDistance(meters: Double): String =
    if (meters >= 1_000.0) {
        String.format(Locale.US, "%.2f km", meters / 1_000.0)
    } else {
        String.format(Locale.US, "%.0f m", meters)
    }

internal fun formatMeasurementElevation(meters: Double): String =
    String.format(Locale.US, "%.0f m", meters)

internal fun segmentDistanceMeters(first: GeoPoint, second: GeoPoint): Double {
    val latitudeMeters = (second.latitude - first.latitude) * 111_320.0
    val avgLatitudeRadians = Math.toRadians((first.latitude + second.latitude) / 2.0)
    val longitudeMeters =
        (second.longitude - first.longitude) * 111_320.0 * kotlin.math.cos(avgLatitudeRadians)

    return sqrt(
        latitudeMeters * latitudeMeters + longitudeMeters * longitudeMeters
    )
}

private fun lineDistanceMeters(points: List<GeoPoint>): Double? =
    points.takeIf { it.size >= 2 }
        ?.zipWithNext()
        ?.sumOf { (start, end) -> segmentDistanceMeters(start, end) }

private fun closedPerimeterMeters(points: List<GeoPoint>): Double? =
    points.takeIf { it.size >= 3 }
        ?.let { closedPoints ->
            val segments =
                closedPoints.zipWithNext() + listOf(closedPoints.last() to closedPoints.first())
            segments.sumOf { (start, end) -> segmentDistanceMeters(start, end) }
        }

private fun ellipsePerimeterMeters(geometry: EllipseGeometry): Double {
    val semiMajorAxis = max(geometry.radiusXMeters, geometry.radiusYMeters)
    val semiMinorAxis = min(geometry.radiusXMeters, geometry.radiusYMeters)
    if (semiMajorAxis <= 0.0 || semiMinorAxis <= 0.0) {
        return 0.0
    }

    val h = ((semiMajorAxis - semiMinorAxis) * (semiMajorAxis - semiMinorAxis)) /
            ((semiMajorAxis + semiMinorAxis) * (semiMajorAxis + semiMinorAxis))
    return PI * (semiMajorAxis + semiMinorAxis) *
            (1.0 + ((3.0 * h) / (10.0 + sqrt(4.0 - (3.0 * h)))))
}
