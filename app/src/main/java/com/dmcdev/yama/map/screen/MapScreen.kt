package com.dmcdev.yama.map.screen

import android.annotation.SuppressLint
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.dmcdev.yama.MapStyle
import com.dmcdev.yama.MapViewModel
import com.dmcdev.yama.auth.User
import com.dmcdev.yama.cloud.PendingTransientMapOpenRequest
import com.dmcdev.yama.draw.DrawingExportFormat
import com.dmcdev.yama.draw.ExportScope
import com.dmcdev.yama.draw.ExportableCanvasMetadata
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.cloud.CanvasPublishController
import com.dmcdev.yama.draw.cloud.GeoJsonSharingCloudDataSource
import com.dmcdev.yama.draw.cloud.GeoJsonSyncCoordinator
import com.dmcdev.yama.files.ExternalFileOpenRequest
import com.dmcdev.yama.library.PendingLibraryMapOpenRequest
import com.dmcdev.yama.map.featureTypel.MapActivityState
import com.dmcdev.yama.map.featureTypel.MapUiPreferences
import com.dmcdev.yama.map.location.notifyLocationOutsideRegion
import com.dmcdev.yama.map.screen.route.OfflineSavedRouteCandidate
import com.dmcdev.yama.map.screen.route.RouteDisplayPayload
import com.dmcdev.yama.map.screen.route.SavedRouteDisplaySelectionCallbacks
import com.dmcdev.yama.map.screen.route.SavedRouteDisplaySelectionState
import com.dmcdev.yama.map.screen.route.clearDisplayedSavedRoute
import com.dmcdev.yama.map.screen.route.dismissRecordingPicker
import com.dmcdev.yama.map.screen.route.rememberMapRouteDisplayState
import com.dmcdev.yama.map.screen.route.showRoute
import com.dmcdev.yama.map.screen.route.stopLineTracking
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.cloud.ActivityCloudSyncCoordinator
import com.dmcdev.yama.utils.rememberLocationPermissionLauncher
import kotlinx.coroutines.launch
import org.maplibre.android.offline.OfflineRegion

internal data class PendingDrawingExportRequest(
    val drawings: List<MapDrawing>,
    val metadata: ExportableCanvasMetadata,
    val format: DrawingExportFormat,
    val scope: ExportScope,
    val selectedDrawingId: String?,
    val fileName: String,
)

internal data class PendingRecordingExportRequest(
    val recording: SavedRouteRecording,
    val fileName: String,
)

internal enum class PendingInfoDismissTarget {
    Canvas,
    Recording,
}

internal data class ExportDialogContext(
    val drawings: List<MapDrawing>,
    val metadata: ExportableCanvasMetadata,
    val selectedDrawingId: String?,
    val availableScopes: List<ExportScope>,
    val hasSelectedDrawing: Boolean,
    val selectedDrawingSupportsGpx: Boolean,
    val hasActiveStroke: Boolean,
)

