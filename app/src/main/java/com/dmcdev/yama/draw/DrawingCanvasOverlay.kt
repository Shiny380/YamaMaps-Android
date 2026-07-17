package com.dmcdev.yama.draw

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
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

private object DrawingLayerIds {
    const val FILL = "drawing-fill"
    const val STROKE = "drawing-stroke"
    const val SELECTED_HALO = "drawing-selected-halo"
    const val SELECTED_FILL = "drawing-selected-fill"
    const val SELECTED_STROKE = "drawing-selected-stroke"
    const val TRACKED_HALO = "drawing-tracked-halo"
    const val TRACKED_STROKE = "drawing-tracked-stroke"
    const val POI_HALO = "drawing-poi-halo"
    const val POI_SYMBOL = "drawing-poi-symbol"
    const val PREVIEW_NON_POI = "drawing-preview-non-poi"
    const val PREVIEW_POI = "drawing-preview-poi"
    const val HANDLE_CONNECTOR = "drawing-handle-connector"
    const val HANDLES = "drawing-handles"
}

private enum class DrawingRenderRole(val key: String) {
    UNSELECTED_NON_POI("unselected-non-poi"),
    SELECTED_NON_POI("selected-non-poi"),
    UNSELECTED_POI("unselected-poi"),
    SELECTED_POI("selected-poi"),
    TRACKED_LINE("tracked-line"),
}

private data class LayerPlacement(
    val layerId: String,
    val belowLayerId: String? = null,
)

private data class ShapeLayerPlacement(
    val fill: LayerPlacement,
    val stroke: LayerPlacement,
    val halo: LayerPlacement? = null,
)

private data class PoiLayerPlacement(
    val symbol: LayerPlacement,
    val halo: LayerPlacement? = null,
)

private val unselectedShapeLayers = ShapeLayerPlacement(
    fill = LayerPlacement(DrawingLayerIds.FILL),
    stroke = LayerPlacement(DrawingLayerIds.STROKE),
)

private val selectedShapeLayers = ShapeLayerPlacement(
    fill = LayerPlacement(DrawingLayerIds.SELECTED_FILL),
    stroke = LayerPlacement(
        layerId = DrawingLayerIds.SELECTED_STROKE,
        belowLayerId = DrawingLayerIds.TRACKED_HALO,
    ),
    halo = LayerPlacement(
        layerId = DrawingLayerIds.SELECTED_HALO,
        belowLayerId = DrawingLayerIds.SELECTED_FILL,
    ),
)

private val trackedLineHaloLayer = LayerPlacement(
    layerId = DrawingLayerIds.TRACKED_HALO,
    belowLayerId = DrawingLayerIds.TRACKED_STROKE,
)

private val trackedLineStrokeLayer = LayerPlacement(
    layerId = DrawingLayerIds.TRACKED_STROKE,
    belowLayerId = DrawingLayerIds.POI_HALO,
)

private val unselectedPoiLayers = PoiLayerPlacement(
    symbol = LayerPlacement(
        layerId = DrawingLayerIds.POI_SYMBOL,
        belowLayerId = DrawingLayerIds.PREVIEW_NON_POI,
    ),
)

private val selectedPoiLayers = PoiLayerPlacement(
    symbol = LayerPlacement(
        layerId = DrawingLayerIds.POI_SYMBOL,
        belowLayerId = DrawingLayerIds.PREVIEW_NON_POI,
    ),
    halo = LayerPlacement(
        layerId = DrawingLayerIds.POI_HALO,
        belowLayerId = DrawingLayerIds.POI_SYMBOL,
    ),
)

private val previewNonPoiLayer = LayerPlacement(
    layerId = DrawingLayerIds.PREVIEW_NON_POI,
    belowLayerId = DrawingLayerIds.PREVIEW_POI,
)

private val previewPoiLayer = LayerPlacement(
    layerId = DrawingLayerIds.PREVIEW_POI,
    belowLayerId = DrawingLayerIds.HANDLE_CONNECTOR,
)

private val handleConnectorLayer = LayerPlacement(
    layerId = DrawingLayerIds.HANDLE_CONNECTOR,
    belowLayerId = DrawingLayerIds.HANDLES,
)

private val handleLayer = LayerPlacement(DrawingLayerIds.HANDLES)

