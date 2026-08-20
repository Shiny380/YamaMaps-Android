package com.dmcdev.yama.subscriptions

import com.dmcdev.yama.offline.NavRegion
import org.junit.Assert.assertEquals
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds
import java.time.Instant

class EntitlementPolicyTest {

    @Test
    fun canOpenRegion_blocksProRegionForFreeUser() {
        val region = navRegion()

        assertEquals(false, EntitlementPolicy.canOpenRegion(region, UserEntitlements.Free))
        assertEquals(true, EntitlementPolicy.isRegionLocked(region, UserEntitlements.Free))
    }

    @Test
    fun canOpenRegion_allowsProRegionForProUser() {
        val region = navRegion()
        val entitlements = UserEntitlements(
            isPro = true,
            expiresAt = Instant.parse("2999-01-01T00:00:00Z"),
            productId = "pro",
        )

        assertEquals(true, EntitlementPolicy.canOpenRegion(region, entitlements))
        assertEquals(false, EntitlementPolicy.isRegionLocked(region, entitlements))
    }

    private fun navRegion() = NavRegion(
        id = "region-1",
        name = "Region",
        bounds = LatLngBounds.from(1.0, 2.0, 0.0, -1.0),
        available = true,
        access = EntitlementAccessLevel.PRO,
    )
}
