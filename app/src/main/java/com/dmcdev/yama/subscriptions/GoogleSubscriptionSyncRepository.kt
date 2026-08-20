package com.dmcdev.yama.subscriptions

import com.dmcdev.yama.utils.getGoogleSubscriptionSyncURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.time.Instant

sealed class GoogleSubscriptionSyncException(message: String) : IOException(message) {
    class InvalidRequest : GoogleSubscriptionSyncException("Purchase token is invalid.")
    class Unauthorized :
        GoogleSubscriptionSyncException("Sign in is required to verify this purchase.")

    class Forbidden : GoogleSubscriptionSyncException("This purchase could not be validated.")
    class AccountMismatch : GoogleSubscriptionSyncException(
        "This subscription is linked to another account. Contact support@yamamaps.com."
    )

    data class Server(val statusCode: Int) : GoogleSubscriptionSyncException(
        "Subscription verification is temporarily unavailable."
    )

    class InvalidResponse : GoogleSubscriptionSyncException(
        "Google purchase verification returned an invalid response."
    )
}

data class GoogleSubscriptionSyncResponse(
    val entitlements: UserEntitlements,
    val lastVerifiedAt: Instant?,
)

class GoogleSubscriptionSyncRepository(
    private val httpClient: OkHttpClient,
    private val syncUrl: () -> String = ::getGoogleSubscriptionSyncURL,
    private val now: () -> Instant = Instant::now,
) {
    suspend fun sync(purchaseToken: String): GoogleSubscriptionSyncResponse =
        withContext(Dispatchers.IO) {
            val normalizedToken = purchaseToken.trim()
            if (normalizedToken.isEmpty()) throw GoogleSubscriptionSyncException.InvalidRequest()
            val request = Request.Builder()
                .url(syncUrl())
                .post(
                    JSONObject().put("purchase_token", normalizedToken).toString()
                        .toRequestBody("application/json; charset=utf-8".toMediaType())
                )
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw errorFor(response.code)
                parseGoogleSubscriptionSyncResponse(response.body.string(), now())
            }
        }

    private fun errorFor(statusCode: Int): GoogleSubscriptionSyncException = when (statusCode) {
        400 -> GoogleSubscriptionSyncException.InvalidRequest()
        401 -> GoogleSubscriptionSyncException.Unauthorized()
        403 -> GoogleSubscriptionSyncException.Forbidden()
        409 -> GoogleSubscriptionSyncException.AccountMismatch()
        else -> GoogleSubscriptionSyncException.Server(statusCode)
    }
}

internal fun parseGoogleSubscriptionSyncResponse(
    payload: String,
    now: Instant,
): GoogleSubscriptionSyncResponse {
    val row = runCatching { JSONObject(payload) }.getOrElse {
        throw GoogleSubscriptionSyncException.InvalidResponse()
    }
    if (row.optString("provider") != "google" || row.optString("product_id") != "pro") {
        throw GoogleSubscriptionSyncException.InvalidResponse()
    }
    val isPro = row.opt("is_pro") as? Boolean
        ?: throw GoogleSubscriptionSyncException.InvalidResponse()
    val expiresAt =
        parseInstantOrNull(if (row.isNull("expires_at")) null else row.optString("expires_at"))
    if (isPro && (expiresAt == null || !expiresAt.isAfter(now))) {
        throw GoogleSubscriptionSyncException.InvalidResponse()
    }
    val lastVerifiedAt = parseInstantOrNull(
        if (row.isNull("last_verified_at")) null else row.optString("last_verified_at")
    )
    return GoogleSubscriptionSyncResponse(
        entitlements = if (isPro) {
            UserEntitlements(isPro = true, expiresAt = expiresAt, productId = "pro")
        } else {
            UserEntitlements.Free
        },
        lastVerifiedAt = lastVerifiedAt,
    )
}
