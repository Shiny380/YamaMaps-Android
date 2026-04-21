package com.example.mapapp.draw

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingGestureOverlayTest {
    @Test
    fun hasDraggedBeyondTouchSlop_onlyTriggersPastThreshold() {
        val pendingStroke = PendingStroke(
            screenX = 10f,
            screenY = 10f,
            mapPoint = GeoPoint(latitude = -36.0, longitude = 148.0),
        )

        assertFalse(
            hasDraggedBeyondTouchSlop(
                pendingStroke = pendingStroke,
                x = 13f,
                y = 14f,
                touchSlop = 5f,
            )
        )
        assertTrue(
            hasDraggedBeyondTouchSlop(
                pendingStroke = pendingStroke,
                x = 16f,
                y = 18f,
                touchSlop = 5f,
            )
        )
    }

    @Test
    fun shouldPassTouchThroughToHitTarget_rejectsVertexAndEndpointHandles() {
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = 5L,
                selectedDrawingMode = DrawMode.RECTANGLE,
                hitTarget = DrawingHitTarget.Vertex(drawingId = 5L, vertexIndex = 1),
            )
        )
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = 6L,
                selectedDrawingMode = DrawMode.LINE,
                hitTarget = DrawingHitTarget.Endpoint(drawingId = 6L, endpointIndex = 0),
            )
        )
    }

    @Test
    fun shouldPassTouchThroughToHitTarget_rejectsBodyHitsForOverlayManagedDragging() {
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = 7L,
                selectedDrawingMode = DrawMode.POLYGON,
                hitTarget = DrawingHitTarget.DrawingBody(drawingId = 7L),
            )
        )
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = 7L,
                selectedDrawingMode = DrawMode.RECTANGLE,
                hitTarget = DrawingHitTarget.DrawingBody(drawingId = 7L),
            )
        )
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = 7L,
                selectedDrawingMode = DrawMode.LINE,
                hitTarget = DrawingHitTarget.DrawingBody(drawingId = 7L),
            )
        )
    }

    @Test
    fun shouldPassTouchThroughToHitTarget_rejectsSegmentAndOtherDrawings() {
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = 9L,
                selectedDrawingMode = DrawMode.POLYGON,
                hitTarget = DrawingHitTarget.Segment(drawingId = 9L, segmentIndex = 0),
            )
        )
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = 9L,
                selectedDrawingMode = DrawMode.POLYGON,
                hitTarget = DrawingHitTarget.Vertex(drawingId = 3L, vertexIndex = 0),
            )
        )
    }
}
