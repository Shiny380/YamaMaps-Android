package com.dmcdev.yama.library

import com.dmcdev.yama.files.ExternalFileOpenKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryImportRoutingTest {
    @Test
    fun resolveLibraryImportRoute_routesGpxToActivities() {
        assertEquals(
            LibraryImportRoute(
                kind = ExternalFileOpenKind.GPX,
                tab = LibraryTab.Activities,
            ),
            resolveLibraryImportRoute(
                mimeType = "application/gpx+xml",
                displayName = "morning-ride.gpx",
                lastPathSegment = null,
            ),
        )
    }

    @Test
    fun resolveLibraryImportRoute_routesGeoJsonToCanvases() {
        assertEquals(
            LibraryImportRoute(
                kind = ExternalFileOpenKind.GEOJSON,
                tab = LibraryTab.Canvases,
            ),
            resolveLibraryImportRoute(
                mimeType = "application/geo+json",
                displayName = "route-notes.geojson",
                lastPathSegment = null,
            ),
        )
    }

    @Test
    fun resolveLibraryImportRoute_usesDisplayNameWhenMimeGeneric() {
        assertEquals(
            LibraryImportRoute(
                kind = ExternalFileOpenKind.GPX,
                tab = LibraryTab.Activities,
            ),
            resolveLibraryImportRoute(
                mimeType = "application/xml",
                displayName = "folder-track.gpx",
                lastPathSegment = "document/12",
            ),
        )
    }

    @Test
    fun resolveLibraryImportRoute_fallsBackToLastPathSegment() {
        assertEquals(
            LibraryImportRoute(
                kind = ExternalFileOpenKind.GEOJSON,
                tab = LibraryTab.Canvases,
            ),
            resolveLibraryImportRoute(
                mimeType = "application/octet-stream",
                displayName = null,
                lastPathSegment = "picked/canvas.geojson",
            ),
        )
    }

    @Test
    fun resolveLibraryImportRoute_rejectsUnsupportedFiles() {
        assertNull(
            resolveLibraryImportRoute(
                mimeType = "text/plain",
                displayName = "notes.txt",
                lastPathSegment = null,
            ),
        )
    }
}
