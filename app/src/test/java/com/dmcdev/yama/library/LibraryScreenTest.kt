package com.dmcdev.yama.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryScreenTest {

    @Test
    fun resolveLibraryTab_returnsPlansWhenKeyMissing() {
        assertEquals(LibraryTab.Canvases, resolveLibraryTab(null))
        assertEquals(LibraryTab.Canvases, resolveLibraryTab("missing"))
    }

    @Test
    fun resolveLibraryTab_returnsSavedTabWhenKeyValid() {
        assertEquals(
            LibraryTab.Canvases,
            resolveLibraryTab(LibraryTab.Canvases.name),
        )
    }

    @Test
    fun libraryUiState_keepsLoadedContentVisibleDuringRefresh() {
        val content = LibraryContent()

        val state = LibraryUiState(
            content = content,
            hasLoadedContent = true,
            isRemoteRefreshRunning = true,
        )

        assertEquals(content, state.content)
        assertFalse(state.isInitialLoadRunning)
        assertTrue(state.isRemoteRefreshRunning)
    }
}
