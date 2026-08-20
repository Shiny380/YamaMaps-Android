package com.dmcdev.yama.subscriptions

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

sealed interface GoogleSubscriptionPurchaseState {
    data object Idle : GoogleSubscriptionPurchaseState
    data object LoadingProduct : GoogleSubscriptionPurchaseState
    data class Ready(val product: GoogleSubscriptionProduct) : GoogleSubscriptionPurchaseState
    data object Purchasing : GoogleSubscriptionPurchaseState
    data object PendingApproval : GoogleSubscriptionPurchaseState
    data object VerifyingPurchase : GoogleSubscriptionPurchaseState
    data object Restoring : GoogleSubscriptionPurchaseState
    data object AlreadyPro : GoogleSubscriptionPurchaseState
    data class Unavailable(val message: String) : GoogleSubscriptionPurchaseState
    data class Failed(val message: String, val canRetry: Boolean) : GoogleSubscriptionPurchaseState
}

sealed interface GooglePurchaseVerificationResult {
    data object ConfirmedPro : GooglePurchaseVerificationResult
    data object ConfirmedFree : GooglePurchaseVerificationResult
    data class Pending(val message: String) : GooglePurchaseVerificationResult
    data class Failed(val message: String, val canRetry: Boolean) : GooglePurchaseVerificationResult
}

fun interface GooglePurchasedTokenHandler {
    suspend fun handle(purchaseToken: String): GooglePurchaseVerificationResult

    suspend fun retryPendingSyncs(): GooglePurchaseVerificationResult? = null

    suspend fun forceSync(purchaseToken: String): GooglePurchaseVerificationResult =
        handle(purchaseToken)
}