@Composable
internal fun DrawingCanvasOverlay(
    canvasState: DrawingCanvasState,
    handleSnapshot: DrawingVisibleHandleSnapshot,
    trackedLineDrawingId: String? = null,
    editingEnabled: Boolean = true,
) {
    val continuedDrawingId = canvasState.continuedDrawingSession?.sourceDrawingId
    val savedDrawings = canvasState.drawings.filter { it.id != continuedDrawingId }
    val selectedDrawing = savedDrawings.firstOrNull { it.id == canvasState.selectedDrawingId }
    val trackedLineDrawing = savedDrawings.firstOrNull { drawing ->
        drawing.id == trackedLineDrawingId && drawing.featureType == DrawingFeatureType.LINE
    }
    val unselectedDrawings = savedDrawings.filter { it.id != selectedDrawing?.id }

    renderSavedDrawings(
        drawings = unselectedDrawings,
        trackedLineDrawingId = trackedLineDrawing?.id,
    )
    renderSelectedDrawing(selectedDrawing, trackedLineDrawing?.id)
    renderTrackedLineDrawing(trackedLineDrawing, selectedDrawing?.id)
    renderPreviewDrawing(canvasState)
    renderActiveStrokeHandles(canvasState, handleSnapshot)
    renderSelectedDrawingHandles(
        selectedDrawing = selectedDrawing,
        canvasState = canvasState,
        handleSnapshot = handleSnapshot,
        editingEnabled = editingEnabled,
    )
}

internal fun shouldRenderSelectedEditingHandles(
    editingEnabled: Boolean,
    drawing: MapDrawing?,
): Boolean = editingEnabled && drawing != null

@Composable
private fun renderSavedDrawings(
    drawings: List<MapDrawing>,
    trackedLineDrawingId: String?,
) {
    val unselectedNonPoiDrawings = drawings.filter {
        it.featureType != DrawingFeatureType.POI && it.id != trackedLineDrawingId
    }
    val unselectedPoiDrawings = drawings.filter { it.featureType == DrawingFeatureType.POI }

    // Ramani move(...) is no-op. Stable shared layers + role-keyed remounts keep order correct.
    unselectedNonPoiDrawings.forEach { drawing ->
        key(drawing.id, DrawingRenderRole.UNSELECTED_NON_POI.key) {
            renderSavedNonPoiDrawing(drawing, unselectedShapeLayers)
        }
    }

    unselectedPoiDrawings.forEach { drawing ->
        key(drawing.id, DrawingRenderRole.UNSELECTED_POI.key) {
            renderPoiDrawing(drawing, unselectedPoiLayers)
        }
    }
}

@Composable
private fun renderSelectedDrawing(
    selectedDrawing: MapDrawing?,
    trackedLineDrawingId: String?,
) {
    selectedDrawing ?: return
    if (selectedDrawing.id == trackedLineDrawingId) return

    when (selectedDrawing.featureType) {
        DrawingFeatureType.POI -> key(selectedDrawing.id, DrawingRenderRole.SELECTED_POI.key) {
            renderPoiDrawing(selectedDrawing, selectedPoiLayers)
        }

        else -> key(selectedDrawing.id, DrawingRenderRole.SELECTED_NON_POI.key) {
            renderSelectedNonPoiDrawing(selectedDrawing)
        }
    }
}

@Composable
private fun renderTrackedLineDrawing(
    trackedLineDrawing: MapDrawing?,
    selectedDrawingId: String?,
) {
    trackedLineDrawing ?: return
    val isSelected = trackedLineDrawing.id == selectedDrawingId
    key(trackedLineDrawing.id, DrawingRenderRole.TRACKED_LINE.key, isSelected) {
        if (isSelected) {
            renderLine(
                points = trackedLineDrawing.points,
                strokeColor = SELECTION_HALO_COLOR,
                lineWidth = HALO_LINE_WIDTH,
                placement = LayerPlacement(
                    layerId = DrawingLayerIds.SELECTED_HALO,
                    belowLayerId = DrawingLayerIds.SELECTED_STROKE,
                ),
            )
        }
        renderLine(
            points = trackedLineDrawing.points,
            strokeColor = TRACKED_LINE_HALO_COLOR,
            lineWidth = TRACKED_LINE_HALO_WIDTH,
            placement = trackedLineHaloLayer,
        )
        renderLine(
            points = trackedLineDrawing.points,
            strokeColor = trackedLineDrawing.color.hex,
            lineWidth = DRAWING_LINE_WIDTH,
            placement = trackedLineStrokeLayer,
        )
        renderPointListEditingHandles(
            visibleHandles = trackedLineEndpointHandles(trackedLineDrawing),
            highlightEndpoints = true,
        )
    }
}

