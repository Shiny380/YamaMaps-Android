package com.dmcdev.yama.library

import org.junit.Assert.assertEquals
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
}
