package com.dmcdev.yama.auth

internal fun AuthUiState.isReauthenticationRequired(): Boolean {
    return when (this) {
        is AuthUiState.Authenticated -> sessionHealth === AuthSessionHealth.ReauthenticationRequired
        is AuthUiState.Starting -> sessionHealth === AuthSessionHealth.ReauthenticationRequired
        AuthUiState.SignedOut -> false
    }
}

internal fun AuthUiState.isSessionDegraded(): Boolean {
    return when (this) {
        is AuthUiState.Authenticated -> {
            sessionHealth === AuthSessionHealth.Degraded ||
                    sessionHealth === AuthSessionHealth.ReauthenticationRequired
        }

        is AuthUiState.Starting -> {
            sessionHealth === AuthSessionHealth.Degraded ||
                    sessionHealth === AuthSessionHealth.ReauthenticationRequired
        }

        AuthUiState.SignedOut -> false
    }
}
