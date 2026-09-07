package com.dmcdev.yama.record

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
import com.dmcdev.yama.ui.LibrarySyncStatusChip
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SavedRecordingList(
    recordings: List<SavedRouteRecording>,
    emptyMessage: String,
    modifier: Modifier = Modifier,
    syncByRecordingId: Map<String, ActivityCloudSyncUiState> = emptyMap(),
    onRecordingSelected: (SavedRouteRecording) -> Unit,
    onRecordingTrackRequested: (SavedRouteRecording) -> Unit,
    onRecordingExportRequested: (SavedRouteRecording) -> Unit,
    onRecordingInfoRequested: (SavedRouteRecording) -> Unit,
    onRecordingDeleteRequested: (SavedRouteRecording) -> Unit,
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
                    sync = syncByRecordingId[recording.id] ?: buildActivityCloudSyncUiState(null),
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
internal fun SavedRecordingCard(
    recording: SavedRouteRecording,
    sync: ActivityCloudSyncUiState = buildActivityCloudSyncUiState(null),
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
                Text(recording.name, style = MaterialTheme.typography.titleMedium)
                LibrarySyncStatusChip(label = sync.label, style = sync.chipStyle)
                Text(
                    text = formatRecordingDateTime(recording.savedAtEpochMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { isMenuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Recording actions")
                }
                DropdownMenu(
                    expanded = isMenuExpanded,
                    onDismissRequest = { isMenuExpanded = false },
                ) {
                    RecordingMenuItem("Track", R.drawable.iconlocationlocked) {
                        isMenuExpanded = false
                        onTrackClick()
                    }
                    RecordingMenuItem("Export", R.drawable.iconexport) {
                        isMenuExpanded = false
                        onExportClick()
                    }
                    DropdownMenuItem(
                        text = { Text("Info") },
                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                        onClick = { isMenuExpanded = false; onInfoClick() },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = { isMenuExpanded = false; onDeleteClick() },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordingMenuItem(label: String, iconResId: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = {
            Icon(
                painter = painterResource(iconResId),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        },
        onClick = onClick,
    )
}

private fun formatRecordingDateTime(timestampMs: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestampMs))
