package com.example.mapapp

import org.junit.Assert.assertEquals
import org.junit.Test

class MapRecordingEntryPolicyTest {
    @Test
    fun routeRecordingEntryRequiresAnActiveRegion() {
        assertEquals(
            RouteRecordingEntryGuardResult.NO_ACTIVE_REGION,
            resolveRouteRecordingEntryGuard(
                hasActiveRegion = false,
                hasRecordingDraft = false,
            ),
        )
    }

    @Test
    fun routeRecordingEntryAllowsExistingDraftWithoutLocationCheck() {
        assertEquals(
            RouteRecordingEntryGuardResult.ALLOW_EXISTING_DRAFT,
            resolveRouteRecordingEntryGuard(
                hasActiveRegion = true,
                hasRecordingDraft = true,
            ),
        )
    }

    @Test
    fun routeRecordingEntryRequiresFreshLocationCheckForNewDraft() {
        assertEquals(
            RouteRecordingEntryGuardResult.REQUIRES_LOCATION_CHECK,
            resolveRouteRecordingEntryGuard(
                hasActiveRegion = true,
                hasRecordingDraft = false,
            ),
        )
    }

    @Test
    fun activeRegionLocationValidationContinuesWhenResolvedLocationIsInsideRegion() {
        assertEquals(
            ActiveRegionLocationValidationResult.CONTINUE,
            resolveActiveRegionLocationValidationResult(
                hasResolvedLocation = true,
                isUserInsideActiveRegion = true,
            ),
        )
    }

    @Test
    fun activeRegionLocationValidationCancelsWhenResolvedLocationIsOutsideRegion() {
        assertEquals(
            ActiveRegionLocationValidationResult.CANCEL_OUTSIDE_ACTIVE_REGION,
            resolveActiveRegionLocationValidationResult(
                hasResolvedLocation = true,
                isUserInsideActiveRegion = false,
            ),
        )
    }

    @Test
    fun activeRegionLocationValidationShowsUnavailableWhenLocationCannotBeResolved() {
        assertEquals(
            ActiveRegionLocationValidationResult.LOCATION_UNAVAILABLE,
            resolveActiveRegionLocationValidationResult(
                hasResolvedLocation = false,
                isUserInsideActiveRegion = false,
            ),
        )
    }
}
