package com.example.mapapp.draw

import android.graphics.PointF
import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

private class GestureForwardingState {
    var isDelegatingToMap: Boolean = false
    var ignoreSinglePointerUntilUp: Boolean = false

    fun reset() {
        isDelegatingToMap = false
        ignoreSinglePointerUntilUp = false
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

                    DrawMode.POLYLINE -> {
                        val currentMap = map ?: return@pointerInteropFilter true
                        handlePolylineGesture(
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

private fun handlePolylineGesture(
    event: MotionEvent,
    mapView: MapView,
    map: MapLibreMap,
    canvasState: DrawingCanvasState,
    forwardingState: GestureForwardingState,
): Boolean {
    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            forwardingState.isDelegatingToMap = false
            forwardingState.ignoreSinglePointerUntilUp = false
            projectOffset(map, event.x, event.y)?.let(canvasState::startStroke)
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

        MotionEvent.ACTION_MOVE -> {
            when {
                forwardingState.isDelegatingToMap -> {
                    forwardMotionEventToMap(mapView = mapView, event = event)
                }

                forwardingState.ignoreSinglePointerUntilUp -> Unit
                event.pointerCount == 1 -> {
                    projectOffset(map, event.x, event.y)?.let(canvasState::appendPoint)
                }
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
