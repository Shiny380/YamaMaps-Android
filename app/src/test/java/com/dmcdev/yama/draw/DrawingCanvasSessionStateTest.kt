package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class DrawingCanvasSessionStateTest {

    @Test
    fun snapshotCurrentDraft_doesNotPersistSelectionState() {
        val session = DrawingCanvasSessionState()
        session.loadedCanvasRegionId = "region-3"
        session.canvasState.setTool(DrawMode.LINE)
        session.canvasState.updatePathSnapEnabled(false)
        session.canvasState.startStroke(GeoPoint(latitude = -35.0, longitude = 149.0))
        session.canvasState.appendPoint(GeoPoint(latitude = -35.001, longitude = 149.001))
        session.canvasState.finishStroke()
        session.canvasState.selectDrawing(session.canvasState.drawings.single().id)

        session.cacheCurrentDraft("region-3")
        session.canvasState.clearSelectionState()
        session.loadDraftForRegion("region-3")
        val restoredSession = DrawingCanvasSessionState().apply {
            wipCanvasesByRegion["region-3"] = session.wipCanvasesByRegion.getValue("region-3")
            loadDraftForRegion("region-3")
        }

        assertNull(session.canvasState.selectedDrawingId)
        assertFalse(session.wipCanvasesByRegion.getValue("region-3").drawings.isEmpty())
        assertFalse(session.wipCanvasesByRegion.getValue("region-3").history.undoHistory.isEmpty())
        assertFalse(restoredSession.canvasState.isPathSnapEnabled)
    }

    @Test
    fun loadDraftForRegion_restoresSelectedCanvasAndDrawings() {
        val session = DrawingCanvasSessionState()
        val savedDrawing = MapDrawing(
            id = "7",
            featureType = DrawingFeatureType.LINE,
            points = listOf(
                GeoPoint(latitude = -33.86, longitude = 151.20),
                GeoPoint(latitude = -33.87, longitude = 151.21),
            ),
            info = CanvasInfo(
                title = "Fence line",
                notes = "east side",
            ),
        )
        val baseline = CanvasDraftBaseline.Saved(
            canvasId = "canvas-7",
            info = CanvasInfo(
                title = "Survey A",
                notes = "tree line",
            ),
            drawings = listOf(savedDrawing),
        )
        session.wipCanvasesByRegion["region-1"] = CanvasDraft(
            sourceCanvasId = "canvas-7",
            info = CanvasInfo(
                title = "Survey A",
                notes = "tree line",
            ),
            drawings = listOf(savedDrawing),
            baseline = baseline,
        )

        session.loadDraftForRegion("region-1")

        assertEquals(baseline, session.currentCanvasBaseline)
        assertEquals("canvas-7", session.currentCanvasSourceId)
        assertEquals("Survey A", session.currentCanvasName)
        assertEquals("tree line", session.currentCanvasNotes)
        assertEquals(listOf(savedDrawing), session.canvasState.drawings)
        assertEquals("Fence line", session.canvasState.drawings.single().name)
        assertEquals("east side", session.canvasState.drawings.single().notes)
    }

    @Test
    fun cacheCurrentDraft_persistsSessionStateForLoadedRegion() {
        val session = DrawingCanvasSessionState()
        session.loadedCanvasRegionId = "region-2"
        session.currentCanvasSourceId = "canvas-2"
        session.currentCanvasName = "Inspection"
        session.currentCanvasNotes = "ridge notes"
        session.canvasState.setTool(DrawMode.LINE)
        session.canvasState.startStroke(GeoPoint(latitude = -35.0, longitude = 149.0))
        session.canvasState.appendPoint(GeoPoint(latitude = -35.001, longitude = 149.001))
        session.canvasState.finishStroke()

        session.cacheCurrentDraft()
        val restored = session.wipCanvasesByRegion["region-2"]

        assertEquals("canvas-2", restored?.sourceCanvasId)
        assertEquals("Inspection", restored?.name)
        assertEquals("ridge notes", restored?.notes)
        assertEquals(1, restored?.drawings?.size)

        session.clearActiveCanvas(resetHistory = true)

        assertNull(session.currentCanvasSourceId)
        assertSame(CanvasDraftBaseline.Empty, session.currentCanvasBaseline)
        assertNull(session.currentCanvasName)
        assertEquals("", session.currentCanvasNotes)
    }

    @Test
    fun cacheCurrentDraft_doesNotCacheTransientCanvas() {
        val session = DrawingCanvasSessionState().apply {
            loadedCanvasRegionId = "region-1"
            currentCanvasName = "Cloud plan"
            isCurrentCanvasTransient = true
        }

        session.cacheCurrentDraft()

        assertNull(session.wipCanvasesByRegion["region-1"])
        session.clearActiveCanvas()
        assertFalse(session.isCurrentCanvasTransient)
    }

    @Test
    fun loadDraftForRegion_marksCanvasPersistent() {
        val session = DrawingCanvasSessionState().apply {
            isCurrentCanvasTransient = true
            wipCanvasesByRegion["region-1"] = CanvasDraft(
                sourceCanvasId = "local-1",
                info = CanvasInfo(title = "Local", notes = ""),
            )
        }

        session.loadDraftForRegion("region-1")

        assertFalse(session.isCurrentCanvasTransient)
    }

    @Test
    fun currentCanvasName_blankValueNormalizesToNull() {
        val session = DrawingCanvasSessionState()

        session.currentCanvasNotes = "draft notes"
        session.currentCanvasName = "   "

        assertNull(session.currentCanvasName)
        assertEquals("draft notes", session.currentCanvasNotes)
    }

    @Test
    fun replaceCanvasSourceId_updatesActiveCanvasAndDraftReferences() {
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "local-1"
            currentCanvasBaseline = CanvasDraftBaseline.Saved(
                canvasId = "local-1",
                info = CanvasInfo(title = "Canvas", notes = ""),
                drawings = emptyList(),
            )
            wipCanvasesByRegion["region-a"] = CanvasDraft(
                sourceCanvasId = "local-1",
                baseline = CanvasDraftBaseline.Saved(
                    canvasId = "local-1",
                    info = CanvasInfo(title = "Canvas", notes = ""),
                    drawings = emptyList(),
                ),
            )
            wipCanvasesByRegion["region-b"] = CanvasDraft(sourceCanvasId = "other")
        }

        session.replaceCanvasSourceId(
            oldCanvasId = "local-1",
            newCanvasId = "server-1",
        )

        assertEquals("server-1", session.currentCanvasSourceId)
        assertEquals(
            CanvasDraftBaseline.Saved(
                canvasId = "server-1",
                info = CanvasInfo(title = "Canvas", notes = ""),
                drawings = emptyList(),
            ),
            session.currentCanvasBaseline,
        )
        assertEquals("server-1", session.wipCanvasesByRegion["region-a"]?.sourceCanvasId)
        assertEquals(
            CanvasDraftBaseline.Saved(
                canvasId = "server-1",
                info = CanvasInfo(title = "Canvas", notes = ""),
                drawings = emptyList(),
            ),
            session.wipCanvasesByRegion["region-a"]?.baseline,
        )
        assertEquals("other", session.wipCanvasesByRegion["region-b"]?.sourceCanvasId)
    }
}
