package com.dmcdev.yama.auth

interface SignInProvider {
    suspend fun requestEmailOtp(email: String): OtpChallenge
    suspend fun verifyEmailOtp(email: String, otpCode: String, challenge: OtpChallenge): User
    suspend fun signInWithGoogle(idToken: String): User
    suspend fun signOut()
}

data class OtpChallenge(
    val deviceId: String,
    val preAuthSessionId: String,
    val email: String
)
