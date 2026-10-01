package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.CanvasDraft
import com.dmcdev.yama.draw.CanvasDraftBaseline
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.SavedCanvas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapScreenCanvasCloseSupportTest {

    @Test
    fun hasUnsavedCanvasChanges_falseForBlankDraft() {
        val session = DrawingCanvasSessionState()

        assertFalse(hasUnsavedCanvasChanges(session))
    }

    @Test
    fun hasUnsavedCanvasChanges_falseWhenDraftMatchesSavedCanvas() {
        val savedCanvas = savedCanvas(
            id = "canvas-1",
            info = CanvasInfo(title = "Ridge", notes = "notes"),
            drawings = listOf(sampleDrawing(id = "7")),
        )
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = savedCanvas.id
            currentCanvasInfo = savedCanvas.info
            currentCanvasBaseline = com.dmcdev.yama.draw.baselineFromSavedCanvas(savedCanvas)
            canvasState.loadCanvas(savedCanvas.drawings)
        }

        assertFalse(hasUnsavedCanvasChanges(session))
    }

    @Test
    fun hasUnsavedCanvasChanges_trueWhenDraftInfoChanges() {
        val savedCanvas = savedCanvas(
            id = "canvas-1",
            info = CanvasInfo(title = "Ridge", notes = "notes"),
        )
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = savedCanvas.id
            currentCanvasInfo = CanvasInfo(title = "Ridge 2", notes = "notes")
            currentCanvasBaseline = com.dmcdev.yama.draw.baselineFromSavedCanvas(savedCanvas)
        }

        assertTrue(hasUnsavedCanvasChanges(session))
    }

    @Test
    fun hasUnsavedCanvasChanges_trueWhenDraftDrawingsChange() {
        val savedCanvas = savedCanvas(
            id = "canvas-1",
            drawings = listOf(sampleDrawing(id = "7")),
        )
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = savedCanvas.id
            currentCanvasInfo = savedCanvas.info
            currentCanvasBaseline = com.dmcdev.yama.draw.baselineFromSavedCanvas(savedCanvas)
            canvasState.loadCanvas(listOf(sampleDrawing(id = "8")))
        }

        assertTrue(hasUnsavedCanvasChanges(session))
    }

    @Test
    fun hasUnsavedCanvasChanges_trueWhenAppliedDrawingMetadataChanges() {
        val savedCanvas = savedCanvas(
            id = "canvas-1",
            drawings = listOf(sampleDrawing(id = "7")),
        )
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = savedCanvas.id
            currentCanvasInfo = savedCanvas.info
            currentCanvasBaseline = com.dmcdev.yama.draw.baselineFromSavedCanvas(savedCanvas)
            canvasState.loadCanvas(savedCanvas.drawings)
        }

        session.canvasState.updateDrawingInfo(
            drawingId = "7",
            title = "Lookout",
            notes = "Great view",
        )

        assertTrue(hasUnsavedCanvasChanges(session))
    }

    @Test
    fun hasUnsavedCanvasChanges_falseWhenPublishedDraftMatchesBaseline() {
        val info = CanvasInfo(title = "Published", notes = "notes")
        val baselineDrawings = listOf(sampleDrawing(id = "11"))
        val session = DrawingCanvasSessionState().apply {
            currentCanvasInfo = info
            currentCanvasBaseline = CanvasDraftBaseline.Published(
                info = info,
                drawings = baselineDrawings,
            )
            canvasState.loadCanvas(baselineDrawings)
        }

        assertFalse(hasUnsavedCanvasChanges(session))
    }

    @Test
    fun hasUnsavedCanvasChanges_trueWhenPublishedDraftChanges() {
        val info = CanvasInfo(title = "Published", notes = "notes")
        val baselineDrawings = listOf(sampleDrawing(id = "11"))
        val session = DrawingCanvasSessionState().apply {
            currentCanvasInfo = info
            currentCanvasBaseline = CanvasDraftBaseline.Published(
                info = info,
                drawings = baselineDrawings,
            )
            canvasState.loadCanvas(listOf(sampleDrawing(id = "12")))
        }

        assertTrue(hasUnsavedCanvasChanges(session))
    }

    @Test
    fun requestCanvasCloseIfDirty_defersWhenDraftDirty() {
        val session = DrawingCanvasSessionState().apply {
            currentCanvasName = "Draft"
        }
        var pendingAction: PendingCanvasCloseAction? = null
        var showDialog = false
        var continued = false

        requestCanvasCloseIfDirty(
            drawingCanvasSession = session,
            savedCanvases = emptyList(),
            setPendingCanvasCloseAction = { pendingAction = it },
            setShowUnsavedCanvasChangesDialog = { showDialog = it },
            continueClose = { continued = true },
        )

        assertFalse(continued)
        assertTrue(showDialog)
        assertNotNull(pendingAction)
    }

    @Test
    fun requestCanvasCloseIfDirty_continuesImmediatelyWhenClean() {
        val session = DrawingCanvasSessionState()
        var pendingAction: PendingCanvasCloseAction? = null
        var showDialog = false
        var continued = false

        requestCanvasCloseIfDirty(
            drawingCanvasSession = session,
            savedCanvases = emptyList(),
            setPendingCanvasCloseAction = { pendingAction = it },
            setShowUnsavedCanvasChangesDialog = { showDialog = it },
            continueClose = { continued = true },
        )

        assertTrue(continued)
        assertFalse(showDialog)
        assertNull(pendingAction)
    }

    @Test
    fun continuePendingCanvasClose_runsActionAndClearsState() {
        var continued = false
        var pendingAction: PendingCanvasCloseAction? =
            PendingCanvasCloseAction { continued = true }
        var showDialog = true

        continuePendingCanvasClose(
            pendingCanvasCloseAction = pendingAction,
            setPendingCanvasCloseAction = { pendingAction = it },
            setShowUnsavedCanvasChangesDialog = { showDialog = it },
        )

        assertTrue(continued)
        assertFalse(showDialog)
        assertNull(pendingAction)
    }

    @Test
    fun cancelPendingCanvasClose_clearsStateWithoutRunningAction() {
        var ran = false
        var pendingAction: PendingCanvasCloseAction? = PendingCanvasCloseAction { ran = true }
        var showDialog = true

        cancelPendingCanvasClose(
            setPendingCanvasCloseAction = { pendingAction = it },
            setShowUnsavedCanvasChangesDialog = { showDialog = it },
        )

        assertFalse(ran)
        assertFalse(showDialog)
        assertNull(pendingAction)
    }

    @Test
    fun resolveCanvasCloseSaveDecision_overwritesWhenNameUnchanged() {
        val decision = resolveCanvasCloseSaveDecision(
            currentCanvasId = "canvas-1",
            currentCanvasName = "Ridge",
            savedCanvases = listOf(
                savedCanvas(id = "canvas-1", info = CanvasInfo(title = "Ridge", notes = ""))
            ),
        )

        assertTrue(decision.shouldOverwriteCurrent)
        assertEquals("Ridge", decision.requestedName)
    }

    @Test
    fun resolveCanvasCloseSaveDecision_usesSavedNameWhenDraftNameBlank() {
        val decision = resolveCanvasCloseSaveDecision(
            currentCanvasId = "canvas-1",
            currentCanvasName = "   ",
            savedCanvases = listOf(
                savedCanvas(id = "canvas-1", info = CanvasInfo(title = "Ridge", notes = ""))
            ),
        )

        assertTrue(decision.shouldOverwriteCurrent)
        assertEquals("Ridge", decision.requestedName)
    }

    @Test
    fun resolveCanvasCloseSaveDecision_blocksOverwriteWhenDraftRenamed() {
        val decision = resolveCanvasCloseSaveDecision(
            currentCanvasId = "canvas-1",
            currentCanvasName = "New name",
            savedCanvases = listOf(
                savedCanvas(id = "canvas-1", info = CanvasInfo(title = "Ridge", notes = ""))
            ),
        )

        assertFalse(decision.shouldOverwriteCurrent)
        assertEquals("New name", decision.requestedName)
    }

    @Test
    fun resolveCanvasCloseDialogPrefillName_fallsBackToSavedName() {
        val prefill = resolveCanvasCloseDialogPrefillName(
            currentCanvasId = "canvas-1",
            currentCanvasName = null,
            savedCanvases = listOf(
                savedCanvas(id = "canvas-1", info = CanvasInfo(title = "Ridge", notes = ""))
            ),
        )

        assertEquals("Ridge", prefill)
    }

    @Test
    fun copyRestrictedEditor_opensReadOnlyButCanResumeEditingCurrentPlan() {
        assertTrue(shouldOpenPlanReadOnly(canEdit = true, canCopyOrExport = false))
        assertFalse(shouldStartBlankPlanForPlanning(canEdit = true, canCopyOrExport = false))
    }

    @Test
    fun copyRestrictedViewer_opensReadOnlyAndStartsBlankPlan() {
        assertTrue(shouldOpenPlanReadOnly(canEdit = false, canCopyOrExport = false))
        assertTrue(shouldStartBlankPlanForPlanning(canEdit = false, canCopyOrExport = false))
    }

    @Test
    fun editableUnrestrictedPlan_opensEditableAndKeepsCurrentPlan() {
        assertFalse(shouldOpenPlanReadOnly(canEdit = true, canCopyOrExport = true))
        assertFalse(shouldStartBlankPlanForPlanning(canEdit = true, canCopyOrExport = true))
    }

    @Test
    fun requestNewCanvasWithCloseCheck_runsNewCanvasFlowAfterConfirmation() {
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "shared-1"
            currentCanvasInfo = CanvasInfo(title = "Restricted", notes = "")
            canvasState.loadCanvas(listOf(sampleDrawing(id = "restricted")))
        }
        var pendingAction: (() -> Unit)? = null
        var trackedLineCleared = false
        var dismissed = false
        var entered = false

        requestNewCanvasWithCloseCheck(
            regionId = "region-1",
            drawingCanvasSession = session,
            requestCanvasCloseIfDirty = { pendingAction = it },
            clearTrackedLine = { trackedLineCleared = true },
            dismissPicker = { dismissed = true },
            enterDrawSession = { entered = true },
        )
        pendingAction?.invoke()

        assertTrue(trackedLineCleared)
        assertNull(session.currentCanvasSourceId)
        assertTrue(session.canvasState.drawings.isEmpty())
        assertEquals(CanvasDraft(), session.wipCanvasesByRegion["region-1"])
        assertTrue(dismissed)
        assertTrue(entered)
    }

    @Test
    fun requestSavedCanvasOpenWithCloseCheck_sameCanvasSkipsPrompt() {
        var requestedPrompt = false
        var dismissed = false
        var entered = false
        var loadedCanvas: SavedCanvas? = null
        var reopenedCurrent = false
        val savedCanvas = savedCanvas(id = "canvas-1")

        requestSavedCanvasOpenWithCloseCheck(
            regionId = "region-1",
            currentCanvasSourceId = "canvas-1",
            savedCanvas = savedCanvas,
            requestCanvasCloseIfDirty = { requestedPrompt = true },
            clearTrackedLine = {},
            loadCanvas = { loadedCanvas = it },
            onCurrentCanvasOpened = { reopenedCurrent = true },
            dismissPicker = { dismissed = true },
            enterDrawSession = { entered = true },
        )

        assertFalse(requestedPrompt)
        assertNull(loadedCanvas)
        assertTrue(reopenedCurrent)
        assertTrue(dismissed)
        assertTrue(entered)
    }

    @Test
    fun requestSavedCanvasOpenWithCloseCheck_loadsDifferentCanvasAfterConfirmation() {
        var pendingAction: (() -> Unit)? = null
        var loadedCanvas: SavedCanvas? = null
        var reopenedCurrent = false
        var dismissed = false
        var entered = false
        val savedCanvas = savedCanvas(id = "canvas-2")

        requestSavedCanvasOpenWithCloseCheck(
            regionId = "region-1",
            currentCanvasSourceId = "canvas-1",
            savedCanvas = savedCanvas,
            requestCanvasCloseIfDirty = { pendingAction = it },
            clearTrackedLine = {},
            loadCanvas = { loadedCanvas = it },
            onCurrentCanvasOpened = { reopenedCurrent = true },
            dismissPicker = { dismissed = true },
            enterDrawSession = { entered = true },
        )
        pendingAction?.invoke()

        assertEquals(savedCanvas, loadedCanvas)
        assertFalse(reopenedCurrent)
        assertTrue(dismissed)
        assertTrue(entered)
    }

    @Test
    fun loadSavedCanvasIntoSession_syncsCurrentCanvasAndDraft() {
        val session = DrawingCanvasSessionState()
        val savedCanvas = savedCanvas(
            id = "canvas-2",
            info = CanvasInfo(title = "Ridge", notes = "notes"),
            drawings = listOf(sampleDrawing(id = "9")),
        )

        loadSavedCanvasIntoSession(
            regionId = "region-1",
            savedCanvas = savedCanvas,
            drawingCanvasSession = session,
        )

        assertEquals(savedCanvas.id, session.currentCanvasSourceId)
        assertEquals(savedCanvas.info, session.currentCanvasInfo)
        assertEquals(
            com.dmcdev.yama.draw.baselineFromSavedCanvas(savedCanvas),
            session.currentCanvasBaseline
        )
        assertEquals(savedCanvas.drawings, session.canvasState.drawings)
        assertEquals(savedCanvas.id, session.wipCanvasesByRegion["region-1"]?.sourceCanvasId)
        assertEquals(savedCanvas.info, session.wipCanvasesByRegion["region-1"]?.info)
        assertEquals(savedCanvas.drawings, session.wipCanvasesByRegion["region-1"]?.drawings)
        assertEquals(
            com.dmcdev.yama.draw.baselineFromSavedCanvas(savedCanvas),
            session.wipCanvasesByRegion["region-1"]?.baseline,
        )
    }

    private fun savedCanvas(
        id: String = "canvas-1",
        info: CanvasInfo = CanvasInfo(title = "Canvas", notes = ""),
        drawings: List<MapDrawing> = emptyList(),
    ) = SavedCanvas(
        id = id,
        userId = "user-1",
        regionId = "region-1",
        info = info,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        drawings = drawings,
    )

    private fun sampleDrawing(id: String) = MapDrawing(
        id = id,
        featureType = DrawingFeatureType.LINE,
        points = listOf(
            GeoPoint(latitude = -33.86, longitude = 151.20),
            GeoPoint(latitude = -33.87, longitude = 151.21),
        ),
    )
}
