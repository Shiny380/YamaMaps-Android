package com.dmcdev.yama.map.screen

import android.content.Context
import android.location.Location
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.MapStyle
import com.dmcdev.yama.MapViewModel
import com.dmcdev.yama.OfflineRegionMetadata
import com.dmcdev.yama.R
import com.dmcdev.yama.StyleStateBucket
import com.dmcdev.yama.auth.UserManager
import com.dmcdev.yama.clearRequestedStyle
import com.dmcdev.yama.draw.DrawingVisibleHandleSnapshot
import com.dmcdev.yama.draw.DrawingVisibleHandleSnapshotRebuildRequest
import com.dmcdev.yama.draw.LineTrackingResult
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.buildDrawingVisibleHandleSnapshot
import com.dmcdev.yama.draw.calculateLineTrackingResult
import com.dmcdev.yama.map.location.awaitPostedMapViewTask
import com.dmcdev.yama.map.location.centerMapOnRecordedRoute
import com.dmcdev.yama.map.location.isTrackingActive
import com.dmcdev.yama.map.location.resolvePassiveTrackingUpdateDecision
import com.dmcdev.yama.map.location.restoreSavedCamera
import com.dmcdev.yama.map.location.setMapToRegion
import com.dmcdev.yama.map.location.toRamaniCameraPosition
import com.dmcdev.yama.map.model.CameraModeCustom
import com.dmcdev.yama.map.model.MapActivityState
import com.dmcdev.yama.map.model.SavedMapCamera
import com.dmcdev.yama.map.model.shouldRestoreSavedCamera
import com.dmcdev.yama.map.policy.persistedMapActivityState
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.RememberRegionSelection
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.RouteRecordingInterruptionReason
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
import kotlinx.coroutines.flow.collectLatest
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.gestures.MoveGestureDetector
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.ramani.compose.CameraPosition

