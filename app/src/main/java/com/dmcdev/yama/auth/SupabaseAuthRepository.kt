package com.dmcdev.yama.auth

import android.util.Log
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.OtpVerifyResult
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private const val AUTH_TAG = "SupabaseAuth"

object SupabaseAuthRepository {
    suspend fun restoreSession(): User? {
        val client = SupabaseClientProvider.clientOrNull() ?: return null
        val restored = runCatching { client.auth.loadFromStorage() }
            .onFailure { Log.w(AUTH_TAG, "Session restore failed", it) }
            .getOrDefault(false)
        if (!restored) {
            UserManager.signOut()
            return null
        }
        return refreshCurrentUser(updateSession = true)
    }

    suspend fun requestEmailOtp(email: String): OtpChallenge {
        val client = SupabaseClientProvider.requireClient()
        client.auth.signInWith(OTP) {
            this.email = email
            createUser = true
        }
        Log.d(AUTH_TAG, "Requested email OTP for $email")
        return OtpChallenge(email = email)
    }

    suspend fun verifyEmailOtp(email: String, otpCode: String): User {
        val client = SupabaseClientProvider.requireClient()
        return when (val result = client.auth.verifyEmailOtp(OtpType.Email.EMAIL, email, otpCode)) {
            is OtpVerifyResult.Authenticated -> persistUser(
                mapSupabaseUser(result.session.user, fallbackEmail = email)
            )

            OtpVerifyResult.VerifiedNoSession -> {
                throw Exception("Email code verified but no session was returned")
            }
        }
    }

    suspend fun signInWithGoogle(idToken: String, nonce: String): User {
        val client = SupabaseClientProvider.requireClient()
        client.auth.signInWith(IDToken) {
            provider = Google
            this.idToken = idToken
            this.nonce = nonce
        }
        val user = refreshCurrentUser(updateSession = true)
            ?: persistUser(mapSupabaseUser(client.auth.currentUserOrNull()))
        Log.d(AUTH_TAG, "Google sign-in success for ${user.email}")
        return user
    }

    suspend fun signOut() {
        SupabaseClientProvider.clientOrNull()?.let { client ->
            runCatching { client.auth.signOut() }
                .onFailure { Log.w(AUTH_TAG, "Supabase sign-out failed", it) }
        }
        clearLocalSession(notifyUnauthorized = false)
    }

    suspend fun refreshCurrentSession(): String? {
        val client = SupabaseClientProvider.clientOrNull() ?: return null
        return runCatching {
            client.auth.refreshCurrentSession()
            refreshCurrentUser(updateSession = true)
            client.auth.currentAccessTokenOrNull()
        }.onFailure {
            Log.w(AUTH_TAG, "Session refresh failed", it)
        }.getOrNull()
    }

    suspend fun clearLocalSession(notifyUnauthorized: Boolean) {
        SupabaseClientProvider.clientOrNull()?.let { client ->
            runCatching { client.auth.clearSession() }
                .onFailure { Log.w(AUTH_TAG, "Failed to clear local session", it) }
        }
        UserManager.signOut()
        if (notifyUnauthorized) {
            UserManager.notifyUnauthorized()
        }
    }

    fun currentAccessToken(): String? {
        return SupabaseClientProvider.clientOrNull()?.auth?.currentAccessTokenOrNull()
    }

    fun currentUser(): User? {
        return SupabaseClientProvider.clientOrNull()
            ?.auth
            ?.currentUserOrNull()
            ?.let(::mapSupabaseUser)
    }

    private suspend fun refreshCurrentUser(updateSession: Boolean): User? {
        val client = SupabaseClientProvider.clientOrNull() ?: return null
        val userInfo = runCatching {
            client.auth.retrieveUserForCurrentSession(updateSession = updateSession)
        }.onFailure {
            Log.w(AUTH_TAG, "User refresh failed", it)
        }.getOrElse {
            return client.auth.currentUserOrNull()?.let(::mapSupabaseUser)
        }
        return persistUser(mapSupabaseUser(userInfo))
    }

    private fun persistUser(user: User): User {
        UserManager.saveUser(user)
        return user
    }
}

internal fun mapSupabaseUser(userInfo: UserInfo?, fallbackEmail: String? = null): User {
    val resolvedEmail = userInfo?.email?.ifBlank { fallbackEmail } ?: fallbackEmail
    return User(
        id = userInfo?.id?.ifBlank { resolvedEmail.orEmpty() } ?: resolvedEmail.orEmpty(),
        displayName = userInfo.resolveDisplayName(),
        email = resolvedEmail,
    )
}

private fun UserInfo?.resolveDisplayName(): String? {
    val metadata = this?.userMetadata ?: return null
    return metadata.stringOrNull("full_name")
        ?: metadata.stringOrNull("name")
        ?: metadata.stringOrNull("display_name")
        ?: metadata.stringOrNull("displayName")
}

private fun JsonObject.stringOrNull(key: String): String? {
    return get(key)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
}
