package com.dmcdev.yama.map.screen

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.MapStyle
import com.dmcdev.yama.MapViewModel
import com.dmcdev.yama.OfflineRegionMetadata
import com.dmcdev.yama.R
import com.dmcdev.yama.StyleStateBucket
import com.dmcdev.yama.clearRequestedStyle
import com.dmcdev.yama.draw.DrawingCanvasState
import com.dmcdev.yama.draw.DrawingVisibleHandleSnapshot
import com.dmcdev.yama.draw.DrawingVisibleHandleSnapshotRebuildRequest
import com.dmcdev.yama.draw.ScreenPoint
import com.dmcdev.yama.draw.buildDrawingVisibleHandleSnapshot
import com.dmcdev.yama.draw.handleBrowseDrawingTap
import com.dmcdev.yama.map.featureTypel.CameraModeCustom
import com.dmcdev.yama.map.featureTypel.MapActivityState
import com.dmcdev.yama.map.featureTypel.SavedMapCamera
import com.dmcdev.yama.map.location.awaitPostedMapViewTask
import com.dmcdev.yama.map.location.configureRegionCamera
import com.dmcdev.yama.map.location.isTrackingActive
import com.dmcdev.yama.map.location.resolvePassiveTrackingUpdateDecision
import com.dmcdev.yama.map.location.setMapToRegion
import com.dmcdev.yama.map.location.toRamaniCameraPosition
import com.dmcdev.yama.map.policy.persistedMapActivityState
import com.dmcdev.yama.map.screen.route.DisplayedSavedRoute
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.RememberRegionSelection
import com.dmcdev.yama.record.RecordingDemElevationProvider
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.RouteRecordingInterruptionReason
import com.dmcdev.yama.record.RouteRecordingRuntime
import com.dmcdev.yama.record.RouteRecordingServiceController
import com.dmcdev.yama.record.RouteRecordingStatus
import com.dmcdev.yama.resolveCanvasRegionId
import com.dmcdev.yama.resolveOfflineMapOpenKey
import com.dmcdev.yama.resolveOfflineRegionDisplayLabel
import com.dmcdev.yama.resolveOfflineStyleSelection
import com.dmcdev.yama.resolveOnlineMapOpenKey
import com.dmcdev.yama.resolveOnlineStyleSelection
import com.dmcdev.yama.shouldDiscardWipForRegionOpen
import com.dmcdev.yama.utils.AppLocationClient
import com.dmcdev.yama.utils.buildSharedHighAccuracyLocationRequest
import com.dmcdev.yama.utils.checkLocationPermissions
import com.dmcdev.yama.withRequestedStyle
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.gestures.MoveGestureDetector
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlin.coroutines.resume
import org.ramani.compose.CameraPosition
import org.ramani.compose.CameraPositionState
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal fun shouldReloadMissingMapStyle(
    mapIsActive: Boolean,
    requestedStyleUri: String?,
    nativeStyleUri: String?,
): Boolean = mapIsActive && !requestedStyleUri.isNullOrBlank() &&
    nativeStyleUri != requestedStyleUri

internal fun canStartMapStyleLoad(
    mode: com.dmcdev.yama.map.featureTypel.MapMode,
    sessionHealth: com.dmcdev.yama.auth.AuthSessionHealth,
    alreadyStarted: Boolean,
): Boolean = mode == com.dmcdev.yama.map.featureTypel.MapMode.OFFLINE ||
    alreadyStarted || sessionHealth === com.dmcdev.yama.auth.AuthSessionHealth.Healthy

internal fun shouldRecoverMapStyle(
    mapIsActive: Boolean,
    styleLoadAllowed: Boolean,
    requestedStyleUri: String?,
    loadedStyleUri: String?,
    nativeStyleUri: String?,
    styleMetadataReady: Boolean,
): Boolean = mapIsActive && styleLoadAllowed && !requestedStyleUri.isNullOrBlank() &&
    (requestedStyleUri != loadedStyleUri ||
        requestedStyleUri != nativeStyleUri || !styleMetadataReady)

private const val INITIAL_STYLE_RECOVERY_DELAY_MS = 10_000L
private const val REACTIVE_STYLE_RECOVERY_DELAY_MS = 750L
private const val STYLE_RECOVERY_LOAD_TIMEOUT_MS = 10_000L
private const val MAX_STYLE_RECOVERY_ATTEMPTS = 3

