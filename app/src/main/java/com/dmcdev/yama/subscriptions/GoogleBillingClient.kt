package com.dmcdev.yama.subscriptions

import android.app.Activity
import kotlinx.coroutines.flow.Flow

data class GoogleSubscriptionPricingPhase(
    val formattedPrice: String,
    val priceAmountMicros: Long,
    val billingPeriod: String,
    val billingCycleCount: Int,
    val recursIndefinitely: Boolean,
)

data class GoogleSubscriptionProduct(
    val productId: String,
    val basePlanId: String,
    val offerId: String?,
    val offerToken: String,
    val displayName: String,
    val description: String,
    val pricingPhases: List<GoogleSubscriptionPricingPhase>,
)

internal fun formatGoogleSubscriptionPricingTerms(
    phases: List<GoogleSubscriptionPricingPhase>,
): List<String> = phases.mapIndexed { index, phase ->
    val period = formatGoogleBillingPeriod(phase.billingPeriod)
    val price = phase.formattedPrice.ifBlank { "Google Play price" }
    when {
        phase.recursIndefinitely -> {
            val prefix = if (index == 0) "" else "Then "
            "$prefix$price every $period"
        }

        phase.priceAmountMicros == 0L -> {
            if (phase.billingCycleCount <= 1) {
                "Free for $period"
            } else {
                "Free for ${phase.billingCycleCount} billing cycles of $period"
            }
        }

        else -> {
            if (phase.billingCycleCount <= 1) {
                "$price for $period"
            } else {
                "$price every $period for ${phase.billingCycleCount} billing cycles"
            }
        }
    }
}

private fun formatGoogleBillingPeriod(period: String): String {
    val match = Regex("^P(?:(\\d+)Y)?(?:(\\d+)M)?(?:(\\d+)W)?(?:(\\d+)D)?$").matchEntire(period)
        ?: return "billing period"
    val parts = listOf(
        match.groupValues[1] to "year",
        match.groupValues[2] to "month",
        match.groupValues[3] to "week",
        match.groupValues[4] to "day",
    ).mapNotNull { (value, unit) ->
        value.toIntOrNull()?.takeIf { it > 0 }?.let { "$it $unit${if (it == 1) "" else "s"}" }
    }
    return parts.joinToString(" ").ifBlank { "billing period" }
}

sealed interface GoogleBillingResult {
    data object Success : GoogleBillingResult
    data class Failure(val message: String, val retryable: Boolean) : GoogleBillingResult
}

sealed interface GoogleSubscriptionProductResult {
    data class Available(val product: GoogleSubscriptionProduct) : GoogleSubscriptionProductResult
    data class Unavailable(val message: String) : GoogleSubscriptionProductResult
    data class Failure(val message: String, val retryable: Boolean) :
        GoogleSubscriptionProductResult
}

sealed interface GoogleOwnedSubscriptionsResult {
    data class Available(val purchaseTokens: List<String>) : GoogleOwnedSubscriptionsResult
    data class Failure(val message: String, val retryable: Boolean) : GoogleOwnedSubscriptionsResult
}

sealed interface GooglePurchaseUpdate {
    data class Purchased(val purchaseToken: String) : GooglePurchaseUpdate
    data object Pending : GooglePurchaseUpdate
    data object Cancelled : GooglePurchaseUpdate
    data class Failure(val message: String, val retryable: Boolean) : GooglePurchaseUpdate
}

interface GoogleBillingClient {
    val purchaseUpdates: Flow<GooglePurchaseUpdate>

    suspend fun connect(): GoogleBillingResult

    suspend fun loadProduct(
        configuration: GoogleSubscriptionConfiguration,
    ): GoogleSubscriptionProductResult

    suspend fun queryOwnedSubscriptions(
        configuration: GoogleSubscriptionConfiguration,
    ): GoogleOwnedSubscriptionsResult

    fun launchPurchase(
        activity: Activity,
        product: GoogleSubscriptionProduct,
        obfuscatedAccountId: String,
    ): GoogleBillingResult

    fun close()
}
