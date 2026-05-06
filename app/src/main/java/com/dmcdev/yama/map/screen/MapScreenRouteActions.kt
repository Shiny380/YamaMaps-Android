package com.dmcdev.yama.map.screen

import android.content.Context
import android.widget.Toast
import com.dmcdev.yama.MapViewModel
import com.dmcdev.yama.StyleStateBucket
import com.dmcdev.yama.TileSource
import com.dmcdev.yama.files.ExternalGeoJsonImportAction
import com.dmcdev.yama.files.ExternalGpxImportAction
import com.dmcdev.yama.files.resolveExternalGeoJsonImportAction
import com.dmcdev.yama.files.resolveExternalGpxImportAction
import com.dmcdev.yama.map.location.MapScreenLocationController
import com.dmcdev.yama.map.location.centerMapOnRecordedRoute
import com.dmcdev.yama.map.location.estimateFirstTileZoomForBounds
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.RegionSelection
import com.dmcdev.yama.offline.RememberRegionSelection
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.utils.getFilteredStyleURL
import com.dmcdev.yama.utils.getStyleIdFromURL
import com.dmcdev.yama.utils.getStyleURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.offline.OfflineRegion
import org.ramani.compose.CameraPosition

internal fun clearDisplayedSavedRoute(
    bumpSavedRouteSelectionRequestToken: () -> Unit,
    setDisplayedSavedRoute: (DisplayedSavedRoute?) -> Unit,
    setDisplayedSavedRouteVisible: (Boolean) -> Unit,
) {
    bumpSavedRouteSelectionRequestToken()
    setDisplayedSavedRoute(null)
    setDisplayedSavedRouteVisible(false)
}

internal fun showImportedRoute(
    mapView: MapView,
    cameraPosition: androidx.compose.runtime.MutableState<CameraPosition>,
    setDisplayedSavedRoute: (DisplayedSavedRoute?) -> Unit,
    setDisplayedSavedRouteVisible: (Boolean) -> Unit,
    recordingId: String,
    regionId: String?,
    name: String,
    recordedDurationMillis: Long?,
    stats: RecordedRouteStats,
    points: List<RecordedTrackPoint>,
) {
    setDisplayedSavedRoute(
        DisplayedSavedRoute(
            recordingId = recordingId,
            regionId = regionId,
            name = name,
            recordedDurationMillis = recordedDurationMillis,
            stats = stats,
            points = points,
        )
    )
    setDisplayedSavedRouteVisible(true)
    centerMapOnRecordedRoute(
        mapView = mapView,
        routePoints = points,
        cameraPosition = cameraPosition,
    )
}

internal fun dismissRecordingPicker(
    bumpSavedRouteSelectionRequestToken: () -> Unit,
    setShowRecordingPicker: (Boolean) -> Unit,
) {
    bumpSavedRouteSelectionRequestToken()
    setShowRecordingPicker(false)
}

internal fun openRecordingPicker(
    recordingRegionId: String?,
    setShowRecordingPicker: (Boolean) -> Unit,
) {
    if (recordingRegionId == null) return
    setShowRecordingPicker(true)
}

internal suspend fun refreshSavedRecordings(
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
    if (getDisplayedSavedRoute()?.recordingId !in recordings.map(SavedRouteRecording::id).toSet()) {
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
    offlineRegion: OfflineRegion?,
    setPendingOfflineRouteOpen: (PendingOfflineRouteOpenRequest?) -> Unit,
    setPendingImportedRouteDisplay: (PendingImportedRouteDisplayRequest?) -> Unit,
    showImportedRoute: (
        recordingId: String,
        regionId: String?,
        name: String,
        recordedDurationMillis: Long?,
        stats: RecordedRouteStats,
        points: List<RecordedTrackPoint>,
    ) -> Unit,
    result: SharedGpxImportResult,
) {
    val targetRegionId = result.result.recording.regionMetadata.regionId
    when (
        val action = resolveExternalGpxImportAction(
            recordingId = result.result.recording.id,
            targetRegionId = targetRegionId,
            name = result.loadedRoute.name,
            recordedDurationMillis = result.loadedRoute.recordedDurationMillis,
            stats = result.routeStats,
            points = result.loadedRoute.points,
            openResult = targetRegionId?.let(mapViewModel::openRegionById),
            originOfflineRegionId = offlineRegion?.id,
        )
    ) {
        is ExternalGpxImportAction.QueuePendingImportedRoute -> {
            setPendingImportedRouteDisplay(action.request)
        }

        is ExternalGpxImportAction.QueuePendingOfflineRoute -> {
            setPendingOfflineRouteOpen(action.request)
        }

        is ExternalGpxImportAction.ShowRouteNow -> {
            showImportedRoute(
                action.recordingId,
                action.regionId,
                action.name,
                action.recordedDurationMillis,
                action.stats,
                action.points,
            )
        }

        is ExternalGpxImportAction.ShowError -> {
            Toast.makeText(
                context,
                action.message,
                Toast.LENGTH_SHORT,
            ).show()
        }

        else -> Unit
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
    val defaultRegionMinZoom = estimateFirstTileZoomForBounds(
        map = mapLibreMap,
        bounds = region.bounds,
    )
    mapViewModel.createOfflineRegion(
        region = savedDownloadRegion,
        regionId = region.id,
        sourceRegionName = region.name,
        styleUri = styleUriForOffline,
        onlineStyleUri = onlineStyleUriForDefaultRegion,
        sourceRegionBounds = region.bounds,
        defaultRegionMinZoom = defaultRegionMinZoom,
        styleId = styleIdForOffline,
        selectedSourceIds = selectedSourceIds,
    )
}
