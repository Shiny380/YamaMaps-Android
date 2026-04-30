package com.example.mapapp

import android.annotation.SuppressLint
import android.location.Location
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.example.mapapp.auth.User
import com.example.mapapp.draw.CanvasDraft
import com.example.mapapp.draw.CanvasRepository
import com.example.mapapp.draw.DrawingExportFormat
import com.example.mapapp.draw.DrawingGpxExporter
import com.example.mapapp.draw.DrawingVisibleHandleSnapshot
import com.example.mapapp.draw.ExportScope
import com.example.mapapp.draw.ExportableCanvasMetadata
import com.example.mapapp.draw.ImportedCanvasPayload
import com.example.mapapp.draw.MapDrawing
import com.example.mapapp.draw.SavedCanvas
import com.example.mapapp.draw.buildDrawingExportFileName
import com.example.mapapp.draw.buildDrawingVisibleHandleSnapshotRebuildRequest
import com.example.mapapp.draw.canExportCommittedDrawings
import com.example.mapapp.draw.drawingSessionExportScopes
import com.example.mapapp.draw.resolveInitialExportScope
import com.example.mapapp.draw.stripDrawingExportFileExtension
import com.example.mapapp.record.RecordedTrackPoint
import com.example.mapapp.record.RecordingRegionMetadata
import com.example.mapapp.record.RouteGpxRepository
import com.example.mapapp.record.RouteRecordingExitTrigger
import com.example.mapapp.record.RouteRecordingInterruptionReason
import com.example.mapapp.record.RouteRecordingServiceController
import com.example.mapapp.record.SavedRouteRecording
import com.example.mapapp.record.formatRecordedDurationMillis
import com.example.mapapp.record.hasRouteRecordingNotificationPermission
import com.example.mapapp.record.requiresRouteRecordingNotificationPermission
import com.example.mapapp.record.resolveRouteRecordingExit
import com.example.mapapp.utils.PlayServicesAppLocationClient
import com.example.mapapp.utils.checkLocationPermissions
import com.example.mapapp.utils.getFilteredStyleURL
import com.example.mapapp.utils.getStyleIdFromURL
import com.example.mapapp.utils.getStyleURL
import com.example.mapapp.utils.locationPermissions
import com.example.mapapp.utils.rememberLocationPermissionLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.offline.OfflineRegion
import org.ramani.compose.CameraPosition
import org.ramani.compose.LocationPriority
import org.ramani.compose.LocationRequestProperties
import org.ramani.compose.LocationStyling
import org.ramani.compose.UiSettings
import org.ramani.compose.rememberMapViewWithLifecycle


internal data class PendingDrawingExportRequest(
    val drawings: List<MapDrawing>,
    val metadata: ExportableCanvasMetadata,
    val format: DrawingExportFormat,
    val scope: ExportScope,
    val selectedDrawingId: Long?,
    val fileName: String,
)

internal data class PendingRecordingExportRequest(
    val recording: SavedRouteRecording,
    val fileName: String,
)

internal data class DisplayedSavedRoute(
    val recordingId: String,
    val regionId: String?,
    val name: String,
    val recordedDurationMillis: Long?,
    val totalDistanceMeters: Double,
    val points: List<RecordedTrackPoint>,
)

internal data class PendingOfflineRouteOpenRequest(
    val recordingId: String,
    val routeRegionId: String?,
    val name: String,
    val recordedDurationMillis: Long?,
    val totalDistanceMeters: Double,
    val points: List<RecordedTrackPoint>,
    val originOfflineRegionId: Long?,
    val targetOfflineRegionId: Long,
)

internal data class ExportDialogContext(
    val drawings: List<MapDrawing>,
    val metadata: ExportableCanvasMetadata,
    val selectedDrawingId: Long?,
    val availableScopes: List<ExportScope>,
    val hasSelectedDrawing: Boolean,
    val selectedDrawingSupportsGpx: Boolean,
    val hasActiveStroke: Boolean,
)

internal fun buildGeoJsonImportToast(
    payload: ImportedCanvasPayload,
    activeRegionId: String,
): String {
    val importSummary = if (payload.regionId == activeRegionId) {
        "Imported ${payload.canvasName}."
    } else {
        "Imported ${payload.canvasName} into region ${payload.regionId}."
    }
    return if (payload.skippedFeatureCount > 0) {
        "$importSummary Skipped ${payload.skippedFeatureCount} feature${
            if (payload.skippedFeatureCount == 1) "" else "s"
        }."
    } else {
        importSummary
    }
}

internal fun Throwable.geoJsonImportMessage(): String = when (this) {
    is com.example.mapapp.draw.GeoJsonImportException -> message ?: "GeoJSON import failed."
    else -> "GeoJSON import failed."
}

internal fun buildGpxImportToast(
    result: com.example.mapapp.record.ImportedRouteSaveResult,
    activeRegionId: String?,
): String {
    val recording = result.recording
    val importSummary = if (recording.regionMetadata.regionId == activeRegionId) {
        "Imported ${recording.name}."
    } else {
        "Imported ${recording.name} into region ${recording.regionMetadata.regionId}."
    }
    return if (result.usedFallbackRegionMetadata) {
        "$importSummary Region inferred from available regions."
    } else {
        importSummary
    }
}

