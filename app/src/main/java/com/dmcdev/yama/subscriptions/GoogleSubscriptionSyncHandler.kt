package com.dmcdev.yama.subscriptions

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

class GoogleSubscriptionSyncHandler(
    private val userId: String,
    private val repository: GoogleSubscriptionSyncRepository,
    private val entitlementsStore: EntitlementsStore,
    private val queueStore: GoogleSubscriptionQueueStore,
    private val now: () -> Instant = Instant::now,
    private val onEntitlementsChanged: () -> Unit = {},
) : GooglePurchasedTokenHandler {
    private val syncingTokenHashes = mutableSetOf<String>()
    private val syncingTokenHashesMutex = Mutex()

    override suspend fun handle(purchaseToken: String): GooglePurchaseVerificationResult {
        val pending = queueStore.enqueue(userId, purchaseToken) ?: return currentEntitlementResult()
        val lastFailure = pending.lastFailure
        if (lastFailure?.isRetryable() == false) {
            return GooglePurchaseVerificationResult.Failed(
                lastFailure.userMessage(),
                canRetry = false,
            )
        }
        return sync(pending)
    }

    override suspend fun retryPendingSyncs(): GooglePurchaseVerificationResult? =
        retryPendingSyncs(force = false)

    suspend fun retryPendingSyncs(force: Boolean): GooglePurchaseVerificationResult? {
        val currentTime = now()
        var lastResult: GooglePurchaseVerificationResult? = null
        queueStore.pendingFor(userId).forEach { pending ->
            if (pending.lastFailure?.isRetryable() != false &&
                (force || !pending.nextRetryAt.isAfter(currentTime))
            ) {
                lastResult = sync(pending)
            }
        }
        return lastResult
    }

    override suspend fun forceSync(purchaseToken: String): GooglePurchaseVerificationResult {
        val pending = queueStore.enqueue(userId, purchaseToken, force = true)
            ?: return GooglePurchaseVerificationResult.Failed(
                "Google Play returned an invalid purchase.",
                canRetry = true,
            )
        return sync(pending)
    }

    private suspend fun sync(pending: PendingGoogleSubscription): GooglePurchaseVerificationResult {
        val started = syncingTokenHashesMutex.withLock {
            syncingTokenHashes.add(pending.tokenHash)
        }
        if (!started) return GooglePurchaseVerificationResult.Pending("Purchase is pending verification.")
        return try {
            val response = repository.sync(pending.token)
            if (!entitlementsStore.applyVerifiedEntitlements(userId, response.entitlements)) {
                GooglePurchaseVerificationResult.Pending("Purchase is pending verification.")
            } else {
                queueStore.markSynced(pending)
                onEntitlementsChanged()
                if (response.entitlements.hasActivePro) {
                    GooglePurchaseVerificationResult.ConfirmedPro
                } else {
                    GooglePurchaseVerificationResult.ConfirmedFree
                }
            }
        } catch (error: GoogleSubscriptionSyncException) {
            recordFailure(pending, error.toFailureCategory(), error.message.orEmpty())
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            recordFailure(
                pending,
                GoogleSubscriptionFailureCategory.NETWORK,
                "Purchase is pending verification.",
            )
        } finally {
            syncingTokenHashesMutex.withLock {
                syncingTokenHashes.remove(pending.tokenHash)
            }
        }
    }

    private suspend fun recordFailure(
        pending: PendingGoogleSubscription,
        category: GoogleSubscriptionFailureCategory,
        message: String,
    ): GooglePurchaseVerificationResult {
        val updated = pending.copy(
            attemptCount = pending.attemptCount + 1,
            nextRetryAt = nextRetryAt(category, pending.attemptCount + 1, now()),
            lastFailure = category,
        )
        queueStore.recordFailure(updated)
        return if (category.isRetryable()) {
            GooglePurchaseVerificationResult.Pending("Purchase is pending verification.")
        } else {
            GooglePurchaseVerificationResult.Failed(message, canRetry = false)
        }
    }

    private fun currentEntitlementResult(): GooglePurchaseVerificationResult =
        if (entitlementsStore.current.hasActivePro) {
            GooglePurchaseVerificationResult.ConfirmedPro
        } else {
            GooglePurchaseVerificationResult.ConfirmedFree
        }
}

internal fun GoogleSubscriptionFailureCategory.isRetryable(): Boolean = when (this) {
    GoogleSubscriptionFailureCategory.INVALID_REQUEST,
    GoogleSubscriptionFailureCategory.FORBIDDEN,
    GoogleSubscriptionFailureCategory.ACCOUNT_MISMATCH,
    GoogleSubscriptionFailureCategory.INVALID_RESPONSE -> false

    GoogleSubscriptionFailureCategory.UNAUTHORIZED,
    GoogleSubscriptionFailureCategory.SERVER,
    GoogleSubscriptionFailureCategory.NETWORK -> true
}

internal fun GoogleSubscriptionSyncException.toFailureCategory(): GoogleSubscriptionFailureCategory =
    when (this) {
        is GoogleSubscriptionSyncException.InvalidRequest -> GoogleSubscriptionFailureCategory.INVALID_REQUEST
        is GoogleSubscriptionSyncException.Unauthorized -> GoogleSubscriptionFailureCategory.UNAUTHORIZED
        is GoogleSubscriptionSyncException.Forbidden -> GoogleSubscriptionFailureCategory.FORBIDDEN
        is GoogleSubscriptionSyncException.AccountMismatch -> GoogleSubscriptionFailureCategory.ACCOUNT_MISMATCH
        is GoogleSubscriptionSyncException.InvalidResponse -> GoogleSubscriptionFailureCategory.INVALID_RESPONSE
        is GoogleSubscriptionSyncException.Server -> GoogleSubscriptionFailureCategory.SERVER
    }

internal fun GoogleSubscriptionFailureCategory.userMessage(): String = when (this) {
    GoogleSubscriptionFailureCategory.ACCOUNT_MISMATCH ->
        "This subscription is linked to another account. Contact support@yamamaps.com."

    GoogleSubscriptionFailureCategory.FORBIDDEN -> "This purchase could not be validated."
    GoogleSubscriptionFailureCategory.INVALID_REQUEST,
    GoogleSubscriptionFailureCategory.INVALID_RESPONSE -> "Google Play returned an invalid purchase."

    GoogleSubscriptionFailureCategory.UNAUTHORIZED,
    GoogleSubscriptionFailureCategory.SERVER,
    GoogleSubscriptionFailureCategory.NETWORK -> "Purchase is pending verification."
}

internal fun nextRetryAt(
    category: GoogleSubscriptionFailureCategory,
    attemptCount: Int,
    now: Instant,
): Instant {
    if (!category.isRetryable()) return Instant.MAX
    val delays = listOf(30L, 120L, 600L, 3_600L, 21_600L)
    return now.plusSeconds(
        delays[(attemptCount - 1).coerceAtLeast(0).coerceAtMost(delays.lastIndex)]
    )
}
