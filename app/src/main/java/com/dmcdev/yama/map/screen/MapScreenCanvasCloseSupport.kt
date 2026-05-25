package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.CanvasDraft
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.resolveCanvasIdForSave

internal data class PendingCanvasCloseAction(
    val continueClose: () -> Unit,
)

internal fun hasUnsavedCanvasChanges(
    drawingCanvasSession: DrawingCanvasSessionState,
    savedCanvases: List<SavedCanvas>,
): Boolean {
    val currentDraft = drawingCanvasSession.snapshotCurrentDraft()
    val baseline = resolveCanvasBaselineDraft(
        currentCanvasSourceId = drawingCanvasSession.currentCanvasSourceId,
        savedCanvases = savedCanvases,
    )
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
    if (!hasUnsavedCanvasChanges(drawingCanvasSession, savedCanvases)) {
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

internal fun requestNewCanvasWithCloseCheck(
    regionId: String?,
    requestCanvasCloseIfDirty: (() -> Unit) -> Unit,
    clearTrackedLine: () -> Unit,
    clearActiveCanvas: () -> Unit,
    setRegionDraft: (String, CanvasDraft) -> Unit,
    dismissPicker: () -> Unit,
    enterDrawSession: () -> Unit,
) {
    if (regionId == null) return
    requestCanvasCloseIfDirty {
        clearTrackedLine()
        clearActiveCanvas()
        setRegionDraft(regionId, CanvasDraft())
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
    dismissPicker: () -> Unit,
    enterDrawSession: () -> Unit,
) {
    if (regionId == null) return
    if (savedCanvas.id == currentCanvasSourceId) {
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
    drawingCanvasSession.currentCanvasSourceId = savedCanvas.id
    drawingCanvasSession.currentCanvasInfo = savedCanvas.info
    drawingCanvasSession.wipCanvasesByRegion[regionId] = CanvasDraft(
        sourceCanvasId = savedCanvas.id,
        info = savedCanvas.info,
        drawings = savedCanvas.drawings,
    )
}

private fun resolveCanvasBaselineDraft(
    currentCanvasSourceId: String?,
    savedCanvases: List<SavedCanvas>,
): CanvasDraft {
    val savedCanvas = resolveSavedCanvas(currentCanvasSourceId, savedCanvases)
        ?: return CanvasDraft()
    return CanvasDraft(
        sourceCanvasId = savedCanvas.id,
        info = savedCanvas.info,
        drawings = savedCanvas.drawings,
    )
}

private fun resolveSavedCanvas(
    canvasId: String?,
    savedCanvases: List<SavedCanvas>,
): SavedCanvas? = canvasId?.let { targetId ->
    savedCanvases.firstOrNull { it.id == targetId }
}
