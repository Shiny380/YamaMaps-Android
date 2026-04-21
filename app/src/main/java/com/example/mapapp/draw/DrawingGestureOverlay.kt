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

private data class PendingHandleDrag(
    val screenX: Float,
    val screenY: Float,
    val target: GestureHandleTarget,
    val lastMapPoint: GeoPoint?,
)

private enum class ActiveStrokeEndpointHandle {
    START,
    END,
}

private sealed interface GestureHandleTarget {
    data class DrawingHandle(val target: DrawingHitTarget) : GestureHandleTarget
    data class ActiveStrokeEndpoint(val endpoint: ActiveStrokeEndpointHandle) : GestureHandleTarget
}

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
    var pendingHandleDrag: PendingHandleDrag? = null
    var activeHandleDrag: PendingHandleDrag? = null

    fun reset() {
        isDelegatingToMap = false
        ignoreSinglePointerUntilUp = false
        pendingStroke = null
        pendingHandleDrag = null
        activeHandleDrag = null
    }
}

private val PASS_THROUGH_BODY_DRAGGABLE_MODES = emptySet<DrawMode>()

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
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleHandGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                            touchSlop = touchSlop,
                        )
                    }

                    DrawMode.ERASER -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleDragStrokeGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                            touchSlop = touchSlop,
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
                            touchSlop = touchSlop,
                        )
                    }
                }
            },
    )
}

private fun handleHandGesture(
    event: MotionEvent,
    mapView: MapView,
    map: MapLibreMap,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
    touchSlop: Float,
): Boolean {
    canvasState.cancelActiveStroke()

    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            forwardingState.reset()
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
                        pendingStroke = pending,
                        x = event.x,
                        y = event.y,
                        touchSlop = touchSlop,
                    )
                ) {
                    forwardingState.ignoreSinglePointerUntilUp = true
                    dispatchSyntheticDownToMap(
                        mapView = mapView,
                        event = event,
                        x = pending.screenX,
                        y = pending.screenY,
                    )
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
                    dispatchSyntheticDownToMap(mapView = mapView, event)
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
                dispatchCancelToMap(mapView = mapView, event = event)
                forwardingState.isDelegatingToMap = false
            }
            forwardingState.pendingStroke = null
            forwardingState.ignoreSinglePointerUntilUp = true
        }

        MotionEvent.ACTION_UP -> {
            if (forwardingState.isDelegatingToMap) {
                forwardMotionEventToMap(mapView = mapView, event = event)
            } else if (!forwardingState.ignoreSinglePointerUntilUp) {
                trySelectCompletedDrawingAtTap(
                    canvasState = canvasState,
                    map = map,
                    tap = ScreenPoint(event.x, event.y),
                )
            }
            forwardingState.reset()
        }

        MotionEvent.ACTION_CANCEL -> {
            if (forwardingState.isDelegatingToMap) {
                dispatchCancelToMap(mapView = mapView, event = event)
            }
            forwardingState.reset()
        }
    }

    return true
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
            if (shouldPassTouchThroughToSelectedDrawingBody(
                    canvasState = canvasState,
                    map = map,
                    touch = ScreenPoint(event.x, event.y),
                )
            ) {
                forwardingState.reset()
                return false
            }
            forwardingState.isDelegatingToMap = false
            forwardingState.ignoreSinglePointerUntilUp = false
            forwardingState.pendingHandleDrag = (
                    resolveActiveStrokeDraggableHandleTarget(
                        canvasState = canvasState,
                        map = map,
                        touch = ScreenPoint(event.x, event.y),
                    ) ?: resolveSelectedDraggableHandleTarget(
                        canvasState = canvasState,
                        map = map,
                        touch = ScreenPoint(event.x, event.y),
                    )
                    )?.let { target ->
                    PendingHandleDrag(
                        screenX = event.x,
                        screenY = event.y,
                        target = target,
                        lastMapPoint = projectOffset(map, event.x, event.y),
                    )
                }
            forwardingState.pendingStroke = projectOffset(map, event.x, event.y)?.let { mapPoint ->
                PendingStroke(
                    screenX = event.x,
                    screenY = event.y,
                    mapPoint = mapPoint,
                )
            }
        }

        MotionEvent.ACTION_MOVE -> {
            if (handleSelectedHandleDragMove(
                    event = event,
                    map = map,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                    touchSlop = touchSlop,
                )
            ) {
                // Handle dragging is managed entirely by the overlay.
            } else if (forwardingState.isDelegatingToMap) {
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
                    dispatchSyntheticDownToMap(
                        mapView = mapView,
                        event = event,
                        x = pending.screenX,
                        y = pending.screenY,
                    )
                    forwardingState.isDelegatingToMap = true
                    forwardMotionEventToMap(mapView = mapView, event = event)
                }
            }
        }

        MotionEvent.ACTION_POINTER_DOWN -> {
            if (event.pointerCount >= 2) {
                cancelHandleDragLineContinuation(
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                )
                endActiveHandleEditTransaction(canvasState)
                forwardingState.pendingHandleDrag = null
                forwardingState.activeHandleDrag = null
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
            endActiveHandleEditTransaction(canvasState)
            forwardingState.pendingHandleDrag = null
            forwardingState.activeHandleDrag = null
            forwardingState.pendingStroke = null
            forwardingState.ignoreSinglePointerUntilUp = true
        }

        MotionEvent.ACTION_UP -> {
            if (finishSelectedHandleInteraction(
                    event = event,
                    map = map,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                )
            ) {
                forwardingState.reset()
            } else if (!forwardingState.isDelegatingToMap && !forwardingState.ignoreSinglePointerUntilUp) {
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
            cancelHandleDragLineContinuation(
                canvasState = canvasState,
                forwardingState = forwardingState,
            )
            endActiveHandleEditTransaction(canvasState)
            forwardingState.reset()
        }
    }

    return true
}

