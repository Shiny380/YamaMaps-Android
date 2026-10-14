package com.dmcdev.yama.map.screen

import com.dmcdev.yama.cloud.CloudOnlyPlanOrigin
import com.dmcdev.yama.community.loadTransientCanvasIntoSession
import com.dmcdev.yama.draw.CanvasDraft
import com.dmcdev.yama.draw.CanvasDraftBaseline
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.DrawingCanvasState
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun openCurrentCanvasInfoEditor_opensDraftWithSavedCanvasWhenSourceMatches() {
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "canvas-1"
            currentCanvasName = "Draft title"
            currentCanvasNotes = "Draft notes"
        }
        val savedCanvas = SavedCanvas(
            id = "canvas-1",
            userId = "user-1",
            regionId = "region-1",
            info = CanvasInfo(title = "Saved title", notes = "Saved notes"),
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 2L,
            drawings = emptyList(),
        )
        var editor: CanvasInfoEditorSession? = null
        var title = ""
        var notes = ""

        openCurrentCanvasInfoEditor(
            drawingCanvasSession = session,
            savedCanvases = listOf(savedCanvas),
            setCanvasInfoEditor = { editor = it },
            setCanvasInfoTitle = { title = it },
            setCanvasInfoNotes = { notes = it },
            isDraftEditable = false,
        )

        assertEquals(CanvasInfoEditorTarget.Draft, editor?.target)
        assertEquals(savedCanvas, editor?.savedCanvas)
        assertEquals("Draft title", title)
        assertEquals("Draft notes", notes)
    }

    @Test
    fun openCurrentCanvasInfoEditor_fallsBackToReadOnlyDraftWhenSourceMissing() {
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "missing-canvas"
            currentCanvasName = "Draft title"
            currentCanvasNotes = "Draft notes"
        }
        var editor: CanvasInfoEditorSession? = null

        openCurrentCanvasInfoEditor(
            drawingCanvasSession = session,
            savedCanvases = emptyList(),
            setCanvasInfoEditor = { editor = it },
            setCanvasInfoTitle = {},
            setCanvasInfoNotes = {},
            isDraftEditable = false,
        )

        assertEquals(CanvasInfoEditorTarget.Draft, editor?.target)
        assertEquals(false, editor?.isEditable)
    }

    @Test
    fun openCurrentCanvasInfoEditor_cloudOnlyPlanCarriesRestoreSummary() {
        val session = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "cloud-1"
            currentCloudOnlyOrigin = CloudOnlyPlanOrigin("cloud-1", 3, 100, null)
            currentCanvasName = "Cloud plan"
        }
        var editor: CanvasInfoEditorSession? = null

        openCurrentCanvasInfoEditor(
            drawingCanvasSession = session,
            savedCanvases = emptyList(),
            setCanvasInfoEditor = { editor = it },
            setCanvasInfoTitle = {},
            setCanvasInfoNotes = {},
            isDraftEditable = true,
        )

        assertEquals("cloud-1", editor?.cloudOnlyPlan?.documentId)
        assertEquals(false, editor?.isCommunityPublished)
    }

    @Test
    fun openCurrentCanvasInfoEditor_communityPlanFlagsSaveAction() {
        val author = GeoJsonPublishedAuthor(
            userId = "user-1",
            username = "dan",
            displayName = "Daniel",
            avatarPath = "user-1/avatar.webp",
        )
        val session = DrawingCanvasSessionState().apply {
            currentCanvasCommunityPublished = true
            currentCanvasCommunityPublishedAuthor = author
            currentCanvasName = "Community plan"
        }
        var editor: CanvasInfoEditorSession? = null

        openCurrentCanvasInfoEditor(
            drawingCanvasSession = session,
            savedCanvases = emptyList(),
            setCanvasInfoEditor = { editor = it },
            setCanvasInfoTitle = {},
            setCanvasInfoNotes = {},
            isDraftEditable = true,
        )

        assertNull(editor?.cloudOnlyPlan)
        assertTrue(editor?.isCommunityPublished == true)
        assertEquals(author, editor?.communityPublishedAuthor)
    }

    @Test
    fun loadTransientPlanThenOpenInfo_carriesPlanActions() {
        val session = DrawingCanvasSessionState()
        loadTransientCanvasIntoSession(
            plan = com.dmcdev.yama.cloud.TransientPlan(
                cloudDocumentId = "cloud-1",
                regionId = "region-1",
                title = "Cloud plan",
                notes = "",
                drawings = emptyList(),
                cloudOnlyOrigin = CloudOnlyPlanOrigin("cloud-1", 1, 10, null),
            ),
            drawingCanvasSession = session,
        )
        var editor: CanvasInfoEditorSession? = null

        openCurrentCanvasInfoEditor(
            drawingCanvasSession = session,
            savedCanvases = emptyList(),
            setCanvasInfoEditor = { editor = it },
            setCanvasInfoTitle = {},
            setCanvasInfoNotes = {},
            isDraftEditable = true,
        )

        assertEquals("cloud-1", editor?.cloudOnlyPlan?.documentId)
    }

    @Test
    fun promoteCloudOnlyPlanToSavedCanvas_replacesCloudOnlySessionAndDraft() {
        val session = DrawingCanvasSessionState()
        loadTransientCanvasIntoSession(
            plan = com.dmcdev.yama.cloud.TransientPlan(
                cloudDocumentId = "cloud-1",
                regionId = "region-1",
                title = "Cloud plan",
                notes = "Cloud notes",
                drawings = emptyList(),
                cloudOnlyOrigin = CloudOnlyPlanOrigin("cloud-1", 1, 10, null),
            ),
            drawingCanvasSession = session,
        )
        val restoredCanvas = SavedCanvas(
            id = "cloud-1",
            userId = "user-1",
            regionId = "region-1",
            info = CanvasInfo(title = "Cloud plan", notes = "Cloud notes"),
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 2L,
            drawings = emptyList(),
        )

        session.promoteCloudOnlyPlanToSavedCanvas(restoredCanvas)

        assertNull(session.currentCloudOnlyOrigin)
        assertNull(session.wipCanvasesByRegion["region-1"]?.cloudOnlyOrigin)
        assertEquals(restoredCanvas.info, session.currentCanvasInfo)
        assertEquals(restoredCanvas.info, session.wipCanvasesByRegion["region-1"]?.info)
        assertEquals(
            CanvasDraftBaseline.Saved(
                canvasId = restoredCanvas.id,
                info = restoredCanvas.info,
                drawings = restoredCanvas.drawings,
            ),
            session.currentCanvasBaseline,
        )
        var editor: CanvasInfoEditorSession? = null
        openCurrentCanvasInfoEditor(
            drawingCanvasSession = session,
            savedCanvases = listOf(restoredCanvas),
            setCanvasInfoEditor = { editor = it },
            setCanvasInfoTitle = {},
            setCanvasInfoNotes = {},
            isDraftEditable = true,
        )

        assertEquals(restoredCanvas, editor?.savedCanvas)
        assertNull(editor?.cloudOnlyPlan)
    }

    @Test
    fun openSaveCanvasDialog_prefillsLatestDraftTitleAndShowsDialog() {
        var saveCanvasName = "old"
        var showDialog = false

        openSaveCanvasDialog(
            currentCanvasName = "Fresh draft title",
            setSaveCanvasName = { saveCanvasName = it },
            setShowSaveCanvasDialog = { showDialog = it },
        )

        assertEquals("Fresh draft title", saveCanvasName)
        assertEquals(true, showDialog)
    }

    @Test
    fun applyDraftCanvasInfoToSession_updatesSessionAndCurrentRegionDraft() {
        val drawingCanvasSession = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "canvas-1"
            currentCanvasName = "Old title"
            currentCanvasNotes = "Old notes"
            wipCanvasesByRegion["region-1"] = CanvasDraft()
        }

        applyDraftCanvasInfoToSession(
            drawingCanvasSession = drawingCanvasSession,
            regionId = "region-1",
            sourceCanvasId = "canvas-1",
            title = "",
            notes = "Fresh notes",
        )

        assertEquals("canvas-1", drawingCanvasSession.currentCanvasSourceId)
        assertNull(drawingCanvasSession.currentCanvasName)
        assertEquals("Fresh notes", drawingCanvasSession.currentCanvasNotes)
        assertEquals(
            CanvasInfo(title = null, notes = "Fresh notes"),
            drawingCanvasSession.wipCanvasesByRegion["region-1"]?.info,
        )
        assertTrue(hasUnsavedCanvasChanges(drawingCanvasSession))
    }

    @Test
    fun syncSavedCanvasToDrafts_updatesMatchingDraftAndActiveSession() {
        val drawingCanvasSession = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "canvas-1"
            currentCanvasInfo = CanvasInfo(title = "Old title", notes = "Old notes")
            wipCanvasesByRegion["region-1"] = CanvasDraft(
                sourceCanvasId = "canvas-1",
                info = CanvasInfo(title = "Old title", notes = "Old notes"),
            )
            wipCanvasesByRegion["region-2"] = CanvasDraft(
                sourceCanvasId = "canvas-2",
                info = CanvasInfo(title = "Other", notes = "Other"),
            )
        }
        val updatedCanvas = SavedCanvas(
            id = "canvas-1",
            userId = "user-1",
            regionId = "region-1",
            info = CanvasInfo(title = "Updated title", notes = "Updated notes"),
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 2L,
            drawings = emptyList(),
        )

        syncSavedCanvasToDrafts(
            drawingCanvasSession = drawingCanvasSession,
            activeCanvasRegionId = "region-1",
            regionId = "region-1",
            savedCanvas = updatedCanvas,
        )

        assertEquals(updatedCanvas.info, drawingCanvasSession.currentCanvasInfo)
        assertEquals(updatedCanvas.info, drawingCanvasSession.wipCanvasesByRegion["region-1"]?.info)
        assertEquals("Other", drawingCanvasSession.wipCanvasesByRegion["region-2"]?.name)
    }

    @Test
    fun syncSavedCanvasToDrafts_skipsActiveSessionWhenRegionOrCanvasMismatch() {
        val drawingCanvasSession = DrawingCanvasSessionState().apply {
            currentCanvasSourceId = "canvas-9"
            currentCanvasInfo = CanvasInfo(title = "Keep", notes = "Keep")
            wipCanvasesByRegion["region-1"] = CanvasDraft(
                sourceCanvasId = "canvas-1",
                info = CanvasInfo(title = "Draft", notes = "Draft notes"),
            )
        }

        syncSavedCanvasToDrafts(
            drawingCanvasSession = drawingCanvasSession,
            activeCanvasRegionId = "region-2",
            regionId = "region-1",
            savedCanvas = SavedCanvas(
                id = "canvas-1",
                userId = "user-1",
                regionId = "region-1",
                info = CanvasInfo(title = "Updated", notes = "Updated notes"),
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 2L,
                drawings = emptyList(),
            ),
        )

        assertEquals(
            CanvasInfo(title = "Keep", notes = "Keep"),
            drawingCanvasSession.currentCanvasInfo
        )
        assertEquals(
            CanvasInfo(title = "Updated", notes = "Updated notes"),
            drawingCanvasSession.wipCanvasesByRegion["region-1"]?.info,
        )
        assertNull(drawingCanvasSession.wipCanvasesByRegion["region-2"])
    }
}
