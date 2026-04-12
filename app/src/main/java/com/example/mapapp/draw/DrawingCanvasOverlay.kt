package com.example.mapapp.draw

import androidx.compose.runtime.Composable
import org.ramani.compose.Circle
import org.ramani.compose.Polygon
import org.ramani.compose.Polyline

private const val ACTIVE_DRAWING_LINE_WIDTH = 4f
private const val DRAWING_LINE_WIDTH = 4f
private const val ACTIVE_ERASER_LINE_WIDTH = 8f
private const val POLYGON_POINT_RADIUS = 4f
private const val HIGHLIGHT_POINT_RADIUS = 5f
private const val HALO_LINE_WIDTH = 8f
private const val ERASER_PREVIEW_COLOR = "#D1D1D6"
private const val SELECTION_HALO_COLOR = "#FFFFFF"
private const val ACTIVE_START_POINT_COLOR = "#30D158"
private const val ACTIVE_LATEST_POINT_COLOR = "#FFD60A"

@Composable
fun DrawingCanvasOverlay(
    canvasState: DrawingCanvasState,
) {
    canvasState.drawings.forEach { drawing ->
        val isSelected = drawing.id == canvasState.selectedDrawingId
        if (isSelected) {
            renderDrawing(
                mode = drawing.mode,
                points = drawing.points,
                strokeColor = SELECTION_HALO_COLOR,
                lineWidth = HALO_LINE_WIDTH,
            )
        }

        renderDrawing(
            mode = drawing.mode,
            points = drawing.points,
            strokeColor = drawing.color.hex,
        )
    }

    val previewPoints = canvasState.activePreviewPoints()
    if (previewPoints.isNotEmpty()) {
        renderDrawing(
            mode = canvasState.selectedMode,
            points = previewPoints,
            strokeColor = if (canvasState.selectedMode == DrawMode.ERASER) {
                ERASER_PREVIEW_COLOR
            } else {
                canvasState.selectedColor.hex
            },
            lineWidth = if (canvasState.selectedMode == DrawMode.ERASER) {
                ACTIVE_ERASER_LINE_WIDTH
            } else {
                ACTIVE_DRAWING_LINE_WIDTH
            },
        )
    }

    val (startPoint, latestPoint) = canvasState.activeStrokeHighlightPoints()
    startPoint?.toLatLng()?.let { start ->
        Circle(
            center = start,
            radius = HIGHLIGHT_POINT_RADIUS,
            color = ACTIVE_START_POINT_COLOR,
            zIndex = 3,
        )
    }
    latestPoint?.takeIf { it != startPoint }?.toLatLng()?.let { latest ->
        Circle(
            center = latest,
            radius = HIGHLIGHT_POINT_RADIUS,
            color = ACTIVE_LATEST_POINT_COLOR,
            zIndex = 3,
        )
    }
}

@Composable
private fun renderDrawing(
    mode: DrawMode,
    points: List<GeoPoint>,
    strokeColor: String,
    lineWidth: Float = DRAWING_LINE_WIDTH,
) {
    when (mode) {
        DrawMode.PENCIL,
        DrawMode.LINE,
        DrawMode.ERASER -> {
            if (points.size >= 2) {
                Polyline(
                    points = points.map(GeoPoint::toLatLng),
                    color = strokeColor,
                    lineWidth = lineWidth,
                )
            }
        }

        DrawMode.POLYGON -> {
            val mapPoints = points.map(GeoPoint::toLatLng)
            mapPoints.forEach { point ->
                Circle(
                    center = point,
                    radius = POLYGON_POINT_RADIUS,
                    color = strokeColor,
                    zIndex = 2,
                )
            }

            if (mapPoints.size >= 3) {
                Polygon(
                    vertices = mapPoints,
                    fillColor = strokeColor,
                    borderColor = strokeColor,
                    opacity = 0.4f,
                )
            }

            if (mapPoints.size >= 2) {
                val borderPoints =
                    if (mapPoints.size >= 3) mapPoints + mapPoints.first() else mapPoints
                Polyline(
                    points = borderPoints,
                    color = strokeColor,
                    lineWidth = lineWidth,
                )
            }
        }

        DrawMode.RECTANGLE,
        DrawMode.ELLIPSE -> {
            if (points.size >= 3) {
                val mapPoints = points.map(GeoPoint::toLatLng)
                Polygon(
                    vertices = mapPoints,
                    fillColor = strokeColor,
                    borderColor = strokeColor,
                    opacity = 0.4f,
                )
                Polyline(
                    points = mapPoints + mapPoints.first(),
                    color = strokeColor,
                    lineWidth = lineWidth,
                )
            }
        }

        DrawMode.HAND -> Unit
    }
}