@Composable
private fun renderPreviewDrawing(canvasState: DrawingCanvasState) {
    val previewPoints = canvasState.activePreviewPoints()
    if (previewPoints.isEmpty()) return

    val previewFeatureType = canvasState.selectedTool.previewFeatureType() ?: return
    val strokeColor = if (canvasState.selectedTool == DrawingToolMode.ERASER) {
        ERASER_PREVIEW_COLOR
    } else {
        canvasState.selectedColor.hex
    }
    val lineWidth = if (canvasState.selectedTool == DrawingToolMode.ERASER) {
        ACTIVE_ERASER_LINE_WIDTH
    } else {
        ACTIVE_DRAWING_LINE_WIDTH
    }

    when (previewFeatureType) {
        DrawingFeatureType.POI -> {
            val center = previewPoints.firstOrNull()?.toLatLng() ?: return
            renderPoiSymbol(
                center = center,
                color = strokeColor,
                size = POI_SYMBOL_SIZE,
                placement = previewPoiLayer,
            )
        }

        DrawingFeatureType.LINE -> renderLine(
            points = previewPoints,
            strokeColor = strokeColor,
            lineWidth = lineWidth,
            placement = previewNonPoiLayer,
        )

        else -> renderClosedShape(
            featureType = previewFeatureType,
            points = previewPoints,
            strokeColor = strokeColor,
            lineWidth = lineWidth,
            layers = ShapeLayerPlacement(
                fill = previewNonPoiLayer,
                stroke = previewNonPoiLayer,
            ),
        )
    }
}

@Composable
private fun renderActiveStrokeHandles(
    canvasState: DrawingCanvasState,
    handleSnapshot: DrawingVisibleHandleSnapshot,
) {
    if (!canvasState.hasActiveStroke) return
    if (canvasState.selectedTool != DrawingToolMode.LINE && canvasState.selectedTool != DrawingToolMode.POLYGON) {
        return
    }

    renderPointListEditingHandles(
        visibleHandles = handleSnapshot.activeStrokeHandles,
        highlightEndpoints = true,
    )
}

@Composable
private fun renderSelectedDrawingHandles(
    selectedDrawing: MapDrawing?,
    canvasState: DrawingCanvasState,
    handleSnapshot: DrawingVisibleHandleSnapshot,
    editingEnabled: Boolean,
) {
    if (!shouldRenderSelectedEditingHandles(editingEnabled, selectedDrawing)) return
    selectedDrawing ?: return

    renderSelectedEditingHandles(
        drawing = selectedDrawing,
        canvasState = canvasState,
        visibleHandles = handleSnapshot.selectedDrawingHandles[selectedDrawing.id].orEmpty(),
    )
}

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
private fun renderSavedNonPoiDrawing(
    drawing: MapDrawing,
    layers: ShapeLayerPlacement,
) {
    when (drawing.featureType) {
        DrawingFeatureType.LINE -> renderLine(
            points = drawing.points,
            strokeColor = drawing.color.hex,
            lineWidth = DRAWING_LINE_WIDTH,
            placement = layers.stroke,
        )

        DrawingFeatureType.POLYGON,
        DrawingFeatureType.RECTANGLE,
        DrawingFeatureType.ELLIPSE -> renderClosedShape(
            featureType = drawing.featureType,
            points = drawing.points,
            strokeColor = drawing.color.hex,
            lineWidth = DRAWING_LINE_WIDTH,
            layers = layers,
        )

        DrawingFeatureType.POI -> Unit
    }
}

@Composable
private fun renderSelectedNonPoiDrawing(drawing: MapDrawing) {
    when (drawing.featureType) {
        DrawingFeatureType.LINE -> {
            renderLine(
                points = drawing.points,
                strokeColor = SELECTION_HALO_COLOR,
                lineWidth = HALO_LINE_WIDTH,
                placement = LayerPlacement(
                    layerId = DrawingLayerIds.SELECTED_HALO,
                    belowLayerId = DrawingLayerIds.SELECTED_STROKE,
                ),
            )
            renderLine(
                points = drawing.points,
                strokeColor = drawing.color.hex,
                lineWidth = DRAWING_LINE_WIDTH,
                placement = selectedShapeLayers.stroke,
            )
        }

        DrawingFeatureType.POLYGON,
        DrawingFeatureType.RECTANGLE,
        DrawingFeatureType.ELLIPSE -> renderClosedShape(
            featureType = drawing.featureType,
            points = drawing.points,
            strokeColor = drawing.color.hex,
            lineWidth = DRAWING_LINE_WIDTH,
            layers = selectedShapeLayers,
        )

        DrawingFeatureType.POI -> Unit
    }
}

@Composable
private fun renderPoiDrawing(
    drawing: MapDrawing,
    layers: PoiLayerPlacement,
) {
    val center = drawing.points.firstOrNull()?.toLatLng() ?: return
    layers.halo?.let { placement ->
        renderPoiSymbol(
            center = center,
            color = SELECTION_HALO_COLOR,
            size = SELECTED_POI_HALO_SIZE,
            placement = placement,
            imageOffset = SELECTED_POI_HALO_OFFSET,
        )
    }
    renderPoiSymbol(
        center = center,
        color = drawing.color.hex,
        size = POI_SYMBOL_SIZE,
        placement = layers.symbol,
    )
}

