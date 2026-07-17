package com.dmcdev.yama.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthViewModelStateResolutionTest {
    @Test
    fun startup_ignoresEarlyNoSessionUntilRestoreCompletesThenAuthenticates() = runBlocking {
        val restoreCompletion = CompletableDeferred<SessionRestoreResult>()
        val gateway = FakeAuthGateway(
            cachedUser = cachedUser,
            restoreAction = { restoreCompletion.await() },
        )
        val coordinator = AuthStateCoordinator(gateway, restoreTimeoutMs = 50)

        coordinator.start(testScope())
        gateway.emitSessionState(ObservedSessionState.NoSession)
        restoreCompletion.complete(SessionRestoreResult.Authenticated(restoredUser))

        awaitState(coordinator.uiState) {
            it == AuthUiState.Authenticated(restoredUser, AuthSessionHealth.Healthy)
        }

        assertEquals(
            AuthUiState.Authenticated(restoredUser, AuthSessionHealth.Healthy),
            coordinator.uiState.value,
        )
    }

    @Test
    fun deferredRestore_timesOutToCachedUserWithoutLoggingOut() = runBlocking {
        val gateway = FakeAuthGateway(
            cachedUser = cachedUser,
            restoreAction = { SessionRestoreResult.Deferred },
        )
        val coordinator = AuthStateCoordinator(gateway, restoreTimeoutMs = 25)

        coordinator.start(testScope())

        awaitState(coordinator.uiState) {
            it == AuthUiState.Authenticated(cachedUser, AuthSessionHealth.ReauthenticationRequired)
        }

        assertEquals(
            AuthUiState.Authenticated(cachedUser, AuthSessionHealth.ReauthenticationRequired),
            coordinator.uiState.value,
        )
        assertEquals(0, gateway.signOutCalls)
    }

    @Test
    fun deferredRestore_withoutCachedUser_timesOutToSignedOut() = runBlocking {
        val gateway = FakeAuthGateway(
            cachedUser = null,
            restoreAction = { SessionRestoreResult.Deferred },
        )
        val coordinator = AuthStateCoordinator(gateway, restoreTimeoutMs = 25)

        coordinator.start(testScope())

        awaitState(coordinator.uiState) { it == AuthUiState.SignedOut }

        assertTrue(coordinator.uiState.value === AuthUiState.SignedOut)
    }

    @Test
    fun noSessionObservation_keepsSignedInUserAndMarksReauthRequired() = runBlocking {
        val gateway = FakeAuthGateway(
            cachedUser = cachedUser,
            restoreAction = { SessionRestoreResult.Authenticated(restoredUser) },
        )
        val coordinator = AuthStateCoordinator(gateway, restoreTimeoutMs = 50)

        coordinator.start(testScope())
        awaitState(coordinator.uiState) {
            it == AuthUiState.Authenticated(restoredUser, AuthSessionHealth.Healthy)
        }

        gateway.emitSessionState(ObservedSessionState.NoSession)
        awaitState(coordinator.uiState) {
            it == AuthUiState.Authenticated(
                restoredUser,
                AuthSessionHealth.ReauthenticationRequired
            )
        }

        assertEquals(
            AuthUiState.Authenticated(restoredUser, AuthSessionHealth.ReauthenticationRequired),
            coordinator.uiState.value,
        )
    }

    @Test
    fun authSignal_transientFailure_keepsSignedInUserAndMarksDegraded() = runBlocking {
        val gateway = FakeAuthGateway(
            cachedUser = cachedUser,
            restoreAction = { SessionRestoreResult.Authenticated(restoredUser) },
        )
        val coordinator = AuthStateCoordinator(gateway, restoreTimeoutMs = 50)

        coordinator.start(testScope())
        awaitState(coordinator.uiState) {
            it == AuthUiState.Authenticated(restoredUser, AuthSessionHealth.Healthy)
        }

        gateway.emitAuthSignal(AuthSignal.TransientFailure)
        awaitState(coordinator.uiState) {
            it == AuthUiState.Authenticated(restoredUser, AuthSessionHealth.Degraded)
        }

        assertEquals(
            AuthUiState.Authenticated(restoredUser, AuthSessionHealth.Degraded),
            coordinator.uiState.value,
        )
    }

    @Test
    fun authSignal_terminalFailure_keepsSignedInUserAndMarksReauthRequired() = runBlocking {
        val gateway = FakeAuthGateway(
            cachedUser = cachedUser,
            restoreAction = { SessionRestoreResult.Authenticated(restoredUser) },
        )
        val coordinator = AuthStateCoordinator(gateway, restoreTimeoutMs = 50)

        coordinator.start(testScope())
        awaitState(coordinator.uiState) {
            it == AuthUiState.Authenticated(restoredUser, AuthSessionHealth.Healthy)
        }

        gateway.emitAuthSignal(AuthSignal.ReauthenticationRequired)
        awaitState(coordinator.uiState) {
            it == AuthUiState.Authenticated(
                restoredUser,
                AuthSessionHealth.ReauthenticationRequired
            )
        }

        assertEquals(
            AuthUiState.Authenticated(restoredUser, AuthSessionHealth.ReauthenticationRequired),
            coordinator.uiState.value,
        )
    }

    @Test
    fun signOut_callsGatewayAndUpdatesState() = runBlocking {
        val gateway = FakeAuthGateway(
            cachedUser = cachedUser,
            restoreAction = { SessionRestoreResult.Authenticated(restoredUser) },
        )
        val coordinator = AuthStateCoordinator(gateway, restoreTimeoutMs = 50)

        coordinator.start(testScope())
        awaitState(coordinator.uiState) {
            it == AuthUiState.Authenticated(restoredUser, AuthSessionHealth.Healthy)
        }

        coordinator.signOut()

        assertTrue(coordinator.uiState.value === AuthUiState.SignedOut)
        assertEquals(1, gateway.signOutCalls)
    }

    private fun testScope(): CoroutineScope {
        return CoroutineScope(Job() + Dispatchers.Unconfined)
    }

    private suspend fun awaitState(
        state: StateFlow<AuthUiState>,
        predicate: (AuthUiState) -> Boolean,
    ) {
        withTimeout(1_000) {
            while (!predicate(state.value)) {
                delay(5)
            }
        }
    }

    private class FakeAuthGateway(
        private val cachedUser: User?,
        private val restoreAction: suspend () -> SessionRestoreResult,
    ) : AuthGateway {
        private val sessionStates = MutableSharedFlow<ObservedSessionState>(replay = 1)
        private val authSignals = MutableSharedFlow<AuthSignal>()

        var signOutCalls = 0
            private set

        init {
            sessionStates.tryEmit(ObservedSessionState.Initializing)
        }

        override fun cachedUser(): User? = cachedUser

        override fun observeSessionState(): Flow<ObservedSessionState> =
            sessionStates.asSharedFlow()

        override fun observeAuthSignals(): Flow<AuthSignal> = authSignals.asSharedFlow()

        override fun saveLocalUser(user: User) = Unit

        override suspend fun restoreSession(): SessionRestoreResult = restoreAction()

        override suspend fun requestEmailOtp(email: String): OtpChallenge {
            return OtpChallenge(email)
        }

        override suspend fun verifyEmailOtp(
            email: String,
            otpCode: String,
            challenge: OtpChallenge,
        ): User {
            return restoredUser
        }

        override suspend fun signInWithGoogle(googleIdToken: GoogleIdTokenResult): User {
            return restoredUser
        }

        override suspend fun signOut() {
            signOutCalls += 1
        }

        suspend fun emitSessionState(state: ObservedSessionState) {
            sessionStates.emit(state)
        }

        suspend fun emitAuthSignal(signal: AuthSignal) {
            authSignals.emit(signal)
        }
    }

    companion object {
        private val cachedUser = User(
            id = "cached-user",
            displayName = "Cached",
            email = "cached@example.com",
        )
        private val restoredUser = User(
            id = "restored-user",
            displayName = "Restored",
            email = "restored@example.com",
        )
    }
}
