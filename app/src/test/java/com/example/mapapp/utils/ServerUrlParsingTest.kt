package com.example.mapapp.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerUrlParsingTest {

    @Test
    fun getStyleIdFromURL_returnsStyleId_forStandardStyleUrl() {
        val styleId =
            getStyleIdFromURL("https://maps.example.com/api/tiles/styles/satellite/style.json")

        assertEquals("satellite", styleId)
    }

    @Test
    fun getStyleIdFromURL_returnsNull_forOfflineFileUrl() {
        val styleId =
            getStyleIdFromURL("file:///data/user/0/com.example.mapapp/files/offline_styles/region_1.json")

        assertNull(styleId)
    }

    @Test
    fun getStyleIdFromURL_returnsNull_forMissingStyleIdSegment() {
        val styleId = getStyleIdFromURL("https://maps.example.com/api/tiles/styles//style.json")

        assertNull(styleId)
    }
}
