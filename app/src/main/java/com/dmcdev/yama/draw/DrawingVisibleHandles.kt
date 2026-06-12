package com.dmcdev.yama.draw

import org.maplibre.android.maps.MapLibreMap
import kotlin.math.ceil
import kotlin.math.hypot

private const val ENDPOINT_HANDLE_RADIUS_PX = 10f
private const val DEFAULT_INTERMEDIATE_HANDLE_RADIUS_PX = 8f
private const val MIN_INTERMEDIATE_HANDLE_RADIUS_PX = 4f
private const val MIN_VISIBLE_HANDLE_SPACING_PX = 28f
private const val MAX_VISIBLE_HANDLES_PER_SHAPE = 32
private const val MAX_DECLUTTER_SPACING_PX = 10_000f
private const val HANDLE_SPACING_GROWTH_FACTOR = 1.35f
private const val HANDLE_VIEWPORT_MARGIN_PX = 24f

internal enum class VisibleHandleContext {
    ACTIVE_STROKE,
    SELECTED_DRAWING,
}

internal enum class VisibleHandleRole {
    START,
    END,
    INTERMEDIATE,
}

internal data class ProjectedVertexHandle(
    val pointIndex: Int,
    val point: GeoPoint,
    val screenPoint: ScreenPoint,
)

internal data class VisibleHandle(
    val pointIndex: Int,
    val point: GeoPoint,
    val screenPoint: ScreenPoint,
    val radius: Float,
    val role: VisibleHandleRole,
)

internal data class DrawingVisibleHandleSnapshot(
    val activeStrokeHandles: List<VisibleHandle> = emptyList(),
    val selectedDrawingHandles: Map<String, List<VisibleHandle>> = emptyMap(),
)

internal data class DrawingVisibleHandleSnapshotInputs(
    val drawings: List<MapDrawing> = emptyList(),
    val selectedDrawingId: String? = null,
    val selectedTool: DrawingToolMode = DrawingToolMode.HAND,
    val activeStroke: List<GeoPoint> = emptyList(),
) {
    val hasActiveStroke: Boolean
        get() = activeStroke.isNotEmpty()
}

internal data class DrawingVisibleHandleSnapshotRebuildRequest(
    val viewportVersion: Int,
    val inputs: DrawingVisibleHandleSnapshotInputs,
)

internal data class HandleViewport(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val marginPx: Float = 0f,
) {
    fun contains(point: ScreenPoint): Boolean =
        point.x >= minX - marginPx &&
                point.x <= maxX + marginPx &&
                point.y >= minY - marginPx &&
                point.y <= maxY + marginPx
}

internal fun currentHandleViewport(map: MapLibreMap): HandleViewport? {
    val visibleRegion = map.projection.visibleRegion
    val corners = listOf(
        visibleRegion.farLeft,
        visibleRegion.farRight,
        visibleRegion.nearRight,
        visibleRegion.nearLeft,
    ).filterNotNull().map { corner ->
        map.projection.toScreenLocation(corner)
    }
    if (corners.isEmpty()) return null

    return HandleViewport(
        minX = corners.minOf { it.x },
        minY = corners.minOf { it.y },
        maxX = corners.maxOf { it.x },
        maxY = corners.maxOf { it.y },
        marginPx = HANDLE_VIEWPORT_MARGIN_PX,
    )
}

internal fun buildDrawingVisibleHandleSnapshot(
    canvasState: DrawingCanvasState,
    map: MapLibreMap?,
): DrawingVisibleHandleSnapshot {
    return buildDrawingVisibleHandleSnapshot(
        inputs = buildDrawingVisibleHandleSnapshotInputs(canvasState),
        map = map,
    )
}

internal fun buildDrawingVisibleHandleSnapshotInputs(
    canvasState: DrawingCanvasState,
): DrawingVisibleHandleSnapshotInputs = DrawingVisibleHandleSnapshotInputs(
    drawings = canvasState.drawings,
    selectedDrawingId = canvasState.selectedDrawingId,
    selectedTool = canvasState.selectedTool,
    activeStroke = canvasState.activeStroke,
)

internal fun buildDrawingVisibleHandleSnapshotRebuildRequest(
    canvasState: DrawingCanvasState,
    viewportVersion: Int,
): DrawingVisibleHandleSnapshotRebuildRequest = DrawingVisibleHandleSnapshotRebuildRequest(
    viewportVersion = viewportVersion,
    inputs = buildDrawingVisibleHandleSnapshotInputs(canvasState),
)

