package com.dmcdev.yama.map.screen

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dmcdev.yama.draw.CanvasCopyDialog
import com.dmcdev.yama.draw.CanvasDrawingStats
import com.dmcdev.yama.draw.CanvasExportDialog
import com.dmcdev.yama.draw.CanvasInfoDialog
import com.dmcdev.yama.draw.CanvasPickerSheet
import com.dmcdev.yama.draw.CanvasSaveDialog
import com.dmcdev.yama.draw.CanvasSaveMode
import com.dmcdev.yama.draw.CloudOnlySaveDestination
import com.dmcdev.yama.draw.DrawingExportFormat
import com.dmcdev.yama.draw.DrawingStatsSheet
import com.dmcdev.yama.draw.ExportScope
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.cloud.CanvasPublishController
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.cloud.GeoJsonSharingCloudDataSource
import com.dmcdev.yama.draw.cloud.GeoJsonSharingProFeature
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictAction
import com.dmcdev.yama.draw.cloud.isSharedPlan
import com.dmcdev.yama.draw.savedplan.GeoJsonSyncConflictDialog
import com.dmcdev.yama.draw.savedplan.buildLibraryCanvasSyncUiState
import com.dmcdev.yama.draw.savedplan.buildLibraryDisableSyncDialogCopy
import com.dmcdev.yama.record.ActivityCloudSyncControls
import com.dmcdev.yama.record.ActivityCloudSyncUiState
import com.dmcdev.yama.record.RecordingCancelDialog
import com.dmcdev.yama.record.RecordingPickerSheet
import com.dmcdev.yama.record.RecordingSaveDialog
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import com.dmcdev.yama.ui.ActionConfirmationDialog
import com.dmcdev.yama.ui.EntityInfoDialog
import com.dmcdev.yama.ui.EntityInfoDialogStrings
import com.dmcdev.yama.ui.EntityInfoSectionDivider
import com.dmcdev.yama.ui.LibraryDeleteConfirmationDialog

internal data class MapScreenDialogState(
    val showCanvasPicker: Boolean,
    val savedCanvases: List<SavedCanvas>,
    val currentCanvasId: String?,
    val canvasRegionName: String?,
    val hasWipCanvas: Boolean,
    val cloudOnlyPlans: List<GeoJsonPrivateDocumentListItem>,
    val canvasInfoEditor: CanvasInfoEditorSession?,
    val canvasInfoStats: CanvasDrawingStats?,
    val canvasInfoTitle: String,
    val canvasInfoNotes: String,
    val canvasPublishController: CanvasPublishController,
    val currentUserId: String?,
    val sharingDataSource: GeoJsonSharingCloudDataSource,
    val showRecordingPicker: Boolean,
    val savedRecordings: List<SavedRouteRecording>,
    val recordingSyncById: Map<String, ActivityCloudSyncUiState>,
    val cloudOnlyActivities: List<ActivityCloudSummary>,
    val canSyncActivities: Boolean,
    val onActivitySyncLocked: () -> Unit,
    val recordingRegionName: String?,
    val recordingInfoEditor: RecordingInfoEditorSession?,
    val recordingInfoStatsState: RecordingInfoStatsState,
    val recordingInfoTitle: String,
    val recordingInfoNotes: String,
    val showCollabPlanDialog: Boolean,
    val pendingInfoDismissTarget: PendingInfoDismissTarget?,
    val canConfirmPendingInfoDismissSave: Boolean,
    val showUnsavedCanvasChangesDialog: Boolean,
    val showSaveCanvasDialog: Boolean,
    val saveCanvasName: String,
    val canvasSaveMode: CanvasSaveMode,
    val showSaveRouteDialog: Boolean,
    val recordingTitle: String,
    val showRecordingCancelDialog: Boolean,
    val drawingStatsSheetState: DrawingStatsSheetState?,
    val exportDialogContext: ExportDialogContext?,
    val exportScope: ExportScope,
    val exportFormat: DrawingExportFormat,
    val exportFileName: String,
    val profileAvatarUrlForPath: (String?) -> String? = { null },
    val canCopyOrExportCurrentCanvas: Boolean = true,
    val currentUserHasActivePro: Boolean = false,
    val onSharingProFeatureRequired: (GeoJsonSharingProFeature) -> Unit = {},
)

