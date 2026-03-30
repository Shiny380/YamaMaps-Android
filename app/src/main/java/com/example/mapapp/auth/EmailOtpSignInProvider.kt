package com.example.mapapp.auth

class EmailOtpSignInProvider : SignInProvider {

    override suspend fun requestEmailOtp(email: String): OtpChallenge {
        return requestPasswordlessEmailOtp(email)
    }

    override suspend fun verifyEmailOtp(email: String, otpCode: String, challenge: OtpChallenge): User {
        val user = verifyPasswordlessEmailOtp(email, otpCode, challenge)
        UserManager.saveUser(user)
        return user
    }

    override fun signOut(onSuccess: () -> Unit) {
        UserManager.signOut()
        onSuccess()
    }
}
