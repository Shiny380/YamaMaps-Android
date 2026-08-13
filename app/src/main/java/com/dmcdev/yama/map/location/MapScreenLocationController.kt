package com.dmcdev.yama.map.location

import android.annotation.SuppressLint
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
import org.maplibre.android.location.modes.CameraMode
import org.ramani.compose.CameraPosition
import org.ramani.compose.CameraPositionState
import java.util.concurrent.TimeUnit

internal class MapScreenLocationController(
    private val context: Context,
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
    private val pendingLocationAction: MutableState<PendingLocationAction?>,
    private val pendingLocationRequestId: MutableIntState,
) {
    fun resetLocationTracking() {
        pendingLocationAction.value = null
        resetLocationTrackingState(
            cameraModeCustom = cameraModeCustom,
            cameraMode = cameraMode,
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
            pendingLocationAction.value = null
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

    fun requestPendingLocationTracking() {
        pendingLocationRequestId.intValue += 1
        pendingLocationAction.value = PendingLocationAction.ENABLE_TRACKING
        hasShownPassiveLocationUnavailableNotice.value = false
        requestPassiveLocationRetry()
    }

    fun timeoutPendingLocationTracking(requestId: Int) {
        if (!shouldTimeoutPendingLocationAction(
                pendingAction = pendingLocationAction.value,
                activeRequestId = pendingLocationRequestId.intValue,
                timeoutRequestId = requestId,
            )
        ) return
        resetLocationTracking()
        notifyLocationUnavailableOnce()
    }

    fun completePendingLocationTracking() {
        when (
            resolvePendingLocationAction(
                pendingAction = pendingLocationAction.value,
                hasLocationPermission = hasLocationPermission.value,
                hasUsableCachedLocation = hasUsableCachedLocationForInitialTracking(
                    userLocation.value,
                ),
                isUserInsideActiveRegion = userInsideActiveRegion(userLocation.value),
            )
        ) {
            PendingLocationActionResolution.WAIT -> return
            PendingLocationActionResolution.CANCEL_PERMISSION_LOST -> resetLocationTracking()

            PendingLocationActionResolution.CANCEL_OUTSIDE_REGION -> {
                hasShownPassiveLocationUnavailableNotice.value = false
                notifyLocationOutsideRegion(context)
                resetLocationTracking()
            }

            PendingLocationActionResolution.COMPLETE_TRACKING -> {
                pendingLocationAction.value = null
                hasShownPassiveLocationUnavailableNotice.value = false
                setNextCameraMode(
                    cameraModeCustom,
                    cameraMode,
                    cameraPosition,
                    observedCameraPosition.value,
                    userLocation.value,
                )
            }
        }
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
                requestPendingLocationTracking()
            }

            LocationButtonAction.NOTIFY_OUTSIDE_REGION -> {
                notifyLocationOutsideRegion(context)
                resetLocationTracking()
            }

            LocationButtonAction.TOGGLE_TRACKING -> {
                hasLocationPermission.value = true
                setNextCameraMode(
                    cameraModeCustom,
                    cameraMode,
                    cameraPosition,
                    observedCameraPosition.value,
                    userLocation.value,
                )
            }
        }
    }
}

internal fun resetLocationTrackingState(
    cameraModeCustom: MutableState<CameraModeCustom>,
    cameraMode: MutableIntState,
) {
    cameraModeCustom.value = CameraModeCustom.NONE
    cameraMode.intValue = CameraMode.NONE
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

internal enum class PendingLocationAction {
    ENABLE_TRACKING,
}

internal fun shouldTimeoutPendingLocationAction(
    pendingAction: PendingLocationAction?,
    activeRequestId: Int,
    timeoutRequestId: Int,
): Boolean = pendingAction != null && activeRequestId == timeoutRequestId

internal enum class PendingLocationActionResolution {
    WAIT,
    COMPLETE_TRACKING,
    CANCEL_OUTSIDE_REGION,
    CANCEL_PERMISSION_LOST,
}

internal fun resolvePendingLocationAction(
    pendingAction: PendingLocationAction?,
    hasLocationPermission: Boolean,
    hasUsableCachedLocation: Boolean,
    isUserInsideActiveRegion: Boolean,
): PendingLocationActionResolution = when {
    pendingAction == null -> PendingLocationActionResolution.WAIT
    !hasLocationPermission -> PendingLocationActionResolution.CANCEL_PERMISSION_LOST
    !hasUsableCachedLocation -> PendingLocationActionResolution.WAIT
    !isUserInsideActiveRegion -> PendingLocationActionResolution.CANCEL_OUTSIDE_REGION
    else -> PendingLocationActionResolution.COMPLETE_TRACKING
}

internal enum class LocationButtonAction {
    REQUEST_PERMISSION,
    RESOLVE_CURRENT_LOCATION,
    NOTIFY_OUTSIDE_REGION,
    TOGGLE_TRACKING,
}

internal fun hasUsableCachedLocationForInitialTracking(location: Location): Boolean =
    isUsableCachedLocationForInitialTracking(
        locationProvider = location.provider,
        latitude = location.latitude,
        longitude = location.longitude,
    )

internal fun isUsableCachedLocationForInitialTracking(
    locationProvider: String?,
    latitude: Double,
    longitude: Double,
): Boolean = locationProvider != null &&
        latitude.isFinite() && latitude in -90.0..90.0 &&
        longitude.isFinite() && longitude in -180.0..180.0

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

@SuppressLint("MissingPermission")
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

internal const val MAX_USER_LOCATION_AGE_MILLIS = 15_000L
internal const val MAX_USER_LOCATION_ACCURACY_METERS = 100f
