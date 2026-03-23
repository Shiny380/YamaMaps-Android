package com.example.mapapp.draw

import android.graphics.PointF
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import org.maplibre.android.maps.MapLibreMap

@Composable
fun DrawingGestureOverlay(
    map: MapLibreMap?,
    canvasState: DrawingCanvasState,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(enabled, canvasState.selectedMode, map) {
                if (!enabled || map == null) {
                    return@pointerInput
                }

                detectDragGestures(
                    onDragStart = { offset ->
                        projectOffset(map, offset.x, offset.y)?.let { geoPoint ->
                            canvasState.startStroke(geoPoint)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        projectOffset(map, change.position.x, change.position.y)?.let { geoPoint ->
                            canvasState.appendPoint(geoPoint)
                        }
                    },
                    onDragCancel = {
                        canvasState.cancelActiveStroke()
                    },
                    onDragEnd = {
                        canvasState.finishStroke()
                    },
                )
            },
    )
}

private fun projectOffset(
    map: MapLibreMap,
    x: Float,
    y: Float,
): GeoPoint? = map.projection.fromScreenLocation(PointF(x, y))?.let(GeoPoint::fromLatLng)
