package com.dmcdev.yama.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.R
import com.dmcdev.yama.draw.BASE_LINE_WIDTH
import com.dmcdev.yama.draw.TRACKED_LINE_END_POINT_COLOR
import com.dmcdev.yama.draw.TRACKED_LINE_HALO_COLOR
import com.dmcdev.yama.draw.TRACKED_LINE_HALO_WIDTH
import com.dmcdev.yama.draw.TRACKED_LINE_START_POINT_COLOR
import com.dmcdev.yama.draw.formatMeasurementDistance
import com.dmcdev.yama.ui.DialogStatItem
import com.dmcdev.yama.ui.DialogStatsGrid
import com.dmcdev.yama.ui.PaletteCardShape
import com.dmcdev.yama.ui.PaletteIconButton
import com.dmcdev.yama.ui.paletteCardColors
import com.dmcdev.yama.ui.paletteCardElevation
import org.maplibre.android.geometry.LatLng
import org.ramani.compose.CenterState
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
            routeRecordingElevationStatusRes(snapshot.elevationStatus)?.let { messageRes ->
                Text(
                    text = stringResource(messageRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
    onInfo: () -> Unit,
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PaletteIconButton(onClick = onInfo) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Route info",
                            )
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
}

@Composable
fun RouteStatsGrid(
    recordedDurationMillis: Long?,
    stats: RecordedRouteStats?,
    modifier: Modifier = Modifier,
) {
    DialogStatsGrid(
        items = listOf(
            DialogStatItem(
                label = stringResource(R.string.route_stats_label_time),
                value = formatSavedRouteDurationMillis(recordedDurationMillis),
            ),
            DialogStatItem(
                label = stringResource(R.string.route_stats_label_distance),
                value = stats?.let { formatMeasurementDistance(it.totalDistanceMeters) } ?: "--",
            ),
            DialogStatItem(
                label = stringResource(R.string.route_stats_label_pace),
                value = stats?.let { formatAveragePaceMillisPerKm(it.averagePaceMillisPerKm) }
                    ?: "--:--",
            ),
            DialogStatItem(
                label = stringResource(R.string.route_stats_label_ascent),
                value = stats?.let { formatRecordedRouteElevationMeters(it.totalAscentMeters) }
                    ?: "--",
            ),
            DialogStatItem(
                label = stringResource(R.string.route_stats_label_descent),
                value = stats?.let { formatRecordedRouteElevationMeters(it.totalDescentMeters) }
                    ?: "--",
            ),
        ),
        columns = 3,
        modifier = modifier,
    )
}

@androidx.annotation.StringRes
private fun routeRecordingElevationStatusRes(
    status: RecordingElevationStatus,
): Int? = when (status) {
    RecordingElevationStatus.NOT_STARTED -> null
    RecordingElevationStatus.WAITING_FOR_BAROMETER -> R.string.route_recording_elevation_waiting
    RecordingElevationStatus.BAROMETER_UNCALIBRATED ->
        R.string.route_recording_elevation_barometer_uncalibrated

    RecordingElevationStatus.BAROMETER_DEM -> R.string.route_recording_elevation_barometer_dem
    RecordingElevationStatus.BAROMETER_GPS -> R.string.route_recording_elevation_barometer_gps
    RecordingElevationStatus.GPS_FALLBACK_SENSOR_UNAVAILABLE ->
        R.string.route_recording_elevation_gps_sensor_unavailable

    RecordingElevationStatus.GPS_FALLBACK_STARTUP_TIMEOUT ->
        R.string.route_recording_elevation_gps_startup_timeout

    RecordingElevationStatus.BAROMETER_UNAVAILABLE ->
        R.string.route_recording_elevation_barometer_unavailable
}

@Composable
fun RecordingSaveDialog(
    recordingTitle: String,
    onRecordingTitleChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    var recordingTitleValue by remember {
        mutableStateOf(
            TextFieldValue(
                recordingTitle,
                selection = TextRange(0, recordingTitle.length)
            )
        )
    }
    LaunchedEffect(recordingTitle) {
        if (recordingTitleValue.text != recordingTitle) {
            recordingTitleValue =
                TextFieldValue(recordingTitle, selection = TextRange(0, recordingTitle.length))
        }
    }
    val titleFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        titleFocusRequester.requestFocus()
        recordingTitleValue =
            TextFieldValue(recordingTitle, selection = TextRange(0, recordingTitle.length))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.route_recording_save_dialog_title)) },
        text = {
            OutlinedTextField(
                value = recordingTitleValue,
                onValueChange = { value ->
                    recordingTitleValue = value
                    onRecordingTitleChange(value.text)
                },
                modifier = Modifier.focusRequester(titleFocusRequester),
                label = { Text(stringResource(R.string.route_recording_title_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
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
    showEndPoint: Boolean = false,
) {
    val mapPoints = remember(points) {
        points.map { LatLng(it.latitude, it.longitude) }
    }
    key(mapPoints, isTracked) {
        if (mapPoints.size >= 2) {
            if (isTracked) {
                Polyline(
                    points = mapPoints,
                    color = TRACKED_LINE_HALO_COLOR,
                    lineWidth = TRACKED_LINE_HALO_WIDTH,
                )
            }
            Polyline(
                points = mapPoints,
                color = "#FF3B30",
                lineWidth = BASE_LINE_WIDTH,
            )
        }
    }
    mapPoints.firstOrNull()?.let { startPoint ->
        Circle(
            centerState = CenterState(startPoint),
            radius = 10f,
            color = TRACKED_LINE_START_POINT_COLOR,
        )
    }
    if (showEndPoint) {
        mapPoints.lastOrNull()?.let { endPoint ->
            Circle(
                centerState = CenterState(endPoint),
                radius = 10f,
                color = TRACKED_LINE_END_POINT_COLOR,
            )
        }
    }
}
