package com.example.mapapp

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.GetCredentialResponse
import com.example.mapapp.auth.GoogleSignInProvider
import com.example.mapapp.auth.SignInProvider
import com.example.mapapp.auth.UserManager
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UserManager.init(this)

        setContent {
            var user by remember { mutableStateOf(UserManager.loadUser()) }
            var isLoggingOut by remember { mutableStateOf(false) }
            val context = LocalContext.current
            val coroutineScope = rememberCoroutineScope()
            val signInProvider: SignInProvider = remember { GoogleSignInProvider(context) }

            val handleSignInResult = { result: GetCredentialResponse ->
                coroutineScope.launch {
                    signInProvider.handleSignInResult(
                        result = result,
                        onSuccess = { newUser -> user = newUser },
                        onFailure = { e -> e.printStackTrace() }
                    )
                }
            }

            val signInManually: () -> Unit = {
                coroutineScope.launch {
                    try {
                        val result = signInProvider.signIn(context, isAuto = false)
                        handleSignInResult(result)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }

            val signOut: () -> Unit = {
                isLoggingOut = true
                signInProvider.signOut {
                    user = null
                    isLoggingOut = false
                }
            }

            // A surface container using the 'background' color from the theme
            Surface(
                modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background
            ) {
                when {
                    isLoggingOut -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    user != null -> {
                        MainScreen(user = user, onSignOut = signOut)
                    }

                    else -> {
                        // Attempt automatic sign-in when the LoginScreen is first composed
                        LaunchedEffect(Unit) {
                            try {
                                val result = signInProvider.signIn(context, isAuto = true)
                                handleSignInResult(result)
                            } catch (e: Exception) {
                                // This is expected if the user has no saved credentials or cancels.
                                Log.d(
                                    "OneTap",
                                    "One-tap sign-in failed or was not available: ${e.message}"
                                )
                            }
                        }
                        LoginScreen(onLoginClick = signInManually)
                    }
                }
            }
        }
    }
}

