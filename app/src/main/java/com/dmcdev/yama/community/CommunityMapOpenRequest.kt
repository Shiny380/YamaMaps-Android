package com.dmcdev.yama.community

import com.dmcdev.yama.cloud.TransientPlan
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.baselineFromPublishedCanvas
import com.dmcdev.yama.draw.deepCopy

internal fun loadTransientCanvasIntoSession(
    title: String,
    notes: String,
    drawings: List<MapDrawing>,
    drawingCanvasSession: DrawingCanvasSessionState,
) {
    val copiedDrawings = drawings.map(MapDrawing::deepCopy)
    val info = CanvasInfo(title = title, notes = notes)
    val baseline = baselineFromPublishedCanvas(
        info = info,
        drawings = copiedDrawings.map(MapDrawing::deepCopy),
    )
    drawingCanvasSession.canvasState.loadCanvas(copiedDrawings)
    drawingCanvasSession.currentCanvasSourceId = null
    drawingCanvasSession.currentCanvasInfo = info
    drawingCanvasSession.currentCanvasBaseline = baseline
    drawingCanvasSession.isCurrentCanvasTransient = true
}

internal fun loadTransientCanvasIntoSession(
    plan: TransientPlan,
    drawingCanvasSession: DrawingCanvasSessionState,
) = loadTransientCanvasIntoSession(
    title = plan.title,
    notes = plan.notes,
    drawings = plan.drawings,
    drawingCanvasSession = drawingCanvasSession,
)
