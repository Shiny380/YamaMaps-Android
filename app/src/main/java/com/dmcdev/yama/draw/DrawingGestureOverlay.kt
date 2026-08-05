package com.dmcdev.yama.draw

import android.graphics.PointF
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.draw.snap.PathSnapFailureReason
import com.dmcdev.yama.draw.snap.PathSnapResult
import com.dmcdev.yama.map.snap.RenderedMapPathSnapper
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
    val historyRecorded: Boolean = false,
    val downTimeMillis: Long = 0L,
    val continuationActivated: Boolean = false,
)

internal enum class ActiveStrokeEndpointHandle {
    START,
    END,
}

internal sealed interface GestureHandleTarget {
    data class DrawingHandle(val target: DrawingHitTarget) : GestureHandleTarget
    data class ActiveStrokeVertex(val vertexIndex: Int) : GestureHandleTarget
    data class ActiveStrokeEndpoint(val endpoint: ActiveStrokeEndpointHandle) : GestureHandleTarget
}

internal data class ActionDownResolution(
    val activeStrokeDraggableTarget: GestureHandleTarget? = null,
    val selectedDrawingDraggableTarget: GestureHandleTarget? = null,
    val completedDrawingHit: DrawingHitResult? = null,
    val shouldHandleInOverlay: Boolean,
) {
    val draggableHandleTarget: GestureHandleTarget?
        get() = activeStrokeDraggableTarget ?: selectedDrawingDraggableTarget
}

private enum class CompletedDrawingTapResult {
    HIT,
    DESELECTED_MISS,
    MISS,
}

internal fun hasDraggedBeyondTouchSlop(
    pendingStroke: PendingStroke,
    x: Float,
    y: Float,
    touchSlop: Float,
): Boolean = hypot(x - pendingStroke.screenX, y - pendingStroke.screenY) > touchSlop

internal fun hasReachedLongPressTimeout(
    downTimeMillis: Long,
    eventTimeMillis: Long,
    longPressTimeoutMillis: Int,
): Boolean = eventTimeMillis - downTimeMillis >= longPressTimeoutMillis

internal fun isLineEndpointContinuationTarget(target: GestureHandleTarget): Boolean =
    when (target) {
        is GestureHandleTarget.ActiveStrokeEndpoint -> true
        is GestureHandleTarget.DrawingHandle -> target.target is DrawingHitTarget.Endpoint
        is GestureHandleTarget.ActiveStrokeVertex -> false
    }

internal fun canLongPressStartFreehandLine(
    mode: DrawingToolMode,
    hasActiveStroke: Boolean,
    draggableHandleTarget: GestureHandleTarget?,
): Boolean = mode == DrawingToolMode.LINE && !hasActiveStroke && draggableHandleTarget == null

private class GestureForwardingState {
    var isDelegatingToMap: Boolean = false
    var ignoreSinglePointerUntilUp: Boolean = false
    var pendingStroke: PendingStroke? = null
    var pendingLineFreehandStart: PendingStroke? = null
    var pendingHandleDrag: PendingHandleDrag? = null
    var activeHandleDrag: PendingHandleDrag? = null
    var lineFreehandStartActivated: Boolean = false
    var cancelPendingLongPressActivation: (() -> Unit)? = null

    fun reset() {
        cancelPendingLongPressActivation?.invoke()
        cancelPendingLongPressActivation = null
        isDelegatingToMap = false
        ignoreSinglePointerUntilUp = false
        pendingStroke = null
        pendingLineFreehandStart = null
        pendingHandleDrag = null
        activeHandleDrag = null
        lineFreehandStartActivated = false
    }
}

private val PASS_THROUGH_BODY_DRAGGABLE_MODES = emptySet<DrawingFeatureType>()

