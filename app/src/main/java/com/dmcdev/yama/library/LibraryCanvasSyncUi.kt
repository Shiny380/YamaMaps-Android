package com.dmcdev.yama.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictAction
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictPrompt
import java.text.DateFormat
import java.util.Date

@Composable
fun LibraryCanvasSyncBadge(
    sync: LibraryCanvasSyncUiState,
    modifier: Modifier = Modifier,
) {
    val containerColor = sync.badge.containerColor()
    val contentColor = sync.badge.contentColor()
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = sync.badge.icon(),
                contentDescription = null,
            )
            Text(
                text = sync.label,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
fun LibraryCanvasSyncSection(
    canvas: SavedCanvas,
    sync: LibraryCanvasSyncUiState,
    onEnableSyncRequested: (() -> Unit)? = null,
    onDisableSyncRequested: (() -> Unit)? = null,
    onRetrySyncRequested: (() -> Unit)? = null,
    onResolveSyncRequested: (() -> Unit)? = null,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Cloud sync",
            style = MaterialTheme.typography.titleMedium,
        )
        LibraryCanvasSyncBadge(sync = sync)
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
        if (canvas.publish.isPublished && !canvas.syncEnabled) {
            Text(
                text = "Published copy may still be live.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!canvas.syncEnabled) {
            onEnableSyncRequested?.let { callback ->
                LibraryCanvasSyncActionButton(
                    label = enableSyncActionLabel(canvas),
                    onClick = callback,
                )
            }
        } else {
            onDisableSyncRequested?.let { callback ->
                LibraryCanvasSyncActionButton(
                    label = "Disable sync",
                    onClick = callback,
                )
            }
        }
        if (sync.retryAvailable) {
            onRetrySyncRequested?.let { callback ->
                LibraryCanvasSyncActionButton(
                    label = retrySyncActionLabel(sync),
                    onClick = callback,
                )
            }
        }
        if (sync.conflictPrompt != null) {
            onResolveSyncRequested?.let { callback ->
                LibraryCanvasSyncActionButton(
                    label = "Review sync options",
                    onClick = callback,
                )
            }
        }
    }
}

@Composable
fun LibraryCanvasActionConfirmationDialog(
    copy: LibraryCanvasActionDialogCopy,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(copy.title) },
        text = { Text(copy.message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(copy.confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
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
                        LibraryCanvasSyncActionButton(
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

@Composable
private fun LibraryCanvasSyncActionButton(
    label: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(label)
    }
}

private fun enableSyncActionLabel(canvas: SavedCanvas): String = if (
    canvas.cloud.canRestoreDeletedCloudDocument
) {
    "Restore sync"
} else {
    "Enable sync"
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
        canvas.cloud.lastSyncSucceededAtEpochMs?.let { syncedAt ->
            add("Last synced ${DateFormat.getDateTimeInstance().format(Date(syncedAt))}")
        } ?: canvas.cloud.lastSyncAttemptAtEpochMs?.let { attemptedAt ->
            add("Last tried ${DateFormat.getDateTimeInstance().format(Date(attemptedAt))}")
        }
    }
    return metaParts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
}

@Composable
private fun LibraryCanvasSyncBadge.containerColor(): Color = when (this) {
    LibraryCanvasSyncBadge.LOCAL_ONLY -> MaterialTheme.colorScheme.surfaceVariant
    LibraryCanvasSyncBadge.CLEAN -> MaterialTheme.colorScheme.primaryContainer
    LibraryCanvasSyncBadge.DIRTY -> MaterialTheme.colorScheme.secondaryContainer
    LibraryCanvasSyncBadge.SYNCING -> MaterialTheme.colorScheme.tertiaryContainer
    LibraryCanvasSyncBadge.OUT_OF_DATE,
    LibraryCanvasSyncBadge.CONFLICT -> MaterialTheme.colorScheme.errorContainer

    LibraryCanvasSyncBadge.ERROR -> MaterialTheme.colorScheme.errorContainer
}

@Composable
private fun LibraryCanvasSyncBadge.contentColor(): Color = when (this) {
    LibraryCanvasSyncBadge.LOCAL_ONLY -> MaterialTheme.colorScheme.onSurfaceVariant
    LibraryCanvasSyncBadge.CLEAN -> MaterialTheme.colorScheme.onPrimaryContainer
    LibraryCanvasSyncBadge.DIRTY -> MaterialTheme.colorScheme.onSecondaryContainer
    LibraryCanvasSyncBadge.SYNCING -> MaterialTheme.colorScheme.onTertiaryContainer
    LibraryCanvasSyncBadge.OUT_OF_DATE,
    LibraryCanvasSyncBadge.CONFLICT,
    LibraryCanvasSyncBadge.ERROR -> MaterialTheme.colorScheme.onErrorContainer
}

private fun LibraryCanvasSyncBadge.icon(): ImageVector = when (this) {
    LibraryCanvasSyncBadge.LOCAL_ONLY -> Icons.Default.CloudOff
    LibraryCanvasSyncBadge.CLEAN -> Icons.Default.CheckCircle
    LibraryCanvasSyncBadge.DIRTY -> Icons.Default.CloudUpload
    LibraryCanvasSyncBadge.SYNCING -> Icons.Default.Sync
    LibraryCanvasSyncBadge.OUT_OF_DATE,
    LibraryCanvasSyncBadge.CONFLICT -> Icons.Default.Warning

    LibraryCanvasSyncBadge.ERROR -> Icons.Default.ErrorOutline
}
