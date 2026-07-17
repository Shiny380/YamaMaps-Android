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
    private val notifyAuthSignal: (AuthSignal) -> Unit = SupabaseAuthRepository::emitAuthSignal,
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
                    notifyAuthSignal(AuthSignal.SessionRecovered)
                    response.request.newBuilder()
                        .header("Authorization", "Bearer ${refreshResult.accessToken}")
                        .build()
                }

                is SessionRefreshResult.TransientFailure -> {
                    authLogWarn(
                        AUTH_TAG,
                        "Refresh failed transiently; keeping local identity",
                        refreshResult.cause,
                    )
                    notifyAuthSignal(AuthSignal.TransientFailure)
                    null
                }

                is SessionRefreshResult.TerminalFailure -> {
                    authLogWarn(
                        AUTH_TAG,
                        "Refresh failed terminally; keeping local identity and requiring reauth",
                        refreshResult.cause,
                    )
                    notifyAuthSignal(AuthSignal.ReauthenticationRequired)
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
