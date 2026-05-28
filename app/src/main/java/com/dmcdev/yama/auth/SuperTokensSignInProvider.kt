package com.dmcdev.yama.auth

class SuperTokensSignInProvider : SignInProvider {

    override suspend fun requestEmailOtp(email: String): OtpChallenge {
        return requestPasswordlessEmailOtp(email)
    }

    override suspend fun verifyEmailOtp(
        email: String,
        otpCode: String,
        challenge: OtpChallenge
    ): User {
        val result = verifyPasswordlessEmailOtp(email, otpCode, challenge)
        UserManager.saveUser(result.user)
        UserManager.saveTokens(result.tokens)
        return result.user
    }

    override suspend fun signInWithGoogle(idToken: String): User {
        val result = signInWithGoogleIdToken(idToken)
        UserManager.saveUser(result.user)
        UserManager.saveTokens(result.tokens)
        return result.user
    }

    override suspend fun signOut() {
        signOutFromBackend()
    }
}
