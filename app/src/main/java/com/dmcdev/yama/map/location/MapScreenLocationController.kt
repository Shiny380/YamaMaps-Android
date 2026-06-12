package com.dmcdev.yama.map.location

import android.content.Context
import android.location.Location
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import com.dmcdev.yama.ActiveRegionLocationValidationResult
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.R
import com.dmcdev.yama.RouteRecordingEntryGuardResult
import com.dmcdev.yama.map.featureTypel.CameraModeCustom
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.resolveActiveRegionLocationValidationResult
import com.dmcdev.yama.resolveRouteRecordingEntryGuard
import com.dmcdev.yama.utils.AppLocationClient
import com.dmcdev.yama.utils.checkLocationPermissions
import com.dmcdev.yama.utils.isCoordinateInsideBounds
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.maps.MapView
import org.ramani.compose.CameraPosition
import org.ramani.compose.CameraPositionState
import java.util.concurrent.TimeUnit

internal class MapScreenLocationController(
    private val context: Context,
    private val mapView: MapView,
    private val locationClient: AppLocationClient,
    private val userLocation: MutableState<Location>,
    private val activeRegionBounds: LatLngBounds?,
    private val cameraModeCustom: MutableState<CameraModeCustom>,
    private val cameraMode: MutableIntState,
    private val cameraPosition: CameraPositionState,
    private val observedCameraPosition: MutableState<CameraPosition>,
    private val hasLocationPermission: MutableState<Boolean>,
    private val isPassiveLocationHealthy: MutableState<Boolean>,
    private val passiveLocationRestartToken: MutableIntState,
    private val hasShownPassiveLocationUnavailableNotice: MutableState<Boolean>,
    private val isLocationTrackingEnabled: MutableState<Boolean>,
) {
    fun resetLocationTracking() {
        resetLocationTrackingState(
            cameraModeCustom = cameraModeCustom,
            cameraMode = cameraMode,
            onLocationTrackingEnabledChange = { isLocationTrackingEnabled.value = it },
        )
    }

    fun currentLocationIsFresh(location: Location): Boolean = hasFreshResolvedUserLocation(
        location = location,
        nowElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
    )

    fun syncLocationPermissionState(hasPermission: Boolean) {
        hasLocationPermission.value = hasPermission
        if (!hasPermission) {
            isPassiveLocationHealthy.value = false
        }
    }

    fun notifyLocationUnavailableOnce() {
        if (hasShownPassiveLocationUnavailableNotice.value) return
        notifyLocationUnavailable(context)
        hasShownPassiveLocationUnavailableNotice.value = true
    }

    fun markPassiveLocationStarted() {
        isPassiveLocationHealthy.value = true
    }

    fun markPassiveLocationUpdated() {
        isPassiveLocationHealthy.value = true
        hasShownPassiveLocationUnavailableNotice.value = false
    }

    fun requestPassiveLocationRetry() {
        if (hasLocationPermission.value && !isPassiveLocationHealthy.value) {
            passiveLocationRestartToken.intValue += 1
        }
    }

    fun handlePassiveLocationFailure() {
        isPassiveLocationHealthy.value = false
        val decision = resolvePassiveLocationFailureDecision(
            isTrackingActive = isTrackingActive(cameraModeCustom.value),
            hasShownUnavailableNotice = hasShownPassiveLocationUnavailableNotice.value,
        )
        if (decision.shouldResetTracking) {
            resetLocationTracking()
        }
        if (decision.shouldNotifyUnavailable) {
            notifyLocationUnavailableOnce()
        }
    }

    fun userInsideActiveRegion(location: Location): Boolean = isUserLocationInsideActiveRegion(
        location = location,
        activeRegionBounds = activeRegionBounds,
    )

    fun handlePermissionGrantedForTracking() {
        handleLocationPermissionGranted(
            context = context,
            mapView = mapView,
            cameraModeCustom = cameraModeCustom,
            cameraMode = cameraMode,
            cameraPosition = cameraPosition,
            observedCameraPosition = observedCameraPosition,
            userLocation = userLocation,
            onLocationTrackingEnabledChange = { isLocationTrackingEnabled.value = it },
        )
    }

    fun resolveCurrentLocationForTracking(
        onResolvedInsideRegion: () -> Unit,
        onResolvedOutsideRegion: () -> Unit,
        onLocationUnavailable: () -> Unit,
    ) {
        resolveCurrentLocationForActiveRegion(
            locationClient = locationClient,
            userLocation = userLocation,
            isUserLocationInsideActiveRegion = { location -> userInsideActiveRegion(location) },
            isResolvedLocationUsable = { location -> currentLocationIsFresh(location) },
            onResolvedInsideRegion = { onResolvedInsideRegion() },
            onResolvedOutsideRegion = onResolvedOutsideRegion,
            onLocationUnavailable = onLocationUnavailable,
        )
    }

    fun beginRouteRecordingForActiveRegion(
        hasActiveRegion: Boolean,
        hasRecordingDraft: Boolean,
        requestPermission: () -> Unit,
        enterRecordSession: () -> Unit,
    ) {
        when (
            resolveRouteRecordingEntryGuard(
                hasActiveRegion = hasActiveRegion,
                hasRecordingDraft = hasRecordingDraft,
            )
        ) {
            RouteRecordingEntryGuardResult.NO_ACTIVE_REGION -> return
            RouteRecordingEntryGuardResult.ALLOW_EXISTING_DRAFT -> {
                enterRecordSession()
                return
            }

            RouteRecordingEntryGuardResult.REQUIRES_LOCATION_CHECK -> Unit
        }
        if (!checkLocationPermissions(context)) {
            hasLocationPermission.value = false
            requestPermission()
            return
        }
        hasLocationPermission.value = true
        resolveCurrentLocationForTracking(
            onResolvedInsideRegion = { enterRecordSession() },
            onResolvedOutsideRegion = { notifyLocationOutsideRegion(context) },
            onLocationUnavailable = { notifyLocationUnavailableOnce() },
        )
    }

    fun handleLocationButtonClick(
        requestPermission: () -> Unit,
    ) {
        val hasPermission = checkLocationPermissions(context)
        syncLocationPermissionState(hasPermission)
        if (hasPermission && !isPassiveLocationHealthy.value) {
            requestPassiveLocationRetry()
        }
        when (
            resolveLocationButtonAction(
                hasLocationPermission = hasPermission,
                hasFreshResolvedUserLocation = currentLocationIsFresh(userLocation.value),
                isUserInsideActiveRegion = userInsideActiveRegion(userLocation.value),
            )
        ) {
            LocationButtonAction.REQUEST_PERMISSION -> {
                hasLocationPermission.value = false
                requestPermission()
            }

            LocationButtonAction.RESOLVE_CURRENT_LOCATION -> {
                hasLocationPermission.value = true
                resolveCurrentLocationForTracking(
                    onResolvedInsideRegion = {
                        hasShownPassiveLocationUnavailableNotice.value = false
                        val nextMode = setNextCameraMode(
                            cameraModeCustom,
                            cameraMode,
                            cameraPosition,
                            observedCameraPosition.value,
                            userLocation.value,
                        )
                        isLocationTrackingEnabled.value = nextMode != CameraModeCustom.NONE
                    },
                    onResolvedOutsideRegion = {
                        hasShownPassiveLocationUnavailableNotice.value = false
                        notifyLocationOutsideRegion(context)
                        resetLocationTracking()
                    },
                    onLocationUnavailable = {
                        resetLocationTracking()
                        notifyLocationUnavailableOnce()
                    },
                )
            }

            LocationButtonAction.NOTIFY_OUTSIDE_REGION -> {
                notifyLocationOutsideRegion(context)
                resetLocationTracking()
            }

            LocationButtonAction.TOGGLE_TRACKING -> {
                hasLocationPermission.value = true
                val nextMode = setNextCameraMode(
                    cameraModeCustom,
                    cameraMode,
                    cameraPosition,
                    observedCameraPosition.value,
                    userLocation.value,
                )
                isLocationTrackingEnabled.value = nextMode != CameraModeCustom.NONE
            }
        }
    }
}

