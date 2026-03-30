package com.example.mapapp.auth

import android.util.Log
import com.example.mapapp.utils.getAuthSessionRefreshURL
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route

private const val AUTH_TAG = "SuperTokensRefresh"
private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"

class SuperTokensRefreshAuthenticator : Authenticator {
    private val refreshClient = OkHttpClient()
    private val refreshLock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 2) {
            return null
        }

        val refreshToken = UserManager.getRefreshToken()
        if (refreshToken.isNullOrBlank()) {
            UserManager.signOut()
            UserManager.notifyUnauthorized()
            return null
        }

        synchronized(refreshLock) {
            val latestAccessToken = UserManager.getAccessToken()
            val requestAuthHeader = response.request.header("Authorization")
            if (!latestAccessToken.isNullOrBlank() && requestAuthHeader != "Bearer $latestAccessToken") {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $latestAccessToken")
                    .header(ST_AUTH_MODE_HEADER, ST_AUTH_MODE_HEADER_VALUE)
                    .build()
            }

            val refreshedTokens = refreshSession(refreshToken)
            if (refreshedTokens == null) {
                UserManager.signOut()
                UserManager.notifyUnauthorized()
                return null
            }

            return response.request.newBuilder()
                .header("Authorization", "Bearer ${refreshedTokens.accessToken}")
                .header(ST_AUTH_MODE_HEADER, ST_AUTH_MODE_HEADER_VALUE)
                .build()
        }
    }

    private fun refreshSession(refreshToken: String): SessionTokens? {
        val request = Request.Builder()
            .url(getAuthSessionRefreshURL())
            .post("{}".toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
            .header(ST_AUTH_MODE_HEADER, ST_AUTH_MODE_HEADER_VALUE)
            .header("Authorization", "Bearer $refreshToken")
            .build()

        return refreshClient.newCall(request).execute().use { refreshResponse ->
            if (!refreshResponse.isSuccessful) {
                Log.w(AUTH_TAG, "Session refresh failed with code ${refreshResponse.code}")
                return@use null
            }

            val refreshedTokens = extractSessionTokens(
                headers = refreshResponse.headers,
                fallbackRefreshToken = refreshToken
            )

            if (refreshedTokens == null) {
                Log.w(AUTH_TAG, "Session refresh succeeded but no access token was returned")
                return@use null
            }

            UserManager.saveTokens(refreshedTokens)
            refreshedTokens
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
