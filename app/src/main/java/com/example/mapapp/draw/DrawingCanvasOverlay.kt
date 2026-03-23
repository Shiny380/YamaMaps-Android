package com.example.mapapp.draw

import androidx.compose.runtime.Composable
import org.ramani.compose.Polyline

private const val ACTIVE_DRAWING_LINE_WIDTH = 4f
private const val DRAWING_LINE_WIDTH = 4f

@Composable
fun DrawingCanvasOverlay(
    canvasState: DrawingCanvasState,
) {
    canvasState.drawings.forEach { drawing ->
        if (drawing.points.size >= 2) {
            Polyline(
                points = drawing.points.map(GeoPoint::toLatLng),
                color = drawing.color.hex,
                lineWidth = DRAWING_LINE_WIDTH,
            )
        }
    }

    if (canvasState.activeStroke.size >= 2) {
        Polyline(
            points = canvasState.activeStroke.map(GeoPoint::toLatLng),
            color = canvasState.selectedColor.hex,
            lineWidth = ACTIVE_DRAWING_LINE_WIDTH,
        )
    }
}
