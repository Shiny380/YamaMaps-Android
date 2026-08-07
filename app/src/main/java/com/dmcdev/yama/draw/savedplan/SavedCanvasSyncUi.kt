package com.dmcdev.yama.draw.savedplan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.unit.sp
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictAction
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictPrompt
import com.dmcdev.yama.utils.formatDocumentSize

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
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = sync.badge.icon(),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = sync.label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
            )
        }
    }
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
        if (!canvas.syncEnabled) {
            onEnableSyncRequested?.let { callback ->
                LibraryCanvasSyncActionButton(
                    label = "Enable sync",
                    emphasized = true,
                    onClick = callback,
                )
            }
        } else {
            onDisableSyncRequested?.let { callback ->
                LibraryCanvasSyncActionButton(
                    label = "Disable sync",
                    destructive = true,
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
    emphasized: Boolean = false,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = when {
            destructive -> ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                disabledContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                disabledContentColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.6f),
            )

            emphasized -> ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )

            else -> ButtonDefaults.outlinedButtonColors()
        },
    ) {
        Text(label)
    }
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

private val LibrarySyncedBadgeContainerColor = Color(0xFF0B57D0)
private val LibrarySyncedBadgeContentColor = Color.White
private val LibraryPublishedBadgeContainerColor = Color(0xFF7E57C2)
private val LibraryPublishedBadgeContentColor = Color.White

@Composable
private fun LibraryCanvasSyncBadge.containerColor(): Color = when (this) {
    LibraryCanvasSyncBadge.LOCAL_ONLY -> MaterialTheme.colorScheme.surfaceVariant
    LibraryCanvasSyncBadge.CLEAN -> LibrarySyncedBadgeContainerColor
    LibraryCanvasSyncBadge.DIRTY -> MaterialTheme.colorScheme.secondaryContainer
    LibraryCanvasSyncBadge.SYNCING -> MaterialTheme.colorScheme.tertiaryContainer
    LibraryCanvasSyncBadge.OUT_OF_DATE,
    LibraryCanvasSyncBadge.CONFLICT -> MaterialTheme.colorScheme.errorContainer

    LibraryCanvasSyncBadge.ERROR -> MaterialTheme.colorScheme.errorContainer
}

@Composable
private fun LibraryCanvasSyncBadge.contentColor(): Color = when (this) {
    LibraryCanvasSyncBadge.LOCAL_ONLY -> MaterialTheme.colorScheme.onSurfaceVariant
    LibraryCanvasSyncBadge.CLEAN -> LibrarySyncedBadgeContentColor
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