internal fun buildDrawingVisibleHandleSnapshot(
    inputs: DrawingVisibleHandleSnapshotInputs,
    map: MapLibreMap?,
): DrawingVisibleHandleSnapshot {
    val currentMap = map ?: return DrawingVisibleHandleSnapshot()
    val viewport = currentHandleViewport(currentMap)

    val activeStrokeHandles = if (
        inputs.hasActiveStroke &&
        (inputs.selectedTool == DrawingToolMode.LINE || inputs.selectedTool == DrawingToolMode.POLYGON)
    ) {
        deriveVisibleHandles(
            featureType = inputs.selectedTool.toFeatureTypeOrNull()
                ?: error("Active stroke handles require a feature-creating tool."),
            points = inputs.activeStroke,
            context = VisibleHandleContext.ACTIVE_STROKE,
            viewport = viewport,
        ) { point ->
            currentMap.projection.toScreenLocation(point.toLatLng()).let { screenPoint ->
                ScreenPoint(screenPoint.x, screenPoint.y)
            }
        }
    } else {
        emptyList()
    }

    val selectedDrawingHandles = inputs.selectedDrawingId
        ?.let { selectedDrawingId ->
            inputs.drawings.firstOrNull { it.id == selectedDrawingId }
        }
        ?.takeIf { drawing ->
            !drawing.isParametricShape() &&
                    (drawing.featureType == DrawingFeatureType.LINE || drawing.featureType == DrawingFeatureType.POLYGON)
        }
        ?.let { drawing ->
            mapOf(
                drawing.id to deriveVisibleHandles(
                    featureType = drawing.featureType,
                    points = drawing.points,
                    context = VisibleHandleContext.SELECTED_DRAWING,
                    viewport = viewport,
                ) { point ->
                    currentMap.projection.toScreenLocation(point.toLatLng()).let { screenPoint ->
                        ScreenPoint(screenPoint.x, screenPoint.y)
                    }
                }
            )
        }.orEmpty()

    return DrawingVisibleHandleSnapshot(
        activeStrokeHandles = activeStrokeHandles,
        selectedDrawingHandles = selectedDrawingHandles,
    )
}

internal fun projectVertexHandles(
    points: List<GeoPoint>,
    projector: (GeoPoint) -> ScreenPoint?,
): List<ProjectedVertexHandle> = points.mapIndexedNotNull { index, point ->
    projector(point)?.let { screenPoint ->
        ProjectedVertexHandle(
            pointIndex = index,
            point = point,
            screenPoint = screenPoint,
        )
    }
}

internal fun deriveVisibleHandles(
    featureType: DrawingFeatureType,
    points: List<GeoPoint>,
    context: VisibleHandleContext,
    viewport: HandleViewport? = null,
    projector: (GeoPoint) -> ScreenPoint?,
): List<VisibleHandle> {
    val projectedPoints = projectVertexHandles(points = points, projector = projector)
    if (projectedPoints.isEmpty()) return emptyList()
    return deriveVisibleHandles(
        featureType = featureType,
        projectedPoints = projectedPoints,
        context = context,
        viewport = viewport,
    )
}

internal fun deriveVisibleHandles(
    featureType: DrawingFeatureType,
    projectedPoints: List<ProjectedVertexHandle>,
    context: VisibleHandleContext,
    viewport: HandleViewport? = null,
    minSpacingPx: Float = MIN_VISIBLE_HANDLE_SPACING_PX,
    maxVisibleHandles: Int = MAX_VISIBLE_HANDLES_PER_SHAPE,
): List<VisibleHandle> {
    if (projectedPoints.isEmpty()) return emptyList()
    val viewportProjectedPoints = projectedPoints.filterToViewport(viewport)
    if (viewportProjectedPoints.isEmpty()) return emptyList()

    val keepTailEndpoint = shouldKeepTailEndpoint(featureType = featureType, context = context)
    val viewportIndices = viewportProjectedPoints.mapTo(mutableSetOf()) { it.pointIndex }
    val requiredIndices = buildSet {
        val firstIndex = projectedPoints.first().pointIndex
        if (firstIndex in viewportIndices) {
            add(firstIndex)
        }

        val lastIndex = projectedPoints.last().pointIndex
        if (keepTailEndpoint && projectedPoints.size > 1 && lastIndex in viewportIndices) {
            add(lastIndex)
        }
    }

    var spacingPx = minSpacingPx
    var keptPoints = keepDeclutteredHandles(
        projectedPoints = viewportProjectedPoints,
        requiredIndices = requiredIndices,
        minSpacingPx = spacingPx,
    )
    while (keptPoints.size > maxVisibleHandles && spacingPx < MAX_DECLUTTER_SPACING_PX) {
        spacingPx *= HANDLE_SPACING_GROWTH_FACTOR
        keptPoints = keepDeclutteredHandles(
            projectedPoints = viewportProjectedPoints,
            requiredIndices = requiredIndices,
            minSpacingPx = spacingPx,
        )
    }

    val cappedPoints = capVisibleHandles(
        handles = keptPoints,
        requiredIndices = requiredIndices,
        maxVisibleHandles = maxVisibleHandles,
    )
    return cappedPoints.map { handle ->
        VisibleHandle(
            pointIndex = handle.pointIndex,
            point = handle.point,
            screenPoint = handle.screenPoint,
            radius = resolveHandleRadius(
                handle = handle,
                projectedPoints = viewportProjectedPoints,
                spacingPx = spacingPx,
                requiredIndices = requiredIndices,
            ),
            role = resolveHandleRole(
                handle = handle,
                projectedPoints = projectedPoints,
                requiredIndices = requiredIndices,
            ),
        )
    }
}

