package com.example.mapapp.record

import androidx.annotation.StringRes
import com.example.mapapp.R
import java.util.Locale
import kotlin.math.max

enum class RouteRecordingPrimaryAction {
    START,
    RESUME,
    PAUSE,
}

fun canSaveRecordedRoute(snapshot: RouteRecordingSessionSnapshot): Boolean =
    snapshot.status == RouteRecordingStatus.PAUSED && snapshot.points.isNotEmpty()

fun canConfirmSaveRecordedRoute(
    snapshot: RouteRecordingSessionSnapshot,
    requestedFileName: String,
): Boolean = requestedFileName.isNotBlank() && canSaveRecordedRoute(snapshot)

fun shouldConfirmCancelRecording(snapshot: RouteRecordingSessionSnapshot): Boolean =
    snapshot.points.isNotEmpty()

fun resolveRouteRecordingPrimaryAction(snapshot: RouteRecordingSessionSnapshot): RouteRecordingPrimaryAction =
    when {
        snapshot.status == RouteRecordingStatus.RECORDING -> RouteRecordingPrimaryAction.PAUSE
        snapshot.points.isEmpty() -> RouteRecordingPrimaryAction.START
        else -> RouteRecordingPrimaryAction.RESUME
    }

@StringRes
fun routeRecordingPrimaryActionLabelRes(snapshot: RouteRecordingSessionSnapshot): Int =
    routeRecordingPrimaryActionLabelRes(resolveRouteRecordingPrimaryAction(snapshot))

@StringRes
fun routeRecordingPrimaryActionLabelRes(action: RouteRecordingPrimaryAction): Int =
    when (action) {
        RouteRecordingPrimaryAction.START -> R.string.route_recording_action_start
        RouteRecordingPrimaryAction.RESUME -> R.string.route_recording_action_resume
        RouteRecordingPrimaryAction.PAUSE -> R.string.route_recording_action_pause
    }

@StringRes
fun routeRecordingPrimaryActionDescriptionRes(snapshot: RouteRecordingSessionSnapshot): Int =
    when (resolveRouteRecordingPrimaryAction(snapshot)) {
        RouteRecordingPrimaryAction.START -> R.string.route_recording_action_start_description
        RouteRecordingPrimaryAction.RESUME -> R.string.route_recording_action_resume_description
        RouteRecordingPrimaryAction.PAUSE -> R.string.route_recording_action_pause_description
    }

@StringRes
fun routeRecordingPaletteTitleRes(snapshot: RouteRecordingSessionSnapshot): Int =
    when (snapshot.status) {
        RouteRecordingStatus.RECORDING -> R.string.route_recording_title_active
        RouteRecordingStatus.PAUSED -> R.string.route_recording_title_paused
        RouteRecordingStatus.IDLE -> R.string.route_recording_title_idle
    }

@StringRes
fun routeRecordingNotificationContentTextRes(snapshot: RouteRecordingSessionSnapshot): Int =
    when (snapshot.status) {
        RouteRecordingStatus.RECORDING ->
            snapshot.recordingWarningMessageRes ?: R.string.route_recording_notification_active

        RouteRecordingStatus.PAUSED ->
            snapshot.interruptionMessageRes ?: R.string.route_recording_notification_paused

        RouteRecordingStatus.IDLE -> R.string.route_recording_notification_ready
    }

fun shouldShowRouteRecordingStatusIndicator(snapshot: RouteRecordingSessionSnapshot): Boolean =
    snapshot.hasStartedRecording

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
