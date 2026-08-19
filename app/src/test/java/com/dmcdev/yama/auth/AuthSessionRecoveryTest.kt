package com.dmcdev.yama.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthSessionRecoveryTest {

    @Test
    fun detectsTransitionToHealthySession() {
        assertTrue(didRecoverSession(AuthSessionHealth.Initializing, AuthSessionHealth.Healthy))
        assertTrue(
            didRecoverSession(
                AuthSessionHealth.ReauthenticationRequired,
                AuthSessionHealth.Healthy
            )
        )
    }

    @Test
    fun ignoresInitialAndRepeatedHealthySession() {
        assertFalse(didRecoverSession(AuthSessionHealth.Healthy, AuthSessionHealth.Healthy))
        assertFalse(didRecoverSession(AuthSessionHealth.Initializing, AuthSessionHealth.Degraded))
    }
}
