package com.dmcdev.yama.map.screen

import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.MutableState
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.R
import com.dmcdev.yama.draw.CanvasDraft
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.DrawingCanvasState
import com.dmcdev.yama.draw.DrawingExportFormat
import com.dmcdev.yama.draw.ExportScope
import com.dmcdev.yama.draw.ExportableCanvasMetadata
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.buildDrawingExportFileName
import com.dmcdev.yama.draw.normalizeDrawingExportFileName
import com.dmcdev.yama.draw.resolveCanvasIdForSave
import com.dmcdev.yama.draw.savedCanvasExportScopes
import com.dmcdev.yama.draw.stripDrawingExportFileExtension
import com.dmcdev.yama.map.location.centerMapOnRecordedRoute
import com.dmcdev.yama.map.model.MapMode
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.RouteRecordingExitTrigger
import com.dmcdev.yama.record.RouteRecordingSessionState
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.calculateRecordedRouteStats
import com.dmcdev.yama.record.canConfirmSaveRecordedRoute
import com.dmcdev.yama.utils.stripOptionalFileExtension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapView
import org.ramani.compose.CameraPosition
import java.time.OffsetDateTime

internal data class MapScreenDialogEventBuilderState(
    val context: Context,
    val coroutineScope: CoroutineScope,
    val canvasRepository: CanvasRepository,
    val routeGpxRepository: RouteGpxRepository,
    val activityLaunchers: MapScreenActivityLaunchers,
    val drawingCanvasSession: DrawingCanvasSessionState,
    val drawingCanvasState: DrawingCanvasState,
    val routeRecordingSession: RouteRecordingSessionState,
    val mapView: MapView,
    val cameraPosition: MutableState<CameraPosition>,
    val currentUserId: String?,
    val activeCanvasRegionId: String?,
    val currentCanvasSourceId: String?,
    val currentCanvasName: String?,
    val currentCanvasNotes: String,
    val canvasInfoEditor: CanvasInfoEditorSession?,
    val canvasInfoTitle: String,
    val canvasInfoNotes: String,
    val saveCanvasName: String,
    val pendingRecordingRename: SavedRouteRecording?,
    val renameRouteFileName: String,
    val routeFileName: String,
    val exportDialogContext: ExportDialogContext?,
    val exportScope: ExportScope,
    val exportFormat: DrawingExportFormat,
    val exportFileName: String,
    val displayedSavedRoute: DisplayedSavedRoute?,
    val mapMode: MapMode,
    val currentOfflineRegionId: Long?,
    val currentOfflineRegionBounds: LatLngBounds?,
    val currentOfflineSourceRegionId: String?,
    val offlineRegions: List<OfflineRegionItem>,
)

