package com.dmcdev.yama.map.screen.route

import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.RegionOpenByIdResult
import com.dmcdev.yama.files.ExternalGpxImportAction
import com.dmcdev.yama.files.resolveExternalGpxImportAction
import com.dmcdev.yama.map.featureTypel.MapMode
import com.dmcdev.yama.map.location.centerMapOnRecordedRoute
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.calculateRecordedRouteStats
import com.dmcdev.yama.utils.isCoordinateInsideBounds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapView
import org.maplibre.android.offline.OfflineRegion
import org.ramani.compose.CameraPositionState

internal data class OfflineSavedRouteCandidate(
    val offlineRegionId: Long,
    val bounds: LatLngBounds,
    val sourceRegionId: String?,
)

internal data class SavedRouteDisplaySelectionState(
    val mapMode: MapMode,
    val currentOfflineRegionId: Long?,
    val currentOfflineRegionBounds: LatLngBounds?,
    val currentOfflineSourceRegionId: String?,
    val offlineRouteCandidates: List<OfflineSavedRouteCandidate>,
)

internal data class SavedRouteDisplaySelectionCallbacks(
    val resolveCurrentRecordingRegionId: () -> String?,
    val resolveCurrentSavedRouteSelectionRequestToken: () -> Int,
    val nextSavedRouteSelectionRequestToken: () -> Int,
    val resolveCurrentRegionNavigationNonce: () -> Int,
    val isRecordingPickerVisible: () -> Boolean,
    val dismissRecordingPicker: () -> Unit,
    val resolveOfflineRegionItem: (Long) -> OfflineRegionItem?,
    val onOfflineRegionSelected: (OfflineRegionItem) -> Unit,
    val setPendingRouteDisplayRequest: (PendingRouteDisplayRequest?) -> Unit,
    val showRoute: (RouteDisplayPayload) -> Unit,
)

internal sealed interface RouteDisplayDecision {
    data class ShowNow(val payload: RouteDisplayPayload) : RouteDisplayDecision
    data class Defer(val request: PendingRouteDisplayRequest) : RouteDisplayDecision
    data class ShowError(val message: String) : RouteDisplayDecision
}

internal fun clearDisplayedSavedRoute(
    routeDisplayState: MapRouteDisplayState,
    clearTracking: Boolean = false,
) {
    routeDisplayState.savedRouteSelectionRequestToken.value += 1
    routeDisplayState.displayedSavedRoute.value = null
    routeDisplayState.isDisplayedSavedRouteVisible.value = false
    routeDisplayState.pendingRouteDisplayRequest.value = null
    if (clearTracking) {
        stopLineTracking(routeDisplayState)
    }
}

internal fun dismissRecordingPicker(
    routeDisplayState: MapRouteDisplayState,
    setShowRecordingPicker: (Boolean) -> Unit,
) {
    routeDisplayState.savedRouteSelectionRequestToken.value += 1
    setShowRecordingPicker(false)
}

internal fun showRoute(
    routeDisplayState: MapRouteDisplayState,
    mapView: MapView,
    cameraPosition: CameraPositionState,
    payload: RouteDisplayPayload,
) {
    routeDisplayState.displayedSavedRoute.value = DisplayedSavedRoute(
        recording = payload.recording,
        recordingId = payload.recordingId,
        regionId = payload.regionId,
        name = payload.name,
        notes = payload.notes,
        recordedDurationMillis = payload.recordedDurationMillis,
        stats = payload.stats,
        points = payload.points,
    )
    routeDisplayState.isDisplayedSavedRouteVisible.value = true
    if (payload.startTrackingOnDisplay) {
        startSavedRouteLineTracking(
            routeDisplayState = routeDisplayState,
            recordingId = payload.recordingId,
            routeRegionId = payload.regionId,
            points = payload.points,
        )
    }
    centerMapOnRecordedRoute(
        mapView = mapView,
        routePoints = payload.points,
        cameraPosition = cameraPosition,
    )
}

internal fun openSavedRecordingFromPicker(
    context: Context,
    coroutineScope: CoroutineScope,
    routeGpxRepository: RouteGpxRepository,
    savedRecording: SavedRouteRecording,
    startTrackingOnDisplay: Boolean,
    state: SavedRouteDisplaySelectionState,
    callbacks: SavedRouteDisplaySelectionCallbacks,
) {
    val selectionRegionId = callbacks.resolveCurrentRecordingRegionId()
    val selectionNavigationNonce = callbacks.resolveCurrentRegionNavigationNonce()
    openSavedRecordingOnMap(
        context = context,
        coroutineScope = coroutineScope,
        routeGpxRepository = routeGpxRepository,
        savedRecording = savedRecording,
        startTrackingOnDisplay = startTrackingOnDisplay,
        state = state,
        callbacks = callbacks,
        shouldAbortLoadedResult = { requestToken ->
            requestToken != callbacks.resolveCurrentSavedRouteSelectionRequestToken() ||
                    selectionRegionId != callbacks.resolveCurrentRecordingRegionId() ||
                    selectionNavigationNonce != callbacks.resolveCurrentRegionNavigationNonce() ||
                    !callbacks.isRecordingPickerVisible()
        },
        onBeforeOpenDeferredOfflineRegion = callbacks.dismissRecordingPicker,
        onBeforeShowRoute = callbacks.dismissRecordingPicker,
    )
}

