package com.example.mapapp.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingCanvasStateTest {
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
    fun undo_inLineModeRemovesOnlyLastActivePoint() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))

        state.undo()

        assertEquals(
            listOf(
                GeoPoint(latitude = -36.0, longitude = 148.0),
                GeoPoint(latitude = -36.1, longitude = 148.1),
            ),
            state.activeStroke,
        )
        assertTrue(state.canUndo)
        assertTrue(state.canRedo)
        assertTrue(state.drawings.isEmpty())
    }

    @Test
    fun redo_inPolygonModeRestoresLastUndoneActivePoint() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.POLYGON)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))
        state.undo()

        state.redo()

        assertEquals(3, state.activeStroke.size)
        assertEquals(GeoPoint(latitude = -36.2, longitude = 148.2), state.activeStroke.last())
        assertTrue(state.canUndo)
        assertFalse(state.canRedo)
    }

    @Test
    fun clear_withoutResetHistoryClearsActivePointUndoRedoStacks() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.clear(resetHistory = false)

        assertTrue(state.activeStroke.isEmpty())
        assertFalse(state.canUndo)
        assertFalse(state.canRedo)
    }

    @Test
    fun undo_afterCompletingLineRestoresItAsActiveStrokeForPointEditing() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))
        state.finishStroke()

        state.undo()

        assertTrue(state.drawings.isEmpty())
        assertEquals(
            listOf(
                GeoPoint(latitude = -36.0, longitude = 148.0),
                GeoPoint(latitude = -36.1, longitude = 148.1),
                GeoPoint(latitude = -36.2, longitude = 148.2),
            ),
            state.activeStroke,
        )
        assertTrue(state.canUndo)
    }

    @Test
    fun undo_afterRestoringCompletedLineRemovesOnlyLastPoint() {
        val state = DrawingCanvasState()

        state.setMode(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))
        state.finishStroke()
        state.undo()

        state.undo()

        assertEquals(
            listOf(
                GeoPoint(latitude = -36.0, longitude = 148.0),
                GeoPoint(latitude = -36.1, longitude = 148.1),
            ),
            state.activeStroke,
        )
        assertTrue(state.canRedo)
    }
}
