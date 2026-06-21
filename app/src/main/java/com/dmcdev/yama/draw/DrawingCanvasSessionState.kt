package com.dmcdev.yama.draw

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
    var currentCanvasInfo by mutableStateOf<CanvasInfo?>(null)

    var currentCanvasName: String?
        get() = currentCanvasInfo?.title
        set(value) {
            currentCanvasInfo = normalizeCanvasInfo(
                title = value,
                notes = currentCanvasInfo?.notes.orEmpty(),
            )
        }

    var currentCanvasNotes: String
        get() = currentCanvasInfo?.notes.orEmpty()
        set(value) {
            currentCanvasInfo = normalizeCanvasInfo(
                title = currentCanvasInfo?.title,
                notes = value,
            )
        }

    fun cacheCurrentDraft(regionId: String? = loadedCanvasRegionId) {
        regionId ?: return
        wipCanvasesByRegion[regionId] = snapshotCurrentDraft()
    }

    fun snapshotCurrentDraft(
        sourceCanvasId: String? = currentCanvasSourceId,
        name: String? = currentCanvasName,
        notes: String = currentCanvasNotes,
    ): CanvasDraft = CanvasDraft(
        sourceCanvasId = sourceCanvasId,
        info = normalizeCanvasInfo(
            title = name,
            notes = notes,
        ) ?: CanvasInfo(),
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
        currentCanvasInfo = draft.info.takeUnless(CanvasInfo::isEmpty)
    }

    fun clearActiveCanvas(resetHistory: Boolean = true) {
        canvasState.clear(resetHistory = resetHistory)
        currentCanvasSourceId = null
        currentCanvasInfo = null
    }

    fun replaceCanvasSourceId(
        oldCanvasId: String,
        newCanvasId: String,
    ) {
        if (oldCanvasId == newCanvasId) return
        if (currentCanvasSourceId == oldCanvasId) {
            currentCanvasSourceId = newCanvasId
        }
        wipCanvasesByRegion.keys.toList().forEach { regionId ->
            val draft = wipCanvasesByRegion[regionId] ?: return@forEach
            if (draft.sourceCanvasId == oldCanvasId) {
                wipCanvasesByRegion[regionId] = draft.copy(sourceCanvasId = newCanvasId)
            }
        }
    }

    private fun normalizeCanvasInfo(
        title: String?,
        notes: String,
    ): CanvasInfo? {
        val info = CanvasInfo(
            title = title?.takeUnless(String::isBlank),
            notes = notes,
        )
        return info.takeUnless(CanvasInfo::isEmpty)
    }
}
