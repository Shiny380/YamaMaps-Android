package com.dmcdev.yama.map.screen

import android.location.Location
import androidx.activity.compose.BackHandler
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dmcdev.yama.MapStyle
import com.dmcdev.yama.MapViewModel
import com.dmcdev.yama.OfflineRegionMetadata
import com.dmcdev.yama.StyleStateBucket
import com.dmcdev.yama.TileSource
import com.dmcdev.yama.auth.User
import com.dmcdev.yama.cloud.PendingTransientMapOpenRequest
import com.dmcdev.yama.community.findOwnedPublishedSlugs
import com.dmcdev.yama.community.loadTransientCanvasIntoSession
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.DrawingExportFormat
import com.dmcdev.yama.draw.DrawingVisibleHandleSnapshot
import com.dmcdev.yama.draw.ExportScope
import com.dmcdev.yama.draw.buildDrawingVisibleHandleSnapshotRebuildRequest
import com.dmcdev.yama.draw.calculateCanvasDrawingStats
import com.dmcdev.yama.draw.cloud.CanvasPublishController
import com.dmcdev.yama.draw.cloud.GeoJsonSharingCloudDataSource
import com.dmcdev.yama.draw.cloud.GeoJsonSharingProFeature
import com.dmcdev.yama.draw.cloud.GeoJsonSyncCoordinator
import com.dmcdev.yama.draw.cloud.canCopyOrExportCloudDocument
import com.dmcdev.yama.draw.cloud.canEditCloudDocument
import com.dmcdev.yama.draw.resolveCanvasSaveMode
import com.dmcdev.yama.emptyOnlineStyleBucket
import com.dmcdev.yama.map.chrome.rememberCompassBearing
import com.dmcdev.yama.map.featureTypel.ActionDockPosition
import com.dmcdev.yama.map.featureTypel.CameraModeCustom
import com.dmcdev.yama.map.featureTypel.MapActivityState
import com.dmcdev.yama.map.featureTypel.MapMode
import com.dmcdev.yama.map.featureTypel.MapUiPreferences
import com.dmcdev.yama.map.featureTypel.resolveLayerOverrideKey
import com.dmcdev.yama.map.layer.MapLabelDisplayMode
import com.dmcdev.yama.map.layer.applyMapLabelDisplay
import com.dmcdev.yama.map.layer.createMapScreenLayerController
import com.dmcdev.yama.map.location.MapScreenLocationController
import com.dmcdev.yama.map.location.PendingLocationAction
import com.dmcdev.yama.map.location.notifyLocationOutsideRegion
import com.dmcdev.yama.map.location.resolveActiveRegionBounds
import com.dmcdev.yama.map.location.toRamaniCameraPosition
import com.dmcdev.yama.map.policy.persistedMapActivityState
import com.dmcdev.yama.map.screen.route.MapRouteDisplayLineTrackingEffect
import com.dmcdev.yama.map.screen.route.MapRouteDisplayPendingOpenEffect
import com.dmcdev.yama.map.screen.route.MapRouteDisplayState
import com.dmcdev.yama.map.screen.route.RouteDisplayPayload
import com.dmcdev.yama.map.screen.route.SavedRouteDisplaySelectionCallbacks
import com.dmcdev.yama.map.screen.route.SavedRouteDisplaySelectionState
import com.dmcdev.yama.map.screen.route.availableSavedRouteTrackingIds
import com.dmcdev.yama.map.screen.route.deriveMapRouteDisplayRenderState
import com.dmcdev.yama.map.screen.route.isTrackableLineDrawing
import com.dmcdev.yama.map.screen.route.isTrackingSelectedDrawing
import com.dmcdev.yama.map.screen.route.openSavedRecordingOnMap
import com.dmcdev.yama.map.screen.route.resolveTrackedLineDrawing
import com.dmcdev.yama.map.screen.route.startDrawingLineTracking
import com.dmcdev.yama.map.screen.route.startSavedRouteLineTracking
import com.dmcdev.yama.map.screen.route.stopLineTracking
import com.dmcdev.yama.map.screen.route.transientActivityRouteDisplayPayload
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.RememberRegionSelection
import com.dmcdev.yama.parseOfflineRegionMetadata
import com.dmcdev.yama.record.LiveRouteRecordingStats
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.RouteRecordingSessionSnapshot
import com.dmcdev.yama.record.RouteRecordingSessionState
import com.dmcdev.yama.record.RouteRecordingStatus
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.buildActivityCloudSyncUiState
import com.dmcdev.yama.record.calculateLiveRouteRecordingStats
import com.dmcdev.yama.record.cloud.ActivityCloudSyncCoordinator
import com.dmcdev.yama.record.cloudOnlyActivitiesForRegion
import com.dmcdev.yama.resolveAvailableBaseMapStyles
import com.dmcdev.yama.resolveBaseMapChoice
import com.dmcdev.yama.resolveOfflineMapOpenKey
import com.dmcdev.yama.resolveOfflineRegionDisplayLabel
import com.dmcdev.yama.resolveOnlineMapOpenKey
import com.dmcdev.yama.resolveOnlineStyleSelection
import com.dmcdev.yama.shouldShowMapboxLogo
import com.dmcdev.yama.utils.MapUiPreferencesStore
import com.dmcdev.yama.utils.PlayServicesAppLocationClient
import com.dmcdev.yama.utils.checkLocationPermissions
import com.dmcdev.yama.withRequestedStyle
import kotlinx.coroutines.CoroutineScope
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.offline.OfflineRegion
import org.ramani.compose.CameraPosition
import org.ramani.compose.CameraPositionState
import org.ramani.compose.LocationPriority
import org.ramani.compose.LocationRequestProperties
import org.ramani.compose.LocationStyling
import org.ramani.compose.UiSettings
import org.ramani.compose.rememberCameraPositionState
import org.ramani.compose.rememberMapViewWithLifecycle
import org.ramani.compose.MapStyle as RamaniMapStyle

internal data class MapScreenEnvironment(
    val context: android.content.Context,
    val lifecycleOwner: LifecycleOwner,
    val uiState: com.dmcdev.yama.MapUiState,
    val routeRecordingSession: RouteRecordingSessionState,
    val recordingSnapshot: RouteRecordingSessionSnapshot,
    val drawingCanvasSession: com.dmcdev.yama.draw.DrawingCanvasSessionState,
    val drawingCanvasState: com.dmcdev.yama.draw.DrawingCanvasState,
    val currentUserId: String?,
    val canvasRepository: CanvasRepository,
    val routeGpxRepository: RouteGpxRepository,
    val coroutineScope: CoroutineScope,
)

internal data class MapScreenRuntimeState(
    val offlineMetadataJson: String?,
    val offlineMetadata: OfflineRegionMetadata?,
    val onlineStyleState: MutableState<StyleStateBucket>,
    val offlineStyleState: MutableState<StyleStateBucket>,
    val activeMode: MapMode,
    val shouldShowConnectionBanner: Boolean,
    val activeStyleState: StyleStateBucket,
    val currentMapOpenKey: String?,
    val currentStyleUri: String?,
    val activeLayerOverrideKey: String?,
    val styleBuilder: RamaniMapStyle?,
    val currentMapStyle: MapStyle?,
    val tileSettings: Map<String, TileSource>,
    val layerGroups: Map<String, com.dmcdev.yama.LayerGroup>,
    val mapView: MapView,
    val mapLibreMap: MutableState<MapLibreMap?>,
    val drawingHandleViewportVersion: MutableIntState,
    val dockOnLeft: Boolean,
    val userLocation: MutableState<Location>,
    val locationClient: PlayServicesAppLocationClient,
    val locationRequestProperties: MutableState<LocationRequestProperties>,
    val locationStyling: LocationStyling,
    val hasLocationPermission: MutableState<Boolean>,
    val isPassiveLocationHealthy: MutableState<Boolean>,
    val passiveLocationRestartToken: MutableIntState,
    val hasShownPassiveLocationUnavailableNotice: MutableState<Boolean>,
    val pendingLocationAction: MutableState<PendingLocationAction?>,
    val pendingLocationRequestId: MutableIntState,
    val isLocationComponentReady: MutableState<Boolean>,
    val locationStyleGeneration: MutableIntState,
    val cameraPosition: CameraPositionState,
    val pendingGeometryCameraRequest: MutableState<GeometryCameraRequest?>,
    val nextGeometryCameraRequestToken: MutableIntState,
    val observedCameraPosition: MutableState<CameraPosition>,
    val bearingBoxCameraPosition: MutableState<CameraPosition>,
    val rasterDemSourceId: MutableState<String?>,
    val rasterDemElevationMeters: MutableState<Double?>,
    val isBearingBoxExpanded: MutableState<Boolean>,
    val cameraModeCustom: MutableState<CameraModeCustom>,
    val cameraMode: MutableIntState,
    val renderMode: MutableIntState,
    val activeRegionBounds: org.maplibre.android.geometry.LatLngBounds?,
    val locationController: MapScreenLocationController,
    val compassBearing: Double,
    val downloadRegionSelection: MutableState<RememberRegionSelection>,
    val drawUiSettings: UiSettings,
    val drawingHandleSnapshot: MutableState<DrawingVisibleHandleSnapshot>,
)

@OptIn(ExperimentalMaterial3Api::class)
internal data class MapScreenUiState(
    val isActionDockExpanded: MutableState<Boolean>,
    val savedCanvases: MutableState<List<com.dmcdev.yama.draw.SavedCanvas>>,
    val savedRecordings: MutableState<List<SavedRouteRecording>>,
    val activeRegionId: MutableState<String?>,
    val activeCanvasRegionId: MutableState<String?>,
    val activeRegionName: MutableState<String?>,
    val showCanvasPicker: MutableState<Boolean>,
    val showRecordingPicker: MutableState<Boolean>,
    val showCollabPlanDialog: MutableState<Boolean>,
    val showUnsavedCanvasChangesDialog: MutableState<Boolean>,
    val showSaveCanvasDialog: MutableState<Boolean>,
    val saveCanvasName: MutableState<String>,
    val pendingCanvasCloseAction: MutableState<PendingCanvasCloseAction?>,
    val canvasInfoEditor: MutableState<CanvasInfoEditorSession?>,
    val canvasInfoEditorRestoreState: MutableState<CanvasInfoEditorRestoreState?>,
    val canvasInfoTitle: MutableState<String>,
    val canvasInfoNotes: MutableState<String>,
    val pendingInfoDismissTarget: MutableState<PendingInfoDismissTarget?>,
    val exportFormat: MutableState<DrawingExportFormat>,
    val exportScope: MutableState<ExportScope>,
    val exportFileName: MutableState<String>,
    val pendingDiscardedCanvasRegionId: MutableState<String?>,
    val skipDraftRestoreForNextRegionLoad: MutableState<Boolean>,
    val exportDialogContext: MutableState<ExportDialogContext?>,
    val pendingExportRequest: MutableState<PendingDrawingExportRequest?>,
    val pendingRecordingExportRequest: MutableState<PendingRecordingExportRequest?>,
    val showSaveRouteDialog: MutableState<Boolean>,
    val recordingTitle: MutableState<String>,
    val recordingSaveStartedAtEpochMillis: MutableState<Long?>,
    val recordingInfoEditor: MutableState<RecordingInfoEditorSession?>,
    val recordingInfoEditorRestoreState: MutableState<RecordingInfoEditorRestoreState?>,
    val recordingInfoStatsState: MutableState<RecordingInfoStatsState>,
    val recordingInfoTitle: MutableState<String>,
    val recordingInfoNotes: MutableState<String>,
    val showRecordingCancelDialog: MutableState<Boolean>,
    val drawingStatsSheetState: MutableState<DrawingStatsSheetState?>,
    val drawingStatsSheetRestoreState: MutableState<DrawingStatsSheetRestoreState?>,
    val drawingStatsLineElevationState: MutableState<DrawingStatsLineElevationState>,
    val pendingRouteRecordingPrimaryAction: MutableState<String?>,
    val liveRecordingStats: MutableState<LiveRouteRecordingStats?>,
    val selectedPoiDistanceDisplay: MutableState<String?>,
    val activityState: MutableState<MapActivityState>,
    val layersSheetState: SheetState,
    val showLayersSheet: MutableState<Boolean>,
    val isDrawingCanvasVisible: MutableState<Boolean>,
    val routeDisplay: MapRouteDisplayState,
)

