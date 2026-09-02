package com.dmcdev.yama.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.R
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.savedplan.SavedCanvasCard
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import com.dmcdev.yama.ui.LibrarySyncStatusChip
import com.dmcdev.yama.ui.LibrarySyncStatusChipStyle

@Composable
fun LibraryCanvasGroupList(
    groups: List<LibraryRegionGroup<LibraryCanvasRow>>,
    onCanvasSelected: (LibraryCanvasRow) -> Unit,
    onCanvasExportRequested: (LibraryCanvasRow) -> Unit,
    onCanvasInfoRequested: (LibraryCanvasRow) -> Unit,
    onCanvasDeleteRequested: (LibraryCanvasRow) -> Unit,
    modifier: Modifier = Modifier,
    cloudOnlyPlans: List<GeoJsonPrivateDocumentListItem> = emptyList(),
    onCloudPlanRestoreRequested: (GeoJsonPrivateDocumentListItem) -> Unit = {},
    restoringPlanIds: Set<String> = emptySet(),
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
            items(items = group.items, key = LibraryPlanRow::stableId) { row ->
                when (row) {
                    is LibraryPlanRow.Local -> SavedCanvasCard(
                        canvas = row.row.canvas,
                        sync = row.row.sync,
                        isCurrent = false,
                        onClick = { onCanvasSelected(row.row) },
                        onExportClick = { onCanvasExportRequested(row.row) },
                        onInfoClick = { onCanvasInfoRequested(row.row) },
                        onDeleteClick = { onCanvasDeleteRequested(row.row) },
                    )

                    is LibraryPlanRow.Cloud -> CloudOnlyItemCard(
                        name = row.summary.name,
                        createdAt = row.summary.createdAt,
                        isRestoring = row.summary.documentId in restoringPlanIds,
                        onRestore = { onCloudPlanRestoreRequested(row.summary) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CloudOnlyItemCard(
    name: String,
    createdAt: String?,
    isRestoring: Boolean,
    onRestore: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                LibrarySyncStatusChip(label = "Cloud", style = LibrarySyncStatusChipStyle.CLOUD)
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
                enabled = !isRestoring,
            ) {
                if (isRestoring) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(20.dp)
                            .semantics { contentDescription = "Restoring $name" },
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
    onCloudActivityRestoreRequested: (ActivityCloudSummary) -> Unit = {},
    restoringActivityIds: Set<String> = emptySet(),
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
                        onRestore = { onCloudActivityRestoreRequested(row.summary) },
                    )
                }
            }
        }
    }
}

@Composable
fun SavedRecordingList(
    recordings: List<SavedRouteRecording>,
    emptyMessage: String,
    onRecordingSelected: (SavedRouteRecording) -> Unit,
    onRecordingTrackRequested: (SavedRouteRecording) -> Unit,
    onRecordingExportRequested: (SavedRouteRecording) -> Unit,
    onRecordingInfoRequested: (SavedRouteRecording) -> Unit,
    onRecordingDeleteRequested: (SavedRouteRecording) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (recordings.isEmpty()) {
        Text(
            text = emptyMessage,
            style = MaterialTheme.typography.bodyMedium,
            modifier = modifier,
        )
    } else {
        LazyColumn(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(recordings, key = SavedRouteRecording::id) { recording ->
                SavedRecordingCard(
                    recording = recording,
                    onClick = { onRecordingSelected(recording) },
                    onTrackClick = { onRecordingTrackRequested(recording) },
                    onExportClick = { onRecordingExportRequested(recording) },
                    onInfoClick = { onRecordingInfoRequested(recording) },
                    onDeleteClick = { onRecordingDeleteRequested(recording) },
                )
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

@Composable
fun SavedRecordingCard(
    recording: SavedRouteRecording,
    sync: LibraryActivitySyncUiState = buildLibraryActivitySyncUiState(null),
    onClick: () -> Unit,
    onTrackClick: () -> Unit,
    onExportClick: () -> Unit,
    onInfoClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    var isMenuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = recording.name,
                    style = MaterialTheme.typography.titleMedium,
                )
                LibrarySyncStatusChip(label = sync.label, style = sync.chipStyle)
                Text(
                    text = formatLibraryDateTime(recording.savedAtEpochMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { isMenuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Recording actions",
                    )
                }
                DropdownMenu(
                    expanded = isMenuExpanded,
                    onDismissRequest = { isMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Track") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(id = R.drawable.iconlocationlocked),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        onClick = {
                            isMenuExpanded = false
                            onTrackClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Export") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(id = R.drawable.iconexport),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        onClick = {
                            isMenuExpanded = false
                            onExportClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Info") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            isMenuExpanded = false
                            onInfoClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            isMenuExpanded = false
                            onDeleteClick()
                        },
                    )
                }
            }
        }
    }
}
