package com.dmcdev.yama.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class FileNameExtensionsTest {
    @Test
    fun stripOptionalFileExtension_removesSuffixIgnoringCase() {
        assertEquals(
            "field-export",
            stripOptionalFileExtension(" field-export.GEOJSON ", ".geojson"),
        )
    }

    @Test
    fun normalizeFileNameWithExtension_appendsSuffixOnce() {
        assertEquals(
            "field-export.gpx",
            normalizeFileNameWithExtension(" field-export.GPX ", ".gpx"),
        )
    }
}
