package com.dmcdev.yama.map.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLocationPolicyTest {
    @Test
    fun locationButtonRequestsPermissionWhenPermissionMissing() {
        assertEquals(
            LocationButtonAction.REQUEST_PERMISSION,
            resolveLocationButtonAction(
                hasLocationPermission = false,
                hasFreshResolvedUserLocation = true,
                isUserInsideActiveRegion = true,
            ),
        )
    }

    @Test
    fun locationButtonRefreshesLocationWhenCurrentFixMissing() {
        assertEquals(
            LocationButtonAction.RESOLVE_CURRENT_LOCATION,
            resolveLocationButtonAction(
                hasLocationPermission = true,
                hasFreshResolvedUserLocation = false,
                isUserInsideActiveRegion = false,
            ),
        )
    }

    @Test
    fun locationButtonBlocksFollowWhenUserOutsideRegion() {
        assertEquals(
            LocationButtonAction.NOTIFY_OUTSIDE_REGION,
            resolveLocationButtonAction(
                hasLocationPermission = true,
                hasFreshResolvedUserLocation = true,
                isUserInsideActiveRegion = false,
            ),
        )
    }

    @Test
    fun locationButtonTogglesTrackingWhenPermissionAndLocationAreReady() {
        assertEquals(
            LocationButtonAction.TOGGLE_TRACKING,
            resolveLocationButtonAction(
                hasLocationPermission = true,
                hasFreshResolvedUserLocation = true,
                isUserInsideActiveRegion = true,
            ),
        )
    }

    @Test
    fun freshResolvedUserLocationRejectsFixOlderThanThreshold() {
        assertFalse(
            isFreshResolvedUserLocation(
                locationProvider = "gps",
                hasAccuracy = true,
                accuracyMeters = 8f,
                locationElapsedRealtimeNanos = 10_000_000_000L,
                nowElapsedRealtimeNanos = 30_000_000_000L,
            ),
        )
    }

    @Test
    fun freshResolvedUserLocationRejectsFixWithoutAccuracy() {
        assertFalse(
            isFreshResolvedUserLocation(
                locationProvider = "gps",
                hasAccuracy = false,
                accuracyMeters = 0f,
                locationElapsedRealtimeNanos = 10_000_000_000L,
                nowElapsedRealtimeNanos = 12_000_000_000L,
            ),
        )
    }

    @Test
    fun freshResolvedUserLocationAcceptsRecentAccurateFix() {
        assertTrue(
            isFreshResolvedUserLocation(
                locationProvider = "gps",
                hasAccuracy = true,
                accuracyMeters = 12f,
                locationElapsedRealtimeNanos = 17_000_000_000L,
                nowElapsedRealtimeNanos = 20_000_000_000L,
            ),
        )
    }

    @Test
    fun passiveTrackingUpdateResetsAndNotifiesOnFirstOutsideTransition() {
        val decision = resolvePassiveTrackingUpdateDecision(
            isTrackingActive = true,
            isUserInsideActiveRegion = false,
            hasShownOutsideRegionNotice = false,
        )

        assertTrue(decision.shouldResetTracking)
        assertTrue(decision.shouldNotifyOutsideRegion)
    }

    @Test
    fun passiveTrackingUpdateDoesNothingWhenAlreadyOutsideAndNotified() {
        val decision = resolvePassiveTrackingUpdateDecision(
            isTrackingActive = true,
            isUserInsideActiveRegion = false,
            hasShownOutsideRegionNotice = true,
        )

        assertFalse(decision.shouldResetTracking)
        assertFalse(decision.shouldNotifyOutsideRegion)
    }

    @Test
    fun passiveTrackingUpdateDoesNothingWhenTrackingInactive() {
        val decision = resolvePassiveTrackingUpdateDecision(
            isTrackingActive = false,
            isUserInsideActiveRegion = false,
            hasShownOutsideRegionNotice = false,
        )

        assertFalse(decision.shouldResetTracking)
        assertFalse(decision.shouldNotifyOutsideRegion)
    }

    @Test
    fun passiveFailureResetsTrackingAndShowsToastWhenFollowActiveAndNotYetShown() {
        val decision = resolvePassiveLocationFailureDecision(
            isTrackingActive = true,
            hasShownUnavailableNotice = false,
        )

        assertTrue(decision.shouldResetTracking)
        assertTrue(decision.shouldNotifyUnavailable)
    }

    @Test
    fun passiveFailureResetsTrackingWithoutSecondToastWhenAlreadyShown() {
        val decision = resolvePassiveLocationFailureDecision(
            isTrackingActive = true,
            hasShownUnavailableNotice = true,
        )

        assertTrue(decision.shouldResetTracking)
        assertFalse(decision.shouldNotifyUnavailable)
    }

    @Test
    fun passiveFailureDoesNothingWhenTrackingInactive() {
        val decision = resolvePassiveLocationFailureDecision(
            isTrackingActive = false,
            hasShownUnavailableNotice = false,
        )

        assertFalse(decision.shouldResetTracking)
        assertFalse(decision.shouldNotifyUnavailable)
    }
}
