package com.dmcdev.yama.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.cloud.isSharedWith
import com.dmcdev.yama.draw.savedplan.SavedCanvasCard
import com.dmcdev.yama.draw.savedplan.SharedPlanIndicator
import com.dmcdev.yama.record.SavedRecordingCard
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import com.dmcdev.yama.ui.LibrarySyncStatusChip
import com.dmcdev.yama.ui.LibrarySyncStatusChipStyle

@Composable
fun LibraryCanvasGroupList(
    groups: List<LibraryRegionGroup<LibraryCanvasRow>>,
    onCanvasSelected: (LibraryCanvasRow) -> Unit,
    onCanvasExportRequested: (LibraryCanvasRow) -> Unit,
    onCanvasCopyRequested: ((LibraryCanvasRow) -> Unit)? = null,
    onCanvasInfoRequested: (LibraryCanvasRow) -> Unit,
    onCanvasDeleteRequested: (LibraryCanvasRow) -> Unit,
    modifier: Modifier = Modifier,
    cloudOnlyPlans: List<GeoJsonPrivateDocumentListItem> = emptyList(),
    onCloudPlanOpenRequested: (GeoJsonPrivateDocumentListItem) -> Unit = {},
    onCloudPlanRestoreRequested: (GeoJsonPrivateDocumentListItem) -> Unit = {},
    restoringPlanIds: Set<String> = emptySet(),
    openingPlanIds: Set<String> = emptySet(),
    currentUserId: String? = null,
) {
    val planGroups = buildPlanLibraryGroups(
        localRows = groups.flatMap(LibraryRegionGroup<LibraryCanvasRow>::items),
        cloudOnlyPlans = cloudOnlyPlans,
    )
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        planGroups.forEach { group ->
            item(key = "canvas-group-${group.regionId}") {
                LibraryRegionHeader(group.regionDisplayLabel)
            }
            items(items = group.items, key = LibraryPlanRow::lazyKey) { row ->
                when (row) {
                    is LibraryPlanRow.Local -> SavedCanvasCard(
                        canvas = row.row.canvas,
                        sync = row.row.sync,
                        isCurrent = false,
                        onClick = { onCanvasSelected(row.row) },
                        onExportClick = { onCanvasExportRequested(row.row) },
                        onCopyClick = onCanvasCopyRequested?.let { callback ->
                            { callback(row.row) }
                        },
                        onInfoClick = { onCanvasInfoRequested(row.row) },
                        onDeleteClick = { onCanvasDeleteRequested(row.row) },
                    )

                    is LibraryPlanRow.Cloud -> CloudOnlyItemCard(
                        name = row.summary.name,
                        createdAt = row.summary.createdAt,
                        isRestoring = row.summary.documentId in restoringPlanIds,
                        isOpening = row.summary.documentId in openingPlanIds,
                        onOpen = { onCloudPlanOpenRequested(row.summary) },
                        onRestore = { onCloudPlanRestoreRequested(row.summary) },
                        sharedPermission = row.summary.permission.takeIf {
                            row.summary.isSharedWith(currentUserId)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudOnlyItemCard(
    name: String,
    createdAt: String?,
    isRestoring: Boolean,
    sharedPermission: com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission? = null,
    isOpening: Boolean,
    onOpen: () -> Unit,
    onRestore: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isRestoring && !isOpening, onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LibrarySyncStatusChip(label = "Cloud", style = LibrarySyncStatusChipStyle.CLOUD)
                    sharedPermission?.let { permission ->
                        SharedPlanIndicator(permission = permission)
                    }
                }
                createdAt?.let { value ->
                    Text(
                        text = value.toLibraryDateTime(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = onRestore,
                enabled = !isRestoring && !isOpening,
            ) {
                if (isRestoring || isOpening) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(20.dp)
                            .semantics {
                                contentDescription =
                                    if (isOpening) "Opening $name" else "Restoring $name"
                            },
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Default.FileDownload, contentDescription = "Restore $name")
                }
            }
        }
    }
}

@Composable
fun LibraryRecordingGroupList(
    groups: List<LibraryRegionGroup<LibraryRecordingRow>>,
    onRecordingSelected: (LibraryRecordingRow) -> Unit,
    onRecordingTrackRequested: (LibraryRecordingRow) -> Unit,
    onRecordingExportRequested: (LibraryRecordingRow) -> Unit,
    onRecordingInfoRequested: (LibraryRecordingRow) -> Unit,
    onRecordingDeleteRequested: (LibraryRecordingRow) -> Unit,
    modifier: Modifier = Modifier,
    cloudOnlyActivities: List<ActivityCloudSummary> = emptyList(),
    onCloudActivityOpenRequested: (ActivityCloudSummary) -> Unit = {},
    onCloudActivityRestoreRequested: (ActivityCloudSummary) -> Unit = {},
    restoringActivityIds: Set<String> = emptySet(),
    openingActivityIds: Set<String> = emptySet(),
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        buildActivityLibraryGroups(
            localRows = groups.flatMap { it.items },
            cloudOnlyActivities = cloudOnlyActivities,
        ).forEach { group ->
            item(key = "recording-group-${group.regionId}") {
                LibraryRegionHeader(group.regionDisplayLabel)
            }
            items(
                items = group.items,
                key = LibraryActivityRow::stableId,
            ) { row ->
                when (row) {
                    is LibraryActivityRow.Local -> SavedRecordingCard(
                        recording = row.row.recording,
                        sync = row.row.sync,
                        onClick = { onRecordingSelected(row.row) },
                        onTrackClick = { onRecordingTrackRequested(row.row) },
                        onExportClick = { onRecordingExportRequested(row.row) },
                        onInfoClick = { onRecordingInfoRequested(row.row) },
                        onDeleteClick = { onRecordingDeleteRequested(row.row) },
                    )

                    is LibraryActivityRow.Cloud -> CloudOnlyItemCard(
                        name = row.summary.name,
                        createdAt = row.summary.createdAt,
                        isRestoring = row.summary.activityId in restoringActivityIds,
                        isOpening = row.summary.activityId in openingActivityIds,
                        onOpen = { onCloudActivityOpenRequested(row.summary) },
                        onRestore = { onCloudActivityRestoreRequested(row.summary) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryRegionHeader(
    regionDisplayLabel: String,
) {
    Text(
        text = regionDisplayLabel,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}
