package com.dmcdev.yama.auth

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test

class AuthParsingTest {

    @Test
    fun buildGoogleThirdPartySignInPayload_containsExpectedFields() {
        val payload = buildGoogleThirdPartySignInPayload("google-id-token")

        assertEquals("google", payload.getString("thirdPartyId"))
        assertEquals(
            "google-id-token",
            payload.getJSONObject("oAuthTokens").getString("id_token")
        )
    }

    @Test
    fun parseUserFromAuthResponse_usesReturnedUserFields() {
        val user = parseUserFromAuthResponse(
            JSONObject(
                mapOf(
                    "user" to mapOf(
                        "id" to "user-123",
                        "displayName" to "River Song",
                        "email" to "river@example.com",
                    )
                )
            ).toString()
        )

        assertEquals("user-123", user.id)
        assertEquals("River Song", user.displayName)
        assertEquals("river@example.com", user.email)
    }

    @Test
    fun parseUserFromAuthResponse_fallsBackToProvidedEmail() {
        val user = parseUserFromAuthResponse(
            responseBody = """{"user":{"id":"","displayName":""}}""",
            fallbackEmail = "fallback@example.com",
        )

        assertEquals("fallback@example.com", user.id)
        assertNull(user.displayName)
        assertEquals("fallback@example.com", user.email)
    }

    @Test
    fun requireGoogleWebClientId_throwsWhenBlank() {
        try {
            requireGoogleWebClientId("   ")
            fail("Expected GoogleCredentialSignInException")
        } catch (e: GoogleCredentialSignInException) {
            assertEquals("GOOGLE_WEB_CLIENT_ID blank", e.message)
        }
    }

    @Test
    fun requireGoogleWebClientId_trimsValue() {
        assertEquals(
            "client-id.apps.googleusercontent.com",
            requireGoogleWebClientId("  client-id.apps.googleusercontent.com  ")
        )
    }

    @Test
    fun mapCredentialException_wrapsNonCancelFailure() {
        val cause = GetCredentialUnknownException("backend said no")

        val mapped = mapCredentialException(cause)

        assertEquals("CredentialManager failed: ${cause.type} backend said no", mapped.message)
        assertSame(cause, mapped.cause)
    }

    @Test
    fun rethrowCredentialException_rethrowsCancellation() {
        val cancellation = GetCredentialCancellationException("user canceled")

        try {
            rethrowCredentialException(cancellation)
            fail("Expected GetCredentialCancellationException")
        } catch (e: GetCredentialCancellationException) {
            assertSame(cancellation, e)
            assertEquals(cancellation.type, e.type)
            assertEquals("user canceled", e.errorMessage)
        }
    }

    @Test
    fun rethrowCredentialException_wrapsNonCancelFailure() {
        val cause = GetCredentialUnknownException("backend said no")

        try {
            rethrowCredentialException(cause)
            fail("Expected GoogleCredentialSignInException")
        } catch (e: GoogleCredentialSignInException) {
            assertEquals("CredentialManager failed: ${cause.type} backend said no", e.message)
            assertSame(cause, e.cause)
        }
    }
}
