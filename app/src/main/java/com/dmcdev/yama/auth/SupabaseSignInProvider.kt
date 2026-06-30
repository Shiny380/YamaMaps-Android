package com.dmcdev.yama.auth

class SupabaseSignInProvider : SignInProvider {
    override suspend fun restoreSession(): User? {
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
        val challengeEmail = challenge.email
        return SupabaseAuthRepository.verifyEmailOtp(
            email = challengeEmail,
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
