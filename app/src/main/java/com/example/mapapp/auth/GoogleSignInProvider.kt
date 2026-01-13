package com.example.mapapp.auth

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import com.example.mapapp.BuildConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.util.UUID

class GoogleSignInProvider(private val context: Context) : SignInProvider {

    private val credentialManager = CredentialManager.create(context)
    private val coroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // Replace with your server client ID
    private val serverClientId = BuildConfig.GOOGLE_SERVER_CLIENT_ID

    override suspend fun signIn(context: Context, isAuto: Boolean): GetCredentialResponse {
        val rawNonce = UUID.randomUUID().toString()
        val bytes = rawNonce.toByteArray()
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(bytes)
        val nonce = digest.fold("") { str, it -> str + "%02x".format(it) }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(isAuto)
            .setServerClientId(serverClientId)
            .setNonce(nonce)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return credentialManager.getCredential(context, request)
    }


    override fun signOut(onSuccess: () -> Unit) {
        coroutineScope.launch {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
                Log.d("GoogleSignInProvider", "Credential state cleared.")
            } catch (e: Exception) {
                Log.e("GoogleSignInProvider", "Error clearing credential state.", e)
            } finally {
                UserManager.signOut()
                onSuccess()
            }
        }
    }

    override suspend fun handleSignInResult(
        result: GetCredentialResponse,
        onSuccess: (User) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val credential = result.credential
        val googleIdToken: String?
        val user: User?

        when (credential) {
            is GoogleIdTokenCredential -> {
                googleIdToken = credential.idToken
                user = User(
                    id = credential.id,
                    displayName = credential.displayName,
                    email = credential.id
                )
            }

            is CustomCredential -> {
                val data = credential.data
                val id =
                    data.getString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID")
                val displayName =
                    data.getString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_DISPLAY_NAME")
                googleIdToken =
                    data.getString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID_TOKEN")
                user = User(
                    id = id!!,
                    displayName = displayName,
                    email = id
                )
            }

            else -> {
                val credentialType = credential::class.java.name
                Log.e(
                    "GoogleSignInProvider",
                    "Unexpected credential type received: $credentialType"
                )
                onFailure(Exception("Unexpected credential type: $credentialType"))
                return
            }
        }

        if (googleIdToken != null) {
            authenticateWithServer(googleIdToken, { jwt ->
                user.idToken = jwt
                UserManager.saveUser(user)
                onSuccess(user)
            }, {
                onFailure(it)
            })
        } else {
            onFailure(Exception("ID Token is null"))
        }
    }
}