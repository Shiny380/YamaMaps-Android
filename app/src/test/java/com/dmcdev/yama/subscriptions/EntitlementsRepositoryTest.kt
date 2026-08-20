package com.dmcdev.yama.subscriptions

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.time.Instant

class EntitlementsRepositoryTest {

    @Test
    fun fetchCurrentUserEntitlements_usesGetEntitlementsEndpoint() = runBlocking {
        var requestMethod: String? = null
        var requestUrl: String? = null
        val repository = EntitlementsRepository(
            httpClient = responseClient(
                body = """{"is_pro":true,"expires_at":"2026-08-01T12:00:00Z","product_id":"pro"}""",
                onRequest = { request ->
                    requestMethod = request.method
                    requestUrl = request.url.toString()
                },
            ),
            entitlementsUrl = { "https://example.com/v1/be/me/entitlements" },
            now = { Instant.parse("2026-07-01T00:00:00Z") },
        )

        val entitlements = repository.fetchCurrentUserEntitlements()

        assertEquals("GET", requestMethod)
        assertEquals("https://example.com/v1/be/me/entitlements", requestUrl)
        assertEquals(true, entitlements.isPro)
        assertEquals(Instant.parse("2026-08-01T12:00:00Z"), entitlements.expiresAt)
        assertEquals("pro", entitlements.productId)
    }

    @Test
    fun fetchCurrentUserEntitlements_treatsProWithoutExpiryAsFree() = runBlocking {
        val repository = EntitlementsRepository(
            httpClient = responseClient(
                body = """{"is_pro":true,"expires_at":null,"product_id":"pro"}""",
                onRequest = {},
            ),
        )

        assertEquals(UserEntitlements.Free, repository.fetchCurrentUserEntitlements())
    }

    @Test
    fun fetchCurrentUserEntitlements_treatsExpiredProAsFree() = runBlocking {
        val repository = EntitlementsRepository(
            httpClient = responseClient(
                body = """{"is_pro":true,"expires_at":"2026-08-01T12:00:00Z","product_id":"pro"}""",
                onRequest = {},
            ),
            now = { Instant.parse("2026-09-01T00:00:00Z") },
        )

        assertEquals(UserEntitlements.Free, repository.fetchCurrentUserEntitlements())
    }

    @Test
    fun fetchCurrentUserEntitlements_throwsForFailedResponse() = runBlocking {
        val repository = EntitlementsRepository(
            httpClient = responseClient(body = "", code = 503, onRequest = {}),
            entitlementsUrl = { "https://example.com/v1/be/me/entitlements" },
        )

        try {
            repository.fetchCurrentUserEntitlements()
            fail("Expected entitlement request to fail")
        } catch (error: IOException) {
            assertEquals("Failed to fetch entitlements: 503", error.message)
        }
    }

    @Test
    fun parseUserEntitlementsPayload_readsFreePayload() {
        val entitlements = parseUserEntitlementsPayload(
            """
            {
              "is_pro": false,
              "expires_at": null,
              "product_id": null
            }
            """.trimIndent()
        )

        assertEquals(UserEntitlements.Free, entitlements)
    }

    @Test
    fun parseUserEntitlementsPayload_requiresBooleanProFlag() {
        val entitlements = parseUserEntitlementsPayload(
            """{"is_pro":"true","expires_at":"2999-01-01T00:00:00Z","product_id":"pro"}"""
        )

        assertEquals(UserEntitlements.Free, entitlements)
    }

    @Test
    fun parseUserEntitlementsPayload_defaultsToFreeForEmptyPayload() {
        val entitlements = parseUserEntitlementsPayload("null")

        assertEquals(false, entitlements.isPro)
        assertNull(entitlements.expiresAt)
        assertNull(entitlements.productId)
    }

    private fun responseClient(
        body: String,
        code: Int = 200,
        onRequest: (okhttp3.Request) -> Unit,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(Interceptor { chain ->
            val request = chain.request()
            onRequest(request)
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "Error")
                .body(body.toResponseBody())
                .build()
        })
        .build()
}
