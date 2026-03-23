package com.example.mapapp.draw

import androidx.compose.runtime.Composable
import org.ramani.compose.Polyline

private const val DRAWING_LINE_COLOR = "#FF7043"
private const val ACTIVE_DRAWING_LINE_COLOR = "#42A5F5"
private const val DRAWING_LINE_WIDTH = 4f

@Composable
fun DrawingCanvasOverlay(
    canvasState: DrawingCanvasState,
) {
    canvasState.drawings.forEach { drawing ->
        if (drawing.points.size >= 2) {
            Polyline(
                points = drawing.points.map(GeoPoint::toLatLng),
                color = DRAWING_LINE_COLOR,
                lineWidth = DRAWING_LINE_WIDTH,
            )
        }
    }

    if (canvasState.activeStroke.size >= 2) {
        Polyline(
            points = canvasState.activeStroke.map(GeoPoint::toLatLng),
            color = ACTIVE_DRAWING_LINE_COLOR,
            lineWidth = DRAWING_LINE_WIDTH,
        )
    }
}
