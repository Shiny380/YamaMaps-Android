package com.dmcdev.yama.draw

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.dmcdev.yama.R
import org.maplibre.android.style.layers.Property.ICON_ANCHOR_BOTTOM
import org.ramani.compose.CenterState
import org.ramani.compose.Circle
import org.ramani.compose.Polygon
import org.ramani.compose.PolygonState
import org.ramani.compose.Polyline
import org.ramani.compose.Symbol

private const val ACTIVE_DRAWING_LINE_WIDTH = 3f
private const val DRAWING_LINE_WIDTH = BASE_LINE_WIDTH
private const val ACTIVE_ERASER_LINE_WIDTH = 9f
private const val EDIT_HANDLE_RADIUS = 10f
private const val HALO_LINE_WIDTH = 7f
private const val ROTATE_HANDLE_CONNECTOR_WIDTH = 2f
private const val ERASER_PREVIEW_COLOR = "#D1D1D6"
private const val SELECTION_HALO_COLOR = "#FFFFFF"
private const val ACTIVE_START_POINT_COLOR = TRACKED_LINE_START_POINT_COLOR
private const val ACTIVE_LATEST_POINT_COLOR = TRACKED_LINE_END_POINT_COLOR
private const val SELECTED_VERTEX_HANDLE_COLOR = "#FFFFFF"
private const val DRAWING_FILL_OPACITY = 0.2f
private const val POI_SYMBOL_SIZE = 1.25f
private const val SELECTED_POI_HALO_SIZE = 1.6f
private val SELECTED_POI_HALO_OFFSET = arrayOf(0f, 3f)

@Composable
internal fun DrawingCanvasOverlay(
    canvasState: DrawingCanvasState,
    handleSnapshot: DrawingVisibleHandleSnapshot,
    trackedLineDrawingId: String? = null,
    editingEnabled: Boolean = true,
) {
    val continuedDrawingId = canvasState.continuedDrawingSession?.sourceDrawingId
    val selectedDrawing = canvasState.drawings.firstOrNull { drawing ->
        drawing.id == canvasState.selectedDrawingId && drawing.id != continuedDrawingId
    }

    val unselectedDrawings = canvasState.drawings.filter { drawing ->
        drawing.id != continuedDrawingId && drawing.id != selectedDrawing?.id
    }
    val unselectedNonPoiDrawings =
        unselectedDrawings.filter { it.featureType != DrawingFeatureType.POI }
    val unselectedPoiDrawings =
        unselectedDrawings.filter { it.featureType == DrawingFeatureType.POI }

    unselectedNonPoiDrawings.forEach { drawing ->
        if (drawing.id == trackedLineDrawingId && drawing.featureType == DrawingFeatureType.LINE) {
            renderDrawing(
                featureType = drawing.featureType,
                points = drawing.points,
                strokeColor = TRACKED_LINE_HALO_COLOR,
                lineWidth = TRACKED_LINE_HALO_WIDTH,
                zIndex = TRACKED_LINE_HALO_Z_INDEX,
            )
            renderPointListEditingHandles(
                visibleHandles = trackedLineEndpointHandles(drawing),
                highlightEndpoints = true,
            )
        }
        renderDrawing(
            featureType = drawing.featureType,
            points = drawing.points,
            strokeColor = drawing.color.hex,
            zIndex = TRACKED_LINE_MAIN_Z_INDEX,
        )
    }
    unselectedPoiDrawings.forEach { drawing ->
        if (drawing.id == trackedLineDrawingId && drawing.featureType == DrawingFeatureType.LINE) {
            renderDrawing(
                featureType = drawing.featureType,
                points = drawing.points,
                strokeColor = TRACKED_LINE_HALO_COLOR,
                lineWidth = TRACKED_LINE_HALO_WIDTH,
                zIndex = TRACKED_LINE_HALO_Z_INDEX,
            )
            renderPointListEditingHandles(
                visibleHandles = trackedLineEndpointHandles(drawing),
                highlightEndpoints = true,
            )
        }
        renderDrawing(
            featureType = drawing.featureType,
            points = drawing.points,
            strokeColor = drawing.color.hex,
            zIndex = TRACKED_LINE_MAIN_Z_INDEX,
        )
    }

    selectedDrawing?.let { drawing ->
        if (drawing.id == trackedLineDrawingId && drawing.featureType == DrawingFeatureType.LINE) {
            renderDrawing(
                featureType = drawing.featureType,
                points = drawing.points,
                strokeColor = TRACKED_LINE_HALO_COLOR,
                lineWidth = TRACKED_LINE_HALO_WIDTH,
                zIndex = TRACKED_LINE_HALO_Z_INDEX,
            )
            renderPointListEditingHandles(
                visibleHandles = trackedLineEndpointHandles(drawing),
                highlightEndpoints = true,
            )
        }
        if (drawing.featureType != DrawingFeatureType.POI) {
            renderDrawing(
                featureType = drawing.featureType,
                points = drawing.points,
                strokeColor = SELECTION_HALO_COLOR,
                lineWidth = HALO_LINE_WIDTH,
                zIndex = TRACKED_LINE_MAIN_Z_INDEX,
            )
        }
        renderDrawing(
            featureType = drawing.featureType,
            points = drawing.points,
            strokeColor = drawing.color.hex,
            showPoiSelectionHalo = drawing.featureType == DrawingFeatureType.POI,
            zIndex = TRACKED_LINE_MAIN_Z_INDEX,
        )
        if (shouldRenderSelectedEditingHandles(editingEnabled, drawing)) {
            renderSelectedEditingHandles(
                drawing = drawing,
                canvasState = canvasState,
                visibleHandles = handleSnapshot.selectedDrawingHandles[drawing.id].orEmpty(),
            )
        }
    }

    val previewPoints = canvasState.activePreviewPoints()
    if (previewPoints.isNotEmpty()) {
        val previewFeatureType = when (canvasState.selectedTool) {
            DrawingToolMode.HAND -> null
            DrawingToolMode.ERASER -> DrawingFeatureType.LINE
            DrawingToolMode.POI -> DrawingFeatureType.POI
            DrawingToolMode.LINE -> DrawingFeatureType.LINE
            DrawingToolMode.POLYGON -> DrawingFeatureType.POLYGON
            DrawingToolMode.RECTANGLE -> DrawingFeatureType.RECTANGLE
            DrawingToolMode.ELLIPSE -> DrawingFeatureType.ELLIPSE
        }
        if (previewFeatureType != null) {
            renderDrawing(
                featureType = previewFeatureType,
                points = previewPoints,
                strokeColor = if (canvasState.selectedTool == DrawingToolMode.ERASER) {
                    ERASER_PREVIEW_COLOR
                } else {
                    canvasState.selectedColor.hex
                },
                lineWidth = if (canvasState.selectedTool == DrawingToolMode.ERASER) {
                    ACTIVE_ERASER_LINE_WIDTH
                } else {
                    ACTIVE_DRAWING_LINE_WIDTH
                },
            )
        }
    }

    if (
        canvasState.hasActiveStroke &&
        (canvasState.selectedTool == DrawingToolMode.LINE || canvasState.selectedTool == DrawingToolMode.POLYGON)
    ) {
        renderPointListEditingHandles(
            visibleHandles = handleSnapshot.activeStrokeHandles,
            highlightEndpoints = true,
        )
    }
}

