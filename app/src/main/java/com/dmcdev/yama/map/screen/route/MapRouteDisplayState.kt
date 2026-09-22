package com.dmcdev.yama.map.screen.route

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import com.dmcdev.yama.cloud.TransientActivity
import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.LineTrackingResult
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.formatMeasurementDistance
import com.dmcdev.yama.map.featureTypel.MapActivityState
import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.calculateRecordedRouteStats
import com.dmcdev.yama.record.cloud.ActivityCloudSummary

private const val TRACKED_LINE_TARGET_KIND_NONE = "none"
private const val TRACKED_LINE_TARGET_KIND_DRAWING = "drawing"
private const val TRACKED_LINE_TARGET_KIND_SAVED_ROUTE = "saved_route"
private const val TRACKED_LINE_TARGET_NULL_REGION = "__null_region__"

internal fun transientActivityRouteDisplayPayload(
    activity: TransientActivity,
): RouteDisplayPayload {
    val route = activity.route
    return RouteDisplayPayload(
        recording = null,
        recordingId = "cloud:${activity.cloudActivityId}",
        regionId = route.regionMetadata?.regionId,
        name = route.name,
        notes = route.notes,
        recordedDurationMillis = route.recordedDurationMillis,
        stats = calculateRecordedRouteStats(route),
        points = route.points,
        startTrackingOnDisplay = false,
        cloudOnlyActivity = activity.cloudSummary,
        transientRoute = route,
    )
}

internal data class DisplayedSavedRoute(
    val recording: SavedRouteRecording?,
    val recordingId: String,
    val regionId: String?,
    val name: String,
    val notes: String,
    val recordedDurationMillis: Long?,
    val stats: RecordedRouteStats,
    val points: List<RecordedTrackPoint>,
    val cloudOnlyActivity: ActivityCloudSummary? = null,
    val transientRoute: RecordedRoute? = null,
)

internal fun replaceCloudOnlyActivityWithSavedRecording(
    displayedSavedRoute: DisplayedSavedRoute?,
    cloudActivityId: String,
    recording: SavedRouteRecording,
): DisplayedSavedRoute? {
    if (displayedSavedRoute?.cloudOnlyActivity?.activityId != cloudActivityId) {
        return displayedSavedRoute
    }
    return displayedSavedRoute.copy(
        recording = recording,
        recordingId = recording.id,
        regionId = recording.regionMetadata.regionId,
        name = recording.name,
        notes = recording.notes,
        cloudOnlyActivity = null,
        transientRoute = null,
    )
}

internal fun applyUpdatedRecordingInfoToDisplayedSavedRoute(
    displayedSavedRoute: DisplayedSavedRoute?,
    originalRecordingId: String,
    updatedRecording: SavedRouteRecording,
): DisplayedSavedRoute? {
    if (displayedSavedRoute?.recordingId != originalRecordingId ||
        displayedSavedRoute.recording == null
    ) {
        return displayedSavedRoute
    }
    return displayedSavedRoute.copy(
        recording = updatedRecording,
        recordingId = updatedRecording.id,
        regionId = updatedRecording.regionMetadata.regionId,
        name = updatedRecording.name,
        notes = updatedRecording.notes,
    )
}

internal data class RouteDisplayPayload(
    val recording: SavedRouteRecording?,
    val recordingId: String,
    val regionId: String?,
    val name: String,
    val notes: String,
    val recordedDurationMillis: Long?,
    val stats: RecordedRouteStats,
    val points: List<RecordedTrackPoint>,
    val startTrackingOnDisplay: Boolean,
    val cloudOnlyActivity: ActivityCloudSummary? = null,
    val transientRoute: RecordedRoute? = null,
)

internal sealed interface PendingRouteDisplayRequest {
    val payload: RouteDisplayPayload

    data class AwaitOfflineRegion(
        override val payload: RouteDisplayPayload,
        val originOfflineRegionId: Long?,
        val targetOfflineRegionId: Long,
    ) : PendingRouteDisplayRequest

    data class AwaitRecordingRegion(
        override val payload: RouteDisplayPayload,
        val targetRegionId: String,
    ) : PendingRouteDisplayRequest
}

internal sealed interface TrackedLineTarget {
    data class Drawing(val drawingId: String) : TrackedLineTarget

    data class SavedRoute(
        val recordingId: String,
        val routeRegionId: String?,
        val points: List<GeoPoint>,
    ) : TrackedLineTarget
}

internal data class MapRouteDisplayState(
    val displayedSavedRoute: MutableState<DisplayedSavedRoute?>,
    val isDisplayedSavedRouteVisible: MutableState<Boolean>,
    val savedRouteSelectionRequestToken: MutableState<Int>,
    val pendingRouteDisplayRequest: MutableState<PendingRouteDisplayRequest?>,
    val trackedLineTarget: MutableState<TrackedLineTarget?>,
    val trackedLineDistances: MutableState<LineTrackingResult?>,
)

@Composable
internal fun rememberMapRouteDisplayState(): MapRouteDisplayState {
    val trackedLineTarget = rememberSaveable(saver = TrackedLineTargetStateSaver) {
        mutableStateOf<TrackedLineTarget?>(null)
    }
    return MapRouteDisplayState(
        displayedSavedRoute = remember { mutableStateOf<DisplayedSavedRoute?>(null) },
        isDisplayedSavedRouteVisible = rememberSaveable { mutableStateOf(false) },
        savedRouteSelectionRequestToken = remember { mutableStateOf(0) },
        pendingRouteDisplayRequest = remember {
            mutableStateOf<PendingRouteDisplayRequest?>(null)
        },
        trackedLineTarget = trackedLineTarget,
        trackedLineDistances = remember { mutableStateOf<LineTrackingResult?>(null) },
    )
}

