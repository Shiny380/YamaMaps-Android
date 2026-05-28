package com.dmcdev.yama.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalFileOpenRequestTest {
    @Test
    fun resolveExternalFileOpenKind_recognizesGpxByMimeType() {
        assertEquals(
            ExternalFileOpenKind.GPX,
            resolveExternalFileOpenKind("application/gpx+xml", "track.bin"),
        )
    }

    @Test
    fun resolveExternalFileOpenKind_requiresExtensionForGenericXmlMimeType() {
        assertNull(resolveExternalFileOpenKind("application/xml", "track.bin"))
        assertEquals(
            ExternalFileOpenKind.GPX,
            resolveExternalFileOpenKind("application/xml", "track.gpx"),
        )
    }

    @Test
    fun resolveExternalFileOpenKind_recognizesGpxByExtensionFallback() {
        assertEquals(
            ExternalFileOpenKind.GPX,
            resolveExternalFileOpenKind("application/octet-stream", "track.gpx"),
        )
        assertEquals("track.gpx", resolveExternalFileDisplayName("folder/track.gpx"))
    }

    @Test
    fun resolveExternalFileOpenKind_recognizesGeoJsonByMimeType() {
        assertEquals(
            ExternalFileOpenKind.GEOJSON,
            resolveExternalFileOpenKind("application/geo+json", "canvas.json"),
        )
    }

    @Test
    fun resolveExternalFileOpenKind_requiresExtensionForGenericJsonMimeType() {
        assertNull(resolveExternalFileOpenKind("application/json", "canvas.json"))
        assertEquals(
            ExternalFileOpenKind.GEOJSON,
            resolveExternalFileOpenKind("application/json", "canvas.geojson"),
        )
    }

    @Test
    fun resolveExternalFileOpenKind_recognizesGeoJsonByExtensionFallback() {
        assertEquals(
            ExternalFileOpenKind.GEOJSON,
            resolveExternalFileOpenKind("text/plain", "canvas.geojson"),
        )
        assertEquals("canvas.geojson", resolveExternalFileDisplayName("folder/canvas.geojson"))
    }

    @Test
    fun resolveExternalFileOpenKind_rejectsUnsupportedType() {
        assertNull(resolveExternalFileOpenKind("text/plain", "readme.txt"))
    }
}
