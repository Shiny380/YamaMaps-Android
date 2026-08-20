package com.dmcdev.yama.subscriptions

import java.time.Instant

enum class EntitlementAccessLevel {
    FREE,
    PRO;

    companion object {
        fun fromServerValue(value: String?): EntitlementAccessLevel {
            return if (value?.trim()?.lowercase() == "pro") PRO else FREE
        }
    }
}

data class UserEntitlements(
    val isPro: Boolean,
    val expiresAt: Instant?,
    val productId: String?,
) {
    val hasActivePro: Boolean
        get() = hasActivePro(Instant.now())

    fun hasActivePro(at: Instant): Boolean =
        isPro && (expiresAt?.isAfter(at) == true)

    fun allows(accessLevel: EntitlementAccessLevel): Boolean = when (accessLevel) {
        EntitlementAccessLevel.FREE -> true
        EntitlementAccessLevel.PRO -> hasActivePro
    }

    companion object {
        val Free = UserEntitlements(
            isPro = false,
            expiresAt = null,
            productId = null,
        )
    }
}

internal fun normalizedProductIdOrNull(value: String?): String? =
    value?.trim()?.ifEmpty { null }

internal fun parseInstantOrNull(value: String?): Instant? =
    value?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { runCatching { Instant.parse(it) }.getOrNull() }
