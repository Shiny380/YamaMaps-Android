package com.dmcdev.yama.subscriptions

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

class EntitlementsStore(
    private val fetchCurrentUserEntitlements: suspend () -> UserEntitlements,
    private val cacheStore: EntitlementsCacheStore? = null,
    private val refreshIntervalMs: Long = 300_000L,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    var current: UserEntitlements = UserEntitlements.Free
        private set

    var isLoading: Boolean = false
        private set

    var lastErrorMessage: String? = null
        private set

    var lastFetchedAt: Long? = null
        private set

    private val refreshMutex = Mutex()
    private val generation = AtomicLong(0L)
    private var activeUserId: String? = null

    constructor(
        repository: EntitlementsRepository,
        cacheStore: EntitlementsCacheStore? = null,
        refreshIntervalMs: Long = 300_000L,
        now: () -> Long = { System.currentTimeMillis() },
    ) : this(
        fetchCurrentUserEntitlements = repository::fetchCurrentUserEntitlements,
        cacheStore = cacheStore,
        refreshIntervalMs = refreshIntervalMs,
        now = now,
    )

    suspend fun refresh(): Boolean = refreshMutex.withLock {
        refreshLocked()
    }

    suspend fun refreshIfNeeded(): Boolean = refreshMutex.withLock {
        if (!shouldRefresh()) return@withLock false
        refreshLocked()
    }

    suspend fun restoreCachedEntitlements(userId: String) = refreshMutex.withLock {
        generation.incrementAndGet()
        activeUserId = normalizedEntitlementUserIdOrNull(userId)
        current = activeUserId?.let { cacheStore?.load(it, Instant.ofEpochMilli(now())) }
            ?: UserEntitlements.Free
        isLoading = false
        lastErrorMessage = null
        lastFetchedAt = null
    }

    fun clear() {
        generation.incrementAndGet()
        activeUserId = null
        current = UserEntitlements.Free
        isLoading = false
        lastErrorMessage = null
        lastFetchedAt = null
    }

    /** Returns false when verification belongs to no longer-active user. */
    suspend fun applyVerifiedEntitlements(
        userId: String,
        entitlements: UserEntitlements,
    ): Boolean = refreshMutex.withLock {
        val normalizedUserId = normalizedEntitlementUserIdOrNull(userId) ?: return@withLock false
        if (normalizedUserId != activeUserId) return@withLock false

        val normalizedEntitlements = entitlements
            .takeIf { it.hasActivePro(Instant.ofEpochMilli(now())) }
            ?: UserEntitlements.Free
        current = normalizedEntitlements
        lastErrorMessage = null
        lastFetchedAt = now()
        persist(normalizedEntitlements, normalizedUserId)
        true
    }

    private suspend fun refreshLocked(): Boolean {
        val requestGeneration = generation.get()
        val requestUserId = activeUserId
        isLoading = true
        lastErrorMessage = null
        return try {
            val next = fetchCurrentUserEntitlements()
                .takeIf { it.hasActivePro(Instant.ofEpochMilli(now())) }
                ?: UserEntitlements.Free
            if (generation.get() != requestGeneration) return false

            val didChange = current != next
            current = next
            val fetchedAt = now()
            lastFetchedAt = fetchedAt
            persist(next, requestUserId)
            didChange
        } catch (error: Exception) {
            if (generation.get() == requestGeneration) {
                lastErrorMessage = resolveEntitlementsErrorMessage(error)
            }
            false
        } finally {
            if (generation.get() == requestGeneration) {
                isLoading = false
            }
        }
    }

    private suspend fun persist(
        entitlements: UserEntitlements,
        userId: String?,
    ) {
        val resolvedUserId = userId ?: return
        try {
            cacheStore?.save(entitlements, resolvedUserId)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            Log.w("EntitlementsStore", "Failed to cache entitlements.", error)
        }
    }

    private fun shouldRefresh(): Boolean {
        val lastFetchedAt = lastFetchedAt ?: return true
        return now() - lastFetchedAt >= refreshIntervalMs
    }
}

internal fun resolveEntitlementsErrorMessage(error: Throwable): String {
    val message = error.message?.trim().orEmpty()
    return if (message.isEmpty()) "Unable to load entitlements." else message
}
