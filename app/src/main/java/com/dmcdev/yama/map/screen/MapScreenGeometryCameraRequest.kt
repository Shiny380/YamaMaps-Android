package com.dmcdev.yama.map.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.map.location.GeometryCameraTarget
import com.dmcdev.yama.map.location.awaitPostedMapViewTask
import com.dmcdev.yama.map.location.resolveGeometryCameraTarget
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.ramani.compose.CameraMotionType
import org.ramani.compose.CameraPosition
import org.ramani.compose.CameraPositionState

internal data class GeometryCameraRequest(
    val requestToken: Int,
    val target: GeometryCameraTarget,
)

internal fun drawingGeometryCameraTarget(drawings: List<MapDrawing>): GeometryCameraTarget? =
    resolveGeometryCameraTarget(drawings.flatMap(MapDrawing::points).map { it.toLatLng() })

internal fun MapScreenRuntimeState.enqueueGeometryCameraRequest(target: GeometryCameraTarget?) {
    target ?: return
    pendingGeometryCameraRequest.value = GeometryCameraRequest(
        requestToken = nextGeometryCameraRequestToken.intValue++,
        target = target,
    )
}

internal fun consumeGeometryCameraRequest(
    request: GeometryCameraRequest?,
    requestToken: Int,
): GeometryCameraRequest? = request?.takeUnless { it.requestToken == requestToken }

@Composable
internal fun MapScreenGeometryCameraRequestEffect(
    request: GeometryCameraRequest?,
    mapView: MapView,
    mapLibreMap: MapLibreMap?,
    cameraPosition: CameraPositionState,
    onConsumed: (Int) -> Unit,
) {
    LaunchedEffect(request?.requestToken, mapLibreMap) {
        val activeRequest = request ?: return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        withFrameNanos { }
        awaitPostedMapViewTask(mapView)
        val bounds = activeRequest.target.bounds
        if (activeRequest.target.shouldFitBounds && bounds != null) {
            map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, GEOMETRY_CAMERA_PADDING_PX))
        } else {
            map.moveCamera(CameraUpdateFactory.newLatLng(activeRequest.target.focusPoint))
        }
        cameraPosition.position = CameraPosition(
            target = map.cameraPosition.target,
            zoom = map.cameraPosition.zoom,
            tilt = map.cameraPosition.tilt,
            bearing = map.cameraPosition.bearing,
            motionType = CameraMotionType.INSTANT,
            animationDurationMs = 0,
        )
        onConsumed(activeRequest.requestToken)
    }
}

private const val GEOMETRY_CAMERA_PADDING_PX = 64
