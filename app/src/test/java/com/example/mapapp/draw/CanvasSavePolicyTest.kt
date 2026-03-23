package com.example.mapapp.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CanvasSavePolicyTest {
    @Test
    fun resolveCanvasIdForSave_returnsExistingId_whenNameIsUnchanged() {
        assertEquals(
            "canvas-1",
            resolveCanvasIdForSave(
                currentCanvasId = "canvas-1",
                currentCanvasName = "Field notes",
                requestedName = "Field notes",
            ),
        )
    }

    @Test
    fun resolveCanvasIdForSave_ignoresWhitespaceChanges_whenMatchingName() {
        assertEquals(
            "canvas-1",
            resolveCanvasIdForSave(
                currentCanvasId = "canvas-1",
                currentCanvasName = "Field notes",
                requestedName = "  Field notes  ",
            ),
        )
    }

    @Test
    fun resolveCanvasIdForSave_returnsNull_whenNameChanges() {
        assertNull(
            resolveCanvasIdForSave(
                currentCanvasId = "canvas-1",
                currentCanvasName = "Field notes",
                requestedName = "Field notes copy",
            ),
        )
    }

    @Test
    fun resolveCanvasIdForSave_returnsNull_whenThereIsNoExistingCanvas() {
        assertNull(
            resolveCanvasIdForSave(
                currentCanvasId = null,
                currentCanvasName = null,
                requestedName = "New canvas",
            ),
        )
    }
}
