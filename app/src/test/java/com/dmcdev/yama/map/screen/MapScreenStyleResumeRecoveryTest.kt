package com.dmcdev.yama.map.screen

import com.dmcdev.yama.auth.AuthSessionHealth
import com.dmcdev.yama.map.featureTypel.MapMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapScreenStyleResumeRecoveryTest {
    @Test
    fun missingNativeStyleIsRestoredOnlyForAnActiveMap() {
        assertTrue(shouldReloadMissingMapStyle(true, "asset://offline-style.json", null))
        assertFalse(shouldReloadMissingMapStyle(false, "asset://offline-style.json", null))
    }

    @Test
    fun loadedOfflineStyleIsNotNeedlesslyReloaded() {
        val uri = "file:///data/user/0/com.dmcdev.yama/files/offline/style.json"
        assertFalse(shouldReloadMissingMapStyle(true, uri, uri))
    }

    @Test
    fun missingStyleUriIsNotReloaded() {
        assertFalse(shouldReloadMissingMapStyle(true, null, null))
        assertFalse(shouldReloadMissingMapStyle(true, "", null))
    }

    @Test
    fun onlineStyleWaitsForSessionButOfflineStyleDoesNot() {
        assertFalse(canStartMapStyleLoad(MapMode.ONLINE, AuthSessionHealth.Initializing, false))
        assertFalse(canStartMapStyleLoad(MapMode.ONLINE, AuthSessionHealth.ReauthenticationRequired, false))
        assertTrue(canStartMapStyleLoad(MapMode.ONLINE, AuthSessionHealth.Healthy, false))
        assertTrue(canStartMapStyleLoad(MapMode.ONLINE, AuthSessionHealth.Degraded, true))
        assertTrue(canStartMapStyleLoad(MapMode.OFFLINE, AuthSessionHealth.Initializing, false))
    }

    @Test
    fun incompleteStyleRecoveryDoesNotRequireUriChange() {
        val uri = "https://example.org/style.json"
        assertTrue(shouldRecoverMapStyle(true, true, uri, null, uri, false))
        assertTrue(shouldRecoverMapStyle(true, true, uri, uri, null, true))
        assertTrue(shouldRecoverMapStyle(true, true, uri, uri, uri, false))
        assertFalse(shouldRecoverMapStyle(true, true, uri, uri, uri, true))
        assertFalse(shouldRecoverMapStyle(true, false, uri, null, null, false))
        assertFalse(shouldRecoverMapStyle(false, true, uri, null, null, false))
        assertFalse(shouldRecoverMapStyle(true, true, null, null, null, false))
    }
}
