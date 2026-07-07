package com.dmcdev.yama.auth

import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseRefreshAuthenticatorTest {
    @Test
    fun authenticate_retriesWithRefreshedTokenOnSuccess() {
        val authenticator = SupabaseRefreshAuthenticator(
            currentAccessTokenProvider = { "expired-token" },
            refreshSession = { SessionRefreshResult.Success("fresh-token") },
        )

        val result = authenticator.authenticate(
            route = null,
            response = unauthorizedResponse("expired-token"),
        )

        assertEquals("Bearer fresh-token", result?.header("Authorization"))
    }

    @Test
    fun authenticate_keepsLocalSessionOnTransientRefreshFailure() {
        val cleared = mutableListOf<Boolean>()
        val authenticator = SupabaseRefreshAuthenticator(
            currentAccessTokenProvider = { "expired-token" },
            refreshSession = {
                SessionRefreshResult.TransientFailure(IllegalStateException("network down"))
            },
            clearLocalSession = { cleared += it },
        )

        val result = authenticator.authenticate(
            route = null,
            response = unauthorizedResponse("expired-token"),
        )

        assertNull(result)
        assertTrue(cleared.isEmpty())
    }

    @Test
    fun authenticate_clearsLocalSessionOnTerminalRefreshFailure() {
        val cleared = mutableListOf<Boolean>()
        val authenticator = SupabaseRefreshAuthenticator(
            currentAccessTokenProvider = { "expired-token" },
            refreshSession = {
                SessionRefreshResult.TerminalFailure(IllegalStateException("revoked"))
            },
            clearLocalSession = { cleared += it },
        )

        val result = authenticator.authenticate(
            route = null,
            response = unauthorizedResponse("expired-token"),
        )

        assertNull(result)
        assertEquals(listOf(true), cleared)
    }

    @Test
    fun authenticate_retriesWithLatestInMemoryTokenBeforeRefresh() {
        val authenticator = SupabaseRefreshAuthenticator(
            currentAccessTokenProvider = { "newer-token" },
            refreshSession = { error("refresh should not run") },
        )

        val result = authenticator.authenticate(
            route = null,
            response = unauthorizedResponse("older-token"),
        )

        assertEquals("Bearer newer-token", result?.header("Authorization"))
    }

    private fun unauthorizedResponse(requestToken: String): Response {
        val request = Request.Builder()
            .url("https://example.com/protected")
            .header("Authorization", "Bearer $requestToken")
            .build()
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
            .body("{}".toResponseBody())
            .build()
    }
}
