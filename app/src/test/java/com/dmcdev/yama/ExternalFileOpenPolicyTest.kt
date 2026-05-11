package com.dmcdev.yama.files

import com.dmcdev.yama.RegionOpenByIdResult
import com.dmcdev.yama.map.screen.GEOJSON_IMPORT_DOCUMENT_MIME_TYPES
import com.dmcdev.yama.map.screen.GPX_IMPORT_DOCUMENT_MIME_TYPES
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordedTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalFileOpenPolicyTest {
    @Test
    fun loggedOutExternalOpenRejectsImmediately() {
        val state = enqueuePendingExternalFileOpenToken(
            state = PendingExternalFileOpenTokenState(),
            requestToken = "req-1",
        )

        val result = advancePendingExternalFileOpenTokenGate(
            state = state,
            userId = null,
            hasReadyRootRegion = true,
        )

        assertEquals(PendingExternalFileOpenGateAction.REJECT_SIGN_IN_REQUIRED, result.action)
        assertNull(result.state.pendingRequestToken)
        assertEquals("req-1", result.state.consumedRequestToken)
        assertFalse(result.state.showConfirmDialog)
    }

    @Test
    fun loggedInButNotReadyQueuesPendingRequest() {
        val state = enqueuePendingExternalFileOpenToken(
            state = PendingExternalFileOpenTokenState(),
            requestToken = "req-1",
        )

        val result = advancePendingExternalFileOpenTokenGate(
            state = state,
            userId = "user-1",
            hasReadyRootRegion = false,
        )

        assertEquals(PendingExternalFileOpenGateAction.WAIT_FOR_READINESS, result.action)
        assertEquals("req-1", result.state.pendingRequestToken)
        assertFalse(result.state.showConfirmDialog)
    }

    @Test
    fun readyStateShowsConfirmDialog() {
        val state = enqueuePendingExternalFileOpenToken(
            state = PendingExternalFileOpenTokenState(),
            requestToken = "req-1",
        )

        val result = advancePendingExternalFileOpenTokenGate(
            state = state,
            userId = "user-1",
            hasReadyRootRegion = true,
        )

        assertEquals(PendingExternalFileOpenGateAction.SHOW_CONFIRM, result.action)
        assertTrue(result.state.showConfirmDialog)
    }

    @Test
    fun cancelClearsPendingRequest() {
        val cleared = clearPendingExternalFileOpenToken(
            PendingExternalFileOpenTokenState(
                pendingRequestToken = "req-1",
                showConfirmDialog = true,
            ),
        )

        assertNull(cleared.pendingRequestToken)
        assertEquals("req-1", cleared.consumedRequestToken)
        assertFalse(cleared.showConfirmDialog)
    }

    @Test
    fun duplicateConsumedRequestTokenIsIgnored() {
        val initial = PendingExternalFileOpenTokenState(consumedRequestToken = "req-1")

        val result = enqueuePendingExternalFileOpenToken(
            state = initial,
            requestToken = "req-1",
        )

        assertEquals(initial, result)
    }

    @Test
    fun confirmMovesPendingRequestIntoConfirmedSlot() {
        val result = confirmPendingExternalFileOpenToken(
            PendingExternalFileOpenTokenState(
                pendingRequestToken = "req-1",
                showConfirmDialog = true,
            ),
        )

        assertEquals("req-1", result.confirmedRequestToken)
        assertNull(result.state.pendingRequestToken)
        assertEquals("req-1", result.state.consumedRequestToken)
        assertFalse(result.state.showConfirmDialog)
    }

    @Test
    fun geoJsonImportInCurrentRegionKeepsCurrentView() {
        val action = resolveExternalGeoJsonImportAction(
            targetRegionId = "region-1",
            activeCanvasRegionId = "region-1",
            openResult = null,
        )

        assertEquals(ExternalGeoJsonImportAction.None, action)
    }

    @Test
    fun geoJsonImportIntoDifferentRegionRequestsSwitch() {
        val action = resolveExternalGeoJsonImportAction(
            targetRegionId = "region-2",
            activeCanvasRegionId = "region-1",
            openResult = RegionOpenByIdResult.Online(
                region = navRegion("region-2"),
                changed = true,
            ),
        )

        assertEquals(ExternalGeoJsonImportAction.OpenTargetRegion, action)
    }

    @Test
    fun gpxImportIntoChangedOnlineRegionQueuesPendingRouteDisplay() {
        val stats = routeStats()
        val points = routePoints()
        val action = resolveExternalGpxImportAction(
            recordingId = "route-1",
            targetRegionId = "region-2",
            name = "Route 1",
            recordedDurationMillis = 90_000L,
            stats = stats,
            points = points,
            openResult = RegionOpenByIdResult.Online(
                region = navRegion("region-2"),
                changed = true,
            ),
            originOfflineRegionId = null,
        )

        assertTrue(action is ExternalGpxImportAction.QueuePendingImportedRoute)
        val request = (action as ExternalGpxImportAction.QueuePendingImportedRoute).request
        assertEquals("region-2", request.targetRegionId)
        assertEquals(90_000L, request.payload.recordedDurationMillis)
        assertEquals(stats, request.payload.stats)
        assertEquals(points, request.payload.points)
        assertEquals(false, request.payload.startTrackingOnDisplay)
    }

    @Test
    fun gpxImportInCurrentOnlineRegionShowsRouteImmediately() {
        val stats = routeStats()
        val points = routePoints()
        val action = resolveExternalGpxImportAction(
            recordingId = "route-1",
            targetRegionId = "region-1",
            name = "Route 1",
            recordedDurationMillis = 90_000L,
            stats = stats,
            points = points,
            openResult = RegionOpenByIdResult.Online(
                region = navRegion("region-1"),
                changed = false,
            ),
            originOfflineRegionId = null,
        )

        assertTrue(action is ExternalGpxImportAction.ShowRouteNow)
        val showNow = action as ExternalGpxImportAction.ShowRouteNow
        assertEquals("region-1", showNow.regionId)
        assertEquals(90_000L, showNow.recordedDurationMillis)
        assertEquals(stats, showNow.stats)
        assertEquals(points, showNow.points)
        assertEquals(false, showNow.startTrackingOnDisplay)
    }

    @Test
    fun gpxImportWithoutResolvableRegionShowsError() {
        val action = resolveExternalGpxImportAction(
            recordingId = "route-1",
            targetRegionId = null,
            name = "Route 1",
            recordedDurationMillis = 90_000L,
            stats = routeStats(),
            points = routePoints(),
            openResult = null,
            originOfflineRegionId = null,
        )

        assertTrue(action is ExternalGpxImportAction.ShowError)
    }

    @Test
    fun pickerImportMimeTypesStayWiredForGeoJsonAndGpx() {
        assertEquals(
            listOf("application/geo+json", "application/json", "*/*"),
            GEOJSON_IMPORT_DOCUMENT_MIME_TYPES.toList(),
        )
        assertEquals(
            listOf("application/gpx+xml", "application/xml", "text/xml", "*/*"),
            GPX_IMPORT_DOCUMENT_MIME_TYPES.toList(),
        )
    }

    private fun navRegion(id: String) = NavRegion(
        id = id,
        name = id,
        bounds = org.maplibre.android.geometry.LatLngBounds.from(1.0, 1.0, 0.0, 0.0),
    )

    private fun routeStats() = RecordedRouteStats(
        totalDistanceMeters = 1000.0,
        totalAscentMeters = 10.0,
        totalDescentMeters = 8.0,
        averagePaceMillisPerKm = 300_000L,
    )

    private fun routePoints() = listOf(
        RecordedTrackPoint(
            latitude = 0.0,
            longitude = 0.0,
            timeEpochMillis = 1L,
        ),
        RecordedTrackPoint(
            latitude = 1.0,
            longitude = 1.0,
            timeEpochMillis = 2L,
        ),
    )
}