internal data class MapScreenDialogEventBuilderCallbacks(
    val enterDrawSession: () -> Unit,
    val loadDraftForRegion: (String) -> Unit,
    val clearTrackedLine: () -> Unit,
    val openExportDialog: (
        drawings: List<com.dmcdev.yama.draw.MapDrawing>,
        metadata: ExportableCanvasMetadata,
        selectedDrawingId: Long?,
        availableScopes: List<ExportScope>,
        hasSelectedDrawing: Boolean,
        hasActiveStroke: Boolean,
        initialScope: ExportScope,
    ) -> Unit,
    val detachDeletedCanvasFromDrafts: (String, String) -> Unit,
    val dismissRecordingPicker: () -> Unit,
    val resolveCurrentRecordingRegionId: () -> String?,
    val refreshSavedCanvases: suspend (String?) -> Unit,
    val refreshSavedRecordings: suspend (String?) -> Unit,
    val onOfflineRegionSelected: (OfflineRegionItem) -> Unit,
    val syncSavedCanvasToDrafts: (String, SavedCanvas) -> Unit,
    val snapshotCurrentDraft: (String?, String?) -> CanvasDraft,
    val openSavedCanvasInfoEditor: (SavedCanvas) -> Unit,
    val dismissCanvasInfoEditor: () -> Unit,
    val applyRouteRecordingExit: (RouteRecordingExitTrigger) -> Unit,
    val resolveCurrentSavedRouteSelectionRequestToken: () -> Int,
    val nextSavedRouteSelectionRequestToken: () -> Int,
    val resolveCurrentRegionNavigationNonce: () -> Int,
    val isRecordingPickerVisible: () -> Boolean,
    val setShowCanvasPicker: (Boolean) -> Unit,
    val setCanvasInfoTitle: (String) -> Unit,
    val setCanvasInfoNotes: (String) -> Unit,
    val setPendingRecordingRename: (SavedRouteRecording?) -> Unit,
    val setRenameRouteFileName: (String) -> Unit,
    val setShowSaveCanvasDialog: (Boolean) -> Unit,
    val setSaveCanvasName: (String) -> Unit,
    val setDisplayedSavedRoute: (DisplayedSavedRoute?) -> Unit,
    val setDisplayedSavedRouteVisible: (Boolean) -> Unit,
    val setPendingOfflineRouteOpen: (PendingOfflineRouteOpenRequest?) -> Unit,
    val setShowSaveRouteDialog: (Boolean) -> Unit,
    val setRouteFileName: (String) -> Unit,
    val setShowRecordingCancelDialog: (Boolean) -> Unit,
    val setExportScope: (ExportScope) -> Unit,
    val setExportFormat: (DrawingExportFormat) -> Unit,
    val setExportFileName: (String) -> Unit,
    val setExportDialogContext: (ExportDialogContext?) -> Unit,
    val setPendingExportRequest: (PendingDrawingExportRequest?) -> Unit,
    val setPendingRecordingExportRequest: (PendingRecordingExportRequest?) -> Unit,
)

