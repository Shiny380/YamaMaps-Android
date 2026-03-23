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
    }

    @Test
    fun finishStroke_discardsSinglePointStroke() {
        val canvas = DrawingCanvasState()

        canvas.startStroke(GeoPoint(-36.0, 148.0))
        canvas.finishStroke()

        assertTrue(canvas.drawings.isEmpty())
        assertFalse(canvas.hasActiveStroke)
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
}