@Composable
private fun renderPoiSymbol(
    center: org.maplibre.android.geometry.LatLng,
    color: String,
    size: Float,
    placement: LayerPlacement,
    imageOffset: Array<Float> = emptyArray(),
) {
    Symbol(
        centerState = remember(center) { CenterState(center) },
        imageId = R.drawable.iconlocationpinfilled_bitmap,
        sdf = true,
        color = color,
        size = size,
        imageAnchor = ICON_ANCHOR_BOTTOM,
        imageOffset = imageOffset,
        layerId = placement.layerId,
        belowLayerId = placement.belowLayerId,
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
                layerId = handleConnectorLayer.layerId,
                belowLayerId = handleConnectorLayer.belowLayerId,
            )
        }
        drawing.parametricEditHandles().forEach { handle ->
            renderHandleCircle(handle.point, EDIT_HANDLE_RADIUS, SELECTED_VERTEX_HANDLE_COLOR)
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
            layerId = handleLayer.layerId,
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
        renderHandleCircle(handle.point, handle.radius, handleColor)
    }
}

@Composable
private fun renderHandleCircle(
    point: GeoPoint,
    radius: Float,
    color: String,
) {
    Circle(
        centerState = remember(point) { CenterState(point.toLatLng()) },
        radius = radius,
        color = color,
        layerId = handleLayer.layerId,
    )
}

@Composable
private fun renderLine(
    points: List<GeoPoint>,
    strokeColor: String,
    lineWidth: Float,
    placement: LayerPlacement,
) {
    if (points.size < 2) return
    Polyline(
        points = points.map(GeoPoint::toLatLng),
        color = strokeColor,
        lineWidth = lineWidth,
        layerId = placement.layerId,
        belowLayerId = placement.belowLayerId,
    )
}

@Composable
private fun renderClosedShape(
    featureType: DrawingFeatureType,
    points: List<GeoPoint>,
    strokeColor: String,
    lineWidth: Float,
    layers: ShapeLayerPlacement,
) {
    if (!featureType.isClosedShapeFeature()) return

    layers.halo?.let { placement ->
        renderClosedShapeOutline(
            points = points,
            strokeColor = SELECTION_HALO_COLOR,
            lineWidth = HALO_LINE_WIDTH,
            placement = placement,
        )
    }
    renderClosedShapeFill(
        points = points,
        fillColor = strokeColor,
        placement = layers.fill,
    )
    renderClosedShapeOutline(
        points = points,
        strokeColor = strokeColor,
        lineWidth = lineWidth,
        placement = layers.stroke,
    )
}

@Composable
private fun renderClosedShapeFill(
    points: List<GeoPoint>,
    fillColor: String,
    placement: LayerPlacement,
) {
    val mapPoints = points.map(GeoPoint::toLatLng)
    if (mapPoints.size < 3) return
    Polygon(
        state = remember(mapPoints) { PolygonState(mapPoints) },
        fillColor = fillColor,
        borderColor = fillColor,
        opacity = DRAWING_FILL_OPACITY,
        layerId = placement.layerId,
    )
}

@Composable
private fun renderClosedShapeOutline(
    points: List<GeoPoint>,
    strokeColor: String,
    lineWidth: Float,
    placement: LayerPlacement,
) {
    val mapPoints = points.map(GeoPoint::toLatLng)
    if (mapPoints.size < 2) return
    val borderPoints = if (mapPoints.size >= 3) mapPoints + mapPoints.first() else mapPoints
    Polyline(
        points = borderPoints,
        color = strokeColor,
        lineWidth = lineWidth,
        layerId = placement.layerId,
        belowLayerId = placement.belowLayerId,
    )
}

private fun DrawingFeatureType.isClosedShapeFeature(): Boolean = when (this) {
    DrawingFeatureType.POLYGON,
    DrawingFeatureType.RECTANGLE,
    DrawingFeatureType.ELLIPSE -> true

    DrawingFeatureType.LINE,
    DrawingFeatureType.POI -> false
}

private fun DrawingToolMode.previewFeatureType(): DrawingFeatureType? = when (this) {
    DrawingToolMode.HAND -> null
    DrawingToolMode.ERASER -> DrawingFeatureType.LINE
    DrawingToolMode.POI -> DrawingFeatureType.POI
    DrawingToolMode.LINE -> DrawingFeatureType.LINE
    DrawingToolMode.POLYGON -> DrawingFeatureType.POLYGON
    DrawingToolMode.RECTANGLE -> DrawingFeatureType.RECTANGLE
    DrawingToolMode.ELLIPSE -> DrawingFeatureType.ELLIPSE
}
