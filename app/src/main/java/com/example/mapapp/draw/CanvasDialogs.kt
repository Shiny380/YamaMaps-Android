package com.example.mapapp.draw

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CanvasPickerSheet(
    canvases: List<SavedCanvas>,
    currentCanvasId: String?,
    regionName: String?,
    hasWipCanvas: Boolean,
    onDismiss: () -> Unit,
    onNewCanvas: () -> Unit,
    onOpenWipCanvas: () -> Unit,
    onCanvasSelected: (SavedCanvas) -> Unit,
    onCanvasDeleteRequested: (SavedCanvas) -> Unit,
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
                text = regionName?.let { "Canvases for $it" } ?: "Canvases",
                style = MaterialTheme.typography.titleLarge,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                if (hasWipCanvas) {
                    TextButton(onClick = onOpenWipCanvas) {
                        Text("Open current WIP")
                    }
                }
                TextButton(onClick = onNewCanvas) {
                    Text("New canvas")
                }
            }
            if (canvases.isEmpty()) {
                Text(
                    text = "No saved canvases for this region yet.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(canvases, key = SavedCanvas::id) { canvas ->
                        CanvasListItem(
                            canvas = canvas,
                            isCurrent = canvas.id == currentCanvasId,
                            onClick = { onCanvasSelected(canvas) },
                            onDeleteClick = { onCanvasDeleteRequested(canvas) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CanvasListItem(
    canvas: SavedCanvas,
    isCurrent: Boolean,
    onClick: () -> Unit,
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
                imageVector = Icons.Default.Brush,
                contentDescription = null,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = canvas.name,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Updated ${
                        DateFormat.getDateTimeInstance().format(Date(canvas.updatedAtEpochMs))
                    }",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (isCurrent) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Current canvas",
                )
            }
            Box {
                IconButton(
                    onClick = { setMenuExpanded(true) },
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Canvas actions",
                    )
                }
                DropdownMenu(
                    expanded = isMenuExpanded,
                    onDismissRequest = { setMenuExpanded(false) },
                ) {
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

@Composable
fun CanvasSaveDialog(
    canvasName: String,
    onCanvasNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val trimmedName = canvasName.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save canvas") },
        text = {
            OutlinedTextField(
                value = canvasName,
                onValueChange = onCanvasNameChange,
                singleLine = true,
                label = { Text("Canvas name") },
                supportingText = {
                    Text("A name is required. Saving with a different name creates a new canvas.")
                },
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = trimmedName.isNotEmpty(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawingSelectionSheet(
    selectedDrawing: MapDrawing,
    onDismiss: () -> Unit,
    onDeselect: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Selected drawing",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close selection details",
                        )
                    }
                }
                Text(
                    text = "Type: ${
                        selectedDrawing.mode.name.lowercase().replaceFirstChar { it.uppercase() }
                    }",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "Points: ${selectedDrawing.points.size}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(modifier = Modifier.height(2.dp))
                TextButton(
                    onClick = onDeselect,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text("Deselect")
                }
            }
        }
    }
}
