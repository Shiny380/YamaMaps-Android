package com.dmcdev.yama.auth

import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.OtpVerifyResult
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException

private const val AUTH_TAG = "SupabaseAuth"

sealed interface SessionRefreshResult {
    data class Success(val accessToken: String) : SessionRefreshResult
    data class TransientFailure(val cause: Throwable?) : SessionRefreshResult
    data class TerminalFailure(val cause: Throwable?) : SessionRefreshResult
}

sealed interface SessionRestoreResult {
    data class Authenticated(val user: User) : SessionRestoreResult
    object NoSession : SessionRestoreResult
    object Deferred : SessionRestoreResult
}

object SupabaseAuthRepository {
    private val authSignals = MutableSharedFlow<AuthSignal>(
        replay = 0,
        extraBufferCapacity = 16,
    )

    fun cachedUser(): User? = UserManager.loadUser()

    fun observeSessionState(): Flow<ObservedSessionState> {
        val client =
            SupabaseClientProvider.clientOrNull() ?: return flowOf(ObservedSessionState.NoSession)
        return client.auth.sessionStatus.map {
            mapObservedSessionState(
                status = it,
                currentUser = client.auth.currentUserOrNull()?.let(::mapSupabaseUser),
            )
        }
    }

    fun observeAuthSignals(): Flow<AuthSignal> = authSignals.asSharedFlow()

    fun emitAuthSignal(signal: AuthSignal) {
        authSignals.tryEmit(signal)
    }

    suspend fun restoreSession(): SessionRestoreResult {
        val client = SupabaseClientProvider.clientOrNull() ?: return SessionRestoreResult.NoSession
        val hasPersistedSession = SupabaseClientProvider.hasPersistedSession()

        val initialized = runCatching { client.auth.awaitInitialization() }
            .onFailure { authLogWarn(AUTH_TAG, "Auth initialization wait failed", it) }
            .isSuccess
        if (!initialized) {
            return resolveSessionRestoreResult(
                hasPersistedSession = hasPersistedSession,
                currentUser = client.auth.currentUserOrNull()?.let(::mapSupabaseUser)
                    ?.also(UserManager::saveUser),
            )
        }

        val restored = runCatching { client.auth.loadFromStorage() }
            .onFailure { authLogWarn(AUTH_TAG, "Session restore failed", it) }
            .getOrDefault(false)
        if (!restored) {
            authLogWarn(
                AUTH_TAG,
                "Session restore returned false. hasPersistedSession=$hasPersistedSession"
            )
            return resolveSessionRestoreResult(
                hasPersistedSession = hasPersistedSession,
                currentUser = client.auth.currentUserOrNull()?.let(::mapSupabaseUser)
                    ?.also(UserManager::saveUser),
            )
        }

        val refreshedUser = refreshCurrentUser(updateSession = true)
            ?: client.auth.currentUserOrNull()?.let(::mapSupabaseUser)?.also(UserManager::saveUser)
        return resolveSessionRestoreResult(
            hasPersistedSession = hasPersistedSession,
            currentUser = refreshedUser,
        )
    }

    suspend fun requestEmailOtp(email: String): OtpChallenge {
        val client = SupabaseClientProvider.requireClient()
        client.auth.signInWith(OTP) {
            this.email = email
            createUser = true
        }
        authLogDebug(AUTH_TAG, "Requested email OTP for $email")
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
        authLogDebug(AUTH_TAG, "Google sign-in success for ${user.email}")
        return user
    }

    suspend fun signOut() {
        authLogDebug(AUTH_TAG, "Explicit sign-out requested")
        SupabaseClientProvider.clientOrNull()?.let { client ->
            runCatching { client.auth.signOut() }
                .onFailure { authLogWarn(AUTH_TAG, "Supabase sign-out failed", it) }
            runCatching { client.auth.clearSession() }
                .onFailure { authLogWarn(AUTH_TAG, "Supabase local session clear failed", it) }
        }
        UserManager.signOut()
    }

    suspend fun refreshCurrentSession(): SessionRefreshResult {
        val client = SupabaseClientProvider.clientOrNull()
            ?: return SessionRefreshResult.TransientFailure(
                IllegalStateException("Supabase client unavailable during session refresh")
            )

        return runCatching {
            client.auth.refreshCurrentSession()
            refreshCurrentUser(updateSession = true)
            val accessToken = client.auth.currentAccessTokenOrNull()
            if (accessToken.isNullOrBlank()) {
                SessionRefreshResult.TerminalFailure(
                    IllegalStateException("Session refresh succeeded without access token")
                )
            } else {
                authLogDebug(AUTH_TAG, "Session refresh succeeded")
                SessionRefreshResult.Success(accessToken)
            }
        }.getOrElse { throwable ->
            val result = classifySessionRefreshFailure(throwable)
            when (result) {
                is SessionRefreshResult.Success -> Unit
                is SessionRefreshResult.TransientFailure -> {
                    authLogWarn(AUTH_TAG, "Session refresh hit transient failure", throwable)
                }

                is SessionRefreshResult.TerminalFailure -> {
                    authLogWarn(AUTH_TAG, "Session refresh hit terminal failure", throwable)
                }
            }
            result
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
            authLogWarn(AUTH_TAG, "User refresh failed", it)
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

internal fun mapObservedSessionState(
    status: SessionStatus,
    currentUser: User?,
): ObservedSessionState {
    currentUser?.let { resolvedUser ->
        return ObservedSessionState.Authenticated(resolvedUser)
    }
    return when (status) {
        SessionStatus.Initializing -> ObservedSessionState.Initializing
        is SessionStatus.Authenticated -> ObservedSessionState.Authenticated(
            mapSupabaseUser(status.session.user)
        )

        is SessionStatus.NotAuthenticated,
        is SessionStatus.RefreshFailure,
            -> ObservedSessionState.NoSession
    }
}

internal fun resolveSessionRestoreResult(
    hasPersistedSession: Boolean,
    currentUser: User?,
): SessionRestoreResult {
    currentUser?.let { resolvedUser ->
        return SessionRestoreResult.Authenticated(user = resolvedUser)
    }
    if (hasPersistedSession) {
        return SessionRestoreResult.Deferred
    }
    return SessionRestoreResult.NoSession
}

internal fun classifySessionRefreshFailure(throwable: Throwable): SessionRefreshResult {
    return when (throwable) {
        is RestException -> {
            val statusCode = throwable.statusCode
            if (statusCode == 400 || statusCode == 401 || statusCode == 403 || statusCode == 404) {
                SessionRefreshResult.TerminalFailure(throwable)
            } else {
                SessionRefreshResult.TransientFailure(throwable)
            }
        }

        is IOException -> SessionRefreshResult.TransientFailure(throwable)

        is IllegalStateException -> {
            val message = throwable.message.orEmpty()
            if (
                "No refresh token found" in message ||
                "No session found" in message
            ) {
                SessionRefreshResult.TerminalFailure(throwable)
            } else {
                SessionRefreshResult.TransientFailure(throwable)
            }
        }

        else -> SessionRefreshResult.TransientFailure(throwable)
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
