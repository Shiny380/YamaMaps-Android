package com.dmcdev.yama.map.screen

import android.content.Context
import android.widget.Toast
import com.dmcdev.yama.MapViewModel
import com.dmcdev.yama.StyleStateBucket
import com.dmcdev.yama.TileSource
import com.dmcdev.yama.files.ExternalGeoJsonImportAction
import com.dmcdev.yama.files.resolveExternalGeoJsonImportAction
import com.dmcdev.yama.map.featureTypel.MapMode
import com.dmcdev.yama.map.location.MapScreenLocationController
import com.dmcdev.yama.map.location.estimateFirstTileZoomForBounds
import com.dmcdev.yama.map.screen.route.DisplayedSavedRoute
import com.dmcdev.yama.map.screen.route.MapRouteDisplayState
import com.dmcdev.yama.map.screen.route.RouteDisplayDecision
import com.dmcdev.yama.map.screen.route.RouteDisplayPayload
import com.dmcdev.yama.map.screen.route.resolveImportedRouteDisplayDecision
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.RegionSelection
import com.dmcdev.yama.offline.RememberRegionSelection
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.utils.getFilteredStyleURL
import com.dmcdev.yama.utils.getStyleIdFromURL
import com.dmcdev.yama.utils.getStyleURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.offline.OfflineRegion

internal fun openRecordingPicker(
    recordingRegionId: String?,
    setShowRecordingPicker: (Boolean) -> Unit,
) {
    if (recordingRegionId == null) return
    setShowRecordingPicker(true)
}

internal suspend fun refreshMapScreenSavedRecordings(
    routeGpxRepository: RouteGpxRepository,
    currentUserId: String?,
    regionId: String?,
    setSavedRecordings: (List<SavedRouteRecording>) -> Unit,
    getDisplayedSavedRoute: () -> DisplayedSavedRoute?,
    clearDisplayedSavedRoute: () -> Unit,
) {
    if (regionId == null) {
        setSavedRecordings(emptyList())
        clearDisplayedSavedRoute()
        return
    }
    val recordings = withContext(Dispatchers.IO) {
        routeGpxRepository.listSavedRecordings(currentUserId, regionId)
    }
    setSavedRecordings(recordings)
    val displayedRoute = getDisplayedSavedRoute()
    if (displayedRoute?.recording != null &&
        displayedRoute.recordingId !in recordings.map(SavedRouteRecording::id).toSet()
    ) {
        clearDisplayedSavedRoute()
    }
}

internal fun handleLocationButtonClick(
    locationController: MapScreenLocationController,
    requestLocationPermission: () -> Unit,
) {
    locationController.handleLocationButtonClick(
        requestPermission = requestLocationPermission,
    )
}

internal fun onExternalGeoJsonImported(
    context: Context,
    mapViewModel: MapViewModel,
    activeCanvasRegionId: String?,
    result: SharedGeoJsonImportResult,
) {
    val targetRegionId = result.payload.regionId
    when (
        resolveExternalGeoJsonImportAction(
            targetRegionId = targetRegionId,
            activeCanvasRegionId = activeCanvasRegionId,
            openResult = if (targetRegionId != activeCanvasRegionId) {
                mapViewModel.openRegionById(targetRegionId)
            } else {
                null
            },
        )
    ) {
        ExternalGeoJsonImportAction.None,
        ExternalGeoJsonImportAction.OpenTargetRegion -> Unit

        is ExternalGeoJsonImportAction.ShowError -> {
            Toast.makeText(
                context,
                "Imported GeoJSON region not available in app.",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
}

internal fun onExternalGpxImported(
    context: Context,
    mapViewModel: MapViewModel,
    mapMode: MapMode,
    offlineRegion: OfflineRegion?,
    routeDisplayState: MapRouteDisplayState,
    showRoute: (RouteDisplayPayload) -> Unit,
    result: SharedGpxImportResult,
) {
    val payload = RouteDisplayPayload(
        recording = result.result.recording,
        recordingId = result.result.recording.id,
        regionId = result.result.recording.regionMetadata.regionId,
        name = result.loadedRoute.name,
        notes = result.loadedRoute.notes,
        recordedDurationMillis = result.loadedRoute.recordedDurationMillis,
        stats = result.routeStats,
        points = result.loadedRoute.points,
        startTrackingOnDisplay = false,
    )
    when (
        val decision = resolveImportedRouteDisplayDecision(
            mapMode = mapMode,
            openResult = payload.regionId?.let(mapViewModel::openRegionById),
            offlineRegion = offlineRegion,
            payload = payload,
        )
    ) {
        is RouteDisplayDecision.Defer -> {
            routeDisplayState.pendingRouteDisplayRequest.value = decision.request
        }

        is RouteDisplayDecision.ShowError -> {
            Toast.makeText(context, decision.message, Toast.LENGTH_SHORT).show()
        }

        is RouteDisplayDecision.ShowNow -> showRoute(decision.payload)
    }
}

internal fun createMapScreenDownloadRegionSave(
    onlineRegion: NavRegion?,
    downloadRegionSelection: androidx.compose.runtime.MutableState<RememberRegionSelection>,
    onlineStyleState: StyleStateBucket,
    mapLibreMap: MapLibreMap?,
    mapViewModel: MapViewModel,
): (List<TileSource>) -> Unit = onDownloadRegionSave@{ selectedTilesets ->
    val region = onlineRegion ?: return@onDownloadRegionSave
    val savedDownloadRegion = RegionSelection(downloadRegionSelection.value)
    val selectedSourceIds = selectedTilesets.map { it.id }
    val styleIdForOffline = onlineStyleState.selectedStyleId
        ?: getStyleIdFromURL(onlineStyleState.loadedStyleUri)
        ?: getStyleIdFromURL(onlineStyleState.requestedStyleUri)
        ?: error("Online style ID unavailable for offline region ${region.id}")
    val styleUriForOffline = getFilteredStyleURL(
        styleId = styleIdForOffline,
        selectedSourceIds = selectedSourceIds,
    )
    val onlineStyleUriForDefaultRegion =
        onlineStyleState.selectedStyleId?.let { getStyleURL(it) }
            ?: onlineStyleState.loadedStyleUri
            ?: onlineStyleState.requestedStyleUri
            ?: error("Online style URI unavailable for default region ${region.id}")
    val regionBounds = region.bounds
        ?: error("Online region bounds unavailable for offline region ${region.id}")
    val defaultRegionMinZoom = estimateFirstTileZoomForBounds(
        map = mapLibreMap,
        bounds = regionBounds,
    )
    mapViewModel.createOfflineRegion(
        region = savedDownloadRegion,
        regionId = region.id,
        sourceRegionName = region.name,
        styleUri = styleUriForOffline,
        onlineStyleUri = onlineStyleUriForDefaultRegion,
        sourceRegionBounds = regionBounds,
        defaultRegionMinZoom = defaultRegionMinZoom,
        styleId = styleIdForOffline,
        selectedSourceIds = selectedSourceIds,
    )
}
