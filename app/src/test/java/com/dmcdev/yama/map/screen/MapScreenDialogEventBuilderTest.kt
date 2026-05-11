package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.map.model.MapMode
import com.dmcdev.yama.map.screen.route.OfflineSavedRouteCandidate
import com.dmcdev.yama.map.screen.route.RouteDisplayDecision
import com.dmcdev.yama.map.screen.route.SavedRouteDisplaySelectionState
import com.dmcdev.yama.map.screen.route.resolveSavedRecordingDisplayDecision
import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.SavedRouteRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MapScreenDialogEventBuilderTest {
    @Test
    fun canConfirmCanvasInfo_allowsBlankDraftTitle() {
        assertTrue(
            canConfirmCanvasInfo(
                editor = CanvasInfoEditorSession(CanvasInfoEditorTarget.Draft),
                title = "   ",
            ),
        )
    }

    @Test
    fun canConfirmCanvasInfo_blocksBlankSavedCanvasTitle() {
        assertFalse(
            canConfirmCanvasInfo(
                editor = CanvasInfoEditorSession(
                    target = CanvasInfoEditorTarget.SavedCanvas,
                    savedCanvas = savedCanvas(),
                ),
                title = "   ",
            ),
        )
    }

    @Test
    fun canConfirmCanvasInfo_allowsNonBlankSavedCanvasTitle() {
        assertTrue(
            canConfirmCanvasInfo(
                editor = CanvasInfoEditorSession(
                    target = CanvasInfoEditorTarget.SavedCanvas,
                    savedCanvas = savedCanvas(),
                ),
                title = " Ridge line ",
            ),
        )
    }

    @Test
    fun resolveSavedRecordingDisplayDecision_trackRequestShowsRouteWithTrackingFlag() {
        val action = resolveSavedRecordingDisplayDecision(
            savedRecording = savedRouteRecording(regionId = "region-1"),
            loadedRoute = loadedRoute(),
            routeStats = routeStats(),
            loadedPoints = routePoints(),
            state = SavedRouteDisplaySelectionState(
                mapMode = MapMode.ONLINE,
                currentOfflineRegionId = null,
                currentOfflineRegionBounds = null,
                currentOfflineSourceRegionId = null,
                offlineRouteCandidates = emptyList(),
            ),
            startTrackingOnDisplay = true,
        )

        assertTrue(action is RouteDisplayDecision.ShowNow)
        action as RouteDisplayDecision.ShowNow
        assertEquals("route-1", action.payload.recordingId)
        assertEquals("region-1", action.payload.regionId)
        assertTrue(action.payload.startTrackingOnDisplay)
    }

    @Test
    fun resolveSavedRecordingDisplayDecision_offlineFallbackQueuesDeferredTracking() {
        val action = resolveSavedRecordingDisplayDecision(
            savedRecording = savedRouteRecording(regionId = "region-1"),
            loadedRoute = loadedRoute(),
            routeStats = routeStats(),
            loadedPoints = routePoints(),
            state = SavedRouteDisplaySelectionState(
                mapMode = MapMode.OFFLINE,
                currentOfflineRegionId = 1L,
                currentOfflineRegionBounds = org.maplibre.android.geometry.LatLngBounds.from(
                    10.0,
                    10.0,
                    9.0,
                    9.0,
                ),
                currentOfflineSourceRegionId = "region-1",
                offlineRouteCandidates = emptyList(),
            ),
            startTrackingOnDisplay = true,
        )

        assertTrue(action is RouteDisplayDecision.ShowError)
        val fallbackAction = resolveSavedRecordingDisplayDecision(
            savedRecording = savedRouteRecording(regionId = "region-1"),
            loadedRoute = loadedRoute(),
            routeStats = routeStats(),
            loadedPoints = routePoints(),
            state = SavedRouteDisplaySelectionState(
                mapMode = MapMode.OFFLINE,
                currentOfflineRegionId = 1L,
                currentOfflineRegionBounds = org.maplibre.android.geometry.LatLngBounds.from(
                    10.0,
                    10.0,
                    9.0,
                    9.0,
                ),
                currentOfflineSourceRegionId = "region-1",
                offlineRouteCandidates = listOf(
                    offlineRouteCandidate(
                        offlineRegionId = 2L,
                        north = 1.0,
                        east = 1.0,
                        south = -1.0,
                        west = -1.0,
                        sourceRegionId = "region-1",
                    ),
                ),
            ),
            startTrackingOnDisplay = true,
        )

        assertTrue(fallbackAction is RouteDisplayDecision.Defer)
        fallbackAction as RouteDisplayDecision.Defer
        val request =
            fallbackAction.request as com.dmcdev.yama.map.screen.route.PendingRouteDisplayRequest.AwaitOfflineRegion
        assertEquals(2L, request.targetOfflineRegionId)
        assertTrue(request.payload.startTrackingOnDisplay)
    }

    private fun savedCanvas() = SavedCanvas(
        id = "canvas-1",
        userId = "user-1",
        regionId = "region-1",
        info = CanvasInfo(title = "Original", notes = "Original notes"),
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        drawings = emptyList(),
    )

    private fun savedRouteRecording(regionId: String?) = SavedRouteRecording(
        id = "route-1",
        name = "Route 1",
        savedAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        backingFile = File("/tmp/route-1.gpx"),
        regionMetadata = RecordingRegionMetadata(
            regionId = regionId,
            regionName = "Region 1",
            regionSlug = "region_1",
            source = "online",
        ),
    )

    private fun loadedRoute() = RecordedRoute(
        name = "Loaded Route",
        exportedAtEpochMillis = 1L,
        recordedDurationMillis = 90_000L,
        points = routePoints(),
    )

    private fun routeStats() = RecordedRouteStats(
        totalDistanceMeters = 1000.0,
        totalAscentMeters = 50.0,
        totalDescentMeters = 40.0,
        averagePaceMillisPerKm = 300_000L,
    )

    private fun routePoints() = listOf(
        RecordedTrackPoint(
            latitude = 0.0,
            longitude = 0.0,
            timeEpochMillis = 1L,
        ),
        RecordedTrackPoint(
            latitude = 0.5,
            longitude = 0.5,
            timeEpochMillis = 2L,
        ),
    )

    private fun offlineRouteCandidate(
        offlineRegionId: Long,
        north: Double,
        east: Double,
        south: Double,
        west: Double,
        sourceRegionId: String?,
    ) = OfflineSavedRouteCandidate(
        offlineRegionId = offlineRegionId,
        bounds = org.maplibre.android.geometry.LatLngBounds.from(north, east, south, west),
        sourceRegionId = sourceRegionId,
    )
}