private suspend fun awaitRecoveryMap(mapView: MapView): MapLibreMap? =
    kotlinx.coroutines.withTimeoutOrNull(3_000L) {
        kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
            mapView.getMapAsync { map ->
                if (continuation.isActive) continuation.resume(map)
            }
        }
    }

/**
 * Recovery for native style failures, delayed auth restoration, and long background periods.
 * A failed setStyle() has no success callback; the watchdog checks again after each attempt.
 * Retries are bounded per foreground session and never clear the disk tile cache.
 */
@Composable
internal fun MapScreenStyleRecoveryEffect(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    mapView: MapView,
    isActive: Boolean,
    styleLoadAllowed: Boolean,
    requestedStyleUri: String?,
    loadedStyleUri: String?,
    styleMetadataReady: Boolean,
    authRecoveryEpoch: Int,
    onStyleReloaded: (Style) -> Unit,
) {
    val foregroundEpoch = androidx.compose.runtime.remember(mapView) {
        androidx.compose.runtime.mutableIntStateOf(0)
    }
    val failureEpoch = androidx.compose.runtime.remember(mapView) {
        androidx.compose.runtime.mutableIntStateOf(0)
    }
    val foreground = androidx.compose.runtime.remember(lifecycleOwner) {
        androidx.compose.runtime.mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        )
    }
    val recoveryAttempts = androidx.compose.runtime.remember(mapView, requestedStyleUri) {
        androidx.compose.runtime.mutableIntStateOf(0)
    }
    val lastHandledAuthRecovery = androidx.compose.runtime.remember(mapView, requestedStyleUri) {
        androidx.compose.runtime.mutableIntStateOf(0)
    }
    val lastHandledFailure = androidx.compose.runtime.remember(mapView, requestedStyleUri) {
        androidx.compose.runtime.mutableIntStateOf(0)
    }
    val latestIsActive = rememberUpdatedState(isActive)
    val latestStyleAllowed = rememberUpdatedState(styleLoadAllowed)
    val latestRequestedUri = rememberUpdatedState(requestedStyleUri)
    val latestLoadedUri = rememberUpdatedState(loadedStyleUri)
    val latestMetadataReady = rememberUpdatedState(styleMetadataReady)
    val latestStyleCallback = rememberUpdatedState(onStyleReloaded)

    DisposableEffect(lifecycleOwner, mapView) {
        val listener = MapView.OnDidFailLoadingMapListener { message ->
            Log.w(MAP_SCREEN_TAG, "Native map load failed: $message")
            failureEpoch.intValue += 1
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    foreground.value = true
                    foregroundEpoch.intValue += 1
                }
                Lifecycle.Event.ON_STOP -> foreground.value = false
                else -> Unit
            }
        }
        mapView.addOnDidFailLoadingMapListener(listener)
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.removeOnDidFailLoadingMapListener(listener)
        }
    }

    // A new foreground window is entitled to its own bounded recovery attempts.
    LaunchedEffect(foregroundEpoch.intValue, requestedStyleUri) {
        recoveryAttempts.intValue = 0
    }

    LaunchedEffect(
        mapView, requestedStyleUri, isActive, styleLoadAllowed, foreground.value,
        foregroundEpoch.intValue, failureEpoch.intValue, authRecoveryEpoch,
    ) {
        val uri = requestedStyleUri?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (!isActive || !styleLoadAllowed || !foreground.value) return@LaunchedEffect

        val urgent = failureEpoch.intValue > 0 ||
            authRecoveryEpoch > 0 || foregroundEpoch.intValue > 1
        delay(if (urgent) REACTIVE_STYLE_RECOVERY_DELAY_MS else INITIAL_STYLE_RECOVERY_DELAY_MS)

        while (recoveryAttempts.intValue < MAX_STYLE_RECOVERY_ATTEMPTS) {
            if (!foreground.value || !latestIsActive.value ||
                !latestStyleAllowed.value || latestRequestedUri.value != uri
            ) break
            val map = awaitRecoveryMap(mapView) ?: break
            val nativeUri = runCatching { map.style?.uri }.getOrNull()
            val needsRecovery = shouldRecoverMapStyle(
                mapIsActive = latestIsActive.value,
                styleLoadAllowed = latestStyleAllowed.value,
                requestedStyleUri = uri,
                loadedStyleUri = latestLoadedUri.value,
                nativeStyleUri = nativeUri,
                styleMetadataReady = latestMetadataReady.value,
            )
            val authJustRecovered = authRecoveryEpoch > lastHandledAuthRecovery.intValue
            val newFailure = failureEpoch.intValue > lastHandledFailure.intValue
            if (!needsRecovery && !authJustRecovered && !newFailure) {
                recoveryAttempts.intValue = 0
                break
            }

            if (recoveryAttempts.intValue > 0) {
                delay(if (recoveryAttempts.intValue == 1) 1_500L else 4_000L)
                if (!foreground.value || !latestIsActive.value ||
                    !latestStyleAllowed.value || latestRequestedUri.value != uri
                ) break
                // It may have recovered while we were backing off.
                if (!authJustRecovered && !newFailure &&
                    !shouldRecoverMapStyle(
                        mapIsActive = true,
                        styleLoadAllowed = true,
                        requestedStyleUri = uri,
                        loadedStyleUri = latestLoadedUri.value,
                        nativeStyleUri = runCatching { map.style?.uri }.getOrNull(),
                        styleMetadataReady = latestMetadataReady.value,
                    )
                ) {
                    recoveryAttempts.intValue = 0
                    break
                }
            }

            recoveryAttempts.intValue += 1
            lastHandledAuthRecovery.intValue = authRecoveryEpoch
            lastHandledFailure.intValue = failureEpoch.intValue
            Log.w(
                MAP_SCREEN_TAG,
                "Recovering map style (attempt ${recoveryAttempts.intValue}/$MAX_STYLE_RECOVERY_ATTEMPTS): $uri"
            )
            map.setStyle(Style.Builder().fromUri(uri)) { style ->
                if (latestIsActive.value && latestStyleAllowed.value &&
                    latestRequestedUri.value == uri
                ) {
                    latestStyleCallback.value(style)
                }
            }
            delay(STYLE_RECOVERY_LOAD_TIMEOUT_MS)
        }
        if (recoveryAttempts.intValue >= MAX_STYLE_RECOVERY_ATTEMPTS) {
            Log.w(MAP_SCREEN_TAG, "Map style recovery retries exhausted for $uri")
        }
    }
}

