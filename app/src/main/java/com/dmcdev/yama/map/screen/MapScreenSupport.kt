package com.dmcdev.yama.map.screen

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.dmcdev.yama.OfflineRegionMetadata
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.RegionBoundsSnapshot
import com.dmcdev.yama.resolveOfflineRegionDisplayLabel
import com.dmcdev.yama.resolveRecordingRegionId
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineRegion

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
        activeRegionName ?: onlineRegion.name
        ?: resolveRecordingRegionId(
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
