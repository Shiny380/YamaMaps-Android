package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import org.junit.Assert.assertEquals
import org.junit.Test

class CanvasInfoEditorStateTest {
    @Test
    fun rebaseSavedCanvasInfoDraft_updatesPristineDraftFromNewBackingCanvas() {
        val previous = savedCanvas(title = "Old title", notes = "Old notes")
        val updated = savedCanvas(title = "New title", notes = "New notes")

        val rebased = rebaseSavedCanvasInfoDraft(
            previousCanvas = previous,
            updatedCanvas = updated,
            title = "Old title",
            notes = "Old notes",
        )

        assertEquals("New title", rebased.title)
        assertEquals("New notes", rebased.notes)
    }

    @Test
    fun rebaseSavedCanvasInfoDraft_preservesActualUserEdits() {
        val previous = savedCanvas(title = "Old title", notes = "Old notes")
        val updated = savedCanvas(title = "Cloud title", notes = "Cloud notes")

        val rebased = rebaseSavedCanvasInfoDraft(
            previousCanvas = previous,
            updatedCanvas = updated,
            title = "My edit",
            notes = "My unsaved notes",
        )

        assertEquals("My edit", rebased.title)
        assertEquals("My unsaved notes", rebased.notes)
    }

    @Test
    fun rebaseSavedCanvasInfoDraft_usesExistingTitleNormalization() {
        val previous = savedCanvas(title = "Old title", notes = "Old notes")
        val updated = savedCanvas(title = "New title", notes = "New notes")

        val rebased = rebaseSavedCanvasInfoDraft(
            previousCanvas = previous,
            updatedCanvas = updated,
            title = "  Old title  ",
            notes = "Old notes",
        )

        assertEquals("New title", rebased.title)
        assertEquals("New notes", rebased.notes)
    }

    private fun savedCanvas(
        title: String,
        notes: String,
    ) = SavedCanvas(
        id = "canvas-1",
        userId = "user-1",
        regionId = "region-1",
        info = CanvasInfo(title = title, notes = notes),
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        drawings = emptyList(),
    )
}
