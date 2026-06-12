package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun hasReachedLongPressTimeout_triggersAtThreshold() {
        assertFalse(
            hasReachedLongPressTimeout(
                downTimeMillis = 100L,
                eventTimeMillis = 599L,
                longPressTimeoutMillis = 500,
            )
        )
        assertTrue(
            hasReachedLongPressTimeout(
                downTimeMillis = 100L,
                eventTimeMillis = 600L,
                longPressTimeoutMillis = 500,
            )
        )
    }

    @Test
    fun isLineEndpointContinuationTarget_onlyReturnsTrueForLineEndpoints() {
        assertTrue(
            isLineEndpointContinuationTarget(
                GestureHandleTarget.ActiveStrokeEndpoint(ActiveStrokeEndpointHandle.START)
            )
        )
        assertTrue(
            isLineEndpointContinuationTarget(
                GestureHandleTarget.DrawingHandle(
                    DrawingHitTarget.Endpoint(drawingId = "7", endpointIndex = 2),
                )
            )
        )
        assertFalse(
            isLineEndpointContinuationTarget(
                GestureHandleTarget.ActiveStrokeVertex(vertexIndex = 1)
            )
        )
        assertFalse(
            isLineEndpointContinuationTarget(
                GestureHandleTarget.DrawingHandle(
                    DrawingHitTarget.Vertex(drawingId = "7", vertexIndex = 1),
                )
            )
        )
    }

    @Test
    fun canLongPressStartFreehandLine_onlyAllowsEmptyLineCanvasWithoutHandleTarget() {
        assertTrue(
            canLongPressStartFreehandLine(
                mode = DrawingToolMode.LINE,
                hasActiveStroke = false,
                draggableHandleTarget = null,
            )
        )
        assertFalse(
            canLongPressStartFreehandLine(
                mode = DrawingToolMode.LINE,
                hasActiveStroke = true,
                draggableHandleTarget = null,
            )
        )
        assertFalse(
            canLongPressStartFreehandLine(
                mode = DrawingToolMode.POLYGON,
                hasActiveStroke = false,
                draggableHandleTarget = null,
            )
        )
        assertFalse(
            canLongPressStartFreehandLine(
                mode = DrawingToolMode.LINE,
                hasActiveStroke = false,
                draggableHandleTarget = GestureHandleTarget.ActiveStrokeEndpoint(
                    ActiveStrokeEndpointHandle.START,
                ),
            )
        )
    }

    @Test
    fun shouldPassTouchThroughToHitTarget_rejectsVertexAndEndpointHandles() {
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = "5",
                selectedDrawingFeatureType = DrawingFeatureType.RECTANGLE,
                hitTarget = DrawingHitTarget.Vertex(drawingId = "5", vertexIndex = 1),
            )
        )
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = "6",
                selectedDrawingFeatureType = DrawingFeatureType.LINE,
                hitTarget = DrawingHitTarget.Endpoint(drawingId = "6", endpointIndex = 0),
            )
        )
    }

    @Test
    fun shouldPassTouchThroughToHitTarget_rejectsBodyHitsForOverlayManagedDragging() {
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = "7",
                selectedDrawingFeatureType = DrawingFeatureType.POLYGON,
                hitTarget = DrawingHitTarget.DrawingBody(drawingId = "7"),
            )
        )
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = "7",
                selectedDrawingFeatureType = DrawingFeatureType.RECTANGLE,
                hitTarget = DrawingHitTarget.DrawingBody(drawingId = "7"),
            )
        )
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = "7",
                selectedDrawingFeatureType = DrawingFeatureType.LINE,
                hitTarget = DrawingHitTarget.DrawingBody(drawingId = "7"),
            )
        )
    }

    @Test
    fun shouldPassTouchThroughToHitTarget_rejectsSegmentAndOtherDrawings() {
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = "9",
                selectedDrawingFeatureType = DrawingFeatureType.POLYGON,
                hitTarget = DrawingHitTarget.Segment(drawingId = "9", segmentIndex = 0),
            )
        )
        assertFalse(
            shouldPassTouchThroughToHitTarget(
                selectedDrawingId = "9",
                selectedDrawingFeatureType = DrawingFeatureType.POLYGON,
                hitTarget = DrawingHitTarget.Vertex(drawingId = "3", vertexIndex = 0),
            )
        )
    }

    @Test
    fun shouldHandleMissedTouchInOverlay_onlyKeepsModesThatCanStartDrawing() {
        assertFalse(shouldHandleMissedTouchInOverlay(DrawMode.HAND))
        assertTrue(shouldHandleMissedTouchInOverlay(DrawMode.HAND, hasSelection = true))
        assertTrue(shouldHandleMissedTouchInOverlay(DrawMode.POI))
        assertTrue(shouldHandleMissedTouchInOverlay(DrawMode.ERASER))
        assertTrue(shouldHandleMissedTouchInOverlay(DrawMode.LINE))
        assertTrue(shouldHandleMissedTouchInOverlay(DrawMode.POLYGON))
        assertTrue(shouldHandleMissedTouchInOverlay(DrawMode.RECTANGLE))
        assertTrue(shouldHandleMissedTouchInOverlay(DrawMode.ELLIPSE))
    }

    @Test
    fun resolveActionDown_selectedDrawingHandlesUseCurrentProjection() {
        val canvasState = selectedLineCanvasState()
        val touch = ScreenPoint(x = 152f, y = 0f)

        val staleResolution = resolveActionDown(
            canvasState = canvasState,
            touch = touch,
            viewport = viewport(maxX = 250f),
            projector = projector(offsetX = 0f),
        )
        val currentResolution = resolveActionDown(
            canvasState = canvasState,
            touch = touch,
            viewport = viewport(maxX = 250f),
            projector = projector(offsetX = 100f),
        )

        assertNull(staleResolution.selectedDrawingDraggableTarget)
        assertNull(staleResolution.completedDrawingHit)
        assertEquals(
            GestureHandleTarget.DrawingHandle(
                DrawingHitTarget.Vertex(drawingId = "7", vertexIndex = 1),
            ),
            currentResolution.selectedDrawingDraggableTarget,
        )
        assertEquals(
            DrawingHitTarget.Vertex(drawingId = "7", vertexIndex = 1),
            currentResolution.completedDrawingHit?.target,
        )
    }

    @Test
    fun resolveActionDown_activeStrokeHandlesUseCurrentProjection() {
        val canvasState = activeStrokeCanvasState()
        val touch = ScreenPoint(x = 152f, y = 0f)

        val staleResolution = resolveActionDown(
            canvasState = canvasState,
            touch = touch,
            viewport = viewport(maxX = 250f),
            projector = projector(offsetX = 0f),
        )
        val currentResolution = resolveActionDown(
            canvasState = canvasState,
            touch = touch,
            viewport = viewport(maxX = 250f),
            projector = projector(offsetX = 100f),
        )

        assertNull(staleResolution.activeStrokeDraggableTarget)
        assertEquals(
            GestureHandleTarget.ActiveStrokeVertex(vertexIndex = 1),
            currentResolution.activeStrokeDraggableTarget,
        )
        assertTrue(currentResolution.shouldHandleInOverlay)
    }

    @Test
    fun resolveActionDown_reusesSameHitForOwnershipAndPendingDrag() {
        val resolution = resolveActionDown(
            canvasState = selectedLineCanvasState(),
            touch = ScreenPoint(x = 152f, y = 0f),
            viewport = viewport(maxX = 250f),
            projector = projector(offsetX = 100f),
        )

        assertEquals(
            GestureHandleTarget.DrawingHandle(
                DrawingHitTarget.Vertex(drawingId = "7", vertexIndex = 1),
            ),
            resolution.draggableHandleTarget,
        )
        assertEquals(
            (resolution.draggableHandleTarget as GestureHandleTarget.DrawingHandle).target,
            resolution.completedDrawingHit?.target,
        )
        assertTrue(resolution.shouldHandleInOverlay)
    }

    @Test
    fun resolveActionDown_blankHandTouchPassesThrough() {
        val resolution = resolveActionDown(
            canvasState = DrawingCanvasState(),
            touch = ScreenPoint(x = 40f, y = 40f),
            viewport = viewport(maxX = 250f),
            projector = projector(offsetX = 0f),
        )

        assertNull(resolution.activeStrokeDraggableTarget)
        assertNull(resolution.selectedDrawingDraggableTarget)
        assertNull(resolution.completedDrawingHit)
        assertFalse(resolution.shouldHandleInOverlay)
    }

    @Test
    fun resolveActionDown_blankTouchWithSelectionStaysInOverlay() {
        val resolution = resolveActionDown(
            canvasState = selectedLineCanvasState(),
            touch = ScreenPoint(x = 40f, y = 40f),
            viewport = viewport(maxX = 250f),
            projector = projector(offsetX = 100f),
        )

        assertNull(resolution.activeStrokeDraggableTarget)
        assertNull(resolution.selectedDrawingDraggableTarget)
        assertNull(resolution.completedDrawingHit)
        assertTrue(resolution.shouldHandleInOverlay)
    }

    @Test
    fun resolveActionDown_selectedPoiUsesBodyHitForDrag() {
        val resolution = resolveActionDown(
            canvasState = selectedPoiCanvasState(),
            touch = ScreenPoint(x = 103f, y = 4f),
            viewport = viewport(maxX = 250f),
            projector = projector(offsetX = 100f),
        )

        assertEquals(
            GestureHandleTarget.DrawingHandle(
                DrawingHitTarget.DrawingBody(drawingId = "11"),
            ),
            resolution.selectedDrawingDraggableTarget,
        )
        assertEquals(
            DrawingHitTarget.DrawingBody("11"),
            resolution.completedDrawingHit?.target,
        )
        assertTrue(resolution.shouldHandleInOverlay)
    }

    @Test
    fun resolveActionDown_selectedPoiHasNoVertexHandleTarget() {
        val resolution = resolveActionDown(
            canvasState = selectedPoiCanvasState(),
            touch = ScreenPoint(x = 103f, y = 4f),
            viewport = viewport(maxX = 250f),
            projector = projector(offsetX = 100f),
        )

        assertFalse(
            (resolution.selectedDrawingDraggableTarget as? GestureHandleTarget.DrawingHandle)
                ?.target is DrawingHitTarget.Vertex
        )
        assertFalse(
            (resolution.selectedDrawingDraggableTarget as? GestureHandleTarget.DrawingHandle)
                ?.target is DrawingHitTarget.Endpoint
        )
    }

    private fun selectedLineCanvasState(): DrawingCanvasState = DrawingCanvasState().apply {
        loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = "7",
                    featureType = DrawingFeatureType.LINE,
                    points = listOf(
                        GeoPoint(latitude = 0.0, longitude = 0.0),
                        GeoPoint(latitude = 0.0, longitude = 1.0),
                        GeoPoint(latitude = 0.0, longitude = 2.0),
                    ),
                )
            )
        )
        selectDrawing("7")
    }

    private fun activeStrokeCanvasState(): DrawingCanvasState = DrawingCanvasState().apply {
        setTool(DrawMode.LINE)
        startStroke(GeoPoint(latitude = 0.0, longitude = 0.0))
        appendPoint(GeoPoint(latitude = 0.0, longitude = 1.0))
        appendPoint(GeoPoint(latitude = 0.0, longitude = 2.0))
    }

    private fun selectedPoiCanvasState(): DrawingCanvasState = DrawingCanvasState().apply {
        loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = "11",
                    featureType = DrawingFeatureType.POI,
                    geometry = SinglePointGeometry(
                        point = GeoPoint(latitude = 0.0, longitude = 0.0),
                    ),
                )
            )
        )
        selectDrawing("11")
    }

    private fun viewport(maxX: Float): HandleViewport = HandleViewport(
        minX = 0f,
        minY = 0f,
        maxX = maxX,
        maxY = 100f,
    )

    private fun projector(offsetX: Float): (GeoPoint) -> ScreenPoint = { point ->
        ScreenPoint(
            x = offsetX + (point.longitude.toFloat() * 50f),
            y = point.latitude.toFloat() * 50f,
        )
    }
}
