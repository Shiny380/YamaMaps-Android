package com.dmcdev.yama.auth

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SessionRefreshClassificationTest {
    @Test
    fun classifySessionRefreshFailure_marksMissingRefreshTokenAsTerminal() {
        val result = classifySessionRefreshFailure(
            IllegalStateException("No refresh token found in current session")
        )

        assertTrue(result is SessionRefreshResult.TerminalFailure)
    }

    @Test
    fun classifySessionRefreshFailure_marksNoSessionAsTerminal() {
        val result = classifySessionRefreshFailure(
            IllegalStateException("No session found")
        )

        assertTrue(result is SessionRefreshResult.TerminalFailure)
    }

    @Test
    fun classifySessionRefreshFailure_marksIoFailureAsTransient() {
        val result = classifySessionRefreshFailure(IOException("timeout"))

        assertTrue(result is SessionRefreshResult.TransientFailure)
    }
}
