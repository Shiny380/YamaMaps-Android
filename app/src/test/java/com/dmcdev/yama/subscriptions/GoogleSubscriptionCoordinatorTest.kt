package com.dmcdev.yama.subscriptions

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleSubscriptionCoordinatorTest {

    @Test
    fun configuration_requiresEnabledProductAndBasePlanForSpecificOffer() {
        assertTrue(
            GoogleSubscriptionConfiguration(
                enabled = true,
                productId = "pro",
                basePlanId = "",
                offerId = null,
            ).isConfigured
        )
        assertFalse(
            GoogleSubscriptionConfiguration(
                enabled = true,
                productId = " ",
                basePlanId = "",
                offerId = null,
            ).isConfigured
        )
        assertFalse(
            GoogleSubscriptionConfiguration(
                enabled = true,
                productId = "pro",
                basePlanId = "",
                offerId = "intro",
            ).isConfigured
        )
    }

    @Test
    fun configuredOfferAndPurchaseFilters_requireExactConfiguredValues() {
        val configuration = testConfiguration()
        val dynamicConfiguration = configuration.copy(basePlanId = "")

        assertTrue(matchesGoogleSubscriptionOffer("monthly", null, configuration))
        assertFalse(matchesGoogleSubscriptionOffer("yearly", null, configuration))
        assertFalse(matchesGoogleSubscriptionOffer("monthly", "intro", configuration))
        assertTrue(matchesGoogleSubscriptionOffer("yearly", null, dynamicConfiguration))
        assertFalse(matchesGoogleSubscriptionOffer("yearly", "intro", dynamicConfiguration))
        assertTrue(isConfiguredGoogleSubscriptionPurchase(listOf("pro"), "pro"))
        assertFalse(isConfiguredGoogleSubscriptionPurchase(listOf("other"), "pro"))
    }

    @Test
    fun billingOperationKeepsClientActiveForPurchaseAndRestore() {
        assertTrue(shouldKeepGoogleBillingClientActive(GoogleSubscriptionPurchaseState.Purchasing))
        assertTrue(shouldKeepGoogleBillingClientActive(GoogleSubscriptionPurchaseState.VerifyingPurchase))
        assertTrue(shouldKeepGoogleBillingClientActive(GoogleSubscriptionPurchaseState.Restoring))
        assertFalse(shouldKeepGoogleBillingClientActive(GoogleSubscriptionPurchaseState.PendingApproval))
        assertFalse(shouldKeepGoogleBillingClientActive(GoogleSubscriptionPurchaseState.Idle))
    }

    @Test
    fun obfuscatedGoogleBillingAccountId_isStableAndNeverRawUserId() {
        val accountId = obfuscatedGoogleBillingAccountId(" user-123 ")

        assertNotNull(accountId)
        assertEquals(accountId, obfuscatedGoogleBillingAccountId("user-123"))
        assertEquals(64, accountId!!.length)
        assertFalse(accountId.contains("user-123"))
        assertNull(obfuscatedGoogleBillingAccountId("  "))
    }

    @Test
    fun preparePaywall_returnsUnavailableWhenConfigurationDisabled() = runBlocking {
        val billingClient = FakeGoogleBillingClient()
        val coordinator = coordinator(
            configuration = GoogleSubscriptionConfiguration(
                enabled = false,
                productId = "pro",
                basePlanId = "monthly",
                offerId = null,
            ),
            billingClient = billingClient,
        )

        coordinator.preparePaywall()

        assertEquals(
            GoogleSubscriptionPurchaseState.Unavailable("Subscriptions are disabled."),
            coordinator.state.value,
        )
        assertEquals(0, billingClient.loadCalls)
    }

    @Test
    fun preparePaywall_exposesLoadedProduct() = runBlocking {
        val product = testProduct()
        val coordinator = coordinator(
            configuration = testConfiguration(),
            billingClient = FakeGoogleBillingClient(
                productResult = GoogleSubscriptionProductResult.Available(product),
            ),
        )

        coordinator.preparePaywall()

        assertEquals(GoogleSubscriptionPurchaseState.Ready(product), coordinator.state.value)
    }

    @Test
    fun restore_forcesOwnedTokensThroughVerification() = runBlocking {
        val billingClient = FakeGoogleBillingClient(
            ownedResult = GoogleOwnedSubscriptionsResult.Available(listOf("token-a", "token-b")),
        )
        val verifiedTokens = mutableListOf<String>()
        val coordinator = coordinator(
            configuration = testConfiguration(),
            billingClient = billingClient,
            onToken = { token ->
                verifiedTokens += token
                GooglePurchaseVerificationResult.ConfirmedPro
            },
        )

        coordinator.restore()

        assertEquals(listOf("token-a", "token-b"), verifiedTokens)
        assertEquals(GoogleSubscriptionPurchaseState.AlreadyPro, coordinator.state.value)
    }

    @Test
    fun purchasedUpdate_handlesTokenOnce() = runBlocking {
        val billingClient = FakeGoogleBillingClient()
        var handledTokens = 0
        val coordinator = coordinator(
            configuration = testConfiguration(),
            billingClient = billingClient,
            onToken = {
                handledTokens += 1
                GooglePurchaseVerificationResult.ConfirmedPro
            },
        )
        coordinator.start()

        billingClient.emit(GooglePurchaseUpdate.Purchased("token"))
        billingClient.emit(GooglePurchaseUpdate.Purchased("token"))

        assertEquals(1, handledTokens)
        assertEquals(GoogleSubscriptionPurchaseState.AlreadyPro, coordinator.state.value)
        coordinator.close()
    }

    @Test
    fun resumePaywall_reloadsProductAfterBackgroundStop() = runBlocking {
        val product = testProduct()
        val billingClient = FakeGoogleBillingClient(
            productResult = GoogleSubscriptionProductResult.Available(product),
        )
        val coordinator = coordinator(testConfiguration(), billingClient)

        coordinator.preparePaywall()
        coordinator.pause()
        coordinator.resumePaywall()

        assertEquals(GoogleSubscriptionPurchaseState.Ready(product), coordinator.state.value)
        assertEquals(2, billingClient.loadCalls)
        assertEquals(0, billingClient.closeCalls)
    }

    @Test
    fun close_disposesBillingClient() {
        val billingClient = FakeGoogleBillingClient()
        val coordinator = coordinator(testConfiguration(), billingClient)

        coordinator.close()

        assertEquals(1, billingClient.closeCalls)
    }

    @Test
    fun dismissPaywall_resetsReadyState() = runBlocking {
        val coordinator = coordinator(
            testConfiguration(),
            FakeGoogleBillingClient(
                productResult = GoogleSubscriptionProductResult.Available(testProduct()),
            ),
        )

        coordinator.preparePaywall()
        coordinator.dismissPaywall()

        assertEquals(GoogleSubscriptionPurchaseState.Idle, coordinator.state.value)
    }

    private fun coordinator(
        configuration: GoogleSubscriptionConfiguration,
        billingClient: FakeGoogleBillingClient,
        onToken: suspend (String) -> GooglePurchaseVerificationResult = {
            GooglePurchaseVerificationResult.ConfirmedPro
        },
    ): GoogleSubscriptionCoordinator {
        return GoogleSubscriptionCoordinator(
            configuration = configuration,
            userId = "user-123",
            billingClient = billingClient,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            purchasedTokenHandler = GooglePurchasedTokenHandler(onToken),
        )
    }

    private fun testConfiguration() = GoogleSubscriptionConfiguration(
        enabled = true,
        productId = "pro",
        basePlanId = "monthly",
        offerId = null,
    )

    private fun testProduct() = GoogleSubscriptionProduct(
        productId = "pro",
        basePlanId = "monthly",
        offerId = null,
        offerToken = "offer-token",
        displayName = "Pro",
        description = "More maps",
        pricingPhases = listOf(
            GoogleSubscriptionPricingPhase(
                formattedPrice = "$4.99",
                priceAmountMicros = 4_990_000,
                billingPeriod = "P1M",
                billingCycleCount = 0,
                recursIndefinitely = true,
            ),
        ),
    )

    private class FakeGoogleBillingClient(
        private val productResult: GoogleSubscriptionProductResult =
            GoogleSubscriptionProductResult.Unavailable("Not configured"),
        private val ownedResult: GoogleOwnedSubscriptionsResult = GoogleOwnedSubscriptionsResult.Available(
            emptyList()
        ),
    ) : GoogleBillingClient {
        private val updates = MutableSharedFlow<GooglePurchaseUpdate>(extraBufferCapacity = 8)
        override val purchaseUpdates: Flow<GooglePurchaseUpdate> = updates.asSharedFlow()
        var loadCalls = 0

        override suspend fun connect(): GoogleBillingResult = GoogleBillingResult.Success

        override suspend fun loadProduct(
            configuration: GoogleSubscriptionConfiguration,
        ): GoogleSubscriptionProductResult {
            loadCalls += 1
            return productResult
        }

        override suspend fun queryOwnedSubscriptions(
            configuration: GoogleSubscriptionConfiguration,
        ): GoogleOwnedSubscriptionsResult = ownedResult

        override fun launchPurchase(
            activity: android.app.Activity,
            product: GoogleSubscriptionProduct,
            obfuscatedAccountId: String,
        ): GoogleBillingResult = GoogleBillingResult.Success

        var closeCalls = 0

        override fun close() {
            closeCalls += 1
        }

        suspend fun emit(update: GooglePurchaseUpdate) {
            updates.emit(update)
        }
    }
}
