package com.dmcdev.yama.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.library.SavedRecordingList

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
    onRecordingInfoRequested: (SavedRouteRecording) -> Unit,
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
            SavedRecordingList(
                recordings = recordings,
                emptyMessage = "No saved activities for this region yet.",
                onRecordingSelected = onRecordingSelected,
                onRecordingTrackRequested = onRecordingTrackRequested,
                onRecordingExportRequested = onRecordingExportRequested,
                onRecordingInfoRequested = onRecordingInfoRequested,
                onRecordingDeleteRequested = onRecordingDeleteRequested,
            )
        }
    }
}
