package com.dmcdev.yama.library

import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.dmcdev.yama.PlanRegionResolver
import com.dmcdev.yama.draw.CanvasExportDialog
import com.dmcdev.yama.draw.CanvasInfoDialog
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.calculateCanvasDrawingStats
import com.dmcdev.yama.draw.cloud.CanvasPublishController
import com.dmcdev.yama.draw.findMatchingSavedCanvas
import com.dmcdev.yama.draw.normalizeDrawingExportFileName
import com.dmcdev.yama.draw.savedCanvasExportScopes
import com.dmcdev.yama.draw.savedplan.GeoJsonSyncConflictDialog
import com.dmcdev.yama.draw.savedplan.LibraryCanvasActionConfirmationDialog
import com.dmcdev.yama.draw.savedplan.buildLibraryCanvasSyncUiState
import com.dmcdev.yama.draw.savedplan.buildLibraryDisableSyncDialogCopy
import com.dmcdev.yama.draw.stripDrawingExportFileExtension
import com.dmcdev.yama.map.screen.CanvasInfoEditorSession
import com.dmcdev.yama.map.screen.ExportDialogContext
import com.dmcdev.yama.map.screen.PendingDrawingExportRequest
import com.dmcdev.yama.map.screen.PendingInfoDismissTarget
import com.dmcdev.yama.map.screen.RecordingInfoEditorSession
import com.dmcdev.yama.map.screen.RecordingInfoStatsFooter
import com.dmcdev.yama.map.screen.RecordingInfoStatsState
import com.dmcdev.yama.map.screen.canConfirmCanvasInfo
import com.dmcdev.yama.map.screen.canConfirmRecordingInfo
import com.dmcdev.yama.map.screen.canvasInfoConfirmLabel
import com.dmcdev.yama.map.screen.dismissCanvasInfoEditor
import com.dmcdev.yama.map.screen.dismissRecordingInfoEditor
import com.dmcdev.yama.map.screen.hasCanvasInfoChanges
import com.dmcdev.yama.map.screen.hasRecordingInfoChanges
import com.dmcdev.yama.map.screen.loadRecordingInfoStatsFromRepository
import com.dmcdev.yama.map.screen.openDrawingExportDialog
import com.dmcdev.yama.map.screen.openSavedCanvasInfoEditor
import com.dmcdev.yama.map.screen.openSavedRecordingInfoEditor
import com.dmcdev.yama.map.screen.recordingInfoConfirmLabel
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.ui.EntityInfoDialog
import com.dmcdev.yama.ui.EntityInfoDialogStrings
import com.dmcdev.yama.ui.LibraryDeleteConfirmationDialog
import com.dmcdev.yama.ui.LibrarySyncActionButton
import com.dmcdev.yama.ui.LibrarySyncActionStyle
import com.dmcdev.yama.ui.LibrarySyncStatusChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime

