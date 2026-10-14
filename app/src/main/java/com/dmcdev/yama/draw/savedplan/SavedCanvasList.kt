package com.dmcdev.yama.draw.savedplan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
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
import com.dmcdev.yama.draw.cloud.canCopyOrExportCloudDocument
import com.dmcdev.yama.draw.cloud.isLinkOnlyCloudAccess
import com.dmcdev.yama.draw.cloud.isSharedPlan

@Composable
fun SavedCanvasList(
    canvases: List<SavedCanvas>,
    currentCanvasId: String?,
    emptyMessage: String,
    onCanvasSelected: (SavedCanvas) -> Unit,
    onCanvasExportRequested: (SavedCanvas) -> Unit,
    onCanvasCopyRequested: ((SavedCanvas) -> Unit)? = null,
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
                    onCopyClick = onCanvasCopyRequested?.let { callback ->
                        { callback(canvas) }
                    },
                    onInfoClick = { onCanvasInfoRequested(canvas) },
                    onDeleteClick = { onCanvasDeleteRequested(canvas) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavedCanvasCard(
    canvas: SavedCanvas,
    sync: LibraryCanvasSyncUiState,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onExportClick: () -> Unit,
    onCopyClick: (() -> Unit)? = null,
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LibraryCanvasSyncBadge(sync = sync)
                    if (canvas.publish.isPublished) {
                        LibraryCanvasPublishedBadge()
                    }
                    if (isCurrent) {
                        Text(
                            text = "Current",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (canvas.isSharedPlan()) {
                        SharedPlanIndicator(
                            permission = canvas.cloud.permission,
                            isLinkAccess = canvas.isLinkOnlyCloudAccess(),
                        )
                    }
                }
                Text(
                    text = formatSavedCanvasDateTime(canvas.createdAtEpochMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        enabled = canvas.canCopyOrExportCloudDocument(),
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
                    onCopyClick?.let { copyClick ->
                        DropdownMenuItem(
                            text = { Text("Create Copy") },
                            enabled = canvas.canCopyOrExportCloudDocument(),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                isMenuExpanded = false
                                copyClick()
                            },
                        )
                    }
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

