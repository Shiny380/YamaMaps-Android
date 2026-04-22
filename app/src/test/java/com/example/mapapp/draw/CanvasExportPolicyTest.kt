package com.example.mapapp.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasExportPolicyTest {
    @Test
    fun canExportCommittedDrawings_requiresCommittedDrawings() {
        assertFalse(
            canExportCommittedDrawings(
                hasCommittedDrawings = false,
                hasActiveStroke = false,
            ),
        )
        assertFalse(
            canExportCommittedDrawings(
                hasCommittedDrawings = false,
                hasActiveStroke = true,
            ),
        )
    }

    @Test
    fun canExportCommittedDrawings_rejectsAnyActiveStroke() {
        assertFalse(
            canExportCommittedDrawings(
                hasCommittedDrawings = true,
                hasActiveStroke = true,
            ),
        )
        assertTrue(
            canExportCommittedDrawings(
                hasCommittedDrawings = true,
                hasActiveStroke = false,
            ),
        )
    }

    @Test
    fun savedCanvasExportScopes_onlyIncludeEntireCanvas() {
        assertEquals(listOf(ExportScope.EntireCanvas), savedCanvasExportScopes())
    }

    @Test
    fun resolveInitialExportScope_fallsBackWhenSelectedDrawingUnavailable() {
        assertEquals(
            ExportScope.EntireCanvas,
            resolveInitialExportScope(
                availableScopes = savedCanvasExportScopes(),
                preferredScope = ExportScope.SelectedDrawing,
                hasSelectedDrawing = false,
            ),
        )
    }
}
