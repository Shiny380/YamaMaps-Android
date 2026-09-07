package com.dmcdev.yama.record.cloud

import com.dmcdev.yama.offline.NavRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds
import java.nio.file.Files

class ActivityCloudSummaryStoreTest {
    @Test
    fun save_persistsInferredRegionWithSummary() {
        val root = Files.createTempDirectory("activity-summary-cache").toFile()
        val store = ActivityCloudSummaryStore(root)

        store.save("user", listOf(summary()), region("ridge", "Ridge", -35.0, 149.0, -37.0, 147.0))

        val cached = store.load("user").single()
        assertEquals("ridge", cached.inferredRegionId)
        assertEquals("Ridge", cached.inferredRegionLabel)
        assertEquals(false, cached.isRegionUnmatched)
    }

    @Test
    fun save_keepsExistingInferenceWhenLocationIsUnchanged() {
        val root = Files.createTempDirectory("activity-summary-retain").toFile()
        val store = ActivityCloudSummaryStore(root)
        val catalog = region("ridge", "Ridge", -35.0, 149.0, -37.0, 147.0)
        store.save("user", listOf(summary()), catalog)

        store.save("user", listOf(summary(name = "Renamed", version = 2)), catalog)

        val cached = store.load("user").single()
        assertEquals("Ridge", cached.inferredRegionLabel)
        assertEquals("Renamed", cached.name)
        assertEquals(2, cached.version)
    }

    @Test
    fun renamedRegion_recomputesCachedLabel() {
        val root = Files.createTempDirectory("activity-summary-region-name").toFile()
        val store = ActivityCloudSummaryStore(root)
        store.save(
            "user",
            listOf(summary()),
            region("ridge", "Old Ridge", -35.0, 149.0, -37.0, 147.0)
        )

        store.save(
            "user",
            listOf(summary()),
            region("ridge", "New Ridge", -35.0, 149.0, -37.0, 147.0)
        )

        assertEquals("New Ridge", store.load("user").single().inferredRegionLabel)
    }

    @Test
    fun changedLocation_recomputesInference() {
        val root = Files.createTempDirectory("activity-summary-location").toFile()
        val store = ActivityCloudSummaryStore(root)
        val catalog = NavRegion(
            "root",
            "Root",
            null,
            subRegions = listOf(
                region("ridge", "Ridge", -35.0, 149.0, -37.0, 147.0),
                region("valley", "Valley", -35.0, 151.0, -37.0, 149.1),
            ),
        )
        store.save("user", listOf(summary()), catalog)

        store.save("user", listOf(summaryAt()), catalog)

        assertEquals("valley", store.load("user").single().inferredRegionId)
    }

    @Test
    fun remove_deletesOnlyRequestedSummary() {
        val root = Files.createTempDirectory("activity-summary-remove").toFile()
        val store = ActivityCloudSummaryStore(root)
        store.save("user", listOf(summary(), summary("Walk").copy(activityId = "other")))

        store.remove("user", "activity")

        assertEquals(listOf("other"), store.load("user").map(ActivityCloudSummary::activityId))
    }

    @Test
    fun unmatchedSummary_isRecomputedWhenCatalogChanges() {
        val root = Files.createTempDirectory("activity-summary-unmatched").toFile()
        val store = ActivityCloudSummaryStore(root)
        val remote = summary()
        store.save("user", listOf(remote), region("other", "Other", -30.0, 130.0, -31.0, 129.0))
        assertEquals(true, store.load("user").single().isRegionUnmatched)

        store.save("user", listOf(remote), region("ridge", "Ridge", -35.0, 149.0, -37.0, 147.0))

        val cached = store.load("user").single()
        assertEquals("ridge", cached.inferredRegionId)
        assertFalse(cached.isRegionUnmatched)
    }

    private fun summaryAt() = ActivityCloudSummary(
        activityId = "activity",
        name = "Run",
        version = 1,
        sizeBytes = 10,
        centroid = listOf(150.0, -36.0),
        createdAt = "created",
        updatedAt = "updated",
    )

    private fun summary(name: String = "Run", version: Int = 1) = ActivityCloudSummary(
        activityId = "activity",
        name = name,
        version = version,
        sizeBytes = 10,
        centroid = listOf(148.0, -36.0),
        createdAt = "created",
        updatedAt = "updated",
    )

    private fun region(
        id: String,
        name: String,
        north: Double,
        east: Double,
        south: Double,
        west: Double
    ) =
        NavRegion(id, name, LatLngBounds.from(north, east, south, west))
}
