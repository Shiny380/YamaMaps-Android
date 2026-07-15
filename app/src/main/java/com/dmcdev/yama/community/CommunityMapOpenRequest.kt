package com.dmcdev.yama.community

import com.dmcdev.yama.draw.CanvasDraft
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.baselineFromPublishedCanvas
import com.dmcdev.yama.draw.deepCopy

internal data class PendingCommunityMapOpenRequest(
    val requestToken: Int,
    val regionId: String,
    val title: String,
    val notes: String,
    val drawings: List<MapDrawing>,
)

internal data class PendingCommunityMapOpenAction(
    val requestToken: Int,
    val regionId: String,
    val title: String,
    val notes: String,
    val drawings: List<MapDrawing>,
)

internal fun resolvePendingCommunityMapOpenAction(
    request: PendingCommunityMapOpenRequest?,
    activeCanvasRegionId: String?,
): PendingCommunityMapOpenAction? {
    request ?: return null
    if (activeCanvasRegionId != request.regionId) return null
    return PendingCommunityMapOpenAction(
        requestToken = request.requestToken,
        regionId = request.regionId,
        title = request.title,
        notes = request.notes,
        drawings = request.drawings,
    )
}

internal fun loadPublishedCanvasIntoSession(
    regionId: String,
    title: String,
    notes: String,
    drawings: List<MapDrawing>,
    drawingCanvasSession: DrawingCanvasSessionState,
) {
    val copiedDrawings = drawings.map(MapDrawing::deepCopy)
    val info = CanvasInfo(
        title = title,
        notes = notes,
    )
    val baseline = baselineFromPublishedCanvas(
        info = info,
        drawings = copiedDrawings.map(MapDrawing::deepCopy),
    )
    drawingCanvasSession.canvasState.loadCanvas(copiedDrawings)
    drawingCanvasSession.currentCanvasSourceId = null
    drawingCanvasSession.currentCanvasInfo = info
    drawingCanvasSession.currentCanvasBaseline = baseline
    drawingCanvasSession.wipCanvasesByRegion[regionId] = CanvasDraft(
        sourceCanvasId = null,
        info = info,
        drawings = copiedDrawings.map(MapDrawing::deepCopy),
        baseline = baseline,
    )
}
