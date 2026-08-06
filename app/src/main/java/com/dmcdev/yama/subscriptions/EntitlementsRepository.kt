package com.dmcdev.yama.subscriptions

import com.dmcdev.yama.utils.getEntitlementsURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

class EntitlementsRepository(
    private val httpClient: OkHttpClient,
    private val entitlementsUrl: () -> String = ::getEntitlementsURL,
) {
    suspend fun fetchCurrentUserEntitlements(): UserEntitlements = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(entitlementsUrl())
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Failed to fetch entitlements: ${response.code}")
            }
            parseUserEntitlementsPayload(response.body.string())
        }
    }
}

internal fun parseUserEntitlementsPayload(payload: String): UserEntitlements {
    val trimmed = payload.trim()
    if (trimmed.isEmpty() || trimmed == "null") {
        return UserEntitlements.Free
    }

    val row = JSONObject(trimmed)
    return UserEntitlements(
        isPro = row.optBoolean("is_pro", false),
        expiresAt = parseInstantOrNull(
            if (row.isNull("expires_at")) null else row.optString("expires_at")
        ),
        productId = normalizedProductIdOrNull(
            if (row.isNull("product_id")) null else row.optString("product_id")
        ),
    )
}
