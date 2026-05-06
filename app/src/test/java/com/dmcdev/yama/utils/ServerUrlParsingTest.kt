package com.dmcdev.yama.utils

import com.dmcdev.yama.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerUrlParsingTest {

    @Test
    fun getOnlineURL_usesBuildConfigServerUrl_whenNoOverrideSet() {
        resetDebugServerBaseUrlOverride()

        assertEquals("${BuildConfig.SERVER_URL.trimEnd('/')}/api", getOnlineURL())
    }

    @Test
    fun getOnlineURL_usesRuntimeOverride_whenOverrideSet() {
        setDebugServerBaseUrlOverride(" http://10.0.2.2:9000/ ")

        assertEquals("http://10.0.2.2:9000/api", getOnlineURL())

        resetDebugServerBaseUrlOverride()
    }

    @Test
    fun getOnlineURL_fallsBackToBuildConfig_whenOverrideReset() {
        setDebugServerBaseUrlOverride("http://10.0.2.2:9000")
        resetDebugServerBaseUrlOverride()

        assertEquals("${BuildConfig.SERVER_URL.trimEnd('/')}/api", getOnlineURL())
    }

    @Test
    fun isValidServerBaseUrl_rejectsQueryAndFragment() {
        assertEquals(false, isValidServerBaseUrl("http://example.com?foo=bar"))
        assertEquals(false, isValidServerBaseUrl("http://example.com#frag"))
        assertEquals(true, isValidServerBaseUrl("http://example.com:8080/"))
    }

    @Test
    fun getFilteredStyleURL_returnsBaseUrl_whenNoSourcesSelected() {
        val url = getFilteredStyleURL("satellite", emptyList())

        assertEquals("${getOnlineURL()}/be/filteredstyle/satellite", url)
    }

    @Test
    fun getFilteredStyleURL_appendsRepeatedSourceParams_inGivenOrder() {
        val url = getFilteredStyleURL("satellite", listOf("roads", "contours"))

        assertEquals(
            "${getOnlineURL()}/be/filteredstyle/satellite?source=roads&source=contours",
            url
        )
    }

    @Test
    fun getFilteredStyleURL_urlEncodesSourceIds() {
        val url = getFilteredStyleURL("satellite", listOf("roads & tracks", "contours/10m"))

        assertEquals(
            "${getOnlineURL()}/be/filteredstyle/satellite?source=roads+%26+tracks&source=contours%2F10m",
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

    @Test
    fun getAuthThirdPartySignInUpURL_returnsExpectedPath() {
        assertEquals("${getOnlineURL()}/auth/signinup", getAuthThirdPartySignInUpURL())
    }

    @Test
    fun getAuthSignOutURL_returnsExpectedPath() {
        assertEquals("${getOnlineURL()}/auth/signout", getAuthSignOutURL())
    }
}
