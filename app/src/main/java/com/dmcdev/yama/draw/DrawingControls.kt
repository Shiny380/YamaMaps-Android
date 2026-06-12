package com.dmcdev.yama.draw

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.R
import com.dmcdev.yama.map.screen.drawingNameDisplayValue
import com.dmcdev.yama.ui.PaletteCardShape
import com.dmcdev.yama.ui.PaletteIconButton
import com.dmcdev.yama.ui.paletteCardColors
import com.dmcdev.yama.ui.paletteCardElevation

@Composable
fun DrawingPalette(
    selectedTool: DrawingToolMode,
    selectedColor: DrawingColor,
    selectedDrawing: MapDrawing?,
    selectedPoiDistanceDisplay: String?,
    canTrackSelectedLine: Boolean,
    isTrackingSelectedLine: Boolean,
    hasCanvasContent: Boolean,
    canExport: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    canCompleteActiveShape: Boolean,
    canCancelActiveShape: Boolean,
    isPathSnapEnabled: Boolean,
    onToolSelected: (DrawingToolMode) -> Unit,
    onColorSelected: (DrawingColor) -> Unit,
    onOpenCanvasPicker: () -> Unit,
    onOpenCanvasInfo: () -> Unit,
    onSave: () -> Unit,
    onExport: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onCancelActiveShape: () -> Unit,
    onCompleteActiveShape: () -> Unit,
    onPathSnapEnabledChange: (Boolean) -> Unit,
    onDeselectSelectedDrawing: () -> Unit,
    onShowSelectedDrawingStats: () -> Unit,
    onTrackSelectedLine: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = PaletteCardShape,
        colors = paletteCardColors(),
        elevation = paletteCardElevation(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val showPathSnapToggle = shouldShowPathSnapToggle(
                selectedTool = selectedTool,
                canCancelActiveShape = canCancelActiveShape,
                canCompleteActiveShape = canCompleteActiveShape,
            )
            val pathSnapToggleEnabled = isPathSnapToggleEnabled(
                selectedTool = selectedTool,
            )
            if (showPathSnapToggle) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (false) {
                        PaletteIconButton(
                            onClick = { onPathSnapEnabledChange(!isPathSnapEnabled) },
                            selected = isPathSnapEnabled,
                            enabled = pathSnapToggleEnabled,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.iconmagnet),
                                contentDescription = "Path snap",
                            )
                        }
                    }
                    PaletteIconButton(
                        onClick = onCancelActiveShape,
                        enabled = canCancelActiveShape,
                        containerColor = Color(0xFFD32F2F).copy(alpha = 0.2f),
                        contentColor = Color(0xFFD32F2F),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel active shape",
                        )
                    }
                    PaletteIconButton(
                        onClick = onCompleteActiveShape,
                        enabled = canCompleteActiveShape,
                        containerColor = Color(0xFF2E7D32).copy(alpha = 0.2f),
                        contentColor = Color(0xFF2E7D32),
                    ) {
                        Icon(
                            imageVector = Icons.Default.DoneAll,
                            contentDescription = "Complete active shape",
                        )
                    }
                }
            }
            if (selectedDrawing != null ||
                (selectedTool != DrawingToolMode.HAND && selectedTool != DrawingToolMode.ERASER)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DrawingColor.options.forEach { colorOption ->
                        ColorSwatch(
                            color = colorOption,
                            selected = colorOption == selectedColor,
                            onClick = { onColorSelected(colorOption) },
                        )
                    }
                }
            }
            if (selectedDrawing != null) {
                SelectedDrawingInfoRow(
                    selectedDrawing = selectedDrawing,
                    selectedPoiDistanceDisplay = selectedPoiDistanceDisplay,
                    canTrackSelectedLine = canTrackSelectedLine,
                    isTrackingSelectedLine = isTrackingSelectedLine,
                    onDeselect = onDeselectSelectedDrawing,
                    onShowStats = onShowSelectedDrawingStats,
                    onTrackSelectedLine = onTrackSelectedLine,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PaletteIconButton(
                        onClick = { onToolSelected(DrawingToolMode.HAND) },
                        selected = selectedTool == DrawingToolMode.HAND,
                    ) {
                        Icon(
                            imageVector = Icons.Default.PanTool,
                            contentDescription = "Hand tool",
                        )
                    }
                    ToolIconButton(
                        iconResId = R.drawable.iconlocationpin,
                        contentDescription = "POI tool",
                        selected = selectedTool == DrawingToolMode.POI,
                    ) {
                        onToolSelected(DrawingToolMode.POI)
                    }
                    ToolIconButton(
                        iconResId = R.drawable.icontoolline,
                        contentDescription = "Line tool",
                        selected = selectedTool == DrawingToolMode.LINE,
                    ) {
                        onToolSelected(DrawingToolMode.LINE)
                    }
                    ToolIconButton(
                        iconResId = R.drawable.icontoolpolygon,
                        contentDescription = "Polygon tool",
                        selected = selectedTool == DrawingToolMode.POLYGON,
                    ) {
                        onToolSelected(DrawingToolMode.POLYGON)
                    }
                    ToolIconButton(
                        iconResId = R.drawable.icontoolrectangle,
                        contentDescription = "Rectangle tool",
                        selected = selectedTool == DrawingToolMode.RECTANGLE,
                    ) {
                        onToolSelected(DrawingToolMode.RECTANGLE)
                    }
                    ToolIconButton(
                        iconResId = R.drawable.icontoolellipse,
                        contentDescription = "Ellipse tool",
                        selected = selectedTool == DrawingToolMode.ELLIPSE,
                    ) {
                        onToolSelected(DrawingToolMode.ELLIPSE)
                    }
                    ToolIconButton(
                        iconResId = R.drawable.icontooleraser,
                        contentDescription = "Eraser tool",
                        onClick = {
                            onToolSelected(DrawingToolMode.ERASER)
                        },
                        selected = selectedTool == DrawingToolMode.ERASER,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PaletteIconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo",
                    )
                }
                PaletteIconButton(
                    onClick = onRedo,
                    enabled = canRedo,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Redo",
                    )
                }
                PaletteIconButton(
                    onClick = onClear,
                    enabled = hasCanvasContent,
                    containerColor = if (hasCanvasContent) {
                        Color(0xFFD32F2F).copy(alpha = 0.2f)
                    } else {
                        null
                    },
                    contentColor = if (hasCanvasContent) {
                        Color(0xFFD32F2F)
                    } else {
                        null
                    },
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Clear drawings",
                    )
                }
                PaletteIconButton(
                    onClick = onSave,
                    enabled = hasCanvasContent,
                    containerColor = if (hasCanvasContent) {
                        Color(0xFF2E7D32).copy(alpha = 0.2f)
                    } else {
                        null
                    },
                    contentColor = if (hasCanvasContent) {
                        Color(0xFF2E7D32)
                    } else {
                        null
                    },
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = "Save canvas",
                    )
                }
                ToolIconButton(
                    iconResId = R.drawable.iconexport,
                    contentDescription = "Export GeoJSON",
                    selected = false,
                    enabled = canExport,
                ) {
                    onExport()
                }
                PaletteIconButton(onClick = onOpenCanvasPicker) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = "Open saved canvases",
                    )
                }
                PaletteIconButton(onClick = onOpenCanvasInfo) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Canvas info",
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                PaletteIconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close drawing tools",
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedDrawingInfoRow(
    selectedDrawing: MapDrawing,
    selectedPoiDistanceDisplay: String?,
    canTrackSelectedLine: Boolean,
    isTrackingSelectedLine: Boolean,
    onDeselect: () -> Unit,
    onShowStats: () -> Unit,
    onTrackSelectedLine: () -> Unit,
) {
    val context = LocalContext.current
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }
    val previewStats = buildSelectedDrawingPreviewStats(
        drawing = selectedDrawing,
        selectedPoiDistanceDisplay = selectedPoiDistanceDisplay,
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = drawingNameDisplayValue(selectedDrawing.name),
                style = MaterialTheme.typography.bodyMedium,
            )
            previewStats.forEachIndexed { index, stat ->
                Text(
                    text = "${stat.label}: ${stat.value}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.clickable(enabled = stat.copyText != null) {
                        stat.copyText?.let { copyText ->
                            clipboardManager.setPrimaryClip(
                                ClipData.newPlainText("drawing_coordinates", copyText),
                            )
                            Toast.makeText(
                                context,
                                "Copied drawing coordinates",
                                Toast.LENGTH_SHORT
                            )
                                .show()
                        }
                    },
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            SelectedDrawingActionText(
                label = "Info",
                onClick = onShowStats,
            )
            if (canTrackSelectedLine || isTrackingSelectedLine) {
                SelectedDrawingActionText(
                    label = if (isTrackingSelectedLine) "Tracking" else "Track",
                    onClick = onTrackSelectedLine,
                    enabled = !isTrackingSelectedLine,
                )
            }
            SelectedDrawingActionText(
                label = "Deselect",
                onClick = onDeselect,
            )
        }
    }
}

private fun buildSelectedDrawingPreviewStats(
    drawing: MapDrawing,
    selectedPoiDistanceDisplay: String?,
): List<DrawingStatItem> = buildList {
    addAll(buildDrawingBasicStats(drawing))
    if (drawing.featureType == DrawingFeatureType.POI) {
        add(
            index = 1,
            element = DrawingStatItem(
                label = "Distance",
                value = selectedPoiDistanceDisplay ?: "--",
            ),
        )
    }
}

@Composable
private fun SelectedDrawingActionText(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val disabledColor = activeColor.copy(alpha = 0.38f)
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (enabled) activeColor else disabledColor,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

@Composable
private fun ToolIconButton(
    @DrawableRes iconResId: Int,
    contentDescription: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    PaletteIconButton(
        onClick = onClick,
        selected = selected,
        enabled = enabled,
    ) {
        Icon(
            painter = painterResource(id = iconResId),
            contentDescription = contentDescription,
        )
    }
}

@Composable
private fun ColorSwatch(
    color: DrawingColor,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.onSurface
        color == DrawingColor.White -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(color.swatchColor)
            .border(width = 2.dp, color = borderColor, shape = CircleShape)
            .semantics { contentDescription = color.displayName }
            .clickable(onClick = onClick),
    )
}
