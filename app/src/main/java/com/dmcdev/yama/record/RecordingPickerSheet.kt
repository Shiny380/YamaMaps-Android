package com.dmcdev.yama.record

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import com.dmcdev.yama.ui.LibrarySyncStatusChip
import com.dmcdev.yama.ui.LibrarySyncStatusChipStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecordingPickerSheet(
    recordings: List<SavedRouteRecording>,
    regionName: String?,
    modifier: Modifier = Modifier,
    syncByRecordingId: Map<String, ActivityCloudSyncUiState> = emptyMap(),
    cloudOnlyActivities: List<ActivityCloudSummary> = emptyList(),
    restoringActivityIds: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onRecordingImportRequested: () -> Unit,
    onRecordingSelected: (SavedRouteRecording) -> Unit,
    onRecordingTrackRequested: (SavedRouteRecording) -> Unit,
    onRecordingExportRequested: (SavedRouteRecording) -> Unit,
    onRecordingInfoRequested: (SavedRouteRecording) -> Unit,
    onRecordingDeleteRequested: (SavedRouteRecording) -> Unit,
    onCloudActivityOpenRequested: (ActivityCloudSummary) -> Unit = {},
    onCloudActivityRestoreRequested: (ActivityCloudSummary) -> Unit = {},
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
                TextButton(onClick = onRecordingImportRequested) { Text("Import") }
            }
            SavedRecordingList(
                recordings = recordings,
                emptyMessage = "No saved activities for this region yet.",
                syncByRecordingId = syncByRecordingId,
                onRecordingSelected = onRecordingSelected,
                onRecordingTrackRequested = onRecordingTrackRequested,
                onRecordingExportRequested = onRecordingExportRequested,
                onRecordingInfoRequested = onRecordingInfoRequested,
                onRecordingDeleteRequested = onRecordingDeleteRequested,
            )
            cloudOnlyActivities.forEach { summary ->
                CloudOnlyActivityCard(
                    summary = summary,
                    isRestoring = summary.activityId in restoringActivityIds,
                    onOpen = { onCloudActivityOpenRequested(summary) },
                    onRestore = { onCloudActivityRestoreRequested(summary) },
                )
            }
        }
    }
}

@Composable
private fun CloudOnlyActivityCard(
    summary: ActivityCloudSummary,
    isRestoring: Boolean,
    onOpen: () -> Unit,
    onRestore: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isRestoring, onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(summary.name, style = MaterialTheme.typography.titleMedium)
                LibrarySyncStatusChip("Cloud", LibrarySyncStatusChipStyle.CLOUD)
            }
            TextButton(enabled = !isRestoring, onClick = onRestore) {
                if (isRestoring) CircularProgressIndicator(modifier = Modifier.size(20.dp))
                else Text("Restore")
            }
        }
    }
}