internal data class MapScreenDrawingCallbacks(
    val cacheCurrentDraft: (String?) -> Unit,
    val snapshotCurrentDraft: (String?, String?) -> com.dmcdev.yama.draw.CanvasDraft,
    val loadDraftForRegion: (String) -> Unit,
    val requestCanvasCloseIfDirty: (() -> Unit) -> Unit,
    val continuePendingCanvasClose: () -> Unit,
    val cancelPendingCanvasClose: () -> Unit,
    val clearTrackedLine: () -> Unit,
    val enterDrawSession: () -> Unit,
    val beginDrawingForActiveRegion: () -> Unit,
    val resetDrawingSessionForRegionOpen: (Boolean) -> Unit,
    val openCanvasPicker: () -> Unit,
    val openCanvasInfoEditor: () -> Unit,
    val openExportDialog: (
        drawings: List<com.dmcdev.yama.draw.MapDrawing>,
        metadata: com.dmcdev.yama.draw.ExportableCanvasMetadata,
        selectedDrawingId: String?,
        availableScopes: List<ExportScope>,
        hasSelectedDrawing: Boolean,
        hasActiveStroke: Boolean,
        initialScope: ExportScope,
    ) -> Unit,
    val detachDeletedCanvasFromDrafts: (String, String) -> Unit,
    val syncSavedCanvasToDrafts: (String, com.dmcdev.yama.draw.SavedCanvas) -> Unit,
    val refreshSavedCanvases: suspend (String?) -> Unit,
)

internal data class MapScreenRecordingCallbacks(
    val resolveCurrentRecordingRegionId: () -> String?,
    val resolveRecordingPickerRegionLabel: () -> String?,
    val resolveCurrentRecordingRegionMetadata: () -> com.dmcdev.yama.record.RecordingRegionMetadata?,
    val continuePendingRouteRecordingAction: () -> Unit,
    val enterRecordSession: () -> Unit,
    val beginRouteRecordingForActiveRegion: (RouteRecordingSessionSnapshot) -> Unit,
    val startOrResumeRouteRecording: (RouteRecordingSessionSnapshot) -> Unit,
    val pauseRouteRecording: () -> Unit,
    val navigateBackToMainMenu: () -> Unit,
    val applyRouteRecordingExit: (com.dmcdev.yama.record.RouteRecordingExitTrigger) -> Unit,
    val discardRecordedRoute: () -> Unit,
    val exitRouteRecordingMode: () -> Unit,
    val showSaveRouteDialog: (RouteRecordingSessionSnapshot) -> Unit,
)

internal data class MapScreenRouteCallbacks(
    val clearDisplayedSavedRoute: () -> Unit,
    val showRoute: (RouteDisplayPayload) -> Unit,
    val dismissRecordingPicker: () -> Unit,
    val openRecordingPicker: () -> Unit,
    val refreshSavedRecordings: suspend (String?) -> Unit,
    val handleLocationButtonClick: () -> Unit,
    val onExternalGeoJsonImported: (SharedGeoJsonImportResult) -> Unit,
    val onExternalGpxImported: (SharedGpxImportResult) -> Unit,
)

@Composable
internal fun rememberMapScreenEnvironment(
    mapViewModel: MapViewModel,
    user: User?,
    routeGpxRepository: RouteGpxRepository,
): MapScreenEnvironment {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by mapViewModel.uiState.collectAsState()
    val routeRecordingSession = mapViewModel.routeRecordingSession
    val recordingSnapshot by routeRecordingSession.state.collectAsState()
    val drawingCanvasSession = mapViewModel.drawingCanvasSession
    val drawingCanvasState = drawingCanvasSession.canvasState
    val currentUserId = user?.id
    val canvasRepository = remember(context) {
        CanvasRepository(context.applicationContext)
    }
    val coroutineScope = rememberCoroutineScope()

    return MapScreenEnvironment(
        context = context,
        lifecycleOwner = lifecycleOwner,
        uiState = uiState,
        routeRecordingSession = routeRecordingSession,
        recordingSnapshot = recordingSnapshot,
        drawingCanvasSession = drawingCanvasSession,
        drawingCanvasState = drawingCanvasState,
        currentUserId = currentUserId,
        canvasRepository = canvasRepository,
        routeGpxRepository = routeGpxRepository,
        coroutineScope = coroutineScope,
    )
}

