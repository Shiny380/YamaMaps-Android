package com.dmcdev.yama.subscriptions

import com.dmcdev.yama.utils.getEntitlementsURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.time.Instant

class EntitlementsRepository(
    private val httpClient: OkHttpClient,
    private val entitlementsUrl: () -> String = ::getEntitlementsURL,
    private val now: () -> Instant = Instant::now,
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
                .takeIf { it.hasActivePro(now()) }
                ?: UserEntitlements.Free
        }
    }
}

internal fun parseUserEntitlementsPayload(payload: String): UserEntitlements {
    val trimmed = payload.trim()
    if (trimmed.isEmpty() || trimmed == "null") {
        return UserEntitlements.Free
    }

    val row = JSONObject(trimmed)
    val isPro = row.opt("is_pro") as? Boolean ?: return UserEntitlements.Free
    if (!isPro) return UserEntitlements.Free
    return UserEntitlements(
        isPro = true,
        expiresAt = parseInstantOrNull(
            if (row.isNull("expires_at")) null else row.optString("expires_at")
        ),
        productId = normalizedProductIdOrNull(
            if (row.isNull("product_id")) null else row.optString("product_id")
        ),
    )
}