internal fun Throwable.gpxImportMessage(): String = when (this) {
    is com.example.mapapp.record.GpxImportException -> message ?: "GPX import failed."
    else -> "GPX import failed."
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("MissingPermission")
@Composable
fun MapScreen(
    mapViewModel: MapViewModel,
    onlineRegion: NavRegion?,
    offlineRegion: OfflineRegion?,
    baseMapStyles: List<MapStyle>?,
    hasServerConnectionIssue: Boolean,
    regionNavigationNonce: Int,
    user: User?,
    onSignOut: () -> Unit,
    onBackToMainMenu: () -> Unit,
    backNavigationEnabled: Boolean = true,
    mapUiPreferences: MapUiPreferences = MapUiPreferences(),
    modifier: Modifier = Modifier
) {
    val thisContext = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    MapScreenUnauthorizedEffect(onSignOut)

    val uiState by mapViewModel.uiState.collectAsState()
    val routeRecordingSession = mapViewModel.routeRecordingSession
    val recordingSnapshot by routeRecordingSession.state.collectAsState()
    val offlineMetadataJson = remember(offlineRegion?.id) {
        offlineRegion?.let { region ->
            runCatching { String(region.metadata) }.getOrNull()
        }
    }
    val offlineMetadata = offlineMetadataJson?.let(::parseOfflineRegionMetadata)

    var onlineStyleState by remember {
        mutableStateOf(
            if (onlineRegion != null) {
                resolveOnlineStyleSelection(
                    baseMapStyles = baseMapStyles.orEmpty(),
                    preferredStyleId = uiState.mapSessionState.onlineStyleId,
                )?.let { emptyOnlineStyleBucket().withRequestedStyle(it) }
                    ?: emptyOnlineStyleBucket()
            } else {
                StyleStateBucket()
            }
        )
    }
    var offlineStyleState by remember { mutableStateOf(StyleStateBucket()) }
    val activeMode = if (offlineRegion != null) MapMode.OFFLINE else MapMode.ONLINE
    val shouldShowConnectionBanner = hasServerConnectionIssue && onlineRegion != null
    val activeStyleState = when (activeMode) {
        MapMode.ONLINE -> onlineStyleState
        MapMode.OFFLINE -> offlineStyleState
    }
    val currentMapOpenKey = when (activeMode) {
        MapMode.ONLINE -> resolveOnlineMapOpenKey(onlineRegion)
        MapMode.OFFLINE -> resolveOfflineMapOpenKey(offlineRegion, offlineMetadata)
    }
    val currentStyleUri = activeStyleState.requestedStyleUri
    val activeLayerOverrideKey = resolveLayerOverrideKey(
        mapOpenKey = currentMapOpenKey,
        styleId = activeStyleState.selectedStyleId,
        styleUri = currentStyleUri,
    )
    val styleBuilder =
        remember(activeMode, currentStyleUri) {
            currentStyleUri?.let { Style.Builder().fromUri(it) }
        }
    val currentMapStyle = resolveBaseMapChoice(
        baseMapStyles = baseMapStyles.orEmpty(),
        styleId = activeStyleState.selectedStyleId,
    )
    val tileSettings = activeStyleState.tileSettings
    val layerGroups = activeStyleState.layerGroups
    val savedCameraForCurrentMap = mapViewModel.getSavedCameraForMap(currentMapOpenKey)

    val mapView: MapView = rememberMapViewWithLifecycle()
    val mapLibreMap = remember { mutableStateOf<MapLibreMap?>(null) }
    val drawingHandleViewportVersion = remember { mutableIntStateOf(0) }
    val dockOnLeft = mapUiPreferences.actionDockPosition == ActionDockPosition.BOTTOM_LEFT
    var isActionDockExpanded by rememberSaveable { mutableStateOf(false) }
    val userLocation = rememberSaveable { mutableStateOf(Location(null)) }
    val locationClient = remember { PlayServicesAppLocationClient(thisContext.applicationContext) }
    val locationRequestProperties = rememberSaveable {
        mutableStateOf(
            LocationRequestProperties(
                priority = LocationPriority.PRIORITY_HIGH_ACCURACY,
                interval = 750,
            )
        )
    }
    val locationStyling = LocationStyling(
        enablePulse = true,
        pulseColor = Color.Yellow.value.toInt(),
    )
    val compassBearing by rememberCompassBearing()

    var hasLocationPermission by rememberSaveable {
        mutableStateOf(checkLocationPermissions(thisContext))
    }
    var isPassiveLocationHealthy by rememberSaveable { mutableStateOf(hasLocationPermission) }
    var passiveLocationRestartToken by rememberSaveable { mutableIntStateOf(0) }
    var hasShownPassiveLocationUnavailableNotice by rememberSaveable { mutableStateOf(false) }
    var locationEnabled by rememberSaveable { mutableStateOf(false) }
    val defaultCameraPosition = savedCameraForCurrentMap?.toRamaniCameraPosition()
        ?: CameraPosition(
            target = LatLng(
                uiState.mapSessionState.cameraLat ?: -36.4560494,
                uiState.mapSessionState.cameraLng ?: 148.2636783
            ),
            zoom = uiState.mapSessionState.cameraZoom ?: 9.0,
            bearing = uiState.mapSessionState.cameraBearing ?: 0.0,
            tilt = uiState.mapSessionState.cameraTilt ?: 0.0,
        )
    val cameraPosition = rememberSaveable { mutableStateOf(defaultCameraPosition) }
    val bearingBoxCameraPosition = remember { mutableStateOf(cameraPosition.value) }
    var isBearingBoxExpanded by rememberSaveable { mutableStateOf(false) }
    val cameraModeCustom = rememberSaveable { mutableStateOf(CameraModeCustom.NONE) }
    val cameraMode = rememberSaveable { mutableIntStateOf(CameraMode.NONE) }
    val renderMode = rememberSaveable { mutableIntStateOf(RenderMode.COMPASS) }
    val activeRegionBounds = resolveActiveRegionBounds(
        onlineRegion = onlineRegion,
        offlineRegion = offlineRegion,
    )

    fun resetLocationTracking() {
        resetLocationTrackingState(
            cameraModeCustom = cameraModeCustom,
            cameraMode = cameraMode,
            onLocationEnabledChange = { locationEnabled = it },
        )
    }

    fun currentLocationIsFresh(location: Location): Boolean = hasFreshResolvedUserLocation(
        location = location,
        nowElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
    )

    fun syncLocationPermissionState(hasPermission: Boolean) {
        hasLocationPermission = hasPermission
        if (!hasPermission) {
            isPassiveLocationHealthy = false
        }
    }

    fun notifyLocationUnavailableOnce() {
        if (hasShownPassiveLocationUnavailableNotice) return
        notifyLocationUnavailable(thisContext)
        hasShownPassiveLocationUnavailableNotice = true
    }

    fun markPassiveLocationStarted() {
        isPassiveLocationHealthy = true
    }

    fun markPassiveLocationUpdated() {
        isPassiveLocationHealthy = true
        hasShownPassiveLocationUnavailableNotice = false
    }

    fun requestPassiveLocationRetry() {
        if (hasLocationPermission && !isPassiveLocationHealthy) {
            passiveLocationRestartToken += 1
        }
    }

    fun handlePassiveLocationFailure() {
        isPassiveLocationHealthy = false
        val decision = resolvePassiveLocationFailureDecision(
            isTrackingActive = isTrackingActive(cameraModeCustom.value),
            hasShownUnavailableNotice = hasShownPassiveLocationUnavailableNotice,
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

    MapScreenCameraListenersEffect(
        mapView = mapView,
        currentMapOpenKey = currentMapOpenKey,
        mapViewModel = mapViewModel,
        mapLibreMap = mapLibreMap,
        drawingHandleViewportVersion = drawingHandleViewportVersion,
        cameraPosition = cameraPosition,
        bearingBoxCameraPosition = bearingBoxCameraPosition,
        cameraModeCustom = cameraModeCustom,
        userLocation = userLocation,
        onTrackingReset = ::resetLocationTracking,
    )
    MapScreenPassiveLocationEffect(
        hasLocationPermission = hasLocationPermission,
        locationClient = locationClient,
        userLocation = userLocation,
        cameraModeCustom = cameraModeCustom,
        isUserLocationInsideActiveRegion = ::userInsideActiveRegion,
        restartToken = passiveLocationRestartToken,
        onPassiveLocationStarted = ::markPassiveLocationStarted,
        onPassiveLocationUpdated = ::markPassiveLocationUpdated,
        onPassiveLocationFailure = ::handlePassiveLocationFailure,
        onTrackingResetOutsideRegion = {
            notifyLocationOutsideRegion(thisContext)
            resetLocationTracking()
        },
    )
    MapScreenLocationPermissionSyncEffect(
        lifecycleOwner = lifecycleOwner,
        context = thisContext,
        isPassiveLocationHealthy = isPassiveLocationHealthy,
        onPermissionStateResolved = ::syncLocationPermissionState,
        onPermissionLost = ::resetLocationTracking,
        onPassiveLocationRetryRequested = ::requestPassiveLocationRetry,
    )

    val permissionLauncher = rememberLocationPermissionLauncher(onAccess = {
        hasLocationPermission = true
        resolveCurrentLocationForActiveRegion(
            locationClient = locationClient,
            userLocation = userLocation,
            isUserLocationInsideActiveRegion = ::userInsideActiveRegion,
            isResolvedLocationUsable = ::currentLocationIsFresh,
            onResolvedInsideRegion = {
                hasShownPassiveLocationUnavailableNotice = false
                handleLocationPermissionGranted(
                    context = thisContext,
                    mapView = mapView,
                    cameraModeCustom = cameraModeCustom,
                    cameraMode = cameraMode,
                    cameraPosition = cameraPosition,
                    userLocation = userLocation,
                    onLocationEnabledChange = { locationEnabled = it },
                )
            },
            onResolvedOutsideRegion = {
                hasShownPassiveLocationUnavailableNotice = false
                notifyLocationOutsideRegion(thisContext)
                resetLocationTracking()
            },
            onLocationUnavailable = {
                resetLocationTracking()
                notifyLocationUnavailableOnce()
            },
        )
        Log.i("MapScreen", "Location permission allowed")
    }, onFailed = {
        hasLocationPermission = false
        Log.w("MapScreen", "Location permission denied")
    })
    val downloadRegionSelection = remember { mutableStateOf(RememberRegionSelection()) }
    val canvasRepository = remember(thisContext) {
        CanvasRepository(thisContext.applicationContext)
    }
    val routeGpxRepository = remember(thisContext) {
        RouteGpxRepository(thisContext.applicationContext)
    }
    val coroutineScope = rememberCoroutineScope()
    val currentUserId = user?.id
    // Active line/eraser strokes can grow without bound, so keep them in the ViewModel rather than the Bundle.
    val drawingCanvasSession = mapViewModel.drawingCanvasSession
    val drawingCanvasState = drawingCanvasSession.canvasState
    val drawingHandleSnapshotRebuildRequest = remember(
        drawingHandleViewportVersion.intValue,
        drawingCanvasState.drawings,
        drawingCanvasState.selectedDrawingId,
        drawingCanvasState.selectedMode,
        drawingCanvasState.activeStroke,
    ) {
        buildDrawingVisibleHandleSnapshotRebuildRequest(
            canvasState = drawingCanvasState,
            viewportVersion = drawingHandleViewportVersion.intValue,
        )
    }
    // This snapshot is used by the canvas overlay for rendering visible edit handles.
    // Gesture hit-testing reprojects from the current camera at touch time instead.
    var drawingHandleSnapshot by remember { mutableStateOf(DrawingVisibleHandleSnapshot()) }
    val selectedDrawingForSheet = drawingCanvasState.selectedDrawingId?.let { selectedId ->
        drawingCanvasState.drawings.firstOrNull { it.id == selectedId }
    }
    var savedCanvases by remember { mutableStateOf<List<SavedCanvas>>(emptyList()) }
    var savedRecordings by remember { mutableStateOf<List<SavedRouteRecording>>(emptyList()) }
    var activeRegionId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeCanvasRegionId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeRegionName by rememberSaveable { mutableStateOf<String?>(null) }
    var showCanvasPicker by rememberSaveable { mutableStateOf(false) }
    var showRecordingPicker by rememberSaveable { mutableStateOf(false) }
    var showSaveCanvasDialog by rememberSaveable { mutableStateOf(false) }
    var saveCanvasName by rememberSaveable { mutableStateOf("") }
    var pendingCanvasRename by remember { mutableStateOf<SavedCanvas?>(null) }
    var renameCanvasName by rememberSaveable { mutableStateOf("") }
    var exportFormat by rememberSaveable { mutableStateOf(DrawingExportFormat.GeoJson) }
    var exportScope by rememberSaveable { mutableStateOf(ExportScope.EntireCanvas) }
    var exportFileName by rememberSaveable { mutableStateOf("") }
    var pendingDiscardedCanvasRegionId by rememberSaveable { mutableStateOf<String?>(null) }
    var skipDraftRestoreForNextRegionLoad by rememberSaveable { mutableStateOf(false) }
    var exportDialogContext by remember { mutableStateOf<ExportDialogContext?>(null) }
    var pendingExportRequest by remember { mutableStateOf<PendingDrawingExportRequest?>(null) }
    var pendingRecordingExportRequest by remember {
        mutableStateOf<PendingRecordingExportRequest?>(null)
    }
    var showSaveRouteDialog by rememberSaveable { mutableStateOf(false) }
    var routeFileName by rememberSaveable { mutableStateOf("") }
    var pendingRecordingRename by remember { mutableStateOf<SavedRouteRecording?>(null) }
    var renameRouteFileName by rememberSaveable { mutableStateOf("") }
    var showRecordingCancelDialog by rememberSaveable { mutableStateOf(false) }
    var pendingRouteRecordingPrimaryAction by rememberSaveable { mutableStateOf<String?>(null) }
    var recordingClockElapsedRealtime by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    val activityState = rememberSaveable {
        mutableStateOf(persistedMapActivityState(uiState.mapSessionState.activityState))
    }
    val layersSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showLayersSheet by rememberSaveable { mutableStateOf(false) }
    var isDrawingCanvasVisible by rememberSaveable { mutableStateOf(uiState.mapSessionState.isDrawingCanvasVisible) }
    var displayedSavedRoute by remember { mutableStateOf<DisplayedSavedRoute?>(null) }
    var isDisplayedSavedRouteVisible by rememberSaveable { mutableStateOf(false) }
    var savedRouteSelectionRequestToken by remember { mutableStateOf(0) }
    var pendingOfflineRouteOpen by remember { mutableStateOf<PendingOfflineRouteOpenRequest?>(null) }

    fun resolveCurrentRecordingRegionId(): String? = resolveRecordingRegionId(
        onlineRegion = onlineRegion,
        offlineMetadata = offlineMetadata,
        activeRegionId = activeRegionId,
        offlineRegion = offlineRegion,
    )

    fun resolveRecordingPickerRegionLabel(): String? =
        resolveRecordingPickerRegionLabel(
            onlineRegion = onlineRegion,
            activeRegionName = activeRegionName,
            activeRegionId = activeRegionId,
            offlineMetadata = offlineMetadata,
            offlineRegion = offlineRegion,
        )

    fun resolveCurrentRecordingRegionMetadata(): RecordingRegionMetadata? {
        return resolveCurrentRecordingRegionMetadata(
            onlineRegion = onlineRegion,
            offlineMetadata = offlineMetadata,
            activeRegionId = activeRegionId,
            activeRegionName = activeRegionName,
            offlineRegion = offlineRegion,
            currentMapOpenKey = currentMapOpenKey,
            getActiveRegionBounds = { activeRegionBounds },
        )
    }

    fun clearDisplayedSavedRoute() {
        savedRouteSelectionRequestToken += 1
        displayedSavedRoute = null
        isDisplayedSavedRouteVisible = false
    }

    fun dismissRecordingPicker() {
        savedRouteSelectionRequestToken += 1
        showRecordingPicker = false
    }

    fun continuePendingRouteRecordingAction() {
        routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
        when (pendingRouteRecordingPrimaryAction) {
            "start" -> RouteRecordingServiceController.start(thisContext)
            "resume" -> RouteRecordingServiceController.resume(thisContext)
        }
        pendingRouteRecordingPrimaryAction = null
    }

    val recordingPermissionLauncher = rememberLocationPermissionLauncher(
        onAccess = {
            hasLocationPermission = true
            continuePendingRouteRecordingAction()
        },
        onFailed = {
            hasLocationPermission = false
            pendingRouteRecordingPrimaryAction = null
            routeRecordingSession.pause(
                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                interruptionReason = RouteRecordingInterruptionReason.PERMISSION_LOST,
                interruptionMessageRes = R.string.route_recording_interruption_location_permission_required_to_record,
            )
        },
    )
    val activityLaunchers = rememberMapScreenActivityLaunchers(
        context = thisContext,
        routeRecordingSession = routeRecordingSession,
        routeGpxRepository = routeGpxRepository,
        canvasRepository = canvasRepository,
        currentUserId = currentUserId,
        activeCanvasRegionId = activeCanvasRegionId,
        rootNavRegion = uiState.rootNavRegion,
        consumePendingExportRequest = {
            pendingExportRequest.also { pendingExportRequest = null }
        },
        consumePendingRecordingExportRequest = {
            pendingRecordingExportRequest.also { pendingRecordingExportRequest = null }
        },
        resolveCurrentRecordingRegionId = ::resolveCurrentRecordingRegionId,
        continuePendingRouteRecordingAction = ::continuePendingRouteRecordingAction,
        launchRecordingPermissionRequest = {
            recordingPermissionLauncher.launch(locationPermissions)
        },
        onPendingRouteRecordingPrimaryActionCleared = {
            pendingRouteRecordingPrimaryAction = null
        },
        onCanvasImportSavedCanvasesLoaded = { savedCanvases = it },
        onRecordingImportSavedRecordingsLoaded = { savedRecordings = it },
    )

    MapScreenPersistUiStateEffect(
        activityState = activityState.value,
        isDrawingCanvasVisible = isDrawingCanvasVisible,
        mapViewModel = mapViewModel,
    )
    MapScreenRecordingClockEffect(
        recordingStatus = recordingSnapshot.status,
        routeRecordingSession = routeRecordingSession,
        onTick = { recordingClockElapsedRealtime = it },
    )

    MapScreenRecordingRegionMetadataEffect(
        activeRegionId,
        activeRegionName,
        currentMapOpenKey,
        onlineRegion?.id,
        offlineRegion?.id,
        ::resolveCurrentRecordingRegionMetadata,
        routeRecordingSession,
    )

    val currentRecordingStatus by rememberUpdatedState(recordingSnapshot.status)

    MapScreenRecordingLifecyclePauseEffect(
        lifecycleOwner = lifecycleOwner,
        currentRecordingStatus = currentRecordingStatus,
        context = thisContext,
        routeRecordingSession = routeRecordingSession,
    )
    MapScreenDrawingHandleSnapshotEffect(
        mapLibreMap = mapLibreMap.value,
        mapView = mapView,
        drawingHandleSnapshotRebuildRequest = drawingHandleSnapshotRebuildRequest,
        onSnapshotBuilt = { drawingHandleSnapshot = it },
    )

    MapScreenOnlineStyleSyncEffect(
        baseMapStyles = baseMapStyles,
        preferredOnlineStyleId = uiState.mapSessionState.onlineStyleId,
        onlineRegionId = onlineRegion?.id,
        onlineStyleState = onlineStyleState,
        onStyleStateChange = { onlineStyleState = it },
    )

    fun cacheCurrentDraft(regionId: String? = activeCanvasRegionId) {
        regionId ?: return
        drawingCanvasSession.cacheCurrentDraft(regionId)
    }

    fun snapshotCurrentDraft(
        sourceCanvasId: String? = drawingCanvasSession.currentCanvasSourceId,
        name: String? = drawingCanvasSession.currentCanvasName,
    ): CanvasDraft = drawingCanvasSession.snapshotCurrentDraft(
        sourceCanvasId = sourceCanvasId,
        name = name,
    )

    fun loadDraftForRegion(regionId: String) {
        drawingCanvasSession.loadDraftForRegion(regionId)
    }

    fun enterDrawSession() {
        isDrawingCanvasVisible = true
        activityState.value = MapActivityState.DRAW
    }

    fun enterRecordSession() {
        routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
        activityState.value = MapActivityState.RECORD
    }

    val recordEntryPermissionLauncher = rememberLocationPermissionLauncher(
        onAccess = {
            hasLocationPermission = true
            resolveCurrentLocationForActiveRegion(
                locationClient = locationClient,
                userLocation = userLocation,
                isUserLocationInsideActiveRegion = ::userInsideActiveRegion,
                isResolvedLocationUsable = ::currentLocationIsFresh,
                onResolvedInsideRegion = { enterRecordSession() },
                onResolvedOutsideRegion = { notifyLocationOutsideRegion(thisContext) },
                onLocationUnavailable = { notifyLocationUnavailableOnce() },
            )
        },
        onFailed = {
            hasLocationPermission = false
            Log.w("MapScreen", "Location permission denied for record entry")
        },
    )

    fun beginDrawingForActiveRegion() {
        val regionId = activeCanvasRegionId ?: return
        loadDraftForRegion(regionId)
        enterDrawSession()
    }

    fun beginRouteRecordingForActiveRegion() {
        when (
            resolveRouteRecordingEntryGuard(
                hasActiveRegion = activeRegionId != null || onlineRegion != null || offlineRegion != null,
                hasRecordingDraft = recordingSnapshot.hasDraft,
            )
        ) {
            RouteRecordingEntryGuardResult.NO_ACTIVE_REGION -> return
            RouteRecordingEntryGuardResult.ALLOW_EXISTING_DRAFT -> {
                enterRecordSession()
                return
            }

            RouteRecordingEntryGuardResult.REQUIRES_LOCATION_CHECK -> Unit
        }
        if (!checkLocationPermissions(thisContext)) {
            hasLocationPermission = false
            recordEntryPermissionLauncher.launch(locationPermissions)
            return
        }
        hasLocationPermission = true
        resolveCurrentLocationForActiveRegion(
            locationClient = locationClient,
            userLocation = userLocation,
            isUserLocationInsideActiveRegion = ::userInsideActiveRegion,
            isResolvedLocationUsable = ::currentLocationIsFresh,
            onResolvedInsideRegion = { enterRecordSession() },
            onResolvedOutsideRegion = { notifyLocationOutsideRegion(thisContext) },
            onLocationUnavailable = { notifyLocationUnavailableOnce() },
        )
    }

    fun startRouteRecording() {
        routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
        pendingRouteRecordingPrimaryAction = "start"
        if (requiresRouteRecordingNotificationPermission() &&
            !hasRouteRecordingNotificationPermission(thisContext)
        ) {
            activityLaunchers.requestRecordingNotificationPermission()
            return
        }
        if (!checkLocationPermissions(thisContext)) {
            hasLocationPermission = false
            recordingPermissionLauncher.launch(locationPermissions)
            return
        }
        hasLocationPermission = true
        continuePendingRouteRecordingAction()
    }

    fun resumeRouteRecording() {
        routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
        pendingRouteRecordingPrimaryAction = "resume"
        if (requiresRouteRecordingNotificationPermission() &&
            !hasRouteRecordingNotificationPermission(thisContext)
        ) {
            activityLaunchers.requestRecordingNotificationPermission()
            return
        }
        if (!checkLocationPermissions(thisContext)) {
            hasLocationPermission = false
            recordingPermissionLauncher.launch(locationPermissions)
            return
        }
        hasLocationPermission = true
        continuePendingRouteRecordingAction()
    }

    fun startOrResumeRouteRecording() {
        if (recordingSnapshot.points.isEmpty()) startRouteRecording() else resumeRouteRecording()
    }

    fun pauseRouteRecording() {
        RouteRecordingServiceController.pause(thisContext)
    }

    fun navigateBackToMainMenu() {
        onBackToMainMenu()
    }

    fun applyRouteRecordingExit(trigger: RouteRecordingExitTrigger) {
        val resolution = resolveRouteRecordingExit(trigger)
        pendingRouteRecordingPrimaryAction = null
        showRecordingCancelDialog = false
        showSaveRouteDialog = false
        if (resolution.shouldClearDraft) {
            routeRecordingSession.clearDraft()
        }
        if (resolution.shouldStopBackgroundCapture) {
            RouteRecordingServiceController.stop(thisContext)
        }
        activityState.value = resolution.nextActivityState
    }

    fun discardRecordedRoute() {
        applyRouteRecordingExit(RouteRecordingExitTrigger.DISCARD)
    }

    fun exitRouteRecordingMode() {
        applyRouteRecordingExit(RouteRecordingExitTrigger.CLOSE)
    }

    BackHandler(enabled = backNavigationEnabled) {
        navigateBackToMainMenu()
    }

    fun resetDrawingSessionForRegionOpen(discardCurrentDraft: Boolean) {
        val loadedRegionId = drawingCanvasSession.loadedCanvasRegionId
        if (discardCurrentDraft) {
            loadedRegionId?.let {
                drawingCanvasSession.wipCanvasesByRegion.remove(it)
                pendingDiscardedCanvasRegionId = it
            }
        } else {
            cacheCurrentDraft(loadedRegionId)
            pendingDiscardedCanvasRegionId = null
        }
        drawingCanvasState.cancelActiveStroke()
        drawingCanvasSession.clearActiveCanvas(resetHistory = true)
        drawingCanvasSession.loadedCanvasRegionId = null
        drawingCanvasState.resetToDefaults(resetHistory = true)
        activityState.value = MapActivityState.DEFAULT
        isDrawingCanvasVisible = uiState.mapSessionState.isDrawingCanvasVisible
        showCanvasPicker = false
        dismissRecordingPicker()
        showSaveCanvasDialog = false
        exportDialogContext = null
        pendingExportRequest = null
        pendingRecordingExportRequest = null
        skipDraftRestoreForNextRegionLoad = true
    }

    fun openCanvasPicker() {
        val regionId = activeCanvasRegionId ?: return
        if (activityState.value == MapActivityState.DRAW) {
            cacheCurrentDraft()
        } else {
            drawingCanvasSession.wipCanvasesByRegion.putIfAbsent(regionId, CanvasDraft())
        }
        showCanvasPicker = true
    }

    fun openRecordingPicker() {
        if (resolveCurrentRecordingRegionId() == null) {
            return
        }
        showRecordingPicker = true
    }

    fun openExportDialog(
        drawings: List<MapDrawing>,
        metadata: ExportableCanvasMetadata,
        selectedDrawingId: Long? = null,
        availableScopes: List<ExportScope> = drawingSessionExportScopes(),
        hasSelectedDrawing: Boolean = false,
        hasActiveStroke: Boolean = false,
        initialScope: ExportScope = if (hasSelectedDrawing) {
            ExportScope.SelectedDrawing
        } else {
            ExportScope.EntireCanvas
        },
    ) {
        if (!canExportCommittedDrawings(drawings.isNotEmpty(), hasActiveStroke)) {
            return
        }
        if (availableScopes.isEmpty()) {
            return
        }

        val resolvedInitialScope = resolveInitialExportScope(
            availableScopes = availableScopes,
            preferredScope = initialScope,
            hasSelectedDrawing = hasSelectedDrawing,
        )
        exportDialogContext = ExportDialogContext(
            drawings = drawings,
            metadata = metadata,
            selectedDrawingId = selectedDrawingId,
            availableScopes = availableScopes,
            hasSelectedDrawing = hasSelectedDrawing,
            selectedDrawingSupportsGpx = DrawingGpxExporter.canExportSelectedDrawingAsGpx(
                drawings = drawings,
                scope = ExportScope.SelectedDrawing,
                selectedDrawingId = selectedDrawingId,
            ),
            hasActiveStroke = hasActiveStroke,
        )
        exportFormat = DrawingExportFormat.GeoJson
        exportScope = resolvedInitialScope
        exportFileName = stripDrawingExportFileExtension(
            buildDrawingExportFileName(
                regionId = metadata.regionId,
                canvasName = metadata.canvasName,
                selectedDrawingId = selectedDrawingId,
                scope = resolvedInitialScope,
                format = exportFormat,
            )
        )
    }

    suspend fun refreshSavedCanvases(regionId: String?) {
        val userId = currentUserId
        if (regionId == null || userId == null) {
            savedCanvases = emptyList()
            return
        }
        savedCanvases = canvasRepository.loadCanvases(userId, regionId)
    }

    suspend fun refreshSavedRecordings(regionId: String?) {
        if (regionId == null) {
            savedRecordings = emptyList()
            clearDisplayedSavedRoute()
            return
        }
        savedRecordings = withContext(Dispatchers.IO) {
            routeGpxRepository.listSavedRecordings(regionId)
        }
        if (displayedSavedRoute?.recordingId !in savedRecordings.map(SavedRouteRecording::id)
                .toSet()
        ) {
            clearDisplayedSavedRoute()
        }
    }

    fun detachDeletedCanvasFromDrafts(
        regionId: String,
        deletedCanvasId: String,
    ) {
        val existingDraft = drawingCanvasSession.wipCanvasesByRegion[regionId]
        if (existingDraft?.sourceCanvasId == deletedCanvasId) {
            drawingCanvasSession.wipCanvasesByRegion[regionId] =
                existingDraft.copy(sourceCanvasId = null)
        }

        if (activeCanvasRegionId == regionId && drawingCanvasSession.currentCanvasSourceId == deletedCanvasId) {
            drawingCanvasSession.currentCanvasSourceId = null
            val activeDraft = drawingCanvasSession.wipCanvasesByRegion[regionId]
            drawingCanvasSession.currentCanvasName =
                activeDraft?.name ?: drawingCanvasSession.currentCanvasName
        }
    }

    fun applyRenamedCanvasToDrafts(
        regionId: String,
        renamedCanvas: SavedCanvas,
    ) {
        val existingDraft = drawingCanvasSession.wipCanvasesByRegion[regionId]
        if (existingDraft?.sourceCanvasId == renamedCanvas.id) {
            drawingCanvasSession.wipCanvasesByRegion[regionId] =
                existingDraft.copy(name = renamedCanvas.name)
        }

        if (activeCanvasRegionId == regionId && drawingCanvasSession.currentCanvasSourceId == renamedCanvas.id) {
            drawingCanvasSession.currentCanvasName = renamedCanvas.name
        }
    }

    MapScreenCanvasDraftCacheDisposeEffect(
        activeCanvasRegionId = activeCanvasRegionId,
        cacheCurrentDraft = ::cacheCurrentDraft,
    )

    MapScreenOnlineRegionOpenEffect(
        onlineRegion = onlineRegion,
        regionNavigationNonce = regionNavigationNonce,
        uiLastMapOpenKey = uiState.mapSessionState.lastMapOpenKey,
        mapViewModel = mapViewModel,
        drawingCanvasSession = drawingCanvasSession,
        mapView = mapView,
        cameraPosition = cameraPosition,
        onResetDrawingSessionForRegionOpen = {
            resetDrawingSessionForRegionOpen(discardCurrentDraft = true)
        },
        onActiveRegionResolved = { regionId, canvasRegionId, regionName ->
            activeRegionId = regionId
            activeCanvasRegionId = canvasRegionId
            activeRegionName = regionName
        },
    )
    MapScreenOfflineRegionOpenEffect(
        offlineRegion = offlineRegion,
        offlineMetadataJson = offlineMetadataJson,
        offlineMetadata = offlineMetadata,
        regionNavigationNonce = regionNavigationNonce,
        uiLastMapOpenKey = uiState.mapSessionState.lastMapOpenKey,
        mapViewModel = mapViewModel,
        drawingCanvasSession = drawingCanvasSession,
        mapView = mapView,
        cameraPosition = cameraPosition,
        onResetDrawingSessionForRegionOpen = {
            resetDrawingSessionForRegionOpen(discardCurrentDraft = true)
        },
        onActiveRegionResolved = { regionId, canvasRegionId, regionName ->
            activeRegionId = regionId
            activeCanvasRegionId = canvasRegionId
            activeRegionName = regionName
        },
        onOfflineStyleStateChange = { offlineStyleState = it },
    )

    MapScreenCanvasRegionEffect(
        activeCanvasRegionId = activeCanvasRegionId,
        regionNavigationNonce = regionNavigationNonce,
        pendingDiscardedCanvasRegionId = pendingDiscardedCanvasRegionId,
        skipDraftRestoreForNextRegionLoad = skipDraftRestoreForNextRegionLoad,
        drawingCanvasSession = drawingCanvasSession,
        drawingCanvasState = drawingCanvasState,
        cacheCurrentDraft = ::cacheCurrentDraft,
        refreshSavedCanvases = ::refreshSavedCanvases,
        loadDraftForRegion = ::loadDraftForRegion,
        clearPendingDiscardedCanvasRegionId = { pendingDiscardedCanvasRegionId = null },
        clearSkipDraftRestoreForNextRegionLoad = { skipDraftRestoreForNextRegionLoad = false },
    )
    MapScreenRecordingRegionRefreshEffect(
        recordingRegionId = resolveCurrentRecordingRegionId(),
        regionNavigationNonce = regionNavigationNonce,
        displayedSavedRoute = displayedSavedRoute,
        onInvalidateSelectionRequest = { savedRouteSelectionRequestToken += 1 },
        clearDisplayedSavedRoute = ::clearDisplayedSavedRoute,
        refreshSavedRecordings = ::refreshSavedRecordings,
    )
    MapScreenPendingOfflineRouteOpenEffect(
        pendingOfflineRouteOpen = pendingOfflineRouteOpen,
        offlineRegion = offlineRegion,
        regionNavigationNonce = regionNavigationNonce,
        mapView = mapView,
        cameraPosition = cameraPosition,
        setDisplayedSavedRoute = { displayedSavedRoute = it },
        setDisplayedSavedRouteVisible = { isDisplayedSavedRouteVisible = it },
        clearPendingOfflineRouteOpen = { pendingOfflineRouteOpen = null },
    )

    val drawUiSettings = remember {
        UiSettings(
            scrollGesturesEnabled = true,
            horizontalScrollGesturesEnabled = true,
            zoomGesturesEnabled = true,
            rotateGesturesEnabled = true,
            quickZoomGesturesEnabled = true,
            tiltGesturesEnabled = true,
            doubleTapGesturesEnabled = true,
        )
    }

    MapScreenActivityCleanupEffect(
        activityState = activityState.value,
        downloadRegionSelection = downloadRegionSelection,
        cacheCurrentDraft = { cacheCurrentDraft() },
        drawingCanvasState = drawingCanvasState,
        closeLayersSheet = { showLayersSheet = false },
    )

    val onStyleLoaded = createMapScreenStyleLoadedCallback(
        currentStyleUri = currentStyleUri,
        activeMode = activeMode,
        onlineStyleState = onlineStyleState,
        offlineStyleState = offlineStyleState,
        currentMapOpenKey = currentMapOpenKey,
        onlineRegion = onlineRegion,
        persistedOnlineStyleId = uiState.mapSessionState.onlineStyleId,
        mapViewModel = mapViewModel,
        mapView = mapView,
        onOnlineStyleStateChange = { onlineStyleState = it },
        onOfflineStyleStateChange = { offlineStyleState = it },
    )

    val onDownloadRegionSave: (List<TileSource>) -> Unit =
        onDownloadRegionSave@{ selectedTilesets ->
            val region = onlineRegion ?: return@onDownloadRegionSave
            val savedDownloadRegion = RegionSelection(downloadRegionSelection.value)
            val selectedSourceIds = selectedTilesets.map { it.id }
            val styleIdForOffline = onlineStyleState.selectedStyleId
                ?: getStyleIdFromURL(onlineStyleState.loadedStyleUri)
                ?: getStyleIdFromURL(onlineStyleState.requestedStyleUri)
                ?: error("Online style ID unavailable for offline region ${region.id}")
            val styleUriForOffline = getFilteredStyleURL(
                styleId = styleIdForOffline,
                selectedSourceIds = selectedSourceIds,
            )
            val onlineStyleUriForDefaultRegion =
                onlineStyleState.selectedStyleId?.let { getStyleURL(it) }
                    ?: onlineStyleState.loadedStyleUri
                    ?: onlineStyleState.requestedStyleUri
                    ?: error("Online style URI unavailable for default region ${region.id}")
            val defaultRegionMinZoom = estimateFirstTileZoomForBounds(
                map = mapLibreMap.value,
                bounds = region.bounds,
            )
            mapViewModel.createOfflineRegion(
                region = savedDownloadRegion,
                regionId = region.id,
                sourceRegionName = region.name,
                styleUri = styleUriForOffline,
                onlineStyleUri = onlineStyleUriForDefaultRegion,
                sourceRegionBounds = region.bounds,
                defaultRegionMinZoom = defaultRegionMinZoom,
                styleId = styleIdForOffline,
                selectedSourceIds = selectedSourceIds,
            )
        }

    fun showSaveRouteDialog() {
        routeFileName = routeGpxRepository.buildDefaultFileName(
            exportedAtEpochMillis = System.currentTimeMillis(),
            regionSlug = recordingSnapshot.regionMetadata?.regionSlug,
        )
        showSaveRouteDialog = true
    }

    fun handleLocationButtonClick() {
        val hasPermission = checkLocationPermissions(thisContext)
        syncLocationPermissionState(hasPermission)
        if (hasPermission && !isPassiveLocationHealthy) {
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
                hasLocationPermission = false
                permissionLauncher.launch(locationPermissions)
            }

            LocationButtonAction.RESOLVE_CURRENT_LOCATION -> {
                hasLocationPermission = true
                resolveCurrentLocationForActiveRegion(
                    locationClient = locationClient,
                    userLocation = userLocation,
                    isUserLocationInsideActiveRegion = ::userInsideActiveRegion,
                    isResolvedLocationUsable = ::currentLocationIsFresh,
                    onResolvedInsideRegion = {
                        hasShownPassiveLocationUnavailableNotice = false
                        val nextMode = setNextCameraMode(
                            cameraModeCustom,
                            cameraMode,
                            cameraPosition,
                            userLocation.value,
                        )
                        locationEnabled = nextMode != CameraModeCustom.NONE
                    },
                    onResolvedOutsideRegion = {
                        hasShownPassiveLocationUnavailableNotice = false
                        notifyLocationOutsideRegion(thisContext)
                        resetLocationTracking()
                    },
                    onLocationUnavailable = {
                        resetLocationTracking()
                        notifyLocationUnavailableOnce()
                    },
                )
            }

            LocationButtonAction.NOTIFY_OUTSIDE_REGION -> {
                notifyLocationOutsideRegion(thisContext)
                resetLocationTracking()
            }

            LocationButtonAction.TOGGLE_TRACKING -> {
                hasLocationPermission = true
                val nextMode = setNextCameraMode(
                    cameraModeCustom,
                    cameraMode,
                    cameraPosition,
                    userLocation.value,
                )
                locationEnabled = nextMode != CameraModeCustom.NONE
            }
        }
    }

    val layerController = createMapScreenLayerController(
        activeMode = activeMode,
        currentOnlineStyleState = { onlineStyleState },
        currentOfflineStyleState = { offlineStyleState },
        activeLayerOverrideKey = activeLayerOverrideKey,
        mapViewModel = mapViewModel,
        mapView = mapView,
        onOnlineStyleStateChange = { onlineStyleState = it },
        onOfflineStyleStateChange = { offlineStyleState = it },
        onCloseLayers = { showLayersSheet = false },
    )

    val baseMapSelectionEnabled = activeMode == MapMode.ONLINE
    val availableBaseMaps = if (baseMapSelectionEnabled) {
        baseMapStyles.orEmpty()
    } else {
        currentMapStyle?.let(::listOf).orEmpty()
    }
    val recordedDurationText = if (recordingSnapshot.hasDraft) {
        formatRecordedDurationMillis(
            routeRecordingSession.recordedDurationMillis(recordingClockElapsedRealtime)
        )
    } else {
        null
    }
    val canvasRegionName = if (onlineRegion != null) {
        activeRegionName ?: onlineRegion.name
    } else {
        resolveOfflineRegionDisplayLabel(
            offlineMetadata = offlineMetadata,
            activeRegionId = activeRegionId,
            offlineRegion = offlineRegion,
        )
    }
    val hasWipCanvas = activeCanvasRegionId?.let { regionId ->
        val draft = drawingCanvasSession.wipCanvasesByRegion[regionId]
        draft?.drawings?.isNotEmpty() == true || draft?.sourceCanvasId != null
    } == true

    val sceneState = MapScreenSceneState(
        styleBuilder = styleBuilder,
        mapView = mapView,
        mapLibreMap = mapLibreMap.value,
        cameraPosition = cameraPosition,
        locationRequestProperties = locationRequestProperties.value,
        locationStyling = locationStyling,
        userLocation = userLocation,
        cameraMode = cameraMode,
        renderMode = renderMode.intValue,
        drawUiSettings = drawUiSettings,
        httpClient = mapViewModel.getHttpClient(),
        currentStyleUri = currentStyleUri,
        activeStyleState = activeStyleState,
        drawingCanvasState = drawingCanvasState,
        drawingHandleSnapshot = drawingHandleSnapshot,
        isDrawingCanvasVisible = isDrawingCanvasVisible,
        displayedSavedRoute = displayedSavedRoute,
        isDisplayedSavedRouteVisible = isDisplayedSavedRouteVisible,
        recordingSnapshot = recordingSnapshot,
        activityState = activityState.value,
        downloadRegionSelection = downloadRegionSelection,
        onlineRegion = onlineRegion,
        mapUiPreferences = mapUiPreferences,
        tileSettings = tileSettings,
        layerGroups = layerGroups,
    )
    val actionState = MapScreenActionState(
        dockOnLeft = dockOnLeft,
        isActionDockExpanded = isActionDockExpanded,
        activeRegionId = activeRegionId,
        onlineRegion = onlineRegion,
        activityState = activityState.value,
        activityStateState = activityState,
        downloadRegionSelection = downloadRegionSelection,
        isDrawingCanvasVisible = isDrawingCanvasVisible,
        displayedSavedRoute = displayedSavedRoute,
        isDisplayedSavedRouteVisible = isDisplayedSavedRouteVisible,
        recordingSnapshot = recordingSnapshot,
        recordedDurationText = recordedDurationText,
        currentCanvasName = drawingCanvasSession.currentCanvasName,
        selectedDrawingForSheet = selectedDrawingForSheet,
        drawingCanvasState = drawingCanvasState,
        shouldShowConnectionBanner = shouldShowConnectionBanner,
        bearingBoxCameraPosition = bearingBoxCameraPosition.value,
        compassBearing = compassBearing,
        userLocation = userLocation.value,
        locationEnabled = locationEnabled,
        isBearingBoxExpanded = isBearingBoxExpanded,
        cameraModeCustom = cameraModeCustom.value,
    )
    val layerState = MapScreenLayerState(
        showLayersSheet = showLayersSheet,
        sheetState = layersSheetState,
        layerGroups = layerGroups,
        baseMaps = availableBaseMaps,
        selectedBaseMap = currentMapStyle,
        baseMapSelectionEnabled = baseMapSelectionEnabled,
    )
    val screenEvents = buildMapScreenEvents(
        onStyleLoaded = onStyleLoaded,
        onDownloadRegionSave = onDownloadRegionSave,
        state = MapScreenEventBuilderState(
            onlineRegion = onlineRegion,
            isDrawingCanvasVisible = isDrawingCanvasVisible,
            displayedSavedRoute = displayedSavedRoute,
            isDisplayedSavedRouteVisible = isDisplayedSavedRouteVisible,
            recordingSnapshot = recordingSnapshot,
            activeCanvasRegionId = activeCanvasRegionId,
            currentCanvasName = drawingCanvasSession.currentCanvasName,
            currentCanvasSourceId = drawingCanvasSession.currentCanvasSourceId,
            selectedDrawingForSheet = selectedDrawingForSheet,
            drawingCanvasState = drawingCanvasState,
            baseMapSelectionEnabled = baseMapSelectionEnabled,
            baseMapStyles = baseMapStyles.orEmpty(),
        ),
        callbacks = MapScreenEventBuilderCallbacks(
            setActionDockExpanded = { isActionDockExpanded = it },
            navigateBackToMainMenu = ::navigateBackToMainMenu,
            openCanvasPicker = ::openCanvasPicker,
            openRecordingPicker = ::openRecordingPicker,
            beginDrawingForActiveRegion = ::beginDrawingForActiveRegion,
            beginRouteRecordingForActiveRegion = ::beginRouteRecordingForActiveRegion,
            setDownloadRegionActivity = { activityState.value = MapActivityState.CREATE_REGION },
            setOverlayVisibility = { nextVisibility ->
                isDrawingCanvasVisible = nextVisibility
                if (displayedSavedRoute != null) {
                    isDisplayedSavedRouteVisible = nextVisibility
                }
            },
            openLayers = { showLayersSheet = true },
            handleLocationButtonClick = ::handleLocationButtonClick,
            startOrResumeRouteRecording = ::startOrResumeRouteRecording,
            pauseRouteRecording = ::pauseRouteRecording,
            discardRecordedRoute = ::discardRecordedRoute,
            showSaveRouteDialog = ::showSaveRouteDialog,
            exitRouteRecordingMode = ::exitRouteRecordingMode,
            showSaveDrawingDialog = {
                saveCanvasName = drawingCanvasSession.currentCanvasName.orEmpty()
                showSaveCanvasDialog = true
            },
            openExportDialog = { drawings,
                                 metadata,
                                 selectedDrawingId,
                                 availableScopes,
                                 hasSelectedDrawing,
                                 hasActiveStroke ->
                openExportDialog(
                    drawings = drawings,
                    metadata = metadata,
                    selectedDrawingId = selectedDrawingId,
                    availableScopes = availableScopes,
                    hasSelectedDrawing = hasSelectedDrawing,
                    hasActiveStroke = hasActiveStroke,
                )
            },
            cacheCurrentDraft = { cacheCurrentDraft() },
            setDefaultActivity = { activityState.value = MapActivityState.DEFAULT },
            closeLayersAndApply = layerController.closeLayersAndApply,
            updateLayerVisibility = layerController.updateLayerVisibility,
            updateLayerOpacity = layerController.updateLayerOpacity,
            requestOnlineBaseMap = { selection ->
                onlineStyleState = onlineStyleState.withRequestedStyle(selection)
                mapViewModel.setOnlineStyleId(selection.styleId)
            },
            toggleBearingBoxExpanded = { isBearingBoxExpanded = !isBearingBoxExpanded },
            showRecordingCancelDialog = { showRecordingCancelDialog = true },
            clearDisplayedSavedRoute = ::clearDisplayedSavedRoute,
        ),
    )
    val dialogState = MapScreenDialogState(
        showCanvasPicker = showCanvasPicker,
        savedCanvases = savedCanvases,
        currentCanvasId = drawingCanvasSession.currentCanvasSourceId,
        canvasRegionName = canvasRegionName,
        hasWipCanvas = hasWipCanvas,
        showRecordingPicker = showRecordingPicker,
        savedRecordings = savedRecordings,
        recordingRegionName = resolveRecordingPickerRegionLabel(),
        pendingCanvasRename = pendingCanvasRename,
        renameCanvasName = renameCanvasName,
        showSaveCanvasDialog = showSaveCanvasDialog,
        saveCanvasName = saveCanvasName,
        pendingRecordingRename = pendingRecordingRename,
        renameRouteFileName = renameRouteFileName,
        showSaveRouteDialog = showSaveRouteDialog,
        routeFileName = routeFileName,
        showRecordingCancelDialog = showRecordingCancelDialog,
        exportDialogContext = exportDialogContext,
        exportScope = exportScope,
        exportFormat = exportFormat,
        exportFileName = exportFileName,
    )
    val dialogEvents = buildMapScreenDialogEvents(
        state = MapScreenDialogEventBuilderState(
            context = thisContext,
            coroutineScope = coroutineScope,
            canvasRepository = canvasRepository,
            routeGpxRepository = routeGpxRepository,
            activityLaunchers = activityLaunchers,
            drawingCanvasSession = drawingCanvasSession,
            drawingCanvasState = drawingCanvasState,
            routeRecordingSession = routeRecordingSession,
            mapView = mapView,
            cameraPosition = cameraPosition,
            currentUserId = currentUserId,
            activeCanvasRegionId = activeCanvasRegionId,
            currentCanvasSourceId = drawingCanvasSession.currentCanvasSourceId,
            currentCanvasName = drawingCanvasSession.currentCanvasName,
            pendingCanvasRename = pendingCanvasRename,
            renameCanvasName = renameCanvasName,
            saveCanvasName = saveCanvasName,
            pendingRecordingRename = pendingRecordingRename,
            renameRouteFileName = renameRouteFileName,
            routeFileName = routeFileName,
            exportDialogContext = exportDialogContext,
            exportScope = exportScope,
            exportFormat = exportFormat,
            exportFileName = exportFileName,
            displayedSavedRoute = displayedSavedRoute,
            mapMode = activeMode,
            currentOfflineRegionId = offlineRegion?.id,
            currentOfflineRegionBounds = offlineRegion?.definition?.bounds,
            currentOfflineSourceRegionId = offlineMetadata?.sourceRegionId,
            offlineRegions = uiState.offlineRegions,
        ),
        callbacks = MapScreenDialogEventBuilderCallbacks(
            enterDrawSession = ::enterDrawSession,
            loadDraftForRegion = ::loadDraftForRegion,
            openExportDialog = { drawings,
                                 metadata,
                                 selectedDrawingId,
                                 availableScopes,
                                 hasSelectedDrawing,
                                 hasActiveStroke,
                                 initialScope ->
                openExportDialog(
                    drawings = drawings,
                    metadata = metadata,
                    selectedDrawingId = selectedDrawingId,
                    availableScopes = availableScopes,
                    hasSelectedDrawing = hasSelectedDrawing,
                    hasActiveStroke = hasActiveStroke,
                    initialScope = initialScope,
                )
            },
            detachDeletedCanvasFromDrafts = ::detachDeletedCanvasFromDrafts,
            dismissRecordingPicker = ::dismissRecordingPicker,
            resolveCurrentRecordingRegionId = ::resolveCurrentRecordingRegionId,
            refreshSavedCanvases = ::refreshSavedCanvases,
            refreshSavedRecordings = ::refreshSavedRecordings,
            onOfflineRegionSelected = mapViewModel::onOfflineRegionClicked,
            applyRenamedCanvasToDrafts = ::applyRenamedCanvasToDrafts,
            snapshotCurrentDraft = ::snapshotCurrentDraft,
            applyRouteRecordingExit = ::applyRouteRecordingExit,
            resolveCurrentSavedRouteSelectionRequestToken = { savedRouteSelectionRequestToken },
            nextSavedRouteSelectionRequestToken = {
                val nextToken = savedRouteSelectionRequestToken + 1
                savedRouteSelectionRequestToken = nextToken
                nextToken
            },
            resolveCurrentRegionNavigationNonce = { regionNavigationNonce },
            isRecordingPickerVisible = { showRecordingPicker },
            setShowCanvasPicker = { showCanvasPicker = it },
            setPendingCanvasRename = { pendingCanvasRename = it },
            setRenameCanvasName = { renameCanvasName = it },
            setPendingRecordingRename = { pendingRecordingRename = it },
            setRenameRouteFileName = { renameRouteFileName = it },
            setShowSaveCanvasDialog = { showSaveCanvasDialog = it },
            setSaveCanvasName = { saveCanvasName = it },
            setDisplayedSavedRoute = { displayedSavedRoute = it },
            setDisplayedSavedRouteVisible = { isDisplayedSavedRouteVisible = it },
            setPendingOfflineRouteOpen = { pendingOfflineRouteOpen = it },
            setShowSaveRouteDialog = { showSaveRouteDialog = it },
            setRouteFileName = { routeFileName = it },
            setShowRecordingCancelDialog = { showRecordingCancelDialog = it },
            setExportScope = { exportScope = it },
            setExportFormat = { exportFormat = it },
            setExportFileName = { exportFileName = it },
            setExportDialogContext = { exportDialogContext = it },
            setPendingExportRequest = { pendingExportRequest = it },
            setPendingRecordingExportRequest = { pendingRecordingExportRequest = it },
        ),
    )

    MapScreenContent(
        sceneState = sceneState,
        actionState = actionState,
        layerState = layerState,
        events = screenEvents,
        modifier = modifier,
    )
    MapScreenDialogs(
        state = dialogState,
        events = dialogEvents,
    )
}