private fun List<ProjectedVertexHandle>.filterToViewport(
    viewport: HandleViewport?,
): List<ProjectedVertexHandle> = if (viewport == null) {
    this
} else {
    filter { handle -> viewport.contains(handle.screenPoint) }
}

private fun shouldKeepTailEndpoint(
    featureType: DrawingFeatureType,
    context: VisibleHandleContext,
): Boolean = when (context) {
    VisibleHandleContext.ACTIVE_STROKE ->
        featureType == DrawingFeatureType.LINE || featureType == DrawingFeatureType.POLYGON

    VisibleHandleContext.SELECTED_DRAWING -> featureType == DrawingFeatureType.LINE
}

private fun keepDeclutteredHandles(
    projectedPoints: List<ProjectedVertexHandle>,
    requiredIndices: Set<Int>,
    minSpacingPx: Float,
): List<ProjectedVertexHandle> {
    if (projectedPoints.isEmpty()) return emptyList()

    val lastProjectedPoint = projectedPoints.last()
    val keepLast = lastProjectedPoint.pointIndex in requiredIndices
    val kept = mutableListOf(projectedPoints.first())
    var lastKeptPoint = projectedPoints.first()

    projectedPoints.drop(1).forEach { candidate ->
        if (keepLast && candidate.pointIndex == lastProjectedPoint.pointIndex) {
            return@forEach
        }
        if (screenDistance(lastKeptPoint.screenPoint, candidate.screenPoint) >= minSpacingPx) {
            kept += candidate
            lastKeptPoint = candidate
        }
    }

    if (keepLast && kept.last().pointIndex != lastProjectedPoint.pointIndex) {
        kept += lastProjectedPoint
    }

    return kept
}

private fun capVisibleHandles(
    handles: List<ProjectedVertexHandle>,
    requiredIndices: Set<Int>,
    maxVisibleHandles: Int,
): List<ProjectedVertexHandle> {
    if (handles.size <= maxVisibleHandles) return handles

    val requiredHandles = handles.filter { it.pointIndex in requiredIndices }
    if (requiredHandles.size >= maxVisibleHandles) {
        return requiredHandles.take(maxVisibleHandles)
    }

    val optionalHandles = handles.filterNot { it.pointIndex in requiredIndices }
    val optionalSlots = maxVisibleHandles - requiredHandles.size
    val step = ceil(optionalHandles.size / optionalSlots.toFloat()).toInt().coerceAtLeast(1)
    val sampledOptionalIndices = optionalHandles
        .filterIndexed { index, _ -> index % step == 0 }
        .take(optionalSlots)
        .mapTo(mutableSetOf()) { it.pointIndex }

    return handles.filter { handle ->
        handle.pointIndex in requiredIndices || handle.pointIndex in sampledOptionalIndices
    }
}

private fun resolveHandleRadius(
    handle: ProjectedVertexHandle,
    projectedPoints: List<ProjectedVertexHandle>,
    spacingPx: Float,
    requiredIndices: Set<Int>,
): Float {
    if (handle.pointIndex in requiredIndices) {
        return ENDPOINT_HANDLE_RADIUS_PX
    }

    val handlePosition = projectedPoints.indexOfFirst { it.pointIndex == handle.pointIndex }
    if (handlePosition == -1) {
        return DEFAULT_INTERMEDIATE_HANDLE_RADIUS_PX
    }

    val localSpacing = listOfNotNull(
        projectedPoints.getOrNull(handlePosition - 1)?.screenPoint,
        projectedPoints.getOrNull(handlePosition + 1)?.screenPoint,
    ).map { neighbor ->
        screenDistance(handle.screenPoint, neighbor)
    }.minOrNull() ?: spacingPx

    val normalizedSpacing = (localSpacing / spacingPx).coerceIn(0f, 1f)
    return MIN_INTERMEDIATE_HANDLE_RADIUS_PX +
            ((DEFAULT_INTERMEDIATE_HANDLE_RADIUS_PX - MIN_INTERMEDIATE_HANDLE_RADIUS_PX) *
                    normalizedSpacing)
}

private fun resolveHandleRole(
    handle: ProjectedVertexHandle,
    projectedPoints: List<ProjectedVertexHandle>,
    requiredIndices: Set<Int>,
): VisibleHandleRole = when {
    handle.pointIndex == projectedPoints.first().pointIndex -> VisibleHandleRole.START
    handle.pointIndex == projectedPoints.last().pointIndex &&
            handle.pointIndex in requiredIndices &&
            projectedPoints.last().pointIndex != projectedPoints.first().pointIndex ->
        VisibleHandleRole.END

    else -> VisibleHandleRole.INTERMEDIATE
}

private fun screenDistance(
    first: ScreenPoint,
    second: ScreenPoint,
): Float = hypot(first.x - second.x, first.y - second.y)
