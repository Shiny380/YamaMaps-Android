package com.dmcdev.yama.map.screen.route

import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.record.SavedRouteRecording

private const val TRACKED_SAVED_ROUTE_DRAWING_ID = "__tracked_saved_route__"

internal data class MapRouteDisplayRenderState(
    val displayedSavedRoute: DisplayedSavedRoute?,
    val trackedLineTarget: TrackedLineTarget?,
    val trackedLineDrawing: MapDrawing?,
    val trackedLineDrawingId: String?,
    val trackedSavedRouteRecordingId: String?,
    val isLineTrackingActive: Boolean,
    val canTrackDisplayedSavedRoute: Boolean,
    val isTrackingDisplayedSavedRoute: Boolean,
    val lineTrackingDisplay: String?,
)

internal fun availableSavedRouteTrackingIds(
    savedRecordings: List<SavedRouteRecording>,
    displayedSavedRoute: DisplayedSavedRoute?,
): Set<String> = savedRecordings.mapTo(mutableSetOf()) { it.id }.apply {
    displayedSavedRoute?.takeIf { it.cloudOnlyActivity != null }?.let {
        add(it.recordingId)
    }
}

internal fun deriveMapRouteDisplayRenderState(
    routeDisplayState: MapRouteDisplayState,
    drawings: List<MapDrawing>,
    activeRecordingRegionId: String?,
    savedRecordings: List<SavedRouteRecording>,
): MapRouteDisplayRenderState {
    val trackedLineTarget = routeDisplayState.trackedLineTarget.value
    val displayedSavedRoute = routeDisplayState.displayedSavedRoute.value
    val availableSavedRouteRecordingIds = availableSavedRouteTrackingIds(
        savedRecordings = savedRecordings,
        displayedSavedRoute = displayedSavedRoute,
    )
    val trackedLineDrawing = resolveTrackedLineDrawing(
        drawings = drawings,
        trackedLineTarget = trackedLineTarget,
        activeRecordingRegionId = activeRecordingRegionId,
        availableSavedRouteRecordingIds = availableSavedRouteRecordingIds,
    )
    val isLineTrackingActive = trackedLineTarget != null
    return MapRouteDisplayRenderState(
        displayedSavedRoute = displayedSavedRoute,
        trackedLineTarget = trackedLineTarget,
        trackedLineDrawing = trackedLineDrawing,
        trackedLineDrawingId = resolveTrackedLineDrawingId(trackedLineTarget),
        trackedSavedRouteRecordingId = resolveTrackedSavedRouteRecordingId(trackedLineTarget),
        isLineTrackingActive = isLineTrackingActive,
        canTrackDisplayedSavedRoute = displayedSavedRoute?.let { savedRoute ->
            canTrackSavedRoute(savedRoute.points)
        } == true,
        isTrackingDisplayedSavedRoute = displayedSavedRoute?.let { savedRoute ->
            isTrackingSavedRoute(
                recordingId = savedRoute.recordingId,
                trackedLineTarget = trackedLineTarget,
            )
        } == true,
        lineTrackingDisplay = if (isLineTrackingActive) {
            formatLineTrackingDisplay(
                result = routeDisplayState.trackedLineDistances.value,
                drawing = trackedLineDrawing,
            )
        } else {
            null
        },
    )
}

internal fun resolveTrackedLineDrawing(
    drawings: List<MapDrawing>,
    trackedLineTarget: TrackedLineTarget?,
    activeRecordingRegionId: String? = null,
    availableSavedRouteRecordingIds: Set<String>? = null,
): MapDrawing? = when (trackedLineTarget) {
    null -> null
    is TrackedLineTarget.Drawing -> drawings.firstOrNull { drawing ->
        drawing.id == trackedLineTarget.drawingId
    }?.takeIf(MapDrawing::isTrackableLineDrawing)

    is TrackedLineTarget.SavedRoute -> trackedLineTarget
        .takeIf { target ->
            target.routeRegionId == null || target.routeRegionId == activeRecordingRegionId
        }
        ?.takeIf { target ->
            availableSavedRouteRecordingIds == null ||
                    target.recordingId in availableSavedRouteRecordingIds
        }
        ?.points
        ?.takeIf { it.size >= 2 }
        ?.let(::savedRouteTrackingLine)
}

private fun savedRouteTrackingLine(
    points: List<GeoPoint>,
): MapDrawing = MapDrawing(
    id = TRACKED_SAVED_ROUTE_DRAWING_ID,
    featureType = DrawingFeatureType.LINE,
    points = points,
)
