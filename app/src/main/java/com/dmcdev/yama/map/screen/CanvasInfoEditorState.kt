package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor

internal enum class CanvasInfoEditorTarget {
    Draft,
    SavedCanvas,
}

internal data class CanvasInfoEditorSession(
    val target: CanvasInfoEditorTarget,
    val savedCanvas: SavedCanvas? = null,
    val isEditable: Boolean = true,
    val cloudOnlyPlan: GeoJsonPrivateDocumentListItem? = null,
    val isCommunityPublished: Boolean = false,
    val communityPublishedAuthor: GeoJsonPublishedAuthor? = null,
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

internal fun hasCanvasInfoChanges(
    editor: CanvasInfoEditorSession?,
    currentCanvasName: String?,
    currentCanvasNotes: String,
    title: String,
    notes: String,
): Boolean {
    if (editor?.isEditable == false) return false
    return when (editor?.target) {
        null -> false
        CanvasInfoEditorTarget.Draft -> hasEntityInfoChanges(
            originalTitle = currentCanvasName.orEmpty(),
            originalNotes = currentCanvasNotes,
            currentTitle = title,
            currentNotes = notes,
        )

        CanvasInfoEditorTarget.SavedCanvas -> {
            val savedCanvas = requireNotNull(editor.savedCanvas)
            hasEntityInfoChanges(
                originalTitle = savedCanvas.name,
                originalNotes = savedCanvas.notes,
                currentTitle = title,
                currentNotes = notes,
            )
        }
    }
}

internal data class CanvasInfoDraftValues(
    val title: String,
    val notes: String,
)

internal fun rebaseSavedCanvasInfoDraft(
    previousCanvas: SavedCanvas,
    updatedCanvas: SavedCanvas,
    title: String,
    notes: String,
): CanvasInfoDraftValues {
    val hasDraftChanges = hasEntityInfoChanges(
        originalTitle = previousCanvas.name,
        originalNotes = previousCanvas.notes,
        currentTitle = title,
        currentNotes = notes,
    )
    return if (hasDraftChanges) {
        CanvasInfoDraftValues(title = title, notes = notes)
    } else {
        CanvasInfoDraftValues(title = updatedCanvas.name, notes = updatedCanvas.notes)
    }
}

internal fun canvasInfoConfirmLabel(
    editor: CanvasInfoEditorSession?,
    title: String,
    notes: String,
): String = when {
    editor == null -> "Close"
    !editor.isEditable -> "Close"
    editor.target == CanvasInfoEditorTarget.Draft -> editor.editorConfig.confirmLabel
    else -> {
        if (hasCanvasInfoChanges(editor, null, "", title, notes)) {
            editor.editorConfig.confirmLabel
        } else {
            "Close"
        }
    }
}
