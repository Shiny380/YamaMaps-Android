package com.dmcdev.yama.subscriptions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SubscriptionUiSupportTest {
    @Test
    fun subscriptionStatusLabel_describesFreeActiveAndExpiry() {
        assertEquals("Free", subscriptionStatusLabel(UserEntitlements.Free))
        assertEquals(
            "Free",
            subscriptionStatusLabel(
                UserEntitlements(
                    isPro = true,
                    expiresAt = null,
                    productId = "pro"
                )
            ),
        )
        assertTrue(
            subscriptionStatusLabel(
                UserEntitlements(
                    isPro = true,
                    expiresAt = Instant.now().plusSeconds(86_400),
                    productId = "pro",
                )
            ).startsWith("Pro until ")
        )
    }

    @Test
    fun googleSubscriptionManagementUrl_scopesProductAndPackage() {
        assertEquals(
            "https://play.google.com/store/account/subscriptions?sku=pro+monthly&package=com.dmcdev.yama",
            googleSubscriptionManagementUrl("pro monthly", "com.dmcdev.yama"),
        )
    }
}
