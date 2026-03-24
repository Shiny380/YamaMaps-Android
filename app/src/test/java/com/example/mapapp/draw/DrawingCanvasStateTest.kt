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
    fun finishStroke_addsDrawingWhenStrokeHasTwoPoints() {
        val canvas = DrawingCanvasState()

        canvas.startStroke(GeoPoint(-36.0, 148.0))
        canvas.appendPoint(GeoPoint(-36.0, 148.001))
        canvas.finishStroke()

        assertEquals(1, canvas.drawings.size)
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
    fun finishStroke_persistsPolylineDrawing() {
        val state = DrawingCanvasState()

        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))

        state.finishStroke()

        assertEquals(1, state.drawings.size)
        assertEquals(DrawingColor.Red, state.drawings.single().color)
        assertTrue(state.hasDrawings)
        assertFalse(state.hasActiveStroke)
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
    fun newChange_clearsRedoHistory() {
        val state = DrawingCanvasState()

        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))
        state.finishStroke()
        state.clear()
        state.undo()

        state.startStroke(GeoPoint(latitude = -36.2, longitude = 148.2))
        state.appendPoint(GeoPoint(latitude = -36.2001, longitude = 148.2001))
        state.finishStroke()

        assertFalse(state.canRedo)
        assertEquals(2, state.drawings.size)
    }

    @Test
    fun loadCanvas_resetsUndoRedoHistory() {
        val state = DrawingCanvasState()

        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))
        state.finishStroke()

        state.loadCanvas(
            savedDrawings = listOf(
                PolylineDrawing(
                    id = 8L,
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
    fun loadCanvas_restoresUndoRedoHistoryFromSnapshot() {
        val state = DrawingCanvasState()

        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))
        state.finishStroke()
        state.startStroke(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.1001, longitude = 148.1001))
        state.finishStroke()
        state.undo()

        val historySnapshot = state.snapshotHistory()
        val drawingsSnapshot = state.snapshotDrawings()

        val restoredState = DrawingCanvasState()
        restoredState.loadCanvas(
            savedDrawings = drawingsSnapshot,
            historySnapshot = historySnapshot,
        )

        assertTrue(restoredState.canUndo)
        assertTrue(restoredState.canRedo)
        restoredState.undo()
        assertEquals(0, restoredState.drawings.size)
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
}
