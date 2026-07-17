package com.dmcdev.yama.draw

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private const val DEFAULT_DRAWING_HIT_RADIUS_PX = 28f
private const val DEFAULT_POI_HIT_RADIUS_PX = 36f
private const val DEFAULT_VERTEX_HIT_RADIUS_PX = 30f
private const val DEFAULT_SEGMENT_HIT_RADIUS_PX = 22f
private const val DEFAULT_PUCK_HIT_RADIUS_PX = 28f

data class ScreenPoint(
    val x: Float,
    val y: Float,
)

sealed interface DrawingHitTarget {
    data class DrawingBody(val drawingId: String) : DrawingHitTarget
    data class Vertex(val drawingId: String, val vertexIndex: Int) : DrawingHitTarget
    data class Segment(val drawingId: String, val segmentIndex: Int) : DrawingHitTarget
    data class Endpoint(val drawingId: String, val endpointIndex: Int) : DrawingHitTarget
    data class RectangleCorner(val drawingId: String, val corner: RectangleCornerHandle) :
        DrawingHitTarget

    data class EllipseCenter(val drawingId: String) : DrawingHitTarget
    data class EllipseAxisHandle(val drawingId: String, val axis: EllipseAxis) : DrawingHitTarget
    data class ShapeRotateHandle(val drawingId: String) : DrawingHitTarget
    data object LocationPuck : DrawingHitTarget
}

data class DrawingHitResult(
    val target: DrawingHitTarget,
    val distancePx: Float,
)

data class ProjectedDrawing(
    val drawing: MapDrawing,
    val points: List<ScreenPoint>,
)

data class ProjectedHandle(
    val target: DrawingHitTarget,
    val point: ScreenPoint,
)

private data class BodyHitCandidate(
    val projectedDrawing: ProjectedDrawing,
    val distancePx: Float,
    val priority: Int,
)

object DrawingHitTesting {
    fun nearestHandleHit(
        tap: ScreenPoint,
        handles: List<ProjectedHandle>,
        hitRadiusPx: Float = DEFAULT_VERTEX_HIT_RADIUS_PX,
    ): DrawingHitResult? {
        val nearest = handles
            .map { handle ->
                DrawingHitResult(
                    target = handle.target,
                    distancePx = distance(tap, handle.point),
                )
            }
            .minByOrNull(DrawingHitResult::distancePx)
            ?: return null

        return nearest.takeIf { it.distancePx <= hitRadiusPx }
    }

    fun nearestDrawingBodyHit(
        tap: ScreenPoint,
        drawings: List<ProjectedDrawing>,
        hitRadiusPx: Float = DEFAULT_DRAWING_HIT_RADIUS_PX,
    ): DrawingHitResult? = nearestDrawingBodyHit(
        tap = tap,
        drawings = drawings,
        hitRadiusPx = hitRadiusPx,
        predicate = { true },
    )

    fun preferredDrawingBodyHit(
        tap: ScreenPoint,
        drawings: List<ProjectedDrawing>,
        hitRadiusPx: Float = DEFAULT_DRAWING_HIT_RADIUS_PX,
    ): DrawingHitResult? {
        val candidate = drawings
            .mapNotNull { projected ->
                nearestDistanceToDrawing(tap, projected)?.let { distance ->
                    BodyHitCandidate(
                        projectedDrawing = projected,
                        distancePx = distance,
                        priority = bodyHitPriority(projected.drawing.featureType),
                    )
                }
            }
            .filter { candidate ->
                candidate.distancePx <= bodyHitRadius(
                    featureType = candidate.projectedDrawing.drawing.featureType,
                    defaultHitRadiusPx = hitRadiusPx,
                )
            }
            .minWithOrNull(compareBy<BodyHitCandidate>({ it.priority }, { it.distancePx }))
            ?: return null

        return DrawingHitResult(
            target = DrawingHitTarget.DrawingBody(candidate.projectedDrawing.drawing.id),
            distancePx = candidate.distancePx,
        )
    }

