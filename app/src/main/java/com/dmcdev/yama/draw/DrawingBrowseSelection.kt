package com.dmcdev.yama.draw

import org.maplibre.android.maps.MapLibreMap

internal enum class BrowseDrawingTapResult {
    HIT,
    DESELECTED_MISS,
    MISS,
}

internal fun handleBrowseDrawingTap(
    canvasState: DrawingCanvasState,
    map: MapLibreMap,
    tap: ScreenPoint,
): BrowseDrawingTapResult {
    val projector = browseMapProjector(map)
    val hit = resolveBrowseDrawingHitTarget(
        projectedDrawings = canvasState.drawings.mapNotNull { drawing ->
            drawing.toBrowseProjectedDrawing(projector)
        },
        tap = tap,
    )

    if (hit != null) {
        when (val target = hit.target) {
            is DrawingHitTarget.DrawingBody -> canvasState.selectDrawing(target.drawingId, target)
            is DrawingHitTarget.Vertex -> canvasState.selectDrawing(target.drawingId, target)
            is DrawingHitTarget.Endpoint -> canvasState.selectDrawing(target.drawingId, target)
            is DrawingHitTarget.Segment -> canvasState.selectDrawing(target.drawingId, target)
            is DrawingHitTarget.RectangleCorner -> canvasState.selectDrawing(
                target.drawingId,
                target
            )

            is DrawingHitTarget.EllipseCenter -> canvasState.selectDrawing(target.drawingId, target)
            is DrawingHitTarget.EllipseAxisHandle -> canvasState.selectDrawing(
                target.drawingId,
                target
            )

            is DrawingHitTarget.ShapeRotateHandle -> canvasState.selectDrawing(
                target.drawingId,
                target
            )

            DrawingHitTarget.LocationPuck -> Unit
        }
        return BrowseDrawingTapResult.HIT
    }

    if (canvasState.selectedDrawingId != null) {
        canvasState.clearSelectionState()
        return BrowseDrawingTapResult.DESELECTED_MISS
    }

    canvasState.clearSelectionState()
    return BrowseDrawingTapResult.MISS
}

internal fun resolveBrowseDrawingHitTarget(
    projectedDrawings: List<ProjectedDrawing>,
    tap: ScreenPoint,
): DrawingHitResult? {
    val vertexHits = projectedDrawings.mapNotNull { drawing ->
        DrawingHitTesting.nearestVertexHit(tap = tap, drawing = drawing)
    }
    val endpointHits = projectedDrawings.mapNotNull { drawing ->
        DrawingHitTesting.nearestEndpointHit(tap = tap, drawing = drawing)
    }
    val segmentHits = projectedDrawings.mapNotNull { drawing ->
        DrawingHitTesting.nearestSegmentHit(tap = tap, drawing = drawing)
    }
    val bodyHit = DrawingHitTesting.preferredDrawingBodyHit(tap = tap, drawings = projectedDrawings)

    return endpointHits.minByOrNull(DrawingHitResult::distancePx)
        ?: vertexHits.minByOrNull(DrawingHitResult::distancePx)
        ?: segmentHits.minByOrNull(DrawingHitResult::distancePx)
        ?: bodyHit
}

internal fun MapDrawing.toBrowseProjectedDrawing(
    projector: (GeoPoint) -> ScreenPoint?,
): ProjectedDrawing? {
    val projectedPoints = points.mapNotNull(projector)
    if (projectedPoints.isEmpty()) return null
    return ProjectedDrawing(
        drawing = this,
        points = projectedPoints,
    )
}

internal fun browseMapProjector(map: MapLibreMap): (GeoPoint) -> ScreenPoint? = { point ->
    map.projection.toScreenLocation(point.toLatLng()).let { projected ->
        ScreenPoint(projected.x, projected.y)
    }
}
