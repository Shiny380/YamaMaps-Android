package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
import org.junit.Test

class CanvasDialogsTest {
    @Test
    fun canvasInfoDisplayValue_returnsValueWhenNotBlank() {
        assertEquals(
            "Ridgeline survey",
            canvasInfoDisplayValue(
                value = "Ridgeline survey",
                emptyLabel = "No title",
            ),
        )
    }

    @Test
    fun canvasInfoDisplayValue_returnsFallbackWhenBlank() {
        assertEquals(
            "No notes",
            canvasInfoDisplayValue(
                value = "   ",
                emptyLabel = "No notes",
            ),
        )
    }
}
