package com.dmcdev.yama.map.screen

import androidx.compose.runtime.Composable
import com.dmcdev.yama.draw.CanvasExportDialog
import com.dmcdev.yama.draw.CanvasInfoDialog
import com.dmcdev.yama.draw.CanvasPickerSheet
import com.dmcdev.yama.draw.CanvasSaveDialog
import com.dmcdev.yama.draw.DrawingExportFormat
import com.dmcdev.yama.draw.ExportScope
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.record.RecordingCancelDialog
import com.dmcdev.yama.record.RecordingPickerSheet
import com.dmcdev.yama.record.RecordingRenameDialog
import com.dmcdev.yama.record.RecordingSaveDialog
import com.dmcdev.yama.record.SavedRouteRecording

internal data class MapScreenDialogState(
    val showCanvasPicker: Boolean,
    val savedCanvases: List<SavedCanvas>,
    val currentCanvasId: String?,
    val canvasRegionName: String?,
    val hasWipCanvas: Boolean,
    val canvasInfoEditor: CanvasInfoEditorSession?,
    val canvasInfoTitle: String,
    val canvasInfoNotes: String,
    val showRecordingPicker: Boolean,
    val savedRecordings: List<SavedRouteRecording>,
    val recordingRegionName: String?,
    val showSaveCanvasDialog: Boolean,
    val saveCanvasName: String,
    val pendingRecordingRename: SavedRouteRecording?,
    val renameRouteFileName: String,
    val showSaveRouteDialog: Boolean,
    val routeFileName: String,
    val showRecordingCancelDialog: Boolean,
    val exportDialogContext: ExportDialogContext?,
    val exportScope: ExportScope,
    val exportFormat: DrawingExportFormat,
    val exportFileName: String,
)

internal data class MapScreenDialogEvents(
    val onDismissCanvasPicker: () -> Unit,
    val onNewCanvas: () -> Unit,
    val onOpenWipCanvas: () -> Unit,
    val onCanvasImportRequested: () -> Unit,
    val onCanvasSelected: (SavedCanvas) -> Unit,
    val onCanvasExportRequested: (SavedCanvas) -> Unit,
    val onCanvasInfoRequested: (SavedCanvas) -> Unit,
    val onCanvasDeleteRequested: (SavedCanvas) -> Unit,
    val onDismissRecordingPicker: () -> Unit,
    val onRecordingImportRequested: () -> Unit,
    val onRecordingSelected: (SavedRouteRecording) -> Unit,
    val onRecordingTrackRequested: (SavedRouteRecording) -> Unit,
    val onRecordingExportRequested: (SavedRouteRecording) -> Unit,
    val onRecordingRenameRequested: (SavedRouteRecording) -> Unit,
    val onRecordingDeleteRequested: (SavedRouteRecording) -> Unit,
    val onCanvasInfoTitleChange: (String) -> Unit,
    val onCanvasInfoNotesChange: (String) -> Unit,
    val onDismissCanvasInfo: () -> Unit,
    val onConfirmCanvasInfo: () -> Unit,
    val onSaveCanvasNameChange: (String) -> Unit,
    val onDismissSaveCanvas: () -> Unit,
    val onConfirmSaveCanvas: () -> Unit,
    val onRenameRouteFileNameChange: (String) -> Unit,
    val onDismissRecordingRename: () -> Unit,
    val onConfirmRecordingRename: () -> Unit,
    val onRouteFileNameChange: (String) -> Unit,
    val onDismissSaveRoute: () -> Unit,
    val onConfirmSaveRoute: () -> Unit,
    val onDismissRecordingCancel: () -> Unit,
    val onConfirmRecordingCancel: () -> Unit,
    val onExportScopeChange: (ExportScope) -> Unit,
    val onExportFormatChange: (DrawingExportFormat) -> Unit,
    val onExportFileNameChange: (String) -> Unit,
    val onDismissExportDialog: () -> Unit,
    val onConfirmExportDialog: () -> Unit,
)

@Composable
internal fun MapScreenDialogs(
    state: MapScreenDialogState,
    events: MapScreenDialogEvents,
) {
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
            onCanvasInfoRequested = events.onCanvasInfoRequested,
            onCanvasDeleteRequested = events.onCanvasDeleteRequested,
        )
    }
    if (state.showRecordingPicker) {
        RecordingPickerSheet(
            recordings = state.savedRecordings,
            regionName = state.recordingRegionName,
            onDismiss = events.onDismissRecordingPicker,
            onRecordingImportRequested = events.onRecordingImportRequested,
            onRecordingSelected = events.onRecordingSelected,
            onRecordingTrackRequested = events.onRecordingTrackRequested,
            onRecordingExportRequested = events.onRecordingExportRequested,
            onRecordingRenameRequested = events.onRecordingRenameRequested,
            onRecordingDeleteRequested = events.onRecordingDeleteRequested,
        )
    }
    state.canvasInfoEditor?.let { canvasInfoEditor ->
        CanvasInfoDialog(
            title = state.canvasInfoTitle,
            notes = state.canvasInfoNotes,
            confirmLabel = canvasInfoEditor.confirmLabel,
            requireNonBlankTitle = canvasInfoEditor.requiresNonBlankTitle,
            onTitleChange = events.onCanvasInfoTitleChange,
            onNotesChange = events.onCanvasInfoNotesChange,
            onDismiss = events.onDismissCanvasInfo,
            onConfirm = events.onConfirmCanvasInfo,
        )
    }
    if (state.showSaveCanvasDialog) {
        CanvasSaveDialog(
            canvasName = state.saveCanvasName,
            onCanvasNameChange = events.onSaveCanvasNameChange,
            onDismiss = events.onDismissSaveCanvas,
            onConfirm = events.onConfirmSaveCanvas,
        )
    }
    state.pendingRecordingRename?.let {
        RecordingRenameDialog(
            routeFileName = state.renameRouteFileName,
            onRouteFileNameChange = events.onRenameRouteFileNameChange,
            onDismiss = events.onDismissRecordingRename,
            onConfirm = events.onConfirmRecordingRename,
        )
    }
    if (state.showSaveRouteDialog) {
        RecordingSaveDialog(
            routeFileName = state.routeFileName,
            onRouteFileNameChange = events.onRouteFileNameChange,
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
