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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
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
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.R
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.record.SavedRouteRecording
import java.text.DateFormat
import java.util.Date

@Composable
fun LibraryCanvasGroupList(
    groups: List<LibraryRegionGroup<LibraryCanvasRow>>,
    onCanvasSelected: (LibraryCanvasRow) -> Unit,
    onCanvasExportRequested: (LibraryCanvasRow) -> Unit,
    onCanvasInfoRequested: (LibraryCanvasRow) -> Unit,
    onCanvasDeleteRequested: (LibraryCanvasRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        groups.forEach { group ->
            item(key = "canvas-group-${group.regionId}") {
                LibraryRegionHeader(group.regionDisplayLabel)
            }
            items(
                items = group.items,
                key = { row -> row.canvas.id },
            ) { row ->
                SavedCanvasCard(
                    canvas = row.canvas,
                    sync = row.sync,
                    isCurrent = false,
                    onClick = { onCanvasSelected(row) },
                    onExportClick = { onCanvasExportRequested(row) },
                    onInfoClick = { onCanvasInfoRequested(row) },
                    onDeleteClick = { onCanvasDeleteRequested(row) },
                )
            }
        }
    }
}

@Composable
fun SavedCanvasList(
    canvases: List<SavedCanvas>,
    currentCanvasId: String?,
    emptyMessage: String,
    onCanvasSelected: (SavedCanvas) -> Unit,
    onCanvasExportRequested: (SavedCanvas) -> Unit,
    onCanvasInfoRequested: (SavedCanvas) -> Unit,
    onCanvasDeleteRequested: (SavedCanvas) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (canvases.isEmpty()) {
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
            items(canvases, key = SavedCanvas::id) { canvas ->
                SavedCanvasCard(
                    canvas = canvas,
                    sync = buildLibraryCanvasSyncUiState(canvas),
                    isCurrent = canvas.id == currentCanvasId,
                    onClick = { onCanvasSelected(canvas) },
                    onExportClick = { onCanvasExportRequested(canvas) },
                    onInfoClick = { onCanvasInfoRequested(canvas) },
                    onDeleteClick = { onCanvasDeleteRequested(canvas) },
                )
            }
        }
    }
}

@Composable
fun SavedCanvasCard(
    canvas: SavedCanvas,
    sync: LibraryCanvasSyncUiState,
    isCurrent: Boolean,
    onClick: () -> Unit,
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
                    text = canvas.name,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Updated ${formatLibraryDateTime(canvas.updatedAtEpochMs)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LibraryCanvasSyncBadge(sync = sync)
                    if (canvas.publish.isPublished) {
                        LibraryCanvasPublishedBadge()
                    }
                }
            }
            if (isCurrent) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Current canvas",
                )
            }
            Box {
                IconButton(onClick = { isMenuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Canvas actions",
                    )
                }
                DropdownMenu(
                    expanded = isMenuExpanded,
                    onDismissRequest = { isMenuExpanded = false },
                ) {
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

@Composable
fun LibraryRecordingGroupList(
    groups: List<LibraryRegionGroup<LibraryRecordingRow>>,
    onRecordingSelected: (LibraryRecordingRow) -> Unit,
    onRecordingTrackRequested: (LibraryRecordingRow) -> Unit,
    onRecordingExportRequested: (LibraryRecordingRow) -> Unit,
    onRecordingInfoRequested: (LibraryRecordingRow) -> Unit,
    onRecordingDeleteRequested: (LibraryRecordingRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        groups.forEach { group ->
            item(key = "recording-group-${group.regionId}") {
                LibraryRegionHeader(group.regionDisplayLabel)
            }
            items(
                items = group.items,
                key = { row -> row.recording.id },
            ) { row ->
                SavedRecordingCard(
                    recording = row.recording,
                    onClick = { onRecordingSelected(row) },
                    onTrackClick = { onRecordingTrackRequested(row) },
                    onExportClick = { onRecordingExportRequested(row) },
                    onInfoClick = { onRecordingInfoRequested(row) },
                    onDeleteClick = { onRecordingDeleteRequested(row) },
                )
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
            Icon(
                painter = painterResource(id = R.drawable.iconrecord),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = recording.name,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Updated ${
                        DateFormat.getDateTimeInstance().format(Date(recording.updatedAtEpochMs))
                    }",
                    style = MaterialTheme.typography.bodySmall,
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
