package com.example.mapapp.draw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * In-memory owner for drawing session state that should survive configuration changes
 * without being serialized into the saved-state Bundle.
 */
class DrawingCanvasSessionState {
    val canvasState = DrawingCanvasState()
    val wipCanvasesByRegion = mutableStateMapOf<String, CanvasDraft>()

    var loadedCanvasRegionId by mutableStateOf<String?>(null)
    var lastOpenedMapRegionKey by mutableStateOf<String?>(null)
    var currentCanvasSourceId by mutableStateOf<String?>(null)
    var currentCanvasName by mutableStateOf<String?>(null)

    fun cacheCurrentDraft(regionId: String? = loadedCanvasRegionId) {
        regionId ?: return
        wipCanvasesByRegion[regionId] = snapshotCurrentDraft()
    }

    fun snapshotCurrentDraft(
        sourceCanvasId: String? = currentCanvasSourceId,
        name: String? = currentCanvasName,
    ): CanvasDraft = CanvasDraft(
        sourceCanvasId = sourceCanvasId,
        name = name,
        drawings = canvasState.snapshotDrawings(),
        history = canvasState.snapshotHistory(),
    )

    fun loadDraftForRegion(regionId: String) {
        val draft = wipCanvasesByRegion[regionId] ?: CanvasDraft()
        canvasState.loadCanvas(
            savedDrawings = draft.drawings,
            historySnapshot = draft.history,
        )
        currentCanvasSourceId = draft.sourceCanvasId
        currentCanvasName = draft.name
    }

    fun clearActiveCanvas(resetHistory: Boolean = true) {
        canvasState.clear(resetHistory = resetHistory)
        currentCanvasSourceId = null
        currentCanvasName = null
    }
}