internal fun openSavedRecordingOnMap(
    context: Context,
    coroutineScope: CoroutineScope,
    routeGpxRepository: RouteGpxRepository,
    savedRecording: SavedRouteRecording,
    startTrackingOnDisplay: Boolean,
    state: SavedRouteDisplaySelectionState,
    callbacks: SavedRouteDisplaySelectionCallbacks,
    shouldAbortLoadedResult: (Int) -> Boolean = { false },
    onBeforeOpenDeferredOfflineRegion: () -> Unit = {},
    onBeforeShowRoute: () -> Unit = {},
) {
    coroutineScope.launch {
        val requestToken = callbacks.nextSavedRouteSelectionRequestToken()
        val selectionStartElapsed = SystemClock.elapsedRealtime()
        val loadedRoute = withContext(Dispatchers.IO) {
            routeGpxRepository.loadSavedRoute(savedRecording)
        }
        if (shouldAbortLoadedResult(requestToken)) return@launch
        val loadedPoints = loadedRoute?.points.orEmpty()
        if (loadedPoints.isEmpty()) {
            Log.e(
                MAP_SCREEN_TAG,
                "Saved route load failed or returned no points for recordingId=${savedRecording.id} file=${savedRecording.backingFile.absolutePath}",
            )
            Toast.makeText(context, "Could not load route.", Toast.LENGTH_SHORT).show()
            return@launch
        }
        Log.d(
            MAP_SCREEN_TAG,
            "Saved route selection finished recordingId=${savedRecording.id} totalElapsedMs=${SystemClock.elapsedRealtime() - selectionStartElapsed}",
        )
        val routeStats = loadedRoute?.let(::calculateRecordedRouteStats)
            ?: calculateRecordedRouteStats(
                points = loadedPoints,
                recordedDurationMillis = null,
            )
        when (
            val decision = resolveSavedRecordingDisplayDecision(
                savedRecording = savedRecording,
                loadedRoute = loadedRoute,
                routeStats = routeStats,
                loadedPoints = loadedPoints,
                state = state,
                startTrackingOnDisplay = startTrackingOnDisplay,
            )
        ) {
            is RouteDisplayDecision.Defer -> {
                val pending = decision.request as? PendingRouteDisplayRequest.AwaitOfflineRegion
                    ?: return@launch
                val fallbackRegion =
                    callbacks.resolveOfflineRegionItem(pending.targetOfflineRegionId)
                        ?: return@launch
                callbacks.setPendingRouteDisplayRequest(decision.request)
                onBeforeOpenDeferredOfflineRegion()
                callbacks.onOfflineRegionSelected(fallbackRegion)
            }

            is RouteDisplayDecision.ShowError -> {
                Toast.makeText(context, decision.message, Toast.LENGTH_SHORT).show()
            }

            is RouteDisplayDecision.ShowNow -> {
                onBeforeShowRoute()
                callbacks.showRoute(decision.payload)
            }
        }
    }
}

internal fun resolveSavedRecordingDisplayDecision(
    savedRecording: SavedRouteRecording,
    loadedRoute: RecordedRoute?,
    routeStats: RecordedRouteStats,
    loadedPoints: List<RecordedTrackPoint>,
    state: SavedRouteDisplaySelectionState,
    startTrackingOnDisplay: Boolean,
): RouteDisplayDecision {
    val payload = RouteDisplayPayload(
        recording = savedRecording,
        recordingId = savedRecording.id,
        regionId = savedRecording.regionMetadata.regionId,
        name = loadedRoute?.name ?: savedRecording.name,
        notes = loadedRoute?.notes ?: savedRecording.notes,
        recordedDurationMillis = loadedRoute?.recordedDurationMillis,
        stats = routeStats,
        points = loadedPoints,
        startTrackingOnDisplay = startTrackingOnDisplay,
    )
    if (state.mapMode == MapMode.OFFLINE) {
        val resolvedOfflineOpen = resolveOfflineSavedRouteOpen(
            routePoints = loadedPoints,
            currentOfflineRegionId = state.currentOfflineRegionId,
            currentOfflineRegionBounds = state.currentOfflineRegionBounds,
            currentSourceRegionId = state.currentOfflineSourceRegionId,
            offlineRegions = state.offlineRouteCandidates,
        )
        val fallbackRegionId = resolvedOfflineOpen
            ?.takeUnless(ResolvedOfflineSavedRouteOpen::openInCurrentRegion)
            ?.targetOfflineRegionId
        if (fallbackRegionId != null) {
            return RouteDisplayDecision.Defer(
                PendingRouteDisplayRequest.AwaitOfflineRegion(
                    payload = payload,
                    originOfflineRegionId = state.currentOfflineRegionId,
                    targetOfflineRegionId = fallbackRegionId,
                ),
            )
        }
        if (resolvedOfflineOpen?.openInCurrentRegion != true) {
            return RouteDisplayDecision.ShowError("No offline region for route")
        }
    }
    return RouteDisplayDecision.ShowNow(payload)
}

