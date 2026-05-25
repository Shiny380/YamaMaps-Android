package com.dmcdev.yama.library

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryScreenTest {

    @Test
    fun resolveLibraryTab_returnsActivitiesWhenKeyMissing() {
        assertEquals(LibraryTab.Activities, resolveLibraryTab(null))
        assertEquals(LibraryTab.Activities, resolveLibraryTab("missing"))
    }

    @Test
    fun resolveLibraryTab_returnsSavedTabWhenKeyValid() {
        assertEquals(
            LibraryTab.Canvases,
            resolveLibraryTab(LibraryTab.Canvases.name),
        )
    }
}
