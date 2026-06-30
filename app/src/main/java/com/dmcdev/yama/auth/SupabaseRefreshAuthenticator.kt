package com.dmcdev.yama.auth

import android.util.Log
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

private const val AUTH_TAG = "SupabaseRefresh"

class SupabaseRefreshAuthenticator : Authenticator {
    private val refreshLock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 2) {
            return null
        }

        synchronized(refreshLock) {
            val latestAccessToken = SupabaseAuthRepository.currentAccessToken()
            val requestAuthHeader = response.request.header("Authorization")
            if (!latestAccessToken.isNullOrBlank() && requestAuthHeader != "Bearer $latestAccessToken") {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $latestAccessToken")
                    .build()
            }

            val refreshedAccessToken = runBlocking {
                SupabaseAuthRepository.refreshCurrentSession()
            }
            if (refreshedAccessToken.isNullOrBlank()) {
                Log.w(AUTH_TAG, "Refresh failed; clearing local session")
                runBlocking {
                    SupabaseAuthRepository.clearLocalSession(notifyUnauthorized = true)
                }
                return null
            }

            return response.request.newBuilder()
                .header("Authorization", "Bearer $refreshedAccessToken")
                .build()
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
