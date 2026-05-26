package com.dmcdev.yama.intro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroSeenStoreTest {

    @Test
    fun hasSeenIntroFrom_returnsFalseWhenValueMissing() {
        assertFalse(IntroSeenStore.hasSeenIntroFrom(null))
    }

    @Test
    fun hasSeenIntroFrom_returnsStoredValueWhenPresent() {
        assertTrue(IntroSeenStore.hasSeenIntroFrom(true))
        assertFalse(IntroSeenStore.hasSeenIntroFrom(false))
    }

    @Test
    fun introSeenPreferenceKeyNameFor_scopesKeysPerUser() {
        val firstKey = IntroSeenStore.introSeenPreferenceKeyNameFor("user-a")
        val secondKey = IntroSeenStore.introSeenPreferenceKeyNameFor("user-b")

        assertEquals("intro_seen_user-a", firstKey)
        assertEquals("intro_seen_user-b", secondKey)
        assertNotEquals(firstKey, secondKey)
    }
}
