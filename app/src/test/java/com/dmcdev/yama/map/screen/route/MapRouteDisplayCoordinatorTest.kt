package com.dmcdev.yama.map.screen.route

import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MapRouteDisplayCoordinatorTest {
    @Test
    fun replaceCloudOnlyActivityWithSavedRecording_replacesMatchingDisplayedRoute() {
        val cloudOnlyRoute = DisplayedSavedRoute(
            recording = null,
            recordingId = "cloud:remote",
            regionId = "region",
            name = "Cloud route",
            notes = "",
            recordedDurationMillis = null,
            stats = RecordedRouteStats(0.0, 0.0, 0.0, null),
            points = emptyList(),
            cloudOnlyActivity = ActivityCloudSummary(
                activityId = "remote",
                name = "Cloud route",
                version = 1,
                sizeBytes = 1L,
                createdAt = "created",
                updatedAt = "updated",
            ),
        )
        val restoredRecording = SavedRouteRecording(
            id = "/routes/restored.gpx",
            name = "Restored route",
            savedAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
            backingFile = File("/routes/restored.gpx"),
            regionMetadata = RecordingRegionMetadata("region", "Region", "region", "test"),
            notes = "restored",
        )

        val updated = replaceCloudOnlyActivityWithSavedRecording(
            displayedSavedRoute = cloudOnlyRoute,
            cloudActivityId = "remote",
            recording = restoredRecording,
        )

        assertEquals(restoredRecording, updated?.recording)
        assertEquals(restoredRecording.id, updated?.recordingId)
        assertEquals("Restored route", updated?.name)
        assertEquals("restored", updated?.notes)
        assertNull(updated?.cloudOnlyActivity)
        assertNull(updated?.transientRoute)
    }

    @Test
    fun recordedRouteGeometryCameraTarget_returnsNullForEmptyRoute() {
        assertNull(recordedRouteGeometryCameraTarget(emptyList()))
    }

    @Test
    fun recordedRouteGeometryCameraTarget_fitsMultipleRoutePoints() {
        val target = requireNotNull(
            recordedRouteGeometryCameraTarget(
                listOf(
                    RecordedTrackPoint(latitude = -35.0, longitude = 149.0, timeEpochMillis = 1),
                    RecordedTrackPoint(latitude = -35.2, longitude = 149.3, timeEpochMillis = 2),
                )
            )
        )

        assertTrue(target.shouldFitBounds)
        assertEquals(-35.0, target.focusPoint.latitude, 0.0)
        assertEquals(149.0, target.focusPoint.longitude, 0.0)
    }
}