internal fun resolveImportedRouteDisplayDecision(
    mapMode: MapMode,
    openResult: RegionOpenByIdResult?,
    offlineRegion: OfflineRegion?,
    payload: RouteDisplayPayload,
): RouteDisplayDecision = when (
    val action = resolveExternalGpxImportAction(
        recordingId = payload.recordingId,
        targetRegionId = payload.regionId,
        name = payload.name,
        recordedDurationMillis = payload.recordedDurationMillis,
        stats = payload.stats,
        points = payload.points,
        openResult = openResult,
        originOfflineRegionId = offlineRegion?.id,
    )
) {
    is ExternalGpxImportAction.QueuePendingImportedRoute -> {
        RouteDisplayDecision.Defer(
            PendingRouteDisplayRequest.AwaitRecordingRegion(
                payload = payload,
                targetRegionId = action.request.targetRegionId,
            ),
        )
    }

    is ExternalGpxImportAction.QueuePendingOfflineRoute -> {
        RouteDisplayDecision.Defer(
            PendingRouteDisplayRequest.AwaitOfflineRegion(
                payload = payload,
                originOfflineRegionId = action.request.originOfflineRegionId,
                targetOfflineRegionId = action.request.targetOfflineRegionId,
            ),
        )
    }

    is ExternalGpxImportAction.ShowRouteNow -> RouteDisplayDecision.ShowNow(payload)
    is ExternalGpxImportAction.ShowError -> RouteDisplayDecision.ShowError(action.message)
    is ExternalGpxImportAction.QueuePendingImportedRoute,
    is ExternalGpxImportAction.QueuePendingOfflineRoute -> if (mapMode == MapMode.OFFLINE) {
        RouteDisplayDecision.ShowError("Could not open route.")
    } else {
        RouteDisplayDecision.ShowNow(payload)
    }
}

internal data class ResolvedOfflineSavedRouteOpen(
    val openInCurrentRegion: Boolean,
    val targetOfflineRegionId: Long? = null,
)

internal fun resolveOfflineSavedRouteOpen(
    routePoints: List<RecordedTrackPoint>,
    currentOfflineRegionId: Long?,
    currentOfflineRegionBounds: LatLngBounds?,
    currentSourceRegionId: String?,
    offlineRegions: List<OfflineSavedRouteCandidate>,
): ResolvedOfflineSavedRouteOpen? {
    if (!routeMatchesBounds(routePoints, currentOfflineRegionBounds)) {
        val canonicalSourceRegionId =
            currentSourceRegionId?.takeIf { it.isNotBlank() } ?: return null
        val fallbackRegion = offlineRegions.firstOrNull { region ->
            region.offlineRegionId != currentOfflineRegionId &&
                    region.sourceRegionId == canonicalSourceRegionId &&
                    routeMatchesBounds(routePoints, region.bounds)
        } ?: return null
        return ResolvedOfflineSavedRouteOpen(
            openInCurrentRegion = false,
            targetOfflineRegionId = fallbackRegion.offlineRegionId,
        )
    }

    return ResolvedOfflineSavedRouteOpen(
        openInCurrentRegion = true,
        targetOfflineRegionId = currentOfflineRegionId,
    )
}

private fun routeMatchesBounds(
    routePoints: List<RecordedTrackPoint>,
    bounds: LatLngBounds?,
): Boolean {
    bounds ?: return false
    val routeStart = routePoints.firstOrNull() ?: return false
    val routeEnd = routePoints.lastOrNull() ?: return false
    return isCoordinateInsideBounds(routeStart.latitude, routeStart.longitude, bounds) &&
            isCoordinateInsideBounds(routeEnd.latitude, routeEnd.longitude, bounds)
}