@Composable
internal fun rememberMapScreenRuntimeState(
    mapViewModel: MapViewModel,
    env: MapScreenEnvironment,
    onlineRegion: NavRegion?,
    offlineRegion: OfflineRegion?,
    baseMapStyles: List<MapStyle>?,
    hasServerConnectionIssue: Boolean,
    mapUiPreferences: MapUiPreferences,
): MapScreenRuntimeState {
    val offlineMetadataJson = remember(offlineRegion?.id) {
        offlineRegion?.let { region ->
            runCatching { String(region.metadata) }.getOrNull()
        }
    }
    val offlineMetadata = offlineMetadataJson?.let(::parseOfflineRegionMetadata)

    val onlineStyleState = remember {
        mutableStateOf(
            if (onlineRegion != null) {
                resolveOnlineStyleSelection(
                    baseMapStyles = baseMapStyles.orEmpty(),
                    onlineRegion = onlineRegion,
                    preferredStyleId = mapViewModel.getOnlineStyleIdForRegion(onlineRegion.id),
                )?.let { emptyOnlineStyleBucket().withRequestedStyle(it) }
                    ?: emptyOnlineStyleBucket()
            } else {
                StyleStateBucket()
            }
        )
    }
    val offlineStyleState = remember { mutableStateOf(StyleStateBucket()) }
    val activeMode = if (offlineRegion != null) MapMode.OFFLINE else MapMode.ONLINE
    val shouldShowConnectionBanner = hasServerConnectionIssue && onlineRegion != null
    val activeStyleState = when (activeMode) {
        MapMode.ONLINE -> onlineStyleState.value
        MapMode.OFFLINE -> offlineStyleState.value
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
    val styleBuilder = remember(activeMode, currentStyleUri) {
        currentStyleUri?.let { RamaniMapStyle.Uri(it) }
    }
    val currentMapStyle = resolveBaseMapChoice(
        baseMapStyles = baseMapStyles.orEmpty(),
        styleId = activeStyleState.selectedStyleId,
    )

    val savedCameraForCurrentMap = mapViewModel.getSavedCameraForMap(currentMapOpenKey)
    val mapView = rememberMapViewWithLifecycle()
    val mapLibreMap = remember { mutableStateOf<MapLibreMap?>(null) }
    val drawingHandleViewportVersion = remember { mutableIntStateOf(0) }
    val dockOnLeft = mapUiPreferences.actionDockPosition == ActionDockPosition.BOTTOM_LEFT
    val userLocation = rememberSaveable { mutableStateOf(Location(null)) }
    val locationClient = remember {
        PlayServicesAppLocationClient(env.context.applicationContext)
    }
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
    val hasLocationPermission = rememberSaveable {
        mutableStateOf(checkLocationPermissions(env.context))
    }
    val isPassiveLocationHealthy = rememberSaveable {
        mutableStateOf(hasLocationPermission.value)
    }
    val passiveLocationRestartToken = rememberSaveable { mutableIntStateOf(0) }
    val hasShownPassiveLocationUnavailableNotice = rememberSaveable {
        mutableStateOf(false)
    }
    val pendingLocationAction = rememberSaveable { mutableStateOf<PendingLocationAction?>(null) }
    val pendingLocationRequestId = rememberSaveable { mutableIntStateOf(0) }
    val isLocationComponentReady = remember { mutableStateOf(false) }
    val locationStyleGeneration = remember { mutableIntStateOf(0) }
    val defaultCameraPosition = savedCameraForCurrentMap?.toRamaniCameraPosition()
        ?: CameraPosition(
            target = LatLng(
                env.uiState.mapSessionState.cameraLat ?: -36.4560494,
                env.uiState.mapSessionState.cameraLng ?: 148.2636783,
            ),
            zoom = env.uiState.mapSessionState.cameraZoom ?: 9.0,
            bearing = env.uiState.mapSessionState.cameraBearing ?: 0.0,
            tilt = env.uiState.mapSessionState.cameraTilt ?: 0.0,
        )
    val cameraPosition = rememberCameraPositionState(defaultCameraPosition)
    val pendingGeometryCameraRequest = remember { mutableStateOf<GeometryCameraRequest?>(null) }
    val nextGeometryCameraRequestToken = remember { mutableIntStateOf(1) }
    val observedCameraPosition = remember { mutableStateOf(defaultCameraPosition) }
    val bearingBoxCameraPosition = remember { mutableStateOf(cameraPosition.position) }
    val rasterDemSourceId = remember { mutableStateOf<String?>(null) }
    val rasterDemElevationMeters = remember { mutableStateOf<Double?>(null) }
    val isBearingBoxExpanded = rememberSaveable { mutableStateOf(false) }
    val cameraModeCustom = rememberSaveable {
        mutableStateOf(CameraModeCustom.NONE)
    }
    val cameraMode = rememberSaveable { mutableIntStateOf(CameraMode.NONE) }
    val renderMode = rememberSaveable { mutableIntStateOf(RenderMode.COMPASS) }
    val activeRegionBounds = resolveActiveRegionBounds(
        onlineRegion = onlineRegion,
        offlineRegion = offlineRegion,
    )
    val locationController = MapScreenLocationController(
        context = env.context,
        locationClient = locationClient,
        userLocation = userLocation,
        activeRegionBounds = activeRegionBounds,
        cameraModeCustom = cameraModeCustom,
        cameraMode = cameraMode,
        cameraPosition = cameraPosition,
        observedCameraPosition = observedCameraPosition,
        hasLocationPermission = hasLocationPermission,
        isPassiveLocationHealthy = isPassiveLocationHealthy,
        passiveLocationRestartToken = passiveLocationRestartToken,
        hasShownPassiveLocationUnavailableNotice = hasShownPassiveLocationUnavailableNotice,
        pendingLocationAction = pendingLocationAction,
        pendingLocationRequestId = pendingLocationRequestId,
    )
    val compassBearing by rememberCompassBearing()
    val downloadRegionSelection = remember { mutableStateOf(RememberRegionSelection()) }
    val drawingHandleSnapshot = remember {
        mutableStateOf(DrawingVisibleHandleSnapshot())
    }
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

    return MapScreenRuntimeState(
        offlineMetadataJson = offlineMetadataJson,
        offlineMetadata = offlineMetadata,
        onlineStyleState = onlineStyleState,
        offlineStyleState = offlineStyleState,
        activeMode = activeMode,
        shouldShowConnectionBanner = shouldShowConnectionBanner,
        activeStyleState = activeStyleState,
        currentMapOpenKey = currentMapOpenKey,
        currentStyleUri = currentStyleUri,
        activeLayerOverrideKey = activeLayerOverrideKey,
        styleBuilder = styleBuilder,
        currentMapStyle = currentMapStyle,
        tileSettings = activeStyleState.tileSettings,
        layerGroups = activeStyleState.layerGroups,
        mapView = mapView,
        mapLibreMap = mapLibreMap,
        drawingHandleViewportVersion = drawingHandleViewportVersion,
        dockOnLeft = dockOnLeft,
        userLocation = userLocation,
        locationClient = locationClient,
        locationRequestProperties = locationRequestProperties,
        locationStyling = locationStyling,
        hasLocationPermission = hasLocationPermission,
        isPassiveLocationHealthy = isPassiveLocationHealthy,
        passiveLocationRestartToken = passiveLocationRestartToken,
        hasShownPassiveLocationUnavailableNotice = hasShownPassiveLocationUnavailableNotice,
        pendingLocationAction = pendingLocationAction,
        pendingLocationRequestId = pendingLocationRequestId,
        isLocationComponentReady = isLocationComponentReady,
        locationStyleGeneration = locationStyleGeneration,
        cameraPosition = cameraPosition,
        pendingGeometryCameraRequest = pendingGeometryCameraRequest,
        nextGeometryCameraRequestToken = nextGeometryCameraRequestToken,
        observedCameraPosition = observedCameraPosition,
        bearingBoxCameraPosition = bearingBoxCameraPosition,
        rasterDemSourceId = rasterDemSourceId,
        rasterDemElevationMeters = rasterDemElevationMeters,
        isBearingBoxExpanded = isBearingBoxExpanded,
        cameraModeCustom = cameraModeCustom,
        cameraMode = cameraMode,
        renderMode = renderMode,
        activeRegionBounds = activeRegionBounds,
        locationController = locationController,
        compassBearing = compassBearing,
        downloadRegionSelection = downloadRegionSelection,
        drawUiSettings = drawUiSettings,
        drawingHandleSnapshot = drawingHandleSnapshot,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberMapScreenUiState(
    env: MapScreenEnvironment,
    routeDisplay: MapRouteDisplayState,
): MapScreenUiState {
    return MapScreenUiState(
        isActionDockExpanded = rememberSaveable { mutableStateOf(false) },
        savedCanvases = remember { mutableStateOf(emptyList()) },
        savedRecordings = remember { mutableStateOf(emptyList()) },
        activeRegionId = rememberSaveable { mutableStateOf<String?>(null) },
        activeCanvasRegionId = rememberSaveable { mutableStateOf<String?>(null) },
        activeRegionName = rememberSaveable { mutableStateOf<String?>(null) },
        showCanvasPicker = rememberSaveable { mutableStateOf(false) },
        showRecordingPicker = rememberSaveable { mutableStateOf(false) },
        showCollabPlanDialog = rememberSaveable { mutableStateOf(false) },
        showUnsavedCanvasChangesDialog = remember {
            mutableStateOf(false)
        },
        showSaveCanvasDialog = rememberSaveable { mutableStateOf(false) },
        saveCanvasName = rememberSaveable { mutableStateOf("") },
        pendingCanvasCloseAction = remember {
            mutableStateOf<PendingCanvasCloseAction?>(null)
        },
        canvasInfoEditor = remember {
            mutableStateOf<CanvasInfoEditorSession?>(null)
        },
        canvasInfoEditorRestoreState = rememberSaveable(
            stateSaver = CanvasInfoEditorRestoreState.Saver,
        ) {
            mutableStateOf<CanvasInfoEditorRestoreState?>(null)
        },
        canvasInfoTitle = rememberSaveable { mutableStateOf("") },
        canvasInfoNotes = rememberSaveable { mutableStateOf("") },
        pendingInfoDismissTarget = remember {
            mutableStateOf<PendingInfoDismissTarget?>(null)
        },
        exportFormat = rememberSaveable {
            mutableStateOf(DrawingExportFormat.GeoJson)
        },
        exportScope = rememberSaveable { mutableStateOf(ExportScope.EntireCanvas) },
        exportFileName = rememberSaveable { mutableStateOf("") },
        pendingDiscardedCanvasRegionId = rememberSaveable {
            mutableStateOf<String?>(null)
        },
        skipDraftRestoreForNextRegionLoad = rememberSaveable {
            mutableStateOf(false)
        },
        exportDialogContext = remember {
            mutableStateOf<ExportDialogContext?>(null)
        },
        pendingExportRequest = remember {
            mutableStateOf<PendingDrawingExportRequest?>(null)
        },
        pendingRecordingExportRequest = remember {
            mutableStateOf<PendingRecordingExportRequest?>(null)
        },
        showSaveRouteDialog = rememberSaveable { mutableStateOf(false) },
        recordingTitle = rememberSaveable { mutableStateOf("") },
        recordingSaveStartedAtEpochMillis = rememberSaveable { mutableStateOf(null) },
        recordingInfoEditor = remember {
            mutableStateOf<RecordingInfoEditorSession?>(null)
        },
        recordingInfoEditorRestoreState = rememberSaveable(
            stateSaver = RecordingInfoEditorRestoreState.Saver,
        ) {
            mutableStateOf<RecordingInfoEditorRestoreState?>(null)
        },
        recordingInfoStatsState = remember {
            mutableStateOf<RecordingInfoStatsState>(RecordingInfoStatsState.Unloaded)
        },
        recordingInfoTitle = rememberSaveable { mutableStateOf("") },
        recordingInfoNotes = rememberSaveable { mutableStateOf("") },
        showRecordingCancelDialog = rememberSaveable { mutableStateOf(false) },
        drawingStatsSheetState = remember {
            mutableStateOf<DrawingStatsSheetState?>(null)
        },
        drawingStatsSheetRestoreState = rememberSaveable(
            stateSaver = DrawingStatsSheetRestoreState.Saver,
        ) {
            mutableStateOf<DrawingStatsSheetRestoreState?>(null)
        },
        drawingStatsLineElevationState = remember {
            mutableStateOf<DrawingStatsLineElevationState>(DrawingStatsLineElevationState.Idle)
        },
        pendingRouteRecordingPrimaryAction = rememberSaveable {
            mutableStateOf<String?>(null)
        },
        liveRecordingStats = remember {
            mutableStateOf<LiveRouteRecordingStats?>(null)
        },
        selectedPoiDistanceDisplay = rememberSaveable { mutableStateOf<String?>(null) },
        activityState = rememberSaveable {
            mutableStateOf(
                persistedMapActivityState(env.uiState.mapSessionState.activityState)
            )
        },
        layersSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        showLayersSheet = rememberSaveable { mutableStateOf(false) },
        isDrawingCanvasVisible = rememberSaveable {
            mutableStateOf(env.uiState.mapSessionState.isDrawingCanvasVisible)
        },
        routeDisplay = routeDisplay,
    )
}

@Composable
internal fun MapScreenEffectsHost(
    mapViewModel: MapViewModel,
    env: MapScreenEnvironment,
    runtime: MapScreenRuntimeState,
    ui: MapScreenUiState,
    drawingCallbacks: MapScreenDrawingCallbacks,
    recordingCallbacks: MapScreenRecordingCallbacks,
    routeCallbacks: MapScreenRouteCallbacks,
    savedRouteSelectionState: SavedRouteDisplaySelectionState,
    savedRouteSelectionCallbacks: SavedRouteDisplaySelectionCallbacks,
    onlineRegion: NavRegion?,
    offlineRegion: OfflineRegion?,
    regionNavigationNonce: Int,
    baseMapStyles: List<MapStyle>?,
    isActive: Boolean,
    pendingLibraryMapOpenRequest: com.dmcdev.yama.library.PendingLibraryMapOpenRequest?,
    pendingTransientMapOpenRequest: PendingTransientMapOpenRequest?,
    onPendingLibraryMapOpenRequestConsumed: (Int) -> Unit,
    onPendingTransientMapOpenRequestConsumed: (Int) -> Unit,
    cloudSyncChangeToken: Long,
) {
    fun requestDrawingCamera(drawings: List<com.dmcdev.yama.draw.MapDrawing>) {
        runtime.enqueueGeometryCameraRequest(drawingGeometryCameraTarget(drawings))
    }

    val drawingHandleSnapshotRebuildRequest = remember(
        runtime.drawingHandleViewportVersion.intValue,
        env.drawingCanvasState.drawings,
        env.drawingCanvasState.selectedDrawingId,
        env.drawingCanvasState.selectedTool,
        env.drawingCanvasState.activeStroke,
    ) {
        buildDrawingVisibleHandleSnapshotRebuildRequest(
            canvasState = env.drawingCanvasState,
            viewportVersion = runtime.drawingHandleViewportVersion.intValue,
        )
    }

    MapScreenCameraListenersEffect(
        mapView = runtime.mapView,
        currentMapOpenKey = runtime.currentMapOpenKey,
        mapViewModel = mapViewModel,
        mapLibreMap = runtime.mapLibreMap,
        drawingHandleViewportVersion = runtime.drawingHandleViewportVersion,
        observedCameraPosition = runtime.observedCameraPosition,
        bearingBoxCameraPosition = runtime.bearingBoxCameraPosition,
        isBearingBoxExpanded = runtime.isBearingBoxExpanded,
        rasterDemSourceId = runtime.rasterDemSourceId,
        rasterDemElevationMeters = runtime.rasterDemElevationMeters,
        cameraModeCustom = runtime.cameraModeCustom,
        onTrackingReset = runtime.locationController::resetLocationTracking,
    )
    MapScreenRecordingDemElevationProviderEffect(
        mapLibreMap = runtime.mapLibreMap.value,
        rasterDemSourceId = runtime.rasterDemSourceId.value,
    )
    MapScreenLocationComponentEffect(
        context = env.context,
        hasLocationPermission = isActive && runtime.hasLocationPermission.value,
        mapLibreMap = runtime.mapLibreMap.value,
        loadedStyleUri = runtime.activeStyleState.loadedStyleUri
            ?.takeIf { it == runtime.currentStyleUri },
        styleGeneration = runtime.locationStyleGeneration.intValue,
        cameraMode = runtime.cameraMode.intValue,
        renderMode = runtime.renderMode.intValue,
        onReadyChange = { runtime.isLocationComponentReady.value = it },
    )
    MapScreenPendingLocationTrackingEffect(
        pendingAction = runtime.pendingLocationAction.value,
        requestId = runtime.pendingLocationRequestId.intValue,
        userLocation = runtime.userLocation.value,
        onTryComplete = runtime.locationController::completePendingLocationTracking,
        onTimeout = runtime.locationController::timeoutPendingLocationTracking,
    )
    MapScreenPassiveLocationEffect(
        hasLocationPermission = isActive && runtime.hasLocationPermission.value,
        locationClient = runtime.locationClient,
        userLocation = runtime.userLocation,
        cameraModeCustom = runtime.cameraModeCustom,
        isUserLocationInsideActiveRegion = runtime.locationController::userInsideActiveRegion,
        restartToken = runtime.passiveLocationRestartToken.intValue,
        onPassiveLocationStarted = runtime.locationController::markPassiveLocationStarted,
        onPassiveLocationUpdated = runtime.locationController::markPassiveLocationUpdated,
        onPassiveLocationFailure = runtime.locationController::handlePassiveLocationFailure,
        onTrackingResetOutsideRegion = {
            notifyLocationOutsideRegion(env.context)
            runtime.locationController.resetLocationTracking()
        },
    )
    MapScreenLocationPermissionSyncEffect(
        lifecycleOwner = env.lifecycleOwner,
        context = env.context,
        isPassiveLocationHealthy = runtime.isPassiveLocationHealthy.value,
        onPermissionStateResolved = runtime.locationController::syncLocationPermissionState,
        onPermissionLost = runtime.locationController::resetLocationTracking,
        onPassiveLocationRetryRequested = runtime.locationController::requestPassiveLocationRetry,
    )
    MapScreenPersistUiStateEffect(
        activityState = ui.activityState.value,
        isDrawingCanvasVisible = ui.isDrawingCanvasVisible.value,
        mapViewModel = mapViewModel,
    )
    MapScreenRecordingClockEffect(
        recordingStatus = env.recordingSnapshot.status,
        routeRecordingSession = env.routeRecordingSession,
        onTick = { nowElapsedRealtimeMillis ->
            val snapshot = env.routeRecordingSession.currentState()
            if (snapshot.status == RouteRecordingStatus.RECORDING) {
                ui.liveRecordingStats.value = calculateLiveRouteRecordingStats(
                    hasPoints = snapshot.points.isNotEmpty(),
                    totals = snapshot.totals,
                    recordedDurationMillis = env.routeRecordingSession.recordedDurationMillis(
                        nowElapsedRealtimeMillis,
                    ),
                )
            }
        },
    )
    LaunchedEffect(env.recordingSnapshot.hasDraft) {
        if (!env.recordingSnapshot.hasDraft) {
            ui.liveRecordingStats.value = null
        }
    }
    val currentRecordingStatus by rememberUpdatedState(env.recordingSnapshot.status)
    MapScreenRecordingLifecyclePauseEffect(
        lifecycleOwner = env.lifecycleOwner,
        currentRecordingStatus = currentRecordingStatus,
        context = env.context,
        routeRecordingSession = env.routeRecordingSession,
    )
    MapScreenDrawingHandleSnapshotEffect(
        mapLibreMap = runtime.mapLibreMap.value,
        mapView = runtime.mapView,
        drawingHandleSnapshotRebuildRequest = drawingHandleSnapshotRebuildRequest,
        onSnapshotBuilt = { runtime.drawingHandleSnapshot.value = it },
    )
    MapScreenBrowseDrawingSelectionEffect(
        mapLibreMap = runtime.mapLibreMap.value,
        activityState = ui.activityState.value,
        isDrawingCanvasVisible = ui.isDrawingCanvasVisible.value,
        drawingCanvasState = env.drawingCanvasState,
    )
    MapScreenOnlineStyleSyncEffect(
        baseMapStyles = baseMapStyles,
        preferredOnlineStyleId = mapViewModel.getOnlineStyleIdForRegion(onlineRegion?.id),
        onlineRegion = onlineRegion,
        onlineRegionId = onlineRegion?.id,
        onlineStyleState = runtime.onlineStyleState.value,
        onStyleStateChange = { runtime.onlineStyleState.value = it },
    )
    MapScreenRecordingRegionMetadataEffect(
        ui.activeRegionId.value,
        ui.activeRegionName.value,
        runtime.currentMapOpenKey,
        onlineRegion?.id,
        offlineRegion?.id,
        recordingCallbacks.resolveCurrentRecordingRegionMetadata,
        env.routeRecordingSession,
    )
    val resolveTrackedLineDrawingState = {
        resolveTrackedLineDrawing(
            drawings = env.drawingCanvasState.drawings,
            trackedLineTarget = ui.routeDisplay.trackedLineTarget.value,
            activeRecordingRegionId = recordingCallbacks.resolveCurrentRecordingRegionId(),
            availableSavedRouteRecordingIds = availableSavedRouteTrackingIds(
                savedRecordings = ui.savedRecordings.value,
                displayedSavedRoute = ui.routeDisplay.displayedSavedRoute.value,
            ),
        )
    }
    val selectedDrawingForEffects = env.drawingCanvasState.selectedDrawingId?.let { selectedId ->
        env.drawingCanvasState.drawings.firstOrNull { it.id == selectedId }
    }
    LaunchedEffect(
        ui.canvasInfoEditorRestoreState.value,
        ui.savedCanvases.value,
    ) {
        when (val restoreState = ui.canvasInfoEditorRestoreState.value) {
            null -> ui.canvasInfoEditor.value = null
            else -> {
                val restoredEditor = restoreCanvasInfoEditor(
                    restoreState = restoreState,
                    savedCanvases = ui.savedCanvases.value,
                )
                ui.updateCanvasInfoEditorSession(
                    retainOpenCanvasInfoEditor(
                        currentEditor = ui.canvasInfoEditor.value,
                        restoredEditor = restoredEditor,
                    )
                )
            }
        }
    }
    LaunchedEffect(
        ui.recordingInfoEditorRestoreState.value,
        ui.routeDisplay.displayedSavedRoute.value,
        ui.savedRecordings.value,
    ) {
        when (val restoreState = ui.recordingInfoEditorRestoreState.value) {
            null -> ui.recordingInfoEditor.value = null
            else -> {
                ui.recordingInfoEditor.value = restoreRecordingInfoEditor(
                    restoreState = restoreState,
                    displayedSavedRoute = ui.routeDisplay.displayedSavedRoute.value,
                    savedRecordings = ui.savedRecordings.value,
                )
            }
        }
    }
    LaunchedEffect(
        ui.drawingStatsSheetRestoreState.value,
        ui.drawingStatsLineElevationState.value,
        env.drawingCanvasState.drawings,
    ) {
        ui.drawingStatsSheetState.value = restoreDrawingStatsSheet(
            restoreState = ui.drawingStatsSheetRestoreState.value,
            drawings = env.drawingCanvasState.drawings,
            lineElevationState = ui.drawingStatsLineElevationState.value,
        )
    }
    MapRouteDisplayLineTrackingEffect(
        routeDisplayState = ui.routeDisplay,
        userLocation = runtime.userLocation.value,
        resolveTrackedLineDrawing = resolveTrackedLineDrawingState,
        clearTrackedLine = { stopLineTracking(ui.routeDisplay) },
    )
    MapScreenSelectedPoiDistanceEffect(
        selectedDrawing = selectedDrawingForEffects,
        currentUserLocation = runtime.userLocation.value,
        locationClient = runtime.locationClient,
        selectedPoiDistanceDisplay = ui.selectedPoiDistanceDisplay,
    )
    MapScreenSelectedPoiElevationEffect(
        selectedDrawing = selectedDrawingForEffects,
        mapLibreMap = runtime.mapLibreMap.value,
        rasterDemSourceId = runtime.rasterDemSourceId.value,
        onPoiElevationResolved = env.drawingCanvasState::updatePoiElevation,
    )
    MapScreenDrawingStatsSheetEffect(
        drawingStatsSheetState = ui.drawingStatsSheetState.value,
        mapLibreMap = runtime.mapLibreMap.value,
        rasterDemSourceId = runtime.rasterDemSourceId.value,
        currentDrawingStatsSheetState = { ui.drawingStatsSheetState.value },
        onDrawingStatsSheetStateChange = { ui.updateDrawingStatsSheet(it) },
    )
    MapScreenCanvasDraftCacheDisposeEffect(
        activeCanvasRegionId = ui.activeCanvasRegionId.value,
        cacheCurrentDraft = drawingCallbacks.cacheCurrentDraft,
    )
    LaunchedEffect(
        cloudSyncChangeToken,
        ui.activeCanvasRegionId.value,
        env.currentUserId,
    ) {
        drawingCallbacks.refreshSavedCanvases(ui.activeCanvasRegionId.value)
    }
    MapScreenOnlineRegionOpenEffect(
        onlineRegion = onlineRegion,
        regionNavigationNonce = regionNavigationNonce,
        mapViewModel = mapViewModel,
        drawingCanvasSession = env.drawingCanvasSession,
        mapView = runtime.mapView,
        cameraPosition = runtime.cameraPosition,
        onResetDrawingSessionForRegionOpen = {
            drawingCallbacks.resetDrawingSessionForRegionOpen(true)
        },
        onActiveRegionResolved = { regionId, canvasRegionId, regionName ->
            ui.activeRegionId.value = regionId
            ui.activeCanvasRegionId.value = canvasRegionId
            ui.activeRegionName.value = regionName
        },
    )
    MapScreenOfflineRegionOpenEffect(
        offlineRegion = offlineRegion,
        offlineMetadataJson = runtime.offlineMetadataJson,
        offlineMetadata = runtime.offlineMetadata,
        regionNavigationNonce = regionNavigationNonce,
        mapViewModel = mapViewModel,
        drawingCanvasSession = env.drawingCanvasSession,
        mapView = runtime.mapView,
        cameraPosition = runtime.cameraPosition,
        onResetDrawingSessionForRegionOpen = {
            drawingCallbacks.resetDrawingSessionForRegionOpen(true)
        },
        onActiveRegionResolved = { regionId, canvasRegionId, regionName ->
            ui.activeRegionId.value = regionId
            ui.activeCanvasRegionId.value = canvasRegionId
            ui.activeRegionName.value = regionName
        },
        onOfflineStyleStateChange = { runtime.offlineStyleState.value = it },
    )
    MapScreenGeometryCameraRequestEffect(
        request = runtime.pendingGeometryCameraRequest.value,
        mapView = runtime.mapView,
        mapLibreMap = runtime.mapLibreMap.value,
        cameraPosition = runtime.cameraPosition,
        onConsumed = { requestToken ->
            runtime.pendingGeometryCameraRequest.value = consumeGeometryCameraRequest(
                request = runtime.pendingGeometryCameraRequest.value,
                requestToken = requestToken,
            )
        },
    )
    MapScreenCanvasRegionEffect(
        activeCanvasRegionId = ui.activeCanvasRegionId.value,
        regionNavigationNonce = regionNavigationNonce,
        pendingDiscardedCanvasRegionId = ui.pendingDiscardedCanvasRegionId.value,
        skipDraftRestoreForNextRegionLoad = ui.skipDraftRestoreForNextRegionLoad.value,
        drawingCanvasSession = env.drawingCanvasSession,
        drawingCanvasState = env.drawingCanvasState,
        cacheCurrentDraft = drawingCallbacks.cacheCurrentDraft,
        refreshSavedCanvases = drawingCallbacks.refreshSavedCanvases,
        loadDraftForRegion = drawingCallbacks.loadDraftForRegion,
        clearPendingDiscardedCanvasRegionId = {
            ui.pendingDiscardedCanvasRegionId.value = null
        },
        clearSkipDraftRestoreForNextRegionLoad = {
            ui.skipDraftRestoreForNextRegionLoad.value = false
        },
    )
    MapScreenRecordingRegionRefreshEffect(
        recordingRegionId = recordingCallbacks.resolveCurrentRecordingRegionId(),
        regionNavigationNonce = regionNavigationNonce,
        displayedSavedRoute = ui.routeDisplay.displayedSavedRoute.value,
        onInvalidateSelectionRequest = {
            ui.routeDisplay.savedRouteSelectionRequestToken.value += 1
        },
        clearDisplayedSavedRoute = routeCallbacks.clearDisplayedSavedRoute,
        refreshSavedRecordings = routeCallbacks.refreshSavedRecordings,
    )
    MapRouteDisplayPendingOpenEffect(
        routeDisplayState = ui.routeDisplay,
        offlineRegion = offlineRegion,
        activeRecordingRegionId = recordingCallbacks.resolveCurrentRecordingRegionId(),
        regionNavigationNonce = regionNavigationNonce,
        showRoute = routeCallbacks.showRoute,
    )
    MapScreenLibraryOpenEffect(
        pendingLibraryMapOpenRequest = pendingLibraryMapOpenRequest,
        activeCanvasRegionId = ui.activeCanvasRegionId.value,
        activeRecordingRegionId = recordingCallbacks.resolveCurrentRecordingRegionId(),
        regionNavigationNonce = regionNavigationNonce,
        onCanvasOpenRequested = { regionId, canvas ->
            val enterCanvasSession = if (
                shouldOpenPlanReadOnly(
                    canEdit = canvas.canEditCloudDocument(),
                    canCopyOrExport = canvas.canCopyOrExportCloudDocument(),
                )
            ) {
                {
                    ui.isDrawingCanvasVisible.value = true
                    ui.activityState.value = MapActivityState.DEFAULT
                }
            } else {
                drawingCallbacks.enterDrawSession
            }
            requestSavedCanvasOpenWithCloseCheck(
                regionId = regionId,
                currentCanvasSourceId = env.drawingCanvasSession.currentCanvasSourceId,
                savedCanvas = canvas,
                requestCanvasCloseIfDirty = drawingCallbacks.requestCanvasCloseIfDirty,
                clearTrackedLine = drawingCallbacks.clearTrackedLine,
                loadCanvas = { selectedCanvas ->
                    loadSavedCanvasIntoSession(
                        regionId = regionId,
                        savedCanvas = selectedCanvas,
                        drawingCanvasSession = env.drawingCanvasSession,
                    )
                    requestDrawingCamera(selectedCanvas.drawings)
                },
                onCurrentCanvasOpened = {
                    requestDrawingCamera(canvas.drawings)
                },
                dismissPicker = {},
                enterDrawSession = {
                    enterCanvasSession()
                    if (shouldAutoOpenSharedPlanInfo(
                            notes = canvas.notes,
                            ownerUserId = canvas.cloud.ownerUserId,
                            currentUserId = env.currentUserId,
                        )
                    ) {
                        drawingCallbacks.openCanvasInfoEditor()
                    }
                },
            )
        },
        onRecordingOpenRequested = { _, recording, startTrackingOnDisplay ->
            openSavedRecordingOnMap(
                context = env.context,
                coroutineScope = env.coroutineScope,
                routeGpxRepository = env.routeGpxRepository,
                savedRecording = recording,
                startTrackingOnDisplay = startTrackingOnDisplay,
                state = savedRouteSelectionState,
                callbacks = savedRouteSelectionCallbacks,
            )
        },
        onPendingLibraryMapOpenRequestConsumed = onPendingLibraryMapOpenRequestConsumed,
    )
    MapScreenTransientOpenEffect(
        pendingTransientMapOpenRequest = pendingTransientMapOpenRequest,
        activeCanvasRegionId = ui.activeCanvasRegionId.value,
        activeRecordingRegionId = recordingCallbacks.resolveCurrentRecordingRegionId(),
        loadedCanvasRegionId = env.drawingCanvasSession.loadedCanvasRegionId,
        regionNavigationNonce = regionNavigationNonce,
        onPlanOpenRequested = { target ->
            drawingCallbacks.requestCanvasCloseIfDirty {
                drawingCallbacks.clearTrackedLine()
                routeCallbacks.clearDisplayedSavedRoute()
                loadTransientCanvasIntoSession(
                    plan = target.plan,
                    drawingCanvasSession = env.drawingCanvasSession,
                )
                requestDrawingCamera(target.plan.drawings)
                ui.isDrawingCanvasVisible.value = true
                ui.activityState.value = MapActivityState.DEFAULT
                if (shouldAutoOpenTransientPlanInfo(
                        plan = target.plan,
                        currentUserId = env.currentUserId,
                        ownedPublishedSlugs = env.currentUserId?.let { currentUserId ->
                            findOwnedPublishedSlugs(
                                canvases = ui.savedCanvases.value,
                                currentUserId = currentUserId,
                            )
                        }.orEmpty(),
                    )
                ) {
                    drawingCallbacks.openCanvasInfoEditor()
                }
            }
        },
        onActivityOpenRequested = { target ->
            routeCallbacks.showRoute(transientActivityRouteDisplayPayload(target.activity))
        },
        onPendingTransientMapOpenRequestConsumed = onPendingTransientMapOpenRequestConsumed,
    )
    MapScreenActivityCleanupEffect(
        activityState = ui.activityState.value,
        downloadRegionSelection = runtime.downloadRegionSelection,
        cacheCurrentDraft = { drawingCallbacks.cacheCurrentDraft(null) },
        drawingCanvasState = env.drawingCanvasState,
        closeLayersSheet = { ui.showLayersSheet.value = false },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapScreenRenderHost(
    mapViewModel: MapViewModel,
    geoJsonSyncCoordinator: GeoJsonSyncCoordinator,
    sharingDataSource: GeoJsonSharingCloudDataSource,
    canvasPublishController: CanvasPublishController,
    activityCloudSyncCoordinator: ActivityCloudSyncCoordinator,
    env: MapScreenEnvironment,
    runtime: MapScreenRuntimeState,
    ui: MapScreenUiState,
    drawingCallbacks: MapScreenDrawingCallbacks,
    recordingCallbacks: MapScreenRecordingCallbacks,
    routeCallbacks: MapScreenRouteCallbacks,
    savedRouteSelectionState: SavedRouteDisplaySelectionState,
    savedRouteSelectionCallbacks: SavedRouteDisplaySelectionCallbacks,
    activityLaunchers: MapScreenActivityLaunchers,
    cloudSyncChangeToken: Long,
    onlineRegion: NavRegion?,
    offlineRegion: OfflineRegion?,
    baseMapStyles: List<MapStyle>?,
    isActive: Boolean,
    sessionHealth: com.dmcdev.yama.auth.AuthSessionHealth,
    backNavigationEnabled: Boolean,
    mapUiPreferences: MapUiPreferences,
    onLockedLayerClick: (com.dmcdev.yama.LayerGroup) -> Unit,
    canSyncActivities: Boolean,
    onActivitySyncLocked: () -> Unit,
    onSharingProFeatureRequired: (GeoJsonSharingProFeature) -> Unit,
    modifier: androidx.compose.ui.Modifier,
    profileAvatarUrlForPath: (String?) -> String? = { null },
) {
    BackHandler(enabled = isActive && backNavigationEnabled) {
        drawingCallbacks.requestCanvasCloseIfDirty(
            recordingCallbacks.navigateBackToMainMenu
        )
    }

    val selectedDrawingForSheet = env.drawingCanvasState.selectedDrawingId?.let { selectedId ->
        env.drawingCanvasState.drawings.firstOrNull { it.id == selectedId }
    }
    val routeDisplayRenderState = deriveMapRouteDisplayRenderState(
        routeDisplayState = ui.routeDisplay,
        drawings = env.drawingCanvasState.drawings,
        activeRecordingRegionId = recordingCallbacks.resolveCurrentRecordingRegionId(),
        savedRecordings = ui.savedRecordings.value,
    )
    val displayedSavedRoute = routeDisplayRenderState.displayedSavedRoute
    val canTrackSelectedLine = selectedDrawingForSheet?.isTrackableLineDrawing() == true
    val isTrackingSelectedLine = isTrackingSelectedDrawing(
        selectedDrawing = selectedDrawingForSheet,
        trackedLineTarget = routeDisplayRenderState.trackedLineTarget,
    )
    val mapLabelDisplayMode by remember(env.context) {
        MapUiPreferencesStore.mapLabelDisplayModeFlow(env.context)
    }.collectAsState(initial = MapLabelDisplayMode.NATIVE_ENGLISH)
    val latestMapLabelMode by rememberUpdatedState(mapLabelDisplayMode)

    // Reapply on preference changes without changing style URLs or reloading tiles.
    // Guard against applying an old style snapshot while a new style is loading.
    LaunchedEffect(
        mapLabelDisplayMode,
        runtime.currentStyleUri,
        runtime.activeStyleState.loadedStyleUri,
        runtime.activeStyleState.loadedStyleJson,
        runtime.mapLibreMap.value,
    ) {
        if (runtime.currentStyleUri == runtime.activeStyleState.loadedStyleUri) {
            val currentStyle = runtime.mapLibreMap.value?.style
            if (currentStyle != null && currentStyle.uri == runtime.currentStyleUri) {
                applyMapLabelDisplay(
                    currentStyle,
                    runtime.activeStyleState.loadedStyleJson,
                    mapLabelDisplayMode,
                )
            }
        }
    }

    // Online styles must not race the asynchronous Supabase session restore.
    // Once started, keep the existing map mounted during transient auth degradation.
    val authReady = sessionHealth === com.dmcdev.yama.auth.AuthSessionHealth.Healthy
    var styleWasAllowed by remember(runtime.activeMode, runtime.currentStyleUri) {
        mutableStateOf(false)
    }
    val styleLoadAllowed = canStartMapStyleLoad(
        mode = runtime.activeMode,
        sessionHealth = sessionHealth,
        alreadyStarted = styleWasAllowed,
    )
    LaunchedEffect(styleLoadAllowed) {
        if (styleLoadAllowed) styleWasAllowed = true
    }
    val authRecoveryEpoch = remember { mutableIntStateOf(0) }
    var previousAuthHealth by remember { mutableStateOf(sessionHealth) }
    LaunchedEffect(sessionHealth) {
        if (previousAuthHealth !== com.dmcdev.yama.auth.AuthSessionHealth.Healthy &&
            previousAuthHealth !== com.dmcdev.yama.auth.AuthSessionHealth.Initializing &&
            authReady
        ) {
            authRecoveryEpoch.intValue += 1
        }
        previousAuthHealth = sessionHealth
    }

    val onStyleLoaded = createMapScreenStyleLoadedCallback(
        currentStyleUri = runtime.currentStyleUri,
        activeMode = runtime.activeMode,
        onlineStyleState = runtime.onlineStyleState.value,
        offlineStyleState = runtime.offlineStyleState.value,
        currentMapOpenKey = runtime.currentMapOpenKey,
        mapViewModel = mapViewModel,
        mapView = runtime.mapView,
        onOnlineStyleStateChange = { runtime.onlineStyleState.value = it },
        onOfflineStyleStateChange = { runtime.offlineStyleState.value = it },
        onRasterDemSourceIdChange = { runtime.rasterDemSourceId.value = it },
        onRasterDemElevationChange = { runtime.rasterDemElevationMeters.value = it },
        onLocationStyleLoaded = {
            runtime.isLocationComponentReady.value = false
            runtime.locationStyleGeneration.intValue += 1
        },
        currentMapLabelDisplayMode = { latestMapLabelMode },
    )
    val styleReloadToken = remember(runtime.activeMode, runtime.currentStyleUri) {
        mutableIntStateOf(0)
    }
    MapScreenStyleRecoveryEffect(
        lifecycleOwner = env.lifecycleOwner,
        mapView = runtime.mapView,
        isActive = isActive,
        styleLoadAllowed = styleLoadAllowed,
        requestedStyleUri = runtime.currentStyleUri,
        loadedStyleUri = runtime.activeStyleState.loadedStyleUri,
        styleMetadataReady = runtime.currentStyleUri == com.dmcdev.yama.DEFAULT_MAP_STYLE ||
                runtime.activeStyleState.loadedStyleJson != null,
        authRecoveryEpoch = if (runtime.activeMode == MapMode.ONLINE) authRecoveryEpoch.intValue else 0,
        onRetryStyle = {
            // A failed Ramani awaitStyle() may still be suspended. Restart its effect,
            // not just the native map, so the Compose overlay tree also recovers.
            val state = runtime.activeStyleState.copy(
                loadedStyleUri = null,
                loadedStyleJson = null,
                tileSettings = emptyMap(),
                layerGroups = emptyMap(),
            )
            when (runtime.activeMode) {
                MapMode.ONLINE -> runtime.onlineStyleState.value = state
                MapMode.OFFLINE -> runtime.offlineStyleState.value = state
            }
            styleReloadToken.intValue += 1
        },
    )
    val onDownloadRegionSave = createMapScreenDownloadRegionSave(
        onlineRegion = onlineRegion,
        downloadRegionSelection = runtime.downloadRegionSelection,
        onlineStyleState = runtime.onlineStyleState.value,
        mapLibreMap = runtime.mapLibreMap.value,
        mapViewModel = mapViewModel,
    )
    val layerController = createMapScreenLayerController(
        activeMode = runtime.activeMode,
        currentOnlineStyleState = { runtime.onlineStyleState.value },
        currentOfflineStyleState = { runtime.offlineStyleState.value },
        activeLayerOverrideKey = runtime.activeLayerOverrideKey,
        mapViewModel = mapViewModel,
        mapView = runtime.mapView,
        onOnlineStyleStateChange = { runtime.onlineStyleState.value = it },
        onOfflineStyleStateChange = { runtime.offlineStyleState.value = it },
        onCloseLayers = { ui.showLayersSheet.value = false },
    )
    val baseMapSelectionEnabled = runtime.activeMode == MapMode.ONLINE
    val availableBaseMaps = if (baseMapSelectionEnabled) {
        resolveAvailableBaseMapStyles(
            baseMapStyles = baseMapStyles.orEmpty(),
            onlineRegion = onlineRegion,
        )
    } else {
        runtime.currentMapStyle?.let(::listOf).orEmpty()
    }
    val recordedDurationMillis = if (env.recordingSnapshot.hasDraft) {
        ui.liveRecordingStats.value?.recordedDurationMillis
    } else {
        null
    }
    val recordingStats: RecordedRouteStats? = ui.liveRecordingStats.value?.routeStats
    val canvasRegionName = if (onlineRegion != null) {
        ui.activeRegionName.value ?: onlineRegion.name
    } else {
        resolveOfflineRegionDisplayLabel(
            offlineMetadata = runtime.offlineMetadata,
            activeRegionId = ui.activeRegionId.value,
            offlineRegion = offlineRegion,
        )
    }
    val hasWipCanvas = ui.activeCanvasRegionId.value?.let { regionId ->
        val draft = env.drawingCanvasSession.wipCanvasesByRegion[regionId]
        draft?.drawings?.isNotEmpty() == true || draft?.sourceCanvasId != null
    } == true
    val currentCanvasAccess = resolveCurrentCanvasPlanningAccess(
        drawingCanvasSession = env.drawingCanvasSession,
        savedCanvases = ui.savedCanvases.value,
    )
    val canEditCurrentCanvas = currentCanvasAccess.canEdit
    val canCopyOrExportCurrentCanvas = currentCanvasAccess.canCopyOrExport

    val sceneState = MapScreenSceneState(
        styleBuilder = if (styleLoadAllowed) runtime.styleBuilder else null,
        styleReloadToken = styleReloadToken.intValue,
        mapView = runtime.mapView,
        mapLibreMap = runtime.mapLibreMap.value,
        cameraPosition = runtime.cameraPosition,
        locationRequestProperties = runtime.locationRequestProperties.value,
        locationStyling = runtime.locationStyling,
        cameraMode = runtime.cameraMode,
        renderMode = runtime.renderMode.intValue,
        drawUiSettings = runtime.drawUiSettings,
        httpClient = mapViewModel.getHttpClient(),
        currentStyleUri = runtime.currentStyleUri,
        activeStyleState = runtime.activeStyleState,
        drawingCanvasState = env.drawingCanvasState,
        drawingHandleSnapshot = runtime.drawingHandleSnapshot.value,
        trackedLineDrawingId = routeDisplayRenderState.trackedLineDrawingId,
        trackedSavedRouteRecordingId = routeDisplayRenderState.trackedSavedRouteRecordingId,
        isDrawingCanvasVisible = ui.isDrawingCanvasVisible.value,
        canEditCurrentCanvas = canEditCurrentCanvas,
        displayedSavedRoute = displayedSavedRoute,
        isDisplayedSavedRouteVisible = ui.routeDisplay.isDisplayedSavedRouteVisible.value,
        recordingSnapshot = env.recordingSnapshot,
        activityState = ui.activityState.value,
        downloadRegionSelection = runtime.downloadRegionSelection,
        onlineRegion = onlineRegion,
        mapUiPreferences = mapUiPreferences,
        tileSettings = runtime.tileSettings,
        layerGroups = runtime.layerGroups,
        showMapboxLogo = shouldShowMapboxLogo(
            tileSources = runtime.tileSettings,
            layerGroups = runtime.layerGroups,
        ),
    )
    val actionState = MapScreenActionState(
        dockOnLeft = runtime.dockOnLeft,
        isActionDockExpanded = ui.isActionDockExpanded.value,
        activeRegionId = ui.activeRegionId.value,
        onlineRegion = onlineRegion,
        activityState = ui.activityState.value,
        activityStateState = ui.activityState,
        downloadRegionSelection = runtime.downloadRegionSelection,
        isDrawingCanvasVisible = ui.isDrawingCanvasVisible.value,
        canEditCurrentCanvas = canEditCurrentCanvas,
        displayedSavedRoute = displayedSavedRoute,
        isDisplayedSavedRouteVisible = ui.routeDisplay.isDisplayedSavedRouteVisible.value,
        recordingSnapshot = env.recordingSnapshot,
        recordedDurationMillis = recordedDurationMillis,
        recordingStats = recordingStats,
        currentCanvasName = env.drawingCanvasSession.currentCanvasName,
        selectedDrawingForSheet = selectedDrawingForSheet,
        selectedPoiDistanceDisplay = ui.selectedPoiDistanceDisplay.value,
        drawingCanvasState = env.drawingCanvasState,
        shouldShowConnectionBanner = runtime.shouldShowConnectionBanner,
        bearingBoxCameraPosition = runtime.bearingBoxCameraPosition.value,
        rasterDemElevationMeters = runtime.rasterDemElevationMeters.value,
        compassBearing = runtime.compassBearing,
        userLocation = runtime.userLocation.value,
        hasUserLocationFix = runtime.userLocation.value.provider != null,
        isBearingBoxExpanded = runtime.isBearingBoxExpanded.value,
        cameraModeCustom = runtime.cameraModeCustom.value,
        isLineTrackingActive = routeDisplayRenderState.isLineTrackingActive,
        lineTrackingDisplay = routeDisplayRenderState.lineTrackingDisplay,
        canTrackSelectedLine = canTrackSelectedLine,
        isTrackingSelectedLine = isTrackingSelectedLine,
        canTrackDisplayedSavedRoute = routeDisplayRenderState.canTrackDisplayedSavedRoute,
        isTrackingDisplayedSavedRoute = routeDisplayRenderState.isTrackingDisplayedSavedRoute,
        canCopyOrExportCurrentCanvas = canCopyOrExportCurrentCanvas,
    )
    val layerState = MapScreenLayerState(
        showLayersSheet = ui.showLayersSheet.value,
        sheetState = ui.layersSheetState,
        layerGroups = runtime.layerGroups,
        allowLayering = mapViewModel.getAllowLayeringForKey(runtime.activeLayerOverrideKey),
        entitlements = env.uiState.entitlements,
        baseMaps = availableBaseMaps,
        selectedBaseMap = runtime.currentMapStyle,
        baseMapSelectionEnabled = baseMapSelectionEnabled,
    )
    val screenEvents = buildMapScreenEvents(
        onStyleLoaded = onStyleLoaded,
        onDownloadRegionSave = onDownloadRegionSave,
        state = MapScreenEventBuilderState(
            onlineRegion = onlineRegion,
            isDrawingCanvasVisible = ui.isDrawingCanvasVisible.value,
            displayedSavedRoute = ui.routeDisplay.displayedSavedRoute.value,
            isDisplayedSavedRouteVisible = ui.routeDisplay.isDisplayedSavedRouteVisible.value,
            recordingSnapshot = env.recordingSnapshot,
            activeCanvasRegionId = ui.activeCanvasRegionId.value,
            currentCanvasName = env.drawingCanvasSession.currentCanvasName,
            currentCanvasNotes = env.drawingCanvasSession.currentCanvasNotes,
            currentCanvasSourceId = env.drawingCanvasSession.currentCanvasSourceId,
            selectedDrawingForSheet = selectedDrawingForSheet,
            drawingCanvasState = env.drawingCanvasState,
            baseMapSelectionEnabled = baseMapSelectionEnabled,
            baseMapStyles = baseMapStyles.orEmpty(),
            canCopyOrExportCurrentCanvas = canCopyOrExportCurrentCanvas,
        ),
        callbacks = MapScreenEventBuilderCallbacks(
            setActionDockExpanded = { ui.isActionDockExpanded.value = it },
            requestNavigateBackToMainMenu = {
                drawingCallbacks.requestCanvasCloseIfDirty(
                    recordingCallbacks.navigateBackToMainMenu
                )
            },
            openCanvasPicker = drawingCallbacks.openCanvasPicker,
            openCanvasInfoEditor = drawingCallbacks.openCanvasInfoEditor,
            openRecordingPicker = routeCallbacks.openRecordingPicker,
            beginDrawingForActiveRegion = drawingCallbacks.beginDrawingForActiveRegion,
            openCollabPlanDialog = { ui.showCollabPlanDialog.value = true },
            beginRouteRecordingForActiveRegion = {
                recordingCallbacks.beginRouteRecordingForActiveRegion(
                    env.recordingSnapshot
                )
            },
            setDownloadRegionActivity = {
                ui.activityState.value = MapActivityState.CREATE_REGION
            },
            setOverlayVisibility = { nextVisibility ->
                ui.isDrawingCanvasVisible.value = nextVisibility
                if (ui.routeDisplay.displayedSavedRoute.value != null) {
                    ui.routeDisplay.isDisplayedSavedRouteVisible.value = nextVisibility
                }
            },
            openLayers = { ui.showLayersSheet.value = true },
            handleLocationButtonClick = routeCallbacks.handleLocationButtonClick,
            startOrResumeRouteRecording = {
                recordingCallbacks.startOrResumeRouteRecording(
                    env.recordingSnapshot
                )
            },
            pauseRouteRecording = recordingCallbacks.pauseRouteRecording,
            discardRecordedRoute = recordingCallbacks.discardRecordedRoute,
            showSaveRouteDialog = {
                recordingCallbacks.showSaveRouteDialog(env.recordingSnapshot)
            },
            exitRouteRecordingMode = recordingCallbacks.exitRouteRecordingMode,
            showSaveDrawingDialog = {
                openSaveCanvasDialog(
                    currentCanvasName = env.drawingCanvasSession.currentCanvasName,
                    setSaveCanvasName = { ui.saveCanvasName.value = it },
                    setShowSaveCanvasDialog = { ui.showSaveCanvasDialog.value = it },
                )
            },
            openExportDialog = { drawings,
                                 metadata,
                                 selectedDrawingId,
                                 availableScopes,
                                 hasSelectedDrawing,
                                 hasActiveStroke ->
                drawingCallbacks.openExportDialog(
                    drawings,
                    metadata,
                    selectedDrawingId,
                    availableScopes,
                    hasSelectedDrawing,
                    hasActiveStroke,
                    if (hasSelectedDrawing) {
                        ExportScope.SelectedDrawing
                    } else {
                        ExportScope.EntireCanvas
                    },
                )
            },
            cacheCurrentDraft = { drawingCallbacks.cacheCurrentDraft(null) },
            setDefaultActivity = { ui.activityState.value = MapActivityState.DEFAULT },
            closeLayersAndApply = layerController.closeLayersAndApply,
            updateLayerVisibility = layerController.updateLayerVisibility,
            updateExclusiveLayerVisibility = layerController.updateExclusiveLayerVisibility,
            updateLayerOpacity = layerController.updateLayerOpacity,
            updateAllowLayering = layerController.updateAllowLayering,
            onLockedLayerClick = { group ->
                ui.showLayersSheet.value = false
                onLockedLayerClick(group)
            },
            requestOnlineBaseMap = { selection ->
                runtime.onlineStyleState.value =
                    runtime.onlineStyleState.value.withRequestedStyle(selection)
                mapViewModel.setOnlineStyleId(onlineRegion?.id, selection.styleId)
            },
            toggleBearingBoxExpanded = {
                runtime.isBearingBoxExpanded.value =
                    !runtime.isBearingBoxExpanded.value
            },
            showRecordingCancelDialog = {
                ui.showRecordingCancelDialog.value = true
            },
            clearDisplayedSavedRoute = routeCallbacks.clearDisplayedSavedRoute,
            openDisplayedSavedRouteInfoEditor = {
                val displayedRoute = ui.routeDisplay.displayedSavedRoute.value
                when {
                    displayedRoute?.recording != null -> {
                        openSavedRecordingInfoEditor(
                            savedRecording = displayedRoute.recording,
                            displayedSavedRoute = displayedRoute,
                            setRecordingInfoEditor = { ui.updateRecordingInfoEditorSession(it) },
                            setRecordingInfoTitle = { ui.recordingInfoTitle.value = it },
                            setRecordingInfoNotes = { ui.recordingInfoNotes.value = it },
                            setRecordingInfoStatsState = { ui.recordingInfoStatsState.value = it },
                        )
                    }

                    displayedRoute?.cloudOnlyActivity != null && displayedRoute.transientRoute != null -> {
                        openCloudOnlyRecordingInfoEditor(
                            route = displayedRoute.transientRoute,
                            summary = displayedRoute.cloudOnlyActivity,
                            setRecordingInfoEditor = { ui.updateRecordingInfoEditorSession(it) },
                            setRecordingInfoTitle = { ui.recordingInfoTitle.value = it },
                            setRecordingInfoNotes = { ui.recordingInfoNotes.value = it },
                            setRecordingInfoStatsState = { ui.recordingInfoStatsState.value = it },
                        )
                    }
                }
            },
            openSelectedDrawingStats = { drawing, focusTitleOnOpen ->
                ui.updateDrawingStatsSheet(
                    openDrawingStatsSheet(
                        drawing,
                        isEditable = ui.activityState.value == MapActivityState.DRAW,
                        focusTitleOnOpen = focusTitleOnOpen,
                    )
                )
            },
            startLineTracking = { drawing ->
                startDrawingLineTracking(
                    drawing = drawing,
                    routeDisplayState = ui.routeDisplay,
                    setActivityState = { ui.activityState.value = it },
                )
            },
            stopLineTracking = { stopLineTracking(ui.routeDisplay) },
            startSavedRouteTracking = {
                displayedSavedRoute?.let { savedRoute ->
                    startSavedRouteLineTracking(
                        routeDisplayState = ui.routeDisplay,
                        recordingId = savedRoute.recordingId,
                        routeRegionId = savedRoute.regionId,
                        points = savedRoute.points,
                    )
                }
            },
        ),
    )
    val recordingSyncById = env.currentUserId?.let { userId ->
        ui.savedRecordings.value.associate { recording ->
            recording.id to buildActivityCloudSyncUiState(
                activityCloudSyncCoordinator.stateFor(userId, recording),
            )
        }
    }.orEmpty()
    val cloudOnlyActivities = env.currentUserId?.let { userId ->
        val activeRegionId = recordingCallbacks.resolveCurrentRecordingRegionId()
        cloudOnlyActivitiesForRegion(
            summaries = activityCloudSyncCoordinator.cloudOnlySummaries(userId),
            regionId = activeRegionId,
        )
    }.orEmpty()
    val cloudOnlyPlans = remember(
        env.currentUserId,
        ui.activeCanvasRegionId.value,
        cloudSyncChangeToken,
        ui.savedCanvases.value,
    ) { mutableStateOf(emptyList<com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem>()) }
    LaunchedEffect(
        env.currentUserId,
        ui.activeCanvasRegionId.value,
        cloudSyncChangeToken,
        ui.savedCanvases.value,
    ) {
        val userId = env.currentUserId
        cloudOnlyPlans.value = if (userId == null) {
            emptyList()
        } else {
            geoJsonSyncCoordinator.cloudOnlySummaries(userId, env.uiState.rootNavRegion)
                .filter { it.inferredRegionId == ui.activeCanvasRegionId.value }
        }
    }
    val currentSavedCanvasForSave = ui.savedCanvases.value.firstOrNull {
        it.id == env.drawingCanvasSession.currentCanvasSourceId
    }
    val canvasSaveMode = resolveCanvasSaveMode(
        savedCanvas = currentSavedCanvasForSave,
        cloudOnlyOrigin = env.drawingCanvasSession.currentCloudOnlyOrigin,
    )

    val dialogState = MapScreenDialogState(
        showCanvasPicker = ui.showCanvasPicker.value,
        savedCanvases = ui.savedCanvases.value,
        currentCanvasId = env.drawingCanvasSession.currentCanvasSourceId,
        canvasRegionName = canvasRegionName,
        hasWipCanvas = hasWipCanvas,
        cloudOnlyPlans = cloudOnlyPlans.value,
        canvasInfoEditor = ui.canvasInfoEditor.value,
        canvasInfoStats = ui.canvasInfoEditor.value?.let { editor ->
            calculateCanvasDrawingStats(
                drawings = when (editor.target) {
                    CanvasInfoEditorTarget.Draft -> env.drawingCanvasState.drawings
                    CanvasInfoEditorTarget.SavedCanvas -> requireNotNull(editor.savedCanvas).drawings
                },
            )
        },
        canvasInfoTitle = ui.canvasInfoTitle.value,
        canvasInfoNotes = ui.canvasInfoNotes.value,
        canvasPublishController = canvasPublishController,
        currentUserId = env.currentUserId,
        sharingDataSource = sharingDataSource,
        profileAvatarUrlForPath = profileAvatarUrlForPath,
        showRecordingPicker = ui.showRecordingPicker.value,
        savedRecordings = ui.savedRecordings.value,
        recordingSyncById = recordingSyncById,
        cloudOnlyActivities = cloudOnlyActivities,
        canSyncActivities = canSyncActivities,
        onActivitySyncLocked = onActivitySyncLocked,
        recordingRegionName = recordingCallbacks.resolveRecordingPickerRegionLabel(),
        recordingInfoEditor = ui.recordingInfoEditor.value,
        recordingInfoStatsState = ui.recordingInfoStatsState.value,
        recordingInfoTitle = ui.recordingInfoTitle.value,
        recordingInfoNotes = ui.recordingInfoNotes.value,
        showCollabPlanDialog = ui.showCollabPlanDialog.value,
        pendingInfoDismissTarget = ui.pendingInfoDismissTarget.value,
        canConfirmPendingInfoDismissSave =
            ui.pendingInfoDismissTarget.value == PendingInfoDismissTarget.Recording &&
                    canConfirmRecordingInfo(
                        ui.recordingInfoEditor.value,
                        ui.recordingInfoTitle.value,
                    ),
        showUnsavedCanvasChangesDialog = ui.showUnsavedCanvasChangesDialog.value,
        showSaveCanvasDialog = ui.showSaveCanvasDialog.value,
        saveCanvasName = ui.saveCanvasName.value,
        canvasSaveMode = canvasSaveMode,
        showSaveRouteDialog = ui.showSaveRouteDialog.value,
        recordingTitle = ui.recordingTitle.value,
        showRecordingCancelDialog = ui.showRecordingCancelDialog.value,
        drawingStatsSheetState = ui.drawingStatsSheetState.value,
        exportDialogContext = ui.exportDialogContext.value,
        exportScope = ui.exportScope.value,
        exportFormat = ui.exportFormat.value,
        exportFileName = ui.exportFileName.value,
        canCopyOrExportCurrentCanvas = canCopyOrExportCurrentCanvas,
        currentUserHasActivePro = env.uiState.entitlements.hasActivePro,
        onSharingProFeatureRequired = onSharingProFeatureRequired,
    )

    fun requestGeometryCamera(target: com.dmcdev.yama.map.location.GeometryCameraTarget) {
        runtime.enqueueGeometryCameraRequest(target)
    }

    fun requestDrawingCamera(drawings: List<com.dmcdev.yama.draw.MapDrawing>) {
        drawingGeometryCameraTarget(drawings)?.let(::requestGeometryCamera)
    }

    val dialogEvents = buildMapScreenDialogEvents(
        state = MapScreenDialogEventBuilderState(
            context = env.context,
            coroutineScope = env.coroutineScope,
            canvasRepository = env.canvasRepository,
            geoJsonSyncCoordinator = geoJsonSyncCoordinator,
            routeGpxRepository = env.routeGpxRepository,
            activityCloudSyncCoordinator = activityCloudSyncCoordinator,
            activityLaunchers = activityLaunchers,
            drawingCanvasSession = env.drawingCanvasSession,
            drawingCanvasState = env.drawingCanvasState,
            routeRecordingSession = env.routeRecordingSession,
            currentUserId = env.currentUserId,
            activeCanvasRegionId = ui.activeCanvasRegionId.value,
            currentCanvasSourceId = env.drawingCanvasSession.currentCanvasSourceId,
            currentCanvasName = env.drawingCanvasSession.currentCanvasName,
            currentCanvasNotes = env.drawingCanvasSession.currentCanvasNotes,
            canvasInfoEditor = ui.canvasInfoEditor.value,
            canvasInfoTitle = ui.canvasInfoTitle.value,
            canvasInfoNotes = ui.canvasInfoNotes.value,
            drawingStatsSheetState = ui.drawingStatsSheetState.value,
            recordingInfoEditor = ui.recordingInfoEditor.value,
            recordingInfoStatsState = ui.recordingInfoStatsState.value,
            recordingInfoTitle = ui.recordingInfoTitle.value,
            recordingInfoNotes = ui.recordingInfoNotes.value,
            pendingInfoDismissTarget = ui.pendingInfoDismissTarget.value,
            saveCanvasName = ui.saveCanvasName.value,
            recordingTitle = ui.recordingTitle.value,
            recordingSaveStartedAtEpochMillis = ui.recordingSaveStartedAtEpochMillis.value,
            exportDialogContext = ui.exportDialogContext.value,
            exportScope = ui.exportScope.value,
            exportFormat = ui.exportFormat.value,
            exportFileName = ui.exportFileName.value,
            displayedSavedRoute = ui.routeDisplay.displayedSavedRoute.value,
            savedRouteSelectionState = savedRouteSelectionState,
            currentOfflineRegionId = offlineRegion?.id,
            currentOfflineRegionBounds = offlineRegion?.definition?.bounds,
            currentOfflineSourceRegionId = runtime.offlineMetadata?.sourceRegionId,
            offlineRegions = env.uiState.offlineRegions,
            rootNavRegion = env.uiState.rootNavRegion,
            savedCanvases = ui.savedCanvases.value,
        ),
        callbacks = MapScreenDialogEventBuilderCallbacks(
            enterDrawSession = drawingCallbacks.enterDrawSession,
            enterReadOnlyCanvasSession = {
                ui.isDrawingCanvasVisible.value = true
                ui.activityState.value = MapActivityState.DEFAULT
            },
            beginPlanningForActiveRegion = drawingCallbacks.beginDrawingForActiveRegion,
            requestCanvasCloseIfDirty = drawingCallbacks.requestCanvasCloseIfDirty,
            continuePendingCanvasClose = drawingCallbacks.continuePendingCanvasClose,
            cancelPendingCanvasClose = drawingCallbacks.cancelPendingCanvasClose,
            clearTrackedLine = drawingCallbacks.clearTrackedLine,
            requestDrawingCamera = ::requestDrawingCamera,
            openExportDialog = { drawings,
                                 metadata,
                                 selectedDrawingId,
                                 availableScopes,
                                 hasSelectedDrawing,
                                 hasActiveStroke,
                                 initialScope ->
                drawingCallbacks.openExportDialog(
                    drawings,
                    metadata,
                    selectedDrawingId,
                    availableScopes,
                    hasSelectedDrawing,
                    hasActiveStroke,
                    initialScope,
                )
            },
            detachDeletedCanvasFromDrafts = drawingCallbacks.detachDeletedCanvasFromDrafts,
            dismissRecordingPicker = routeCallbacks.dismissRecordingPicker,
            resolveCurrentRecordingRegionId = recordingCallbacks.resolveCurrentRecordingRegionId,
            refreshSavedCanvases = drawingCallbacks.refreshSavedCanvases,
            refreshSavedRecordings = routeCallbacks.refreshSavedRecordings,
            onOfflineRegionSelected = mapViewModel::onOfflineRegionClicked,
            syncSavedCanvasToDrafts = drawingCallbacks.syncSavedCanvasToDrafts,
            snapshotCurrentDraft = drawingCallbacks.snapshotCurrentDraft,
            openSavedCanvasInfoEditor = { savedCanvas ->
                openSavedCanvasInfoEditor(
                    savedCanvas = savedCanvas,
                    setCanvasInfoEditor = { ui.updateCanvasInfoEditorSession(it) },
                    setCanvasInfoTitle = { ui.canvasInfoTitle.value = it },
                    setCanvasInfoNotes = { ui.canvasInfoNotes.value = it },
                )
            },
            updateCanvasInfoSavedCanvas = ui::applyManagedSavedCanvas,
            dismissCanvasInfoEditor = {
                dismissCanvasInfoEditor(
                    setCanvasInfoEditor = { ui.updateCanvasInfoEditorSession(it) },
                    setCanvasInfoTitle = { ui.canvasInfoTitle.value = it },
                    setCanvasInfoNotes = { ui.canvasInfoNotes.value = it },
                )
            },
            getCanvasInfoEditor = { ui.canvasInfoEditor.value },
            getCanvasInfoTitle = { ui.canvasInfoTitle.value },
            getCanvasInfoNotes = { ui.canvasInfoNotes.value },
            openSavedRecordingInfoEditor = { savedRecording ->
                openSavedRecordingInfoEditor(
                    savedRecording = savedRecording,
                    displayedSavedRoute = ui.routeDisplay.displayedSavedRoute.value,
                    setRecordingInfoEditor = { ui.updateRecordingInfoEditorSession(it) },
                    setRecordingInfoTitle = { ui.recordingInfoTitle.value = it },
                    setRecordingInfoNotes = { ui.recordingInfoNotes.value = it },
                    setRecordingInfoStatsState = { ui.recordingInfoStatsState.value = it },
                )
            },
            dismissRecordingInfoEditor = {
                dismissRecordingInfoEditor(
                    setRecordingInfoEditor = { ui.updateRecordingInfoEditorSession(it) },
                    setRecordingInfoTitle = { ui.recordingInfoTitle.value = it },
                    setRecordingInfoNotes = { ui.recordingInfoNotes.value = it },
                    setRecordingInfoStatsState = { ui.recordingInfoStatsState.value = it },
                )
            },
            getRecordingInfoEditor = { ui.recordingInfoEditor.value },
            getRecordingInfoTitle = { ui.recordingInfoTitle.value },
            getRecordingInfoNotes = { ui.recordingInfoNotes.value },
            applyRouteRecordingExit = recordingCallbacks.applyRouteRecordingExit,
            savedRouteSelectionCallbacks = savedRouteSelectionCallbacks,
            setShowCanvasPicker = { ui.showCanvasPicker.value = it },
            setShowCollabPlanDialog = { ui.showCollabPlanDialog.value = it },
            setCanvasInfoTitle = { ui.canvasInfoTitle.value = it },
            setCanvasInfoNotes = { ui.canvasInfoNotes.value = it },
            setRecordingInfoTitle = { ui.recordingInfoTitle.value = it },
            setRecordingInfoNotes = { ui.recordingInfoNotes.value = it },
            setRecordingInfoStatsState = { ui.recordingInfoStatsState.value = it },
            setPendingInfoDismissTarget = { ui.pendingInfoDismissTarget.value = it },
            setShowUnsavedCanvasChangesDialog = {
                ui.showUnsavedCanvasChangesDialog.value = it
            },
            setShowSaveCanvasDialog = { ui.showSaveCanvasDialog.value = it },
            setSaveCanvasName = { ui.saveCanvasName.value = it },
            setDisplayedSavedRoute = { ui.routeDisplay.displayedSavedRoute.value = it },
            showRoute = routeCallbacks.showRoute,
            setPendingRouteDisplayRequest = {
                ui.routeDisplay.pendingRouteDisplayRequest.value = it
            },
            setShowSaveRouteDialog = { ui.showSaveRouteDialog.value = it },
            setRecordingTitle = { ui.recordingTitle.value = it },
            setShowRecordingCancelDialog = {
                ui.showRecordingCancelDialog.value = it
            },
            setDrawingStatsSheetState = { ui.updateDrawingStatsSheet(it) },
            getDrawingStatsSheetState = { ui.drawingStatsSheetState.value },
            setExportScope = { ui.exportScope.value = it },
            setExportFormat = { ui.exportFormat.value = it },
            setExportFileName = { ui.exportFileName.value = it },
            setExportDialogContext = { ui.exportDialogContext.value = it },
            setPendingExportRequest = { ui.pendingExportRequest.value = it },
            setPendingRecordingExportRequest = {
                ui.pendingRecordingExportRequest.value = it
            },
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
