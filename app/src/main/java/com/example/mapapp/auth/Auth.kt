package com.example.mapapp.auth

import android.util.Log
import com.example.mapapp.utils.getAuthPasswordlessStartURL
import com.example.mapapp.utils.getAuthPasswordlessVerifyURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"

private val authClient = OkHttpClient()

suspend fun requestPasswordlessEmailOtp(email: String): OtpChallenge = withContext(Dispatchers.IO) {
    val payload = JSONObject().apply {
        put("email", email)
    }

    val request = Request.Builder()
        .url(getAuthPasswordlessStartURL())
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
): User = withContext(Dispatchers.IO) {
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
        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
        .build()

    authClient.newCall(request).execute().use { response ->
        val responseBody = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            throw Exception("OTP verification failed with code: ${response.code}")
        }

        val responseJson = JSONObject(responseBody)
        val jwt = responseJson.optString("token")
        if (jwt.isBlank()) {
            throw Exception("Verification response missing token")
        }

        val userJson = responseJson.optJSONObject("user")
        val user = User(
            id = userJson?.optString("id").orEmpty().ifBlank { email },
            displayName = userJson?.optString("displayName")?.ifBlank { null },
            email = userJson?.optString("email")?.ifBlank { email } ?: email,
            idToken = jwt
        )

        Log.d("Auth", "Passwordless auth success for ${user.email}")
        user
    }
}