    fun nearestVertexHit(
        tap: ScreenPoint,
        drawing: ProjectedDrawing,
        hitRadiusPx: Float = DEFAULT_VERTEX_HIT_RADIUS_PX,
    ): DrawingHitResult? {
        if (drawing.drawing.featureType in setOf(
                DrawingFeatureType.RECTANGLE,
                DrawingFeatureType.ELLIPSE,
                DrawingFeatureType.POI
            )
        ) {
            return null
        }

        val indexedDistance = drawing.points
            .mapIndexed { index, point -> index to distance(tap, point) }
            .minByOrNull { (_, distance) -> distance }
            ?: return null

        if (indexedDistance.second > hitRadiusPx) {
            return null
        }

        return DrawingHitResult(
            target = DrawingHitTarget.Vertex(drawing.drawing.id, indexedDistance.first),
            distancePx = indexedDistance.second,
        )
    }

    fun nearestSegmentHit(
        tap: ScreenPoint,
        drawing: ProjectedDrawing,
        hitRadiusPx: Float = DEFAULT_SEGMENT_HIT_RADIUS_PX,
    ): DrawingHitResult? {
        val segments = drawing.screenSegments()
        val nearest = segments
            .mapIndexed { index, segment ->
                index to pointToSegmentDistance(tap, segment.first, segment.second)
            }
            .minByOrNull { (_, distance) -> distance }
            ?: return null

        if (nearest.second > hitRadiusPx) {
            return null
        }

        return DrawingHitResult(
            target = DrawingHitTarget.Segment(drawing.drawing.id, nearest.first),
            distancePx = nearest.second,
        )
    }

    fun nearestEndpointHit(
        tap: ScreenPoint,
        drawing: ProjectedDrawing,
        hitRadiusPx: Float = DEFAULT_VERTEX_HIT_RADIUS_PX,
    ): DrawingHitResult? {
        if (drawing.points.size < 2) return null
        if (drawing.drawing.featureType != DrawingFeatureType.LINE) return null

        val endpoints = listOf(0, drawing.points.lastIndex)
            .map { endpointIndex -> endpointIndex to distance(tap, drawing.points[endpointIndex]) }
            .minByOrNull { (_, distance) -> distance }
            ?: return null

        if (endpoints.second > hitRadiusPx) return null

        return DrawingHitResult(
            target = DrawingHitTarget.Endpoint(drawing.drawing.id, endpoints.first),
            distancePx = endpoints.second,
        )
    }

    fun locationPuckHit(
        tap: ScreenPoint,
        puck: ScreenPoint,
        hitRadiusPx: Float = DEFAULT_PUCK_HIT_RADIUS_PX,
    ): DrawingHitResult? {
        val distance = distance(tap, puck)
        if (distance > hitRadiusPx) return null
        return DrawingHitResult(target = DrawingHitTarget.LocationPuck, distancePx = distance)
    }

    private fun nearestDistanceToDrawing(tap: ScreenPoint, projected: ProjectedDrawing): Float? {
        val points = projected.points
        if (points.isEmpty()) return null
        if (points.size == 1) return distance(tap, points.first())
        if (projected.isClosedShape() && pointInPolygon(tap, points)) {
            return 0f
        }

        val segmentDistance = projected
            .screenSegments()
            .map { (start, end) -> pointToSegmentDistance(tap, start, end) }
            .minOrNull() ?: Float.MAX_VALUE

        return segmentDistance
    }
}

private fun bodyHitPriority(featureType: DrawingFeatureType): Int = when (featureType) {
    DrawingFeatureType.POI -> 0
    DrawingFeatureType.LINE -> 1
    DrawingFeatureType.POLYGON,
    DrawingFeatureType.RECTANGLE,
    DrawingFeatureType.ELLIPSE -> 2
}