internal data class MapScreenDialogEvents(
    val onDismissCanvasPicker: () -> Unit,
    val onNewCanvas: () -> Unit,
    val onOpenWipCanvas: () -> Unit,
    val onCanvasImportRequested: () -> Unit,
    val onCanvasSelected: (SavedCanvas) -> Unit,
    val onCanvasExportRequested: (SavedCanvas) -> Unit,
    val onCanvasInfoRequested: (SavedCanvas) -> Unit,
    val onCanvasDeleteRequested: (SavedCanvas, Boolean) -> Unit,
    val onCloudPlanOpenRequested: (GeoJsonPrivateDocumentListItem) -> Unit,
    val onCloudPlanRestoreRequested: (GeoJsonPrivateDocumentListItem, () -> Unit) -> Unit,
    val onCanvasSyncEnableRequested: (SavedCanvas, () -> Unit) -> Unit,
    val onCanvasSyncDisableRequested: (SavedCanvas, () -> Unit) -> Unit,
    val onCanvasSyncRetryRequested: (SavedCanvas, () -> Unit) -> Unit,
    val onCanvasSyncConflictActionRequested: (SavedCanvas, GeoJsonSyncConflictAction) -> Unit,
    val onDismissRecordingPicker: () -> Unit,
    val onRecordingImportRequested: () -> Unit,
    val onRecordingSelected: (SavedRouteRecording) -> Unit,
    val onRecordingTrackRequested: (SavedRouteRecording) -> Unit,
    val onRecordingExportRequested: (SavedRouteRecording) -> Unit,
    val onRecordingInfoRequested: (SavedRouteRecording) -> Unit,
    val onRecordingDeleteRequested: (SavedRouteRecording, Boolean) -> Unit,
    val onRecordingSyncEnableRequested: (SavedRouteRecording, () -> Unit) -> Unit,
    val onRecordingSyncRetryRequested: (SavedRouteRecording, () -> Unit) -> Unit,
    val onRecordingSyncDisableRequested: (SavedRouteRecording, () -> Unit) -> Unit,
    val onCloudActivityOpenRequested: (ActivityCloudSummary) -> Unit,
    val onCloudActivityRestoreRequested: (ActivityCloudSummary, () -> Unit) -> Unit,
    val onCloudActivityRestoreFromInfoRequested: (ActivityCloudSummary, () -> Unit) -> Unit,
    val onCanvasInfoTitleChange: (String) -> Unit,
    val onCanvasInfoNotesChange: (String) -> Unit,
    val onCanvasInfoSavedCanvasUpdated: (SavedCanvas) -> Unit,
    val onCanvasInfoRestoreCloudOnlyPlan: () -> Unit,
    val onCanvasInfoSaveCommunityPlan: () -> Unit,
    val onCanvasInfoSaveSharedCopy: () -> Unit,
    val onCanvasLeftSharedPlan: () -> Unit,
    val onDismissCanvasInfo: () -> Unit,
    val onConfirmCanvasInfo: () -> Unit,
    val onRecordingInfoTitleChange: (String) -> Unit,
    val onRecordingInfoNotesChange: (String) -> Unit,
    val onLoadRecordingInfoStats: () -> Unit,
    val onDismissRecordingInfo: () -> Unit,
    val onConfirmRecordingInfo: () -> Unit,
    val onDismissCollabPlanDialog: () -> Unit,
    val onDismissInfoChanges: () -> Unit,
    val onConfirmInfoChangesSave: () -> Unit,
    val onConfirmInfoChangesDiscard: () -> Unit,
    val onDismissUnsavedCanvasChanges: () -> Unit,
    val onConfirmUnsavedCanvasSave: () -> Unit,
    val onConfirmUnsavedCanvasDiscard: () -> Unit,
    val onSaveCanvasNameChange: (String) -> Unit,
    val onDismissSaveCanvas: () -> Unit,
    val onConfirmSaveCanvas: (CloudOnlySaveDestination, Boolean) -> Unit,
    val onRecordingTitleChange: (String) -> Unit,
    val onDismissSaveRoute: () -> Unit,
    val onConfirmSaveRoute: () -> Unit,
    val onDismissRecordingCancel: () -> Unit,
    val onConfirmRecordingCancel: () -> Unit,
    val onDismissDrawingStatsSheet: () -> Unit,
    val onDrawingInfoTitleChange: (String) -> Unit,
    val onDrawingInfoNotesChange: (String) -> Unit,
    val onExportScopeChange: (ExportScope) -> Unit,
    val onExportFormatChange: (DrawingExportFormat) -> Unit,
    val onExportFileNameChange: (String) -> Unit,
    val onDismissExportDialog: () -> Unit,
    val onConfirmExportDialog: () -> Unit,
    val onCanvasCopyRequested: (SavedCanvas, String, Boolean) -> Unit = { _, _, _ -> },
)

