package com.dmcdev.yama.map.screen

import com.dmcdev.yama.record.SavedRouteRecording

internal fun openSavedRecordingInfoEditor(
    savedRecording: SavedRouteRecording,
    displayedSavedRoute: com.dmcdev.yama.map.screen.route.DisplayedSavedRoute?,
    setRecordingInfoEditor: (RecordingInfoEditorSession?) -> Unit,
    setRecordingInfoTitle: (String) -> Unit,
    setRecordingInfoNotes: (String) -> Unit,
    setRecordingInfoStatsState: (RecordingInfoStatsState) -> Unit,
) {
    setRecordingInfoEditor(RecordingInfoEditorSession(savedRecording))
    setRecordingInfoTitle(savedRecording.name)
    setRecordingInfoNotes(savedRecording.notes)
    setRecordingInfoStatsState(
        loadedRecordingInfoStatsFromDisplayedRoute(
            savedRecordingId = savedRecording.id,
            displayedSavedRoute = displayedSavedRoute,
        ) ?: RecordingInfoStatsState.Unloaded
    )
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
