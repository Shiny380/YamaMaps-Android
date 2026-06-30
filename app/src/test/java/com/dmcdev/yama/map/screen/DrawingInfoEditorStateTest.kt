package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingInfoEditorStateTest {
    @Test
    fun canConfirmDrawingInfo_allowsBlankName() {
        assertTrue(
            canConfirmDrawingInfo(
                editor = DrawingInfoEditorSession(sampleDrawing()),
                title = "   ",
            ),
        )
    }

    @Test
    fun hasDrawingInfoChanges_detectsNotesChange() {
        assertTrue(
            hasDrawingInfoChanges(
                editor = DrawingInfoEditorSession(
                    sampleDrawing().copy(info = CanvasInfo(title = "Lookout", notes = "")),
                ),
                title = "Lookout",
                notes = "windy spot",
            ),
        )
    }

    @Test
    fun hasDrawingInfoChanges_detectsNameChange() {
        assertTrue(
            hasDrawingInfoChanges(
                editor = DrawingInfoEditorSession(
                    sampleDrawing().copy(info = CanvasInfo(title = "Lookout", notes = "windy")),
                ),
                title = "Summit",
                notes = "windy",
            ),
        )
    }

    @Test
    fun hasDrawingInfoChanges_ignoresWhitespaceOnlyNameDifferences() {
        assertFalse(
            hasDrawingInfoChanges(
                editor = DrawingInfoEditorSession(
                    sampleDrawing().copy(info = CanvasInfo(title = "Lookout", notes = "")),
                ),
                title = "  Lookout  ",
                notes = "",
            ),
        )
    }

    @Test
    fun drawingNameDisplayValue_returnsFallbackForBlankName() {
        assertEquals("No name", drawingNameDisplayValue("   "))
    }

    @Test
    fun drawingNameDisplayValue_returnsTrimmedName() {
        assertEquals("Lookout", drawingNameDisplayValue(" Lookout "))
    }

    private fun sampleDrawing(): MapDrawing = MapDrawing(
        id = "1",
        featureType = DrawingFeatureType.LINE,
        points = listOf(
            GeoPoint(latitude = -35.0, longitude = 149.0),
            GeoPoint(latitude = -35.001, longitude = 149.001),
        ),
    )
}
