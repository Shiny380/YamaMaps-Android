package com.dmcdev.yama.map.screen

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.dmcdev.yama.MapStyle
import com.dmcdev.yama.MapViewModel
import com.dmcdev.yama.auth.User
import com.dmcdev.yama.draw.DrawingExportFormat
import com.dmcdev.yama.draw.ExportScope
import com.dmcdev.yama.draw.ExportableCanvasMetadata
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.files.ExternalFileOpenRequest
import com.dmcdev.yama.map.location.notifyLocationOutsideRegion
import com.dmcdev.yama.map.model.MapUiPreferences
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.utils.rememberLocationPermissionLauncher
import org.maplibre.android.offline.OfflineRegion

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
    val stats: RecordedRouteStats,
    val points: List<RecordedTrackPoint>,
)

internal data class PendingOfflineRouteOpenRequest(
    val recordingId: String,
    val routeRegionId: String?,
    val name: String,
    val recordedDurationMillis: Long?,
    val stats: RecordedRouteStats,
    val points: List<RecordedTrackPoint>,
    val originOfflineRegionId: Long?,
    val targetOfflineRegionId: Long,
)

internal data class PendingImportedRouteDisplayRequest(
    val recordingId: String,
    val targetRegionId: String,
    val name: String,
    val recordedDurationMillis: Long?,
    val stats: RecordedRouteStats,
    val points: List<RecordedTrackPoint>,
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

@SuppressLint("MissingPermission")
@Composable
internal fun MapScreen(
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
    pendingExternalFileOpenRequest: ExternalFileOpenRequest? = null,
    onPendingExternalFileOpenRequestSucceeded: () -> Unit = {},
    onPendingExternalFileOpenRequestConsumed: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    MapScreenUnauthorizedEffect(onSignOut)

    val env = rememberMapScreenEnvironment(
        mapViewModel = mapViewModel,
        user = user,
    )
    val runtime = rememberMapScreenRuntimeState(
        mapViewModel = mapViewModel,
        env = env,
        onlineRegion = onlineRegion,
        offlineRegion = offlineRegion,
        baseMapStyles = baseMapStyles,
        hasServerConnectionIssue = hasServerConnectionIssue,
        mapUiPreferences = mapUiPreferences,
    )
    val ui = rememberMapScreenUiState(env)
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
            runtime.hasLocationPermission.value = true
            runtime.locationController.resolveCurrentLocationForTracking(
                onResolvedInsideRegion = {
                    runtime.hasShownPassiveLocationUnavailableNotice.value = false
                    runtime.locationController.handlePermissionGrantedForTracking()
                },
                onResolvedOutsideRegion = {
                    runtime.hasShownPassiveLocationUnavailableNotice.value = false
                    notifyLocationOutsideRegion(env.context)
                    runtime.locationController.resetLocationTracking()
                },
                onLocationUnavailable = {
                    runtime.locationController.resetLocationTracking()
                    runtime.locationController.notifyLocationUnavailableOnce()
                },
            )
        },
        onFailed = {
            runtime.hasLocationPermission.value = false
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
    val showImportedRoute = { recordingId: String,
                              regionId: String?,
                              name: String,
                              recordedDurationMillis: Long?,
                              stats: RecordedRouteStats,
                              points: List<RecordedTrackPoint> ->
        showImportedRoute(
            mapView = runtime.mapView,
            cameraPosition = runtime.cameraPosition,
            setDisplayedSavedRoute = { ui.displayedSavedRoute.value = it },
            setDisplayedSavedRouteVisible = { ui.isDisplayedSavedRouteVisible.value = it },
            recordingId = recordingId,
            regionId = regionId,
            name = name,
            recordedDurationMillis = recordedDurationMillis,
            stats = stats,
            points = points,
        )
    }
    val activityLaunchers = rememberMapScreenActivityLaunchers(
        context = env.context,
        routeRecordingSession = env.routeRecordingSession,
        routeGpxRepository = env.routeGpxRepository,
        canvasRepository = env.canvasRepository,
        currentUserId = env.currentUserId,
        activeCanvasRegionId = ui.activeCanvasRegionId.value,
        rootNavRegion = env.uiState.rootNavRegion,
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
        onPendingRouteRecordingPrimaryActionCleared = {
            ui.pendingRouteRecordingPrimaryAction.value = null
        },
        onCanvasImportSavedCanvasesLoaded = { ui.savedCanvases.value = it },
        onRecordingImportSavedRecordingsLoaded = { ui.savedRecordings.value = it },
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
                setPendingOfflineRouteOpen = { ui.pendingOfflineRouteOpen.value = it },
                setPendingImportedRouteDisplay = {
                    ui.pendingImportedRouteDisplay.value = it
                },
                showImportedRoute = showImportedRoute,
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
                    clearTrackedLine = runtime.clearTrackedLine,
                )
            },
            clearTrackedLine = runtime.clearTrackedLine,
            enterDrawSession = {
                enterDrawSession(
                    setDrawingCanvasVisible = { ui.isDrawingCanvasVisible.value = it },
                    setActivityState = { ui.activityState.value = it },
                )
            },
            beginDrawingForActiveRegion = {
                beginDrawingForActiveRegion(
                    drawingCanvasSession = env.drawingCanvasSession,
                    activeCanvasRegionId = ui.activeCanvasRegionId.value,
                    clearTrackedLine = runtime.clearTrackedLine,
                    setDrawingCanvasVisible = { ui.isDrawingCanvasVisible.value = it },
                    setActivityState = { ui.activityState.value = it },
                )
            },
            resetDrawingSessionForRegionOpen = { discardCurrentDraft ->
                resetDrawingSessionForRegionOpen(
                    drawingCanvasSession = env.drawingCanvasSession,
                    drawingCanvasState = env.drawingCanvasState,
                    clearTrackedLine = runtime.clearTrackedLine,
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
                            bumpSavedRouteSelectionRequestToken = {
                                ui.savedRouteSelectionRequestToken.value += 1
                            },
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
            openDraftCanvasInfoEditor = {
                openDraftCanvasInfoEditor(
                    drawingCanvasSession = env.drawingCanvasSession,
                    setCanvasInfoEditor = { ui.canvasInfoEditor.value = it },
                    setCanvasInfoTitle = { ui.canvasInfoTitle.value = it },
                    setCanvasInfoNotes = { ui.canvasInfoNotes.value = it },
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
                clearDisplayedSavedRoute(
                    bumpSavedRouteSelectionRequestToken = {
                        ui.savedRouteSelectionRequestToken.value += 1
                    },
                    setDisplayedSavedRoute = { ui.displayedSavedRoute.value = it },
                    setDisplayedSavedRouteVisible = {
                        ui.isDisplayedSavedRouteVisible.value = it
                    },
                )
            },
            showImportedRoute = showImportedRoute,
            dismissRecordingPicker = {
                dismissRecordingPicker(
                    bumpSavedRouteSelectionRequestToken = {
                        ui.savedRouteSelectionRequestToken.value += 1
                    },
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
                refreshSavedRecordings(
                    routeGpxRepository = env.routeGpxRepository,
                    currentUserId = env.currentUserId,
                    regionId = regionId,
                    setSavedRecordings = { ui.savedRecordings.value = it },
                    getDisplayedSavedRoute = { ui.displayedSavedRoute.value },
                    clearDisplayedSavedRoute = {
                        clearDisplayedSavedRoute(
                            bumpSavedRouteSelectionRequestToken = {
                                ui.savedRouteSelectionRequestToken.value += 1
                            },
                            setDisplayedSavedRoute = { ui.displayedSavedRoute.value = it },
                            setDisplayedSavedRouteVisible = {
                                ui.isDisplayedSavedRouteVisible.value = it
                            },
                        )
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
                    setPendingOfflineRouteOpen = { ui.pendingOfflineRouteOpen.value = it },
                    setPendingImportedRouteDisplay = {
                        ui.pendingImportedRouteDisplay.value = it
                    },
                    showImportedRoute = showImportedRoute,
                    result = result,
                )
            },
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
                    setRouteFileName = { ui.routeFileName.value = it },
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
        onlineRegion = onlineRegion,
        offlineRegion = offlineRegion,
        regionNavigationNonce = regionNavigationNonce,
        baseMapStyles = baseMapStyles,
    )
    MapScreenRenderHost(
        mapViewModel = mapViewModel,
        env = env,
        runtime = runtime,
        ui = ui,
        drawingCallbacks = drawingCallbacks,
        recordingCallbacks = recordingCallbacks,
        routeCallbacks = routeCallbacks,
        activityLaunchers = activityLaunchers,
        onlineRegion = onlineRegion,
        offlineRegion = offlineRegion,
        baseMapStyles = baseMapStyles,
        regionNavigationNonce = regionNavigationNonce,
        backNavigationEnabled = backNavigationEnabled,
        mapUiPreferences = mapUiPreferences,
        modifier = modifier,
    )
}