@Composable
internal fun MapScreenRecordingDemElevationProviderEffect(
    mapLibreMap: MapLibreMap?,
    rasterDemSourceId: String?,
) {
    DisposableEffect(mapLibreMap, rasterDemSourceId) {
        val provider = mapLibreMap?.let { map ->
            rasterDemSourceId?.let { sourceId ->
                RecordingDemElevationProvider { latitude, longitude ->
                    runCatching {
                        map.queryRasterDEMElevation(sourceId, LatLng(latitude, longitude))
                    }.getOrNull()?.takeIf(Double::isFinite)
                }
            }
        }
        RouteRecordingRuntime.setDemElevationProvider(provider)
        onDispose {
            if (RouteRecordingRuntime.demElevationProvider() === provider) {
                RouteRecordingRuntime.setDemElevationProvider(null)
            }
        }
    }
}

@Composable
internal fun MapScreenCameraListenersEffect(
    mapView: MapView,
    currentMapOpenKey: String?,
    mapViewModel: MapViewModel,
    mapLibreMap: MutableState<MapLibreMap?>,
    drawingHandleViewportVersion: MutableIntState,
    observedCameraPosition: MutableState<CameraPosition>,
    bearingBoxCameraPosition: MutableState<CameraPosition>,
    isBearingBoxExpanded: MutableState<Boolean>,
    rasterDemSourceId: MutableState<String?>,
    rasterDemElevationMeters: MutableState<Double?>,
    cameraModeCustom: MutableState<CameraModeCustom>,
    onTrackingReset: () -> Unit,
) {
    DisposableEffect(mapView, currentMapOpenKey) {
        var attachedMap: MapLibreMap? = null
        val cameraIdleListener = object : MapLibreMap.OnCameraIdleListener {
            override fun onCameraIdle() {
                val map = attachedMap ?: return
                drawingHandleViewportVersion.intValue += 1
                val target = map.cameraPosition.target ?: return
                val syncedCamera = SavedMapCamera(
                    latitude = target.latitude,
                    longitude = target.longitude,
                    zoom = map.cameraPosition.zoom,
                    bearing = map.cameraPosition.bearing,
                    tilt = map.cameraPosition.tilt,
                )
                val nativeCameraPosition = syncedCamera.toRamaniCameraPosition()
                observedCameraPosition.value = nativeCameraPosition
                bearingBoxCameraPosition.value = nativeCameraPosition
                currentMapOpenKey?.let { mapOpenKey ->
                    mapViewModel.updateCameraForMap(mapOpenKey, syncedCamera)
                }
                if (isBearingBoxExpanded.value) {
                    val elevation = rasterDemSourceId.value?.let { sourceId ->
                        runCatching { map.queryRasterDEMElevation(sourceId, target) }
                            .onFailure { exception ->
                                Log.w(
                                    MAP_SCREEN_TAG,
                                    "DEM elevation query failed for $sourceId at $target",
                                    exception,
                                )
                            }
                            .getOrNull()
                    }
                    rasterDemElevationMeters.value = elevation
                    Log.d(
                        MAP_SCREEN_TAG,
                        if (rasterDemSourceId.value == null) {
                            "DEM elevation skipped; no raster-dem source cached"
                        } else {
                            "DEM elevation source=${rasterDemSourceId.value} target=$target elevation=$elevation"
                        }
                    )
                }
            }
        }
        val cameraMoveListener = object : MapLibreMap.OnCameraMoveListener {
            override fun onCameraMove() {
                val map = attachedMap ?: return
                val nativeCameraPosition = CameraPosition(
                    map.cameraPosition.target,
                    map.cameraPosition.zoom,
                    map.cameraPosition.tilt,
                    map.cameraPosition.bearing,
                )
                observedCameraPosition.value = nativeCameraPosition
                bearingBoxCameraPosition.value = nativeCameraPosition
            }
        }
        val moveListener = object : MapLibreMap.OnMoveListener {
            override fun onMoveBegin(detector: MoveGestureDetector) {
                if (cameraModeCustom.value != CameraModeCustom.NONE) {
                    onTrackingReset()
                }
            }

            override fun onMove(detector: MoveGestureDetector) = Unit

            override fun onMoveEnd(detector: MoveGestureDetector) = Unit
        }
        mapView.getMapAsync { map ->
            attachedMap = map
            mapLibreMap.value = map
            map.addOnCameraIdleListener(cameraIdleListener)
            map.addOnCameraMoveListener(cameraMoveListener)
            map.addOnMoveListener(moveListener)
        }
        onDispose {
            attachedMap?.removeOnCameraIdleListener(cameraIdleListener)
            attachedMap?.removeOnCameraMoveListener(cameraMoveListener)
            attachedMap?.removeOnMoveListener(moveListener)
            if (mapLibreMap.value === attachedMap) {
                mapLibreMap.value = null
            }
        }
    }
}

