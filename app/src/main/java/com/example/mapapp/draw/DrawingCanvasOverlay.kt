package com.example.mapapp.draw

import androidx.compose.runtime.Composable
import org.ramani.compose.Polygon
import org.ramani.compose.Polyline

private const val ACTIVE_DRAWING_LINE_WIDTH = 4f
private const val DRAWING_LINE_WIDTH = 4f
private const val SHAPE_FILL_ALPHA_HEX = "66"

@Composable
fun DrawingCanvasOverlay(
    canvasState: DrawingCanvasState,
) {
    canvasState.drawings.forEach { drawing ->
        renderDrawing(
            mode = drawing.mode,
            points = drawing.points,
            strokeColor = drawing.color.hex,
        )
    }

    val previewPoints = canvasState.activePreviewPoints()
    if (previewPoints.size < 2) {
        return
    }

    renderDrawing(
        mode = canvasState.selectedMode,
        points = previewPoints,
        strokeColor = canvasState.selectedColor.hex,
        lineWidth = ACTIVE_DRAWING_LINE_WIDTH,
    )
}

@Composable
private fun renderDrawing(
    mode: DrawMode,
    points: List<GeoPoint>,
    strokeColor: String,
    lineWidth: Float = DRAWING_LINE_WIDTH,
) {
    when (mode) {
        DrawMode.LINE -> {
            if (points.size >= 2) {
                Polyline(
                    points = points.map(GeoPoint::toLatLng),
                    color = strokeColor,
                    lineWidth = lineWidth,
                )
            }
        }

        DrawMode.POLYGON,
        DrawMode.RECTANGLE,
        DrawMode.ELLIPSE -> {
            if (points.size >= 3) {
                val mapPoints = points.map(GeoPoint::toLatLng)
                Polygon(
                    points = mapPoints,
                    color = withFillAlpha(strokeColor),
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

private fun withFillAlpha(hexColor: String): String {
    val cleaned = hexColor.removePrefix("#")
    val rgb = when (cleaned.length) {
        8 -> cleaned.drop(2)
        6 -> cleaned
        else -> return hexColor
    }
    return "#$SHAPE_FILL_ALPHA_HEX$rgb"
}
