package com.dmcdev.yama.auth

import kotlinx.coroutines.flow.Flow

sealed interface ObservedSessionState {
    data class Authenticated(val user: User) : ObservedSessionState
    object Initializing : ObservedSessionState
    object NoSession : ObservedSessionState
}

sealed interface AuthSignal {
    object SessionRecovered : AuthSignal
    object TransientFailure : AuthSignal
    object ReauthenticationRequired : AuthSignal
}

sealed interface AuthSessionHealth {
    object Initializing : AuthSessionHealth
    object Healthy : AuthSessionHealth
    object Degraded : AuthSessionHealth
    object ReauthenticationRequired : AuthSessionHealth
}

internal fun didRecoverSession(
    previous: AuthSessionHealth,
    current: AuthSessionHealth,
): Boolean = previous !is AuthSessionHealth.Healthy && current is AuthSessionHealth.Healthy

fun AuthUiState.sessionHealth(): AuthSessionHealth = when (this) {
    is AuthUiState.Starting -> sessionHealth
    is AuthUiState.Authenticated -> sessionHealth
    AuthUiState.SignedOut -> AuthSessionHealth.Initializing
}

sealed interface AuthUiState {
    data class Starting(
        val cachedUser: User?,
        val sessionHealth: AuthSessionHealth = AuthSessionHealth.Initializing,
    ) : AuthUiState

    data class Authenticated(
        val user: User,
        val sessionHealth: AuthSessionHealth = AuthSessionHealth.Healthy,
    ) : AuthUiState

    object SignedOut : AuthUiState
}

fun AuthUiState.currentUserOrNull(): User? {
    return when (this) {
        is AuthUiState.Authenticated -> user
        is AuthUiState.Starting -> cachedUser
        AuthUiState.SignedOut -> null
    }
}

fun AuthUiState.isBootstrapping(): Boolean = this is AuthUiState.Starting

interface AuthGateway {
    fun cachedUser(): User?
    fun observeSessionState(): Flow<ObservedSessionState>
    fun observeAuthSignals(): Flow<AuthSignal>
    fun saveLocalUser(user: User)
    suspend fun restoreSession(): SessionRestoreResult
    suspend fun requestEmailOtp(email: String): OtpChallenge
    suspend fun verifyEmailOtp(email: String, otpCode: String, challenge: OtpChallenge): User
    suspend fun signInWithGoogle(googleIdToken: GoogleIdTokenResult): User
    suspend fun signOut()
}

data class OtpChallenge(
    val email: String,
)
