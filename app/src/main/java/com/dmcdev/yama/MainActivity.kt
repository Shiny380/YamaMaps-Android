package com.dmcdev.yama

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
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
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.dmcdev.yama.auth.GoogleCredentialSignInException
import com.dmcdev.yama.auth.OtpChallenge
import com.dmcdev.yama.auth.SignInProvider
import com.dmcdev.yama.auth.SupabaseClientProvider
import com.dmcdev.yama.auth.SupabaseSignInProvider
import com.dmcdev.yama.auth.User
import com.dmcdev.yama.auth.UserManager
import com.dmcdev.yama.auth.clearGoogleCredentialState
import com.dmcdev.yama.auth.getGoogleIdToken
import com.dmcdev.yama.files.ExternalFileOpenRequest
import com.dmcdev.yama.files.isUnsupportedExternalFileOpenIntent
import com.dmcdev.yama.files.parseExternalFileOpenRequest
import com.dmcdev.yama.map.featureTypel.MapUiPreferences
import com.dmcdev.yama.ui.theme.MaplibreComposeTheme
import com.dmcdev.yama.utils.MapUiPreferencesStore
import com.dmcdev.yama.utils.validateEmailAddress
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val authLogTag = "AuthFlow"
    private var lastExternalFileOpenFingerprint: String? = null
    private var lastExternalFileOpenAtMillis: Long = 0L
    private var nextExternalFileOpenRequestId: Long = 0L
    private val pendingExternalFileOpenRequestState = mutableStateOf<ExternalFileOpenRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UserManager.init(this)
        SupabaseClientProvider.init(this)
        queueExternalFileOpenRequest(intent)

        setContent {
            var mapUiPreferences by remember { mutableStateOf(MapUiPreferences()) }

            LaunchedEffect(Unit) {
                MapUiPreferencesStore.preferencesFlow(this@MainActivity)
                    .collect { persistedPreferences ->
                        mapUiPreferences = persistedPreferences
                    }
            }

            MaplibreComposeTheme(activeColorPreset = mapUiPreferences.activeColorPreset) {
                var user by remember { mutableStateOf<User?>(null) }
                var isAuthInitializing by remember { mutableStateOf(true) }
                var isLoggingOut by remember { mutableStateOf(false) }
                val coroutineScope = rememberCoroutineScope()
                val credentialManager = remember { CredentialManager.create(this@MainActivity) }
                val signInProvider: SignInProvider = remember { SupabaseSignInProvider() }

                var email by remember { mutableStateOf("") }
                var otpCode by remember { mutableStateOf("") }
                var otpChallenge by remember { mutableStateOf<OtpChallenge?>(null) }
                var authError by remember { mutableStateOf<String?>(null) }
                var authLoading by remember { mutableStateOf(false) }
                val trimmedEmail = email.trim()
                val isEmailValid = validateEmailAddress(trimmedEmail)

                LaunchedEffect(signInProvider) {
                    authError = null
                    user = signInProvider.restoreSession()
                    isAuthInitializing = false
                }

                fun resetAuthUiState() {
                    email = ""
                    otpCode = ""
                    otpChallenge = null
                    authError = null
                    authLoading = false
                }

                val signOut: () -> Unit = {
                    isLoggingOut = true
                    coroutineScope.launch {
                        try {
                            signInProvider.signOut()
                            clearGoogleCredentialState(credentialManager)
                        } finally {
                            user = null
                            isLoggingOut = false
                            resetAuthUiState()
                        }
                    }
                }

                val signInWithGoogle: () -> Unit = {
                    authLoading = true
                    authError = null
                    coroutineScope.launch {
                        try {
                            Log.d(authLogTag, "Google sign-in button tapped")
                            val googleIdToken = getGoogleIdToken(
                                credentialManager = credentialManager,
                                context = this@MainActivity,
                            )
                            Log.d(
                                authLogTag,
                                "Google ID token acquired. length=${googleIdToken.idToken.length}"
                            )
                            val signedInUser = signInProvider.signInWithGoogle(googleIdToken)
                            Log.d(
                                authLogTag,
                                "Google backend sign-in success for ${signedInUser.email}"
                            )
                            user = signedInUser
                            otpChallenge = null
                            otpCode = ""
                        } catch (e: GetCredentialCancellationException) {
                            Log.w(authLogTag, "Google sign-in canceled", e)
                            authError = "Google sign-in canceled"
                        } catch (e: GoogleCredentialSignInException) {
                            Log.e(authLogTag, "Google credential step failed", e)
                            authError = e.message ?: e::class.java.simpleName
                        } catch (e: Exception) {
                            Log.e(authLogTag, "Google sign-in failed", e)
                            authError = e.message ?: e::class.java.simpleName
                        } finally {
                            authLoading = false
                        }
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
                    isAuthInitializing = false
                    resetAuthUiState()
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when {
                        isAuthInitializing || isLoggingOut -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }

                        user != null -> {
                            val signedInUser = requireNotNull(user)
                            MainScreen(
                                user = signedInUser,
                                onSignOut = signOut,
                                pendingExternalFileOpenRequest = pendingExternalFileOpenRequestState.value,
                            )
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
                                onGoogleSignInClick = signInWithGoogle,
                                onSendOtpClick = requestOtp,
                                onVerifyOtpClick = verifyOtp,
                                onResetClick = resetOtpFlow,
                                showTemporarySkipLogin = BuildConfig.DEBUG_BUILD,
                                onTemporarySkipLoginClick = skipLoginTemporarily,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        queueExternalFileOpenRequest(intent)
    }

    private fun queueExternalFileOpenRequest(intent: Intent?) {
        if (isUnsupportedExternalFileOpenIntent(intent)) {
            pendingExternalFileOpenRequestState.value = null
            Toast.makeText(this, "Unsupported file type.", Toast.LENGTH_SHORT).show()
            return
        }
        val request = parseExternalFileOpenRequest(intent) ?: return
        val now = SystemClock.elapsedRealtime()
        val isImmediateDuplicate =
            request.requestToken == lastExternalFileOpenFingerprint &&
                    now - lastExternalFileOpenAtMillis < EXTERNAL_FILE_OPEN_DUPLICATE_WINDOW_MS
        if (isImmediateDuplicate) return

        lastExternalFileOpenFingerprint = request.requestToken
        lastExternalFileOpenAtMillis = now
        pendingExternalFileOpenRequestState.value = request.copy(
            requestToken = "${request.requestToken}#${nextExternalFileOpenRequestId++}",
        )
    }

    private companion object {
        const val EXTERNAL_FILE_OPEN_DUPLICATE_WINDOW_MS = 1_000L
    }
}
