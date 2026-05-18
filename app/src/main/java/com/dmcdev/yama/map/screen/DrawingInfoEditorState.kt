package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.MapDrawing

internal data class DrawingInfoEditorSession(
    val originalDrawing: MapDrawing,
) {
    val editorConfig: EntityInfoEditorConfig
        get() = EntityInfoEditorConfig(
            confirmLabel = "Close",
            requiresNonBlankTitle = false,
        )
}

internal fun canConfirmDrawingInfo(
    editor: DrawingInfoEditorSession?,
    title: String,
): Boolean = canConfirmEntityInfo(editor?.editorConfig, title)

internal fun hasDrawingInfoChanges(
    editor: DrawingInfoEditorSession?,
    title: String,
    notes: String,
): Boolean = when (editor) {
    null -> false
    else -> hasEntityInfoChanges(
        originalTitle = editor.originalDrawing.name,
        originalNotes = editor.originalDrawing.notes,
        currentTitle = title,
        currentNotes = notes,
    )
}

internal fun drawingNameDisplayValue(name: String): String = name.trim().ifEmpty { "No name" }
