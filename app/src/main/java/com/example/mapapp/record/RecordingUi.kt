package com.example.mapapp.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.mapapp.R
import org.maplibre.android.geometry.LatLng
import org.ramani.compose.Circle
import org.ramani.compose.Polyline

@Composable
fun RecordingPalette(
    snapshot: RouteRecordingSessionSnapshot,
    recordedDurationText: String?,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(routeRecordingPaletteTitleRes(snapshot)),
                style = MaterialTheme.typography.titleMedium,
            )
            recordedDurationText?.let {
                Text(
                    text = stringResource(R.string.route_recording_recorded_time, it),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val primaryActionDescription = stringResource(
                    routeRecordingPrimaryActionDescriptionRes(snapshot)
                )
                IconButton(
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
                IconButton(onClick = onCancel) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.route_recording_cancel_description),
                        tint = Color(0xFFD32F2F),
                    )
                }
                if (snapshot.canSave) {
                    IconButton(onClick = onSave) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = stringResource(R.string.route_recording_save_description),
                            tint = Color(0xFF2E7D32),
                        )
                    }
                }
                IconButton(onClick = onDone) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = stringResource(R.string.route_recording_done_description),
                    )
                }
            }
        }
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
                supportingText = {
                    Text(stringResource(R.string.route_recording_save_dialog_supporting_text))
                },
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
) {
    val mapPoints = points.map { LatLng(it.latitude, it.longitude) }
    if (mapPoints.size >= 2) {
        Polyline(
            points = mapPoints,
            color = "#FF3B30",
            lineWidth = 4f,
        )
    }
    mapPoints.firstOrNull()?.let { startPoint ->
        Circle(
            center = startPoint,
            radius = 10f,
            color = "#30D158",
            zIndex = 4,
        )
    }
}
