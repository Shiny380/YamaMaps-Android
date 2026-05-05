package com.dmcdev.yama.offline
import com.dmcdev.yama.*
import com.dmcdev.yama.R
import com.dmcdev.yama.BuildConfig


import android.graphics.PointF
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.PendingStroke
import com.dmcdev.yama.draw.hasDraggedBeyondTouchSlop
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

private class DownloadRegionGestureState {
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
internal fun DownloadRegionGestureOverlay(
    mapView: MapView,
    map: MapLibreMap?,
    regionSelection: RememberRegionSelection,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val gestureState = remember { DownloadRegionGestureState() }
    val touchSlop = remember(mapView) {
        ViewConfiguration.get(mapView.context).scaledTouchSlop.toFloat()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInteropFilter { event ->
                if (!enabled) {
                    gestureState.reset()
                    return@pointerInteropFilter false
                }

                val currentMap = map ?: return@pointerInteropFilter false
                handleDownloadRegionDragGesture(
                    event = event,
                    mapView = mapView,
                    map = currentMap,
                    regionSelection = regionSelection,
                    gestureState = gestureState,
                    touchSlop = touchSlop,
                )
            },
    )
}

private fun handleDownloadRegionDragGesture(
    event: MotionEvent,
    mapView: MapView,
    map: MapLibreMap,
    regionSelection: RememberRegionSelection,
    gestureState: DownloadRegionGestureState,
    touchSlop: Float,
): Boolean {
    val activePendingStroke = gestureState.pendingStroke
    val shouldHandleOverlay = activePendingStroke != null || regionSelection.isEmpty()
    if (!shouldHandleOverlay) {
        gestureState.reset()
        return false
    }

    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            gestureState.reset()
            gestureState.pendingStroke =
                projectDownloadRegionPoint(map, event.x, event.y)?.let { point ->
                    PendingStroke(
                        screenX = event.x,
                        screenY = event.y,
                        mapPoint = point,
                    )
                }
        }

        MotionEvent.ACTION_MOVE -> {
            when {
                gestureState.isDelegatingToMap -> {
                    forwardDownloadRegionMotionEventToMap(mapView = mapView, event = event)
                }

                event.pointerCount == 1 && !gestureState.ignoreSinglePointerUntilUp -> {
                    val pendingStroke = gestureState.pendingStroke ?: return true
                    val newPoint = projectDownloadRegionPoint(map, event.x, event.y) ?: return true
                    if (hasDraggedBeyondTouchSlop(
                            pendingStroke = pendingStroke,
                            x = event.x,
                            y = event.y,
                            touchSlop = touchSlop,
                        )
                    ) {
                        regionSelection.setRectangleFromCorners(
                            firstCorner = pendingStroke.mapPoint.toLatLng(),
                            secondCorner = newPoint.toLatLng(),
                        )
                    }
                }
            }
        }

        MotionEvent.ACTION_POINTER_DOWN -> {
            if (event.pointerCount >= 2) {
                regionSelection.clear()
                if (!gestureState.isDelegatingToMap) {
                    dispatchDownloadRegionSyntheticDownToMap(mapView = mapView, event = event)
                    gestureState.isDelegatingToMap = true
                }
                forwardDownloadRegionMotionEventToMap(
                    mapView = mapView,
                    event = event,
                    action = event.action,
                )
            }
        }

        MotionEvent.ACTION_POINTER_UP -> {
            if (gestureState.isDelegatingToMap) {
                forwardDownloadRegionMotionEventToMap(
                    mapView = mapView,
                    event = event,
                    action = event.action,
                )
                dispatchDownloadRegionCancelToMap(mapView = mapView, event = event)
                gestureState.isDelegatingToMap = false
            }
            gestureState.pendingStroke = null
            gestureState.ignoreSinglePointerUntilUp = true
        }

        MotionEvent.ACTION_UP -> {
            if (gestureState.isDelegatingToMap) {
                forwardDownloadRegionMotionEventToMap(mapView = mapView, event = event)
            }
            gestureState.reset()
        }

        MotionEvent.ACTION_CANCEL -> {
            if (gestureState.isDelegatingToMap) {
                dispatchDownloadRegionCancelToMap(mapView = mapView, event = event)
            }
            gestureState.reset()
        }
    }

    return true
}

private fun dispatchDownloadRegionSyntheticDownToMap(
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

private fun forwardDownloadRegionMotionEventToMap(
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

private fun dispatchDownloadRegionCancelToMap(
    mapView: MapView,
    event: MotionEvent,
) {
    MotionEvent.obtainNoHistory(event).also { cancelEvent ->
        cancelEvent.action = MotionEvent.ACTION_CANCEL
        mapView.onTouchEvent(cancelEvent)
        cancelEvent.recycle()
    }
}

private fun projectDownloadRegionPoint(
    map: MapLibreMap,
    x: Float,
    y: Float,
): GeoPoint? = map.projection.fromScreenLocation(PointF(x, y))?.let(GeoPoint::fromLatLng)
