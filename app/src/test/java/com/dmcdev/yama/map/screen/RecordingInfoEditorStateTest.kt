package com.dmcdev.yama.map.screen

import com.dmcdev.yama.map.screen.route.DisplayedSavedRoute
import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.SavedRouteRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class RecordingInfoEditorStateTest {
    @Test
    fun loadedRecordingInfoStatsFromDisplayedRoute_returnsLoadedStateWhenIdsMatch() {
        val displayedSavedRoute = DisplayedSavedRoute(
            recording = savedRecording(id = "recording-1"),
            recordingId = "recording-1",
            regionId = "region-1",
            name = "Morning run",
            notes = "Steady",
            recordedDurationMillis = 120_000L,
            stats = com.dmcdev.yama.record.RecordedRouteStats(
                totalDistanceMeters = 1_000.0,
                totalAscentMeters = 12.0,
                totalDescentMeters = 8.0,
                averagePaceMillisPerKm = 120_000L,
            ),
            points = routePoints(),
        )

        assertEquals(
            RecordingInfoStatsState.Loaded(
                recordedDurationMillis = 120_000L,
                stats = displayedSavedRoute.stats,
            ),
            loadedRecordingInfoStatsFromDisplayedRoute(
                savedRecordingId = "recording-1",
                displayedSavedRoute = displayedSavedRoute,
            ),
        )
    }

    @Test
    fun loadedRecordingInfoStatsFromDisplayedRoute_returnsNullWhenIdsDiffer() {
        assertNull(
            loadedRecordingInfoStatsFromDisplayedRoute(
                savedRecordingId = "recording-2",
                displayedSavedRoute = DisplayedSavedRoute(
                    recording = savedRecording(id = "recording-1"),
                    recordingId = "recording-1",
                    regionId = "region-1",
                    name = "Morning run",
                    notes = "",
                    recordedDurationMillis = 120_000L,
                    stats = com.dmcdev.yama.record.RecordedRouteStats(
                        totalDistanceMeters = 1_000.0,
                        totalAscentMeters = 12.0,
                        totalDescentMeters = 8.0,
                        averagePaceMillisPerKm = 120_000L,
                    ),
                    points = routePoints(),
                ),
            ),
        )
    }

    @Test
    fun loadedRecordingInfoStatsFromRoute_calculatesStatsFromRoute() {
        val route = RecordedRoute(
            name = "Morning run",
            exportedAtEpochMillis = 1_710_000_500_000L,
            recordedDurationMillis = 300_000L,
            points = routePoints(),
            notes = "Steady",
        )

        assertEquals(
            RecordingInfoStatsState.Loaded(
                recordedDurationMillis = 300_000L,
                stats = com.dmcdev.yama.record.calculateRecordedRouteStats(route),
            ),
            loadedRecordingInfoStatsFromRoute(route),
        )
    }

    private fun savedRecording(id: String): SavedRouteRecording = SavedRouteRecording(
        id = id,
        name = "Morning run",
        savedAtEpochMs = 1_710_000_400_000L,
        updatedAtEpochMs = 1_710_000_500_000L,
        backingFile = File("/tmp/$id.gpx"),
        regionMetadata = RecordingRegionMetadata(
            regionId = "region-1",
            regionName = "Kosciuszko",
            regionSlug = "kosciuszko",
            source = "test",
        ),
        notes = "Steady",
    )

    private fun routePoints(): List<RecordedTrackPoint> = listOf(
        RecordedTrackPoint(
            latitude = -36.0,
            longitude = 148.0,
            timeEpochMillis = 1_710_000_000_000L,
            elevationMeters = 100.0,
        ),
        RecordedTrackPoint(
            latitude = -35.99101688825,
            longitude = 148.0,
            timeEpochMillis = 1_710_000_300_000L,
            elevationMeters = 112.0,
        ),
    )
}
