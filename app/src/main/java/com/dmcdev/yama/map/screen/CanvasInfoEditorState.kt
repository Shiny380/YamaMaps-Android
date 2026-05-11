package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.SavedCanvas

internal enum class CanvasInfoEditorTarget {
    Draft,
    SavedCanvas,
}

internal data class CanvasInfoEditorSession(
    val target: CanvasInfoEditorTarget,
    val savedCanvas: SavedCanvas? = null,
) {
    init {
        if (target == CanvasInfoEditorTarget.SavedCanvas) {
            requireNotNull(savedCanvas) {
                "Saved canvas info editor requires a saved canvas."
            }
        }
    }

    val editorConfig: EntityInfoEditorConfig
        get() = when (target) {
            CanvasInfoEditorTarget.Draft -> EntityInfoEditorConfig(
                confirmLabel = "Close",
                requiresNonBlankTitle = false,
            )

            CanvasInfoEditorTarget.SavedCanvas -> EntityInfoEditorConfig(
                confirmLabel = "Apply",
                requiresNonBlankTitle = true,
            )
        }
}

internal fun canConfirmCanvasInfo(
    editor: CanvasInfoEditorSession?,
    title: String,
): Boolean = canConfirmEntityInfo(editor?.editorConfig, title)

internal fun canvasInfoConfirmLabel(
    editor: CanvasInfoEditorSession?,
    title: String,
    notes: String,
): String = when (editor?.target) {
    null -> "Close"
    CanvasInfoEditorTarget.Draft -> editor.editorConfig.confirmLabel
    CanvasInfoEditorTarget.SavedCanvas -> {
        val savedCanvas = requireNotNull(editor.savedCanvas)
        if (
            hasEntityInfoChanges(
                originalTitle = savedCanvas.name,
                originalNotes = savedCanvas.notes,
                currentTitle = title,
                currentNotes = notes,
            )
        ) {
            editor.editorConfig.confirmLabel
        } else {
            "Close"
        }
    }
}
