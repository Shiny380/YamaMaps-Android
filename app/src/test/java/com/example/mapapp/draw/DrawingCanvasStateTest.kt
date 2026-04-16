package com.example.mapapp.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingCanvasStateTest {
    private fun linePoint(index: Int): GeoPoint = GeoPoint(
        latitude = -36.0 + (index * 0.001),
        longitude = 148.0 + (index * 0.001),
    )

    @Test
    fun defaultMode_isPencil() {
        val canvas = DrawingCanvasState()

        assertEquals(DrawMode.PENCIL, canvas.selectedMode)
    }

    @Test
    fun appendPoint_ignoresNearbyPoints() {
        val canvas = DrawingCanvasState()

        canvas.startStroke(GeoPoint(-36.0, 148.0))
        canvas.appendPoint(GeoPoint(-36.0, 148.0))
        canvas.appendPoint(GeoPoint(-36.0, 148.000001))

        assertEquals(1, canvas.activeStroke.size)
    }

    @Test
    fun finishStroke_addsLineWhenStrokeHasTwoPoints() {
        val canvas = DrawingCanvasState()

        canvas.setMode(DrawMode.LINE)
        canvas.startStroke(GeoPoint(-36.0, 148.0))
        canvas.appendPoint(GeoPoint(-36.0, 148.001))
        canvas.finishStroke()

        assertEquals(1, canvas.drawings.size)
        assertEquals(DrawMode.LINE, canvas.drawings.single().mode)
        assertTrue(canvas.activeStroke.isEmpty())
        assertTrue(canvas.canUndo)
        assertFalse(canvas.canRedo)
    }

    @Test
    fun finishStroke_addsPencilStrokeWhenStrokeHasTwoPoints() {
        val canvas = DrawingCanvasState()

        canvas.setMode(DrawMode.PENCIL)
        canvas.startStroke(GeoPoint(-36.0, 148.0))
        canvas.appendPoint(GeoPoint(-36.0, 148.001))
        canvas.finishStroke()

        assertEquals(1, canvas.drawings.size)
        assertEquals(DrawMode.PENCIL, canvas.drawings.single().mode)
    }

    @Test
    fun finishStroke_discardsSinglePointStroke() {
        val canvas = DrawingCanvasState()

        canvas.startStroke(GeoPoint(-36.0, 148.0))
        canvas.finishStroke()

        assertTrue(canvas.drawings.isEmpty())
        assertFalse(canvas.hasActiveStroke)
        assertFalse(canvas.canUndo)
    }

    @Test
    fun rectangleMode_commitsClosedFourCornerShape() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.RECTANGLE)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.updateDragPoint(GeoPoint(latitude = -35.5, longitude = 148.5))
        state.finishStroke()

        val shape = state.drawings.single()
        assertEquals(DrawMode.RECTANGLE, shape.mode)
        assertEquals(4, shape.points.size)
    }

    @Test
    fun ellipseMode_commitsPolygonApproximation() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.ELLIPSE)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.updateDragPoint(GeoPoint(latitude = -35.5, longitude = 148.5))
        state.finishStroke()

        val shape = state.drawings.single()
        assertEquals(DrawMode.ELLIPSE, shape.mode)
        assertTrue(shape.points.size >= 24)
    }

    @Test
    fun polygonMode_requiresAtLeastThreePointsToCommit() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.POLYGON)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.finishStroke()

        assertTrue(state.drawings.isEmpty())

        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))
        state.finishStroke()

        assertEquals(1, state.drawings.size)
        assertEquals(DrawMode.POLYGON, state.drawings.single().mode)
    }

    @Test
    fun clear_removesDrawingsAndActiveStroke() {
        val canvas = DrawingCanvasState()

        canvas.startStroke(GeoPoint(-36.0, 148.0))
        canvas.appendPoint(GeoPoint(-36.0, 148.001))
        canvas.finishStroke()
        canvas.startStroke(GeoPoint(-36.1, 148.1))
        canvas.clear()

        assertTrue(canvas.drawings.isEmpty())
        assertTrue(canvas.activeStroke.isEmpty())
        assertTrue(canvas.canUndo)
    }

    @Test
    fun setMode_clearsActiveStrokeWhenSwitchingTools() {
        val state = DrawingCanvasState()

        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))

        state.setMode(DrawMode.HAND)

        assertEquals(DrawMode.HAND, state.selectedMode)
        assertFalse(state.hasActiveStroke)
        assertFalse(state.hasDrawings)
    }

    @Test
    fun undo_restoresPreviousDrawingState() {
        val state = DrawingCanvasState()

        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))
        state.finishStroke()

        state.startStroke(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.1001, longitude = 148.1001))
        state.finishStroke()

        state.undo()

        assertEquals(1, state.drawings.size)
        assertTrue(state.canUndo)
        assertTrue(state.canRedo)
    }

    @Test
    fun undo_redo_workWithinLineInProgress() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))

        state.undo()
        assertEquals(2, state.activeStroke.size)
        assertTrue(state.canRedo)

        state.redo()
        assertEquals(3, state.activeStroke.size)
    }

    @Test
    fun appendPoint_afterUndo_clearsInProgressRedoHistory() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.POLYGON)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))

        state.undo()
        assertTrue(state.canRedo)

        state.appendPoint(GeoPoint(latitude = -36.3, longitude = 148.3))

        assertFalse(state.canRedo)
        assertEquals(3, state.activeStroke.size)
    }

    @Test
    fun undo_pastStartOfInProgressLineFallsBackToNormalHistory() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.finishStroke()

        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))
        state.appendPoint(GeoPoint(latitude = -36.3, longitude = 148.3))

        state.undo()
        assertEquals(1, state.activeStroke.size)
        assertEquals(1, state.drawings.size)

        state.undo()
        assertTrue(state.activeStroke.isEmpty())
        assertEquals(1, state.drawings.size)

        state.undo()
        assertTrue(state.drawings.isEmpty())
    }

    @Test
    fun redo_reappliesUndoneDrawingState() {
        val state = DrawingCanvasState()

        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))
        state.finishStroke()
        state.clear()
        state.undo()

        state.redo()

        assertTrue(state.drawings.isEmpty())
        assertTrue(state.canUndo)
        assertFalse(state.canRedo)
    }

    @Test
    fun loadCanvas_resetsUndoRedoHistory() {
        val state = DrawingCanvasState()

        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))
        state.finishStroke()

        state.loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = 8L,
                    mode = DrawMode.LINE,
                    points = listOf(
                        GeoPoint(latitude = -35.0, longitude = 149.0),
                        GeoPoint(latitude = -35.0001, longitude = 149.0001),
                    ),
                )
            )
        )

        assertEquals(1, state.drawings.size)
        assertEquals(8L, state.drawings.single().id)
        assertFalse(state.canUndo)
        assertFalse(state.canRedo)
    }

    @Test
    fun clear_withResetHistoryClearsUndoRedoStacks() {
        val state = DrawingCanvasState()

        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))
        state.finishStroke()

        state.clear(resetHistory = true)

        assertTrue(state.drawings.isEmpty())
        assertFalse(state.canUndo)
        assertFalse(state.canRedo)
    }

    @Test
    fun shapeActionCapabilities_areEnabledOnlyForLineAndPolygon() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        assertTrue(state.canCancelActiveShape)
        assertFalse(state.canCompleteActiveShape)
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        assertTrue(state.canCompleteActiveShape)

        state.setMode(DrawMode.POLYGON)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        assertFalse(state.canCompleteActiveShape)
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))
        assertTrue(state.canCompleteActiveShape)

        state.setMode(DrawMode.RECTANGLE)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.updateDragPoint(GeoPoint(latitude = -35.9, longitude = 148.1))
        assertFalse(state.canCancelActiveShape)
        assertFalse(state.canCompleteActiveShape)
    }

    @Test
    fun undoHistory_isBoundedToMostRecentEntries() {
        val state = DrawingCanvasState()

        repeat(105) { index ->
            state.startStroke(linePoint(index))
            state.appendPoint(linePoint(index + 1))
            state.finishStroke()
        }

        repeat(100) {
            state.undo()
        }

        assertFalse(state.canUndo)
        assertEquals(5, state.drawings.size)
    }

    @Test
    fun activeStrokeHistory_isBoundedToMostRecentEntries() {
        val state = DrawingCanvasState()
        state.setMode(DrawMode.LINE)

        repeat(205) { index ->
            state.appendPoint(linePoint(index))
        }

        repeat(200) {
            state.undo()
        }

        assertEquals(5, state.activeStroke.size)
        assertTrue(state.canUndo)
        assertTrue(state.canRedo)
    }

    @Test
    fun setMode_clearsSelectionState() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.LINE)
        state.startStroke(GeoPoint(-36.0, 148.0))
        state.appendPoint(GeoPoint(-36.0, 148.01))
        state.finishStroke()
        val drawingId = state.drawings.single().id
        state.selectDrawing(drawingId)

        state.setMode(DrawMode.HAND)

        assertEquals(null, state.selectedDrawingId)
        assertEquals(null, state.selectedHitTarget)
    }

    @Test
    fun loadCanvas_clearsSelectionState() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.LINE)
        state.startStroke(GeoPoint(-36.0, 148.0))
        state.appendPoint(GeoPoint(-36.0, 148.01))
        state.finishStroke()
        state.selectDrawing(state.drawings.single().id)

        state.loadCanvas(savedDrawings = emptyList())

        assertEquals(null, state.selectedDrawingId)
    }

    @Test
    fun selectDrawing_switchesSelectedModeToDrawingMode() {
        val state = DrawingCanvasState()

        state.loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = 12L,
                    mode = DrawMode.POLYGON,
                    points = listOf(linePoint(0), linePoint(1), linePoint(2)),
                )
            ),
            mode = DrawMode.PENCIL,
        )

        state.selectDrawing(12L)

        assertEquals(DrawMode.POLYGON, state.selectedMode)
        assertEquals(12L, state.selectedDrawingId)
    }

    @Test
    fun updateDrawingVertex_mutatesVertexAndUndoRestoresPreviousPoint() {
        val state = DrawingCanvasState()
        state.setMode(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.finishStroke()
        val drawingId = state.drawings.single().id

        state.updateDrawingVertex(
            drawingId = drawingId,
            vertexIndex = 1,
            newPoint = GeoPoint(latitude = -36.2, longitude = 148.2),
        )

        assertEquals(GeoPoint(latitude = -36.2, longitude = 148.2), state.drawings.single().points[1])
        state.undo()
        assertEquals(GeoPoint(latitude = -36.1, longitude = 148.1), state.drawings.single().points[1])
    }

    @Test
    fun replaceDrawingPoints_updatesGeometryAndSupportsUndo() {
        val state = DrawingCanvasState()
        state.setMode(DrawMode.POLYGON)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.2))
        state.finishStroke()
        val drawingId = state.drawings.single().id

        val newPoints = listOf(
            GeoPoint(latitude = -35.9, longitude = 148.0),
            GeoPoint(latitude = -36.0, longitude = 148.1),
            GeoPoint(latitude = -35.9, longitude = 148.2),
        )
        state.replaceDrawingPoints(
            drawingId = drawingId,
            target = DrawingHitTarget.DrawingBody(drawingId),
            newPoints = newPoints,
        )

        assertEquals(newPoints, state.drawings.single().points)
        state.undo()
        assertFalse(state.drawings.single().points == newPoints)
    }

    @Test
    fun beginContinuation_fromLineEndExtendsExistingLine() {
        val state = DrawingCanvasState()
        val points = listOf(linePoint(0), linePoint(1), linePoint(2))

        state.loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = 3L,
                    mode = DrawMode.LINE,
                    points = points,
                )
            ),
            mode = DrawMode.LINE,
        )

        val continuationTarget = DrawingHitTarget.Endpoint(drawingId = 3L, endpointIndex = 2)
        assertFalse(state.beginContinuation(continuationTarget))

        state.selectDrawing(drawingId = 3L)
        val started = state.beginContinuation(
            continuationTarget
        )

        assertTrue(started)
        assertEquals(points, state.activeStroke)
        assertEquals(3L, state.continuedDrawingSession?.sourceDrawingId)
        assertEquals(null, state.selectedDrawingId)
        assertEquals(null, state.selectedHitTarget)

        val extension = linePoint(3)
        state.appendPoint(extension)
        state.finishStroke()

        assertEquals(1, state.drawings.size)
        assertEquals(points + extension, state.drawings.single().points)
        assertFalse(state.hasActiveStroke)
    }

    @Test
    fun beginContinuation_fromLineStartReversesStrokeBeforeExtending() {
        val state = DrawingCanvasState()
        val points = listOf(linePoint(0), linePoint(1), linePoint(2))

        state.loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = 4L,
                    mode = DrawMode.LINE,
                    points = points,
                )
            ),
            mode = DrawMode.LINE,
        )

        val continuationTarget = DrawingHitTarget.Endpoint(drawingId = 4L, endpointIndex = 0)
        state.selectDrawing(drawingId = 4L)
        val started = state.beginContinuation(
            continuationTarget
        )

        assertTrue(started)
        assertEquals(points.reversed(), state.activeStroke)
    }

    @Test
    fun beginContinuation_fromPolygonVertexRotatesPolygonBeforeExtending() {
        val state = DrawingCanvasState()
        val points = listOf(linePoint(0), linePoint(1), linePoint(2), linePoint(3))

        state.loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = 7L,
                    mode = DrawMode.POLYGON,
                    points = points,
                )
            ),
            mode = DrawMode.POLYGON,
        )

        val continuationTarget = DrawingHitTarget.Vertex(drawingId = 7L, vertexIndex = 1)
        state.selectDrawing(drawingId = 7L)
        val started = state.beginContinuation(
            continuationTarget
        )

        assertTrue(started)
        assertEquals(
            listOf(points[2], points[3], points[0], points[1]),
            state.activeStroke,
        )

        val extension = linePoint(4)
        state.appendPoint(extension)
        state.finishStroke()

        assertEquals(1, state.drawings.size)
        assertEquals(
            listOf(points[2], points[3], points[0], points[1], extension),
            state.drawings.single().points,
        )
    }

}
