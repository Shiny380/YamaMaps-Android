package com.dmcdev.yama.draw.savedplan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictAction
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictPrompt
import com.dmcdev.yama.draw.cloud.isSharedPlan
import com.dmcdev.yama.ui.LibrarySyncActionButton
import com.dmcdev.yama.ui.LibrarySyncActionStyle
import com.dmcdev.yama.ui.LibrarySyncStatusChip
import com.dmcdev.yama.ui.LibrarySyncStatusChipStyle
import com.dmcdev.yama.utils.formatDocumentSize

@Composable
fun LibraryCanvasSyncBadge(
    sync: LibraryCanvasSyncUiState,
    modifier: Modifier = Modifier,
) {
    LibrarySyncStatusChip(
        label = sync.label,
        style = sync.badge.chipStyle(),
        modifier = modifier,
    )
}

@Composable
fun LibraryCanvasPublishedBadge(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = LibraryPublishedBadgeContainerColor,
        contentColor = LibraryPublishedBadgeContentColor,
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Published",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
fun LibraryCanvasSyncSection(
    canvas: SavedCanvas,
    sync: LibraryCanvasSyncUiState,
    isActionRunning: Boolean = false,
    onEnableSyncRequested: (() -> Unit)? = null,
    onDisableSyncRequested: (() -> Unit)? = null,
    onRetrySyncRequested: (() -> Unit)? = null,
    onResolveSyncRequested: (() -> Unit)? = null,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Cloud sync",
                style = MaterialTheme.typography.titleMedium,
            )
            LibraryCanvasSyncBadge(sync = sync)
        }
        Text(
            text = buildLibraryCanvasSyncDetailMessage(canvas),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        buildLibraryCanvasSyncMetaLine(canvas)?.let { metaLine ->
            Text(
                text = metaLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (canvas.isSharedPlan()) {
            Text(
                text = "Shared access · ${canvas.cloud.permission.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (!canvas.syncEnabled) {
            onEnableSyncRequested?.let { callback ->
                LibrarySyncActionButton(
                    label = "Enable sync",
                    style = LibrarySyncActionStyle.EMPHASIZED,
                    isLoading = isActionRunning,
                    onClick = callback,
                )
            }
        } else {
            onDisableSyncRequested?.let { callback ->
                LibrarySyncActionButton(
                    label = "Disable sync",
                    style = LibrarySyncActionStyle.DESTRUCTIVE,
                    isLoading = isActionRunning,
                    onClick = callback,
                )
            }
        }
        if (sync.retryAvailable) {
            onRetrySyncRequested?.let { callback ->
                LibrarySyncActionButton(
                    label = retrySyncActionLabel(sync),
                    isLoading = isActionRunning,
                    onClick = callback,
                )
            }
        }
        if (sync.conflictPrompt != null) {
            onResolveSyncRequested?.let { callback ->
                LibrarySyncActionButton(
                    label = if (sync.badge == LibraryCanvasSyncBadge.OUT_OF_DATE) {
                        "Sync"
                    } else {
                        "Review sync options"
                    },
                    isLoading = isActionRunning,
                    onClick = callback,
                )
            }
        }
    }
}

@Composable
fun GeoJsonSyncConflictDialog(
    prompt: GeoJsonSyncConflictPrompt,
    onDismiss: () -> Unit,
    onActionSelected: (GeoJsonSyncConflictAction) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(prompt.title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(prompt.message)
                HorizontalDivider()
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    prompt.actions.forEach { action ->
                        LibrarySyncActionButton(
                            label = action.label,
                            onClick = { onActionSelected(action.action) },
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

private fun retrySyncActionLabel(sync: LibraryCanvasSyncUiState): String = if (
    sync.badge == LibraryCanvasSyncBadge.DIRTY
) {
    "Sync now"
} else {
    "Retry sync"
}

private fun buildLibraryCanvasSyncMetaLine(canvas: SavedCanvas): String? {
    val metaParts = buildList {
        canvas.cloud.cloudVersion?.let { version ->
            add("Cloud v$version")
        }
        formatDocumentSize(canvas.cloud.cloudSizeBytes)?.let { sizeLabel ->
            add(sizeLabel)
        }
        canvas.cloud.lastSyncSucceededAtEpochMs?.let { syncedAt ->
            add("Last synced ${formatSavedCanvasDateTime(syncedAt)}")
        } ?: canvas.cloud.lastSyncAttemptAtEpochMs?.let { attemptedAt ->
            add("Last tried ${formatSavedCanvasDateTime(attemptedAt)}")
        }
    }
    return metaParts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
}

private val LibraryPublishedBadgeContainerColor = Color(0xFF7E57C2)
private val LibraryPublishedBadgeContentColor = Color.White

private fun LibraryCanvasSyncBadge.chipStyle(): LibrarySyncStatusChipStyle = when (this) {
    LibraryCanvasSyncBadge.LOCAL_ONLY -> LibrarySyncStatusChipStyle.LOCAL_ONLY
    LibraryCanvasSyncBadge.REMOTE_MISSING -> LibrarySyncStatusChipStyle.ERROR
    LibraryCanvasSyncBadge.CLEAN -> LibrarySyncStatusChipStyle.SYNCED
    LibraryCanvasSyncBadge.DIRTY -> LibrarySyncStatusChipStyle.PENDING
    LibraryCanvasSyncBadge.SYNCING -> LibrarySyncStatusChipStyle.SYNCING
    LibraryCanvasSyncBadge.OUT_OF_DATE,
    LibraryCanvasSyncBadge.CONFLICT -> LibrarySyncStatusChipStyle.WARNING

    LibraryCanvasSyncBadge.ERROR -> LibrarySyncStatusChipStyle.ERROR
}
