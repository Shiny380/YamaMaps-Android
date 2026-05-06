package com.dmcdev.yama.auth

import android.util.Log
import com.dmcdev.yama.utils.getAuthPasswordlessStartURL
import com.dmcdev.yama.utils.getAuthPasswordlessVerifyURL
import com.dmcdev.yama.utils.getAuthSignOutURL
import com.dmcdev.yama.utils.getAuthThirdPartySignInUpURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"

private val authClient = OkHttpClient()

data class PasswordlessVerifyResult(
    val user: User,
    val tokens: SessionTokens
)

data class ThirdPartyVerifyResult(
    val user: User,
    val tokens: SessionTokens
)

private val sessionAwareAuthClient = OkHttpClient.Builder()
    .addInterceptor(SuperTokensAuthInterceptor())
    .authenticator(SuperTokensRefreshAuthenticator())
    .build()

suspend fun requestPasswordlessEmailOtp(email: String): OtpChallenge = withContext(Dispatchers.IO) {
    val payload = JSONObject().apply {
        put("email", email)
    }

    val request = Request.Builder()
        .url(getAuthPasswordlessStartURL())
        .header(ST_AUTH_MODE_HEADER, ST_AUTH_MODE_HEADER_VALUE)
        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
        .build()

    authClient.newCall(request).execute().use { response ->
        val responseBody = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            throw Exception("OTP start failed with code: ${response.code}")
        }

        val responseJson = JSONObject(responseBody)
        val deviceId = responseJson.optString("deviceId")
            .ifBlank { responseJson.optString("challengeId") }
            .ifBlank { responseJson.optString("flowId") }
        val preAuthSessionId = responseJson.optString("preAuthSessionId")
            .ifBlank { responseJson.optString("flowId") }
            .ifBlank { responseJson.optString("challengeId") }

        if (deviceId.isBlank() || preAuthSessionId.isBlank()) {
            throw Exception("OTP start response missing challenge identifier")
        }

        OtpChallenge(
            deviceId = deviceId,
            preAuthSessionId = preAuthSessionId,
            email = email
        )
    }
}

suspend fun verifyPasswordlessEmailOtp(
    email: String,
    otpCode: String,
    challenge: OtpChallenge
): PasswordlessVerifyResult = withContext(Dispatchers.IO) {
    val payload = JSONObject().apply {
        put("email", email)
        put("otp", otpCode)
        put("code", otpCode)
        put("deviceId", challenge.deviceId)
        put("preAuthSessionId", challenge.preAuthSessionId)
        put("userInputCode", otpCode)
    }

    val request = Request.Builder()
        .url(getAuthPasswordlessVerifyURL())
        .header(ST_AUTH_MODE_HEADER, ST_AUTH_MODE_HEADER_VALUE)
        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
        .build()

    authClient.newCall(request).execute().use { response ->
        val responseBody = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            throw Exception("OTP verification failed with code: ${response.code}")
        }

        val tokens = extractSessionTokens(response.headers)
            ?: throw Exception("Verification response missing st-access-token header")

        val user = parseUserFromAuthResponse(responseBody, fallbackEmail = email)

        Log.d("Auth", "Passwordless auth success for ${user.email}")
        PasswordlessVerifyResult(user = user, tokens = tokens)
    }
}

suspend fun signInWithGoogleIdToken(idToken: String): ThirdPartyVerifyResult =
    withContext(Dispatchers.IO) {
        val payload = buildGoogleThirdPartySignInPayload(idToken)
        Log.d(
            "Auth",
            "Posting Google token to ${getAuthThirdPartySignInUpURL()}. tokenLength=${idToken.length}"
        )
        val request = Request.Builder()
            .url(getAuthThirdPartySignInUpURL())
            .header(ST_AUTH_MODE_HEADER, ST_AUTH_MODE_HEADER_VALUE)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
            .build()

        authClient.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                Log.e(
                    "Auth",
                    "Google sign-in backend failure. code=${response.code}, body=$responseBody"
                )
                throw Exception("Google sign-in failed with code: ${response.code}")
            }

            val tokens = extractSessionTokens(response.headers)
                ?: throw Exception("Google sign-in response missing st-access-token header")
            val user = parseUserFromAuthResponse(responseBody)

            Log.d(
                "Auth",
                "Google auth success for ${user.email}. accessToken=${tokens.accessToken.length} chars refreshToken=${tokens.refreshToken?.length ?: 0} chars"
            )
            ThirdPartyVerifyResult(user = user, tokens = tokens)
        }
    }

suspend fun signOutFromBackend() = withContext(Dispatchers.IO) {
    try {
        val request = Request.Builder()
            .url(getAuthSignOutURL())
            .header(ST_AUTH_MODE_HEADER, ST_AUTH_MODE_HEADER_VALUE)
            .post("{}".toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
            .build()

        sessionAwareAuthClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.w("Auth", "Sign-out failed with code ${response.code}")
            }
        }
    } catch (e: Exception) {
        Log.w("Auth", "Sign-out request failed", e)
    } finally {
        UserManager.signOut()
    }
}

internal fun buildGoogleThirdPartySignInPayload(idToken: String): JSONObject {
    return JSONObject().apply {
        put("thirdPartyId", "google")
        put(
            "oAuthTokens",
            JSONObject().apply {
                put("id_token", idToken)
            }
        )
    }
}

internal fun parseUserFromAuthResponse(
    responseBody: String,
    fallbackEmail: String? = null
): User {
    val responseJson = JSONObject(responseBody)
    val userJson = responseJson.optJSONObject("user")
    val resolvedEmail = userJson?.optString("email")?.ifBlank { fallbackEmail } ?: fallbackEmail
    return User(
        id = userJson?.optString("id").orEmpty().ifBlank { resolvedEmail.orEmpty() },
        displayName = userJson?.optString("displayName")?.ifBlank { null },
        email = resolvedEmail
    )
}
