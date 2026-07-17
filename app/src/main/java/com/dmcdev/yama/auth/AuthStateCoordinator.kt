package com.dmcdev.yama.auth

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private enum class AuthStartupPhase {
    BOOTSTRAPPING,
    ACTIVE,
}

class AuthStateCoordinator(
    private val authGateway: AuthGateway,
    private val restoreTimeoutMs: Long = DEFAULT_AUTH_RESTORE_TIMEOUT_MS,
) {
    private val cachedUser = authGateway.cachedUser()
    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Starting(cachedUser))
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var startupPhase = AuthStartupPhase.BOOTSTRAPPING
    private var latestObservedState: ObservedSessionState = ObservedSessionState.Initializing
    private var hasRestoreCompleted = false
    private var hasStarted = false
    private var restoreTimeoutJob: Job? = null
    private var coordinatorScope: CoroutineScope? = null

    fun start(scope: CoroutineScope) {
        if (hasStarted) return
        hasStarted = true
        coordinatorScope = scope

        scope.launch {
            authGateway.observeSessionState().collect { observedState ->
                latestObservedState = observedState
                when (startupPhase) {
                    AuthStartupPhase.BOOTSTRAPPING -> {
                        if (hasRestoreCompleted) {
                            applyBootstrappingSessionState(observedState)
                        }
                    }

                    AuthStartupPhase.ACTIVE -> applyActiveSessionState(observedState)
                }
            }
        }

        scope.launch {
            authGateway.observeAuthSignals().collect(::applyAuthSignal)
        }

        scope.launch {
            handleRestoreResult(authGateway.restoreSession())
        }
    }

    suspend fun requestEmailOtp(email: String): OtpChallenge {
        return authGateway.requestEmailOtp(email)
    }

    suspend fun verifyEmailOtp(
        email: String,
        otpCode: String,
        challenge: OtpChallenge,
    ): User {
        val user = authGateway.verifyEmailOtp(email, otpCode, challenge)
        publishAuthenticated(user, AuthSessionHealth.Healthy)
        return user
    }

    suspend fun signInWithGoogle(googleIdToken: GoogleIdTokenResult): User {
        val user = authGateway.signInWithGoogle(googleIdToken)
        publishAuthenticated(user, AuthSessionHealth.Healthy)
        return user
    }

    suspend fun signOut() {
        cancelRestoreTimeout()
        authGateway.signOut()
        startupPhase = AuthStartupPhase.ACTIVE
        _uiState.value = AuthUiState.SignedOut
    }

    fun completeTemporarySkipLogin(user: User) {
        authGateway.saveLocalUser(user)
        publishAuthenticated(user, AuthSessionHealth.Healthy)
    }

    private fun handleRestoreResult(result: SessionRestoreResult) {
        hasRestoreCompleted = true
        when (result) {
            is SessionRestoreResult.Authenticated -> {
                publishAuthenticated(result.user, AuthSessionHealth.Healthy)
            }

            SessionRestoreResult.NoSession -> publishLocalReauthRequiredOrSignedOut()
            SessionRestoreResult.Deferred -> handleDeferredRestore()
        }
    }

    private fun handleDeferredRestore() {
        when (val observedState = latestObservedState) {
            is ObservedSessionState.Authenticated -> {
                publishAuthenticated(observedState.user, AuthSessionHealth.Healthy)
            }

            ObservedSessionState.NoSession -> publishLocalReauthRequiredOrSignedOut()
            ObservedSessionState.Initializing -> scheduleRestoreTimeout()
        }
    }

    private fun applyBootstrappingSessionState(observedState: ObservedSessionState) {
        when (observedState) {
            is ObservedSessionState.Authenticated -> {
                publishAuthenticated(observedState.user, AuthSessionHealth.Healthy)
            }

            ObservedSessionState.NoSession -> publishLocalReauthRequiredOrSignedOut()
            ObservedSessionState.Initializing -> Unit
        }
    }

    private fun applyActiveSessionState(observedState: ObservedSessionState) {
        when (observedState) {
            is ObservedSessionState.Authenticated -> {
                publishAuthenticated(observedState.user, AuthSessionHealth.Healthy)
            }

            ObservedSessionState.NoSession -> {
                updateCurrentUserHealth(AuthSessionHealth.ReauthenticationRequired)
                    ?: publishSignedOut()
            }

            ObservedSessionState.Initializing -> Unit
        }
    }

    private fun applyAuthSignal(signal: AuthSignal) {
        when (signal) {
            AuthSignal.SessionRecovered -> {
                updateCurrentUserHealth(AuthSessionHealth.Healthy)
            }

            AuthSignal.TransientFailure -> {
                updateCurrentUserHealth(AuthSessionHealth.Degraded)
            }

            AuthSignal.ReauthenticationRequired -> {
                updateCurrentUserHealth(AuthSessionHealth.ReauthenticationRequired)
            }
        }
    }

    private fun scheduleRestoreTimeout() {
        cancelRestoreTimeout()
        if (restoreTimeoutMs <= 0L) {
            handleRestoreTimeout()
            return
        }
        val scope = coordinatorScope ?: return
        restoreTimeoutJob = scope.launch {
            delay(restoreTimeoutMs)
            handleRestoreTimeout()
        }
    }

    private fun handleRestoreTimeout() {
        if (startupPhase != AuthStartupPhase.BOOTSTRAPPING) return
        publishLocalReauthRequiredOrSignedOut()
    }

    private fun publishLocalReauthRequiredOrSignedOut() {
        cachedUser?.let {
            publishAuthenticated(it, AuthSessionHealth.ReauthenticationRequired)
        } ?: publishSignedOut()
    }

    private fun updateCurrentUserHealth(sessionHealth: AuthSessionHealth): AuthUiState.Authenticated? {
        val currentUser = _uiState.value.currentUserOrNull() ?: return null
        publishAuthenticated(currentUser, sessionHealth)
        return _uiState.value as? AuthUiState.Authenticated
    }

    private fun publishAuthenticated(user: User, sessionHealth: AuthSessionHealth) {
        cancelRestoreTimeout()
        startupPhase = AuthStartupPhase.ACTIVE
        _uiState.value = AuthUiState.Authenticated(
            user = user,
            sessionHealth = sessionHealth,
        )
    }

    private fun publishSignedOut() {
        cancelRestoreTimeout()
        startupPhase = AuthStartupPhase.ACTIVE
        _uiState.value = AuthUiState.SignedOut
    }

    private fun cancelRestoreTimeout() {
        restoreTimeoutJob?.cancel()
        restoreTimeoutJob = null
    }

    companion object {
        const val DEFAULT_AUTH_RESTORE_TIMEOUT_MS = 1_500L
    }
}
