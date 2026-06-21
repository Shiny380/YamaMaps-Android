package com.dmcdev.yama.library

import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudDeleteState
import com.dmcdev.yama.draw.SavedCanvasCloudErrorCode
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictPrompt
import com.dmcdev.yama.draw.cloud.toGeoJsonSyncConflictPrompt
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

enum class LibraryCanvasSyncBadge {
    LOCAL_ONLY,
    CLEAN,
    DIRTY,
    SYNCING,
    OUT_OF_DATE,
    CONFLICT,
    ERROR,
}

data class LibraryCanvasSyncUiState(
    val badge: LibraryCanvasSyncBadge,
    val label: String,
    val retryAvailable: Boolean,
    val conflictPrompt: GeoJsonSyncConflictPrompt? = null,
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

fun buildLibraryCanvasSyncUiState(
    canvas: SavedCanvas,
): LibraryCanvasSyncUiState = when (canvas.cloud.syncStatus) {
    SavedCanvasCloudSyncStatus.LOCAL_ONLY -> LibraryCanvasSyncUiState(
        badge = LibraryCanvasSyncBadge.LOCAL_ONLY,
        label = if (canvas.cloud.canRestoreDeletedCloudDocument) {
            "Sync disabled"
        } else {
            "Local only"
        },
        retryAvailable = false,
    )

    SavedCanvasCloudSyncStatus.CLEAN -> LibraryCanvasSyncUiState(
        badge = LibraryCanvasSyncBadge.CLEAN,
        label = "Synced",
        retryAvailable = false,
    )

    SavedCanvasCloudSyncStatus.DIRTY -> LibraryCanvasSyncUiState(
        badge = LibraryCanvasSyncBadge.DIRTY,
        label = "Sync pending",
        retryAvailable = true,
    )

    SavedCanvasCloudSyncStatus.SYNCING -> LibraryCanvasSyncUiState(
        badge = LibraryCanvasSyncBadge.SYNCING,
        label = "Syncing",
        retryAvailable = false,
    )

    SavedCanvasCloudSyncStatus.OUT_OF_DATE -> LibraryCanvasSyncUiState(
        badge = LibraryCanvasSyncBadge.OUT_OF_DATE,
        label = "Cloud newer",
        retryAvailable = false,
        conflictPrompt = canvas.toGeoJsonSyncConflictPrompt(),
    )

    SavedCanvasCloudSyncStatus.CONFLICT -> LibraryCanvasSyncUiState(
        badge = LibraryCanvasSyncBadge.CONFLICT,
        label = "Conflict",
        retryAvailable = false,
        conflictPrompt = canvas.toGeoJsonSyncConflictPrompt(),
    )

    SavedCanvasCloudSyncStatus.ERROR -> LibraryCanvasSyncUiState(
        badge = LibraryCanvasSyncBadge.ERROR,
        label = "Sync error",
        retryAvailable = true,
    )
}

data class LibraryCanvasActionDialogCopy(
    val title: String,
    val message: String,
    val confirmLabel: String,
)

fun buildLibraryCanvasSyncDetailMessage(canvas: SavedCanvas): String =
    when (canvas.cloud.syncStatus) {
        SavedCanvasCloudSyncStatus.LOCAL_ONLY -> when {
            canvas.cloud.canRestoreDeletedCloudDocument ->
                "Private sync is off. You can restore the same cloud plan later."

            canvas.cloud.deleteState == SavedCanvasCloudDeleteState.REMOTE_MISSING ->
                canvas.cloud.syncErrorMessage?.trim().orEmpty().ifBlank {
                    "The cloud copy disappeared. This plan was kept locally only."
                }

            else -> "This plan only exists on this device until you enable sync."
        }

        SavedCanvasCloudSyncStatus.CLEAN -> "Private cloud copy is up to date."
        SavedCanvasCloudSyncStatus.DIRTY -> "Local changes are waiting to upload to the cloud."
        SavedCanvasCloudSyncStatus.SYNCING -> "Syncing this plan to the private cloud now."
        SavedCanvasCloudSyncStatus.OUT_OF_DATE ->
            "A newer private cloud version is available. Review sync options before editing further."

        SavedCanvasCloudSyncStatus.CONFLICT ->
            "This plan changed both locally and in the cloud. Choose how to resolve the conflict."

        SavedCanvasCloudSyncStatus.ERROR -> canvas.cloud.syncErrorMessage?.trim().orEmpty()
            .ifBlank {
                when (canvas.cloud.syncErrorCode) {
                    SavedCanvasCloudErrorCode.UNAUTHORIZED ->
                        "Your session expired. Sign in again, then retry sync."

                    SavedCanvasCloudErrorCode.INVALID_REQUEST ->
                        "The plan could not be synced because the server rejected it."

                    SavedCanvasCloudErrorCode.NOT_FOUND ->
                        "The cloud plan could not be found. Review sync options before continuing."

                    SavedCanvasCloudErrorCode.TOO_LARGE ->
                        "This plan is too large for cloud sync. Reduce it, then retry."

                    SavedCanvasCloudErrorCode.SERVER_ERROR ->
                        "The server failed while syncing this plan. Try again later."

                    SavedCanvasCloudErrorCode.NETWORK_ERROR ->
                        "Network error while syncing this plan. Check your connection and retry."

                    SavedCanvasCloudErrorCode.UNKNOWN, null ->
                        "This plan could not be synced right now. Retry when ready."
                }
            }
    }

fun buildLibraryDisableSyncDialogCopy(
    canvas: SavedCanvas,
): LibraryCanvasActionDialogCopy = LibraryCanvasActionDialogCopy(
    title = "Disable sync?",
    message = if (canvas.publish.isPublished) {
        "This removes the private cloud copy for this plan and keeps the local copy here. Its published copy may still stay live. You can restore private sync later."
    } else {
        "This removes the private cloud copy for this plan and keeps the local copy on this device only."
    },
    confirmLabel = "Disable sync",
)

fun buildLibraryDeleteCanvasDialogCopy(
    canvas: SavedCanvas,
): LibraryCanvasActionDialogCopy = when {
    canvas.syncEnabled && canvas.publish.isPublished -> LibraryCanvasActionDialogCopy(
        title = "Delete synced plan?",
        message = "This deletes the local copy and removes private sync. Its published copy may still stay live.",
        confirmLabel = "Delete plan",
    )

    canvas.syncEnabled -> LibraryCanvasActionDialogCopy(
        title = "Delete synced plan?",
        message = "This deletes the local copy and the private cloud copy for this plan.",
        confirmLabel = "Delete plan",
    )

    canvas.publish.isPublished -> LibraryCanvasActionDialogCopy(
        title = "Delete local plan?",
        message = "This deletes only the local copy. Its published copy may still stay live.",
        confirmLabel = "Delete local copy",
    )

    else -> LibraryCanvasActionDialogCopy(
        title = "Delete local plan?",
        message = "This deletes the local copy from this device.",
        confirmLabel = "Delete plan",
    )
}

private fun String?.normalizedOrNull(): String? = this
    ?.trim()
    ?.takeIf(String::isNotEmpty)
