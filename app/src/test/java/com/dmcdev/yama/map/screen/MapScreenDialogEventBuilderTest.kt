package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapScreenDialogEventBuilderTest {
    @Test
    fun canConfirmCanvasInfo_allowsBlankDraftTitle() {
        assertTrue(
            canConfirmCanvasInfo(
                editor = CanvasInfoEditorSession(CanvasInfoEditorTarget.Draft),
                title = "   ",
            ),
        )
    }

    @Test
    fun canConfirmCanvasInfo_blocksBlankSavedCanvasTitle() {
        assertFalse(
            canConfirmCanvasInfo(
                editor = CanvasInfoEditorSession(
                    target = CanvasInfoEditorTarget.SavedCanvas,
                    savedCanvas = savedCanvas(),
                ),
                title = "   ",
            ),
        )
    }

    @Test
    fun canConfirmCanvasInfo_allowsNonBlankSavedCanvasTitle() {
        assertTrue(
            canConfirmCanvasInfo(
                editor = CanvasInfoEditorSession(
                    target = CanvasInfoEditorTarget.SavedCanvas,
                    savedCanvas = savedCanvas(),
                ),
                title = " Ridge line ",
            ),
        )
    }

    private fun savedCanvas() = SavedCanvas(
        id = "canvas-1",
        userId = "user-1",
        regionId = "region-1",
        info = CanvasInfo(title = "Original", notes = "Original notes"),
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        drawings = emptyList(),
    )
}
