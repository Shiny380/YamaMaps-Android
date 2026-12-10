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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dmcdev.yama.auth.AuthUiState
import com.dmcdev.yama.auth.AuthViewModel
import com.dmcdev.yama.auth.GoogleCredentialSignInException
import com.dmcdev.yama.auth.OtpChallenge
import com.dmcdev.yama.auth.SupabaseClientProvider
import com.dmcdev.yama.auth.User
import com.dmcdev.yama.auth.UserManager
import com.dmcdev.yama.auth.clearGoogleCredentialState
import com.dmcdev.yama.auth.currentUserOrNull
import com.dmcdev.yama.auth.getGoogleIdToken
import com.dmcdev.yama.auth.isBootstrapping
import com.dmcdev.yama.auth.sessionHealth
import com.dmcdev.yama.draw.cloud.PendingGeoJsonShareLink
import com.dmcdev.yama.draw.cloud.PendingGeoJsonShareLinkStore
import com.dmcdev.yama.draw.cloud.isGeoJsonShareLinkIntentUrl
import com.dmcdev.yama.draw.cloud.parseGeoJsonShareLinkUrl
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
    private val pendingGeoJsonShareLinkState = mutableStateOf<PendingGeoJsonShareLink?>(null)
    private lateinit var pendingGeoJsonShareLinkStore: PendingGeoJsonShareLinkStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UserManager.init(this)
        SupabaseClientProvider.init(this)
        pendingGeoJsonShareLinkStore = PendingGeoJsonShareLinkStore(this)
        pendingGeoJsonShareLinkState.value = pendingGeoJsonShareLinkStore.load()
        queueGeoJsonShareLink(intent)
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
                val authViewModel: AuthViewModel = viewModel(
                    factory = AuthViewModel.factory()
                )
                val mapViewModel: MapViewModel = viewModel()
                val authState by authViewModel.uiState.collectAsState()
                var isLoggingOut by remember { mutableStateOf(false) }
                val coroutineScope = rememberCoroutineScope()
                val credentialManager = remember { CredentialManager.create(this@MainActivity) }

                var email by remember { mutableStateOf("") }
                var otpCode by remember { mutableStateOf("") }
                var otpChallenge by remember { mutableStateOf<OtpChallenge?>(null) }
                var authError by remember { mutableStateOf<String?>(null) }
                var authLoading by remember { mutableStateOf(false) }
                val trimmedEmail = email.trim()
                val isEmailValid = validateEmailAddress(trimmedEmail)

                fun resetAuthUiState() {
                    email = ""
                    otpCode = ""
                    otpChallenge = null
                    authError = null
                    authLoading = false
                }

                LaunchedEffect(authState) {
                    if (authState === AuthUiState.SignedOut) {
                        resetAuthUiState()
                    }
                }

                val currentAuthState = authState
                val displayedUser = currentAuthState.currentUserOrNull()
                val sessionHealth = currentAuthState.sessionHealth()
                val isAuthInitializing = currentAuthState.isBootstrapping()

                // Clear map selections only on a real sign-out, not when a Compose tree
                // is disposed during Activity recreation or process restoration.
                LaunchedEffect(currentAuthState) {
                    if (currentAuthState === AuthUiState.SignedOut) {
                        mapViewModel.onAuthenticatedUserChanged(null)
                    }
                }

                val signOut: () -> Unit = {
                    isLoggingOut = true
                    coroutineScope.launch {
                        try {
                            authViewModel.signOut()
                            clearGoogleCredentialState(credentialManager)
                        } finally {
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
                            authViewModel.signInWithGoogle(googleIdToken)
                            Log.d(
                                authLogTag,
                                "Google backend sign-in success"
                            )
                            otpChallenge = null
                            otpCode = ""
                        } catch (e: GetCredentialCancellationException) {
                            Log.w(authLogTag, "Google sign-in canceled")
                            authError = "Google sign-in canceled"
                        } catch (e: GoogleCredentialSignInException) {
                            Log.e(authLogTag, "Google credential step failed (${e.javaClass.simpleName})")
                            authError = e.message ?: e::class.java.simpleName
                        } catch (e: Exception) {
                            Log.e(authLogTag, "Google sign-in failed (${e.javaClass.simpleName})")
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
                                otpChallenge = authViewModel.requestEmailOtp(trimmedEmail)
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
                                authViewModel.verifyEmailOtp(
                                    email = trimmedEmail,
                                    otpCode = otpCode.trim(),
                                    challenge = challenge,
                                )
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
                        email = fallbackEmail,
                    )
                    authViewModel.completeTemporarySkipLogin(fakeUser)
                    resetAuthUiState()
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    when {
                        (isAuthInitializing && displayedUser == null) || isLoggingOut -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }

                        displayedUser != null -> {
                            MainScreen(
                                user = displayedUser,
                                mapViewModel = mapViewModel,
                                sessionHealth = sessionHealth,
                                onSignOut = signOut,
                                pendingExternalFileOpenRequest = pendingExternalFileOpenRequestState.value,
                                pendingGeoJsonShareLink = pendingGeoJsonShareLinkState.value,
                                onGeoJsonShareLinkConsumed = { handledLink ->
                                    if (pendingGeoJsonShareLinkState.value == handledLink) {
                                        pendingGeoJsonShareLinkStore.clear()
                                        pendingGeoJsonShareLinkState.value = null
                                    }
                                },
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
        queueGeoJsonShareLink(intent)
        queueExternalFileOpenRequest(intent)
    }

    private fun queueGeoJsonShareLink(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val rawUrl = intent.dataString ?: return
        if (!isGeoJsonShareLinkIntentUrl(rawUrl)) return

        val link = parseGeoJsonShareLinkUrl(rawUrl)
        if (link == null) {
            pendingGeoJsonShareLinkStore.clear()
            pendingGeoJsonShareLinkState.value = null
            Toast.makeText(this, "Invalid share link.", Toast.LENGTH_SHORT).show()
            return
        }
        pendingGeoJsonShareLinkStore.save(link)
        pendingGeoJsonShareLinkState.value = link
    }

    private fun queueExternalFileOpenRequest(intent: Intent?) {
        if (isGeoJsonShareLinkIntentUrl(intent?.dataString)) return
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
