package com.dmcdev.yama

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapStateRestorationTest {
    @Test
    fun processDeathPreservesRegionForSameUser() {
        assertTrue(shouldPreserveRestoredMapSession(null, "user-1", "user-1"))
    }

    @Test
    fun accountSwitchDoesNotPreservePreviousMap() {
        assertFalse(shouldPreserveRestoredMapSession("user-1", "user-1", "user-2"))
        assertFalse(shouldPreserveRestoredMapSession(null, "user-1", "user-2"))
    }

    @Test
    fun signOutClearsMapAndUnknownOwnerCannotRestoreIt() {
        assertFalse(shouldPreserveRestoredMapSession("user-1", "user-1", null))
        assertFalse(shouldPreserveRestoredMapSession(null, null, "user-1"))
    }

    @Test
    fun mapNavigationOnlyReturnsToRegionsWhenNoRegionSelected() {
        assertTrue(shouldLeaveMapWithoutRegion(true, false, false))
        assertFalse(shouldLeaveMapWithoutRegion(true, true, false))
        assertFalse(shouldLeaveMapWithoutRegion(true, false, true))
        assertFalse(shouldLeaveMapWithoutRegion(false, false, false))
    }
}
