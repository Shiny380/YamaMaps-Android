package com.dmcdev.yama.draw

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

data class ImportedCanvasPayload(
    val drawings: List<MapDrawing>,
    val canvasName: String,
    val canvasNotes: String = "",
    val regionId: String,
    val skippedFeatureCount: Int,
) {
    val info: CanvasInfo
        get() = CanvasInfo(
            title = canvasName,
            notes = canvasNotes,
        )
}

class GeoJsonImportException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

object DrawingGeoJsonImporter {
    fun importFromUri(
        contentResolver: ContentResolver,
        sourceUri: Uri,
    ): ImportedCanvasPayload {
        val fileDisplayName = DocumentUriIo.resolveDisplayName(
            contentResolver = contentResolver,
            sourceUri = sourceUri,
        )
        val geoJson = DocumentUriIo.readTextFromUri(
            contentResolver = contentResolver,
            sourceUri = sourceUri,
        )
        return parseGeoJson(
            geoJson = geoJson,
            fileDisplayName = fileDisplayName,
        )
    }

    internal fun parseGeoJson(
        geoJson: String,
        fileDisplayName: String?,
    ): ImportedCanvasPayload {
        val featureCollection = try {
            JSONObject(geoJson)
        } catch (error: JSONException) {
            throw GeoJsonImportException("Invalid GeoJSON file.", error)
        }

        if (featureCollection.optString("type") != "FeatureCollection") {
            throw GeoJsonImportException("Only GeoJSON FeatureCollection files can be imported.")
        }

        val features = featureCollection.optJSONArray("features")
            ?: throw GeoJsonImportException("GeoJSON file is missing a features array.")
        val metadata = featureCollection.optJSONObject("metadata")
        val destinationRegionId = metadata.optTrimmedStringOrNull("regionId")
            ?: throw GeoJsonImportException(
                "GeoJSON import requires metadata.regionId.",
            )
        val canvasName = metadata.optTrimmedStringOrNull("canvasName")
            ?: fileDisplayName?.toImportedCanvasName()
            ?: "Imported canvas"
        val canvasNotes = metadata?.optString("notes").orEmpty()

        val drawings = mutableListOf<MapDrawing>()
        var skippedFeatureCount = 0

        for (index in 0 until features.length()) {
            val feature = features.optJSONObject(index)
            if (feature == null) {
                skippedFeatureCount += 1
                continue
            }

            val drawing = importFeature(
                feature = feature,
                drawingId = drawings.size.toLong(),
            )
            if (drawing == null) {
                skippedFeatureCount += 1
                continue
            }
            drawings += drawing
        }

        if (drawings.isEmpty()) {
            throw GeoJsonImportException("No supported GeoJSON drawings were found.")
        }

        return ImportedCanvasPayload(
            drawings = drawings,
            canvasName = canvasName,
            canvasNotes = canvasNotes,
            regionId = destinationRegionId,
            skippedFeatureCount = skippedFeatureCount,
        )
    }

    private fun importFeature(
        feature: JSONObject,
        drawingId: Long,
    ): MapDrawing? {
        if (feature.optString("type") != "Feature") {
            return null
        }

        val geometry = feature.optJSONObject("geometry") ?: return null
        val properties = feature.optJSONObject("properties")

        return when (geometry.optString("type")) {
            "Point" -> importPoint(
                drawingId = drawingId,
                geometry = geometry,
                properties = properties,
            )

            "LineString" -> importLineString(
                drawingId = drawingId,
                geometry = geometry,
                properties = properties,
            )

            "Polygon" -> importPolygon(
                drawingId = drawingId,
                geometry = geometry,
                properties = properties,
            )

            else -> null
        }
    }

    private fun importPoint(
        drawingId: Long,
        geometry: JSONObject,
        properties: JSONObject?,
    ): MapDrawing? {
        val mode = properties.optTrimmedStringOrNull("mode")
        if (mode != DrawMode.POI.name) {
            return null
        }

        val point = geometry.optJSONArray("coordinates")?.toGeoPoint() ?: return null

        return MapDrawing(
            id = drawingId,
            mode = DrawMode.POI,
            geometry = SinglePointGeometry(point),
            color = resolveDrawingColor(properties),
            info = resolveDrawingInfo(properties),
        )
    }

    private fun importLineString(
        drawingId: Long,
        geometry: JSONObject,
        properties: JSONObject?,
    ): MapDrawing? {
        val points = parsePointArray(geometry.optJSONArray("coordinates")) ?: return null
        if (points.size < 2) {
            return null
        }

        val mode = when (properties.optTrimmedStringOrNull("mode")) {
            DrawMode.HAND.name -> DrawMode.HAND
            DrawMode.ERASER.name -> DrawMode.ERASER
            else -> DrawMode.LINE
        }

        return MapDrawing(
            id = drawingId,
            mode = mode,
            geometry = PointListGeometry(points),
            color = resolveDrawingColor(properties),
            info = resolveDrawingInfo(properties),
        )
    }

