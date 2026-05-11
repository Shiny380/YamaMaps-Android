package com.dmcdev.yama.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.R
import com.dmcdev.yama.draw.BASE_LINE_WIDTH
import com.dmcdev.yama.draw.TRACKED_LINE_END_POINT_COLOR
import com.dmcdev.yama.draw.TRACKED_LINE_HALO_COLOR
import com.dmcdev.yama.draw.TRACKED_LINE_HALO_WIDTH
import com.dmcdev.yama.draw.TRACKED_LINE_HALO_Z_INDEX
import com.dmcdev.yama.draw.TRACKED_LINE_HANDLE_Z_INDEX
import com.dmcdev.yama.draw.TRACKED_LINE_MAIN_Z_INDEX
import com.dmcdev.yama.draw.TRACKED_LINE_START_POINT_COLOR
import com.dmcdev.yama.draw.formatMeasurementDistance
import com.dmcdev.yama.ui.PaletteCardShape
import com.dmcdev.yama.ui.PaletteIconButton
import com.dmcdev.yama.ui.paletteCardColors
import com.dmcdev.yama.ui.paletteCardElevation
import org.maplibre.android.geometry.LatLng
import org.ramani.compose.Circle
import org.ramani.compose.Polyline

@Composable
fun RecordingPalette(
    snapshot: RouteRecordingSessionSnapshot,
    recordedDurationMillis: Long?,
    stats: RecordedRouteStats?,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.widthIn(max = 280.dp),
        shape = PaletteCardShape,
        colors = paletteCardColors(),
        elevation = paletteCardElevation(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(routeRecordingPaletteTitleRes(snapshot)),
                style = MaterialTheme.typography.titleSmall,
            )
            RouteStatsGrid(
                recordedDurationMillis = recordedDurationMillis,
                stats = stats,
            )
            snapshot.recordingWarningMessageRes?.let { messageRes ->
                Text(
                    text = stringResource(messageRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            snapshot.interruptionMessageRes?.let { messageRes ->
                Text(
                    text = stringResource(messageRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val primaryActionDescription = stringResource(
                    routeRecordingPrimaryActionDescriptionRes(snapshot)
                )
                PaletteIconButton(
                    onClick = if (snapshot.status == RouteRecordingStatus.RECORDING) onPause else onStartOrResume,
                ) {
                    Icon(
                        imageVector = if (snapshot.status == RouteRecordingStatus.RECORDING) {
                            Icons.Default.Pause
                        } else {
                            Icons.Default.PlayArrow
                        },
                        contentDescription = primaryActionDescription,
                    )
                }
                PaletteIconButton(
                    onClick = onSave,
                    enabled = snapshot.canSave,
                    containerColor = if (snapshot.canSave) {
                        Color(0xFF2E7D32).copy(alpha = 0.2f)
                    } else {
                        null
                    },
                    contentColor = if (snapshot.canSave) {
                        Color(0xFF2E7D32)
                    } else {
                        null
                    },
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = stringResource(R.string.route_recording_save_description),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                PaletteIconButton(
                    onClick = onCancel,
                    containerColor = Color(0xFFD32F2F).copy(alpha = 0.2f),
                    contentColor = Color(0xFFD32F2F),
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.route_recording_cancel_description),
                    )
                }
                PaletteIconButton(
                    onClick = onClose,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.route_recording_close_description),
                    )
                }
            }
        }
    }
}

