package com.dmcdev.yama.auth

import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRestoreResultTest {
    @Test
    fun resolveSessionRestoreResult_returnsAuthenticatedWhenUserResolved() {
        val result = resolveSessionRestoreResult(
            hasPersistedSession = true,
            currentUser = User(id = "user-1", displayName = "Test", email = "test@example.com"),
        )

        assertTrue(result is SessionRestoreResult.Authenticated)
    }

    @Test
    fun resolveSessionRestoreResult_returnsDeferredWhenStoredSessionExistsWithoutUser() {
        val result = resolveSessionRestoreResult(
            hasPersistedSession = true,
            currentUser = null,
        )

        assertTrue(result === SessionRestoreResult.Deferred)
    }

    @Test
    fun resolveSessionRestoreResult_returnsNoSessionWhenNoStoredSessionOrUser() {
        val result = resolveSessionRestoreResult(
            hasPersistedSession = false,
            currentUser = null,
        )

        assertTrue(result === SessionRestoreResult.NoSession)
    }
}
