package com.dmcdev.yama.draw

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.R
import com.dmcdev.yama.tutorial.LocalTutorialStep
import com.dmcdev.yama.tutorial.MapTutorials
import com.dmcdev.yama.tutorial.tutorialTarget
import com.dmcdev.yama.ui.PaletteCardShape
import com.dmcdev.yama.ui.PaletteIconButton
import com.dmcdev.yama.ui.paletteCardColors
import com.dmcdev.yama.ui.paletteCardElevation

private val DrawingPaletteWideToolsMinWidth = 292.dp
private val DrawingPaletteButtonSize = 32.dp
private val DrawingPaletteRowSpacing = 4.dp
private val DrawingPaletteSectionSpacing = 6.dp
private val DrawingPaletteCloseOnlyWidth = DrawingPaletteButtonSize
private val DrawingPaletteOverflowToggleAndCloseWidth = 68.dp

private data class DrawingPaletteActionSpec(
    val contentDescription: String,
    val tutorialTargetId: com.dmcdev.yama.tutorial.TutorialTargetId? = null,
    val iconVector: ImageVector? = null,
    @param:DrawableRes val iconResId: Int? = null,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val containerColor: Color? = null,
    val contentColor: Color? = null,
    val onClick: () -> Unit,
)

private data class DrawingPaletteActionLayout(
    val primaryActions: List<DrawingPaletteActionSpec>,
    val secondaryActions: List<DrawingPaletteActionSpec>,
    val closeAction: DrawingPaletteActionSpec,
    val showOverflowToggle: Boolean,
)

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
    onDeleteSelectedDrawing: () -> Unit,
    onCancelActiveShape: () -> Unit,
    onCompleteActiveShape: () -> Unit,
    onPathSnapEnabledChange: (Boolean) -> Unit,
    onDeselectSelectedDrawing: () -> Unit,
    onEditSelectedDrawingTitle: () -> Unit,
    onShowSelectedDrawingStats: () -> Unit,
    onTrackSelectedLine: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    canSave: Boolean = true,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .tutorialTarget(MapTutorials.planPaletteTarget),
        shape = PaletteCardShape,
        colors = paletteCardColors(),
        elevation = paletteCardElevation(),
    ) {
        BoxWithConstraints palette@{
            val paletteWidth = this@palette.maxWidth
            var compactActionsExpanded by rememberSaveable { mutableStateOf(false) }
            val showPathSnapToggle = shouldShowPathSnapToggle(
                selectedTool = selectedTool,
                canCancelActiveShape = canCancelActiveShape,
                canCompleteActiveShape = canCompleteActiveShape,
            )
            val pathSnapToggleEnabled = isPathSnapToggleEnabled(
                selectedTool = selectedTool,
            )
            val toolRows = buildDrawingPaletteToolRows(
                isWideLayout = paletteWidth >= DrawingPaletteWideToolsMinWidth,
            )
            val actionLayout = buildDrawingPaletteActionLayout(
                width = paletteWidth,
                actionSpecs = buildDrawingPaletteActionSpecs(
                    hasCanvasContent = hasCanvasContent,
                    hasSelectedDrawing = selectedDrawing != null,
                    canExport = canExport,
                    canSave = canSave,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onDeleteSelectedDrawing = onDeleteSelectedDrawing,
                    onSave = onSave,
                    onExport = onExport,
                    onOpenCanvasPicker = onOpenCanvasPicker,
                    onOpenCanvasInfo = onOpenCanvasInfo,
                    onClose = onClose,
                ),
            )

            val tutorialTargetId = LocalTutorialStep.current?.targetId
            LaunchedEffect(tutorialTargetId, actionLayout.secondaryActions) {
                if (tutorialTargetId == MapTutorials.planInfoTarget ||
                    tutorialTargetId == MapTutorials.planPickerTarget
                ) {
                    compactActionsExpanded = true
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(DrawingPaletteSectionSpacing),
            ) {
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
                    SelectedDrawingSummary(
                        selectedDrawing = selectedDrawing,
                        stats = buildDefaultSelectedDrawingStats(
                            drawing = selectedDrawing,
                            selectedPoiDistanceDisplay = selectedPoiDistanceDisplay,
                        ),
                        canTrackSelectedLine = canTrackSelectedLine,
                        isTrackingSelectedLine = isTrackingSelectedLine,
                        onDeselect = onDeselectSelectedDrawing,
                        onEditTitle = onEditSelectedDrawingTitle,
                        onShowStats = onShowSelectedDrawingStats,
                        onTrackSelectedLine = onTrackSelectedLine,
                    )
                } else {
                    DrawingPaletteToolRows(
                        selectedTool = selectedTool,
                        toolRows = toolRows,
                        onToolSelected = onToolSelected,
                    )
                }
                DrawingPalettePrimaryActionsRow(
                    primaryActions = actionLayout.primaryActions,
                    closeAction = actionLayout.closeAction,
                    showOverflowToggle = actionLayout.showOverflowToggle,
                    compactActionsExpanded = compactActionsExpanded,
                    onCompactActionsExpandedChange = { compactActionsExpanded = it },
                )
                if (actionLayout.secondaryActions.isNotEmpty() && compactActionsExpanded) {
                    DrawingPaletteSecondaryActionsRow(
                        actionSpecs = actionLayout.secondaryActions,
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawingPaletteToolRows(
    selectedTool: DrawingToolMode,
    toolRows: List<List<DrawingToolMode>>,
    onToolSelected: (DrawingToolMode) -> Unit,
) {
    toolRows.forEachIndexed { index, row ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (index == 0) Modifier.tutorialTarget(MapTutorials.planToolRowTarget) else Modifier,
                ),
            horizontalArrangement = Arrangement.spacedBy(DrawingPaletteRowSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            row.forEach { toolMode ->
                if (toolMode == DrawingToolMode.HAND) {
                    PaletteIconButton(
                        onClick = { onToolSelected(DrawingToolMode.HAND) },
                        selected = selectedTool == DrawingToolMode.HAND,
                    ) {
                        Icon(
                            imageVector = Icons.Default.PanTool,
                            contentDescription = "Hand tool",
                        )
                    }
                } else {
                    ToolIconButton(
                        iconResId = toolMode.iconResId,
                        contentDescription = toolMode.contentDescription,
                        modifier = if (toolMode == DrawingToolMode.LINE) {
                            Modifier.tutorialTarget(MapTutorials.planLineToolTarget)
                        } else {
                            Modifier
                        },
                        selected = selectedTool == toolMode,
                    ) {
                        onToolSelected(toolMode)
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawingPalettePrimaryActionsRow(
    primaryActions: List<DrawingPaletteActionSpec>,
    closeAction: DrawingPaletteActionSpec,
    showOverflowToggle: Boolean,
    compactActionsExpanded: Boolean,
    onCompactActionsExpandedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DrawingPaletteRowSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            primaryActions.forEach { spec ->
                DrawingPaletteActionButton(spec = spec)
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(DrawingPaletteRowSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showOverflowToggle) {
                DrawingPaletteOverflowToggleButton(
                    expanded = compactActionsExpanded,
                    onClick = { onCompactActionsExpandedChange(!compactActionsExpanded) },
                )
            }
            DrawingPaletteActionButton(spec = closeAction)
        }
    }
}

@Composable
private fun DrawingPaletteSecondaryActionsRow(
    actionSpecs: List<DrawingPaletteActionSpec>,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DrawingPaletteRowSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actionSpecs.forEach { spec ->
            DrawingPaletteActionButton(spec = spec)
        }
    }
}

@Composable
private fun DrawingPaletteActionButton(
    spec: DrawingPaletteActionSpec,
) {
    when {
        spec.iconVector != null -> {
            PaletteIconButton(
                onClick = spec.onClick,
                modifier = spec.tutorialTargetId?.let(Modifier::tutorialTarget) ?: Modifier,
                selected = spec.selected,
                enabled = spec.enabled,
                containerColor = spec.containerColor,
                contentColor = spec.contentColor,
            ) {
                Icon(
                    imageVector = spec.iconVector,
                    contentDescription = spec.contentDescription,
                )
            }
        }

        spec.iconResId != null -> {
            ToolIconButton(
                iconResId = spec.iconResId,
                contentDescription = spec.contentDescription,
                selected = spec.selected,
                enabled = spec.enabled,
                modifier = spec.tutorialTargetId?.let(Modifier::tutorialTarget) ?: Modifier,
                onClick = spec.onClick,
            )
        }
    }
}

@Composable
private fun DrawingPaletteOverflowToggleButton(
    expanded: Boolean,
    onClick: () -> Unit,
) {
    PaletteIconButton(onClick = onClick) {
        Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.MoreHoriz,
            contentDescription = if (expanded) {
                "Hide extra drawing actions"
            } else {
                "Show extra drawing actions"
            },
        )
    }
}

private fun buildDrawingPaletteActionLayout(
    width: Dp,
    actionSpecs: List<DrawingPaletteActionSpec>,
): DrawingPaletteActionLayout {
    val closeAction = actionSpecs.first { it.contentDescription == "Close drawing tools" }
    val orderedActions = actionSpecs.filterNot { it.contentDescription == "Close drawing tools" }
    val allFitWithoutOverflow = drawingPaletteActionRowWidth(orderedActions.size) +
            DrawingPaletteCloseOnlyWidth <= width

    if (allFitWithoutOverflow) {
        return DrawingPaletteActionLayout(
            primaryActions = orderedActions,
            secondaryActions = emptyList(),
            closeAction = closeAction,
            showOverflowToggle = false,
        )
    }

    val availableLeadingWidth = width - DrawingPaletteOverflowToggleAndCloseWidth
    val leadingCount = orderedActions.fold(0) { count, _ ->
        val nextCount = count + 1
        if (drawingPaletteActionRowWidth(nextCount) <= availableLeadingWidth) nextCount else count
    }
    val primaryActions = orderedActions.take(leadingCount.coerceAtLeast(0))
    val secondaryActions = orderedActions.drop(primaryActions.size)

    return DrawingPaletteActionLayout(
        primaryActions = primaryActions,
        secondaryActions = secondaryActions,
        closeAction = closeAction,
        showOverflowToggle = secondaryActions.isNotEmpty(),
    )
}

private fun drawingPaletteActionRowWidth(actionCount: Int): Dp {
    if (actionCount <= 0) return 0.dp
    return (DrawingPaletteButtonSize * actionCount) +
            (DrawingPaletteRowSpacing * (actionCount - 1))
}

private fun buildDrawingPaletteToolRows(
    isWideLayout: Boolean,
): List<List<DrawingToolMode>> = if (isWideLayout) {
    listOf(
        listOf(
            DrawingToolMode.HAND,
            DrawingToolMode.POI,
            DrawingToolMode.LINE,
            DrawingToolMode.POLYGON,
            DrawingToolMode.RECTANGLE,
            DrawingToolMode.ELLIPSE,
            DrawingToolMode.ERASER,
        ),
    )
} else {
    listOf(
        listOf(
            DrawingToolMode.HAND,
            DrawingToolMode.POI,
            DrawingToolMode.LINE,
            DrawingToolMode.POLYGON,
        ),
        listOf(
            DrawingToolMode.RECTANGLE,
            DrawingToolMode.ELLIPSE,
            DrawingToolMode.ERASER,
        ),
    )
}

private fun buildDrawingPaletteActionSpecs(
    hasCanvasContent: Boolean,
    hasSelectedDrawing: Boolean,
    canExport: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onDeleteSelectedDrawing: () -> Unit,
    onSave: () -> Unit,
    onExport: () -> Unit,
    onOpenCanvasPicker: () -> Unit,
    onOpenCanvasInfo: () -> Unit,
    onClose: () -> Unit,
    canSave: Boolean = true,
): List<DrawingPaletteActionSpec> = listOf(
    DrawingPaletteActionSpec(
        contentDescription = "Undo",
        iconVector = Icons.AutoMirrored.Filled.Undo,
        enabled = canUndo,
        onClick = onUndo,
    ),
    DrawingPaletteActionSpec(
        contentDescription = "Redo",
        iconVector = Icons.AutoMirrored.Filled.Redo,
        enabled = canRedo,
        onClick = onRedo,
    ),
    DrawingPaletteActionSpec(
        contentDescription = "Delete selected drawing",
        iconVector = Icons.Default.Delete,
        enabled = hasSelectedDrawing,
        containerColor = if (hasSelectedDrawing) {
            Color(0xFFD32F2F).copy(alpha = 0.2f)
        } else {
            null
        },
        contentColor = if (hasSelectedDrawing) {
            Color(0xFFD32F2F)
        } else {
            null
        },
        onClick = onDeleteSelectedDrawing,
    ),
    DrawingPaletteActionSpec(
        contentDescription = "Save canvas",
        iconVector = Icons.Default.Save,
        enabled = hasCanvasContent && canSave,
        containerColor = if (hasCanvasContent && canSave) {
            Color(0xFF2E7D32).copy(alpha = 0.2f)
        } else {
            null
        },
        contentColor = if (hasCanvasContent && canSave) {
            Color(0xFF2E7D32)
        } else {
            null
        },
        onClick = onSave,
    ),
    DrawingPaletteActionSpec(
        contentDescription = "Export GeoJSON",
        iconResId = R.drawable.iconexport,
        enabled = canExport,
        onClick = onExport,
    ),
    DrawingPaletteActionSpec(
        contentDescription = "Open saved canvases",
        tutorialTargetId = MapTutorials.planPickerTarget,
        iconVector = Icons.Default.FolderOpen,
        onClick = onOpenCanvasPicker,
    ),
    DrawingPaletteActionSpec(
        contentDescription = "Canvas info",
        tutorialTargetId = MapTutorials.planInfoTarget,
        iconVector = Icons.Default.Info,
        onClick = onOpenCanvasInfo,
    ),
    DrawingPaletteActionSpec(
        contentDescription = "Close drawing tools",
        iconVector = Icons.Default.Close,
        onClick = onClose,
    ),
)

private val DrawingToolMode.iconResId: Int
    get() = when (this) {
        DrawingToolMode.POI -> R.drawable.iconlocationpin
        DrawingToolMode.LINE -> R.drawable.icontoolline
        DrawingToolMode.POLYGON -> R.drawable.icontoolpolygon
        DrawingToolMode.RECTANGLE -> R.drawable.icontoolrectangle
        DrawingToolMode.ELLIPSE -> R.drawable.icontoolellipse
        DrawingToolMode.ERASER -> R.drawable.icontooleraser
        DrawingToolMode.HAND -> error("HAND uses vector icon")
    }

private val DrawingToolMode.contentDescription: String
    get() = when (this) {
        DrawingToolMode.POI -> "POI tool"
        DrawingToolMode.LINE -> "Line tool"
        DrawingToolMode.POLYGON -> "Polygon tool"
        DrawingToolMode.RECTANGLE -> "Rectangle tool"
        DrawingToolMode.ELLIPSE -> "Ellipse tool"
        DrawingToolMode.ERASER -> "Eraser tool"
        DrawingToolMode.HAND -> "Hand tool"
    }

@Composable
private fun ToolIconButton(
    @DrawableRes iconResId: Int,
    contentDescription: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    PaletteIconButton(
        onClick = onClick,
        modifier = modifier,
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
