package com.dmcdev.yama.record

import androidx.annotation.StringRes
import com.dmcdev.yama.R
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

internal data class RouteRecordingNotificationUpdateKey(
    @param:StringRes val contentTextRes: Int,
    val primaryAction: RouteRecordingPrimaryAction,
)

internal fun routeRecordingNotificationUpdateKey(
    snapshot: RouteRecordingSessionSnapshot,
): RouteRecordingNotificationUpdateKey = RouteRecordingNotificationUpdateKey(
    contentTextRes = routeRecordingNotificationContentTextRes(snapshot),
    primaryAction = resolveRouteRecordingPrimaryAction(snapshot),
)

internal fun routeRecordingNotificationStats(
    snapshot: RouteRecordingSessionSnapshot,
    recordedDurationMillis: Long,
): RecordedRouteStats? = calculateLiveRouteRecordingStats(
    hasPoints = snapshot.points.isNotEmpty(),
    totals = snapshot.totals,
    recordedDurationMillis = recordedDurationMillis,
).routeStats

internal fun shouldUpdateRouteRecordingNotificationStats(
    previous: RecordedRouteStats?,
    current: RecordedRouteStats?,
): Boolean {
    if (previous == null || current == null) return previous != current
    return kotlin.math.abs(current.totalDistanceMeters - previous.totalDistanceMeters) >=
            NOTIFICATION_STAT_DELTA_METERS ||
            kotlin.math.abs(current.totalAscentMeters - previous.totalAscentMeters) >=
            NOTIFICATION_STAT_DELTA_METERS ||
            kotlin.math.abs(current.totalDescentMeters - previous.totalDescentMeters) >=
            NOTIFICATION_STAT_DELTA_METERS ||
            shouldUpdateRouteRecordingPace(
                previous.averagePaceMillisPerKm,
                current.averagePaceMillisPerKm,
            )
}

private fun shouldUpdateRouteRecordingPace(previous: Long?, current: Long?): Boolean =
    when {
        previous == null || current == null -> previous != current
        else -> kotlin.math.abs(current - previous) >= NOTIFICATION_PACE_DELTA_MILLIS_PER_KM
    }

private const val NOTIFICATION_STAT_DELTA_METERS = 25.0
private const val NOTIFICATION_PACE_DELTA_MILLIS_PER_KM = 25_000L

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
