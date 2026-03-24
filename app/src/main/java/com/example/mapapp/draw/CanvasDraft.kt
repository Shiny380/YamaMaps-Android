package com.example.mapapp.draw

/**
 * In-memory draft state for the active editing session.
 *
 * This is intentionally separate from [SavedCanvas] so undo/redo history never gets persisted.
 */
data class CanvasDraft(
    val sourceCanvasId: String? = null,
    val name: String? = null,
    val drawings: List<PolylineDrawing> = emptyList(),
    val history: DrawingHistorySnapshot = DrawingHistorySnapshot(),
)
