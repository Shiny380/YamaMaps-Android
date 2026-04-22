package com.example.mapapp.record

import java.util.Locale
import kotlin.math.max

fun canSaveRecordedRoute(snapshot: RouteRecordingSessionSnapshot): Boolean =
    snapshot.status == RouteRecordingStatus.PAUSED && snapshot.points.isNotEmpty()

fun canConfirmSaveRecordedRoute(
    snapshot: RouteRecordingSessionSnapshot,
    requestedFileName: String,
): Boolean = requestedFileName.isNotBlank() && canSaveRecordedRoute(snapshot)

fun shouldConfirmCancelRecording(snapshot: RouteRecordingSessionSnapshot): Boolean =
    snapshot.points.isNotEmpty()

fun routeRecordingPrimaryActionLabel(snapshot: RouteRecordingSessionSnapshot): String =
    when {
        snapshot.status == RouteRecordingStatus.RECORDING -> "Pause"
        snapshot.points.isEmpty() -> "Start"
        else -> "Resume"
    }

fun routeRecordingPrimaryActionDescription(snapshot: RouteRecordingSessionSnapshot): String =
    when {
        snapshot.status == RouteRecordingStatus.RECORDING -> "Pause recording"
        snapshot.points.isEmpty() -> "Start recording"
        else -> "Resume recording"
    }

fun formatRecordedDurationMillis(durationMillis: Long): String {
    val totalSeconds = max(0L, durationMillis) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L

    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
