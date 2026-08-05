package com.dmcdev.yama.subscriptions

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

    constructor(
        repository: EntitlementsRepository = EntitlementsRepository(),
        refreshIntervalMs: Long = 300_000L,
        now: () -> Long = { System.currentTimeMillis() },
    ) : this(
        fetchCurrentUserEntitlements = repository::fetchCurrentUserEntitlements,
        refreshIntervalMs = refreshIntervalMs,
        now = now,
    )

    suspend fun refresh(): Boolean {
        if (isLoading) return false

        isLoading = true
        lastErrorMessage = null
        return try {
            val next = fetchCurrentUserEntitlements()
            val didChange = current != next
            current = next
            lastFetchedAt = now()
            didChange
        } catch (error: Exception) {
            lastErrorMessage = resolveEntitlementsErrorMessage(error)
            false
        } finally {
            isLoading = false
        }
    }

    suspend fun refreshIfNeeded(): Boolean {
        if (!shouldRefresh()) return false
        return refresh()
    }

    fun clear() {
        current = UserEntitlements.Free
        isLoading = false
        lastErrorMessage = null
        lastFetchedAt = null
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
