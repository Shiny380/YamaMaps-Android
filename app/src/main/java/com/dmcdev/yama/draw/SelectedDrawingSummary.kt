package com.dmcdev.yama.draw

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.map.screen.drawingNameDisplayValue
import com.dmcdev.yama.ui.PaletteCardShape
import com.dmcdev.yama.ui.paletteCardColors
import com.dmcdev.yama.ui.paletteCardElevation

@Composable
internal fun BrowseSelectedDrawingPalette(
    selectedDrawing: MapDrawing,
    selectedPoiDistanceDisplay: String?,
    canTrackSelectedLine: Boolean,
    isTrackingSelectedLine: Boolean,
    onShowStats: () -> Unit,
    onTrackSelectedLine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.widthIn(max = 280.dp),
        shape = PaletteCardShape,
        colors = paletteCardColors(),
        elevation = paletteCardElevation(),
    ) {
        SelectedDrawingSummary(
            selectedDrawing = selectedDrawing,
            stats = buildBrowseSelectedDrawingStats(
                drawing = selectedDrawing,
                selectedPoiDistanceDisplay = selectedPoiDistanceDisplay,
            ),
            canTrackSelectedLine = canTrackSelectedLine,
            isTrackingSelectedLine = isTrackingSelectedLine,
            onShowStats = onShowStats,
            onTrackSelectedLine = onTrackSelectedLine,
            notesMaxLines = 3,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        )
    }
}

@Composable
internal fun SelectedDrawingSummary(
    selectedDrawing: MapDrawing,
    stats: List<DrawingStatItem>,
    canTrackSelectedLine: Boolean,
    isTrackingSelectedLine: Boolean,
    onShowStats: () -> Unit,
    onTrackSelectedLine: () -> Unit,
    modifier: Modifier = Modifier,
    onDeselect: (() -> Unit)? = null,
    onEditTitle: (() -> Unit)? = null,
    notesMaxLines: Int? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }

    Row(
        modifier = modifier.fillMaxWidth(),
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
                modifier = onEditTitle?.let { onTitleTap ->
                    Modifier.clickable(onClick = onTitleTap)
                } ?: Modifier,
            )
            selectedDrawingNotesPreview(selectedDrawing.notes)
                ?.takeIf { notesMaxLines != null }
                ?.let { notes ->
                    Text(
                        text = notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = notesMaxLines ?: Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            stats.forEach { stat ->
                Text(
                    text = "${stat.label}: ${stat.value}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.clickable(enabled = stat.copyText != null) {
                        stat.copyText?.let { copyText ->
                            clipboardManager.setPrimaryClip(
                                ClipData.newPlainText("drawing_coordinates", copyText),
                            )
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            Toast.makeText(
                                context,
                                "Copied drawing coordinates",
                                Toast.LENGTH_LONG,
                            ).show()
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
            onDeselect?.let { dismiss ->
                SelectedDrawingActionText(
                    label = "Deselect",
                    onClick = dismiss,
                )
            }
        }
    }
}

internal fun buildDefaultSelectedDrawingStats(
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

internal fun buildBrowseSelectedDrawingStats(
    drawing: MapDrawing,
    selectedPoiDistanceDisplay: String?,
): List<DrawingStatItem> = buildList {
    if (drawing.featureType == DrawingFeatureType.POI) {
        add(
            DrawingStatItem(
                label = "Distance",
                value = selectedPoiDistanceDisplay ?: "--",
            )
        )
    }
    drawing.measurementStat()?.let(::add)
}

internal fun selectedDrawingNotesPreview(notes: String): String? =
    notes.trim().takeIf(String::isNotEmpty)

@Composable
internal fun SelectedDrawingActionText(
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
