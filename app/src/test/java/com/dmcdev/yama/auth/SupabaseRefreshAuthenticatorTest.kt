package com.dmcdev.yama.auth

import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SupabaseRefreshAuthenticatorTest {
    @Test
    fun authenticate_retriesWithRefreshedTokenOnSuccess() {
        val emittedSignals = mutableListOf<AuthSignal>()
        val authenticator = SupabaseRefreshAuthenticator(
            serverBaseUrl = { "https://example.com" },
            currentAccessTokenProvider = { "expired-token" },
            refreshSession = { SessionRefreshResult.Success("fresh-token") },
            notifyAuthSignal = { emittedSignals += it },
        )

        val result = authenticator.authenticate(
            route = null,
            response = unauthorizedResponse("expired-token"),
        )

        assertEquals("Bearer fresh-token", result?.header("Authorization"))
        assertEquals(listOf(AuthSignal.SessionRecovered), emittedSignals)
    }

    @Test
    fun authenticate_keepsLocalIdentityOnTransientRefreshFailure() {
        val emittedSignals = mutableListOf<AuthSignal>()
        val authenticator = SupabaseRefreshAuthenticator(
            serverBaseUrl = { "https://example.com" },
            currentAccessTokenProvider = { "expired-token" },
            refreshSession = {
                SessionRefreshResult.TransientFailure(IllegalStateException("network down"))
            },
            notifyAuthSignal = { emittedSignals += it },
        )

        val result = authenticator.authenticate(
            route = null,
            response = unauthorizedResponse("expired-token"),
        )

        assertNull(result)
        assertEquals(listOf(AuthSignal.TransientFailure), emittedSignals)
    }

    @Test
    fun authenticate_keepsLocalIdentityOnTerminalRefreshFailure() {
        val emittedSignals = mutableListOf<AuthSignal>()
        val authenticator = SupabaseRefreshAuthenticator(
            serverBaseUrl = { "https://example.com" },
            currentAccessTokenProvider = { "expired-token" },
            refreshSession = {
                SessionRefreshResult.TerminalFailure(IllegalStateException("revoked"))
            },
            notifyAuthSignal = { emittedSignals += it },
        )

        val result = authenticator.authenticate(
            route = null,
            response = unauthorizedResponse("expired-token"),
        )

        assertNull(result)
        assertEquals(listOf(AuthSignal.ReauthenticationRequired), emittedSignals)
    }

    @Test
    fun authenticate_retriesWithLatestInMemoryTokenBeforeRefresh() {
        val authenticator = SupabaseRefreshAuthenticator(
            serverBaseUrl = { "https://example.com" },
            currentAccessTokenProvider = { "newer-token" },
            refreshSession = { error("refresh should not run") },
        )

        val result = authenticator.authenticate(
            route = null,
            response = unauthorizedResponse("older-token"),
        )

        assertEquals("Bearer newer-token", result?.header("Authorization"))
    }

    @Test
    fun authenticate_doesNotRefreshExternalRequests() {
        val authenticator = SupabaseRefreshAuthenticator(
            serverBaseUrl = { "https://api.yamamaps.com" },
            currentAccessTokenProvider = { error("must not read token") },
            refreshSession = { error("must not refresh") },
        )
        assertNull(authenticator.authenticate(null, unauthorizedResponse("external-token")))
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