internal fun shouldRenderSelectedEditingHandles(
    editingEnabled: Boolean,
    drawing: MapDrawing?,
): Boolean = editingEnabled && drawing != null

private fun trackedLineEndpointHandles(drawing: MapDrawing): List<VisibleHandle> {
    if (drawing.featureType != DrawingFeatureType.LINE || drawing.points.size < 2) return emptyList()

    val start = drawing.points.first()
    val end = drawing.points.last()
    return listOf(
        VisibleHandle(
            pointIndex = 0,
            point = start,
            screenPoint = ScreenPoint(0f, 0f),
            radius = EDIT_HANDLE_RADIUS,
            role = VisibleHandleRole.START,
        ),
        VisibleHandle(
            pointIndex = drawing.points.lastIndex,
            point = end,
            screenPoint = ScreenPoint(0f, 0f),
            radius = EDIT_HANDLE_RADIUS,
            role = VisibleHandleRole.END,
        ),
    )
}

@Composable
private fun renderSelectedEditingHandles(
    drawing: MapDrawing,
    canvasState: DrawingCanvasState,
    visibleHandles: List<VisibleHandle>,
) {
    if (drawing.isParametricShape()) {
        drawing.parametricRotationConnector()?.let { (anchorPoint, handlePoint) ->
            Polyline(
                points = listOf(anchorPoint.toLatLng(), handlePoint.toLatLng()),
                color = SELECTED_VERTEX_HANDLE_COLOR,
                lineWidth = ROTATE_HANDLE_CONNECTOR_WIDTH,
            )
        }
        drawing.parametricEditHandles().forEach { handle ->
            Circle(
                centerState = remember(handle.point) { CenterState(handle.point.toLatLng()) },
                radius = EDIT_HANDLE_RADIUS,
                color = SELECTED_VERTEX_HANDLE_COLOR,
            )
        }
        return
    }

    visibleHandles.forEach { handle ->
        val isStart = handle.role == VisibleHandleRole.START
        val isEnd = handle.role == VisibleHandleRole.END
        val handleColor = when {
            isStart -> ACTIVE_START_POINT_COLOR
            isEnd -> ACTIVE_LATEST_POINT_COLOR
            else -> SELECTED_VERTEX_HANDLE_COLOR
        }
        Circle(
            centerState = remember(handle.point) { CenterState(handle.point.toLatLng()) },
            radius = handle.radius,
            color = handleColor,
            isDraggable = true,
            onCenterDragged = { newCenter ->
                val target =
                    DrawingHitTarget.Vertex(drawingId = drawing.id, vertexIndex = handle.pointIndex)
                if (canvasState.activeEditTransaction?.target != target) {
                    canvasState.beginEditTransaction(target)
                }
                canvasState.updateDrawingVertex(
                    drawingId = drawing.id,
                    vertexIndex = handle.pointIndex,
                    newPoint = GeoPoint.fromLatLng(newCenter),
                )
            },
            onDragFinished = {
                val target =
                    DrawingHitTarget.Vertex(drawingId = drawing.id, vertexIndex = handle.pointIndex)
                if (canvasState.activeEditTransaction?.target == target) {
                    canvasState.endEditTransaction()
                }
            },
        )
    }
}

