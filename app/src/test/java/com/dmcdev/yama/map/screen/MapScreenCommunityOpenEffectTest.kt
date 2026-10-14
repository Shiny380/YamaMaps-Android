package com.dmcdev.yama.map.screen

import com.dmcdev.yama.cloud.CloudOnlyPlanOrigin
import com.dmcdev.yama.cloud.TransientMapOpenTarget
import com.dmcdev.yama.cloud.TransientPlan
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapScreenCommunityOpenEffectTest {
    @Test
    fun transientPlanOpen_waitsForTargetCanvasRegionToFinishLoading() {
        val target = TransientMapOpenTarget.Plan(
            TransientPlan(
                cloudDocumentId = "cloud-plan",
                regionId = "target-region",
                title = "Plan",
                notes = "",
                drawings = emptyList(),
            )
        )

        assertFalse(isTransientPlanOpenReady(target, loadedCanvasRegionId = "old-region"))
        assertTrue(isTransientPlanOpenReady(target, loadedCanvasRegionId = "target-region"))
    }

    @Test
    fun sharedPlanInfo_autoOpensOnlyForNonOwnerWithNotes() {
        assertTrue(
            shouldAutoOpenSharedPlanInfo(
                notes = "Meet at the upper car park.",
                ownerUserId = "owner",
                currentUserId = "viewer",
            )
        )
        assertFalse(
            shouldAutoOpenSharedPlanInfo(
                notes = "Meet at the upper car park.",
                ownerUserId = "owner",
                currentUserId = "owner",
            )
        )
        assertFalse(
            shouldAutoOpenSharedPlanInfo(
                notes = "   ",
                ownerUserId = "owner",
                currentUserId = "viewer",
            )
        )
    }

    @Test
    fun transientCommunityInfo_doesNotAutoOpenOwnedPublishedPlan() {
        val plan = TransientPlan(
            cloudDocumentId = "my-slug",
            regionId = "region",
            title = "Plan",
            notes = "Important notes",
            drawings = emptyList(),
            publishedAuthor = null,
        )

        assertFalse(
            shouldAutoOpenTransientPlanInfo(
                plan = plan,
                currentUserId = "me",
                ownedPublishedSlugs = setOf("my-slug"),
            )
        )
    }

    @Test
    fun transientCommunityInfo_autoOpensNonOwnedPublishedPlanWithNotes() {
        val plan = TransientPlan(
            cloudDocumentId = "other-slug",
            regionId = "region",
            title = "Plan",
            notes = "Important notes",
            drawings = emptyList(),
            publishedAuthor = GeoJsonPublishedAuthor(
                userId = "other",
                username = null,
                displayName = null,
                avatarPath = null,
            ),
        )

        assertTrue(
            shouldAutoOpenTransientPlanInfo(
                plan = plan,
                currentUserId = "me",
                ownedPublishedSlugs = emptySet(),
            )
        )
    }

    @Test
    fun transientCommunityInfo_authorIdentityOverridesSharedLocalSlug() {
        val plan = TransientPlan(
            cloudDocumentId = "shared-published-slug",
            regionId = "region",
            title = "Plan",
            notes = "Important notes",
            drawings = emptyList(),
            publishedAuthor = GeoJsonPublishedAuthor(
                userId = "other",
                username = null,
                displayName = null,
                avatarPath = null,
            ),
        )

        assertTrue(
            shouldAutoOpenTransientPlanInfo(
                plan = plan,
                currentUserId = "me",
                ownedPublishedSlugs = setOf("shared-published-slug"),
            )
        )
    }

    @Test
    fun transientCommunityInfo_authorIdentityStillSuppressesOwnPublishedPlan() {
        val plan = TransientPlan(
            cloudDocumentId = "my-slug",
            regionId = "region",
            title = "Plan",
            notes = "Important notes",
            drawings = emptyList(),
            publishedAuthor = GeoJsonPublishedAuthor(
                userId = "me",
                username = null,
                displayName = null,
                avatarPath = null,
            ),
        )

        assertFalse(
            shouldAutoOpenTransientPlanInfo(
                plan = plan,
                currentUserId = "me",
                ownedPublishedSlugs = emptySet(),
            )
        )
    }

    @Test
    fun transientSharedInfo_usesCloudOwnerIdentity() {
        val plan = TransientPlan(
            cloudDocumentId = "shared-doc",
            regionId = "region",
            title = "Plan",
            notes = "Important notes",
            drawings = emptyList(),
            cloudOnlyOrigin = CloudOnlyPlanOrigin(
                documentId = "shared-doc",
                version = 1,
                sizeBytes = 1,
                publishedSlug = null,
                ownerUserId = "owner",
            ),
        )

        assertTrue(
            shouldAutoOpenTransientPlanInfo(
                plan = plan,
                currentUserId = "viewer",
                ownedPublishedSlugs = emptySet(),
            )
        )
        assertFalse(
            shouldAutoOpenTransientPlanInfo(
                plan = plan,
                currentUserId = "owner",
                ownedPublishedSlugs = emptySet(),
            )
        )
    }
}