@SuppressLint("MissingPermission")
@Composable
internal fun MapScreen(
    mapViewModel: MapViewModel,
    geoJsonSyncCoordinator: GeoJsonSyncCoordinator,
    sharingDataSource: GeoJsonSharingCloudDataSource,
    canvasPublishController: CanvasPublishController,
    routeGpxRepository: RouteGpxRepository,
    activityCloudSyncCoordinator: ActivityCloudSyncCoordinator,
    onlineRegion: NavRegion?,
    offlineRegion: OfflineRegion?,
    baseMapStyles: List<MapStyle>?,
    hasServerConnectionIssue: Boolean,
    regionNavigationNonce: Int,
    user: User?,
    onBackToMainMenu: () -> Unit,
    modifier: Modifier = Modifier,
    backNavigationEnabled: Boolean = true,
    mapUiPreferences: MapUiPreferences = MapUiPreferences(),
    pendingExternalFileOpenRequest: ExternalFileOpenRequest? = null,
    pendingLibraryMapOpenRequest: PendingLibraryMapOpenRequest? = null,
    pendingTransientMapOpenRequest: PendingTransientMapOpenRequest? = null,
    onPendingExternalFileOpenRequestSucceeded: () -> Unit = {},
    onPendingExternalFileOpenRequestConsumed: (String) -> Unit = {},
    onPendingLibraryMapOpenRequestConsumed: (Int) -> Unit = {},
    onPendingTransientMapOpenRequestConsumed: (Int) -> Unit = {},
    onLockedLayerClick: (com.dmcdev.yama.LayerGroup) -> Unit = {},
    canSyncActivities: Boolean = false,
    onActivitySyncLocked: () -> Unit = {},
    profileAvatarUrlForPath: (String?) -> String? = { null },
) {
    val env = rememberMapScreenEnvironment(
        mapViewModel = mapViewModel,
        user = user,
        routeGpxRepository = routeGpxRepository,
    )
    val routeDisplay = rememberMapRouteDisplayState()
    val runtime = rememberMapScreenRuntimeState(
        mapViewModel = mapViewModel,
        env = env,
        onlineRegion = onlineRegion,
        offlineRegion = offlineRegion,
        baseMapStyles = baseMapStyles,
        hasServerConnectionIssue = hasServerConnectionIssue,
        mapUiPreferences = mapUiPreferences,
    )
    val ui = rememberMapScreenUiState(env, routeDisplay)
    val syncChangeToken by geoJsonSyncCoordinator.changeToken.collectAsState()

    LaunchedEffect(geoJsonSyncCoordinator, env.drawingCanvasSession) {
        geoJsonSyncCoordinator.shareLinkAccessLostEvents.collect { event ->
            if (event.wasActive) {
                ui.isDrawingCanvasVisible.value = false
                ui.activityState.value = MapActivityState.DEFAULT
                Toast.makeText(
                    env.context,
                    "This share link has expired or been revoked.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val resolveCurrentRecordingRegionId = {
        resolveCurrentRecordingRegionId(
            onlineRegion = onlineRegion,
            offlineMetadata = runtime.offlineMetadata,
            activeRegionId = ui.activeRegionId.value,
            offlineRegion = offlineRegion,
        )
    }
    val resolveRecordingPickerRegionLabel = {
        resolveMapScreenRecordingPickerRegionLabel(
            onlineRegion = onlineRegion,
            activeRegionName = ui.activeRegionName.value,
            activeRegionId = ui.activeRegionId.value,
            offlineMetadata = runtime.offlineMetadata,
            offlineRegion = offlineRegion,
        )
    }
    val resolveCurrentRecordingRegionMetadata = {
        resolveMapScreenCurrentRecordingRegionMetadata(
            onlineRegion = onlineRegion,
            offlineMetadata = runtime.offlineMetadata,
            activeRegionId = ui.activeRegionId.value,
            activeRegionName = ui.activeRegionName.value,
            offlineRegion = offlineRegion,
            currentMapOpenKey = runtime.currentMapOpenKey,
            activeRegionBounds = { runtime.activeRegionBounds },
        )
    }
    val continuePendingRouteRecordingAction = {
        continuePendingRouteRecordingAction(
            context = env.context,
            routeRecordingSession = env.routeRecordingSession,
            resolveCurrentRecordingRegionMetadata = resolveCurrentRecordingRegionMetadata,
            getPendingRouteRecordingPrimaryAction = {
                ui.pendingRouteRecordingPrimaryAction.value
            },
            setPendingRouteRecordingPrimaryAction = {
                ui.pendingRouteRecordingPrimaryAction.value = it
            },
        )
    }
    val enterRecordSession = {
        enterRecordSession(
            routeRecordingSession = env.routeRecordingSession,
            resolveCurrentRecordingRegionMetadata = resolveCurrentRecordingRegionMetadata,
            setActivityState = { ui.activityState.value = it },
        )
    }
    val permissionLauncher = rememberLocationPermissionLauncher(
        onAccess = {
            runtime.locationController.syncLocationPermissionState(true)
            runtime.locationController.requestPendingLocationTracking()
        },
        onFailed = {
            runtime.locationController.syncLocationPermissionState(false)
        },
    )
    val recordingPermissionLauncher = rememberLocationPermissionLauncher(
        onAccess = {
            onRecordingPermissionGranted(
                setHasLocationPermission = { runtime.hasLocationPermission.value = it },
                continuePendingRouteRecordingAction = continuePendingRouteRecordingAction,
            )
        },
        onFailed = {
            onRecordingPermissionDenied(
                routeRecordingSession = env.routeRecordingSession,
                setHasLocationPermission = { runtime.hasLocationPermission.value = it },
                setPendingRouteRecordingPrimaryAction = {
                    ui.pendingRouteRecordingPrimaryAction.value = it
                },
            )
        },
    )
    val recordEntryPermissionLauncher = rememberLocationPermissionLauncher(
        onAccess = {
            runtime.hasLocationPermission.value = true
            runtime.locationController.resolveCurrentLocationForTracking(
                onResolvedInsideRegion = enterRecordSession,
                onResolvedOutsideRegion = { notifyLocationOutsideRegion(env.context) },
                onLocationUnavailable = {
                    runtime.locationController.notifyLocationUnavailableOnce()
                },
            )
        },
        onFailed = {
            runtime.hasLocationPermission.value = false
        },
    )

    fun showRouteOnMap(payload: RouteDisplayPayload) {
        showRoute(
            routeDisplayState = routeDisplay,
            payload = payload,
            requestGeometryCamera = runtime::enqueueGeometryCameraRequest,
        )
    }

    val savedRouteSelectionState = remember(
        runtime.activeMode,
        offlineRegion?.id,
        offlineRegion?.definition?.bounds,
        runtime.offlineMetadata?.sourceRegionId,
        env.uiState.offlineRegions,
    ) {
        SavedRouteDisplaySelectionState(
            mapMode = runtime.activeMode,
            currentOfflineRegionId = offlineRegion?.id,
            currentOfflineRegionBounds = offlineRegion?.definition?.bounds,
            currentOfflineSourceRegionId = runtime.offlineMetadata?.sourceRegionId,
            offlineRouteCandidates = env.uiState.offlineRegions.map { region ->
                OfflineSavedRouteCandidate(
                    offlineRegionId = region.offlineRegion.id,
                    bounds = region.bounds,
                    sourceRegionId = region.sourceRegionId,
                )
            },
        )
    }

    val activityLaunchers = rememberMapScreenActivityLaunchers(
        context = env.context,
        routeGpxRepository = env.routeGpxRepository,
        canvasRepository = env.canvasRepository,
        currentUserId = env.currentUserId,
        activeCanvasRegionId = ui.activeCanvasRegionId.value,
        rootNavRegion = env.uiState.rootNavRegion,
        planRegionResolver = mapViewModel.makePlanRegionResolver(),
        consumePendingExportRequest = {
            ui.pendingExportRequest.value.also { ui.pendingExportRequest.value = null }
        },
        consumePendingRecordingExportRequest = {
            ui.pendingRecordingExportRequest.value.also {
                ui.pendingRecordingExportRequest.value = null
            }
        },
        resolveCurrentRecordingRegionId = resolveCurrentRecordingRegionId,
        continuePendingRouteRecordingAction = continuePendingRouteRecordingAction,
        launchRecordingPermissionRequest = {
            recordingPermissionLauncher.launch(com.dmcdev.yama.utils.locationPermissions)
        },
        onCanvasImportSavedCanvasesLoaded = { ui.savedCanvases.value = it },
        onRecordingImportSavedRecordingsLoaded = { recordings ->
            ui.savedRecordings.value = recordings
            env.currentUserId?.let { userId ->
                env.coroutineScope.launch {
                    recordings.forEach {
                        activityCloudSyncCoordinator.onLocalRecordingSaved(
                            userId,
                            it
                        )
                    }
                }
            }
        },
        pendingExternalFileOpenRequest = pendingExternalFileOpenRequest,
        onPendingExternalFileOpenRequestSucceeded = onPendingExternalFileOpenRequestSucceeded,
        onPendingExternalFileOpenRequestConsumed = onPendingExternalFileOpenRequestConsumed,
        onExternalGeoJsonImported = { result ->
            onExternalGeoJsonImported(
                context = env.context,
                mapViewModel = mapViewModel,
                activeCanvasRegionId = ui.activeCanvasRegionId.value,
                result = result,
            )
        },
        onExternalGpxImported = { result ->
            onExternalGpxImported(
                context = env.context,
                mapViewModel = mapViewModel,
                offlineRegion = offlineRegion,
                routeDisplayState = routeDisplay,
                showRoute = ::showRouteOnMap,
                result = result,
            )
        },
    )
    val drawingCallbacks = remember(env, ui) {
        MapScreenDrawingCallbacks(
            cacheCurrentDraft = { regionId ->
                cacheCurrentDraft(
                    drawingCanvasSession = env.drawingCanvasSession,
                    regionId = regionId ?: ui.activeCanvasRegionId.value,
                )
            },
            snapshotCurrentDraft = { sourceCanvasId, name ->
                snapshotCurrentDraft(
                    drawingCanvasSession = env.drawingCanvasSession,
                    sourceCanvasId = sourceCanvasId,
                    name = name,
                )
            },
            loadDraftForRegion = { regionId ->
                loadDraftForRegion(
                    drawingCanvasSession = env.drawingCanvasSession,
                    regionId = regionId,
                    clearTrackedLine = { stopLineTracking(routeDisplay) },
                )
            },
            requestCanvasCloseIfDirty = { continueClose ->
                requestCanvasCloseIfDirty(
                    drawingCanvasSession = env.drawingCanvasSession,
                    savedCanvases = ui.savedCanvases.value,
                    setPendingCanvasCloseAction = {
                        ui.pendingCanvasCloseAction.value = it
                    },
                    setShowUnsavedCanvasChangesDialog = {
                        ui.showUnsavedCanvasChangesDialog.value = it
                    },
                    continueClose = continueClose,
                )
            },
            continuePendingCanvasClose = {
                continuePendingCanvasClose(
                    pendingCanvasCloseAction = ui.pendingCanvasCloseAction.value,
                    setPendingCanvasCloseAction = {
                        ui.pendingCanvasCloseAction.value = it
                    },
                    setShowUnsavedCanvasChangesDialog = {
                        ui.showUnsavedCanvasChangesDialog.value = it
                    },
                )
            },
            cancelPendingCanvasClose = {
                cancelPendingCanvasClose(
                    setPendingCanvasCloseAction = {
                        ui.pendingCanvasCloseAction.value = it
                    },
                    setShowUnsavedCanvasChangesDialog = {
                        ui.showUnsavedCanvasChangesDialog.value = it
                    },
                )
            },
            clearTrackedLine = { stopLineTracking(routeDisplay) },
            enterDrawSession = {
                enterDrawSession(
                    setDrawingCanvasVisible = { ui.isDrawingCanvasVisible.value = it },
                    setActivityState = { ui.activityState.value = it },
                )
            },
            beginDrawingForActiveRegion = {
                beginPlanningForActiveRegion(
                    drawingCanvasSession = env.drawingCanvasSession,
                    savedCanvases = ui.savedCanvases.value,
                    activeCanvasRegionId = ui.activeCanvasRegionId.value,
                    requestCanvasCloseIfDirty = { continueClose ->
                        requestCanvasCloseIfDirty(
                            drawingCanvasSession = env.drawingCanvasSession,
                            savedCanvases = ui.savedCanvases.value,
                            setPendingCanvasCloseAction = {
                                ui.pendingCanvasCloseAction.value = it
                            },
                            setShowUnsavedCanvasChangesDialog = {
                                ui.showUnsavedCanvasChangesDialog.value = it
                            },
                            continueClose = continueClose,
                        )
                    },
                    clearTrackedLine = { stopLineTracking(routeDisplay) },
                    setDrawingCanvasVisible = { ui.isDrawingCanvasVisible.value = it },
                    setActivityState = { ui.activityState.value = it },
                    onBlankCanvasStarted = {
                        Toast.makeText(env.context, "New plan started", Toast.LENGTH_SHORT).show()
                    },
                )
            },
            resetDrawingSessionForRegionOpen = { discardCurrentDraft ->
                resetDrawingSessionForRegionOpen(
                    drawingCanvasSession = env.drawingCanvasSession,
                    drawingCanvasState = env.drawingCanvasState,
                    clearTrackedLine = { stopLineTracking(routeDisplay) },
                    discardCurrentDraft = discardCurrentDraft,
                    uiDrawingCanvasVisible = env.uiState.mapSessionState.isDrawingCanvasVisible,
                    setActivityState = { ui.activityState.value = it },
                    setDrawingCanvasVisible = { ui.isDrawingCanvasVisible.value = it },
                    setPendingDiscardedCanvasRegionId = {
                        ui.pendingDiscardedCanvasRegionId.value = it
                    },
                    setShowCanvasPicker = { ui.showCanvasPicker.value = it },
                    dismissRecordingPicker = {
                        dismissRecordingPicker(
                            routeDisplayState = routeDisplay,
                            setShowRecordingPicker = { ui.showRecordingPicker.value = it },
                        )
                    },
                    setShowSaveCanvasDialog = { ui.showSaveCanvasDialog.value = it },
                    setExportDialogContext = { ui.exportDialogContext.value = it },
                    clearPendingExportRequest = { ui.pendingExportRequest.value = null },
                    clearPendingRecordingExportRequest = {
                        ui.pendingRecordingExportRequest.value = null
                    },
                    setSkipDraftRestoreForNextRegionLoad = {
                        ui.skipDraftRestoreForNextRegionLoad.value = it
                    },
                )
            },
            openCanvasPicker = {
                openCanvasPicker(
                    drawingCanvasSession = env.drawingCanvasSession,
                    activeCanvasRegionId = ui.activeCanvasRegionId.value,
                    activityState = ui.activityState.value,
                    setShowCanvasPicker = { ui.showCanvasPicker.value = it },
                )
            },
            openCanvasInfoEditor = {
                openCurrentCanvasInfoEditor(
                    drawingCanvasSession = env.drawingCanvasSession,
                    savedCanvases = ui.savedCanvases.value,
                    setCanvasInfoEditor = { ui.updateCanvasInfoEditorSession(it) },
                    setCanvasInfoTitle = { ui.canvasInfoTitle.value = it },
                    setCanvasInfoNotes = { ui.canvasInfoNotes.value = it },
                    isDraftEditable = ui.activityState.value == MapActivityState.DRAW,
                )
            },
            openExportDialog = { drawings,
                                 metadata,
                                 selectedDrawingId,
                                 availableScopes,
                                 hasSelectedDrawing,
                                 hasActiveStroke,
                                 initialScope ->
                openDrawingExportDialog(
                    drawings = drawings,
                    metadata = metadata,
                    setExportDialogContext = { ui.exportDialogContext.value = it },
                    setExportFormat = { ui.exportFormat.value = it },
                    setExportScope = { ui.exportScope.value = it },
                    setExportFileName = { ui.exportFileName.value = it },
                    selectedDrawingId = selectedDrawingId,
                    availableScopes = availableScopes,
                    hasSelectedDrawing = hasSelectedDrawing,
                    hasActiveStroke = hasActiveStroke,
                    initialScope = initialScope,
                )
            },
            detachDeletedCanvasFromDrafts = { regionId, deletedCanvasId ->
                detachDeletedCanvasFromDrafts(
                    drawingCanvasSession = env.drawingCanvasSession,
                    activeCanvasRegionId = ui.activeCanvasRegionId.value,
                    regionId = regionId,
                    deletedCanvasId = deletedCanvasId,
                )
            },
            syncSavedCanvasToDrafts = { regionId, savedCanvas ->
                syncSavedCanvasToDrafts(
                    drawingCanvasSession = env.drawingCanvasSession,
                    activeCanvasRegionId = ui.activeCanvasRegionId.value,
                    regionId = regionId,
                    savedCanvas = savedCanvas,
                )
            },
            refreshSavedCanvases = { regionId ->
                refreshSavedCanvases(
                    canvasRepository = env.canvasRepository,
                    currentUserId = env.currentUserId,
                    regionId = regionId,
                    setSavedCanvases = { ui.savedCanvases.value = it },
                )
            },
        )
    }
    val routeCallbacks = remember(mapViewModel, env, runtime, ui, offlineRegion) {
        MapScreenRouteCallbacks(
            clearDisplayedSavedRoute = {
                clearDisplayedSavedRoute(routeDisplay)
            },
            showRoute = ::showRouteOnMap,
            dismissRecordingPicker = {
                dismissRecordingPicker(
                    routeDisplayState = routeDisplay,
                    setShowRecordingPicker = { ui.showRecordingPicker.value = it },
                )
            },
            openRecordingPicker = {
                openRecordingPicker(
                    recordingRegionId = resolveCurrentRecordingRegionId(),
                    setShowRecordingPicker = { ui.showRecordingPicker.value = it },
                )
            },
            refreshSavedRecordings = { regionId ->
                refreshMapScreenSavedRecordings(
                    routeGpxRepository = env.routeGpxRepository,
                    currentUserId = env.currentUserId,
                    regionId = regionId,
                    setSavedRecordings = { ui.savedRecordings.value = it },
                    getDisplayedSavedRoute = { routeDisplay.displayedSavedRoute.value },
                    clearDisplayedSavedRoute = {
                        clearDisplayedSavedRoute(routeDisplay)
                    },
                )
            },
            handleLocationButtonClick = {
                handleLocationButtonClick(
                    locationController = runtime.locationController,
                    requestLocationPermission = {
                        permissionLauncher.launch(com.dmcdev.yama.utils.locationPermissions)
                    },
                )
            },
            onExternalGeoJsonImported = { result ->
                onExternalGeoJsonImported(
                    context = env.context,
                    mapViewModel = mapViewModel,
                    activeCanvasRegionId = ui.activeCanvasRegionId.value,
                    result = result,
                )
            },
            onExternalGpxImported = { result ->
                onExternalGpxImported(
                    context = env.context,
                    mapViewModel = mapViewModel,
                    offlineRegion = offlineRegion,
                    routeDisplayState = routeDisplay,
                    showRoute = ::showRouteOnMap,
                    result = result,
                )
            },
        )
    }
    val savedRouteSelectionCallbacks = remember(
        mapViewModel,
        env.uiState.offlineRegions,
        routeDisplay,
        ui.showRecordingPicker.value,
        regionNavigationNonce,
    ) {
        SavedRouteDisplaySelectionCallbacks(
            resolveCurrentRecordingRegionId = resolveCurrentRecordingRegionId,
            resolveCurrentSavedRouteSelectionRequestToken = {
                ui.routeDisplay.savedRouteSelectionRequestToken.value
            },
            nextSavedRouteSelectionRequestToken = {
                val nextToken = ui.routeDisplay.savedRouteSelectionRequestToken.value + 1
                ui.routeDisplay.savedRouteSelectionRequestToken.value = nextToken
                nextToken
            },
            resolveCurrentRegionNavigationNonce = { regionNavigationNonce },
            isRecordingPickerVisible = { ui.showRecordingPicker.value },
            dismissRecordingPicker = routeCallbacks.dismissRecordingPicker,
            resolveOfflineRegionItem = { targetOfflineRegionId ->
                env.uiState.offlineRegions.firstOrNull { region ->
                    region.offlineRegion.id == targetOfflineRegionId
                }
            },
            onOfflineRegionSelected = mapViewModel::onOfflineRegionClicked,
            setPendingRouteDisplayRequest = {
                ui.routeDisplay.pendingRouteDisplayRequest.value = it
            },
            showRoute = routeCallbacks.showRoute,
        )
    }
    val recordingCallbacks = remember(
        env,
        runtime,
        ui,
        onlineRegion,
        offlineRegion,
        onBackToMainMenu,
        activityLaunchers
    ) {
        MapScreenRecordingCallbacks(
            resolveCurrentRecordingRegionId = resolveCurrentRecordingRegionId,
            resolveRecordingPickerRegionLabel = resolveRecordingPickerRegionLabel,
            resolveCurrentRecordingRegionMetadata = resolveCurrentRecordingRegionMetadata,
            continuePendingRouteRecordingAction = continuePendingRouteRecordingAction,
            enterRecordSession = enterRecordSession,
            beginRouteRecordingForActiveRegion = { recordingSnapshot ->
                beginRouteRecordingForActiveRegion(
                    locationController = runtime.locationController,
                    hasActiveRegion = ui.activeRegionId.value != null ||
                            onlineRegion != null || offlineRegion != null,
                    recordingSnapshot = recordingSnapshot,
                    requestPermission = {
                        recordEntryPermissionLauncher.launch(com.dmcdev.yama.utils.locationPermissions)
                    },
                    enterRecordSession = enterRecordSession,
                )
            },
            startOrResumeRouteRecording = { recordingSnapshot ->
                startOrResumeRouteRecording(
                    recordingSnapshot = recordingSnapshot,
                    startRouteRecording = {
                        startRouteRecording(
                            context = env.context,
                            routeRecordingSession = env.routeRecordingSession,
                            resolveCurrentRecordingRegionMetadata = resolveCurrentRecordingRegionMetadata,
                            setPendingRouteRecordingPrimaryAction = {
                                ui.pendingRouteRecordingPrimaryAction.value = it
                            },
                            requestRecordingNotificationPermission = {
                                activityLaunchers.requestRecordingNotificationPermission()
                            },
                            setHasLocationPermission = { runtime.hasLocationPermission.value = it },
                            launchRecordingPermissionRequest = {
                                recordingPermissionLauncher.launch(com.dmcdev.yama.utils.locationPermissions)
                            },
                            continuePendingRouteRecordingAction = continuePendingRouteRecordingAction,
                        )
                    },
                    resumeRouteRecording = {
                        resumeRouteRecording(
                            context = env.context,
                            routeRecordingSession = env.routeRecordingSession,
                            resolveCurrentRecordingRegionMetadata = resolveCurrentRecordingRegionMetadata,
                            setPendingRouteRecordingPrimaryAction = {
                                ui.pendingRouteRecordingPrimaryAction.value = it
                            },
                            requestRecordingNotificationPermission = {
                                activityLaunchers.requestRecordingNotificationPermission()
                            },
                            setHasLocationPermission = { runtime.hasLocationPermission.value = it },
                            launchRecordingPermissionRequest = {
                                recordingPermissionLauncher.launch(com.dmcdev.yama.utils.locationPermissions)
                            },
                            continuePendingRouteRecordingAction = continuePendingRouteRecordingAction,
                        )
                    },
                )
            },
            pauseRouteRecording = { pauseRouteRecording(env.context) },
            navigateBackToMainMenu = onBackToMainMenu,
            applyRouteRecordingExit = { trigger ->
                applyRouteRecordingExit(
                    context = env.context,
                    routeRecordingSession = env.routeRecordingSession,
                    trigger = trigger,
                    setPendingRouteRecordingPrimaryAction = {
                        ui.pendingRouteRecordingPrimaryAction.value = it
                    },
                    setShowRecordingCancelDialog = { ui.showRecordingCancelDialog.value = it },
                    setShowSaveRouteDialog = { ui.showSaveRouteDialog.value = it },
                    setActivityState = { ui.activityState.value = it },
                )
            },
            discardRecordedRoute = {
                applyRouteRecordingExit(
                    context = env.context,
                    routeRecordingSession = env.routeRecordingSession,
                    trigger = com.dmcdev.yama.record.RouteRecordingExitTrigger.DISCARD,
                    setPendingRouteRecordingPrimaryAction = {
                        ui.pendingRouteRecordingPrimaryAction.value = it
                    },
                    setShowRecordingCancelDialog = { ui.showRecordingCancelDialog.value = it },
                    setShowSaveRouteDialog = { ui.showSaveRouteDialog.value = it },
                    setActivityState = { ui.activityState.value = it },
                )
            },
            exitRouteRecordingMode = {
                applyRouteRecordingExit(
                    context = env.context,
                    routeRecordingSession = env.routeRecordingSession,
                    trigger = com.dmcdev.yama.record.RouteRecordingExitTrigger.CLOSE,
                    setPendingRouteRecordingPrimaryAction = {
                        ui.pendingRouteRecordingPrimaryAction.value = it
                    },
                    setShowRecordingCancelDialog = { ui.showRecordingCancelDialog.value = it },
                    setShowSaveRouteDialog = { ui.showSaveRouteDialog.value = it },
                    setActivityState = { ui.activityState.value = it },
                )
            },
            showSaveRouteDialog = { recordingSnapshot ->
                showSaveRouteDialog(
                    routeGpxRepository = env.routeGpxRepository,
                    recordingSnapshot = recordingSnapshot,
                    setRecordingTitle = { ui.recordingTitle.value = it },
                    setRecordingSaveStartedAtEpochMillis = {
                        ui.recordingSaveStartedAtEpochMillis.value = it
                    },
                    setShowSaveRouteDialog = { ui.showSaveRouteDialog.value = it },
                )
            },
        )
    }

    MapScreenEffectsHost(
        mapViewModel = mapViewModel,
        env = env,
        runtime = runtime,
        ui = ui,
        drawingCallbacks = drawingCallbacks,
        recordingCallbacks = recordingCallbacks,
        routeCallbacks = routeCallbacks,
        savedRouteSelectionState = savedRouteSelectionState,
        savedRouteSelectionCallbacks = savedRouteSelectionCallbacks,
        onlineRegion = onlineRegion,
        offlineRegion = offlineRegion,
        regionNavigationNonce = regionNavigationNonce,
        baseMapStyles = baseMapStyles,
        pendingLibraryMapOpenRequest = pendingLibraryMapOpenRequest,
        pendingTransientMapOpenRequest = pendingTransientMapOpenRequest,
        onPendingLibraryMapOpenRequestConsumed = onPendingLibraryMapOpenRequestConsumed,
        onPendingTransientMapOpenRequestConsumed = onPendingTransientMapOpenRequestConsumed,
        cloudSyncChangeToken = syncChangeToken,
    )
    MapScreenRenderHost(
        mapViewModel = mapViewModel,
        geoJsonSyncCoordinator = geoJsonSyncCoordinator,
        sharingDataSource = sharingDataSource,
        canvasPublishController = canvasPublishController,
        activityCloudSyncCoordinator = activityCloudSyncCoordinator,
        env = env,
        runtime = runtime,
        ui = ui,
        drawingCallbacks = drawingCallbacks,
        recordingCallbacks = recordingCallbacks,
        routeCallbacks = routeCallbacks,
        savedRouteSelectionState = savedRouteSelectionState,
        savedRouteSelectionCallbacks = savedRouteSelectionCallbacks,
        activityLaunchers = activityLaunchers,
        cloudSyncChangeToken = syncChangeToken,
        onlineRegion = onlineRegion,
        offlineRegion = offlineRegion,
        baseMapStyles = baseMapStyles,
        backNavigationEnabled = backNavigationEnabled,
        mapUiPreferences = mapUiPreferences,
        onLockedLayerClick = onLockedLayerClick,
        canSyncActivities = canSyncActivities,
        onActivitySyncLocked = onActivitySyncLocked,
        profileAvatarUrlForPath = profileAvatarUrlForPath,
        modifier = modifier,
    )
}
