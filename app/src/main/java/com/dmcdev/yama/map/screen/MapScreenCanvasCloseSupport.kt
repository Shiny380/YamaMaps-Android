package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.CanvasDraft
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.baselineFromSavedCanvas
import com.dmcdev.yama.draw.resolveCanvasIdForSave

internal data class PendingCanvasCloseAction(
    val continueClose: () -> Unit,
)

internal fun hasUnsavedCanvasChanges(
    drawingCanvasSession: DrawingCanvasSessionState,
): Boolean {
    val currentDraft = drawingCanvasSession.snapshotCurrentDraft()
    val baseline = drawingCanvasSession.currentCanvasBaseline
    return currentDraft.drawings != baseline.drawings ||
            currentDraft.info != baseline.info
}

internal fun requestCanvasCloseIfDirty(
    drawingCanvasSession: DrawingCanvasSessionState,
    savedCanvases: List<SavedCanvas>,
    setPendingCanvasCloseAction: (PendingCanvasCloseAction?) -> Unit,
    setShowUnsavedCanvasChangesDialog: (Boolean) -> Unit,
    continueClose: () -> Unit,
) {
    if (!hasUnsavedCanvasChanges(drawingCanvasSession)) {
        continueClose()
        return
    }
    setPendingCanvasCloseAction(PendingCanvasCloseAction(continueClose))
    setShowUnsavedCanvasChangesDialog(true)
}

internal fun continuePendingCanvasClose(
    pendingCanvasCloseAction: PendingCanvasCloseAction?,
    setPendingCanvasCloseAction: (PendingCanvasCloseAction?) -> Unit,
    setShowUnsavedCanvasChangesDialog: (Boolean) -> Unit,
) {
    val action = pendingCanvasCloseAction ?: return
    setPendingCanvasCloseAction(null)
    setShowUnsavedCanvasChangesDialog(false)
    action.continueClose()
}

internal fun cancelPendingCanvasClose(
    setPendingCanvasCloseAction: (PendingCanvasCloseAction?) -> Unit,
    setShowUnsavedCanvasChangesDialog: (Boolean) -> Unit,
) {
    setPendingCanvasCloseAction(null)
    setShowUnsavedCanvasChangesDialog(false)
}

internal data class CanvasCloseSaveDecision(
    val shouldOverwriteCurrent: Boolean,
    val requestedName: String,
)

internal fun resolveCanvasCloseSaveDecision(
    currentCanvasId: String?,
    currentCanvasName: String?,
    savedCanvases: List<SavedCanvas>,
): CanvasCloseSaveDecision {
    val savedCanvas = resolveSavedCanvas(currentCanvasId, savedCanvases)
    val normalizedCurrentName = currentCanvasName?.trim().orEmpty()
    val fallbackSavedName = savedCanvas?.name?.trim().orEmpty()
    val requestedName = normalizedCurrentName.ifEmpty { fallbackSavedName }
    val shouldOverwriteCurrent = currentCanvasId != null &&
            requestedName.isNotEmpty() &&
            savedCanvas != null &&
            (
                    normalizedCurrentName.isEmpty() ||
                            resolveCanvasIdForSave(
                                currentCanvasId = currentCanvasId,
                                currentCanvasName = savedCanvas.name,
                                requestedName = requestedName,
                            ) != null
                    )
    return CanvasCloseSaveDecision(
        shouldOverwriteCurrent = shouldOverwriteCurrent,
        requestedName = requestedName,
    )
}

internal fun resolveCanvasCloseDialogPrefillName(
    currentCanvasId: String?,
    currentCanvasName: String?,
    savedCanvases: List<SavedCanvas>,
): String {
    val normalizedCurrentName = currentCanvasName?.trim().orEmpty()
    if (normalizedCurrentName.isNotEmpty()) return currentCanvasName.orEmpty()
    return resolveSavedCanvas(currentCanvasId, savedCanvases)?.name.orEmpty()
}

internal fun shouldOpenPlanReadOnly(
    canEdit: Boolean,
    canCopyOrExport: Boolean,
): Boolean = !canEdit || !canCopyOrExport

internal fun shouldStartBlankPlanForPlanning(
    canEdit: Boolean,
    canCopyOrExport: Boolean,
): Boolean = !canEdit && !canCopyOrExport

internal fun requestNewCanvasWithCloseCheck(
    regionId: String?,
    drawingCanvasSession: DrawingCanvasSessionState,
    requestCanvasCloseIfDirty: (() -> Unit) -> Unit,
    clearTrackedLine: () -> Unit,
    dismissPicker: () -> Unit,
    enterDrawSession: () -> Unit,
) {
    if (regionId == null) return
    requestCanvasCloseIfDirty {
        clearTrackedLine()
        drawingCanvasSession.clearActiveCanvas(resetHistory = true)
        drawingCanvasSession.wipCanvasesByRegion[regionId] = CanvasDraft()
        dismissPicker()
        enterDrawSession()
    }
}

internal fun requestSavedCanvasOpenWithCloseCheck(
    regionId: String?,
    currentCanvasSourceId: String?,
    savedCanvas: SavedCanvas,
    requestCanvasCloseIfDirty: (() -> Unit) -> Unit,
    clearTrackedLine: () -> Unit,
    loadCanvas: (SavedCanvas) -> Unit,
    onCurrentCanvasOpened: (() -> Unit)? = null,
    dismissPicker: () -> Unit,
    enterDrawSession: () -> Unit,
) {
    if (regionId == null) return
    if (savedCanvas.id == currentCanvasSourceId) {
        onCurrentCanvasOpened?.invoke()
        dismissPicker()
        enterDrawSession()
        return
    }
    requestCanvasCloseIfDirty {
        clearTrackedLine()
        loadCanvas(savedCanvas)
        dismissPicker()
        enterDrawSession()
    }
}

internal fun loadSavedCanvasIntoSession(
    regionId: String,
    savedCanvas: SavedCanvas,
    drawingCanvasSession: DrawingCanvasSessionState,
) {
    drawingCanvasSession.canvasState.loadCanvas(savedCanvas.drawings)
    val baseline = baselineFromSavedCanvas(savedCanvas)
    drawingCanvasSession.currentCanvasSourceId = savedCanvas.id
    drawingCanvasSession.currentCanvasInfo = savedCanvas.info
    drawingCanvasSession.currentCanvasBaseline = baseline
    drawingCanvasSession.wipCanvasesByRegion[regionId] = CanvasDraft(
        sourceCanvasId = savedCanvas.id,
        info = savedCanvas.info,
        drawings = savedCanvas.drawings,
        baseline = baseline,
    )
}

private fun resolveSavedCanvas(
    canvasId: String?,
    savedCanvases: List<SavedCanvas>,
): SavedCanvas? = canvasId?.let { targetId ->
    savedCanvases.firstOrNull { it.id == targetId }
}
