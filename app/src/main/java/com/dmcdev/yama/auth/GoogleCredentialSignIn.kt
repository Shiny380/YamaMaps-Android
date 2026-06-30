package com.dmcdev.yama.auth

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.dmcdev.yama.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.security.MessageDigest
import java.security.SecureRandom

class GoogleCredentialSignInException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

private const val GOOGLE_SIGN_IN_TAG = "GoogleSignIn"

data class GoogleIdTokenResult(
    val idToken: String,
    val nonce: String,
)

suspend fun getGoogleIdToken(
    credentialManager: CredentialManager,
    context: Context,
): GoogleIdTokenResult {
    val clientId = requireGoogleWebClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
    if (!clientId.endsWith(".apps.googleusercontent.com")) {
        Log.w(
            GOOGLE_SIGN_IN_TAG,
            "GOOGLE_WEB_CLIENT_ID format looks wrong: ${redactClientId(clientId)}"
        )
    }

    val nonce = generateGoogleSignInNonce()
    val hashedNonce = hashGoogleSignInNonce(nonce)
    val request = GetCredentialRequest(
        listOf(
            GetSignInWithGoogleOption.Builder(clientId)
                .setNonce(hashedNonce)
                .build()
        )
    )

    Log.d(
        GOOGLE_SIGN_IN_TAG,
        "Starting CredentialManager Google sign-in. package=${context.packageName}, clientId=${
            redactClientId(
                clientId
            )
        }, nonceLength=${nonce.length}"
    )

    try {
        val result = credentialManager.getCredential(
            request = request,
            context = context,
        )
        Log.d(
            GOOGLE_SIGN_IN_TAG,
            "CredentialManager returned credential class=${result.credential::class.java.name}"
        )
        return GoogleIdTokenResult(
            idToken = extractGoogleIdToken(result),
            nonce = nonce,
        )
    } catch (e: GetCredentialException) {
        rethrowCredentialException(e)
    } catch (e: Exception) {
        Log.e(
            GOOGLE_SIGN_IN_TAG,
            "Unexpected Google sign-in failure: ${e::class.java.name}: ${e.message}",
            e
        )
        throw e
    }
}

internal fun mapCredentialException(e: GetCredentialException): GoogleCredentialSignInException {
    return GoogleCredentialSignInException(
        "CredentialManager failed: ${e.type} ${e.message ?: ""}".trim(),
        e
    )
}

internal fun rethrowCredentialException(e: GetCredentialException): Nothing {
    if (e is GetCredentialCancellationException) throw e
    throw mapCredentialException(e)
}

internal fun requireGoogleWebClientId(rawClientId: String): String {
    val clientId = rawClientId.trim()
    if (clientId.isBlank()) {
        throw GoogleCredentialSignInException("GOOGLE_WEB_CLIENT_ID blank")
    }
    return clientId
}

suspend fun clearGoogleCredentialState(credentialManager: CredentialManager) {
    try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
        Log.d(GOOGLE_SIGN_IN_TAG, "Credential state cleared")
    } catch (e: ClearCredentialException) {
        Log.w(
            GOOGLE_SIGN_IN_TAG,
            "Credential state clear failed: ${e.type} ${e.message}",
            e
        )
        // Best-effort cleanup only.
    }
}

internal fun extractGoogleIdToken(result: GetCredentialResponse): String {
    val credential = result.credential
    if (credential !is CustomCredential) {
        Log.e(
            GOOGLE_SIGN_IN_TAG,
            "Unexpected credential class: ${credential::class.java.name}"
        )
        throw GoogleCredentialSignInException("Unexpected credential type")
    }
    if (credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        Log.e(
            GOOGLE_SIGN_IN_TAG,
            "Unexpected credential payload type=${credential.type}"
        )
        throw GoogleCredentialSignInException("Unexpected Google credential payload")
    }

    try {
        val parsed = GoogleIdTokenCredential.createFrom(credential.data)
        Log.d(
            GOOGLE_SIGN_IN_TAG,
            "Google credential parsed. id=${parsed.id}, displayName=${parsed.displayName}, givenName=${parsed.givenName}"
        )
        return parsed.idToken
    } catch (e: GoogleIdTokenParsingException) {
        Log.e(GOOGLE_SIGN_IN_TAG, "Google ID token parse failed", e)
        throw GoogleCredentialSignInException("Invalid Google ID token response", e)
    }
}

private fun generateGoogleSignInNonce(): String {
    val bytes = ByteArray(32)
    SecureRandom().nextBytes(bytes)
    return Base64.encodeToString(
        bytes,
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )
}

internal fun hashGoogleSignInNonce(nonce: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val hashedBytes = digest.digest(nonce.toByteArray(Charsets.UTF_8))
    return hashedBytes.joinToString(separator = "") { byte ->
        "%02x".format(byte)
    }
}

private fun redactClientId(clientId: String): String {
    if (clientId.length <= 12) return "***"
    return "${clientId.take(6)}...${clientId.takeLast(6)}"
}
