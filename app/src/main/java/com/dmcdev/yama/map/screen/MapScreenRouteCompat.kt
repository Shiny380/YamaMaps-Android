package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.LineTrackingResult
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.map.featureTypel.MapActivityState
import com.dmcdev.yama.map.screen.route.MapRouteDisplayState
import com.dmcdev.yama.map.screen.route.isTrackableLineDrawing
import com.dmcdev.yama.map.screen.route.savedRouteToTrackedLineTarget
import com.dmcdev.yama.record.RecordedTrackPoint

internal typealias DisplayedSavedRoute = com.dmcdev.yama.map.screen.route.DisplayedSavedRoute
internal typealias TrackedLineTarget = com.dmcdev.yama.map.screen.route.TrackedLineTarget
internal typealias OfflineSavedRouteCandidate = com.dmcdev.yama.map.screen.route.OfflineSavedRouteCandidate
internal typealias ResolvedOfflineSavedRouteOpen = com.dmcdev.yama.map.screen.route.ResolvedOfflineSavedRouteOpen
internal typealias LineTrackingEffectUpdate = com.dmcdev.yama.map.screen.route.LineTrackingEffectUpdate

internal fun startDrawingLineTracking(
    drawing: MapDrawing,
    setTrackedLineTarget: (TrackedLineTarget?) -> Unit,
    setTrackedLineDistances: (LineTrackingResult?) -> Unit,
    setActivityState: (MapActivityState) -> Unit,
) {
    if (!drawing.isTrackableLineDrawing()) return
    setTrackedLineTarget(com.dmcdev.yama.map.screen.route.TrackedLineTarget.Drawing(drawing.id))
    setTrackedLineDistances(null)
    setActivityState(MapActivityState.DEFAULT)
}

internal fun startSavedRouteLineTracking(
    recordingId: String,
    routeRegionId: String? = null,
    points: List<RecordedTrackPoint>,
    setTrackedLineTarget: (TrackedLineTarget?) -> Unit,
    setTrackedLineDistances: (LineTrackingResult?) -> Unit,
): Boolean {
    val trackedTarget = savedRouteToTrackedLineTarget(
        recordingId = recordingId,
        routeRegionId = routeRegionId,
        points = points,
    ) ?: return false
    setTrackedLineTarget(trackedTarget)
    setTrackedLineDistances(null)
    return true
}

internal fun stopLineTracking(
    setTrackedLineTarget: (TrackedLineTarget?) -> Unit,
    setTrackedLineDistances: (LineTrackingResult?) -> Unit,
) {
    setTrackedLineTarget(null)
    setTrackedLineDistances(null)
}

internal fun stopLineTracking(
    routeDisplayState: MapRouteDisplayState,
) = com.dmcdev.yama.map.screen.route.stopLineTracking(routeDisplayState)
