package com.example.mapapp.record

data class ServiceRestartResolution(
    val shouldEnterForeground: Boolean,
    val shouldSyncWithSession: Boolean,
    val shouldStopSelf: Boolean,
)

fun resolveServiceRestart(
    snapshot: RouteRecordingSessionSnapshot,
    hasNotificationPermission: Boolean,
): ServiceRestartResolution {
    if (!snapshot.hasDraft) {
        return ServiceRestartResolution(
            shouldEnterForeground = false,
            shouldSyncWithSession = false,
            shouldStopSelf = true,
        )
    }
    if (!hasNotificationPermission) {
        return ServiceRestartResolution(
            shouldEnterForeground = false,
            shouldSyncWithSession = false,
            shouldStopSelf = true,
        )
    }
    return if (snapshot.status == RouteRecordingStatus.RECORDING) {
        ServiceRestartResolution(
            shouldEnterForeground = true,
            shouldSyncWithSession = true,
            shouldStopSelf = false,
        )
    } else {
        ServiceRestartResolution(
            shouldEnterForeground = true,
            shouldSyncWithSession = false,
            shouldStopSelf = false,
        )
    }
}