internal fun MapDrawing.isTrackableLineDrawing(): Boolean =
    featureType == DrawingFeatureType.LINE && points.size >= 2

internal fun saveTrackedLineTarget(target: TrackedLineTarget?): Any = when (target) {
    null -> listOf(TRACKED_LINE_TARGET_KIND_NONE)
    is TrackedLineTarget.Drawing -> listOf(
        TRACKED_LINE_TARGET_KIND_DRAWING,
        target.drawingId,
    )

    is TrackedLineTarget.SavedRoute -> buildList<Any> {
        add(TRACKED_LINE_TARGET_KIND_SAVED_ROUTE)
        add(target.recordingId)
        add(target.routeRegionId ?: TRACKED_LINE_TARGET_NULL_REGION)
        target.points.forEach { point ->
            add(point.latitude)
            add(point.longitude)
        }
    }
}

internal fun restoreTrackedLineTarget(saved: Any): TrackedLineTarget? {
    val values = saved as? List<*> ?: return null
    return when (values.firstOrNull()) {
        TRACKED_LINE_TARGET_KIND_NONE -> null
        TRACKED_LINE_TARGET_KIND_DRAWING -> {
            val drawingId = values.getOrNull(1) as? String ?: return null
            TrackedLineTarget.Drawing(drawingId)
        }

        TRACKED_LINE_TARGET_KIND_SAVED_ROUTE -> {
            val recordingId = values.getOrNull(1) as? String ?: return null
            val routeRegionId = (values.getOrNull(2) as? String)
                ?.takeUnless { it == TRACKED_LINE_TARGET_NULL_REGION }
            val coordinates = values.drop(3)
            if (coordinates.size < 4 || coordinates.size % 2 != 0) return null
            val points = coordinates.chunked(2).map { coordinatePair ->
                GeoPoint(
                    latitude = coordinatePair[0] as? Double ?: return null,
                    longitude = coordinatePair[1] as? Double ?: return null,
                )
            }
            TrackedLineTarget.SavedRoute(
                recordingId = recordingId,
                routeRegionId = routeRegionId,
                points = points,
            ).takeIf { it.points.size >= 2 }
        }

        else -> null
    }
}

internal val TrackedLineTargetStateSaver: Saver<MutableState<TrackedLineTarget?>, Any> = Saver(
    save = { state -> saveTrackedLineTarget(state.value) },
    restore = { saved -> mutableStateOf(restoreTrackedLineTarget(saved)) },
)

internal fun resolveTrackedLineDrawingId(
    trackedLineTarget: TrackedLineTarget?,
): String? = (trackedLineTarget as? TrackedLineTarget.Drawing)?.drawingId

internal fun resolveTrackedSavedRouteRecordingId(
    trackedLineTarget: TrackedLineTarget?,
): String? = (trackedLineTarget as? TrackedLineTarget.SavedRoute)?.recordingId

internal fun isTrackingSelectedDrawing(
    selectedDrawing: MapDrawing?,
    trackedLineTarget: TrackedLineTarget?,
): Boolean = trackedLineTarget is TrackedLineTarget.Drawing &&
        selectedDrawing?.id == trackedLineTarget.drawingId

internal fun canTrackSavedRoute(
    points: List<RecordedTrackPoint>,
): Boolean = points.size >= 2

internal fun isTrackingSavedRoute(
    recordingId: String,
    trackedLineTarget: TrackedLineTarget?,
): Boolean = trackedLineTarget is TrackedLineTarget.SavedRoute &&
        trackedLineTarget.recordingId == recordingId

internal fun savedRouteToTrackedLineTarget(
    recordingId: String,
    routeRegionId: String?,
    points: List<RecordedTrackPoint>,
): TrackedLineTarget.SavedRoute? {
    val linePoints = points.map { point ->
        GeoPoint(latitude = point.latitude, longitude = point.longitude)
    }
    return TrackedLineTarget.SavedRoute(
        recordingId = recordingId,
        routeRegionId = routeRegionId,
        points = linePoints,
    ).takeIf { it.points.size >= 2 }
}

internal fun startDrawingLineTracking(
    drawing: MapDrawing,
    routeDisplayState: MapRouteDisplayState,
    setActivityState: (MapActivityState) -> Unit,
) {
    if (!drawing.isTrackableLineDrawing()) return
    routeDisplayState.trackedLineTarget.value = TrackedLineTarget.Drawing(drawing.id)
    routeDisplayState.trackedLineDistances.value = null
    setActivityState(MapActivityState.DEFAULT)
}

internal fun startSavedRouteLineTracking(
    routeDisplayState: MapRouteDisplayState,
    recordingId: String,
    routeRegionId: String? = null,
    points: List<RecordedTrackPoint>,
): Boolean {
    val trackedTarget = savedRouteToTrackedLineTarget(
        recordingId = recordingId,
        routeRegionId = routeRegionId,
        points = points,
    ) ?: return false
    routeDisplayState.trackedLineTarget.value = trackedTarget
    routeDisplayState.trackedLineDistances.value = null
    return true
}

internal fun stopLineTracking(
    routeDisplayState: MapRouteDisplayState,
) {
    routeDisplayState.trackedLineTarget.value = null
    routeDisplayState.trackedLineDistances.value = null
}

internal fun formatLineTrackingDisplay(
    result: LineTrackingResult?,
    drawing: MapDrawing?,
): String {
    val startDistance = result?.distanceToStartMeters?.let(::formatMeasurementDistance) ?: "--"
    val endDistance = result?.distanceToEndMeters?.let(::formatMeasurementDistance) ?: "--"
    val totalDistance =
        drawing?.measurements?.lineDistanceMeters?.let(::formatMeasurementDistance) ?: "--"
    return "start: $startDistance, end: $endDistance, total: $totalDistance"
}
