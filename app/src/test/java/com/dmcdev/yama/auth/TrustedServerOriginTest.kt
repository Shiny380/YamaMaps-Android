package com.dmcdev.yama.auth

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrustedServerOriginTest {
    @Test fun originIncludesSchemeHostAndPort() {
        val server = "https://api.yamamaps.com"
        assertTrue(isTrustedServerOrigin("$server:443/v1/tiles".toHttpUrl(), server))
        assertFalse(isTrustedServerOrigin("https://api.mapbox.com/tiles".toHttpUrl(), server))
        assertFalse(isTrustedServerOrigin("https://api.yamamaps.com.example.com/tiles".toHttpUrl(), server))
        assertFalse(isTrustedServerOrigin("http://api.yamamaps.com/tiles".toHttpUrl(), server))
        assertFalse(isTrustedServerOrigin("https://api.yamamaps.com:8443/tiles".toHttpUrl(), server))
        assertTrue(isTrustedServerOrigin("http://192.168.1.10:8080/v1/tiles".toHttpUrl(), "http://192.168.1.10:8080"))
    }
}
