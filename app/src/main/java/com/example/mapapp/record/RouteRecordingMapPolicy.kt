package com.example.mapapp.record

import com.example.mapapp.MapActivityState

enum class RouteRecordingExitTrigger {
    BACK,
    DONE,
    SAVE_SUCCESS,
    DISCARD,
}

data class RouteRecordingExitResolution(
    val nextActivityState: MapActivityState,
    val shouldStopBackgroundCapture: Boolean,
    val shouldClearDraft: Boolean,
    val shouldNavigateBack: Boolean,
)

fun resolveRouteRecordingExit(trigger: RouteRecordingExitTrigger): RouteRecordingExitResolution =
    when (trigger) {
        RouteRecordingExitTrigger.BACK -> RouteRecordingExitResolution(
            nextActivityState = MapActivityState.DEFAULT,
            shouldStopBackgroundCapture = true,
            shouldClearDraft = false,
            shouldNavigateBack = true,
        )

        RouteRecordingExitTrigger.DONE -> RouteRecordingExitResolution(
            nextActivityState = MapActivityState.DEFAULT,
            shouldStopBackgroundCapture = true,
            shouldClearDraft = false,
            shouldNavigateBack = false,
        )

        RouteRecordingExitTrigger.SAVE_SUCCESS,
        RouteRecordingExitTrigger.DISCARD,
            -> RouteRecordingExitResolution(
            nextActivityState = MapActivityState.DEFAULT,
            shouldStopBackgroundCapture = true,
            shouldClearDraft = true,
            shouldNavigateBack = false,
        )
    }
