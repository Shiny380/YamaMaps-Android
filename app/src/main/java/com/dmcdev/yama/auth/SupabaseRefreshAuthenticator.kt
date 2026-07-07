package com.dmcdev.yama.auth

import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

private const val AUTH_TAG = "SupabaseRefresh"

class SupabaseRefreshAuthenticator(
    private val currentAccessTokenProvider: () -> String? = { SupabaseAuthRepository.currentAccessToken() },
    private val refreshSession: suspend () -> SessionRefreshResult = {
        SupabaseAuthRepository.refreshCurrentSession()
    },
    private val clearLocalSession: suspend (Boolean) -> Unit = { notifyUnauthorized ->
        SupabaseAuthRepository.clearLocalSession(notifyUnauthorized)
    },
) : Authenticator {
    private val refreshLock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 2) {
            return null
        }

        synchronized(refreshLock) {
            val latestAccessToken = currentAccessTokenProvider()
            val requestAuthHeader = response.request.header("Authorization")
            if (!latestAccessToken.isNullOrBlank() && requestAuthHeader != "Bearer $latestAccessToken") {
                authLogDebug(AUTH_TAG, "Retrying request with newer in-memory access token")
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $latestAccessToken")
                    .build()
            }

            return when (val refreshResult = runBlocking { refreshSession() }) {
                is SessionRefreshResult.Success -> {
                    authLogDebug(AUTH_TAG, "Refresh succeeded; retrying request")
                    response.request.newBuilder()
                        .header("Authorization", "Bearer ${refreshResult.accessToken}")
                        .build()
                }

                is SessionRefreshResult.TransientFailure -> {
                    authLogWarn(
                        AUTH_TAG,
                        "Refresh failed transiently; keeping local session",
                        refreshResult.cause,
                    )
                    null
                }

                is SessionRefreshResult.TerminalFailure -> {
                    authLogWarn(
                        AUTH_TAG,
                        "Refresh failed terminally; clearing local session",
                        refreshResult.cause,
                    )
                    runBlocking {
                        clearLocalSession(true)
                    }
                    null
                }
            }
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var priorResponse = response.priorResponse
        while (priorResponse != null) {
            count++
            priorResponse = priorResponse.priorResponse
        }
        return count
    }
}
