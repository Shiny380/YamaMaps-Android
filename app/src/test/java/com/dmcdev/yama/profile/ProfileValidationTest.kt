package com.dmcdev.yama.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileValidationTest {
    @Test
    fun normalizeUsername_lowercasesAndDropsUnsupportedCharacters() {
        assertEquals(
            "dan_123",
            normalizeProfileUsernameInput("DaN-_ 123"),
        )
    }

    @Test
    fun normalizeUsername_capsAtMaximumLength() {
        assertEquals(
            PROFILE_USERNAME_MAX_LENGTH,
            normalizeProfileUsernameInput("a".repeat(PROFILE_USERNAME_MAX_LENGTH + 20)).length,
        )
    }

    @Test
    fun validateProfileDraft_acceptsValidBoundaries() {
        val errors = validateProfileDraft(
            ProfileDraft(
                username = "abc",
                displayName = "D".repeat(PROFILE_DISPLAY_NAME_MAX_LENGTH),
                bio = "B".repeat(PROFILE_BIO_MAX_LENGTH),
                websiteUrl = "w".repeat(PROFILE_WEBSITE_MAX_LENGTH),
            ),
        )

        assertTrue(errors.isValid)
        assertNull(errors.username)
    }

    @Test
    fun validateProfileDraft_rejectsShortUsernameAndOverlongFields() {
        val errors = validateProfileDraft(
            ProfileDraft(
                username = "ab",
                displayName = "D".repeat(PROFILE_DISPLAY_NAME_MAX_LENGTH + 1),
                bio = "B".repeat(PROFILE_BIO_MAX_LENGTH + 1),
                websiteUrl = "w".repeat(PROFILE_WEBSITE_MAX_LENGTH + 1),
            ),
        )

        assertFalse(errors.isValid)
        assertTrue(errors.username?.contains("at least") == true)
        assertTrue(errors.displayName?.contains("at most") == true)
        assertTrue(errors.bio?.contains("at most") == true)
        assertTrue(errors.websiteUrl?.contains("at most") == true)
    }

    @Test
    fun profileCharacterCount_countsUnicodeCodePoints() {
        assertEquals(2, profileCharacterCount("a😀"))
    }

    @Test
    fun normalizedDraft_trimsOptionalFields() {
        val normalized = normalizedProfileDraft(
            ProfileDraft(
                username = " dan ",
                displayName = " Dan ",
                bio = " hello ",
                websiteUrl = " example.com ",
            ),
        )

        assertEquals("dan", normalized.username)
        assertEquals("Dan", normalized.displayName)
        assertEquals("hello", normalized.bio)
        assertEquals("example.com", normalized.websiteUrl)
    }
}
