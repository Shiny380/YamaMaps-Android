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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.R
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingPickerSheet(
    recordings: List<SavedRouteRecording>,
    regionName: String?,
    onDismiss: () -> Unit,
    onRecordingImportRequested: () -> Unit,
    onRecordingSelected: (SavedRouteRecording) -> Unit,
    onRecordingTrackRequested: (SavedRouteRecording) -> Unit,
    onRecordingExportRequested: (SavedRouteRecording) -> Unit,
    onRecordingRenameRequested: (SavedRouteRecording) -> Unit,
    onRecordingDeleteRequested: (SavedRouteRecording) -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = regionName?.let { "Activities for $it" } ?: "Activities",
                style = MaterialTheme.typography.titleLarge,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onRecordingImportRequested) {
                    Text("Import")
                }
            }
            if (recordings.isEmpty()) {
                Text(
                    text = "No saved activities for this region yet.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(recordings, key = SavedRouteRecording::id) { recording ->
                        RecordingListItem(
                            recording = recording,
                            onClick = { onRecordingSelected(recording) },
                            onTrackClick = { onRecordingTrackRequested(recording) },
                            onExportClick = { onRecordingExportRequested(recording) },
                            onRenameClick = { onRecordingRenameRequested(recording) },
                            onDeleteClick = { onRecordingDeleteRequested(recording) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingListItem(
    recording: SavedRouteRecording,
    onClick: () -> Unit,
    onTrackClick: () -> Unit,
    onExportClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val (isMenuExpanded, setMenuExpanded) = remember { mutableStateOf(false) }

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
                IconButton(
                    onClick = { setMenuExpanded(true) },
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Recording actions",
                    )
                }
                DropdownMenu(
                    expanded = isMenuExpanded,
                    onDismissRequest = { setMenuExpanded(false) },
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
                            setMenuExpanded(false)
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
                            setMenuExpanded(false)
                            onExportClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            setMenuExpanded(false)
                            onRenameClick()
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
                            setMenuExpanded(false)
                            onDeleteClick()
                        },
                    )
                }
            }
        }
    }
}
