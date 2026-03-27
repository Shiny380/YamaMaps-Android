package com.example.mapapp.draw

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.mapapp.R

@Composable
fun DrawingPalette(
    selectedMode: DrawMode,
    selectedColor: DrawingColor,
    hasCanvasContent: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    canCompleteActiveShape: Boolean,
    canCancelActiveShape: Boolean,
    isCanvasVisible: Boolean,
    onCanvasVisibilityToggle: () -> Unit,
    onModeSelected: (DrawMode) -> Unit,
    onColorSelected: (DrawingColor) -> Unit,
    onOpenCanvasPicker: () -> Unit,
    onSave: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onCancelActiveShape: () -> Unit,
    onCompleteActiveShape: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMoreToolsMenu by remember { mutableStateOf(false) }
    val isAdditionalToolSelected = selectedMode in setOf(
        DrawMode.LINE,
        DrawMode.POLYGON,
        DrawMode.RECTANGLE,
        DrawMode.ELLIPSE,
        DrawMode.ERASER,
    )

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (canCancelActiveShape || canCompleteActiveShape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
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
                    Spacer(modifier = Modifier.width(8.dp))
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
            if (selectedMode != DrawMode.HAND && selectedMode != DrawMode.ERASER) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DrawingColor.options.forEach { colorOption ->
                        ColorSwatch(
                            color = colorOption,
                            selected = colorOption == selectedColor,
                            onClick = { onColorSelected(colorOption) },
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PaletteIconButton(
                    onClick = onCanvasVisibilityToggle,
                    selected = isCanvasVisible,
                ) {
                    Icon(
                        imageVector = if (isCanvasVisible) {
                            Icons.Default.Visibility
                        } else {
                            Icons.Default.VisibilityOff
                        },
                        contentDescription = if (isCanvasVisible) {
                            "Hide drawing canvas"
                        } else {
                            "Show drawing canvas"
                        },
                    )
                }
                PaletteIconButton(
                    onClick = { onModeSelected(DrawMode.HAND) },
                    selected = selectedMode == DrawMode.HAND,
                ) {
                    Icon(
                        imageVector = Icons.Default.PanTool,
                        contentDescription = "Hand tool",
                    )
                }
                PaletteIconButton(
                    onClick = { onModeSelected(DrawMode.PENCIL) },
                    selected = selectedMode == DrawMode.PENCIL,
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Pencil drawing mode",
                    )
                }
                PaletteIconButton(
                    onClick = { showMoreToolsMenu = !showMoreToolsMenu },
                    selected = isAdditionalToolSelected,
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreHoriz,
                        contentDescription = if (showMoreToolsMenu) {
                            "Hide more drawing tools"
                        } else {
                            "Show more drawing tools"
                        },
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
            }
            if (showMoreToolsMenu) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolIconButton(
                        iconResId = R.drawable.icontoolline,
                        contentDescription = "Line tool",
                        selected = selectedMode == DrawMode.LINE,
                    ) {
                        onModeSelected(DrawMode.LINE)
                        showMoreToolsMenu = false
                    }
                    ToolIconButton(
                        iconResId = R.drawable.icontoolpolygon,
                        contentDescription = "Polygon tool",
                        selected = selectedMode == DrawMode.POLYGON,
                    ) {
                        onModeSelected(DrawMode.POLYGON)
                        showMoreToolsMenu = false
                    }
                    ToolIconButton(
                        iconResId = R.drawable.icontoolrectangle,
                        contentDescription = "Rectangle tool",
                        selected = selectedMode == DrawMode.RECTANGLE,
                    ) {
                        onModeSelected(DrawMode.RECTANGLE)
                        showMoreToolsMenu = false
                    }
                    ToolIconButton(
                        iconResId = R.drawable.icontoolellipse,
                        contentDescription = "Ellipse tool",
                        selected = selectedMode == DrawMode.ELLIPSE,
                    ) {
                        onModeSelected(DrawMode.ELLIPSE)
                        showMoreToolsMenu = false
                    }
                    ToolIconButton(
                        iconResId = R.drawable.icontooleraser,
                        contentDescription = "Eraser tool",
                        onClick = {
                            onModeSelected(DrawMode.ERASER)
                            showMoreToolsMenu = false
                        },
                        selected = selectedMode == DrawMode.ERASER,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                Box(modifier = Modifier.width(10.dp))
                PaletteIconButton(
                    onClick = onClear,
                    enabled = hasCanvasContent,
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Clear drawings",
                    )
                }
                PaletteIconButton(
                    onClick = onSave,
                    enabled = hasCanvasContent,
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = "Save canvas",
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Box(modifier = Modifier.width(10.dp))
                PaletteIconButton(onClick = onOpenCanvasPicker) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = "Open saved canvases",
                    )
                }
                PaletteIconButton(onClick = onDone) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Done drawing",
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolIconButton(
    @DrawableRes iconResId: Int,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    PaletteIconButton(onClick = onClick, selected = selected) {
        Icon(
            painter = painterResource(id = iconResId),
            contentDescription = contentDescription,
        )
    }
}

@Composable
private fun PaletteIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    containerColor: Color? = null,
    contentColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val resolvedContainerColor = containerColor ?: when {
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
    }
    val resolvedContentColor = contentColor ?: when {
        selected -> MaterialTheme.colorScheme.primary
        enabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    }

    Surface(
        modifier = modifier.size(42.dp),
        shape = CircleShape,
        color = resolvedContainerColor,
        contentColor = resolvedContentColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        IconButton(onClick = onClick, enabled = enabled) {
            content()
        }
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
            .size(22.dp)
            .clip(CircleShape)
            .background(color.swatchColor)
            .border(width = 2.dp, color = borderColor, shape = CircleShape)
            .semantics { contentDescription = color.label }
            .clickable(onClick = onClick),
    )
}
