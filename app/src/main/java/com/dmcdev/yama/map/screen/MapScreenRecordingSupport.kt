package com.dmcdev.yama.map.screen

import android.content.Context
import android.os.SystemClock
import com.dmcdev.yama.OfflineRegionMetadata
import com.dmcdev.yama.R
import com.dmcdev.yama.map.featureTypel.MapActivityState
import com.dmcdev.yama.map.location.MapScreenLocationController
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.RouteRecordingExitTrigger
import com.dmcdev.yama.record.RouteRecordingInterruptionReason
import com.dmcdev.yama.record.RouteRecordingServiceController
import com.dmcdev.yama.record.RouteRecordingSessionSnapshot
import com.dmcdev.yama.record.RouteRecordingSessionState
import com.dmcdev.yama.record.RouteRecordingStatus
import com.dmcdev.yama.record.hasRouteRecordingNotificationPermission
import com.dmcdev.yama.record.resolveRouteRecordingExit
import com.dmcdev.yama.resolveRecordingRegionId
import com.dmcdev.yama.utils.checkLocationPermissions
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineRegion

private const val PendingRecordingActionStart = "start"
private const val PendingRecordingActionResume = "resume"

internal fun resolveCurrentRecordingRegionId(
    onlineRegion: NavRegion?,
    offlineMetadata: OfflineRegionMetadata?,
    activeRegionId: String?,
    offlineRegion: OfflineRegion?,
): String? = resolveRecordingRegionId(
    onlineRegion = onlineRegion,
    offlineMetadata = offlineMetadata,
    activeRegionId = activeRegionId,
    offlineRegion = offlineRegion,
)

internal fun resolveMapScreenRecordingPickerRegionLabel(
    onlineRegion: NavRegion?,
    activeRegionName: String?,
    activeRegionId: String?,
    offlineMetadata: OfflineRegionMetadata?,
    offlineRegion: OfflineRegion?,
): String? = resolveRecordingPickerRegionLabel(
    onlineRegion = onlineRegion,
    activeRegionName = activeRegionName,
    activeRegionId = activeRegionId,
    offlineMetadata = offlineMetadata,
    offlineRegion = offlineRegion,
)

internal fun resolveMapScreenCurrentRecordingRegionMetadata(
    onlineRegion: NavRegion?,
    offlineMetadata: OfflineRegionMetadata?,
    activeRegionId: String?,
    activeRegionName: String?,
    offlineRegion: OfflineRegion?,
    currentMapOpenKey: String?,
    activeRegionBounds: () -> LatLngBounds?,
): RecordingRegionMetadata? = resolveCurrentRecordingRegionMetadata(
    onlineRegion = onlineRegion,
    offlineMetadata = offlineMetadata,
    activeRegionId = activeRegionId,
    activeRegionName = activeRegionName,
    offlineRegion = offlineRegion,
    currentMapOpenKey = currentMapOpenKey,
    getActiveRegionBounds = activeRegionBounds,
)

internal fun continuePendingRouteRecordingAction(
    context: Context,
    routeRecordingSession: RouteRecordingSessionState,
    resolveCurrentRecordingRegionMetadata: () -> RecordingRegionMetadata?,
    getPendingRouteRecordingPrimaryAction: () -> String?,
    setPendingRouteRecordingPrimaryAction: (String?) -> Unit,
) {
    val pendingAction = getPendingRouteRecordingPrimaryAction() ?: return
    routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
    when (pendingAction) {
        PendingRecordingActionResume -> RouteRecordingServiceController.resume(context)
        else -> RouteRecordingServiceController.start(context)
    }
    setPendingRouteRecordingPrimaryAction(null)
}

internal fun enterRecordSession(
    routeRecordingSession: RouteRecordingSessionState,
    resolveCurrentRecordingRegionMetadata: () -> RecordingRegionMetadata?,
    setActivityState: (MapActivityState) -> Unit,
) {
    routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
    setActivityState(MapActivityState.RECORD)
}

internal fun onRecordingPermissionGranted(
    setHasLocationPermission: (Boolean) -> Unit,
    continuePendingRouteRecordingAction: () -> Unit,
) {
    setHasLocationPermission(true)
    continuePendingRouteRecordingAction()
}

internal fun onRecordingPermissionDenied(
    routeRecordingSession: RouteRecordingSessionState,
    setHasLocationPermission: (Boolean) -> Unit,
    setPendingRouteRecordingPrimaryAction: (String?) -> Unit,
) {
    setHasLocationPermission(false)
    setPendingRouteRecordingPrimaryAction(null)
    routeRecordingSession.pause(
        nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
        interruptionReason = RouteRecordingInterruptionReason.PERMISSION_LOST,
        interruptionMessageRes = R.string.route_recording_interruption_location_permission_required_to_continue,
    )
}

internal fun beginRouteRecordingForActiveRegion(
    locationController: MapScreenLocationController,
    hasActiveRegion: Boolean,
    recordingSnapshot: RouteRecordingSessionSnapshot,
    requestPermission: () -> Unit,
    enterRecordSession: () -> Unit,
) {
    locationController.beginRouteRecordingForActiveRegion(
        hasActiveRegion = hasActiveRegion,
        hasRecordingDraft = recordingSnapshot.hasDraft,
        requestPermission = requestPermission,
        enterRecordSession = enterRecordSession,
    )
}

internal fun startOrResumeRouteRecording(
    recordingSnapshot: RouteRecordingSessionSnapshot,
    startRouteRecording: () -> Unit,
    resumeRouteRecording: () -> Unit,
) {
    if (recordingSnapshot.status == RouteRecordingStatus.PAUSED ||
        recordingSnapshot.hasStartedRecording
    ) {
        resumeRouteRecording()
    } else {
        startRouteRecording()
    }
}