private fun handleDragStrokeGesture(
    event: MotionEvent,
    mapView: MapView,
    map: MapLibreMap,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
    touchSlop: Float,
): Boolean {
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            if (shouldPassTouchThroughToSelectedDrawingBody(
                    canvasState = canvasState,
                    map = map,
                    touch = ScreenPoint(event.x, event.y),
                )
            ) {
                forwardingState.reset()
                return false
            }
            forwardingState.reset()
            forwardingState.pendingHandleDrag = resolveSelectedDraggableHandleTarget(
                canvasState = canvasState,
                map = map,
                touch = ScreenPoint(event.x, event.y),
            )?.let { target ->
                PendingHandleDrag(
                    screenX = event.x,
                    screenY = event.y,
                    target = target,
                    lastMapPoint = projectOffset(map, event.x, event.y),
                )
            }
            forwardingState.pendingStroke = projectOffset(map, event.x, event.y)?.let { mapPoint ->
                PendingStroke(
                    screenX = event.x,
                    screenY = event.y,
                    mapPoint = mapPoint,
                )
            }
        }

        MotionEvent.ACTION_MOVE -> {
            when {
                handleSelectedHandleDragMove(
                    event = event,
                    map = map,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                    touchSlop = touchSlop,
                ) -> Unit

                forwardingState.isDelegatingToMap -> {
                    forwardMotionEventToMap(mapView = mapView, event = event)
                }

                event.pointerCount == 1 && !forwardingState.ignoreSinglePointerUntilUp -> {
                    val pending = forwardingState.pendingStroke
                    if (!canvasState.hasActiveStroke && pending != null && hasDraggedBeyondTouchSlop(
                            pendingStroke = pending,
                            x = event.x,
                            y = event.y,
                            touchSlop = touchSlop,
                        )
                    ) {
                        canvasState.startStroke(pending.mapPoint)
                    }

                    if (canvasState.hasActiveStroke) {
                        projectOffset(map, event.x, event.y)?.let(canvasState::appendPoint)
                    }
                }
            }
        }

        MotionEvent.ACTION_POINTER_DOWN -> {
            if (event.pointerCount >= 2) {
                canvasState.cancelActiveStroke()
                endActiveHandleEditTransaction(canvasState)
                forwardingState.pendingHandleDrag = null
                forwardingState.activeHandleDrag = null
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
            endActiveHandleEditTransaction(canvasState)
            forwardingState.pendingHandleDrag = null
            forwardingState.activeHandleDrag = null
            forwardingState.pendingStroke = null
            forwardingState.ignoreSinglePointerUntilUp = true
        }

        MotionEvent.ACTION_UP -> {
            if (finishSelectedHandleInteraction(
                    event = event,
                    map = map,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                )
            ) {
                forwardingState.reset()
            } else if (!forwardingState.isDelegatingToMap && !forwardingState.ignoreSinglePointerUntilUp) {
                if (canvasState.hasActiveStroke) {
                    canvasState.finishStroke()
                } else {
                    trySelectCompletedDrawingAtTap(
                        canvasState = canvasState,
                        map = map,
                        tap = ScreenPoint(event.x, event.y),
                    )
                }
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
            endActiveHandleEditTransaction(canvasState)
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
    touchSlop: Float,
): Boolean {
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            if (shouldPassTouchThroughToSelectedDrawingBody(
                    canvasState = canvasState,
                    map = map,
                    touch = ScreenPoint(event.x, event.y),
                )
            ) {
                forwardingState.reset()
                return false
            }
            forwardingState.reset()
            forwardingState.pendingHandleDrag = resolveSelectedDraggableHandleTarget(
                canvasState = canvasState,
                map = map,
                touch = ScreenPoint(event.x, event.y),
            )?.let { target ->
                PendingHandleDrag(
                    screenX = event.x,
                    screenY = event.y,
                    target = target,
                    lastMapPoint = projectOffset(map, event.x, event.y),
                )
            }
            forwardingState.pendingStroke = projectOffset(map, event.x, event.y)?.let { mapPoint ->
                PendingStroke(
                    screenX = event.x,
                    screenY = event.y,
                    mapPoint = mapPoint,
                )
            }
        }

        MotionEvent.ACTION_MOVE -> {
            when {
                handleSelectedHandleDragMove(
                    event = event,
                    map = map,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                    touchSlop = touchSlop,
                ) -> Unit

                forwardingState.isDelegatingToMap -> {
                    forwardMotionEventToMap(mapView = mapView, event = event)
                }

                event.pointerCount == 1 && !forwardingState.ignoreSinglePointerUntilUp -> {
                    val pending = forwardingState.pendingStroke
                    if (!canvasState.hasActiveStroke && pending != null && hasDraggedBeyondTouchSlop(
                            pendingStroke = pending,
                            x = event.x,
                            y = event.y,
                            touchSlop = touchSlop,
                        )
                    ) {
                        canvasState.startStroke(
                            point = pending.mapPoint,
                            rotationDegrees = -map.cameraPosition.bearing,
                        )
                    }

                    if (canvasState.hasActiveStroke) {
                        projectOffset(map, event.x, event.y)?.let(canvasState::updateDragPoint)
                    }
                }
            }
        }

        MotionEvent.ACTION_POINTER_DOWN -> {
            if (event.pointerCount >= 2) {
                canvasState.cancelActiveStroke()
                endActiveHandleEditTransaction(canvasState)
                forwardingState.pendingHandleDrag = null
                forwardingState.activeHandleDrag = null
                forwardingState.pendingStroke = null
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
            endActiveHandleEditTransaction(canvasState)
            forwardingState.pendingHandleDrag = null
            forwardingState.activeHandleDrag = null
            forwardingState.pendingStroke = null
            forwardingState.ignoreSinglePointerUntilUp = true
        }

        MotionEvent.ACTION_UP -> {
            if (finishSelectedHandleInteraction(
                    event = event,
                    map = map,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                )
            ) {
                forwardingState.reset()
            } else if (!forwardingState.isDelegatingToMap && !forwardingState.ignoreSinglePointerUntilUp) {
                if (canvasState.hasActiveStroke) {
                    canvasState.finishStroke()
                } else {
                    trySelectCompletedDrawingAtTap(
                        canvasState = canvasState,
                        map = map,
                        tap = ScreenPoint(event.x, event.y),
                    )
                }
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
            endActiveHandleEditTransaction(canvasState)
            forwardingState.reset()
        }
    }

    return true
}

private fun handleSelectedHandleDragMove(
    event: MotionEvent,
    map: MapLibreMap,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
    touchSlop: Float,
): Boolean {
    val activeDrag = forwardingState.activeHandleDrag
    if (activeDrag != null) {
        projectOffset(map, event.x, event.y)?.let { newPoint ->
            forwardingState.activeHandleDrag = updateDrawingForHandleDrag(
                canvasState = canvasState,
                drag = activeDrag,
                newPoint = newPoint,
            )
        }
        return true
    }

    val pendingHandle = forwardingState.pendingHandleDrag ?: return false
    if (!hasDraggedBeyondTouchSlop(pendingHandle.asPendingStroke(), event.x, event.y, touchSlop)) {
        return true
    }

    forwardingState.pendingHandleDrag = null
    maybeBeginLineEndpointContinuation(
        canvasState = canvasState,
        target = pendingHandle.target,
    )
    beginHandleEditTransactionIfNeeded(
        canvasState = canvasState,
        target = pendingHandle.target,
    )
    forwardingState.activeHandleDrag = pendingHandle
    projectOffset(map, event.x, event.y)?.let { newPoint ->
        forwardingState.activeHandleDrag = updateDrawingForHandleDrag(
            canvasState = canvasState,
            drag = pendingHandle,
            newPoint = newPoint,
        )
    }
    return true
}

private fun finishSelectedHandleInteraction(
    event: MotionEvent,
    map: MapLibreMap,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
): Boolean {
    val activeDrag = forwardingState.activeHandleDrag
    if (activeDrag != null) {
        projectOffset(map, event.x, event.y)?.let { newPoint ->
            forwardingState.activeHandleDrag = updateDrawingForHandleDrag(
                canvasState = canvasState,
                drag = activeDrag,
                newPoint = newPoint,
            )
        }
        if (isLineEndpointContinuationActive(canvasState, activeDrag.target)) {
            canvasState.finishStroke()
        } else {
            endActiveHandleEditTransaction(canvasState)
        }
        return true
    }

    val pendingHandle = forwardingState.pendingHandleDrag ?: return false
    if (pendingHandle.target is GestureHandleTarget.ActiveStrokeEndpoint) {
        return true
    }
    return trySelectCompletedDrawingAtTap(
        canvasState = canvasState,
        map = map,
        tap = ScreenPoint(event.x, event.y),
    ).also {
        if (!it) {
            forwardingState.pendingHandleDrag = null
        }
    }
}

private fun updateDrawingForHandleDrag(
    canvasState: DrawingCanvasState,
    drag: PendingHandleDrag,
    newPoint: GeoPoint,
): PendingHandleDrag {
    when (val target = drag.target) {
        is GestureHandleTarget.ActiveStrokeEndpoint -> {
            if (canvasState.selectedMode == DrawMode.LINE && canvasState.hasActiveStroke) {
                canvasState.appendPoint(newPoint)
            }
        }

        is GestureHandleTarget.DrawingHandle -> {
            when (val drawingTarget = target.target) {
                is DrawingHitTarget.Vertex -> {
                    canvasState.updateDrawingVertex(
                        drawingId = drawingTarget.drawingId,
                        vertexIndex = drawingTarget.vertexIndex,
                        newPoint = newPoint,
                    )
                }

                is DrawingHitTarget.Endpoint -> {
                    if (isLineEndpointContinuationActive(
                            canvasState,
                            GestureHandleTarget.DrawingHandle(drawingTarget),
                        )
                    ) {
                        canvasState.appendPoint(newPoint)
                    } else {
                        canvasState.updateDrawingVertex(
                            drawingId = drawingTarget.drawingId,
                            vertexIndex = drawingTarget.endpointIndex,
                            newPoint = newPoint,
                        )
                    }
                }

                is DrawingHitTarget.RectangleCorner -> {
                    canvasState.updateRectangleCorner(
                        drawingId = drawingTarget.drawingId,
                        corner = drawingTarget.corner,
                        newPoint = newPoint,
                    )
                }

                is DrawingHitTarget.EllipseAxisHandle -> {
                    canvasState.updateEllipseAxisHandle(
                        drawingId = drawingTarget.drawingId,
                        axis = drawingTarget.axis,
                        newPoint = newPoint,
                    )
                }

                is DrawingHitTarget.ShapeRotateHandle -> {
                    canvasState.updateShapeRotation(
                        drawingId = drawingTarget.drawingId,
                        newHandlePoint = newPoint,
                    )
                }

                is DrawingHitTarget.EllipseCenter,
                is DrawingHitTarget.DrawingBody -> {
                    val previousPoint =
                        drag.lastMapPoint ?: return drag.copy(lastMapPoint = newPoint)
                    canvasState.translateDrawing(
                        drawingId = when (drawingTarget) {
                            is DrawingHitTarget.EllipseCenter -> drawingTarget.drawingId
                            is DrawingHitTarget.DrawingBody -> drawingTarget.drawingId
                            else -> error("Unexpected target")
                        },
                        target = drawingTarget,
                        deltaLatitude = newPoint.latitude - previousPoint.latitude,
                        deltaLongitude = newPoint.longitude - previousPoint.longitude,
                    )
                }

                is DrawingHitTarget.Segment,
                DrawingHitTarget.LocationPuck -> Unit
            }
        }
    }

    return drag.copy(lastMapPoint = newPoint)
}

private fun maybeBeginLineEndpointContinuation(
    canvasState: DrawingCanvasState,
    target: GestureHandleTarget,
) {
    when (target) {
        is GestureHandleTarget.ActiveStrokeEndpoint -> {
            if (canvasState.selectedMode != DrawMode.LINE || !canvasState.hasActiveStroke) return
            if (target.endpoint == ActiveStrokeEndpointHandle.START) {
                canvasState.reverseActiveStroke()
            }
        }

        is GestureHandleTarget.DrawingHandle -> {
            val drawingTarget = target.target
            if (drawingTarget !is DrawingHitTarget.Endpoint) return
            if (canvasState.selectedMode != DrawMode.LINE) return
            if (canvasState.continuedDrawingSession != null) return
            canvasState.beginContinuation(drawingTarget)
        }
    }
}

private fun beginHandleEditTransactionIfNeeded(
    canvasState: DrawingCanvasState,
    target: GestureHandleTarget,
) {
    val drawingTarget = (target as? GestureHandleTarget.DrawingHandle)?.target ?: return
    if (isLineEndpointContinuationActive(canvasState, target)) {
        return
    }
    canvasState.beginEditTransaction(drawingTarget)
}

private fun isLineEndpointContinuationActive(
    canvasState: DrawingCanvasState,
    target: GestureHandleTarget,
): Boolean =
    target is GestureHandleTarget.DrawingHandle &&
            target.target is DrawingHitTarget.Endpoint &&
            canvasState.selectedMode == DrawMode.LINE &&
            canvasState.continuedDrawingSession?.sourceDrawingId == target.target.drawingId

private fun cancelHandleDragLineContinuation(
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
) {
    val activeTarget = forwardingState.activeHandleDrag?.target ?: return
    if (isLineEndpointContinuationActive(canvasState, activeTarget)) {
        canvasState.cancelActiveStroke()
    }
}

private fun endActiveHandleEditTransaction(
    canvasState: DrawingCanvasState,
) {
    if (canvasState.activeEditTransaction != null) {
        canvasState.endEditTransaction()
    }
}

private fun PendingHandleDrag.asPendingStroke(): PendingStroke = PendingStroke(
    screenX = screenX,
    screenY = screenY,
    mapPoint = GeoPoint(0.0, 0.0),
)

internal fun shouldPassTouchThroughToSelectedDrawingBody(
    canvasState: DrawingCanvasState,
    map: MapLibreMap,
    touch: ScreenPoint,
): Boolean {
    val selectedDrawingId = canvasState.selectedDrawingId ?: return false
    if (canvasState.hasActiveStroke) return false

    val selectedDrawing =
        canvasState.drawings.firstOrNull { it.id == selectedDrawingId } ?: return false
    val projectedDrawing = selectedDrawing.toProjectedDrawing(map) ?: return false
    val hit = resolvePreferredHitTarget(
        tap = touch,
        projectedDrawings = listOf(projectedDrawing),
    ) ?: return false

    return shouldPassTouchThroughToHitTarget(
        selectedDrawingId = selectedDrawingId,
        selectedDrawingMode = selectedDrawing.mode,
        hitTarget = hit.target,
    )
}

internal fun shouldPassTouchThroughToHitTarget(
    selectedDrawingId: Long,
    selectedDrawingMode: DrawMode,
    hitTarget: DrawingHitTarget,
): Boolean = when (hitTarget) {
    is DrawingHitTarget.Vertex -> false
    is DrawingHitTarget.Endpoint -> false
    is DrawingHitTarget.RectangleCorner -> false
    is DrawingHitTarget.EllipseCenter -> false
    is DrawingHitTarget.EllipseAxisHandle -> false
    is DrawingHitTarget.ShapeRotateHandle -> false
    is DrawingHitTarget.DrawingBody ->
        hitTarget.drawingId == selectedDrawingId &&
                selectedDrawingMode in PASS_THROUGH_BODY_DRAGGABLE_MODES

    is DrawingHitTarget.Segment -> false
    DrawingHitTarget.LocationPuck -> false
}

private fun resolveSelectedDraggableHandleTarget(
    canvasState: DrawingCanvasState,
    map: MapLibreMap,
    touch: ScreenPoint,
): GestureHandleTarget? {
    val selectedDrawingId = canvasState.selectedDrawingId ?: return null
    if (canvasState.hasActiveStroke) return null

    val selectedDrawing =
        canvasState.drawings.firstOrNull { it.id == selectedDrawingId } ?: return null
    if (selectedDrawing.isParametricShape()) {
        val handleHit = resolveParametricHandleHit(
            drawing = selectedDrawing,
            map = map,
            tap = touch,
        )
        if (handleHit != null) {
            return GestureHandleTarget.DrawingHandle(handleHit.target)
        }

        val projectedDrawing = selectedDrawing.toProjectedDrawing(map) ?: return null
        return (DrawingHitTesting.nearestDrawingBodyHit(
            tap = touch,
            drawings = listOf(projectedDrawing),
        )?.target as? DrawingHitTarget.DrawingBody)?.takeIf { it.drawingId == selectedDrawingId }
            ?.let(GestureHandleTarget::DrawingHandle)
    }

    val projectedDrawing = selectedDrawing.toProjectedDrawing(map) ?: return null
    val hit = resolvePreferredHitTarget(
        tap = touch,
        projectedDrawings = listOf(projectedDrawing),
    ) ?: return null

    return when (val target = hit.target) {
        is DrawingHitTarget.Vertex -> target.takeIf { it.drawingId == selectedDrawingId }
            ?.let(GestureHandleTarget::DrawingHandle)

        is DrawingHitTarget.Endpoint -> target.takeIf { it.drawingId == selectedDrawingId }
            ?.let(GestureHandleTarget::DrawingHandle)

        is DrawingHitTarget.DrawingBody ->
            target.takeIf {
                it.drawingId == selectedDrawingId &&
                        selectedDrawing.mode == DrawMode.POLYGON
            }?.let(GestureHandleTarget::DrawingHandle)

        is DrawingHitTarget.Segment,
        is DrawingHitTarget.RectangleCorner,
        is DrawingHitTarget.EllipseCenter,
        is DrawingHitTarget.EllipseAxisHandle,
        is DrawingHitTarget.ShapeRotateHandle,
        DrawingHitTarget.LocationPuck -> null
    }
}

private fun resolveActiveStrokeDraggableHandleTarget(
    canvasState: DrawingCanvasState,
    map: MapLibreMap,
    touch: ScreenPoint,
): GestureHandleTarget? {
    if (canvasState.selectedMode != DrawMode.LINE || !canvasState.hasActiveStroke) return null
    val (startPoint, endPoint) = canvasState.activeStrokeHighlightPoints()
    val start = startPoint ?: return null
    val end = endPoint ?: return null
    if (start == end) return null

    val startScreen = map.projection.toScreenLocation(start.toLatLng()) ?: return null
    val endScreen = map.projection.toScreenLocation(end.toLatLng()) ?: return null
    val projectedHandles = listOf(
        ProjectedHandle(
            target = DrawingHitTarget.Endpoint(drawingId = -1L, endpointIndex = 0),
            point = ScreenPoint(startScreen.x, startScreen.y),
        ),
        ProjectedHandle(
            target = DrawingHitTarget.Endpoint(drawingId = -1L, endpointIndex = 1),
            point = ScreenPoint(endScreen.x, endScreen.y),
        ),
    )
    val hit =
        DrawingHitTesting.nearestHandleHit(tap = touch, handles = projectedHandles) ?: return null
    return when ((hit.target as DrawingHitTarget.Endpoint).endpointIndex) {
        0 -> GestureHandleTarget.ActiveStrokeEndpoint(ActiveStrokeEndpointHandle.START)
        else -> GestureHandleTarget.ActiveStrokeEndpoint(ActiveStrokeEndpointHandle.END)
    }
}

private fun resolveParametricHandleHit(
    drawing: MapDrawing,
    map: MapLibreMap,
    tap: ScreenPoint,
): DrawingHitResult? {
    val projectedHandles = drawing.parametricEditHandles().mapNotNull { handle ->
        map.projection.toScreenLocation(handle.point.toLatLng())?.let { screenPoint ->
            ProjectedHandle(
                target = handle.target,
                point = ScreenPoint(screenPoint.x, screenPoint.y),
            )
        }
    }
    return DrawingHitTesting.nearestHandleHit(
        tap = tap,
        handles = projectedHandles,
    )
}

private fun trySelectCompletedDrawingAtTap(
    canvasState: DrawingCanvasState,
    map: MapLibreMap,
    tap: ScreenPoint,
): Boolean {
    val projectedDrawings = canvasState.drawings.mapNotNull { drawing ->
        drawing.toProjectedDrawing(map)
    }

    val hit = resolvePreferredHitTarget(tap = tap, projectedDrawings = projectedDrawings)
    if (hit != null) {
        if (canvasState.beginContinuation(hit.target)) {
            return true
        }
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

            is DrawingHitTarget.RectangleCorner -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return true
            }

            is DrawingHitTarget.EllipseCenter -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return true
            }

            is DrawingHitTarget.EllipseAxisHandle -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return true
            }

            is DrawingHitTarget.ShapeRotateHandle -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return true
            }

            DrawingHitTarget.LocationPuck -> Unit
        }
    }

    canvasState.clearSelectionState()
    return false
}

private fun MapDrawing.toProjectedDrawing(map: MapLibreMap): ProjectedDrawing? {
    val projectedPoints = points.mapNotNull { point ->
        map.projection.toScreenLocation(point.toLatLng())?.let { projected ->
            ScreenPoint(projected.x, projected.y)
        }
    }
    if (projectedPoints.size < 2) return null
    return ProjectedDrawing(
        drawing = this,
        points = projectedPoints,
    )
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

    return endpointHits.minByOrNull(DrawingHitResult::distancePx)
        ?: vertexHits.minByOrNull(DrawingHitResult::distancePx)
        ?: segmentHits.minByOrNull(DrawingHitResult::distancePx)
        ?: bodyHit
}

private fun dispatchSyntheticDownToMap(
    mapView: MapView,
    event: MotionEvent,
    x: Float = event.x,
    y: Float = event.y,
) {
    val pointerProperties = arrayOf(MotionEvent.PointerProperties())
    val pointerCoords = arrayOf(MotionEvent.PointerCoords())
    event.getPointerProperties(0, pointerProperties[0])
    event.getPointerCoords(0, pointerCoords[0])
    pointerCoords[0].x = x
    pointerCoords[0].y = y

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
