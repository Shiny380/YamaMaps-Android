package com.example.mapapp.draw

import android.graphics.PointF
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import kotlin.math.hypot

internal data class PendingStroke(
    val screenX: Float,
    val screenY: Float,
    val mapPoint: GeoPoint,
)

internal fun hasDraggedBeyondTouchSlop(
    pendingStroke: PendingStroke,
    x: Float,
    y: Float,
    touchSlop: Float,
): Boolean = hypot(x - pendingStroke.screenX, y - pendingStroke.screenY) > touchSlop

private class GestureForwardingState {
    var isDelegatingToMap: Boolean = false
    var ignoreSinglePointerUntilUp: Boolean = false
    var pendingStroke: PendingStroke? = null

    fun reset() {
        isDelegatingToMap = false
        ignoreSinglePointerUntilUp = false
        pendingStroke = null
    }
}

@Composable
fun DrawingGestureOverlay(
    mapView: MapView,
    map: MapLibreMap?,
    canvasState: DrawingCanvasState,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val forwardingState = remember { GestureForwardingState() }
    val touchSlop = remember(mapView) {
        ViewConfiguration.get(mapView.context).scaledTouchSlop.toFloat()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInteropFilter { event ->
                if (!enabled) {
                    forwardingState.reset()
                    return@pointerInteropFilter false
                }

                when (canvasState.selectedMode) {
                    DrawMode.HAND -> {
                        canvasState.cancelActiveStroke()
                        forwardingState.reset()
                        mapView.onTouchEvent(event)
                        true
                    }

                    DrawMode.PENCIL,
                    DrawMode.ERASER -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleFreehandLineGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                        )
                    }

                    DrawMode.LINE -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleTapToAddGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                            touchSlop = touchSlop,
                        )
                    }

                    DrawMode.POLYGON -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleTapToAddGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                            touchSlop = touchSlop,
                        )
                    }

                    DrawMode.RECTANGLE,
                    DrawMode.ELLIPSE -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleDragShapeGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                        )
                    }
                }
            },
    )
}

private fun handleTapToAddGesture(
    event: MotionEvent,
    mapView: MapView,
    map: MapLibreMap,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
    touchSlop: Float,
): Boolean {
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            forwardingState.isDelegatingToMap = false
            forwardingState.ignoreSinglePointerUntilUp = false
            forwardingState.pendingStroke = projectOffset(map, event.x, event.y)?.let { mapPoint ->
                PendingStroke(
                    screenX = event.x,
                    screenY = event.y,
                    mapPoint = mapPoint,
                )
            }
        }

        MotionEvent.ACTION_MOVE -> {
            if (forwardingState.isDelegatingToMap) {
                forwardMotionEventToMap(mapView = mapView, event = event)
            } else {
                val pending = forwardingState.pendingStroke
                if (pending != null && hasDraggedBeyondTouchSlop(
                        pending,
                        event.x,
                        event.y,
                        touchSlop
                    )
                ) {
                    forwardingState.ignoreSinglePointerUntilUp = true
                    dispatchSyntheticDownToMap(mapView, event)
                    forwardingState.isDelegatingToMap = true
                    forwardMotionEventToMap(mapView = mapView, event = event)
                }
            }
        }

        MotionEvent.ACTION_POINTER_DOWN -> {
            if (event.pointerCount >= 2) {
                forwardingState.pendingStroke = null
                forwardingState.ignoreSinglePointerUntilUp = true
                if (!forwardingState.isDelegatingToMap) {
                    dispatchSyntheticDownToMap(mapView, event)
                    forwardingState.isDelegatingToMap = true
                }
                forwardMotionEventToMap(
                    mapView = mapView,
                    event = event,
                    action = event.action,
                )
            }
        }

        MotionEvent.ACTION_POINTER_UP -> {
            if (forwardingState.isDelegatingToMap) {
                forwardMotionEventToMap(
                    mapView = mapView,
                    event = event,
                    action = event.action,
                )
                dispatchCancelToMap(mapView, event)
                forwardingState.isDelegatingToMap = false
            }
            forwardingState.pendingStroke = null
            forwardingState.ignoreSinglePointerUntilUp = true
        }

        MotionEvent.ACTION_UP -> {
            if (!forwardingState.isDelegatingToMap && !forwardingState.ignoreSinglePointerUntilUp) {
                val tap = ScreenPoint(event.x, event.y)
                val didSelect = if (!canvasState.hasActiveStroke) {
                    trySelectCompletedDrawingAtTap(
                        canvasState = canvasState,
                        map = map,
                        tap = tap,
                    )
                } else {
                    false
                }

                if (!didSelect) {
                    projectOffset(map, event.x, event.y)?.let(canvasState::appendPoint)
                }
            }
            forwardingState.reset()
        }

        MotionEvent.ACTION_CANCEL -> {
            if (forwardingState.isDelegatingToMap) {
                dispatchCancelToMap(mapView, event)
            }
            forwardingState.reset()
        }
    }

    return true
}

