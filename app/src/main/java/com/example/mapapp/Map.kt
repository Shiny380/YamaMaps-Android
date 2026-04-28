package com.example.mapapp

import android.annotation.SuppressLint
import android.location.Location
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.mapapp.auth.User
import com.example.mapapp.auth.UserManager
import com.example.mapapp.draw.CanvasDraft
import com.example.mapapp.draw.CanvasExportDialog
import com.example.mapapp.draw.CanvasPickerSheet
import com.example.mapapp.draw.CanvasRenameDialog
import com.example.mapapp.draw.CanvasRepository
import com.example.mapapp.draw.CanvasSaveDialog
import com.example.mapapp.draw.DocumentUriIo
import com.example.mapapp.draw.DrawingCanvasOverlay
import com.example.mapapp.draw.DrawingExportFormat
import com.example.mapapp.draw.DrawingGeoJsonExporter
import com.example.mapapp.draw.DrawingGeoJsonImporter
import com.example.mapapp.draw.DrawingGestureOverlay
import com.example.mapapp.draw.DrawingGpxExporter
import com.example.mapapp.draw.DrawingPalette
import com.example.mapapp.draw.DrawingVisibleHandleSnapshot
import com.example.mapapp.draw.ExportScope
import com.example.mapapp.draw.ExportableCanvasMetadata
import com.example.mapapp.draw.GeoJsonImportException
import com.example.mapapp.draw.ImportedCanvasPayload
import com.example.mapapp.draw.MapDrawing
import com.example.mapapp.draw.SavedCanvas
import com.example.mapapp.draw.buildDrawingExportFileName
import com.example.mapapp.draw.buildDrawingVisibleHandleSnapshot
import com.example.mapapp.draw.buildDrawingVisibleHandleSnapshotRebuildRequest
import com.example.mapapp.draw.canExportCommittedDrawings
import com.example.mapapp.draw.drawingSessionExportScopes
import com.example.mapapp.draw.normalizeDrawingExportFileName
import com.example.mapapp.draw.resolveCanvasIdForSave
import com.example.mapapp.draw.resolveInitialExportScope
import com.example.mapapp.draw.savedCanvasExportScopes
import com.example.mapapp.draw.stripDrawingExportFileExtension
import com.example.mapapp.record.GpxImportException
import com.example.mapapp.record.ImportedRouteSaveResult
import com.example.mapapp.record.RecordedTrackPoint
import com.example.mapapp.record.RecordingCancelDialog
import com.example.mapapp.record.RecordingPalette
import com.example.mapapp.record.RecordingPickerSheet
import com.example.mapapp.record.RecordingRegionMetadata
import com.example.mapapp.record.RecordingRenameDialog
import com.example.mapapp.record.RecordingSaveDialog
import com.example.mapapp.record.RegionBoundsSnapshot
import com.example.mapapp.record.RouteGpxRepository
import com.example.mapapp.record.RouteRecordingExitTrigger
import com.example.mapapp.record.RouteRecordingInterruptionReason
import com.example.mapapp.record.RouteRecordingOverlay
import com.example.mapapp.record.RouteRecordingServiceController
import com.example.mapapp.record.RouteRecordingStatus
import com.example.mapapp.record.SavedRouteRecording
import com.example.mapapp.record.canConfirmSaveRecordedRoute
import com.example.mapapp.record.formatRecordedDurationMillis
import com.example.mapapp.record.hasRouteRecordingNotificationPermission
import com.example.mapapp.record.requiresRouteRecordingNotificationPermission
import com.example.mapapp.record.resolveRouteRecordingExit
import com.example.mapapp.record.shouldShowRouteRecordingStatusIndicator
import com.example.mapapp.utils.MapLibreFusedLocationProviderImplCustom
import com.example.mapapp.utils.checkLocationPermissions
import com.example.mapapp.utils.createNewPolygon
import com.example.mapapp.utils.getFilteredStyleURL
import com.example.mapapp.utils.getStyleIdFromURL
import com.example.mapapp.utils.getStyleURL
import com.example.mapapp.utils.isCoordinateInsideBounds
import com.example.mapapp.utils.locationPermissions
import com.example.mapapp.utils.rememberLocationPermissionLauncher
import com.example.mapapp.utils.stripOptionalFileExtension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.engine.LocationEngineCallback
import org.maplibre.android.location.engine.LocationEngineResult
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
import org.ramani.compose.MapLibre
import org.ramani.compose.UiSettings
import org.ramani.compose.rememberMapViewWithLifecycle


private data class PendingDrawingExportRequest(
    val drawings: List<MapDrawing>,
    val metadata: ExportableCanvasMetadata,
    val format: DrawingExportFormat,
    val scope: ExportScope,
    val selectedDrawingId: Long?,
    val fileName: String,
)

private data class PendingRecordingExportRequest(
    val recording: SavedRouteRecording,
    val fileName: String,
)

private data class DisplayedSavedRoute(
    val recordingId: String,
    val regionId: String?,
    val name: String,
    val points: List<RecordedTrackPoint>,
)

private data class ExportDialogContext(
    val drawings: List<MapDrawing>,
    val metadata: ExportableCanvasMetadata,
    val selectedDrawingId: Long?,
    val availableScopes: List<ExportScope>,
    val hasSelectedDrawing: Boolean,
    val selectedDrawingSupportsGpx: Boolean,
    val hasActiveStroke: Boolean,
)