internal fun resetLocationTrackingState(
    cameraModeCustom: MutableState<CameraModeCustom>,
    cameraMode: MutableIntState,
    onLocationTrackingEnabledChange: (Boolean) -> Unit,
) {
    cameraModeCustom.value = CameraModeCustom.NONE
    cameraMode.intValue = CameraMode.NONE
    onLocationTrackingEnabledChange(false)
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

internal enum class LocationButtonAction {
    REQUEST_PERMISSION,
    RESOLVE_CURRENT_LOCATION,
    NOTIFY_OUTSIDE_REGION,
    TOGGLE_TRACKING,
}

internal fun hasFreshResolvedUserLocation(
    location: Location,
    nowElapsedRealtimeNanos: Long,
    maxAgeMillis: Long = MAX_USER_LOCATION_AGE_MILLIS,
    maxAccuracyMeters: Float = MAX_USER_LOCATION_ACCURACY_METERS,
): Boolean = isFreshResolvedUserLocation(
    locationProvider = location.provider,
    hasAccuracy = location.hasAccuracy(),
    accuracyMeters = location.accuracy,
    locationElapsedRealtimeNanos = location.elapsedRealtimeNanos,
    nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
    maxAgeMillis = maxAgeMillis,
    maxAccuracyMeters = maxAccuracyMeters,
)

internal fun isFreshResolvedUserLocation(
    locationProvider: String?,
    hasAccuracy: Boolean,
    accuracyMeters: Float,
    locationElapsedRealtimeNanos: Long,
    nowElapsedRealtimeNanos: Long,
    maxAgeMillis: Long = MAX_USER_LOCATION_AGE_MILLIS,
    maxAccuracyMeters: Float = MAX_USER_LOCATION_ACCURACY_METERS,
): Boolean {
    if (locationProvider == null) return false
    if (!hasAccuracy) return false
    if (!accuracyMeters.isFinite() || accuracyMeters > maxAccuracyMeters) return false
    if (locationElapsedRealtimeNanos <= 0L) return false
    val ageNanos = nowElapsedRealtimeNanos - locationElapsedRealtimeNanos
    if (ageNanos < 0L) return false
    return TimeUnit.NANOSECONDS.toMillis(ageNanos) <= maxAgeMillis
}

internal fun resolveLocationButtonAction(
    hasLocationPermission: Boolean,
    hasFreshResolvedUserLocation: Boolean,
    isUserInsideActiveRegion: Boolean,
): LocationButtonAction = when {
    !hasLocationPermission -> LocationButtonAction.REQUEST_PERMISSION
    !hasFreshResolvedUserLocation -> LocationButtonAction.RESOLVE_CURRENT_LOCATION
    !isUserInsideActiveRegion -> LocationButtonAction.NOTIFY_OUTSIDE_REGION
    else -> LocationButtonAction.TOGGLE_TRACKING
}

internal data class PassiveTrackingUpdateDecision(
    val shouldResetTracking: Boolean,
    val shouldNotifyOutsideRegion: Boolean,
)

internal fun resolvePassiveTrackingUpdateDecision(
    isTrackingActive: Boolean,
    isUserInsideActiveRegion: Boolean,
    hasShownOutsideRegionNotice: Boolean,
): PassiveTrackingUpdateDecision = when {
    !isTrackingActive || isUserInsideActiveRegion -> PassiveTrackingUpdateDecision(
        shouldResetTracking = false,
        shouldNotifyOutsideRegion = false,
    )

    hasShownOutsideRegionNotice -> PassiveTrackingUpdateDecision(
        shouldResetTracking = false,
        shouldNotifyOutsideRegion = false,
    )

    else -> PassiveTrackingUpdateDecision(
        shouldResetTracking = true,
        shouldNotifyOutsideRegion = true,
    )
}

internal data class PassiveLocationFailureDecision(
    val shouldResetTracking: Boolean,
    val shouldNotifyUnavailable: Boolean,
)

internal fun resolvePassiveLocationFailureDecision(
    isTrackingActive: Boolean,
    hasShownUnavailableNotice: Boolean,
): PassiveLocationFailureDecision = when {
    !isTrackingActive -> PassiveLocationFailureDecision(
        shouldResetTracking = false,
        shouldNotifyUnavailable = false,
    )

    else -> PassiveLocationFailureDecision(
        shouldResetTracking = true,
        shouldNotifyUnavailable = !hasShownUnavailableNotice,
    )
}

internal fun isTrackingActive(cameraModeCustom: CameraModeCustom): Boolean =
    cameraModeCustom != CameraModeCustom.NONE

internal fun resolveCurrentLocationForActiveRegion(
    locationClient: AppLocationClient,
    userLocation: MutableState<Location>,
    isUserLocationInsideActiveRegion: (Location) -> Boolean,
    isResolvedLocationUsable: (Location) -> Boolean = { true },
    onResolvedInsideRegion: (Location) -> Unit,
    onResolvedOutsideRegion: () -> Unit,
    onLocationUnavailable: () -> Unit,
) {
    locationClient.getLastKnownLocation(
        onSuccess = { newLocation ->
            val resolvedLocation = newLocation?.takeIf(isResolvedLocationUsable)
            if (resolvedLocation != null) {
                Log.d(MAP_SCREEN_TAG, "Last location: $newLocation")
                userLocation.value = resolvedLocation
            }

            when (
                resolveActiveRegionLocationValidationResult(
                    hasResolvedLocation = resolvedLocation != null,
                    isUserInsideActiveRegion = resolvedLocation?.let(
                        isUserLocationInsideActiveRegion
                    ) == true,
                )
            ) {
                ActiveRegionLocationValidationResult.CONTINUE ->
                    onResolvedInsideRegion(requireNotNull(resolvedLocation))

                ActiveRegionLocationValidationResult.CANCEL_OUTSIDE_ACTIVE_REGION ->
                    onResolvedOutsideRegion()

                ActiveRegionLocationValidationResult.LOCATION_UNAVAILABLE ->
                    onLocationUnavailable()
            }
        },
        onFailure = { exception ->
            Log.d(MAP_SCREEN_TAG, "Last location error: ${exception.message}")
            onLocationUnavailable()
        },
    )
}

internal fun handleLocationPermissionGranted(
    context: Context,
    mapView: MapView,
    cameraModeCustom: MutableState<CameraModeCustom>,
    cameraMode: MutableIntState,
    cameraPosition: CameraPositionState,
    observedCameraPosition: MutableState<CameraPosition>,
    userLocation: MutableState<Location>,
    onLocationTrackingEnabledChange: (Boolean) -> Unit,
) {
    val nextMode = setNextCameraMode(
        cameraModeCustom = cameraModeCustom,
        cameraMode = cameraMode,
        cameraPosition = cameraPosition,
        currentCameraPosition = observedCameraPosition.value,
        userLocation = userLocation.value,
    )
    onLocationTrackingEnabledChange(nextMode != CameraModeCustom.NONE)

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

internal const val MAX_USER_LOCATION_AGE_MILLIS = 15_000L
internal const val MAX_USER_LOCATION_ACCURACY_METERS = 100f
