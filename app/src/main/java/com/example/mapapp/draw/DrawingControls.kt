package com.example.mapapp.draw

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun DrawingPalette(
    selectedMode: DrawMode,
    hasCanvasContent: Boolean,
    currentCanvasName: String?,
    onModeSelected: (DrawMode) -> Unit,
    onOpenCanvasPicker: () -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Draw on map",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Drag on the map to sketch a polyline.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = currentCanvasName?.let { "Editing: $it" } ?: "Editing: New / unsaved canvas",
                style = MaterialTheme.typography.bodySmall,
            )
            FilterChip(
                selected = selectedMode == DrawMode.POLYLINE,
                onClick = { onModeSelected(DrawMode.POLYLINE) },
                label = { Text("Polyline") },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onOpenCanvasPicker) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Text("Canvases", modifier = Modifier.padding(start = 4.dp))
                }
                TextButton(onClick = onSave, enabled = hasCanvasContent) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Text("Save", modifier = Modifier.padding(start = 4.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onClear, enabled = hasCanvasContent) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Text("Clear", modifier = Modifier.padding(start = 4.dp))
                }
                TextButton(onClick = onDone) {
                    Icon(Icons.Default.Close, contentDescription = null)
                    Text("Done", modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
    }
}