private fun nearestDrawingBodyHit(
    tap: ScreenPoint,
    drawings: List<ProjectedDrawing>,
    hitRadiusPx: Float,
    predicate: (ProjectedDrawing) -> Boolean,
): DrawingHitResult? {
    val candidate = drawings
        .filter(predicate)
        .mapNotNull { projected ->
            nearestDistanceToProjectedDrawing(tap, projected)?.let { distance ->
                DrawingHitResult(
                    target = DrawingHitTarget.DrawingBody(projected.drawing.id),
                    distancePx = distance,
                )
            }
        }
        .minByOrNull(DrawingHitResult::distancePx)
        ?: return null

    val drawingId = (candidate.target as? DrawingHitTarget.DrawingBody)?.drawingId ?: return null
    val featureType =
        drawings.firstOrNull { it.drawing.id == drawingId }?.drawing?.featureType ?: return null
    return candidate.takeIf {
        it.distancePx <= bodyHitRadius(featureType = featureType, defaultHitRadiusPx = hitRadiusPx)
    }
}

private fun bodyHitRadius(
    featureType: DrawingFeatureType,
    defaultHitRadiusPx: Float,
): Float = when (featureType) {
    DrawingFeatureType.POI -> max(defaultHitRadiusPx, DEFAULT_POI_HIT_RADIUS_PX)
    DrawingFeatureType.LINE,
    DrawingFeatureType.POLYGON,
    DrawingFeatureType.RECTANGLE,
    DrawingFeatureType.ELLIPSE -> defaultHitRadiusPx
}

private fun nearestDistanceToProjectedDrawing(
    tap: ScreenPoint,
    projected: ProjectedDrawing,
): Float? {
    val points = projected.points
    if (points.isEmpty()) return null
    if (points.size == 1) return distance(tap, points.first())
    if (projected.isClosedShape() && pointInPolygon(tap, points)) {
        return 0f
    }

    return projected
        .screenSegments()
        .map { (start, end) -> pointToSegmentDistance(tap, start, end) }
        .minOrNull() ?: Float.MAX_VALUE
}

private fun ProjectedDrawing.screenSegments(): List<Pair<ScreenPoint, ScreenPoint>> {
    if (points.size < 2) return emptyList()

    val edges = points.zipWithNext().toMutableList()
    val closed = drawing.featureType in setOf(
        DrawingFeatureType.POLYGON,
        DrawingFeatureType.RECTANGLE,
        DrawingFeatureType.ELLIPSE
    )
    if (closed) {
        edges += points.last() to points.first()
    }
    return edges
}

private fun ProjectedDrawing.isClosedShape(): Boolean =
    drawing.featureType in setOf(
        DrawingFeatureType.POLYGON,
        DrawingFeatureType.RECTANGLE,
        DrawingFeatureType.ELLIPSE
    )

private fun pointInPolygon(point: ScreenPoint, polygon: List<ScreenPoint>): Boolean {
    if (polygon.size < 3) return false

    var isInside = false
    var previous = polygon.last()
    for (current in polygon) {
        val minY = min(previous.y, current.y)
        val maxY = max(previous.y, current.y)
        val isCandidateEdge = point.y > minY && point.y <= maxY && previous.y != current.y
        if (isCandidateEdge) {
            val xIntersection =
                ((point.y - previous.y) * (current.x - previous.x) / (current.y - previous.y)) + previous.x
            if (xIntersection >= point.x) {
                isInside = !isInside
            }
        }
        previous = current
    }
    return isInside
}

private fun pointToSegmentDistance(
    point: ScreenPoint,
    start: ScreenPoint,
    end: ScreenPoint
): Float {
    val dx = end.x - start.x
    val dy = end.y - start.y
    if (dx == 0f && dy == 0f) return distance(point, start)

    val t = (((point.x - start.x) * dx) + ((point.y - start.y) * dy)) / ((dx * dx) + (dy * dy))
    val clampedT = t.coerceIn(0f, 1f)
    val projection = ScreenPoint(
        x = start.x + (clampedT * dx),
        y = start.y + (clampedT * dy),
    )
    return distance(point, projection)
}

private fun distance(first: ScreenPoint, second: ScreenPoint): Float =
    hypot(first.x - second.x, first.y - second.y)
