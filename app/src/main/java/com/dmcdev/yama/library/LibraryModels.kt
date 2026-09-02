package com.dmcdev.yama.library

import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.savedplan.LibraryCanvasSyncUiState
import com.dmcdev.yama.draw.savedplan.buildLibraryCanvasSyncUiState
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.offline.flattenRegions
import com.dmcdev.yama.parseOfflineRegionMetadata
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.cloud.ActivityCloudState
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import com.dmcdev.yama.record.cloud.ActivityCloudSyncStatus
import com.dmcdev.yama.ui.LibrarySyncStatusChipStyle
import java.time.Instant

data class LibraryOfflineRegionSource(
    val regionId: String? = null,
    val offlineRegionId: String? = null,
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

data class LibraryActivitySyncUiState(
    val label: String,
    val chipStyle: LibrarySyncStatusChipStyle,
    val action: LibraryActivitySyncAction? = null,
)

enum class LibraryActivitySyncAction {
    ENABLE,
    RETRY,
    DISABLE,
}

internal fun buildLibraryActivitySyncUiState(state: ActivityCloudState?): LibraryActivitySyncUiState =
    when (state?.status) {
        null,
        ActivityCloudSyncStatus.LOCAL_ONLY -> LibraryActivitySyncUiState(
            label = "Local only",
            chipStyle = LibrarySyncStatusChipStyle.LOCAL_ONLY,
            action = LibraryActivitySyncAction.ENABLE,
        )

        ActivityCloudSyncStatus.WAITING -> LibraryActivitySyncUiState(
            label = "Sync pending",
            chipStyle = LibrarySyncStatusChipStyle.PENDING,
            action = LibraryActivitySyncAction.RETRY,
        )

        ActivityCloudSyncStatus.SYNCING -> LibraryActivitySyncUiState(
            label = "Syncing",
            chipStyle = LibrarySyncStatusChipStyle.SYNCING,
        )

        ActivityCloudSyncStatus.SYNCED -> LibraryActivitySyncUiState(
            label = "Synced",
            chipStyle = LibrarySyncStatusChipStyle.SYNCED,
            action = LibraryActivitySyncAction.DISABLE,
        )

        ActivityCloudSyncStatus.REMOTE_MISSING -> LibraryActivitySyncUiState(
            label = "Cloud copy removed",
            chipStyle = LibrarySyncStatusChipStyle.ERROR,
            action = LibraryActivitySyncAction.ENABLE,
        )

        ActivityCloudSyncStatus.DISABLED -> LibraryActivitySyncUiState(
            label = "Sync off",
            chipStyle = LibrarySyncStatusChipStyle.LOCAL_ONLY,
            action = LibraryActivitySyncAction.ENABLE,
        )

        ActivityCloudSyncStatus.PAUSED_PRO -> LibraryActivitySyncUiState(
            label = "Sync paused",
            chipStyle = LibrarySyncStatusChipStyle.PAUSED,
            action = LibraryActivitySyncAction.RETRY,
        )

        ActivityCloudSyncStatus.FAILED -> LibraryActivitySyncUiState(
            label = "Sync failed",
            chipStyle = LibrarySyncStatusChipStyle.ERROR,
            action = LibraryActivitySyncAction.RETRY,
        )

        ActivityCloudSyncStatus.DELETING -> LibraryActivitySyncUiState(
            label = "Removing",
            chipStyle = LibrarySyncStatusChipStyle.REMOVING,
        )
    }

data class LibraryRecordingRow(
    val regionId: String,
    val regionDisplayLabel: String,
    val createdAtEpochMs: Long,
    val recording: SavedRouteRecording,
    val sync: LibraryActivitySyncUiState,
)

data class LibraryRegionGroup<T>(
    val regionId: String,
    val regionDisplayLabel: String,
    val items: List<T>,
)

sealed interface LibraryActivityRow {
    val stableId: String
    val regionId: String
    val regionDisplayLabel: String
    val createdAtEpochMs: Long

    data class Local(val row: LibraryRecordingRow) : LibraryActivityRow {
        override val stableId: String = row.recording.id
        override val regionId: String = row.regionId
        override val regionDisplayLabel: String = row.regionDisplayLabel
        override val createdAtEpochMs: Long = row.createdAtEpochMs
    }

    data class Cloud(val summary: ActivityCloudSummary) : LibraryActivityRow {
        override val stableId: String = summary.activityId
        override val regionId: String =
            summary.inferredRegionId.normalizedOrNull() ?: CLOUD_ACTIVITIES_REGION_ID
        override val regionDisplayLabel: String =
            summary.inferredRegionLabel.normalizedOrNull() ?: "Cloud activities"
        override val createdAtEpochMs: Long =
            summary.createdAt.toEpochMillisOrNull() ?: Long.MIN_VALUE
    }
}

sealed interface LibraryPlanRow {
    val stableId: String
    val updatedAtEpochMs: Long?

    data class Local(val row: LibraryCanvasRow) : LibraryPlanRow {
        override val stableId: String = row.canvas.id
        override val updatedAtEpochMs: Long = row.updatedAtEpochMs
    }

    data class Cloud(
        val summary: GeoJsonPrivateDocumentListItem,
        val regionId: String,
        val regionDisplayLabel: String,
        override val updatedAtEpochMs: Long?,
    ) : LibraryPlanRow {
        override val stableId: String = summary.documentId
    }
}

private const val CLOUD_PLANS_REGION_ID = "cloud-plans"
private const val CLOUD_ACTIVITIES_REGION_ID = "cloud-activities"

fun buildLibraryOfflineRegionSources(
    offlineRegions: List<OfflineRegionItem>,
): List<LibraryOfflineRegionSource> = offlineRegions.map { region ->
    val metadata = runCatching {
        String(region.offlineRegion.metadata, Charsets.UTF_8)
    }.getOrNull()?.let(::parseOfflineRegionMetadata)
    LibraryOfflineRegionSource(
        regionId = metadata?.regionId,
        offlineRegionId = region.id,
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
        val offlineRegionId = source.offlineRegionId.normalizedOrNull()
        val sourceRegionId = source.sourceRegionId.normalizedOrNull()
        val displayLabel = source.sourceRegionName.normalizedOrNull()
            ?: sourceRegionId
            ?: regionId
        displayLabel ?: return@forEach
        sourceRegionId?.let { labelsById.putIfAbsent(it, displayLabel) }
        regionId?.let { labelsById.putIfAbsent(it, displayLabel) }
        offlineRegionId?.let { labelsById.putIfAbsent(it, displayLabel) }
    }
    return labelsById
}

fun buildLibraryCanonicalRegionIds(
    offlineSources: List<LibraryOfflineRegionSource>,
): Map<String, String> = buildMap {
    offlineSources.forEach { source ->
        val regionId = source.regionId.normalizedOrNull()
        val offlineRegionId = source.offlineRegionId.normalizedOrNull()
        val canonicalRegionId = source.sourceRegionId.normalizedOrNull()
            ?: regionId
            ?: offlineRegionId
            ?: return@forEach
        regionId?.let { put(it, canonicalRegionId) }
        offlineRegionId?.let { put(it, canonicalRegionId) }
    }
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
    canonicalRegionIds: Map<String, String> = emptyMap(),
): List<LibraryRegionGroup<LibraryCanvasRow>> = buildLibraryRegionGroups(
    items = canvases,
    regionIdSelector = { canvas ->
        canvas.regionId.normalizedOrNull()?.let { regionId ->
            canonicalRegionIds[regionId] ?: regionId
        }.orEmpty()
    },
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

fun buildPlanLibraryGroups(
    localRows: List<LibraryCanvasRow>,
    cloudOnlyPlans: List<GeoJsonPrivateDocumentListItem>,
): List<LibraryRegionGroup<LibraryPlanRow>> {
    val rows = buildList {
        localRows.forEach { add(LibraryPlanRow.Local(it)) }
        cloudOnlyPlans.forEach { summary ->
            val regionId = summary.inferredRegionId.normalizedOrNull() ?: CLOUD_PLANS_REGION_ID
            add(
                LibraryPlanRow.Cloud(
                    summary = summary,
                    regionId = regionId,
                    regionDisplayLabel = summary.inferredRegionLabel.normalizedOrNull()
                        ?: "Cloud plans",
                    updatedAtEpochMs = summary.updatedAt.toEpochMillisOrNull()
                        ?: summary.createdAt.toEpochMillisOrNull(),
                ),
            )
        }
    }
    return rows.groupBy { row ->
        when (row) {
            is LibraryPlanRow.Local -> row.row.regionId.normalizedOrNull() ?: ""
            is LibraryPlanRow.Cloud -> row.regionId
        }
    }.map { (regionId, regionRows) ->
        val localRow = regionRows.filterIsInstance<LibraryPlanRow.Local>().firstOrNull()?.row
        LibraryRegionGroup(
            regionId = regionId,
            regionDisplayLabel = localRow?.regionDisplayLabel
                ?: regionRows.filterIsInstance<LibraryPlanRow.Cloud>().first().regionDisplayLabel,
            items = regionRows.sortedWith(
                compareBy<LibraryPlanRow>(
                    { it.updatedAtEpochMs ?: Long.MAX_VALUE },
                    LibraryPlanRow::stableId
                ),
            ),
        )
    }.sortedWith(compareBy({ it.regionDisplayLabel.lowercase() }, { it.regionId.lowercase() }))
}

fun buildActivityLibraryGroups(
    localRows: List<LibraryRecordingRow>,
    cloudOnlyActivities: List<ActivityCloudSummary>,
): List<LibraryRegionGroup<LibraryActivityRow>> = buildList {
    localRows.forEach { add(LibraryActivityRow.Local(it)) }
    cloudOnlyActivities.forEach { add(LibraryActivityRow.Cloud(it)) }
}.groupBy(LibraryActivityRow::regionId)
    .map { (regionId, rows) ->
        LibraryRegionGroup(
            regionId = regionId,
            regionDisplayLabel = rows.filterIsInstance<LibraryActivityRow.Local>()
                .firstOrNull()
                ?.regionDisplayLabel
                ?: rows.filterIsInstance<LibraryActivityRow.Cloud>().first().regionDisplayLabel,
            items = rows.sortedWith(
                compareByDescending<LibraryActivityRow> { it.createdAtEpochMs }
                    .thenBy(LibraryActivityRow::stableId),
            ),
        )
    }.sortedWith(compareBy({ it.regionDisplayLabel.lowercase() }, { it.regionId.lowercase() }))

fun buildRecordingLibraryGroups(
    recordings: List<SavedRouteRecording>,
    regionLabelsById: Map<String, String>,
    syncByRecordingId: Map<String, LibraryActivitySyncUiState> = emptyMap(),
): List<LibraryRegionGroup<LibraryRecordingRow>> = buildLibraryRegionGroups(
    items = recordings,
    regionIdSelector = { recording -> recording.regionMetadata.regionId.orEmpty() },
    updatedAtSelector = SavedRouteRecording::savedAtEpochMs,
    regionLabelsById = regionLabelsById,
) { recording, regionId, regionDisplayLabel ->
    LibraryRecordingRow(
        regionId = regionId,
        regionDisplayLabel = regionDisplayLabel,
        createdAtEpochMs = recording.savedAtEpochMs,
        recording = recording,
        sync = syncByRecordingId[recording.id] ?: buildLibraryActivitySyncUiState(null),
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

private fun String?.toEpochMillisOrNull(): Long? = this?.let { value ->
    runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
}

private fun String?.normalizedOrNull(): String? = this
    ?.trim()
    ?.takeIf(String::isNotEmpty)