    private fun importPolygon(
        drawingId: Long,
        geometry: JSONObject,
        properties: JSONObject?,
    ): MapDrawing? {
        val rings = geometry.optJSONArray("coordinates") ?: return null
        val firstRing = rings.optJSONArray(0) ?: return null
        val ringPoints = parsePointArray(firstRing)?.dropDuplicateClosingPoint() ?: return null
        if (ringPoints.size < 3) {
            return null
        }

        val requestedMode = properties.optTrimmedStringOrNull("mode")
        val resolvedMode = when (requestedMode) {
            DrawMode.RECTANGLE.name -> DrawMode.RECTANGLE
            DrawMode.ELLIPSE.name -> DrawMode.ELLIPSE
            else -> DrawMode.POLYGON
        }
        val resolvedGeometry = when (resolvedMode) {
            DrawMode.RECTANGLE -> parseRectangleGeometry(properties)
                ?: PointListGeometry(ringPoints)

            DrawMode.ELLIPSE -> parseEllipseGeometry(properties)
                ?: PointListGeometry(ringPoints)

            else -> PointListGeometry(ringPoints)
        }
        val finalMode = when (resolvedGeometry) {
            is RectangleGeometry -> DrawMode.RECTANGLE
            is EllipseGeometry -> DrawMode.ELLIPSE
            is SinglePointGeometry -> DrawMode.POI
            is PointListGeometry -> DrawMode.POLYGON
        }

        return MapDrawing(
            id = drawingId,
            mode = finalMode,
            geometry = resolvedGeometry,
            color = resolveDrawingColor(properties),
            info = resolveDrawingInfo(properties),
        )
    }

    private fun parseRectangleGeometry(properties: JSONObject?): RectangleGeometry? {
        val center = properties?.optGeoPoint("center") ?: return null
        val halfWidthMeters = properties.optFiniteDouble("halfWidthMeters") ?: return null
        val halfHeightMeters = properties.optFiniteDouble("halfHeightMeters") ?: return null
        val rotationDegrees = properties.optFiniteDouble("rotationDegrees") ?: return null
        if (halfWidthMeters <= 0.0 || halfHeightMeters <= 0.0) {
            return null
        }
        return RectangleGeometry(
            center = center,
            halfWidthMeters = halfWidthMeters,
            halfHeightMeters = halfHeightMeters,
            rotationDegrees = rotationDegrees,
        )
    }

    private fun parseEllipseGeometry(properties: JSONObject?): EllipseGeometry? {
        val center = properties?.optGeoPoint("center") ?: return null
        val radiusXMeters = properties.optFiniteDouble("radiusXMeters") ?: return null
        val radiusYMeters = properties.optFiniteDouble("radiusYMeters") ?: return null
        val rotationDegrees = properties.optFiniteDouble("rotationDegrees") ?: return null
        if (radiusXMeters <= 0.0 || radiusYMeters <= 0.0) {
            return null
        }
        return EllipseGeometry(
            center = center,
            radiusXMeters = radiusXMeters,
            radiusYMeters = radiusYMeters,
            rotationDegrees = rotationDegrees,
        )
    }

    private fun resolveDrawingColor(properties: JSONObject?): DrawingColor {
        val importedHex = properties.optTrimmedStringOrNull("colorHex")
        val importedLabel = properties.optTrimmedStringOrNull("colorLabel")
        val normalizedHex = importedHex?.normalizeHexColor()

        normalizedHex?.let { colorHex ->
            DrawingColor.options.firstOrNull { preset ->
                preset.hex.equals(colorHex, ignoreCase = true)
            }?.let { preset ->
                return preset
            }

            val swatchColor = parseHexColor(colorHex)
            if (swatchColor != null) {
                return DrawingColor(
                    label = importedLabel ?: colorHex,
                    hex = colorHex,
                    swatchColor = swatchColor,
                )
            }
        }

        return DrawingColor.Red
    }

    private fun resolveDrawingInfo(properties: JSONObject?): CanvasInfo = properties.toDrawingInfo()

    private fun parsePointArray(coordinates: JSONArray?): List<GeoPoint>? {
        coordinates ?: return null
        val points = mutableListOf<GeoPoint>()
        for (index in 0 until coordinates.length()) {
            val coordinate = coordinates.optJSONArray(index) ?: return null
            val point = coordinate.toGeoPoint() ?: return null
            points += point
        }
        return points
    }

    private fun JSONArray.toGeoPoint(): GeoPoint? {
        if (length() < 2) {
            return null
        }
        val longitude = optDouble(0, Double.NaN)
        val latitude = optDouble(1, Double.NaN)
        if (!longitude.isFinite() || !latitude.isFinite()) {
            return null
        }
        return GeoPoint(
            latitude = latitude,
            longitude = longitude,
        )
    }

    private fun JSONObject.optGeoPoint(name: String): GeoPoint? = optJSONArray(name)?.toGeoPoint()

    private fun JSONObject.optFiniteDouble(name: String): Double? {
        val value = optDouble(name, Double.NaN)
        return value.takeIf(Double::isFinite)
    }

    private fun List<GeoPoint>.dropDuplicateClosingPoint(): List<GeoPoint> {
        if (size < 2) {
            return this
        }
        return if (first() == last()) dropLast(1) else this
    }

    private fun String.toImportedCanvasName(): String? {
        val trimmed = stripGeoJsonFileExtension(this)
        if (trimmed.isEmpty()) {
            return null
        }
        return trimmed.takeIf(String::isNotEmpty)
    }

    private fun String.normalizeHexColor(): String? {
        val normalized = trim().removePrefix("#")
        val canonical = when (normalized.length) {
            6 -> normalized.uppercase()
            8 -> normalized.uppercase()
            else -> return null
        }
        return "#$canonical"
    }

    private fun parseHexColor(hexColor: String): Color? {
        val normalized = hexColor.removePrefix("#")
        val argb = when (normalized.length) {
            6 -> normalized.toLongOrNull(16)?.let { 0xFF000000 or it }
            8 -> normalized.toLongOrNull(16)
            else -> null
        } ?: return null
        return Color(argb)
    }
}

private fun String.removeSuffix(
    suffix: String,
    ignoreCase: Boolean,
): String = if (endsWith(suffix, ignoreCase = ignoreCase)) {
    dropLast(suffix.length)
} else {
    this
}
