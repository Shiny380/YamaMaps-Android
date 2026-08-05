package com.dmcdev.yama.subscriptions

import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.offline.NavRegion

object EntitlementPolicy {
    fun canAccess(
        accessLevel: EntitlementAccessLevel,
        entitlements: UserEntitlements,
    ): Boolean = entitlements.allows(accessLevel)

    fun canAccess(
        group: LayerGroup,
        entitlements: UserEntitlements,
    ): Boolean = canAccess(group.access, entitlements)

    fun canOpenRegion(
        region: NavRegion,
        entitlements: UserEntitlements,
    ): Boolean = region.available && canAccess(region.access, entitlements)

    fun isRegionLocked(
        region: NavRegion,
        entitlements: UserEntitlements,
    ): Boolean = region.available && !canAccess(region.access, entitlements)

    fun isLayerGroupLocked(
        group: LayerGroup,
        entitlements: UserEntitlements,
    ): Boolean = !canAccess(group, entitlements)
}
