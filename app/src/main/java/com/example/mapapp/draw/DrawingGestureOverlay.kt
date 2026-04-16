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
    val target: DrawingHitTarget,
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
    var pendingHandleDrag: PendingHandleDrag? = null
    var activeHandleDragTarget: DrawingHitTarget? = null

    fun reset() {
        isDelegatingToMap = false
        ignoreSinglePointerUntilUp = false
        pendingStroke = null
        pendingHandleDrag = null
        activeHandleDragTarget = null
    }
}

private val BODY_DRAGGABLE_MODES = setOf(DrawMode.POLYGON, DrawMode.RECTANGLE, DrawMode.ELLIPSE)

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
            forwardingState.pendingHandleDrag = resolveSelectedDraggableHandleTarget(
                canvasState = canvasState,
                map = map,
                touch = ScreenPoint(event.x, event.y),
            )?.let { target ->
                PendingHandleDrag(
                    screenX = event.x,
                    screenY = event.y,
                    target = target,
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
                forwardingState.pendingHandleDrag = null
                forwardingState.activeHandleDragTarget = null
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
            forwardingState.pendingHandleDrag = null
            forwardingState.activeHandleDragTarget = null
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
                forwardingState.pendingHandleDrag = null
                forwardingState.activeHandleDragTarget = null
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
            forwardingState.pendingHandleDrag = null
            forwardingState.activeHandleDragTarget = null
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
                        projectOffset(map, event.x, event.y)?.let(canvasState::updateDragPoint)
                    }
                }
            }
        }

        MotionEvent.ACTION_POINTER_DOWN -> {
            if (event.pointerCount >= 2) {
                canvasState.cancelActiveStroke()
                forwardingState.pendingHandleDrag = null
                forwardingState.activeHandleDragTarget = null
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
            forwardingState.pendingHandleDrag = null
            forwardingState.activeHandleDragTarget = null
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
            } else if (!forwardingState.isDelegatingToMap) {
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
    val activeTarget = forwardingState.activeHandleDragTarget
    if (activeTarget != null) {
        projectOffset(map, event.x, event.y)?.let { newPoint ->
            updatePointForHandleDrag(canvasState, activeTarget, newPoint)
        }
        return true
    }

    val pendingHandle = forwardingState.pendingHandleDrag ?: return false
    if (!hasDraggedBeyondTouchSlop(pendingHandle.asPendingStroke(), event.x, event.y, touchSlop)) {
        return true
    }

    forwardingState.pendingHandleDrag = null
    forwardingState.activeHandleDragTarget = pendingHandle.target
    projectOffset(map, event.x, event.y)?.let { newPoint ->
        updatePointForHandleDrag(canvasState, pendingHandle.target, newPoint)
    }
    return true
}

private fun finishSelectedHandleInteraction(
    event: MotionEvent,
    map: MapLibreMap,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
): Boolean {
    val activeTarget = forwardingState.activeHandleDragTarget
    if (activeTarget != null) {
        projectOffset(map, event.x, event.y)?.let { newPoint ->
            updatePointForHandleDrag(canvasState, activeTarget, newPoint)
        }
        return true
    }

    val pendingHandle = forwardingState.pendingHandleDrag ?: return false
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

private fun updatePointForHandleDrag(
    canvasState: DrawingCanvasState,
    target: DrawingHitTarget,
    newPoint: GeoPoint,
) {
    when (target) {
        is DrawingHitTarget.Vertex -> {
            canvasState.updateDrawingVertex(
                drawingId = target.drawingId,
                vertexIndex = target.vertexIndex,
                newPoint = newPoint,
            )
        }

        is DrawingHitTarget.Endpoint -> {
            canvasState.updateDrawingVertex(
                drawingId = target.drawingId,
                vertexIndex = target.endpointIndex,
                newPoint = newPoint,
            )
        }

        is DrawingHitTarget.DrawingBody,
        is DrawingHitTarget.Segment,
        DrawingHitTarget.LocationPuck -> Unit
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
    is DrawingHitTarget.DrawingBody ->
        hitTarget.drawingId == selectedDrawingId && selectedDrawingMode in BODY_DRAGGABLE_MODES

    is DrawingHitTarget.Segment -> false
    DrawingHitTarget.LocationPuck -> false
}

private fun resolveSelectedDraggableHandleTarget(
    canvasState: DrawingCanvasState,
    map: MapLibreMap,
    touch: ScreenPoint,
): DrawingHitTarget? {
    val selectedDrawingId = canvasState.selectedDrawingId ?: return null
    if (canvasState.hasActiveStroke) return null

    val selectedDrawing =
        canvasState.drawings.firstOrNull { it.id == selectedDrawingId } ?: return null
    val projectedDrawing = selectedDrawing.toProjectedDrawing(map) ?: return null
    val hit = resolvePreferredHitTarget(
        tap = touch,
        projectedDrawings = listOf(projectedDrawing),
    ) ?: return null

    return when (val target = hit.target) {
        is DrawingHitTarget.Vertex -> target.takeIf { it.drawingId == selectedDrawingId }
        is DrawingHitTarget.Endpoint -> target.takeIf { it.drawingId == selectedDrawingId }
        is DrawingHitTarget.DrawingBody,
        is DrawingHitTarget.Segment,
        DrawingHitTarget.LocationPuck -> null
    }
}

private fun trySelectCompletedDrawingAtTap(
    canvasState: DrawingCanvasState,
    map: MapLibreMap,
    tap: ScreenPoint,
): Boolean {
    if (canvasState.selectedMode == DrawMode.HAND) {
        canvasState.clearSelectionState()
        return false
    }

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
