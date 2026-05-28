package com.dmcdev.yama.draw

/**
 * In-memory draft state for the active editing session.
 *
 * This is intentionally separate from [SavedCanvas] so undo/redo history never gets persisted.
 */
data class CanvasDraft(
    val sourceCanvasId: String? = null,
    val info: CanvasInfo = CanvasInfo(),
    val drawings: List<MapDrawing> = emptyList(),
    val history: DrawingHistorySnapshot = DrawingHistorySnapshot(),
) {
    val name: String?
        get() = info.title

    val notes: String
        get() = info.notes
}
