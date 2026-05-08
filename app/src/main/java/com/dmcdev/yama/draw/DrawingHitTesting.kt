package com.dmcdev.yama.draw

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private const val DEFAULT_DRAWING_HIT_RADIUS_PX = 28f
private const val DEFAULT_VERTEX_HIT_RADIUS_PX = 30f
private const val DEFAULT_SEGMENT_HIT_RADIUS_PX = 22f
private const val DEFAULT_PUCK_HIT_RADIUS_PX = 28f

data class ScreenPoint(
    val x: Float,
    val y: Float,
)

sealed interface DrawingHitTarget {
    data class DrawingBody(val drawingId: Long) : DrawingHitTarget
    data class Vertex(val drawingId: Long, val vertexIndex: Int) : DrawingHitTarget
    data class Segment(val drawingId: Long, val segmentIndex: Int) : DrawingHitTarget
    data class Endpoint(val drawingId: Long, val endpointIndex: Int) : DrawingHitTarget
    data class RectangleCorner(val drawingId: Long, val corner: RectangleCornerHandle) :
        DrawingHitTarget

    data class EllipseCenter(val drawingId: Long) : DrawingHitTarget
    data class EllipseAxisHandle(val drawingId: Long, val axis: EllipseAxis) : DrawingHitTarget
    data class ShapeRotateHandle(val drawingId: Long) : DrawingHitTarget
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
    ): DrawingHitResult? {
        val candidate = drawings
            .mapNotNull { projected ->
                nearestDistanceToDrawing(tap, projected)?.let { distance ->
                    DrawingHitResult(
                        target = DrawingHitTarget.DrawingBody(projected.drawing.id),
                        distancePx = distance,
                    )
                }
            }
            .minByOrNull(DrawingHitResult::distancePx)

        return candidate?.takeIf { it.distancePx <= hitRadiusPx }
    }

    fun nearestVertexHit(
        tap: ScreenPoint,
        drawing: ProjectedDrawing,
        hitRadiusPx: Float = DEFAULT_VERTEX_HIT_RADIUS_PX,
    ): DrawingHitResult? {
        if (drawing.drawing.mode in setOf(DrawMode.RECTANGLE, DrawMode.ELLIPSE, DrawMode.POI)) {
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
        if (drawing.drawing.mode != DrawMode.LINE) return null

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

private fun ProjectedDrawing.screenSegments(): List<Pair<ScreenPoint, ScreenPoint>> {
    if (points.size < 2) return emptyList()

    val edges = points.zipWithNext().toMutableList()
    val closed = drawing.mode in setOf(DrawMode.POLYGON, DrawMode.RECTANGLE, DrawMode.ELLIPSE)
    if (closed) {
        edges += points.last() to points.first()
    }
    return edges
}

private fun ProjectedDrawing.isClosedShape(): Boolean =
    drawing.mode in setOf(DrawMode.POLYGON, DrawMode.RECTANGLE, DrawMode.ELLIPSE)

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