private fun handleFreehandLineGesture(
    event: MotionEvent,
    mapView: MapView,
    map: MapLibreMap,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
): Boolean {
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            forwardingState.reset()
            projectOffset(map, event.x, event.y)?.let(canvasState::startStroke)
        }

        MotionEvent.ACTION_MOVE -> {
            when {
                forwardingState.isDelegatingToMap -> {
                    forwardMotionEventToMap(mapView = mapView, event = event)
                }

                event.pointerCount == 1 && !forwardingState.ignoreSinglePointerUntilUp -> {
                    projectOffset(map, event.x, event.y)?.let(canvasState::appendPoint)
                }
            }
        }

        MotionEvent.ACTION_POINTER_DOWN -> {
            if (event.pointerCount >= 2) {
                canvasState.cancelActiveStroke()
                forwardingState.ignoreSinglePointerUntilUp = true
                if (!forwardingState.isDelegatingToMap) {
                    dispatchSyntheticDownToMap(mapView, event)
                    forwardingState.isDelegatingToMap = true
                }
                forwardMotionEventToMap(
                    mapView = mapView,
                    event = event,
                    action = event.action,
                )
            }
        }

        MotionEvent.ACTION_POINTER_UP -> {
            if (forwardingState.isDelegatingToMap) {
                forwardMotionEventToMap(
                    mapView = mapView,
                    event = event,
                    action = event.action,
                )
                dispatchCancelToMap(mapView, event)
                forwardingState.isDelegatingToMap = false
            }
            forwardingState.ignoreSinglePointerUntilUp = true
        }

        MotionEvent.ACTION_UP -> {
            if (!forwardingState.isDelegatingToMap && !forwardingState.ignoreSinglePointerUntilUp) {
                canvasState.finishStroke()
            } else {
                canvasState.cancelActiveStroke()
            }
            forwardingState.reset()
        }

        MotionEvent.ACTION_CANCEL -> {
            if (forwardingState.isDelegatingToMap) {
                dispatchCancelToMap(mapView, event)
            }
            canvasState.cancelActiveStroke()
            forwardingState.reset()
        }
    }

    return true
}

private fun handleDragShapeGesture(
    event: MotionEvent,
    mapView: MapView,
    map: MapLibreMap,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
): Boolean {
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            forwardingState.reset()
            projectOffset(map, event.x, event.y)?.let(canvasState::startStroke)
        }

        MotionEvent.ACTION_MOVE -> {
            when {
                forwardingState.isDelegatingToMap -> {
                    forwardMotionEventToMap(mapView = mapView, event = event)
                }

                event.pointerCount == 1 -> {
                    projectOffset(map, event.x, event.y)?.let(canvasState::updateDragPoint)
                }
            }
        }

        MotionEvent.ACTION_POINTER_DOWN -> {
            if (event.pointerCount >= 2) {
                canvasState.cancelActiveStroke()
                if (!forwardingState.isDelegatingToMap) {
                    dispatchSyntheticDownToMap(mapView, event)
                    forwardingState.isDelegatingToMap = true
                }
                forwardMotionEventToMap(
                    mapView = mapView,
                    event = event,
                    action = event.action,
                )
            }
        }

        MotionEvent.ACTION_POINTER_UP -> {
            if (forwardingState.isDelegatingToMap) {
                forwardMotionEventToMap(
                    mapView = mapView,
                    event = event,
                    action = event.action,
                )
                dispatchCancelToMap(mapView, event)
                forwardingState.isDelegatingToMap = false
            }
        }

        MotionEvent.ACTION_UP -> {
            if (!forwardingState.isDelegatingToMap) {
                canvasState.finishStroke()
            } else {
                canvasState.cancelActiveStroke()
            }
            forwardingState.reset()
        }

        MotionEvent.ACTION_CANCEL -> {
            if (forwardingState.isDelegatingToMap) {
                dispatchCancelToMap(mapView, event)
            }
            canvasState.cancelActiveStroke()
            forwardingState.reset()
        }
    }

    return true
}

