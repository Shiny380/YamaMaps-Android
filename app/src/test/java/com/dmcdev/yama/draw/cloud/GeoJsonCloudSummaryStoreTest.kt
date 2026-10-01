package com.dmcdev.yama.draw.cloud

import com.dmcdev.yama.offline.NavRegion
import org.junit.Assert.assertEquals
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds
import java.nio.file.Files

class GeoJsonCloudSummaryStoreTest {
    @Test
    fun refreshInferredRegions_updatesCachedSummaryWithoutRemoteDownload() {
        val store =
            GeoJsonCloudSummaryStore(Files.createTempDirectory("cloud-plan-refresh").toFile())
        val remote = GeoJsonPrivateDocumentListItem(
            documentId = "plan",
            name = "Plan",
            version = 1,
            sizeBytes = 10,
            centroid = GeoJsonCoordinate(148.0, -36.0),
        )
        store.save("user", listOf(remote))

        store.refreshInferredRegions(
            "user",
            NavRegion("ridge", "Ridge", LatLngBounds.from(-35.0, 149.0, -37.0, 147.0)),
        )

        assertEquals("ridge", store.load("user").single().inferredRegionId)
    }

    @Test
    fun save_recomputesCachedPlanWhenResolverCatalogChanges() {
        val store = GeoJsonCloudSummaryStore(
            Files.createTempDirectory("cloud-plan-catalog-change").toFile()
        )
        val remote = GeoJsonPrivateDocumentListItem(
            documentId = "plan",
            name = "Plan",
            version = 1,
            sizeBytes = 10,
            centroid = GeoJsonCoordinate(148.0, -36.0),
        )
        val broad = NavRegion("broad", "Broad", LatLngBounds.from(-35.0, 149.0, -37.0, 147.0))
        store.save(
            "user",
            listOf(remote),
            NavRegion("root", "Root", null, subRegions = listOf(broad))
        )

        store.save(
            "user",
            listOf(remote),
            NavRegion(
                "root",
                "Root",
                null,
                subRegions = listOf(
                    broad,
                    NavRegion("small", "Small", LatLngBounds.from(-35.5, 148.5, -36.5, 147.5)),
                ),
            ),
        )

        assertEquals("small", store.load("user").single().inferredRegionId)
    }

    @Test
    fun save_persistsGeometryAndInferredRegion() {
        val store =
            GeoJsonCloudSummaryStore(Files.createTempDirectory("cloud-plan-summaries").toFile())
        val region = NavRegion("ridge", "Ridge", LatLngBounds.from(-35.0, 149.0, -37.0, 147.0))
        val remote = GeoJsonPrivateDocumentListItem(
            documentId = "plan",
            ownerUserId = "owner-1",
            owner = GeoJsonDocumentMemberUser(
                userId = "owner-1",
                username = "dan",
                displayName = "Daniel",
                avatarPath = "owner-1/avatar.webp",
            ),
            name = "Plan",
            version = 1,
            sizeBytes = 10,
            createdAt = "2026-06-15T00:00:00Z",
            updatedAt = "2026-06-15T01:00:00Z",
            centroid = GeoJsonCoordinate(148.0, -36.0),
        )

        store.save("user", listOf(remote), region)

        val cached = store.load("user").single()
        assertEquals(listOf(148.0, -36.0), cached.centroid?.toList())
        assertEquals("2026-06-15T00:00:00Z", cached.createdAt)
        assertEquals("2026-06-15T01:00:00Z", cached.updatedAt)
        assertEquals("owner-1", cached.owner?.userId)
        assertEquals("Daniel", cached.owner?.displayName)
        assertEquals("owner-1/avatar.webp", cached.owner?.avatarPath)
        assertEquals("ridge", cached.inferredRegionId)
        assertEquals("Ridge", cached.inferredRegionLabel)
    }
}