@Composable
fun SavedRoutePalette(
    routeName: String,
    recordedDurationMillis: Long?,
    stats: RecordedRouteStats,
    canTrackRoute: Boolean,
    isTrackingRoute: Boolean,
    onTrackRoute: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.widthIn(max = 280.dp),
        shape = PaletteCardShape,
        colors = paletteCardColors(),
        elevation = paletteCardElevation(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = routeName,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    RouteStatsGrid(
                        recordedDurationMillis = recordedDurationMillis,
                        stats = stats,
                    )
                }
                Column(
                    modifier = Modifier.widthIn(min = 80.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    TextButton(
                        onClick = onTrackRoute,
                        enabled = canTrackRoute && !isTrackingRoute,
                    ) {
                        Text(if (isTrackingRoute) "Tracking" else "Track")
                    }
                    PaletteIconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.saved_route_palette_close_description),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RouteStatsGrid(
    recordedDurationMillis: Long?,
    stats: RecordedRouteStats?,
    modifier: Modifier = Modifier,
) {
    val durationValue = formatSavedRouteDurationMillis(recordedDurationMillis)
    val distanceValue = stats?.let { formatMeasurementDistance(it.totalDistanceMeters) } ?: "--"
    val paceValue =
        stats?.let { formatAveragePaceMillisPerKm(it.averagePaceMillisPerKm) } ?: "--:--"
    val ascentValue =
        stats?.let { formatRecordedRouteElevationMeters(it.totalAscentMeters) } ?: "--"
    val descentValue =
        stats?.let { formatRecordedRouteElevationMeters(it.totalDescentMeters) } ?: "--"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RouteStatsCell(
                label = stringResource(R.string.route_stats_label_time),
                value = durationValue,
                modifier = Modifier.weight(1f),
            )
            RouteStatsCell(
                label = stringResource(R.string.route_stats_label_distance),
                value = distanceValue,
                modifier = Modifier.weight(1f),
            )
            RouteStatsCell(
                label = stringResource(R.string.route_stats_label_pace),
                value = paceValue,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RouteStatsCell(
                label = stringResource(R.string.route_stats_label_ascent),
                value = ascentValue,
                modifier = Modifier.weight(1f),
            )
            RouteStatsCell(
                label = stringResource(R.string.route_stats_label_descent),
                value = descentValue,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun RouteStatsCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.heightIn(min = 40.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun RecordingSaveDialog(
    routeFileName: String,
    onRouteFileNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.route_recording_save_dialog_title)) },
        text = {
            OutlinedTextField(
                value = routeFileName,
                onValueChange = onRouteFileNameChange,
                label = { Text(stringResource(R.string.route_recording_file_name_label)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = routeFileName.trim().isNotEmpty(),
            ) {
                Text(stringResource(R.string.route_recording_save_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.route_recording_cancel_action))
            }
        },
    )
}

@Composable
fun RecordingRenameDialog(
    routeFileName: String,
    onRouteFileNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename route") },
        text = {
            OutlinedTextField(
                value = routeFileName,
                onValueChange = onRouteFileNameChange,
                label = { Text("File name") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = routeFileName.trim().isNotEmpty(),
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
fun RecordingCancelDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.route_recording_discard_dialog_title)) },
        text = { Text(stringResource(R.string.route_recording_discard_dialog_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.route_recording_discard_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.route_recording_keep_action))
            }
        },
    )
}

@Composable
fun RouteRecordingOverlay(
    points: List<RecordedTrackPoint>,
    isTracked: Boolean = false,
) {
    val mapPoints = points.map { LatLng(it.latitude, it.longitude) }
    if (mapPoints.size >= 2) {
        if (isTracked) {
            Polyline(
                points = mapPoints,
                color = TRACKED_LINE_HALO_COLOR,
                lineWidth = TRACKED_LINE_HALO_WIDTH,
                zIndex = TRACKED_LINE_HALO_Z_INDEX,
            )
        }
        Polyline(
            points = mapPoints,
            color = "#FF3B30",
            lineWidth = BASE_LINE_WIDTH,
            zIndex = TRACKED_LINE_MAIN_Z_INDEX,
        )
    }
    mapPoints.firstOrNull()?.let { startPoint ->
        Circle(
            center = startPoint,
            radius = 10f,
            color = TRACKED_LINE_START_POINT_COLOR,
            zIndex = TRACKED_LINE_HANDLE_Z_INDEX,
        )
    }
    if (isTracked) {
        mapPoints.lastOrNull()?.let { endPoint ->
            Circle(
                center = endPoint,
                radius = 10f,
                color = TRACKED_LINE_END_POINT_COLOR,
                zIndex = TRACKED_LINE_HANDLE_Z_INDEX,
            )
        }
    }
}
