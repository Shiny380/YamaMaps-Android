package com.dmcdev.yama.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.StateFlow

class AuthViewModel(
    private val coordinator: AuthStateCoordinator,
) : ViewModel() {
    val uiState: StateFlow<AuthUiState> = coordinator.uiState

    init {
        coordinator.start(viewModelScope)
    }

    suspend fun requestEmailOtp(email: String): OtpChallenge {
        return coordinator.requestEmailOtp(email)
    }

    suspend fun verifyEmailOtp(
        email: String,
        otpCode: String,
        challenge: OtpChallenge,
    ): User {
        return coordinator.verifyEmailOtp(email, otpCode, challenge)
    }

    suspend fun signInWithGoogle(googleIdToken: GoogleIdTokenResult): User {
        return coordinator.signInWithGoogle(googleIdToken)
    }

    suspend fun signOut() {
        coordinator.signOut()
    }

    fun completeTemporarySkipLogin(user: User) {
        coordinator.completeTemporarySkipLogin(user)
    }

    companion object {
        fun factory(
            authGateway: AuthGateway = SupabaseAuthGateway(),
            restoreTimeoutMs: Long = AuthStateCoordinator.DEFAULT_AUTH_RESTORE_TIMEOUT_MS,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AuthViewModel(
                    coordinator = AuthStateCoordinator(
                        authGateway = authGateway,
                        restoreTimeoutMs = restoreTimeoutMs,
                    )
                )
            }
        }
    }
}
