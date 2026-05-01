package com.example.mapapp.utils

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerConnectionMonitorTest {

    @Test
    fun tracks_matchesConfiguredServerSchemeHostAndPort() {
        val monitor = ServerConnectionMonitor("http://127.0.0.1:8080")

        assertTrue(monitor.tracks("http://127.0.0.1:8080/api/tiles/styles.json".toHttpUrl()))
        assertFalse(monitor.tracks("https://127.0.0.1:8080/api/tiles/styles.json".toHttpUrl()))
        assertFalse(monitor.tracks("http://example.com:8080/api/tiles/styles.json".toHttpUrl()))
    }

    @Test
    fun reportConnectionFailureAndSuccess_updatesOfflineState() {
        val monitor = ServerConnectionMonitor("http://127.0.0.1:8080")

        monitor.reportConnectionFailure()
        assertTrue(monitor.hasConnectionIssue.value)

        monitor.reportConnectionSuccess()
        assertFalse(monitor.hasConnectionIssue.value)
    }

    @Test
    fun updateTrackedServerBaseUrl_switchesTrackedHostAndClearsIssueState() {
        val monitor = ServerConnectionMonitor("http://127.0.0.1:8080")

        monitor.reportConnectionFailure()
        monitor.updateTrackedServerBaseUrl("https://maps.example.com")

        assertFalse(monitor.hasConnectionIssue.value)
        assertFalse(monitor.tracks("http://127.0.0.1:8080/api/tiles/styles.json".toHttpUrl()))
        assertTrue(monitor.tracks("https://maps.example.com/api/tiles/styles.json".toHttpUrl()))
    }
}
