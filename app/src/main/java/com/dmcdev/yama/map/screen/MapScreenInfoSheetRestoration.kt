package com.dmcdev.yama.map.screen

import androidx.compose.runtime.saveable.Saver
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.replaceManagedSavedCanvas
import com.dmcdev.yama.map.screen.route.DisplayedSavedRoute
import com.dmcdev.yama.record.SavedRouteRecording

internal data class CanvasInfoEditorRestoreState(
    val target: CanvasInfoEditorTarget,
    val savedCanvasId: String? = null,
    val savedCanvasRegionId: String? = null,
    val isEditable: Boolean = true,
) {
    companion object {
        val Saver: Saver<CanvasInfoEditorRestoreState?, Any> = Saver(
            save = { state ->
                state?.let {
                    listOf(
                        it.target.name,
                        it.savedCanvasId.orEmpty(),
                        it.savedCanvasRegionId.orEmpty(),
                        it.isEditable.toString(),
                    )
                }
            },
            restore = { saved ->
                val values = saved as? List<*> ?: return@Saver null
                CanvasInfoEditorRestoreState(
                    target = enumValueOf<CanvasInfoEditorTarget>(values[0] as String),
                    savedCanvasId = (values[1] as String).ifBlank { null },
                    savedCanvasRegionId = (values[2] as String).ifBlank { null },
                    isEditable = values.getOrNull(3)?.toString()?.toBooleanStrictOrNull() ?: true,
                )
            },
        )
    }
}

internal data class RecordingInfoEditorRestoreState(
    val recordingId: String,
) {
    companion object {
        val Saver: Saver<RecordingInfoEditorRestoreState?, Any> = Saver(
            save = { state -> state?.let { listOf(it.recordingId) } },
            restore = { saved ->
                val values = saved as? List<*> ?: return@Saver null
                RecordingInfoEditorRestoreState(recordingId = values[0] as String)
            },
        )
    }
}

internal data class DrawingStatsSheetRestoreState(
    val drawingId: String,
    val title: String,
    val notes: String,
    val isEditable: Boolean = true,
) {
    companion object {
        val Saver: Saver<DrawingStatsSheetRestoreState?, Any> = Saver(
            save = { state ->
                state?.let {
                    listOf(
                        it.drawingId,
                        it.title,
                        it.notes,
                        it.isEditable.toString()
                    )
                }
            },
            restore = { saved ->
                val values = saved as? List<*> ?: return@Saver null
                DrawingStatsSheetRestoreState(
                    drawingId = values[0] as String,
                    title = values[1] as String,
                    notes = values[2] as String,
                    isEditable = values.getOrNull(3)?.toString()?.toBooleanStrictOrNull() ?: true,
                )
            },
        )
    }
}

internal fun CanvasInfoEditorSession.toRestoreState(): CanvasInfoEditorRestoreState =
    CanvasInfoEditorRestoreState(
        target = target,
        savedCanvasId = savedCanvas?.id,
        savedCanvasRegionId = savedCanvas?.regionId,
        isEditable = isEditable,
    )

internal fun RecordingInfoEditorSession.toRestoreState(): RecordingInfoEditorRestoreState =
    RecordingInfoEditorRestoreState(recordingId = savedRecording.id)

internal fun DrawingStatsSheetState.toRestoreState(): DrawingStatsSheetRestoreState =
    DrawingStatsSheetRestoreState(
        drawingId = drawing.id,
        title = title,
        notes = notes,
        isEditable = isEditable,
    )

internal fun restoreCanvasInfoEditor(
    restoreState: CanvasInfoEditorRestoreState?,
    savedCanvases: List<SavedCanvas>,
): CanvasInfoEditorSession? = when (restoreState?.target) {
    null -> null
    CanvasInfoEditorTarget.Draft -> CanvasInfoEditorSession(
        target = CanvasInfoEditorTarget.Draft,
        isEditable = restoreState.isEditable,
    )

    CanvasInfoEditorTarget.SavedCanvas -> {
        savedCanvases.firstOrNull { savedCanvas ->
            savedCanvas.id == restoreState.savedCanvasId &&
                    savedCanvas.regionId == restoreState.savedCanvasRegionId
        }?.let { savedCanvas ->
            CanvasInfoEditorSession(
                target = CanvasInfoEditorTarget.SavedCanvas,
                savedCanvas = savedCanvas,
                isEditable = restoreState.isEditable,
            )
        }
    }
}

internal fun retainOpenCanvasInfoEditor(
    currentEditor: CanvasInfoEditorSession?,
    restoredEditor: CanvasInfoEditorSession?,
): CanvasInfoEditorSession? = restoredEditor ?: currentEditor

internal fun restoreRecordingInfoEditor(
    restoreState: RecordingInfoEditorRestoreState?,
    displayedSavedRoute: DisplayedSavedRoute?,
    savedRecordings: List<SavedRouteRecording>,
): RecordingInfoEditorSession? {
    val recordingId = restoreState?.recordingId ?: return null
    val savedRecording = displayedSavedRoute?.recording?.takeIf { it.id == recordingId }
        ?: savedRecordings.firstOrNull { it.id == recordingId }
        ?: return null
    return RecordingInfoEditorSession(savedRecording)
}

internal fun restoreDrawingStatsSheet(
    restoreState: DrawingStatsSheetRestoreState?,
    drawings: List<MapDrawing>,
    lineElevationState: DrawingStatsLineElevationState = DrawingStatsLineElevationState.Idle,
): DrawingStatsSheetState? {
    val state = restoreState ?: return null
    val drawing = drawings.firstOrNull { it.id == state.drawingId } ?: return null
    return DrawingStatsSheetState(
        drawing = drawing,
        title = state.title,
        notes = state.notes,
        isEditable = state.isEditable,
        lineElevationState = lineElevationState,
    )
}

internal fun MapScreenUiState.updateCanvasInfoEditorSession(
    editor: CanvasInfoEditorSession?,
) {
    canvasInfoEditor.value = editor
    canvasInfoEditorRestoreState.value = editor?.toRestoreState()
}

internal fun MapScreenUiState.applyManagedSavedCanvas(
    previousCanvas: SavedCanvas,
    updatedCanvas: SavedCanvas,
) {
    savedCanvases.value = savedCanvases.value.replaceManagedSavedCanvas(
        previousCanvas = previousCanvas,
        updatedCanvas = updatedCanvas,
    )
    val currentEditor = canvasInfoEditor.value
    if (currentEditor?.savedCanvas?.id == previousCanvas.id &&
        currentEditor.savedCanvas.regionId == previousCanvas.regionId
    ) {
        updateCanvasInfoEditorSession(currentEditor.copy(savedCanvas = updatedCanvas))
    }
}

internal fun MapScreenUiState.updateRecordingInfoEditorSession(
    editor: RecordingInfoEditorSession?,
) {
    recordingInfoEditor.value = editor
    recordingInfoEditorRestoreState.value = editor?.toRestoreState()
}

internal fun MapScreenUiState.updateDrawingStatsSheet(
    sheetState: DrawingStatsSheetState?,
) {
    drawingStatsSheetState.value = sheetState
    drawingStatsSheetRestoreState.value = sheetState?.toRestoreState()
    drawingStatsLineElevationState.value =
        sheetState?.lineElevationState ?: DrawingStatsLineElevationState.Idle
}
