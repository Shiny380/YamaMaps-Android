package com.dmcdev.yama.subscriptions

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

class EntitlementsStore(
    private val fetchCurrentUserEntitlements: suspend () -> UserEntitlements,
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

    constructor(
        repository: EntitlementsRepository,
        refreshIntervalMs: Long = 300_000L,
        now: () -> Long = { System.currentTimeMillis() },
    ) : this(
        fetchCurrentUserEntitlements = repository::fetchCurrentUserEntitlements,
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

    fun clear() {
        generation.incrementAndGet()
        current = UserEntitlements.Free
        isLoading = false
        lastErrorMessage = null
        lastFetchedAt = null
    }

    private suspend fun refreshLocked(): Boolean {
        val requestGeneration = generation.get()
        isLoading = true
        lastErrorMessage = null
        return try {
            val next = fetchCurrentUserEntitlements()
            if (generation.get() != requestGeneration) return false

            val didChange = current != next
            current = next
            lastFetchedAt = now()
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

    private fun shouldRefresh(): Boolean {
        val lastFetchedAt = lastFetchedAt ?: return true
        return now() - lastFetchedAt >= refreshIntervalMs
    }
}

internal fun resolveEntitlementsErrorMessage(error: Throwable): String {
    val message = error.message?.trim().orEmpty()
    return if (message.isEmpty()) "Unable to load entitlements." else message
}
