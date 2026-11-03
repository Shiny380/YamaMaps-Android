package com.dmcdev.yama.map.screen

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
}
