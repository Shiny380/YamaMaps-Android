package com.dmcdev.yama.map.screen

import com.dmcdev.yama.record.SavedRouteRecording

internal data class RecordingInfoEditorSession(
    val savedRecording: SavedRouteRecording,
) {
    val editorConfig: EntityInfoEditorConfig = EntityInfoEditorConfig(
        confirmLabel = "Apply",
        requiresNonBlankTitle = true,
    )
}

internal fun canConfirmRecordingInfo(
    editor: RecordingInfoEditorSession?,
    title: String,
): Boolean = canConfirmEntityInfo(editor?.editorConfig, title)

internal fun recordingInfoConfirmLabel(
    editor: RecordingInfoEditorSession?,
    title: String,
    notes: String,
): String = when {
    editor == null -> "Close"
    hasEntityInfoChanges(
        originalTitle = editor.savedRecording.name,
        originalNotes = editor.savedRecording.notes,
        currentTitle = title,
        currentNotes = notes,
        normalizeNotes = { value -> value.takeUnless(String::isBlank).orEmpty() },
    ) -> editor.editorConfig.confirmLabel

    else -> "Close"
}
