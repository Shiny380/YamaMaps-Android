package com.dmcdev.yama.map.location

import android.location.Location
import android.util.Log
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.map.featureTypel.CameraModeCustom
import com.dmcdev.yama.map.featureTypel.SavedMapCamera
import com.dmcdev.yama.utils.verticesToBounds
import kotlinx.coroutines.suspendCancellableCoroutine
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.ramani.compose.CameraMotionType
import org.ramani.compose.CameraPosition
import org.ramani.compose.CameraPositionState
import kotlin.coroutines.resume

internal suspend fun awaitPostedMapViewTask(mapView: MapView) {
    suspendCancellableCoroutine { continuation ->
        mapView.post {
            if (continuation.isActive) {
                continuation.resume(Unit)
            }
        }
    }
}

fun estimateFirstTileZoomForBounds(
    map: MapLibreMap?,
    bounds: LatLngBounds,
    paddingPx: Int = 64,
): Double {
    val activeMap = map ?: return 1.0
    val previousCamera = activeMap.cameraPosition
    return try {
        activeMap.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, paddingPx))
        activeMap.cameraPosition.zoom
    } catch (exception: Exception) {
        Log.w(MAP_SCREEN_TAG, "Failed to estimate default zoom from bounds", exception)
        1.0
    } finally {
        try {
            activeMap.moveCamera(CameraUpdateFactory.newCameraPosition(previousCamera))
        } catch (restoreError: Exception) {
            Log.w(
                MAP_SCREEN_TAG,
                "Failed to restore camera after estimating bounds zoom",
                restoreError,
            )
        }
    }
}

fun setMapToRegion(
    mapView: MapView,
    bounds: LatLngBounds,
    cameraPosition: CameraPositionState,
    savedCamera: SavedMapCamera? = null,
) {
    mapView.getMapAsync { map ->
        configureRegionCamera(
            map = map,
            bounds = bounds,
            cameraPosition = cameraPosition,
            savedCamera = savedCamera,
        )
    }
}

internal fun configureRegionCamera(
    map: MapLibreMap,
    bounds: LatLngBounds,
    cameraPosition: CameraPositionState,
    savedCamera: SavedMapCamera?,
) {
    map.setLatLngBoundsForCameraTarget(bounds)
    map.setMinZoomPreference(1.0)
    map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 64))
    map.setMinZoomPreference(map.cameraPosition.zoom)
    savedCamera?.let { saved ->
        map.moveCamera(
            CameraUpdateFactory.newCameraPosition(
                org.maplibre.android.camera.CameraPosition.Builder()
                    .target(LatLng(saved.latitude, saved.longitude))
                    .zoom(saved.zoom)
                    .bearing(saved.bearing)
                    .tilt(saved.tilt)
                    .build(),
            ),
        )
    }
    cameraPosition.position = CameraPosition(
        target = map.cameraPosition.target,
        zoom = map.cameraPosition.zoom,
        tilt = map.cameraPosition.tilt,
        bearing = map.cameraPosition.bearing,
        motionType = CameraMotionType.INSTANT,
        animationDurationMs = 0,
    )
}

internal data class GeometryCameraTarget(
    val focusPoint: LatLng,
    val bounds: LatLngBounds? = null,
) {
    val shouldFitBounds: Boolean
        get() = bounds != null &&
                (bounds.latitudeNorth != bounds.latitudeSouth ||
                        bounds.longitudeEast != bounds.longitudeWest)
}

internal fun resolveGeometryCameraTarget(points: List<LatLng>): GeometryCameraTarget? {
    val focusPoint = points.firstOrNull() ?: return null
    val bounds = points.takeIf { it.size >= 2 }?.let(::verticesToBounds)
    return GeometryCameraTarget(
        focusPoint = focusPoint,
        bounds = bounds,
    )
}

fun SavedMapCamera.toRamaniCameraPosition(): CameraPosition = CameraPosition(
    target = LatLng(latitude, longitude),
    zoom = zoom,
    tilt = tilt,
    bearing = bearing,
    motionType = CameraMotionType.INSTANT,
    animationDurationMs = 0,
)

fun setNextCameraMode(
    cameraModeCustom: MutableState<CameraModeCustom>,
    cameraMode: MutableIntState,
    cameraPosition: CameraPositionState,
    currentCameraPosition: CameraPosition,
    userLocation: Location,
): CameraModeCustom {
    when (cameraModeCustom.value) {
        CameraModeCustom.NONE -> {
            cameraModeCustom.value = CameraModeCustom.TRACKING
            cameraMode.intValue = CameraMode.TRACKING
            cameraPosition.position = currentCameraPosition.copy(
                target = LatLng(userLocation.latitude, userLocation.longitude),
            )
            return CameraModeCustom.TRACKING
        }

        CameraModeCustom.TRACKING -> {
            cameraModeCustom.value = CameraModeCustom.TRACKING_COMPASS
            cameraMode.intValue = CameraMode.TRACKING_COMPASS
            return CameraModeCustom.TRACKING_COMPASS
        }

        else -> {
            cameraModeCustom.value = CameraModeCustom.NONE
            cameraMode.intValue = CameraMode.NONE
            cameraPosition.position = currentCameraPosition.copy(
                bearing = 0.0,
                target = LatLng(userLocation.latitude, userLocation.longitude),
            )
            return CameraModeCustom.NONE
        }
    }
}
