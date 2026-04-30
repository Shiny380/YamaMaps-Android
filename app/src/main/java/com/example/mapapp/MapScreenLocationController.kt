package com.example.mapapp

import android.content.Context
import android.location.Location
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import com.example.mapapp.utils.MapLibreFusedLocationProviderImplCustom
import com.example.mapapp.utils.isCoordinateInsideBounds
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.engine.LocationEngineCallback
import org.maplibre.android.location.engine.LocationEngineResult
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.maps.MapView
import org.ramani.compose.CameraPosition

internal fun resetLocationTrackingState(
    cameraModeCustom: MutableState<CameraModeCustom>,
    cameraMode: MutableIntState,
    onLocationEnabledChange: (Boolean) -> Unit,
) {
    cameraModeCustom.value = CameraModeCustom.NONE
    cameraMode.intValue = CameraMode.NONE
    onLocationEnabledChange(false)
}

internal fun resolveActiveRegionBounds(
    onlineRegion: NavRegion?,
    offlineRegion: org.maplibre.android.offline.OfflineRegion?,
): LatLngBounds? = onlineRegion?.bounds ?: offlineRegion?.definition?.bounds

internal fun isUserLocationInsideActiveRegion(
    location: Location,
    activeRegionBounds: LatLngBounds?,
): Boolean {
    val bounds = activeRegionBounds ?: return true
    return isCoordinateInsideBounds(location.latitude, location.longitude, bounds)
}

internal fun notifyLocationOutsideRegion(context: Context) {
    Toast.makeText(
        context,
        context.getString(R.string.location_outside_region_tracking_disabled),
        Toast.LENGTH_SHORT,
    ).show()
}

internal fun notifyLocationUnavailable(context: Context) {
    Toast.makeText(
        context,
        context.getString(R.string.location_unavailable),
        Toast.LENGTH_SHORT,
    ).show()
}

internal fun resolveCurrentLocationForActiveRegion(
    locationEngine: MapLibreFusedLocationProviderImplCustom,
    userLocation: MutableState<Location>,
    isUserLocationInsideActiveRegion: (Location) -> Boolean,
    onResolvedInsideRegion: (Location) -> Unit,
    onResolvedOutsideRegion: () -> Unit,
    onLocationUnavailable: () -> Unit,
) {
    locationEngine.getLastLocation(object : LocationEngineCallback<LocationEngineResult?> {
        override fun onSuccess(result: LocationEngineResult?) {
            val newLocation = result?.lastLocation
            if (newLocation != null) {
                Log.d(MAP_SCREEN_TAG, "Last location: $newLocation")
                userLocation.value = newLocation
            }

            when (
                resolveActiveRegionLocationValidationResult(
                    hasResolvedLocation = newLocation != null,
                    isUserInsideActiveRegion = newLocation?.let(isUserLocationInsideActiveRegion) == true,
                )
            ) {
                ActiveRegionLocationValidationResult.CONTINUE ->
                    onResolvedInsideRegion(requireNotNull(newLocation))

                ActiveRegionLocationValidationResult.CANCEL_OUTSIDE_ACTIVE_REGION ->
                    onResolvedOutsideRegion()

                ActiveRegionLocationValidationResult.LOCATION_UNAVAILABLE ->
                    onLocationUnavailable()
            }
        }

        override fun onFailure(exception: Exception) {
            Log.d(MAP_SCREEN_TAG, "Last location error: ${exception.message}")
            onLocationUnavailable()
        }
    })
}

internal fun handleLocationPermissionGranted(
    context: Context,
    mapView: MapView,
    cameraModeCustom: MutableState<CameraModeCustom>,
    cameraMode: MutableIntState,
    cameraPosition: MutableState<CameraPosition>,
    userLocation: MutableState<Location>,
    onLocationEnabledChange: (Boolean) -> Unit,
) {
    onLocationEnabledChange(true)
    setNextCameraMode(
        cameraModeCustom = cameraModeCustom,
        cameraMode = cameraMode,
        cameraPosition = cameraPosition,
        userLocation = userLocation.value,
    )

    mapView.getMapAsync { map ->
        Log.d(MAP_SCREEN_TAG, "Checking Location Cmp Activated")
        if (map.style == null) return@getMapAsync

        map.getStyle { style ->
            val locationComponent = map.locationComponent
            if (!locationComponent.isLocationComponentActivated) {
                val options = LocationComponentActivationOptions.builder(
                    context,
                    style,
                ).build()
                locationComponent.activateLocationComponent(options)
                Log.d(MAP_SCREEN_TAG, "Setting Location Cmp Activated")
            }

            Log.d(MAP_SCREEN_TAG, "End Location Cmp Activated")
            locationComponent.isLocationComponentEnabled = true
            locationComponent.cameraMode = CameraMode.TRACKING
        }
    }
}
