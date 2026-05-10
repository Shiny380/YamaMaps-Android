package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.DrawingCanvasState
import org.junit.Assert.assertEquals
import org.junit.Test

class MapScreenDrawingActionsTest {
    @Test
    fun resetDrawingSessionForRegionOpen_clearsTrackedLine() {
        val drawingCanvasSession = DrawingCanvasSessionState().apply {
            loadedCanvasRegionId = "region-1"
        }
        val drawingCanvasState = DrawingCanvasState()
        var clearTrackedLineCalls = 0

        resetDrawingSessionForRegionOpen(
            drawingCanvasSession = drawingCanvasSession,
            drawingCanvasState = drawingCanvasState,
            clearTrackedLine = { clearTrackedLineCalls += 1 },
            discardCurrentDraft = true,
            uiDrawingCanvasVisible = false,
            setActivityState = {},
            setDrawingCanvasVisible = {},
            setPendingDiscardedCanvasRegionId = {},
            setShowCanvasPicker = {},
            dismissRecordingPicker = {},
            setShowSaveCanvasDialog = {},
            setExportDialogContext = {},
            clearPendingExportRequest = {},
            clearPendingRecordingExportRequest = {},
            setSkipDraftRestoreForNextRegionLoad = {},
        )

        assertEquals(1, clearTrackedLineCalls)
    }
}
