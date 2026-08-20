package com.dmcdev.yama.subscriptions

import org.junit.Assert.assertEquals
import org.junit.Test

class GoogleSubscriptionPricingTest {

    @Test
    fun pricingTerms_showsTrialThenRecurringPrice() {
        assertEquals(
            listOf("Free for 7 days", "Then $4.99 every 1 month"),
            formatGoogleSubscriptionPricingTerms(
                listOf(
                    phase(price = "$0.00", micros = 0, period = "P7D", cycles = 1),
                    phase(price = "$4.99", micros = 4_990_000, period = "P1M", recurring = true),
                ),
            ),
        )
    }

    @Test
    fun pricingTerms_showsFiniteIntroAndRecurringPrice() {
        assertEquals(
            listOf(
                "$1.99 every 1 month for 3 billing cycles",
                "Then $4.99 every 1 month",
            ),
            formatGoogleSubscriptionPricingTerms(
                listOf(
                    phase(price = "$1.99", micros = 1_990_000, period = "P1M", cycles = 3),
                    phase(price = "$4.99", micros = 4_990_000, period = "P1M", recurring = true),
                ),
            ),
        )
    }

    @Test
    fun pricingTerms_showsYearlyRecurringPrice() {
        assertEquals(
            listOf("$49.99 every 1 year"),
            formatGoogleSubscriptionPricingTerms(
                listOf(
                    phase(
                        price = "$49.99",
                        micros = 49_990_000,
                        period = "P1Y",
                        recurring = true
                    )
                ),
            ),
        )
    }

    @Test
    fun pricingTerms_returnsEmptyForNoPricingPhases() {
        assertEquals(emptyList<String>(), formatGoogleSubscriptionPricingTerms(emptyList()))
    }

    @Test
    fun pricingTerms_handlesMissingBillingPeriod() {
        assertEquals(
            listOf("$4.99 every billing period"),
            formatGoogleSubscriptionPricingTerms(
                listOf(
                    phase(
                        price = "$4.99",
                        micros = 4_990_000,
                        period = "broken",
                        recurring = true
                    )
                ),
            ),
        )
    }

    private fun phase(
        price: String,
        micros: Long,
        period: String,
        cycles: Int = 0,
        recurring: Boolean = false,
    ) = GoogleSubscriptionPricingPhase(
        formattedPrice = price,
        priceAmountMicros = micros,
        billingPeriod = period,
        billingCycleCount = cycles,
        recursIndefinitely = recurring,
    )
}