class GoogleSubscriptionCoordinator(
    private val configuration: GoogleSubscriptionConfiguration,
    private val userId: String,
    private val billingClient: GoogleBillingClient,
    private val scope: CoroutineScope,
    private val purchasedTokenHandler: GooglePurchasedTokenHandler,
) {
    private val mutableState = MutableStateFlow<GoogleSubscriptionPurchaseState>(
        GoogleSubscriptionPurchaseState.Idle
    )
    private var updatesJob: Job? = null
    private var retryJob: Job? = null
    private var isPaywallOpen = false
    private val handledPurchaseTokens = mutableSetOf<String>()

    val state: StateFlow<GoogleSubscriptionPurchaseState> = mutableState.asStateFlow()

    val isBillingOperationInProgress: Boolean
        get() = shouldKeepGoogleBillingClientActive(mutableState.value)

    fun start() {
        if (updatesJob != null) return
        updatesJob = scope.launch {
            billingClient.purchaseUpdates.collect(::handlePurchaseUpdate)
        }
        retryJob = scope.launch {
            while (isActive) {
                purchasedTokenHandler.retryPendingSyncs()?.let(::applyVerificationResult)
                delay(30.seconds)
            }
        }
    }

    fun pause() {
        updatesJob?.cancel()
        updatesJob = null
        retryJob?.cancel()
        retryJob = null
        handledPurchaseTokens.clear()
    }

    fun close() {
        pause()
        isPaywallOpen = false
        billingClient.close()
        mutableState.value = GoogleSubscriptionPurchaseState.Idle
    }

    suspend fun resumePaywall() {
        if (!isPaywallOpen) return
        when (mutableState.value) {
            GoogleSubscriptionPurchaseState.Idle,
            GoogleSubscriptionPurchaseState.LoadingProduct,
            is GoogleSubscriptionPurchaseState.Ready,
            is GoogleSubscriptionPurchaseState.Failed,
            is GoogleSubscriptionPurchaseState.Unavailable -> preparePaywall()

            GoogleSubscriptionPurchaseState.Purchasing,
            GoogleSubscriptionPurchaseState.PendingApproval,
            GoogleSubscriptionPurchaseState.VerifyingPurchase,
            GoogleSubscriptionPurchaseState.Restoring,
            GoogleSubscriptionPurchaseState.AlreadyPro -> Unit
        }
    }

    fun dismissPaywall() {
        isPaywallOpen = false
        if (!isBillingOperationInProgress) {
            mutableState.value = GoogleSubscriptionPurchaseState.Idle
        }
    }

    suspend fun preparePaywall() {
        isPaywallOpen = true
        when {
            !configuration.enabled -> {
                mutableState.value = GoogleSubscriptionPurchaseState.Unavailable(
                    "Subscriptions are disabled."
                )
                return
            }

            !configuration.isConfigured -> {
                mutableState.value = GoogleSubscriptionPurchaseState.Unavailable(
                    "Subscriptions are not configured yet."
                )
                return
            }
        }

        mutableState.value = GoogleSubscriptionPurchaseState.LoadingProduct
        when (val result = billingClient.loadProduct(configuration)) {
            is GoogleSubscriptionProductResult.Available -> {
                mutableState.value = GoogleSubscriptionPurchaseState.Ready(result.product)
            }

            is GoogleSubscriptionProductResult.Unavailable -> {
                mutableState.value = GoogleSubscriptionPurchaseState.Unavailable(result.message)
            }

            is GoogleSubscriptionProductResult.Failure -> {
                mutableState.value = GoogleSubscriptionPurchaseState.Failed(
                    result.message,
                    result.retryable,
                )
            }
        }
    }

    suspend fun retryPendingSyncs(): Boolean {
        val result = purchasedTokenHandler.retryPendingSyncs() ?: return false
        applyVerificationResult(result)
        return true
    }

    suspend fun restore() {
        if (!configuration.enabled || !configuration.isConfigured) {
            preparePaywall()
            return
        }
        mutableState.value = GoogleSubscriptionPurchaseState.Restoring
        when (val result = billingClient.queryOwnedSubscriptions(configuration)) {
            is GoogleOwnedSubscriptionsResult.Failure -> {
                mutableState.value = GoogleSubscriptionPurchaseState.Failed(
                    result.message,
                    result.retryable,
                )
            }

            is GoogleOwnedSubscriptionsResult.Available -> {
                var verification: GooglePurchaseVerificationResult? = null
                result.purchaseTokens.forEach { token ->
                    verification = purchasedTokenHandler.forceSync(token)
                }
                if (verification == null) {
                    preparePaywall()
                } else {
                    applyVerificationResult(verification)
                }
            }
        }
    }

    fun purchase(activity: Activity) {
        val product = (mutableState.value as? GoogleSubscriptionPurchaseState.Ready)?.product
            ?: return
        val obfuscatedAccountId = obfuscatedGoogleBillingAccountId(userId)
        if (obfuscatedAccountId == null) {
            mutableState.value = GoogleSubscriptionPurchaseState.Failed(
                "Your account cannot be linked to this purchase.",
                canRetry = false,
            )
            return
        }

        mutableState.value = GoogleSubscriptionPurchaseState.Purchasing
        when (val result = billingClient.launchPurchase(activity, product, obfuscatedAccountId)) {
            GoogleBillingResult.Success -> Unit
            is GoogleBillingResult.Failure -> {
                mutableState.value = GoogleSubscriptionPurchaseState.Failed(
                    result.message,
                    result.retryable,
                )
            }
        }
    }

    private suspend fun handlePurchaseUpdate(update: GooglePurchaseUpdate) {
        when (update) {
            is GooglePurchaseUpdate.Purchased -> {
                if (!handledPurchaseTokens.add(update.purchaseToken)) return
                mutableState.value = GoogleSubscriptionPurchaseState.VerifyingPurchase
                applyVerificationResult(purchasedTokenHandler.handle(update.purchaseToken))
            }

            GooglePurchaseUpdate.Pending -> {
                mutableState.value = GoogleSubscriptionPurchaseState.PendingApproval
            }

            GooglePurchaseUpdate.Cancelled -> preparePaywall()
            is GooglePurchaseUpdate.Failure -> {
                mutableState.value = GoogleSubscriptionPurchaseState.Failed(
                    update.message,
                    update.retryable,
                )
            }
        }
    }

    private fun applyVerificationResult(result: GooglePurchaseVerificationResult) {
        when (result) {
            GooglePurchaseVerificationResult.ConfirmedPro -> {
                mutableState.value = GoogleSubscriptionPurchaseState.AlreadyPro
            }

            GooglePurchaseVerificationResult.ConfirmedFree -> {
                mutableState.value = GoogleSubscriptionPurchaseState.Failed(
                    "Purchase verification did not grant Pro access.",
                    canRetry = true,
                )
            }

            is GooglePurchaseVerificationResult.Pending -> {
                mutableState.value =
                    GoogleSubscriptionPurchaseState.Failed(result.message, canRetry = true)
            }

            is GooglePurchaseVerificationResult.Failed -> {
                mutableState.value = GoogleSubscriptionPurchaseState.Failed(
                    result.message,
                    result.canRetry,
                )
            }
        }
    }
}

internal fun shouldKeepGoogleBillingClientActive(
    state: GoogleSubscriptionPurchaseState,
): Boolean = state is GoogleSubscriptionPurchaseState.Purchasing ||
        state is GoogleSubscriptionPurchaseState.VerifyingPurchase ||
        state is GoogleSubscriptionPurchaseState.Restoring
