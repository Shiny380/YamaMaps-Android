package com.dmcdev.yama.draw

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.elevation.ElevationProfileContent
import com.dmcdev.yama.map.screen.DrawingStatsLineElevationState
import com.dmcdev.yama.ui.DialogStatItem
import com.dmcdev.yama.ui.DialogStatsGrid
import com.dmcdev.yama.ui.DialogStatsSection
import com.dmcdev.yama.ui.EntityInfoDialog
import com.dmcdev.yama.ui.EntityInfoDialogStrings

@Composable
internal fun DrawingStatsSheet(
    drawing: MapDrawing,
    title: String,
    notes: String,
    requireNonBlankTitle: Boolean,
    canEdit: Boolean,
    focusTitleOnOpen: Boolean,
    lineElevationState: DrawingStatsLineElevationState,
    onTitleChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EntityInfoDialog(
        title = title,
        notes = notes,
        confirmLabel = "Close",
        requireNonBlankTitle = requireNonBlankTitle,
        strings = EntityInfoDialogStrings(
            dialogTitle = "Drawing info",
            titleLabel = "Name",
            notesLabel = "Notes",
            emptyTitleLabel = "No name",
            emptyNotesLabel = "No notes",
            requiredTitleMessage = "Name is required.",
            editContentDescription = "Edit drawing info",
            stopEditingContentDescription = "Stop editing drawing info",
        ),
        canEdit = canEdit,
        initiallyEditing = focusTitleOnOpen,
        focusTitleWhenEditing = focusTitleOnOpen,
        footerContent = {
            DrawingInfoStatsFooter(
                drawing = drawing,
                lineElevationState = lineElevationState,
                modifier = modifier,
            )
        },
        onTitleChange = onTitleChange,
        onNotesChange = onNotesChange,
        onDismiss = onDismiss,
        onConfirm = onDismiss,
    )
}

@Composable
internal fun DrawingInfoStatsFooter(
    drawing: MapDrawing,
    lineElevationState: DrawingStatsLineElevationState,
    modifier: Modifier = Modifier,
) {
    val basicStats = buildDrawingBasicStats(drawing)

    Column(modifier = modifier) {
        DrawingBasicStatsSection(stats = basicStats)
        if (drawing.featureType == DrawingFeatureType.LINE) {
            DrawingLineElevationSection(lineElevationState = lineElevationState)
        }
    }
}

@Composable
internal fun DrawingBasicStatsSection(
    stats: List<DrawingStatItem>,
    modifier: Modifier = Modifier,
) {
    DialogStatsSection(
        title = "Drawing",
        modifier = modifier,
    ) {
        DialogStatsGrid(
            items = stats.map { stat -> DialogStatItem(label = stat.label, value = stat.value) },
            columns = 2,
        )
    }
}

@Composable
private fun DrawingLineElevationSection(
    lineElevationState: DrawingStatsLineElevationState,
    modifier: Modifier = Modifier,
) {
    DialogStatsSection(
        title = "Elevation",
        modifier = modifier,
    ) {
        when (lineElevationState) {
            DrawingStatsLineElevationState.Idle,
            DrawingStatsLineElevationState.Loading -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "Loading elevation profile...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            is DrawingStatsLineElevationState.Loaded -> {
                val lineStats = listOf(
                    DialogStatItem(
                        label = "Ascent",
                        value = formatMeasurementDistance(lineElevationState.stats.totalAscentMeters),
                    ),
                    DialogStatItem(
                        label = "Descent",
                        value = formatMeasurementDistance(lineElevationState.stats.totalDescentMeters),
                    ),
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DialogStatsGrid(
                        items = lineStats,
                        columns = 2,
                    )
                    ElevationProfileContent(profile = lineElevationState.profile)
                    if (lineElevationState.partialFailureCount > 0) {
                        Text(
                            text = "Some elevation samples unavailable.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            is DrawingStatsLineElevationState.Failed -> {
                when (lineElevationState.reason) {
                    DrawingLineElevationFailureReason.MissingMap -> {
                        DrawingLineElevationError(
                            message = "Map not ready. Reopen stats after map finishes loading.",
                        )
                    }

                    DrawingLineElevationFailureReason.MissingRasterDemSource -> {
                        DrawingLineElevationError(
                            message = "Elevation data unavailable for current map style.",
                        )
                    }

                    DrawingLineElevationFailureReason.MajorityQueryFailure -> {
                        DrawingLineElevationError(
                            message = "Elevation profile failed. Too many DEM samples unavailable.",
                        )
                    }

                    DrawingLineElevationFailureReason.NoData -> {
                        ElevationProfileContent(profile = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawingLineElevationError(
    message: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = message,
        modifier = modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}
