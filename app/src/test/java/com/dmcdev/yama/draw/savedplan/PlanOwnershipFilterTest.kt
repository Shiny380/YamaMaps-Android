package com.dmcdev.yama.draw.savedplan

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudState
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanOwnershipFilterTest {
    @Test
    fun localPlansMatchMineAndSharedFilters() {
        val owned = savedCanvas(ownerUserId = "user-1")
        val shared = savedCanvas(ownerUserId = "owner-1")

        assertTrue(owned.matchesPlanOwnershipFilter(PlanOwnershipFilter.ALL))
        assertTrue(owned.matchesPlanOwnershipFilter(PlanOwnershipFilter.MINE))
        assertFalse(owned.matchesPlanOwnershipFilter(PlanOwnershipFilter.SHARED))

        assertTrue(shared.matchesPlanOwnershipFilter(PlanOwnershipFilter.ALL))
        assertFalse(shared.matchesPlanOwnershipFilter(PlanOwnershipFilter.MINE))
        assertTrue(shared.matchesPlanOwnershipFilter(PlanOwnershipFilter.SHARED))
    }

    @Test
    fun cloudPlansMatchMineAndSharedFilters() {
        val owned = cloudPlan(ownerUserId = "user-1")
        val shared = cloudPlan(ownerUserId = "owner-1")

        assertTrue(owned.matchesPlanOwnershipFilter(PlanOwnershipFilter.MINE, "user-1"))
        assertFalse(owned.matchesPlanOwnershipFilter(PlanOwnershipFilter.SHARED, "user-1"))

        assertFalse(shared.matchesPlanOwnershipFilter(PlanOwnershipFilter.MINE, "user-1"))
        assertTrue(shared.matchesPlanOwnershipFilter(PlanOwnershipFilter.SHARED, "user-1"))
    }

    private fun savedCanvas(ownerUserId: String): SavedCanvas = SavedCanvas(
        id = "canvas-$ownerUserId",
        userId = "user-1",
        regionId = "region-1",
        info = CanvasInfo(title = "Plan"),
        createdAtEpochMs = 1,
        updatedAtEpochMs = 1,
        drawings = emptyList(),
        cloud = SavedCanvasCloudState(
            syncEnabled = true,
            cloudDocumentId = "doc-$ownerUserId",
            ownerUserId = ownerUserId,
            permission = GeoJsonDocumentPermission.VIEWER,
        ),
    )

    private fun cloudPlan(ownerUserId: String): GeoJsonPrivateDocumentListItem =
        GeoJsonPrivateDocumentListItem(
            documentId = "doc-$ownerUserId",
            ownerUserId = ownerUserId,
            name = "Plan",
            version = 1,
            permission = GeoJsonDocumentPermission.VIEWER,
            sizeBytes = 1,
        )
}
