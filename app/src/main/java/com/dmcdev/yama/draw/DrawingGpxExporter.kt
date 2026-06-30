package com.dmcdev.yama.draw

import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.RecordingRegionMetadata

object DrawingGpxExporter {
    fun canExportSelectedDrawingAsGpx(
        drawings: List<MapDrawing>,
        scope: ExportScope,
        selectedDrawingId: String?,
    ): Boolean = scope == ExportScope.SelectedDrawing &&
            selectedDrawing(
                drawings = drawings,
                selectedDrawingId = selectedDrawingId
            )?.supportsGpxExport() == true

    fun buildRoute(
        drawings: List<MapDrawing>,
        metadata: ExportableCanvasMetadata,
        scope: ExportScope,
        selectedDrawingId: String?,
        routeName: String,
        exportedAtEpochMillis: Long,
    ): RecordedRoute {
        require(scope == ExportScope.SelectedDrawing) {
            "GPX export only supports selected drawing scope."
        }
        val drawing = requireNotNull(
            selectedDrawing(drawings = drawings, selectedDrawingId = selectedDrawingId)
        ) {
            "The selected drawing is no longer available for export."
        }
        require(drawing.supportsGpxExport()) {
            "GPX export only supports line and polygon drawings."
        }

        val routePoints = when (drawing.featureType) {
            DrawingFeatureType.LINE -> drawing.geometry.renderPoints()
            DrawingFeatureType.POLYGON -> closePolygonRing(drawing.geometry.renderPoints())
            else -> error("Unsupported drawing type for GPX export: ${drawing.featureType}")
        }.map { point ->
            RecordedTrackPoint(
                latitude = point.latitude,
                longitude = point.longitude,
                timeEpochMillis = exportedAtEpochMillis,
            )
        }

        require(routePoints.size >= 2) {
            "GPX export requires at least two points."
        }

        return RecordedRoute(
            name = routeName,
            exportedAtEpochMillis = exportedAtEpochMillis,
            recordedDurationMillis = 0L,
            points = routePoints,
            regionMetadata = metadata.toRecordingRegionMetadata(),
        )
    }

    private fun selectedDrawing(
        drawings: List<MapDrawing>,
        selectedDrawingId: String?,
    ): MapDrawing? = selectedDrawingId?.let { drawingId ->
        drawings.firstOrNull { drawing -> drawing.id == drawingId }
    }

    private fun MapDrawing.supportsGpxExport(): Boolean =
        featureType == DrawingFeatureType.LINE || featureType == DrawingFeatureType.POLYGON

    private fun closePolygonRing(points: List<GeoPoint>): List<GeoPoint> {
        require(points.size >= 3) {
            "Polygon export requires at least three points."
        }
        val firstPoint = points.first()
        return if (points.last() == firstPoint) points else points + firstPoint
    }

    private fun ExportableCanvasMetadata.toRecordingRegionMetadata(): RecordingRegionMetadata? {
        if (regionId.isNullOrBlank() && canvasName.isNullOrBlank()) {
            return null
        }
        return RecordingRegionMetadata(
            regionId = regionId,
            regionName = canvasName,
            regionSlug = null,
            source = "drawing_export",
        )
    }
}
