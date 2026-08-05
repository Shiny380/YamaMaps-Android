package com.dmcdev.yama.subscriptions

import com.dmcdev.yama.auth.SupabaseClientProvider
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import org.json.JSONArray
import org.json.JSONObject

class EntitlementsRepository(
    private val requireClient: () -> SupabaseClient = { SupabaseClientProvider.requireClient() },
) {
    suspend fun fetchCurrentUserEntitlements(): UserEntitlements {
        val result = requireClient().postgrest.rpc("get_my_entitlements")
        return parseUserEntitlementsPayload(result.data)
    }
}

internal fun parseUserEntitlementsPayload(payload: String): UserEntitlements {
    val trimmed = payload.trim()
    if (trimmed.isEmpty() || trimmed == "null") {
        return UserEntitlements.Free
    }

    val row = when {
        trimmed.startsWith("[") -> JSONArray(trimmed).optJSONObject(0)
        trimmed.startsWith("{") -> JSONObject(trimmed)
        else -> null
    } ?: return UserEntitlements.Free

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