@Composable
private fun renderPointListEditingHandles(
    visibleHandles: List<VisibleHandle>,
    highlightEndpoints: Boolean = false,
) {
    visibleHandles.forEach { handle ->
        val isStart = highlightEndpoints && handle.role == VisibleHandleRole.START
        val isEnd = highlightEndpoints && handle.role == VisibleHandleRole.END
        val handleColor = when {
            isStart -> ACTIVE_START_POINT_COLOR
            isEnd -> ACTIVE_LATEST_POINT_COLOR
            else -> SELECTED_VERTEX_HANDLE_COLOR
        }
        Circle(
            centerState = remember(handle.point) { CenterState(handle.point.toLatLng()) },
            radius = handle.radius,
            color = handleColor,
        )
    }
}

@Composable
private fun renderDrawing(
    featureType: DrawingFeatureType,
    points: List<GeoPoint>,
    strokeColor: String,
    lineWidth: Float = DRAWING_LINE_WIDTH,
    showPoiSelectionHalo: Boolean = false,
    zIndex: Int = TRACKED_LINE_MAIN_Z_INDEX,
) {
    when (featureType) {
        DrawingFeatureType.LINE -> {
            if (points.size >= 2) {
                Polyline(
                    points = points.map(GeoPoint::toLatLng),
                    color = strokeColor,
                    lineWidth = lineWidth,
                )
            }
        }

        DrawingFeatureType.POLYGON -> {
            val mapPoints = points.map(GeoPoint::toLatLng)
            if (mapPoints.size >= 3) {
                Polygon(
                    state = remember(mapPoints) { PolygonState(mapPoints) },
                    fillColor = strokeColor,
                    borderColor = strokeColor,
                    opacity = DRAWING_FILL_OPACITY,
                )
            }

            if (mapPoints.size >= 2) {
                val borderPoints =
                    if (mapPoints.size >= 3) mapPoints + mapPoints.first() else mapPoints
                Polyline(
                    points = borderPoints,
                    color = strokeColor,
                    lineWidth = lineWidth,
                )
            }
        }

        DrawingFeatureType.RECTANGLE,
        DrawingFeatureType.ELLIPSE -> {
            if (points.size >= 3) {
                val mapPoints = points.map(GeoPoint::toLatLng)
                Polygon(
                    state = remember(mapPoints) { PolygonState(mapPoints) },
                    fillColor = strokeColor,
                    borderColor = strokeColor,
                    opacity = DRAWING_FILL_OPACITY,
                )
                Polyline(
                    points = mapPoints + mapPoints.first(),
                    color = strokeColor,
                    lineWidth = lineWidth,
                )
            }
        }

        DrawingFeatureType.POI -> {
            val center = points.firstOrNull()?.toLatLng() ?: return
            if (showPoiSelectionHalo) {
                Symbol(
                    centerState = remember(center) { CenterState(center) },
                    imageId = R.drawable.iconlocationpinfilled_bitmap,
                    sdf = true,
                    color = SELECTION_HALO_COLOR,
                    size = SELECTED_POI_HALO_SIZE,
                    imageAnchor = ICON_ANCHOR_BOTTOM,
                    imageOffset = SELECTED_POI_HALO_OFFSET,
                )
            }
            Symbol(
                centerState = remember(center) { CenterState(center) },
                imageId = R.drawable.iconlocationpinfilled_bitmap,
                sdf = true,
                color = strokeColor,
                size = POI_SYMBOL_SIZE,
                imageAnchor = ICON_ANCHOR_BOTTOM,
            )
        }

    }
}