internal fun startRouteRecording(
    context: Context,
    routeRecordingSession: RouteRecordingSessionState,
    resolveCurrentRecordingRegionMetadata: () -> RecordingRegionMetadata?,
    setPendingRouteRecordingPrimaryAction: (String?) -> Unit,
    requestRecordingNotificationPermission: () -> Unit,
    setHasLocationPermission: (Boolean) -> Unit,
    launchRecordingPermissionRequest: () -> Unit,
    continuePendingRouteRecordingAction: () -> Unit,
) {
    performRouteRecordingStartOrResume(
        context = context,
        routeRecordingSession = routeRecordingSession,
        resolveCurrentRecordingRegionMetadata = resolveCurrentRecordingRegionMetadata,
        setPendingRouteRecordingPrimaryAction = setPendingRouteRecordingPrimaryAction,
        pendingAction = PendingRecordingActionStart,
        requestRecordingNotificationPermission = requestRecordingNotificationPermission,
        setHasLocationPermission = setHasLocationPermission,
        launchRecordingPermissionRequest = launchRecordingPermissionRequest,
        continuePendingRouteRecordingAction = continuePendingRouteRecordingAction,
    )
}

internal fun resumeRouteRecording(
    context: Context,
    routeRecordingSession: RouteRecordingSessionState,
    resolveCurrentRecordingRegionMetadata: () -> RecordingRegionMetadata?,
    setPendingRouteRecordingPrimaryAction: (String?) -> Unit,
    requestRecordingNotificationPermission: () -> Unit,
    setHasLocationPermission: (Boolean) -> Unit,
    launchRecordingPermissionRequest: () -> Unit,
    continuePendingRouteRecordingAction: () -> Unit,
) {
    performRouteRecordingStartOrResume(
        context = context,
        routeRecordingSession = routeRecordingSession,
        resolveCurrentRecordingRegionMetadata = resolveCurrentRecordingRegionMetadata,
        setPendingRouteRecordingPrimaryAction = setPendingRouteRecordingPrimaryAction,
        pendingAction = PendingRecordingActionResume,
        requestRecordingNotificationPermission = requestRecordingNotificationPermission,
        setHasLocationPermission = setHasLocationPermission,
        launchRecordingPermissionRequest = launchRecordingPermissionRequest,
        continuePendingRouteRecordingAction = continuePendingRouteRecordingAction,
    )
}

private fun performRouteRecordingStartOrResume(
    context: Context,
    routeRecordingSession: RouteRecordingSessionState,
    resolveCurrentRecordingRegionMetadata: () -> RecordingRegionMetadata?,
    setPendingRouteRecordingPrimaryAction: (String?) -> Unit,
    pendingAction: String,
    requestRecordingNotificationPermission: () -> Unit,
    setHasLocationPermission: (Boolean) -> Unit,
    launchRecordingPermissionRequest: () -> Unit,
    continuePendingRouteRecordingAction: () -> Unit,
) {
    if (!hasRouteRecordingNotificationPermission(context)) {
        setPendingRouteRecordingPrimaryAction(pendingAction)
        requestRecordingNotificationPermission()
        return
    }
    val hasLocationPermission = checkLocationPermissions(context)
    setHasLocationPermission(hasLocationPermission)
    if (!hasLocationPermission) {
        setPendingRouteRecordingPrimaryAction(pendingAction)
        launchRecordingPermissionRequest()
        return
    }
    routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
    setPendingRouteRecordingPrimaryAction(pendingAction)
    continuePendingRouteRecordingAction()
}

internal fun pauseRouteRecording(context: Context) {
    RouteRecordingServiceController.pause(context)
}

internal fun applyRouteRecordingExit(
    context: Context,
    routeRecordingSession: RouteRecordingSessionState,
    trigger: RouteRecordingExitTrigger,
    setPendingRouteRecordingPrimaryAction: (String?) -> Unit,
    setShowRecordingCancelDialog: (Boolean) -> Unit,
    setShowSaveRouteDialog: (Boolean) -> Unit,
    setActivityState: (MapActivityState) -> Unit,
) {
    val resolution = resolveRouteRecordingExit(trigger)
    setPendingRouteRecordingPrimaryAction(null)
    setShowRecordingCancelDialog(false)
    setShowSaveRouteDialog(false)
    if (resolution.shouldStopBackgroundCapture) {
        RouteRecordingServiceController.stop(context)
    }
    if (resolution.shouldClearDraft) {
        routeRecordingSession.clearDraft()
    }
    setActivityState(resolution.nextActivityState)
}

internal fun showSaveRouteDialog(
    routeGpxRepository: RouteGpxRepository,
    recordingSnapshot: RouteRecordingSessionSnapshot,
    setRecordingTitle: (String) -> Unit,
    setRecordingSaveStartedAtEpochMillis: (Long) -> Unit,
    setShowSaveRouteDialog: (Boolean) -> Unit,
) {
    if (!recordingSnapshot.canSave) return
    val startedAtEpochMillis = System.currentTimeMillis()
    setRecordingSaveStartedAtEpochMillis(startedAtEpochMillis)
    setRecordingTitle(
        routeGpxRepository.buildDefaultRouteTitle(
            exportedAtEpochMillis = startedAtEpochMillis,
            regionName = recordingSnapshot.regionMetadata?.regionName,
        ),
    )
    setShowSaveRouteDialog(true)
}
