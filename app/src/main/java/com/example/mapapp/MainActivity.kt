package com.example.mapapp

import android.os.Bundle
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
import com.example.mapapp.auth.User
import com.example.mapapp.auth.EmailOtpSignInProvider
import com.example.mapapp.auth.OtpChallenge
import com.example.mapapp.auth.SignInProvider
import com.example.mapapp.auth.UserManager
import com.example.mapapp.ui.theme.MaplibreComposeTheme
import com.example.mapapp.utils.MapUiPreferencesStore
import com.example.mapapp.utils.validateEmailAddress
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UserManager.init(this)

        setContent {
            var mapUiPreferences by remember { mutableStateOf(MapUiPreferences()) }

            LaunchedEffect(Unit) {
                MapUiPreferencesStore.preferencesFlow(this@MainActivity).collect { persistedPreferences ->
                    mapUiPreferences = persistedPreferences
                }
            }

            MaplibreComposeTheme(activeColorPreset = mapUiPreferences.activeColorPreset) {
                var user by remember { mutableStateOf(UserManager.loadUser()) }
                var isLoggingOut by remember { mutableStateOf(false) }
                val coroutineScope = rememberCoroutineScope()
                val signInProvider: SignInProvider = remember { EmailOtpSignInProvider() }

                var email by remember { mutableStateOf("") }
                var otpCode by remember { mutableStateOf("") }
                var otpChallenge by remember { mutableStateOf<OtpChallenge?>(null) }
                var authError by remember { mutableStateOf<String?>(null) }
                var authLoading by remember { mutableStateOf(false) }
                val trimmedEmail = email.trim()
                val isEmailValid = validateEmailAddress(trimmedEmail)

                val signOut: () -> Unit = {
                    isLoggingOut = true
                    signInProvider.signOut {
                        user = null
                        isLoggingOut = false
                        email = ""
                        otpCode = ""
                        otpChallenge = null
                        authError = null
                        authLoading = false
                    }
                }

                val requestOtp: () -> Unit = {
                    if (!isEmailValid) {
                        authError = "Enter a valid email address"
                    } else {
                        authLoading = true
                        authError = null
                        coroutineScope.launch {
                            try {
                                otpChallenge = signInProvider.requestEmailOtp(trimmedEmail)
                            } catch (e: Exception) {
                                authError = e.message ?: "Unable to send one-time code"
                            } finally {
                                authLoading = false
                            }
                        }
                    }
                }

                val verifyOtp: () -> Unit = {
                    val challenge = otpChallenge
                    if (challenge == null) {
                        authError = "Request a one-time code first"
                    } else {
                        authLoading = true
                        authError = null
                        coroutineScope.launch {
                            try {
                                val signedInUser = signInProvider.verifyEmailOtp(
                                    email = trimmedEmail,
                                    otpCode = otpCode.trim(),
                                    challenge = challenge
                                )
                                user = signedInUser
                            } catch (e: Exception) {
                                authError = e.message ?: "Unable to verify one-time code"
                            } finally {
                                authLoading = false
                            }
                        }
                    }
                }

                val resetOtpFlow: () -> Unit = {
                    otpChallenge = null
                    otpCode = ""
                    authError = null
                }

                val skipLoginTemporarily: () -> Unit = {
                    val fallbackEmail = trimmedEmail.ifBlank { "temporary.user@local.test" }
                    val fakeUser = User(
                        id = "temporary-skip-user",
                        displayName = "Temporary User",
                        email = fallbackEmail
                    )
                    UserManager.saveUser(fakeUser)
                    user = fakeUser
                    authError = null
                    authLoading = false
                    otpChallenge = null
                    otpCode = ""
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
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
                            LoginScreen(
                                email = email,
                                otpCode = otpCode,
                                isEmailValid = isEmailValid,
                                awaitingOtp = otpChallenge != null,
                                isLoading = authLoading,
                                errorMessage = authError,
                                onEmailChanged = { email = it },
                                onOtpChanged = { otpCode = it.filter(Char::isDigit).take(8) },
                                onSendOtpClick = requestOtp,
                                onVerifyOtpClick = verifyOtp,
                                onResetClick = resetOtpFlow,
                                showTemporarySkipLogin = BuildConfig.ENABLE_TEMPORARY_LOGIN_SKIP,
                                onTemporarySkipLoginClick = skipLoginTemporarily,
                            )
                        }
                    }
                }
            }
        }
    }
}
