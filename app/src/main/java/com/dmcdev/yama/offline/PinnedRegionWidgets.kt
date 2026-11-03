package com.dmcdev.yama.offline

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.sign

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PinnedOnlineRegionsGrid(
    pins: List<ResolvedPinnedOnlineRegion>,
    displayPreferences: RegionDisplayPreferences = RegionDisplayPreferences(),
    isRegionLocked: (NavRegion) -> Boolean,
    onPinnedRegionClick: (PinnedOnlineRegion) -> Unit,
    onUnpinClick: (PinnedOnlineRegion) -> Unit,
    onReorderRequested: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Pinned",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onReorderRequested) { Text("Edit") }
        }
        pins.chunked(2).forEach { rowPins ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowPins.forEach { entry ->
                    key(entry.pin.saveableKey()) {
                        var showMenu by remember { mutableStateOf(false) }
                        Box(modifier = Modifier.weight(1f)) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            if (entry.region.available) onPinnedRegionClick(
                                                entry.pin
                                            )
                                        },
                                        onLongClick = { showMenu = true },
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 68.dp)
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            entry.region.formattedDisplayLabel(displayPreferences),
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (entry.region.subRegions.isNotEmpty()) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                Icons.Default.ChevronRight,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (isRegionLocked(entry.region)) {
                                        Text(
                                            "Pro",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.padding(start = 4.dp),
                                        )
                                    }
                                }
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Reorder pins") },
                                    onClick = {
                                        showMenu = false
                                        onReorderRequested()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Unpin") },
                                    onClick = {
                                        showMenu = false
                                        onUnpinClick(entry.pin)
                                    },
                                )
                            }
                        }
                    }
                }
                if (rowPins.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}


// Reordering occurs in a separate full-width list so dragging never conflicts with
// the two-column grid or with the outer pull-to-refresh gesture.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PinnedRegionReorderSheet(
    pins: List<ResolvedPinnedOnlineRegion>,
    displayPreferences: RegionDisplayPreferences = RegionDisplayPreferences(),
    onReorder: (Int, Int) -> Unit,
    onUnpinClick: (PinnedOnlineRegion) -> Unit,
    onDone: () -> Unit,
) {
    val latestPins by rememberUpdatedState(pins.map { it.pin })
    val latestOnReorder by rememberUpdatedState(onReorder)
    var draggingPin by remember { mutableStateOf<PinnedOnlineRegion?>(null) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableStateOf(0f) }
    val resetDrag = {
        draggingPin = null
        dragIndex = -1
        dragOffset = 0f
    }
    val rowSpacing = 8.dp
    val rowMinHeight = 64.dp
    val rowStepPx = with(LocalDensity.current) { (rowMinHeight + rowSpacing).toPx() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Reorder pins",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDone) { Text("Done") }
        }
        Text(
            "Drag a handle to reorder, or tap Remove.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(rowSpacing),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            items(pins, key = { it.pin.saveableKey() }) { entry ->
                val pin = entry.pin
                val isDragging = draggingPin == pin
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer { translationY = if (isDragging) dragOffset else 0f },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = rowMinHeight)
                            .padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            entry.region.displayLabel,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = { onUnpinClick(pin) }) {
                            Icon(
                                imageVector = Icons.Outlined.RemoveCircleOutline,
                                contentDescription = "Remove ${entry.region.name} from pins",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.DragHandle,
                            contentDescription = "Drag to reorder ${entry.region.name}",
                            modifier = Modifier
                                .size(48.dp)
                                .pointerInput(pin) {
                                    detectDragGestures(
                                        onDragStart = {
                                            draggingPin = pin
                                            dragIndex = latestPins.indexOf(pin)
                                            dragOffset = 0f
                                        },
                                        onDragEnd = resetDrag,
                                        onDragCancel = resetDrag,
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                            // Track drag position locally so repeated pointer events
                                            // cannot use stale indices between recompositions.
                                            if (abs(dragOffset) > rowStepPx / 2f) {
                                                val from = dragIndex
                                                val to = from + dragOffset.sign.toInt()
                                                if (from >= 0 && to in latestPins.indices) {
                                                    dragIndex = to
                                                    dragOffset -= (to - from) * rowStepPx
                                                    latestOnReorder(from, to)
                                                } else {
                                                    dragOffset = 0f
                                                }
                                            }
                                        },
                                    )
                                },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