internal fun buildMapScreenDialogEvents(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
): MapScreenDialogEvents = MapScreenDialogEvents(
    onDismissCanvasPicker = { callbacks.setShowCanvasPicker(false) },
    onNewCanvas = {
        val regionId = state.activeCanvasRegionId
        if (regionId != null) {
            callbacks.clearTrackedLine()
            state.drawingCanvasSession.clearActiveCanvas(resetHistory = true)
            state.drawingCanvasSession.wipCanvasesByRegion[regionId] = CanvasDraft()
            callbacks.setShowCanvasPicker(false)
            callbacks.enterDrawSession()
        }
    },
    onOpenWipCanvas = {
        val regionId = state.activeCanvasRegionId
        if (regionId != null) {
            callbacks.clearTrackedLine()
            callbacks.loadDraftForRegion(regionId)
            callbacks.setShowCanvasPicker(false)
            callbacks.enterDrawSession()
        }
    },
    onCanvasImportRequested = {
        callbacks.setShowCanvasPicker(false)
        state.activityLaunchers.importCanvasDocument()
    },
    onCanvasSelected = { savedCanvas ->
        val regionId = state.activeCanvasRegionId
        if (regionId != null) {
            callbacks.clearTrackedLine()
            state.drawingCanvasState.loadCanvas(savedCanvas.drawings)
            state.drawingCanvasSession.currentCanvasSourceId = savedCanvas.id
            state.drawingCanvasSession.currentCanvasInfo = savedCanvas.info
            state.drawingCanvasSession.wipCanvasesByRegion[regionId] = CanvasDraft(
                sourceCanvasId = savedCanvas.id,
                info = savedCanvas.info,
                drawings = savedCanvas.drawings,
            )
            callbacks.setShowCanvasPicker(false)
            callbacks.enterDrawSession()
        }
    },
    onCanvasExportRequested = { savedCanvas ->
        callbacks.setShowCanvasPicker(false)
        callbacks.openExportDialog(
            savedCanvas.drawings,
            ExportableCanvasMetadata(
                regionId = state.activeCanvasRegionId,
                canvasName = savedCanvas.name,
                canvasNotes = savedCanvas.notes,
                canvasId = savedCanvas.id,
                exportedAt = OffsetDateTime.now().toString(),
            ),
            null,
            savedCanvasExportScopes(),
            false,
            false,
            ExportScope.EntireCanvas,
        )
    },
    onCanvasInfoRequested = callbacks.openSavedCanvasInfoEditor,
    onCanvasDeleteRequested = { savedCanvas ->
        val regionId = state.activeCanvasRegionId
        val userId = state.currentUserId
        if (regionId != null && userId != null) {
            state.coroutineScope.launch {
                state.canvasRepository.deleteCanvas(
                    userId = userId,
                    regionId = regionId,
                    canvasId = savedCanvas.id,
                )
                callbacks.detachDeletedCanvasFromDrafts(
                    regionId,
                    savedCanvas.id,
                )
                callbacks.refreshSavedCanvases(regionId)
            }
        }
    },
    onDismissRecordingPicker = callbacks.dismissRecordingPicker,
    onRecordingImportRequested = {
        state.activityLaunchers.importRecordingDocument()
    },
    onRecordingSelected = { savedRecording ->
        state.coroutineScope.launch {
            val selectionRegionId = callbacks.resolveCurrentRecordingRegionId()
            val selectionNavigationNonce = callbacks.resolveCurrentRegionNavigationNonce()
            val requestToken = callbacks.nextSavedRouteSelectionRequestToken()
            val selectionStartElapsed = SystemClock.elapsedRealtime()
            val loadedRoute = withContext(Dispatchers.IO) {
                state.routeGpxRepository.loadSavedRoute(savedRecording)
            }
            val isStaleSelection =
                requestToken != callbacks.resolveCurrentSavedRouteSelectionRequestToken() ||
                        selectionRegionId != callbacks.resolveCurrentRecordingRegionId() ||
                        selectionNavigationNonce != callbacks.resolveCurrentRegionNavigationNonce() ||
                        !callbacks.isRecordingPickerVisible()
            if (isStaleSelection) return@launch
            val loadedPoints = loadedRoute?.points.orEmpty()
            if (loadedPoints.isEmpty()) {
                Log.e(
                    MAP_SCREEN_TAG,
                    "Saved route load failed or returned no points for recordingId=${savedRecording.id} file=${savedRecording.backingFile.absolutePath}",
                )
                Toast.makeText(state.context, "Could not load route.", Toast.LENGTH_SHORT).show()
                return@launch
            }
            Log.d(
                MAP_SCREEN_TAG,
                "Saved route selection finished recordingId=${savedRecording.id} totalElapsedMs=${SystemClock.elapsedRealtime() - selectionStartElapsed}",
            )
            val routeStats = loadedRoute?.let(::calculateRecordedRouteStats)
                ?: calculateRecordedRouteStats(
                    points = loadedPoints,
                    recordedDurationMillis = null,
                )
            val resolvedOfflineOpen = if (state.mapMode == MapMode.OFFLINE) {
                resolveOfflineSavedRouteOpen(
                    routePoints = loadedPoints,
                    currentOfflineRegionId = state.currentOfflineRegionId,
                    currentOfflineRegionBounds = state.currentOfflineRegionBounds,
                    currentSourceRegionId = state.currentOfflineSourceRegionId,
                    offlineRegions = state.offlineRegions.map { region ->
                        OfflineSavedRouteCandidate(
                            offlineRegionId = region.offlineRegion.id,
                            bounds = region.bounds,
                            sourceRegionId = region.sourceRegionId,
                        )
                    },
                )
            } else {
                null
            }
            if (state.mapMode == MapMode.OFFLINE) {
                val fallbackRegion =
                    resolvedOfflineOpen?.targetOfflineRegionId?.let { targetOfflineRegionId ->
                        state.offlineRegions.firstOrNull { it.offlineRegion.id == targetOfflineRegionId }
                    }
                when {
                    resolvedOfflineOpen?.openInCurrentRegion == true -> Unit
                    fallbackRegion != null -> {
                        callbacks.setPendingOfflineRouteOpen(
                            PendingOfflineRouteOpenRequest(
                                recordingId = savedRecording.id,
                                routeRegionId = savedRecording.regionMetadata.regionId,
                                name = loadedRoute?.name ?: savedRecording.name,
                                recordedDurationMillis = loadedRoute?.recordedDurationMillis,
                                stats = routeStats,
                                points = loadedPoints,
                                originOfflineRegionId = state.currentOfflineRegionId,
                                targetOfflineRegionId = fallbackRegion.offlineRegion.id,
                            ),
                        )
                        callbacks.dismissRecordingPicker()
                        callbacks.onOfflineRegionSelected(fallbackRegion)
                        return@launch
                    }

                    else -> {
                        Toast.makeText(
                            state.context,
                            "No offline region for route",
                            Toast.LENGTH_SHORT,
                        ).show()
                        return@launch
                    }
                }
            }
            callbacks.setDisplayedSavedRoute(
                DisplayedSavedRoute(
                    recordingId = savedRecording.id,
                    regionId = savedRecording.regionMetadata.regionId,
                    name = loadedRoute?.name ?: savedRecording.name,
                    recordedDurationMillis = loadedRoute?.recordedDurationMillis,
                    stats = routeStats,
                    points = loadedPoints,
                ),
            )
            callbacks.setDisplayedSavedRouteVisible(true)
            callbacks.dismissRecordingPicker()
            centerMapOnRecordedRoute(
                mapView = state.mapView,
                routePoints = loadedPoints,
                cameraPosition = state.cameraPosition,
            )
        }
    },
    onRecordingExportRequested = { savedRecording ->
        val suggestedFileName = savedRecording.backingFile.name
            .takeIf { it.isNotBlank() }
            ?: "${savedRecording.name}.gpx"
        callbacks.setPendingRecordingExportRequest(
            PendingRecordingExportRequest(
                recording = savedRecording,
                fileName = suggestedFileName,
            ),
        )
        state.activityLaunchers.exportRecordingDocument(suggestedFileName)
    },
    onRecordingRenameRequested = { savedRecording ->
        callbacks.setPendingRecordingRename(savedRecording)
        callbacks.setRenameRouteFileName(savedRecording.backingFile.nameWithoutExtension)
    },
    onRecordingDeleteRequested = { savedRecording ->
        val regionId = callbacks.resolveCurrentRecordingRegionId()
        val userId = state.currentUserId
        if (regionId != null && userId != null) {
            state.coroutineScope.launch {
                withContext(Dispatchers.IO) {
                    state.routeGpxRepository.deleteSavedRecording(userId, savedRecording)
                }
                callbacks.refreshSavedRecordings(regionId)
            }
        }
    },
    onCanvasInfoTitleChange = callbacks.setCanvasInfoTitle,
    onCanvasInfoNotesChange = callbacks.setCanvasInfoNotes,
    onDismissCanvasInfo = callbacks.dismissCanvasInfoEditor,
    onConfirmCanvasInfo = {
        val editor = state.canvasInfoEditor
        if (canConfirmCanvasInfo(editor, state.canvasInfoTitle)) {
            when (editor) {
                null -> Unit
                else -> when (editor.target) {
                    CanvasInfoEditorTarget.Draft -> {
                        applyDraftCanvasInfoToSession(
                            drawingCanvasSession = state.drawingCanvasSession,
                            regionId = state.activeCanvasRegionId,
                            sourceCanvasId = state.currentCanvasSourceId,
                            title = state.canvasInfoTitle,
                            notes = state.canvasInfoNotes,
                        )
                        callbacks.dismissCanvasInfoEditor()
                    }

                    CanvasInfoEditorTarget.SavedCanvas -> {
                        val regionId = state.activeCanvasRegionId
                        val userId = state.currentUserId
                        val requestedTitle = state.canvasInfoTitle.trim()
                        val savedCanvas = requireNotNull(editor.savedCanvas)
                        if (regionId != null && userId != null && requestedTitle.isNotEmpty()) {
                            state.coroutineScope.launch {
                                val updatedCanvas = state.canvasRepository.saveCanvas(
                                    userId = userId,
                                    regionId = regionId,
                                    canvasId = savedCanvas.id,
                                    name = requestedTitle,
                                    notes = state.canvasInfoNotes,
                                    drawings = savedCanvas.drawings,
                                )
                                callbacks.syncSavedCanvasToDrafts(regionId, updatedCanvas)
                                callbacks.refreshSavedCanvases(regionId)
                                callbacks.dismissCanvasInfoEditor()
                            }
                        }
                    }
                }
            }
        }
    },
    onSaveCanvasNameChange = callbacks.setSaveCanvasName,
    onDismissSaveCanvas = { callbacks.setShowSaveCanvasDialog(false) },
    onConfirmSaveCanvas = {
        val regionId = state.activeCanvasRegionId
        val userId = state.currentUserId
        val requestedName = state.saveCanvasName.trim()
        if (regionId != null && userId != null && requestedName.isNotEmpty()) {
            val drawingsToSave = state.drawingCanvasState.snapshotDrawings()
            state.coroutineScope.launch {
                val savedCanvas = state.canvasRepository.saveCanvas(
                    userId = userId,
                    regionId = regionId,
                    canvasId = resolveCanvasIdForSave(
                        currentCanvasId = state.currentCanvasSourceId,
                        currentCanvasName = state.currentCanvasName,
                        requestedName = requestedName,
                    ),
                    name = requestedName,
                    notes = state.currentCanvasNotes,
                    drawings = drawingsToSave,
                )
                state.drawingCanvasSession.currentCanvasSourceId = savedCanvas.id
                state.drawingCanvasSession.currentCanvasInfo = savedCanvas.info
                state.drawingCanvasSession.wipCanvasesByRegion[regionId] =
                    callbacks.snapshotCurrentDraft(
                        savedCanvas.id,
                        savedCanvas.name,
                    )
                callbacks.refreshSavedCanvases(regionId)
                callbacks.setShowSaveCanvasDialog(false)
            }
        }
    },
    onRenameRouteFileNameChange = callbacks.setRenameRouteFileName,
    onDismissRecordingRename = {
        callbacks.setPendingRecordingRename(null)
        callbacks.setRenameRouteFileName("")
    },
    onConfirmRecordingRename = {
        val savedRecording = state.pendingRecordingRename
        val regionId = callbacks.resolveCurrentRecordingRegionId()
        val userId = state.currentUserId
        val requestedFileName = state.renameRouteFileName.trim()
        if (savedRecording != null && regionId != null && userId != null && requestedFileName.isNotEmpty()) {
            state.coroutineScope.launch {
                val renamedRecording = withContext(Dispatchers.IO) {
                    state.routeGpxRepository.renameSavedRecording(
                        userId = userId,
                        recording = savedRecording,
                        requestedName = requestedFileName,
                    )
                }
                if (state.displayedSavedRoute?.recordingId == savedRecording.id) {
                    callbacks.setDisplayedSavedRoute(
                        state.displayedSavedRoute.copy(
                            recordingId = renamedRecording.id,
                            regionId = renamedRecording.regionMetadata.regionId,
                            name = renamedRecording.name,
                        ),
                    )
                }
                callbacks.refreshSavedRecordings(regionId)
                callbacks.setPendingRecordingRename(null)
                callbacks.setRenameRouteFileName("")
            }
        }
    },
    onRouteFileNameChange = callbacks.setRouteFileName,
    onDismissSaveRoute = { callbacks.setShowSaveRouteDialog(false) },
    onConfirmSaveRoute = {
        val requestedFileName = state.routeFileName.trim()
        val currentSnapshot = state.routeRecordingSession.currentState()
        if (!canConfirmSaveRecordedRoute(currentSnapshot, requestedFileName)) {
            Toast.makeText(
                state.context,
                state.context.getString(R.string.route_recording_pause_before_saving),
                Toast.LENGTH_SHORT,
            ).show()
        } else {
            state.coroutineScope.launch {
                val sanitizedFileName =
                    state.routeGpxRepository.sanitizeRouteFileName(requestedFileName)
                val userId = state.currentUserId
                if (userId == null) {
                    Toast.makeText(
                        state.context,
                        state.context.getString(R.string.route_recording_save_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                    return@launch
                }
                val saveResult = runCatching {
                    withContext(Dispatchers.IO) {
                        state.routeGpxRepository.saveRoute(
                            userId = userId,
                            route = state.routeRecordingSession.snapshotRoute(
                                name = stripOptionalFileExtension(sanitizedFileName, ".gpx"),
                                exportedAtEpochMillis = System.currentTimeMillis(),
                                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                            ),
                            requestedFileName = requestedFileName,
                        )
                    }
                }
                val savedFile = saveResult.getOrNull()
                if (savedFile != null) {
                    callbacks.refreshSavedRecordings(callbacks.resolveCurrentRecordingRegionId())
                    Toast.makeText(
                        state.context,
                        state.context.getString(
                            R.string.route_recording_save_success,
                            savedFile.name
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                    callbacks.applyRouteRecordingExit(RouteRecordingExitTrigger.SAVE_SUCCESS)
                } else {
                    val error = saveResult.exceptionOrNull()
                    Log.e(MAP_SCREEN_TAG, "Failed to export GPX.", error)
                    Toast.makeText(
                        state.context,
                        state.context.getString(R.string.route_recording_save_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    },
    onDismissRecordingCancel = { callbacks.setShowRecordingCancelDialog(false) },
    onConfirmRecordingCancel = {
        callbacks.applyRouteRecordingExit(RouteRecordingExitTrigger.DISCARD)
    },
    onExportScopeChange = { nextScope ->
        val dialogContext = state.exportDialogContext
        if (dialogContext != null && nextScope in dialogContext.availableScopes) {
            callbacks.setExportScope(nextScope)
            if (nextScope != ExportScope.SelectedDrawing) {
                callbacks.setExportFormat(DrawingExportFormat.GeoJson)
            }
            callbacks.setExportFileName(
                stripDrawingExportFileExtension(
                    buildDrawingExportFileName(
                        regionId = dialogContext.metadata.regionId,
                        canvasName = dialogContext.metadata.canvasName,
                        selectedDrawingId = dialogContext.selectedDrawingId,
                        scope = nextScope,
                        format = state.exportFormat,
                    ),
                ),
            )
        }
    },
    onExportFormatChange = callbacks.setExportFormat,
    onExportFileNameChange = { callbacks.setExportFileName(stripDrawingExportFileExtension(it)) },
    onDismissExportDialog = { callbacks.setExportDialogContext(null) },
    onConfirmExportDialog = {
        val dialogContext = state.exportDialogContext
        val requestFileName = state.exportFileName.trim()
        if (dialogContext != null && requestFileName.isNotEmpty()) {
            val resolvedFileName = normalizeDrawingExportFileName(
                fileName = requestFileName,
                format = state.exportFormat,
            )
            callbacks.setPendingExportRequest(
                PendingDrawingExportRequest(
                    drawings = dialogContext.drawings,
                    metadata = dialogContext.metadata.copy(
                        exportedAt = OffsetDateTime.now().toString(),
                    ),
                    format = state.exportFormat,
                    scope = state.exportScope,
                    selectedDrawingId = dialogContext.selectedDrawingId,
                    fileName = resolvedFileName,
                ),
            )
            callbacks.setExportDialogContext(null)
            when (state.exportFormat) {
                DrawingExportFormat.GeoJson ->
                    state.activityLaunchers.exportGeoJsonDocument(resolvedFileName)

                DrawingExportFormat.Gpx ->
                    state.activityLaunchers.exportDrawingGpxDocument(resolvedFileName)
            }
        }
    },
)
