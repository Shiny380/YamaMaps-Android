package com.dmcdev.yama.subscriptions

import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun subscriptionStatusLabel(entitlements: UserEntitlements): String {
    if (!entitlements.hasActivePro) return "Free"
    val expiresAt = entitlements.expiresAt ?: return "Pro"
    val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withZone(ZoneId.systemDefault())
        .format(expiresAt)
    return "Pro until $date"
}
