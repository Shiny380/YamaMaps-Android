package com.example.mapapp.auth

interface SignInProvider {
    suspend fun requestEmailOtp(email: String): OtpChallenge
    suspend fun verifyEmailOtp(email: String, otpCode: String, challenge: OtpChallenge): User
    fun signOut(onSuccess: () -> Unit)
}

data class OtpChallenge(
    val deviceId: String,
    val preAuthSessionId: String,
    val email: String
)
