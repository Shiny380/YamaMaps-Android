package com.dmcdev.yama.subscriptions

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class GoogleBillingClientAdapter(
    context: Context,
) : GoogleBillingClient {
    private val updates = MutableSharedFlow<GooglePurchaseUpdate>(extraBufferCapacity = 16)
    private val productDetailsByOfferToken = mutableMapOf<String, ProductDetails>()
    private var configuredProductId: String? = null
    private val billingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(PurchasesUpdatedListener(::onPurchasesUpdated))
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    override val purchaseUpdates: Flow<GooglePurchaseUpdate> = updates.asSharedFlow()

    override suspend fun connect(): GoogleBillingResult {
        if (billingClient.isReady) return GoogleBillingResult.Success

        return suspendCancellableCoroutine { continuation ->
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (!continuation.isActive) return
                    continuation.resume(result.toGoogleBillingResult())
                }

                override fun onBillingServiceDisconnected() = Unit
            })
        }
    }

    override suspend fun loadProduct(
        configuration: GoogleSubscriptionConfiguration,
    ): GoogleSubscriptionProductResult {
        if (!configuration.isConfigured) {
            return GoogleSubscriptionProductResult.Unavailable(
                "Subscriptions are not configured yet."
            )
        }
        val connection = connect()
        if (connection is GoogleBillingResult.Failure) {
            return GoogleSubscriptionProductResult.Failure(
                message = connection.message,
                retryable = connection.retryable,
            )
        }

        configuredProductId = configuration.productId
        productDetailsByOfferToken.clear()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(configuration.productId)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                )
            )
            .build()

        return suspendCancellableCoroutine { continuation ->
            billingClient.queryProductDetailsAsync(params) { result, queryResult ->
                if (!continuation.isActive) return@queryProductDetailsAsync
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    continuation.resume(
                        GoogleSubscriptionProductResult.Failure(
                            message = result.debugMessage.ifBlank {
                                "Unable to load subscription options."
                            },
                            retryable = true,
                        )
                    )
                    return@queryProductDetailsAsync
                }

                val productDetails = queryResult.productDetailsList
                    .firstOrNull { it.productId == configuration.productId }
                if (productDetails == null) {
                    continuation.resume(
                        GoogleSubscriptionProductResult.Unavailable(
                            "Subscription is currently unavailable."
                        )
                    )
                    return@queryProductDetailsAsync
                }

                val matchingOffers = productDetails.subscriptionOfferDetails
                    .orEmpty()
                    .filter {
                        matchesGoogleSubscriptionOffer(
                            basePlanId = it.basePlanId,
                            offerId = it.offerId,
                            configuration = configuration,
                        )
                    }
                val offer = matchingOffers.singleOrNull()
                if (offer == null) {
                    val message = if (
                        configuration.basePlanId.isBlank() && matchingOffers.size > 1
                    ) {
                        "Multiple subscription base plans are available. Configure one to continue."
                    } else {
                        "Subscription offer is currently unavailable."
                    }
                    continuation.resume(GoogleSubscriptionProductResult.Unavailable(message))
                    return@queryProductDetailsAsync
                }

                val product = GoogleSubscriptionProduct(
                    productId = productDetails.productId,
                    basePlanId = offer.basePlanId,
                    offerId = offer.offerId,
                    offerToken = offer.offerToken,
                    displayName = productDetails.title,
                    description = productDetails.description,
                    pricingPhases = offer.pricingPhases.pricingPhaseList.map { phase ->
                        GoogleSubscriptionPricingPhase(
                            formattedPrice = phase.formattedPrice,
                            priceAmountMicros = phase.priceAmountMicros,
                            billingPeriod = phase.billingPeriod,
                            billingCycleCount = phase.billingCycleCount,
                            recursIndefinitely = phase.recurrenceMode ==
                                    ProductDetails.RecurrenceMode.INFINITE_RECURRING,
                        )
                    },
                )
                productDetailsByOfferToken[product.offerToken] = productDetails
                continuation.resume(GoogleSubscriptionProductResult.Available(product))
            }
        }
    }

    override suspend fun queryOwnedSubscriptions(
        configuration: GoogleSubscriptionConfiguration,
    ): GoogleOwnedSubscriptionsResult {
        if (!configuration.isConfigured) {
            return GoogleOwnedSubscriptionsResult.Failure(
                "Subscriptions are not configured yet.",
                retryable = false,
            )
        }
        val connection = connect()
        if (connection is GoogleBillingResult.Failure) {
            return GoogleOwnedSubscriptionsResult.Failure(connection.message, connection.retryable)
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        return suspendCancellableCoroutine { continuation ->
            billingClient.queryPurchasesAsync(params) { result, purchases ->
                if (!continuation.isActive) return@queryPurchasesAsync
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    continuation.resume(
                        GoogleOwnedSubscriptionsResult.Failure(
                            result.debugMessage.ifBlank { "Unable to restore subscriptions." },
                            retryable = true,
                        )
                    )
                    return@queryPurchasesAsync
                }
                continuation.resume(
                    GoogleOwnedSubscriptionsResult.Available(
                        purchases
                            .asSequence()
                            .filter { purchase ->
                                purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                                        configuration.productId in purchase.products
                            }
                            .map { it.purchaseToken.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                            .toList()
                    )
                )
            }
        }
    }

    override fun launchPurchase(
        activity: Activity,
        product: GoogleSubscriptionProduct,
        obfuscatedAccountId: String,
    ): GoogleBillingResult {
        val productDetails = productDetailsByOfferToken[product.offerToken]
            ?: return GoogleBillingResult.Failure(
                message = "Subscription details expired. Please reload and try again.",
                retryable = true,
            )
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(productDetails)
                        .setOfferToken(product.offerToken)
                        .build()
                )
            )
            .setObfuscatedAccountId(obfuscatedAccountId)
            .setIsOfferPersonalized(false)
            .build()
        return billingClient.launchBillingFlow(activity, params).toGoogleBillingResult()
    }

    override fun close() {
        productDetailsByOfferToken.clear()
        billingClient.endConnection()
    }

    private fun onPurchasesUpdated(
        result: BillingResult,
        purchases: List<Purchase>?,
    ) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases.orEmpty()
                .forEach(::emitPurchaseUpdate)

            BillingClient.BillingResponseCode.USER_CANCELED -> {
                updates.tryEmit(GooglePurchaseUpdate.Cancelled)
            }

            else -> updates.tryEmit(
                GooglePurchaseUpdate.Failure(
                    message = result.debugMessage.ifBlank { "Purchase could not be completed." },
                    retryable = true,
                )
            )
        }
    }

    private fun emitPurchaseUpdate(purchase: Purchase) {
        val expectedProductId = configuredProductId ?: return
        if (!isConfiguredGoogleSubscriptionPurchase(
                productIds = purchase.products,
                productId = expectedProductId,
            )
        ) return

        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                purchase.purchaseToken
                    .trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { updates.tryEmit(GooglePurchaseUpdate.Purchased(it)) }
                    ?: updates.tryEmit(
                        GooglePurchaseUpdate.Failure(
                            message = "Google Play returned an invalid purchase.",
                            retryable = true,
                        )
                    )
            }

            Purchase.PurchaseState.PENDING -> updates.tryEmit(GooglePurchaseUpdate.Pending)
        }
    }

    private fun BillingResult.toGoogleBillingResult(): GoogleBillingResult {
        return if (responseCode == BillingClient.BillingResponseCode.OK) {
            GoogleBillingResult.Success
        } else {
            GoogleBillingResult.Failure(
                message = debugMessage.ifBlank { "Google Play is unavailable." },
                retryable = responseCode != BillingClient.BillingResponseCode.DEVELOPER_ERROR &&
                        responseCode != BillingClient.BillingResponseCode.FEATURE_NOT_SUPPORTED,
            )
        }
    }
}
