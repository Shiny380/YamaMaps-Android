package com.dmcdev.yama.draw

import org.json.JSONArray
import org.json.JSONObject

enum class ExportScope(
    val label: String,
    val metadataValue: String,
) {
    SelectedDrawing(
        label = "Selected drawing",
        metadataValue = "selected_drawing",
    ),
    EntireCanvas(
        label = "Entire canvas",
        metadataValue = "entire_canvas",
    ),
}

enum class DrawingExportFormat(
    val label: String,
    val mimeType: String,
    val fileExtension: String,
) {
    GeoJson(
        label = "GeoJSON",
        mimeType = "application/geo+json",
        fileExtension = ".geojson",
    ),
    Gpx(
        label = "GPX",
        mimeType = "application/gpx+xml",
        fileExtension = ".gpx",
    ),
}

data class ExportableCanvasMetadata(
    val regionId: String? = null,
    val canvasName: String? = null,
    val canvasNotes: String? = null,
    val canvasId: String? = null,
    val exportedAt: String,
)

object DrawingGeoJsonExporter {
    fun buildGeoJson(
        drawings: List<MapDrawing>,
        metadata: ExportableCanvasMetadata,
        scope: ExportScope,
        selectedDrawingId: String? = null,
    ): String {
        val drawingsToExport = when (scope) {
            ExportScope.SelectedDrawing -> {
                requireNotNull(selectedDrawingId) {
                    "selectedDrawingId is required when exporting the selected drawing."
                }
                drawings.filter { drawing -> drawing.id == selectedDrawingId }
                    .also { selectedDrawings ->
                        require(selectedDrawings.isNotEmpty()) {
                            "The selected drawing is no longer available for export."
                        }
                    }
            }

            ExportScope.EntireCanvas -> drawings
        }

        val featureCollection = JSONObject().apply {
            put("type", "FeatureCollection")
            put(
                "metadata",
                JSONObject().apply {
                    metadata.regionId?.let { put("regionId", it) }
                    metadata.canvasName?.let { put("canvasName", it) }
                    metadata.canvasNotes?.let { put("notes", it) }
                    metadata.canvasId?.let { put("canvasId", it) }
                    put("exportedAt", metadata.exportedAt)
                    put("scope", scope.metadataValue)
                },
            )
            put(
                "features",
                JSONArray().apply {
                    drawingsToExport.forEach { drawing ->
                        put(buildFeature(drawing = drawing, metadata = metadata))
                    }
                },
            )
        }

        return featureCollection.toString(2)
    }

    private fun buildFeature(
        drawing: MapDrawing,
        metadata: ExportableCanvasMetadata,
    ): JSONObject = JSONObject().apply {
        put("type", "Feature")
        put("id", drawing.id)
        put("geometry", buildGeometry(drawing))
        put("properties", buildProperties(drawing = drawing, metadata = metadata))
    }

    private fun buildGeometry(drawing: MapDrawing): JSONObject {
        return when (drawing.featureType) {
            DrawingFeatureType.POI -> {
                val point = (drawing.geometry as? SinglePointGeometry)?.point
                    ?: drawing.geometry.renderPoints().singleOrNull()
                    ?: error("POI export requires exactly one point.")
                JSONObject().apply {
                    put("type", "Point")
                    put("coordinates", coordinateArray(point))
                }
            }

            DrawingFeatureType.POLYGON,
            DrawingFeatureType.RECTANGLE,
            DrawingFeatureType.ELLIPSE -> {
                val renderPoints = drawing.geometry.renderPoints()
                require(renderPoints.size >= 3) {
                    "Polygon export requires at least three points."
                }
                JSONObject().apply {
                    put("type", "Polygon")
                    put(
                        "coordinates",
                        JSONArray().put(
                            coordinatesArray(closePolygonRing(renderPoints))
                        ),
                    )
                }
            }

            DrawingFeatureType.LINE -> {
                val renderPoints = drawing.geometry.renderPoints()
                require(renderPoints.size >= 2) {
                    "Line export requires at least two points."
                }
                JSONObject().apply {
                    put("type", "LineString")
                    put("coordinates", coordinatesArray(renderPoints))
                }
            }
        }
    }

    private fun buildProperties(
        drawing: MapDrawing,
        metadata: ExportableCanvasMetadata,
    ): JSONObject = JSONObject().apply {
        put("mode", drawing.featureType.name)
        put("colorHex", drawing.color.hex)
        appendDrawingInfoProperties(drawing)
        put(
            "measurements",
            JSONObject().apply {
                drawing.measurements.lineDistanceMeters?.let { put("lineDistanceMeters", it) }
                drawing.measurements.perimeterMeters?.let { put("perimeterMeters", it) }
            },
        )

        when (val geometry = drawing.geometry) {
            is RectangleGeometry -> {
                put(
                    "shapeParams",
                    JSONObject().apply {
                        put("center", coordinateArray(geometry.center))
                        put("halfWidthMeters", geometry.halfWidthMeters)
                        put("halfHeightMeters", geometry.halfHeightMeters)
                        put("rotationDegrees", geometry.rotationDegrees)
                    },
                )
            }

            is EllipseGeometry -> {
                put(
                    "shapeParams",
                    JSONObject().apply {
                        put("center", coordinateArray(geometry.center))
                        put("radiusXMeters", geometry.radiusXMeters)
                        put("radiusYMeters", geometry.radiusYMeters)
                        put("rotationDegrees", geometry.rotationDegrees)
                    },
                )
            }

            is SinglePointGeometry -> Unit
            is PointListGeometry -> Unit
        }
    }

    private fun closePolygonRing(points: List<GeoPoint>): List<GeoPoint> {
        val firstPoint = points.first()
        val lastPoint = points.last()
        return if (firstPoint == lastPoint) {
            points
        } else {
            points + firstPoint
        }
    }

    private fun coordinatesArray(points: List<GeoPoint>): JSONArray = JSONArray().apply {
        points.forEach { point ->
            put(coordinateArray(point))
        }
    }

    private fun coordinateArray(point: GeoPoint): JSONArray = JSONArray()
        .put(point.longitude)
        .put(point.latitude)
}
