package com.dmcdev.yama.draw

import com.dmcdev.yama.cloud.CloudOnlyPlanOrigin
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor

/**
 * In-memory draft state for the active editing session.
 *
 * This is intentionally separate from [SavedCanvas] so undo/redo history never gets persisted.
 */
sealed interface CanvasDraftBaseline {
    val info: CanvasInfo
    val drawings: List<MapDrawing>

    object Empty : CanvasDraftBaseline {
        override val info: CanvasInfo = CanvasInfo()
        override val drawings: List<MapDrawing> = emptyList()
    }

    data class Saved(
        val canvasId: String,
        override val info: CanvasInfo,
        override val drawings: List<MapDrawing>,
    ) : CanvasDraftBaseline

    data class Published(
        override val info: CanvasInfo,
        override val drawings: List<MapDrawing>,
    ) : CanvasDraftBaseline
}

fun baselineFromSavedCanvas(savedCanvas: SavedCanvas): CanvasDraftBaseline =
    CanvasDraftBaseline.Saved(
        canvasId = savedCanvas.id,
        info = savedCanvas.info,
        drawings = savedCanvas.drawings,
    )

fun baselineFromPublishedCanvas(
    info: CanvasInfo,
    drawings: List<MapDrawing>,
): CanvasDraftBaseline = CanvasDraftBaseline.Published(
    info = info,
    drawings = drawings,
)

data class CanvasDraft(
    val sourceCanvasId: String? = null,
    val cloudOnlyOrigin: CloudOnlyPlanOrigin? = null,
    val isCommunityPublished: Boolean = false,
    val communityPublishedAuthor: GeoJsonPublishedAuthor? = null,
    val info: CanvasInfo = CanvasInfo(),
    val drawings: List<MapDrawing> = emptyList(),
    val history: DrawingHistorySnapshot = DrawingHistorySnapshot(),
    val baseline: CanvasDraftBaseline = CanvasDraftBaseline.Empty,
) {
    val name: String?
        get() = info.title

    val notes: String
        get() = info.notes
}