private fun trySelectCompletedDrawingAtTap(
    canvasState: DrawingCanvasState,
    map: MapLibreMap,
    tap: ScreenPoint,
): Boolean {
    if (canvasState.selectedMode == DrawMode.ERASER || canvasState.selectedMode == DrawMode.HAND) {
        canvasState.clearSelectionState()
        return false
    }

    val projectedDrawings = canvasState.drawings.map { drawing ->
        ProjectedDrawing(
            drawing = drawing,
            points = drawing.points.mapNotNull { point ->
                map.projection.toScreenLocation(point.toLatLng())?.let { projected ->
                    ScreenPoint(projected.x, projected.y)
                }
            },
        )
    }.filter { it.points.size >= 2 }

    val hit = resolvePreferredHitTarget(tap = tap, projectedDrawings = projectedDrawings)
    if (hit != null) {
        when (val target = hit.target) {
            is DrawingHitTarget.DrawingBody -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return true
            }

            is DrawingHitTarget.Vertex -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return true
            }

            is DrawingHitTarget.Endpoint -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return true
            }

            is DrawingHitTarget.Segment -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return true
            }

            DrawingHitTarget.LocationPuck -> Unit
        }
    }

    canvasState.clearSelectionState()
    return false
}

private fun resolvePreferredHitTarget(
    tap: ScreenPoint,
    projectedDrawings: List<ProjectedDrawing>,
): DrawingHitResult? {
    val vertexHits = projectedDrawings.mapNotNull { drawing ->
        DrawingHitTesting.nearestVertexHit(tap = tap, drawing = drawing)
    }
    val endpointHits = projectedDrawings.mapNotNull { drawing ->
        DrawingHitTesting.nearestEndpointHit(tap = tap, drawing = drawing)
    }
    val segmentHits = projectedDrawings.mapNotNull { drawing ->
        DrawingHitTesting.nearestSegmentHit(tap = tap, drawing = drawing)
    }
    val bodyHit = DrawingHitTesting.nearestDrawingBodyHit(tap = tap, drawings = projectedDrawings)

    return vertexHits.minByOrNull(DrawingHitResult::distancePx)
        ?: endpointHits.minByOrNull(DrawingHitResult::distancePx)
        ?: segmentHits.minByOrNull(DrawingHitResult::distancePx)
        ?: bodyHit
}

private fun dispatchSyntheticDownToMap(
    mapView: MapView,
    event: MotionEvent,
) {
    val pointerProperties = arrayOf(MotionEvent.PointerProperties())
    val pointerCoords = arrayOf(MotionEvent.PointerCoords())
    event.getPointerProperties(0, pointerProperties[0])
    event.getPointerCoords(0, pointerCoords[0])

    MotionEvent.obtain(
        event.downTime,
        event.eventTime,
        MotionEvent.ACTION_DOWN,
        1,
        pointerProperties,
        pointerCoords,
        event.metaState,
        event.buttonState,
        event.xPrecision,
        event.yPrecision,
        event.deviceId,
        event.edgeFlags,
        event.source,
        event.flags,
    ).also { downEvent ->
        mapView.onTouchEvent(downEvent)
        downEvent.recycle()
    }
}

private fun forwardMotionEventToMap(
    mapView: MapView,
    event: MotionEvent,
    action: Int = event.action,
) {
    MotionEvent.obtainNoHistory(event).also { forwardedEvent ->
        forwardedEvent.action = action
        mapView.onTouchEvent(forwardedEvent)
        forwardedEvent.recycle()
    }
}

private fun dispatchCancelToMap(
    mapView: MapView,
    event: MotionEvent,
) {
    MotionEvent.obtainNoHistory(event).also { cancelEvent ->
        cancelEvent.action = MotionEvent.ACTION_CANCEL
        mapView.onTouchEvent(cancelEvent)
        cancelEvent.recycle()
    }
}

private fun projectOffset(
    map: MapLibreMap,
    x: Float,
    y: Float,
): GeoPoint? = map.projection.fromScreenLocation(PointF(x, y))?.let(GeoPoint::fromLatLng)
