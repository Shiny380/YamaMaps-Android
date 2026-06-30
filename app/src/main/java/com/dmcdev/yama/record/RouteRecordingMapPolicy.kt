package com.dmcdev.yama.record

import com.dmcdev.yama.map.featureTypel.MapActivityState

enum class RouteRecordingExitTrigger {
    CLOSE,
    SAVE_SUCCESS,
    DISCARD,
}

data class RouteRecordingExitResolution(
    val nextActivityState: MapActivityState,
    val shouldStopBackgroundCapture: Boolean,
    val shouldClearDraft: Boolean,
)

fun resolveRouteRecordingExit(trigger: RouteRecordingExitTrigger): RouteRecordingExitResolution =
    when (trigger) {
        RouteRecordingExitTrigger.CLOSE -> RouteRecordingExitResolution(
            nextActivityState = MapActivityState.DEFAULT,
            shouldStopBackgroundCapture = false,
            shouldClearDraft = false,
        )

        RouteRecordingExitTrigger.SAVE_SUCCESS,
        RouteRecordingExitTrigger.DISCARD,
            -> RouteRecordingExitResolution(
            nextActivityState = MapActivityState.DEFAULT,
            shouldStopBackgroundCapture = true,
            shouldClearDraft = true,
        )
    }
