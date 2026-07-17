package com.dmcdev.yama.offline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.dmcdev.yama.BuildConfig
import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.TileSource
import com.dmcdev.yama.TilesetEnabled
import com.dmcdev.yama.draw.RectangleCornerHandle
import com.dmcdev.yama.map.featureTypel.MapActivityState
import com.dmcdev.yama.resolveDefaultSelectedSourcesForOfflineDownload
import com.dmcdev.yama.utils.calculateTileCount
import com.dmcdev.yama.utils.isOfflineRegionTileCountOverLimit
import com.dmcdev.yama.utils.verticesToBounds
import org.ramani.compose.CenterState
import org.ramani.compose.Circle
import org.ramani.compose.Polygon
import org.ramani.compose.PolygonState

@Composable
fun RegionSelectionFAB(
    activityState: MutableState<MapActivityState>,
    regionSelection: MutableState<RememberRegionSelection>,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FloatingActionButton(
                onClick = {
                    if (!regionSelection.value.isEmpty()) {
                        regionSelection.value.normalizeToRectangle()
                        regionSelection.value.pendingAccept.value = true
                    }
                },
                containerColor = Color.Green,
                contentColor = Color.Black,
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Accept region selection",
                )
            }
            FloatingActionButton(
                onClick = {
                    activityState.value = MapActivityState.DEFAULT
                    regionSelection.value.clear()
                },
                containerColor = Color.Red,
                contentColor = Color.Black,
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Cancel region selection",
                )
            }
        }
    }
}

@Composable
fun DownloadRegionSelector(
    region: MutableState<RememberRegionSelection>,
    startZoom: Int,
    selectionColor: String,
    tilesets: Map<String, TileSource>,
    layerGroups: Map<String, LayerGroup>,
    onSave: (List<TileSource>) -> Unit,
    onDismiss: () -> Unit,
) {
    val rectangle = region.value.currentRectangleGeometry()
    val rectangleVertices = region.value.currentRectangleVertices()

    if (rectangle != null) {
        RectangleCornerHandle.values().forEach { corner ->
            Circle(
                centerState = remember(corner, rectangle) {
                    CenterState(rectangle.pointFor(corner).toLatLng())
                },
                radius = 10.0F,
                color = selectionColor,
                isDraggable = true,
                onCenterDragged = { newCenter ->
                    region.value.updateRectangleCorner(
                        corner = corner,
                        newCorner = newCenter,
                    )
                },
            )
        }
    }
    if (rectangleVertices.isNotEmpty()) {
        Polygon(
            state = remember(rectangleVertices) { PolygonState(rectangleVertices) },
            fillColor = selectionColor,
            borderColor = selectionColor,
            opacity = 0.2f,
        )
    }
    if (region.value.pendingAccept.value && rectangleVertices.isNotEmpty()) {
        SaveDialog(
            region.value,
            startZoom,
            tilesets,
            layerGroups,
            onSave = { name, minZoom, maxZoom, selectedTilesets ->
                region.value.userLabel = name
                region.value.minZoom.value = minZoom
                region.value.maxZoom.value = maxZoom
                onSave(selectedTilesets)
            },
            onDismiss = {
                region.value.clear()
                onDismiss()
            },
        )
    }
}

@Composable
fun SaveDialog(
    region: RememberRegionSelection,
    startZoom: Int,
    tileSets: Map<String, TileSource>,
    layerGroups: Map<String, LayerGroup>,
    onSave: (String, Double, Double, List<TileSource>) -> Unit,
    onBack: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var zoom by remember { mutableStateOf(startZoom.toFloat()..16f) }

    val defaultSelectedSourceIds = remember(tileSets, layerGroups) {
        resolveDefaultSelectedSourcesForOfflineDownload(tileSets, layerGroups)
    }

    var tilesetsSelected by remember(tileSets, defaultSelectedSourceIds) {
        mutableStateOf(
            tileSets.map { tileset ->
                TilesetEnabled(
                    tileSource = tileset.value,
                    enabled = defaultSelectedSourceIds.contains(tileset.key),
                )
            },
        )
    }

    val tileCount = remember(region.vertices.value, zoom, tilesetsSelected) {
        val rectangleVertices = region.currentRectangleVertices()
        if (rectangleVertices.isEmpty()) {
            return@remember 0
        }
        calculateTileCount(
            verticesToBounds(rectangleVertices),
            zoom.start.toInt(),
            zoom.endInclusive.toInt(),
            tilesetsSelected,
        )
    }
    val isOverTileLimit = isOfflineRegionTileCountOverLimit(
        tileCount = tileCount,
        maxOfflineRegionTileCount = BuildConfig.MAX_OFFLINE_REGION_TILE_COUNT,
    )

    Dialog(onDismissRequest = { onDismiss() }) {
        Card(
            modifier = Modifier.padding(8.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                var isExpanded by remember { mutableStateOf(false) }
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Region Name") },
                    modifier = Modifier.padding(4.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { isExpanded = !isExpanded }) {
                        Icon(
                            imageVector = if (isExpanded) {
                                Icons.Default.KeyboardArrowDown
                            } else {
                                Icons.AutoMirrored.Filled.KeyboardArrowRight
                            },
                            contentDescription = "Expand/Collapse",
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text("Layers")
                }
                if (isExpanded) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 32.dp),
                    ) {
                        items(
                            items = tilesetsSelected,
                            key = { tileset -> tileset.tileSource.id },
                        ) { tileset ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(tileset.tileSource.label)
                                Spacer(Modifier.weight(1f))
                                Checkbox(
                                    checked = tileset.enabled,
                                    onCheckedChange = {
                                        tilesetsSelected = tilesetsSelected.map { current ->
                                            if (current.tileSource.id == tileset.tileSource.id) {
                                                current.copy(enabled = it)
                                            } else {
                                                current
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                ) {
                    Text("Zoom:")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${zoom.start.toInt()} - ${zoom.endInclusive.toInt()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    RangeSlider(
                        value = zoom,
                        onValueChange = { range ->
                            zoom = range
                        },
                        onValueChangeFinished = {},
                        valueRange = 0f..16f,
                        steps = 16,
                    )
                }
                Text("Tile count: ~$tileCount")
                if (isOverTileLimit) {
                    Text(
                        text = "Tile count exceeds limit of ${BuildConfig.MAX_OFFLINE_REGION_TILE_COUNT}.",
                        color = Color.Red,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            onBack()
                            onDismiss()
                        },
                        modifier = Modifier.padding(end = 16.dp),
                    ) {
                        Text("Dismiss")
                    }
                    TextButton(
                        enabled = !isOverTileLimit,
                        onClick = {
                            if (isOverTileLimit) {
                                return@TextButton
                            }
                            val finalTilesets =
                                tilesetsSelected.filter { it.enabled }.map { it.tileSource }
                            onSave(
                                name,
                                zoom.start.toDouble(),
                                zoom.endInclusive.toDouble(),
                                finalTilesets,
                            )
                            onDismiss()
                        },
                    ) {
                        Text("Confirm")
                    }
                }
            }
        }
    }
}
