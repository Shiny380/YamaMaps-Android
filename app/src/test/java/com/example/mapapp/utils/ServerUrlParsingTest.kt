package com.example.mapapp.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerUrlParsingTest {

    @Test
    fun getFilteredStyleURL_returnsBaseUrl_whenNoSourcesSelected() {
        val url = getFilteredStyleURL("satellite", emptyList())

        assertEquals("${getOnlineURL()}/api/filteredstyle/satellite", url)
    }

    @Test
    fun getFilteredStyleURL_appendsRepeatedSourceParams_inGivenOrder() {
        val url = getFilteredStyleURL("satellite", listOf("roads", "contours"))

        assertEquals(
            "${getOnlineURL()}/api/filteredstyle/satellite?source=roads&source=contours",
            url
        )
    }

    @Test
    fun getFilteredStyleURL_urlEncodesSourceIds() {
        val url = getFilteredStyleURL("satellite", listOf("roads & tracks", "contours/10m"))

        assertEquals(
            "${getOnlineURL()}/api/filteredstyle/satellite?source=roads+%26+tracks&source=contours%2F10m",
            url
        )
    }

    @Test
    fun getStyleIdFromURL_returnsStyleId_forStandardStyleUrl() {
        val styleId =
            getStyleIdFromURL("https://maps.example.com/api/tiles/styles/satellite/style.json")

        assertEquals("satellite", styleId)
    }

    @Test
    fun getStyleIdFromURL_returnsNull_forFilteredStyleUrl() {
        val styleId =
            getStyleIdFromURL("https://maps.example.com/api/filteredstyle/satellite?source=roads")

        assertNull(styleId)
    }

    @Test
    fun getStyleIdFromURL_returnsNull_forMissingStyleIdSegment() {
        val styleId = getStyleIdFromURL("https://maps.example.com/api/tiles/styles//style.json")

        assertNull(styleId)
    }
}
