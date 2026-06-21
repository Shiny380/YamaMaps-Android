package com.dmcdev.yama.auth

interface SignInProvider {
    suspend fun restoreSession(): User?
    suspend fun requestEmailOtp(email: String): OtpChallenge
    suspend fun verifyEmailOtp(email: String, otpCode: String, challenge: OtpChallenge): User
    suspend fun signInWithGoogle(googleIdToken: GoogleIdTokenResult): User
    suspend fun signOut()
}

data class OtpChallenge(
    val email: String,
)
