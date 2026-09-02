package com.dmcdev.yama.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class LibrarySyncStatusChipStyle {
    LOCAL_ONLY,
    SYNCED,
    PENDING,
    SYNCING,
    PAUSED,
    WARNING,
    ERROR,
    REMOVING,
    CLOUD,
}

@Composable
fun LibrarySyncStatusChip(
    label: String,
    style: LibrarySyncStatusChipStyle,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = style.containerColor(),
        contentColor = style.contentColor(),
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = style.icon(),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun LibrarySyncStatusChipStyle.containerColor(): Color = when (this) {
    LibrarySyncStatusChipStyle.LOCAL_ONLY -> MaterialTheme.colorScheme.surfaceVariant
    LibrarySyncStatusChipStyle.SYNCED -> Color(0xFF0B57D0)
    LibrarySyncStatusChipStyle.PENDING -> MaterialTheme.colorScheme.secondaryContainer
    LibrarySyncStatusChipStyle.SYNCING,
    LibrarySyncStatusChipStyle.REMOVING -> MaterialTheme.colorScheme.tertiaryContainer

    LibrarySyncStatusChipStyle.PAUSED,
    LibrarySyncStatusChipStyle.WARNING,
    LibrarySyncStatusChipStyle.ERROR -> MaterialTheme.colorScheme.errorContainer

    LibrarySyncStatusChipStyle.CLOUD -> Color(0xFF7E57C2)
}

@Composable
private fun LibrarySyncStatusChipStyle.contentColor(): Color = when (this) {
    LibrarySyncStatusChipStyle.LOCAL_ONLY -> MaterialTheme.colorScheme.onSurfaceVariant
    LibrarySyncStatusChipStyle.SYNCED,
    LibrarySyncStatusChipStyle.CLOUD -> Color.White

    LibrarySyncStatusChipStyle.PENDING -> MaterialTheme.colorScheme.onSecondaryContainer
    LibrarySyncStatusChipStyle.SYNCING,
    LibrarySyncStatusChipStyle.REMOVING -> MaterialTheme.colorScheme.onTertiaryContainer

    LibrarySyncStatusChipStyle.PAUSED,
    LibrarySyncStatusChipStyle.WARNING,
    LibrarySyncStatusChipStyle.ERROR -> MaterialTheme.colorScheme.onErrorContainer
}

private fun LibrarySyncStatusChipStyle.icon(): ImageVector = when (this) {
    LibrarySyncStatusChipStyle.LOCAL_ONLY -> Icons.Default.CloudOff
    LibrarySyncStatusChipStyle.SYNCED -> Icons.Default.CheckCircle
    LibrarySyncStatusChipStyle.PENDING -> Icons.Default.CloudUpload
    LibrarySyncStatusChipStyle.SYNCING,
    LibrarySyncStatusChipStyle.REMOVING -> Icons.Default.Sync

    LibrarySyncStatusChipStyle.PAUSED,
    LibrarySyncStatusChipStyle.WARNING -> Icons.Default.Warning

    LibrarySyncStatusChipStyle.ERROR -> Icons.Default.ErrorOutline
    LibrarySyncStatusChipStyle.CLOUD -> Icons.Default.Cloud
}
