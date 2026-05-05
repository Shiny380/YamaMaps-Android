package com.dmcdev.yama.feedback
import com.dmcdev.yama.*
import com.dmcdev.yama.R
import com.dmcdev.yama.BuildConfig


import com.dmcdev.yama.utils.getFeedbackSubmitURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"

suspend fun submitFeedback(
    httpClient: OkHttpClient,
    userId: String,
    name: String?,
    email: String?,
    feedback: String,
) = withContext(Dispatchers.IO) {
    val payload = JSONObject().apply {
        put("userId", userId)
        put("name", name ?: JSONObject.NULL)
        put("email", email ?: JSONObject.NULL)
        put("feedback", feedback)
    }

    val request = Request.Builder()
        .url(getFeedbackSubmitURL())
        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
        .build()

    httpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
            val body = response.body?.string().orEmpty()
            val suffix = if (body.isBlank()) "" else ": $body"
            throw Exception("Feedback submit failed with code ${response.code}$suffix")
        }
    }
}
