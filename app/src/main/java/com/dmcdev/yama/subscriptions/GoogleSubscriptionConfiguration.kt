package com.dmcdev.yama.subscriptions

import com.dmcdev.yama.BuildConfig

data class GoogleSubscriptionConfiguration(
    val enabled: Boolean,
    val productId: String,
    val basePlanId: String,
    val offerId: String?,
) {
    val isConfigured: Boolean
        get() = enabled && productId.isNotBlank() && (offerId == null || basePlanId.isNotBlank())

    companion object {
        fun fromBuildConfig(): GoogleSubscriptionConfiguration = GoogleSubscriptionConfiguration(
            enabled = BuildConfig.SUBSCRIPTIONS_ENABLED,
            productId = BuildConfig.GOOGLE_PRO_PRODUCT_ID.trim(),
            basePlanId = BuildConfig.GOOGLE_PRO_BASE_PLAN_ID.trim(),
            offerId = BuildConfig.GOOGLE_PRO_OFFER_ID.trim().ifEmpty { null },
        )
    }
}

internal fun matchesGoogleSubscriptionOffer(
    basePlanId: String,
    offerId: String?,
    configuration: GoogleSubscriptionConfiguration,
): Boolean = when {
    configuration.basePlanId.isNotBlank() ->
        basePlanId == configuration.basePlanId && offerId == configuration.offerId

    else -> offerId == null
}

internal fun isConfiguredGoogleSubscriptionPurchase(
    productIds: Collection<String>,
    productId: String,
): Boolean = productId in productIds

internal fun obfuscatedGoogleBillingAccountId(userId: String): String? {
    val normalizedUserId = userId.trim()
    if (normalizedUserId.isEmpty()) return null

    return java.security.MessageDigest
        .getInstance("SHA-256")
        .digest(normalizedUserId.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
}
