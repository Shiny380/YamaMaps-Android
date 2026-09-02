package com.dmcdev.yama.record.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityCloudModelsTest {
    @Test
    fun parseUpsertResponse_readsActivityIdVersionAndCreateFlag() {
        val response = parseActivityCloudUpsertResponse(
            """{"activityId":"b775af03-e4a7-4d78-9ee5-7a663699754c","version":3,"created":false}""",
        )

        assertEquals("b775af03-e4a7-4d78-9ee5-7a663699754c", response.activityId)
        assertEquals(3, response.version)
        assertTrue(!response.created)
    }

    @Test
    fun parseListResponse_keepsNullableDerivedFields() {
        val response = parseActivityCloudListResponse(
            """{"activities":[{"activityId":"id","name":"Morning run","version":2,"sizeBytes":12,"startedAt":null,"endedAt":null,"bbox":[148.0,-36.0,149.0,-35.0],"centroid":[148.5,-35.5],"createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-02T00:00:00Z"}]}""",
        )

        assertEquals("Morning run", response.activities.single().name)
        assertEquals(listOf(148.5, -35.5), response.activities.single().centroid)
    }

    @Test
    fun mapException_mapsActivitySpecificTerminalStatuses() {
        assertTrue(mapActivityCloudException(403) is ActivityCloudException.ProRequired)
        assertTrue(mapActivityCloudException(409) is ActivityCloudException.ContentConflict)
        assertTrue(mapActivityCloudException(413) is ActivityCloudException.TooLarge)
    }
}
