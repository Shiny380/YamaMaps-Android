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

    val confirmLabel: String
        get() = when (target) {
            CanvasInfoEditorTarget.Draft -> "Close"
            CanvasInfoEditorTarget.SavedCanvas -> "Apply"
        }

    val requiresNonBlankTitle: Boolean
        get() = target == CanvasInfoEditorTarget.SavedCanvas
}

internal fun canConfirmCanvasInfo(
    editor: CanvasInfoEditorSession?,
    title: String,
): Boolean = when (editor?.target) {
    CanvasInfoEditorTarget.Draft -> true
    CanvasInfoEditorTarget.SavedCanvas -> title.trim().isNotEmpty()
    null -> false
}
