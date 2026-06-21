package com.dmcdev.yama.auth

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test

class AuthParsingTest {

    @Test
    fun mapSupabaseUser_usesReturnedUserFields() {
        val user = mapSupabaseUser(
            UserInfo(
                aud = "authenticated",
                id = "user-123",
                email = "river@example.com",
                userMetadata = buildJsonObject {
                    put("full_name", "River Song")
                },
            )
        )

        assertEquals("user-123", user.id)
        assertEquals("River Song", user.displayName)
        assertEquals("river@example.com", user.email)
    }

    @Test
    fun mapSupabaseUser_fallsBackToProvidedEmail() {
        val user = mapSupabaseUser(
            userInfo = UserInfo(aud = "authenticated", id = "", email = null),
            fallbackEmail = "fallback@example.com",
        )

        assertEquals("fallback@example.com", user.id)
        assertNull(user.displayName)
        assertEquals("fallback@example.com", user.email)
    }

    @Test
    fun hashGoogleSignInNonce_returnsStableSha256Hex() {
        val hashed = hashGoogleSignInNonce("nonce-value")

        assertEquals("efb4e26c3deb3dd5e04408769d1b6b371ae1e7acbe1e32332550b06f784780f2", hashed)
        assertNotEquals("nonce-value", hashed)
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
