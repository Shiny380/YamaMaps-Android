package com.dmcdev.yama.map.screen

import androidx.compose.runtime.mutableStateOf
import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.LineTrackingResult
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.map.featureTypel.MapActivityState
import com.dmcdev.yama.map.screen.route.DisplayedSavedRoute
import com.dmcdev.yama.map.screen.route.LineTrackingEffectUpdate
import com.dmcdev.yama.map.screen.route.MapRouteDisplayState
import com.dmcdev.yama.map.screen.route.TrackedLineTarget
import com.dmcdev.yama.map.screen.route.availableSavedRouteTrackingIds
import com.dmcdev.yama.map.screen.route.deriveMapRouteDisplayRenderState
import com.dmcdev.yama.map.screen.route.resolveLineTrackingEffectUpdate
import com.dmcdev.yama.map.screen.route.resolveTrackedLineDrawing
import com.dmcdev.yama.map.screen.route.resolveTrackedLineDrawingId
import com.dmcdev.yama.map.screen.route.resolveTrackedSavedRouteRecordingId
import com.dmcdev.yama.map.screen.route.restoreTrackedLineTarget
import com.dmcdev.yama.map.screen.route.saveTrackedLineTarget
import com.dmcdev.yama.map.screen.route.savedRouteToTrackedLineTarget
import com.dmcdev.yama.map.screen.route.startDrawingLineTracking
import com.dmcdev.yama.map.screen.route.startSavedRouteLineTracking
import com.dmcdev.yama.map.screen.route.stopLineTracking
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapScreenLineTrackingTest {
    @Test
    fun startLineTracking_tracksCommittedLineAndExitsDrawActivity() {
        val drawing = lineDrawing(id = "7")
        val routeDisplayState = routeDisplayState(
            trackedLineDistances = LineTrackingResult(origin, 1.0, 2.0),
        )
        var activityState: MapActivityState? = null

        startDrawingLineTracking(
            drawing = drawing,
            routeDisplayState = routeDisplayState,
            setActivityState = { activityState = it },
        )

        assertEquals(
            TrackedLineTarget.Drawing(drawing.id),
            routeDisplayState.trackedLineTarget.value
        )
        assertNull(routeDisplayState.trackedLineDistances.value)
        assertEquals(MapActivityState.DEFAULT, activityState)
    }

    @Test
    fun startLineTracking_ignoresNonTrackableDrawing() {
        val drawing = MapDrawing(
            id = "9",
            featureType = DrawingFeatureType.POI,
            points = listOf(origin),
        )
        val routeDisplayState = routeDisplayState(
            trackedLineTarget = TrackedLineTarget.Drawing("3"),
            trackedLineDistances = LineTrackingResult(origin, 1.0, 2.0),
        )
        var activityState: MapActivityState? = null

        startDrawingLineTracking(
            drawing = drawing,
            routeDisplayState = routeDisplayState,
            setActivityState = { activityState = it },
        )

        assertEquals(TrackedLineTarget.Drawing("3"), routeDisplayState.trackedLineTarget.value)
        assertEquals(
            LineTrackingResult(origin, 1.0, 2.0),
            routeDisplayState.trackedLineDistances.value
        )
        assertNull(activityState)
    }

    @Test
    fun resolveTrackedLineDrawing_returnsNullWhenCanvasChangedOrLineInvalid() {
        val trackedId = "11"
        val validLine = lineDrawing(id = trackedId)
        val invalidReplacement = MapDrawing(
            id = trackedId,
            featureType = DrawingFeatureType.LINE,
            points = listOf(origin),
        )
        val trackedTarget = TrackedLineTarget.Drawing(trackedId)

        assertEquals(validLine, resolveTrackedLineDrawing(listOf(validLine), trackedTarget))
        assertNull(resolveTrackedLineDrawing(emptyList(), trackedTarget))
        assertNull(resolveTrackedLineDrawing(listOf(invalidReplacement), trackedTarget))
        assertNull(resolveTrackedLineDrawing(listOf(lineDrawing(id = "99")), trackedTarget))
    }

    @Test
    fun resolveTrackedLineDrawing_returnsSyntheticSavedRouteLine() {
        val trackedTarget = savedRouteToTrackedLineTarget(
            recordingId = "route-11",
            routeRegionId = "region-1",
            points = listOf(recordedPoint(0.0, 0.0), recordedPoint(0.0, 1.0)),
        ) ?: error("expected trackable route")

        val resolved = resolveTrackedLineDrawing(
            drawings = emptyList(),
            trackedLineTarget = trackedTarget,
            activeRecordingRegionId = "region-1",
            availableSavedRouteRecordingIds = setOf("route-11"),
        )

        assertEquals(trackedTarget.points, resolved?.points)
    }

    @Test
    fun deriveMapRouteDisplayRenderState_tracksCloudOnlyActivityWhileDisplayed() {
        val routeDisplayState = routeDisplayState()
        val points = listOf(recordedPoint(0.0, 0.0), recordedPoint(0.0, 1.0))
        routeDisplayState.displayedSavedRoute.value = cloudOnlyDisplayedRoute(points)
        startSavedRouteLineTracking(
            routeDisplayState = routeDisplayState,
            recordingId = "cloud:activity-1",
            routeRegionId = "region-1",
            points = points,
        )

        val tracking = deriveMapRouteDisplayRenderState(
            routeDisplayState = routeDisplayState,
            drawings = emptyList(),
            activeRecordingRegionId = "region-1",
            savedRecordings = emptyList(),
        )

        assertEquals(listOf(origin, GeoPoint(0.0, 1.0)), tracking.trackedLineDrawing?.points)
        routeDisplayState.displayedSavedRoute.value = null
        assertNull(
            deriveMapRouteDisplayRenderState(
                routeDisplayState = routeDisplayState,
                drawings = emptyList(),
                activeRecordingRegionId = "region-1",
                savedRecordings = emptyList(),
            ).trackedLineDrawing,
        )
    }

    @Test
    fun availableSavedRouteTrackingIds_allowsOnlyDisplayedCloudActivity() {
        val points = listOf(recordedPoint(0.0, 0.0), recordedPoint(0.0, 1.0))
        val displayedCloudActivity = cloudOnlyDisplayedRoute(points)
        val trackedTarget = savedRouteToTrackedLineTarget(
            recordingId = displayedCloudActivity.recordingId,
            routeRegionId = displayedCloudActivity.regionId,
            points = points,
        ) ?: error("expected trackable route")

        val activeIds = availableSavedRouteTrackingIds(emptyList(), displayedCloudActivity)
        assertEquals(setOf("cloud:activity-1"), activeIds)
        assertEquals(
            trackedTarget.points,
            resolveTrackedLineDrawing(
                drawings = emptyList(),
                trackedLineTarget = trackedTarget,
                activeRecordingRegionId = "region-1",
                availableSavedRouteRecordingIds = activeIds,
            )?.points,
        )
        assertNull(
            resolveTrackedLineDrawing(
                drawings = emptyList(),
                trackedLineTarget = trackedTarget,
                activeRecordingRegionId = "region-1",
                availableSavedRouteRecordingIds = availableSavedRouteTrackingIds(emptyList(), null),
            ),
        )
    }

    @Test
    fun resolveTrackedLineDrawing_clearsSavedRouteWhenRegionChanges() {
        val trackedTarget = savedRouteToTrackedLineTarget(
            recordingId = "route-11",
            routeRegionId = "region-1",
            points = listOf(recordedPoint(0.0, 0.0), recordedPoint(0.0, 1.0)),
        ) ?: error("expected trackable route")

        val resolved = resolveTrackedLineDrawing(
            drawings = emptyList(),
            trackedLineTarget = trackedTarget,
            activeRecordingRegionId = "region-2",
            availableSavedRouteRecordingIds = setOf("route-11"),
        )

        assertNull(resolved)
    }

    @Test
    fun resolveTrackedLineDrawing_clearsSavedRouteWhenRecordingMissing() {
        val trackedTarget = savedRouteToTrackedLineTarget(
            recordingId = "route-11",
            routeRegionId = "region-1",
            points = listOf(recordedPoint(0.0, 0.0), recordedPoint(0.0, 1.0)),
        ) ?: error("expected trackable route")

        val resolved = resolveTrackedLineDrawing(
            drawings = emptyList(),
            trackedLineTarget = trackedTarget,
            activeRecordingRegionId = "region-1",
            availableSavedRouteRecordingIds = setOf("route-99"),
        )

        assertNull(resolved)
    }

    @Test
    fun resolveLineTrackingEffectUpdate_clearsTrackingWhenTrackedLineDisappears() {
        val update = resolveLineTrackingEffectUpdate(
            trackedLineTarget = TrackedLineTarget.Drawing("5"),
            trackedLineDrawing = null,
            hasUserLocationFix = true,
        )

        assertTrue(update is LineTrackingEffectUpdate.ClearTracking)
    }

    @Test
    fun resolveLineTrackingEffectUpdate_clearsDistancesWhenLocationUnavailable() {
        val update = resolveLineTrackingEffectUpdate(
            trackedLineTarget = TrackedLineTarget.Drawing("5"),
            trackedLineDrawing = lineDrawing(id = "5"),
            hasUserLocationFix = false,
        )

        assertTrue(update is LineTrackingEffectUpdate.ClearDistances)
    }

    @Test
    fun resolveLineTrackingEffectUpdate_recalculatesForValidTrackedLine() {
        val update = resolveLineTrackingEffectUpdate(
            trackedLineTarget = TrackedLineTarget.Drawing("5"),
            trackedLineDrawing = lineDrawing(id = "5"),
            hasUserLocationFix = true,
        )

        assertTrue(update is LineTrackingEffectUpdate.Recalculate)
    }

    @Test
    fun savedRouteToTrackedLineTarget_buildsTrackableRawGeometry() {
        val trackedTarget = savedRouteToTrackedLineTarget(
            recordingId = "route-7",
            routeRegionId = "region-7",
            points = listOf(recordedPoint(0.0, 0.0), recordedPoint(0.0, 1.0)),
        )

        assertTrue(trackedTarget is TrackedLineTarget.SavedRoute)
        assertEquals("route-7", trackedTarget?.recordingId)
        assertEquals("region-7", trackedTarget?.routeRegionId)
        assertEquals(
            listOf(origin, GeoPoint(latitude = 0.0, longitude = 1.0)),
            trackedTarget?.points,
        )
    }

    @Test
    fun savedRouteToTrackedLineTarget_rejectsShortRoute() {
        val trackedTarget = savedRouteToTrackedLineTarget(
            recordingId = "route-7",
            routeRegionId = "region-7",
            points = listOf(recordedPoint(0.0, 0.0)),
        )

        assertNull(trackedTarget)
    }

    @Test
    fun trackedLineResolvers_reportExpectedIdsForDrawingAndSavedRoute() {
        val drawingTarget = TrackedLineTarget.Drawing("44")
        val savedRouteTarget = savedRouteToTrackedLineTarget(
            recordingId = "route-44",
            routeRegionId = "region-44",
            points = listOf(recordedPoint(0.0, 0.0), recordedPoint(0.0, 1.0)),
        ) ?: error("expected trackable route")

        assertEquals("44", resolveTrackedLineDrawingId(drawingTarget))
        assertNull(resolveTrackedLineDrawingId(savedRouteTarget))
        assertEquals("route-44", resolveTrackedSavedRouteRecordingId(savedRouteTarget))
        assertNull(resolveTrackedSavedRouteRecordingId(drawingTarget))
    }

    @Test
    fun trackedLineTargetSaver_restoresDrawingAndSavedRouteTargets() {
        val drawingTarget = TrackedLineTarget.Drawing("44")
        val savedRouteTarget = savedRouteToTrackedLineTarget(
            recordingId = "route-44",
            routeRegionId = "region-44",
            points = listOf(recordedPoint(0.0, 0.0), recordedPoint(0.0, 1.0)),
        ) ?: error("expected trackable route")

        assertEquals(drawingTarget, restoreTrackedLineTarget(saveTrackedLineTarget(drawingTarget)))
        assertEquals(
            savedRouteTarget,
            restoreTrackedLineTarget(saveTrackedLineTarget(savedRouteTarget))
        )
    }

    @Test
    fun startSavedRouteLineTracking_tracksSyntheticLine() {
        val routeDisplayState = routeDisplayState(
            trackedLineDistances = LineTrackingResult(origin, 1.0, 2.0),
        )

        val started = startSavedRouteLineTracking(
            routeDisplayState = routeDisplayState,
            recordingId = "route-9",
            points = listOf(recordedPoint(0.0, 0.0), recordedPoint(0.0, 1.0)),
        )

        assertTrue(started)
        assertTrue(routeDisplayState.trackedLineTarget.value is TrackedLineTarget.SavedRoute)
        assertNull(routeDisplayState.trackedLineDistances.value)
    }

    @Test
    fun startSavedRouteLineTracking_ignoresInvalidRoute() {
        val routeDisplayState = routeDisplayState(
            trackedLineTarget = TrackedLineTarget.Drawing("3"),
            trackedLineDistances = LineTrackingResult(origin, 1.0, 2.0),
        )

        val started = startSavedRouteLineTracking(
            routeDisplayState = routeDisplayState,
            recordingId = "route-9",
            points = listOf(recordedPoint(0.0, 0.0)),
        )

        assertFalse(started)
        assertEquals(TrackedLineTarget.Drawing("3"), routeDisplayState.trackedLineTarget.value)
        assertEquals(
            LineTrackingResult(origin, 1.0, 2.0),
            routeDisplayState.trackedLineDistances.value
        )
    }

    @Test
    fun stopLineTracking_clearsTargetAndDistances() {
        val routeDisplayState = routeDisplayState(
            trackedLineTarget = TrackedLineTarget.Drawing("3"),
            trackedLineDistances = LineTrackingResult(origin, 1.0, 2.0),
        )

        stopLineTracking(routeDisplayState)

        assertNull(routeDisplayState.trackedLineTarget.value)
        assertNull(routeDisplayState.trackedLineDistances.value)
    }

    private fun routeDisplayState(
        trackedLineTarget: TrackedLineTarget? = null,
        trackedLineDistances: LineTrackingResult? = null,
    ) = MapRouteDisplayState(
        displayedSavedRoute = mutableStateOf(null),
        isDisplayedSavedRouteVisible = mutableStateOf(false),
        savedRouteSelectionRequestToken = mutableStateOf(0),
        pendingRouteDisplayRequest = mutableStateOf(null),
        trackedLineTarget = mutableStateOf(trackedLineTarget),
        trackedLineDistances = mutableStateOf(trackedLineDistances),
    )

    private fun cloudOnlyDisplayedRoute(points: List<RecordedTrackPoint>) = DisplayedSavedRoute(
        recording = null,
        recordingId = "cloud:activity-1",
        regionId = "region-1",
        name = "Cloud activity",
        notes = "",
        recordedDurationMillis = null,
        stats = RecordedRouteStats(0.0, 0.0, 0.0, null),
        points = points,
        cloudOnlyActivity = ActivityCloudSummary(
            activityId = "activity-1",
            name = "Cloud activity",
            version = 1,
            sizeBytes = 1L,
            createdAt = "2025-01-01T00:00:00Z",
            updatedAt = "2025-01-01T00:00:00Z",
        ),
    )

    private fun lineDrawing(id: String) = MapDrawing(
        id = id,
        featureType = DrawingFeatureType.LINE,
        points = listOf(origin, GeoPoint(latitude = 0.0, longitude = 1.0)),
    )

    private fun recordedPoint(latitude: Double, longitude: Double) = RecordedTrackPoint(
        latitude = latitude,
        longitude = longitude,
        timeEpochMillis = 0L,
    )

    companion object {
        private val origin = GeoPoint(latitude = 0.0, longitude = 0.0)
    }
}