@Composable
internal fun MapScreenBrowseDrawingSelectionEffect(
    mapLibreMap: MapLibreMap?,
    activityState: MapActivityState,
    isDrawingCanvasVisible: Boolean,
    drawingCanvasState: DrawingCanvasState,
) {
    DisposableEffect(
        mapLibreMap,
        activityState,
        isDrawingCanvasVisible,
        drawingCanvasState,
    ) {
        val map = mapLibreMap
        if (
            map == null ||
            activityState != MapActivityState.DEFAULT ||
            !isDrawingCanvasVisible
        ) {
            return@DisposableEffect onDispose { }
        }

        val listener = MapLibreMap.OnMapClickListener { latLng ->
            val tap = map.projection.toScreenLocation(latLng)
            handleBrowseDrawingTap(
                canvasState = drawingCanvasState,
                map = map,
                tap = ScreenPoint(tap.x, tap.y),
            )
            true
        }
        map.addOnMapClickListener(listener)
        onDispose {
            map.removeOnMapClickListener(listener)
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
internal fun MapScreenPassiveLocationEffect(
    hasLocationPermission: Boolean,
    locationClient: AppLocationClient,
    userLocation: MutableState<Location>,
    cameraModeCustom: MutableState<CameraModeCustom>,
    isUserLocationInsideActiveRegion: (Location) -> Boolean,
    restartToken: Int,
    onPassiveLocationStarted: () -> Unit,
    onPassiveLocationUpdated: () -> Unit,
    onPassiveLocationFailure: () -> Unit,
    onTrackingResetOutsideRegion: () -> Unit,
) {
    DisposableEffect(hasLocationPermission, locationClient, restartToken) {
        if (!hasLocationPermission) {
            return@DisposableEffect onDispose { }
        }

        var hasShownOutsideRegionNotice = false
        locationClient.getLastKnownLocation(
            onSuccess = { location ->
                location?.let { userLocation.value = it }
            },
            onFailure = { exception ->
                Log.d(MAP_SCREEN_TAG, "Passive last location error: ${exception.message}")
            },
        )
        val subscription = try {
            val activeSubscription = locationClient.requestLocationUpdates(
                request = buildSharedHighAccuracyLocationRequest(),
                looper = android.os.Looper.getMainLooper(),
                onLocationResult = onLocationResult@{ locationResult ->
                    val location = locationResult.lastLocation ?: return@onLocationResult
                    onPassiveLocationUpdated()
                    userLocation.value = location
                    val decision = resolvePassiveTrackingUpdateDecision(
                        isTrackingActive = isTrackingActive(cameraModeCustom.value),
                        isUserInsideActiveRegion = isUserLocationInsideActiveRegion(location),
                        hasShownOutsideRegionNotice = hasShownOutsideRegionNotice,
                    )
                    if (!isTrackingActive(cameraModeCustom.value) ||
                        isUserLocationInsideActiveRegion(location)
                    ) {
                        hasShownOutsideRegionNotice = false
                    }
                    if (decision.shouldResetTracking) {
                        onTrackingResetOutsideRegion()
                        hasShownOutsideRegionNotice = decision.shouldNotifyOutsideRegion
                    }
                },
                onFailure = { exception ->
                    Log.d(MAP_SCREEN_TAG, "Passive location update error: ${exception.message}")
                    onPassiveLocationFailure()
                },
            )
            onPassiveLocationStarted()
            activeSubscription
        } catch (_: SecurityException) {
            onPassiveLocationFailure()
            null
        } catch (_: RuntimeException) {
            onPassiveLocationFailure()
            null
        }
        onDispose {
            subscription?.stop()
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
internal fun MapScreenLocationComponentEffect(
    context: Context,
    hasLocationPermission: Boolean,
    mapLibreMap: MapLibreMap?,
    loadedStyleUri: String?,
    styleGeneration: Int,
    cameraMode: Int,
    renderMode: Int,
    onReadyChange: (Boolean) -> Unit,
) {
    LaunchedEffect(
        hasLocationPermission,
        mapLibreMap,
        loadedStyleUri,
        styleGeneration,
        cameraMode,
        renderMode,
    ) {
        val map = mapLibreMap
        if (!hasLocationPermission || !checkLocationPermissions(context) || map == null || loadedStyleUri == null) {
            onReadyChange(false)
            return@LaunchedEffect
        }
        runCatching {
            map.getStyle { style ->
                runCatching {
                    // Ignore callback from replaced style.
                    if (map.style !== style) return@getStyle
                    val component = map.locationComponent
                    if (!component.isLocationComponentActivated) {
                        component.activateLocationComponent(
                            LocationComponentActivationOptions.builder(context, style).build()
                        )
                    }
                    component.isLocationComponentEnabled = true
                    component.cameraMode = cameraMode
                    component.renderMode = renderMode
                    onReadyChange(true)
                }.onFailure {
                    onReadyChange(false)
                }
            }
        }.onFailure {
            onReadyChange(false)
        }
    }
}

@Composable
internal fun MapScreenPendingLocationTrackingEffect(
    pendingAction: com.dmcdev.yama.map.location.PendingLocationAction?,
    requestId: Int,
    userLocation: Location,
    onTryComplete: () -> Unit,
    onTimeout: (Int) -> Unit,
) {
    LaunchedEffect(pendingAction, userLocation) {
        if (pendingAction == null) return@LaunchedEffect
        onTryComplete()
    }
    LaunchedEffect(pendingAction, requestId) {
        if (pendingAction == null) return@LaunchedEffect
        delay(INITIAL_LOCATION_FIX_TIMEOUT_MILLIS.milliseconds)
        onTimeout(requestId)
    }
}

@Composable
internal fun MapScreenLocationPermissionSyncEffect(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    context: Context,
    isPassiveLocationHealthy: Boolean,
    onPermissionStateResolved: (Boolean) -> Unit,
    onPermissionLost: () -> Unit,
    onPassiveLocationRetryRequested: () -> Unit,
) {
    DisposableEffect(lifecycleOwner, context, isPassiveLocationHealthy) {
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver

            val hasLocationPermission = checkLocationPermissions(context)
            onPermissionStateResolved(hasLocationPermission)
            if (!hasLocationPermission) {
                onPermissionLost()
                return@LifecycleEventObserver
            }
            if (!isPassiveLocationHealthy) {
                onPassiveLocationRetryRequested()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

@Composable
internal fun MapScreenPersistUiStateEffect(
    activityState: MapActivityState,
    isDrawingCanvasVisible: Boolean,
    mapViewModel: MapViewModel,
) {
    LaunchedEffect(activityState, isDrawingCanvasVisible) {
        mapViewModel.updateMapSession { session ->
            session.copy(
                activityState = persistedMapActivityState(activityState),
                isDrawingCanvasVisible = isDrawingCanvasVisible,
            )
        }
    }
}

@Composable
internal fun MapScreenRecordingClockEffect(
    recordingStatus: RouteRecordingStatus,
    routeRecordingSession: com.dmcdev.yama.record.RouteRecordingSessionState,
    onTick: (Long) -> Unit,
) {
    LaunchedEffect(recordingStatus) {
        if (recordingStatus != RouteRecordingStatus.RECORDING) return@LaunchedEffect

        while (routeRecordingSession.currentState().status == RouteRecordingStatus.RECORDING) {
            delay(1.seconds)
            onTick(SystemClock.elapsedRealtime())
        }
    }
}

@Composable
internal fun MapScreenRecordingLifecyclePauseEffect(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    currentRecordingStatus: RouteRecordingStatus,
    context: Context,
    routeRecordingSession: com.dmcdev.yama.record.RouteRecordingSessionState,
) {
    DisposableEffect(lifecycleOwner, currentRecordingStatus) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                currentRecordingStatus != RouteRecordingStatus.IDLE &&
                !checkLocationPermissions(context)
            ) {
                routeRecordingSession.pause(
                    nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                    interruptionReason = RouteRecordingInterruptionReason.PERMISSION_LOST,
                    interruptionMessageRes = R.string.route_recording_interruption_location_permission_required_to_record,
                )
                RouteRecordingServiceController.stop(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

@Composable
internal fun MapScreenDrawingHandleSnapshotEffect(
    mapLibreMap: MapLibreMap?,
    mapView: MapView,
    drawingHandleSnapshotRebuildRequest: DrawingVisibleHandleSnapshotRebuildRequest,
    onSnapshotBuilt: (DrawingVisibleHandleSnapshot) -> Unit,
) {
    LaunchedEffect(mapLibreMap, drawingHandleSnapshotRebuildRequest) {
        withFrameNanos { }
        awaitPostedMapViewTask(mapView)
        onSnapshotBuilt(
            buildDrawingVisibleHandleSnapshot(
                inputs = drawingHandleSnapshotRebuildRequest.inputs,
                map = mapLibreMap,
            )
        )
    }
}

@Composable
internal fun MapScreenRecordingRegionMetadataEffect(
    activeRegionId: String?,
    activeRegionName: String?,
    currentMapOpenKey: String?,
    onlineRegionId: String?,
    offlineRegionId: Long?,
    resolveCurrentRecordingRegionMetadata: () -> RecordingRegionMetadata?,
    routeRecordingSession: com.dmcdev.yama.record.RouteRecordingSessionState,
) {
    LaunchedEffect(
        activeRegionId,
        activeRegionName,
        currentMapOpenKey,
        onlineRegionId,
        offlineRegionId,
    ) {
        routeRecordingSession.updateRegionMetadata(resolveCurrentRecordingRegionMetadata())
    }
}

@Composable
internal fun MapScreenOnlineStyleSyncEffect(
    baseMapStyles: List<MapStyle>?,
    preferredOnlineStyleId: String?,
    onlineRegion: NavRegion?,
    onlineRegionId: String?,
    onlineStyleState: StyleStateBucket,
    onStyleStateChange: (StyleStateBucket) -> Unit,
) {
    LaunchedEffect(baseMapStyles, preferredOnlineStyleId, onlineRegion, onlineRegionId) {
        if (onlineRegionId == null) {
            onStyleStateChange(onlineStyleState.clearRequestedStyle())
            return@LaunchedEffect
        }

        val resolvedOnlineSelection = resolveOnlineStyleSelection(
            baseMapStyles = baseMapStyles.orEmpty(),
            onlineRegion = onlineRegion,
            preferredStyleId = preferredOnlineStyleId,
        )
        onStyleStateChange(
            resolvedOnlineSelection?.let(onlineStyleState::withRequestedStyle)
                ?: onlineStyleState.clearRequestedStyle()
        )
    }
}

private const val INITIAL_LOCATION_FIX_TIMEOUT_MILLIS = 15_000L

@Composable
internal fun MapScreenCanvasDraftCacheDisposeEffect(
    activeCanvasRegionId: String?,
    cacheCurrentDraft: (String?) -> Unit,
) {
    DisposableEffect(activeCanvasRegionId) {
        onDispose {
            cacheCurrentDraft(activeCanvasRegionId)
        }
    }
}

@Composable
internal fun MapScreenOnlineRegionOpenEffect(
    onlineRegion: NavRegion?,
    regionNavigationNonce: Int,
    mapViewModel: MapViewModel,
    drawingCanvasSession: com.dmcdev.yama.draw.DrawingCanvasSessionState,
    mapView: MapView,
    cameraPosition: CameraPositionState,
    onResetDrawingSessionForRegionOpen: () -> Unit,
    onActiveRegionResolved: (regionId: String, canvasRegionId: String?, regionName: String?) -> Unit,
) {
    LaunchedEffect(onlineRegion?.id, regionNavigationNonce) {
        onlineRegion?.let { region ->
            val nextMapOpenKey = resolveOnlineMapOpenKey(region)
            val savedCamera = mapViewModel.getSavedCameraForMap(nextMapOpenKey)
            if (shouldDiscardWipForRegionOpen(
                    previousMapOpenKey = drawingCanvasSession.lastOpenedMapRegionKey,
                    nextMapOpenKey = nextMapOpenKey,
                )
            ) {
                onResetDrawingSessionForRegionOpen()
            }
            drawingCanvasSession.lastOpenedMapRegionKey = nextMapOpenKey
            MapLibre.setConnected(true)
            onActiveRegionResolved(
                region.id,
                resolveCanvasRegionId(
                    onlineRegion = region,
                    offlineMetadata = null,
                ),
                region.name,
            )
            if (region.bounds != null) {
                setMapToRegion(
                    mapView = mapView,
                    bounds = region.bounds,
                    cameraPosition = cameraPosition,
                    savedCamera = savedCamera,
                )
            } else {
                Log.w(
                    MAP_SCREEN_TAG,
                    "Online region missing bounds: id=${region.id} name=${region.name}"
                )
            }
            mapViewModel.setLastMapOpenKey(nextMapOpenKey)
        }
    }
}

@Composable
internal fun MapScreenOfflineRegionOpenEffect(
    offlineRegion: org.maplibre.android.offline.OfflineRegion?,
    offlineMetadataJson: String?,
    offlineMetadata: OfflineRegionMetadata?,
    regionNavigationNonce: Int,
    mapViewModel: MapViewModel,
    drawingCanvasSession: com.dmcdev.yama.draw.DrawingCanvasSessionState,
    mapView: MapView,
    cameraPosition: CameraPositionState,
    onResetDrawingSessionForRegionOpen: () -> Unit,
    onActiveRegionResolved: (regionId: String, canvasRegionId: String?, regionName: String?) -> Unit,
    onOfflineStyleStateChange: (StyleStateBucket) -> Unit,
) {
    LaunchedEffect(offlineRegion?.id, regionNavigationNonce) {
        offlineRegion?.let { region ->
            val metadataJson = offlineMetadataJson
            val metadata = offlineMetadata ?: OfflineRegionMetadata()
            val nextMapOpenKey = resolveOfflineMapOpenKey(
                offlineRegion = region,
                offlineMetadata = metadata,
            )
            val savedCamera = mapViewModel.getSavedCameraForMap(nextMapOpenKey)
            if (shouldDiscardWipForRegionOpen(
                    previousMapOpenKey = drawingCanvasSession.lastOpenedMapRegionKey,
                    nextMapOpenKey = nextMapOpenKey,
                )
            ) {
                onResetDrawingSessionForRegionOpen()
            }
            drawingCanvasSession.lastOpenedMapRegionKey = nextMapOpenKey
            MapLibre.setConnected(false)
            onActiveRegionResolved(
                metadata.regionId ?: region.id.toString(),
                resolveCanvasRegionId(
                    onlineRegion = null,
                    offlineMetadata = metadata,
                ),
                resolveOfflineRegionDisplayLabel(
                    offlineMetadata = metadata,
                    activeRegionId = metadata.regionId ?: region.id.toString(),
                    offlineRegion = region,
                ) ?: "Offline region",
            )
            onOfflineStyleStateChange(
                StyleStateBucket().withRequestedStyle(
                    resolveOfflineStyleSelection(
                        styleUri = region.definition.styleURL,
                        metadataJson = metadataJson,
                    )
                )
            )
            mapView.getMapAsync { map ->
                map.setOfflineRegionDefinition(region.definition)
                map.setMaxZoomPreference(25.5)
                region.definition.bounds?.let { bounds ->
                    configureRegionCamera(
                        map = map,
                        bounds = bounds,
                        cameraPosition = cameraPosition,
                        savedCamera = savedCamera,
                    )
                }
            }
            mapViewModel.setLastMapOpenKey(nextMapOpenKey)
        }
    }
}

@Composable
internal fun MapScreenCanvasRegionEffect(
    activeCanvasRegionId: String?,
    regionNavigationNonce: Int,
    pendingDiscardedCanvasRegionId: String?,
    skipDraftRestoreForNextRegionLoad: Boolean,
    drawingCanvasSession: com.dmcdev.yama.draw.DrawingCanvasSessionState,
    drawingCanvasState: DrawingCanvasState,
    cacheCurrentDraft: (String?) -> Unit,
    refreshSavedCanvases: suspend (String?) -> Unit,
    loadDraftForRegion: (String) -> Unit,
    clearPendingDiscardedCanvasRegionId: () -> Unit,
    clearSkipDraftRestoreForNextRegionLoad: () -> Unit,
) {
    LaunchedEffect(activeCanvasRegionId, regionNavigationNonce) {
        val regionId = activeCanvasRegionId
        if (regionId != null && pendingDiscardedCanvasRegionId == regionId) {
            drawingCanvasSession.wipCanvasesByRegion.remove(regionId)
        }
        val didRegionChange = drawingCanvasSession.loadedCanvasRegionId != activeCanvasRegionId
        val shouldSkipDraftRestore = skipDraftRestoreForNextRegionLoad
        if (didRegionChange) {
            cacheCurrentDraft(drawingCanvasSession.loadedCanvasRegionId)
            drawingCanvasState.cancelActiveStroke()
        }
        refreshSavedCanvases(regionId)
        if (regionId == null) {
            drawingCanvasSession.clearActiveCanvas(resetHistory = true)
        } else if (didRegionChange && !shouldSkipDraftRestore) {
            loadDraftForRegion(regionId)
        }
        drawingCanvasSession.loadedCanvasRegionId = regionId
        if (shouldSkipDraftRestore) {
            clearSkipDraftRestoreForNextRegionLoad()
        }
        if (pendingDiscardedCanvasRegionId == regionId) {
            clearPendingDiscardedCanvasRegionId()
        }
    }
}

@Composable
internal fun MapScreenRecordingRegionRefreshEffect(
    recordingRegionId: String?,
    regionNavigationNonce: Int,
    displayedSavedRoute: DisplayedSavedRoute?,
    onInvalidateSelectionRequest: () -> Unit,
    clearDisplayedSavedRoute: () -> Unit,
    refreshSavedRecordings: suspend (String?) -> Unit,
) {
    LaunchedEffect(recordingRegionId, regionNavigationNonce) {
        onInvalidateSelectionRequest()
        if (displayedSavedRoute?.regionId != recordingRegionId) {
            clearDisplayedSavedRoute()
        }
        refreshSavedRecordings(recordingRegionId)
    }
}

@Composable
internal fun MapScreenActivityCleanupEffect(
    activityState: MapActivityState,
    downloadRegionSelection: MutableState<RememberRegionSelection>,
    cacheCurrentDraft: () -> Unit,
    drawingCanvasState: DrawingCanvasState,
    closeLayersSheet: () -> Unit,
) {
    LaunchedEffect(activityState) {
        if (activityState == MapActivityState.DRAW || activityState == MapActivityState.RECORD) {
            closeLayersSheet()
            downloadRegionSelection.value.clear()
        }
        if (activityState != MapActivityState.DRAW) {
            cacheCurrentDraft()
            drawingCanvasState.cancelActiveStroke()
            drawingCanvasState.clearSelectionState()
        }
    }
}
