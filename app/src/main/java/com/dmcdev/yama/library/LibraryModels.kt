package com.dmcdev.yama.library

import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.savedplan.LibraryCanvasSyncUiState
import com.dmcdev.yama.draw.savedplan.buildLibraryCanvasSyncUiState
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.offline.flattenRegions
import com.dmcdev.yama.parseOfflineRegionMetadata
import com.dmcdev.yama.record.SavedRouteRecording

data class LibraryOfflineRegionSource(
    val regionId: String? = null,
    val sourceRegionId: String? = null,
    val sourceRegionName: String? = null,
)

data class LibraryCanvasRow(
    val regionId: String,
    val regionDisplayLabel: String,
    val updatedAtEpochMs: Long,
    val canvas: SavedCanvas,
    val sync: LibraryCanvasSyncUiState = buildLibraryCanvasSyncUiState(canvas),
)

data class LibraryRecordingRow(
    val regionId: String,
    val regionDisplayLabel: String,
    val updatedAtEpochMs: Long,
    val recording: SavedRouteRecording,
)

data class LibraryRegionGroup<T>(
    val regionId: String,
    val regionDisplayLabel: String,
    val items: List<T>,
)

fun buildLibraryOfflineRegionSources(
    offlineRegions: List<OfflineRegionItem>,
): List<LibraryOfflineRegionSource> = offlineRegions.map { region ->
    val metadata = runCatching {
        String(region.offlineRegion.metadata, Charsets.UTF_8)
    }.getOrNull()?.let(::parseOfflineRegionMetadata)
    LibraryOfflineRegionSource(
        regionId = metadata?.regionId,
        sourceRegionId = metadata?.sourceRegionId ?: region.sourceRegionId,
        sourceRegionName = metadata?.sourceRegionName,
    )
}

fun buildLibraryRegionLabels(
    availableRegionsRoot: NavRegion?,
    offlineSources: List<LibraryOfflineRegionSource>,
): Map<String, String> {
    val labelsById = linkedMapOf<String, String>()
    availableRegionsRoot
        ?.let(::flattenRegions)
        .orEmpty()
        .forEach { region ->
            region.id.normalizedOrNull()?.let { regionId ->
                labelsById.putIfAbsent(regionId, region.name.ifBlank { regionId })
            }
        }
    offlineSources.forEach { source ->
        val regionId = source.regionId.normalizedOrNull()
        val sourceRegionId = source.sourceRegionId.normalizedOrNull()
        val displayLabel = source.sourceRegionName.normalizedOrNull()
            ?: sourceRegionId
            ?: regionId
        displayLabel ?: return@forEach
        sourceRegionId?.let { labelsById.putIfAbsent(it, displayLabel) }
        regionId?.let { labelsById.putIfAbsent(it, displayLabel) }
    }
    return labelsById
}

fun resolveLibraryRegionDisplayLabel(
    regionId: String,
    regionLabelsById: Map<String, String>,
): String {
    val normalizedRegionId = regionId.normalizedOrNull()
    if (normalizedRegionId == null) return "Unknown region"
    return regionLabelsById[normalizedRegionId]?.normalizedOrNull() ?: normalizedRegionId
}

fun buildCanvasLibraryGroups(
    canvases: List<SavedCanvas>,
    regionLabelsById: Map<String, String>,
): List<LibraryRegionGroup<LibraryCanvasRow>> = buildLibraryRegionGroups(
    items = canvases,
    regionIdSelector = SavedCanvas::regionId,
    updatedAtSelector = SavedCanvas::updatedAtEpochMs,
    regionLabelsById = regionLabelsById,
) { canvas, regionId, regionDisplayLabel ->
    LibraryCanvasRow(
        regionId = regionId,
        regionDisplayLabel = regionDisplayLabel,
        updatedAtEpochMs = canvas.updatedAtEpochMs,
        canvas = canvas,
    )
}

fun buildRecordingLibraryGroups(
    recordings: List<SavedRouteRecording>,
    regionLabelsById: Map<String, String>,
): List<LibraryRegionGroup<LibraryRecordingRow>> = buildLibraryRegionGroups(
    items = recordings,
    regionIdSelector = { recording -> recording.regionMetadata.regionId.orEmpty() },
    updatedAtSelector = SavedRouteRecording::updatedAtEpochMs,
    regionLabelsById = regionLabelsById,
) { recording, regionId, regionDisplayLabel ->
    LibraryRecordingRow(
        regionId = regionId,
        regionDisplayLabel = regionDisplayLabel,
        updatedAtEpochMs = recording.updatedAtEpochMs,
        recording = recording,
    )
}

private inline fun <T, R> buildLibraryRegionGroups(
    items: List<T>,
    regionIdSelector: (T) -> String,
    crossinline updatedAtSelector: (T) -> Long,
    regionLabelsById: Map<String, String>,
    crossinline rowBuilder: (item: T, regionId: String, regionDisplayLabel: String) -> R,
): List<LibraryRegionGroup<R>> {
    val buckets = items.groupBy { item ->
        regionIdSelector(item).normalizedOrNull() ?: ""
    }
    return buckets.map { (regionId, bucketItems) ->
        val regionDisplayLabel = resolveLibraryRegionDisplayLabel(
            regionId = regionId,
            regionLabelsById = regionLabelsById,
        )
        LibraryRegionGroup(
            regionId = regionId,
            regionDisplayLabel = regionDisplayLabel,
            items = bucketItems
                .sortedByDescending(updatedAtSelector)
                .map { item ->
                    rowBuilder(
                        item,
                        regionId,
                        regionDisplayLabel,
                    )
                },
        )
    }.sortedWith(
        compareBy<LibraryRegionGroup<R>>(
            { it.regionDisplayLabel.lowercase() },
            { it.regionId.lowercase() },
        )
    )
}

private fun String?.normalizedOrNull(): String? = this
    ?.trim()
    ?.takeIf(String::isNotEmpty)
