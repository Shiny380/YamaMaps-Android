package com.dmcdev.yama.community

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudState
import com.dmcdev.yama.draw.SavedCanvasPublishState
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedDocumentDetail
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedDocumentListItem
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedVisibility
import com.dmcdev.yama.offline.NavRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds

class CommunityModelsTest {
    @Test
    fun communityRegionFilter_startsDisabledByDefault() {
        assertFalse(COMMUNITY_DEFAULT_USE_REGION_FILTER)
    }

    @Test
    fun resolveCommunityRegionFilter_prefersOnlineRegionBounds() {
        val filter = resolveCommunityRegionFilter(
            onlineRegion = NavRegion(
                id = "region-1",
                name = "Region 1",
                bounds = LatLngBounds.from(10.0, 20.0, 0.0, -20.0),
            ),
            offlineRegion = null,
        )

        requireNotNull(filter)
        assertEquals("region-1", filter.regionId)
        assertEquals("Region 1", filter.label)
        assertEquals("-20.0,0.0,20.0,10.0", filter.bbox.toQueryValue())
    }

    @Test
    fun resolveCommunityRegionFilter_returnsNullWhenNoBoundsAvailable() {
        val filter = resolveCommunityRegionFilter(
            onlineRegion = null,
            offlineRegion = null,
        )

        assertNull(filter)
    }

    @Test
    fun toCommunityListItem_preservesPublishedFields() {
        val item = GeoJsonPublishedDocumentListItem(
            slug = "ridge-plan",
            title = "Ridge Plan",
            description = "Contours and water points",
            sizeBytes = 2048,
            bbox = null,
            centroid = null,
            createdAt = "2026-06-15T00:00:00Z",
            updatedAt = "2026-06-15T01:00:00Z",
            author = GeoJsonPublishedAuthor(
                userId = "user-1",
                username = "dan",
                displayName = "Daniel",
                avatarPath = "user-1/avatar.webp",
            ),
        ).toCommunityListItem()

        assertEquals("ridge-plan", item.slug)
        assertEquals("Ridge Plan", item.title)
        assertEquals("Contours and water points", item.description)
        assertEquals("2026-06-15T01:00:00Z", item.updatedAt)
        assertEquals("user-1", item.author?.userId)
        assertEquals("Daniel", communityAuthorDisplayName(item.author))
        assertEquals("@dan", communityAuthorUsername(item.author))
        assertEquals("Daniel", communityAuthorFallbackText(item.author))
    }

    @Test
    fun parsePublishedCanvasPayload_prefersPublishedMetadataForLocalCopy() {
        val payload = parsePublishedCanvasPayload(
            detail = GeoJsonPublishedDocumentDetail(
                slug = "ridge-plan",
                title = "Published Ridge Plan",
                description = "Public description",
                sizeBytes = 4096,
                bbox = null,
                centroid = null,
                visibility = GeoJsonPublishedVisibility.PUBLIC,
                moderationStatus = null,
                reportCount = null,
                createdAt = null,
                updatedAt = null,
                geoJson = """
                    {
                      "type": "FeatureCollection",
                      "metadata": {
                        "regionId": "region-1",
                        "canvasName": "Source Canvas",
                        "notes": "Source notes"
                      },
                      "features": [
                        {
                          "type": "Feature",
                          "id": "poi-1",
                          "geometry": {
                            "type": "Point",
                            "coordinates": [148.0, -36.0]
                          },
                          "properties": {
                            "mode": "POI"
                          }
                        }
                      ]
                    }
                """.trimIndent(),
            ),
        )

        assertEquals("region-1", payload.regionId)
        assertEquals("Published Ridge Plan", payload.canvasName)
        assertEquals("Public description", payload.canvasNotes)
        assertEquals(1, payload.drawings.size)
    }

    @Test
    fun findOwnedPublishedSlugs_excludesPublishedPlansOwnedBySomeoneElse() {
        val slugs = findOwnedPublishedSlugs(
            canvases = listOf(
                savedCanvasWithPublishedSlug("ridge-plan", ownerUserId = "user-1"),
                savedCanvasWithPublishedSlug(" ridge-plan ", ownerUserId = "user-1"),
                savedCanvasWithPublishedSlug("", ownerUserId = "user-1"),
                savedCanvasWithPublishedSlug(null, ownerUserId = "user-1"),
                savedCanvasWithPublishedSlug("lake-plan", ownerUserId = "user-1"),
                savedCanvasWithPublishedSlug("shared-plan", ownerUserId = "user-2"),
            ),
            currentUserId = "user-1",
        )

        assertEquals(setOf("ridge-plan", "lake-plan"), slugs)
    }

    @Test
    fun canSavePublishedDocumentToLocal_returnsFalseWhenSlugAlreadyOwned() {
        assertEquals(
            false,
            canSavePublishedDocumentToLocal(
                slug = "ridge-plan",
                ownedPublishedSlugs = setOf("ridge-plan"),
            ),
        )
        assertEquals(
            true,
            canSavePublishedDocumentToLocal(
                slug = "lake-plan",
                ownedPublishedSlugs = setOf("ridge-plan"),
            ),
        )
    }

    @Test
    fun communityAuthorFallbacks_handleMissingProfile() {
        assertEquals("Yama user", communityAuthorDisplayName(null))
        assertNull(communityAuthorUsername(null))
        assertEquals("Yama user", communityAuthorFallbackText(null))

        val author = CommunityAuthor(
            userId = "user-2",
            username = null,
            displayName = null,
            avatarPath = null,
        )
        assertEquals("Yama user", communityAuthorDisplayName(author))
        assertNull(communityAuthorUsername(author))
        assertEquals("Yama user", communityAuthorFallbackText(author))
    }

}

private fun savedCanvasWithPublishedSlug(
    slug: String?,
    ownerUserId: String?,
): SavedCanvas = SavedCanvas(
    id = slug ?: "local-only",
    userId = "user-1",
    regionId = "region-1",
    info = CanvasInfo(title = "Plan", notes = ""),
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L,
    drawings = emptyList(),
    cloud = SavedCanvasCloudState(ownerUserId = ownerUserId),
    publish = SavedCanvasPublishState(
        publishedDocumentId = slug?.ifBlank { null }?.let { "doc-$it" },
        publishedSlug = slug,
    ),
)
