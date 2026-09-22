package com.dmcdev.yama.map.screen

import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.cloud.ActivityCloudSummary

internal fun openSavedRecordingInfoEditor(
    savedRecording: SavedRouteRecording,
    displayedSavedRoute: com.dmcdev.yama.map.screen.route.DisplayedSavedRoute?,
    setRecordingInfoEditor: (RecordingInfoEditorSession?) -> Unit,
    setRecordingInfoTitle: (String) -> Unit,
    setRecordingInfoNotes: (String) -> Unit,
    setRecordingInfoStatsState: (RecordingInfoStatsState) -> Unit,
    syncOnApply: Boolean = false,
) {
    setRecordingInfoEditor(RecordingInfoEditorSession(savedRecording, syncOnApply = syncOnApply))
    setRecordingInfoTitle(savedRecording.name)
    setRecordingInfoNotes(savedRecording.notes)
    setRecordingInfoStatsState(
        loadedRecordingInfoStatsFromDisplayedRoute(
            savedRecordingId = savedRecording.id,
            displayedSavedRoute = displayedSavedRoute,
        ) ?: RecordingInfoStatsState.Unloaded
    )
}

internal fun openCloudOnlyRecordingInfoEditor(
    route: RecordedRoute,
    summary: ActivityCloudSummary,
    setRecordingInfoEditor: (RecordingInfoEditorSession?) -> Unit,
    setRecordingInfoTitle: (String) -> Unit,
    setRecordingInfoNotes: (String) -> Unit,
    setRecordingInfoStatsState: (RecordingInfoStatsState) -> Unit,
) {
    setRecordingInfoEditor(
        RecordingInfoEditorSession(
            savedRecording = null,
            transientRoute = route,
            cloudSummary = summary,
            syncOnApply = true,
        ),
    )
    setRecordingInfoTitle(route.name)
    setRecordingInfoNotes(route.notes)
    setRecordingInfoStatsState(loadedRecordingInfoStatsFromRoute(route))
}

internal fun dismissRecordingInfoEditor(
    setRecordingInfoEditor: (RecordingInfoEditorSession?) -> Unit,
    setRecordingInfoTitle: (String) -> Unit,
    setRecordingInfoNotes: (String) -> Unit,
    setRecordingInfoStatsState: (RecordingInfoStatsState) -> Unit,
) {
    setRecordingInfoEditor(null)
    setRecordingInfoTitle("")
    setRecordingInfoNotes("")
    setRecordingInfoStatsState(RecordingInfoStatsState.Unloaded)
}
