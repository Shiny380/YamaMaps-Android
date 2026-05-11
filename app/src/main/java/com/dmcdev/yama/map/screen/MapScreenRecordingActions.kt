package com.dmcdev.yama.map.screen

import com.dmcdev.yama.record.SavedRouteRecording

internal fun openSavedRecordingInfoEditor(
    savedRecording: SavedRouteRecording,
    setRecordingInfoEditor: (RecordingInfoEditorSession?) -> Unit,
    setRecordingInfoTitle: (String) -> Unit,
    setRecordingInfoNotes: (String) -> Unit,
) {
    setRecordingInfoEditor(RecordingInfoEditorSession(savedRecording))
    setRecordingInfoTitle(savedRecording.name)
    setRecordingInfoNotes(savedRecording.notes)
}

internal fun dismissRecordingInfoEditor(
    setRecordingInfoEditor: (RecordingInfoEditorSession?) -> Unit,
    setRecordingInfoTitle: (String) -> Unit,
    setRecordingInfoNotes: (String) -> Unit,
) {
    setRecordingInfoEditor(null)
    setRecordingInfoTitle("")
    setRecordingInfoNotes("")
}
