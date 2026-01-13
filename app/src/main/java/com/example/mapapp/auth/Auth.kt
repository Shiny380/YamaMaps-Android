package com.example.mapapp.auth

import android.util.Log
import com.example.mapapp.utils.getAuthURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

suspend fun authenticateWithServer(
    idToken: String,
    onSuccess: (String) -> Unit,
    onFailure: (Exception) -> Unit
) {
    withContext(Dispatchers.IO) {
        try {
            val client = OkHttpClient()
            val request = Request.Builder()
                .url(getAuthURL())
                .addHeader("Authorization", "Bearer $idToken")
                .post("".toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            Log.d("Auth", "PROVIDER TOKEN: $idToken")

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val responseBody = response.body?.string()
//                    Log.d("Auth", "Server response: $responseBody")
                    if (responseBody != null) {
                        val responseJson = JSONObject(responseBody)
                        if (responseJson.has("token")) {
                            val jwt = responseJson.getString("token")
                            Log.d("Auth", "Extracted JWT: $jwt")
                            onSuccess(jwt)
                        } else {
                            onFailure(Exception("Response body does not contain 'token' field."))
                        }
                    } else {
                        onFailure(Exception("Empty response body"))
                    }
                } else {
                    onFailure(Exception("Authentication failed with code: ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Log.e("Auth", "Error during authentication", e)
            onFailure(e)
        }
    }
}

