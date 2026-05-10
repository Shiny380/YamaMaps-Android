package com.dmcdev.yama.map.screen

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.dmcdev.yama.OfflineRegionMetadata
import com.dmcdev.yama.draw.DrawMode
import com.dmcdev.yama.draw.LineTrackingResult
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.formatMeasurementDistance
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.RegionBoundsSnapshot
import com.dmcdev.yama.resolveOfflineRegionDisplayLabel
import com.dmcdev.yama.resolveRecordingRegionId
import com.dmcdev.yama.utils.isCoordinateInsideBounds
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineRegion

internal data class ResolvedOfflineSavedRouteOpen(
    val openInCurrentRegion: Boolean,
    val targetOfflineRegionId: Long? = null,
)

internal data class OfflineSavedRouteCandidate(
    val offlineRegionId: Long,
    val bounds: LatLngBounds,
    val sourceRegionId: String?,
)

internal fun resolveTrackedLineDrawing(
    drawings: List<MapDrawing>,
    trackedLineDrawingId: Long?,
): MapDrawing? = trackedLineDrawingId?.let { drawingId ->
    drawings.firstOrNull { drawing -> drawing.id == drawingId }
}?.takeIf(MapDrawing::isTrackableLineDrawing)

internal fun MapDrawing.isTrackableLineDrawing(): Boolean =
    mode == DrawMode.LINE && points.size >= 2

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

internal sealed interface LineTrackingEffectUpdate {
    data object ClearTracking : LineTrackingEffectUpdate
    data object ClearDistances : LineTrackingEffectUpdate
    data object Recalculate : LineTrackingEffectUpdate
}

internal fun resolveLineTrackingEffectUpdate(
    trackedLineDrawingId: Long?,
    trackedLineDrawing: MapDrawing?,
    hasUserLocationFix: Boolean,
): LineTrackingEffectUpdate = when {
    trackedLineDrawingId == null -> LineTrackingEffectUpdate.ClearDistances
    trackedLineDrawing == null -> LineTrackingEffectUpdate.ClearTracking
    !hasUserLocationFix -> LineTrackingEffectUpdate.ClearDistances
    else -> LineTrackingEffectUpdate.Recalculate
}

internal fun Color.toRamaniColorString(): String {
    val rgb = toArgb() and 0x00FFFFFF
    return String.format("#%06X", rgb)
}

internal fun resolveRecordingPickerRegionLabel(
    onlineRegion: NavRegion?,
    activeRegionName: String?,
    activeRegionId: String?,
    offlineMetadata: OfflineRegionMetadata?,
    offlineRegion: OfflineRegion?,
): String? =
    if (onlineRegion != null) {
        activeRegionName ?: onlineRegion.name ?: resolveRecordingRegionId(
            onlineRegion = onlineRegion,
            offlineMetadata = offlineMetadata,
            activeRegionId = activeRegionId,
            offlineRegion = offlineRegion,
        )
    } else {
        resolveOfflineRegionDisplayLabel(
            offlineMetadata = offlineMetadata,
            activeRegionId = activeRegionId,
            offlineRegion = offlineRegion,
        ) ?: resolveRecordingRegionId(
            onlineRegion = onlineRegion,
            offlineMetadata = offlineMetadata,
            activeRegionId = activeRegionId,
            offlineRegion = offlineRegion,
        )
    }

internal fun resolveCurrentRecordingRegionMetadata(
    onlineRegion: NavRegion?,
    offlineMetadata: OfflineRegionMetadata?,
    activeRegionId: String?,
    activeRegionName: String?,
    offlineRegion: OfflineRegion?,
    currentMapOpenKey: String?,
    getActiveRegionBounds: () -> LatLngBounds?,
): RecordingRegionMetadata? {
    val regionName = if (onlineRegion != null) {
        activeRegionName ?: onlineRegion.name
    } else {
        resolveOfflineRegionDisplayLabel(
            offlineMetadata = offlineMetadata,
            activeRegionId = activeRegionId,
            offlineRegion = offlineRegion,
        )
    }
    val regionId = resolveRecordingRegionId(
        onlineRegion = onlineRegion,
        offlineMetadata = offlineMetadata,
        activeRegionId = activeRegionId,
        offlineRegion = offlineRegion,
    )
    if (regionName == null && regionId == null) return null
    val bounds = getActiveRegionBounds()?.let { activeBounds ->
        RegionBoundsSnapshot(
            north = activeBounds.latitudeNorth,
            east = activeBounds.longitudeEast,
            south = activeBounds.latitudeSouth,
            west = activeBounds.longitudeWest,
        )
    }
    return RecordingRegionMetadata(
        regionId = regionId,
        regionName = regionName,
        regionSlug = slugifyForRecording(regionName ?: regionId),
        source = if (onlineRegion != null) "online" else "offline",
        mapOpenKey = currentMapOpenKey,
        bounds = bounds,
    )
}

private fun slugifyForRecording(value: String?): String? = value
    ?.trim()
    ?.lowercase()
    ?.replace(Regex("[^a-z0-9_-]+"), "_")
    ?.replace(Regex("_+"), "_")
    ?.trim('_')
    ?.takeIf { it.isNotBlank() }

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
