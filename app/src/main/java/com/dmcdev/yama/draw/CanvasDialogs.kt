package com.dmcdev.yama.draw

import android.util.TypedValue
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.dmcdev.yama.R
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
    onCanvasImportRequested: () -> Unit,
    onCanvasExportRequested: (SavedCanvas) -> Unit,
    onCanvasInfoRequested: (SavedCanvas) -> Unit,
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
                TextButton(onClick = onCanvasImportRequested) {
                    Text("Import")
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
                            onExportClick = { onCanvasExportRequested(canvas) },
                            onInfoClick = { onCanvasInfoRequested(canvas) },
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
    onExportClick: () -> Unit,
    onInfoClick: () -> Unit,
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
                        text = { Text("Info") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            setMenuExpanded(false)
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

@Composable
fun CanvasExportDialog(
    exportScope: ExportScope,
    availableScopes: List<ExportScope>,
    hasSelectedDrawing: Boolean,
    showFormatOptions: Boolean,
    hasActiveStroke: Boolean,
    exportFormat: DrawingExportFormat,
    exportFileName: String,
    onExportScopeChange: (ExportScope) -> Unit,
    onExportFormatChange: (DrawingExportFormat) -> Unit,
    onExportFileNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val trimmedFileName = exportFileName.trim()
    val canConfirm = trimmedFileName.isNotEmpty() &&
            exportScope in availableScopes &&
            !hasActiveStroke &&
            (exportScope != ExportScope.SelectedDrawing || hasSelectedDrawing)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export drawing") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Choose what to export and confirm the file name before picking a destination.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                availableScopes.forEach { scope ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onExportScopeChange(scope) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = exportScope == scope,
                            onClick = { onExportScopeChange(scope) },
                        )
                        Text(text = scope.label)
                    }
                }
                if (showFormatOptions) {
                    DrawingExportFormat.entries.forEach { format ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onExportFormatChange(format) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = exportFormat == format,
                                onClick = { onExportFormatChange(format) },
                            )
                            Text(text = format.label)
                        }
                    }
                }
                OutlinedTextField(
                    value = exportFileName,
                    onValueChange = onExportFileNameChange,
                    singleLine = true,
                    label = { Text("File name") },
                    supportingText = {
                        Text("The Android document picker will open after you tap Save.")
                    },
                )
                if (exportScope == ExportScope.SelectedDrawing && !hasSelectedDrawing) {
                    Text(
                        text = "Select a drawing first, or switch to Entire canvas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (hasActiveStroke) {
                    Text(
                        text = "Finish or cancel the active stroke before exporting committed drawings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = canConfirm,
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

@Composable
fun CanvasInfoDialog(
    title: String,
    notes: String,
    confirmLabel: String,
    requireNonBlankTitle: Boolean,
    onTitleChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val isEditing = rememberSaveable { mutableStateOf(false) }
    val titleError = requireNonBlankTitle && title.trim().isEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Canvas info")
                IconButton(
                    onClick = { isEditing.value = !isEditing.value },
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = if (isEditing.value) {
                            "Stop editing canvas info"
                        } else {
                            "Edit canvas info"
                        },
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isEditing.value) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = onTitleChange,
                        singleLine = true,
                        label = { Text("Title") },
                        isError = titleError,
                    )
                } else {
                    CanvasInfoReadOnlySection(
                        heading = "Title",
                        value = canvasInfoDisplayValue(
                            value = title,
                            emptyLabel = "No title",
                        ),
                    )
                }
                if (titleError) {
                    Text(
                        text = "Title is required for saved canvases.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                if (isEditing.value) {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = onNotesChange,
                        modifier = Modifier.heightIn(max = CanvasInfoNotesMaxHeight),
                        label = { Text("Notes") },
                        minLines = 4,
                        maxLines = 6,
                    )
                } else {
                    CanvasInfoReadOnlySection(
                        heading = "Notes",
                        value = canvasInfoDisplayValue(
                            value = notes,
                            emptyLabel = "No notes",
                        ),
                        scrollable = true,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !titleError,
            ) {
                Text(confirmLabel)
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
private fun CanvasInfoReadOnlySection(
    heading: String,
    value: String,
    scrollable: Boolean = false,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = heading,
            style = MaterialTheme.typography.titleSmall,
        )
        if (scrollable) {
            NativeScrollableReadOnlyText(
                value = value,
                modifier = Modifier.heightIn(max = CanvasInfoNotesMaxHeight),
            )
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NativeScrollableReadOnlyText(
    value: String,
    modifier: Modifier = Modifier,
) {
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val textSizeSp = MaterialTheme.typography.bodyMedium.fontSize.value

    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            ScrollView(context).apply {
                isVerticalScrollBarEnabled = true
                scrollBarStyle = View.SCROLLBARS_INSIDE_INSET
                isScrollbarFadingEnabled = false
                addView(
                    TextView(context).apply {
                        setTextIsSelectable(false)
                        setLineSpacing(0f, 1.2f)
                        setPadding(
                            0,
                            0,
                            context.resources.displayMetrics.density.times(8).toInt(),
                            0
                        )
                    },
                )
            }
        },
        update = { scrollView ->
            val textView = scrollView.getChildAt(0) as TextView
            textView.text = value
            textView.setTextColor(textColor)
            textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        },
    )
}

internal fun canvasInfoDisplayValue(
    value: String,
    emptyLabel: String,
): String = value.ifBlank { emptyLabel }

private val CanvasInfoNotesMaxHeight = 140.dp
