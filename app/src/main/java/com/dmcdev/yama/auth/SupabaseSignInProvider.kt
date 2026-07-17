package com.dmcdev.yama.auth

import kotlinx.coroutines.flow.Flow

class SupabaseAuthGateway : AuthGateway {
    override fun cachedUser(): User? {
        return SupabaseAuthRepository.cachedUser()
    }

    override fun observeSessionState(): Flow<ObservedSessionState> {
        return SupabaseAuthRepository.observeSessionState()
    }

    override fun observeAuthSignals(): Flow<AuthSignal> {
        return SupabaseAuthRepository.observeAuthSignals()
    }

    override fun saveLocalUser(user: User) {
        UserManager.saveUser(user)
    }

    override suspend fun restoreSession(): SessionRestoreResult {
        return SupabaseAuthRepository.restoreSession()
    }

    override suspend fun requestEmailOtp(email: String): OtpChallenge {
        return SupabaseAuthRepository.requestEmailOtp(email)
    }

    @Suppress("UNUSED_PARAMETER")
    override suspend fun verifyEmailOtp(
        email: String,
        otpCode: String,
        challenge: OtpChallenge,
    ): User {
        return SupabaseAuthRepository.verifyEmailOtp(
            email = challenge.email,
            otpCode = otpCode,
        )
    }

    override suspend fun signInWithGoogle(googleIdToken: GoogleIdTokenResult): User {
        return SupabaseAuthRepository.signInWithGoogle(
            idToken = googleIdToken.idToken,
            nonce = googleIdToken.nonce,
        )
    }

    override suspend fun signOut() {
        SupabaseAuthRepository.signOut()
    }
}