@Composable
internal fun MapScreenUnauthorizedEffect(onSignOut: () -> Unit) {
    DisposableEffect(onSignOut) {
        UserManager.addUnauthorizedListener(onSignOut)
        onDispose {
            UserManager.removeUnauthorizedListener(onSignOut)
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
    cameraPosition: MutableState<CameraPosition>,
    bearingBoxCameraPosition: MutableState<CameraPosition>,
    cameraModeCustom: MutableState<CameraModeCustom>,
    userLocation: MutableState<Location>,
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
                cameraPosition.value = syncedCamera.toRamaniCameraPosition()
                bearingBoxCameraPosition.value = cameraPosition.value
                currentMapOpenKey?.let { mapOpenKey ->
                    mapViewModel.updateCameraForMap(mapOpenKey, syncedCamera)
                }
                if (cameraModeCustom.value == CameraModeCustom.TRACKING &&
                    !isCameraTargetFollowingUserLocation(target, userLocation.value)
                ) {
                    onTrackingReset()
                }
            }
        }
        val cameraMoveListener = object : MapLibreMap.OnCameraMoveListener {
            override fun onCameraMove() {
                val map = attachedMap ?: return
                bearingBoxCameraPosition.value = CameraPosition(
                    map.cameraPosition.target,
                    map.cameraPosition.zoom,
                    map.cameraPosition.tilt,
                    map.cameraPosition.bearing,
                )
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
        if (recordingStatus == RouteRecordingStatus.RECORDING) {
            while (routeRecordingSession.currentState().status == RouteRecordingStatus.RECORDING) {
                onTick(SystemClock.elapsedRealtime())
                delay(1_000L)
            }
        } else {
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
                    interruptionMessageRes = R.string.route_recording_interruption_location_permission_revoked,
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
    onlineRegionId: String?,
    onlineStyleState: StyleStateBucket,
    onStyleStateChange: (StyleStateBucket) -> Unit,
) {
    LaunchedEffect(baseMapStyles, preferredOnlineStyleId, onlineRegionId) {
        if (onlineRegionId == null) {
            onStyleStateChange(onlineStyleState.clearRequestedStyle())
            return@LaunchedEffect
        }

        val resolvedOnlineSelection = resolveOnlineStyleSelection(
            baseMapStyles = baseMapStyles.orEmpty(),
            preferredStyleId = preferredOnlineStyleId,
        )
        onStyleStateChange(
            resolvedOnlineSelection?.let(onlineStyleState::withRequestedStyle)
                ?: onlineStyleState.clearRequestedStyle()
        )
    }
}

private data class LineTrackingSnapshot(
    val trackedLineDrawingId: Long?,
    val trackedLineDrawing: MapDrawing?,
    val userLocation: Location,
)

@Composable
internal fun MapScreenLineTrackingEffect(
    trackedLineDrawingId: MutableState<Long?>,
    trackedLineDistances: MutableState<LineTrackingResult?>,
    resolveTrackedLineDrawing: () -> MapDrawing?,
    userLocation: MutableState<Location>,
    clearTrackedLine: () -> Unit,
) {
    LaunchedEffect(
        trackedLineDrawingId,
        trackedLineDistances,
        resolveTrackedLineDrawing,
        userLocation
    ) {
        snapshotFlow {
            LineTrackingSnapshot(
                trackedLineDrawingId = trackedLineDrawingId.value,
                trackedLineDrawing = resolveTrackedLineDrawing(),
                userLocation = userLocation.value,
            )
        }.collectLatest { snapshot ->
            when (
                val update = resolveLineTrackingEffectUpdate(
                    trackedLineDrawingId = snapshot.trackedLineDrawingId,
                    trackedLineDrawing = snapshot.trackedLineDrawing,
                    hasUserLocationFix = snapshot.userLocation.provider != null,
                )
            ) {
                LineTrackingEffectUpdate.ClearTracking -> clearTrackedLine()
                LineTrackingEffectUpdate.ClearDistances -> trackedLineDistances.value = null
                LineTrackingEffectUpdate.Recalculate -> {
                    trackedLineDistances.value = calculateLineTrackingResult(
                        drawing = snapshot.trackedLineDrawing ?: return@collectLatest,
                        location = snapshot.userLocation,
                    )
                }
            }
        }
    }
}

private fun isCameraTargetFollowingUserLocation(
    target: LatLng,
    userLocation: Location,
): Boolean {
    val latitudeDelta = kotlin.math.abs(target.latitude - userLocation.latitude)
    val longitudeDelta = kotlin.math.abs(target.longitude - userLocation.longitude)
    return latitudeDelta < CAMERA_TRACKING_LOCATION_EPSILON &&
            longitudeDelta < CAMERA_TRACKING_LOCATION_EPSILON
}

private const val CAMERA_TRACKING_LOCATION_EPSILON = 0.000001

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
    uiLastMapOpenKey: String?,
    mapViewModel: MapViewModel,
    drawingCanvasSession: com.dmcdev.yama.draw.DrawingCanvasSessionState,
    mapView: MapView,
    cameraPosition: MutableState<CameraPosition>,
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
            if (shouldRestoreSavedCamera(
                    previousMapOpenKey = uiLastMapOpenKey,
                    nextMapOpenKey = nextMapOpenKey,
                    savedCamera = savedCamera,
                )
            ) {
                savedCamera?.let { resolvedSavedCamera ->
                    restoreSavedCamera(
                        mapView = mapView,
                        savedCamera = resolvedSavedCamera,
                        cameraPosition = cameraPosition,
                    )
                }
            } else {
                setMapToRegion(
                    mapView = mapView,
                    bounds = region.bounds,
                    cameraPosition = cameraPosition,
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
    uiLastMapOpenKey: String?,
    mapViewModel: MapViewModel,
    drawingCanvasSession: com.dmcdev.yama.draw.DrawingCanvasSessionState,
    mapView: MapView,
    cameraPosition: MutableState<CameraPosition>,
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
                    if (shouldRestoreSavedCamera(
                            previousMapOpenKey = uiLastMapOpenKey,
                            nextMapOpenKey = nextMapOpenKey,
                            savedCamera = savedCamera,
                        )
                    ) {
                        savedCamera?.let { resolvedSavedCamera ->
                            restoreSavedCamera(
                                mapView = mapView,
                                savedCamera = resolvedSavedCamera,
                                cameraPosition = cameraPosition,
                            )
                        }
                    } else {
                        setMapToRegion(
                            mapView = mapView,
                            bounds = bounds,
                            cameraPosition = cameraPosition,
                        )
                    }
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
    drawingCanvasState: com.dmcdev.yama.draw.DrawingCanvasState,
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
internal fun MapScreenPendingOfflineRouteOpenEffect(
    pendingOfflineRouteOpen: PendingOfflineRouteOpenRequest?,
    offlineRegion: org.maplibre.android.offline.OfflineRegion?,
    regionNavigationNonce: Int,
    mapView: MapView,
    cameraPosition: MutableState<CameraPosition>,
    setDisplayedSavedRoute: (DisplayedSavedRoute) -> Unit,
    setDisplayedSavedRouteVisible: (Boolean) -> Unit,
    clearPendingOfflineRouteOpen: () -> Unit,
) {
    LaunchedEffect(pendingOfflineRouteOpen, offlineRegion?.id, regionNavigationNonce) {
        val pending = pendingOfflineRouteOpen ?: return@LaunchedEffect
        val activeOfflineRegionId = offlineRegion?.id
        when {
            activeOfflineRegionId == pending.targetOfflineRegionId -> {
                setDisplayedSavedRoute(
                    DisplayedSavedRoute(
                        recordingId = pending.recordingId,
                        regionId = pending.routeRegionId,
                        name = pending.name,
                        recordedDurationMillis = pending.recordedDurationMillis,
                        stats = pending.stats,
                        points = pending.points,
                    ),
                )
                setDisplayedSavedRouteVisible(true)
                centerMapOnRecordedRoute(
                    mapView = mapView,
                    routePoints = pending.points,
                    cameraPosition = cameraPosition,
                )
                clearPendingOfflineRouteOpen()
            }

            activeOfflineRegionId == null ||
                    activeOfflineRegionId != pending.originOfflineRegionId -> {
                clearPendingOfflineRouteOpen()
            }
        }
    }
}

@Composable
internal fun MapScreenPendingImportedRouteDisplayEffect(
    pendingImportedRouteDisplay: PendingImportedRouteDisplayRequest?,
    activeRecordingRegionId: String?,
    showImportedRoute: (
        recordingId: String,
        regionId: String?,
        name: String,
        recordedDurationMillis: Long?,
        stats: RecordedRouteStats,
        points: List<RecordedTrackPoint>,
    ) -> Unit,
    clearPendingImportedRouteDisplay: () -> Unit,
) {
    LaunchedEffect(pendingImportedRouteDisplay, activeRecordingRegionId) {
        val pending = pendingImportedRouteDisplay ?: return@LaunchedEffect
        if (activeRecordingRegionId != pending.targetRegionId) {
            return@LaunchedEffect
        }
        showImportedRoute(
            pending.recordingId,
            pending.targetRegionId,
            pending.name,
            pending.recordedDurationMillis,
            pending.stats,
            pending.points,
        )
        clearPendingImportedRouteDisplay()
    }
}

@Composable
internal fun MapScreenActivityCleanupEffect(
    activityState: MapActivityState,
    downloadRegionSelection: MutableState<RememberRegionSelection>,
    cacheCurrentDraft: () -> Unit,
    drawingCanvasState: com.dmcdev.yama.draw.DrawingCanvasState,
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
