package com.example.mapapp.auth

import android.content.Context
import androidx.credentials.GetCredentialResponse

interface SignInProvider {
    suspend fun signIn(context: Context, isAuto: Boolean): GetCredentialResponse
    fun signOut(onSuccess: () -> Unit)
    suspend fun handleSignInResult(
        result: GetCredentialResponse,
        onSuccess: (User) -> Unit,
        onFailure: (Exception) -> Unit
    )
}

