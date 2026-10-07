package com.dmcdev.yama.map.screen

import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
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
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.buildDrawingExportFileName
import com.dmcdev.yama.draw.buildSavedCanvasConflictResolutionSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasDeleteSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasDisableSyncSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasEnableSyncSuccessMessage
import com.dmcdev.yama.draw.buildSavedCanvasRetrySyncSuccessMessage
import com.dmcdev.yama.draw.cloud.GEOJSON_DOCUMENT_RESTRICTION_COPY
import com.dmcdev.yama.draw.cloud.GeoJsonSyncCoordinator
import com.dmcdev.yama.draw.cloud.canCopyOrExport
import com.dmcdev.yama.draw.cloud.canCopyOrExportCloudDocument
import com.dmcdev.yama.draw.cloud.canEditCloudDocument
import com.dmcdev.yama.draw.cloud.isSharedPlan
import com.dmcdev.yama.draw.normalizeDrawingExportFileName
import com.dmcdev.yama.draw.requireManagedSavedCanvas
import com.dmcdev.yama.draw.resolveCanvasIdForSave
import com.dmcdev.yama.draw.resolveCanvasSaveMode
import com.dmcdev.yama.draw.savedCanvasExportScopes
import com.dmcdev.yama.draw.stripDrawingExportFileExtension
import com.dmcdev.yama.map.screen.route.DisplayedSavedRoute
import com.dmcdev.yama.map.screen.route.PendingRouteDisplayRequest
import com.dmcdev.yama.map.screen.route.RouteDisplayPayload
import com.dmcdev.yama.map.screen.route.SavedRouteDisplaySelectionCallbacks
import com.dmcdev.yama.map.screen.route.SavedRouteDisplaySelectionState
import com.dmcdev.yama.map.screen.route.applyUpdatedRecordingInfoToDisplayedSavedRoute
import com.dmcdev.yama.map.screen.route.openSavedRecordingFromPicker
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.RouteRecordingExitTrigger
import com.dmcdev.yama.record.RouteRecordingSessionState
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.canConfirmSaveRecordedRoute
import com.dmcdev.yama.record.cloud.ActivityCloudSyncCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLngBounds
import java.time.OffsetDateTime

internal data class MapScreenDialogEventBuilderState(
    val context: Context,
    val coroutineScope: CoroutineScope,
    val canvasRepository: CanvasRepository,
    val geoJsonSyncCoordinator: GeoJsonSyncCoordinator,
    val routeGpxRepository: RouteGpxRepository,
    val activityCloudSyncCoordinator: ActivityCloudSyncCoordinator,
    val activityLaunchers: MapScreenActivityLaunchers,
    val drawingCanvasSession: DrawingCanvasSessionState,
    val drawingCanvasState: DrawingCanvasState,
    val routeRecordingSession: RouteRecordingSessionState,
    val currentUserId: String?,
    val activeCanvasRegionId: String?,
    val currentCanvasSourceId: String?,
    val currentCanvasName: String?,
    val currentCanvasNotes: String,
    val canvasInfoEditor: CanvasInfoEditorSession?,
    val canvasInfoTitle: String,
    val canvasInfoNotes: String,
    val drawingStatsSheetState: DrawingStatsSheetState?,
    val recordingInfoEditor: RecordingInfoEditorSession?,
    val recordingInfoStatsState: RecordingInfoStatsState,
    val recordingInfoTitle: String,
    val recordingInfoNotes: String,
    val pendingInfoDismissTarget: PendingInfoDismissTarget?,
    val saveCanvasName: String,
    val recordingTitle: String,
    val recordingSaveStartedAtEpochMillis: Long?,
    val exportDialogContext: ExportDialogContext?,
    val exportScope: ExportScope,
    val exportFormat: DrawingExportFormat,
    val exportFileName: String,
    val displayedSavedRoute: DisplayedSavedRoute?,
    val savedRouteSelectionState: SavedRouteDisplaySelectionState,
    val currentOfflineRegionId: Long?,
    val currentOfflineRegionBounds: LatLngBounds?,
    val currentOfflineSourceRegionId: String?,
    val offlineRegions: List<OfflineRegionItem>,
    val rootNavRegion: NavRegion?,
    val savedCanvases: List<SavedCanvas>,
)

