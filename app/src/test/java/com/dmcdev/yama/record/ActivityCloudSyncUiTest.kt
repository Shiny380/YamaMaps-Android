package com.dmcdev.yama.record

import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityCloudSyncUiTest {
    @Test
    fun cloudOnlyActivitiesForRegion_returnsOnlyMatchingActivities() {
        val matching = summary(id = "matching", regionId = "region-a")
        val summaries = listOf(
            matching,
            summary(id = "other", regionId = "region-b"),
            summary(id = "unmatched", regionId = null),
        )

        assertEquals(listOf(matching), cloudOnlyActivitiesForRegion(summaries, "region-a"))
    }

    private fun summary(id: String, regionId: String?) = ActivityCloudSummary(
        activityId = id,
        name = id,
        version = 1,
        sizeBytes = 1,
        createdAt = "",
        updatedAt = "",
        inferredRegionId = regionId,
    )
}