@Composable
internal fun LibraryRoute(
    userId: String?,
    availableRegionsRoot: NavRegion?,
    offlineRegions: List<OfflineRegionItem>,
    planRegionResolver: PlanRegionResolver,
    selectedTab: LibraryTab,
    onSelectedTabChange: (LibraryTab) -> Unit,
    onCanvasOpenRequested: (LibraryCanvasRow) -> Unit,
    onRecordingOpenRequested: (LibraryRecordingRow) -> Unit,
    onRecordingTrackRequested: (LibraryRecordingRow) -> Unit,
    canvasRepository: CanvasRepository,
    canvasPublishController: CanvasPublishController,
    libraryViewModel: LibraryViewModel,
    canSyncActivities: Boolean,
    onActivitySyncLocked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val routeGpxRepository = remember(context.applicationContext) {
        RouteGpxRepository(context.applicationContext)
    }

    val uiState by libraryViewModel.uiState.collectAsState()

    fun runActivitySyncIfAllowed(action: () -> Unit) {
        if (canSyncActivities) action() else onActivitySyncLocked()
    }

    var canvasInfoEditor by remember { mutableStateOf<CanvasInfoEditorSession?>(null) }
    var canvasInfoTitle by rememberSaveable { mutableStateOf("") }
    var canvasInfoNotes by rememberSaveable { mutableStateOf("") }
    var recordingInfoEditor by remember { mutableStateOf<RecordingInfoEditorSession?>(null) }
    var recordingInfoTitle by rememberSaveable { mutableStateOf("") }
    var recordingInfoNotes by rememberSaveable { mutableStateOf("") }
    var recordingInfoStatsState by remember {
        mutableStateOf<RecordingInfoStatsState>(RecordingInfoStatsState.Unloaded)
    }
    var pendingInfoDismissTarget by remember {
        mutableStateOf<PendingInfoDismissTarget?>(null)
    }

    var exportDialogContext by remember { mutableStateOf<ExportDialogContext?>(null) }
    var exportScope by remember { mutableStateOf(com.dmcdev.yama.draw.ExportScope.EntireCanvas) }
    var exportFormat by remember { mutableStateOf(com.dmcdev.yama.draw.DrawingExportFormat.GeoJson) }
    var exportFileName by rememberSaveable { mutableStateOf("") }
    var pendingCanvasExportRequest by remember {
        mutableStateOf<PendingDrawingExportRequest?>(null)
    }
    var pendingRecordingExportRequest by remember {
        mutableStateOf<LibraryPendingRecordingExportRequest?>(null)
    }
    var pendingCanvasDelete by remember { mutableStateOf<SavedCanvas?>(null) }
    var pendingRecordingDelete by remember { mutableStateOf<SavedRouteRecording?>(null) }
    var deleteCloudCopy by remember { mutableStateOf(false) }
    var pendingCanvasDisableSync by remember { mutableStateOf<SavedCanvas?>(null) }
    var pendingCanvasConflict by remember { mutableStateOf<SavedCanvas?>(null) }

    fun dismissCanvasInfoEditorState() {
        dismissCanvasInfoEditor(
            setCanvasInfoEditor = { canvasInfoEditor = it },
            setCanvasInfoTitle = { canvasInfoTitle = it },
            setCanvasInfoNotes = { canvasInfoNotes = it },
        )
    }

    fun dismissRecordingInfoEditorState() {
        dismissRecordingInfoEditor(
            setRecordingInfoEditor = { recordingInfoEditor = it },
            setRecordingInfoTitle = { recordingInfoTitle = it },
            setRecordingInfoNotes = { recordingInfoNotes = it },
            setRecordingInfoStatsState = { recordingInfoStatsState = it },
        )
    }

    fun refreshLibrary() {
        libraryViewModel.refreshLibrary()
    }

    fun showToast(message: String, feedback: LibraryToastFeedback? = null) {
        feedback?.let {
            val feedbackConstant = when (it) {
                LibraryToastFeedback.SyncSuccess -> HapticFeedbackConstants.CONFIRM
                LibraryToastFeedback.SyncError -> HapticFeedbackConstants.REJECT
            }
            view.performHapticFeedback(feedbackConstant)
        }
        Toast.makeText(
            context,
            message,
            if (feedback == null) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
        ).show()
    }

    LaunchedEffect(userId, availableRegionsRoot, offlineRegions) {
        libraryViewModel.loadLibrary(
            userId = userId,
            availableRegionsRoot = availableRegionsRoot,
            offlineRegions = offlineRegions,
        )
    }

    LaunchedEffect(libraryViewModel) {
        libraryViewModel.events.collect { event ->
            when (event) {
                is LibraryUiEvent.ShowToast -> showToast(event.message, event.feedback)
                is LibraryUiEvent.CanvasManaged -> {
                    val currentEditor = canvasInfoEditor
                    if (currentEditor?.savedCanvas?.id == event.previousCanvas.id &&
                        currentEditor.savedCanvas.regionId == event.previousCanvas.regionId
                    ) {
                        canvasInfoEditor = currentEditor.copy(savedCanvas = event.updatedCanvas)
                    }
                }

                LibraryUiEvent.DismissCanvasInfoEditor -> {
                    dismissCanvasInfoEditorState()
                    pendingInfoDismissTarget = null
                }

                LibraryUiEvent.DismissRecordingInfoEditor -> {
                    dismissRecordingInfoEditorState()
                    pendingInfoDismissTarget = null
                }
            }
        }
    }
    LaunchedEffect(uiState.content.canvasGroups, canvasInfoEditor?.savedCanvas) {
        val currentEditor = canvasInfoEditor ?: return@LaunchedEffect
        val currentCanvas = currentEditor.savedCanvas ?: return@LaunchedEffect
        val refreshedCanvas = uiState.content.canvasGroups
            .flatMap { group -> group.items }
            .map { row -> row.canvas }
            .findMatchingSavedCanvas(currentCanvas)
            ?: return@LaunchedEffect
        if (refreshedCanvas != currentCanvas) {
            canvasInfoEditor = currentEditor.copy(savedCanvas = refreshedCanvas)
        }
    }

    val activityLaunchers = rememberLibraryActivityLaunchers(
        context = context,
        canvasRepository = canvasRepository,
        routeGpxRepository = routeGpxRepository,
        currentUserId = userId,
        availableRegionsRoot = availableRegionsRoot,
        planRegionResolver = planRegionResolver,
        consumePendingCanvasExportRequest = {
            pendingCanvasExportRequest.also { pendingCanvasExportRequest = null }
        },
        consumePendingRecordingExportRequest = {
            pendingRecordingExportRequest.also { pendingRecordingExportRequest = null }
        },
        onCanvasImported = {
            onSelectedTabChange(LibraryTab.Canvases)
            refreshLibrary()
        },
        onRecordingImported = { result ->
            onSelectedTabChange(LibraryTab.Activities)
            libraryViewModel.onRecordingImported(result.result.recording)
        }
    )

    fun requestCanvasInfoDismiss() {
        if (
            hasCanvasInfoChanges(
                editor = canvasInfoEditor,
                currentCanvasName = null,
                currentCanvasNotes = "",
                title = canvasInfoTitle,
                notes = canvasInfoNotes,
            )
        ) {
            pendingInfoDismissTarget = PendingInfoDismissTarget.Canvas
        } else {
            dismissCanvasInfoEditorState()
        }
    }

    fun requestRecordingInfoDismiss() {
        if (
            hasRecordingInfoChanges(
                editor = recordingInfoEditor,
                title = recordingInfoTitle,
                notes = recordingInfoNotes,
            )
        ) {
            pendingInfoDismissTarget = PendingInfoDismissTarget.Recording
        } else {
            dismissRecordingInfoEditorState()
        }
    }

    fun confirmCanvasInfo() {
        val editor = canvasInfoEditor ?: return
        val savedCanvas = editor.savedCanvas ?: return
        val requestedTitle = canvasInfoTitle.trim()
        if (!canConfirmCanvasInfo(editor, canvasInfoTitle)) return
        val hasChanges = hasCanvasInfoChanges(
            editor = editor,
            currentCanvasName = null,
            currentCanvasNotes = "",
            title = canvasInfoTitle,
            notes = canvasInfoNotes,
        )
        if (!hasChanges) {
            dismissCanvasInfoEditorState()
            pendingInfoDismissTarget = null
            return
        }
        libraryViewModel.saveCanvasInfo(
            savedCanvas = savedCanvas,
            requestedTitle = requestedTitle,
            requestedNotes = canvasInfoNotes,
        )
    }

    fun confirmRecordingInfo() {
        val editor = recordingInfoEditor ?: return
        val requestedTitle = recordingInfoTitle.trim()
        if (!canConfirmRecordingInfo(editor, recordingInfoTitle)) return
        val hasChanges = hasRecordingInfoChanges(
            editor = editor,
            title = recordingInfoTitle,
            notes = recordingInfoNotes,
        )
        if (!hasChanges) {
            dismissRecordingInfoEditorState()
            pendingInfoDismissTarget = null
            return
        }
        libraryViewModel.updateRecordingInfo(
            recording = editor.savedRecording,
            requestedTitle = requestedTitle,
            requestedNotes = recordingInfoNotes,
        )
    }

    val state = LibraryScreenState(
        selectedTab = selectedTab,
        canImport = !userId.isNullOrBlank() && !uiState.isInitialLoadRunning,
        isLoading = uiState.isInitialLoadRunning,
        isRefreshing = uiState.isRemoteRefreshRunning,
        emptyMessage = when {
            uiState.localLoadErrorMessage != null -> requireNotNull(uiState.localLoadErrorMessage)
            selectedTab == LibraryTab.Activities ->
                "No saved activities across your regions yet."

            else -> "No saved canvases across your regions yet."
        },
        signedOutMessage = if (userId.isNullOrBlank()) {
            "Sign in to view and manage saved library items."
        } else {
            null
        },
        recordingGroups = uiState.content.recordingGroups,
        cloudOnlyActivities = uiState.content.cloudOnlyActivities,
        canvasGroups = uiState.content.canvasGroups,
        cloudOnlyPlans = uiState.content.cloudOnlyPlans,
        restoringPlanIds = uiState.restoringPlanIds,
        restoringActivityIds = uiState.restoringActivityIds,
    )

    LibraryScreen(
        state = state,
        onTabSelected = onSelectedTabChange,
        onImportClick = activityLaunchers.importDocument,
        onCanvasOpenRequested = onCanvasOpenRequested,
        onCanvasExportRequested = { row ->
            openDrawingExportDialog(
                drawings = row.canvas.drawings,
                metadata = com.dmcdev.yama.draw.ExportableCanvasMetadata(
                    regionId = row.regionId,
                    canvasName = row.canvas.name,
                    canvasNotes = row.canvas.notes,
                    canvasId = row.canvas.id,
                    exportedAt = OffsetDateTime.now().toString(),
                ),
                setExportDialogContext = { exportDialogContext = it },
                setExportFormat = { exportFormat = it },
                setExportScope = { exportScope = it },
                setExportFileName = { exportFileName = it },
                availableScopes = savedCanvasExportScopes(),
                hasSelectedDrawing = false,
                hasActiveStroke = false,
                initialScope = com.dmcdev.yama.draw.ExportScope.EntireCanvas,
            )
        },
        onCanvasInfoRequested = { row ->
            openSavedCanvasInfoEditor(
                savedCanvas = row.canvas,
                setCanvasInfoEditor = { canvasInfoEditor = it },
                setCanvasInfoTitle = { canvasInfoTitle = it },
                setCanvasInfoNotes = { canvasInfoNotes = it },
            )
        },
        onCanvasDeleteRequested = { row ->
            deleteCloudCopy = false
            pendingCanvasDelete = row.canvas
        },
        onCloudPlanRestoreRequested = libraryViewModel::restoreCloudPlan,
        onRecordingOpenRequested = onRecordingOpenRequested,
        onRecordingTrackRequested = onRecordingTrackRequested,
        onRecordingExportRequested = { row ->
            val suggestedFileName = row.recording.backingFile.name
                .takeIf { it.isNotBlank() }
                ?: "${row.recording.name}.gpx"
            pendingRecordingExportRequest = LibraryPendingRecordingExportRequest(
                fileName = suggestedFileName,
                recordingRow = row,
            )
            activityLaunchers.exportRecordingDocument(suggestedFileName)
        },
        onRecordingInfoRequested = { row ->
            openSavedRecordingInfoEditor(
                savedRecording = row.recording,
                displayedSavedRoute = null,
                setRecordingInfoEditor = { recordingInfoEditor = it },
                setRecordingInfoTitle = { recordingInfoTitle = it },
                setRecordingInfoNotes = { recordingInfoNotes = it },
                setRecordingInfoStatsState = { recordingInfoStatsState = it },
            )
        },
        onRecordingDeleteRequested = { row ->
            deleteCloudCopy = false
            pendingRecordingDelete = row.recording
        },
        onCloudActivityRestoreRequested = { summary ->
            runActivitySyncIfAllowed { libraryViewModel.restoreCloudActivity(summary) }
        },
        onRefreshRequested = libraryViewModel::refreshLibraryFromRemote,
        modifier = modifier,
    )

    pendingCanvasDelete?.let { savedCanvas ->
        LibraryDeleteConfirmationDialog(
            itemLabel = "plan",
            deleteCloudCopy = deleteCloudCopy,
            onDeleteCloudCopyChange = { deleteCloudCopy = it },
            onDismiss = { pendingCanvasDelete = null },
            onConfirm = {
                libraryViewModel.deleteCanvas(savedCanvas, deleteCloudCopy)
                pendingCanvasDelete = null
            },
        )
    }

    pendingRecordingDelete?.let { recording ->
        LibraryDeleteConfirmationDialog(
            itemLabel = "activity",
            deleteCloudCopy = deleteCloudCopy,
            onDeleteCloudCopyChange = { deleteCloudCopy = it },
            onDismiss = { pendingRecordingDelete = null },
            onConfirm = {
                libraryViewModel.deleteRecording(recording, deleteCloudCopy)
                pendingRecordingDelete = null
            },
        )
    }

    pendingCanvasDisableSync?.let { savedCanvas ->
        LibraryCanvasActionConfirmationDialog(
            copy = buildLibraryDisableSyncDialogCopy(savedCanvas),
            onDismiss = { pendingCanvasDisableSync = null },
            onConfirm = {
                libraryViewModel.disableCanvasSync(savedCanvas)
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
                    libraryViewModel.resolveCanvasConflict(savedCanvas, action)
                    pendingCanvasConflict = null
                },
            )
        }
    }

    canvasInfoEditor?.let { editor ->
        CanvasInfoDialog(
            title = canvasInfoTitle,
            notes = canvasInfoNotes,
            confirmLabel = canvasInfoConfirmLabel(
                editor = editor,
                title = canvasInfoTitle,
                notes = canvasInfoNotes,
            ),
            requireNonBlankTitle = editor.editorConfig.requiresNonBlankTitle,
            stats = calculateCanvasDrawingStats(editor.savedCanvas?.drawings.orEmpty()),
            savedCanvas = editor.savedCanvas,
            isSyncActionRunning = editor.savedCanvas?.id in uiState.syncingCanvasIds,
            publishController = canvasPublishController,
            onSavedCanvasUpdated = { updatedCanvas ->
                canvasInfoEditor = canvasInfoEditor?.copy(savedCanvas = updatedCanvas)
                refreshLibrary()
            },
            onEnableSyncRequested = editor.savedCanvas?.let { savedCanvas ->
                { libraryViewModel.enableCanvasSync(savedCanvas) }
            },
            onDisableSyncRequested = editor.savedCanvas?.let { savedCanvas ->
                { pendingCanvasDisableSync = savedCanvas }
            },
            onRetrySyncRequested = editor.savedCanvas?.let { savedCanvas ->
                { libraryViewModel.retryCanvasSync(savedCanvas) }
            },
            onResolveSyncRequested = editor.savedCanvas?.let { savedCanvas ->
                { pendingCanvasConflict = savedCanvas }
            },
            onTitleChange = { canvasInfoTitle = it },
            onNotesChange = { canvasInfoNotes = it },
            onDismiss = ::requestCanvasInfoDismiss,
            onConfirm = ::confirmCanvasInfo,
        )
    }

    recordingInfoEditor?.let { editor ->
        val sync = uiState.content.recordingGroups
            .asSequence()
            .flatMap { it.items.asSequence() }
            .firstOrNull { it.recording.id == editor.savedRecording.id }
            ?.sync
            ?: buildLibraryActivitySyncUiState(null)
        EntityInfoDialog(
            title = recordingInfoTitle,
            notes = recordingInfoNotes,
            confirmLabel = recordingInfoConfirmLabel(
                editor = editor,
                title = recordingInfoTitle,
                notes = recordingInfoNotes,
            ),
            requireNonBlankTitle = editor.editorConfig.requiresNonBlankTitle,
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
            footerContent = {
                Column {
                    LibrarySyncStatusChip(label = sync.label, style = sync.chipStyle)
                    sync.action?.let { action ->
                        LibrarySyncActionButton(
                            label = action.label,
                            style = if (action == LibraryActivitySyncAction.ENABLE) {
                                LibrarySyncActionStyle.EMPHASIZED
                            } else if (action == LibraryActivitySyncAction.DISABLE) {
                                LibrarySyncActionStyle.DESTRUCTIVE
                            } else {
                                LibrarySyncActionStyle.DEFAULT
                            },
                            isLoading = editor.savedRecording.id in uiState.syncingRecordingIds,
                            onClick = {
                                when (action) {
                                    LibraryActivitySyncAction.ENABLE -> {
                                        runActivitySyncIfAllowed {
                                            libraryViewModel.enableRecordingSync(editor.savedRecording)
                                        }
                                    }

                                    LibraryActivitySyncAction.RETRY -> {
                                        runActivitySyncIfAllowed {
                                            libraryViewModel.retryRecordingSync(editor.savedRecording)
                                        }
                                    }

                                    LibraryActivitySyncAction.DISABLE ->
                                        libraryViewModel.disableRecordingSync(editor.savedRecording)
                                }
                            },
                        )
                    }
                    RecordingInfoStatsFooter(
                        state = recordingInfoStatsState,
                        onLoad = {
                            val savedRecording = recordingInfoEditor?.savedRecording
                            if (
                                savedRecording != null &&
                                recordingInfoStatsState != RecordingInfoStatsState.Loading
                            ) {
                                recordingInfoStatsState = RecordingInfoStatsState.Loading
                                coroutineScope.launch {
                                    recordingInfoStatsState = withContext(Dispatchers.IO) {
                                        loadRecordingInfoStatsFromRepository(
                                            savedRecording = savedRecording,
                                            routeGpxRepository = routeGpxRepository,
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
            },
            onTitleChange = { recordingInfoTitle = it },
            onNotesChange = { recordingInfoNotes = it },
            onDismiss = ::requestRecordingInfoDismiss,
            onConfirm = ::confirmRecordingInfo,
        )
    }

    pendingInfoDismissTarget?.let { target ->
        LibrarySaveChangesDialog(
            body = when (target) {
                PendingInfoDismissTarget.Canvas ->
                    "Canvas info has unsaved changes. Save before closing?"

                PendingInfoDismissTarget.Recording ->
                    "Activity info has unsaved changes. Save before closing?"
            },
            saveEnabled = when (target) {
                PendingInfoDismissTarget.Canvas ->
                    canConfirmCanvasInfo(canvasInfoEditor, canvasInfoTitle)

                PendingInfoDismissTarget.Recording ->
                    canConfirmRecordingInfo(recordingInfoEditor, recordingInfoTitle)
            },
            onDismiss = { pendingInfoDismissTarget = null },
            onSave = {
                when (target) {
                    PendingInfoDismissTarget.Canvas -> confirmCanvasInfo()
                    PendingInfoDismissTarget.Recording -> confirmRecordingInfo()
                }
            },
            onDiscard = {
                when (target) {
                    PendingInfoDismissTarget.Canvas -> dismissCanvasInfoEditorState()
                    PendingInfoDismissTarget.Recording -> dismissRecordingInfoEditorState()
                }
                pendingInfoDismissTarget = null
            },
        )
    }

    exportDialogContext?.let { dialogContext ->
        val canExportSelectedDrawingAsGpx =
            dialogContext.selectedDrawingSupportsGpx &&
                    exportScope == com.dmcdev.yama.draw.ExportScope.SelectedDrawing
        CanvasExportDialog(
            exportScope = exportScope,
            availableScopes = dialogContext.availableScopes,
            hasSelectedDrawing = dialogContext.hasSelectedDrawing,
            showFormatOptions = canExportSelectedDrawingAsGpx,
            hasActiveStroke = dialogContext.hasActiveStroke,
            exportFormat = exportFormat,
            exportFileName = exportFileName,
            onExportScopeChange = { nextScope ->
                exportScope = nextScope
                exportFileName = stripDrawingExportFileExtension(
                    com.dmcdev.yama.draw.buildDrawingExportFileName(
                        regionId = dialogContext.metadata.regionId,
                        canvasName = dialogContext.metadata.canvasName,
                        selectedDrawingId = dialogContext.selectedDrawingId,
                        scope = nextScope,
                        format = exportFormat,
                    ),
                )
            },
            onExportFormatChange = { exportFormat = it },
            onExportFileNameChange = { exportFileName = stripDrawingExportFileExtension(it) },
            onDismiss = { exportDialogContext = null },
            onConfirm = {
                val requestFileName = exportFileName.trim()
                if (requestFileName.isEmpty()) return@CanvasExportDialog
                val resolvedFileName = normalizeDrawingExportFileName(
                    fileName = requestFileName,
                    format = exportFormat,
                )
                pendingCanvasExportRequest = PendingDrawingExportRequest(
                    drawings = dialogContext.drawings,
                    metadata = dialogContext.metadata.copy(
                        exportedAt = OffsetDateTime.now().toString(),
                    ),
                    format = exportFormat,
                    scope = exportScope,
                    selectedDrawingId = dialogContext.selectedDrawingId,
                    fileName = resolvedFileName,
                )
                exportDialogContext = null
                when (exportFormat) {
                    com.dmcdev.yama.draw.DrawingExportFormat.GeoJson ->
                        activityLaunchers.exportGeoJsonDocument(resolvedFileName)

                    com.dmcdev.yama.draw.DrawingExportFormat.Gpx ->
                        activityLaunchers.exportDrawingGpxDocument(resolvedFileName)
                }
            },
        )
    }
}

private val LibraryActivitySyncAction.label: String
    get() = when (this) {
        LibraryActivitySyncAction.ENABLE -> "Enable sync"
        LibraryActivitySyncAction.RETRY -> "Retry sync"
        LibraryActivitySyncAction.DISABLE -> "Disable sync"
    }

@Composable
private fun LibrarySaveChangesDialog(
    body: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    saveEnabled: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save changes?") },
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
