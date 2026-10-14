package com.dmcdev.yama.community

import com.dmcdev.yama.cloud.TransientPlan
import com.dmcdev.yama.draw.CanvasDraft
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.baselineFromPublishedCanvas
import com.dmcdev.yama.draw.deepCopy

internal fun loadTransientCanvasIntoSession(
    plan: TransientPlan,
    drawingCanvasSession: DrawingCanvasSessionState,
) {
    val copiedDrawings = plan.drawings.map(MapDrawing::deepCopy)
    val info = CanvasInfo(title = plan.title, notes = plan.notes)
    val baseline = baselineFromPublishedCanvas(
        info = info,
        drawings = copiedDrawings.map(MapDrawing::deepCopy),
    )
    val draft = CanvasDraft(
        sourceCanvasId = plan.cloudOnlyOrigin?.documentId,
        cloudOnlyOrigin = plan.cloudOnlyOrigin,
        isCommunityPublished = plan.cloudOnlyOrigin == null,
        communityPublishedAuthor = plan.publishedAuthor.takeIf { plan.cloudOnlyOrigin == null },
        info = info,
        drawings = copiedDrawings.map(MapDrawing::deepCopy),
        baseline = baseline,
    )

    drawingCanvasSession.loadedCanvasRegionId = plan.regionId
    drawingCanvasSession.wipCanvasesByRegion[plan.regionId] = draft
    drawingCanvasSession.loadDraftForRegion(plan.regionId)
}