internal data class MapScreenDialogEventBuilderCallbacks(
    val enterDrawSession: () -> Unit,
    val enterReadOnlyCanvasSession: () -> Unit,
    val beginPlanningForActiveRegion: () -> Unit,
    val requestCanvasCloseIfDirty: (() -> Unit) -> Unit,
    val continuePendingCanvasClose: () -> Unit,
    val cancelPendingCanvasClose: () -> Unit,
    val clearTrackedLine: () -> Unit,
    val requestDrawingCamera: (List<com.dmcdev.yama.draw.MapDrawing>) -> Unit = {},
    val openExportDialog: (
        drawings: List<com.dmcdev.yama.draw.MapDrawing>,
        metadata: ExportableCanvasMetadata,
        selectedDrawingId: String?,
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
    val updateCanvasInfoSavedCanvas: (SavedCanvas, SavedCanvas) -> Unit,
    val dismissCanvasInfoEditor: () -> Unit,
    // Live getters avoid stale composition snapshots during fast text-entry + dismiss flows.
    val getCanvasInfoEditor: () -> CanvasInfoEditorSession? = { null },
    val getCanvasInfoTitle: () -> String = { "" },
    val getCanvasInfoNotes: () -> String = { "" },
    val openSavedRecordingInfoEditor: (SavedRouteRecording) -> Unit,
    val dismissRecordingInfoEditor: () -> Unit,
    val getRecordingInfoEditor: () -> RecordingInfoEditorSession? = { null },
    val getRecordingInfoTitle: () -> String = { "" },
    val getRecordingInfoNotes: () -> String = { "" },
    val applyRouteRecordingExit: (RouteRecordingExitTrigger) -> Unit,
    val savedRouteSelectionCallbacks: SavedRouteDisplaySelectionCallbacks,
    val setShowCanvasPicker: (Boolean) -> Unit,
    val setShowCollabPlanDialog: (Boolean) -> Unit,
    val setCanvasInfoTitle: (String) -> Unit,
    val setCanvasInfoNotes: (String) -> Unit,
    val setRecordingInfoTitle: (String) -> Unit,
    val setRecordingInfoNotes: (String) -> Unit,
    val setRecordingInfoStatsState: (RecordingInfoStatsState) -> Unit,
    val setPendingInfoDismissTarget: (PendingInfoDismissTarget?) -> Unit,
    val setShowUnsavedCanvasChangesDialog: (Boolean) -> Unit,
    val setShowSaveCanvasDialog: (Boolean) -> Unit,
    val setSaveCanvasName: (String) -> Unit,
    val setDisplayedSavedRoute: (DisplayedSavedRoute?) -> Unit,
    val showRoute: (RouteDisplayPayload) -> Unit,
    val setPendingRouteDisplayRequest: (PendingRouteDisplayRequest?) -> Unit,
    val setShowSaveRouteDialog: (Boolean) -> Unit,
    val setRecordingTitle: (String) -> Unit,
    val setShowRecordingCancelDialog: (Boolean) -> Unit,
    val setDrawingStatsSheetState: (DrawingStatsSheetState?) -> Unit,
    val getDrawingStatsSheetState: () -> DrawingStatsSheetState? = { null },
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
    onCloudPlanOpenRequested = { summary ->
        openCloudOnlyPlan(state, callbacks, summary)
    },
    onCloudPlanRestoreRequested = { summary, onComplete ->
        restoreCloudOnlyPlan(state, callbacks, summary, onComplete = onComplete)
    },
    onDismissCollabPlanDialog = { callbacks.setShowCollabPlanDialog(false) },
    onNewCanvas = {
        requestNewCanvasWithCloseCheck(
            regionId = state.activeCanvasRegionId,
            drawingCanvasSession = state.drawingCanvasSession,
            requestCanvasCloseIfDirty = callbacks.requestCanvasCloseIfDirty,
            clearTrackedLine = callbacks.clearTrackedLine,
            dismissPicker = { callbacks.setShowCanvasPicker(false) },
            enterDrawSession = callbacks.enterDrawSession,
        )
    },
    onOpenWipCanvas = {
        if (state.activeCanvasRegionId != null) {
            callbacks.setShowCanvasPicker(false)
            callbacks.beginPlanningForActiveRegion()
        }
    },
    onCanvasImportRequested = {
        callbacks.setShowCanvasPicker(false)
        state.activityLaunchers.importCanvasDocument()
    },
    onCanvasSelected = { savedCanvas ->
        fun openResolvedCanvas(resolvedCanvas: SavedCanvas) {
            requestSavedCanvasOpenWithCloseCheck(
                regionId = state.activeCanvasRegionId,
                currentCanvasSourceId = state.currentCanvasSourceId,
                savedCanvas = resolvedCanvas,
                requestCanvasCloseIfDirty = callbacks.requestCanvasCloseIfDirty,
                clearTrackedLine = callbacks.clearTrackedLine,
                loadCanvas = { selectedCanvas ->
                    val regionId = requireNotNull(state.activeCanvasRegionId)
                    loadSavedCanvasIntoSession(
                        regionId = regionId,
                        savedCanvas = selectedCanvas,
                        drawingCanvasSession = state.drawingCanvasSession,
                    )
                    callbacks.requestDrawingCamera(selectedCanvas.drawings)
                },
                onCurrentCanvasOpened = {
                    callbacks.requestDrawingCamera(resolvedCanvas.drawings)
                },
                dismissPicker = { callbacks.setShowCanvasPicker(false) },
                enterDrawSession = if (
                    shouldOpenPlanReadOnly(
                        canEdit = resolvedCanvas.canEditCloudDocument(),
                        canCopyOrExport = resolvedCanvas.canCopyOrExportCloudDocument(),
                    )
                ) {
                    callbacks.enterReadOnlyCanvasSession
                } else {
                    callbacks.enterDrawSession
                },
            )
        }

        if (savedCanvas.cloud.syncStatus == SavedCanvasCloudSyncStatus.OUT_OF_DATE) {
            val userId = state.currentUserId ?: return@MapScreenDialogEvents
            state.coroutineScope.launch {
                runCatching {
                    requireManagedSavedCanvas(
                        state.geoJsonSyncCoordinator.applyAvailableUpdate(
                            userId = userId,
                            regionId = savedCanvas.regionId,
                            canvasId = savedCanvas.id,
                        ),
                    )
                }.onSuccess { updatedCanvas ->
                    callbacks.refreshSavedCanvases(updatedCanvas.regionId)
                    if (updatedCanvas.cloud.syncStatus == SavedCanvasCloudSyncStatus.CLEAN) {
                        openResolvedCanvas(updatedCanvas)
                    } else {
                        val message = if (
                            updatedCanvas.cloud.syncStatus == SavedCanvasCloudSyncStatus.CONFLICT
                        ) {
                            "This plan changed locally and in the cloud. Resolve the conflict before opening."
                        } else {
                            "Couldn't update this plan. Review its sync status and try again."
                        }
                        showShortToast(state.context, message)
                    }
                }.onFailure { error ->
                    Log.e(MAP_SCREEN_TAG, "Failed to update canvas before opening.", error)
                    showShortToast(
                        state.context,
                        "Couldn't update this plan. Check your connection and try again.",
                    )
                }
            }
        } else {
            openResolvedCanvas(savedCanvas)
        }
    },
    onCanvasExportRequested = { savedCanvas ->
        if (!savedCanvas.canCopyOrExportCloudDocument()) {
            showShortToast(
                state.context,
                "Copying and exporting are disabled for this shared plan.",
            )
        } else {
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
        }
    },
    onCanvasCopyRequested = { source, name, enableSync ->
        val userId = state.currentUserId ?: return@MapScreenDialogEvents
        state.coroutineScope.launch {
            runCatching {
                state.geoJsonSyncCoordinator.createCanvasCopyAndScheduleSync(
                    userId = userId,
                    source = source,
                    name = name,
                    enableSync = enableSync,
                )
            }.onSuccess {
                callbacks.refreshSavedCanvases(source.regionId)
                showShortToast(state.context, "Plan copy created.")
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to create plan copy.", error)
                showShortToast(state.context, error.message ?: "Couldn't create a copy.")
            }
        }
    },
    onCanvasInfoRequested = callbacks.openSavedCanvasInfoEditor,
    onCanvasDeleteRequested = { savedCanvas, deleteCloudCopy ->
        val userId = state.currentUserId ?: return@MapScreenDialogEvents
        state.coroutineScope.launch {
            val deleteResult = runCatching {
                if (deleteCloudCopy && savedCanvas.syncEnabled) {
                    state.geoJsonSyncCoordinator.disableSync(
                        userId = userId,
                        regionId = savedCanvas.regionId,
                        canvasId = savedCanvas.id,
                    )
                }
                state.canvasRepository.deleteCanvas(
                    userId = userId,
                    regionId = savedCanvas.regionId,
                    canvasId = savedCanvas.id,
                )
                if (!deleteCloudCopy) {
                    state.geoJsonSyncCoordinator.reconcileLibraryCanvases(
                        userId = userId,
                        regionRoot = state.rootNavRegion,
                    )
                }
            }
            deleteResult.onSuccess {
                callbacks.detachDeletedCanvasFromDrafts(
                    savedCanvas.regionId,
                    savedCanvas.id,
                )
                callbacks.dismissCanvasInfoEditor()
                callbacks.refreshSavedCanvases(savedCanvas.regionId)
                showShortToast(
                    state.context,
                    buildSavedCanvasDeleteSuccessMessage(savedCanvas, deleteCloudCopy),
                )
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to delete canvas.", error)
                showShortToast(
                    state.context,
                    error.message ?: "Couldn't delete this plan right now.",
                )
            }
        }
    },
    onCanvasSyncEnableRequested = { savedCanvas, onComplete ->
        val userId = state.currentUserId ?: return@MapScreenDialogEvents
        state.coroutineScope.launch {
            val syncResult = runCatching {
                requireManagedSavedCanvas(
                    state.geoJsonSyncCoordinator.enableSync(
                        userId = userId,
                        regionId = savedCanvas.regionId,
                        canvasId = savedCanvas.id,
                    ),
                )
            }
            syncResult.onSuccess { updatedCanvas ->
                callbacks.updateCanvasInfoSavedCanvas(savedCanvas, updatedCanvas)
                callbacks.syncSavedCanvasToDrafts(savedCanvas.regionId, updatedCanvas)
                callbacks.refreshSavedCanvases(savedCanvas.regionId)
                showShortToast(
                    state.context,
                    buildSavedCanvasEnableSyncSuccessMessage(),
                )
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to enable canvas sync.", error)
                showShortToast(
                    state.context,
                    error.message ?: "Couldn't enable sync right now.",
                )
            }
            onComplete()
        }
    },
    onCanvasSyncDisableRequested = { savedCanvas, onComplete ->
        val userId = state.currentUserId ?: return@MapScreenDialogEvents
        state.coroutineScope.launch {
            val syncResult = runCatching {
                requireManagedSavedCanvas(
                    state.geoJsonSyncCoordinator.disableSync(
                        userId = userId,
                        regionId = savedCanvas.regionId,
                        canvasId = savedCanvas.id,
                    ),
                )
            }
            syncResult.onSuccess { updatedCanvas ->
                callbacks.updateCanvasInfoSavedCanvas(savedCanvas, updatedCanvas)
                callbacks.syncSavedCanvasToDrafts(savedCanvas.regionId, updatedCanvas)
                callbacks.refreshSavedCanvases(savedCanvas.regionId)
                showShortToast(
                    state.context,
                    buildSavedCanvasDisableSyncSuccessMessage(savedCanvas),
                )
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to disable canvas sync.", error)
                showShortToast(
                    state.context,
                    error.message ?: "Couldn't disable sync right now.",
                )
            }
            onComplete()
        }
    },
    onCanvasSyncRetryRequested = { savedCanvas, onComplete ->
        val userId = state.currentUserId ?: return@MapScreenDialogEvents
        state.coroutineScope.launch {
            val syncResult = runCatching {
                requireManagedSavedCanvas(
                    state.geoJsonSyncCoordinator.retrySync(
                        userId = userId,
                        regionId = savedCanvas.regionId,
                        canvasId = savedCanvas.id,
                    ),
                )
            }
            syncResult.onSuccess { updatedCanvas ->
                callbacks.updateCanvasInfoSavedCanvas(savedCanvas, updatedCanvas)
                callbacks.syncSavedCanvasToDrafts(savedCanvas.regionId, updatedCanvas)
                callbacks.refreshSavedCanvases(savedCanvas.regionId)
                showShortToast(
                    state.context,
                    buildSavedCanvasRetrySyncSuccessMessage(),
                )
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to retry canvas sync.", error)
                showShortToast(
                    state.context,
                    error.message ?: "Couldn't sync this plan right now.",
                )
            }
            onComplete()
        }
    },
    onCanvasSyncConflictActionRequested = { savedCanvas, action ->
        if (action == com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictAction.COPY_AND_SYNC &&
            !savedCanvas.canCopyOrExportCloudDocument()
        ) {
            showShortToast(
                state.context,
                "Copying and exporting are disabled for this shared plan.",
            )
            return@MapScreenDialogEvents
        }
        val userId = state.currentUserId ?: return@MapScreenDialogEvents
        state.coroutineScope.launch {
            val syncResult = runCatching {
                requireManagedSavedCanvas(
                    state.geoJsonSyncCoordinator.resolveConflict(
                        userId = userId,
                        regionId = savedCanvas.regionId,
                        canvasId = savedCanvas.id,
                        action = action,
                    ),
                )
            }
            syncResult.onSuccess { updatedCanvas ->
                callbacks.updateCanvasInfoSavedCanvas(savedCanvas, updatedCanvas)
                callbacks.syncSavedCanvasToDrafts(savedCanvas.regionId, updatedCanvas)
                callbacks.refreshSavedCanvases(savedCanvas.regionId)
                if (action == com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictAction.SYNC_LOCAL &&
                    updatedCanvas.cloud.syncStatus == SavedCanvasCloudSyncStatus.CONFLICT
                ) {
                    showShortToast(
                        state.context,
                        "This plan changed locally and in the cloud. Review the conflict before syncing.",
                    )
                } else {
                    showShortToast(
                        state.context,
                        buildSavedCanvasConflictResolutionSuccessMessage(action),
                    )
                }
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to resolve canvas sync conflict.", error)
                showShortToast(
                    state.context,
                    error.message ?: "Couldn't resolve sync right now.",
                )
            }
        }
    },
    onDismissRecordingPicker = callbacks.dismissRecordingPicker,
    onRecordingImportRequested = {
        state.activityLaunchers.importRecordingDocument()
    },
    onRecordingSelected = { savedRecording ->
        openSavedRecordingFromPicker(
            context = state.context,
            coroutineScope = state.coroutineScope,
            routeGpxRepository = state.routeGpxRepository,
            savedRecording = savedRecording,
            startTrackingOnDisplay = false,
            state = state.savedRouteSelectionState,
            callbacks = callbacks.savedRouteSelectionCallbacks,
        )
    },
    onRecordingTrackRequested = { savedRecording ->
        openSavedRecordingFromPicker(
            context = state.context,
            coroutineScope = state.coroutineScope,
            routeGpxRepository = state.routeGpxRepository,
            savedRecording = savedRecording,
            startTrackingOnDisplay = true,
            state = state.savedRouteSelectionState,
            callbacks = callbacks.savedRouteSelectionCallbacks,
        )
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
    onRecordingInfoRequested = callbacks.openSavedRecordingInfoEditor,
    onRecordingSyncEnableRequested = { savedRecording, onComplete ->
        val userId = state.currentUserId
        if (userId == null) {
            onComplete()
        } else state.coroutineScope.launch {
            val result = runCatching {
                state.activityCloudSyncCoordinator.enableSync(userId, savedRecording)
            }
            result.onSuccess { syncState ->
                callbacks.refreshSavedRecordings(callbacks.resolveCurrentRecordingRegionId())
                showShortToast(
                    state.context,
                    syncState.lastError ?: "Activity sync ${
                        syncState.status.name.lowercase().replace('_', ' ')
                    }.",
                )
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to enable activity sync.", error)
                showShortToast(state.context, error.message ?: "Couldn't enable sync right now.")
            }
            onComplete()
        }
    },
    onRecordingSyncRetryRequested = { savedRecording, onComplete ->
        val userId = state.currentUserId
        if (userId == null) {
            onComplete()
        } else state.coroutineScope.launch {
            val result = runCatching {
                state.activityCloudSyncCoordinator.retrySync(userId, savedRecording)
            }
            result.onSuccess { syncState ->
                callbacks.refreshSavedRecordings(callbacks.resolveCurrentRecordingRegionId())
                showShortToast(
                    state.context,
                    syncState.lastError ?: "Activity sync ${
                        syncState.status.name.lowercase().replace('_', ' ')
                    }.",
                )
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to retry activity sync.", error)
                showShortToast(
                    state.context,
                    error.message ?: "Couldn't sync this activity right now."
                )
            }
            onComplete()
        }
    },
    onRecordingSyncDisableRequested = { savedRecording, onComplete ->
        val userId = state.currentUserId
        if (userId == null) {
            onComplete()
        } else state.coroutineScope.launch {
            val result = runCatching {
                state.activityCloudSyncCoordinator.disableSync(userId, savedRecording)
            }
            result.onSuccess {
                callbacks.refreshSavedRecordings(callbacks.resolveCurrentRecordingRegionId())
                showShortToast(state.context, "Sync disabled. Cloud copy deleted.")
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to disable activity sync.", error)
                showShortToast(state.context, error.message ?: "Couldn't disable sync right now.")
            }
            onComplete()
        }
    },
    onCloudActivityOpenRequested = { summary ->
        openCloudOnlyActivity(state, callbacks, summary)
    },
    onCloudActivityRestoreRequested = { summary, onComplete ->
        restoreCloudOnlyActivity(
            state = state,
            callbacks = callbacks,
            summary = summary,
            onComplete = onComplete,
        )
    },
    onCloudActivityRestoreFromInfoRequested = { summary, onComplete ->
        restoreCloudOnlyActivityFromInfo(state, callbacks, summary, onComplete)
    },
    onRecordingDeleteRequested = { savedRecording, deleteCloudCopy ->
        val regionId = callbacks.resolveCurrentRecordingRegionId()
        val userId = state.currentUserId
        if (regionId != null && userId != null) {
            state.coroutineScope.launch {
                withContext(Dispatchers.IO) {
                    state.activityCloudSyncCoordinator.deleteActivity(
                        userId = userId,
                        recording = savedRecording,
                        deleteCloudCopy = deleteCloudCopy,
                    )
                }
                callbacks.refreshSavedRecordings(regionId)
            }
        }
    },
    onCanvasInfoTitleChange = callbacks.setCanvasInfoTitle,
    onCanvasInfoNotesChange = callbacks.setCanvasInfoNotes,
    onCanvasInfoSavedCanvasUpdated = { updatedCanvas ->
        val previousCanvas = callbacks.getCanvasInfoEditor()?.savedCanvas ?: updatedCanvas
        callbacks.updateCanvasInfoSavedCanvas(previousCanvas, updatedCanvas)
        callbacks.syncSavedCanvasToDrafts(updatedCanvas.regionId, updatedCanvas)
        state.coroutineScope.launch {
            callbacks.refreshSavedCanvases(updatedCanvas.regionId)
        }
    },
    onCanvasInfoRestoreCloudOnlyPlan = {
        val summary = callbacks.getCanvasInfoEditor()?.cloudOnlyPlan ?: return@MapScreenDialogEvents
        restoreCloudOnlyPlanFromInfo(state, callbacks, summary)
    },
    onCanvasInfoSaveCommunityPlan = {
        val userId = state.currentUserId ?: return@MapScreenDialogEvents
        val regionId = state.activeCanvasRegionId ?: return@MapScreenDialogEvents
        val name = callbacks.getCanvasInfoTitle().trim()
        if (name.isEmpty()) return@MapScreenDialogEvents
        state.coroutineScope.launch {
            runCatching {
                state.geoJsonSyncCoordinator.saveCanvasAndScheduleSync(
                    userId = userId,
                    regionId = regionId,
                    canvasId = null,
                    name = name,
                    notes = callbacks.getCanvasInfoNotes(),
                    drawings = state.drawingCanvasState.snapshotDrawings(),
                )
            }.onSuccess {
                callbacks.refreshSavedCanvases(regionId)
                callbacks.dismissCanvasInfoEditor()
                showShortToast(state.context, "Plan saved.")
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to save community plan.", error)
                showShortToast(state.context, error.message ?: "Couldn't save this plan.")
            }
        }
    },
    onCanvasInfoSaveSharedCopy = {
        val userId = state.currentUserId ?: return@MapScreenDialogEvents
        val editor = callbacks.getCanvasInfoEditor() ?: return@MapScreenDialogEvents
        val savedCanvas = editor.savedCanvas
        val regionId = savedCanvas?.regionId ?: state.activeCanvasRegionId
        ?: return@MapScreenDialogEvents
        val name = callbacks.getCanvasInfoTitle().trim().ifEmpty {
            savedCanvas?.name ?: "Shared plan copy"
        }
        val notes = callbacks.getCanvasInfoNotes()
        val drawings = savedCanvas?.drawings ?: state.drawingCanvasState.snapshotDrawings()
        val canSaveCopy = savedCanvas?.canCopyOrExportCloudDocument()
            ?: editor.cloudOnlyPlan?.canCopyOrExport()
            ?: true
        if (!canSaveCopy) {
            showShortToast(
                state.context,
                "Copying and exporting are disabled for this shared plan.",
            )
            return@MapScreenDialogEvents
        }
        state.coroutineScope.launch {
            runCatching {
                state.geoJsonSyncCoordinator.saveCanvasAndScheduleSync(
                    userId = userId,
                    regionId = regionId,
                    canvasId = null,
                    name = name,
                    notes = notes,
                    drawings = drawings,
                )
            }.onSuccess {
                callbacks.refreshSavedCanvases(regionId)
                showShortToast(state.context, "Plan copy saved.")
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to save shared plan copy.", error)
                showShortToast(state.context, error.message ?: "Couldn't save a copy.")
            }
        }
    },
    onCanvasLeftSharedPlan = {
        val userId = state.currentUserId ?: return@MapScreenDialogEvents
        val sharedCanvas = callbacks.getCanvasInfoEditor()
            ?.savedCanvas
            ?.takeIf { it.isSharedPlan() }
        callbacks.dismissCanvasInfoEditor()
        state.coroutineScope.launch {
            if (sharedCanvas != null) {
                runCatching {
                    state.canvasRepository.deleteCanvas(
                        userId = userId,
                        regionId = sharedCanvas.regionId,
                        canvasId = sharedCanvas.id,
                    )
                }.onSuccess {
                    callbacks.detachDeletedCanvasFromDrafts(
                        sharedCanvas.regionId,
                        sharedCanvas.id,
                    )
                }
            }
            runCatching {
                state.geoJsonSyncCoordinator.reconcileLibraryCanvases(
                    userId = userId,
                    regionRoot = state.rootNavRegion,
                )
            }
            callbacks.refreshSavedCanvases(state.activeCanvasRegionId)
            showShortToast(state.context, "Left shared plan.")
        }
    },
    onDismissCanvasInfo = { requestCanvasInfoDismiss(state, callbacks) },
    onConfirmCanvasInfo = {
        confirmCanvasInfo(
            state = state,
            callbacks = callbacks,
        )
    },
    onRecordingInfoTitleChange = callbacks.setRecordingInfoTitle,
    onRecordingInfoNotesChange = callbacks.setRecordingInfoNotes,
    onLoadRecordingInfoStats = {
        val editor = state.recordingInfoEditor ?: return@MapScreenDialogEvents
        if (state.recordingInfoStatsState == RecordingInfoStatsState.Loading) {
            return@MapScreenDialogEvents
        }
        val savedRecording = editor.savedRecording ?: return@MapScreenDialogEvents

        loadedRecordingInfoStatsFromDisplayedRoute(
            savedRecordingId = savedRecording.id,
            displayedSavedRoute = state.displayedSavedRoute,
        )?.let { loadedStats ->
            callbacks.setRecordingInfoStatsState(loadedStats)
            return@MapScreenDialogEvents
        }

        callbacks.setRecordingInfoStatsState(RecordingInfoStatsState.Loading)
        state.coroutineScope.launch {
            val loadedState = withContext(Dispatchers.IO) {
                loadRecordingInfoStatsFromRepository(
                    savedRecording = savedRecording,
                    routeGpxRepository = state.routeGpxRepository,
                )
            }
            callbacks.setRecordingInfoStatsState(loadedState)
        }
    },
    onDismissRecordingInfo = { requestRecordingInfoDismiss(callbacks) },
    onConfirmRecordingInfo = {
        confirmRecordingInfo(
            state = state,
            callbacks = callbacks,
        )
    },
    onDismissInfoChanges = { callbacks.setPendingInfoDismissTarget(null) },
    onConfirmInfoChangesSave = { confirmPendingInfoDismissSave(state, callbacks) },
    onConfirmInfoChangesDiscard = { discardPendingInfoDismiss(state, callbacks) },
    onDismissUnsavedCanvasChanges = callbacks.cancelPendingCanvasClose,
    onConfirmUnsavedCanvasSave = {
        val regionId = state.activeCanvasRegionId
        val userId = state.currentUserId
        val saveDecision = resolveCanvasCloseSaveDecision(
            currentCanvasId = state.currentCanvasSourceId,
            currentCanvasName = state.currentCanvasName,
            savedCanvases = state.savedCanvases,
        )
        val saveMode = resolveCanvasSaveMode(
            savedCanvas = currentSavedCanvasForSave(state),
            cloudOnlyOrigin = state.drawingCanvasSession.currentCloudOnlyOrigin,
        )
        if (regionId != null &&
            userId != null &&
            saveDecision.shouldOverwriteCurrent &&
            !saveMode.requiresCopy
        ) {
            val drawingsToSave = state.drawingCanvasState.snapshotDrawings()
            callbacks.setShowUnsavedCanvasChangesDialog(false)
            state.coroutineScope.launch {
                val savedCanvas = state.geoJsonSyncCoordinator.saveCanvasAndScheduleSync(
                    userId = userId,
                    regionId = regionId,
                    canvasId = state.currentCanvasSourceId,
                    name = saveDecision.requestedName,
                    notes = state.currentCanvasNotes,
                    drawings = drawingsToSave,
                    cloudOnlyOrigin = state.drawingCanvasSession.currentCloudOnlyOrigin,
                )
                applySavedCanvasSaveResult(
                    state = state,
                    callbacks = callbacks,
                    regionId = regionId,
                    savedCanvas = savedCanvas,
                )
            }
        } else {
            openSaveCanvasDialog(
                currentCanvasName = resolveCanvasCloseDialogPrefillName(
                    currentCanvasId = state.currentCanvasSourceId,
                    currentCanvasName = state.currentCanvasName,
                    savedCanvases = state.savedCanvases,
                ),
                setSaveCanvasName = callbacks.setSaveCanvasName,
                setShowSaveCanvasDialog = callbacks.setShowSaveCanvasDialog,
            )
            callbacks.setShowUnsavedCanvasChangesDialog(false)
        }
    },
    onConfirmUnsavedCanvasDiscard = callbacks.continuePendingCanvasClose,
    onSaveCanvasNameChange = callbacks.setSaveCanvasName,
    onDismissSaveCanvas = {
        callbacks.setShowSaveCanvasDialog(false)
        callbacks.cancelPendingCanvasClose()
    },
    onConfirmSaveCanvas = { cloudOnlySaveDestination, syncLocalCopy ->
        val regionId = state.activeCanvasRegionId
        val userId = state.currentUserId
        val requestedName = state.saveCanvasName.trim()
        if (regionId != null && userId != null && requestedName.isNotEmpty()) {
            val drawingsToSave = state.drawingCanvasState.snapshotDrawings()
            val currentSavedCanvas = currentSavedCanvasForSave(state)
            val saveMode = resolveCanvasSaveMode(
                savedCanvas = currentSavedCanvas,
                cloudOnlyOrigin = state.drawingCanvasSession.currentCloudOnlyOrigin,
            )
            val effectiveSaveDestination = saveMode.resolveDestination(cloudOnlySaveDestination)
            val canCreateCopy = currentSavedCanvas?.canCopyOrExportCloudDocument()
                ?: state.drawingCanvasSession.currentCloudOnlyOrigin?.let {
                    GEOJSON_DOCUMENT_RESTRICTION_COPY !in it.restrictions
                }
                ?: true
            if (!canCreateCopy &&
                (saveMode.requiresCopy ||
                        effectiveSaveDestination ==
                        com.dmcdev.yama.draw.CloudOnlySaveDestination.CREATE_LOCAL_COPY)
            ) {
                showShortToast(
                    state.context,
                    "Copying and exporting are disabled for this shared plan.",
                )
                return@MapScreenDialogEvents
            }
            val canvasIdForSave = if (!canCreateCopy && currentSavedCanvas != null) {
                currentSavedCanvas.id
            } else if (saveMode.requiresCopy && currentSavedCanvas != null) {
                currentSavedCanvas.id
            } else {
                resolveCanvasIdForSave(
                    currentCanvasId = state.currentCanvasSourceId,
                    currentCanvasName = state.currentCanvasName,
                    requestedName = requestedName,
                )
            }
            state.coroutineScope.launch {
                val savedCanvas = state.geoJsonSyncCoordinator.saveCanvasAndScheduleSync(
                    userId = userId,
                    regionId = regionId,
                    canvasId = canvasIdForSave,
                    name = requestedName,
                    notes = state.currentCanvasNotes,
                    drawings = drawingsToSave,
                    cloudOnlyOrigin = state.drawingCanvasSession.currentCloudOnlyOrigin,
                    cloudOnlySaveDestination = effectiveSaveDestination,
                    syncLocalCopy = syncLocalCopy,
                )
                applySavedCanvasSaveResult(
                    state = state,
                    callbacks = callbacks,
                    regionId = regionId,
                    savedCanvas = savedCanvas,
                    dismissSaveDialog = true,
                )
            }
        }
    },
    onRecordingTitleChange = callbacks.setRecordingTitle,
    onDismissSaveRoute = { callbacks.setShowSaveRouteDialog(false) },
    onConfirmSaveRoute = {
        val currentSnapshot = state.routeRecordingSession.currentState()
        val exportedAtEpochMillis = state.recordingSaveStartedAtEpochMillis
            ?: System.currentTimeMillis()
        val title = state.routeGpxRepository.resolveRouteTitle(
            requestedTitle = state.recordingTitle,
            exportedAtEpochMillis = exportedAtEpochMillis,
            regionName = currentSnapshot.regionMetadata?.regionName,
        )
        val fileName = state.routeGpxRepository.buildFileName(title)
        if (!canConfirmSaveRecordedRoute(currentSnapshot, fileName)) {
            Toast.makeText(
                state.context,
                state.context.getString(R.string.route_recording_pause_before_saving),
                Toast.LENGTH_SHORT,
            ).show()
        } else {
            state.coroutineScope.launch {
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
                        val savedFile = state.routeGpxRepository.saveRoute(
                            userId = userId,
                            route = state.routeRecordingSession.snapshotRoute(
                                name = title,
                                exportedAtEpochMillis = exportedAtEpochMillis,
                                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                            ),
                            requestedFileName = fileName,
                        )
                        state.routeGpxRepository.listAllSavedRecordingsForUser(userId)
                            .firstOrNull { it.backingFile == savedFile }
                            ?.let { recording ->
                                state.activityCloudSyncCoordinator.onLocalRecordingSaved(
                                    userId,
                                    recording,
                                )
                            }
                        savedFile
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
    onDismissDrawingStatsSheet = {
        dismissDrawingInfoSheet(
            sheetState = state.drawingStatsSheetState,
            drawingCanvasState = state.drawingCanvasState,
            callbacks = callbacks,
        )
    },
    onDrawingInfoTitleChange = { title ->
        callbacks.getDrawingStatsSheetState()?.let { sheetState ->
            callbacks.setDrawingStatsSheetState(sheetState.copy(title = title))
        }
    },
    onDrawingInfoNotesChange = { notes ->
        callbacks.getDrawingStatsSheetState()?.let { sheetState ->
            callbacks.setDrawingStatsSheetState(sheetState.copy(notes = notes))
        }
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

private fun requestCanvasInfoDismiss(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
) {
    confirmCanvasInfo(state, callbacks)
}

internal fun dismissDrawingInfoSheet(
    sheetState: DrawingStatsSheetState?,
    drawingCanvasState: DrawingCanvasState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
) {
    applyDrawingInfoChanges(
        sheetState = callbacks.getDrawingStatsSheetState() ?: sheetState,
        drawingCanvasState = drawingCanvasState,
    )
    callbacks.setDrawingStatsSheetState(null)
}

private fun requestRecordingInfoDismiss(
    callbacks: MapScreenDialogEventBuilderCallbacks,
) {
    val editor = callbacks.getRecordingInfoEditor()
    val title = callbacks.getRecordingInfoTitle()
    val notes = callbacks.getRecordingInfoNotes()
    if (
        hasRecordingInfoChanges(
            editor = editor,
            title = title,
            notes = notes,
        )
    ) {
        callbacks.setPendingInfoDismissTarget(PendingInfoDismissTarget.Recording)
    } else {
        callbacks.dismissRecordingInfoEditor()
    }
}

private fun confirmPendingInfoDismissSave(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
) {
    callbacks.setPendingInfoDismissTarget(null)
    if (state.pendingInfoDismissTarget == PendingInfoDismissTarget.Recording) {
        confirmRecordingInfo(state, callbacks)
    }
}

private fun discardPendingInfoDismiss(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
) {
    callbacks.setPendingInfoDismissTarget(null)
    if (state.pendingInfoDismissTarget == PendingInfoDismissTarget.Recording) {
        callbacks.dismissRecordingInfoEditor()
    }
}

internal fun applyDrawingInfoChanges(
    sheetState: DrawingStatsSheetState?,
    drawingCanvasState: DrawingCanvasState,
) {
    sheetState ?: return
    if (!sheetState.isEditable) {
        return
    }
    if (!canConfirmDrawingInfo(sheetState.editor, sheetState.title)) {
        return
    }

    if (!hasDrawingInfoChanges(
            editor = sheetState.editor,
            title = sheetState.title,
            notes = sheetState.notes,
        )
    ) {
        return
    }

    drawingCanvasState.updateDrawingInfo(
        drawingId = sheetState.drawing.id,
        title = sheetState.title,
        notes = sheetState.notes,
    )
}

private fun confirmCanvasInfo(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
) {
    val editor = callbacks.getCanvasInfoEditor()
    val title = callbacks.getCanvasInfoTitle()
    val notes = callbacks.getCanvasInfoNotes()
    if (!canConfirmCanvasInfo(editor, title)) {
        return
    }
    when (editor) {
        null -> Unit
        else -> when (editor.target) {
            CanvasInfoEditorTarget.Draft -> {
                applyDraftCanvasInfoToSession(
                    drawingCanvasSession = state.drawingCanvasSession,
                    regionId = state.activeCanvasRegionId,
                    sourceCanvasId = state.currentCanvasSourceId,
                    title = title,
                    notes = notes,
                )
                callbacks.dismissCanvasInfoEditor()
            }

            CanvasInfoEditorTarget.SavedCanvas -> {
                val regionId = state.activeCanvasRegionId
                val userId = state.currentUserId
                val requestedTitle = title.trim()
                val savedCanvas = requireNotNull(editor.savedCanvas)
                val hasChanges = hasCanvasInfoChanges(
                    editor = editor,
                    currentCanvasName = state.currentCanvasName,
                    currentCanvasNotes = state.currentCanvasNotes,
                    title = title,
                    notes = notes,
                )
                if (!hasChanges) {
                    callbacks.dismissCanvasInfoEditor()
                } else if (regionId != null &&
                    userId != null &&
                    requestedTitle.isNotEmpty()
                ) {
                    state.coroutineScope.launch {
                        val updatedCanvas = state.geoJsonSyncCoordinator.saveCanvasAndScheduleSync(
                            userId = userId,
                            regionId = regionId,
                            canvasId = savedCanvas.id,
                            name = requestedTitle,
                            notes = notes,
                            drawings = savedCanvas.drawings,
                        )
                        callbacks.updateCanvasInfoSavedCanvas(savedCanvas, updatedCanvas)
                        callbacks.syncSavedCanvasToDrafts(regionId, updatedCanvas)
                        callbacks.refreshSavedCanvases(regionId)
                    }
                }
            }
        }
    }
}

private fun currentSavedCanvasForSave(
    state: MapScreenDialogEventBuilderState,
): SavedCanvas? = state.currentCanvasSourceId?.let { sourceId ->
    state.savedCanvases.firstOrNull { it.id == sourceId }
}

private suspend fun applySavedCanvasSaveResult(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
    regionId: String,
    savedCanvas: SavedCanvas,
    dismissSaveDialog: Boolean = false,
) {
    state.drawingCanvasSession.currentCanvasSourceId = savedCanvas.id
    state.drawingCanvasSession.currentCanvasInfo = savedCanvas.info
    state.drawingCanvasSession.currentCanvasBaseline =
        com.dmcdev.yama.draw.baselineFromSavedCanvas(savedCanvas)
    state.drawingCanvasSession.markCurrentCanvasPersistent()
    state.drawingCanvasSession.wipCanvasesByRegion[regionId] =
        callbacks.snapshotCurrentDraft(savedCanvas.id, savedCanvas.name)
    callbacks.refreshSavedCanvases(regionId)
    if (dismissSaveDialog) callbacks.setShowSaveCanvasDialog(false)
    callbacks.continuePendingCanvasClose()
}

private fun confirmRecordingInfo(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
) {
    val editor = callbacks.getRecordingInfoEditor()
    val title = callbacks.getRecordingInfoTitle()
    val notes = callbacks.getRecordingInfoNotes()
    val savedRecording = editor?.savedRecording
    val regionId = callbacks.resolveCurrentRecordingRegionId()
    val userId = state.currentUserId
    val requestedTitle = title.trim()
    if (saveCloudOnlyRecordingInfo(state, callbacks, editor, title, notes)) return
    if (savedRecording != null &&
        regionId != null &&
        userId != null &&
        canConfirmRecordingInfo(editor, title)
    ) {
        val hasChanges = hasRecordingInfoChanges(
            editor = editor,
            title = title,
            notes = notes,
        )
        if (!hasChanges) {
            callbacks.dismissRecordingInfoEditor()
        } else {
            state.coroutineScope.launch {
                val updatedRecording = withContext(Dispatchers.IO) {
                    val updated = state.routeGpxRepository.updateSavedRecordingInfo(
                        userId = userId,
                        recording = savedRecording,
                        requestedName = requestedTitle,
                        requestedNotes = notes,
                    )
                    state.activityCloudSyncCoordinator.updateAfterLocalEdit(
                        userId = userId,
                        previousRecording = savedRecording,
                        updatedRecording = updated,
                        forceSync = editor.syncOnApply,
                    )
                    updated
                }
                callbacks.setDisplayedSavedRoute(
                    applyUpdatedRecordingInfoToDisplayedSavedRoute(
                        displayedSavedRoute = state.displayedSavedRoute,
                        originalRecordingId = savedRecording.id,
                        updatedRecording = updatedRecording,
                    ),
                )
                callbacks.refreshSavedRecordings(regionId)
                callbacks.dismissRecordingInfoEditor()
            }
        }
    }
}