private fun buildGeoJsonImportToast(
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

private fun Throwable.geoJsonImportMessage(): String = when (this) {
    is GeoJsonImportException -> message ?: "GeoJSON import failed."
    else -> "GeoJSON import failed."
}

private fun buildGpxImportToast(
    result: ImportedRouteSaveResult,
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

private fun Throwable.gpxImportMessage(): String = when (this) {
    is GpxImportException -> message ?: "GPX import failed."
    else -> "GPX import failed."
}

private fun Color.toRamaniColorString(): String {
    val rgb = toArgb() and 0x00FFFFFF
    return String.format("#%06X", rgb)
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
    DisposableEffect(onSignOut) {
        UserManager.addUnauthorizedListener(onSignOut)
        onDispose {
            UserManager.removeUnauthorizedListener(onSignOut)
        }
    }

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
    val visibleSourceLegends = resolveVisibleSourceLegends(tileSettings, layerGroups)
    val savedCameraForCurrentMap = mapViewModel.getSavedCameraForMap(currentMapOpenKey)

    val mapView: MapView = rememberMapViewWithLifecycle()
    val mapLibreMap = remember { mutableStateOf<MapLibreMap?>(null) }
    val drawingHandleViewportVersion = remember { mutableIntStateOf(0) }
    val dockOnLeft = mapUiPreferences.actionDockPosition == ActionDockPosition.BOTTOM_LEFT
    val actionDockAlignment =
        if (dockOnLeft) Alignment.BottomStart else Alignment.BottomEnd
    var isActionDockExpanded by rememberSaveable { mutableStateOf(false) }
    val userLocation = rememberSaveable { mutableStateOf(Location(null)) }
    val locationEngine = remember { MapLibreFusedLocationProviderImplCustom(thisContext) }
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
    var bearingBoxCameraPosition by remember { mutableStateOf(cameraPosition.value) }
    var isBearingBoxExpanded by rememberSaveable { mutableStateOf(false) }
    val cameraModeCustom = rememberSaveable { mutableStateOf(CameraModeCustom.NONE) }
    val cameraMode = rememberSaveable { mutableIntStateOf(CameraMode.NONE) }
    val renderMode = rememberSaveable { mutableIntStateOf(RenderMode.COMPASS) }
    fun resetLocationTrackingState() {
        cameraModeCustom.value = CameraModeCustom.NONE
        cameraMode.intValue = CameraMode.NONE
        locationEnabled = false
    }

    fun getActiveRegionBounds(): LatLngBounds? =
        onlineRegion?.bounds ?: offlineRegion?.definition?.bounds

    fun isUserLocationInsideActiveRegion(location: Location): Boolean {
        val bounds = getActiveRegionBounds() ?: return true
        return isCoordinateInsideBounds(location.latitude, location.longitude, bounds)
    }

    fun notifyLocationOutsideRegion() {
        Toast.makeText(
            thisContext,
            thisContext.getString(R.string.location_outside_region_tracking_disabled),
            Toast.LENGTH_SHORT
        ).show()
    }

    fun resolveCurrentLocationForActiveRegion(
        onResolvedInsideRegion: (Location) -> Unit,
        onResolvedOutsideRegion: () -> Unit = { notifyLocationOutsideRegion() },
        onLocationUnavailable: () -> Unit = {
            Toast.makeText(
                thisContext,
                thisContext.getString(R.string.location_unavailable),
                Toast.LENGTH_SHORT
            ).show()
        },
    ) {
        locationEngine.getLastLocation(object : LocationEngineCallback<LocationEngineResult?> {
            override fun onSuccess(result: LocationEngineResult?) {
                val newLocation = result?.lastLocation
                if (newLocation != null) {
                    Log.d("MapScreen", "Last location: $newLocation")
                    userLocation.value = newLocation
                }

                when (
                    resolveActiveRegionLocationValidationResult(
                        hasResolvedLocation = newLocation != null,
                        isUserInsideActiveRegion = newLocation?.let(::isUserLocationInsideActiveRegion) == true,
                    )
                ) {
                    ActiveRegionLocationValidationResult.CONTINUE -> onResolvedInsideRegion(
                        requireNotNull(newLocation)
                    )

                    ActiveRegionLocationValidationResult.CANCEL_OUTSIDE_ACTIVE_REGION ->
                        onResolvedOutsideRegion()

                    ActiveRegionLocationValidationResult.LOCATION_UNAVAILABLE ->
                        onLocationUnavailable()
                }
            }

            override fun onFailure(exception: Exception) {
                Log.d("MapScreen", "Last location error: ${exception.message}")
                onLocationUnavailable()
            }
        })
    }

    DisposableEffect(mapView, currentMapOpenKey) {
        var attachedMap: MapLibreMap? = null
        val cameraIdleListener = object : MapLibreMap.OnCameraIdleListener {
            override fun onCameraIdle() {
                val map = attachedMap ?: return
                val canvasState = mapViewModel.drawingCanvasSession.canvasState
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
                bearingBoxCameraPosition = cameraPosition.value
                currentMapOpenKey?.let { mapOpenKey ->
                    mapViewModel.updateCameraForMap(mapOpenKey, syncedCamera)
                }
                if (cameraModeCustom.value == CameraModeCustom.TRACKING &&
                    target.latitude != userLocation.value.latitude
                ) {
                    cameraModeCustom.value = CameraModeCustom.NONE
                }
            }
        }
        val cameraMoveListener = object : MapLibreMap.OnCameraMoveListener {
            override fun onCameraMove() {
                val map = attachedMap ?: return
                bearingBoxCameraPosition = CameraPosition(
                    map.cameraPosition.target,
                    map.cameraPosition.zoom,
                    map.cameraPosition.tilt,
                    map.cameraPosition.bearing
                )
            }
        }
        mapView.getMapAsync { map ->
            attachedMap = map
            mapLibreMap.value = map
            map.addOnCameraIdleListener(cameraIdleListener)
            map.addOnCameraMoveListener(cameraMoveListener)
        }
        onDispose {
            attachedMap?.removeOnCameraIdleListener(cameraIdleListener)
            attachedMap?.removeOnCameraMoveListener(cameraMoveListener)
            if (mapLibreMap.value === attachedMap) {
                mapLibreMap.value = null
            }
        }
    }

    val permissionLauncher = rememberLocationPermissionLauncher(onAccess = {
        resolveCurrentLocationForActiveRegion(
            onResolvedInsideRegion = {
                locationEnabled = true
                setNextCameraMode(
                    cameraModeCustom,
                    cameraMode,
                    cameraPosition,
                    userLocation.value,
                )

                mapView.getMapAsync { map ->
                    Log.d("MapScreen", "Checking Location Cmp Activated")
                    if (map.style == null) return@getMapAsync

                    map.getStyle { style ->
                        val locationComponent = map.locationComponent
                        if (!locationComponent.isLocationComponentActivated) {
                            val options = LocationComponentActivationOptions.builder(
                                thisContext, style
                            ).build()
                            locationComponent.activateLocationComponent(options)
                            Log.d("MapScreen", "Setting Location Cmp Activated")
                        }

                        Log.d("MapScreen", "End Location Cmp Activated")
                        locationComponent.isLocationComponentEnabled = true
                        locationComponent.cameraMode = CameraMode.TRACKING
                    }
                }
            },
            onResolvedOutsideRegion = {
                notifyLocationOutsideRegion()
                resetLocationTrackingState()
            },
            onLocationUnavailable = {
                resetLocationTrackingState()
                Toast.makeText(
                    thisContext,
                    thisContext.getString(R.string.location_unavailable),
                    Toast.LENGTH_SHORT
                ).show()
            },
        )
        Log.i("MapScreen", "Location permission allowed")
    }, onFailed = { Log.w("MapScreen", "Location permission denied") })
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
    val layersSheetState = rememberModalBottomSheetState()
    var showLayersSheet by rememberSaveable { mutableStateOf(false) }
    var isDrawingCanvasVisible by rememberSaveable { mutableStateOf(uiState.mapSessionState.isDrawingCanvasVisible) }
    var displayedSavedRoute by remember { mutableStateOf<DisplayedSavedRoute?>(null) }
    var isDisplayedSavedRouteVisible by rememberSaveable { mutableStateOf(false) }
    var savedRouteSelectionRequestToken by remember { mutableStateOf(0) }

    fun slugifyForRecording(value: String?): String? = value
        ?.trim()
        ?.lowercase()
        ?.replace(Regex("[^a-z0-9_-]+"), "_")
        ?.replace(Regex("_+"), "_")
        ?.trim('_')
        ?.takeIf { it.isNotBlank() }

    fun resolveCurrentRecordingRegionId(): String? = resolveRecordingRegionId(
        onlineRegion = onlineRegion,
        offlineMetadata = offlineMetadata,
        activeRegionId = activeRegionId,
        offlineRegion = offlineRegion,
    )

    fun resolveRecordingPickerRegionLabel(): String? =
        if (onlineRegion != null) {
            activeRegionName ?: onlineRegion?.name ?: resolveCurrentRecordingRegionId()
        } else {
            resolveOfflineRegionDisplayLabel(
                offlineMetadata = offlineMetadata,
                activeRegionId = activeRegionId,
                offlineRegion = offlineRegion,
            ) ?: resolveCurrentRecordingRegionId()
        }

    fun resolveCurrentRecordingRegionMetadata(): RecordingRegionMetadata? {
        val regionName = if (onlineRegion != null) {
            activeRegionName ?: onlineRegion?.name
        } else {
            resolveOfflineRegionDisplayLabel(
                offlineMetadata = offlineMetadata,
                activeRegionId = activeRegionId,
                offlineRegion = offlineRegion,
            )
        }
        val regionId = resolveCurrentRecordingRegionId()
        if (regionName == null && regionId == null) {
            return null
        }
        val bounds = getActiveRegionBounds()?.let { activeBounds ->
            RegionBoundsSnapshot(
                north = activeBounds.latitudeNorth,
                east = activeBounds.longitudeEast,
                south = activeBounds.latitudeSouth,
                west = activeBounds.longitudeWest,
            )
        }
        return RecordingRegionMetadata(
            regionId = regionId,
            regionName = regionName,
            regionSlug = slugifyForRecording(regionName ?: regionId),
            source = if (onlineRegion != null) "online" else "offline",
            mapOpenKey = currentMapOpenKey,
            bounds = bounds,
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
            continuePendingRouteRecordingAction()
        },
        onFailed = {
            pendingRouteRecordingPrimaryAction = null
            routeRecordingSession.pause(
                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                interruptionReason = RouteRecordingInterruptionReason.PERMISSION_LOST,
                interruptionMessageRes = R.string.route_recording_interruption_location_permission_required_to_record,
            )
        },
    )
    val recordingNotificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (!checkLocationPermissions(thisContext)) {
                recordingPermissionLauncher.launch(locationPermissions)
            } else {
                continuePendingRouteRecordingAction()
            }
        } else {
            pendingRouteRecordingPrimaryAction = null
            routeRecordingSession.pause(
                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                interruptionReason = RouteRecordingInterruptionReason.NOTIFICATION_PERMISSION_REQUIRED,
                interruptionMessageRes = R.string.route_recording_interruption_notification_permission_required,
            )
            Toast.makeText(
                thisContext,
                thisContext.getString(R.string.route_recording_notification_permission_required_toast),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val exportGeoJsonDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(DrawingExportFormat.GeoJson.mimeType)
    ) { destinationUri: Uri? ->
        val request = pendingExportRequest
        pendingExportRequest = null
        if (destinationUri == null || request == null || request.format != DrawingExportFormat.GeoJson) {
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val exportResult = runCatching {
                withContext(Dispatchers.IO) {
                    val geoJson = DrawingGeoJsonExporter.buildGeoJson(
                        drawings = request.drawings,
                        metadata = request.metadata,
                        scope = request.scope,
                        selectedDrawingId = request.selectedDrawingId,
                    )
                    DocumentUriIo.writeTextToUri(
                        contentResolver = thisContext.contentResolver,
                        destinationUri = destinationUri,
                        text = geoJson,
                    )
                }
            }

            exportResult.onSuccess {
                Toast.makeText(
                    thisContext,
                    "Exported ${request.fileName}.",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to export GeoJSON.", error)
                Toast.makeText(
                    thisContext,
                    "GeoJSON export failed.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val exportDrawingGpxDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(DrawingExportFormat.Gpx.mimeType)
    ) { destinationUri: Uri? ->
        val request = pendingExportRequest
        pendingExportRequest = null
        if (destinationUri == null || request == null || request.format != DrawingExportFormat.Gpx) {
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val exportResult = runCatching {
                withContext(Dispatchers.IO) {
                    val route = DrawingGpxExporter.buildRoute(
                        drawings = request.drawings,
                        metadata = request.metadata,
                        scope = request.scope,
                        selectedDrawingId = request.selectedDrawingId,
                        routeName = stripOptionalFileExtension(request.fileName, ".gpx"),
                        exportedAtEpochMillis = System.currentTimeMillis(),
                    )
                    DocumentUriIo.writeTextToUri(
                        contentResolver = thisContext.contentResolver,
                        destinationUri = destinationUri,
                        text = routeGpxRepository.serializeRoute(route),
                    )
                }
            }

            exportResult.onSuccess {
                Toast.makeText(
                    thisContext,
                    "Exported ${request.fileName}.",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to export drawing GPX.", error)
                Toast.makeText(
                    thisContext,
                    "GPX export failed.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val exportRecordingDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml")
    ) { destinationUri: Uri? ->
        val request = pendingRecordingExportRequest
        pendingRecordingExportRequest = null
        if (destinationUri == null || request == null) {
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val exportResult = runCatching {
                withContext(Dispatchers.IO) {
                    DocumentUriIo.copyFileToUri(
                        contentResolver = thisContext.contentResolver,
                        sourceFile = request.recording.backingFile,
                        destinationUri = destinationUri,
                    )
                }
            }

            exportResult.onSuccess {
                Toast.makeText(
                    thisContext,
                    "Exported ${request.fileName}.",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to export GPX file.", error)
                Toast.makeText(
                    thisContext,
                    "GPX export failed.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val importDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { sourceUri: Uri? ->
        if (sourceUri == null) {
            return@rememberLauncherForActivityResult
        }

        val userId = currentUserId
        val activeRegionIdSnapshot = activeCanvasRegionId
        if (userId == null || activeRegionIdSnapshot == null) {
            Toast.makeText(
                thisContext,
                "GeoJSON import is unavailable right now.",
                Toast.LENGTH_SHORT,
            ).show()
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val importResult = runCatching {
                withContext(Dispatchers.IO) {
                    DrawingGeoJsonImporter.importFromUri(
                        contentResolver = thisContext.contentResolver,
                        sourceUri = sourceUri,
                    )
                }
            }

            importResult.onSuccess { payload ->
                val savedCanvas = canvasRepository.saveCanvas(
                    userId = userId,
                    regionId = payload.regionId,
                    canvasId = null,
                    name = payload.canvasName,
                    drawings = payload.drawings,
                )
                if (payload.regionId == activeRegionIdSnapshot) {
                    savedCanvases = canvasRepository.loadCanvases(userId, activeRegionIdSnapshot)
                }
                Toast.makeText(
                    thisContext,
                    buildGeoJsonImportToast(
                        payload = payload.copy(canvasName = savedCanvas.name),
                        activeRegionId = activeRegionIdSnapshot,
                    ),
                    Toast.LENGTH_LONG,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to import GeoJSON.", error)
                Toast.makeText(
                    thisContext,
                    error.geoJsonImportMessage(),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val importRecordingDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { sourceUri: Uri? ->
        if (sourceUri == null) {
            return@rememberLauncherForActivityResult
        }

        val activeRegionIdSnapshot = resolveCurrentRecordingRegionId()
        val availableRegionsRoot = uiState.rootNavRegion

        coroutineScope.launch {
            val importResult = runCatching {
                withContext(Dispatchers.IO) {
                    routeGpxRepository.importRouteFromUri(
                        contentResolver = thisContext.contentResolver,
                        sourceUri = sourceUri,
                        availableRegionsRoot = availableRegionsRoot,
                    )
                }
            }

            importResult.onSuccess { result ->
                if (
                    activeRegionIdSnapshot != null &&
                    result.recording.regionMetadata.regionId == activeRegionIdSnapshot
                ) {
                    savedRecordings = withContext(Dispatchers.IO) {
                        routeGpxRepository.listSavedRecordings(activeRegionIdSnapshot)
                    }
                }
                Toast.makeText(
                    thisContext,
                    buildGpxImportToast(
                        result = result,
                        activeRegionId = activeRegionIdSnapshot,
                    ),
                    Toast.LENGTH_LONG,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to import GPX.", error)
                Toast.makeText(
                    thisContext,
                    error.gpxImportMessage(),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    LaunchedEffect(activityState.value, isDrawingCanvasVisible) {
        mapViewModel.updateMapSession { session ->
            session.copy(
                activityState = persistedMapActivityState(activityState.value),
                isDrawingCanvasVisible = isDrawingCanvasVisible,
            )
        }
    }

    LaunchedEffect(recordingSnapshot.status) {
        if (recordingSnapshot.status == RouteRecordingStatus.RECORDING) {
            while (routeRecordingSession.currentState().status == RouteRecordingStatus.RECORDING) {
                recordingClockElapsedRealtime = SystemClock.elapsedRealtime()
                delay(1_000L)
            }
        } else {
            recordingClockElapsedRealtime = SystemClock.elapsedRealtime()
        }
    }

    LaunchedEffect(
        activeRegionId,
        activeRegionName,
        currentMapOpenKey,
        onlineRegion?.id,
        offlineRegion?.id,
    ) {
        routeRecordingSession.updateRegionMetadata(resolveCurrentRecordingRegionMetadata())
    }

    val currentRecordingStatus by rememberUpdatedState(recordingSnapshot.status)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                currentRecordingStatus != RouteRecordingStatus.IDLE &&
                !checkLocationPermissions(thisContext)
            ) {
                routeRecordingSession.pause(
                    nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                    interruptionReason = RouteRecordingInterruptionReason.PERMISSION_LOST,
                    interruptionMessageRes = R.string.route_recording_interruption_location_permission_revoked,
                )
                RouteRecordingServiceController.stop(thisContext)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(mapLibreMap.value, drawingHandleSnapshotRebuildRequest) {
        withFrameNanos { }
        awaitPostedMapViewTask(mapView)
        drawingHandleSnapshot = buildDrawingVisibleHandleSnapshot(
            inputs = drawingHandleSnapshotRebuildRequest.inputs,
            map = mapLibreMap.value,
        )
    }

    LaunchedEffect(baseMapStyles, uiState.mapSessionState.onlineStyleId, onlineRegion?.id) {
        if (onlineRegion == null) {
            onlineStyleState = onlineStyleState.clearRequestedStyle()
            return@LaunchedEffect
        }

        val resolvedOnlineSelection = resolveOnlineStyleSelection(
            baseMapStyles = baseMapStyles.orEmpty(),
            preferredStyleId = uiState.mapSessionState.onlineStyleId,
        )
        onlineStyleState = resolvedOnlineSelection?.let(onlineStyleState::withRequestedStyle)
            ?: onlineStyleState.clearRequestedStyle()
    }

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
        if (displayedSavedRoute != null && !isDisplayedSavedRouteVisible) {
            isDisplayedSavedRouteVisible = true
        }
        isDrawingCanvasVisible = true
        activityState.value = MapActivityState.DRAW
    }

    fun enterRecordSession() {
        routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
        activityState.value = MapActivityState.RECORD
    }

    val recordEntryPermissionLauncher = rememberLocationPermissionLauncher(
        onAccess = {
            resolveCurrentLocationForActiveRegion(
                onResolvedInsideRegion = { enterRecordSession() },
            )
        },
        onFailed = {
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
            recordEntryPermissionLauncher.launch(locationPermissions)
            return
        }
        resolveCurrentLocationForActiveRegion(
            onResolvedInsideRegion = { enterRecordSession() },
        )
    }

    fun startRouteRecording() {
        routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
        pendingRouteRecordingPrimaryAction = "start"
        if (requiresRouteRecordingNotificationPermission() &&
            !hasRouteRecordingNotificationPermission(thisContext)
        ) {
            recordingNotificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!checkLocationPermissions(thisContext)) {
            recordingPermissionLauncher.launch(locationPermissions)
            return
        }
        continuePendingRouteRecordingAction()
    }

    fun resumeRouteRecording() {
        routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
        pendingRouteRecordingPrimaryAction = "resume"
        if (requiresRouteRecordingNotificationPermission() &&
            !hasRouteRecordingNotificationPermission(thisContext)
        ) {
            recordingNotificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!checkLocationPermissions(thisContext)) {
            recordingPermissionLauncher.launch(locationPermissions)
            return
        }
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

    DisposableEffect(activeCanvasRegionId) {
        onDispose {
            cacheCurrentDraft(activeCanvasRegionId)
        }
    }

    LaunchedEffect(onlineRegion?.id, regionNavigationNonce) {
        onlineRegion?.let {
            val nextMapOpenKey = resolveOnlineMapOpenKey(it)
            val savedCamera = mapViewModel.getSavedCameraForMap(nextMapOpenKey)
            if (shouldDiscardWipForRegionOpen(
                    previousMapOpenKey = drawingCanvasSession.lastOpenedMapRegionKey,
                    nextMapOpenKey = nextMapOpenKey,
                )
            ) {
                resetDrawingSessionForRegionOpen(
                    discardCurrentDraft = true,
                )
            }
            drawingCanvasSession.lastOpenedMapRegionKey = nextMapOpenKey
            org.maplibre.android.MapLibre.setConnected(true)
            activeRegionId = it.id
            activeCanvasRegionId = resolveCanvasRegionId(
                onlineRegion = it,
                offlineMetadata = null,
            )
            activeRegionName = it.name
            if (shouldRestoreSavedCamera(
                    previousMapOpenKey = uiState.mapSessionState.lastMapOpenKey,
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
                    bounds = onlineRegion.bounds,
                    cameraPosition = cameraPosition,
                )
            }
            mapViewModel.setLastMapOpenKey(nextMapOpenKey)
        }
    }

    LaunchedEffect(offlineRegion?.id, regionNavigationNonce) {
        offlineRegion?.let {
            val metadataJson = offlineMetadataJson
            val metadata = offlineMetadata ?: OfflineRegionMetadata()
            val nextMapOpenKey = resolveOfflineMapOpenKey(
                offlineRegion = it,
                offlineMetadata = metadata,
            )
            val savedCamera = mapViewModel.getSavedCameraForMap(nextMapOpenKey)
            if (shouldDiscardWipForRegionOpen(
                    previousMapOpenKey = drawingCanvasSession.lastOpenedMapRegionKey,
                    nextMapOpenKey = nextMapOpenKey,
                )
            ) {
                resetDrawingSessionForRegionOpen(
                    discardCurrentDraft = true,
                )
            }
            drawingCanvasSession.lastOpenedMapRegionKey = nextMapOpenKey
            org.maplibre.android.MapLibre.setConnected(false)
            Log.d(
                "MapScreen",
                "Switching to offline region id=${it.id}, styleUrl=${it.definition.styleURL}, bounds=${it.definition.bounds}"
            )
            activeRegionId = metadata.regionId ?: it.id.toString()
            activeCanvasRegionId = resolveCanvasRegionId(
                onlineRegion = null,
                offlineMetadata = metadata,
            )
            activeRegionName = resolveOfflineRegionDisplayLabel(
                offlineMetadata = metadata,
                activeRegionId = activeRegionId,
                offlineRegion = it,
            ) ?: "Offline region"
            offlineStyleState = StyleStateBucket().withRequestedStyle(
                resolveOfflineStyleSelection(
                    styleUri = offlineRegion.definition.styleURL,
                    metadataJson = metadataJson,
                )
            )
            mapView.getMapAsync { map ->
                map.setOfflineRegionDefinition(offlineRegion.definition)
                offlineRegion.definition.bounds?.let {
                    if (shouldRestoreSavedCamera(
                            previousMapOpenKey = uiState.mapSessionState.lastMapOpenKey,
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
                            bounds = it,
                            cameraPosition = cameraPosition,
                        )
                    }
                }
            }
            mapViewModel.setLastMapOpenKey(nextMapOpenKey)
        }
    }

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
        } else if (didRegionChange) {
            if (!shouldSkipDraftRestore) {
                loadDraftForRegion(regionId)
            }
        }
        drawingCanvasSession.loadedCanvasRegionId = regionId
        if (shouldSkipDraftRestore) {
            skipDraftRestoreForNextRegionLoad = false
        }
        if (pendingDiscardedCanvasRegionId == regionId) {
            pendingDiscardedCanvasRegionId = null
        }
    }

    LaunchedEffect(resolveCurrentRecordingRegionId(), regionNavigationNonce) {
        val regionId = resolveCurrentRecordingRegionId()
        savedRouteSelectionRequestToken += 1
        if (displayedSavedRoute?.regionId != regionId) {
            clearDisplayedSavedRoute()
        }
        refreshSavedRecordings(regionId)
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

    LaunchedEffect(activityState.value) {
        if (activityState.value == MapActivityState.DRAW || activityState.value == MapActivityState.RECORD) {
            showLayersSheet = false
            downloadRegionSelection.value.clear()
        }
        if (activityState.value != MapActivityState.DRAW) {
            cacheCurrentDraft()
            drawingCanvasState.cancelActiveStroke()
            drawingCanvasState.clearSelectionState()
        }
    }

    fun updateRenderedLayerGroup(
        groupId: String,
        transform: (LayerGroup) -> LayerGroup,
    ): Map<String, LayerGroup> {
        val currentGroups = when (activeMode) {
            MapMode.ONLINE -> onlineStyleState.layerGroups
            MapMode.OFFLINE -> offlineStyleState.layerGroups
        }
        val currentGroup = currentGroups[groupId] ?: return currentGroups
        val updatedGroup = transform(
            currentGroup.copy(
                layers = currentGroup.layers.toMutableList(),
            )
        )
        val updatedGroups = currentGroups + (groupId to updatedGroup)
        when (activeMode) {
            MapMode.ONLINE -> onlineStyleState = onlineStyleState.copy(layerGroups = updatedGroups)
            MapMode.OFFLINE -> offlineStyleState =
                offlineStyleState.copy(layerGroups = updatedGroups)
        }
        return updatedGroups
    }

    fun persistLayerGroupOverride(
        groupId: String,
        visible: Boolean? = null,
        opacity: Float? = null,
    ) {
        activeLayerOverrideKey?.let { overrideKey ->
            mapViewModel.updateLayerGroupOverride(
                layerOverrideKey = overrideKey,
                groupId = groupId,
                visible = visible,
                opacity = opacity,
            )
        }
    }

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        if (styleBuilder != null) {
            MapLibre(
                modifier = Modifier.fillMaxSize(),
                mapView = mapView,
                styleBuilder = styleBuilder,
                cameraPosition = cameraPosition.value,
                locationRequestProperties = locationRequestProperties.value,
                locationStyling = locationStyling,
                userLocation = userLocation,
                cameraMode = cameraMode,
                renderMode = renderMode.intValue,
                uiSettings = drawUiSettings,
                httpClient = mapViewModel.getHttpClient(),
                onStyleLoaded = { loadedStyle ->
                    val styleUri = runCatching { loadedStyle.uri }
                        .onFailure { exception ->
                            Log.w(
                                MAP_SCREEN_TAG,
                                "Ignoring stale style callback while current request=$currentStyleUri",
                                exception,
                            )
                        }
                        .getOrNull() ?: return@MapLibre

                    if (styleUri != currentStyleUri) {
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Ignoring outdated style callback for $styleUri while current request=$currentStyleUri"
                        )
                        return@MapLibre
                    }

                    val styleJson = runCatching { loadedStyle.json }
                        .onFailure { exception ->
                            Log.w(
                                MAP_SCREEN_TAG,
                                "Failed to read style json for $styleUri; treating callback as stale",
                                exception,
                            )
                        }
                        .getOrNull()

                    Log.d(
                        MAP_SCREEN_TAG,
                        "onStyleLoaded: style.uri=$styleUri, isDefault=${styleUri == DEFAULT_MAP_STYLE}"
                    )
                    var parsedTileSettings = emptyMap<String, TileSource>()
                    var parsedLayerGroups = emptyMap<String, LayerGroup>()
                    if (styleUri != DEFAULT_MAP_STYLE) {
                        runCatching { parseStyleJson(loadedStyle) }
                            .onSuccess { pair ->
                                parsedTileSettings = pair.first
                                parsedLayerGroups = pair.second
                            }
                            .onFailure { exception ->
                                Log.w(
                                    MAP_SCREEN_TAG,
                                    "Failed to parse loaded style for $styleUri; ignoring stale callback",
                                    exception,
                                )
                            }
                    }

                    val resolvedStyleId = when (activeMode) {
                        MapMode.ONLINE -> getStyleIdFromURL(styleUri)
                            ?: onlineStyleState.selectedStyleId

                        MapMode.OFFLINE -> offlineStyleState.selectedStyleId ?: getStyleIdFromURL(
                            styleUri
                        )
                    }
                    val layerOverrideKey = resolveLayerOverrideKey(
                        mapOpenKey = currentMapOpenKey,
                        styleId = resolvedStyleId,
                        styleUri = styleUri,
                    )
                    val mergedLayerGroups = mergeLayerGroupOverrides(
                        parsedLayerGroups = parsedLayerGroups,
                        overrides = mapViewModel.getLayerOverridesForKey(layerOverrideKey),
                    )

                    when (activeMode) {
                        MapMode.ONLINE -> {
                            onlineStyleState = onlineStyleState.withLoadedStyle(
                                styleUri = styleUri,
                                styleJson = styleJson,
                                styleId = resolvedStyleId,
                                parsedTileSettings = parsedTileSettings,
                                parsedLayerGroups = mergedLayerGroups,
                            )
                            if (onlineRegion != null && uiState.mapSessionState.onlineStyleId != resolvedStyleId) {
                                mapViewModel.setOnlineStyleId(resolvedStyleId)
                            }
                        }

                        MapMode.OFFLINE -> {
                            offlineStyleState = offlineStyleState.withLoadedStyle(
                                styleUri = styleUri,
                                styleJson = styleJson,
                                styleId = resolvedStyleId,
                                parsedTileSettings = parsedTileSettings,
                                parsedLayerGroups = mergedLayerGroups,
                            )
                        }
                    }
                    if (mergedLayerGroups.isNotEmpty()) {
                        applyLayerSettings(mergedLayerGroups, mapView)
                    }
                }) {
                if (isDrawingCanvasVisible && activeStyleState.loadedStyleUri == currentStyleUri) {
                    DrawingCanvasOverlay(
                        canvasState = drawingCanvasState,
                        handleSnapshot = drawingHandleSnapshot,
                    )
                }
                if (isDisplayedSavedRouteVisible) {
                    displayedSavedRoute?.let { savedRoute ->
                        RouteRecordingOverlay(points = savedRoute.points)
                    }
                }
                if (activityState.value == MapActivityState.RECORD) {
                    RouteRecordingOverlay(points = recordingSnapshot.points)
                }
                if (onlineRegion != null && activityState.value == MapActivityState.CREATE_REGION) {
                    if (downloadRegionSelection.value.isEmpty()) {
                        val zoom = cameraPosition.value.zoom
                        val center = cameraPosition.value.target
                        downloadRegionSelection.value.vertices.value =
                            createNewPolygon(center!!, zoom!!)
                    }
                    val startZoom by remember {
                        mutableIntStateOf(
                            cameraPosition.value.zoom?.toInt() ?: 10
                        )
                    }
                    DownloadRegionSelector(
                        downloadRegionSelection,
                        startZoom,
                        mapUiPreferences.activeColorPreset.color.toRamaniColorString(),
                        tileSettings,
                        layerGroups,
                        onSave = { selectedTilesets ->
                            val savedDownloadRegion = RegionSelection(downloadRegionSelection.value)
                            val selectedSourceIds = selectedTilesets.map { it.id }
                            Log.d(
                                "MapScreen",
                                "Selected tilesets for offline region: $selectedSourceIds"
                            )
                            val styleIdForOffline = onlineStyleState.selectedStyleId
                                ?: getStyleIdFromURL(onlineStyleState.loadedStyleUri)
                                ?: getStyleIdFromURL(onlineStyleState.requestedStyleUri)
                                ?: error("Online style ID unavailable for offline region ${onlineRegion.id}")
                            val styleUriForOffline = getFilteredStyleURL(
                                styleId = styleIdForOffline,
                                selectedSourceIds = selectedSourceIds,
                            )
                            Log.d(
                                "MapScreen",
                                "Offline region style URI: $styleUriForOffline"
                            )
                            val onlineStyleUriForDefaultRegion =
                                onlineStyleState.selectedStyleId?.let { getStyleURL(it) }
                                    ?: onlineStyleState.loadedStyleUri
                                    ?: onlineStyleState.requestedStyleUri
                                    ?: error("Online style URI unavailable for default region ${onlineRegion.id}")
                            val defaultRegionMinZoom = estimateFirstTileZoomForBounds(
                                map = mapLibreMap.value,
                                bounds = onlineRegion.bounds,
                            )
                            mapViewModel.createOfflineRegion(
                                region = savedDownloadRegion,
                                regionId = onlineRegion.id,
                                sourceRegionName = onlineRegion.name,
                                styleUri = styleUriForOffline,
                                onlineStyleUri = onlineStyleUriForDefaultRegion,
                                sourceRegionBounds = onlineRegion.bounds,
                                defaultRegionMinZoom = defaultRegionMinZoom,
                                styleId = styleIdForOffline,
                                selectedSourceIds = selectedSourceIds
                            )
                        },
                        onDismiss = { activityState.value = MapActivityState.DEFAULT })
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize())
        }
        if (activityState.value == MapActivityState.DRAW && isDrawingCanvasVisible && activeStyleState.loadedStyleUri == currentStyleUri) {
            DrawingGestureOverlay(
                mapView = mapView,
                map = mapLibreMap.value,
                canvasState = drawingCanvasState,
                enabled = true,
            )
        }
        if (activeStyleState.loadedStyleUri == currentStyleUri) {
            VisibleLegendOverlay(visibleSourceLegends = visibleSourceLegends)
        }
        CenterMapTargetIndicator()
        Box(
            modifier = Modifier
                .align(actionDockAlignment)
                .padding(16.dp)
        ) {
            val mapActionDock: @Composable () -> Unit = {
                MapActionDock(
                    dockOnLeft = dockOnLeft,
                    expanded = isActionDockExpanded,
                    canDraw = activeRegionId != null,
                    canRecord = activeRegionId != null,
                    canDownloadRegion = onlineRegion != null,
                    onExpandedChange = { isActionDockExpanded = it },
                    onMainMenuClick = ::navigateBackToMainMenu,
                    onCanvasPickerClick = { openCanvasPicker() },
                    onRecordingsClick = { openRecordingPicker() },
                    onDrawClick = { beginDrawingForActiveRegion() },
                    onRecordClick = { beginRouteRecordingForActiveRegion() },
                    onDownloadRegionClick = {
                        if (onlineRegion != null) {
                            activityState.value = MapActivityState.CREATE_REGION
                        } else {
                            Log.w(
                                "MapScreen",
                                "Download region is only available for online regions"
                            )
                        }
                    },
                    utilityButtons = {
                        val isAnyOverlayVisible = isDrawingCanvasVisible || (
                                displayedSavedRoute != null && isDisplayedSavedRouteVisible
                                )
                        OverlayVisibilityButton(
                            isVisible = isAnyOverlayVisible,
                            onClick = {
                                val nextVisibility = !isAnyOverlayVisible
                                isDrawingCanvasVisible = nextVisibility
                                if (displayedSavedRoute != null) {
                                    isDisplayedSavedRouteVisible = nextVisibility
                                }
                            },
                        )
                        LayerSelectButton(
                            onClick = { showLayersSheet = true }
                        )
                        UserLocationButton(
                            cameraModeCustom = cameraModeCustom.value,
                            onClick = {
                                if (!locationEnabled || !checkLocationPermissions(thisContext)) {
                                    permissionLauncher.launch(locationPermissions)
                                    return@UserLocationButton
                                }

                                if (!isUserLocationInsideActiveRegion(userLocation.value)) {
                                    notifyLocationOutsideRegion()
                                    resetLocationTrackingState()
                                    return@UserLocationButton
                                }
                                setNextCameraMode(
                                    cameraModeCustom,
                                    cameraMode,
                                    cameraPosition,
                                    userLocation.value,
                                )
                            }
                        )
                    },
                )
            }
            val recordingPalette: @Composable () -> Unit = {
                RecordingPalette(
                    snapshot = recordingSnapshot,
                    recordedDurationText = if (recordingSnapshot.hasDraft) {
                        formatRecordedDurationMillis(
                            routeRecordingSession.recordedDurationMillis(
                                recordingClockElapsedRealtime,
                            )
                        )
                    } else {
                        null
                    },
                    onStartOrResume = { startOrResumeRouteRecording() },
                    onPause = { pauseRouteRecording() },
                    onCancel = {
                        if (recordingSnapshot.shouldConfirmCancel) {
                            showRecordingCancelDialog = true
                        } else {
                            discardRecordedRoute()
                        }
                    },
                    onSave = {
                        routeFileName = routeGpxRepository.buildDefaultFileName(
                            exportedAtEpochMillis = System.currentTimeMillis(),
                            regionSlug = recordingSnapshot.regionMetadata?.regionSlug,
                        )
                        showSaveRouteDialog = true
                    },
                    onClose = {
                        exitRouteRecordingMode()
                    },
                )
            }
            val drawingPalette: @Composable (Modifier) -> Unit = { modifier ->
                DrawingPalette(
                    selectedMode = drawingCanvasState.selectedMode,
                    selectedColor = drawingCanvasState.selectedColor,
                    selectedDrawing = selectedDrawingForSheet,
                    hasCanvasContent = drawingCanvasState.hasCanvasContent,
                    canExport = canExportCommittedDrawings(
                        hasCommittedDrawings = drawingCanvasState.hasDrawings,
                        hasActiveStroke = drawingCanvasState.hasActiveStroke,
                    ),
                    canUndo = drawingCanvasState.canUndo,
                    canRedo = drawingCanvasState.canRedo,
                    canCompleteActiveShape = drawingCanvasState.canCompleteActiveShape,
                    canCancelActiveShape = drawingCanvasState.canCancelActiveShape,
                    onModeSelected = drawingCanvasState::setMode,
                    onColorSelected = drawingCanvasState::setColor,
                    onOpenCanvasPicker = { openCanvasPicker() },
                    onSave = {
                        saveCanvasName = drawingCanvasSession.currentCanvasName.orEmpty()
                        showSaveCanvasDialog = true
                    },
                    onExport = {
                        openExportDialog(
                            drawings = drawingCanvasState.snapshotDrawings(),
                            metadata = ExportableCanvasMetadata(
                                regionId = activeCanvasRegionId,
                                canvasName = drawingCanvasSession.currentCanvasName,
                                canvasId = drawingCanvasSession.currentCanvasSourceId,
                                exportedAt = java.time.OffsetDateTime.now().toString(),
                            ),
                            selectedDrawingId = selectedDrawingForSheet?.id,
                            availableScopes = drawingSessionExportScopes(),
                            hasSelectedDrawing = selectedDrawingForSheet != null,
                            hasActiveStroke = drawingCanvasState.hasActiveStroke,
                        )
                    },
                    onUndo = drawingCanvasState::undo,
                    onRedo = drawingCanvasState::redo,
                    onClear = drawingCanvasState::clear,
                    onCancelActiveShape = drawingCanvasState::cancelActiveStroke,
                    onCompleteActiveShape = drawingCanvasState::finishStroke,
                    onDeselectSelectedDrawing = drawingCanvasState::clearSelectionState,
                    onClose = {
                        cacheCurrentDraft()
                        activityState.value = MapActivityState.DEFAULT
                    },
                    modifier = modifier,
                )
            }

            when (activityState.value) {
                MapActivityState.DEFAULT -> mapActionDock()

                MapActivityState.RECORD -> {
                    if (isActionDockExpanded) {
                        mapActionDock()
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            if (dockOnLeft) {
                                mapActionDock()
                                recordingPalette()
                            } else {
                                recordingPalette()
                                mapActionDock()
                            }
                        }
                    }
                }

                MapActivityState.CREATE_REGION -> RegionSelectionFAB(
                    activityState, downloadRegionSelection
                )

                MapActivityState.DRAW -> {
                    if (isActionDockExpanded) {
                        mapActionDock()
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            if (dockOnLeft) {
                                mapActionDock()
                                drawingPalette(Modifier.weight(1f))
                            } else {
                                drawingPalette(Modifier.weight(1f))
                                mapActionDock()
                            }
                        }
                    }
                }
            }
        }
        BearingBox(
            modifier = Modifier
                .padding(
                    top = if (shouldShowConnectionBanner) 36.dp else 8.dp,
                    start = 8.dp,
                    end = 8.dp,
                    bottom = 8.dp
                )
                .align(Alignment.TopCenter),
            compassBearing = compassBearing,
            cameraPosition = bearingBoxCameraPosition,
            userLocation = userLocation.value,
            locationEnabled = locationEnabled,
            currentCanvasName = if (activityState.value == MapActivityState.DRAW) {
                drawingCanvasSession.currentCanvasName ?: "New / unsaved canvas"
            } else {
                null
            },
            expanded = isBearingBoxExpanded,
            onExpandedChange = { isBearingBoxExpanded = !isBearingBoxExpanded },
        )
        if (shouldShowRouteRecordingStatusIndicator(recordingSnapshot)) {
            RouteRecordingStatusIndicator(
                isPaused = recordingSnapshot.status == RouteRecordingStatus.PAUSED,
                onClick = { beginRouteRecordingForActiveRegion() },
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(
                        start = 16.dp,
                        top = if (shouldShowConnectionBanner) 36.dp else 8.dp,
                    )
                    .align(Alignment.TopStart),
            )
        }
        if (shouldShowConnectionBanner) {
            ConnectionStatusBanner(
                translucent = true,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .align(Alignment.TopCenter),
            )
        }

        if (showLayersSheet) {
            val baseMapSelectionEnabled = activeMode == MapMode.ONLINE
            val availableBaseMaps = if (baseMapSelectionEnabled) {
                baseMapStyles.orEmpty()
            } else {
                currentMapStyle?.let(::listOf).orEmpty()
            }
            LayerSelection(
                sheetState = layersSheetState,
                onDismiss = {
                    showLayersSheet = false
                    applyLayerSettings(layerGroups, mapView)
                },
                items = layerGroups.map { groupEntry ->
                    LayerGroupItem(source = groupEntry.value) {
                        val group = groupEntry.value
                        val currentGroup = layerGroups[group.id] ?: group
                        var isExpanded by remember(group.id) { mutableStateOf(false) }
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { isExpanded = !isExpanded }) {
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Expand/Collapse",
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Text(group.label)
                                Spacer(Modifier.weight(1f))
                                Checkbox(
                                    checked = currentGroup.visible,
                                    onCheckedChange = { isVisible ->
                                        val updatedGroups =
                                            updateRenderedLayerGroup(currentGroup.id) {
                                                it.copy(visible = isVisible)
                                            }
                                        persistLayerGroupOverride(
                                            groupId = currentGroup.id,
                                            visible = isVisible,
                                        )
                                        applyLayerSettings(updatedGroups, mapView)
                                    })
                            }
                            if (isExpanded) {
                                Column {
                                    Text("Opacity")
                                    Slider(
                                        value = currentGroup.opacity,
                                        onValueChange = { opacity ->
                                            val updatedGroups =
                                                updateRenderedLayerGroup(currentGroup.id) {
                                                    it.copy(opacity = opacity)
                                                }
                                            persistLayerGroupOverride(
                                                groupId = currentGroup.id,
                                                opacity = opacity,
                                            )
                                            applyLayerSettings(updatedGroups, mapView)
                                        },
                                        valueRange = 0.0f..1.0f,
                                        steps = 20
                                    )
                                }
                            }
                        }
                    }
                },
                baseMaps = availableBaseMaps,
                selectedBaseMap = currentMapStyle,
                baseMapSelectionEnabled = baseMapSelectionEnabled,
                onBaseMapSelected = { newStyle ->
                    if (baseMapSelectionEnabled) {
                        val selection = resolveOnlineStyleSelection(
                            baseMapStyles = baseMapStyles.orEmpty(),
                            preferredStyleId = newStyle.id,
                        )
                        if (selection != null) {
                            onlineStyleState = onlineStyleState.withRequestedStyle(selection)
                            mapViewModel.setOnlineStyleId(selection.styleId)
                        }
                    }
                },
            )
        }
        if (showCanvasPicker) {
            CanvasPickerSheet(
                canvases = savedCanvases,
                currentCanvasId = drawingCanvasSession.currentCanvasSourceId,
                regionName = if (onlineRegion != null) {
                    activeRegionName ?: onlineRegion?.name
                } else {
                    resolveOfflineRegionDisplayLabel(
                        offlineMetadata = offlineMetadata,
                        activeRegionId = activeRegionId,
                        offlineRegion = offlineRegion,
                    )
                },
                hasWipCanvas = activeCanvasRegionId?.let { regionId ->
                    val draft = drawingCanvasSession.wipCanvasesByRegion[regionId]
                    draft?.drawings?.isNotEmpty() == true || draft?.sourceCanvasId != null
                } == true,
                onDismiss = { showCanvasPicker = false },
                onNewCanvas = {
                    val regionId = activeCanvasRegionId
                    if (regionId != null) {
                        drawingCanvasSession.clearActiveCanvas(resetHistory = true)
                        drawingCanvasSession.wipCanvasesByRegion[regionId] = CanvasDraft()
                        showCanvasPicker = false
                        enterDrawSession()
                    }
                },
                onOpenWipCanvas = {
                    val regionId = activeCanvasRegionId
                    if (regionId != null) {
                        loadDraftForRegion(regionId)
                        showCanvasPicker = false
                        enterDrawSession()
                    }
                },
                onCanvasImportRequested = {
                    showCanvasPicker = false
                    importDocumentLauncher.launch(
                        arrayOf(
                            "application/geo+json",
                            "application/json",
                            "*/*",
                        ),
                    )
                },
                onCanvasSelected = { savedCanvas ->
                    val regionId = activeCanvasRegionId
                    if (regionId != null) {
                        drawingCanvasState.loadCanvas(savedCanvas.drawings)
                        drawingCanvasSession.currentCanvasSourceId = savedCanvas.id
                        drawingCanvasSession.currentCanvasName = savedCanvas.name
                        drawingCanvasSession.wipCanvasesByRegion[regionId] = CanvasDraft(
                            sourceCanvasId = savedCanvas.id,
                            name = savedCanvas.name,
                            drawings = savedCanvas.drawings,
                        )
                        showCanvasPicker = false
                        enterDrawSession()
                    }
                },
                onCanvasExportRequested = { savedCanvas ->
                    showCanvasPicker = false
                    openExportDialog(
                        drawings = savedCanvas.drawings,
                        metadata = ExportableCanvasMetadata(
                            regionId = activeCanvasRegionId,
                            canvasName = savedCanvas.name,
                            canvasId = savedCanvas.id,
                            exportedAt = java.time.OffsetDateTime.now().toString(),
                        ),
                        availableScopes = savedCanvasExportScopes(),
                        initialScope = ExportScope.EntireCanvas,
                    )
                },
                onCanvasRenameRequested = { savedCanvas ->
                    pendingCanvasRename = savedCanvas
                    renameCanvasName = savedCanvas.name
                },
                onCanvasDeleteRequested = { savedCanvas ->
                    val regionId = activeCanvasRegionId
                    val userId = currentUserId
                    if (regionId != null && userId != null) {
                        coroutineScope.launch {
                            canvasRepository.deleteCanvas(
                                userId = userId,
                                regionId = regionId,
                                canvasId = savedCanvas.id,
                            )
                            detachDeletedCanvasFromDrafts(
                                regionId = regionId,
                                deletedCanvasId = savedCanvas.id,
                            )
                            refreshSavedCanvases(regionId)
                        }
                    }
                },
            )
        }
        if (showRecordingPicker) {
            RecordingPickerSheet(
                recordings = savedRecordings,
                regionName = resolveRecordingPickerRegionLabel(),
                onDismiss = ::dismissRecordingPicker,
                onRecordingImportRequested = {
                    importRecordingDocumentLauncher.launch(
                        arrayOf(
                            "application/gpx+xml",
                            "application/xml",
                            "text/xml",
                            "*/*",
                        )
                    )
                },
                onRecordingSelected = { savedRecording ->
                    coroutineScope.launch {
                        val selectionRegionId = resolveCurrentRecordingRegionId()
                        val selectionNavigationNonce = regionNavigationNonce
                        val requestToken = savedRouteSelectionRequestToken + 1
                        savedRouteSelectionRequestToken = requestToken
                        val selectionStartElapsed = SystemClock.elapsedRealtime()
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Saved route selection started recordingId=${savedRecording.id} file=${savedRecording.backingFile.absolutePath} requestToken=$requestToken regionId=$selectionRegionId regionNavigationNonce=$selectionNavigationNonce"
                        )
                        val loadedRoute = withContext(Dispatchers.IO) {
                            routeGpxRepository.loadSavedRoute(savedRecording)
                        }
                        val isStaleSelection =
                            requestToken != savedRouteSelectionRequestToken ||
                                    selectionRegionId != resolveCurrentRecordingRegionId() ||
                                    selectionNavigationNonce != regionNavigationNonce ||
                                    !showRecordingPicker
                        if (isStaleSelection) {
                            Log.d(
                                MAP_SCREEN_TAG,
                                "Saved route selection ignored as stale recordingId=${savedRecording.id} requestToken=$requestToken activeRequestToken=$savedRouteSelectionRequestToken"
                            )
                            return@launch
                        }
                        val loadedPoints = loadedRoute?.points.orEmpty()
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Saved route selection parsed recordingId=${savedRecording.id} pointCount=${loadedPoints.size} routeName=${loadedRoute?.name} elapsedMs=${SystemClock.elapsedRealtime() - selectionStartElapsed}"
                        )
                        if (loadedPoints.isEmpty()) {
                            Log.e(
                                MAP_SCREEN_TAG,
                                "Saved route load failed or returned no points for recordingId=${savedRecording.id} file=${savedRecording.backingFile.absolutePath}"
                            )
                            Toast.makeText(
                                thisContext,
                                "Could not load route.",
                                Toast.LENGTH_SHORT,
                            ).show()
                            return@launch
                        }
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Saved route selection applying overlay recordingId=${savedRecording.id}"
                        )
                        displayedSavedRoute = DisplayedSavedRoute(
                            recordingId = savedRecording.id,
                            regionId = savedRecording.regionMetadata.regionId,
                            name = loadedRoute?.name ?: savedRecording.name,
                            points = loadedPoints,
                        )
                        isDisplayedSavedRouteVisible = true
                        showRecordingPicker = false
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Saved route selection centering map recordingId=${savedRecording.id}"
                        )
                        centerMapOnRecordedRoute(
                            mapView = mapView,
                            routePoints = loadedPoints,
                            cameraPosition = cameraPosition,
                        )
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Saved route selection finished recordingId=${savedRecording.id} totalElapsedMs=${SystemClock.elapsedRealtime() - selectionStartElapsed}"
                        )
                    }
                },
                onRecordingExportRequested = { savedRecording ->
                    val suggestedFileName = savedRecording.backingFile.name
                        .takeIf { it.isNotBlank() }
                        ?: "${savedRecording.name}.gpx"
                    pendingRecordingExportRequest = PendingRecordingExportRequest(
                        recording = savedRecording,
                        fileName = suggestedFileName,
                    )
                    exportRecordingDocumentLauncher.launch(suggestedFileName)
                },
                onRecordingRenameRequested = { savedRecording ->
                    pendingRecordingRename = savedRecording
                    renameRouteFileName = savedRecording.backingFile.nameWithoutExtension
                },
                onRecordingDeleteRequested = { savedRecording ->
                    val regionId = resolveCurrentRecordingRegionId()
                    if (regionId != null) {
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) {
                                routeGpxRepository.deleteSavedRecording(savedRecording)
                            }
                            refreshSavedRecordings(regionId)
                        }
                    }
                },
            )
        }
        pendingCanvasRename?.let { savedCanvas ->
            CanvasRenameDialog(
                canvasName = renameCanvasName,
                onCanvasNameChange = { renameCanvasName = it },
                onDismiss = {
                    pendingCanvasRename = null
                    renameCanvasName = ""
                },
                onConfirm = {
                    val regionId = activeCanvasRegionId
                    val userId = currentUserId
                    val requestedName = renameCanvasName.trim()
                    if (regionId != null && userId != null && requestedName.isNotEmpty()) {
                        coroutineScope.launch {
                            val renamedCanvas = canvasRepository.saveCanvas(
                                userId = userId,
                                regionId = regionId,
                                canvasId = savedCanvas.id,
                                name = requestedName,
                                drawings = savedCanvas.drawings,
                            )
                            applyRenamedCanvasToDrafts(
                                regionId = regionId,
                                renamedCanvas = renamedCanvas,
                            )
                            refreshSavedCanvases(regionId)
                            pendingCanvasRename = null
                            renameCanvasName = ""
                        }
                    }
                },
            )
        }
        if (showSaveCanvasDialog) {
            CanvasSaveDialog(
                canvasName = saveCanvasName,
                onCanvasNameChange = { saveCanvasName = it },
                onDismiss = { showSaveCanvasDialog = false },
                onConfirm = {
                    val regionId = activeCanvasRegionId
                    val userId = currentUserId
                    val requestedName = saveCanvasName.trim()
                    if (regionId != null && userId != null && requestedName.isNotEmpty()) {
                        val drawingsToSave = drawingCanvasState.snapshotDrawings()
                        coroutineScope.launch {
                            val savedCanvas = canvasRepository.saveCanvas(
                                userId = userId,
                                regionId = regionId,
                                canvasId = resolveCanvasIdForSave(
                                    currentCanvasId = drawingCanvasSession.currentCanvasSourceId,
                                    currentCanvasName = drawingCanvasSession.currentCanvasName,
                                    requestedName = requestedName,
                                ),
                                name = requestedName,
                                drawings = drawingsToSave,
                            )
                            drawingCanvasSession.currentCanvasSourceId = savedCanvas.id
                            drawingCanvasSession.currentCanvasName = savedCanvas.name
                            drawingCanvasSession.wipCanvasesByRegion[regionId] =
                                snapshotCurrentDraft(
                                    sourceCanvasId = savedCanvas.id,
                                    name = savedCanvas.name,
                                )
                            refreshSavedCanvases(regionId)
                            showSaveCanvasDialog = false
                        }
                    }
                },
            )
        }
        pendingRecordingRename?.let { savedRecording ->
            RecordingRenameDialog(
                routeFileName = renameRouteFileName,
                onRouteFileNameChange = { renameRouteFileName = it },
                onDismiss = {
                    pendingRecordingRename = null
                    renameRouteFileName = ""
                },
                onConfirm = {
                    val regionId = resolveCurrentRecordingRegionId()
                    val requestedFileName = renameRouteFileName.trim()
                    if (regionId != null && requestedFileName.isNotEmpty()) {
                        coroutineScope.launch {
                            val renamedRecording = withContext(Dispatchers.IO) {
                                routeGpxRepository.renameSavedRecording(
                                    recording = savedRecording,
                                    requestedName = requestedFileName,
                                )
                            }
                            if (displayedSavedRoute?.recordingId == savedRecording.id) {
                                displayedSavedRoute = displayedSavedRoute?.copy(
                                    recordingId = renamedRecording.id,
                                    regionId = renamedRecording.regionMetadata.regionId,
                                    name = renamedRecording.name,
                                )
                            }
                            refreshSavedRecordings(regionId)
                            pendingRecordingRename = null
                            renameRouteFileName = ""
                        }
                    }
                },
            )
        }
        if (showSaveRouteDialog) {
            RecordingSaveDialog(
                routeFileName = routeFileName,
                onRouteFileNameChange = { routeFileName = it },
                onDismiss = { showSaveRouteDialog = false },
                onConfirm = {
                    val requestedFileName = routeFileName.trim()
                    val currentSnapshot = routeRecordingSession.currentState()
                    if (!canConfirmSaveRecordedRoute(currentSnapshot, requestedFileName)) {
                        Toast.makeText(
                            thisContext,
                            thisContext.getString(R.string.route_recording_pause_before_saving),
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        coroutineScope.launch {
                            val sanitizedFileName =
                                routeGpxRepository.sanitizeRouteFileName(requestedFileName)
                            val saveResult = runCatching {
                                withContext(Dispatchers.IO) {
                                    routeGpxRepository.saveRoute(
                                        route = routeRecordingSession.snapshotRoute(
                                            name = stripOptionalFileExtension(
                                                sanitizedFileName,
                                                ".gpx",
                                            ),
                                            exportedAtEpochMillis = System.currentTimeMillis(),
                                            nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                                        ),
                                        requestedFileName = requestedFileName,
                                    )
                                }
                            }
                            saveResult.onSuccess { savedFile ->
                                refreshSavedRecordings(resolveCurrentRecordingRegionId())
                                Toast.makeText(
                                    thisContext,
                                    thisContext.getString(
                                        R.string.route_recording_save_success,
                                        savedFile.name,
                                    ),
                                    Toast.LENGTH_SHORT,
                                ).show()
                                applyRouteRecordingExit(RouteRecordingExitTrigger.SAVE_SUCCESS)
                            }.onFailure { error ->
                                Log.e(MAP_SCREEN_TAG, "Failed to export GPX.", error)
                                Toast.makeText(
                                    thisContext,
                                    thisContext.getString(R.string.route_recording_save_failed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                },
            )
        }
        if (showRecordingCancelDialog) {
            RecordingCancelDialog(
                onDismiss = { showRecordingCancelDialog = false },
                onConfirm = { discardRecordedRoute() },
            )
        }
        val exportDialogContextValue = exportDialogContext
        if (exportDialogContextValue != null) {
            val canExportSelectedDrawingAsGpx =
                exportDialogContextValue.selectedDrawingSupportsGpx &&
                        exportScope == ExportScope.SelectedDrawing
            CanvasExportDialog(
                exportScope = exportScope,
                availableScopes = exportDialogContextValue.availableScopes,
                hasSelectedDrawing = exportDialogContextValue.hasSelectedDrawing,
                showFormatOptions = canExportSelectedDrawingAsGpx,
                hasActiveStroke = exportDialogContextValue.hasActiveStroke,
                exportFormat = exportFormat,
                exportFileName = exportFileName,
                onExportScopeChange = { nextScope ->
                    if (nextScope in exportDialogContextValue.availableScopes) {
                        exportScope = nextScope
                        if (nextScope != ExportScope.SelectedDrawing) {
                            exportFormat = DrawingExportFormat.GeoJson
                        }
                        exportFileName = stripDrawingExportFileExtension(
                            buildDrawingExportFileName(
                                regionId = exportDialogContextValue.metadata.regionId,
                                canvasName = exportDialogContextValue.metadata.canvasName,
                                selectedDrawingId = exportDialogContextValue.selectedDrawingId,
                                scope = nextScope,
                                format = exportFormat,
                            )
                        )
                    }
                },
                onExportFormatChange = { nextFormat ->
                    exportFormat = nextFormat
                },
                onExportFileNameChange = { exportFileName = stripDrawingExportFileExtension(it) },
                onDismiss = { exportDialogContext = null },
                onConfirm = {
                    val requestFileName = exportFileName.trim()
                    if (requestFileName.isNotEmpty()) {
                        val resolvedFileName = normalizeDrawingExportFileName(
                            fileName = requestFileName,
                            format = exportFormat,
                        )
                        pendingExportRequest = PendingDrawingExportRequest(
                            drawings = exportDialogContextValue.drawings,
                            metadata = exportDialogContextValue.metadata.copy(
                                exportedAt = java.time.OffsetDateTime.now().toString(),
                            ),
                            format = exportFormat,
                            scope = exportScope,
                            selectedDrawingId = exportDialogContextValue.selectedDrawingId,
                            fileName = resolvedFileName,
                        )
                        exportDialogContext = null
                        when (exportFormat) {
                            DrawingExportFormat.GeoJson -> exportGeoJsonDocumentLauncher.launch(
                                resolvedFileName
                            )

                            DrawingExportFormat.Gpx -> exportDrawingGpxDocumentLauncher.launch(
                                resolvedFileName
                            )
                        }
                    }
                },
            )
        }
    }
}