@Composable
internal fun DrawingGestureOverlay(
    mapView: MapView,
    map: MapLibreMap?,
    layerGroups: Map<String, LayerGroup>,
    canvasState: DrawingCanvasState,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val forwardingState = remember { GestureForwardingState() }
    val renderedPathSnapper = remember(map) { map?.let(::RenderedMapPathSnapper) }
    val touchSlop = remember(mapView) {
        ViewConfiguration.get(mapView.context).scaledTouchSlop.toFloat()
    }
    val lineFreehandTouchSlop = with(LocalDensity.current) { 16.dp.toPx() }
    val lineFreehandLongPressTimeoutMillis = 300
    val longPressTimeoutMillis = remember { ViewConfiguration.getLongPressTimeout() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInteropFilter { event ->
                if (!enabled) {
                    forwardingState.reset()
                    return@pointerInteropFilter false
                }

                when (canvasState.selectedTool) {
                    DrawingToolMode.HAND -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleHandGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            layerGroups = layerGroups,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                            touchSlop = touchSlop,
                        )
                    }

                    DrawingToolMode.ERASER -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleDragStrokeGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            layerGroups = layerGroups,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                            touchSlop = touchSlop,
                        )
                    }

                    DrawingToolMode.LINE -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleTapToAddGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            layerGroups = layerGroups,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                            touchSlop = lineFreehandTouchSlop,
                            longPressTimeoutMillis = lineFreehandLongPressTimeoutMillis,
                            renderedPathSnapper = renderedPathSnapper,
                        )
                    }

                    DrawingToolMode.POI -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleTapToAddGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            layerGroups = layerGroups,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                            touchSlop = touchSlop,
                            longPressTimeoutMillis = longPressTimeoutMillis,
                            renderedPathSnapper = renderedPathSnapper,
                        )
                    }

                    DrawingToolMode.POLYGON -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleTapToAddGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            layerGroups = layerGroups,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                            touchSlop = touchSlop,
                            longPressTimeoutMillis = longPressTimeoutMillis,
                            renderedPathSnapper = renderedPathSnapper,
                        )
                    }

                    DrawingToolMode.RECTANGLE,
                    DrawingToolMode.ELLIPSE -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handleDragShapeGesture(
                            event = event,
                            mapView = mapView,
                            map = currentMap,
                            layerGroups = layerGroups,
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
    layerGroups: Map<String, LayerGroup>,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
    touchSlop: Float,
): Boolean {
    canvasState.cancelActiveStroke()

    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            val downResolution = resolveActionDown(
                canvasState = canvasState,
                map = map,
                touch = ScreenPoint(event.x, event.y),
            )
            if (!downResolution.shouldHandleInOverlay) {
                forwardingState.reset()
                return false
            }
            forwardingState.reset()
            forwardingState.pendingHandleDrag =
                downResolution.selectedDrawingDraggableTarget?.let { target ->
                    PendingHandleDrag(
                        screenX = event.x,
                        screenY = event.y,
                        target = target,
                        lastMapPoint = projectOffset(map, event.x, event.y),
                        downTimeMillis = event.downTime,
                    )
                }
            forwardingState.pendingStroke = projectOffset(map, event.x, event.y).let { mapPoint ->
                PendingStroke(
                    screenX = event.x,
                    screenY = event.y,
                    mapPoint = mapPoint,
                )
            }
        }

        MotionEvent.ACTION_MOVE -> {
            if (!handleSelectedHandleDragMove(
                    event = event,
                    mapView = mapView,
                    map = map,
                    layerGroups = layerGroups,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                    touchSlop = touchSlop,
                    longPressTimeoutMillis = Int.MAX_VALUE,
                )
            ) {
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
            forwardingState.pendingHandleDrag = null
            forwardingState.activeHandleDrag = null
            forwardingState.ignoreSinglePointerUntilUp = true
        }

        MotionEvent.ACTION_UP -> {
            if (finishSelectedHandleInteraction(
                    event = event,
                    map = map,
                    layerGroups = layerGroups,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                )
            ) {
                forwardingState.reset()
            } else if (forwardingState.isDelegatingToMap) {
                forwardMotionEventToMap(mapView = mapView, event = event)
            } else if (!forwardingState.ignoreSinglePointerUntilUp) {
                trySelectCompletedDrawingAtTap(
                    canvasState = canvasState,
                    map = map,
                    layerGroups = layerGroups,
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
    layerGroups: Map<String, LayerGroup>,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
    touchSlop: Float,
    longPressTimeoutMillis: Int,
    renderedPathSnapper: RenderedMapPathSnapper?,
): Boolean {
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            val downResolution = resolveActionDown(
                canvasState = canvasState,
                map = map,
                touch = ScreenPoint(event.x, event.y),
            )
            if (!downResolution.shouldHandleInOverlay) {
                forwardingState.reset()
                return false
            }
            forwardingState.isDelegatingToMap = false
            forwardingState.ignoreSinglePointerUntilUp = false
            forwardingState.pendingHandleDrag =
                downResolution.draggableHandleTarget?.let { target ->
                    PendingHandleDrag(
                        screenX = event.x,
                        screenY = event.y,
                        target = target,
                        lastMapPoint = projectOffset(map, event.x, event.y),
                        downTimeMillis = event.downTime,
                    ).also { pendingHandle ->
                        schedulePendingLineEndpointContinuationActivation(
                            mapView = mapView,
                            map = map,
                            layerGroups = layerGroups,
                            canvasState = canvasState,
                            forwardingState = forwardingState,
                            pendingHandle = pendingHandle,
                            longPressTimeoutMillis = longPressTimeoutMillis,
                        )
                    }
                }
            forwardingState.pendingStroke = projectOffset(map, event.x, event.y).let { mapPoint ->
                PendingStroke(
                    screenX = event.x,
                    screenY = event.y,
                    mapPoint = mapPoint,
                )
            }
            if (canLongPressStartFreehandLine(
                    mode = canvasState.selectedTool,
                    hasActiveStroke = canvasState.hasActiveStroke,
                    draggableHandleTarget = downResolution.draggableHandleTarget,
                )
            ) {
                forwardingState.pendingStroke?.let { pendingStroke ->
                    schedulePendingLineFreehandStartActivation(
                        mapView = mapView,
                        canvasState = canvasState,
                        forwardingState = forwardingState,
                        pendingStroke = pendingStroke,
                        longPressTimeoutMillis = longPressTimeoutMillis,
                    )
                }
            }
        }

        MotionEvent.ACTION_MOVE -> {
            if (handleSelectedHandleDragMove(
                    event = event,
                    mapView = mapView,
                    map = map,
                    layerGroups = layerGroups,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                    touchSlop = touchSlop,
                    longPressTimeoutMillis = longPressTimeoutMillis,
                )
            ) {
                // Handle dragging is managed entirely by the overlay.
            } else if (forwardingState.isDelegatingToMap) {
                forwardMotionEventToMap(mapView = mapView, event = event)
            } else if (forwardingState.lineFreehandStartActivated) {
                canvasState.appendPoint(projectOffset(map, event.x, event.y))
            } else {
                val pending = forwardingState.pendingStroke
                if (pending != null && hasDraggedBeyondTouchSlop(
                        pending,
                        event.x,
                        event.y,
                        touchSlop
                    )
                ) {
                    cancelPendingLongPressActivation(forwardingState)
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
                cancelLineFreehandContinuation(
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                )
                cancelPendingLongPressActivation(forwardingState)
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
            cancelLineFreehandContinuation(
                canvasState = canvasState,
                forwardingState = forwardingState,
            )
            cancelPendingLongPressActivation(forwardingState)
            forwardingState.pendingHandleDrag = null
            forwardingState.activeHandleDrag = null
            forwardingState.pendingStroke = null
            forwardingState.ignoreSinglePointerUntilUp = true
        }

        MotionEvent.ACTION_UP -> {
            if (finishSelectedHandleInteraction(
                    event = event,
                    map = map,
                    layerGroups = layerGroups,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                )
            ) {
                forwardingState.reset()
            } else if (forwardingState.isDelegatingToMap) {
                forwardMotionEventToMap(mapView = mapView, event = event)
            } else if (!forwardingState.ignoreSinglePointerUntilUp) {
                val tap = ScreenPoint(event.x, event.y)
                val tapResult = if (!canvasState.hasActiveStroke) {
                    trySelectCompletedDrawingAtTap(
                        canvasState = canvasState,
                        map = map,
                        layerGroups = layerGroups,
                        tap = tap,
                    )
                } else {
                    CompletedDrawingTapResult.MISS
                }

                if (tapResult == CompletedDrawingTapResult.MISS) {
                    projectOffset(map, event.x, event.y).let { mapPoint ->
                        if (canvasState.selectedTool == DrawingToolMode.POI) {
                            canvasState.startStroke(mapPoint)
                        } else {
                            when (
                                val action = resolveTapAddPathAction(
                                    selectedTool = canvasState.selectedTool,
                                    isPathSnapEnabled = canvasState.isPathSnapEnabled,
                                    rawPoint = mapPoint,
                                    screenPoint = tap,
                                    previousAnchor = canvasState.lastPathSnapAnchor,
                                    snapLayerIds = if (
                                        canvasState.isPathSnapEnabled &&
                                        supportsTapPathSnap(canvasState.selectedTool)
                                    ) {
                                        resolveVisibleRenderedLineLayerIds(map, layerGroups)
                                    } else {
                                        emptySet()
                                    },
                                    snapper = { request, layerIds ->
                                        renderedPathSnapper?.snap(request, layerIds)
                                            ?: PathSnapResult.NotSnapped(PathSnapFailureReason.NO_CANDIDATE)
                                    },
                                )
                            ) {
                                is TapAddPathAction.AppendRaw -> {
                                    debugDrawingSnap(
                                        "DrawingGestureOverlay: raw append point=${action.point} clearedAnchor",
                                    )
                                    canvasState.appendPoint(action.point)
                                    canvasState.clearPathSnapAnchor()
                                }

                                is TapAddPathAction.AppendSnapped -> {
                                    debugDrawingSnap(
                                        "DrawingGestureOverlay: snapped append count=${action.points.size} " +
                                                "points=${action.points} anchor=${action.anchor.featureRef.stableId} " +
                                                "seg=${action.anchor.segmentIndex}",
                                    )
                                    canvasState.appendPoints(action.points)
                                    canvasState.updatePathSnapAnchor(action.anchor)
                                }

                                TapAddPathAction.NoOp -> {
                                    debugDrawingSnap("DrawingGestureOverlay: snap no-op zero-length continuation")
                                }
                            }
                        }
                    }
                }
            }
            clearLineFreehandStartActivation(
                canvasState = canvasState,
                forwardingState = forwardingState,
            )
            forwardingState.reset()
        }

        MotionEvent.ACTION_CANCEL -> {
            if (forwardingState.isDelegatingToMap) {
                dispatchCancelToMap(mapView, event)
            }
            cancelLineFreehandContinuation(
                canvasState = canvasState,
                forwardingState = forwardingState,
            )
            endActiveHandleEditTransaction(canvasState)
            forwardingState.reset()
        }
    }

    return true
}

private fun debugDrawingSnap(message: String) {
    println("MapScreen $message")
}

private fun cancelPendingLongPressActivation(
    forwardingState: GestureForwardingState,
) {
    forwardingState.cancelPendingLongPressActivation?.invoke()
    forwardingState.cancelPendingLongPressActivation = null
    forwardingState.pendingLineFreehandStart = null
}

private fun handleDragStrokeGesture(
    event: MotionEvent,
    mapView: MapView,
    map: MapLibreMap,
    layerGroups: Map<String, LayerGroup>,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
    touchSlop: Float,
): Boolean {
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            val downResolution = resolveActionDown(
                canvasState = canvasState,
                map = map,
                touch = ScreenPoint(event.x, event.y),
            )
            if (!downResolution.shouldHandleInOverlay) {
                forwardingState.reset()
                return false
            }
            forwardingState.reset()
            forwardingState.pendingHandleDrag =
                downResolution.selectedDrawingDraggableTarget?.let { target ->
                    PendingHandleDrag(
                        screenX = event.x,
                        screenY = event.y,
                        target = target,
                        lastMapPoint = projectOffset(map, event.x, event.y),
                        downTimeMillis = event.downTime,
                    )
                }
            forwardingState.pendingStroke = projectOffset(map, event.x, event.y).let { mapPoint ->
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
                    mapView = mapView,
                    map = map,
                    layerGroups = layerGroups,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                    touchSlop = touchSlop,
                    longPressTimeoutMillis = Int.MAX_VALUE,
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
                        canvasState.appendPoint(projectOffset(map, event.x, event.y))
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
                    layerGroups = layerGroups,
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
                        layerGroups = layerGroups,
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
    layerGroups: Map<String, LayerGroup>,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
    touchSlop: Float,
): Boolean {
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            val downResolution = resolveActionDown(
                canvasState = canvasState,
                map = map,
                touch = ScreenPoint(event.x, event.y),
            )
            if (!downResolution.shouldHandleInOverlay) {
                forwardingState.reset()
                return false
            }
            forwardingState.reset()
            forwardingState.pendingHandleDrag =
                downResolution.selectedDrawingDraggableTarget?.let { target ->
                    PendingHandleDrag(
                        screenX = event.x,
                        screenY = event.y,
                        target = target,
                        lastMapPoint = projectOffset(map, event.x, event.y),
                        downTimeMillis = event.downTime,
                    )
                }
            forwardingState.pendingStroke = projectOffset(map, event.x, event.y).let { mapPoint ->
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
                    mapView = mapView,
                    map = map,
                    layerGroups = layerGroups,
                    canvasState = canvasState,
                    forwardingState = forwardingState,
                    touchSlop = touchSlop,
                    longPressTimeoutMillis = Int.MAX_VALUE,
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
                        canvasState.updateDragPoint(projectOffset(map, event.x, event.y))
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
                    layerGroups = layerGroups,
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
                        layerGroups = layerGroups,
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

private fun resolveActionDown(
    canvasState: DrawingCanvasState,
    map: MapLibreMap,
    touch: ScreenPoint,
): ActionDownResolution = resolveActionDown(
    canvasState = canvasState,
    touch = touch,
    viewport = currentHandleViewport(map),
    projector = mapProjector(map),
)

internal fun resolveActionDown(
    canvasState: DrawingCanvasState,
    touch: ScreenPoint,
    viewport: HandleViewport?,
    projector: (GeoPoint) -> ScreenPoint?,
): ActionDownResolution {
    val projectedDrawings = canvasState.drawings.mapNotNull { drawing ->
        drawing.toProjectedDrawing(projector)
    }
    val visibleHandlesByDrawingId = visibleHandleOverridesForSelectedDrawing(
        canvasState = canvasState,
        viewport = viewport,
        projector = projector,
    )
    val activeStrokeDraggableTarget = resolveActiveStrokeDraggableHandleTarget(
        canvasState = canvasState,
        touch = touch,
        viewport = viewport,
        projector = projector,
    )
    val selectedDrawingDraggableTarget = resolveSelectedDraggableHandleTarget(
        canvasState = canvasState,
        touch = touch,
        projectedDrawings = projectedDrawings,
        visibleHandlesByDrawingId = visibleHandlesByDrawingId,
        projector = projector,
    )
    val completedDrawingHit = resolveCompletedDrawingHitTarget(
        touch = touch,
        projectedDrawings = projectedDrawings,
        visibleHandlesByDrawingId = visibleHandlesByDrawingId,
    )
    val shouldHandleInOverlay = when {
        activeStrokeDraggableTarget != null -> true
        selectedDrawingDraggableTarget != null -> true
        completedDrawingHit != null -> !shouldPassTouchThroughToCompletedHitTarget(
            canvasState = canvasState,
            hitTarget = completedDrawingHit.target,
        )

        else -> shouldHandleMissedTouchInOverlay(
            mode = canvasState.selectedTool,
            hasSelection = canvasState.selectedDrawingId != null,
        )
    }
    return ActionDownResolution(
        activeStrokeDraggableTarget = activeStrokeDraggableTarget,
        selectedDrawingDraggableTarget = selectedDrawingDraggableTarget,
        completedDrawingHit = completedDrawingHit,
        shouldHandleInOverlay = shouldHandleInOverlay,
    )
}

internal fun shouldHandleMissedTouchInOverlay(
    mode: DrawingToolMode,
    hasSelection: Boolean = false,
): Boolean = when (mode) {
    DrawingToolMode.HAND -> hasSelection
    DrawingToolMode.POI,
    DrawingToolMode.ERASER,
    DrawingToolMode.LINE,
    DrawingToolMode.POLYGON,
    DrawingToolMode.RECTANGLE,
    DrawingToolMode.ELLIPSE,
        -> true
}

private fun handleSelectedHandleDragMove(
    event: MotionEvent,
    mapView: MapView,
    map: MapLibreMap,
    layerGroups: Map<String, LayerGroup>,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
    touchSlop: Float,
    longPressTimeoutMillis: Int,
): Boolean {
    val activeDrag = forwardingState.activeHandleDrag
    if (activeDrag != null) {
        projectOffset(map, event.x, event.y).let { newPoint ->
            forwardingState.activeHandleDrag = updateDrawingForHandleDrag(
                canvasState = canvasState,
                drag = activeDrag,
                newPoint = newPoint,
            )
        }
        return true
    }

    val pendingHandle = forwardingState.pendingHandleDrag ?: return false
    val draggedBeyondTouchSlop = hasDraggedBeyondTouchSlop(
        pendingHandle.asPendingStroke(),
        event.x,
        event.y,
        touchSlop,
    )
    val canActivateContinuation = isLineEndpointContinuationTarget(pendingHandle.target) &&
            hasReachedLongPressTimeout(
                downTimeMillis = pendingHandle.downTimeMillis,
                eventTimeMillis = event.eventTime,
                longPressTimeoutMillis = longPressTimeoutMillis,
            )

    if (!draggedBeyondTouchSlop && !canActivateContinuation) {
        return true
    }

    forwardingState.cancelPendingLongPressActivation?.invoke()
    forwardingState.cancelPendingLongPressActivation = null
    forwardingState.pendingHandleDrag = null
    val activeHandleDrag = if (canActivateContinuation) {
        activatePendingLineEndpointContinuation(
            mapView = mapView,
            map = map,
            layerGroups = layerGroups,
            canvasState = canvasState,
            pendingHandle = pendingHandle,
        )
    } else {
        beginHandleEditTransactionIfNeeded(
            canvasState = canvasState,
            target = pendingHandle.target,
        )
        pendingHandle
    }
    forwardingState.activeHandleDrag = activeHandleDrag
    projectOffset(map, event.x, event.y).let { newPoint ->
        forwardingState.activeHandleDrag = updateDrawingForHandleDrag(
            canvasState = canvasState,
            drag = activeHandleDrag,
            newPoint = newPoint,
        )
    }
    return true
}

private fun schedulePendingLineEndpointContinuationActivation(
    mapView: MapView,
    map: MapLibreMap,
    layerGroups: Map<String, LayerGroup>,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
    pendingHandle: PendingHandleDrag,
    longPressTimeoutMillis: Int,
) {
    cancelPendingLongPressActivation(forwardingState)
    if (!isLineEndpointContinuationTarget(pendingHandle.target)) return

    val activation = Runnable {
        if (forwardingState.pendingHandleDrag != pendingHandle) return@Runnable
        if (forwardingState.activeHandleDrag != null || forwardingState.isDelegatingToMap) return@Runnable
        forwardingState.pendingHandleDrag = null
        forwardingState.activeHandleDrag = activatePendingLineEndpointContinuation(
            mapView = mapView,
            map = map,
            layerGroups = layerGroups,
            canvasState = canvasState,
            pendingHandle = pendingHandle,
        )
        forwardingState.cancelPendingLongPressActivation = null
    }
    mapView.postDelayed(activation, longPressTimeoutMillis.toLong())
    forwardingState.cancelPendingLongPressActivation = {
        mapView.removeCallbacks(activation)
    }
}

private fun performFreehandActivationHaptic(mapView: MapView) {
    val vibrator = mapView.context.getSystemService(Vibrator::class.java) ?: return
    if (vibrator.hasVibrator()) {
        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
    }
}

private fun schedulePendingLineFreehandStartActivation(
    mapView: MapView,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
    pendingStroke: PendingStroke,
    longPressTimeoutMillis: Int,
) {
    cancelPendingLongPressActivation(forwardingState)
    forwardingState.pendingLineFreehandStart = pendingStroke

    val activation = Runnable {
        if (forwardingState.pendingLineFreehandStart != pendingStroke) return@Runnable
        if (forwardingState.activeHandleDrag != null || forwardingState.isDelegatingToMap) return@Runnable
        if (canvasState.hasActiveStroke) return@Runnable
        canvasState.startStroke(pendingStroke.mapPoint)
        canvasState.beginFreehandHistoryGroup()
        canvasState.updateFreehandContinuationActive(true)
        performFreehandActivationHaptic(mapView)
        forwardingState.pendingLineFreehandStart = null
        forwardingState.lineFreehandStartActivated = true
        forwardingState.cancelPendingLongPressActivation = null
    }
    mapView.postDelayed(activation, longPressTimeoutMillis.toLong())
    forwardingState.cancelPendingLongPressActivation = {
        mapView.removeCallbacks(activation)
    }
}

private fun activatePendingLineEndpointContinuation(
    mapView: MapView,
    map: MapLibreMap,
    layerGroups: Map<String, LayerGroup>,
    canvasState: DrawingCanvasState,
    pendingHandle: PendingHandleDrag,
): PendingHandleDrag {
    maybeBeginLineEndpointContinuation(
        map = map,
        layerGroups = layerGroups,
        canvasState = canvasState,
        target = pendingHandle.target,
    )
    canvasState.beginFreehandHistoryGroup()
    performFreehandActivationHaptic(mapView)
    canvasState.updateFreehandContinuationActive(true)
    return pendingHandle.copy(continuationActivated = true)
}

private fun finishSelectedHandleInteraction(
    event: MotionEvent,
    map: MapLibreMap,
    layerGroups: Map<String, LayerGroup>,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
): Boolean {
    val activeDrag = forwardingState.activeHandleDrag
    if (activeDrag != null) {
        projectOffset(map, event.x, event.y).let { newPoint ->
            forwardingState.activeHandleDrag = updateDrawingForHandleDrag(
                canvasState = canvasState,
                drag = activeDrag,
                newPoint = newPoint,
            )
        }
        if (activeDrag.continuationActivated &&
            isLineEndpointContinuationActive(canvasState, activeDrag.target)
        ) {
            canvasState.finishStroke()
        } else {
            endActiveHandleEditTransaction(canvasState)
            if (activeDrag.continuationActivated) {
                canvasState.endFreehandHistoryGroup()
                canvasState.updateFreehandContinuationActive(false)
            }
        }
        return true
    }

    val pendingHandle = forwardingState.pendingHandleDrag ?: return false
    if (
        pendingHandle.target is GestureHandleTarget.ActiveStrokeVertex ||
        pendingHandle.target is GestureHandleTarget.ActiveStrokeEndpoint
    ) {
        return true
    }
    return (trySelectCompletedDrawingAtTap(
        canvasState = canvasState,
        map = map,
        layerGroups = layerGroups,
        tap = ScreenPoint(event.x, event.y),
    ) == CompletedDrawingTapResult.HIT).also {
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
            if (drag.continuationActivated &&
                canvasState.selectedTool == DrawingToolMode.LINE &&
                canvasState.hasActiveStroke
            ) {
                canvasState.appendPoint(newPoint)
            } else {
                val vertexIndex = when (target.endpoint) {
                    ActiveStrokeEndpointHandle.START -> 0
                    ActiveStrokeEndpointHandle.END -> canvasState.activeStroke.lastIndex
                }
                val currentPoint = canvasState.activeStroke.getOrNull(vertexIndex)
                if (currentPoint != null && currentPoint != newPoint) {
                    if (!drag.historyRecorded) {
                        canvasState.beginActiveStrokeEdit()
                    }
                    canvasState.updateActiveStrokeVertex(
                        vertexIndex = vertexIndex,
                        newPoint = newPoint,
                    )
                    return drag.copy(
                        lastMapPoint = newPoint,
                        historyRecorded = true,
                    )
                }
            }
        }

        is GestureHandleTarget.ActiveStrokeVertex -> {
            val currentPoint = canvasState.activeStroke.getOrNull(target.vertexIndex)
            if (currentPoint != null && currentPoint != newPoint) {
                if (!drag.historyRecorded) {
                    canvasState.beginActiveStrokeEdit()
                }
                canvasState.updateActiveStrokeVertex(
                    vertexIndex = target.vertexIndex,
                    newPoint = newPoint,
                )
                return drag.copy(
                    lastMapPoint = newPoint,
                    historyRecorded = true,
                )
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
                    if (drag.continuationActivated &&
                        isLineEndpointContinuationActive(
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
    map: MapLibreMap,
    layerGroups: Map<String, LayerGroup>,
    canvasState: DrawingCanvasState,
    target: GestureHandleTarget,
) {
    when (target) {
        is GestureHandleTarget.ActiveStrokeEndpoint -> {
            if (canvasState.selectedTool != DrawingToolMode.LINE || !canvasState.hasActiveStroke) return
            if (target.endpoint == ActiveStrokeEndpointHandle.START) {
                canvasState.reverseActiveStroke()
            }
        }

        is GestureHandleTarget.ActiveStrokeVertex -> Unit

        is GestureHandleTarget.DrawingHandle -> {
            val drawingTarget = target.target
            if (drawingTarget !is DrawingHitTarget.Endpoint) return
            if (canvasState.selectedTool != DrawingToolMode.LINE) return
            if (canvasState.continuedDrawingSession != null) return
            if (canvasState.beginContinuation(drawingTarget)) {
                canvasState.updatePathSnapAnchor(
                    canvasState.activeStroke.lastOrNull()?.let { tailPoint ->
                        seedContinuationPathSnapAnchor(
                            tailPoint = tailPoint,
                            map = map,
                            snapLayerIds = resolveVisibleRenderedLineLayerIds(map, layerGroups),
                        )
                    }
                )
            }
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
            canvasState.selectedTool == DrawingToolMode.LINE &&
            canvasState.continuedDrawingSession?.sourceDrawingId == target.target.drawingId

private fun clearLineFreehandStartActivation(
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
) {
    if (!forwardingState.lineFreehandStartActivated) return
    canvasState.endFreehandHistoryGroup()
    canvasState.updateFreehandContinuationActive(false)
    forwardingState.lineFreehandStartActivated = false
}

private fun cancelLineFreehandContinuation(
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
) {
    val activeTarget = forwardingState.activeHandleDrag?.target
    if (activeTarget != null) {
        if (isLineEndpointContinuationActive(canvasState, activeTarget)) {
            canvasState.cancelActiveStroke()
        } else {
            canvasState.endFreehandHistoryGroup()
            canvasState.updateFreehandContinuationActive(false)
        }
    }
    clearLineFreehandStartActivation(canvasState, forwardingState)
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

private fun resolveCompletedDrawingHitTarget(
    touch: ScreenPoint,
    projectedDrawings: List<ProjectedDrawing>,
    visibleHandlesByDrawingId: Map<String, List<ProjectedHandle>>,
): DrawingHitResult? {
    return resolvePreferredHitTarget(
        tap = touch,
        projectedDrawings = projectedDrawings,
        visibleHandlesByDrawingId = visibleHandlesByDrawingId,
    )
}

private fun shouldPassTouchThroughToCompletedHitTarget(
    canvasState: DrawingCanvasState,
    hitTarget: DrawingHitTarget,
): Boolean {
    val selectedDrawingId = canvasState.selectedDrawingId ?: return false
    val selectedDrawingFeatureType = canvasState.drawings
        .firstOrNull { it.id == selectedDrawingId }
        ?.featureType ?: return false
    return shouldPassTouchThroughToHitTarget(
        selectedDrawingId = selectedDrawingId,
        selectedDrawingFeatureType = selectedDrawingFeatureType,
        hitTarget = hitTarget,
    )
}

internal fun shouldPassTouchThroughToHitTarget(
    selectedDrawingId: String,
    selectedDrawingFeatureType: DrawingFeatureType,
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
                selectedDrawingFeatureType in PASS_THROUGH_BODY_DRAGGABLE_MODES

    is DrawingHitTarget.Segment -> false
    DrawingHitTarget.LocationPuck -> false
}

private fun resolveSelectedDraggableHandleTarget(
    canvasState: DrawingCanvasState,
    touch: ScreenPoint,
    projectedDrawings: List<ProjectedDrawing>,
    visibleHandlesByDrawingId: Map<String, List<ProjectedHandle>>,
    projector: (GeoPoint) -> ScreenPoint?,
): GestureHandleTarget? {
    val selectedDrawingId = canvasState.selectedDrawingId ?: return null
    if (canvasState.hasActiveStroke) return null

    val selectedDrawing =
        canvasState.drawings.firstOrNull { it.id == selectedDrawingId } ?: return null
    if (selectedDrawing.isParametricShape()) {
        val handleHit = resolveParametricHandleHit(
            drawing = selectedDrawing,
            tap = touch,
            projector = projector,
        )
        if (handleHit != null) {
            return GestureHandleTarget.DrawingHandle(handleHit.target)
        }

        val projectedDrawing = projectedDrawings.firstOrNull { it.drawing.id == selectedDrawingId }
            ?: return null
        return (DrawingHitTesting.nearestDrawingBodyHit(
            tap = touch,
            drawings = listOf(projectedDrawing),
        )?.target as? DrawingHitTarget.DrawingBody)?.takeIf { it.drawingId == selectedDrawingId }
            ?.let(GestureHandleTarget::DrawingHandle)
    }

    val projectedDrawing = projectedDrawings.firstOrNull { it.drawing.id == selectedDrawingId }
        ?: return null
    val hit = resolvePreferredHitTarget(
        tap = touch,
        projectedDrawings = listOf(projectedDrawing),
        visibleHandlesByDrawingId = visibleHandlesByDrawingId,
    ) ?: return null

    return when (val target = hit.target) {
        is DrawingHitTarget.Vertex -> target.takeIf { it.drawingId == selectedDrawingId }
            ?.let(GestureHandleTarget::DrawingHandle)

        is DrawingHitTarget.Endpoint -> target.takeIf { it.drawingId == selectedDrawingId }
            ?.let(GestureHandleTarget::DrawingHandle)

        is DrawingHitTarget.DrawingBody ->
            target.takeIf {
                it.drawingId == selectedDrawingId &&
                        (selectedDrawing.featureType == DrawingFeatureType.POLYGON || selectedDrawing.featureType == DrawingFeatureType.POI)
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
    touch: ScreenPoint,
    viewport: HandleViewport?,
    projector: (GeoPoint) -> ScreenPoint?,
): GestureHandleTarget? {
    if (
        (canvasState.selectedTool != DrawingToolMode.LINE && canvasState.selectedTool != DrawingToolMode.POLYGON) ||
        !canvasState.hasActiveStroke
    ) {
        return null
    }
    val visibleHandles = deriveVisibleHandles(
        featureType = canvasState.selectedTool.toFeatureTypeOrNull()
            ?: return null,
        points = canvasState.activeStroke,
        context = VisibleHandleContext.ACTIVE_STROKE,
        viewport = viewport,
        projector = projector,
    )
    val projectedHandles = visibleHandles.map { handle ->
        ProjectedHandle(
            target = DrawingHitTarget.Vertex(
                drawingId = "__active_stroke__",
                vertexIndex = handle.pointIndex
            ),
            point = handle.screenPoint,
        )
    }
    val hit =
        DrawingHitTesting.nearestHandleHit(tap = touch, handles = projectedHandles) ?: return null
    val vertexIndex = (hit.target as DrawingHitTarget.Vertex).vertexIndex
    val visibleHandle = visibleHandles.firstOrNull { it.pointIndex == vertexIndex }
    if (canvasState.selectedTool == DrawingToolMode.LINE) {
        return when (visibleHandle?.role) {
            VisibleHandleRole.START ->
                GestureHandleTarget.ActiveStrokeEndpoint(ActiveStrokeEndpointHandle.START)

            VisibleHandleRole.END ->
                GestureHandleTarget.ActiveStrokeEndpoint(ActiveStrokeEndpointHandle.END)

            else -> GestureHandleTarget.ActiveStrokeVertex(vertexIndex = vertexIndex)
        }
    }
    return GestureHandleTarget.ActiveStrokeVertex(vertexIndex = vertexIndex)
}

private fun resolveParametricHandleHit(
    drawing: MapDrawing,
    tap: ScreenPoint,
    projector: (GeoPoint) -> ScreenPoint?,
): DrawingHitResult? {
    val projectedHandles = drawing.parametricEditHandles().mapNotNull { handle ->
        projector(handle.point)?.let { screenPoint ->
            ProjectedHandle(target = handle.target, point = screenPoint)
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
    layerGroups: Map<String, LayerGroup>,
    tap: ScreenPoint,
): CompletedDrawingTapResult {
    val projector = mapProjector(map)
    val hit = resolveCompletedDrawingHitTarget(
        touch = tap,
        projectedDrawings = canvasState.drawings.mapNotNull { drawing ->
            drawing.toProjectedDrawing(projector)
        },
        visibleHandlesByDrawingId = visibleHandleOverridesForSelectedDrawing(
            canvasState = canvasState,
            viewport = currentHandleViewport(map),
            projector = projector,
        ),
    )
    if (hit != null) {
        if (canvasState.beginContinuation(hit.target)) {
            canvasState.updatePathSnapAnchor(
                canvasState.activeStroke.lastOrNull()?.let { tailPoint ->
                    seedContinuationPathSnapAnchor(
                        tailPoint = tailPoint,
                        map = map,
                        snapLayerIds = resolveVisibleRenderedLineLayerIds(map, layerGroups),
                    )
                }
            )
            return CompletedDrawingTapResult.HIT
        }
        when (val target = hit.target) {
            is DrawingHitTarget.DrawingBody -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return CompletedDrawingTapResult.HIT
            }

            is DrawingHitTarget.Vertex -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return CompletedDrawingTapResult.HIT
            }

            is DrawingHitTarget.Endpoint -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return CompletedDrawingTapResult.HIT
            }

            is DrawingHitTarget.Segment -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return CompletedDrawingTapResult.HIT
            }

            is DrawingHitTarget.RectangleCorner -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return CompletedDrawingTapResult.HIT
            }

            is DrawingHitTarget.EllipseCenter -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return CompletedDrawingTapResult.HIT
            }

            is DrawingHitTarget.EllipseAxisHandle -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return CompletedDrawingTapResult.HIT
            }

            is DrawingHitTarget.ShapeRotateHandle -> {
                canvasState.selectDrawing(target.drawingId, target = target)
                return CompletedDrawingTapResult.HIT
            }

            DrawingHitTarget.LocationPuck -> Unit
        }
    }

    if (canvasState.selectedDrawingId != null) {
        canvasState.clearSelectionState()
        return CompletedDrawingTapResult.DESELECTED_MISS
    }

    canvasState.clearSelectionState()
    return CompletedDrawingTapResult.MISS
}

private fun MapDrawing.toProjectedDrawing(
    projector: (GeoPoint) -> ScreenPoint?,
): ProjectedDrawing? {
    val projectedPoints = points.mapNotNull(projector)
    if (projectedPoints.isEmpty()) return null
    return ProjectedDrawing(
        drawing = this,
        points = projectedPoints,
    )
}

private fun resolvePreferredHitTarget(
    tap: ScreenPoint,
    projectedDrawings: List<ProjectedDrawing>,
    visibleHandlesByDrawingId: Map<String, List<ProjectedHandle>> = emptyMap(),
): DrawingHitResult? {
    val vertexHits = projectedDrawings.mapNotNull { drawing ->
        visibleHandleHit(
            tap = tap,
            handles = visibleHandlesByDrawingId[drawing.drawing.id],
            predicate = { target -> target is DrawingHitTarget.Vertex },
        ) ?: DrawingHitTesting.nearestVertexHit(tap = tap, drawing = drawing)
    }
    val endpointHits = projectedDrawings.mapNotNull { drawing ->
        visibleHandleHit(
            tap = tap,
            handles = visibleHandlesByDrawingId[drawing.drawing.id],
            predicate = { target -> target is DrawingHitTarget.Endpoint },
        ) ?: DrawingHitTesting.nearestEndpointHit(tap = tap, drawing = drawing)
    }
    val segmentHits = projectedDrawings.mapNotNull { drawing ->
        DrawingHitTesting.nearestSegmentHit(tap = tap, drawing = drawing)
    }
    val bodyHit = DrawingHitTesting.preferredDrawingBodyHit(tap = tap, drawings = projectedDrawings)

    return endpointHits.minByOrNull(DrawingHitResult::distancePx)
        ?: vertexHits.minByOrNull(DrawingHitResult::distancePx)
        ?: segmentHits.minByOrNull(DrawingHitResult::distancePx)
        ?: bodyHit
}

private fun visibleHandleOverridesForSelectedDrawing(
    canvasState: DrawingCanvasState,
    viewport: HandleViewport?,
    projector: (GeoPoint) -> ScreenPoint?,
): Map<String, List<ProjectedHandle>> {
    val selectedDrawingId = canvasState.selectedDrawingId ?: return emptyMap()
    val selectedDrawing = canvasState.drawings.firstOrNull { it.id == selectedDrawingId }
        ?: return emptyMap()
    if (selectedDrawing.isParametricShape()) return emptyMap()
    if (selectedDrawing.featureType != DrawingFeatureType.LINE && selectedDrawing.featureType != DrawingFeatureType.POLYGON) {
        return emptyMap()
    }

    val handles = projectSelectedDrawingHandles(
        drawing = selectedDrawing,
        handles = deriveVisibleHandles(
            featureType = selectedDrawing.featureType,
            points = selectedDrawing.points,
            context = VisibleHandleContext.SELECTED_DRAWING,
            viewport = viewport,
            projector = projector,
        ),
    )
    if (handles.isEmpty()) return emptyMap()
    return mapOf(selectedDrawing.id to handles)
}

private fun mapProjector(map: MapLibreMap): (GeoPoint) -> ScreenPoint? = { point ->
    map.projection.toScreenLocation(point.toLatLng()).let { projected ->
        ScreenPoint(projected.x, projected.y)
    }
}

private fun projectSelectedDrawingHandles(
    drawing: MapDrawing,
    handles: List<VisibleHandle>,
): List<ProjectedHandle> = handles.map { handle ->
    ProjectedHandle(
        target = when {
            drawing.featureType == DrawingFeatureType.LINE && handle.role == VisibleHandleRole.START ->
                DrawingHitTarget.Endpoint(drawingId = drawing.id, endpointIndex = handle.pointIndex)

            drawing.featureType == DrawingFeatureType.LINE && handle.role == VisibleHandleRole.END ->
                DrawingHitTarget.Endpoint(drawingId = drawing.id, endpointIndex = handle.pointIndex)

            else -> DrawingHitTarget.Vertex(drawingId = drawing.id, vertexIndex = handle.pointIndex)
        },
        point = handle.screenPoint,
    )
}

private fun visibleHandleHit(
    tap: ScreenPoint,
    handles: List<ProjectedHandle>?,
    predicate: (DrawingHitTarget) -> Boolean,
): DrawingHitResult? {
    val filteredHandles = handles?.filter { handle -> predicate(handle.target) }.orEmpty()
    if (filteredHandles.isEmpty()) return null
    return DrawingHitTesting.nearestHandleHit(
        tap = tap,
        handles = filteredHandles,
    )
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
): GeoPoint = map.projection.fromScreenLocation(PointF(x, y)).let(GeoPoint::fromLatLng)