@Composable
internal fun MapScreenDialogs(
    state: MapScreenDialogState,
    events: MapScreenDialogEvents,
) {
    var pendingCanvasDelete by remember { mutableStateOf<SavedCanvas?>(null) }
    var pendingRecordingDelete by remember { mutableStateOf<SavedRouteRecording?>(null) }
    var deleteCloudCopy by remember { mutableStateOf(false) }
    var syncingCanvasId by remember { mutableStateOf<String?>(null) }
    var syncingRecordingId by remember { mutableStateOf<String?>(null) }
    var pendingCanvasCopy by remember { mutableStateOf<SavedCanvas?>(null) }
    var pendingCanvasDisableSync by remember { mutableStateOf<SavedCanvas?>(null) }
    var pendingCanvasConflict by remember { mutableStateOf<SavedCanvas?>(null) }
    var restoringPlanIds by remember { mutableStateOf(emptySet<String>()) }
    var restoringActivityIds by remember { mutableStateOf(emptySet<String>()) }

    fun runActivitySyncIfAllowed(action: () -> Unit) {
        if (state.canSyncActivities) action() else state.onActivitySyncLocked()
    }

    if (state.showCanvasPicker) {
        CanvasPickerSheet(
            canvases = state.savedCanvases,
            currentCanvasId = state.currentCanvasId,
            regionName = state.canvasRegionName,
            hasWipCanvas = state.hasWipCanvas,
            onDismiss = events.onDismissCanvasPicker,
            onNewCanvas = events.onNewCanvas,
            onOpenWipCanvas = events.onOpenWipCanvas,
            onCanvasImportRequested = events.onCanvasImportRequested,
            onCanvasSelected = events.onCanvasSelected,
            onCanvasExportRequested = events.onCanvasExportRequested,
            onCanvasCopyRequested = { pendingCanvasCopy = it },
            onCanvasInfoRequested = events.onCanvasInfoRequested,
            onCanvasDeleteRequested = { canvas ->
                deleteCloudCopy = false
                pendingCanvasDelete = canvas
            },
            cloudOnlyPlans = state.cloudOnlyPlans,
            restoringPlanIds = restoringPlanIds,
            onCloudPlanOpenRequested = events.onCloudPlanOpenRequested,
            currentUserId = state.currentUserId,
            onCloudPlanRestoreRequested = { summary ->
                restoringPlanIds += summary.documentId
                events.onCloudPlanRestoreRequested(summary) {
                    restoringPlanIds -= summary.documentId
                }
            },
        )
    }
    if (state.showRecordingPicker) {
        RecordingPickerSheet(
            recordings = state.savedRecordings,
            regionName = state.recordingRegionName,
            syncByRecordingId = state.recordingSyncById,
            cloudOnlyActivities = state.cloudOnlyActivities,
            restoringActivityIds = restoringActivityIds,
            onDismiss = events.onDismissRecordingPicker,
            onRecordingImportRequested = events.onRecordingImportRequested,
            onRecordingSelected = events.onRecordingSelected,
            onRecordingTrackRequested = events.onRecordingTrackRequested,
            onRecordingExportRequested = events.onRecordingExportRequested,
            onRecordingInfoRequested = events.onRecordingInfoRequested,
            onRecordingDeleteRequested = { recording ->
                deleteCloudCopy = false
                pendingRecordingDelete = recording
            },
            onCloudActivityOpenRequested = { summary ->
                runActivitySyncIfAllowed { events.onCloudActivityOpenRequested(summary) }
            },
            onCloudActivityRestoreRequested = { summary ->
                runActivitySyncIfAllowed {
                    restoringActivityIds += summary.activityId
                    events.onCloudActivityRestoreRequested(summary) {
                        restoringActivityIds -= summary.activityId
                    }
                }
            },
        )
    }
    state.canvasInfoEditor?.let { canvasInfoEditor ->
        CanvasInfoDialog(
            title = state.canvasInfoTitle,
            notes = state.canvasInfoNotes,
            confirmLabel = canvasInfoConfirmLabel(
                editor = canvasInfoEditor,
                title = state.canvasInfoTitle,
                notes = state.canvasInfoNotes,
            ),
            requireNonBlankTitle = canvasInfoEditor.editorConfig.requiresNonBlankTitle,
            stats = requireNotNull(state.canvasInfoStats),
            savedCanvas = canvasInfoEditor.savedCanvas,
            isSyncActionRunning = canvasInfoEditor.savedCanvas?.id == syncingCanvasId,
            publishController = state.canvasPublishController,
            publishedAuthor = canvasInfoEditor.communityPublishedAuthor,
            avatarUrlForPath = state.profileAvatarUrlForPath,
            canEdit = canvasInfoEditor.isEditable,
            onSavedCanvasUpdated = events.onCanvasInfoSavedCanvasUpdated,
            onRestoreCloudOnlyPlan = canvasInfoEditor.cloudOnlyPlan?.let {
                events.onCanvasInfoRestoreCloudOnlyPlan
            },
            onSaveCommunityPlan = if (canvasInfoEditor.isCommunityPublished) {
                events.onCanvasInfoSaveCommunityPlan
            } else {
                null
            },
            onCreateSavedPlanCopy = canvasInfoEditor.savedCanvas?.let { savedCanvas ->
                {
                    events.onDismissCanvasInfo()
                    pendingCanvasCopy = savedCanvas
                }
            },
            onSaveSharedPlanCopy = if (canvasInfoEditor.savedCanvas == null) {
                events.onCanvasInfoSaveSharedCopy
            } else {
                null
            },
            cloudOnlyPlan = canvasInfoEditor.cloudOnlyPlan,
            currentUserId = state.currentUserId,
            sharingDataSource = state.sharingDataSource,
            currentUserHasActivePro = state.currentUserHasActivePro,
            onSharingProFeatureRequired = { feature ->
                events.onDismissCanvasInfo()
                state.onSharingProFeatureRequired(feature)
            },
            onLeftSharedPlan = events.onCanvasLeftSharedPlan,
            onEnableSyncRequested = canvasInfoEditor.savedCanvas?.let { savedCanvas ->
                {
                    syncingCanvasId = savedCanvas.id
                    events.onCanvasSyncEnableRequested(savedCanvas) { syncingCanvasId = null }
                }
            },
            onDisableSyncRequested = canvasInfoEditor.savedCanvas?.let { savedCanvas ->
                { pendingCanvasDisableSync = savedCanvas }
            },
            onRetrySyncRequested = canvasInfoEditor.savedCanvas?.let { savedCanvas ->
                {
                    syncingCanvasId = savedCanvas.id
                    events.onCanvasSyncRetryRequested(savedCanvas) { syncingCanvasId = null }
                }
            },
            onResolveSyncRequested = canvasInfoEditor.savedCanvas?.let { savedCanvas ->
                {
                    if (savedCanvas.cloud.syncStatus == SavedCanvasCloudSyncStatus.OUT_OF_DATE) {
                        events.onCanvasSyncConflictActionRequested(
                            savedCanvas,
                            GeoJsonSyncConflictAction.SYNC_LOCAL,
                        )
                    } else {
                        pendingCanvasConflict = savedCanvas
                    }
                }
            },
            onTitleChange = events.onCanvasInfoTitleChange,
            onNotesChange = events.onCanvasInfoNotesChange,
            onDismiss = events.onDismissCanvasInfo,
            onConfirm = events.onConfirmCanvasInfo,
        )
    }
    state.recordingInfoEditor?.let { recordingInfoEditor ->
        EntityInfoDialog(
            title = state.recordingInfoTitle,
            notes = state.recordingInfoNotes,
            confirmLabel = recordingInfoConfirmLabel(
                editor = recordingInfoEditor,
                title = state.recordingInfoTitle,
                notes = state.recordingInfoNotes,
            ),
            requireNonBlankTitle = recordingInfoEditor.editorConfig.requiresNonBlankTitle,
            strings = EntityInfoDialogStrings(
                dialogTitle = "Activity info",
                titleLabel = "Title",
                notesLabel = "Notes",
                emptyTitleLabel = "No title",
                emptyNotesLabel = "No notes",
                requiredTitleMessage = "Title is required for saved activities.",
                editContentDescription = "Edit activity info",
                stopEditingContentDescription = "Stop editing activity info",
            ),
            initiallyEditing = false,
            footerContent = {
                androidx.compose.foundation.layout.Column {
                    recordingInfoEditor.cloudSummary?.let { summary ->
                        EntityInfoSectionDivider()
                        TextButton(
                            enabled = summary.activityId !in restoringActivityIds,
                            onClick = {
                                runActivitySyncIfAllowed {
                                    restoringActivityIds += summary.activityId
                                    events.onCloudActivityRestoreFromInfoRequested(summary) {
                                        restoringActivityIds -= summary.activityId
                                    }
                                }
                            },
                        ) {
                            Text("Restore activity")
                        }
                    }
                    recordingInfoEditor.savedRecording?.let { savedRecording ->
                        val sync = state.recordingSyncById[savedRecording.id]
                            ?: com.dmcdev.yama.record.buildActivityCloudSyncUiState(null)
                        ActivityCloudSyncControls(
                            sync = sync,
                            isActionRunning = syncingRecordingId == savedRecording.id,
                            onEnableSyncRequested = {
                                if (!state.canSyncActivities) {
                                    state.onActivitySyncLocked()
                                } else {
                                    syncingRecordingId = savedRecording.id
                                    events.onRecordingSyncEnableRequested(savedRecording) {
                                        syncingRecordingId = null
                                    }
                                }
                            },
                            onRetrySyncRequested = {
                                if (!state.canSyncActivities) {
                                    state.onActivitySyncLocked()
                                } else {
                                    syncingRecordingId = savedRecording.id
                                    events.onRecordingSyncRetryRequested(savedRecording) {
                                        syncingRecordingId = null
                                    }
                                }
                            },
                            onDisableSyncRequested = {
                                syncingRecordingId = savedRecording.id
                                events.onRecordingSyncDisableRequested(savedRecording) {
                                    syncingRecordingId = null
                                }
                            },
                        )
                    }
                    RecordingInfoStatsFooter(
                        state = state.recordingInfoStatsState,
                        onLoad = events.onLoadRecordingInfoStats,
                    )
                }
            },
            onTitleChange = events.onRecordingInfoTitleChange,
            onNotesChange = events.onRecordingInfoNotesChange,
            onDismiss = events.onDismissRecordingInfo,
            onConfirm = events.onConfirmRecordingInfo,
        )
    }
    pendingCanvasDelete?.let { savedCanvas ->
        LibraryDeleteConfirmationDialog(
            itemLabel = "plan",
            deleteCloudCopy = deleteCloudCopy,
            showCloudCopyOption = savedCanvas.cloud.canDeletePrivateCloudCopy &&
                    !savedCanvas.isSharedPlan(),
            onDeleteCloudCopyChange = { deleteCloudCopy = it },
            onDismiss = { pendingCanvasDelete = null },
            onConfirm = {
                events.onCanvasDeleteRequested(
                    savedCanvas,
                    deleteCloudCopy && savedCanvas.cloud.canDeletePrivateCloudCopy &&
                            !savedCanvas.isSharedPlan(),
                )
                pendingCanvasDelete = null
            },
        )
    }
    pendingRecordingDelete?.let { recording ->
        LibraryDeleteConfirmationDialog(
            itemLabel = "activity",
            deleteCloudCopy = deleteCloudCopy,
            showCloudCopyOption = state.recordingSyncById[recording.id]?.canDeleteCloudCopy == true,
            onDeleteCloudCopyChange = { deleteCloudCopy = it },
            onDismiss = { pendingRecordingDelete = null },
            onConfirm = {
                events.onRecordingDeleteRequested(recording, deleteCloudCopy)
                pendingRecordingDelete = null
            },
        )
    }
    pendingCanvasDisableSync?.let { savedCanvas ->
        ActionConfirmationDialog(
            copy = buildLibraryDisableSyncDialogCopy(savedCanvas),
            onDismiss = { pendingCanvasDisableSync = null },
            onConfirm = {
                syncingCanvasId = savedCanvas.id
                events.onCanvasSyncDisableRequested(savedCanvas) { syncingCanvasId = null }
                pendingCanvasDisableSync = null
            },
        )
    }
    pendingCanvasConflict?.let { savedCanvas ->
        buildLibraryCanvasSyncUiState(savedCanvas).conflictPrompt?.let { prompt ->
            GeoJsonSyncConflictDialog(
                prompt = prompt,
                onDismiss = { pendingCanvasConflict = null },
                onActionSelected = { action ->
                    events.onCanvasSyncConflictActionRequested(savedCanvas, action)
                    pendingCanvasConflict = null
                },
            )
        }
    }
    if (state.showCollabPlanDialog) {
        AlertDialog(
            onDismissRequest = events.onDismissCollabPlanDialog,
            title = { Text("Collab Planning") },
            text = {
                Text(
                    "This feature is coming soon!\n\n" +
                            "Plan together with real-time collaborative editing.\n\n" +
                            "If you're excited to try this, send some feedback in the settings page."
                )
            },
            confirmButton = {
                TextButton(onClick = events.onDismissCollabPlanDialog) {
                    Text("Close")
                }
            },
        )
    }
    state.pendingInfoDismissTarget?.let {
        SaveChangesDialog(
            body = "Activity info has unsaved changes. Save before closing?",
            onDismiss = events.onDismissInfoChanges,
            onSave = events.onConfirmInfoChangesSave,
            onDiscard = events.onConfirmInfoChangesDiscard,
            saveEnabled = state.canConfirmPendingInfoDismissSave,
        )
    }
    if (state.showUnsavedCanvasChangesDialog) {
        SaveChangesDialog(
            title = "Save canvas changes?",
            body = "Current draft has unsaved changes. Save before closing it?",
            onDismiss = events.onDismissUnsavedCanvasChanges,
            onSave = events.onConfirmUnsavedCanvasSave,
            onDiscard = events.onConfirmUnsavedCanvasDiscard,
        )
    }
    pendingCanvasCopy?.let { source ->
        CanvasCopyDialog(
            sourceName = source.name,
            onDismiss = { pendingCanvasCopy = null },
            onConfirm = { name, enableSync ->
                pendingCanvasCopy = null
                events.onCanvasCopyRequested(source, name, enableSync)
            },
        )
    }
    if (state.showSaveCanvasDialog) {
        CanvasSaveDialog(
            canvasName = state.saveCanvasName,
            onCanvasNameChange = events.onSaveCanvasNameChange,
            onDismiss = events.onDismissSaveCanvas,
            onConfirm = events.onConfirmSaveCanvas,
            saveMode = state.canvasSaveMode,
            canCreateCopy = state.canCopyOrExportCurrentCanvas,
        )
    }
    if (state.showSaveRouteDialog) {
        RecordingSaveDialog(
            recordingTitle = state.recordingTitle,
            onRecordingTitleChange = events.onRecordingTitleChange,
            onDismiss = events.onDismissSaveRoute,
            onConfirm = events.onConfirmSaveRoute,
        )
    }
    if (state.showRecordingCancelDialog) {
        RecordingCancelDialog(
            onDismiss = events.onDismissRecordingCancel,
            onConfirm = events.onConfirmRecordingCancel,
        )
    }
    state.drawingStatsSheetState?.let { sheetState ->
        DrawingStatsSheet(
            drawing = sheetState.drawing,
            title = sheetState.title,
            notes = sheetState.notes,
            requireNonBlankTitle = sheetState.editor.editorConfig.requiresNonBlankTitle,
            canEdit = sheetState.isEditable,
            focusTitleOnOpen = sheetState.focusTitleOnOpen,
            lineElevationState = sheetState.lineElevationState,
            onTitleChange = events.onDrawingInfoTitleChange,
            onNotesChange = events.onDrawingInfoNotesChange,
            onDismiss = events.onDismissDrawingStatsSheet,
        )
    }
    state.exportDialogContext?.let { exportDialogContext ->
        val canExportSelectedDrawingAsGpx =
            exportDialogContext.selectedDrawingSupportsGpx &&
                    state.exportScope == ExportScope.SelectedDrawing
        CanvasExportDialog(
            exportScope = state.exportScope,
            availableScopes = exportDialogContext.availableScopes,
            hasSelectedDrawing = exportDialogContext.hasSelectedDrawing,
            showFormatOptions = canExportSelectedDrawingAsGpx,
            hasActiveStroke = exportDialogContext.hasActiveStroke,
            exportFormat = state.exportFormat,
            exportFileName = state.exportFileName,
            onExportScopeChange = events.onExportScopeChange,
            onExportFormatChange = events.onExportFormatChange,
            onExportFileNameChange = events.onExportFileNameChange,
            onDismiss = events.onDismissExportDialog,
            onConfirm = events.onConfirmExportDialog,
        )
    }
}

@Composable
private fun SaveChangesDialog(
    body: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    saveEnabled: Boolean = true,
    title: String = "Save changes?",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = saveEnabled,
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            androidx.compose.foundation.layout.Row {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                TextButton(onClick = onDiscard) {
                    Text("Discard")
                }
            }
        },
    )
}
